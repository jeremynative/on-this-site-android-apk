package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * The look-this-way cue: soft gold chevrons at the side of the screen, drifting toward its edge,
 * with a short line under them ("Something to find this way", "Not explored yet"). It replaced the
 * "Turn around: <place> · 10 m" pill (Jeremy, 2026-12-12: "something that encourages looking in a
 * direction that someone hasn't moved in yet"). Draws nothing while hidden; touches pass through.
 */
final class ArLookCue extends View {
    private static final int GOLD = Color.rgb(242, 196, 70);
    private static final long DRIFT_MS = 1300;
    private static final float FADE_S = 0.3f;

    private final float density;
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint capsule = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();

    private int side;
    private int drawnSide = 1;
    private String caption = "";
    private float shown;
    private long lastFrame;

    ArLookCue(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeJoin(Paint.Join.ROUND);
        glow.setStrokeWidth(9 * density);
        glow.setColor(Color.BLACK);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeWidth(4.5f * density);
        line.setColor(GOLD);
        words.setColor(Color.WHITE);
        words.setTextSize(13 * context.getResources().getDisplayMetrics().scaledDensity);
        words.setTypeface(Typeface.DEFAULT_BOLD);
        capsule.setColor(Color.argb(160, 20, 26, 23));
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

    @Override
    protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        float seconds = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        float wanted = side != 0 ? 1f : 0f;
        shown += Math.signum(wanted - shown) * Math.min(Math.abs(wanted - shown), seconds / FADE_S);
        if (shown <= 0.001f && side == 0) {
            lastFrame = 0;
            return;
        }
        int width = getWidth();
        float unit = density;
        float edge = drawnSide > 0 ? width - 24 * unit : 24 * unit;
        float middle = getHeight() * 0.45f;
        float phase = (now % DRIFT_MS) / (float) DRIFT_MS;
        // Three chevrons, the outermost at the edge; each brightens as the drift passes it.
        for (int i = 0; i < 3; i++) {
            float place = (2 - i + phase) / 3f;  // 0 innermost .. 1 at the edge
            float x = edge - drawnSide * (1f - place) * 64 * unit;
            float bright = (float) Math.sin(Math.PI * Math.min(1f, place));
            int alpha = Math.round(255 * shown * (0.25f + 0.75f * bright));
            path.reset();
            path.moveTo(x - drawnSide * 9 * unit, middle - 16 * unit);
            path.lineTo(x + drawnSide * 7 * unit, middle);
            path.lineTo(x - drawnSide * 9 * unit, middle + 16 * unit);
            // A soft dark edge under the gold, so it shows on a white wall too.
            glow.setAlpha(Math.round(alpha * 0.3f));
            canvas.drawPath(path, glow);
            line.setAlpha(alpha);
            canvas.drawPath(path, line);
        }
        if (!caption.isEmpty()) {
            float textWidth = words.measureText(caption);
            float padX = 10 * unit;
            float top = middle + 28 * unit;
            float height = 26 * unit;
            float left = drawnSide > 0 ? width - 12 * unit - textWidth - 2 * padX : 12 * unit;
            box.set(left, top, left + textWidth + 2 * padX, top + height);
            capsule.setAlpha(Math.round(160 * shown));
            canvas.drawRoundRect(box, height / 2, height / 2, capsule);
            words.setAlpha(Math.round(255 * shown));
            Paint.FontMetrics metrics = words.getFontMetrics();
            canvas.drawText(caption, left + padX, top + height / 2 - (metrics.ascent + metrics.descent) / 2, words);
        }
        postInvalidateOnAnimation();
    }
}
