package com.nativelongisland.onthissite;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * One animal's 3D model and how its limbs move (ArAnimals): our own models, the headset map's (scripts/copy-animals.py).
 * One unit is the animal's length; it looks along +x with +y up, the ground at y = 0. Its legs, tail, head and wings turn
 * about their joints, a snake's body waves. Plain Java, so verify-ar-animals.js can try it without a phone.
 */
final class ArAnimalShape {
    static final int WALKS = 1;
    static final int HOPS = 2;
    static final int FLOATS = 8;
    // Limbs: 1 to 4 the legs, 5 the tail, 6 the head, 7 and 8 the wings.
    static final int LIMBS = 9;

    final int points;
    final short[] corners;
    final int gait;
    final float high;
    final float stride;
    final float[] wave;
    final float[] beat;
    // The lowest its body comes (its feet, or below the middle of a flying bird).
    final float lowest;
    private final float[] joints = new float[LIMBS * 3];
    private final float[] rest;
    // Each point's way out of the surface, already as long as its colour is bright (ArGl.MeshDraw.painted).
    private final float[] out;
    private final float[] paint;
    private final byte[] limb;
    private final float[] follow;

    static ArAnimalShape read(byte[] data) {
        return new ArAnimalShape(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN));
    }

    private ArAnimalShape(ByteBuffer in) {
        points = in.getInt();
        int triangles = in.getInt();
        gait = in.getInt();
        float reach = in.getFloat();
        high = in.getFloat();
        stride = in.getFloat();
        wave = new float[] {in.getFloat(), in.getFloat(), in.getFloat()};
        beat = new float[] {in.getFloat(), in.getFloat(), in.getFloat()};
        for (int i = 3; i < joints.length; i++) joints[i] = in.getFloat();
        rest = new float[points * 3];
        float low = Float.MAX_VALUE;
        for (int i = 0; i < points; i++) {
            for (int k = 0; k < 3; k++) rest[i * 3 + k] = in.getShort() / 32767f * reach;
            in.getShort();
            low = Math.min(low, rest[i * 3 + 1]);
        }
        lowest = low;
        paint = new float[points * 2];
        float[] bright = new float[points];
        limb = new byte[points];
        for (int i = 0; i < points; i++) {
            float red = (in.get() & 0xff) / 255f;
            float green = (in.get() & 0xff) / 255f;
            float blue = (in.get() & 0xff) / 255f;
            bright[i] = Math.max(0.03f, red + green + blue);
            paint[i * 2] = red / bright[i];
            paint[i * 2 + 1] = green / bright[i];
            limb[i] = in.get();
        }
        follow = new float[points];
        for (int i = 0; i < points; i++) follow[i] = (in.get() & 0xff) / 255f;
        in.position(in.position() + (4 - points % 4) % 4);
        corners = new short[triangles * 3];
        for (int i = 0; i < corners.length; i++) corners[i] = in.getShort();
        out = outward(bright);
    }

    private float[] outward(float[] bright) {
        float[] sum = new float[points * 3];
        for (int i = 0; i < corners.length; i += 3) {
            int a = (corners[i] & 0xffff) * 3;
            int b = (corners[i + 1] & 0xffff) * 3;
            int c = (corners[i + 2] & 0xffff) * 3;
            float ux = rest[b] - rest[a], uy = rest[b + 1] - rest[a + 1], uz = rest[b + 2] - rest[a + 2];
            float vx = rest[c] - rest[a], vy = rest[c + 1] - rest[a + 1], vz = rest[c + 2] - rest[a + 2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            for (int at : new int[] {a, b, c}) {
                sum[at] += nx;
                sum[at + 1] += ny;
                sum[at + 2] += nz;
            }
        }
        for (int i = 0; i < points; i++) {
            float x = sum[i * 3], y = sum[i * 3 + 1], z = sum[i * 3 + 2];
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            if (length < 1e-9f) {
                y = 1f;
                length = 1f;
            }
            float scale = bright[i] / length;
            sum[i * 3] = x * scale;
            sum[i * 3 + 1] = y * scale;
            sum[i * 3 + 2] = z * scale;
        }
        return sum;
    }

    /**
     * The model as it stands at one moment, eight floats a point (where it is, its way out, its colour): each limb turned
     * by its angle (radians, by limb number), the tail wagged sideways, and a snake's body in its wave (sway: how far,
     * phase: where the wave is).
     */
    void pose(float[] angles, float wag, float sway, float phase, float[] into) {
        float[] cos = new float[LIMBS];
        float[] sin = new float[LIMBS];
        for (int i = 0; i < points; i++) {
            float x = rest[i * 3], y = rest[i * 3 + 1], z = rest[i * 3 + 2];
            float nx = out[i * 3], ny = out[i * 3 + 1], nz = out[i * 3 + 2];
            float restX = x;
            int n = limb[i];
            if (n > 0) {
                float c, s;
                float angle = angles[n];
                if (follow[i] > 0.995f) {
                    // Most of a limb turns as one: its sine and cosine are worked out once.
                    if (cos[n] == 0f && sin[n] == 0f) {
                        cos[n] = (float) Math.cos(angle);
                        sin[n] = (float) Math.sin(angle);
                    }
                    c = cos[n];
                    s = sin[n];
                } else {
                    c = (float) Math.cos(angle * follow[i]);
                    s = (float) Math.sin(angle * follow[i]);
                }
                float jx = joints[n * 3], jy = joints[n * 3 + 1], jz = joints[n * 3 + 2];
                float px = x - jx, py = y - jy, pz = z - jz;
                float tx = nx, ty = ny, tz = nz;
                if (n > 6) {
                    y = jy + py * c + pz * s;
                    z = jz + pz * c - py * s;
                    ny = ty * c + tz * s;
                    nz = tz * c - ty * s;
                } else {
                    x = jx + px * c - py * s;
                    y = jy + px * s + py * c;
                    nx = tx * c - ty * s;
                    ny = tx * s + ty * c;
                }
                if (n == 5) z += wag * follow[i] * (jx - restX);
            }
            if (sway != 0f) {
                float late = smooth((0.45f - restX) / 0.95f);
                z += sway * (0.18f + 0.82f * late * late) * (float) Math.sin(wave[1] * restX + phase);
            }
            int at = i * FLOATS;
            into[at] = x;
            into[at + 1] = y;
            into[at + 2] = z;
            into[at + 3] = nx;
            into[at + 4] = ny;
            into[at + 5] = nz;
            into[at + 6] = paint[i * 2];
            into[at + 7] = paint[i * 2 + 1];
        }
    }

    static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }
}
