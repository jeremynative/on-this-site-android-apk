package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.opengl.Matrix;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The red LANDBACK flags from the Place drawer (Jeremy approved all ten concepts, 2026-11-30;
 * research-workflow/ar-landback-flag-20261130): a war banner on a crossbar (clean or lightly
 * worn), a wide war banner, a flag on a cedar pole, one tied to a branch, a banner tied between
 * two poles, and a lightly worn flag on a metal pole. The lettering is our own hand-brushed
 * LANDBACK, in the spirit of the hand-painted movement banners. Three golf-hole flags too (Jeremy,
 * 2026-11-30): a 7 ft (2.13 m) fibreglass flagstick in the cup and a 20 by 14 in flag sleeved on
 * at its top; red on a black and white banded stick, red on a white stick, black on a banded one.
 *
 * The cloth is real simulated cloth, played back: Blender simulated each flag through a whole
 * 20 s round of wind (flags_cycle.py; the cloth kept from passing through itself or its pole):
 * a short rest, the wind rising, blowing for about ten seconds with a lull, falling, and at rest
 * again. Its motion is stored as a mean shape and 48 motion components with their weights at
 * every 24th of a second (pack_cycle.py, assets/ar/landback/<id>.bin). The cloth is
 * double-sided: from behind, its words read the right way.
 *
 * (Until APK PR 310 the app blended four still shapes, rest, breeze and two gust moments, with a
 * made-up flutter on top: on its way to rest the cloth shrank, turned inside out and passed
 * through itself, and Jeremy saw it glitch; before PR 309 the flutter also shook.)
 *
 * Frame: the pole's foot at the origin, Y up, the visitor towards +Z; a flag flies to +X.
 */
final class ArLandback {
    private ArLandback() {}

    enum Rig { CROSSBAR, POLE_WOOD, POLE_METAL, BRANCH, TWO_POLES, GOLF }

    /** One flag: its id, its name in the drawer, how it is hung, and its sizes (metres, at scale 1). */
    static final class Design {
        final String id;
        final String label;
        final Rig rig;
        // A crossbar's or two poles' banner width, the top (crossbar or highest tie) and the cloth's height.
        final float wide;
        final float top;
        final float high;

        Design(String id, String label, Rig rig, float wide, float top, float high) {
            this.id = id;
            this.label = label;
            this.rig = rig;
            this.wide = wide;
            this.top = top;
            this.high = high;
        }
    }

    static final Design[] DESIGNS = {
        new Design("war-banner", "War banner", Rig.CROSSBAR, 1.0f, 3.0f, 1.55f),
        new Design("war-banner-worn", "War banner, worn", Rig.CROSSBAR, 1.0f, 3.0f, 1.55f),
        new Design("wide-war-banner", "Wide war banner", Rig.CROSSBAR, 1.7f, 3.0f, 1.05f),
        new Design("cedar-pole", "Cedar flagpole", Rig.POLE_WOOD, 1.6f, 3.6f, 1.0f),
        new Design("branch", "Tied to a branch", Rig.BRANCH, 1.3f, 2.9f, 0.85f),
        new Design("two-poles", "Between two poles", Rig.TWO_POLES, 2.6f, 2.5f, 1.0f),
        new Design("metal-pole-worn", "Metal flagpole, worn", Rig.POLE_METAL, 1.6f, 3.6f, 1.0f),
        new Design("golf-striped", "Golf flag, striped stick", Rig.GOLF, 0.51f, 2.13f, 0.36f),
        new Design("golf-white", "Golf flag, white stick", Rig.GOLF, 0.51f, 2.13f, 0.36f),
        new Design("golf-black", "Golf flag, black", Rig.GOLF, 0.51f, 2.13f, 0.36f),
    };

    static Design design(String id) {
        for (Design d : DESIGNS) if (d.id.equals(id)) return d;
        return DESIGNS[0];
    }

    private static final String DIR = "ar/landback/";
    private static final String WOOD = "lb:wood";
    private static final String ROPE = "lb:rope";
    private static final String METAL = "lb:metal";
    private static final String GOLD = "lb:gold";
    private static final String WHITE = "lb:white";
    private static final String BLACK = "lb:black";
    // Plain cloth for the sleeves (a banner's round its crossbar, a golf flag's round its stick).
    private static final String RED_CLOTH = "lb:redcloth";
    private static final String BLACK_CLOTH = "lb:blackcloth";

    static String clothTexture(Design d) {
        return "lb:" + d.id;
    }

    /** Its height and width (metres at scale 1), for its tap box. */
    static float height(Design d) {
        return d.rig == Rig.CROSSBAR ? d.top + 0.5f : d.top + 0.3f;
    }

    static float width(Design d) {
        return d.rig == Rig.TWO_POLES ? d.wide + 0.4f : d.rig == Rig.CROSSBAR ? d.wide + 0.3f : d.wide + 0.2f;
    }

    // ---- The wind ----

    // One round of the wind (seconds), as simulated: at rest to 2 s, the wind rising to 5 s,
    // blowing to 15 s with a lull round 10.5 s, falling to 18 s, at rest to 20 s. The app's clock
    // (ArActivity.placeSeconds) starts again every 600 s, a whole number of rounds.
    static final float LOOP = 20f;

    /** Each flag its own time in the wind, so two placed side by side don't move as one. */
    private static float phase(Design d) {
        return (d.id.hashCode() & 0xffff) / 65535f * LOOP;
    }

    /** A time (seconds) when the flag is at rest, and one when the wind has it out (for QA views). */
    static float restTime(Design d) {
        return 1f - phase(d) + LOOP * 4;
    }

    static float gustTime(Design d) {
        return 12.5f - phase(d) + LOOP * 4;
    }

    /** A time while the wind rises (step 0 to 1: 2 to 5.5 s into the round), for QA views. */
    static float riseTime(Design d, float step) {
        return 2f + step * 3.5f - phase(d) + LOOP * 4;
    }

    /** A time while the wind falls and the flag comes to rest (step 0 to 1: 15 to 18.5 s), for QA views. */
    static float fallTime(Design d, float step) {
        return 15f + step * 3.5f - phase(d) + LOOP * 4;
    }

    // ---- The cloth ----

    /**
     * A flag's cloth: its grid; its simulated round as a mean shape, motion components and each
     * frame's weights; and the mesh redrawn each frame, SUBDIVIDE times finer than the grid.
     */
    private static final class Cloth {
        int columns;
        int rows;
        int frames;
        float fps;
        float loop;
        float[] mean;
        float[][] basis;
        float[][] weights;
        float[] at;
        float[] points;
        int fineColumns;
        int fineRows;
        float[] across;
        float[] fine;
        float[] normal;
        float[] smoothed;
        float[] data;
        ArGl.Mesh mesh;
        float lastTime = Float.NaN;
    }

    // The drawn cloth is this many times finer than the simulated grid (smooth curves through
    // its points), and its normals are smoothed over their neighbours: on the coarse grid, with
    // the stored motion's small rounding, each cell caught the light at its own angle, and in a
    // bright room Jeremy saw squares and rectangles over the flag (2026-12-01).
    private static final int SUBDIVIDE = 3;

    private static final Map<String, Cloth> CLOTHS = new HashMap<>();
    private static final Map<String, ArGl.Mesh[]> HARDWARE = new HashMap<>();
    private static volatile Resources resources;

    /** Lets go of the meshes kept between AR visits; the next visit builds them again (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        CLOTHS.clear();
        HARDWARE.clear();
    }

    private static Cloth cloth(Design d) {
        return cloth(DIR + d.id + ".bin");
    }

    /** Where cloth files are read from: set by AR and its QA pictures as they start. */
    static void setResources(Resources res) {
        if (res != null) resources = res;
    }

    /**
     * Another flag's simulated wind round, played the same way (Jeremy, 2026-12-01: the
     * Shinnecock flags and the land banners, ArModels, to move like the LANDBACK flags): its
     * cloth at time t (seconds, the app's clock), in its pole's frame, or null until it can be
     * read. Every copy of one cloth moves as one, at its own place in the round (from its path).
     */
    static ArGl.Mesh clothAt(String path, float t) {
        Cloth c = cloth(path);
        if (c == null) return null;
        float at = t + clothPhase(path);
        if (at != c.lastTime) {
            shape(c, at);
            c.mesh.vertices.position(0);
            c.mesh.vertices.put(c.data).position(0);
            c.lastTime = at;
        }
        return c.mesh;
    }

    /** A time (the app's clock) at which a cloth is the given second into its round, for QA pictures. */
    static float clothTime(String path, float second) {
        return second - clothPhase(path) + LOOP * 4;
    }

    private static float clothPhase(String path) {
        return (path.hashCode() & 0xffff) / 65535f * LOOP;
    }

    private static synchronized Cloth cloth(String path) {
        Cloth c = CLOTHS.get(path);
        if (c != null || resources == null) return c;
        ByteBuffer data;
        try (InputStream in = resources.getAssets().open(path)) {
            data = ByteBuffer.wrap(readAll(in)).order(ByteOrder.LITTLE_ENDIAN);
        } catch (IOException error) {
            return null;
        }
        if (data.getInt() != 0x464c544f) return null; // "OTLF"
        int version = data.getInt();
        if (version != 2 && version != 3) return null;
        c = new Cloth();
        c.columns = data.getInt();
        c.rows = data.getInt();
        c.frames = data.getInt();
        c.fps = data.getInt();
        int components = data.getInt();
        c.loop = data.getFloat();
        int n = c.columns * c.rows;
        c.mean = new float[n * 3];
        c.basis = new float[components][n * 3];
        c.weights = new float[c.frames][components];
        float[] scale = new float[components];
        if (version == 3) {
            readDeltas(c, data, components, scale);
        } else {
            for (int i = 0; i < n * 3; i++) c.mean[i] = data.getShort() / 5000f;
            for (int k = 0; k < components; k++) scale[k] = data.getFloat();
            for (int k = 0; k < components; k++) {
                for (int i = 0; i < n * 3; i++) c.basis[k][i] = data.get() * scale[k];
            }
            for (int k = 0; k < components; k++) scale[k] = data.getFloat();
            for (int f = 0; f < c.frames; f++) {
                for (int k = 0; k < components; k++) c.weights[f][k] = data.getShort() * scale[k];
            }
        }
        c.at = new float[components];
        c.points = new float[n * 3];
        c.fineColumns = (c.columns - 1) * SUBDIVIDE + 1;
        c.fineRows = (c.rows - 1) * SUBDIVIDE + 1;
        int fine = c.fineColumns * c.fineRows;
        c.across = new float[c.rows * c.fineColumns * 3];
        c.fine = new float[fine * 3];
        c.normal = new float[fine * 3];
        c.smoothed = new float[fine * 3];
        c.data = new float[fine * 8];
        for (int j = 0; j < c.fineRows; j++) {
            for (int i = 0; i < c.fineColumns; i++) {
                int o = (j * c.fineColumns + i) * 8;
                c.data[o + 6] = i / (float) (c.fineColumns - 1);
                c.data[o + 7] = j / (float) (c.fineRows - 1);
            }
        }
        short[] triangles = new short[(c.fineColumns - 1) * (c.fineRows - 1) * 6];
        int t = 0;
        for (int j = 0; j < c.fineRows - 1; j++) {
            for (int i = 0; i < c.fineColumns - 1; i++) {
                int a = j * c.fineColumns + i;
                int below = a + c.fineColumns;
                triangles[t++] = (short) a;
                triangles[t++] = (short) below;
                triangles[t++] = (short) (a + 1);
                triangles[t++] = (short) below;
                triangles[t++] = (short) (below + 1);
                triangles[t++] = (short) (a + 1);
            }
        }
        shape(c, 0f);
        c.mesh = new ArGl.Mesh(c.data, triangles);
        CLOTHS.put(path, c);
        return c;
    }

    /**
     * The cloth t seconds into its round: the weights at that moment, eased between the
     * simulated frames (Catmull-Rom, round the loop), make its shape (the mean plus each motion
     * component times its weight); that shape drawn SUBDIVIDE times finer along smooth curves
     * through its points; then its normals, smoothed over their neighbours.
     */
    private static void shape(Cloth c, float t) {
        float f = ((t % c.loop + c.loop) % c.loop) * c.fps;
        int i1 = (int) f;
        float a = f - i1;
        i1 %= c.frames;
        int i0 = (i1 - 1 + c.frames) % c.frames;
        int i2 = (i1 + 1) % c.frames;
        int i3 = (i1 + 2) % c.frames;
        float[][] w = c.weights;
        for (int k = 0; k < c.at.length; k++) {
            float p0 = w[i0][k];
            float p1 = w[i1][k];
            float p2 = w[i2][k];
            float p3 = w[i3][k];
            c.at[k] = 0.5f * (2f * p1 + (p2 - p0) * a + (2f * p0 - 5f * p1 + 4f * p2 - p3) * a * a
                + (3f * p1 - p0 - 3f * p2 + p3) * a * a * a);
        }
        float[] p = c.points;
        System.arraycopy(c.mean, 0, p, 0, p.length);
        for (int k = 0; k < c.at.length; k++) {
            float weight = c.at[k];
            float[] b = c.basis[k];
            for (int i = 0; i < p.length; i++) p[i] += weight * b[i];
        }
        // Finer: along each simulated row, then down each fine column.
        int fc = c.fineColumns;
        for (int j = 0; j < c.rows; j++) {
            for (int i = 0; i < fc; i++) {
                float s = i / (float) SUBDIVIDE;
                int k = Math.min((int) s, c.columns - 2);
                float a2 = s - k;
                int k0 = Math.max(0, k - 1), k3 = Math.min(c.columns - 1, k + 2);
                for (int x = 0; x < 3; x++) {
                    c.across[(j * fc + i) * 3 + x] = curve(p[(j * c.columns + k0) * 3 + x], p[(j * c.columns + k) * 3 + x],
                        p[(j * c.columns + k + 1) * 3 + x], p[(j * c.columns + k3) * 3 + x], a2);
                }
            }
        }
        for (int j = 0; j < c.fineRows; j++) {
            float s = j / (float) SUBDIVIDE;
            int k = Math.min((int) s, c.rows - 2);
            float a2 = s - k;
            int k0 = Math.max(0, k - 1), k3 = Math.min(c.rows - 1, k + 2);
            for (int i = 0; i < fc; i++) {
                for (int x = 0; x < 3; x++) {
                    c.fine[(j * fc + i) * 3 + x] = curve(c.across[(k0 * fc + i) * 3 + x], c.across[(k * fc + i) * 3 + x],
                        c.across[((k + 1) * fc + i) * 3 + x], c.across[(k3 * fc + i) * 3 + x], a2);
                }
            }
        }
        normals(fc, c.fineRows, c.fine, c.normal, 3, 0);
        // Smoothed over their neighbours (twice), so no cell catches the light on its own.
        float[] from = c.normal;
        float[] to = c.smoothed;
        for (int pass = 0; pass < 2; pass++) {
            for (int j = 0; j < c.fineRows; j++) {
                for (int i = 0; i < fc; i++) {
                    int o = (j * fc + i) * 3;
                    int l = (j * fc + Math.max(0, i - 1)) * 3;
                    int r = (j * fc + Math.min(fc - 1, i + 1)) * 3;
                    int u = (Math.max(0, j - 1) * fc + i) * 3;
                    int b = (Math.min(c.fineRows - 1, j + 1) * fc + i) * 3;
                    float nx = 2f * from[o] + from[l] + from[r] + from[u] + from[b];
                    float ny = 2f * from[o + 1] + from[l + 1] + from[r + 1] + from[u + 1] + from[b + 1];
                    float nz = 2f * from[o + 2] + from[l + 2] + from[r + 2] + from[u + 2] + from[b + 2];
                    float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (len < 1e-9f) len = 1f;
                    to[o] = nx / len;
                    to[o + 1] = ny / len;
                    to[o + 2] = nz / len;
                }
            }
            float[] swap = from;
            from = to;
            to = swap;
        }
        int n = fc * c.fineRows;
        for (int k = 0; k < n; k++) {
            c.data[k * 8] = c.fine[k * 3];
            c.data[k * 8 + 1] = c.fine[k * 3 + 1];
            c.data[k * 8 + 2] = c.fine[k * 3 + 2];
            c.data[k * 8 + 3] = from[k * 3];
            c.data[k * 8 + 4] = from[k * 3 + 1];
            c.data[k * 8 + 5] = from[k * 3 + 2];
        }
    }

    /** A smooth curve (Catmull-Rom) through four points, a of the way from the second to the third. */
    private static float curve(float p0, float p1, float p2, float p3, float a) {
        return 0.5f * (2f * p1 + (p2 - p0) * a + (2f * p0 - 5f * p1 + 4f * p2 - p3) * a * a + (3f * p1 - p0 - 3f * p2 + p3) * a * a * a);
    }

    /** Each point's normal across a grid (columns by rows), from its neighbours: into out, every stride floats from offset. */
    private static void normals(int columns, int rows, float[] p, float[] out, int stride, int offset) {
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < columns; i++) {
                int l = j * columns + Math.max(0, i - 1);
                int r = j * columns + Math.min(columns - 1, i + 1);
                int u = Math.max(0, j - 1) * columns + i;
                int b = Math.min(rows - 1, j + 1) * columns + i;
                float ax = p[r * 3] - p[l * 3];
                float ay = p[r * 3 + 1] - p[l * 3 + 1];
                float az = p[r * 3 + 2] - p[l * 3 + 2];
                float bx = p[b * 3] - p[u * 3];
                float by = p[b * 3 + 1] - p[u * 3 + 1];
                float bz = p[b * 3 + 2] - p[u * 3 + 2];
                float nx = ay * bz - az * by;
                float ny = az * bx - ax * bz;
                float nz = ax * by - ay * bx;
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1e-9f) len = 1f;
                int o = (j * columns + i) * stride + offset;
                out[o] = -nx / len;
                out[o + 1] = -ny / len;
                out[o + 2] = -nz / len;
            }
        }
    }

    // ---- Drawing ----

    /** The flag at time t (seconds): its pole or poles, ropes and lashings, and its cloth in the wind. */
    static void addMeshes(Design d, float[] base, float scale, float t, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        String cloth = clothTexture(d);
        if (!ready.has(cloth) || !ready.has(WOOD)) return;
        Cloth c = cloth(d);
        if (c == null) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {model[4] / scale, model[5] / scale, model[6] / scale};
        ArGl.Mesh[] parts = hardware(d, c);
        String[] keys = {WOOD, ROPE, METAL, GOLD, WHITE, BLACK, RED_CLOTH, BLACK_CLOTH};
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == null || !ready.has(keys[i])) continue;
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(parts[i], model, keys[i]);
            draw.ambient = 0.6f;
            if (keys[i].equals(METAL) || keys[i].equals(GOLD)) {
                draw.gloss = 0.6f;
                draw.shine = 60f;
                draw.metal = 0.8f;
            } else if (keys[i].equals(WHITE) || keys[i].equals(BLACK)) {
                // Painted fibreglass.
                draw.gloss = 0.4f;
                draw.shine = 30f;
            } else if (keys[i].equals(RED_CLOTH) || keys[i].equals(BLACK_CLOTH)) {
                // Lit like the flag's own cloth.
                draw.ambient = 0.62f;
                draw.gloss = 0.05f;
            }
            draw.shadow(foot, up, ArGl.SUN, 3.5f * scale, 0.32f);
            meshes.add(draw);
        }
        if (t != c.lastTime) {
            shape(c, t + phase(d));
            c.mesh.vertices.position(0);
            c.mesh.vertices.put(c.data).position(0);
            c.lastTime = t;
        }
        ArGl.MeshDraw flag = ArGl.MeshDraw.textured(c.mesh, model, cloth);
        flag.ambient = 0.62f;
        flag.gloss = 0.05f;
        // Double-sided: from behind, the picture is turned round, so LANDBACK reads.
        flag.twoSided = true;
        flag.mirror = new float[] {0.5f, 0.6f, 0.61f};
        flag.shadow(foot, up, ArGl.SUN, 3.5f * scale, 0.3f);
        meshes.add(flag);
    }

    /**
     * Its poles and crossbar and how the cloth is fastened to them, as real flags are (Jeremy,
     * 2026-11-30: the old stacks of thick rings looked like a game console's, not like anything
     * real): cord wrapped round a pole in tight coils through a brass grommet in the cloth's
     * corner and knotted, its ends hanging; on the metal flagpole, snap hooks clipping the
     * grommets to a halyard that runs from a pulley under the ball down to a cleat, its spare
     * coiled below; a banner's top sewn round its crossbar as a sleeve, the crossbar lashed to
     * the pole; a golf flag's sleeve round its stick. Corners come from the cloth's resting grid,
     * where it is tied and never moves. By texture: wood, rope, metal, gold (brass), white,
     * black, red cloth, black cloth.
     */
    private static synchronized ArGl.Mesh[] hardware(Design d, Cloth c) {
        ArGl.Mesh[] built = HARDWARE.get(d.id);
        if (built != null) return built;
        Builder wood = new Builder();
        Builder rope = new Builder();
        Builder metal = new Builder();
        Builder gold = new Builder();
        Builder white = new Builder();
        Builder black = new Builder();
        Builder redCloth = new Builder();
        Builder blackCloth = new Builder();
        float top = d.top;
        float[] up = {0f, 1f, 0f};
        float[] topCorner = point(c, 0, 0);
        float[] bottomCorner = point(c, c.rows - 1, 0);
        switch (d.rig) {
            case CROSSBAR: {
                float half = d.wide / 2f;
                float[] bar0 = {-half - 0.12f, top + 0.02f, 0.1f};
                float[] bar1 = {half + 0.12f, top, 0.1f};
                cylinder(wood, new float[] {0f, -0.05f, -0.03f}, new float[] {0.02f, top + 0.5f, -0.03f}, 0.045f, 0.038f);
                cylinder(wood, bar0, bar1, 0.028f, 0.026f);
                // The crossbar lashed to the pole: coils round both.
                tie(rope, new float[] {0.012f, top + 0.01f, -0.03f}, up, 0.041f, new float[] {0.012f, top + 0.01f, 0.1f}, 0.03f, 4f, 0.0035f, 0.07f);
                // A cord from each end of the crossbar (knotted round it, its ends hanging long) up
                // to the pole's top, wrapped round it.
                float[] poleTop = {0.019f, top + 0.45f, -0.03f};
                for (float s : new float[] {-1f, 1f}) {
                    float[] end = alongLine(bar0, bar1, s * (half + 0.08f));
                    tie(rope, end, new float[] {1f, 0f, 0f}, 0.027f, null, 0f, 2f, 0.0035f, 0.3f);
                    tube(rope, new float[][] {{end[0], end[1] + 0.03f, end[2] - 0.01f}, {poleTop[0] + s * 0.035f, poleTop[1], poleTop[2] + 0.02f}}, 0.0035f);
                }
                tie(rope, poleTop, up, 0.039f, null, 0f, 2.5f, 0.0035f, 0.06f);
                // The banner's top sewn round the crossbar: a sleeve taking in the bar and the cloth's top.
                float[] left = point(c, 0, 0);
                float[] right = point(c, 0, c.columns - 1);
                float[] a = alongLine(bar0, bar1, left[0]);
                float[] b = alongLine(bar0, bar1, right[0]);
                float[] mid = point(c, 0, c.columns / 2);
                float[] barMid = alongLine(bar0, bar1, mid[0]);
                float gap = distance(mid, barMid);
                float[] shift = scale(normalize(sub(mid, barMid)), (gap - 0.028f) / 2f);
                float radius = (gap + 0.028f) / 2f + 0.007f;
                cylinder(redCloth, add(a, shift), add(b, shift), radius, radius);
                break;
            }
            case POLE_WOOD: {
                float[] foot = {0f, -0.05f, 0f};
                float[] head = {0.01f, top + 0.15f, 0f};
                cylinder(wood, foot, head, 0.05f, 0.04f);
                for (int row : new int[] {0, c.rows - 1}) {
                    // The cord runs through the grommet's middle.
                    float[] g = grommet(gold, c, row);
                    float f = (g[1] - foot[1]) / (head[1] - foot[1]);
                    float[] centre = {foot[0] + (head[0] - foot[0]) * f, g[1], 0f};
                    tie(rope, centre, sub(head, foot), 0.05f - 0.01f * f, g, -0.003f, 3f, 0.003f, 0.06f);
                }
                break;
            }
            case POLE_METAL: {
                cylinder(metal, new float[] {0f, -0.05f, 0f}, new float[] {0f, top + 0.1f, 0f}, 0.035f, 0.035f);
                sphere(gold, new float[] {0f, top + 0.17f, 0f}, 0.07f);
                // The truck under the ball, its pulley the halyard runs over.
                cylinder(metal, new float[] {0f, top + 0.025f, 0f}, new float[] {0f, top + 0.085f, 0f}, 0.047f, 0.047f);
                disc(metal, new float[] {0f, top + 0.085f, 0f}, 0.047f);
                float hx = 0.041f;
                float cleat = 1.15f;
                // The halyard: the line the flag is clipped to, and its return behind it.
                for (float z : new float[] {0.006f, -0.006f}) {
                    tube(rope, new float[][] {{hx, top + 0.055f, z}, {hx, cleat + 0.035f, z}}, 0.0025f);
                }
                // Each corner's brass grommet, a snap hook through it clipped to the halyard.
                for (int row : new int[] {0, c.rows - 1}) {
                    float[] g = grommet(gold, c, row);
                    snapHook(metal, g, new float[] {hx, g[1] + 0.032f, 0.006f}, clothNormal(c, row));
                }
                // The cleat on the pole, the halyard made fast round its horns, the spare coiled
                // and hung from it.
                cylinder(metal, new float[] {0.03f, cleat, 0f}, new float[] {0.052f, cleat, 0f}, 0.006f, 0.006f);
                cylinder(metal, new float[] {0.052f, cleat, 0f}, new float[] {0.052f, cleat, 0.065f}, 0.008f, 0.004f);
                cylinder(metal, new float[] {0.052f, cleat, 0f}, new float[] {0.052f, cleat, -0.065f}, 0.008f, 0.004f);
                tie(rope, new float[] {0.052f, cleat, 0f}, new float[] {0f, 0f, 1f}, 0.008f, null, 0f, 3f, 0.0025f, 0f);
                coil(rope, new float[] {0.052f, cleat, 0.048f}, 0.055f, 3, 0.0025f);
                break;
            }
            case BRANCH: {
                float[] foot = {0f, -0.05f, 0f};
                float[] knee = {0.06f, top * 0.55f, 0f};
                float[] head = {0.12f, top + 0.1f, 0f};
                cylinder(wood, foot, knee, 0.042f, 0.038f);
                cylinder(wood, knee, head, 0.038f, 0.03f);
                for (float[] corner : new float[][] {topCorner, bottomCorner}) {
                    float f = (corner[1] - knee[1]) / (head[1] - knee[1]);
                    float[] centre = {knee[0] + (head[0] - knee[0]) * f, corner[1], 0f};
                    tie(rope, centre, sub(head, knee), 0.038f - 0.008f * f, corner, 0.008f, 3f, 0.003f, 0.06f);
                }
                break;
            }
            case GOLF: {
                // A fibreglass flagstick 19 mm across in fourteen bands, black and white (the
                // white stick: one black band near its foot), with a rounded tip; at its foot the
                // cup's white rim round the dark hole (108 mm across). It stands on the ground (not
                // into it, like the other poles): below the hole's disc it would show from low down.
                float r = 0.0095f;
                float band = top / 14f;
                boolean plainWhite = d.id.equals("golf-white");
                for (int k = 0; k < 14; k++) {
                    boolean dark = plainWhite ? k == 1 : k % 2 == 0;
                    cylinder(dark ? black : white, new float[] {0f, k * band, 0f},
                        new float[] {0f, (k + 1) * band, 0f}, r, r);
                }
                sphere(white, new float[] {0f, top, 0f}, r * 1.05f);
                torus(white, new float[] {0f, 0.004f, 0f}, new float[] {0f, 1f, 0f}, 0.056f, 0.006f);
                disc(black, new float[] {0f, 0.002f, 0f}, 0.054f);
                // The flag's sleeve round the stick, its top closed.
                Builder sleeve = d.id.equals("golf-black") ? blackCloth : redCloth;
                float sleeveTop = topCorner[1] + 0.006f;
                cylinder(sleeve, new float[] {0f, bottomCorner[1] - 0.006f, 0f}, new float[] {0f, sleeveTop, 0f}, 0.0135f, 0.0135f);
                disc(sleeve, new float[] {0f, sleeveTop, 0f}, 0.0135f);
                break;
            }
            default: { // TWO_POLES
                float half = d.wide / 2f;
                for (float s : new float[] {-1f, 1f}) {
                    float[] foot = {s * (half + 0.1f), -0.05f, 0f};
                    float[] head = {s * (half + 0.12f), top + 0.35f, 0f};
                    cylinder(wood, foot, head, 0.045f, 0.038f);
                    int column = s < 0 ? 0 : c.columns - 1;
                    for (int row : new int[] {0, c.rows - 1}) {
                        float[] corner = point(c, row, column);
                        float f = (corner[1] - foot[1]) / (head[1] - foot[1]);
                        float[] centre = {foot[0] + (head[0] - foot[0]) * f, corner[1], 0f};
                        float[] g = cornerGrommet(gold, c, row, column);
                        tie(rope, centre, sub(head, foot), 0.045f - 0.007f * f, g, -0.0035f, 2f, 0.0035f, 0.06f);
                    }
                }
            }
        }
        built = new ArGl.Mesh[] {wood.build(), rope.build(), metal.build(), gold.build(), white.build(), black.build(),
            redCloth.build(), blackCloth.build()};
        HARDWARE.put(d.id, built);
        return built;
    }

    /** A point of the cloth's resting grid (its mean shape: where it is tied it never moves). */
    private static float[] point(Cloth c, int row, int column) {
        int q = (row * c.columns + column) * 3;
        return new float[] {c.mean[q], c.mean[q + 1], c.mean[q + 2]};
    }

    /** The cloth's facing at a hoist corner (row 0 or the last), from its resting grid. */
    private static float[] clothNormal(Cloth c, int row) {
        int next = row == 0 ? 1 : row - 1;
        float[] p = point(c, row, 0);
        float[] across = sub(point(c, row, 1), p);
        float[] down = sub(point(c, next, 0), p);
        float[] n = normalize(cross(across, down));
        return n[2] < 0f ? scale(n, -1f) : n;
    }

    /**
     * A brass grommet in the cloth just inside a hoist corner (row 0 or the last), on the hoist
     * edge where the cloth is held still; its centre is returned.
     */
    private static float[] grommet(Builder gold, Cloth c, int row) {
        float[] corner = point(c, row, 0);
        float[] inward = normalize(sub(point(c, row == 0 ? 1 : c.rows - 2, 0), corner));
        float[] across = normalize(sub(point(c, row, 1), corner));
        float[] at = add(corner, add(scale(inward, 0.014f), scale(across, 0.006f)));
        torus(gold, at, clothNormal(c, row), 0.0065f, 0.0022f);
        return at;
    }

    /** A grommet just inside any corner of the cloth (its pinned corners hold still). */
    private static float[] cornerGrommet(Builder gold, Cloth c, int row, int column) {
        float[] corner = point(c, row, column);
        float[] inRow = normalize(sub(point(c, row == 0 ? 1 : c.rows - 2, column), corner));
        float[] inColumn = normalize(sub(point(c, row, column == 0 ? 1 : c.columns - 2), corner));
        float[] at = add(corner, add(scale(inRow, 0.02f), scale(inColumn, 0.02f)));
        float[] n = normalize(cross(inRow, inColumn));
        torus(gold, at, n, 0.0075f, 0.0024f);
        return at;
    }

    /**
     * Cord tied round a pole (centre on its axis at the tie's height, axis along it, radius
     * poleR): coils side by side wrapped turns times round it, taking in the cloth's corner (or a
     * crossbar) when given, out past it by beyond; a knot where the wrap ends, on that side (or
     * below a level pole, else towards the visitor), and its two ends hanging, tail long.
     */
    private static void tie(Builder rope, float[] centre, float[] axis, float poleR, float[] corner, float beyond,
                            float turns, float cord, float tail) {
        float[] along = normalize(axis);
        float[] toward;
        float reach = 0f;
        if (corner != null) {
            float[] d = sub(corner, centre);
            d = sub(d, scale(along, dot(d, along)));
            reach = length(d);
            toward = reach > 1e-4f ? scale(d, 1f / reach) : perpendicular(along);
        } else {
            float[] down = sub(new float[] {0f, -1f, 0f}, scale(along, -along[1]));
            toward = length(down) > 0.3f ? normalize(down) : perpendicular(along);
        }
        float[] side = cross(along, toward);
        float front = Math.max(poleR, reach + beyond);
        float middle = (front - poleR) / 2f;
        float wide = (front + poleR) / 2f + cord;
        float narrow = poleR + cord;
        float pitch = cord * 2.15f;
        int steps = Math.max(24, (int) (turns * 40));
        float[][] path = new float[steps + 1][];
        for (int i = 0; i <= steps; i++) {
            float f = i / (float) steps;
            double angle = 2 * Math.PI * turns * f;
            float u = middle + wide * (float) Math.cos(angle);
            float v = narrow * (float) Math.sin(angle);
            float h = pitch * turns * (f - 0.5f);
            path[i] = add(centre, add(add(scale(toward, u), scale(side, v)), scale(along, h)));
        }
        tube(rope, path, cord);
        float[] knot = path[steps];
        sphere(rope, knot, cord * 2.3f);
        if (tail <= 0f) return;
        float[] down = {0f, -1f, 0f};
        for (float s : new float[] {-1f, 1f}) {
            float length = tail * (s < 0f ? 0.8f : 1f);
            float[][] end = new float[9][];
            for (int j = 0; j < end.length; j++) {
                float f = j / (float) (end.length - 1);
                float[] out = scale(toward, cord * 2f + 0.012f * (float) Math.sin(f * Math.PI / 2));
                end[j] = add(knot, add(add(out, scale(down, length * f)), scale(side, s * 0.005f * f)));
            }
            tube(rope, end, cord * 0.9f);
        }
    }

    /** A steel snap hook: an oval link through the grommet at from, clipped to the halyard at to. */
    private static void snapHook(Builder metal, float[] from, float[] to, float[] facing) {
        float[] mid = scale(add(from, to), 0.5f);
        float[] dir = sub(to, from);
        float half = length(dir) / 2f + 0.004f;
        dir = normalize(dir);
        float[] across = normalize(sub(facing, scale(dir, dot(facing, dir))));
        float[][] loop = new float[33][];
        for (int i = 0; i <= 32; i++) {
            double a = 2 * Math.PI * i / 32;
            loop[i] = add(mid, add(scale(dir, half * (float) Math.cos(a)), scale(across, 0.006f * (float) Math.sin(a))));
        }
        tube(metal, loop, 0.0018f);
    }

    /**
     * Spare rope coiled and hung over the cleat's front horn (at): loops of radius r hanging from
     * it, a little apart, in front of the pole.
     */
    private static void coil(Builder rope, float[] at, float r, int loops, float cord) {
        for (int k = 0; k < loops; k++) {
            float[][] loop = new float[41][];
            float spread = 1f + 0.07f * (k - (loops - 1) / 2f);
            for (int i = 0; i <= 40; i++) {
                double a = 2 * Math.PI * i / 40;
                float x = r * spread * (float) Math.sin(a);
                float y = -r * spread * (1f - (float) Math.cos(a));
                loop[i] = new float[] {at[0] + x, at[1] + y, at[2] + k * cord * 2.2f};
            }
            tube(rope, loop, cord);
        }
    }

    /**
     * A round tube along a path (rope or a steel link), radius r: its sides carried along the
     * path without twisting, the rope's twist (its texture) laid along it.
     */
    private static void tube(Builder b, float[][] path, float r) {
        int sides = 8;
        int first = b.count();
        float run = 0f;
        float[] normal = null;
        for (int i = 0; i < path.length; i++) {
            float[] a = path[Math.max(0, i - 1)];
            float[] z = path[Math.min(path.length - 1, i + 1)];
            float[] t = normalize(z[0] - a[0], z[1] - a[1], z[2] - a[2]);
            if (normal == null) {
                normal = perpendicular(t);
            } else {
                normal = normalize(sub(normal, scale(t, dot(normal, t))));
            }
            float[] bin = cross(normal, t);
            if (i > 0) run += distance(path[i], path[i - 1]);
            for (int k = 0; k <= sides; k++) {
                double angle = 2 * Math.PI * k / sides;
                float cx = (float) Math.cos(angle);
                float cz = (float) Math.sin(angle);
                float nx = normal[0] * cx + bin[0] * cz;
                float ny = normal[1] * cx + bin[1] * cz;
                float nz = normal[2] * cx + bin[2] * cz;
                b.vertex(path[i][0] + nx * r, path[i][1] + ny * r, path[i][2] + nz * r, nx, ny, nz, k / (float) sides, run / (48f * r));
            }
        }
        for (int i = 0; i < path.length - 1; i++) {
            for (int k = 0; k < sides; k++) {
                int s = first + i * (sides + 1) + k;
                int t = s + sides + 1;
                b.triangle(s, t, s + 1);
                b.triangle(t, t + 1, s + 1);
            }
        }
    }

    /** The point on a line from a to b at x (it runs mostly along X). */
    private static float[] alongLine(float[] a, float[] b, float x) {
        float f = (x - a[0]) / (b[0] - a[0]);
        return new float[] {x, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }

    private static float[] perpendicular(float[] t) {
        float[] reference = Math.abs(t[2]) < 0.9f ? new float[] {0f, 0f, 1f} : new float[] {1f, 0f, 0f};
        float[] p = sub(reference, scale(t, dot(reference, t)));
        return normalize(p);
    }

    private static float[] add(float[] a, float[] b) {
        return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    private static float[] sub(float[] a, float[] b) {
        return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float[] scale(float[] a, float s) {
        return new float[] {a[0] * s, a[1] * s, a[2] * s};
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float length(float[] a) {
        return (float) Math.sqrt(dot(a, a));
    }

    private static float distance(float[] a, float[] b) {
        return length(sub(a, b));
    }

    private static float[] normalize(float[] a) {
        return normalize(a[0], a[1], a[2]);
    }

    // ---- Shapes ----

    private static final class Builder {
        private float[] data = new float[2048];
        private short[] index = new short[2048];
        private int floats;
        private int indices;

        int count() {
            return floats / 8;
        }

        void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if (floats + 8 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[floats++] = x;
            data[floats++] = y;
            data[floats++] = z;
            data[floats++] = nx;
            data[floats++] = ny;
            data[floats++] = nz;
            data[floats++] = u;
            data[floats++] = v;
        }

        void triangle(int a, int b, int c) {
            if (indices + 3 > index.length) index = java.util.Arrays.copyOf(index, index.length * 2);
            index[indices++] = (short) a;
            index[indices++] = (short) b;
            index[indices++] = (short) c;
        }

        ArGl.Mesh build() {
            return indices == 0 ? null : new ArGl.Mesh(java.util.Arrays.copyOf(data, floats), java.util.Arrays.copyOf(index, indices));
        }
    }

    /** A frame at start whose Y runs along axis. */
    private static float[] alongY(float[] start, float[] axis) {
        float[] y = normalize(axis[0], axis[1], axis[2]);
        float[] reference = Math.abs(y[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
        float[] x = normalize(y[1] * reference[2] - y[2] * reference[1], y[2] * reference[0] - y[0] * reference[2],
            y[0] * reference[1] - y[1] * reference[0]);
        float[] z = {x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]};
        return new float[] {x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f, start[0], start[1], start[2], 1f};
    }

    /** A round pole from one point to another, tapering from radius r0 to r1, its texture's v along it. */
    private static void cylinder(Builder b, float[] from, float[] to, float r0, float r1) {
        float[] axis = {to[0] - from[0], to[1] - from[1], to[2] - from[2]};
        float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        float[] m = alongY(from, axis);
        int segments = 12;
        int first = b.count();
        float[] p = new float[4];
        float[] q = new float[4];
        float[] n = new float[4];
        for (int i = 0; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            float cx = (float) Math.cos(angle);
            float cz = (float) Math.sin(angle);
            Matrix.multiplyMV(p, 0, m, 0, new float[] {cx * r0, 0f, cz * r0, 1f}, 0);
            Matrix.multiplyMV(q, 0, m, 0, new float[] {cx * r1, length, cz * r1, 1f}, 0);
            Matrix.multiplyMV(n, 0, m, 0, new float[] {cx, 0f, cz, 0f}, 0);
            b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], i / (float) segments, 0f);
            b.vertex(q[0], q[1], q[2], n[0], n[1], n[2], i / (float) segments, length / 1.2f);
        }
        for (int i = 0; i < segments; i++) {
            int a = first + i * 2;
            b.triangle(a, a + 1, a + 2);
            b.triangle(a + 1, a + 3, a + 2);
        }
    }

    /** A ring about axis at centre: radius major, its tube radius minor. */
    private static void torus(Builder b, float[] centre, float[] axis, float major, float minor) {
        float[] m = alongY(centre, normalize(axis[0], axis[1], axis[2]));
        int ring = 24;
        int tube = 6;
        int first = b.count();
        float[] p = new float[4];
        float[] n = new float[4];
        for (int i = 0; i <= ring; i++) {
            double u = 2 * Math.PI * i / ring;
            for (int j = 0; j <= tube; j++) {
                double v = 2 * Math.PI * j / tube;
                float rx = (float) ((major + minor * Math.cos(v)) * Math.cos(u));
                float rz = (float) ((major + minor * Math.cos(v)) * Math.sin(u));
                float ry = (float) (minor * Math.sin(v));
                Matrix.multiplyMV(p, 0, m, 0, new float[] {rx, ry, rz, 1f}, 0);
                Matrix.multiplyMV(n, 0, m, 0, new float[] {(float) (Math.cos(v) * Math.cos(u)), (float) Math.sin(v),
                    (float) (Math.cos(v) * Math.sin(u)), 0f}, 0);
                b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], i / (float) ring, j / (float) tube);
            }
        }
        for (int i = 0; i < ring; i++) {
            for (int j = 0; j < tube; j++) {
                int s = first + i * (tube + 1) + j;
                int t = s + tube + 1;
                b.triangle(s, t, s + 1);
                b.triangle(t, t + 1, s + 1);
            }
        }
    }

    /** A flat round disc lying level at point, facing up. */
    private static void disc(Builder b, float[] at, float r) {
        int segments = 24;
        int centre = b.count();
        b.vertex(at[0], at[1], at[2], 0f, 1f, 0f, 0.5f, 0.5f);
        for (int i = 0; i <= segments; i++) {
            double a = 2 * Math.PI * i / segments;
            b.vertex(at[0] + (float) Math.cos(a) * r, at[1], at[2] + (float) Math.sin(a) * r, 0f, 1f, 0f, 0.5f, 0.5f);
        }
        for (int i = 0; i < segments; i++) b.triangle(centre, centre + 2 + i, centre + 1 + i);
    }

    private static void sphere(Builder b, float[] at, float r) {
        int rings = 10;
        int segments = 14;
        int first = b.count();
        for (int i = 0; i <= rings; i++) {
            double polar = Math.PI * i / rings;
            for (int j = 0; j <= segments; j++) {
                double around = 2 * Math.PI * j / segments;
                float nx = (float) (Math.sin(polar) * Math.cos(around));
                float ny = (float) Math.cos(polar);
                float nz = (float) (Math.sin(polar) * Math.sin(around));
                b.vertex(at[0] + nx * r, at[1] + ny * r, at[2] + nz * r, nx, ny, nz, j / (float) segments, i / (float) rings);
            }
        }
        for (int i = 0; i < rings; i++) {
            for (int j = 0; j < segments; j++) {
                int a = first + i * (segments + 1) + j;
                int c = a + segments + 1;
                b.triangle(a, c, a + 1);
                b.triangle(c, c + 1, a + 1);
            }
        }
    }

    private static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-9f ? new float[] {0f, 1f, 0f} : new float[] {x / length, y / length, z / length};
    }

    // ---- Textures ----

    static String[] textures(Design d) {
        return new String[] {clothTexture(d), WOOD, ROPE, METAL, GOLD, WHITE, BLACK, RED_CLOTH, BLACK_CLOTH};
    }

    /** The poles' bark and the ropes tile along them; the cloth and metals are drawn once. */
    static boolean repeats(String key) {
        return WOOD.equals(key) || ROPE.equals(key);
    }

    static Bitmap texture(String key, Resources res) {
        resources = res;
        switch (key) {
            case WOOD:
                return bark();
            case ROPE:
                return cord();
            case METAL:
                return plain(Color.rgb(196, 198, 202), Color.rgb(150, 152, 156));
            case GOLD:
                return plain(Color.rgb(226, 182, 74), Color.rgb(170, 128, 40));
            case WHITE:
                return plain(Color.rgb(242, 242, 238), Color.rgb(200, 200, 196));
            case BLACK:
                return plain(Color.rgb(48, 48, 52), Color.rgb(16, 16, 18));
            case RED_CLOTH:
                return plain(Color.rgb(206, 26, 36), Color.rgb(170, 18, 28));
            case BLACK_CLOTH:
                return plain(Color.rgb(40, 38, 40), Color.rgb(22, 20, 22));
            default:
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inScaled = false;
                try (InputStream in = res.getAssets().open(DIR + key.substring("lb:".length()) + ".webp")) {
                    Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                    if (bitmap != null) return bitmap;
                } catch (IOException error) {
                    throw new IllegalStateException("LANDBACK flag picture missing: " + key, error);
                }
                throw new IllegalStateException("LANDBACK flag picture unreadable: " + key);
        }
    }

    static Bitmap tile(Design d, Resources res) {
        try (InputStream in = res.getAssets().open(DIR + d.id + "-tile.jpg")) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap != null) return bitmap;
        } catch (IOException ignored) {
            // Falls through to an empty tile.
        }
        return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    }

    /** A pole's bark (128 round by 256 along): grey-brown, streaked along its length, a few knots. */
    private static Bitmap bark() {
        Bitmap bitmap = Bitmap.createBitmap(128, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Random random = new Random(81);
        c.drawColor(Color.rgb(116, 86, 58));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 60; i++) {
            float x = random.nextFloat() * 128;
            p.setStrokeWidth(1f + random.nextFloat() * 3f);
            p.setColor(random.nextBoolean() ? Color.argb(70, 60, 42, 28) : Color.argb(50, 168, 132, 96));
            float y = random.nextFloat() * 256;
            c.drawLine(x, y, x + (random.nextFloat() - 0.5f) * 4f, y + 40 + random.nextFloat() * 120, p);
        }
        p.setColor(Color.argb(140, 52, 36, 24));
        for (int i = 0; i < 4; i++) {
            float x = random.nextFloat() * 120;
            float y = random.nextFloat() * 248;
            c.drawOval(x, y, x + 6, y + 9, p);
        }
        return bitmap;
    }

    /** Twisted cord (64): beige, with the twist's diagonal lines. */
    private static Bitmap cord() {
        Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        c.drawColor(Color.rgb(206, 190, 154));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStrokeWidth(3f);
        p.setColor(Color.argb(90, 120, 104, 74));
        for (int k = -64; k < 64; k += 8) c.drawLine(k, 64, k + 64, 0, p);
        return bitmap;
    }

    private static Bitmap plain(int light, int dark) {
        Bitmap bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, 32, 0, new int[] {dark, light, dark}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 32, 32, p);
        return bitmap;
    }

    /**
     * A cloth in its third form (scripts/pack-ar-assets.py, 2026-12-02): the same numbers as the
     * second, stored so the APK's zip squeezes them smaller. The rest shape is each axis as
     * differences from the point before; each shape's axis is across the grid (each value less its
     * left and upper neighbours, plus the upper left); each weight is the change in its change from
     * frame to frame. Differences are folded to unsigned, the 16-bit ones as a run of low bytes then
     * a run of high bytes. Scale is the components' scale to use.
     */
    private static void readDeltas(Cloth c, ByteBuffer data, int components, float[] scale) {
        byte[] b = data.array();
        int o = data.position();
        int n = c.columns * c.rows;
        for (int axis = 0; axis < 3; axis++, o += n * 2) {
            int value = 0;
            for (int i = 0; i < n; i++) {
                value = (short) (value + ArMonument.unfold16(b, o, i, n));
                c.mean[i * 3 + axis] = value / 5000f;
            }
        }
        for (int k = 0; k < components; k++, o += 4) scale[k] = data.getFloat(o);
        int[] above = new int[c.columns];
        for (int k = 0; k < components; k++) {
            float[] basis = c.basis[k];
            for (int axis = 0; axis < 3; axis++) {
                java.util.Arrays.fill(above, 0);
                for (int row = 0, i = 0; row < c.rows; row++) {
                    int left = 0;
                    int upperLeft = 0;
                    for (int column = 0; column < c.columns; column++, i++) {
                        int z = b[o++] & 0xff;
                        int up = above[column];
                        int value = (byte) (((z >>> 1) ^ -(z & 1)) + left + up - upperLeft);
                        upperLeft = up;
                        above[column] = value;
                        left = value;
                        basis[i * 3 + axis] = value * scale[k];
                    }
                }
            }
        }
        for (int k = 0; k < components; k++, o += 4) scale[k] = data.getFloat(o);
        for (int k = 0; k < components; k++, o += c.frames * 2) {
            int change = 0;
            int value = 0;
            for (int f = 0; f < c.frames; f++) {
                change = (short) (change + ArMonument.unfold16(b, o, f, c.frames));
                value = (short) (value + change);
                c.weights[f][k] = value * scale[k];
            }
        }
        data.position(o);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toByteArray();
    }
}
