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
 * The cloth is real simulated cloth: Blender simulated each flag in its scene at rest, in a
 * breeze and in a strong gust (landback_sim.py), and its shapes (assets/ar/landback/<id>.bin,
 * see pack.py) are blended here on a cycle: at rest for a while, a gust rising until the flag is
 * blown out and LANDBACK reads for a few seconds, then back to rest. A flutter runs over it,
 * stronger in the gust. The cloth is double-sided: from behind, its words read the right way.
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

    // The app's clock (ArActivity.placeSeconds) starts again every 600 s: every rate here runs a
    // whole number of times in 600 s, so nothing jumps when it does.
    // One round of the wind (seconds): at rest, the gust rising, blown out, falling, at rest.
    static final float ROUND = 15f;
    private static final float RISE0 = 5f;
    private static final float RISE1 = 6.5f;
    private static final float FALL0 = 10f;
    private static final float FALL1 = 12.5f;
    // A breath of air at rest comes and goes every 7.5 s; the gust sways between its two moments
    // 0.45 times a second; the flutter runs 0.9 times a second at rest and 3.3 in the gust.
    private static final float BREATH_S = 7.5f;
    private static final float SWAY_HZ = 0.45f;
    private static final float SLOW_HZ = 0.9f;
    private static final float FAST_HZ = 3.3f;

    /** Each flag its own time in the wind, so two placed side by side don't move as one. */
    private static float phase(Design d) {
        return (d.id.hashCode() & 0xffff) / 65535f * ROUND;
    }

    /** How hard the wind blows at time t (seconds): 0 at rest to 1 in the gust. */
    static float wind(Design d, float t) {
        float c = ((t + phase(d)) % ROUND + ROUND) % ROUND;
        float w;
        if (c < RISE0) w = 0f;
        else if (c < RISE1) w = smooth((c - RISE0) / (RISE1 - RISE0));
        else if (c < FALL0) w = 1f;
        else if (c < FALL1) w = 1f - smooth((c - FALL0) / (FALL1 - FALL0));
        else w = 0f;
        // Even at rest, a breath of air now and then.
        float breath = 0.07f + 0.06f * (float) Math.sin(2 * Math.PI * t / BREATH_S + phase(d));
        return Math.max(w, breath);
    }

    /** A time while the gust rises: step 0 just before it starts, 1 just after it has (for QA views). */
    static float riseTime(Design d, float step) {
        return RISE0 - 0.3f + step * (RISE1 - RISE0 + 0.6f) - phase(d) + ROUND * 4;
    }

    /** A time (seconds) when the flag is at rest, and one when it is blown out (for QA views). */
    static float restTime(Design d) {
        return 2.5f - phase(d) + ROUND * 4;
    }

    static float gustTime(Design d) {
        return 8.2f - phase(d) + ROUND * 4;
    }

    // ---- The cloth ----

    /** A flag's cloth: its grid, its simulated shapes and their normals, and the mesh redrawn each frame. */
    private static final class Cloth {
        int columns;
        int rows;
        float[][] shapes;
        float[][] shapeNormals;
        float[] points;
        float[] across;
        float[] data;
        ArGl.Mesh mesh;
        float lastTime = Float.NaN;
    }

    private static final Map<String, Cloth> CLOTHS = new HashMap<>();
    private static final Map<String, ArGl.Mesh[]> HARDWARE = new HashMap<>();
    private static volatile Resources resources;

    private static synchronized Cloth cloth(Design d) {
        Cloth c = CLOTHS.get(d.id);
        if (c != null || resources == null) return c;
        ByteBuffer data;
        try (InputStream in = resources.getAssets().open(DIR + d.id + ".bin")) {
            data = ByteBuffer.wrap(readAll(in)).order(ByteOrder.LITTLE_ENDIAN);
        } catch (IOException error) {
            return null;
        }
        if (data.getInt() != 0x464c544f) return null; // "OTLF"
        data.getInt();
        c = new Cloth();
        c.columns = data.getInt();
        c.rows = data.getInt();
        int count = data.getInt();
        int n = c.columns * c.rows;
        c.shapes = new float[count][n * 3];
        for (int s = 0; s < count; s++) {
            for (int i = 0; i < n * 3; i++) c.shapes[s][i] = data.getShort() / 5000f;
        }
        c.shapeNormals = new float[count][n * 3];
        for (int s = 0; s < count; s++) normals(c, c.shapes[s], c.shapeNormals[s], 3, 0);
        c.points = new float[n * 3];
        c.across = new float[n * 3];
        c.data = new float[n * 8];
        for (int j = 0; j < c.rows; j++) {
            for (int i = 0; i < c.columns; i++) {
                int o = (j * c.columns + i) * 8;
                c.data[o + 6] = i / (float) (c.columns - 1);
                c.data[o + 7] = j / (float) (c.rows - 1);
            }
        }
        short[] triangles = new short[(c.columns - 1) * (c.rows - 1) * 6];
        int t = 0;
        for (int j = 0; j < c.rows - 1; j++) {
            for (int i = 0; i < c.columns - 1; i++) {
                int a = j * c.columns + i;
                int below = a + c.columns;
                triangles[t++] = (short) a;
                triangles[t++] = (short) below;
                triangles[t++] = (short) (a + 1);
                triangles[t++] = (short) below;
                triangles[t++] = (short) (below + 1);
                triangles[t++] = (short) (a + 1);
            }
        }
        shape(d, c, 0f, 0f);
        c.mesh = new ArGl.Mesh(c.data, triangles);
        CLOTHS.put(d.id, c);
        return c;
    }

    /**
     * The cloth at wind w and time t: rest blending to breeze as the wind rises, breeze to the
     * gust (the gust itself swaying between its two moments), a flutter running out along the
     * cloth from where it is tied, and its normals.
     *
     * The flutter is a slow wave and a fast one, each at its own fixed rate, mixed by the wind.
     * (Until apk-842 one wave's rate followed the wind: rate times the clock jumped wildly while
     * the wind changed, and the flags shook between rest and gust; Jeremy saw it on the S25.)
     * It pushes along the simulated shapes' own normals, blended like the shapes, which never
     * flip the way the blended cloth's can.
     */
    private static void shape(Design d, Cloth c, float w, float t) {
        int n = c.columns * c.rows;
        float[][] s = c.shapes;
        float[][] sn = c.shapeNormals;
        float sway = 0.5f + 0.5f * (float) Math.sin(2 * Math.PI * SWAY_HZ * t);
        float lo = smooth(Math.min(1f, w / 0.5f));
        float hi = smooth(Math.max(0f, (w - 0.5f) / 0.5f));
        float[] p = c.points;
        float[] across = c.across;
        for (int k = 0; k < n * 3; k++) {
            float calm = s[0][k] + (s[1][k] - s[0][k]) * lo;
            float gust = s[2][k] + (s[3][k] - s[2][k]) * sway;
            p[k] = calm + (gust - calm) * hi;
            float calmNormal = sn[0][k] + (sn[1][k] - sn[0][k]) * lo;
            float gustNormal = sn[2][k] + (sn[3][k] - sn[2][k]) * sway;
            across[k] = calmNormal + (gustNormal - calmNormal) * hi;
        }
        // The flutter, growing away from where the cloth is tied.
        float amp = 0.01f + 0.045f * w;
        for (int j = 0; j < c.rows; j++) {
            float v = j / (float) (c.rows - 1);
            for (int i = 0; i < c.columns; i++) {
                float u = i / (float) (c.columns - 1);
                float free;
                switch (d.rig) {
                    case CROSSBAR:
                        free = v;
                        break;
                    case TWO_POLES:
                        free = (float) Math.sin(Math.PI * u) * (0.45f + 0.55f * (float) Math.sin(Math.PI * v));
                        break;
                    default:
                        free = u;
                }
                double offset = 0.9f * (d.rig == Rig.CROSSBAR ? u : v);
                double slow = Math.sin(2 * Math.PI * (1.6f * free - SLOW_HZ * t) + offset);
                double fast = Math.sin(2 * Math.PI * (1.6f * free - FAST_HZ * t) + offset);
                float wave = (float) (slow * (1f - w) + fast * w);
                float push = amp * (float) Math.pow(free, 1.3) * wave;
                int q = (j * c.columns + i) * 3;
                p[q] += across[q] * push;
                p[q + 1] += across[q + 1] * push;
                p[q + 2] += across[q + 2] * push;
            }
        }
        normals(c, p, c.data, 8, 3);
        for (int k = 0; k < n; k++) {
            c.data[k * 8] = p[k * 3];
            c.data[k * 8 + 1] = p[k * 3 + 1];
            c.data[k * 8 + 2] = p[k * 3 + 2];
        }
    }

    /** Each point's normal across the grid, from its neighbours: into out, every stride floats from offset. */
    private static void normals(Cloth c, float[] p, float[] out, int stride, int offset) {
        for (int j = 0; j < c.rows; j++) {
            for (int i = 0; i < c.columns; i++) {
                int l = j * c.columns + Math.max(0, i - 1);
                int r = j * c.columns + Math.min(c.columns - 1, i + 1);
                int u = Math.max(0, j - 1) * c.columns + i;
                int b = Math.min(c.rows - 1, j + 1) * c.columns + i;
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
                int o = (j * c.columns + i) * stride + offset;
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
        ArGl.Mesh[] parts = hardware(d);
        String[] keys = {WOOD, ROPE, METAL, GOLD, WHITE, BLACK};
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
            }
            draw.shadow(foot, up, ArGl.SUN, 3.5f * scale, 0.32f);
            meshes.add(draw);
        }
        if (t != c.lastTime) {
            shape(d, c, wind(d, t), t);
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
     * Its wooden poles and crossbar, ropes and lashings, metal pole and gold ball, and a golf
     * flagstick's white and black (by texture: wood, rope, metal, gold, white, black).
     */
    private static synchronized ArGl.Mesh[] hardware(Design d) {
        ArGl.Mesh[] built = HARDWARE.get(d.id);
        if (built != null) return built;
        Builder wood = new Builder();
        Builder rope = new Builder();
        Builder metal = new Builder();
        Builder gold = new Builder();
        Builder white = new Builder();
        Builder black = new Builder();
        float top = d.top;
        switch (d.rig) {
            case CROSSBAR: {
                float half = d.wide / 2f;
                cylinder(wood, new float[] {0f, -0.05f, -0.03f}, new float[] {0.02f, top + 0.5f, -0.03f}, 0.045f, 0.038f);
                cylinder(wood, new float[] {-half - 0.12f, top + 0.02f, 0.1f}, new float[] {half + 0.12f, top, 0.1f}, 0.028f, 0.026f);
                lash(rope, new float[] {0.01f, top + 0.01f, 0.02f}, new float[] {0f, 1f, 0f}, 0.05f);
                cylinder(rope, new float[] {-half - 0.08f, top, 0.1f}, new float[] {0f, top + 0.45f, -0.02f}, 0.007f, 0.007f);
                cylinder(rope, new float[] {half + 0.08f, top, 0.1f}, new float[] {0f, top + 0.45f, -0.02f}, 0.007f, 0.007f);
                for (float s : new float[] {-1f, 1f}) {
                    cylinder(rope, new float[] {s * (half + 0.1f), top - 0.01f, 0.1f}, new float[] {s * (half + 0.11f), top - 0.35f, 0.11f}, 0.005f, 0.004f);
                }
                break;
            }
            case POLE_WOOD:
                cylinder(wood, new float[] {0f, -0.05f, 0f}, new float[] {0.01f, top + 0.15f, 0f}, 0.05f, 0.04f);
                lash(rope, new float[] {0f, top - 0.02f, 0f}, new float[] {0f, 1f, 0f}, 0.055f);
                lash(rope, new float[] {0f, top - d.high + 0.02f, 0f}, new float[] {0f, 1f, 0f}, 0.055f);
                break;
            case POLE_METAL:
                cylinder(metal, new float[] {0f, -0.05f, 0f}, new float[] {0f, top + 0.1f, 0f}, 0.035f, 0.035f);
                sphere(gold, new float[] {0f, top + 0.17f, 0f}, 0.07f);
                lash(rope, new float[] {0f, top - 0.02f, 0f}, new float[] {0f, 1f, 0f}, 0.04f);
                lash(rope, new float[] {0f, top - d.high + 0.02f, 0f}, new float[] {0f, 1f, 0f}, 0.04f);
                break;
            case BRANCH: {
                cylinder(wood, new float[] {0f, -0.05f, 0f}, new float[] {0.06f, top * 0.55f, 0f}, 0.042f, 0.038f);
                cylinder(wood, new float[] {0.06f, top * 0.55f, 0f}, new float[] {0.12f, top + 0.1f, 0f}, 0.038f, 0.03f);
                for (float y : new float[] {top - 0.03f, top - d.high + 0.03f}) {
                    lash(rope, new float[] {0.12f * y / top, y, 0f}, new float[] {0.04f, 1f, 0f}, 0.045f);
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
                break;
            }
            default: { // TWO_POLES
                float half = d.wide / 2f;
                for (float s : new float[] {-1f, 1f}) {
                    cylinder(wood, new float[] {s * (half + 0.1f), -0.05f, 0f}, new float[] {s * (half + 0.12f), top + 0.35f, 0f}, 0.045f, 0.038f);
                    for (float y : new float[] {top - 0.02f, top - d.high + 0.02f}) {
                        cylinder(rope, new float[] {s * (half + 0.1f), y, 0f}, new float[] {s * half, y, 0f}, 0.007f, 0.007f);
                        lash(rope, new float[] {s * (half + 0.11f), y, 0f}, new float[] {0f, 1f, 0f}, 0.05f);
                    }
                }
            }
        }
        built = new ArGl.Mesh[] {wood.build(), rope.build(), metal.build(), gold.build(), white.build(), black.build()};
        HARDWARE.put(d.id, built);
        return built;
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

    /** Cord wound round a pole: four rings about axis at point, round radius r. */
    private static void lash(Builder b, float[] at, float[] axis, float r) {
        float[] a = normalize(axis[0], axis[1], axis[2]);
        for (int k = 0; k < 4; k++) {
            float off = (k - 1.5f) * r * 0.4f;
            torus(b, new float[] {at[0] + a[0] * off, at[1] + a[1] * off, at[2] + a[2] * off}, a, r * 1.15f, r * 0.18f);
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

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    // ---- Textures ----

    static String[] textures(Design d) {
        return new String[] {clothTexture(d), WOOD, ROPE, METAL, GOLD, WHITE, BLACK};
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

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toByteArray();
    }
}
