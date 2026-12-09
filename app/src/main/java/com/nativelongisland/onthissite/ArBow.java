package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.Matrix;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * The bow for shooting arrows, seen first-person, no hands: a wooden self bow standing nearly
 * upright near the right edge of the view, and the chosen arrow on its string, pointing straight
 * at the crosshair and resting on the bow's inner side, with a slim dark steel head (Jeremy,
 * 2026-12-01: the old broad diamond by the bow was big and ugly). The bow keeps clear of the
 * crosshair, so the aim is never hidden. Drawn in the 3D scene after everything else, so it is in
 * photos and videos and under the buttons.
 *
 * Made real (Jeremy, 2026-12-02): ash wood grain photographed by Poly Haven (CC0) running along
 * flat-backed limbs that taper to the tips from a deeper handle that doesn't bend; the handle
 * wrapped in a spiral of overlapping leather strips (Poly Haven's brown leather, lit from its own
 * surface) bound with sinew at both ends; a three-ply twisted string with thread served round it
 * at the nock and a nocking point above the arrow. Textures: assets/ar/bow/, made by
 * research-workflow/ar-bow-realism-20261202/make_bow_textures.py.
 *
 * The visitor presses to draw (the arrow slides back along its line and the limbs bend), and
 * lets go to loose; pull runs from 0 (braced, the arrow on the string) to 1 (full draw).
 */
final class ArBow {
    private ArBow() {}

    static final String WOOD_TEXTURE = "bow:wood";
    static final String LEATHER_TEXTURE = "bow:leather";
    static final String STRING_TEXTURE = "bow:string";
    static final String SERVING_TEXTURE = "bow:serving";
    static final String[] TEXTURES = {WOOD_TEXTURE, LEATHER_TEXTURE, STRING_TEXTURE, SERVING_TEXTURE};

    // A real bow and a full-length arrow (metres; x right, y up, -z ahead of the eye).
    // At full draw the arrow is drawn back almost to the eye, its feathers off the bottom right
    // corner of the view, and points straight at the crosshair's far distance, so it is
    // foreshortened into the middle of the view. The bow stands where that line meets it at
    // arm's length, near the right edge, nearly upright. The whole is then shrunk towards the
    // eye by the arrows' size, which looks the same from the eye but makes the drawn arrow the
    // size of the arrows it shoots. Braced, the arrow sits forward on the same line, its nock on
    // the string.
    private static final float[] NOCK = {0.143f, -0.201f, -0.12f};
    private static final float[] AIM = {0f, 0f, -8f};
    private static final float GRIP_DEPTH = -0.8f;
    // Nearly upright, its top leaning in a little.
    private static final float CANT_DEGREES = 4f;
    // The grip, set so the arrow's line passes the bow's inner side (REST).
    private static final float[] GRIP;
    // The bow's length, and how far its tips bend back towards the archer when drawn and braced
    // (braced, the string stands this far behind the handle).
    private static final float LENGTH = 1.4f;
    private static final float BEND_DRAWN = 0.22f;
    private static final float BEND_REST = 0.12f;
    // The handle (this share of each half, from the middle) is stiff: only the limbs bend.
    private static final float HANDLE = 0.08f;
    // The handle's section (wide across, deep front to back) and the limbs' at their widest and at the tips.
    private static final float HANDLE_WIDE = 0.029f;
    private static final float HANDLE_DEEP = 0.030f;
    private static final float LIMB_WIDE = 0.040f;
    private static final float LIMB_DEEP = 0.016f;
    private static final float TIP_WIDE = 0.013f;
    private static final float TIP_DEEP = 0.010f;
    // The leather over the handle: this far round it, this long.
    private static final float WRAP_THICK = 0.0018f;
    private static final float WRAP_HALF = 0.055f;
    // The arrow's shaft radius, near enough, so it lies against the wrap.
    private static final float SHAFT_RADIUS = 0.0045f;
    // Where the arrow rests on the bow (the bow's own frame): its inner side, just above the
    // middle of the grip, against the leather.
    private static final float[] REST = {-(HANDLE_WIDE / 2f + WRAP_THICK + SHAFT_RADIUS), 0.03f, 0f};
    // The arrow's length (ArArrow at size 1) and its head: a slim flat blade, about the
    // shaft's width and a little more, lying level (seen nearly end-on from behind, a fine
    // dark sliver at the arrow's end rather than a broad diamond).
    private static final float ARROW = ArArrow.NOCK_TOP;
    private static final float HEAD_LENGTH = 0.05f;
    private static final float HEAD_WIDTH = 0.011f;
    private static final float HEAD_THICK = 0.0035f;
    private static final float[] HEAD_COLOR = {0.22f, 0.22f, 0.23f, 1f};
    // The string, the thread served round it at the nock, and the nocking point above the arrow.
    private static final float STRING_RADIUS = 0.0016f;
    private static final float SERVING_RADIUS = 0.0021f;
    private static final float SERVING_UP = 0.06f;
    private static final float SERVING_DOWN = 0.09f;
    private static final float NOCK_POINT_RADIUS = 0.0029f;
    // How long the string's and the serving's textures are along the string (they tile).
    private static final float STRING_TILE = 0.006f;
    private static final float SERVING_TILE = 0.004f;
    // Steps between braced and full draw: the limbs, string and arrow move in these.
    static final int STEPS = 32;

    // Before the textures are up, and if one can't be read: plain colours.
    private static final float[] WOOD = {0.46f, 0.29f, 0.16f, 1f};
    private static final float[] LEATHER = {0.2f, 0.13f, 0.08f, 1f};
    private static final float[] STRING = {0.9f, 0.88f, 0.82f, 1f};
    private static final float[] SERVING = {0.3f, 0.21f, 0.14f, 1f};
    private static final float[] WHITE = {1f, 1f, 1f, 1f};

    // The arrow's line in the camera's frame (life size): the rest, and the way it points.
    private static final float[] REST_EYE;
    private static final float[] AHEAD;
    // How far behind the rest the nock is braced (on the string) and at full draw.
    private static final float BRACED;
    private static final float DRAWN;
    // Made as first needed, a step at a time.
    private static final ArGl.Mesh[] LIMBS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh[] STRINGS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh[] SERVINGS = new ArGl.Mesh[STEPS + 1];
    private static final ArGl.Mesh WRAP = wrap();
    private static final ArGl.Mesh HEAD = head();

    static {
        AHEAD = normalize(AIM[0] - NOCK[0], AIM[1] - NOCK[1], AIM[2] - NOCK[2]);
        float along = (GRIP_DEPTH - NOCK[2]) / AHEAD[2];
        REST_EYE = new float[] {NOCK[0] + AHEAD[0] * along, NOCK[1] + AHEAD[1] * along, GRIP_DEPTH};
        double a = Math.toRadians(CANT_DEGREES);
        float c = (float) Math.cos(a), sn = (float) Math.sin(a);
        GRIP = new float[] {REST_EYE[0] - (REST[0] * c - REST[1] * sn), REST_EYE[1] - (REST[0] * sn + REST[1] * c), GRIP_DEPTH};
        DRAWN = (float) Math.sqrt(sq(REST_EYE[0] - NOCK[0]) + sq(REST_EYE[1] - NOCK[1]) + sq(REST_EYE[2] - NOCK[2]));
        // Braced, the nock is on the string, which stands BEND_REST behind the handle.
        BRACED = BEND_REST / -AHEAD[2];
    }

    /** The bow's textures (assets/ar/bow/). */
    static Bitmap texture(String key, Resources resources) {
        String name = key.substring("bow:".length());
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        try (InputStream in = resources.getAssets().open("ar/bow/bow-" + name + ".webp")) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap != null) return bitmap;
        } catch (IOException error) {
            throw new IllegalStateException("bow texture " + name + " missing", error);
        }
        throw new IllegalStateException("bow texture " + name + " unreadable");
    }

    /** The string's and the serving's textures tile along them. */
    static boolean repeats(String key) {
        return STRING_TEXTURE.equals(key) || SERVING_TEXTURE.equals(key);
    }

    /** pull (0 to 1) to the nearest step the bow is drawn in. */
    static float stepped(float pull) {
        return Math.round(Math.max(0f, Math.min(1f, pull)) * STEPS) / (float) STEPS;
    }

    /** A point in the camera's frame (life size), in the bow's own frame. */
    private static float[] toBow(float[] p) {
        double a = Math.toRadians(-CANT_DEGREES);
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        float x = p[0] - GRIP[0], y = p[1] - GRIP[1];
        return new float[] {x * c - y * s, x * s + y * c, p[2] - GRIP[2]};
    }

    /** The arrow's nock (camera's frame, life size) drawn back pull (0 braced to 1 full) along its line. */
    private static float[] nockEye(float pull) {
        float back = BRACED + pull * (DRAWN - BRACED);
        return new float[] {REST_EYE[0] - AHEAD[0] * back, REST_EYE[1] - AHEAD[1] * back, REST_EYE[2] - AHEAD[2] * back};
    }

    /** How far the tips bend back at pull. */
    private static float bend(float pull) {
        return BEND_REST + (BEND_DRAWN - BEND_REST) * pull;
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

    /** Where the grip's middle is (world), for the bow in the camera's frame at size. */
    static float[] gripAt(float[] camera, float size) {
        float[] at = new float[4];
        Matrix.multiplyMV(at, 0, frame(camera, size), 0, new float[] {0f, 0f, 0f, 1f}, 0);
        return new float[] {at[0], at[1], at[2]};
    }

    /** Where the drawn arrow's point is, and the way it points (world), drawn back pull (0 to 1), for arrows of size. */
    static float[][] arrow(float[] camera, float pull, float size) {
        float[] nock = nockEye(stepped(pull));
        float[] tipEye = {(nock[0] + AHEAD[0] * ARROW) * size, (nock[1] + AHEAD[1] * ARROW) * size, (nock[2] + AHEAD[2] * ARROW) * size};
        float[] tip = new float[4];
        Matrix.multiplyMV(tip, 0, camera, 0, new float[] {tipEye[0], tipEye[1], tipEye[2], 1f}, 0);
        float[] ahead = new float[4];
        Matrix.multiplyMV(ahead, 0, camera, 0, new float[] {AHEAD[0], AHEAD[1], AHEAD[2], 0f}, 0);
        float[] way = normalize(ahead[0], ahead[1], ahead[2]);
        return new float[][] {{tip[0], tip[1], tip[2]}, way};
    }

    /**
     * The bow (limbs, wrapped grip and string, drawn back pull from 0 braced to 1 full) and, when
     * nocked, the arrow on its string in the chosen style, feather variant and size, with its slim
     * head. Not nocked (just loosed), the string is back at brace with no arrow on it.
     */
    static void addMeshes(float[] camera, float pull, ArPlace.Asset arrow, int variant, float scale, boolean nocked,
                          ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        int step = Math.round(Math.max(0f, Math.min(1f, pull)) * STEPS);
        if (!nocked) step = 0;
        float drawn = step / (float) STEPS;
        float[] frame = frame(camera, scale);
        ArGl.MeshDraw limbs = draw(limbs(step), frame, WOOD_TEXTURE, WOOD, ready);
        limbs.ambient = 0.62f;
        limbs.gloss = 0.22f;
        limbs.shine = 24f;
        meshes.add(limbs);
        ArGl.MeshDraw grip = draw(WRAP, frame, LEATHER_TEXTURE, LEATHER, ready);
        grip.ambient = 0.6f;
        grip.gloss = 0.08f;
        grip.shine = 12f;
        meshes.add(grip);
        ArGl.MeshDraw string = draw(strings(step), frame, STRING_TEXTURE, STRING, ready);
        string.ambient = 0.85f;
        meshes.add(string);
        ArGl.MeshDraw serving = draw(servings(step), frame, SERVING_TEXTURE, SERVING, ready);
        serving.ambient = 0.7f;
        serving.gloss = 0.1f;
        meshes.add(serving);
        if (!nocked || arrow == null) return;
        float[][] at = arrow(camera, drawn, scale);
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

    /** Textured once its texture is up, else plainly coloured. */
    private static ArGl.MeshDraw draw(ArGl.Mesh mesh, float[] frame, String texture, float[] plain, ArModels.Ready ready) {
        if (!ready.has(texture)) return ArGl.MeshDraw.solid(mesh, frame, plain);
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(mesh, frame, texture);
        draw.color = WHITE;
        return draw;
    }

    /** Lets go of the meshes kept between AR visits; the next visit builds them again (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        java.util.Arrays.fill(LIMBS, null);
        java.util.Arrays.fill(STRINGS, null);
        java.util.Arrays.fill(SERVINGS, null);
    }

    private static synchronized ArGl.Mesh limbs(int step) {
        if (LIMBS[step] == null) LIMBS[step] = limbMesh(bend(step / (float) STEPS));
        return LIMBS[step];
    }

    private static synchronized ArGl.Mesh strings(int step) {
        if (STRINGS[step] == null) {
            float pull = step / (float) STEPS;
            STRINGS[step] = stringMesh(bend(pull), toBow(nockEye(pull)), STRING_RADIUS, STRING_TILE);
        }
        return STRINGS[step];
    }

    private static synchronized ArGl.Mesh servings(int step) {
        if (SERVINGS[step] == null) {
            float pull = step / (float) STEPS;
            SERVINGS[step] = servingMesh(bend(pull), toBow(nockEye(pull)));
        }
        return SERVINGS[step];
    }

    private static float sq(float v) {
        return v * v;
    }

    private static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[] {Float.NaN, Float.NaN, Float.NaN} : new float[] {x / length, y / length, z / length};
    }

    private static float smooth(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    /** How much of the tips' bend a point at t (-1 bottom tip to 1 top tip) has: none in the stiff handle. */
    private static float bendShare(float t) {
        float out = Math.max(0f, Math.abs(t) - HANDLE) / (1f - HANDLE);
        return out * out;
    }

    /** Where the bow's centre line is at t: up along y, bending back (+z) towards the tips. */
    private static float[] curve(float bend, float t) {
        return new float[] {0f, t * LENGTH / 2f, bend * bendShare(t)};
    }

    /** The section's width (across) and depth (front to back) at t: the handle, its fades, the limbs, the tips. */
    private static float[] section(float t) {
        float a = Math.abs(t);
        float fade = smooth(HANDLE, HANDLE + 0.09f, a);
        float out = Math.max(0f, (a - HANDLE - 0.09f) / (1f - HANDLE - 0.09f));
        float taper = (float) Math.pow(out, 1.15f);
        float wide = LIMB_WIDE + (TIP_WIDE - LIMB_WIDE) * taper;
        float deep = LIMB_DEEP + (TIP_DEEP - LIMB_DEEP) * taper;
        return new float[] {HANDLE_WIDE + (wide - HANDLE_WIDE) * fade, HANDLE_DEEP + (deep - HANDLE_DEEP) * fade};
    }

    /**
     * A point round a section, at angle a (0 at the outer side, +x): across x, and front to back,
     * the belly (towards the archer, +front) rounded and the back (towards the target) nearly flat.
     */
    private static float[] round(float wide, float deep, double a) {
        float x = (float) Math.cos(a) * wide / 2f;
        double s = Math.sin(a);
        float f = s >= 0 ? (float) (s * deep * 0.56f) : (float) (-Math.pow(-s, 0.45) * deep * 0.44f);
        return new float[] {x, f};
    }

    /**
     * The bow from tip to tip as one tube of D-shaped section (flat back, round belly), tapering
     * from the handle to the tips, bent back by bend at the tips; the wood's grain runs along it
     * (texture v), round it u.
     */
    private static ArGl.Mesh limbMesh(float bend) {
        return tube(bend, 72, 16, 0f, -1f, 1f);
    }

    /** The leather over the handle, a little proud of the wood, from end to end of the wrap. */
    private static ArGl.Mesh wrap() {
        float t = WRAP_HALF / (LENGTH / 2f);
        return tube(0f, 10, 20, WRAP_THICK, -t, t);
    }

    private static ArGl.Mesh tube(float bend, int rings, int sides, float proud, float from, float to) {
        float[] vertices = new float[(rings + 1) * (sides + 1) * 8];
        short[] indices = new short[rings * sides * 6];
        int o = 0;
        for (int r = 0; r <= rings; r++) {
            float t = from + (to - from) * r / rings;
            float[] c = curve(bend, t);
            // The tangent, to turn each ring's section square to the bow.
            float dt = 0.001f;
            float[] ahead = curve(bend, t + dt), behind = curve(bend, t - dt);
            float[] d = normalize(0f, ahead[1] - behind[1], ahead[2] - behind[2]);
            // The section's front (towards the archer) is square to the tangent, in the y-z plane.
            float fy = -d[2], fz = d[1];
            float[] size = section(t);
            float wide = size[0] + 2f * proud, deep = size[1] + 2f * proud;
            for (int s = 0; s <= sides; s++) {
                double a = 2 * Math.PI * s / sides;
                float[] p = round(wide, deep, a);
                float[] p1 = round(wide, deep, a + 0.01), p0 = round(wide, deep, a - 0.01);
                // Outward in the section's plane: the curve's way round, turned a quarter.
                float nx = p1[1] - p0[1], nf = -(p1[0] - p0[0]);
                float[] n = normalize(nx, nf * fy, nf * fz);
                vertices[o++] = c[0] + p[0];
                vertices[o++] = c[1] + p[1] * fy;
                vertices[o++] = c[2] + p[1] * fz;
                vertices[o++] = n[0];
                vertices[o++] = n[1];
                vertices[o++] = n[2];
                vertices[o++] = s / (float) sides;
                vertices[o++] = (t + 1f) / 2f;
            }
        }
        if (proud > 0f) {
            // The wrap's texture runs from its own bottom end to its top.
            for (int r = 0; r <= rings; r++) {
                for (int s = 0; s <= sides; s++) vertices[(r * (sides + 1) + s) * 8 + 7] = r / (float) rings;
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

    /** Where the string is tied at the top (1) or bottom (-1) tip, on the belly, a little in from the end. */
    private static float[] tie(float bend, float end) {
        float t = end * 0.975f;
        float[] c = curve(bend, t);
        float[] size = section(t);
        c[2] += size[1] * 0.5f;
        return c;
    }

    /**
     * The string from tip to tip by way of nock (the bow's own frame), as round tubes of radius,
     * its texture tiling every tile metres along it.
     */
    private static ArGl.Mesh stringMesh(float bend, float[] nock, float radius, float tile) {
        float[][] points = {tie(bend, 1f), nock, tie(bend, -1f)};
        Tubes tubes = new Tubes(points.length - 1);
        float along = 0f;
        for (int seg = 0; seg + 1 < points.length; seg++) {
            tubes.add(points[seg], points[seg + 1], radius, along / tile, tile);
            along += distance(points[seg], points[seg + 1]);
        }
        return tubes.mesh();
    }

    /**
     * Thread served round the string about the nock (up SERVING_UP, down SERVING_DOWN), and the
     * nocking point: a few tighter turns just above the arrow.
     */
    private static ArGl.Mesh servingMesh(float bend, float[] nock) {
        float[] top = tie(bend, 1f);
        float[] bottom = tie(bend, -1f);
        float[] up = toward(nock, top, SERVING_UP);
        float[] down = toward(nock, bottom, SERVING_DOWN);
        float[] pointFrom = toward(nock, top, 0.0065f);
        float[] pointTo = toward(nock, top, 0.0125f);
        Tubes tubes = new Tubes(3);
        tubes.add(up, nock, SERVING_RADIUS, 0f, SERVING_TILE);
        tubes.add(nock, down, SERVING_RADIUS, SERVING_UP / SERVING_TILE, SERVING_TILE);
        tubes.add(pointFrom, pointTo, NOCK_POINT_RADIUS, 0f, SERVING_TILE * 0.6f);
        return tubes.mesh();
    }

    private static float[] toward(float[] from, float[] to, float metres) {
        float[] d = normalize(to[0] - from[0], to[1] - from[1], to[2] - from[2]);
        return new float[] {from[0] + d[0] * metres, from[1] + d[1] * metres, from[2] + d[2] * metres};
    }

    private static float distance(float[] a, float[] b) {
        return (float) Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2]));
    }

    /** Straight round tubes, one mesh. */
    private static final class Tubes {
        private static final int SIDES = 8;
        private final float[] vertices;
        private final short[] indices;
        private int o, i;

        Tubes(int count) {
            vertices = new float[count * 2 * (SIDES + 1) * 8];
            indices = new short[count * SIDES * 6];
        }

        /** From a to b, its texture starting at v0 and tiling every tile metres. */
        void add(float[] a, float[] b, float radius, float v0, float tile) {
            float[] d = normalize(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
            float[] u = normalize(d[1], -d[0], 0f);
            if (Float.isNaN(u[0])) u = new float[] {1f, 0f, 0f};
            float[] w = {d[1] * u[2] - d[2] * u[1], d[2] * u[0] - d[0] * u[2], d[0] * u[1] - d[1] * u[0]};
            float v1 = v0 + distance(a, b) / tile;
            int start = o / 8;
            for (int end = 0; end < 2; end++) {
                float[] p = end == 0 ? a : b;
                for (int s = 0; s <= SIDES; s++) {
                    double ang = 2 * Math.PI * s / SIDES;
                    float cu = (float) Math.cos(ang), sw = (float) Math.sin(ang);
                    float nx = u[0] * cu + w[0] * sw, ny = u[1] * cu + w[1] * sw, nz = u[2] * cu + w[2] * sw;
                    vertices[o++] = p[0] + nx * radius;
                    vertices[o++] = p[1] + ny * radius;
                    vertices[o++] = p[2] + nz * radius;
                    vertices[o++] = nx;
                    vertices[o++] = ny;
                    vertices[o++] = nz;
                    vertices[o++] = s / (float) SIDES;
                    vertices[o++] = end == 0 ? v0 : v1;
                }
            }
            for (int s = 0; s < SIDES; s++) {
                int a0 = start + s, b0 = start + SIDES + 1 + s;
                indices[i++] = (short) a0;
                indices[i++] = (short) b0;
                indices[i++] = (short) (a0 + 1);
                indices[i++] = (short) (a0 + 1);
                indices[i++] = (short) b0;
                indices[i++] = (short) (b0 + 1);
            }
        }

        ArGl.Mesh mesh() {
            return new ArGl.Mesh(vertices, indices);
        }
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
