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
 * the strips", and the edge of the smoke hole was plastered with clay so that the thatch would not
 * catch fire. His fig. 16 is the museum's model that William Orchard made as Wickham Cuffee taught
 * him: no poles show outside, and each row hangs over the one below.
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
    private static final float LOOSE_ENDS = 0.955f;
    private static final float UNDER = 0.988f;
    // Down a row, from its top to its ends, and how far it has come off the wall by there (of the most).
    private static final float[] DOWN = {0f, 0.22f, 0.5f, 0.8f, 1f};
    private static final float[] STAND = {0f, 0.3f, 0.62f, 0.9f, 1f};

    // ---- The rows ----

    /** The rows of grass, from the ground to the smoke hole, the lower four open at the door. */
    static void rows(ArWigwam.Builder b) {
        Random random = new Random(1902);
        float door = ArWigwam.doorAngle();
        float doorTop = ArWigwam.phiAt(ArWigwam.DOOR_TOP);
        float rim = ArWigwam.phiRim();
        int count = BESIDE + OVER;
        float[] ends = new float[count + 1];
        for (int i = 0; i < BESIDE; i++) ends[i] = doorTop * i / BESIDE;
        for (int i = 0; i <= OVER; i++) ends[BESIDE + i] = doorTop + (rim - doorTop) * i / OVER;
        for (int r = 0; r < count; r++) {
            boolean beside = r < BESIDE;
            float low = ends[r];
            float high = ends[r + 1] + (r < count - 1 ? 0.035f : 0.01f);
            float hang = r == 0 ? 0f : 0.055f;
            float off = OUT_LOW + (OUT_HIGH - OUT_LOW) * r / (count - 1);
            float first = beside ? door : 0f;
            float last = beside ? (float) (2 * Math.PI) - door : (float) (2 * Math.PI);
            int columns = beside ? 88 : 96 - 12 * (r - BESIDE);
            row(b, random, r, beside, low, high, hang, off, first, last, columns);
        }
    }

    private static void row(ArWigwam.Builder b, Random random, int r, boolean beside, float low, float high, float hang,
                            float off, float first, float last, int columns) {
        // Every hand's breadth of a row hangs and stands off a little differently; a whole row meets itself again.
        float[] thick = uneven(random, columns + 1, 0.011f, !beside);
        float[] drop = uneven(random, columns + 1, 0.016f, !beside);
        float start = random.nextFloat();
        float middle = (low + high) / 2;
        float[] around = new float[columns + 1];
        float[] before = ArWigwam.dome(first, middle, 0f);
        for (int c = 1; c <= columns; c++) {
            float[] here = ArWigwam.dome(first + (last - first) * c / columns, middle, 0f);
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
        for (int s = 0; s < rows; s++) {
            for (int c = 0; c <= columns; c++) {
                float theta = first + (last - first) * c / columns;
                float[] p = ArWigwam.dome(theta, hangs(s, r, low, high, hang, drop[c]), -(stands(s, off) + thick[c] * DOWN[s]));
                if (r == 0 && s == rows - 1) p[1] = -0.03f;
                float[] n = lie(p, 0.25f);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], start + around[c], ROW_TOP + (ROW_ENDS - ROW_TOP) * DOWN[s]);
            }
        }
        sheet(b, from, rows, columns + 1);
        // The dark under the row's ends, back to the wall.
        float edge = Math.max(0f, low - hang * 0.55f + (r == 0 ? 0.03f : 0f));
        from = b.count();
        for (int s = 0; s < 2; s++) {
            for (int c = 0; c <= columns; c++) {
                float theta = first + (last - first) * c / columns;
                float[] p = s == 0 ? ArWigwam.dome(theta, edge, -off * 0.8f) : ArWigwam.dome(theta, edge + 0.02f, 0.02f);
                b.vertex(p[0], p[1], p[2], 0f, -1f, 0f, start + around[c], UNDER + 0.004f * s);
            }
        }
        sheet(b, from, 2, columns + 1);
        if (beside) {
            cut(b, r, low, high, hang, off, first, thick[0], drop[0], start, -1f);
            cut(b, r, low, high, hang, off, last, thick[columns], drop[columns], start, 1f);
        }
        int loose = (int) (columns * 0.62f);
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
                float[] p = ArWigwam.dome(theta, hangs(s, r, low, high, hang, drop), -(stands(s, off) + thick * DOWN[s]) * (1f - over) + 0.03f * over);
                if (r == 0 && s == rows - 1) p[1] = -0.03f;
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], start + over * 0.08f, ROW_TOP + (ROW_ENDS * 0.78f - ROW_TOP) * DOWN[s]);
            }
        }
        sheet(b, from, rows, 4);
    }

    /** A handful of loose grass lying over a row. */
    private static void tuft(ArWigwam.Builder b, Random random, int r, boolean beside, float low, float high, float hang,
                             float off, float first, float last) {
        float wide = between(random, 0.16f, 0.34f);
        float at = between(random, first, last);
        float middle = (low + high) / 2;
        float girth = distance(ArWigwam.dome(at + 0.01f, middle, 0f), ArWigwam.dome(at - 0.01f, middle, 0f)) / 0.02f;
        float half = wide / girth / 2;
        if (beside) {
            at = Math.max(first + half * 0.9f, Math.min(last - half * 0.9f, at));
        } else if (r == BESIDE) {
            // Fewer over the doorway, where they hang in the way.
            float fromDoor = at > Math.PI ? (float) (2 * Math.PI) - at : at;
            if (fromDoor < ArWigwam.doorAngle() + half && random.nextFloat() < 0.4f) return;
        }
        float lean = (float) random.nextGaussian() * 0.06f;
        float away = between(random, 0.008f, 0.034f);
        float top = between(random, 0.05f, 0.4f);
        float tip = low - hang - (r == 0 ? 0f : between(random, -0.01f, 0.035f));
        float u = random.nextFloat();
        float[] lifts = {0.2f, 0.8f, 1.25f};
        int from = b.count();
        for (int s = 0; s < 3; s++) {
            float down = s / 2f;
            float along = top + (1f - top) * down;
            float lift = off(along, off) + away * lifts[s];
            float phi = Math.max(0f, high + (tip - high) * along);
            for (int c = 0; c < 3; c++) {
                float across = (c - 1) * half;
                float[] p = ArWigwam.dome(at + across + lean * down / girth, phi, -lift);
                if (r == 0 && s == 2) p[1] = Math.max(p[1] - 0.02f, -0.03f);
                float[] n = lie(p, 0.3f);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], u + (across + half) * girth / TILE, LOOSE_TOP + (LOOSE_ENDS - LOOSE_TOP) * down);
            }
        }
        sheet(b, from, 3, 3);
    }

    private static float stands(int s, float off) {
        return 0.012f + (off - 0.012f) * STAND[s];
    }

    /** How far a row stands off the wall part of the way down it. */
    private static float off(float along, float off) {
        int s = 0;
        while (s < DOWN.length - 2 && along > DOWN[s + 1]) s++;
        float t = (along - DOWN[s]) / (DOWN[s + 1] - DOWN[s]);
        return stands(s, off) + (stands(s + 1, off) - stands(s, off)) * t;
    }

    private static float hangs(int s, int r, float low, float high, float hang, float drop) {
        float bottom = low - hang - (r == 0 ? 0f : Math.max(drop, -0.02f));
        return Math.max(0f, high + (bottom - high) * DOWN[s]);
    }

    /** The way grass on the wall faces: out, and up a little more the farther its row stands off. */
    private static float[] lie(float[] p, float lift) {
        float[] n = ArWigwam.domeNormal(p);
        return normal(n[0], n[1] + lift, n[2]);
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

    /** Clay over the thatch's edge round the smoke hole, pressed on by hand. */
    static void clayRim(ArWigwam.Builder b) {
        Random random = new Random(249);
        int columns = 61;
        int rows = 11;
        float[][] thick = new float[rows][columns];
        for (float[] line : thick) for (int c = 0; c < columns; c++) line[c] = (float) random.nextGaussian();
        for (int turn = 0; turn < 2; turn++) {
            float[][] soft = new float[rows][columns];
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < columns; c++) {
                    soft[r][c] = (thick[r][c] + thick[r][(c + 1) % columns] + thick[r][(c + columns - 1) % columns]
                        + thick[(r + 1) % rows][c] + thick[(r + rows - 1) % rows][c]) / 3f;
                }
            }
            thick = soft;
        }
        for (float[] line : thick) line[columns - 1] = line[0];
        thick[rows - 1] = thick[0].clone();
        float rim = ArWigwam.phiRim();
        int first = b.count();
        for (int r = rows - 1; r >= 0; r--) {
            double turn = 2 * Math.PI * r / (rows - 1);
            float cos = (float) Math.cos(turn);
            float sin = (float) Math.sin(turn);
            for (int c = 0; c < columns; c++) {
                float theta = (float) (2 * Math.PI * c / (columns - 1));
                float[] out = ArWigwam.domeNormal(ArWigwam.dome(theta, rim, 0f));
                float[] above = ArWigwam.dome(theta, rim + 0.02f, 0f);
                float[] below = ArWigwam.dome(theta, rim - 0.02f, 0f);
                float[] up = normal(above[0] - below[0], above[1] - below[1], above[2] - below[2]);
                float[] middle = ArWigwam.dome(theta, rim - 0.01f, -0.012f);
                float size = (float) Math.hypot(cos * 0.085f, sin * 0.05f) * (1f + 0.09f * thick[r][c]);
                float[] way = {cos * up[0] + sin * out[0], cos * up[1] + sin * out[1], cos * up[2] + sin * out[2]};
                b.vertex(middle[0] + way[0] * size, middle[1] + way[1] * size, middle[2] + way[2] * size, way[0], way[1], way[2],
                    c * 6f / (columns - 1), r / (float) (rows - 1));
            }
        }
        sheet(b, first, rows, columns);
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
        stalks(canvas, random, size, 620 * size / 1024, LOOSE_TOP * size, (LOOSE_ENDS - LOOSE_TOP) * size, 0.9f, 0.08f, false, 0.7f);
        p.setColor(Color.rgb(70, 52, 32));
        canvas.drawRect(0, (LOOSE_ENDS + 0.012f) * size, size, size, p);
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
            float x = random.nextFloat() * size;
            float lean = (float) random.nextGaussian() * (laid ? 0.035f : 0.06f) * tall;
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

    /** Dried clay (256 by 256). */
    static Bitmap clay() {
        Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(160, 144, 122));
        Random random = new Random(16);
        ArWigwam.mottle(canvas, random, 256, 256, 60, 26, 34f);
        ArWigwam.speckle(canvas, random, 256, 256, 1400, 22, 1.2f);
        return bitmap;
    }

    /** The drawer's picture: the wigwam from the front, its rows of grass, its clay rim, the dark doorway and a wisp of smoke. */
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
                    float[] at = seen(ArWigwam.dome(theta, s == 0 ? high : low, s == 0 ? 0f : -0.08f));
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
        // The clay round the smoke hole, seen nearly edge on.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5f);
        p.setColor(Color.rgb(140, 126, 106));
        Path clay = new Path();
        for (int i = 0; i <= 32; i++) {
            float[] at = seen(ArWigwam.dome((float) (2 * Math.PI * i / 32), rim, 0f));
            if (i == 0) clay.moveTo(at[0], at[1]);
            else clay.lineTo(at[0], at[1]);
        }
        canvas.drawPath(clay, p);
    }

    /** Where a point of the wigwam is in the drawer's picture (256 by 256), seen from the front and a little above. */
    private static float[] seen(float[] p) {
        float back = p[2] + ArWigwam.RZ;
        return new float[] {128 + p[0] * 51f, 206 - p[1] * 57f + back * 5f};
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
