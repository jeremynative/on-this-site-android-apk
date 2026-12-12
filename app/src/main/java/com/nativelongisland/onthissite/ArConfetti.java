package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Confetti for finding every bubble (ArActivity.celebrate): pieces in the map's colours burst up
 * from the bottom corners, then flutter down across the view, turning as they fall. About four
 * seconds, then the view draws nothing. In its shells form (finding a shell midden,
 * ArActivity.middenFound) the pieces are little shells instead: scallop fans in tan and orange,
 * white and grey clams, and open quahogs with their purple edge.
 */
final class ArConfetti extends View {
    // The map's gold, the Shinnecock yellow, red, white, the orbs' blue, green and the Matinecock purple.
    private static final int[] COLOURS = {
        Color.rgb(242, 196, 70), Color.rgb(255, 217, 61), Color.rgb(204, 0, 0), Color.WHITE,
        Color.rgb(74, 163, 255), Color.rgb(46, 160, 100), Color.rgb(181, 44, 191),
    };
    // Scallop tan and orange, shell white, cream, grey, and the quahog's purple.
    private static final int[] SHELLS = {
        Color.rgb(214, 160, 104), Color.rgb(196, 128, 78), Color.rgb(242, 239, 232), Color.rgb(228, 218, 196),
        Color.rgb(190, 184, 172), Color.rgb(122, 64, 140),
    };
    private static final int PIECES = 150;
    private static final long LAST_MS = 4500;

    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shape = new RectF();
    private final float[] x = new float[PIECES];
    private final float[] y = new float[PIECES];
    private final float[] vx = new float[PIECES];
    private final float[] vy = new float[PIECES];
    private final float[] spin = new float[PIECES];
    private final float[] turn = new float[PIECES];
    private final float[] size = new float[PIECES];
    private final float[] sway = new float[PIECES];
    private final int[] colour = new int[PIECES];
    private final boolean[] round = new boolean[PIECES];
    private long startedAt;
    private long lastAt;
    private boolean running;
    private final boolean shells;
    private final android.graphics.Path fan = new android.graphics.Path();
    private final Paint rib = new Paint(Paint.ANTI_ALIAS_FLAG);

    ArConfetti(Context context) {
        this(context, false);
    }

    ArConfetti(Context context, boolean shells) {
        super(context);
        this.shells = shells;
        setClickable(false);
        rib.setStyle(Paint.Style.STROKE);
    }

    void start() {
        running = true;
        startedAt = 0;
        postInvalidateOnAnimation();
    }

    void stop() {
        running = false;
        invalidate();
    }

    private void seed(int width, int height) {
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < PIECES; i++) {
            // Two thirds burst up from the bottom corners; the rest drift down from the top.
            boolean burst = i % 3 != 0;
            boolean left = i % 2 == 0;
            if (burst) {
                x[i] = left ? width * 0.05f : width * 0.95f;
                y[i] = height * 0.95f;
                float angle = (float) Math.toRadians(left ? 60 + 25 * random.nextFloat() : 95 + 25 * random.nextFloat());
                float speed = height * (1.1f + 0.6f * random.nextFloat());
                vx[i] = (float) Math.cos(angle) * speed;
                vy[i] = -(float) Math.sin(angle) * speed;
            } else {
                x[i] = width * random.nextFloat();
                y[i] = -height * 0.5f * random.nextFloat();
                vx[i] = (random.nextFloat() - 0.5f) * 80f * density;
                vy[i] = (120f + 80f * random.nextFloat()) * density;
            }
            spin[i] = (random.nextFloat() - 0.5f) * 720f;
            turn[i] = 360f * random.nextFloat();
            size[i] = (5f + 5f * random.nextFloat()) * density;
            sway[i] = random.nextFloat() * 6.28f;
            colour[i] = shells ? SHELLS[random.nextInt(SHELLS.length)] : COLOURS[random.nextInt(COLOURS.length)];
            round[i] = random.nextInt(shells ? 3 : 4) == 0;
            if (shells) size[i] *= 1.6f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!running) return;
        int width = getWidth();
        int height = getHeight();
        if (width == 0 || height == 0) {
            postInvalidateOnAnimation();
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (startedAt == 0) {
            startedAt = now;
            lastAt = now;
            seed(width, height);
        }
        float seconds = Math.min(0.05f, (now - lastAt) / 1000f);
        lastAt = now;
        long age = now - startedAt;
        float density = getResources().getDisplayMetrics().density;
        float gravity = height * 1.4f;
        float fall = 170f * density;
        float fade = age < LAST_MS - 800 ? 1f : Math.max(0f, (LAST_MS - age) / 800f);
        boolean any = false;
        for (int i = 0; i < PIECES; i++) {
            vy[i] = Math.min(fall, vy[i] + gravity * seconds);
            // Air slows the burst sideways; falling, each piece swings side to side.
            vx[i] *= (float) Math.pow(0.35, seconds);
            x[i] += (vx[i] + (float) Math.sin(age / 260.0 + sway[i]) * 40f * density) * seconds;
            y[i] += vy[i] * seconds;
            turn[i] += spin[i] * seconds;
            if (y[i] > height + size[i] * 2) continue;
            any = true;
            paint.setColor(colour[i]);
            paint.setAlpha(Math.round(255 * fade));
            canvas.save();
            canvas.translate(x[i], y[i]);
            canvas.rotate(turn[i]);
            // Seen edge-on as it tumbles: the piece narrows and widens.
            float across = size[i] * (0.35f + 0.65f * Math.abs((float) Math.cos(Math.toRadians(turn[i] * 1.7f))));
            if (shells) {
                drawShell(canvas, i, across, fade);
            } else if (round[i]) {
                canvas.drawCircle(0f, 0f, size[i] * 0.45f, paint);
            } else {
                shape.set(-across / 2f, -size[i] * 0.35f, across / 2f, size[i] * 0.35f);
                canvas.drawRect(shape, paint);
            }
            canvas.restore();
        }
        if (any && age < LAST_MS) {
            postInvalidateOnAnimation();
        } else {
            running = false;
        }
    }

    /** A little shell: an open quahog (white, its purple lip) for the round pieces, else a ribbed scallop fan. */
    private void drawShell(Canvas canvas, int i, float across, float fade) {
        float r = size[i] * 0.5f;
        float squeeze = across / size[i];
        canvas.scale(squeeze, 1f);
        int alpha = Math.round(255 * fade);
        if (round[i]) {
            paint.setColor(Color.rgb(122, 64, 140));
            paint.setAlpha(alpha);
            shape.set(-r, -r * 0.82f, r, r * 0.82f);
            canvas.drawOval(shape, paint);
            paint.setColor(Color.rgb(244, 241, 234));
            paint.setAlpha(alpha);
            shape.set(-r * 0.78f, -r * 0.62f, r * 0.78f, r * 0.62f);
            canvas.drawOval(shape, paint);
            return;
        }
        fan.reset();
        fan.moveTo(0f, r * 0.55f);
        shape.set(-r, -r * 1.05f, r, r * 0.95f);
        fan.arcTo(shape, 200f, 140f);
        fan.close();
        paint.setAlpha(alpha);
        canvas.drawPath(fan, paint);
        rib.setColor(Color.argb(Math.round(110 * fade), 90, 60, 40));
        rib.setStrokeWidth(Math.max(1f, r * 0.08f));
        for (int k = -2; k <= 2; k++) {
            double a = Math.toRadians(-90 + k * 22);
            canvas.drawLine(0f, r * 0.55f, (float) Math.cos(a) * r * 0.95f, r * 0.55f + (float) Math.sin(a) * r * 1.4f, rib);
        }
    }
}
