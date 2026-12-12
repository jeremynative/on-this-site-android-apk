package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.view.animation.PathInterpolator;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The loading screen's Long Island, drawn like the app page's own loading screen (web PR 1131):
 * the island from the map's land mask (res/raw/loading_island_path.txt, the page's
 * #loading-island-shape, viewBox 660 x 302) in pale green, filled from Brooklyn to Montauk as
 * {@link #setProgress} rises, with a soft gold leading edge and a slow sheen.
 */
final class LoadingIslandView extends View {
    private static final String LOG_TAG = "OnThisSite";
    private static final float VIEW_WIDTH = 660f;
    private static final float VIEW_HEIGHT = 302f;
    private static final long SHEEN_MS = 2600L;
    private static final int LAND = Color.rgb(0xd4, 0xe2, 0xd8);
    private static final int FILL_WEST = Color.rgb(0x24, 0x4c, 0x3c);
    private static final int FILL_EAST = Color.rgb(0x4f, 0x7f, 0x67);
    private static final int GOLD = 0xf2c446;

    private final Path island;
    private final Paint landPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PathInterpolator sheenEase = new PathInterpolator(0.45f, 0f, 0.3f, 1f);
    private final boolean sheenEnabled;
    private float progress;
    private boolean running;

    LoadingIslandView(Context context) {
        super(context);
        island = readIsland(context);
        landPaint.setColor(LAND);
        PorterDuffXfermode onLand = new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP);
        fillPaint.setXfermode(onLand);
        edgePaint.setXfermode(onLand);
        sheenPaint.setXfermode(onLand);
        edgePaint.setShader(new LinearGradient(0f, 0f, 25f, 0f,
            new int[] { GOLD, 0xf2000000 | GOLD, GOLD },
            new float[] { 0f, 0.84f, 1f },
            Shader.TileMode.CLAMP));
        sheenPaint.setShader(new LinearGradient(0f, 0f, 150f, 0f,
            new int[] { 0x00ffffff, 0x61ffffff, 0x00ffffff },
            new float[] { 0f, 0.5f, 1f },
            Shader.TileMode.CLAMP));
        // Reduced motion (animations off in Android's settings): no sheen, as the page does.
        sheenEnabled = Settings.Global.getFloat(context.getContentResolver(),
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** 0 to 1: how much of the island is filled. */
    void setProgress(float value) {
        float next = Math.max(0f, Math.min(1f, value));
        if (Math.abs(next - progress) < 0.0005f) return;
        progress = next;
        invalidate();
    }

    float getProgress() {
        return progress;
    }

    /** Starts or stops the sheen's frames (the cover calls this as it shows and closes). */
    void setRunning(boolean value) {
        if (running == value) return;
        running = value;
        if (running) postInvalidateOnAnimation();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // The page's .long-island-loader: min(440px, 80% of the width), at most 34% of the height.
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        float width = Math.min(440f * metrics.density, metrics.widthPixels * 0.8f);
        float height = width * VIEW_HEIGHT / VIEW_WIDTH;
        float maxHeight = metrics.heightPixels * 0.34f;
        if (height > maxHeight) {
            height = maxHeight;
            width = height * VIEW_WIDTH / VIEW_HEIGHT;
        }
        setMeasuredDimension(
            resolveSize(Math.round(width), widthMeasureSpec),
            resolveSize(Math.round(height), heightMeasureSpec)
        );
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0 || island == null) return;
        float scale = Math.min(width / VIEW_WIDTH, height / VIEW_HEIGHT);
        float left = (width - VIEW_WIDTH * scale) / 2f;
        float top = (height - VIEW_HEIGHT * scale) / 2f;
        // A layer, so the fill, edge and sheen land only on the island (SRC_ATOP) with smooth shores.
        int layer = canvas.saveLayer(0f, 0f, width, height, null);
        canvas.translate(left, top);
        canvas.scale(scale, scale);
        canvas.drawPath(island, landPaint);

        float east = VIEW_WIDTH * progress;
        if (east > 0.5f) {
            fillPaint.setShader(new LinearGradient(0f, 0f, east, 0f, FILL_WEST, FILL_EAST, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, east, VIEW_HEIGHT, fillPaint);
        }
        // The page's edge: 25 wide, from 21 west of the fill's end, fading as the island completes.
        edgePaint.setAlpha(Math.round(255f * (1f - progress * progress * progress)));
        canvas.save();
        canvas.translate(east - 21f, 0f);
        canvas.drawRect(0f, 0f, 25f, VIEW_HEIGHT, edgePaint);
        canvas.restore();

        if (sheenEnabled) {
            float phase = (System.currentTimeMillis() % SHEEN_MS) / (float) SHEEN_MS;
            canvas.save();
            canvas.translate(-150f + 810f * sheenEase.getInterpolation(phase), 0f);
            canvas.drawRect(0f, 0f, 150f, VIEW_HEIGHT, sheenPaint);
            canvas.restore();
        }
        canvas.restoreToCount(layer);
        if (running && sheenEnabled && isShown()) postInvalidateOnAnimation();
    }

    private static Path readIsland(Context context) {
        try (InputStream stream = context.getResources().openRawResource(R.raw.loading_island_path)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) > 0) bytes.write(buffer, 0, read);
            return parsePath(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException error) {
            Log.w(LOG_TAG, "Loading island could not be read.", error);
            return null;
        }
    }

    /** The island's path uses only M/m, L/l and Z/z (the web page's SVG path). */
    static Path parsePath(String data) {
        Path path = new Path();
        Matcher tokens = Pattern.compile("[MmLlZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)").matcher(data);
        char command = 'M';
        float x = 0f;
        float y = 0f;
        float startX = 0f;
        float startY = 0f;
        Float pending = null;
        boolean first = true;
        while (tokens.find()) {
            String token = tokens.group();
            char head = token.charAt(0);
            if (Character.isLetter(head)) {
                command = head;
                pending = null;
                if (command == 'Z' || command == 'z') {
                    path.close();
                    x = startX;
                    y = startY;
                }
                first = true;
                continue;
            }
            float value = Float.parseFloat(token);
            if (pending == null) {
                pending = value;
                continue;
            }
            float px = pending;
            float py = value;
            pending = null;
            boolean relative = Character.isLowerCase(command);
            float nx = relative ? x + px : px;
            float ny = relative ? y + py : py;
            if ((command == 'M' || command == 'm') && first) {
                path.moveTo(nx, ny);
                startX = nx;
                startY = ny;
                first = false;
                // Further pairs after a move are lines, as in SVG.
                command = relative ? 'l' : 'L';
            } else {
                path.lineTo(nx, ny);
            }
            x = nx;
            y = ny;
        }
        path.setFillType(Path.FillType.EVEN_ODD);
        return path;
    }
}
