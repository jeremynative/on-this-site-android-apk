package com.nativelongisland.onthissite;

import android.opengl.Matrix;
import java.util.List;

/**
 * The bow for shooting arrows, seen first-person: a plain brown wooden bow
 * held upright a little left of centre and below the eye, its limbs running
 * off the top and bottom of the view, canted a little as archers hold it, and
 * the chosen arrow drawn back on its string, pointing at the crosshair. Drawn
 * in the 3D scene, after everything else, so it is in photos and videos and
 * under the buttons. No hand.
 */
final class ArBow {
    private ArBow() {}

    // A real bow and a full-length arrow (metres; x right, y up, -z ahead of the eye):
    // the grip at arm's length, a little left and below, the string drawn to the cheek.
    // The whole is then shrunk towards the eye by the arrows' size, which looks the
    // same from the eye but makes the drawn arrow the size of the arrows it shoots.
    private static final float[] GRIP = {-0.06f, -0.085f, -0.64f};
    private static final float CANT_DEGREES = -10f;
    // The bow's length, and how far its tips bend back towards the archer when drawn and at rest.
    private static final float LENGTH = 1.4f;
    private static final float BEND_DRAWN = 0.22f;
    private static final float BEND_REST = 0.12f;
    // How far the string is drawn back from the grip.
    static final float DRAW = 0.55f;
    // The arrow aims at this point straight ahead, where the crosshair is.
    private static final float[] AIM = {0f, 0f, -8f};
    // Steps between rest and full draw, for the string as the next arrow is drawn.
    private static final int STEPS = 6;

    private static final float[] WOOD = {0.46f, 0.29f, 0.16f, 1f};
    private static final float[] LEATHER = {0.2f, 0.13f, 0.08f, 1f};
    private static final float[] STRING = {0.9f, 0.88f, 0.82f, 1f};

    private static final ArGl.Mesh[] LIMBS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh[] STRINGS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh GRIP_WRAP = limb(0.09f, 0f, 0.036f, 0.034f, 0.03f, 0.028f, 10);

    static {
        for (int step = 0; step <= STEPS; step++) {
            float pull = step / (float) STEPS;
            float bend = BEND_REST + (BEND_DRAWN - BEND_REST) * pull;
            LIMBS[step] = limb(LENGTH / 2f, bend, 0.032f, 0.014f, 0.022f, 0.01f, 40);
            STRINGS[step] = string(bend, DRAW * pull);
        }
    }

    /**
     * The bow's frame in the world: the camera's (camera, a camera-to-world
     * matrix), shrunk by size towards the eye, moved to the grip and canted.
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
        float length = ArArrow.NOCK_TOP * size;
        float[] frame = frame(camera, size);
        float[] nock = local(frame, 0f, 0f, DRAW * pull);
        float[] aim = new float[4];
        Matrix.multiplyMV(aim, 0, camera, 0, new float[] {AIM[0], AIM[1], AIM[2], 1f}, 0);
        float[] ahead = normalize(aim[0] - nock[0], aim[1] - nock[1], aim[2] - nock[2]);
        float[] point = {nock[0] + ahead[0] * length, nock[1] + ahead[1] * length, nock[2] + ahead[2] * length};
        return new float[][] {point, ahead};
    }

    /**
     * The bow (limbs, grip and string, drawn back pull from 0 to 1) and, when
     * nocked, the arrow on its string in the chosen style, feather variant and size.
     */
    static void addMeshes(float[] camera, float pull, ArPlace.Asset arrow, int variant, float scale, boolean nocked,
                          ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        int step = Math.max(0, Math.min(STEPS, Math.round(pull * STEPS)));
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
        if (!nocked || arrow == null) return;
        float[][] at = arrow(camera, step / (float) STEPS, scale);
        float[] back = {-at[1][0], -at[1][1], -at[1][2]};
        float[] side = normalize(-back[2], 0f, back[0]);
        if (Float.isNaN(side[0])) side = new float[] {1f, 0f, 0f};
        float[] z = {side[1] * back[2] - side[2] * back[1], side[2] * back[0] - side[0] * back[2], side[0] * back[1] - side[1] * back[0]};
        float[] shot = {side[0], side[1], side[2], 0f, back[0], back[1], back[2], 0f, z[0], z[1], z[2], 0f,
            at[0][0], at[0][1], at[0][2], 1f};
        ArModels.addShot(arrow, shot, new float[] {0f, 1f, 0f}, scale, variant, true, ready, meshes);
    }

    private static float[] local(float[] frame, float x, float y, float z) {
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, frame, 0, new float[] {x, y, z, 1f}, 0);
        return new float[] {out[0], out[1], out[2]};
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

    /** The string from tip to tip, drawn back to the nock (pulled metres behind the grip), as two thin tubes. */
    private static ArGl.Mesh string(float bend, float pulled) {
        float half = LENGTH / 2f;
        float[] top = curve(half, bend, 1f);
        float[] bottom = curve(half, bend, -1f);
        // At rest the string runs straight between the tips, a little behind them.
        float[] nock = pulled > 0.001f ? new float[] {0f, 0f, pulled} : new float[] {0f, 0f, bend};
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
}
