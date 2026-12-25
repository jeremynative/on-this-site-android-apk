package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.opengl.Matrix;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The little wigwam someone found on the map, set down in AR. It is the Place drawer's wigwam (ArWigwam)
 * with its bench and its shelves and none of what stands and hangs there; shells lie on them, and in the
 * middle, where the fire would be, stands a stump with a glowing orb over it (Jeremy, 2026-12-25: "replace
 * the fireplace in the center with a small stump, a wooden stump, and on that it can have a glowing orb ...
 * and when approached it can reveal a pile of wampum beads"). The orb opens once its finder comes near, and
 * the beads fall out of it onto the stump, one for each shell: purple from a quahog, white from a whelk. The
 * website's 3D window shows the same (object-models.js), from the same shapes; where each bead comes to rest
 * is in the stump's own file (the web repository's scripts/quest/build-wampum-stump.py).
 */
final class ArRewardWigwam {
    static final String ID = "reward-wigwam";
    static final String ORB_ID = "reward:orb";
    static final String SHELLS = "wig:shells";
    static final String STUMP = "wig:stump";
    private static final String ORB = "wig:orb";
    private static final String HALO = "wig:halo";
    private static final String SHADE = "wig:shade";
    /** Its light in the doorway and on the ground before it, seen from outside (ArWigwam.doorLight). */
    static final String DOOR_GLOW = "wig:orbdoor";
    static final String DOOR_SPILL = "wig:orbspill";

    // The orb is bright purple (Jeremy, 2026-12-24: "instead of a golden orb, maybe make it a bright purple orb"). So is its
    // light on the house round it (a fire's red is about 1.15), until it opens: then it grows pale, so a white bead looks white.
    private static final int PURPLE = 0xFFA43AFF;
    private static final float[] CLOSED = {0.92f, 0.5f, 1.5f};
    private static final float[] OPENED = {1.12f, 1.02f, 1.2f};
    // The stump stands this much larger than its model, and the beads on it with it.
    private static final float SIZE = 1.15f;
    // The stump's height where the beads lie, and the orb's middle over it (metres, in the wigwam's own frame).
    private static final float STUMP_TOP = 0.4635f * SIZE;
    private static final float ORB_UP = 0.25f;
    private static final float ORB_ACROSS = 0.3f;
    // What a tap finds of the stump with the beads on it, once they lie there: its middle, its width and its height.
    static final float HEAP_UP = 0.42f;
    static final float HEAP_WIDE = 0.62f;
    static final float HEAP_HIGH = 0.9f;
    // Within this of the stump (along the ground) the orb opens.
    private static final float NEAR = 1.25f;

    private ArRewardWigwam() {}

    static String[] textures() {
        return new String[] {"wig:thatch", "wig:pole", "wig:inner", "wig:floor", "wig:mat", "wig:door", "wig:contact",
            "wig:sky", DOOR_GLOW, DOOR_SPILL, SHELLS, STUMP, ORB, HALO, SHADE};
    }

    /** Whether a picture is its own rather than the wigwam's (the wigwam's bark and mats tile; these don't). */
    static boolean own(String key) {
        return SHELLS.equals(key) || STUMP.equals(key) || ORB.equals(key) || HALO.equals(key) || SHADE.equals(key)
            || DOOR_GLOW.equals(key) || DOOR_SPILL.equals(key);
    }

    /** One of its own pictures (the shapes are read with theirs), or null for the wigwam's. */
    static Bitmap texture(String key, Resources resources) {
        switch (key) {
            case ORB:
                return ArCards.orb(PURPLE);
            case HALO:
                return light(0.5f, 200);
            case DOOR_GLOW:
                return light(0.62f, 242);
            case DOOR_SPILL:
                return ArWigwam.doorSpill(156, 66, 250);
            case SHADE:
                return ArPlace.shadowBlob();
            case SHELLS:
            case STUMP:
                try {
                    read(resources);
                    return ArHandwork.picture(resources, SHELLS.equals(key) ? "shells.webp" : "stump.webp");
                } catch (IOException | JSONException error) {
                    throw new IllegalStateException(key + " unreadable", error);
                }
            default:
                return null;
        }
    }

    /** The purple light in the air round the orb, and in the doorway (its middle this far down, this strong). */
    private static Bitmap light(float down, int strong) {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(size / 2f, size * down, size / 2f,
            new int[] {Color.argb(strong, 216, 166, 255), Color.argb(strong * 3 / 4, 170, 84, 255), Color.argb(strong / 4, 142, 48, 246), Color.argb(0, 120, 34, 232)},
            new float[] {0f, 0.3f, 0.65f, 1f}, Shader.TileMode.CLAMP));
        new Canvas(bitmap).drawRect(0, 0, size, size, paint);
        return bitmap;
    }

    // ---- Where the shells lie ----

    /** One shell: which kind, where (metres, in the wigwam's own frame), which way it is turned and tipped, its size. */
    private static final class Shell {
        boolean quahog;
        float x;
        float y;
        float z;
        float way;
        float tip;
        float size;
    }

    // Along the bench, on the two shelves across from the door, and in heaps on the floor.
    // How many of all, the middle (x, y, z), how far they spread across and deep (0: a heap), and the way a quahog leans.
    private static final double[][] SHELVES = {
        {0.2, -1.39, 0.395, -1.88, 0.21, 0.6, Math.PI / 2}, {0.18, 0.05, 0.57, -3.09, 0.66, 0.1, 0}, {0.18, 0.05, 1.07, -3.09, 0.66, 0.1, 0},
        {0.15, -0.68, 0.008, -2.62, 0, 0, 0}, {0.14, 0.9, 0.008, -2.62, 0, 0, 0}, {0.15, 1.42, 0.008, -2.02, 0, 0, 0}};

    private static long seed;

    private static double random() {
        seed = seed * 16807 % 2147483647L;
        return seed / 2147483647.0;
    }

    /** Whether the k-th shell of them all is a quahog, and its bead purple: they are spread evenly among the rest. */
    private static boolean quahog(int k, int all, int purple) {
        return (k + 1) * purple / all > k * purple / all;
    }

    private static List<Shell> places(int shells, int purple) {
        List<Shell> all = new ArrayList<>();
        seed = 1987 + shells;
        double before = 0;
        for (double[] shelf : SHELVES) {
            int first = (int) Math.round(before * shells);
            int many = (int) Math.round((before + shelf[0]) * shells) - first;
            before += shelf[0];
            for (int n = 0; n < many; n++) {
                Shell one = new Shell();
                one.quahog = quahog(first + n, shells, purple);
                one.way = (float) (random() * Math.PI * 2);
                one.size = (float) (one.quahog ? 0.85 + 0.25 * random() : 0.95 + 0.4 * random());
                if (shelf[4] > 0) {
                    // Two rows, one behind the other.
                    double along = (n / 2 + 0.5) / Math.ceil(many / 2.0) * 2 - 1;
                    double deep = (n % 2 == 1 ? 0.6 : -0.6) + (random() - 0.5) * 0.3;
                    boolean wide = shelf[4] > shelf[5];
                    one.x = (float) (shelf[1] + shelf[4] * (wide ? along : deep));
                    one.y = (float) shelf[2];
                    one.z = (float) (shelf[3] + shelf[5] * (wide ? deep : along));
                    if (one.quahog) {
                        one.way = (float) (shelf[6] + random() - 0.5);
                        one.tip = 0.6f;
                        one.y += 0.025f;
                    }
                } else {
                    // The outer ones first, then those on top.
                    int m = many - 1 - n;
                    double out = 0.1 * Math.sqrt(m + 0.3) * (0.9 + 0.2 * random());
                    boolean top = m < many * 0.3;
                    one.x = (float) (shelf[1] + Math.sin(m * 2.4) * out);
                    one.y = (float) shelf[2] + (top ? 0.055f : 0f);
                    one.z = (float) (shelf[3] + Math.cos(m * 2.4) * out);
                    one.tip = (float) ((random() - 0.5) * (top ? 0.7 : 0.2));
                }
                all.add(one);
            }
        }
        return all;
    }

    // ---- Their shapes ----

    /** A shape as read, in metres: 8 numbers a point, and its corners. */
    private static final class Shape {
        float[] points;
        short[] corners;
        ArGl.Mesh mesh;
    }

    private static int shells = 60;
    private static int purple = 12;
    private static Shape whelk;
    private static Shape quahog;
    private static volatile Shape stump;
    private static volatile Shape purpleBead;
    private static volatile Shape whiteBead;
    // Where each bead comes to rest on the stump: its place and how it is turned (x, y, z, and a quaternion), in the order they fall.
    private static volatile float[][] rests;
    // Every shell where it lies, and every bead, each as one mesh (laid as their file is read, off the GL thread).
    private static volatile ArGl.Mesh heap;
    private static volatile ArGl.Mesh pile;

    /** How many shells lie in it, and how many of them are quahogs. Called before its pictures are asked for. */
    static synchronized void fill(int all, int quahogs) {
        if (all == shells && quahogs == purple) return;
        shells = all;
        purple = quahogs;
        heap = null;
        pile = null;
        lay();
    }

    static synchronized void releaseMemory() {
        whelk = null;
        quahog = null;
        stump = null;
        purpleBead = null;
        whiteBead = null;
        rests = null;
        heap = null;
        pile = null;
    }

    private static synchronized void read(Resources resources) throws IOException, JSONException {
        if (whelk == null) {
            Shape[] two = new Shape[2];
            readFile(resources, "shells.bin", new String[] {"whelk", "quahog"}, two);
            whelk = two[0];
            quahog = two[1];
        }
        if (stump == null) {
            Shape[] three = new Shape[3];
            JSONArray lie = readFile(resources, "stump.bin", new String[] {"stump", "purple", "white"}, three).getJSONArray("pile");
            float[][] at = new float[lie.length()][7];
            for (int k = 0; k < at.length; k++) {
                for (int i = 0; i < 7; i++) at[k][i] = (float) lie.getJSONArray(k).getDouble(i);
            }
            rests = at;
            purpleBead = three[1];
            whiteBead = three[2];
            stump = three[0];
        }
        lay();
    }

    /** Reads the file's named parts into out, and returns its header. */
    private static JSONObject readFile(Resources resources, String file, String[] names, Shape[] out) throws IOException, JSONException {
        byte[] bytes = ArHandwork.read(resources, file);
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int header = data.getInt(0);
        JSONObject head = new JSONObject(new String(bytes, 4, header, StandardCharsets.UTF_8));
        JSONArray parts = head.getJSONArray("parts");
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.getJSONObject(i);
            for (int n = 0; n < names.length; n++) if (names[n].equals(part.getString("name"))) out[n] = shape(data, header + 4, part);
        }
        for (int n = 0; n < names.length; n++) if (out[n] == null) throw new IOException(file + " has no " + names[n]);
        return head;
    }

    private static Shape shape(ByteBuffer data, int base, JSONObject part) throws JSONException {
        JSONArray uv = part.getJSONArray("uv");
        float metres = (float) part.getDouble("reach") / 32767f;
        int count = part.getInt("points");
        int p = base + part.getInt("p");
        int n = base + part.getInt("n");
        int t = base + part.getInt("t");
        int index = base + part.getInt("i");
        Shape shape = new Shape();
        shape.points = new float[count * 8];
        for (int i = 0; i < count; i++) {
            int o = i * 8;
            float nx = data.get(n + i * 3);
            float ny = data.get(n + i * 3 + 1);
            float nz = data.get(n + i * 3 + 2);
            float length = Math.max(1f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
            for (int c = 0; c < 3; c++) shape.points[o + c] = data.getShort(p + i * 6 + c * 2) * metres;
            shape.points[o + 3] = nx / length;
            shape.points[o + 4] = ny / length;
            shape.points[o + 5] = nz / length;
            shape.points[o + 6] = (float) (uv.getDouble(0) + (data.getShort(t + i * 4) & 0xffff) / 65535f * uv.getDouble(2));
            shape.points[o + 7] = (float) (uv.getDouble(1) + (data.getShort(t + i * 4 + 2) & 0xffff) / 65535f * uv.getDouble(3));
        }
        shape.corners = new short[part.getInt("triangles") * 3];
        for (int i = 0; i < shape.corners.length; i++) shape.corners[i] = data.getShort(index + i * 2);
        shape.mesh = new ArGl.Mesh(shape.points, shape.corners);
        return shape;
    }

    /** Lays the shells and the beads out, each lot as one mesh (at most 100 whelks of 460 points: within a short's reach). */
    private static synchronized void lay() {
        if (heap == null && whelk != null && quahog != null) {
            List<Shell> laid = places(shells, purple);
            Shape[] shapes = new Shape[laid.size()];
            float[][] models = new float[shapes.length][16];
            for (int k = 0; k < shapes.length; k++) {
                Shell shell = laid.get(k);
                shapes[k] = shell.quahog ? quahog : whelk;
                float[] m = models[k];
                Matrix.setIdentityM(m, 0);
                Matrix.translateM(m, 0, shell.x, shell.y, shell.z);
                Matrix.rotateM(m, 0, (float) Math.toDegrees(shell.way), 0f, 1f, 0f);
                Matrix.rotateM(m, 0, (float) Math.toDegrees(shell.tip), 1f, 0f, 0f);
                Matrix.rotateM(m, 0, (float) Math.toDegrees(shell.tip * 0.6f), 0f, 0f, 1f);
                Matrix.scaleM(m, 0, shell.size, shell.size, shell.size);
            }
            heap = joined(shapes, models);
        }
        if (pile == null && stump != null) {
            Shape[] shapes = new Shape[beads()];
            float[][] models = new float[shapes.length][];
            for (int k = 0; k < shapes.length; k++) {
                shapes[k] = quahog(k, shells, purple) ? purpleBead : whiteBead;
                models[k] = fallen(k, 1f);
            }
            pile = joined(shapes, models);
        }
    }

    /** Shapes, each in its own place, as one mesh, in their order. */
    private static ArGl.Mesh joined(Shape[] shapes, float[][] models) {
        int points = 0;
        int corners = 0;
        for (Shape shape : shapes) {
            points += shape.points.length;
            corners += shape.corners.length;
        }
        float[] all = new float[points];
        short[] index = new short[corners];
        int at = 0;
        int corner = 0;
        for (int k = 0; k < shapes.length; k++) {
            float[] m = models[k];
            float size = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
            float[] from = shapes[k].points;
            int first = at / 8;
            for (int i = 0; i < from.length; i += 8, at += 8) {
                for (int row = 0; row < 3; row++) {
                    all[at + row] = m[row] * from[i] + m[4 + row] * from[i + 1] + m[8 + row] * from[i + 2] + m[12 + row];
                    all[at + 3 + row] = (m[row] * from[i + 3] + m[4 + row] * from[i + 4] + m[8 + row] * from[i + 5]) / size;
                }
                all[at + 6] = from[i + 6];
                all[at + 7] = from[i + 7];
            }
            for (short c : shapes[k].corners) index[corner++] = (short) (first + (c & 0xffff));
        }
        return new ArGl.Mesh(all, index);
    }

    // ---- The orb, and what falls out of it ----

    // The orb swells for this long before the first bead leaves it (seconds); the last leaves POUR later, and each falls for FALL.
    private static final float SWELL = 0.35f;
    private static final float POUR = 2f;
    private static final float FALL = 0.5f;
    /** How long it takes until the last bead lies on the stump. */
    static final float POURED = SWELL + POUR + FALL;

    /** How many beads there are: one for each shell. */
    static int beads() {
        return Math.min(shells, rests == null ? shells : rests.length);
    }

    /** Where the k-th bead is, this far (0 to 1) on its way from the orb down to its place: the wigwam's own frame. */
    private static float[] fallen(int k, float t) {
        float[] rest = rests[k];
        float left = 1f - t;
        double way = k * 2.4;
        float x = rest[0] * SIZE * t + 0.05f * (float) Math.sin(way) * left;
        float y = STUMP_TOP + ORB_UP + (rest[1] * SIZE - ORB_UP) * t * t;
        float z = rest[2] * SIZE * t + 0.05f * (float) Math.cos(way) * left;
        float qx = rest[3];
        float qy = rest[4];
        float qz = rest[5];
        float qw = rest[6];
        float size = SIZE * Math.min(1f, 0.25f + t * 3f);
        float[] m = {
            (1 - 2 * (qy * qy + qz * qz)) * size, 2 * (qx * qy + qz * qw) * size, 2 * (qx * qz - qy * qw) * size, 0f,
            2 * (qx * qy - qz * qw) * size, (1 - 2 * (qx * qx + qz * qz)) * size, 2 * (qy * qz + qx * qw) * size, 0f,
            2 * (qx * qz + qy * qw) * size, 2 * (qy * qz - qx * qw) * size, (1 - 2 * (qx * qx + qy * qy)) * size, 0f,
            x, y, z - ArWigwam.RZ, 1f};
        // Tumbling, less and less, until it lies as it will.
        if (left > 0f) Matrix.rotateM(m, 0, left * 260f, (float) Math.sin(way), 0.4f, (float) Math.cos(way));
        return m;
    }

    /** The orb's middle (world) in the wigwam at base. */
    static float[] orb(float[] base, float scale) {
        return ArWigwam.local(ArWigwam.model(base, scale), 0f, STUMP_TOP + ORB_UP, -ArWigwam.RZ);
    }

    /** Where its light comes from: over it, so that it reaches the shelves and the top of the stump isn't bleached by it. */
    static float[] light(float[] base, float scale) {
        return ArWigwam.local(ArWigwam.model(base, scale), 0f, STUMP_TOP + ORB_UP + 0.4f, -ArWigwam.RZ);
    }

    /** The colour of its light on the house, since seconds after the orb opened (below 0: it is closed). */
    static float[] glow(float since) {
        float open = opened(since);
        float[] colour = new float[3];
        for (int i = 0; i < 3; i++) colour[i] = CLOSED[i] + (OPENED[i] - CLOSED[i]) * open;
        return colour;
    }

    /** How far the orb has opened, 0 to 1. */
    private static float opened(float since) {
        float open = Math.max(0f, Math.min(1f, since / 0.9f));
        return open * open * (3f - 2f * open);
    }

    /** Whether a point (world) is close enough to the stump for the orb to open. */
    static boolean near(float[] base, float scale, float[] point) {
        float[] at = ArWigwam.toLocal(base, scale, point);
        return at != null && Math.hypot(at[0], at[2] + ArWigwam.RZ) < NEAR;
    }

    /** What lies and stands in the wigwam at base: the shells, the stump, and since seconds after the orb opened (below 0: it is closed) its beads. */
    static void addMeshes(float[] base, float scale, float since, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArGl.Mesh lying = heap;
        ArGl.Mesh beads = pile;
        Shape wood = stump;
        float[] model = ArWigwam.model(base, scale);
        float[] light = light(base, scale);
        float[] glow = glow(since);
        float[] house = ArWigwam.house(base, scale);
        if (lying != null && ready.has(SHELLS)) meshes.add(lit(lying, model, SHELLS, 0.2f, 0.16f, 26f, light, glow, house));
        if (wood == null || beads == null || !ready.has(STUMP)) return;
        float[] middle = model.clone();
        Matrix.translateM(middle, 0, 0f, 0f, -ArWigwam.RZ);
        Matrix.scaleM(middle, 0, SIZE, SIZE, SIZE);
        meshes.add(lit(wood.mesh, middle, STUMP, 0.12f, 0.04f, 10f, light, glow, house));
        if (since < SWELL) return;
        int many = beads();
        // They fall in their order, so those that lie are the first part of the pile's one mesh.
        int down = since >= POURED ? many : Math.max(0, Math.min(many, (int) Math.floor((since - SWELL - FALL) * many / POUR) + 1));
        if (down > 0) {
            ArGl.MeshDraw draw = lit(beads, model, STUMP, 0.3f, 0.3f, 34f, light, glow, house);
            draw.corners = beads.count / many * down;
            meshes.add(draw);
        }
        for (int k = down; k < many; k++) {
            float t = (since - SWELL - k * POUR / many) / FALL;
            if (t <= 0f) break;
            float[] m = new float[16];
            Matrix.multiplyMM(m, 0, model, 0, fallen(k, Math.min(1f, t)), 0);
            meshes.add(lit((quahog(k, shells, purple) ? purpleBead : whiteBead).mesh, m, STUMP, 0.3f, 0.3f, 34f, light, glow, house));
        }
    }

    private static ArGl.MeshDraw lit(ArGl.Mesh mesh, float[] model, String texture, float lighter, float gloss, float shine, float[] light, float[] glow, float[] house) {
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(mesh, model, texture);
        draw.gloss = gloss;
        draw.shine = shine;
        // A little lighter than the rest of the house, so it is what is seen first.
        draw.sun = ArWigwam.INSIDE_SUN + lighter;
        draw.fire = light;
        draw.glow = glow;
        draw.house = house;
        return draw;
    }

    /**
     * The orb over the stump, breathing slowly, with its light in the air round it, and the soft dark the stump and
     * the beads stand in. Opened, the orb swells and fades, and only the light stays over the beads.
     */
    static void addQuads(float[] base, float scale, float time, float since, float[] right, float[] up, ArModels.Ready ready, List<ArWigwam.Quad> quads) {
        float[] model = ArWigwam.model(base, scale);
        if (ready.has(SHADE)) {
            quads.add(ArWigwam.flat(model, 0f, 0.011f, -ArWigwam.RZ, 0.4f, SHADE, 0.75f, 0f).housed(ArGl.STICKER_SLACK));
            float lying = Math.max(0f, Math.min(1f, (since - SWELL - FALL) / POUR));
            if (lying > 0f) quads.add(ArWigwam.flat(model, 0f, STUMP_TOP + 0.003f, -ArWigwam.RZ, 0.17f, SHADE, 0.6f * lying, 0f).housed(1f));
        }
        float open = opened(since);
        float breath = (float) Math.sin(time * 1.9f);
        float[] point = ArWigwam.local(model, 0f, STUMP_TOP + ORB_UP * (1f - 0.55f * open) + 0.012f * (float) Math.sin(time * 0.9f) * (1f - open), -ArWigwam.RZ);
        if (ready.has(HALO)) {
            float wide = (0.95f - 0.2f * open) * scale;
            quads.add(new ArWigwam.Quad(ArWigwam.facing(point, right, up, wide, wide, 0f), point, HALO, (0.55f + 0.06f * breath) * (1f - 0.62f * open), 1f).housed(1f));
        }
        if (open >= 1f || !ready.has(ORB)) return;
        float wide = ORB_ACROSS * scale * (1f + 0.03f * breath + 1.1f * open);
        ArWigwam.Quad orb = new ArWigwam.Quad(ArWigwam.facing(point, right, up, wide, wide, 0f), point, ORB, (0.92f + 0.08f * breath) * (1f - open), 0f).housed(1f);
        orb.id = ORB_ID;
        quads.add(orb);
    }
}
