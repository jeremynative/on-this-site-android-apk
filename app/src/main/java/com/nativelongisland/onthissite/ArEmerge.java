package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A placed piece breaking up out of the ground (Jeremy, 2026-12-11: "have it animate and emerge
 * from the ground like its breaking thru floor"): the ground cracks open under it, chunks of it
 * fly out and fall back, dust rolls off, and the piece rises through (a 3D piece, cut off at the
 * ground as it comes) or bursts out of its wall or floor (a sticker). The ground rumbles as it
 * comes, a sound made here (no recording) with a few haptic knocks.
 *
 * Every time is in seconds from the burst's start (SystemClock.uptimeMillis, so it never wraps).
 */
final class ArEmerge {
    private ArEmerge() {}

    static final String CRACK = "emerge:crack";
    static final String DUST = "emerge:dust";

    // A sticker: the crack opens first, then it bursts out of its surface over POP_S.
    static final float STICKER_DELAY_S = 0.16f;
    static final float POP_S = 0.62f;
    // A 3D piece rises for this long: longer the taller it is.
    static float riseSeconds(float height) {
        return Math.max(1.1f, Math.min(5.2f, 0.9f + 0.26f * height));
    }

    // The Shinnecock Monument comes up slowly, over this long whatever its size (Jeremy, 2026-12-17:
    // it shouldn't "pop up so quickly it should slowly emergy"; it had taken about 2 s).
    static final float MONUMENT_RISE_S = 15f;

    // After the rise, the cracks and dust fade over this long.
    static final float SETTLE_S = 2.6f;

    /** How far a 3D piece has come up out of the ground (0 to 1): slow to break through, then up, easing to rest. */
    static float rise(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        // A slow push (the ground resisting), then the ease.
        float pushed = t < 0.12f ? 0.35f * t * t / 0.12f : t - 0.12f * 0.65f;
        float s = Math.min(1f, pushed / (1f - 0.12f * 0.65f));
        return s * s * (3f - 2f * s);
    }

    /** A sticker's size as it bursts out (0 to 1 over POP_S): out past its size, back, settling. */
    static float pop(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        float s = (float) (1.0 - Math.pow(2.0, -9.0 * t) * Math.cos(t * Math.PI * 3.2));
        return Math.max(0f, s);
    }

    /** How far a sticker stands out from its surface as it bursts (metres, times its width). */
    static float popLift(float t) {
        if (t <= 0f || t >= 1f) return 0f;
        return (float) (0.16 * Math.sin(Math.PI * Math.min(1f, t * 1.25f)) * (1f - t));
    }

    /** One chunk of the ground thrown out. */
    static final class Bit {
        final float[] from = new float[3];
        final float[] velocity = new float[3];
        final float[] axis = new float[3];
        float spin;
        float size;
        float[] color;
        float born;
        float life;
    }

    /** A roll of dust off the hole. */
    static final class Puff {
        final float[] from = new float[3];
        final float[] drift = new float[3];
        float size;
        float grow;
        float born;
        float life;
        float alpha;
    }

    /** One piece's breaking-through: where, which way is out of the surface, and what it throws. */
    static final class Burst {
        final float[] point;
        final float[] normal;
        final float radius;
        final float duration;
        final boolean sticker;
        final float crackTurn;
        final List<Bit> bits = new ArrayList<>();
        final List<Puff> puffs = new ArrayList<>();

        Burst(float[] point, float[] normal, float radius, float duration, boolean sticker, float crackTurn) {
            this.point = point;
            this.normal = normal;
            this.radius = radius;
            this.duration = duration;
            this.sticker = sticker;
            this.crackTurn = crackTurn;
        }

        /** Whether everything it shows is over by t seconds. */
        boolean over(float t) {
            return t > duration + SETTLE_S;
        }

        /** The crack's size (metres across) and how strongly it shows at t. */
        float crackSize(float t) {
            // A slow rise opens its crack slowly too.
            float open = Math.min(1f, t / (sticker ? 0.16f : Math.max(0.35f, Math.min(1.5f, duration * 0.08f))));
            float eased = 1f - (1f - open) * (1f - open);
            return radius * (sticker ? 2.7f : 2.4f) * (0.35f + 0.65f * eased);
        }

        float crackAlpha(float t) {
            if (t < 0f) return 0f;
            float in = Math.min(1f, t / 0.08f);
            float out = t <= duration ? 1f : 1f - Math.min(1f, (t - duration) / SETTLE_S);
            return in * out * out;
        }
    }

    // Earth, sand, stone and concrete.
    private static final float[][] GROUND = {
        {0.36f, 0.29f, 0.22f}, {0.45f, 0.37f, 0.28f}, {0.29f, 0.24f, 0.19f},
        {0.52f, 0.50f, 0.46f}, {0.40f, 0.39f, 0.37f}, {0.60f, 0.55f, 0.47f},
    };

    /**
     * The breaking-through of a piece at point (world) out of a surface facing normal, about
     * radius across its middle, rising for duration seconds (a sticker: its pop). Gravity is
     * world down; chunks fly out of the surface and fall.
     */
    static Burst burst(float[] point, float[] normal, float radius, float duration, boolean sticker, long seed) {
        Random random = new Random(seed);
        Burst burst = new Burst(point.clone(), normal.clone(), radius, duration, sticker, random.nextFloat() * 360f);
        float[] side = perpendicular(normal);
        float[] other = cross(normal, side);
        int bits = sticker ? 14 : Math.round(Math.max(18f, Math.min(46f, 18f + 10f * radius)));
        float size = sticker ? Math.max(0.012f, Math.min(0.04f, radius * 0.09f)) : Math.max(0.025f, Math.min(0.16f, radius * 0.07f));
        float throwing = sticker ? 1.4f : (float) Math.max(1.6, Math.min(4.2, 2.2 * Math.sqrt(radius)));
        for (int i = 0; i < bits; i++) {
            Bit bit = new Bit();
            double angle = random.nextDouble() * Math.PI * 2;
            float out = radius * (sticker ? 0.3f + 0.6f * random.nextFloat() : 0.55f + 0.5f * random.nextFloat());
            float c = (float) Math.cos(angle);
            float s = (float) Math.sin(angle);
            for (int k = 0; k < 3; k++) {
                bit.from[k] = point[k] + (side[k] * c + other[k] * s) * out + normal[k] * 0.01f;
            }
            float up = throwing * (0.6f + 0.6f * random.nextFloat());
            float across = throwing * (0.25f + 0.45f * random.nextFloat());
            for (int k = 0; k < 3; k++) bit.velocity[k] = normal[k] * up + (side[k] * c + other[k] * s) * across;
            float[] axis = normalize(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f);
            System.arraycopy(axis, 0, bit.axis, 0, 3);
            bit.spin = 360f + 540f * random.nextFloat();
            bit.size = size * (0.5f + random.nextFloat());
            float[] tone = GROUND[random.nextInt(GROUND.length)];
            float shade = 0.85f + 0.3f * random.nextFloat();
            bit.color = new float[] {tone[0] * shade, tone[1] * shade, tone[2] * shade, 1f};
            // A sticker's chunks come as it bursts; a piece's, over the first part of its rise.
            bit.born = sticker ? STICKER_DELAY_S + 0.05f * random.nextFloat() : duration * 0.55f * random.nextFloat() * random.nextFloat();
            bit.life = sticker ? 0.9f + 0.4f * random.nextFloat() : 1.1f + 0.9f * random.nextFloat();
            burst.bits.add(bit);
        }
        int puffs = sticker ? 5 : Math.round(Math.max(8f, Math.min(20f, 8f + 4f * radius)));
        for (int i = 0; i < puffs; i++) {
            Puff puff = new Puff();
            double angle = random.nextDouble() * Math.PI * 2;
            float out = radius * (sticker ? 0.5f : 0.8f + 0.4f * random.nextFloat());
            float c = (float) Math.cos(angle);
            float s = (float) Math.sin(angle);
            float lift = sticker ? 0.03f : 0.05f + 0.1f * radius * random.nextFloat();
            for (int k = 0; k < 3; k++) {
                puff.from[k] = point[k] + (side[k] * c + other[k] * s) * out + normal[k] * lift;
                puff.drift[k] = (side[k] * c + other[k] * s) * (0.12f + 0.25f * random.nextFloat()) * (sticker ? 0.5f : 1f)
                    + normal[k] * (0.05f + 0.1f * random.nextFloat());
            }
            puff.drift[1] += 0.04f;
            puff.size = (sticker ? 0.35f : 0.55f) * radius * (0.7f + 0.6f * random.nextFloat()) + 0.05f;
            puff.grow = 0.6f + 0.6f * random.nextFloat();
            puff.born = sticker ? STICKER_DELAY_S * random.nextFloat() : duration * 0.7f * random.nextFloat();
            puff.life = 1.6f + 1.0f * random.nextFloat();
            puff.alpha = sticker ? 0.32f : 0.42f;
            burst.puffs.add(puff);
        }
        return burst;
    }

    /** Where a chunk is at t (world): thrown, then falling. Null before it is thrown or once it is gone. */
    static float[] bitAt(Bit bit, float t) {
        float age = t - bit.born;
        if (age < 0f || age > bit.life) return null;
        return new float[] {
            bit.from[0] + bit.velocity[0] * age,
            bit.from[1] + bit.velocity[1] * age - 4.9f * age * age,
            bit.from[2] + bit.velocity[2] * age,
        };
    }

    /** A chunk's fade at t: whole, then gone over its last fifth. */
    static float bitAlpha(Bit bit, float t) {
        float age = t - bit.born;
        float left = bit.life - age;
        return Math.max(0f, Math.min(1f, left / (0.2f * bit.life)));
    }

    // ---- Pictures and the chunk's shape ----

    /** The crack: a dark broken hole with cracks running out of it, transparent elsewhere. */
    static Bitmap crack() {
        int size = 512;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float centre = size / 2f;
        Random random = new Random(1937);
        Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
        hole.setShader(new RadialGradient(centre, centre, size * 0.2f,
            new int[] {Color.argb(235, 10, 8, 6), Color.argb(200, 22, 18, 14), Color.argb(0, 30, 24, 18)},
            new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        // A ragged hole: a jagged ring filled.
        Path ragged = new Path();
        int points = 22;
        for (int i = 0; i <= points; i++) {
            double angle = Math.PI * 2 * i / points;
            float r = size * (0.11f + 0.06f * random.nextFloat());
            float x = centre + (float) Math.cos(angle) * r;
            float y = centre + (float) Math.sin(angle) * r;
            if (i == 0) ragged.moveTo(x, y);
            else ragged.lineTo(x, y);
        }
        ragged.close();
        canvas.drawCircle(centre, centre, size * 0.2f, hole);
        Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
        inner.setColor(Color.argb(215, 12, 10, 8));
        canvas.drawPath(ragged, inner);
        Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        dark.setStyle(Paint.Style.STROKE);
        dark.setStrokeCap(Paint.Cap.ROUND);
        dark.setStrokeJoin(Paint.Join.ROUND);
        dark.setColor(Color.argb(225, 16, 13, 10));
        Paint light = new Paint(dark);
        light.setColor(Color.argb(95, 215, 205, 185));
        int cracks = 11;
        for (int i = 0; i < cracks; i++) {
            double angle = Math.PI * 2 * (i + 0.35 * random.nextFloat()) / cracks;
            crackLine(canvas, dark, light, random, centre, centre, angle, size * (0.3f + 0.17f * random.nextFloat()), size * 0.022f, 2);
        }
        // Small broken bits round the hole.
        Paint rubble = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 40; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            float r = size * (0.12f + 0.16f * random.nextFloat());
            rubble.setColor(Color.argb(160 + random.nextInt(80), 30 + random.nextInt(40), 26 + random.nextInt(30), 20 + random.nextInt(24)));
            canvas.drawCircle(centre + (float) Math.cos(angle) * r, centre + (float) Math.sin(angle) * r, size * (0.004f + 0.007f * random.nextFloat()), rubble);
        }
        return bitmap;
    }

    private static void crackLine(Canvas canvas, Paint dark, Paint light, Random random, float x, float y, double angle, float length,
                                  float width, int depth) {
        Path path = new Path();
        path.moveTo(x, y);
        float done = 0f;
        float step = length / 9f;
        double heading = angle;
        float px = x;
        float py = y;
        List<float[]> forks = new ArrayList<>();
        while (done < length) {
            heading += (random.nextDouble() - 0.5) * 0.9;
            heading += (angle - heading) * 0.3;
            px += (float) Math.cos(heading) * step;
            py += (float) Math.sin(heading) * step;
            path.lineTo(px, py);
            done += step;
            if (depth > 0 && random.nextFloat() < 0.22f) forks.add(new float[] {px, py, (float) heading, length - done});
        }
        light.setStrokeWidth(width * 0.55f);
        canvas.save();
        canvas.translate(width * 0.35f, width * 0.35f);
        canvas.drawPath(path, light);
        canvas.restore();
        dark.setStrokeWidth(width);
        canvas.drawPath(path, dark);
        for (float[] fork : forks) {
            double turn = fork[2] + (random.nextBoolean() ? 1 : -1) * (0.5 + 0.5 * random.nextDouble());
            crackLine(canvas, dark, light, random, fork[0], fork[1], turn, fork[3] * (0.4f + 0.3f * random.nextFloat()), width * 0.6f, depth - 1);
        }
    }

    /** A soft roll of dust: white (tinted when drawn), thickest in the middle, with a little grain. */
    static Bitmap dust() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(1946);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 9; i++) {
            float cx = size * (0.3f + 0.4f * random.nextFloat());
            float cy = size * (0.3f + 0.4f * random.nextFloat());
            float r = size * (0.22f + 0.16f * random.nextFloat());
            paint.setShader(new RadialGradient(cx, cy, r, new int[] {Color.argb(90, 255, 255, 255), Color.argb(0, 255, 255, 255)},
                null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
        }
        return bitmap;
    }

    private static ArGl.Mesh chunk;

    /** A broken chunk: a cube with its corners pushed about, flat-shaded, about 1 across. */
    static synchronized ArGl.Mesh chunk() {
        if (chunk != null) return chunk;
        Random random = new Random(1640);
        float[][] corners = new float[8][3];
        for (int i = 0; i < 8; i++) {
            for (int k = 0; k < 3; k++) {
                float sign = ((i >> k) & 1) == 0 ? -0.5f : 0.5f;
                corners[i][k] = sign * (0.7f + 0.5f * random.nextFloat());
            }
        }
        int[][] faces = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}};
        float[] vertices = new float[faces.length * 4 * 8];
        short[] indices = new short[faces.length * 6];
        int v = 0;
        int n = 0;
        for (int f = 0; f < faces.length; f++) {
            float[] a = corners[faces[f][0]];
            float[] b = corners[faces[f][1]];
            float[] c = corners[faces[f][2]];
            float[] normal = normalize(cross(new float[] {b[0] - a[0], b[1] - a[1], b[2] - a[2]},
                new float[] {c[0] - a[0], c[1] - a[1], c[2] - a[2]}));
            for (int corner = 0; corner < 4; corner++) {
                float[] p = corners[faces[f][corner]];
                vertices[v++] = p[0];
                vertices[v++] = p[1];
                vertices[v++] = p[2];
                vertices[v++] = normal[0];
                vertices[v++] = normal[1];
                vertices[v++] = normal[2];
                vertices[v++] = corner == 1 || corner == 2 ? 1f : 0f;
                vertices[v++] = corner >= 2 ? 1f : 0f;
            }
            int base = f * 4;
            indices[n++] = (short) base;
            indices[n++] = (short) (base + 1);
            indices[n++] = (short) (base + 2);
            indices[n++] = (short) base;
            indices[n++] = (short) (base + 2);
            indices[n++] = (short) (base + 3);
        }
        chunk = new ArGl.Mesh(vertices, indices);
        return chunk;
    }

    // ---- The rumble ----

    /**
     * The sound of the ground giving way, 16-bit mono at rate: a low rumble (brown noise) that
     * swells and settles over seconds, with sharp cracks as it breaks (a sticker: a short crunch).
     */
    static short[] rumble(int rate, float seconds, boolean sticker, long seed) {
        Random random = new Random(seed);
        int count = (int) (rate * seconds);
        short[] samples = new short[count];
        double brown = 0;
        double low = 0;
        double attack = sticker ? 0.02 : 0.18;
        // Cracks: short bursts of bright noise, most near the start.
        int cracks = sticker ? 4 : 9;
        float[] crackAt = new float[cracks];
        for (int i = 0; i < cracks; i++) {
            float r = random.nextFloat();
            crackAt[i] = (sticker ? STICKER_DELAY_S * 0.6f : 0.05f) + r * r * seconds * (sticker ? 0.35f : 0.6f);
        }
        for (int i = 0; i < count; i++) {
            double t = (double) i / rate;
            double white = random.nextDouble() * 2 - 1;
            brown = (brown + 0.02 * white) / 1.02;
            low += (brown - low) * 0.08;
            double swell = Math.min(1, t / attack) * Math.pow(1 - t / seconds, sticker ? 2.2 : 1.4);
            double shake = 0.75 + 0.25 * Math.sin(t * 2 * Math.PI * 7.0) * Math.sin(t * 2 * Math.PI * 1.3);
            double value = low * 9.0 * swell * shake * (sticker ? 0.5 : 1.0);
            for (float at : crackAt) {
                double since = t - at;
                if (since >= 0 && since < 0.09) {
                    value += white * Math.exp(-since * 55) * (sticker ? 0.55 : 0.45);
                }
            }
            // A soft edge at both ends.
            double edge = Math.min(1, Math.min(t / 0.005, (seconds - t) / 0.05));
            samples[i] = (short) Math.round(Math.max(-1, Math.min(1, value * edge)) * 32767 * 0.8);
        }
        return samples;
    }

    // ---- Small vector helpers ----

    static float[] perpendicular(float[] normal) {
        float[] other = Math.abs(normal[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
        return normalize(cross(normal, other));
    }

    static float[] cross(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static float[] normalize(float[] v) {
        return normalize(v[0], v[1], v[2]);
    }

    static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[] {0f, 1f, 0f} : new float[] {x / length, y / length, z / length};
    }
}
