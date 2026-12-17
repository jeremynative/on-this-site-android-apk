package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import java.util.Random;

/**
 * The wigwam's grass covering (Jeremy, 2026-12-16, shown bark and grass side by side: "i like b").
 *
 * M. R. Harrington, An Ancient Village Site of the Shinnecock Indians (1924), p. 249: the frame of
 * bent poles "was thatched with a species of grass ... put on in overlapping rows, and sewed fast to
 * the strips". His fig. 16 is the museum's model that William Orchard made as Wickham Cuffee taught
 * him: no poles show outside, and each row hangs over the one below.
 *
 * Nothing but grass round the smoke hole. Harrington was told its edge was plastered with clay so
 * that the thatch would not catch fire, and it was modelled as a ring of clay at first. Jeremy
 * (2026-12-16): "no wigwams have a weird brown ring in the chimney top". Orchard's model and the
 * photograph of the house built in Southampton in 1890 show none: the last row of grass simply ends
 * there, its stalks loose and uneven.
 *
 * The website's and the headset map's wigwam are covered the same way (scripts/quest/thatch.py in
 * the web repository): change both together. It lies on the wigwam's own dome (ArWigwam.dome).
 */
final class ArThatch {
    private ArThatch() {}

    // Rows of grass up to the door's top, and from there to the smoke hole.
    private static final int BESIDE = 4;
    private static final int OVER = 4;
    // How far a row's ends stand off the wall, over the row below (metres): at the ground, and at the top.
    private static final float OUT_LOW = 0.14f;
    private static final float OUT_HIGH = 0.06f;
    // Metres of wall to the picture's width.
    private static final float TILE = 1.5f;
    // The picture, from its top: a row from its top to its ends, loose grass, and the dark under a row.
    private static final float ROW_TOP = 0.004f;
    private static final float ROW_ENDS = 0.6f;
    private static final float LOOSE_TOP = 0.63f;
    private static final float LOOSE_ENDS = 0.925f;
    private static final float BUTT_FRONT = 0.95f;
    private static final float BUTT_BACK = 0.993f;
    // How many loose bundles the picture has side by side, and how far the covering has climbed
    // above the frame's dome by the smoke hole (metres).
    private static final int BUNDLES = 5;
    private static final float CROWN = 0.3f;
    // Where in the picture a row comes out of the shade of the one above it.
    private static final float LIT = 0.31f;
    // And where the grass folded in at the smoke hole begins: in the shade, dark from the smoke, light by the sky.
    private static final float SMOKED = 0.14f;
    // How far the last row's ends reach over the smoke hole (phi, from the rim), and how far up they stand (metres).
    private static final float LIP_OVER = 0.058f;
    private static final float LIP_UP = 0.05f;
    // Down a row, from its top to its ends, and how far it has come off the wall by there (of the most).
    private static final float[] DOWN = {0f, 0.22f, 0.5f, 0.8f, 1f};
    private static final float[] STAND = {0f, 0.3f, 0.62f, 0.9f, 1f};

    // ---- The rows ----

    /**
     * A point on the covering at angle theta round from the door and phi up, out metres off the
     * frame. Over the door it rises above the frame's dome, more the nearer the smoke hole: the
     * dome is nearly level up there, and rows lying on it were seen edge on, as thin wavy lips
     * (Jeremy, 2026-12-16: "roof looks kinda weird from outside"). In Orchard's model the thatch
     * goes on climbing to the hole.
     */
    private static float[] cover(float theta, float phi, float out) {
        float door = ArWigwam.phiAt(ArWigwam.DOOR_TOP);
        float t = (phi - door) / (ArWigwam.phiRim() - door);
        float[] p = ArWigwam.dome(theta, phi, -out, 1f - 0.75f * Math.max(0f, Math.min(1f, t)));
        if (t > 0f) p[1] += CROWN * (float) Math.pow(t, 1.6);
        return p;
    }

    /** The way the covering faces there, and up a little more the farther its row stands off (lift). */
    private static float[] faces(float theta, float phi, float out, float lift) {
        float e = 0.02f;
        float[] left = cover(theta - e, phi, out);
        float[] right = cover(theta + e, phi, out);
        float[] below = cover(theta, Math.max(0f, phi - e), out);
        float[] above = cover(theta, phi + e, out);
        float ax = right[0] - left[0];
        float ay = right[1] - left[1];
        float az = right[2] - left[2];
        float bx = above[0] - below[0];
        float by = above[1] - below[1];
        float bz = above[2] - below[2];
        float[] n = normal(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx);
        return normal(n[0], n[1] + lift, n[2]);
    }

    /** The rows of grass, from the ground to the smoke hole, the lower four open at the door. */
    static void rows(ArWigwam.Builder b) {
        Random random = new Random(1902);
        float door = ArWigwam.doorAngle();
        float doorTop = ArWigwam.phiAt(ArWigwam.DOOR_TOP);
        float rim = ArWigwam.phiRim();
        int count = BESIDE + OVER;
        float[] ends = new float[count + 1];
        for (int i = 0; i < BESIDE; i++) ends[i] = doorTop * i / BESIDE;
        // Over the door, even courses measured along the roof's slope.
        float[] along = new float[81];
        for (int i = 1; i < along.length; i++) {
            along[i] = along[i - 1] + distance(cover(1.6f, doorTop + (rim - doorTop) * (i - 1) / 80f, 0f), cover(1.6f, doorTop + (rim - doorTop) * i / 80f, 0f));
        }
        for (int i = 0, at = 0; i <= OVER; i++) {
            while (at < 80 && along[at] < along[80] * i / OVER) at++;
            ends[BESIDE + i] = doorTop + (rim - doorTop) * at / 80f;
        }
        for (int r = 0; r < count; r++) {
            boolean beside = r < BESIDE;
            float low = ends[r];
            float high = ends[r + 1] + (r < count - 1 ? 0.035f : 0.01f);
            float hang = r == 0 ? 0f : 0.055f;
            float off = OUT_LOW + (OUT_HIGH - OUT_LOW) * r / (count - 1);
            float first = beside ? door : 0f;
            float last = beside ? (float) (2 * Math.PI) - door : (float) (2 * Math.PI);
            int columns = beside ? 88 : 96 - 10 * (r - BESIDE);
            row(b, random, r, beside, low, high, hang, off, first, last, columns);
        }
        crown(b, random);
    }

    private static void row(ArWigwam.Builder b, Random random, int r, boolean beside, float low, float high, float hang,
                            float off, float first, float last, int columns) {
        // Every hand's breadth of a row hangs and stands off a little differently; a whole row meets
        // itself again. Only a little: the stalks' own ends make the edge ragged.
        float[] thick = uneven(random, columns + 1, 0.007f, !beside);
        float[] drop = uneven(random, columns + 1, beside ? 0.009f : 0.006f, !beside);
        float start = random.nextFloat();
        float middle = (low + high) / 2;
        float[] around = new float[columns + 1];
        float[] before = cover(first, middle, 0f);
        for (int c = 1; c <= columns; c++) {
            float[] here = cover(first + (last - first) * c / columns, middle, 0f);
            around[c] = around[c - 1] + distance(before, here) / TILE;
            before = here;
        }
        if (!beside) {
            // A whole number of pictures round, so that it meets itself.
            float whole = Math.max(1, Math.round(around[columns])) / around[columns];
            for (int c = 0; c <= columns; c++) around[c] *= whole;
        }
        int rows = DOWN.length;
        int from = b.count();
        // Nothing lies over the last row, so its top is not in the shade.
        float shaded = r == BESIDE + OVER - 1 ? LIT : ROW_TOP;
        for (int s = 0; s < rows; s++) {
            for (int c = 0; c <= columns; c++) {
                float theta = first + (last - first) * c / columns;
                float phi = hangs(DOWN[s], r, low, high, hang, drop[c]);
                float out = off(DOWN[s], off) + thick[c] * DOWN[s];
                float[] p = cover(theta, phi, out);
                if (r == 0 && s == rows - 1) p[1] = -0.03f;
                float[] n = faces(theta, phi, out, 0.2f);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], start + around[c], shaded + (ROW_ENDS - shaded) * DOWN[s]);
            }
        }
        sheet(b, from, rows, columns + 1);
        // The thick of the row seen from below: the stalks' cut ends, lit at the front and dark back at the wall.
        from = b.count();
        for (int s = 0; s < 3; s++) {
            for (int c = 0; c <= columns; c++) {
                float theta = first + (last - first) * c / columns;
                float phi = hangs(0.87f, r, low, high, hang, drop[c]) + 0.006f * s;
                float out = (off(0.87f, off) + thick[c] * 0.87f - 0.014f) * (1f - s * 0.5f) - 0.01f * s;
                float[] p = cover(theta, phi, out);
                if (r == 0) p[1] = Math.max(p[1], 0.004f);
                float[] n = faces(theta, phi, out, -1.1f);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], start + around[c], BUTT_FRONT + (BUTT_BACK - BUTT_FRONT) * s / 2f);
            }
        }
        sheet(b, from, 3, columns + 1);
        if (beside) {
            cut(b, r, low, high, hang, off, first, thick[0], drop[0], start, -1f);
            cut(b, r, low, high, hang, off, last, thick[columns], drop[columns], start, 1f);
        }
        int loose = (int) (columns * 0.7f);
        for (int k = 0; k < loose; k++) tuft(b, random, r, beside, low, high, hang, off, first, last);
    }

    /** The cut side of a row at the door, back to the wall, facing the doorway (side: which way along x). */
    private static void cut(ArWigwam.Builder b, int r, float low, float high, float hang, float off, float theta,
                            float thick, float drop, float start, float side) {
        int rows = DOWN.length;
        int from = b.count();
        float[] n = normal(side, 0.1f, 0.4f);
        for (int s = 0; s < rows; s++) {
            for (int k = 0; k < 4; k++) {
                float over = k / 3f;
                float[] p = cover(theta, hangs(DOWN[s], r, low, high, hang, drop), (off(DOWN[s], off) + thick * DOWN[s]) * (1f - over) - 0.03f * over);
                if (r == 0 && s == rows - 1) p[1] = -0.03f;
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], start + over * 0.08f, ROW_TOP + (ROW_ENDS * 0.78f - ROW_TOP) * DOWN[s]);
            }
        }
        sheet(b, from, rows, 4);
    }

    /** A loose bundle of grass lying over a row: one of the picture's bundles, whole, so it has no cut sides. */
    private static void tuft(ArWigwam.Builder b, Random random, int r, boolean beside, float low, float high, float hang,
                             float off, float first, float last) {
        float wide = between(random, 0.24f, 0.4f);
        float at = between(random, first, last);
        float middle = (low + high) / 2;
        float girth = distance(cover(at + 0.01f, middle, 0f), cover(at - 0.01f, middle, 0f)) / 0.02f;
        float half = wide / girth / 2;
        if (beside) {
            at = Math.max(first + half * 0.8f, Math.min(last - half * 0.8f, at));
        } else if (r == BESIDE) {
            // Fewer over the doorway, where they hang in the way.
            float fromDoor = at > Math.PI ? (float) (2 * Math.PI) - at : at;
            if (fromDoor < ArWigwam.doorAngle() + half && random.nextFloat() < 0.4f) return;
        }
        float lean = (float) random.nextGaussian() * 0.05f;
        float away = between(random, 0.006f, 0.02f);
        float top = between(random, 0.02f, 0.25f);
        float tip = 1f + (r == 0 ? 0f : between(random, -0.05f, 0.07f));
        int bundle = random.nextInt(BUNDLES);
        float[] lifts = {0.1f, 0.8f, 1.2f};
        int from = b.count();
        for (int s = 0; s < 3; s++) {
            float down = s / 2f;
            float along = top + (tip - top) * down;
            float out = off(Math.min(1f, along), off) + away * lifts[s];
            float phi = hangs(along, r, low, high, hang, 0f);
            for (int c = 0; c < 3; c++) {
                float across = (c - 1) * half;
                float theta = at + across + lean * down / girth;
                float[] p = cover(theta, phi, out);
                if (r == 0 && s == 2) p[1] = Math.max(p[1] - 0.02f, -0.03f);
                float[] n = faces(theta, phi, out, 0.22f);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], (bundle + 0.03f + 0.94f * c / 2f) / BUNDLES, LOOSE_TOP + (LOOSE_ENDS - LOOSE_TOP) * down);
            }
        }
        sheet(b, from, 3, 3);
    }

    /** How far a row stands off the wall part of the way down it. */
    private static float off(float along, float off) {
        int s = 0;
        while (s < DOWN.length - 2 && along > DOWN[s + 1]) s++;
        float t = (along - DOWN[s]) / (DOWN[s + 1] - DOWN[s]);
        return 0.012f + (off - 0.012f) * (STAND[s] + (STAND[s + 1] - STAND[s]) * t);
    }

    /** How far up the dome a row is, part of the way down it (1 at its ends). */
    private static float hangs(float along, int r, float low, float high, float hang, float drop) {
        float bottom = low - hang - (r == 0 ? 0f : drop);
        return Math.max(0f, high + (bottom - high) * along);
    }

    private static float[] uneven(Random random, int count, float size, boolean meets) {
        float[] rough = new float[count];
        for (int i = 0; i < count; i++) rough[i] = (float) random.nextGaussian() * size;
        float[] soft = new float[count];
        for (int i = 0; i < count; i++) soft[i] = (rough[(i + count - 1) % count] + 2 * rough[i] + rough[(i + 1) % count]) / 2.6f;
        if (meets) soft[count - 1] = soft[0];
        return soft;
    }

    /** Joins the last rows by columns vertices, from the one numbered first, into a sheet. */
    private static void sheet(ArWigwam.Builder b, int first, int rows, int columns) {
        for (int r = 0; r < rows - 1; r++) {
            for (int c = 0; c < columns - 1; c++) {
                int a = first + r * columns + c;
                int d = a + columns;
                b.triangle(a, d, d + 1);
                b.triangle(a, d + 1, a + 1);
            }
        }
    }

    // The grass folded in at the smoke hole, from inside up: how far up the frame (phi, from the rim), and how
    // far in from it. The poles end at the rim and the top hoop lies a little below it: the grass begins inside
    // the hoop and lies over the poles at once, so that they pass under the hoop and are gone.
    private static final float[][] FOLDED = {{-0.121f, 0.13f}, {-0.108f, 0.168f}, {-0.06f, 0.18f}, {-0.025f, 0.19f}, {0.004f, 0.188f}};
    // Then over the edge: how far up the covering, and how far out from it.
    private static final float[][] EDGE = {{0f, -0.3f}, {0.012f, -0.15f}, {0.032f, -0.035f}};

    /**
     * The smoke hole's edge: grass alone. The last row's grass is folded in over the frame's top hoop
     * and the poles' ends, stands up round the hole, and ends in loose stalks of every length, as on
     * Orchard's model and the house of 1890.
     */
    private static void crown(ArWigwam.Builder b, Random random) {
        int columns = 72;
        float rim = ArWigwam.phiRim();
        float[] over = uneven(random, columns + 1, 0.009f, true);
        float[] up = uneven(random, columns + 1, 0.012f, true);
        int rows = FOLDED.length + EDGE.length + 1;
        float[][][] at = new float[rows][columns + 1][];
        float[] along = new float[rows];
        for (int r = 0; r < rows; r++) {
            float[] rough = uneven(random, columns + 1, r < FOLDED.length ? 0.004f : 0.008f, true);
            for (int c = 0; c <= columns; c++) {
                float theta = (float) (2 * Math.PI * c / columns);
                if (r < FOLDED.length) {
                    at[r][c] = ArWigwam.dome(theta, rim + FOLDED[r][0], FOLDED[r][1] + (r == 0 ? 0f : Math.abs(rough[c])));
                } else if (r < rows - 1) {
                    float[] edge = EDGE[r - FOLDED.length];
                    at[r][c] = cover(theta, rim + edge[0], edge[1] + rough[c]);
                } else {
                    at[r][c] = cover(theta, rim + LIP_OVER + over[c], LIP_UP + up[c]);
                }
                if (r > 0) along[r] += distance(at[r - 1][c], at[r][c]) / (columns + 1);
            }
            if (r > 0) along[r] += along[r - 1];
        }
        float round = 3f / columns;     // three of the picture's widths round the hole
        int from = b.count();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c <= columns; c++) {
                float[] left = at[r][(c + columns - 1) % columns];
                float[] right = at[r][(c + 1) % columns];
                float[] back = at[Math.max(0, r - 1)][c];
                float[] on = at[Math.min(rows - 1, r + 1)][c];
                float ax = right[0] - left[0];
                float ay = right[1] - left[1];
                float az = right[2] - left[2];
                float bx = back[0] - on[0];
                float by = back[1] - on[1];
                float bz = back[2] - on[2];
                float[] n = normal(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx);
                float[] p = at[r][c];
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], c * round, SMOKED + (ROW_ENDS - SMOKED) * along[r] / along[rows - 1]);
            }
        }
        sheet(b, from, rows, columns + 1);
        // The same ends seen from outside, over the top of the last row: from the ends down, so that its front is outside.
        from = b.count();
        float start = ROW_ENDS - 0.1f;
        for (int s = 0; s < 3; s++) {
            float t = 1f - s / 2f;
            for (int c = 0; c <= columns; c++) {
                float theta = (float) (2 * Math.PI * c / columns);
                float phi = rim + (LIP_OVER + over[c]) * t;
                float out = 0.02f + (LIP_UP + up[c] - 0.02f) * t;
                float[] p = cover(theta, phi, out);
                float[] n = faces(theta, phi, out, 0.2f);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], c * round, start + (ROW_ENDS - start) * t);
            }
        }
        sheet(b, from, 3, columns + 1);
        int count = 100;
        for (int k = 0; k < count; k++) end(b, random, rim, (float) (2 * Math.PI * (k + between(random, -0.4f, 0.4f)) / count));
    }

    /** A loose bundle with its ends up at the smoke hole, with a side of its own toward the hole, lit by the sky as its front is. */
    private static void end(ArWigwam.Builder b, Random random, float rim, float middle) {
        float half = between(random, 0.16f, 0.3f) / ArWigwam.HOLE / 2;
        float lean = (float) random.nextGaussian() * 0.12f;
        float loose = (float) Math.pow(random.nextFloat(), 2);
        int bundle = random.nextInt(BUNDLES);
        float tip = LIP_OVER - 0.016f + 0.062f * loose;
        float up = LIP_UP + between(random, -0.03f, 0.03f) + 0.07f * loose * random.nextFloat();
        float low = -0.1f - between(random, 0f, 0.06f);
        float lift = 0.028f;
        for (int side = 0; side < 2; side++) {
            // The front from its ends down; the side toward the hole from the lip up.
            float[] steps = side == 0 ? new float[] {1f, 0.45f, 0f} : new float[] {0.68f, 0.85f, 1f};
            int from = b.count();
            for (float s : steps) {
                float phi = rim + low + (tip - low) * s;
                float out = lift - 0.014f * side + (up - lift) * (float) Math.pow(s, 1.4);
                for (int c = -1; c <= 1; c++) {
                    float theta = middle + c * half * (1f - 0.12f * s) + lean * s;
                    float[] p = cover(theta, phi, out);
                    float[] n = faces(theta, phi, out, 0.22f);
                    if (side == 1) n = normal(-n[0], 0.2f * n[1] + 0.5f, -n[2]);
                    b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], (bundle + 0.03f + 0.47f * (c + 1)) / BUNDLES,
                        LOOSE_TOP + (LOOSE_ENDS - LOOSE_TOP) * s);
                }
            }
            sheet(b, from, 3, 3);
        }
    }

    // ---- The pictures ----

    private static final int[] TONES = {
        Color.rgb(210, 172, 111), Color.rgb(192, 154, 97), Color.rgb(172, 138, 89), Color.rgb(181, 153, 109),
        Color.rgb(153, 123, 81), Color.rgb(224, 187, 126), Color.rgb(160, 140, 105), Color.rgb(136, 106, 66)};
    private static final float[] OFTEN = {0.18f, 0.2f, 0.17f, 0.13f, 0.1f, 0.09f, 0.08f, 0.05f};

    /**
     * Grass laid side by side (1024 by 1024, cut out), weathered, its ends uneven and its top in the
     * shade of the row above; then loose grass; then the dark under a row.
     */
    static Bitmap grass() {
        return grass(1024);
    }

    private static Bitmap grass(int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(1890);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float tall = (ROW_ENDS - ROW_TOP) * size;
        p.setColor(Color.rgb(79, 61, 38));
        canvas.drawRect(0, 0, size, ROW_TOP * size + tall * 0.82f, p);
        stalks(canvas, random, size, 5200 * size / 1024, ROW_TOP * size, tall, 0.93f, 0.045f, true, 0.42f);
        // The top of a row lies in the shade of the row above.
        float[] at = {0f, 0.3f, 0.4f, 0.56f, 0.9f, 1f};
        float[] light = {0.3f, 0.36f, 0.62f, 0.95f, 1f, 0.94f};
        int[] shade = new int[at.length];
        for (int i = 0; i < at.length; i++) shade[i] = Color.argb(Math.round(255 * (1f - light[i])), 0, 0, 0);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        p.setShader(new LinearGradient(0, ROW_TOP * size, 0, ROW_ENDS * size, shade, at, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, size, (ROW_ENDS + 0.01f) * size, p);
        p.setXfermode(null);
        p.setShader(null);
        stalks(canvas, random, size, 700 * size / 1024, LOOSE_TOP * size, (LOOSE_ENDS - LOOSE_TOP) * size, 0.9f, 0.07f, false, 0.5f);
        // The stalks' cut ends: round, close together, the farther back the darker.
        float front = BUTT_FRONT * size - 0.008f * size;
        p.setColor(Color.rgb(58, 43, 26));
        canvas.drawRect(0, front, size, size, p);
        for (int n = 0; n < 5200 * size / 1024; n++) {
            float back = (float) Math.pow(random.nextFloat(), 1.4);
            int tone = random.nextInt(TONES.length);
            p.setColor(tint(TONES[tone], between(random, 0.75f, 1.05f) * (1f - 0.78f * back)));
            canvas.drawCircle(random.nextFloat() * size, front + back * (size - front), between(random, 0.9f, 1.9f) * size / 1024f, p);
        }
        return bitmap;
    }

    private static void stalks(Canvas canvas, Random random, int size, int count, float top, float tall, float ends, float uneven,
                               boolean laid, float deepest) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        Path path = new Path();
        for (int n = 0; n < count; n++) {
            // The first are laid deepest, in the shade of the rest.
            float depth = n / (float) count;
            // A loose stalk lies in its bundle, thickest in the middle.
            float x = laid ? random.nextFloat() * size
                : (n % BUNDLES + 0.5f + Math.max(-0.33f, Math.min(0.33f, 0.16f * (float) random.nextGaussian()))) * size / BUNDLES;
            float lean = (float) random.nextGaussian() * (laid ? 0.035f : 0.045f) * tall;
            float bend = (float) random.nextGaussian() * 0.024f * tall;
            float y0 = top + (n % 3 == 0 ? 0f : laid ? between(random, -0.02f, 0.45f) : between(random, 0f, 0.5f)) * tall;
            float y1 = top + Math.max(0.4f, Math.min(0.995f, ends + uneven * (float) random.nextGaussian())) * tall;
            float pick = random.nextFloat();
            int tone = 0;
            while (tone < OFTEN.length - 1 && (pick -= OFTEN[tone]) > 0f) tone++;
            float lit = between(random, 0.86f, 1.1f) * (deepest + (1f - deepest) * depth);
            float width = new float[] {1f, 1.5f, 2f, 2.5f}[Math.min(3, (int) (random.nextFloat() * 4.2f))];
            for (int shift = -size; shift <= size; shift += size) {
                float from = x + shift;
                if (Math.max(from, from + lean) < -30 || Math.min(from, from + lean) > size + 30) continue;
                path.rewind();
                path.moveTo(from, y0);
                path.quadTo(from + lean / 2 + bend, (y0 + y1) / 2, from + lean, y1);
                p.setStrokeWidth(width);
                p.setColor(tint(TONES[tone], lit));
                canvas.drawPath(path, p);
                // Each stalk's far side is darker.
                path.offset(width / 2, 0f);
                p.setStrokeWidth(0.5f);
                p.setColor(tint(TONES[tone], lit * 0.62f));
                canvas.drawPath(path, p);
            }
        }
    }

    /** The drawer's picture: the wigwam from the front, its rows of grass, the loose ends round the smoke hole, the dark doorway and a wisp of smoke. */
    static void tile(Canvas canvas) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new RadialGradient(128, 214, 120, Color.argb(120, 0, 0, 0), Color.argb(0, 0, 0, 0), Shader.TileMode.CLAMP));
        canvas.drawOval(new RectF(10, 190, 246, 236), p);
        p.setShader(null);
        Bitmap grass = grass(512);
        Bitmap row = Bitmap.createBitmap(grass, 0, 0, grass.getWidth(), Math.round(grass.getHeight() * ROW_ENDS));
        Bitmap small = Bitmap.createScaledBitmap(row, row.getWidth() / 2, row.getHeight() / 2, true);
        float rim = ArWigwam.phiRim();
        int rows = 7;
        int across = 16;
        // Lowest first: each row hangs over the one below.
        for (int r = 0; r < rows; r++) {
            float high = rim * (r + 1) / rows + (r < rows - 1 ? 0.04f : 0f);
            float low = Math.max(0f, rim * r / rows - 0.05f);
            float[] points = new float[(across + 1) * 2 * 2];
            for (int s = 0; s < 2; s++) {
                for (int c = 0; c <= across; c++) {
                    float theta = (float) Math.PI * (c / (float) across - 0.5f);
                    float[] at = seen(cover(theta, s == 0 ? high : low, s == 0 ? 0f : 0.08f));
                    points[(s * (across + 1) + c) * 2] = at[0];
                    points[(s * (across + 1) + c) * 2 + 1] = at[1];
                }
            }
            canvas.drawBitmapMesh(small, across, 1, points, 0, null, 0, p);
        }
        for (Bitmap one : new Bitmap[] {small, row, grass}) one.recycle();
        Path door = new Path();
        float angle = ArWigwam.doorAngle();
        float doorTop = ArWigwam.phiAt(ArWigwam.DOOR_TOP);
        for (int i = 0; i <= 12; i++) {
            float[] at = seen(ArWigwam.dome(-angle, doorTop * i / 12f, -0.05f));
            if (i == 0) door.moveTo(at[0], at[1]);
            else door.lineTo(at[0], at[1]);
        }
        for (int i = 12; i >= 0; i--) {
            float[] at = seen(ArWigwam.dome(angle, doorTop * i / 12f, -0.05f));
            door.lineTo(at[0], at[1]);
        }
        door.close();
        p.setColor(Color.rgb(24, 18, 14));
        canvas.drawPath(door, p);
        p.setShader(new RadialGradient(128, 206, 26, Color.argb(220, 255, 150, 50), Color.argb(0, 255, 120, 30), Shader.TileMode.CLAMP));
        canvas.save();
        canvas.clipPath(door);
        canvas.drawCircle(128, 206, 26, p);
        canvas.restore();
        p.setShader(null);
        // The grass ends loose and uneven round the smoke hole, the far side first.
        p.setStyle(Paint.Style.STROKE);
        Random random = new Random(16);
        for (int i = 0; i < 260; i++) {
            float theta = (float) Math.PI * (1f + i / 130f * (i % 2 == 0 ? 0.5f : -0.5f));
            float lean = (float) random.nextGaussian() * 0.06f;
            float[] foot = seen(cover(theta, rim - 0.07f, 0.03f));
            float[] tip = seen(cover(theta + lean, rim + between(random, 0.02f, 0.07f), LIP_UP + between(random, -0.02f, 0.05f)));
            p.setStrokeWidth(between(random, 0.8f, 1.6f));
            p.setColor(tint(TONES[random.nextInt(TONES.length)], between(random, 0.6f, 0.85f) + 0.2f * i / 260f));
            canvas.drawLine(foot[0], foot[1], tip[0], tip[1], p);
        }
    }

    /** Where a point of the wigwam is in the drawer's picture (256 by 256), seen from the front and a little above. */
    private static float[] seen(float[] p) {
        float back = p[2] + ArWigwam.RZ;
        return new float[] {128 + p[0] * 51f, 208 - p[1] * 54f + back * 5f};
    }

    private static int tint(int color, float light) {
        return Color.rgb(Math.min(255, Math.round(Color.red(color) * light)), Math.min(255, Math.round(Color.green(color) * light)),
            Math.min(255, Math.round(Color.blue(color) * light)));
    }

    private static float between(Random random, float low, float high) {
        return low + (high - low) * random.nextFloat();
    }

    private static float distance(float[] a, float[] b) {
        float dx = a[0] - b[0];
        float dy = a[1] - b[1];
        float dz = a[2] - b[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float[] normal(float x, float y, float z) {
        float length = Math.max(1e-9f, (float) Math.sqrt(x * x + y * y + z * z));
        return new float[] {x / length, y / length, z / length};
    }
}
