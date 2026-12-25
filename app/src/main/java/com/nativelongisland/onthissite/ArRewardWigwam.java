package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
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
 * The little wigwam someone found on the map, set down in AR (Jeremy, 2026-12-24: "instead of the
 * normal traditional things inside, it can be the reward inside when they walk into it in AR that is
 * 50-100 random wampum shells revealed when guided inside"). It is the Place drawer's wigwam
 * (ArWigwam) with its fire, its bench and its shelves and none of what stands and hangs there; the
 * shells come out one after another once the visitor is in. The website's 3D window lays them the
 * same way (shellPlaces and layShells in its object-models.js), from the same two shapes: a quahog
 * makes purple beads, a whelk white ones.
 */
final class ArRewardWigwam {
    static final String ID = "reward-wigwam";
    static final String SHELLS = "wig:shells";
    static final String SIGN = "wig:reward-sign";

    private ArRewardWigwam() {}

    /** The meshes of the wigwam that stay (ArWigwam.parts, by its place in the list): the house, its floor, frame, bench, shelves and hearth. */
    static boolean keeps(int part) {
        return part < 7 || part == 8 || part == 9;
    }

    static String[] textures() {
        return new String[] {"wig:thatch", "wig:pole", "wig:inner", "wig:floor", "wig:stone", "wig:char", "wig:endgrain", "wig:mat", "wig:door",
            "wig:flame0", "wig:flame1", "wig:flame2", "wig:flame3", "wig:ember", "wig:ash", "wig:smoke", "wig:contact",
            "wig:doorglow", "wig:doorspill", "wig:sky", SHELLS, SIGN};
    }

    /** One of its own two pictures (the shells' shapes are read with theirs), or null for the wigwam's. */
    static Bitmap texture(String key, Resources resources) {
        if (SIGN.equals(key)) return ArMidden.face("LITTLE WIGWAM", "Walk in");
        if (!SHELLS.equals(key)) return null;
        try {
            read(resources);
            return ArHandwork.picture(resources, "shells.webp");
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("shells unreadable", error);
        }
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

    // In the order they come out: along the bench, on the two shelves across from the door, and in heaps on the floor.
    // How many of all, the middle (x, y, z), how far they spread across and deep (0: a heap), and the way a quahog leans.
    private static final double[][] SHELVES = {
        {0.2, -1.39, 0.395, -1.88, 0.21, 0.6, Math.PI / 2}, {0.18, 0.05, 0.57, -3.09, 0.66, 0.1, 0}, {0.18, 0.05, 1.07, -3.09, 0.66, 0.1, 0},
        {0.15, -0.68, 0.008, -2.62, 0, 0, 0}, {0.14, 0.9, 0.008, -2.62, 0, 0, 0}, {0.15, 1.42, 0.008, -2.02, 0, 0, 0}};

    private static long seed;

    private static double random() {
        seed = seed * 16807 % 2147483647L;
        return seed / 2147483647.0;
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
                int k = first + n;
                Shell one = new Shell();
                one.quahog = (k + 1) * purple / shells > k * purple / shells;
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

    /** A whelk and a quahog as read, in metres: 8 numbers a point, and their corners. */
    private static final class Shape {
        float[] points;
        short[] corners;
        ArGl.Mesh mesh;
    }

    private static int shells = 60;
    private static int purple = 12;
    private static List<Shell> laid;
    private static Shape whelk;
    private static Shape quahog;
    // Every shell where it lies, as one mesh, for once they have all come out.
    private static ArGl.Mesh heap;

    /** How many shells lie in it, and how many of them are quahogs. Called before its pictures are asked for. */
    static synchronized void fill(int all, int quahogs) {
        if (all == shells && quahogs == purple) return;
        shells = all;
        purple = quahogs;
        laid = null;
        heap = null;
    }

    static synchronized void releaseMemory() {
        whelk = null;
        quahog = null;
        laid = null;
        heap = null;
    }

    private static synchronized void read(Resources resources) throws IOException, JSONException {
        if (whelk == null) {
            byte[] bytes = ArHandwork.read(resources, "shells.bin");
            ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            int header = data.getInt(0);
            JSONArray parts = new JSONObject(new String(bytes, 4, header, StandardCharsets.UTF_8)).getJSONArray("parts");
            for (int i = 0; i < parts.length(); i++) {
                Shape shape = shape(data, header + 4, parts.getJSONObject(i));
                if ("quahog".equals(parts.getJSONObject(i).getString("name"))) quahog = shape;
                else whelk = shape;
            }
        }
        lay();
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

    /** Lays them out, and makes the one mesh of them all (at most 100 whelks of 460 points: within a short's reach). */
    private static synchronized void lay() {
        if (heap != null || whelk == null || quahog == null) return;
        laid = places(shells, purple);
        int points = 0;
        int corners = 0;
        for (Shell shell : laid) {
            Shape shape = shell.quahog ? quahog : whelk;
            points += shape.points.length;
            corners += shape.corners.length;
        }
        float[] all = new float[points];
        short[] index = new short[corners];
        int at = 0;
        int corner = 0;
        float[] m = new float[16];
        for (Shell shell : laid) {
            Shape shape = shell.quahog ? quahog : whelk;
            Matrix.setIdentityM(m, 0);
            pose(m, shell, 1f);
            int from = at / 8;
            for (int i = 0; i < shape.points.length; i += 8, at += 8) {
                for (int row = 0; row < 3; row++) {
                    all[at + row] = m[row] * shape.points[i] + m[4 + row] * shape.points[i + 1] + m[8 + row] * shape.points[i + 2] + m[12 + row];
                    all[at + 3 + row] = (m[row] * shape.points[i + 3] + m[4 + row] * shape.points[i + 4] + m[8 + row] * shape.points[i + 5]) / shell.size;
                }
                all[at + 6] = shape.points[i + 6];
                all[at + 7] = shape.points[i + 7];
            }
            for (short c : shape.corners) index[corner++] = (short) (from + (c & 0xffff));
        }
        heap = new ArGl.Mesh(all, index);
    }

    // ---- Coming out ----

    // The last one starts this long after the first (seconds), and each takes COME to settle.
    private static final float ALL_OUT = 3.6f;
    private static final float COME = 0.5f;
    /** How long it takes until they have all come out. */
    static final float SHOWN = ALL_OUT + COME;

    /** Moves m to a shell that has come up this far (0 to 1): down onto its place, turning a little. */
    private static void pose(float[] m, Shell shell, float up) {
        Matrix.translateM(m, 0, shell.x, shell.y + 0.16f * (1 - up), shell.z);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(shell.way - 1.2f * (1 - up)), 0f, 1f, 0f);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(shell.tip), 1f, 0f, 0f);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(shell.tip * 0.6f), 0f, 0f, 1f);
        float size = Math.max(shell.size * up, 1e-3f);
        Matrix.scaleM(m, 0, size, size, size);
    }

    /** The shells in a wigwam at base, time seconds after the first one came out (below 0: none yet). */
    static void addShells(float[] base, float scale, float time, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        if (time < 0f || !ready.has(SHELLS)) return;
        List<Shell> places;
        ArGl.Mesh whole;
        synchronized (ArRewardWigwam.class) {
            lay();
            places = laid;
            whole = heap;
            if (whole == null) return;
        }
        float[] model = ArWigwam.model(base, scale);
        float[] fire = ArWigwam.firelight(base, scale);
        float[] house = ArWigwam.house(base, scale);
        if (time > SHOWN) {
            meshes.add(lit(whole, model, fire, house));
            return;
        }
        for (int k = 0; k < places.size(); k++) {
            float t = (time - k * ALL_OUT / places.size()) / COME;
            if (t <= 0f) break;
            t = Math.min(1f, t);
            Shell shell = places.get(k);
            float[] m = model.clone();
            pose(m, shell, t * t * (3 - 2 * t));
            meshes.add(lit(shell.quahog ? quahog.mesh : whelk.mesh, m, fire, house));
        }
    }

    private static ArGl.MeshDraw lit(ArGl.Mesh mesh, float[] model, float[] fire, float[] house) {
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(mesh, model, SHELLS);
        draw.gloss = 0.16f;
        draw.shine = 26f;
        // A little lighter than the rest of the house, so they are what is seen first.
        draw.sun = ArWigwam.INSIDE_SUN + 0.2f;
        draw.fire = fire;
        draw.house = house;
        return draw;
    }

    /** Over the door until the visitor has gone in: "Walk in". */
    static ArWigwam.Quad sign(float[] base, float scale, float[] eye) {
        float[] point = ArWigwam.local(ArWigwam.model(base, scale), 0f, ArWigwam.DOOR_TOP + 0.34f, ArWigwam.doorPlane() + 0.28f);
        float wide = 0.62f * scale;
        return new ArWigwam.Quad(ArWigwam.upright(point, eye, wide, wide * ArMidden.LABEL_ASPECT), point, SIGN, 0.97f, 0f).housed(1f);
    }
}
