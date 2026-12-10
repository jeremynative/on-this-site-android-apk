package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;

import com.google.ar.core.Session;
import com.google.ar.core.SharedCamera;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

/**
 * Full AR through ARCore's shared camera, on phones whose back camera has an ultrawide beside the
 * main lens (ArWideLens). The app opens the camera and makes its capture session: ARCore's
 * pictures from the main lens (1×), and the ultrawide's own picture beside them, so ARCore keeps
 * tracking whichever the screen shows. ARCore runs (Session.resume) once the session is going,
 * and sleeps (Session.pause) before the camera closes. Camera callbacks run on its own thread.
 */
@android.annotation.TargetApi(Build.VERSION_CODES.Q)
final class ArSharedCamera {
    private static final String TAG = "OnThisSiteAR";

    /** Told on the UI thread. */
    interface Listener {
        /** ARCore is running. */
        void running();

        /** The ultrawide can't stream beside ARCore's pictures on this phone: AR goes on at 1×. */
        void noWide(String why);

        /** The camera couldn't be opened or set up. */
        void failed(String why);
    }

    private final Context context;
    private final Session session;
    private final SharedCamera shared;
    final String cameraId;
    private final ArWideLens.Lens wide;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler handler;
    private Executor runHere;
    private Listener listener;
    // Bumped by each open and close: callbacks from an earlier opening are let go.
    private volatile int generation;
    private volatile boolean closed = true;
    private volatile boolean running;
    private volatile CameraDevice camera;
    private volatile CameraCaptureSession capture;
    private boolean wideRefused;
    private boolean appSurfacesSet;
    private Surface wideSurface;
    private int retries;
    private long openedAt;
    private boolean resultLogged;

    /** The ultrawide's picture, made detached here; the GL thread attaches it to its texture and takes every picture as it comes. Null without one. */
    volatile SurfaceTexture feed;
    /**
     * From the camera's results (camera thread, read on the GL thread): the part of the
     * ultrawide's sensor its picture shows and its intrinsics (fx, fy, cx, cy) as the camera
     * reports them; each capture's time on the main lens (ARCore's) and on the ultrawide (its
     * picture's), the latest gap between the two, and how much later in its exposure the
     * ultrawide's middle row is than the main lens's (half of each exposure and readout).
     */
    volatile android.graphics.Rect lensCrop;
    volatile float[] lensIntrinsics;
    private volatile long lensOffset = Long.MIN_VALUE;

    /** For the log: how far (nanoseconds) the ultrawide's newest picture was taken after the main lens's, or MIN_VALUE. */
    long lensOffsetNanos() {
        return lensOffset;
    }
    private static final int CAPTURES_KEPT = 16;
    private final long[] captureMain = new long[CAPTURES_KEPT];
    private final long[] captureLens = new long[CAPTURES_KEPT];
    private final long[] captureMiddle = new long[CAPTURES_KEPT];
    private int captureHead;
    /** Camera thread counts, read and reset by the GL thread's timing log: results, lost ultrawide pictures. */
    final java.util.concurrent.atomic.AtomicInteger results = new java.util.concurrent.atomic.AtomicInteger();
    final java.util.concurrent.atomic.AtomicInteger widesLost = new java.util.concurrent.atomic.AtomicInteger();

    /** The ultrawide picture's time in the capture ARCore's picture (at arTime) came from. */
    long wideTimeFor(long arTime) {
        synchronized (captureMain) {
            for (int i = 0; i < CAPTURES_KEPT; i++) {
                if (captureMain[i] == arTime && arTime != 0) return captureLens[i];
            }
        }
        long offset = lensOffset;
        return offset == Long.MIN_VALUE ? arTime : arTime + offset;
    }

    /**
     * Where on ARCore's clock (its pictures' times) the ultrawide picture taken at lensTime was
     * seen: its own time, moved by how much later its exposure's middle is than the main lens's.
     */
    long poseTimeFor(long lensTime) {
        synchronized (captureMain) {
            for (int i = 0; i < CAPTURES_KEPT; i++) {
                if (captureLens[i] == lensTime && lensTime != 0) return lensTime + captureMiddle[i];
            }
        }
        return lensTime;
    }

    /** Pictures no longer streamed, for the GL thread to let go (detach and release). */
    final ConcurrentLinkedQueue<SurfaceTexture> retired = new ConcurrentLinkedQueue<>();

    ArSharedCamera(Context context, Session session, ArWideLens.Lens wide) {
        this.context = context.getApplicationContext();
        this.session = session;
        this.shared = session.getSharedCamera();
        this.cameraId = session.getCameraConfig().getCameraId();
        this.wide = wide != null && wide.cameraId.equals(cameraId) ? wide : null;
    }

    /** Whether the ultrawide streams beside ARCore's pictures. */
    boolean hasWide() {
        return wide != null && !wideRefused;
    }

    private void ensureThread() {
        if (thread != null) return;
        thread = new HandlerThread("ar-shared-camera");
        thread.start();
        handler = new Handler(thread.getLooper());
        runHere = handler::post;
    }

    /** Opens the camera; ARCore runs once its session is going (listener.running). UI thread. */
    void open(Listener listener) {
        if (!closed) return;
        closed = false;
        running = false;
        this.listener = listener;
        retries = 0;
        int opening = ++generation;
        openedAt = SystemClock.uptimeMillis();
        ensureThread();
        handler.post(() -> {
            prepareWide();
            openCamera(opening);
        });
    }

    /** Camera thread: the ultrawide's picture, and ARCore told to ask for it in its own requests. */
    private void prepareWide() {
        if (wide == null || wideRefused) return;
        SurfaceTexture texture = new SurfaceTexture(false);
        texture.setDefaultBufferSize(wide.size.getWidth(), wide.size.getHeight());
        wideSurface = new Surface(texture);
        feed = texture;
        shared.setAppSurfaces(cameraId, Collections.singletonList(wideSurface));
        appSurfacesSet = true;
    }

    /** Camera thread: no ultrawide picture from here on. */
    private void dropWide() {
        SurfaceTexture old = feed;
        feed = null;
        if (old != null) retired.add(old);
        if (wideSurface != null) wideSurface.release();
        wideSurface = null;
        if (appSurfacesSet) {
            try {
                shared.setAppSurfaces(cameraId, Collections.emptyList());
            } catch (RuntimeException error) {
                android.util.Log.w(TAG, "AR camera: ARCore's extra pictures not cleared: " + error);
            }
            appSurfacesSet = false;
        }
    }

    @SuppressWarnings("MissingPermission")
    private void openCamera(int opening) {
        if (closed || opening != generation) return;
        CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        try {
            manager.openCamera(cameraId, shared.createARDeviceStateCallback(new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    if (closed || opening != generation) {
                        device.close();
                        return;
                    }
                    camera = device;
                    makeSession(device, opening, wideSurface != null);
                }

                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                    if (camera == device) camera = null;
                    retryOrFail(opening, "the camera was taken");
                }

                @Override public void onError(CameraDevice device, int error) {
                    device.close();
                    if (camera == device) camera = null;
                    // Just after Selfie the front camera may still be closing.
                    retryOrFail(opening, "camera error " + error);
                }
            }, handler), handler);
        } catch (Exception error) {
            retryOrFail(opening, error.getClass().getSimpleName());
        }
    }

    /** Camera thread: the capture session, ARCore's pictures and (withWide) the ultrawide's. */
    private void makeSession(CameraDevice device, int opening, boolean withWide) {
        try {
            List<Surface> targets = new ArrayList<>(shared.getArCoreSurfaces());
            List<OutputConfiguration> outputs = new ArrayList<>();
            for (Surface surface : targets) outputs.add(new OutputConfiguration(surface));
            if (withWide) {
                OutputConfiguration lens = new OutputConfiguration(wideSurface);
                lens.setPhysicalCameraId(wide.physicalId);
                List<OutputConfiguration> both = new ArrayList<>(outputs);
                both.add(lens);
                Boolean supported = supported(device, both);
                if (Boolean.FALSE.equals(supported)) {
                    refuseWide("the camera can't stream it beside ARCore's pictures");
                    withWide = false;
                } else {
                    outputs = both;
                    targets.add(wideSurface);
                }
            }
            boolean wideIn = withWide;
            CameraCaptureSession.StateCallback callback = shared.createARSessionStateCallback(new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    if (closed || opening != generation) {
                        session.close();
                        return;
                    }
                    capture = session;
                    try {
                        // ARCore makes no requests of its own: this one feeds it all along.
                        session.setRepeatingRequest(request(device, targets, wideIn), null, handler);
                    } catch (Exception error) {
                        retryOrFail(opening, error.getClass().getSimpleName());
                    }
                }

                @Override public void onActive(CameraCaptureSession session) {
                    if (closed || opening != generation || running) return;
                    running = true;
                    ui.post(() -> resumeAr(opening, wideIn));
                }

                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    if (closed || opening != generation) return;
                    if (wideIn) {
                        // Without the ultrawide, at 1×.
                        refuseWide("its stream was refused");
                        makeSession(device, opening, false);
                        return;
                    }
                    retryOrFail(opening, "streams refused");
                }
            }, handler);
            device.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, runHere, callback));
        } catch (Exception error) {
            retryOrFail(opening, error.getClass().getSimpleName());
        }
    }

    /**
     * The camera's request, as ARCore's guide has it (the video template), set up for AR: no
     * video or optical stabilization (either would move the picture against where ARCore has the
     * phone), and the ultrawide's whole picture asked for by name (else a camera may crop it to the
     * main lens's view, as at 1×).
     */
    private CaptureRequest request(CameraDevice device, List<Surface> targets, boolean withWide) throws Exception {
        boolean physical = withWide && wide.activeArray != null;
        CaptureRequest.Builder request = physical
            ? device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD, Collections.singleton(wide.physicalId))
            : device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
        for (Surface surface : targets) request.addTarget(surface);
        request.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF);
        request.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF);
        if (physical) {
            String lens = wide.physicalId;
            request.setPhysicalCameraKey(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF, lens);
            request.setPhysicalCameraKey(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF, lens);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) request.setPhysicalCameraKey(CaptureRequest.CONTROL_ZOOM_RATIO, 1f, lens);
            request.setPhysicalCameraKey(CaptureRequest.SCALER_CROP_REGION, wide.activeArray, lens);
        }
        return request.build();
    }

    private void refuseWide(String why) {
        wideRefused = true;
        dropWide();
        android.util.Log.i(TAG, "AR wide lens: " + why + "; AR at 1x only");
        Listener told = listener;
        ui.post(() -> {
            if (told != null) told.noWide(why);
        });
    }

    /** Whether the camera says it can stream these at once; null when it can't say. */
    private Boolean supported(CameraDevice device, List<OutputConfiguration> outputs) {
        try {
            return device.isSessionConfigurationSupported(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, runHere,
                new CameraCaptureSession.StateCallback() {
                    @Override public void onConfigured(CameraCaptureSession session) {
                    }

                    @Override public void onConfigureFailed(CameraCaptureSession session) {
                    }
                }));
        } catch (Exception error) {
            return null;
        }
    }

    /** UI thread: the session is going, so ARCore runs. */
    private void resumeAr(int opening, boolean withWide) {
        if (closed || opening != generation) return;
        try {
            session.resume();
        } catch (Exception error) {
            running = false;
            android.util.Log.w(TAG, "AR camera: ARCore didn't start: " + error);
            Listener told = listener;
            if (told != null) told.failed(error.getClass().getSimpleName());
            return;
        }
        android.util.Log.i(TAG, "AR start: camera opened in " + (SystemClock.uptimeMillis() - openedAt) + " ms (shared"
            + (withWide ? ", with the ultrawide" : "") + ")");
        shared.setCaptureCallback(new CameraCaptureSession.CaptureCallback() {
            private int seen;

            @Override public void onCaptureCompleted(CameraCaptureSession session, CaptureRequest request, TotalCaptureResult result) {
                results.incrementAndGet();
                if (withWide) noteResult(result);
                if (resultLogged || ++seen < 30) return;
                resultLogged = true;
                logResult(result);
            }

            @Override public void onCaptureBufferLost(CameraCaptureSession session, CaptureRequest request, Surface target, long frameNumber) {
                if (target != null && target == wideSurface) widesLost.incrementAndGet();
            }
        }, handler);
        Listener told = listener;
        if (told != null) told.running();
    }

    /** Camera thread: a capture's two times, and the ultrawide's crop and intrinsics. */
    @SuppressWarnings("deprecation")
    private void noteResult(TotalCaptureResult result) {
        if (wide == null || wideRefused) return;
        CaptureResult lens;
        try {
            lens = result.getPhysicalCameraResults().get(wide.physicalId);
        } catch (RuntimeException error) {
            return;
        }
        if (lens == null) return;
        Long time = result.get(CaptureResult.SENSOR_TIMESTAMP);
        Long lensTime = lens.get(CaptureResult.SENSOR_TIMESTAMP);
        if (time != null && lensTime != null) {
            long lensMiddle = middleOf(lens);
            long mainMiddle = middleOf(result);
            long middle = lensMiddle == Long.MIN_VALUE || mainMiddle == Long.MIN_VALUE ? 0
                : Math.max(-40_000_000L, Math.min(40_000_000L, lensMiddle - mainMiddle));
            synchronized (captureMain) {
                captureMain[captureHead] = time;
                captureLens[captureHead] = lensTime;
                captureMiddle[captureHead] = middle;
                captureHead = (captureHead + 1) % CAPTURES_KEPT;
            }
            lensOffset = lensTime - time;
        }
        android.graphics.Rect crop = lens.get(CaptureResult.SCALER_CROP_REGION);
        if (crop != null && crop.width() > 0 && crop.height() > 0) lensCrop = crop;
        float[] intrinsics = lens.get(CaptureResult.LENS_INTRINSIC_CALIBRATION);
        if (intrinsics != null && intrinsics.length >= 4 && intrinsics[0] > 1f && intrinsics[1] > 1f) lensIntrinsics = intrinsics;
    }

    /**
     * Once: what the camera did with the request (the main lens's and the ultrawide's crop, zoom,
     * stabilization, which lens feeds ARCore, and how far apart the two pictures' times are).
     */
    private void logResult(TotalCaptureResult result) {
        StringBuilder line = new StringBuilder("AR camera result: ");
        describe(line, result);
        line.append(", feeding ARCore ").append(result.get(CaptureResult.LOGICAL_MULTI_CAMERA_ACTIVE_PHYSICAL_ID));
        line.append(", fps ").append(result.get(CaptureResult.CONTROL_AE_TARGET_FPS_RANGE));
        line.append(", focus mode ").append(result.get(CaptureResult.CONTROL_AF_MODE));
        Long time = result.get(CaptureResult.SENSOR_TIMESTAMP);
        try {
            for (Map.Entry<String, CaptureResult> one : result.getPhysicalCameraResults().entrySet()) {
                CaptureResult lens = one.getValue();
                line.append(" | lens ").append(one.getKey()).append(": ");
                describe(line, lens);
                float[] intrinsics = lens.get(CaptureResult.LENS_INTRINSIC_CALIBRATION);
                if (intrinsics != null) line.append(", intrinsics ").append(java.util.Arrays.toString(intrinsics));
                Long lensTime = lens.get(CaptureResult.SENSOR_TIMESTAMP);
                if (time != null && lensTime != null) line.append(String.format(java.util.Locale.US, ", %.1f ms after the main lens's", (lensTime - time) / 1e6));
            }
        } catch (RuntimeException error) {
            line.append(" | lenses unread");
        }
        android.util.Log.i(TAG, line.toString());
    }

    private static void describe(StringBuilder line, CaptureResult result) {
        line.append("crop ").append(result.get(CaptureResult.SCALER_CROP_REGION));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) line.append(", zoom ").append(result.get(CaptureResult.CONTROL_ZOOM_RATIO));
        line.append(", video stabilization ").append(result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE));
        line.append(", optical stabilization ").append(result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE));
        Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        Long skew = result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
        Long duration = result.get(CaptureResult.SENSOR_FRAME_DURATION);
        line.append(String.format(java.util.Locale.US, ", exposure %s ms, readout %s ms, frame %s ms",
            exposure == null ? "?" : String.format(java.util.Locale.US, "%.1f", exposure / 1e6),
            skew == null ? "?" : String.format(java.util.Locale.US, "%.1f", skew / 1e6),
            duration == null ? "?" : String.format(java.util.Locale.US, "%.1f", duration / 1e6)));
    }

    /** Half a picture's exposure and readout: its middle row's middle, after its time. MIN_VALUE when unknown. */
    private static long middleOf(CaptureResult result) {
        Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
        if (exposure == null) return Long.MIN_VALUE;
        Long skew = result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
        return (exposure + (skew == null ? 0 : skew)) / 2;
    }

    private void retryOrFail(int opening, String why) {
        if (closed || opening != generation) return;
        if (retries++ < 6) {
            closeDevice();
            running = false;
            handler.postDelayed(() -> openCamera(opening), 300);
            return;
        }
        android.util.Log.w(TAG, "AR camera didn't open: " + why);
        Listener told = listener;
        ui.post(() -> {
            if (!closed && opening == generation && told != null) told.failed(why);
        });
    }

    /** Camera thread: the capture session and the camera closed. */
    private void closeDevice() {
        CameraCaptureSession session = capture;
        capture = null;
        try {
            if (session != null) session.close();
        } catch (RuntimeException ignored) {
            // Closed with the camera.
        }
        CameraDevice device = camera;
        camera = null;
        if (device != null) device.close();
    }

    /** ARCore sleeps and the camera closes (the scene stays as it is). UI thread. */
    void close() {
        if (closed) return;
        closed = true;
        generation++;
        if (running) {
            try {
                session.pause();
            } catch (RuntimeException error) {
                android.util.Log.w(TAG, "AR camera: ARCore didn't pause: " + error);
            }
        }
        running = false;
        if (handler == null) return;
        handler.removeCallbacksAndMessages(null);
        handler.post(() -> {
            closeDevice();
            dropWide();
        });
    }

    /** Closed for good (the activity is going). UI thread. */
    void release() {
        close();
        if (thread != null) thread.quitSafely();
        thread = null;
    }
}
