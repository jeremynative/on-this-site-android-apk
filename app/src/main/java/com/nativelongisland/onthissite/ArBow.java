package com.nativelongisland.onthissite;

import android.opengl.Matrix;
import java.util.List;

/**
 * The bow for shooting arrows, seen first-person, no hands: a plain brown
 * wooden bow standing nearly upright near the right edge of the view, and the
 * chosen arrow drawn back almost to the eye, its feathers off the bottom right
 * corner, foreshortened and pointing straight at the crosshair, resting on the
 * bow's inner side, with a slim dark steel head (Jeremy, 2026-12-01: the old broad
 * diamond by the bow was big and ugly). The bow keeps clear of the crosshair, so the aim is never hidden. Drawn in the 3D scene
 * after everything else, so it is in photos and videos and under the buttons.
 */
final class ArBow {
    private ArBow() {}

    // A real bow and a full-length arrow (metres; x right, y up, -z ahead of the eye).
    // The arrow is drawn back almost to the eye, its feathers off the bottom right
    // corner of the view, and points straight at the crosshair's far distance, so
    // it is foreshortened into the middle of the view. The bow stands where that
    // line meets it at arm's length, near the right edge, nearly upright. The whole
    // is then shrunk towards the eye by the arrows' size, which looks the same from
    // the eye but makes the drawn arrow the size of the arrows it shoots.
    // On a phone it comes in from the right edge about four fifths of the way down and
    // rests on the bow about three quarters across.
    private static final float[] NOCK = {0.143f, -0.201f, -0.12f};
    private static final float[] AIM = {0f, 0f, -8f};
    private static final float GRIP_DEPTH = -0.8f;
    // Nearly upright, its top leaning in a little.
    private static final float CANT_DEGREES = 4f;
    // The grip, set so the arrow's line passes the bow's inner side (REST).
    private static final float[] GRIP;
    // The bow's length, and how far its tips bend back towards the archer when drawn and at rest.
    private static final float LENGTH = 1.4f;
    private static final float BEND_DRAWN = 0.22f;
    private static final float BEND_REST = 0.12f;
    // Where the arrow rests on the bow (the bow's own frame): its inner side, just above
    // the grip, clear of the leather.
    private static final float[] REST = {-0.042f, 0.03f, 0f};
    // The arrow's length (ArArrow at size 1) and its head: a slim flat blade, about the
    // shaft's width and a little more, lying level (seen nearly end-on from behind, a fine
    // dark sliver at the arrow's end rather than a broad diamond).
    private static final float ARROW = ArArrow.NOCK_TOP;
    private static final float HEAD_LENGTH = 0.05f;
    private static final float HEAD_WIDTH = 0.011f;
    private static final float HEAD_THICK = 0.0035f;
    private static final float[] HEAD_COLOR = {0.22f, 0.22f, 0.23f, 1f};
    // Steps between rest and full draw, for the string as the next arrow is drawn.
    private static final int STEPS = 6;

    private static final float[] WOOD = {0.46f, 0.29f, 0.16f, 1f};
    private static final float[] LEATHER = {0.2f, 0.13f, 0.08f, 1f};
    private static final float[] STRING = {0.9f, 0.88f, 0.82f, 1f};

    // The arrow's line in the camera's frame (life size): the rest, and the way it points.
    private static final float[] REST_EYE;
    private static final float[] AHEAD;
    private static final ArGl.Mesh[] LIMBS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh[] STRINGS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh GRIP_WRAP = limb(0.09f, 0f, 0.036f, 0.034f, 0.03f, 0.028f, 10);
    private static final ArGl.Mesh HEAD = head();

    static {
        AHEAD = normalize(AIM[0] - NOCK[0], AIM[1] - NOCK[1], AIM[2] - NOCK[2]);
        float along = (GRIP_DEPTH - NOCK[2]) / AHEAD[2];
        REST_EYE = new float[] {NOCK[0] + AHEAD[0] * along, NOCK[1] + AHEAD[1] * along, GRIP_DEPTH};
        double a = Math.toRadians(CANT_DEGREES);
        float c = (float) Math.cos(a), sn = (float) Math.sin(a);
        GRIP = new float[] {REST_EYE[0] - (REST[0] * c - REST[1] * sn), REST_EYE[1] - (REST[0] * sn + REST[1] * c), GRIP_DEPTH};
        for (int step = 0; step <= STEPS; step++) {
            float pull = step / (float) STEPS;
            float bend = BEND_REST + (BEND_DRAWN - BEND_REST) * pull;
            LIMBS[step] = limb(LENGTH / 2f, bend, 0.032f, 0.014f, 0.022f, 0.01f, 40);
            // At rest the string runs straight; drawn, it runs to the arrow's nock.
            STRINGS[step] = string(bend, step == 0 ? new float[] {0f, 0f, bend} : toBow(nockEye(pull)));
        }
    }

    /** A point in the camera's frame (life size), in the bow's own frame. */
    private static float[] toBow(float[] p) {
        double a = Math.toRadians(-CANT_DEGREES);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        float x = p[0] - GRIP[0], y = p[1] - GRIP[1];
        return new float[] {x * c - y * s, x * s + y * c, p[2] - GRIP[2]};
    }

    /** The arrow's nock (camera's frame, life size) drawn back pull (0 to 1) along its line. */
    private static float[] nockEye(float pull) {
        float drawn = (float) Math.sqrt(sq(REST_EYE[0] - NOCK[0]) + sq(REST_EYE[1] - NOCK[1]) + sq(REST_EYE[2] - NOCK[2]));
        float back = 0.05f + pull * (drawn - 0.05f);
        return new float[] {REST_EYE[0] - AHEAD[0] * back, REST_EYE[1] - AHEAD[1] * back, REST_EYE[2] - AHEAD[2] * back};
    }

    /**
     * The bow's frame in the world: the camera's (camera, a camera-to-world
     * matrix), shrunk by size towards the eye, moved to the grip and leaned in.
     */
    static float[] frame(float[] camera, float size) {
        float[] frame = camera.clone();
        Matrix.scaleM(frame, 0, size, size, size);
        Matrix.translateM(frame, 0, GRIP[0], GRIP[1], GRIP[2]);
        Matrix.rotateM(frame, 0, CANT_DEGREES, 0f, 0f, 1f);
        return frame;
    }

    /** Where the drawn arrow's point is, and the way it points (world), drawn back pull (0 to 1), for arrows of size. */
    static float[][] arrow(float[] camera, float pull, float size) {
        float[] nock = nockEye(pull);
        float[] tipEye = {(nock[0] + AHEAD[0] * ARROW) * size, (nock[1] + AHEAD[1] * ARROW) * size, (nock[2] + AHEAD[2] * ARROW) * size};
        float[] tip = new float[4];
        Matrix.multiplyMV(tip, 0, camera, 0, new float[] {tipEye[0], tipEye[1], tipEye[2], 1f}, 0);
        float[] ahead = new float[4];
        Matrix.multiplyMV(ahead, 0, camera, 0, new float[] {AHEAD[0], AHEAD[1], AHEAD[2], 0f}, 0);
        float[] way = normalize(ahead[0], ahead[1], ahead[2]);
        return new float[][] {{tip[0], tip[1], tip[2]}, way};
    }

    /**
     * The bow (limbs, grip and string, drawn back pull from 0 to 1) and, when
     * nocked, the arrow on its string in the chosen style, feather variant and
     * size, with its slim head.
     */
    static void addMeshes(float[] camera, float pull, ArPlace.Asset arrow, int variant, float scale, boolean nocked,
                          ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        int step = Math.max(0, Math.min(STEPS, Math.round(pull * STEPS)));
        if (!nocked) step = 0;
        float[] frame = frame(camera, scale);
        ArGl.MeshDraw limbs = ArGl.MeshDraw.solid(LIMBS[step], frame, WOOD);
        limbs.ambient = 0.62f;
        limbs.gloss = 0.18f;
        limbs.shine = 20f;
        meshes.add(limbs);
        ArGl.MeshDraw grip = ArGl.MeshDraw.solid(GRIP_WRAP, frame, LEATHER);
        grip.ambient = 0.6f;
        meshes.add(grip);
        ArGl.MeshDraw string = ArGl.MeshDraw.solid(STRINGS[step], frame, STRING);
        string.ambient = 0.85f;
        meshes.add(string);
        if (!nocked || arrow == null || step == 0) return;
        float[][] at = arrow(camera, step / (float) STEPS, scale);
        float[] back = {-at[1][0], -at[1][1], -at[1][2]};
        float[] side = normalize(-back[2], 0f, back[0]);
        if (Float.isNaN(side[0])) side = new float[] {1f, 0f, 0f};
        float[] z = {side[1] * back[2] - side[2] * back[1], side[2] * back[0] - side[0] * back[2], side[0] * back[1] - side[1] * back[0]};
        float[] shaft = {side[0], side[1], side[2], 0f, back[0], back[1], back[2], 0f, z[0], z[1], z[2], 0f,
            at[0][0], at[0][1], at[0][2], 1f};
        ArModels.addNocked(arrow, shaft, scale, variant, ready, meshes);
        float[] head = shaft.clone();
        Matrix.scaleM(head, 0, scale, scale, scale);
        ArGl.MeshDraw point = ArGl.MeshDraw.solid(HEAD, head, HEAD_COLOR);
        point.ambient = 0.5f;
        point.gloss = 0.35f;
        point.shine = 40f;
        meshes.add(point);
    }

    private static float sq(float v) {
        return v * v;
    }

    private static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[] {Float.NaN, Float.NaN, Float.NaN} : new float[] {x / length, y / length, z / length};
    }

    /** Where the bow's centre line is at t (-1 bottom tip to 1 top tip): up along y, bending back (+z) towards the tips. */
    private static float[] curve(float half, float bend, float t) {
        return new float[] {0f, t * half, bend * t * t};
    }

    /**
     * The limbs (or with bend 0 a straight grip) as one tube of flat, oval
     * section, wide across (x) and thin front to back, tapering from grip to tips.
     */
    private static ArGl.Mesh limb(float half, float bend, float wideGrip, float wideTip, float thickGrip, float thickTip, int rings) {
        int sides = 10;
        float[] vertices = new float[(rings + 1) * (sides + 1) * 8];
        short[] indices = new short[rings * sides * 6];
        int o = 0;
        for (int r = 0; r <= rings; r++) {
            float t = -1f + 2f * r / rings;
            float[] c = curve(half, bend, t);
            // The tangent, to turn each ring's section square to the limb.
            float[] d = normalize(0f, half, 2f * bend * t);
            float wide = wideGrip + (wideTip - wideGrip) * Math.abs(t);
            float thick = thickGrip + (thickTip - thickGrip) * Math.abs(t);
            for (int s = 0; s <= sides; s++) {
                double a = 2 * Math.PI * s / sides;
                float cx = (float) Math.cos(a), sz = (float) Math.sin(a);
                // The section's "front" axis is square to the tangent, in the y-z plane.
                float fy = -d[2], fz = d[1];
                vertices[o++] = c[0] + cx * wide;
                vertices[o++] = c[1] + sz * thick * fy;
                vertices[o++] = c[2] + sz * thick * fz;
                float[] n = normalize(cx / wide, sz * fy / thick, sz * fz / thick);
                vertices[o++] = n[0];
                vertices[o++] = n[1];
                vertices[o++] = n[2];
                vertices[o++] = s / (float) sides;
                vertices[o++] = r / (float) rings;
            }
        }
        int i = 0;
        for (int r = 0; r < rings; r++) {
            for (int s = 0; s < sides; s++) {
                int a = r * (sides + 1) + s;
                int b = a + sides + 1;
                indices[i++] = (short) a;
                indices[i++] = (short) b;
                indices[i++] = (short) (a + 1);
                indices[i++] = (short) (a + 1);
                indices[i++] = (short) b;
                indices[i++] = (short) (b + 1);
            }
        }
        return new ArGl.Mesh(vertices, indices);
    }

    /** The string from tip to tip by way of nock (the bow's own frame), as two thin tubes. */
    private static ArGl.Mesh string(float bend, float[] nock) {
        float half = LENGTH / 2f;
        float[] top = curve(half, bend, 1f);
        float[] bottom = curve(half, bend, -1f);
        float[][] ends = {top, nock, bottom};
        int sides = 5;
        float radius = 0.0018f;
        float[] vertices = new float[2 * 2 * (sides + 1) * 8];
        short[] indices = new short[2 * sides * 6];
        int o = 0, i = 0;
        for (int seg = 0; seg < 2; seg++) {
            float[] a = ends[seg], b = ends[seg + 1];
            float[] d = normalize(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
            float[] u = normalize(d[1], -d[0], 0f);
            if (Float.isNaN(u[0])) u = new float[] {1f, 0f, 0f};
            float[] v = {d[1] * u[2] - d[2] * u[1], d[2] * u[0] - d[0] * u[2], d[0] * u[1] - d[1] * u[0]};
            int start = o / 8;
            for (int end = 0; end < 2; end++) {
                float[] p = end == 0 ? a : b;
                for (int s = 0; s <= sides; s++) {
                    double ang = 2 * Math.PI * s / sides;
                    float cu = (float) Math.cos(ang), sv = (float) Math.sin(ang);
                    float nx = u[0] * cu + v[0] * sv, ny = u[1] * cu + v[1] * sv, nz = u[2] * cu + v[2] * sv;
                    vertices[o++] = p[0] + nx * radius;
                    vertices[o++] = p[1] + ny * radius;
                    vertices[o++] = p[2] + nz * radius;
                    vertices[o++] = nx;
                    vertices[o++] = ny;
                    vertices[o++] = nz;
                    vertices[o++] = s / (float) sides;
                    vertices[o++] = end;
                }
            }
            for (int s = 0; s < sides; s++) {
                int a0 = start + s, b0 = start + sides + 1 + s;
                indices[i++] = (short) a0;
                indices[i++] = (short) b0;
                indices[i++] = (short) (a0 + 1);
                indices[i++] = (short) (a0 + 1);
                indices[i++] = (short) b0;
                indices[i++] = (short) (b0 + 1);
            }
        }
        return new ArGl.Mesh(vertices, indices);
    }

    /**
     * The head in the arrow's frame (its point ahead, -Y; the shaft behind, +Y): a
     * slim flat blade, four faces to a point, tapering back to the shaft. Each face
     * is flat-shaded.
     */
    private static ArGl.Mesh head() {
        float[] apex = {0f, -HEAD_LENGTH, 0f};
        float[] tail = {0f, 0.02f, 0f};
        float[][] rim = {{HEAD_WIDTH, 0f, 0f}, {0f, 0f, HEAD_THICK}, {-HEAD_WIDTH, 0f, 0f}, {0f, 0f, -HEAD_THICK}};
        float[] vertices = new float[8 * 3 * 8];
        short[] indices = new short[8 * 3];
        int o = 0;
        for (int f = 0; f < 8; f++) {
            float[] a = f < 4 ? apex : tail;
            float[] b = rim[f % 4];
            float[] c = rim[(f + 1) % 4];
            if (f >= 4) {
                float[] swap = b;
                b = c;
                c = swap;
            }
            float[] e1 = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
            float[] e2 = {c[0] - a[0], c[1] - a[1], c[2] - a[2]};
            float[] n = normalize(e1[1] * e2[2] - e1[2] * e2[1], e1[2] * e2[0] - e1[0] * e2[2], e1[0] * e2[1] - e1[1] * e2[0]);
            for (float[] p : new float[][] {a, b, c}) {
                vertices[o++] = p[0];
                vertices[o++] = p[1];
                vertices[o++] = p[2];
                vertices[o++] = n[0];
                vertices[o++] = n[1];
                vertices[o++] = n[2];
                vertices[o++] = 0f;
                vertices[o++] = 0f;
            }
            indices[f * 3] = (short) (f * 3);
            indices[f * 3 + 1] = (short) (f * 3 + 1);
            indices[f * 3 + 2] = (short) (f * 3 + 2);
        }
        return new ArGl.Mesh(vertices, indices);
    }
}
