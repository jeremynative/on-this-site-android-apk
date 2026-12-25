package com.nativelongisland.onthissite;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import java.util.Arrays;

/**
 * The beads that were in the little wigwam, every one, hung over the message about them on strings from the top of the
 * screen (Jeremy, 2026-12-24: "a neat assortment of the beads on a string, so it can actually show all 10 purple and 42
 * white ... hanging from top to bottom on their individual strands"): as few strands as the room allows, the purple ones
 * spread evenly along each. They come down, swing a little and hang still. The website hangs the same (strands and hang in
 * its assets/js/object-viewer.js).
 */
final class ArBeadStrands extends View {
    // A bead's length to its width, and how far apart the strands hang, in a bead's lengths.
    private static final float LONG = 1.42f;
    private static final float APART = 1.5f;
    private static final int KINDS = 5;

    private final int all;
    private final int purple;
    private final float dp;
    // The strings begin at the top edge; the beads lie under this (the camera's hole in the screen).
    private final float clear;
    private final Paint string = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smooth = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[][] pictures = new Bitmap[2][KINDS];
    private boolean[][] strands;
    private int longest;
    private float bead;
    private long since;

    ArBeadStrands(Context context, int all, int purple, float clear) {
        super(context);
        this.all = all;
        this.purple = purple;
        this.clear = clear;
        dp = context.getResources().getDisplayMetrics().density;
        string.setColor(Color.rgb(217, 199, 160));
        string.setStrokeWidth(1.6f * dp);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** As equal as can be, what is left over going to the middle ones, the same on both sides where that is possible. */
    private static int[] shares(int all, int among) {
        int[] each = new int[among];
        Arrays.fill(each, all / among);
        Integer[] order = new Integer[among];
        for (int i = 0; i < among; i++) order[i] = i;
        float middle = (among - 1) / 2f;
        boolean pairs = all % among % 2 == 0;
        Arrays.sort(order, (a, b) -> Float.compare(pairs && a == middle ? among : Math.abs(a - middle), pairs && b == middle ? among : Math.abs(b - middle)));
        for (int i = 0; i < all % among; i++) each[order[i]]++;
        return each;
    }

    @Override
    protected void onSizeChanged(int wide, int high, int oldWide, int oldHigh) {
        int many = 3;
        bead = 0f;
        for (int n = 3; n <= 24; n++) {
            float fits = Math.min((high - clear - 14f * dp) / ((all + n - 1) / n + 1), Math.min(26f * dp, wide / (float) n / APART));
            if (bead == 0f || fits > bead + 0.2f * dp) {
                many = n;
                bead = fits;
            }
            if (fits >= 17f * dp) break;
        }
        int[] beads = shares(all, many);
        int[] dark = shares(purple, many);
        strands = new boolean[many][];
        longest = 0;
        for (int i = 0; i < many; i++) {
            strands[i] = new boolean[beads[i]];
            longest = Math.max(longest, beads[i]);
            for (int j = 0; j < dark[i]; j++) strands[i][(int) ((j + (i % 2 == 1 ? 0.75f : 0.25f)) * beads[i] / dark[i])] = true;
        }
        for (int kind = 0; kind < KINDS && bead >= 2f; kind++) {
            pictures[0][kind] = picture(false, kind);
            pictures[1][kind] = picture(true, kind);
        }
    }

    /** One bead: a short tube of shell, its string through it from top to bottom. */
    private Bitmap picture(boolean dark, int kind) {
        float wide = bead / LONG;
        Bitmap bitmap = Bitmap.createBitmap((int) Math.ceil(wide), (int) Math.ceil(bead), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Path tube = new Path();
        tube.addRoundRect(new RectF(0f, bead * 0.02f, wide, bead * 0.98f), bead * 0.11f, bead * 0.11f, Path.Direction.CW);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(0f, 0f, wide, 0f,
            dark ? new int[] {0xFF24103A, 0xFF5B2F86, 0xFFA279CF, 0xFF6A3B98, 0xFF3F1F63, 0xFF1E0C31}
                : new int[] {0xFFA89C8A, 0xFFECE3D3, 0xFFFFFEFA, 0xFFF5EEE1, 0xFFD6CAB7, 0xFF9D917F},
            new float[] {0f, 0.16f, 0.34f, 0.56f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(tube, paint);
        paint.setShader(null);
        canvas.clipPath(tube);
        // The shell's own lines, a little different from bead to bead.
        paint.setStyle(Paint.Style.STROKE);
        float lean = bead * 0.09f * (float) Math.sin(kind * 1.9 + 0.7);
        for (int n = 0; n < 4; n++) {
            float y = bead * (0.14f + 0.21f * n + 0.05f * (float) Math.sin(kind * 2.7 + n * 4.1));
            boolean strong = (n + kind) % 3 == 0;
            paint.setColor(dark ? strong ? Color.argb(87, 20, 6, 34) : Color.argb(51, 226, 204, 246)
                : strong ? Color.argb(153, 255, 255, 255) : Color.argb(51, 150, 132, 104));
            paint.setStrokeWidth(bead * (0.03f + 0.025f * ((n + kind) % 2)));
            Path line = new Path();
            line.moveTo(0f, y - lean);
            line.quadTo(wide / 2f, y + bead * 0.05f, wide, y + lean);
            canvas.drawPath(line, paint);
        }
        // Darker where it ends.
        paint.setStyle(Paint.Style.FILL);
        int none = Color.argb(0, 20, 10, 26);
        paint.setShader(new LinearGradient(0f, 0f, 0f, bead * 0.13f, Color.argb(77, 20, 10, 26), none, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, wide, bead, paint);
        paint.setShader(new LinearGradient(0f, bead, 0f, bead * 0.84f, Color.argb(107, 20, 10, 26), none, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, wide, bead, paint);
        return bitmap;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (strands == null || pictures[0][0] == null) return;
        if (since == 0L) since = SystemClock.uptimeMillis();
        float time = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled() ? (SystemClock.uptimeMillis() - since) / 1000f : 99f;
        float middle = (strands.length - 1) / 2f;
        float first = getHeight() - 12f * dp - longest * bead;
        for (int i = 0; i < strands.length; i++) {
            float left = 1f - Math.max(0f, Math.min(1f, (time - 0.07f * Math.abs(i - middle)) / 0.9f));
            float top = first - (getHeight() + bead) * left * left * left;
            float foot = top + strands[i].length * bead;
            canvas.save();
            canvas.translate(getWidth() / 2f + (i - middle) * bead * APART, 0f);
            canvas.rotate((float) Math.toDegrees(0.045 * Math.sin(time * 2.3 + i * 0.8) * Math.exp(-time * 0.8)));
            canvas.drawLine(0f, -20f * dp, 0f, foot + 8f * dp, string);
            canvas.drawCircle(0f, foot + 3f * dp, 2.6f * dp, string);
            for (int k = 0; k < strands[i].length; k++) {
                canvas.drawBitmap(pictures[strands[i][k] ? 1 : 0][(k * 3 + i) % KINDS], -bead / LONG / 2f, top + k * bead, smooth);
            }
            canvas.restore();
        }
        if (time < 6f) postInvalidateOnAnimation();
    }
}
