package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * The look-this-way cue: chevrons of the orbs' own soft blue light at the side of the screen,
 * drifting toward its edge, with a short line under them on a glowing blue pill ("Something to
 * find this way", "Not explored yet"). It replaced the "Turn around: <place> · 10 m" pill
 * (Jeremy, 2026-12-12: "something that encourages looking in a direction that someone hasn't
 * moved in yet"); first gold strokes, then the orbs' blue and blur (Jeremy: "more blue in color
 * like the orbs ... less 2D graphic like and more blurry, kind of like the same material as the
 * orbs"). The glow is drawn once into bitmaps (blurs drawn in software, so every phone shows
 * them). Draws nothing while hidden; touches pass through.
 */
final class ArLookCue extends View {
    // The orbs' blue (ArCards.layerColor); a deeper blue for the outer haze (so it shows on a
    // white wall), a pale blue core, and a deep blue under the words.
    private static final int ORB_BLUE = 0x4FA3D9;
    private static final int HAZE = 0x2E7BC4;
    private static final int CORE = 0xD6EEFF;
    private static final int DEEP = 0x1E5A8C;
    private static final long DRIFT_MS = 1300;
    // Slow in, quicker out (Jeremy, 2026-12-25: the arrows came "a little bit too sudden").
    private static final float FADE_IN_S = 1.4f;
    private static final float FADE_OUT_S = 0.5f;

    private final float density;
    private final float scaledDensity;
    private final Paint sprite = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap chevron;
    private Bitmap pill;
    private String pillCaption = "";

    private int side;
    private int drawnSide = 1;
    private String caption = "";
    private float shown;
    private long lastFrame;

    ArLookCue(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Which side to point to (-1 left, 1 right, 0 hide) and the line under the chevrons. UI thread. */
    void show(int towards, String line) {
        String text = line == null ? "" : line;
        if (towards == side && text.equals(caption)) return;
        side = towards;
        if (towards != 0) {
            drawnSide = towards;
            caption = text;
        }
        postInvalidateOnAnimation();
    }

    /** One chevron pointing right, of the orbs' light: a wide blue haze, a blue glow, a soft pale-blue core. */
    private Bitmap chevron() {
        float u = density;
        float pad = 24 * u;
        int w = Math.round(16 * u + 2 * pad);
        int h = Math.round(32 * u + 2 * pad);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Path path = new Path();
        path.moveTo(pad, pad);
        path.lineTo(pad + 16 * u, pad + 16 * u);
        path.lineTo(pad, pad + 32 * u);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        float[][] layers = {
            // stroke (dp), blur (dp), colour, alpha
            {18f, 12f, HAZE, 175f},
            {9f, 4.5f, ORB_BLUE, 240f},
            {3.6f, 1.8f, CORE, 255f},
        };
        for (float[] layer : layers) {
            paint.setStrokeWidth(layer[0] * u);
            paint.setMaskFilter(new BlurMaskFilter(layer[1] * u, BlurMaskFilter.Blur.NORMAL));
            paint.setColor(((int) layer[3] << 24) | ((int) layer[2] & 0xFFFFFF));
            canvas.drawPath(path, paint);
        }
        return bitmap;
    }

    /** The line under the chevrons on a pill of deep blue with soft edges, in a haze of the orbs' blue. */
    private Bitmap pill(String text) {
        float u = density;
        Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
        words.setColor(Color.WHITE);
        words.setTextSize(13 * scaledDensity);
        words.setTypeface(Typeface.DEFAULT_BOLD);
        words.setShadowLayer(3 * u, 0f, 0.5f * u, Color.argb(120, 0, 20, 40));
        float textWidth = words.measureText(text);
        float padX = 12 * u;
        float height = 28 * u;
        float halo = 16 * u;
        int w = Math.round(textWidth + 2 * padX + 2 * halo);
        int h = Math.round(height + 2 * halo);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        RectF box = new RectF(halo, halo, halo + textWidth + 2 * padX, halo + height);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setMaskFilter(new BlurMaskFilter(12 * u, BlurMaskFilter.Blur.NORMAL));
        glow.setColor((150 << 24) | ORB_BLUE);
        canvas.drawRoundRect(box, height / 2, height / 2, glow);
        glow.setMaskFilter(new BlurMaskFilter(6 * u, BlurMaskFilter.Blur.NORMAL));
        glow.setColor((215 << 24) | DEEP);
        canvas.drawRoundRect(box, height / 2, height / 2, glow);
        Paint.FontMetrics metrics = words.getFontMetrics();
        canvas.drawText(text, box.left + padX, box.centerY() - (metrics.ascent + metrics.descent) / 2, words);
        return bitmap;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        float seconds = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float wanted = side != 0 ? 1f : 0f;
        shown += Math.signum(wanted - shown) * Math.min(Math.abs(wanted - shown), seconds / (wanted > shown ? FADE_IN_S : FADE_OUT_S));
        if (shown <= 0.001f && side == 0) {
            lastFrame = 0;
            return;
        }
        if (chevron == null) chevron = chevron();
        int width = getWidth();
        float unit = density;
        float edge = drawnSide > 0 ? width - 24 * unit : 24 * unit;
        float middle = getHeight() * 0.45f;
        float phase = (now % DRIFT_MS) / (float) DRIFT_MS;
        // Three chevrons, the outermost at the edge; each brightens as the drift passes it.
        float half = chevron.getWidth() / 2f;
        for (int i = 0; i < 3; i++) {
            float place = (2 - i + phase) / 3f;  // 0 innermost .. 1 at the edge
            float x = edge - drawnSide * (1f - place) * 64 * unit;
            float bright = (float) Math.sin(Math.PI * Math.min(1f, place));
            sprite.setAlpha(Math.round(255 * shown * (0.3f + 0.7f * bright)));
            canvas.save();
            canvas.translate(x, middle);
            if (drawnSide < 0) canvas.scale(-1f, 1f);
            canvas.drawBitmap(chevron, -half, -chevron.getHeight() / 2f, sprite);
            canvas.restore();
        }
        if (!caption.isEmpty()) {
            if (pill == null || !caption.equals(pillCaption)) {
                pill = pill(caption);
                pillCaption = caption;
            }
            float halo = 16 * unit;
            float left = drawnSide > 0 ? width - 12 * unit - pill.getWidth() + halo : 12 * unit - halo;
            sprite.setAlpha(Math.round(255 * shown));
            canvas.drawBitmap(pill, left, middle + 28 * unit - halo, sprite);
        }
        postInvalidateOnAnimation();
    }
}
