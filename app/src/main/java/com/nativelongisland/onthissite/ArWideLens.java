package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Range;
import android.util.Size;
import android.util.SizeF;
import android.view.Surface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The phone's wider lens in AR (".6" on a Galaxy S25, ".5" on a Pixel), beside the main one (1×).
 *
 * ARCore tracks only through the main camera and gives apps no choice of lens, and a phone runs
 * one back camera at a time. So the wide view puts ARCore to sleep (as Selfie does) and shows
 * this lens's picture, with everything already in the AR scene drawn from where the visitor
 * stands: the phone's motion sensors turn the view, each picture matched with the turn at the
 * moment it was taken (both clocks are the phone's real time on the S25). Walking about and
 * placing need 1×, where ARCore sees the room.
 *
 * The lens: the main camera's own zoom below 1× (Android 11's CONTROL_ZOOM_RATIO; the phone
 * switches to its ultrawide, as its camera app does), else another back camera with a wider
 * view. Camera callbacks and the sensor readings run on their own thread.
 */
final class ArWideLens implements SensorEventListener {
    private static final String TAG = "OnThisSiteAR";
    // How many motion readings are kept (about half a second at the fastest rate).
    private static final int READINGS = 256;

    /** A wider lens: which camera, the zoom to ask of it, and what it sees. */
    static final class Lens {
        final String cameraId;
        /** The zoom ratio asked of the camera (1 for a separate wide camera). */
        final float zoom;
        /** The lens against ARCore's 1× (0.6 on the S25), for its label. */
        final float factor;
        /** The stream's size, sensor side up (width the long side). */
        final Size size;
        /** Half-angle tangents of the stream's picture, along its long and short sides. */
        final float tanLong;
        final float tanShort;
        /** Camera timestamps on the phone's real-time clock, like the motion sensors'. */
        final boolean sameClock;

        Lens(String cameraId, float zoom, float factor, Size size, float tanLong, float tanShort, boolean sameClock) {
            this.cameraId = cameraId;
            this.zoom = zoom;
            this.factor = factor;
            this.size = size;
            this.tanLong = tanLong;
            this.tanShort = tanShort;
            this.sameClock = sameClock;
        }

        /** ".6", as a phone's camera labels its ultrawide. */
        String label() {
            float rounded = Math.round(factor * 10f) / 10f;
            String text = String.valueOf(rounded);
            if (text.startsWith("0.")) text = text.substring(1);
            if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
            return text;
        }

        @Override public String toString() {
            return "camera " + cameraId + " zoom " + zoom + " (" + label() + "x) " + size.getWidth() + "x" + size.getHeight()
                + String.format(java.util.Locale.US, ", %.1f by %.1f degrees",
                    Math.toDegrees(2 * Math.atan(tanLong)), Math.toDegrees(2 * Math.atan(tanShort)))
                + (sameClock ? ", real-time clock" : ", own clock");
        }
    }

    /**
     * This phone's wider lens beside ARCore's camera (arCameraId), or null. screenAspect is the
     * screen's long side over its short side: the stream is chosen to fill it with few pixels lost.
     */
    static Lens find(Context context, String arCameraId, float screenAspect) {
        SensorManager sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sensors == null || rotationSensor(sensors) == null) return null;
        CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (manager == null || arCameraId == null) return null;
        try {
            CameraCharacteristics main = manager.getCameraCharacteristics(arCameraId);
            float[] mainTan = tangents(main);
            if (mainTan == null) return null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Range<Float> range = main.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
                if (range != null && range.getLower() < 0.9f) {
                    float zoom = range.getLower();
                    return lens(arCameraId, main, zoom, zoom, new float[] {mainTan[0] / zoom, mainTan[1] / zoom}, screenAspect);
                }
            }
            // A separate back camera that sees at least a fifth wider.
            String best = null;
            CameraCharacteristics bestCharacteristics = null;
            float[] bestTan = null;
            for (String id : manager.getCameraIdList()) {
                if (id.equals(arCameraId)) continue;
                CameraCharacteristics other = manager.getCameraCharacteristics(id);
                Integer facing = other.get(CameraCharacteristics.LENS_FACING);
                if (facing == null || facing != CameraCharacteristics.LENS_FACING_BACK || !backwardCompatible(other)) continue;
                float[] tan = tangents(other);
                if (tan == null || tan[0] < mainTan[0] * 1.2f) continue;
                if (bestTan == null || tan[0] > bestTan[0]) {
                    best = id;
                    bestCharacteristics = other;
                    bestTan = tan;
                }
            }
            if (best == null) return null;
            return lens(best, bestCharacteristics, 1f, mainTan[0] / bestTan[0], bestTan, screenAspect);
        } catch (Exception error) {
            android.util.Log.w(TAG, "AR wide lens: can't read the cameras: " + error);
            return null;
        }
    }

    private static Lens lens(String id, CameraCharacteristics camera, float zoom, float factor, float[] tan, float screenAspect) {
        StreamConfigurationMap map = camera.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size size = streamSize(map == null ? null : map.getOutputSizes(SurfaceTexture.class), screenAspect);
        if (size == null) return null;
        // The camera crops its picture to the stream's shape, about the middle.
        float aspect = (float) size.getWidth() / size.getHeight();
        float tanLong = tan[0];
        float tanShort = tan[0] / aspect;
        if (tanShort > tan[1]) {
            tanShort = tan[1];
            tanLong = tan[1] * aspect;
        }
        Integer source = camera.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE);
        boolean sameClock = source != null && source == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME;
        return new Lens(id, zoom, factor, size, tanLong, tanShort, sameClock);
    }

    /**
     * The stream: no wider in shape than the screen (so the screen is filled along its length and
     * keeps the lens's whole height), as wide in shape as that allows (fewer pixels cut off at the
     * sides), about 1080 across.
     */
    private static Size streamSize(Size[] sizes, float screenAspect) {
        if (sizes == null || sizes.length == 0) return null;
        Size best = null;
        float bestAspect = 0f;
        int bestMiss = Integer.MAX_VALUE;
        for (Size size : sizes) {
            int longSide = Math.max(size.getWidth(), size.getHeight());
            int shortSide = Math.min(size.getWidth(), size.getHeight());
            if (longSide > 2560 || shortSide < 720) continue;
            float aspect = (float) longSide / shortSide;
            if (aspect > screenAspect + 0.02f) continue;
            float roundedAspect = Math.round(aspect * 100f) / 100f;
            int miss = Math.abs(shortSide - 1080);
            if (best == null || roundedAspect > bestAspect || (roundedAspect == bestAspect && miss < bestMiss)) {
                best = size;
                bestAspect = roundedAspect;
                bestMiss = miss;
            }
        }
        if (best != null) return best;
        // None of those: the largest up to 1920 across.
        for (Size size : sizes) {
            if (Math.max(size.getWidth(), size.getHeight()) > 1920) continue;
            if (best == null || size.getWidth() * size.getHeight() > best.getWidth() * best.getHeight()) best = size;
        }
        return best;
    }

    /** Half-angle tangents of the camera's whole picture at 1×, along the sensor's width and height. */
    private static float[] tangents(CameraCharacteristics camera) {
        Rect active = camera.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if (active == null || active.width() <= 0 || active.height() <= 0) return null;
        float[] intrinsics = camera.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION);
        if (intrinsics != null && intrinsics.length >= 2 && intrinsics[0] > 1f && intrinsics[1] > 1f) {
            Rect array = camera.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE);
            if (array == null || array.width() <= 0) array = active;
            return new float[] {array.width() / 2f / intrinsics[0], array.height() / 2f / intrinsics[1]};
        }
        float[] focal = camera.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        SizeF physical = camera.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        Size pixels = camera.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        if (focal == null || focal.length == 0 || focal[0] <= 0f || physical == null || pixels == null || pixels.getWidth() <= 0) return null;
        float width = physical.getWidth() * active.width() / pixels.getWidth();
        float height = physical.getHeight() * active.height() / pixels.getHeight();
        return new float[] {width / 2f / focal[0], height / 2f / focal[0]};
    }

    private static boolean backwardCompatible(CameraCharacteristics camera) {
        int[] capabilities = camera.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if (capabilities == null) return false;
        for (int capability : capabilities) {
            if (capability == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) return true;
        }
        return false;
    }

    /** The phone's turn without the compass (smooth, and no jumps near metal), else with it. */
    private static Sensor rotationSensor(SensorManager sensors) {
        Sensor sensor = sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR);
        return sensor != null ? sensor : sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    }

    /** Told when the lens can't be opened; called on the lens's thread. */
    interface Failed {
        void failed(String why);
    }

    // ARCore's picture sizes (its GPU texture and CPU image), for the once-a-run check of whether
    // the camera could stream them and the ultrawide's own picture at once (probeBothLenses).
    static volatile Size arTextureSize;
    static volatile Size arImageSize;
    private static boolean probed;

    final Lens lens;
    private final Context context;
    private final SensorManager sensors;
    private HandlerThread thread;
    private Handler handler;
    private boolean sensing;
    private volatile CameraDevice camera;
    private volatile CameraCaptureSession capture;
    private Surface output;
    private volatile boolean closed;
    private int retries;
    private long openedAt;

    // The motion readings: the time (ns) and the rotation vector of each, newest at head - 1.
    private final long[] readingTimes = new long[READINGS];
    private final float[][] readings = new float[READINGS][5];
    private final int[] readingLengths = new int[READINGS];
    private int readingHead;
    private int readingCount;

    ArWideLens(Context context, Lens lens) {
        this.context = context.getApplicationContext();
        this.lens = lens;
        this.sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
    }

    private void ensureThread() {
        if (thread != null) return;
        thread = new HandlerThread("ar-wide-lens");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    /** Starts the motion readings (before the lens opens: the view is lined up with ARCore's first). */
    void startSensing() {
        if (sensing || sensors == null) return;
        ensureThread();
        Sensor sensor = rotationSensor(sensors);
        if (sensor == null) return;
        sensing = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST, handler);
    }

    /** Opens the lens into the texture (ARCore must have let the camera go). UI thread. */
    void open(SurfaceTexture texture, Failed failed) {
        closed = false;
        retries = 0;
        startSensing();
        texture.setDefaultBufferSize(lens.size.getWidth(), lens.size.getHeight());
        output = new Surface(texture);
        openedAt = SystemClock.uptimeMillis();
        openCamera(failed);
    }

    @SuppressWarnings("MissingPermission")
    private void openCamera(Failed failed) {
        if (closed) return;
        CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        try {
            manager.openCamera(lens.cameraId, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    if (closed) {
                        device.close();
                        return;
                    }
                    camera = device;
                    if (!probed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        probed = true;
                        probeBothLenses(device, () -> startStream(device, failed));
                    } else {
                        startStream(device, failed);
                    }
                }

                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                    if (camera == device) camera = null;
                }

                @Override public void onError(CameraDevice device, int error) {
                    device.close();
                    if (camera == device) camera = null;
                    // Just after ARCore lets go, the camera may still be closing.
                    retryOrFail(failed, "camera error " + error);
                }
            }, handler);
        } catch (Exception error) {
            retryOrFail(failed, error.getClass().getSimpleName());
        }
    }

    private void retryOrFail(Failed failed, String why) {
        if (closed) return;
        if (retries++ < 6) {
            handler.postDelayed(() -> openCamera(failed), 300);
            return;
        }
        android.util.Log.w(TAG, "AR wide lens didn't open: " + why);
        failed.failed(why);
    }

    private void startStream(CameraDevice device, Failed failed) {
        try {
            device.createCaptureSession(Collections.singletonList(output), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    if (closed || camera != device) {
                        session.close();
                        return;
                    }
                    capture = session;
                    try {
                        CaptureRequest.Builder request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        request.addTarget(output);
                        request.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO);
                        request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
                        if (lens.zoom != 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            request.set(CaptureRequest.CONTROL_ZOOM_RATIO, lens.zoom);
                        }
                        session.setRepeatingRequest(request.build(), null, handler);
                        android.util.Log.i(TAG, "AR wide lens open in " + (SystemClock.uptimeMillis() - openedAt) + " ms: " + lens);
                    } catch (Exception error) {
                        retryOrFail(failed, error.getClass().getSimpleName());
                    }
                }

                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    retryOrFail(failed, "stream refused");
                }
            }, handler);
        } catch (Exception error) {
            retryOrFail(failed, error.getClass().getSimpleName());
        }
    }

    /**
     * Once a run, logs only: whether this logical camera could stream ARCore's two pictures (at 1x)
     * and its widest physical lens's own picture at the same time, the way ARCore's shared camera
     * would need for a .6 view that ARCore still tracks. Asks the camera, then streams the three
     * for a moment and counts each one's frames. Then goes on (next).
     */
    @android.annotation.TargetApi(Build.VERSION_CODES.Q)
    private void probeBothLenses(CameraDevice device, Runnable next) {
        List<ImageReader> readers = new ArrayList<>();
        Runnable finish = () -> {
            for (ImageReader reader : readers) reader.close();
            if (!closed && camera == device) next.run();
        };
        try {
            CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
            CameraCharacteristics logical = manager.getCameraCharacteristics(device.getId());
            java.util.Set<String> physical = logical.getPhysicalCameraIds();
            StringBuilder about = new StringBuilder("AR probe: camera " + device.getId() + " lenses " + physical);
            String widest = null;
            float widestTan = 0f;
            for (String id : physical) {
                CameraCharacteristics one = manager.getCameraCharacteristics(id);
                float[] tan = tangents(one);
                float[] focal = one.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
                float[] at = one.get(CameraCharacteristics.LENS_POSE_TRANSLATION);
                float[] turn = one.get(CameraCharacteristics.LENS_POSE_ROTATION);
                Integer reference = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? one.get(CameraCharacteristics.LENS_POSE_REFERENCE) : null;
                about.append(String.format(Locale.US, " | %s: %.1f mm, %s, at %s turn %s ref %s", id,
                    focal == null || focal.length == 0 ? 0f : focal[0],
                    tan == null ? "?" : String.format(Locale.US, "%.1f by %.1f deg", Math.toDegrees(2 * Math.atan(tan[0])), Math.toDegrees(2 * Math.atan(tan[1]))),
                    java.util.Arrays.toString(at), java.util.Arrays.toString(turn), reference));
                if (tan != null && tan[0] > widestTan) {
                    widestTan = tan[0];
                    widest = id;
                }
            }
            android.util.Log.i(TAG, about.toString());
            Size texture = arTextureSize != null ? arTextureSize : new Size(1920, 1080);
            Size image = arImageSize != null ? arImageSize : new Size(640, 480);
            if (widest == null) {
                android.util.Log.i(TAG, "AR probe: no physical lenses to try");
                finish.run();
                return;
            }
            StreamConfigurationMap wideMap = manager.getCameraCharacteristics(widest).get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size wideSize = wideMap == null ? null : streamSize(wideMap.getOutputSizes(ImageFormat.PRIVATE), 2.17f);
            if (wideSize == null) wideSize = new Size(1920, 1080);
            ImageReader arTexture = counted(ImageReader.newInstance(texture.getWidth(), texture.getHeight(), ImageFormat.PRIVATE, 4), readers);
            ImageReader arImage = counted(ImageReader.newInstance(image.getWidth(), image.getHeight(), ImageFormat.YUV_420_888, 4), readers);
            ImageReader wide = counted(ImageReader.newInstance(wideSize.getWidth(), wideSize.getHeight(), ImageFormat.PRIVATE, 4), readers);
            OutputConfiguration wideOut = new OutputConfiguration(wide.getSurface());
            wideOut.setPhysicalCameraId(widest);
            List<OutputConfiguration> three = new ArrayList<>();
            three.add(new OutputConfiguration(arTexture.getSurface()));
            three.add(new OutputConfiguration(arImage.getSurface()));
            three.add(wideOut);
            List<OutputConfiguration> two = new ArrayList<>();
            two.add(new OutputConfiguration(arTexture.getSurface()));
            two.add(wideOut);
            String header = String.format(Locale.US, "AR probe: ARCore %dx%d + %dx%d, lens %s %dx%d", texture.getWidth(), texture.getHeight(),
                image.getWidth(), image.getHeight(), widest, wideSize.getWidth(), wideSize.getHeight());
            java.util.concurrent.Executor run = handler::post;
            String says3 = supported(device, three, run);
            String says2 = supported(device, two, run);
            android.util.Log.i(TAG, header + ": three streams " + says3 + ", texture and lens " + says2);
            long started = SystemClock.uptimeMillis();
            device.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, three, run, new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession session) {
                    try {
                        CaptureRequest.Builder request = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                        for (ImageReader reader : readers) request.addTarget(reader.getSurface());
                        session.setRepeatingRequest(request.build(), null, handler);
                    } catch (Exception error) {
                        android.util.Log.i(TAG, "AR probe: request refused: " + error);
                        session.close();
                        finish.run();
                        return;
                    }
                    handler.postDelayed(() -> {
                        long seconds = SystemClock.uptimeMillis() - started;
                        android.util.Log.i(TAG, String.format(Locale.US, "AR probe: streamed %d ms: ARCore texture %d frames, ARCore image %d, lens %s %d; lens minus texture %.1f ms",
                            seconds, frames(arTexture), frames(arImage), "" + wideSizeLabel(wide), frames(wide), (stamp(wide) - stamp(arTexture)) / 1e6));
                        try {
                            session.close();
                        } catch (RuntimeException ignored) {
                            // Closed with the camera.
                        }
                        // The next session replaces this one once it has closed.
                        handler.postDelayed(finish, 150);
                    }, 1500);
                }

                @Override public void onConfigureFailed(CameraCaptureSession session) {
                    android.util.Log.i(TAG, "AR probe: the three streams were refused when configured");
                    finish.run();
                }
            }));
        } catch (Exception error) {
            android.util.Log.i(TAG, "AR probe: " + error);
            finish.run();
        }
    }

    // Frame counts and the newest timestamp of each probe reader, by reader.
    private final java.util.Map<ImageReader, long[]> probeCounts = new java.util.IdentityHashMap<>();

    private ImageReader counted(ImageReader reader, List<ImageReader> readers) {
        long[] count = new long[2];
        probeCounts.put(reader, count);
        readers.add(reader);
        reader.setOnImageAvailableListener(r -> {
            try (android.media.Image picture = r.acquireLatestImage()) {
                if (picture == null) return;
                count[0]++;
                count[1] = picture.getTimestamp();
            } catch (RuntimeException ignored) {
                // Closed.
            }
        }, handler);
        return reader;
    }

    private long frames(ImageReader reader) {
        long[] count = probeCounts.get(reader);
        return count == null ? 0 : count[0];
    }

    private long stamp(ImageReader reader) {
        long[] count = probeCounts.get(reader);
        return count == null ? 0 : count[1];
    }

    private static String wideSizeLabel(ImageReader reader) {
        return reader.getWidth() + "x" + reader.getHeight();
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.Q)
    private static String supported(CameraDevice device, List<OutputConfiguration> outputs, java.util.concurrent.Executor run) {
        try {
            return device.isSessionConfigurationSupported(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, run,
                new CameraCaptureSession.StateCallback() {
                    @Override public void onConfigured(CameraCaptureSession session) {
                    }

                    @Override public void onConfigureFailed(CameraCaptureSession session) {
                    }
                })) ? "supported" : "NOT supported";
        } catch (Exception error) {
            return "unknown (" + error.getClass().getSimpleName() + ")";
        }
    }

    /** Closes the lens and stops the readings. UI thread. */
    void close() {
        closed = true;
        if (sensing && sensors != null) sensors.unregisterListener(this);
        sensing = false;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        try {
            if (capture != null) capture.close();
        } catch (RuntimeException ignored) {
            // Already closed.
        }
        capture = null;
        if (camera != null) camera.close();
        camera = null;
        if (output != null) output.release();
        output = null;
        if (thread != null) thread.quitSafely();
        thread = null;
        handler = null;
        synchronized (readings) {
            readingCount = 0;
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        synchronized (readings) {
            float[] slot = readings[readingHead];
            int n = Math.min(event.values.length, 5);
            for (int i = 0; i < 5; i++) slot[i] = i < n ? event.values[i] : 0f;
            readingLengths[readingHead] = Math.min(n, 4);
            readingTimes[readingHead] = event.timestamp;
            readingHead = (readingHead + 1) % READINGS;
            if (readingCount < READINGS) readingCount++;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** The newest reading's rotation (device to world, 3×3 row by row), or null before the first. */
    float[] latestRotation() {
        return rotationAt(Long.MIN_VALUE);
    }

    /**
     * The phone's rotation when a picture was taken (time on the camera's clock; Long.MIN_VALUE for
     * the newest reading), as a 3×3 matrix row by row from the phone's own axes to the sensor's world
     * (Z up). Null before the first reading.
     */
    float[] rotationAt(long time) {
        float[] vector = new float[5];
        int length;
        synchronized (readings) {
            if (readingCount == 0) return null;
            int newest = (readingHead - 1 + READINGS) % READINGS;
            int pick = newest;
            // A picture on the same clock takes the reading nearest it; on another clock, or far
            // from every reading (a clock that isn't what it says), the newest.
            if (time != Long.MIN_VALUE && lens.sameClock && Math.abs(readingTimes[newest] - time) < 1_000_000_000L) {
                long bestGap = Long.MAX_VALUE;
                for (int i = 0; i < readingCount; i++) {
                    int index = (newest - i + READINGS) % READINGS;
                    long gap = Math.abs(readingTimes[index] - time);
                    if (gap < bestGap) {
                        bestGap = gap;
                        pick = index;
                    }
                    // Older readings only get further away.
                    if (readingTimes[index] < time) break;
                }
            }
            System.arraycopy(readings[pick], 0, vector, 0, 5);
            length = readingLengths[pick];
        }
        float[] rotation = new float[9];
        // x, y, z and, where given, the cosine part (the accuracy after it is left out).
        float[] values = new float[Math.max(3, length)];
        System.arraycopy(vector, 0, values, 0, values.length);
        SensorManager.getRotationMatrixFromVector(rotation, values);
        return rotation;
    }
}
