package com.nativelongisland.onthissite;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import java.util.Collections;

/**
 * Selfie mode: the front camera, full screen and mirrored like a mirror, with
 * the visitor's name tag ("Jeremy nutusuwis", "Jeremy is my name") floating
 * over it, and under it, where AR knows the place, a place tag ("Ma's House
 * nutap", "Ma's House is my current location"). A tap on a tag changes its
 * words, a drag moves it (off the side of the screen leaves it out of the
 * photo, with an edge left to drag it back by), and two fingers size and turn
 * it. A photo is the camera image as it was seen with the tags on the screen
 * drawn on it, reading the right way round. With AR's Story on, it records a
 * video the same way, with the story's subtitles written in when they are chosen.
 */
final class ArSelfie extends FrameLayout {
    interface Host {
        /** The name tag was tapped. */
        void editName();
        /** The place tag was tapped. */
        void editPlace();
        void failed(String message);
    }

    /**
     * One tag: its picture, where its middle sits as a share of the screen across
     * and down (kept when the screen turns), how much bigger it is pinched, and
     * how far it is turned (degrees, clockwise).
     */
    private static final class Tag {
        final ImageView view;
        Bitmap art;
        float across;
        float down;
        float scale = 1f;
        float turn;
        // Set while there is something to show (the place tag needs a place).
        boolean shown = true;
        // Dragged or pinched by the visitor: it stays where they put it.
        boolean moved;

        Tag(ImageView view, float across, float down) {
            this.view = view;
            this.across = across;
            this.down = down;
        }
    }

    private final Host host;
    private final TextureView preview;
    // Under the face to begin with: the name, and the place under it.
    private final Tag name;
    private final Tag place;
    // How much of a tag stays on the screen when it is dragged off the side, to drag it back by.
    private final float edge;
    // The gesture under way: one finger on a tag drags it, two fingers size and
    // turn the tag they started on (or the one nearest them), and a tap on a tag
    // changes its words.
    private final float slop;
    private float downX;
    private float downY;
    private float fromAcross;
    private float fromDown;
    private Tag touched;
    private Tag pinching;
    private boolean dragging;
    private boolean pinched;
    private float pinchFromSpacing;
    private float pinchFromAngle;
    private float pinchFromScale;
    private float pinchFromTurn;

    private boolean started;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private HandlerThread cameraThread;
    private Handler cameraHandler;
    private Size previewSize;
    private boolean autoFocus;
    private int openRetries;
    // A selfie video while it records, and the camera image each of its frames is taken into.
    private ArVideo video;
    private Bitmap videoFrame;
    private final Runnable videoTick = this::recordFrame;
    private final Paint tagPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    @SuppressLint("ClickableViewAccessibility")
    ArSelfie(Context context, Host host) {
        super(context);
        this.host = host;
        setBackgroundColor(Color.BLACK);
        preview = new TextureView(context);
        addView(preview, new LayoutParams(-1, -1));
        float density = getResources().getDisplayMetrics().density;
        slop = 12 * density;
        edge = 64 * density;
        // Clear of the hint and the controls under them.
        name = new Tag(tagView(context), 0.5f, NAME_DOWN);
        name.view.setOnClickListener(view -> host.editName());
        place = new Tag(tagView(context), 0.5f, PLACE_DOWN);
        place.view.setOnClickListener(view -> host.editPlace());
        place.shown = false;
        place.view.setVisibility(GONE);
    }

    // Where the tags rest, as shares of the screen's height; with a story's subtitles on the screen
    // (two lines just above the controls) they rest a little higher and smaller, so nothing overlaps.
    private static final float NAME_DOWN = 0.56f;
    private static final float PLACE_DOWN = 0.66f;
    private static final float NAME_DOWN_SUBTITLED = 0.55f;
    private static final float PLACE_DOWN_SUBTITLED = 0.63f;
    private static final float TAG_SCALE_SUBTITLED = 0.8f;
    // Held sideways there is no room under a face: the name rests left of it and the place right.
    private static final float NAME_ACROSS_SIDEWAYS = 0.18f;
    private static final float PLACE_ACROSS_SIDEWAYS = 0.82f;
    private static final float DOWN_SIDEWAYS = 0.5f;
    // Above the subtitles, which run most of the width.
    private static final float DOWN_SIDEWAYS_SUBTITLED = 0.28f;
    private static final float TAG_SCALE_SIDEWAYS = 0.7f;
    private boolean subtitled;

    /** Story's subtitles are on the screen, or not: the tags the visitor hasn't moved make room for them. */
    void setSubtitled(boolean on) {
        if (on == subtitled) return;
        subtitled = on;
        restTags();
    }

    /** Puts the tags the visitor hasn't moved where they rest, for how the phone is held and what is on the screen. */
    private void restTags() {
        boolean sideways = getWidth() > getHeight();
        for (Tag tag : new Tag[] {name, place}) {
            if (tag.moved) continue;
            boolean first = tag == name;
            tag.across = !sideways ? 0.5f : first ? NAME_ACROSS_SIDEWAYS : PLACE_ACROSS_SIDEWAYS;
            tag.down = sideways ? (subtitled ? DOWN_SIDEWAYS_SUBTITLED : DOWN_SIDEWAYS)
                : subtitled ? (first ? NAME_DOWN_SUBTITLED : PLACE_DOWN_SUBTITLED) : first ? NAME_DOWN : PLACE_DOWN;
            tag.scale = sideways ? TAG_SCALE_SIDEWAYS : subtitled ? TAG_SCALE_SUBTITLED : 1f;
            placeTag(tag);
        }
    }

    private ImageView tagView(Context context) {
        ImageView view = new ImageView(context);
        view.setAdjustViewBounds(true);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(view, new LayoutParams(-2, -2));
        return view;
    }

    // Every touch is a tag's gesture, wherever it starts (a pinch rarely lands on the tag itself).
    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                touched = tagAt(downX, downY);
                if (touched != null) {
                    // The one in hand comes to the front.
                    touched.view.bringToFront();
                    fromAcross = touched.across;
                    fromDown = touched.down;
                }
                dragging = false;
                pinched = false;
                pinching = null;
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() == 2) {
                    pinching = touched != null ? touched
                        : nearestTag((event.getX(0) + event.getX(1)) / 2f, (event.getY(0) + event.getY(1)) / 2f);
                    if (pinching == null) return true;
                    pinched = true;
                    pinching.moved = true;
                    dragging = false;
                    pinchFromSpacing = Math.max(1f, ArActivity.fingerSpacing(event));
                    pinchFromAngle = ArActivity.fingerAngle(event);
                    pinchFromScale = pinching.scale;
                    pinchFromTurn = pinching.turn;
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pinched) {
                    if (event.getPointerCount() < 2 || pinching == null) return true;
                    pinching.scale = Math.max(0.4f, Math.min(3f, pinchFromScale * ArActivity.fingerSpacing(event) / pinchFromSpacing));
                    pinching.turn = pinchFromTurn + (float) Math.toDegrees(ArActivity.fingerAngle(event) - pinchFromAngle);
                    placeTag(pinching);
                    return true;
                }
                if (touched == null) return true;
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (!dragging && Math.hypot(dx, dy) >= slop) dragging = true;
                if (dragging) {
                    touched.moved = true;
                    touched.across = fromAcross + dx / Math.max(1, getWidth());
                    touched.down = fromDown + dy / Math.max(1, getHeight());
                    keepReachable(touched);
                    placeTag(touched);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (touched != null && !dragging && !pinched) {
                    performClick();
                    if (touched == place) host.editPlace();
                    else host.editName();
                }
                if (touched != null) describe(touched);
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    /** The tag under a point on the screen (the one in front first), or null. */
    private Tag tagAt(float x, float y) {
        Tag found = null;
        for (int i = 0; i < getChildCount(); i++) {
            Tag tag = getChildAt(i) == name.view ? name : getChildAt(i) == place.view ? place : null;
            if (tag != null && tag.shown && onTag(tag, x, y)) found = tag;
        }
        return found;
    }

    /** The shown tag whose middle is nearest a point, for a pinch that starts off both tags. */
    private Tag nearestTag(float x, float y) {
        Tag best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Tag tag : new Tag[] {name, place}) {
            if (!tag.shown || tag.view.getWidth() == 0) continue;
            double distance = Math.hypot(tag.across * getWidth() - x, tag.down * getHeight() - y);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = tag;
            }
        }
        return best;
    }

    /** True when a point on the screen is on a tag, as turned and sized (with a finger's slop). */
    private boolean onTag(Tag tag, float x, float y) {
        ImageView view = tag.view;
        if (view.getWidth() == 0) return false;
        float centerX = view.getX() + view.getWidth() / 2f;
        float centerY = view.getY() + view.getHeight() / 2f;
        double turn = Math.toRadians(-tag.turn);
        float along = (float) ((x - centerX) * Math.cos(turn) - (y - centerY) * Math.sin(turn)) / tag.scale;
        float across = (float) ((x - centerX) * Math.sin(turn) + (y - centerY) * Math.cos(turn)) / tag.scale;
        return Math.abs(along) <= view.getWidth() / 2f + slop && Math.abs(across) <= view.getHeight() / 2f + slop;
    }

    /**
     * A tag may go off any side of the screen, but an edge of it stays on to drag
     * it back by. Off far enough that its middle is past the side, it is left out
     * of the photo, and shows faded.
     */
    private void keepReachable(Tag tag) {
        if (getWidth() == 0 || getHeight() == 0) return;
        float halfWidth = tag.view.getWidth() * tag.scale / 2f;
        float halfHeight = tag.view.getHeight() * tag.scale / 2f;
        // A short tag keeps less of itself on at the top or bottom, so it can still go off there.
        float edgeUp = Math.min(edge, halfHeight * 0.6f);
        // At the sides, enough stays on to take hold of beside the phone's edge.
        float edgeSide = Math.min(edge, halfWidth * 0.6f);
        float x = tag.across * getWidth();
        float y = tag.down * getHeight();
        x = Math.max(edgeSide - halfWidth, Math.min(getWidth() - edgeSide + halfWidth, x));
        y = Math.max(edgeUp - halfHeight, Math.min(getHeight() - edgeUp + halfHeight, y));
        tag.across = x / getWidth();
        tag.down = y / getHeight();
    }

    /** Off the photo: its middle is past a side of the screen. */
    private static boolean offPhoto(Tag tag) {
        return tag.across < 0f || tag.across > 1f || tag.down < 0f || tag.down > 1f;
    }

    private void describe(Tag tag) {
        String off = offPhoto(tag) ? " It is off the photo; drag it back in to show it." : "";
        if (tag == name) {
            String words = nameText;
            tag.view.setContentDescription((words.isEmpty() ? "Your name tag. Tap to write your name."
                : words + " nutusuwis: " + words + " is my name. Tap to change it.") + off);
        } else {
            tag.view.setContentDescription((placeText.isEmpty() ? "Your place tag. Tap to write where you are."
                : placeText + " nutap: " + placeText + " is my current location. Tap to change it.") + off);
        }
    }

    private String nameText = "";
    private String placeText = "";

    /** The name tag for this name (blank lines to fill before one is written). */
    void setName(String words) {
        nameText = words == null ? "" : words;
        name.art = ArCards.nameTag(nameText);
        name.view.setImageBitmap(name.art);
        describe(name);
        requestLayout();
    }

    /** The place tag for this place; with none (off the map, nothing written), it doesn't show. */
    void setPlace(String words) {
        placeText = words == null ? "" : words.trim();
        place.shown = !placeText.isEmpty();
        place.view.setVisibility(place.shown ? VISIBLE : GONE);
        if (place.shown) {
            place.art = ArCards.placeTag(placeText);
            place.view.setImageBitmap(place.art);
            describe(place);
        }
        requestLayout();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        // About two thirds of the screen's width, but no wider than a name tag on a tablet.
        int tagWidth = Math.round(Math.min(width * 0.72f, 340 * getResources().getDisplayMetrics().density));
        name.view.getLayoutParams().width = tagWidth;
        place.view.getLayoutParams().width = tagWidth;
        restTags();
        post(() -> {
            name.view.requestLayout();
            place.view.requestLayout();
        });
        fitPreview();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        placeTag(name);
        placeTag(place);
    }

    private void placeTag(Tag tag) {
        ImageView view = tag.view;
        view.setX(tag.across * getWidth() - view.getWidth() / 2f);
        view.setY(tag.down * getHeight() - view.getHeight() / 2f);
        view.setScaleX(tag.scale);
        view.setScaleY(tag.scale);
        view.setRotation(tag.turn);
        view.setAlpha(offPhoto(tag) ? 0.45f : 1f);
        keepBackGestureOff();
    }

    /**
     * With gesture navigation, a swipe that starts at a side of the screen is Back, so a
     * tag left at the side couldn't be dragged in again (Back ended the selfie instead).
     * Where the tags are, the side swipe is theirs (Android 10 and later).
     */
    private void keepBackGestureOff() {
        if (android.os.Build.VERSION.SDK_INT < 29) return;
        java.util.List<android.graphics.Rect> rects = new java.util.ArrayList<>();
        for (Tag tag : new Tag[] {name, place}) {
            if (!tag.shown || tag.view.getWidth() == 0) continue;
            android.graphics.Rect rect = new android.graphics.Rect();
            tag.view.getHitRect(rect);
            rects.add(rect);
        }
        setSystemGestureExclusionRects(rects);
    }

    void start() {
        if (started) return;
        started = true;
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) { openCamera(); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) { fitPreview(); }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) { }
        });
        if (preview.isAvailable()) openCamera();
    }

    void stop() {
        started = false;
        closeCamera();
    }

    /** What the screen shows: the mirrored camera image with the tags on it (those not dragged off), front one last. */
    Bitmap capture() {
        Bitmap frame = preview.getBitmap();
        if (frame == null) return null;
        Bitmap photo = frame.copy(Bitmap.Config.ARGB_8888, true);
        frame.recycle();
        Canvas canvas = new Canvas(photo);
        float toPhoto = photo.getWidth() / (float) Math.max(1, getWidth());
        canvas.scale(toPhoto, toPhoto);
        drawTags(canvas);
        return photo;
    }

    /** The tags as they are on the screen, in this view's own pixels (those dragged off left out, the front one last). */
    private void drawTags(Canvas canvas) {
        for (int i = 0; i < getChildCount(); i++) {
            Tag tag = getChildAt(i) == name.view ? name : getChildAt(i) == place.view ? place : null;
            if (tag == null || !tag.shown || tag.art == null || tag.view.getWidth() == 0 || offPhoto(tag)) continue;
            // As on the screen: at its middle, turned and sized.
            float size = tag.view.getWidth() / (float) tag.art.getWidth() * tag.scale;
            android.graphics.Matrix where = new android.graphics.Matrix();
            where.setTranslate(-tag.art.getWidth() / 2f, -tag.art.getHeight() / 2f);
            where.postScale(size, size);
            where.postRotate(tag.turn);
            where.postTranslate(tag.view.getX() + tag.view.getWidth() / 2f, tag.view.getY() + tag.view.getHeight() / 2f);
            canvas.drawBitmap(tag.art, where, tagPaint);
        }
    }

    /** The front camera is on and its picture is on the screen, so a video can start. */
    boolean ready() {
        return started && session != null && preview.isAvailable() && getWidth() > 0;
    }

    /** Records what the screen shows, about 30 times a second, while a video is set (null to stop). */
    void setVideo(ArVideo next) {
        video = next;
        removeCallbacks(videoTick);
        if (next != null) {
            postOnAnimation(videoTick);
        } else if (videoFrame != null) {
            videoFrame.recycle();
            videoFrame = null;
        }
    }

    /** The mirrored camera image, the tags over it, the foot of the video and any story subtitle. */
    private void recordFrame() {
        ArVideo recording = video;
        if (recording == null || recording.failed()) return;
        recording.drawCanvas(canvas -> {
            if (videoFrame == null) videoFrame = Bitmap.createBitmap(recording.width, recording.height, Bitmap.Config.ARGB_8888);
            Bitmap frame = preview.getBitmap(videoFrame);
            canvas.drawColor(Color.BLACK);
            if (frame != null) canvas.drawBitmap(frame, 0f, 0f, null);
            canvas.save();
            canvas.scale(recording.width / (float) getWidth(), recording.height / (float) getHeight());
            drawTags(canvas);
            canvas.restore();
            canvas.drawBitmap(recording.credit, 0f, recording.height - recording.credit.getHeight(), null);
            ArStoryTrack captions = recording.captions;
            if (captions != null) {
                captions.drawCaption(canvas, recording.width, recording.height,
                    android.os.SystemClock.elapsedRealtime() - recording.startedAt, recording.captionFoot);
            }
        });
        postOnAnimation(videoTick);
    }

    // ---- Camera ----

    @SuppressLint("MissingPermission")
    private void openCamera() {
        if (!started || camera != null || !preview.isAvailable()) return;
        CameraManager manager = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
        try {
            String id = frontCameraId(manager);
            if (id == null) {
                host.failed("This device has no front camera for selfies.");
                return;
            }
            CameraCharacteristics characteristics = manager.getCameraCharacteristics(id);
            StreamConfigurationMap map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            previewSize = choosePreviewSize(map == null ? new Size[0] : map.getOutputSizes(SurfaceTexture.class));
            int[] focusModes = characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
            autoFocus = false;
            if (focusModes != null) for (int mode : focusModes) if (mode == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) autoFocus = true;
            cameraThread = new HandlerThread("ArSelfie");
            cameraThread.start();
            cameraHandler = new Handler(cameraThread.getLooper());
            manager.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice device) {
                    if (!started) {
                        device.close();
                        return;
                    }
                    camera = device;
                    openRetries = 0;
                    startPreview();
                }
                @Override public void onDisconnected(CameraDevice device) {
                    device.close();
                    camera = null;
                }
                @Override public void onError(CameraDevice device, int error) {
                    device.close();
                    camera = null;
                    // Just after AR the back camera may still be closing.
                    if (started && openRetries++ < 4) {
                        postDelayed(() -> {
                            closeCamera();
                            openCamera();
                        }, 400);
                        return;
                    }
                    post(() -> host.failed("The front camera is busy. Close other camera apps and try again."));
                }
            }, cameraHandler);
        } catch (Exception error) {
            host.failed("The front camera couldn't open. (" + error.getClass().getSimpleName() + ")");
        }
    }

    private void startPreview() {
        try {
            SurfaceTexture texture = preview.getSurfaceTexture();
            if (texture == null || camera == null) return;
            texture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            Surface surface = new Surface(texture);
            CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(surface);
            if (autoFocus) request.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            camera.createCaptureSession(Collections.singletonList(surface), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession configured) {
                    if (camera == null) return;
                    session = configured;
                    try {
                        session.setRepeatingRequest(request.build(), null, cameraHandler);
                    } catch (Exception error) {
                        post(() -> host.failed("The selfie camera couldn't start."));
                    }
                }
                @Override public void onConfigureFailed(CameraCaptureSession failed) {
                    post(() -> host.failed("The selfie camera couldn't start."));
                }
            }, cameraHandler);
            post(this::fitPreview);
        } catch (Exception error) {
            post(() -> host.failed("The selfie camera couldn't start."));
        }
    }

    private void closeCamera() {
        if (session != null) session.close();
        session = null;
        if (camera != null) camera.close();
        camera = null;
        if (cameraThread != null) cameraThread.quitSafely();
        cameraThread = null;
        cameraHandler = null;
    }

    private static String frontCameraId(CameraManager manager) throws Exception {
        for (String id : manager.getCameraIdList()) {
            Integer facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) return id;
        }
        return null;
    }

    /** The largest preview up to 1920 px long whose shape best fits the screen. */
    private Size choosePreviewSize(Size[] sizes) {
        float want = Math.max(getWidth(), getHeight()) / (float) Math.max(1, Math.min(getWidth(), getHeight()));
        Size best = null;
        float bestScore = Float.MAX_VALUE;
        for (Size size : sizes) {
            int longSide = Math.max(size.getWidth(), size.getHeight());
            if (longSide > 1920 || longSide < 640) continue;
            float shape = longSide / (float) Math.min(size.getWidth(), size.getHeight());
            float score = Math.abs(shape - want) * 4000 - longSide;
            if (score < bestScore) {
                bestScore = score;
                best = size;
            }
        }
        return best != null ? best : sizes.length > 0 ? sizes[0] : new Size(1280, 720);
    }

    /** Fills the screen with the preview, upright and unstretched, in portrait or landscape (as ArCameraField). */
    private void fitPreview() {
        if (previewSize == null || getWidth() == 0 || getHeight() == 0) return;
        float viewWidth = getWidth();
        float viewHeight = getHeight();
        float longSide = Math.max(previewSize.getWidth(), previewSize.getHeight());
        float shortSide = Math.min(previewSize.getWidth(), previewSize.getHeight());
        int rotation = getDisplay() == null ? Surface.ROTATION_0 : getDisplay().getRotation();
        boolean sideways = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270;
        float centerX = viewWidth / 2f;
        float centerY = viewHeight / 2f;
        android.graphics.Matrix matrix = new android.graphics.Matrix();
        float contentShape = sideways ? longSide / shortSide : shortSide / longSide;
        float viewShape = viewWidth / viewHeight;
        float cropAcross = contentShape > viewShape ? contentShape / viewShape : 1f;
        float cropUp = contentShape > viewShape ? 1f : viewShape / contentShape;
        if (sideways) {
            RectF viewRect = new RectF(0, 0, viewWidth, viewHeight);
            RectF bufferRect = new RectF(0, 0, shortSide, longSide);
            bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY());
            matrix.setRectToRect(viewRect, bufferRect, android.graphics.Matrix.ScaleToFit.FILL);
            float scale = Math.max(viewHeight / shortSide, viewWidth / longSide);
            matrix.postScale(scale, scale, centerX, centerY);
            matrix.postRotate(90 * (rotation - 2), centerX, centerY);
        } else {
            matrix.setScale(cropAcross, cropUp, centerX, centerY);
            if (rotation == Surface.ROTATION_180) matrix.postRotate(180, centerX, centerY);
        }
        preview.setTransform(matrix);
    }
}
