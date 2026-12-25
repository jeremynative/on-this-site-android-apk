package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.opengl.Matrix;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * A wigwam a visitor can plant and walk into: a dome thatched with grass in
 * overlapping rows (ArThatch) over a frame of bent poles lashed together, an open
 * smoke hole at the top where the grass ends loose (the sky shows through it
 * from inside), a low doorway (a grown person stoops) hung with a
 * hide door that swings aside as the visitor pushes through, glowing with the
 * firelight from outside, and a plume of smoke rising from the hole and
 * drifting off, seen from far away. Inside, reed mats hang round the
 * walls on a lattice of poles; a fire burns in a ring of river stones and lights
 * the room; furs are piled on a bench along the wall, hanging over its edge;
 * a pole rack holds coiled and wicker baskets and gourds, with firewood under
 * it; there are a hickory stump seat, braided corn and feather plumes and
 * fibre bundles hanging from the frame, a netted bag, a coil of cord, a paddle,
 * a kettle of corn mush hung over the fire from a pole laid across two forked
 * sticks, bubbling and steaming; squash, beans, shellfish in a bowl, a mortar
 * and pestle, and herbs; and wampum work on a board at the bench's near end: a
 * bracelet half woven, loose beads in a dish, deer sinew and a quahog shell.
 *
 * Words from the Knowledgebase float over the things they name, with their
 * sources: from "Algonquian Languages of Long Island" (Harrington's 1903 list
 * and the Shinnecock Elders' 2014 catalogue), from "Native Plants" (Jefferson's
 * 1791 Unquachog vocabulary), which that article points to for plant words, and
 * modern Unkechaug spellings from Fielding and Wallace's dictionary (2021), as
 * the "Wampum" and "Quahog" articles give them. A tapped word opens its card:
 * how the thing was used, the word's other recorded forms, and the sources.
 * They hide with Hide all; the wigwam stays.
 *
 * Everything is built and drawn here in code, so nothing is downloaded. Its
 * frame: the door at the origin facing +Z (the visitor), the wigwam behind it.
 */
final class ArWigwam {
    private ArWigwam() {}

    // At scale 1 (metres): about 4.2 by 3.8 m and 2.45 m high, with a door a
    // grown person can walk through and an open smoke hole 1.2 m across (the sky shows through it,
    // nothing over it: the poles end at its rim).
    static final float RX = 2.1f;
    static final float RZ = 1.9f;
    static final float HEIGHT = 2.45f;
    static final float DOOR_HALF = 0.4f;
    // Low enough that a grown person stoops to go in.
    static final float DOOR_TOP = 1.42f;
    static final float HOLE = 0.6f;
    // Steeper than a half ellipse, as bent poles stand.
    private static final float SHAPE = 2f / 2.2f;
    // The fire, under the smoke hole.
    static final float[] FIRE = {0f, 0f, -RZ};
    // Set a few centimetres into the ground, so its foot meets it even where
    // ARCore's ground sits a little high.
    static final float SINK = 0.04f;
    // Daylight inside: from the door, the smoke hole and through the mats.
    static final float INSIDE_SUN = 0.5f;

    /** The wigwam's frame for its anchor and size: scaled, and sunk into the ground. */
    static float[] model(float[] base, float scale) {
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        Matrix.translateM(model, 0, 0f, -SINK, 0f);
        return model;
    }

    /**
     * The house's own measures, for what hides it (ArGl.HIDDEN): rows that take a world point to
     * how far across (1 at the walls), how high (1 at the top) and how far front to back it is.
     */
    static float[] house(float[] base, float scale) {
        float[] inverse = new float[16];
        if (!Matrix.invertM(inverse, 0, model(base, scale), 0)) return null;
        float[] rows = new float[12];
        for (int i = 0; i < 4; i++) {
            rows[i] = inverse[i * 4] / RX;
            rows[4 + i] = inverse[i * 4 + 1] / HEIGHT;
            rows[8 + i] = (inverse[i * 4 + 2] + (i == 3 ? RZ : 0f)) / RZ;
        }
        return rows;
    }

    // ---- The things, as meshes grouped by texture ----

    /** One textured mesh: where it is lit from (outside or inside by the fire) and how it shines. */
    static final class Part {
        final String texture;
        final ArGl.Mesh mesh;
        final boolean inside;
        final float gloss;
        final float shine;

        Part(String texture, ArGl.Mesh mesh, boolean inside, float gloss, float shine) {
            this.texture = texture;
            this.mesh = mesh;
            this.inside = inside;
            this.gloss = gloss;
            this.shine = shine;
        }
    }

    private static List<Part> parts;
    // Only the house, for what its finder is given in it (ArRewardWigwam).
    private static List<Part> bareParts;

    /** Lets go of the meshes kept between AR visits; the next visit builds them again (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        parts = null;
        bareParts = null;
        flap = null;
    }

    /**
     * The house and nothing else, built once: its grass, door frame, lining and floor, its poles with the
     * bench, the shelves and the wood stacked under them, and its mats. No fire, and nothing round it.
     */
    static synchronized List<Part> bareParts() {
        if (bareParts != null) return bareParts;
        List<Part> list = new ArrayList<>();
        if (parts != null) list.addAll(parts.subList(0, 4));
        else addHouse(list);
        list.add(frame(true));
        list.add(matting());
        bareParts = list;
        return bareParts;
    }

    /** The grass, the door frame, the lining and the floor. */
    private static void addHouse(List<Part> list) {
        Builder thatch = new Builder();
        ArThatch.rows(thatch);
        list.add(new Part("wig:thatch", thatch.build(), false, 0.03f, 6f));
        Builder poles = new Builder();
        doorFrame(poles);
        list.add(new Part("wig:pole", poles.build(), false, 0.05f, 10f));
        Builder lining = new Builder();
        innerLining(lining);
        list.add(new Part("wig:inner", lining.build(), true, 0.02f, 6f));
        Builder floor = new Builder();
        disc(floor, translate(0f, 0.006f, -RZ), RX - 0.06f, RZ - 0.06f, 40, 0.6f);
        list.add(new Part("wig:floor", floor.build(), true, 0f, 4f));
    }

    /** All that is of bark-covered poles inside. */
    private static Part frame(boolean bare) {
        Builder frame = new Builder();
        innerFrame(frame);
        furnitureWood(frame, bare);
        firewood(frame);
        return new Part("wig:pole", frame.build(), true, 0.06f, 12f);
    }

    private static Part matting() {
        Builder mats = new Builder();
        mats(mats);
        return new Part("wig:mat", mats.build(), true, 0.02f, 6f);
    }

    /** The wigwam's meshes, built once. */
    static synchronized List<Part> parts() {
        if (parts != null) return parts;
        List<Part> list = new ArrayList<>();
        if (bareParts != null) list.addAll(bareParts.subList(0, 4));
        else addHouse(list);
        list.add(frame(false));
        Builder stones = new Builder();
        hearthStones(stones);
        list.add(new Part("wig:stone", stones.build(), true, 0.12f, 24f));
        Builder logs = new Builder();
        fireLogs(logs);
        list.add(new Part("wig:char", logs.build(), true, 0.05f, 12f));
        Builder wood = new Builder();
        carvedWood(wood);
        list.add(new Part("wig:wood", wood.build(), true, 0.06f, 14f));
        Builder grain = new Builder();
        disc(grain, translate(STUMP[0], 0.42f, STUMP[2]), 0.17f, 0.17f, 18, 0f);
        list.add(new Part("wig:endgrain", grain.build(), true, 0.04f, 10f));
        list.add(matting());
        Builder furs = new Builder();
        furs(furs);
        list.add(new Part("wig:fur", furs.build(), true, 0.05f, 8f));
        Builder corn = new Builder();
        Builder husks = new Builder();
        corn(corn, husks);
        list.add(new Part("wig:corn", corn.build(), true, 0.15f, 24f));
        list.add(new Part("wig:husk", husks.build(), true, 0.02f, 6f));
        Builder kettle = new Builder();
        kettle(kettle);
        list.add(new Part("wig:iron", kettle.build(), true, 0.3f, 24f));
        Builder mush = new Builder();
        disc(mush, translate(FIRE[0], STEW, FIRE[2]), KETTLE_RADIUS - 0.009f, KETTLE_RADIUS - 0.009f, 24, 0f);
        list.add(new Part("wig:mush", mush.build(), true, 0.18f, 30f));
        Builder wicker = new Builder();
        Builder coiled = new Builder();
        baskets(wicker, coiled);
        list.add(new Part("wig:basket", wicker.build(), true, 0.03f, 8f));
        list.add(new Part("wig:coil", coiled.build(), true, 0.04f, 10f));
        Builder beans = new Builder();
        beanHeap(beans);
        list.add(new Part("wig:beans", beans.build(), true, 0.1f, 20f));
        // The squash's stems' picture serves the gourds' too; the clams go in the net bag as well as the bowl.
        Builder squash = new Builder();
        squash(squash);
        Builder gourd = new Builder();
        gourds(gourd, squash);
        Builder shells = new Builder();
        shells(shells);
        quahog(shells);
        Builder net = new Builder();
        Builder cord = new Builder();
        netBag(net, shells, cord);
        cordCoil(cord);
        list.add(new Part("wig:squash", squash.build(), true, 0.2f, 22f));
        list.add(new Part("wig:gourd", gourd.build(), true, 0.15f, 18f));
        list.add(new Part("wig:shell", shells.build(), true, 0.25f, 30f));
        Builder herbs = new Builder();
        herbs(herbs, cord);
        list.add(new Part("wig:herb", herbs.build(), true, 0f, 4f));
        Builder feathers = new Builder();
        feathers(feathers);
        list.add(new Part("wig:feather", feathers.build(), true, 0.08f, 12f));
        Builder fibres = new Builder();
        fibres(fibres);
        list.add(new Part("wig:fibre", fibres.build(), true, 0.02f, 6f));
        list.add(new Part("wig:net", net.build(), true, 0.02f, 6f));
        list.add(new Part("wig:cord", cord.build(), true, 0.04f, 8f));
        Builder white = new Builder();
        Builder purple = new Builder();
        Builder sinew = new Builder();
        wampum(white, purple, sinew);
        sinew(sinew);
        list.add(new Part("wig:whitebead", white.build(), true, 0.35f, 40f));
        list.add(new Part("wig:purplebead", purple.build(), true, 0.35f, 40f));
        list.add(new Part("wig:sinew", sinew.build(), true, 0.2f, 16f));
        parts = list;
        return parts;
    }

    // The hide door: two flaps hanging from the lintel, each swinging on its own.
    private static ArGl.Mesh flap;

    /** Where the door's flaps hang from: the lintel's height and depth (the wigwam's frame). */
    static float doorPlane() {
        return dome(0f, phiAt(DOOR_TOP), 0.035f)[2];
    }

    private static final float FLAP_WIDTH = DOOR_HALF + 0.05f;
    private static final float FLAP_HEIGHT = DOOR_TOP - 0.06f;

    /**
     * The meshes for a wigwam at base: its grass and door frame outside in
     * daylight; inside, its lining, floor and everything in it lit dimly by day
     * and by the fire; and the hide door, its flaps swung as door says (the
     * door's state, null for hanging closed). Parts show as their textures are ready. glow: only
     * the house with its bench and shelves, lit in this colour by the orb in it instead of a fire
     * (ArRewardWigwam); null for the wigwam with its fire.
     */
    static void addMeshes(float[] base, float scale, float[] door, float[] glow, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        boolean bare = glow != null;
        float[] model = model(base, scale);
        float[] fire = bare ? ArRewardWigwam.light(base, scale) : firelight(base, scale);
        float[] house = house(base, scale);
        for (Part part : bare ? bareParts() : parts()) {
            if (!ready.has(part.texture)) continue;
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(part.mesh, model, part.texture);
            draw.gloss = part.gloss;
            draw.shine = part.shine;
            draw.house = house;
            if (part.inside) {
                draw.sun = INSIDE_SUN;
                draw.fire = fire;
                draw.glow = glow;
            }
            meshes.add(draw);
        }
        if (!ready.has("wig:door")) return;
        synchronized (ArWigwam.class) {
            if (flap == null) flap = flapMesh();
        }
        float plane = doorPlane();
        for (int side = -1; side <= 1; side += 2) {
            float pitch = door == null ? 0f : door[side < 0 ? 0 : 4];
            float part = door == null ? 0f : door[side < 0 ? 2 : 6];
            float[] m = model.clone();
            Matrix.translateM(m, 0, side * FLAP_WIDTH, DOOR_TOP - 0.03f, plane);
            Matrix.rotateM(m, 0, (float) Math.toDegrees(-side * part), 0f, 1f, 0f);
            Matrix.rotateM(m, 0, (float) Math.toDegrees(pitch), 1f, 0f, 0f);
            if (side > 0) Matrix.scaleM(m, 0, -1f, 1f, 1f);
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(flap, m, "wig:door");
            draw.gloss = 0.05f;
            draw.shine = 8f;
            draw.sun = 0.8f;
            draw.fire = fire;
            draw.glow = glow;
            draw.house = house;
            meshes.add(draw);
        }
    }

    /** One flap of the hide door: from its outer edge (x 0) to the middle, hanging from y 0, bowed a little. */
    private static ArGl.Mesh flapMesh() {
        Builder b = new Builder();
        int columns = 4;
        int rows = 6;
        int first = b.count();
        for (int r = 0; r <= rows; r++) {
            float t = r / (float) rows;
            for (int c = 0; c <= columns; c++) {
                float u = c / (float) columns;
                float bow = 0.025f * (float) Math.sin(Math.PI * u) * (0.4f + 0.6f * t);
                b.vertex(u * FLAP_WIDTH, -t * FLAP_HEIGHT, bow, 0f, 0f, 1f, u, t);
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int a = first + r * (columns + 1) + c;
                int d = a + columns + 1;
                b.triangle(a, d, a + 1);
                b.triangle(d, d + 1, a + 1);
            }
        }
        return b.build();
    }

    /**
     * Moves the door's flaps on, dt seconds: each swings away from the visitor
     * as they come through (seen from the wigwam's frame, camera; null when
     * away), more on the side they push, parting in the middle, and springs
     * back once they are past, stirring a little in the breeze. door holds each
     * flap's swing and its speed, and its parting and speed.
     */
    static void stepDoor(float[] door, float[] camera, float dt, float time) {
        dt = Math.min(dt, 0.05f);
        float plane = doorPlane();
        for (int side = -1; side <= 1; side += 2) {
            int at = side < 0 ? 0 : 4;
            float pitch = 0.035f * (float) Math.sin(time * 0.9f + side);
            float part = 0f;
            if (camera != null) {
                float ahead = camera[2] - plane;
                float reach = 0.6f;
                boolean near = Math.abs(camera[0]) < DOOR_HALF + 0.35f && camera[1] < DOOR_TOP + 0.6f && Math.abs(ahead) < reach;
                if (near) {
                    float push = 1f - Math.abs(ahead) / reach;
                    float mine = Math.max(0.35f, Math.min(1f, 0.6f + 0.6f * side * camera[0] / DOOR_HALF));
                    float way = ahead >= 0 ? 1f : -1f;
                    pitch = way * (0.3f + 1.05f * push) * mine;
                    part = way * 0.65f * push;
                }
            }
            float[] targets = {pitch, part};
            for (int k = 0; k < 2; k++) {
                int i = at + k * 2;
                float accel = 38f * (targets[k] - door[i]) - 6.5f * door[i + 1];
                door[i + 1] += accel * dt;
                door[i] += door[i + 1] * dt;
            }
        }
    }

    /** A point (world) in the wigwam's own frame at base (unscaled metres), or null. */
    static float[] toLocal(float[] base, float scale, float[] point) {
        float[] inverse = new float[16];
        if (!Matrix.invertM(inverse, 0, model(base, scale), 0)) return null;
        float[] local = new float[4];
        Matrix.multiplyMV(local, 0, inverse, 0, new float[] {point[0], point[1], point[2], 1f}, 0);
        return new float[] {local[0], local[1], local[2]};
    }

    /** Every texture the wigwam draws with: its meshes', then the fire's, the smoke's and the labels'. */
    static String[] textures() {
        List<String> keys = new ArrayList<>(Arrays.asList(
            "wig:thatch", "wig:pole", "wig:inner", "wig:floor", "wig:stone", "wig:char", "wig:wood", "wig:endgrain",
            "wig:mat", "wig:fur", "wig:corn", "wig:husk", "wig:iron", "wig:mush", "wig:basket", "wig:coil", "wig:beans",
            "wig:squash", "wig:gourd", "wig:shell", "wig:herb", "wig:feather", "wig:fibre", "wig:net", "wig:cord", "wig:door",
            "wig:flame0", "wig:flame1", "wig:flame2", "wig:flame3", "wig:ember", "wig:ash", "wig:smoke", "wig:contact",
            "wig:doorglow", "wig:doorspill", "wig:sky", "wig:whitebead", "wig:purplebead", "wig:sinew", "wig:bubble"));
        for (Label label : LABELS) keys.add("wig:label:" + label.key);
        return keys.toArray(new String[0]);
    }

    /** Tiled textures repeat; the fire's, smoke's, labels' and cut-out ones are drawn once. */
    static boolean repeats(String key) {
        return !(key.startsWith("wig:flame") || key.startsWith("wig:label:") || key.equals("wig:ember")
            || key.equals("wig:ash") || key.equals("wig:smoke") || key.equals("wig:fur") || key.equals("wig:husk")
            || key.equals("wig:contact") || key.equals("wig:sky") || key.equals("wig:door") || key.equals("wig:feather") || key.equals("wig:fibre")
            || key.equals("wig:endgrain") || key.equals("wig:mush") || key.equals("wig:beans") || key.equals("wig:doorglow")
            || key.equals("wig:doorspill") || key.equals("wig:bubble") || key.equals("wig:char") || key.equals("wig:herb")
            || key.equals("wig:stone") || key.equals("wig:shell") || key.equals("wig:squash") || key.equals("wig:gourd"));
    }

    // ---- Where things stand inside (the fire is at FIRE) ----

    // The bench along the left wall (x from its back to its front edge, z from end to end, its top).
    private static final float BENCH_BACK = -1.7f;
    private static final float BENCH_FRONT = -1.08f;
    private static final float BENCH_FROM = -2.65f;
    private static final float BENCH_TO = -1.12f;
    private static final float BENCH_TOP = 0.38f;
    // The rack against the back wall (x from end to end, z from its back to its front, its shelves).
    private static final float RACK_LEFT = -0.75f;
    private static final float RACK_RIGHT = 0.85f;
    private static final float RACK_BACK = -3.28f;
    private static final float RACK_FRONT = -2.9f;
    private static final float[] SHELVES = {0.52f, 1.02f};
    private static final float RACK_TOP = 1.3f;
    private static final float[] STUMP = {0.78f, 0f, -1.48f};
    // The kettle hangs over the fire by its bail from a pole laid in the forks of two sticks,
    // its bottom where the flames lick it; the mush's surface (STEW) is where it bubbles and
    // steams. All of it stays inside the hearth's ring of stones, so visitors can walk round
    // the fire: the sticks stand in gaps among the stones (CRANE_REACH from the fire's middle,
    // along a line turned CRANE_TURN from the wigwam's width), and the pole ends just past them.
    private static final float CRANE_REACH = 0.62f;
    private static final float CRANE_TURN = (float) Math.toRadians(-32);
    private static final float CRANE_Y = 0.61f;
    private static final float KETTLE_BOTTOM = 0.34f;
    private static final float KETTLE_HEIGHT = 0.19f;
    private static final float KETTLE_RADIUS = 0.12f;
    private static final float STEW = KETTLE_BOTTOM + 0.155f;
    // The wampum work: a board laid over the furs at the bench's near end (its top's middle,
    // and half its width and length). On it: the bracelet's first row by its tied end, a dish
    // of loose beads, a hank of sinew and a quahog shell.
    private static final float[] WORK = {-1.4f, 0.435f, -1.42f};
    private static final float WORK_HALF_X = 0.15f;
    private static final float WORK_HALF_Z = 0.29f;
    private static final float BRACELET_Z = -1.19f;
    private static final float[] DISH = {-1.32f, 0f, -1.47f};
    private static final float[] SINEW = {-1.49f, 0f, -1.46f};
    private static final float[] SHELL = {-1.4f, 0f, -1.62f};
    private static final float[] BOWL = {-0.68f, 0f, -1.3f};
    private static final float[] BEANS = {1.45f, 0f, -1.6f};
    private static final float[][] SQUASH = {{1.38f, 0f, -2.32f}, {1.6f, 0f, -2.02f}, {1.15f, 0f, -2.55f}};
    private static final float CORN_X = -1.3f;
    private static final float CORN_Y = 1.72f;
    private static final float[] CORN_BUNCHES = {-2.35f, -1.9f, -1.47f};
    // A gourd on the top shelf, which its word floats over.
    private static final float[] GOURD = {0.45f, SHELVES[1] + 0.02f, -3.08f};
    private static final float[] MORTAR = {0.95f, 0f, -0.85f};

    // ---- The words ----

    /** Where a word is recorded: its language, the label's line, and what the opened card says about the record. */
    enum Record {
        HARRINGTON("Shinnecock and Poosepatuck", "Shinnecock and Poosepatuck · Harrington, 1903", ArObjects.HARRINGTON_ABOUT),
        ELDERS("Shinnecock", "Shinnecock · Elders' catalogue, 2014", ArObjects.ELDERS_ABOUT),
        JEFFERSON("Unquachog", "Unquachog · Jefferson, 1791",
            "About this word\n"
                + "It is from Thomas Jefferson's Unquachog (Poospatuck) vocabulary, collected at Brookhaven on June 13, 1791, "
                + "reprinted in Bonvillain and Stone, Languages and Lore of the Long Island Indians (pp. 17-18). Its spellings are "
                + "historical transcriptions: recorded forms, not modern standardized spellings."),
        UNKECHAUG("Unkechaug", "Unkechaug · Fielding and Wallace, 2021",
            "About this word\n"
                + "It is the modern Unkechaug spelling, from Stephanie Fielding and Chief Harry Wallace's Modern Unkechaug Grammar "
                + "and Dictionary (2021 edition), which also gives the spellings Thomas Jefferson recorded at Poospatuck in 1791.");

        final String language;
        final String line;
        final String about;

        Record(String language, String line, String about) {
            this.language = language;
            this.line = line;
            this.about = about;
        }
    }

    // Sources the words' cards cite, as their Knowledgebase articles give them.
    private static final String CITE_HARRINGTON = ArObjects.HARRINGTON_CREDIT;
    private static final String CITE_JEFFERSON = "Thomas Jefferson, Unquachog (Poospatuck) vocabulary, Brookhaven, June 13, 1791, in "
        + "Bonvillain and Stone, Languages and Lore of the Long Island Indians, pp. 17-18";
    private static final String CITE_ELDERS = "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders, "
        + "April 4, 2014, PDF ";
    private static final String CITE_DICTIONARY = "Stephanie Fielding with Chief Harry Wallace, Modern Unkechaug Grammar and "
        + "Dictionary (2021 edition), p. ";
    private static final String CITE_HUNTER = "Lois Marie Hunter, The Shinnecock Indians (1950)";
    private static final String CITE_STRONG = "John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700 "
        + "(1997), ";

    /** A word over a thing: what it is, the word, where it is recorded, and where it floats (the wigwam's frame). */
    static final class Label {
        final String key;
        final String english;
        final String word;
        final Record record;
        final String source;
        final float[] at;
        // Its width (metres at scale 1).
        final float width;
        // What its opened card tells besides the word: how the thing was used, the word's
        // recorded forms, and every source for both.
        String use = "";
        String forms = "";
        String sources = "";

        Label(String key, String english, String word, Record record, float[] at) {
            this(key, english, word, record, at, 0.27f);
        }

        Label(String key, String english, String word, Record record, float[] at, float width) {
            this.key = key;
            this.english = english;
            this.word = word;
            this.record = record;
            this.source = record.line;
            this.at = at;
            this.width = width;
        }

        Label tells(String use, String forms, String sources) {
            this.use = use;
            this.forms = forms;
            this.sources = sources;
            return this;
        }
    }

    // Every word sits inside the wigwam (the house's over its door), clear of the walls. What
    // each card says is drawn from the Knowledgebase articles its sources name; nothing is new.
    static final Label[] LABELS = {
        new Label("house", "house", "wíkam", Record.HARRINGTON, new float[] {0f, 1.78f, 0.28f}, 0.55f).tells(
            "A wigwam was a family's home, with the fire in the middle and the smoke hole above it. Shinnecock Elders remembered "
                + "phragmites, cattails and bluestem grasses used for dwelling coverings and mats, and deer hides hung as door "
                + "coverings. In a June 10, 1658 agreement with Lion Gardiner, Wyandanch kept the summer harvest of flags and "
                + "bulrushes for mats. Lois Marie Hunter wrote that Wickham Cuffee, a Shinnecock elder, remembered the last wigwam "
                + "used as a home and helped explain how it was built. He told M. R. Harrington about the old houses in 1902, and later "
                + "taught William Orchard, who made a museum's model of one.",
            "Harrington wrote wíkam for house in his 1903 Shinnecock and Poosepatuck list. At Poospatuck in 1791 Thomas Jefferson "
                + "wrote weécho; the modern Unkechaug spelling is wicuw, house or dwelling place.",
            CITE_HARRINGTON + "; On This Site, \"Wickham Cuffee\", \"Wyandanch\" and \"Phragmites and reed work\"; " + CITE_HUNTER
                + "; Gaynell Stone, ed., The Shinnecock Indians: A Culture History (1983); " + CITE_ELDERS + "pp. 8-9; "
                + CITE_DICTIONARY + "193"),
        new Label("corn", "Indian corn", "sowhámmen", Record.JEFFERSON, new float[] {-0.92f, 1.92f, -1.9f}).tells(
            "Corn, beans and squash reached Long Island less than a thousand years ago, perhaps along trade networks from the "
                + "Midwest. In spring women planted them together in mounds, in small gardens near the bays where families "
                + "gathered; in fall the corn was harvested, dried and stored for winter, like the braids hanging here. Long "
                + "Island's Algonquian peoples tell that corn came from a crow, who dropped the seeds over the village, and Samson "
                + "Occom recorded a Montaukett tradition of Cauwonnuntoh, the god of the west, who brought corn, beans and squash. "
                + "Lois Marie Hunter described nausaump, a corn food made for winter keeping.",
            "Jefferson wrote sowhámmen for Indian corn at Poospatuck in 1791. The modern Unkechaug word for corn is wiwáhcum.",
            CITE_JEFFERSON + "; On This Site, \"Food\", \"Spring\", \"Fall / Autumn\", \"Ecology and Flexible Sedentism\" and "
                + "\"Crow (concónchus)\"; " + CITE_HUNTER + "; " + CITE_STRONG + "pp. 94-96; " + CITE_DICTIONARY + "198"),
        new Label("mush", "corn mush", "suppán", Record.HARRINGTON, new float[] {FIRE[0], 0.98f, FIRE[2]}).tells(
            "Corn mush, or samp, was everyday food; here it simmers in a kettle over the fire. Shinnecock Elders remembered "
                + "blueberries added to samp with corn, and berries dried to keep. Lois Marie Hunter described nausaump, a corn "
                + "food prepared for winter keeping. When Shinnecock's Nunnowa, or Indian Thanksgiving, dinners were revived in "
                + "the 1970s, succotash or samp was still served.",
            "Harrington wrote suppán for corn mush in 1903. Jefferson wrote samp under \"hominy\" at Poospatuck in 1791, and the "
                + "modern Unkechaug spelling is sôp, cornmeal mush or corn soup.",
            CITE_HARRINGTON + "; On This Site, \"Food\", \"Highbush and lowbush blueberries\" and \"Nunnowa\"; " + CITE_ELDERS
                + "pp. 19-20; " + CITE_HUNTER + "; Beverly Jensen, Shinnecock Indian Nation (2015), p. 8; " + CITE_DICTIONARY + "174"),
        new Label("deer", "deer", "Autuk", Record.ELDERS, new float[] {-1.2f, 0.92f, -1.88f}).tells(
            "Deer gave meat, and much more. Shinnecock Elders described hides for clothing, blankets, door coverings and "
                + "moccasins; sinew for sewing; bone and antler for tools and jewelry; and antler for calls, games and carving. "
                + "Fall and winter were important hunting seasons. The Long Island Museum documents regalia made around 1995 for "
                + "Setalcott Chief Blue Medicine, Theodore \"Ted\" Green (1927-2007), of deer hide, glass beads, shell, sinew and "
                + "thread.",
            "The Shinnecock Elders' 2014 catalogue records Autuk for deer. At Poospatuck in 1791 Jefferson wrote hatk, which the "
                + "modern Unkechaug dictionary spells ayôp, a buck.",
            CITE_ELDERS + "pp. 9-10; On This Site, \"Deer (autuk)\" and \"Fall / Autumn\"; Long Island Museum, collection caption "
                + "for Chief Blue Medicine's regalia; " + CITE_DICTIONARY + "77"),
        new Label("hickory", "hickory", "wusquíat", Record.JEFFERSON, new float[] {STUMP[0], 0.78f, STUMP[2]}).tells(
            "Fall was the season of harvest and storage: corn, beans, squash, nuts and other foods were gathered and put by for "
                + "the colder months, dried, smoked or stored in pits. Here a hickory stump is the seat by the fire.",
            "Jefferson wrote wusquíat for hickory at Poospatuck in 1791. His list names other trees too: húchemus (oak or acorn), "
                + "cw (pine) and péewye (tree).",
            CITE_JEFFERSON + "; On This Site, \"Native Plants\" and \"Fall / Autumn\""),
        new Label("squash", "squash", "áscoot", Record.JEFFERSON, new float[] {1.32f, 0.5f, -2.25f}).tells(
            "Squash was planted with corn and beans in mounds, then harvested and stored in the fall. Montaukett spiritual leader "
                + "Winnona Redbird Jackson named turkey, corn and acorn squash as foods of Nanawau, a fall harvest festival that "
                + "came before European arrival.",
            "Jefferson wrote áscoot for squash at Poospatuck in 1791; the modern Unkechaug spelling is áskot.",
            CITE_JEFFERSON + "; On This Site, \"Spring\", \"Fall / Autumn\" and \"Turkey\"; Stuart Vincent, \"Turkey but No "
                + "Pilgrims,\" Newsday (1994); " + CITE_DICTIONARY + "81"),
        new Label("beans", "beans", "mais-cusseet", Record.JEFFERSON, new float[] {BEANS[0] - 0.05f, 0.52f, BEANS[2]}).tells(
            "Beans were planted with corn and squash in mounds. Lois Marie Hunter described succotash made with green corn and "
                + "shell beans. A Narragansett told Roger Williams that the crow brought corn and beans from the garden of "
                + "Cautantouwit, far to the southwest; crows were driven from the cornfields but not harmed.",
            "Jefferson wrote mais-cusseet for beans at Poospatuck in 1791; the modern Unkechaug spelling is masqusit, bean.",
            CITE_JEFFERSON + "; On This Site, \"Spring\", \"Food\" and \"Crow (concónchus)\"; " + CITE_HUNTER + "; " + CITE_STRONG
                + "pp. 94-96; " + CITE_DICTIONARY + "104"),
        new Label("gourd", "gourd", "whorámmok", Record.JEFFERSON, new float[] {GOURD[0], 1.5f, RACK_FRONT + 0.08f}).tells(
            "Gourds were grown long before corn: in the Woodland Period people in the Northeast cultivated gourd (Cucurbita pepo), "
                + "sunflower and other seed plants long before corn, beans and squash arrived. Women also tended plants such as "
                + "groundnuts, called sagaponack locally.",
            "Jefferson wrote whorámmok for gourd at Poospatuck in 1791. His word for watermelon, waapti-whorámmok, contains it.",
            CITE_JEFFERSON + "; On This Site, \"Native Plants\", \"Woodland Period (c. 1000 BCE-1640 CE)\" and \"Food\"; Gaynell "
                + "Stone, Transcript of Lecture on The Material History of the Montaukett (1998); John Strong, Transcript of "
                + "Indians of Eastern Long Island Lecture (2002)"),
        new Label("shellfish", "shellfish", "sétcawa", Record.HARRINGTON, new float[] {BOWL[0], 0.42f, BOWL[2]}).tells(
            "Shellfish have fed Long Island families since the Archaic period, thousands of years ago. Shinnecock Elders described "
                + "hard clams eaten raw or steamed open, the main shellfish of a clambake, the big ones made into chowder; oysters, "
                + "whose crushed shells went into the fields; and steamers gathered with clam rakes. Shell middens, layers of "
                + "shell, bone and charcoal, keep the record of those meals: they are cultural places, not for digging or "
                + "collecting.",
            "Harrington wrote sétcawa, shellfish, in his 1903 list. Single shellfish have their own words: the Elders' Chunckoo "
                + "for oyster, and Jefferson's poquahoc for the quahog, poqáh in modern Unkechaug.",
            CITE_HARRINGTON + "; On This Site, \"Quahog (poquahoc)\", \"Oyster (chunkoo)\", \"Food\" and \"Shell Midden\"; "
                + CITE_ELDERS + "pp. 4, 6-7"),
        new Label("wampum", "wampum", "wôpum", Record.UNKECHAUG, new float[] {WORK[0], 0.64f, -1.25f}).tells(
            "Wampum beads are cut, drilled, polished and strung from shell: purple from the quahog's inner edge, white from whelk. "
                + "Here a bracelet is half woven, with loose beads, deer sinew and a quahog shell beside it. Long before Europeans "
                + "came, wampum carried spiritual power, status and ceremony; it paid tribute, and belts and strings held memory in "
                + "diplomatic meetings. In the 1620s it also became a currency of the fur trade, and in 1633 Massachusetts governor "
                + "John Winthrop called Long Island the best place to get it. Unkechaug artists still make wampum at Poospatuck. "
                + "In 2005 Lydia Wallace-Chavez (Unkechaug/Kainai Blackfoot) made a belt of quahog and whelk, now in the National "
                + "Museum of the American Indian, based on the Warrior's belt the Unkechaug presented to Governor Edmund Andros on "
                + "April 17, 1676.",
            "Wôpum is the modern Unkechaug spelling: pieces of quahog shell turned into beads. Thomas Jefferson wrote whámpump at "
                + "Poospatuck in 1791. Shinnecock language contributor Tina Tarrant translates the name of Ayeuonganit Wampum "
                + "Ayimoo-up, at Parrish Pond, as \"in this place wampum was made.\"",
            "On This Site, \"Wampum\", \"Quahog (poquahoc)\" and \"Ayeuonganit Wampum Ayimoo-up\"; " + CITE_DICTIONARY + "201; "
                + "Mark Meuwese, The Dutch Connection, p. 298; Faren R. Siminoff, Crossing the Sound (2004), p. 4; David Bunn "
                + "Martine, Long Island History Timeline, p. 1; Lynn Ceci, Economic Development and Cultural Change 28, no. 4 "
                + "(1980), pp. 839-847; " + CITE_ELDERS + "pp. 6-7; National Museum of the American Indian, wampum belt by Lydia "
                + "Wallace-Chavez, 2005, 27/398"),
        new Label("quahog", "quahog", "poqáh", Record.UNKECHAUG, new float[] {SHELL[0], 0.58f, SHELL[2]}).tells(
            "The quahog, or hard clam, lives in the sand and mud of Long Island's bays. Shinnecock Elders say their people have "
                + "harvested it since time immemorial: eaten raw or steamed open, the main shellfish of a clambake, the big ones "
                + "made into chowder, and the shells used in farming. Turn a shell over and find the purple band along its inside "
                + "edge: that is the color wampum makers look for. John A. Strong photographed Mataukus Tarrant polishing wampum "
                + "beads in the Unkechaug wampum workshop at Poospatuck.",
            "Poqáh, round clam, is the modern Unkechaug spelling of the word Thomas Jefferson wrote as poquahoc at Poospatuck in "
                + "1791. The English word quahog comes from the related Narragansett poquaûhock.",
            "On This Site, \"Quahog (poquahoc)\" and \"Wampum\"; " + CITE_DICTIONARY + "149; " + CITE_ELDERS + "pp. 6-7; "
                + "Thomas Jefferson, Unquachog vocabulary, Poospatuck, June 1791, in John A. Strong, The Unkechaug Indians of "
                + "Eastern Long Island (2011), pp. 282-283; John A. Strong, The Unkechaug Indians of Eastern Long Island (2011), "
                + "pp. 34-35; Merriam-Webster, \"quahog\""),
    };

    /**
     * The card a word's label opens, like the other floating words': how the thing was used,
     * the word's recorded forms, where it is from, and Long Island's languages.
     */
    static ArScene.Item item(String key) {
        for (Label label : LABELS) {
            if (!label.key.equals(key)) continue;
            ArScene.Item item = new ArScene.Item();
            item.id = "wigwam-" + label.key;
            item.kind = ArScene.KIND_PHRASE;
            item.layer = ArScene.LAYER_LANGUAGE;
            item.title = label.english.substring(0, 1).toUpperCase(java.util.Locale.US) + label.english.substring(1);
            item.brief = label.word;
            item.word = label.word + " (" + label.record.language + ")";
            item.more = "How it was used\n" + label.use + "\n\nThe word\n" + label.forms + "\n\n" + label.record.about
                + "\n\n" + ArObjects.LANGUAGE_NOTES;
            item.credit = label.sources + "; " + ArObjects.LANGUAGE_SOURCES;
            return item;
        }
        return null;
    }

    /** Draw ids of the words' labels start with this, then the label's key. */
    static final String LABEL_ID = "wiglabel:";

    // ---- What is drawn each frame besides the meshes ----

    /** A flat picture to draw this frame: the fire, its glow and ash, smoke, or a word. */
    static final class Quad {
        final float[] model;
        final float[] point;
        final String texture;
        final float alpha;
        final float additive;
        // A word's label can be tapped (LABEL_ID and its key); the rest can't (null).
        String id;
        // Drawn over the wigwam without testing depth (the door's glow: the hide flaps sway in and
        // out through it, and would cut dark shapes in it).
        boolean over;
        // Shown only in the camera's sky (the archer's ships' streaks and flashes, the clouds).
        boolean skyOnly;
        // Its picture's colour multiplied by this (null: as drawn), so one white puff or spark serves every colour.
        float[] tint;
        // How a wigwam's pictures are hidden by the real world (ArGl.drawQuad's occlude): never (0),
        // or with this much slack, more for one lying on the floor. The plume above the roof is
        // out in the room's own air, so a real ceiling or wall hides it; the rest are in the house.
        float occlude;
        boolean inHouse;

        /** In the house, with this much slack. */
        Quad housed(float slack) {
            occlude = slack;
            inHouse = true;
            return this;
        }

        Quad(float[] model, float[] point, String texture, float alpha, float additive) {
            this.model = model;
            this.point = point;
            this.texture = texture;
            this.alpha = alpha;
            this.additive = additive;
        }
    }

    /**
     * The dark line round the wigwam's foot where it meets the ground, the
     * fire's flames (upright, turned to the camera), the embers' glow and the
     * ash round the hearth, smoke rising from the fire and a plume out of the
     * smoke hole, and (when labels shows) the words. base is the wigwam's
     * anchor, eye the camera, right and up its axes (world); indoors: under a
     * real ceiling. bare: no fire burns in it, and the doorway glows purple (ArRewardWigwam).
     */
    static void addQuads(float[] base, float scale, float time, float[] eye, float[] right, float[] up, boolean labels,
                         boolean bare, boolean indoors, ArModels.Ready ready, List<Quad> quads) {
        float[] model = model(base, scale);
        // Inside, the smoke is faint (it is above you, going out of the hole); outside the plume
        // rising from the hole shows, and the doorway glows with the firelight, inviting you in.
        boolean in = inside(base, scale, eye, 0f);
        // Indoors, the smoke hole looks out on a sky instead of the room's ceiling and lamps (Jeremy,
        // 2026-12-16: "you shouldnt see the outside objects in the wigwam"); outdoors it is the real one.
        if (in && indoors && ready.has("wig:sky")) {
            float[] sky = model.clone();
            Matrix.translateM(sky, 0, 0f, SKY_HEIGHT, -RZ);
            Matrix.rotateM(sky, 0, 90f, 1f, 0f, 0f);
            Matrix.scaleM(sky, 0, SKY_ACROSS, SKY_ACROSS, 1f);
            quads.add(new Quad(sky, local(model, 0f, 3f * SKY_HEIGHT, -RZ), "wig:sky", 1f, 0f));
        }
        // Where the walls meet the ground: dark close in, fading out.
        float[] foot = model.clone();
        Matrix.translateM(foot, 0, 0f, 0.009f, -RZ);
        Matrix.rotateM(foot, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(foot, 0, 2f * (RX + CONTACT_REACH), 2f * (RZ + CONTACT_REACH), 1f);
        quads.add(new Quad(foot, local(model, 0f, 0f, -RZ), "wig:contact", 0.85f, 0f).housed(ArGl.STICKER_SLACK));
        if (bare) {
            if (!in) doorLight(model, 0.92f + 0.08f * (float) Math.sin(time * 1.9f), eye, true, quads);
            return;
        }
        // Ash and the embers' glow, lying on the floor.
        quads.add(flat(model, FIRE[0], 0.009f, FIRE[2], 0.66f, "wig:ash", 0.85f, 0f).housed(ArGl.STICKER_SLACK));
        float pulse = 0.82f + 0.12f * (float) Math.sin(time * 2.3f) + 0.06f * (float) Math.sin(time * 5.7f + 1f);
        quads.add(flat(model, FIRE[0], 0.04f, FIRE[2], 0.27f, "wig:ember", pulse, 1f).housed(ArGl.STICKER_SLACK));
        // Flames: three tongues, each changing shape a dozen times a second.
        float[][] tongues = {{0f, 0f, 0.38f}, {0.07f, 0.05f, 0.28f}, {-0.06f, -0.04f, 0.26f}};
        for (int i = 0; i < tongues.length; i++) {
            int frame = (int) Math.floor(time * 11f + i * 1.7f) % 4;
            float flicker = 0.86f + 0.14f * (float) Math.sin(time * 9f + i * 2.1f) + 0.06f * (float) Math.sin(time * 23f + i);
            float wide = tongues[i][2] * scale;
            float high = wide * 1.75f * flicker;
            float[] base0 = local(model, FIRE[0] + tongues[i][0] + 0.015f * (float) Math.sin(time * 3f + i), 0.03f, FIRE[2] + tongues[i][1]);
            float[] middle = {base0[0], base0[1] + high / 2f, base0[2]};
            quads.add(new Quad(upright(middle, eye, wide, high), middle, "wig:flame" + ((frame + 4) % 4), 1f, 0.9f).housed(1f));
        }
        // Smoke inside: rising from the fire to the hole.
        for (int i = 0; i < 7; i++) {
            float age = ((time / 7f) + i / 7f) % 1f;
            float[] point = local(model, FIRE[0] + 0.06f * (float) Math.sin(time * 0.8f + i * 1.6f) * age,
                CRANE_Y + 0.05f + age * (HEIGHT - CRANE_Y - 0.2f), FIRE[2] + 0.04f * (float) Math.cos(time * 0.6f + i));
            float size = (0.3f + 0.6f * age) * scale;
            quads.add(new Quad(facing(point, right, up, size, size, i * 1.3f + time * 0.1f), point, "wig:smoke",
                (in ? 0.07f : 0.11f) * (float) Math.sin(Math.PI * age), 0f).housed(1f));
        }
        stew(model, time, right, up, scale, quads);
        // The plume: out of the hole, bending downwind and spreading as it rises,
        // thinning as it goes; seen from far off.
        int puffs = in ? 20 : 34;
        float period = 16f;
        for (int i = 0; i < puffs; i++) {
            float age = ((time / period) + i / (float) puffs) % 1f;
            float sway = 0.3f * age * (float) Math.sin(time * 0.45f + i * 1.3f);
            float x = FIRE[0] + 2.6f * age * age + sway;
            float y = HEIGHT - 0.05f + age * 6f;
            float z = FIRE[2] + 0.8f * age * age + sway * 0.5f;
            float size = (0.7f + 3.4f * age) * scale;
            float alpha = (in ? 0.1f : 0.55f) * Math.min(1f, age / 0.05f) * (float) Math.pow(1f - age, 1.3f);
            float[] point = local(model, x, y, z);
            Quad puff = new Quad(facing(point, right, up, size, size, i * 0.9f + (i % 2 == 0 ? 1f : -1f) * time * 0.12f),
                point, "wig:smoke", alpha, 0f);
            puff.occlude = ArGl.STICKER_SLACK;
            quads.add(puff);
        }
        if (!in) doorLight(model, 0.8f + 0.2f * pulse + 0.05f * (float) Math.sin(time * 7.7f), eye, false, quads);
        if (!labels) return;
        for (Label label : LABELS) {
            String key = "wig:label:" + label.key;
            if (!ready.has(key)) continue;
            float[] point = local(model, label.at[0], label.at[1], label.at[2]);
            float wide = label.width * scale;
            Quad quad = new Quad(upright(point, eye, wide, wide * LABEL_ASPECT), point, key, 0.97f, 0f).housed(1f);
            quad.id = LABEL_ID + label.key;
            quads.add(quad);
        }
    }

    /**
     * The firelight coming out of the doorway, seen from outside: a warm glow over the door
     * (strongest low down, where the fire is seen), and light spilling out over the ground in
     * front, widening and fading over two metres. Both flicker with the fire, a little more
     * than real firelight would, to invite the visitor in. bare: the light of the found wigwam's
     * purple orb instead, wider, and strong enough to be seen on a pale floor or in the sun, which
     * light added to them would not be (Jeremy, 2026-12-24: "they can see a purple glow coming out
     * from the entryway of the wigwam").
     */
    private static void doorLight(float[] model, float flicker, float[] eye, boolean bare, List<Quad> quads) {
        String over = bare ? ArRewardWigwam.DOOR_GLOW : "wig:doorglow";
        String ground = bare ? ArRewardWigwam.DOOR_SPILL : "wig:doorspill";
        float adds = bare ? 0.4f : 1f;
        float plane = doorPlane();
        // Seen from in front only: it fades as the visitor goes round to the side, and is gone
        // behind (it is drawn over the wigwam, so it must not show through its walls).
        float[] centre = local(model, 0f, DOOR_TOP * 0.5f, plane);
        float[] facingOut = normalize(model[8], model[9], model[10]);
        float[] toEye = normalize(eye[0] - centre[0], eye[1] - centre[1], eye[2] - centre[2]);
        float front = facingOut[0] * toEye[0] + facingOut[1] * toEye[1] + facingOut[2] * toEye[2];
        float seen = Math.max(0f, Math.min(1f, (front - 0.05f) / 0.4f));
        if (seen > 0f) {
            float[] glow = model.clone();
            Matrix.translateM(glow, 0, 0f, DOOR_TOP * 0.5f, plane + 0.05f);
            Matrix.scaleM(glow, 0, DOOR_HALF * (bare ? 4.6f : 3.6f), DOOR_TOP * (bare ? 1.6f : 1.3f), 1f);
            Quad light = new Quad(glow, local(model, 0f, DOOR_TOP * 0.5f, plane + 0.05f), over, (bare ? 0.95f : 0.85f) * flicker * seen, adds).housed(1f);
            light.over = true;
            quads.add(light);
        }
        float[] spill = model.clone();
        Matrix.translateM(spill, 0, 0f, SINK + 0.012f, plane + 1.0f);
        Matrix.rotateM(spill, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(spill, 0, 1.8f, 2.0f, 1f);
        quads.add(new Quad(spill, local(model, 0f, SINK, plane + 1.0f), ground, 0.8f * flicker, adds).housed(ArGl.STICKER_SLACK));
    }

    /**
     * The mush in the kettle bubbling: bubbles swell on its surface and pop, each in a new
     * place every time, and steam curls up off it and thins away.
     */
    private static void stew(float[] model, float time, float[] right, float[] up, float scale, List<Quad> quads) {
        for (int i = 0; i < 9; i++) {
            float period = 1.1f + 0.6f * hash(i, 0);
            float clock = time / period + hash(i, 1);
            int round = (int) Math.floor(clock);
            float age = clock - round;
            float angle = 6.2832f * hash(i, round + 7);
            float reach = (KETTLE_RADIUS - 0.04f) * (float) Math.sqrt(hash(i, round + 13));
            float size = 0.008f + 0.012f * hash(i, round + 21);
            // Swelling, then a quick pop: the ring widens as it goes.
            float radius = age < 0.82f ? size * (0.25f + 0.75f * age / 0.82f) : size * (1f + 2f * (age - 0.82f));
            float alpha = age < 0.82f ? 0.9f : 0.9f * (1f - (age - 0.82f) / 0.18f);
            quads.add(flat(model, FIRE[0] + reach * (float) Math.cos(angle), STEW + 0.004f + radius * 0.2f,
                FIRE[2] + reach * (float) Math.sin(angle), radius, "wig:bubble", alpha, 0f).housed(1f));
        }
        for (int i = 0; i < 6; i++) {
            float age = ((time / 3.4f) + i / 6f) % 1f;
            float sway = 0.3f + age;
            float[] point = local(model, FIRE[0] + 0.05f * (float) Math.sin(time * 0.9f + i * 2.3f) * sway,
                STEW + 0.04f + age * 0.42f, FIRE[2] + 0.05f * (float) Math.cos(time * 0.7f + i * 1.7f) * sway);
            float size = (0.07f + 0.2f * age) * scale;
            quads.add(new Quad(facing(point, right, up, size, size, i * 1.7f + time * 0.15f), point, "wig:smoke",
                0.2f * (float) Math.sin(Math.PI * age), 0f).housed(1f));
        }
    }

    /** A steady number from 0 up to 1 for a and b. */
    private static float hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xffffff) / (float) 0x1000000;
    }

    // How far past the walls their dark foot reaches (metres).
    private static final float CONTACT_REACH = 0.5f;

    /** Whether a point (world) is inside the wigwam at base, or within pad metres of it, for keeping other things out. */
    static boolean inside(float[] base, float scale, float[] point, float pad) {
        float[] local = toLocal(base, scale, point);
        if (local == null) return false;
        float dx = local[0] / (RX + pad);
        float dz = (local[2] + RZ) / (RZ + pad);
        return dx * dx + dz * dz < 1f && local[1] < HEIGHT + pad;
    }

    /** The fire's position (world) for a wigwam at base, a little above the hearth, for its light. */
    static float[] firelight(float[] base, float scale) {
        return local(model(base, scale), FIRE[0], 0.3f, FIRE[2]);
    }

    static float[] local(float[] model, float x, float y, float z) {
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, model, 0, new float[] {x, y, z, 1f}, 0);
        return new float[] {out[0], out[1], out[2]};
    }

    /** A picture lying flat on the floor (the wigwam's frame), radius metres from its middle. */
    static Quad flat(float[] model, float x, float y, float z, float radius, String texture, float alpha, float additive) {
        float[] m = model.clone();
        Matrix.translateM(m, 0, x, y, z);
        Matrix.rotateM(m, 0, -90f, 1f, 0f, 0f);
        Matrix.scaleM(m, 0, radius * 2f, radius * 2f, 1f);
        return new Quad(m, local(model, x, y, z), texture, alpha, additive);
    }

    /** An upright picture at middle turned round to face the eye. */
    static float[] upright(float[] middle, float[] eye, float wide, float high) {
        float yaw = ArPlacement.yawTowards(middle[0], middle[2], eye[0], eye[2]);
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, middle[0], middle[1], middle[2]);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(yaw), 0f, 1f, 0f);
        Matrix.scaleM(m, 0, wide, high, 1f);
        return m;
    }

    /** A picture at point facing the camera squarely (right and up are its axes), turned spin radians in its plane. */
    static float[] facing(float[] point, float[] right, float[] up, float wide, float high, float spin) {
        float c = (float) Math.cos(spin);
        float s = (float) Math.sin(spin);
        float[] across = {right[0] * c + up[0] * s, right[1] * c + up[1] * s, right[2] * c + up[2] * s};
        float[] upward = {up[0] * c - right[0] * s, up[1] * c - right[1] * s, up[2] * c - right[2] * s};
        float[] normal = {right[1] * up[2] - right[2] * up[1], right[2] * up[0] - right[0] * up[2], right[0] * up[1] - right[1] * up[0]};
        return new float[] {
            across[0] * wide, across[1] * wide, across[2] * wide, 0f,
            upward[0] * high, upward[1] * high, upward[2] * high, 0f,
            normal[0], normal[1], normal[2], 0f,
            point[0], point[1], point[2], 1f};
    }

    // ---- The dome ----

    /**
     * A point on the dome at angle theta round from the door and phi up from the
     * ground, moved in by inset (out if negative). Bent poles never make a true
     * curve: the dome is gently lumpy, the same for the grass, the lining and the poles.
     */
    static float[] dome(float theta, float phi, float inset) {
        return dome(theta, phi, inset, 1f);
    }

    /** lumpy: how much of the frame's lumps it has (1 all of them; the thatch evens them out near the top). */
    static float[] dome(float theta, float phi, float inset, float lumpy) {
        float across = (float) Math.pow(Math.max(0.0, Math.cos(phi)), SHAPE);
        float rise = (float) Math.pow(Math.max(0.0, Math.sin(phi)), SHAPE);
        float lump = (float) (0.035 * Math.sin(3 * theta + 0.7) * Math.sin(2 * phi + 0.4)
            + 0.022 * Math.sin(7 * theta + 2.1 + 3 * phi) * Math.sin(phi * 1.5)
            + 0.012 * Math.sin(13 * theta + 5 * phi));
        inset -= lumpy * lump * (float) Math.sin(Math.min(phi * 2, Math.PI / 2));
        return new float[] {
            (RX - inset) * across * (float) Math.sin(theta),
            (HEIGHT - inset) * rise,
            -RZ + (RZ - inset) * across * (float) Math.cos(theta)};
    }

    static float[] domeNormal(float[] p) {
        return normalize(p[0] / (RX * RX), p[1] / (HEIGHT * HEIGHT) * 1.3f, (p[2] + RZ) / (RZ * RZ));
    }

    static float phiAt(float y) {
        return (float) Math.asin(Math.pow(Math.min(1f, y / HEIGHT), 1f / SHAPE));
    }

    static float phiRim() {
        return (float) Math.acos(Math.pow(HOLE / RX, 1f / SHAPE));
    }

    static float doorAngle() {
        return (float) Math.asin(DOOR_HALF / RX);
    }

    /** The rings of the dome, from the ground to the smoke hole, with one at the top of the door. */
    private static float[] rows() {
        float door = phiAt(DOOR_TOP);
        float rim = phiRim();
        float[] rows = new float[10];
        for (int i = 0; i <= 4; i++) rows[i] = door * i / 4f;
        for (int i = 1; i <= 5; i++) rows[4 + i] = door + (rim - door) * i / 5f;
        return rows;
    }

    /** Angles round the dome: four across the door, then sixty round the rest. */
    private static float[] columns() {
        float door = doorAngle();
        float[] columns = new float[65];
        for (int i = 0; i <= 4; i++) columns[i] = -door + 2f * door * i / 4f;
        for (int i = 1; i <= 60; i++) columns[4 + i] = door + (float) (2 * Math.PI - 2 * door) * i / 60f;
        return columns;
    }

    /**
     * The lining inside: mats hung in strips of uneven width from the floor to the
     * smoke-darkened top, each strip one of four kinds of mat, hanging at its own
     * depth (so the strips overlap at their edges) and bellying in a little.
     */
    private static void innerLining(Builder b) {
        float[] rows = rows();
        float[] columns = columns();
        Random random = new Random(17);
        int c = 0;
        while (c < columns.length - 1) {
            int end = Math.min(columns.length - 1, c + 3 + random.nextInt(3));
            if (c < 4 && end > 4) end = 4;
            int variant = random.nextInt(4);
            float inset = 0.06f + 0.025f * random.nextFloat();
            float from = columns[c] - (c == 0 || c == 4 ? 0f : 0.012f);
            float to = columns[end] + (end == 4 ? 0f : 0.012f);
            // A strip about a metre across uses most of its kind of mat.
            float spanU = Math.min(0.95f, (float) ((to - from) * RX / 1.0));
            float u0 = random.nextFloat() * (1f - spanU);
            int steps = end - c;
            for (int r = 0; r < rows.length - 1; r++) {
                // Over the door only the rows above it.
                if (r < 4 && c < 4) continue;
                // Beside the door a strip ends at its post; above it, the strips there overlap too.
                float left = from - (r >= 4 && (c == 0 || c == 4) ? 0.012f : 0f);
                float right = to + (r >= 4 && end == 4 ? 0.012f : 0f);
                for (int k = 0; k < steps; k++) {
                    float t0 = k / (float) steps;
                    float t1 = (k + 1) / (float) steps;
                    float a0 = left + (right - left) * t0;
                    float a1 = left + (right - left) * t1;
                    float[] q0 = bellied(a0, rows[r], inset, t0, r == 0);
                    float[] q1 = bellied(a1, rows[r], inset, t1, r == 0);
                    float[] q2 = bellied(a1, rows[r + 1], inset, t1, false);
                    float[] q3 = bellied(a0, rows[r + 1], inset, t0, false);
                    float ua = (variant + u0 + spanU * t0) / 4f;
                    float ub = (variant + u0 + spanU * t1) / 4f;
                    quad(b, q0, q1, q2, q3, ua, 1f - q0[1] / HEIGHT, ub, 1f - q1[1] / HEIGHT, ub, 1f - q2[1] / HEIGHT, ua, 1f - q3[1] / HEIGHT);
                }
            }
            c = end;
        }
    }

    /** A point on a hung mat strip: in from the dome by inset, bellying in towards the strip's middle. */
    private static float[] bellied(float theta, float phi, float inset, float across, boolean floor) {
        float belly = floor ? 0f : 0.018f * (float) Math.sin(Math.PI * across) * (float) Math.sin(Math.min(Math.PI, phi * 3));
        return dome(theta, phi, inset + belly);
    }

    /** The door's posts and lintel, between the grass and the lining. */
    private static void doorFrame(Builder b) {
        float door = doorAngle();
        for (int side = -1; side <= 1; side += 2) {
            List<float[]> post = new ArrayList<>();
            float phiTop = phiAt(DOOR_TOP);
            for (int i = 0; i <= 12; i++) post.add(dome(side * door, phiTop * i / 12f, 0.035f));
            post.add(dome(side * door, phiTop + 0.03f, 0.035f));
            tube(b, post, 0.05f, 7, 1f);
        }
        List<float[]> lintel = new ArrayList<>();
        for (int i = 0; i <= 8; i++) lintel.add(dome(-door - 0.03f + (2 * door + 0.06f) * i / 8f, phiAt(DOOR_TOP), 0.035f));
        tube(b, lintel, 0.045f, 7, 1f);
    }

    /** The bent poles inside, over the lining: arches over the top and rings round, a lattice tied where they cross. */
    private static void innerFrame(Builder b) {
        float door = doorAngle();
        float rim = phiRim();
        for (float degrees : new float[] {30f, 60f, 90f, 120f, 150f}) {
            arch(b, (float) Math.toRadians(degrees), rim, 0.1f, 0.028f);
        }
        for (float y : new float[] {0.6f, 1.05f, 1.55f, 2.02f, 2.3f}) {
            float phi = phiAt(y);
            boolean open = y < DOOR_TOP;
            float from = open ? door + 0.08f : 0f;
            float to = open ? (float) (2 * Math.PI) - door - 0.08f : (float) (2 * Math.PI);
            List<float[]> path = new ArrayList<>();
            for (int i = 0; i <= 60; i++) path.add(dome(from + (to - from) * i / 60f, phi, 0.1f));
            tube(b, path, 0.026f, 6, 1f);
        }
    }

    /**
     * A pair of bent poles on opposite sides (at angle and opposite it), each from the ground
     * up the dome to the smoke hole's rim, where they are tied: the hole stays open.
     */
    private static void arch(Builder b, float angle, float rim, float inset, float radius) {
        for (int side = 0; side < 2; side++) {
            float a = angle + side * (float) Math.PI;
            List<float[]> path = new ArrayList<>();
            for (int i = 0; i <= 16; i++) path.add(dome(a, rim * i / 16f, inset));
            tube(b, path, radius, 6, 1f);
        }
    }

    // ---- The hearth ----

    /**
     * Fieldstones round the fire, as Long Island's glacial cobbles are: rounded, blocky, of
     * several stones (grey and pink granite, dark gneiss, buff sandstone), set into the floor,
     * each blackened on the side toward the fire (the texture's column edges: its seam faces it).
     */
    private static void hearthStones(Builder b) {
        Random random = new Random(7);
        int count = 15;
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * (i + 0.35f * (random.nextFloat() - 0.5f)) / count;
            float ring = 0.47f + 0.06f * random.nextFloat();
            float x = FIRE[0] + ring * (float) Math.cos(angle);
            float z = FIRE[2] + ring * (float) Math.sin(angle);
            float size = 0.75f + 0.5f * random.nextFloat();
            float sx = (0.085f + 0.035f * random.nextFloat()) * size;
            float sy = (0.05f + 0.03f * random.nextFloat()) * size;
            float sz = (0.065f + 0.03f * random.nextFloat()) * size;
            // Its +x (the seam) toward the fire, turned a little.
            float[] m = translate(x, sy * 0.45f, z);
            Matrix.rotateM(m, 0, (float) Math.toDegrees(Math.PI - angle) + (random.nextFloat() - 0.5f) * 30f, 0f, 1f, 0f);
            Matrix.rotateM(m, 0, (random.nextFloat() - 0.5f) * 16f, 0f, 0f, 1f);
            int kind = random.nextInt(4);
            grid(b, m, cobble(sx, sy, sz, 2.1f + 0.6f * random.nextFloat(), random.nextInt(1000)), 7, 10, true,
                (kind + 0.03f) / 4f, (kind + 0.97f) / 4f, 0.02f, 0.98f);
        }
    }

    /**
     * A rounded, blocky lump: half-sizes sx, sy, sz, squarer as blocky grows past 2 (a ball), its
     * underside flatter, its lumps by seed. t runs from its top to its bottom, s round it from +x.
     */
    private static Surface cobble(float sx, float sy, float sz, float blocky, int seed) {
        return (t, s) -> {
            double polar = Math.PI * t;
            double around = 2 * Math.PI * s;
            float nx = (float) (Math.sin(polar) * Math.cos(around));
            float ny = (float) Math.cos(polar);
            float nz = (float) (Math.sin(polar) * Math.sin(around));
            float k = (float) Math.pow(Math.pow(Math.abs(nx), blocky) + Math.pow(Math.abs(ny), blocky) + Math.pow(Math.abs(nz), blocky), -1.0 / blocky);
            float lump = 1f + (float) Math.sin(polar) * (0.07f * (float) (Math.sin(2 * around + seed) * Math.sin(2 * polar + seed * 0.3))
                + 0.04f * (float) Math.cos(3 * around + seed * 1.7 + polar * 2) + 0.025f * (float) Math.sin(5 * around + seed * 0.9 + polar * 3));
            float y = ny < 0 ? ny * 0.6f : ny;
            return new float[] {sx * nx * k * lump, sy * y * k * lump, sz * nz * k * lump};
        };
    }

    /**
     * The fire: sticks laid in a star, as a cooking fire is kept, each pushed in as its end burns
     * away; crooked and of different sizes, still barked at their outer ends, charred and cracked
     * toward the middle and glowing at their tips (the texture runs from bark at v 0 to embers at
     * 1), with coals and burnt ends among them.
     */
    private static void fireLogs(Builder b) {
        Random random = new Random(3);
        float[] turns = {0.3f, 1.25f, 2.05f, 2.95f, 3.9f, 4.7f, 5.6f};
        for (int i = 0; i < turns.length; i++) {
            float angle = turns[i] + (random.nextFloat() - 0.5f) * 0.2f;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float outer = 0.36f + 0.2f * random.nextFloat();
            float inner = 0.03f + 0.04f * random.nextFloat();
            float radius = 0.022f + 0.022f * random.nextFloat();
            // The outer end lies on the floor, or on a stone when it reaches the ring; the tips are raised where they cross.
            float outerY = outer > 0.47f ? 0.085f : radius;
            float innerY = 0.05f + 0.06f * random.nextFloat();
            List<float[]> path = new ArrayList<>();
            int points = 6;
            float[] radii = new float[points];
            float bend = (random.nextFloat() - 0.5f) * 0.05f;
            for (int k = 0; k < points; k++) {
                float t = k / (points - 1f);
                float out = outer + (inner - outer) * t;
                float side = bend * (float) Math.sin(Math.PI * t) + (random.nextFloat() - 0.5f) * 0.008f;
                float y = outerY + (innerY - outerY) * t + 0.01f * (float) Math.sin(Math.PI * t);
                path.add(new float[] {FIRE[0] + out * cos - side * sin, y, FIRE[2] + out * sin + side * cos});
                // Burnt toward the tip: thinner, and uneven where it is eaten away.
                float burnt = Math.max(0f, (t - 0.45f) / 0.55f);
                radii[k] = radius * (1f - 0.55f * burnt * burnt) * (1f + 0.08f * (random.nextFloat() - 0.5f));
            }
            limb(b, path, radii, 7, 0.03f, 0.97f, 0.35f, 0.15f);
        }
        // Coals and burnt pieces in the middle, black and glowing.
        for (int i = 0; i < 11; i++) {
            float angle = random.nextFloat() * 6.2832f;
            float out = 0.17f * (float) Math.sqrt(random.nextFloat());
            float size = 0.012f + 0.016f * random.nextFloat();
            float[] m = translate(FIRE[0] + out * (float) Math.cos(angle), size * 0.4f, FIRE[2] + out * (float) Math.sin(angle));
            Matrix.rotateM(m, 0, random.nextFloat() * 360f, 0f, 1f, 0f);
            boolean glowing = out < 0.09f || random.nextFloat() < 0.3f;
            grid(b, m, cobble(size * (1.2f + 0.8f * random.nextFloat()), size * 0.75f, size, 3.2f, random.nextInt(1000)), 4, 6, true,
                0f, 1f, glowing ? 0.9f : 0.7f, glowing ? 0.97f : 0.86f);
        }
    }

    /**
     * A crooked stick or branch along the path, radii[i] at each point, sides round; its texture's
     * v from v0 at the first point to v1 at the last, u once round. Each end is closed by a blunt
     * point pushed out by its radius times startCap and endCap (a broken or burnt end).
     */
    private static void limb(Builder b, List<float[]> path, float[] radii, int sides, float v0, float v1, float startCap, float endCap) {
        float total = 0f;
        for (int i = 1; i < path.size(); i++) total += distance(path.get(i), path.get(i - 1));
        float[] side = null;
        float along = 0f;
        int first = b.count();
        float[][] tangents = new float[path.size()][];
        for (int i = 0; i < path.size(); i++) {
            float[] p = path.get(i);
            float[] prev = path.get(Math.max(0, i - 1));
            float[] next = path.get(Math.min(path.size() - 1, i + 1));
            float[] tangent = normalize(next[0] - prev[0], next[1] - prev[1], next[2] - prev[2]);
            tangents[i] = tangent;
            if (side == null) {
                float[] reference = Math.abs(tangent[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
                side = normalize(tangent[1] * reference[2] - tangent[2] * reference[1], tangent[2] * reference[0] - tangent[0] * reference[2],
                    tangent[0] * reference[1] - tangent[1] * reference[0]);
            } else {
                float d = side[0] * tangent[0] + side[1] * tangent[1] + side[2] * tangent[2];
                side = normalize(side[0] - tangent[0] * d, side[1] - tangent[1] * d, side[2] - tangent[2] * d);
            }
            float[] other = cross(tangent, side);
            if (i > 0) along += distance(p, prev);
            float v = v0 + (v1 - v0) * along / total;
            for (int k = 0; k <= sides; k++) {
                double angle = 2 * Math.PI * k / sides;
                float c = (float) Math.cos(angle);
                float s = (float) Math.sin(angle);
                float nx = side[0] * c + other[0] * s;
                float ny = side[1] * c + other[1] * s;
                float nz = side[2] * c + other[2] * s;
                float r = radii[i];
                b.vertex(p[0] + nx * r, p[1] + ny * r, p[2] + nz * r, nx, ny, nz, k / (float) sides, v);
            }
        }
        for (int i = 0; i < path.size() - 1; i++) {
            for (int k = 0; k < sides; k++) {
                int a = first + i * (sides + 1) + k;
                int c = a + sides + 1;
                b.triangle(a, c, a + 1);
                b.triangle(c, c + 1, a + 1);
            }
        }
        // The ends.
        for (int end = 0; end < 2; end++) {
            int i = end == 0 ? 0 : path.size() - 1;
            float[] p = path.get(i);
            float[] t = tangents[i];
            float push = radii[i] * (end == 0 ? -startCap : endCap);
            int tip = b.vertex(p[0] + t[0] * push, p[1] + t[1] * push, p[2] + t[2] * push, t[0] * (end == 0 ? -1 : 1), t[1] * (end == 0 ? -1 : 1),
                t[2] * (end == 0 ? -1 : 1), 0.5f, end == 0 ? v0 : v1);
            int ring = first + i * (sides + 1);
            for (int k = 0; k < sides; k++) b.triangle(tip, ring + k, ring + k + 1);
        }
    }

    /**
     * Firewood gathered under the rack: dead branches broken to length, crooked, thick at the butt
     * and thinner toward the top, heaped along the wall with a few twigs.
     */
    private static void firewood(Builder b) {
        Random random = new Random(11);
        // Rows from the floor up (each sitting in the last's gaps), and how many in each; the last is twigs.
        float[][] layers = {{0f, 4f}, {1f, 4f}, {2f, 3f}, {3f, 4f}};
        for (float[] layer : layers) {
            int count = (int) layer[1];
            boolean twigs = layer[0] == 3f;
            for (int i = 0; i < count; i++) {
                float radius = twigs ? 0.005f + 0.004f * random.nextFloat() : 0.014f + 0.02f * random.nextFloat();
                float length = twigs ? 0.45f + 0.35f * random.nextFloat() : 0.75f + 0.55f * random.nextFloat();
                float z = RACK_BACK + 0.08f + (RACK_FRONT - RACK_BACK - 0.16f) * (i + 0.25f + 0.5f * (layer[0] % 2)) / count
                    + (random.nextFloat() - 0.5f) * 0.02f;
                float y = radius + Math.min(layer[0], 2.6f) * 0.05f + 0.004f;
                float start = RACK_LEFT - 0.05f + (RACK_RIGHT - RACK_LEFT - length + 0.1f) * random.nextFloat();
                boolean flip = random.nextBoolean();
                List<float[]> path = new ArrayList<>();
                int points = 6;
                float[] radii = new float[points];
                float bendZ = (random.nextFloat() - 0.5f) * 0.06f;
                float bendY = (random.nextFloat() - 0.5f) * 0.03f;
                for (int k = 0; k < points; k++) {
                    float t = k / (points - 1f);
                    float x = start + length * (flip ? 1f - t : t);
                    float crook = (float) Math.sin(Math.PI * t);
                    path.add(new float[] {x, y + bendY * crook * (layer[0] > 0 ? 1f : 0.3f) + (random.nextFloat() - 0.5f) * 0.006f,
                        z + bendZ * crook + (random.nextFloat() - 0.5f) * 0.012f});
                    radii[k] = radius * (1f - 0.4f * t) * (1f + 0.1f * (random.nextFloat() - 0.5f));
                }
                float v = random.nextFloat();
                limb(b, path, radii, twigs ? 4 : 6, v, v + length, 0.25f, 0.6f);
            }
        }
    }

    /** A round log from start to end (its axis), with closed ends. */
    private static void log(Builder b, float[] start, float[] end, float radius, float uOffset) {
        float[] axis = {end[0] - start[0], end[1] - start[1], end[2] - start[2]};
        float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        float[] m = alongY(start, axis);
        lathe(b, m, new float[][] {{0f, 0f}, {0f, radius}, {length, radius * 0.92f}, {length, 0f}}, 10, uOffset, uOffset + 1f, 2f);
    }

    // ---- Furniture and things ----

    /**
     * The bench's posts, rails and slats along the left wall; the rack's posts
     * and shelves against the back wall with firewood stacked under it; the
     * stump's side; the corn's pole; the kettle's crane; cords for things hung up: all
     * bark-covered poles. bare: the bench and the rack only.
     */
    private static void furnitureWood(Builder b, boolean bare) {
        // The bench.
        for (float z : new float[] {BENCH_FROM + 0.05f, (BENCH_FROM + BENCH_TO) / 2f, BENCH_TO - 0.05f}) {
            for (float x : new float[] {BENCH_BACK + 0.04f, BENCH_FRONT - 0.04f}) log(b, new float[] {x, 0f, z}, new float[] {x, BENCH_TOP - 0.02f, z}, 0.035f, z);
        }
        for (float x : new float[] {BENCH_BACK + 0.04f, BENCH_FRONT - 0.04f}) {
            log(b, new float[] {x, BENCH_TOP - 0.06f, BENCH_FROM}, new float[] {x, BENCH_TOP - 0.06f, BENCH_TO}, 0.03f, x);
        }
        for (int i = 0; i < 12; i++) {
            float z = BENCH_FROM + 0.06f + (BENCH_TO - BENCH_FROM - 0.12f) * i / 11f;
            log(b, new float[] {BENCH_BACK, BENCH_TOP - 0.025f, z}, new float[] {BENCH_FRONT, BENCH_TOP - 0.025f, z}, 0.022f, i * 0.13f);
        }
        // The rack: four posts, a pole front and back at each shelf, poles across.
        for (float x : new float[] {RACK_LEFT, RACK_RIGHT}) {
            for (float z : new float[] {RACK_BACK, RACK_FRONT}) log(b, new float[] {x, 0f, z}, new float[] {x + 0.01f, RACK_TOP, z}, 0.032f, x + z);
        }
        for (float y : SHELVES) {
            for (float z : new float[] {RACK_BACK, RACK_FRONT}) log(b, new float[] {RACK_LEFT - 0.06f, y, z}, new float[] {RACK_RIGHT + 0.06f, y, z}, 0.026f, y);
            for (int i = 0; i < 11; i++) {
                float x = RACK_LEFT + 0.05f + (RACK_RIGHT - RACK_LEFT - 0.1f) * i / 10f;
                log(b, new float[] {x, y + 0.03f, RACK_BACK - 0.02f}, new float[] {x, y + 0.03f, RACK_FRONT + 0.02f}, 0.018f, i * 0.2f);
            }
        }
        if (bare) return;
        // The stump's bark.
        float[] stump = translate(STUMP[0], 0f, STUMP[2]);
        lathe(b, stump, new float[][] {{0f, 0f}, {0f, 0.195f}, {0.06f, 0.18f}, {0.42f, 0.17f}}, 16, 0f, 3f, 2f);
        // The corn's pole, tied between the frame's poles.
        log(b, new float[] {CORN_X, CORN_Y, CORN_BUNCHES[0] - 0.24f}, new float[] {CORN_X, CORN_Y, CORN_BUNCHES[2] + 0.24f}, 0.022f, 0.4f);
        // The kettle's crane: a forked stick each side of the fire, standing among the hearth's
        // stones, and a short pole laid across in their forks.
        float[] along = craneAlong();
        float[] across = {-along[2], 0f, along[0]};
        float crotch = CRANE_Y - 0.028f;
        for (float side : new float[] {-1f, 1f}) {
            float x = FIRE[0] + side * CRANE_REACH * along[0];
            float z = FIRE[2] + side * CRANE_REACH * along[2];
            log(b, new float[] {x, 0f, z}, new float[] {x + side * 0.008f * along[0], crotch + 0.004f, z + side * 0.008f * along[2]}, 0.026f, side);
            for (float prong : new float[] {-1f, 1f}) {
                log(b, new float[] {x, crotch - 0.01f, z},
                    new float[] {x + side * 0.015f * along[0] + prong * 0.08f * across[0], CRANE_Y + 0.09f,
                        z + side * 0.015f * along[2] + prong * 0.08f * across[2]}, 0.015f, prong + side);
            }
        }
        float end = CRANE_REACH + 0.05f;
        log(b, new float[] {FIRE[0] - end * along[0], CRANE_Y, FIRE[2] - end * along[2]},
            new float[] {FIRE[0] + end * along[0], CRANE_Y + 0.006f, FIRE[2] + end * along[2]}, 0.026f, 0.7f);
    }

    /**
     * The mortar (a hollowed log), its pestle leaning on it, the shellfish's wooden bowl, a
     * paddle against the wall, and the wampum maker's board and dish of beads on the bench.
     */
    private static void carvedWood(Builder b) {
        float[] mortar = translate(MORTAR[0], 0f, MORTAR[2]);
        lathe(b, mortar, new float[][] {
            {0f, 0f}, {0f, 0.2f}, {0.5f, 0.19f}, {0.52f, 0.17f}, {0.52f, 0.12f}, {0.4f, 0.1f}, {0.3f, 0.05f}, {0.29f, 0f}}, 16, 0f, 2f, 2f);
        leaning(b, new float[] {MORTAR[0] + 0.32f, 0f, MORTAR[2] + 0.1f}, new float[] {MORTAR[0] + 0.12f, 1.02f, MORTAR[2] + 0.02f},
            new float[][] {{0f, 0.055f}, {0.16f, 0.06f}, {0.26f, 0.036f}, {-0.2f, 0.032f}, {-0.08f, 0.045f}, {0f, 0.042f}});
        lathe(b, translate(BOWL[0], 0f, BOWL[2]), new float[][] {
            {0f, 0f}, {0f, 0.07f}, {0.04f, 0.13f}, {0.085f, 0.17f}, {0.095f, 0.172f}, {0.095f, 0.158f}, {0.05f, 0.125f}, {0.03f, 0f}}, 18, 0f, 1f, 2f);
        // The wampum maker's board over the furs, and the dish of loose beads on it.
        box(b, WORK[0] - WORK_HALF_X, WORK[1] - 0.03f, WORK[2] - WORK_HALF_Z, WORK[0] + WORK_HALF_X, WORK[1], WORK[2] + WORK_HALF_Z, 1.6f);
        lathe(b, translate(DISH[0], WORK[1], DISH[2]), new float[][] {
            {0f, 0f}, {0f, 0.046f}, {0.012f, 0.058f}, {0.026f, 0.064f}, {0.029f, 0.06f}, {0.017f, 0.052f}, {0.008f, 0.04f}, {0.008f, 0f}},
            18, 0f, 1f, 2f);
        // A paddle leaning by the door, its blade on the floor.
        float[] foot = {-1.08f, 0f, -0.55f};
        float[] top = {-0.92f, 1.48f, -0.72f};
        leaning(b, foot, top, new float[][] {{0f, 0.004f}, {0.04f, 0.06f}, {0.42f, 0.085f}, {0.56f, 0.05f}, {0.62f, 0.02f}, {-0.12f, 0.02f}, {-0.04f, 0.03f}, {0f, 0.022f}});
    }

    /**
     * A turned piece (a pestle, a paddle) from foot to top: profile's (distance,
     * radius) points along it, a negative distance counting back from its top;
     * a paddle's blade is flattened to a board.
     */
    private static void leaning(Builder b, float[] foot, float[] top, float[][] profile) {
        float[] axis = {top[0] - foot[0], top[1] - foot[1], top[2] - foot[2]};
        float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        float[][] points = new float[profile.length + 2][];
        points[0] = new float[] {0f, 0f};
        for (int i = 0; i < profile.length; i++) {
            float along = profile[i][0] < 0 || (i == profile.length - 1 && profile[i][0] == 0f) ? length + profile[i][0] : profile[i][0];
            points[i + 1] = new float[] {along, profile[i][1]};
        }
        points[points.length - 1] = new float[] {length, 0f};
        float[] m = alongY(foot, axis);
        // A paddle's blade (wider than a pestle) is a board, not round.
        if (profile[2][1] > 0.07f) Matrix.scaleM(m, 0, 1f, 1f, 0.25f);
        lathe(b, m, points, 12, 0f, 1f, 1f);
    }

    /** A mat at the door, and one under the furs on the bench. */
    private static void mats(Builder b) {
        box(b, -0.42f, 0.006f, -1.1f, 0.42f, 0.014f, -0.45f, 1.2f);
        box(b, BENCH_BACK, BENCH_TOP - 0.005f, BENCH_FROM, BENCH_FRONT + 0.02f, BENCH_TOP + 0.01f, BENCH_TO, 1.2f);
    }

    /**
     * Furs piled on the bench: four hides laid across it, overlapping, each
     * lying on top and then rolling over the front edge and hanging down nearly
     * to the floor, its legs dangling.
     */
    private static void furs(Builder b) {
        Random random = new Random(31);
        float length = BENCH_TO - BENCH_FROM;
        int hides = 4;
        for (int h = 0; h < hides; h++) {
            float centre = BENCH_FROM + length * (h + 0.5f) / hides + (random.nextFloat() - 0.5f) * 0.06f;
            float wide = length / hides * 1.35f;
            float lift = 0.012f + h % 2 * 0.012f;
            int variant = h % 4;
            drape(b, centre, wide, lift, 0.3f + 0.04f * random.nextFloat(), variant, random.nextInt(1000));
        }
    }

    /**
     * One hide over the bench: across it from the wall to the front edge, then
     * round the edge and down; texture v follows it, u along the bench, from a
     * quarter of the fur picture (variant).
     */
    private static void drape(Builder b, float centre, float wide, float lift, float hang, int variant, int seed) {
        int columns = 8;
        float depth = BENCH_FRONT - BENCH_BACK;
        float bend = 0.06f;
        float[] lengths = {depth, (float) Math.PI * bend / 2f, hang};
        float total = lengths[0] + lengths[1] + lengths[2];
        int rows = 14;
        int first = b.count();
        for (int r = 0; r <= rows; r++) {
            float along = total * r / rows;
            float x;
            float y;
            float nx;
            float ny;
            if (along <= lengths[0]) {
                x = BENCH_BACK + along;
                y = BENCH_TOP + lift + 0.015f * (float) Math.sin(along * 9f + seed);
                nx = 0f;
                ny = 1f;
            } else if (along <= lengths[0] + lengths[1]) {
                float a = (along - lengths[0]) / bend;
                x = BENCH_FRONT - bend + bend * (float) Math.sin(a) + 0.02f;
                y = BENCH_TOP + lift - bend + bend * (float) Math.cos(a);
                nx = (float) Math.sin(a);
                ny = (float) Math.cos(a);
            } else {
                float down = along - lengths[0] - lengths[1];
                x = BENCH_FRONT + 0.02f + lift + 0.05f * down;
                y = BENCH_TOP + lift - bend - down;
                nx = 1f;
                ny = 0f;
            }
            for (int c = 0; c <= columns; c++) {
                float u = c / (float) columns;
                float z = centre - wide / 2f + wide * u;
                // Folds along its length, deeper where it hangs.
                float fold = (float) Math.sin(u * Math.PI * 3 + seed) * (along > lengths[0] ? 0.02f : 0.006f);
                b.vertex(x + nx * fold, y + ny * fold, z, nx, ny, 0f, (variant + u) / 4f, r / (float) rows);
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int a = first + r * (columns + 1) + c;
                int d = a + columns + 1;
                b.triangle(a, d, a + 1);
                b.triangle(d, d + 1, a + 1);
            }
        }
    }

    /** Braided corn: bunches of ears hanging point down from the pole, their husks pulled up and tied. */
    private static void corn(Builder ears, Builder husks) {
        Random random = new Random(5);
        int ear = 0;
        for (float z : CORN_BUNCHES) {
            float[] tie = {CORN_X, CORN_Y - 0.04f, z};
            for (int i = 0; i < 5; i++) {
                double spread = (i - 2) * 0.32;
                float drop = 0.1f + 0.05f * random.nextFloat();
                float[] butt = {tie[0] + 0.05f * (float) Math.sin(spread * 1.7), tie[1] - drop, tie[2] + 0.07f * (float) Math.sin(spread)};
                float[] down = {0.12f * (float) Math.sin(spread * 1.7) + (random.nextFloat() - 0.5f) * 0.05f, -1f, 0.25f * (float) Math.sin(spread)};
                float[] m = alongY(butt, down);
                int variant = ear++ % 4;
                lathe(ears, m, new float[][] {
                    {0f, 0f}, {0f, 0.012f}, {0.012f, 0.022f}, {0.05f, 0.026f}, {0.1f, 0.023f}, {0.14f, 0.017f}, {0.165f, 0.009f}, {0.172f, 0f}},
                    10, variant / 4f, (variant + 1) / 4f, 1f / 0.172f);
                // Three husk leaves from the butt up to the tie.
                for (int k = 0; k < 3; k++) {
                    double side = k * 2.1 + i;
                    float sx = 0.02f * (float) Math.cos(side);
                    float sz = 0.02f * (float) Math.sin(side);
                    float[] low = {butt[0] + sx, butt[1] - 0.01f, butt[2] + sz};
                    float[] high = {tie[0] + sx * 0.3f, tie[1] + 0.03f, tie[2] + sz * 0.3f};
                    leaf(husks, low, high, 0.045f, 0.018f, (float) side, k / 3f);
                }
            }
        }
    }

    /** A leaf (two-sided) from low to high, wide at its foot and narrowing, bowed out a little. */
    private static void leaf(Builder b, float[] low, float[] high, float wideLow, float wideHigh, float turn, float uOffset) {
        float[] axis = {high[0] - low[0], high[1] - low[1], high[2] - low[2]};
        float[] side = normalize((float) Math.cos(turn), 0f, (float) Math.sin(turn));
        float[] normal = normalize(side[1] * axis[2] - side[2] * axis[1], side[2] * axis[0] - side[0] * axis[2], side[0] * axis[1] - side[1] * axis[0]);
        int first = b.count();
        int steps = 4;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float wide = wideLow + (wideHigh - wideLow) * t;
            float bow = 0.025f * (float) Math.sin(Math.PI * t);
            float cx = low[0] + axis[0] * t + normal[0] * bow;
            float cy = low[1] + axis[1] * t + normal[1] * bow;
            float cz = low[2] + axis[2] * t + normal[2] * bow;
            b.vertex(cx - side[0] * wide / 2f, cy - side[1] * wide / 2f, cz - side[2] * wide / 2f, normal[0], normal[1], normal[2], 0f, 1f - t);
            b.vertex(cx + side[0] * wide / 2f, cy + side[1] * wide / 2f, cz + side[2] * wide / 2f, normal[0], normal[1], normal[2], 1f, 1f - t);
        }
        for (int i = 0; i < steps; i++) {
            int a = first + i * 2;
            b.triangle(a, a + 1, a + 2);
            b.triangle(a + 1, a + 3, a + 2);
        }
    }

    /** Along the crane's pole (level, a unit). */
    private static float[] craneAlong() {
        return new float[] {(float) Math.cos(CRANE_TURN), 0f, (float) Math.sin(CRANE_TURN)};
    }

    /**
     * An iron kettle hanging over the fire by its bail from the crane's pole: a rounded
     * bottom, straight sides, a rolled rim, two ears, and the bail over the pole.
     */
    private static void kettle(Builder b) {
        float r = KETTLE_RADIUS;
        float h = KETTLE_HEIGHT;
        lathe(b, translate(FIRE[0], KETTLE_BOTTOM, FIRE[2]), new float[][] {
            {0f, 0f}, {0.004f, r * 0.62f}, {0.03f, r * 0.9f}, {0.08f, r}, {h - 0.03f, r * 0.985f}, {h - 0.008f, r * 1.02f},
            {h, r * 1.035f}, {h + 0.004f, r}, {h, r * 0.955f}, {h - 0.05f, r * 0.94f}}, 24, 0f, 2f, 2f);
        // The ears and the bail are across the pole, so the bail hangs over it.
        float[] along = craneAlong();
        float[] across = {-along[2], 0f, along[0]};
        float lug = KETTLE_BOTTOM + h - 0.022f;
        for (float side : new float[] {-1f, 1f}) {
            log(b, new float[] {FIRE[0] + side * (r - 0.004f) * across[0], lug, FIRE[2] + side * (r - 0.004f) * across[2]},
                new float[] {FIRE[0] + side * (r + 0.016f) * across[0], lug, FIRE[2] + side * (r + 0.016f) * across[2]}, 0.011f, side);
        }
        // The bail: up from the ears and round over the pole.
        List<float[]> bail = new ArrayList<>();
        float top = CRANE_Y + 0.03f;
        float reach = r + 0.012f;
        for (int i = 0; i <= 28; i++) {
            double a = Math.PI * i / 28;
            float out = reach * (float) Math.cos(a);
            float y = lug + (top - lug) * (float) Math.pow(Math.sin(a), 0.55);
            bail.add(new float[] {FIRE[0] + out * across[0], y, FIRE[2] + out * across[2]});
        }
        tube(b, bail, 0.0045f, 5, 2f);
    }

    /**
     * Baskets and bowls: wicker on the floor (beans by the wall) and on the
     * rack, coiled grass bowls and jars on its shelves, a basket by the bench.
     */
    private static void baskets(Builder wicker, Builder coiled) {
        // Shapes: a deep basket, a wide bowl, a jar with a neck, a shallow tray.
        float[][] deep = {{0f, 0f}, {0f, 0.12f}, {0.02f, 0.135f}, {0.2f, 0.16f}, {0.22f, 0.165f}, {0.23f, 0.158f}, {0.22f, 0.15f}, {0.03f, 0.13f}, {0.02f, 0f}};
        float[][] bowl = {{0f, 0f}, {0f, 0.08f}, {0.03f, 0.13f}, {0.08f, 0.17f}, {0.1f, 0.18f}, {0.105f, 0.172f}, {0.09f, 0.165f}, {0.04f, 0.12f}, {0.02f, 0f}};
        float[][] jar = {{0f, 0f}, {0f, 0.07f}, {0.06f, 0.11f}, {0.16f, 0.1f}, {0.21f, 0.065f}, {0.24f, 0.07f}, {0.245f, 0.064f}, {0.2f, 0.058f}, {0.05f, 0.1f}, {0.03f, 0f}};
        float[][] tray = {{0f, 0f}, {0f, 0.15f}, {0.03f, 0.19f}, {0.05f, 0.21f}, {0.055f, 0.2f}, {0.03f, 0.18f}, {0.02f, 0f}};
        lathe(wicker, place(BEANS[0], 0f, BEANS[2], 1f, 0f), deep, 22, 0f, 3f, 3f);
        lathe(wicker, place(-0.95f, 0f, -0.9f, 0.9f, 20f), deep, 22, 0f, 3f, 3f);
        lathe(wicker, place(RACK_LEFT + 0.25f, SHELVES[0] + 0.05f, (RACK_BACK + RACK_FRONT) / 2f, 0.8f, 0f), deep, 22, 0f, 3f, 3f);
        lathe(wicker, place(0.15f, SHELVES[1] + 0.05f, (RACK_BACK + RACK_FRONT) / 2f, 0.75f, 0f), deep, 22, 0f, 3f, 3f);
        lathe(coiled, place(0.05f, SHELVES[0] + 0.05f, (RACK_BACK + RACK_FRONT) / 2f, 1f, 0f), bowl, 22, 0f, 4f, 4f);
        lathe(coiled, place(0.55f, SHELVES[0] + 0.05f, (RACK_BACK + RACK_FRONT) / 2f - 0.02f, 1f, 0f), jar, 22, 0f, 4f, 4f);
        lathe(coiled, place(-0.45f, SHELVES[1] + 0.05f, (RACK_BACK + RACK_FRONT) / 2f, 1f, 0f), tray, 22, 0f, 4f, 4f);
        lathe(coiled, place(0.72f, SHELVES[1] + 0.05f, (RACK_BACK + RACK_FRONT) / 2f, 0.8f, 0f), bowl, 22, 0f, 4f, 4f);
    }

    /** A frame at (x, y, z), scaled, turned degrees round. */
    private static float[] place(float x, float y, float z, float scale, float degrees) {
        float[] m = translate(x, y, z);
        Matrix.rotateM(m, 0, degrees, 0f, 1f, 0f);
        Matrix.scaleM(m, 0, scale, scale, scale);
        return m;
    }

    /** Feather plumes hanging from the frame: a fan of long feathers tied at their quills. */
    private static void feathers(Builder b) {
        float[][] where = {{-0.42f, 2.0f, -2.92f}, {1.12f, 1.98f, -1.55f}};
        Random random = new Random(41);
        for (int w = 0; w < where.length; w++) {
            float[] tie = where[w];
            for (int i = 0; i < 6; i++) {
                double spread = (i - 2.5) * 0.16;
                float[] tip = {tie[0] + 0.32f * (float) Math.sin(spread), tie[1] - 0.34f + 0.02f * random.nextFloat(), tie[2] + 0.05f * (float) Math.cos(spread * 3)};
                leaf(b, tip, tie, 0.045f, 0.012f, (float) (spread + w * 1.5), (w * 6 + i) % 2 / 2f);
            }
            log(b, new float[] {tie[0], tie[1], tie[2]}, new float[] {tie[0], tie[1] + 0.1f, tie[2]}, 0.003f, 0f);
        }
    }

    /** Bundles of fibre for cord and mats, hanging from the frame on the right: crossed sheaves of long strands. */
    private static void fibres(Builder b) {
        float[][] where = {{1.56f, 1.55f, -2.05f}, {1.48f, 1.55f, -2.38f}, {1.3f, 1.55f, -2.7f}};
        for (float[] top : where) {
            for (int k = 0; k < 3; k++) {
                float turn = k * 1.05f;
                float[] bottom = {top[0] + 0.02f * (float) Math.cos(turn), top[1] - 0.62f, top[2] + 0.02f * (float) Math.sin(turn)};
                leaf(b, bottom, top, 0.22f, 0.06f, turn, k / 3f);
            }
        }
    }

    /** A coil of cord hanging on a peg by the rack. */
    private static void cordCoil(Builder b) {
        float[] m = translate(RACK_RIGHT + 0.42f, 1.05f, -2.95f);
        Matrix.rotateM(m, 0, 75f, 0f, 0f, 1f);
        Matrix.rotateM(m, 0, 30f, 0f, 1f, 0f);
        for (int i = 0; i < 4; i++) {
            List<float[]> ring = new ArrayList<>();
            float r = 0.1f + 0.008f * i;
            for (int k = 0; k <= 24; k++) {
                double a = 2 * Math.PI * k / 24;
                ring.add(transform(m, new float[] {r * (float) Math.cos(a), 0.012f * i, r * (float) Math.sin(a)}));
            }
            tube(b, ring, 0.007f, 5, 6f);
        }
    }

    /**
     * Wampum work on the board: a bracelet half woven, seven beads wide (purple, with a white
     * edge and open white diamonds, a bead in each one's middle), its warps gathered and tied at one end and loose past the last
     * row; loose beads heaped in the dish and a few scattered on the board. The beads are half
     * again their size, to be seen.
     */
    private static void wampum(Builder white, Builder purple, Builder threads) {
        float length = 0.0096f;
        float radius = 0.0029f;
        int across = 7;
        int rows = 18;
        float pitch = radius * 2f + 0.0006f;
        float x0 = WORK[0] - across * length / 2f;
        float y = WORK[1] + radius;
        for (int r = 0; r < rows; r++) {
            float z = BRACELET_Z - r * pitch;
            for (int c = 0; c < across; c++) {
                int diamond = Math.abs(c - 3) + Math.abs(r % 8 - 4);
                boolean light = c == 0 || c == across - 1 || diamond == 2 || diamond == 0;
                // Woven, a bead's ends meet its neighbours': only the row's two outer ends are made.
                bead(light ? white : purple, new float[] {x0 + c * length + 0.0003f, y, z}, new float[] {1f, 0f, 0f}, length - 0.0006f, radius,
                    c == 0, c == across - 1);
            }
        }
        // The warps: between the beads' ends through the woven rows, gathered to a knot and a
        // short braid at the tied end, loose and spreading past the last row.
        float end = BRACELET_Z - (rows - 1) * pitch - radius;
        Random random = new Random(41);
        for (int k = 0; k <= across; k++) {
            float x = x0 + k * length;
            List<float[]> path = new ArrayList<>();
            path.add(new float[] {WORK[0], WORK[1] + 0.0025f, BRACELET_Z + 0.032f});
            path.add(new float[] {x, y, BRACELET_Z + radius + 0.004f});
            path.add(new float[] {x, y, end});
            float spread = (k - across / 2f) * 0.0035f;
            for (int i = 1; i <= 5; i++) {
                float t = i / 5f;
                path.add(new float[] {x + spread * t + 0.004f * (float) Math.sin(t * 5f + k), WORK[1] + 0.0012f,
                    end - 0.12f * t - 0.015f * random.nextFloat()});
            }
            tube(threads, path, 0.0011f, 4, 40f);
        }
        List<float[]> braid = new ArrayList<>();
        braid.add(new float[] {WORK[0], WORK[1] + 0.003f, BRACELET_Z + 0.03f});
        braid.add(new float[] {WORK[0] + 0.004f, WORK[1] + 0.0025f, BRACELET_Z + 0.05f});
        braid.add(new float[] {WORK[0] + 0.012f, WORK[1] + 0.0025f, BRACELET_Z + 0.068f});
        tube(threads, braid, 0.0026f, 6, 40f);
        // Loose beads heaped in the dish, and a few spilled on the board.
        Random loose = new Random(43);
        for (int i = 0; i < 30; i++) {
            float angle = loose.nextFloat() * 6.2832f;
            float out = 0.042f * (float) Math.sqrt(loose.nextFloat());
            float lift = 0.008f + radius + 0.0045f * (i % 3) * (1f - out / 0.05f);
            looseBead(loose.nextBoolean() ? white : purple, DISH[0] + out * (float) Math.cos(angle), WORK[1] + lift,
                DISH[2] + out * (float) Math.sin(angle), loose, length, radius);
        }
        for (int i = 0; i < 9; i++) {
            looseBead(i % 3 == 0 ? white : purple, DISH[0] - 0.02f + 0.07f * loose.nextFloat(), WORK[1] + radius,
                end - 0.03f - 0.06f * loose.nextFloat(), loose, length, radius);
        }
    }

    /** A wampum bead lying at (x, y, z), turned any way round. */
    private static void looseBead(Builder b, float x, float y, float z, Random random, float length, float radius) {
        double turn = random.nextFloat() * 2 * Math.PI;
        float[] axis = {(float) Math.cos(turn), (random.nextFloat() - 0.5f) * 0.3f, (float) Math.sin(turn)};
        float[] unit = normalize(axis[0], axis[1], axis[2]);
        bead(b, new float[] {x - unit[0] * length / 2f, y, z - unit[2] * length / 2f}, unit, length, radius, true, true);
    }

    /** A tube bead from start along axis: a short cylinder, with flat ends where asked. */
    private static void bead(Builder b, float[] start, float[] axis, float length, float radius, boolean startEnd, boolean endEnd) {
        List<float[]> profile = new ArrayList<>();
        if (startEnd) profile.add(new float[] {0f, 0f});
        profile.add(new float[] {0f, radius});
        profile.add(new float[] {length, radius});
        if (endEnd) profile.add(new float[] {length, 0f});
        lathe(b, alongY(start, axis), profile.toArray(new float[0][]), 7, 0f, 1f, 20f);
    }

    /** A hank of deer sinew on the board: three loose loops and two strands trailing off. */
    private static void sinew(Builder b) {
        float y = WORK[1] + 0.0018f;
        for (int loop = 0; loop < 3; loop++) {
            List<float[]> ring = new ArrayList<>();
            float rx = 0.034f + 0.004f * loop;
            float rz = 0.026f + 0.003f * loop;
            for (int k = 0; k <= 30; k++) {
                double a = 2 * Math.PI * k / 30 + loop * 0.7;
                float wobble = 1f + 0.06f * (float) Math.sin(a * 3 + loop);
                ring.add(new float[] {SINEW[0] + rx * wobble * (float) Math.cos(a), y + 0.0016f * loop,
                    SINEW[2] + 0.005f * loop + rz * wobble * (float) Math.sin(a)});
            }
            tube(b, ring, 0.0016f, 4, 40f);
        }
        for (int strand = 0; strand < 2; strand++) {
            List<float[]> trail = new ArrayList<>();
            for (int k = 0; k <= 10; k++) {
                float t = k / 10f;
                trail.add(new float[] {SINEW[0] + 0.03f + 0.05f * t + 0.006f * (float) Math.sin(t * 7f + strand),
                    y, SINEW[2] + 0.03f + strand * 0.012f + 0.08f * t});
            }
            tube(b, trail, 0.0014f, 4, 40f);
        }
    }

    /**
     * Three squash on the floor by the wall, as they grow here: a pumpkin, an acorn squash lying on
     * its side (the yellow patch where it lay in the field turned down) and a white scallop squash,
     * each with its stem. The texture's four columns are their skins and the stems'.
     */
    private static void squash(Builder b) {
        // A pumpkin: round and a little flattened, twelve shallow ribs, sunk round its stem.
        float[] pumpkin = translate(SQUASH[0][0], 0f, SQUASH[0][2]);
        Matrix.rotateM(pumpkin, 0, 20f, 0f, 1f, 0f);
        grid(b, pumpkin, fruit(0.15f, 0.19f, 12, 0.07f, 0.6f, 0f, 0.5f, 0f, 0.035f, 0.012f), 9, 24, true, column(0, 0f), column(0, 1f), 0.03f, 0.97f);
        stem(b, pumpkin, 0f, 0.19f - 0.035f, 0.017f, 0.075f, 0.025f, 5, 0.012f);
        // An acorn squash: ten deep ribs, broad at the stem and coming to a point; lying on its side.
        float[] acorn = translate(SQUASH[1][0], 0f, SQUASH[1][2]);
        Matrix.rotateM(acorn, 0, -35f, 0f, 1f, 0f);
        Matrix.rotateM(acorn, 0, 78f, 0f, 0f, 1f);
        Surface acornSkin = fruit(0.072f, 0.16f, 10, 0.2f, 0.4f, 0f, 0.72f, 0.65f, 0.012f, 0f);
        acorn = restOnFloor(acorn, acornSkin);
        grid(b, acorn, acornSkin, 10, 20, true, column(1, 0f), column(1, 1f), 0.03f, 0.97f);
        stem(b, acorn, 0f, 0.16f - 0.012f, 0.011f, 0.045f, -0.006f, 5, 0.004f);
        // A scallop squash: a flat white disc, its edge scalloped.
        float[] scallop = translate(SQUASH[2][0], 0f, SQUASH[2][2]);
        Matrix.rotateM(scallop, 0, 50f, 0f, 1f, 0f);
        grid(b, scallop, fruit(0.105f, 0.075f, 14, 0.09f, 0.9f, 5f, 0.5f, 0f, 0.012f, 0.008f), 7, 28, true, column(2, 0f), column(2, 1f), 0.03f, 0.97f);
        stem(b, scallop, 0f, 0.075f - 0.012f, 0.008f, 0.025f, 0.004f, 5, 0.003f);
    }

    /** Where s falls in the squash texture's column (0 to 3). */
    private static float column(int which, float s) {
        return (which + 0.06f + 0.88f * s) / 4f;
    }

    /**
     * A ribbed fruit standing on its blossom end, its stem end up: radius r, height h; ribs ribs, their
     * furrows depth deep (a fraction of the radius), sharp (small: narrow furrows); rim gathers the
     * ribs to its widest part (0: from end to end); widest at shoulder (a fraction of its height,
     * 0.5 in the middle); pointed (0 to 1) draws its lower end to a point; sunk dip round the stem
     * and bottom at the blossom end. t runs from the bottom to the top, s round it.
     */
    private static Surface fruit(float r, float h, int ribs, float depth, float sharp, float rim, float shoulder, float pointed,
                                 float dip, float bottom) {
        return (t, s) -> {
            float g = t < shoulder ? 0.5f * t / shoulder : 0.5f + 0.5f * (t - shoulder) / (1f - shoulder);
            double polar = Math.PI * (1 - g);
            double around = 2 * Math.PI * s;
            float ring = (float) Math.sin(polar);
            float round = 0.5f * (1f + (float) Math.cos(polar));
            float y = h * ((1f - pointed) * round + pointed * t);
            float lobe = (float) Math.pow(Math.abs(Math.cos(ribs * around / 2)), sharp);
            float furrow = depth * (1f - lobe) * (rim > 0f ? (float) Math.pow(ring, rim) : 1f);
            float radius = r * ring * (1f - furrow);
            float end = (float) Math.pow(1f - ring, 3);
            if (g > 0.5f) y -= dip * end;
            else y += bottom * end;
            return new float[] {radius * (float) Math.cos(around), y, radius * (float) Math.sin(around)};
        };
    }

    /** m moved up or down so that the surface's lowest point rests on the floor. */
    private static float[] restOnFloor(float[] m, Surface f) {
        float low = Float.MAX_VALUE;
        for (int i = 0; i <= 16; i++) {
            for (int k = 0; k < 24; k++) low = Math.min(low, transform(m, f.at(i / 16f, k / 24f))[1]);
        }
        float[] moved = m.clone();
        moved[13] -= low;
        return moved;
    }

    /**
     * A squash's or gourd's stem in the squash texture's last column, from (x, y) up out of the
     * fruit (in m's frame): radius at its foot (flared where it joins), length long, leaning over by
     * lean at its end, ridges round it, its end cut off and a little sunk (cup).
     */
    private static void stem(Builder b, float[] m, float x, float y, float radius, float length, float lean, int ridges, float cup) {
        grid(b, m, (t, s) -> {
            float along = Math.min(1f, t / 0.8f);
            double around = 2 * Math.PI * s;
            float r = radius * (1f + 0.7f * (float) Math.pow(1f - along, 4)) * (1f - 0.35f * along);
            r *= 1f - 0.18f * (1f - (float) Math.pow(Math.abs(Math.cos(ridges * around / 2)), 0.5));
            float height = length * along;
            if (t > 0.8f) {
                float in = (t - 0.8f) / 0.2f;
                r *= 1f - in;
                height -= cup * in * (1f - in) * 2f;
            }
            return new float[] {x + lean * along * along + r * (float) Math.cos(around), y + height, r * (float) Math.sin(around)};
        }, 5, 10, true, column(3, 0f), column(3, 1f), 0.03f, 0.97f);
    }

    /**
     * Gourds on the rack: a bottle gourd on the top shelf (its word over it), its neck bent, and
     * two round ones; dried hard, each with its stem (in the squash's stem picture).
     */
    private static void gourds(Builder b, Builder stems) {
        float[] bottle = place(GOURD[0], GOURD[1], GOURD[2], 1f, 0f);
        float bend = 0.035f;
        grid(b, bottle, bottleGourd(0.3f, bend, 3), 12, 16, true, 0f, 1f, 0.02f, 0.98f);
        stem(stems, bottle, bend, 0.3f - 0.004f, 0.007f, 0.03f, 0.012f, 5, 0.002f);
        float[][] rounds = {{0.3f, SHELVES[0] + 0.03f, RACK_BACK + 0.14f, 0.9f, 30f}, {-0.3f, SHELVES[1] + 0.03f, RACK_FRONT - 0.1f, 0.8f, 60f}};
        for (int i = 0; i < rounds.length; i++) {
            float[] m = place(rounds[i][0], rounds[i][1], rounds[i][2], rounds[i][3], rounds[i][4]);
            grid(b, m, roundGourd(0.2f, 5 + i), 9, 16, true, 0f, 1f, 0.02f, 0.98f);
            stem(stems, m, 0f, 0.2f * 0.95f - 0.004f, 0.008f, 0.028f, 0.01f * (i == 0 ? 1 : -1), 5, 0.002f);
        }
    }

    /** A bottle gourd height h: a big round bulb, a smaller one and a short neck, which leans over by bend. */
    private static Surface bottleGourd(float h, float bend, int seed) {
        return (t, s) -> {
            float y = h * t;
            float low = bulb(y, 0.29f * h, 0.29f * h, 0.29f * h);
            float high = bulb(y, 0.69f * h, 0.19f * h, 0.14f * h);
            float neck = bulb(y, 0.87f * h, 0.13f * h, 0.075f * h);
            float r = (float) Math.pow(Math.pow(low, 4) + Math.pow(high, 4) + Math.pow(neck, 4), 0.25);
            double around = 2 * Math.PI * s;
            r *= 1f + 0.04f * (float) Math.sin(around + seed) * (float) Math.sin(Math.PI * t);
            float lean = bend * (float) Math.pow(Math.max(0f, t - 0.5f) / 0.5f, 2);
            return new float[] {lean + r * (float) Math.cos(around), y, r * (float) Math.sin(around)};
        };
    }

    /** A round gourd height h, a little wider than tall and fuller low down, its top dipping in round the stem. */
    private static Surface roundGourd(float h, int seed) {
        return (t, s) -> {
            float y = h * t;
            float r = bulb(y, 0.5f * h, 0.5f * h, 0.54f * h) * (1f + 0.08f * (float) Math.sin(Math.PI * t) * (0.5f - t));
            double around = 2 * Math.PI * s;
            r *= 1f + 0.05f * (float) Math.sin(2 * around + seed) * (float) Math.sin(Math.PI * t);
            float dip = Math.max(0f, (t - 0.8f) / 0.2f);
            return new float[] {r * (float) Math.cos(around), y - 0.05f * h * dip * dip, r * (float) Math.sin(around)};
        };
    }

    /** An ellipse's half width at y: centre and half its height, radius its widest; 0 outside it. */
    private static float bulb(float y, float centre, float half, float radius) {
        float d = (y - centre) / half;
        return d >= 1f || d <= -1f ? 0f : radius * (float) Math.sqrt(1f - d * d);
    }

    /** Dried beans heaped in their basket, mounded in the middle, the picture laid flat across them. */
    private static void beanHeap(Builder b) {
        float edge = 0.142f;
        grid(b, translate(BEANS[0], 0.15f, BEANS[2]), (t, s) -> {
            double a = 2 * Math.PI * s;
            float r = edge * t * (1f + 0.025f * (float) Math.sin(5 * a + 1) * t);
            float y = 0.045f * (1f - t * t) + 0.007f * (float) Math.sin(7 * a + 9 * t) * t * (1f - t);
            return new float[] {r * (float) Math.cos(a), y, r * (float) Math.sin(a)};
        }, 4, 18, true, (t, s) -> {
            double a = 2 * Math.PI * s;
            return new float[] {0.5f + 0.48f * t * (float) Math.cos(a), 0.5f + 0.48f * t * (float) Math.sin(a)};
        });
    }

    /**
     * One valve of a clam's or oyster's shell, in metres: t from its beak (0) to its edge (1), s
     * round its edge from its back end; its hinge along x with the beak toward -x, its edge in y 0,
     * its dome up (up 1) or down (-1), deep high. kind: 0 a quahog (rounded, the beak forward of its
     * middle), 1 an oyster (long, ragged and uneven, the beak at its narrow end), 2 a soft-shell clam
     * (long and thin). shrink draws the edge in, for the inside of a thick shell.
     */
    private static Surface valve(int kind, float length, float high, float deep, float up, float shrink, int seed) {
        float beakX = kind == 0 ? -0.16f * length : kind == 1 ? -0.4f * length : -0.05f * length;
        float beakZ = kind == 1 ? 0.1f * high : 0.42f * high;
        return (t, s) -> {
            double a = 2 * Math.PI * s;
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            float ox = 0.5f * length * ca;
            float oz = 0.5f * high * sa;
            float tt = t * shrink;
            float f;
            if (kind == 0) {
                oz *= 1f + 0.07f * ca;
                if (sa > 0f) ox += (beakX - ox) * 0.8f * sa * sa * sa;
                f = (1f - tt * tt) * (0.78f + 0.22f * Math.min(1f, tt * 4f));
            } else if (kind == 1) {
                oz *= 0.3f + 0.7f * (1f + ca) / 2f;
                float ragged = 1f + 0.07f * (float) Math.sin(7 * a + seed) + 0.045f * (float) Math.sin(13 * a + 2 * seed);
                ox *= ragged;
                oz *= ragged;
                f = (1f - (float) Math.pow(tt, 1.6)) * (1f + 0.1f * (float) Math.sin(15 * tt + seed + 3 * a) * tt);
            } else {
                oz *= 1f - 0.1f * ca;
                f = 1f - tt * tt;
            }
            return new float[] {beakX + tt * (ox - beakX), up * deep * f, beakZ + tt * (oz - beakZ)};
        };
    }

    /** Where s falls in the shells' texture: outsides of a quahog (0), an oyster (1) and a steamer (2), a quahog's inside (3). */
    private static float shellColumn(int which, float s) {
        return (which + 0.05f + 0.9f * s) / 4f;
    }

    /** A closed clam or oyster lying on one valve (m: the middle of where its valves meet). */
    private static void bivalve(Builder b, float[] m, int kind, float length, float high, float deepUp, float deepDown, int rows, int seed) {
        for (float up : new float[] {1f, -1f}) {
            grid(b, m, valve(kind, length, high, up > 0 ? deepUp : deepDown, up, 1f, seed), rows, 12, true,
                shellColumn(kind, 0f), shellColumn(kind, 1f), 0.02f, 0.98f);
        }
    }

    /**
     * A quahog's half shell lying open, its inside up: the outside's dome on the ground at m, the
     * thick edge, and the inside, white with the purple round its edge that wampum is made from.
     */
    private static void halfShell(Builder b, float[] m, float length, float high, float deep, float thick, int rows, int columns, int seed) {
        float lift = deep * 0.94f;
        Surface outside = valve(0, length, high, deep, -1f, 1f, seed);
        Surface inside = valve(0, length, high, deep - thick, -1f, 0.94f, seed);
        Surface under = (t, s) -> {
            float[] p = outside.at(t, s);
            p[1] += lift;
            return p;
        };
        Surface over = (t, s) -> {
            float[] p = inside.at(t, s);
            p[1] += lift;
            return p;
        };
        grid(b, m, under, rows, columns, true, shellColumn(0, 0f), shellColumn(0, 1f), 0.02f, 0.98f);
        grid(b, m, over, rows, columns, true, shellColumn(3, 0f), shellColumn(3, 1f), 0.02f, 0.94f);
        grid(b, m, (t, s) -> {
            float[] o = under.at(1f, s);
            float[] i = over.at(1f, s);
            return new float[] {o[0] + (i[0] - o[0]) * t, o[1] + (i[1] - o[1]) * t, o[2] + (i[2] - o[2]) * t};
        }, 1, columns, true, shellColumn(3, 0f), shellColumn(3, 1f), 0.97f, 0.98f);
    }

    /**
     * Shellfish in the wooden bowl, as the Elders named them: hard clams (quahogs), oysters and
     * steamers, closed, with a quahog opened on top.
     */
    private static void shells(Builder b) {
        Random random = new Random(13);
        int[] kinds = {0, 1, 0, 2, 1, 0};
        for (int i = 0; i < kinds.length; i++) {
            boolean middle = i == kinds.length - 1;
            float angle = i * 1.2566f + 0.3f;
            float out = middle ? 0f : 0.066f;
            int kind = kinds[i];
            float length = kind == 0 ? 0.072f + 0.012f * random.nextFloat() : kind == 1 ? 0.1f : 0.078f;
            float high = kind == 0 ? length * 0.88f : kind == 1 ? length * 0.62f : length * 0.58f;
            float deepUp = kind == 0 ? length * 0.15f : kind == 1 ? high * 0.13f : high * 0.17f;
            float deepDown = kind == 1 ? high * 0.34f : deepUp;
            // Bowl's floor rises from 0.03 in its middle to 0.05 at 0.125 out; those round the side lean inward.
            float floor = 0.03f + 0.02f * out / 0.125f + (middle ? 0.024f : 0f);
            float[] m = translate(BOWL[0] + out * (float) Math.cos(angle), floor + deepDown * 0.94f, BOWL[2] + out * (float) Math.sin(angle));
            Matrix.rotateM(m, 0, random.nextFloat() * 360f, 0f, 1f, 0f);
            Matrix.rotateM(m, 0, (random.nextFloat() - 0.5f) * 24f, 1f, 0f, 0f);
            bivalve(b, m, kind, length, high, deepUp, deepDown, 4, random.nextInt(100));
        }
        float[] open = translate(BOWL[0] + 0.012f, 0.088f, BOWL[2] - 0.01f);
        Matrix.rotateM(open, 0, 200f, 0f, 1f, 0f);
        Matrix.rotateM(open, 0, 9f, 1f, 0f, 0f);
        halfShell(b, open, 0.08f, 0.071f, 0.02f, 0.0035f, 3, 12, 4);
    }

    /**
     * A quahog's half shell lying open on the board, its inside up: the purple round its inner edge
     * shows, its outside below grey and ringed.
     */
    private static void quahog(Builder b) {
        float[] m = translate(SHELL[0], WORK[1], SHELL[2]);
        Matrix.rotateM(m, 0, 35f, 0f, 1f, 0f);
        halfShell(b, m, 0.092f, 0.082f, 0.024f, 0.0045f, 5, 20, 7);
    }

    /**
     * A netted bag hanging on the wall over the bench, full and round at the bottom where the
     * clams in it weigh it down, drawn in to its drawstring at the top, its cord over a peg.
     */
    private static void netBag(Builder net, Builder shells, Builder cord) {
        float[] top = {-1.35f, 1.34f, -2.75f};
        float hang = 0.27f;
        float bottom = top[1] - hang;
        // Seven quahogs settled in the bottom of the bag, x, height above its bottom, z, tilt.
        float[][] clams = {
            {0.03f, 0.036f, 0.004f, 70f}, {-0.018f, 0.034f, 0.027f, -64f}, {-0.014f, 0.036f, -0.028f, 80f},
            {0.012f, 0.088f, 0.022f, 35f}, {-0.026f, 0.09f, -0.008f, -40f}, {0.02f, 0.094f, -0.026f, 55f},
            {-0.002f, 0.138f, 0.002f, 20f}};
        float round = 0.036f;
        Random random = new Random(29);
        for (float[] c : clams) {
            float[] at = translate(top[0] + c[0], bottom + c[1], top[2] + c[2]);
            Matrix.rotateM(at, 0, random.nextFloat() * 360f, 0f, 1f, 0f);
            Matrix.rotateM(at, 0, c[3], 1f, 0f, 0f);
            bivalve(shells, at, 0, 0.07f, 0.062f, 0.011f, 0.011f, 3, random.nextInt(100));
        }
        // The net drawn tight over them: round each height, it reaches out as far as the shells there
        // push it, a little less between them, then gathers up to the drawstring.
        float[] m = translate(top[0], bottom, top[2]);
        grid(net, m, (t, s) -> {
            double a = 2 * Math.PI * s;
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            float y = hang * t;
            float r = y < 0.17f ? 0.045f * (float) Math.sin(Math.PI / 2 * Math.min(1f, y / 0.05f))
                : 0.016f + 0.029f * (float) Math.pow(1f - (y - 0.17f) / (hang - 0.17f), 1.4);
            for (float[] c : clams) {
                float dy = y - c[1];
                float reach = round * round - dy * dy;
                if (reach <= 0f) continue;
                float along = c[0] * ca + c[2] * sa;
                float off = c[0] * c[0] + c[2] * c[2] - along * along;
                float d = reach - off;
                if (d > 0f) r = Math.max(r, along + (float) Math.sqrt(d) + 0.003f);
            }
            // Pulled from above, it hangs a little to the wall's side.
            float lean = 0.01f * (float) Math.sin(Math.PI * t);
            return new float[] {r * ca, y, r * sa + lean};
        }, 12, 16, true, 0f, 3f, 0f, 2.2f);
        // The drawstring round its neck, and the cord up to a peg.
        List<float[]> ring = new ArrayList<>();
        for (int k = 0; k <= 12; k++) {
            double a = 2 * Math.PI * k / 12;
            ring.add(new float[] {top[0] + 0.019f * (float) Math.cos(a), top[1] - 0.012f, top[2] + 0.019f * (float) Math.sin(a)});
        }
        tube(cord, ring, 0.004f, 4, 30f);
        List<float[]> loop = new ArrayList<>();
        for (int k = 0; k <= 10; k++) {
            double a = Math.PI * k / 10;
            loop.add(new float[] {top[0] + 0.02f * (float) Math.cos(a), top[1] + 0.11f * (float) Math.sin(a) - 0.008f, top[2] - 0.006f * (float) Math.sin(a)});
        }
        tube(cord, loop, 0.0035f, 4, 30f);
    }

    /** Bundles of herbs hung upside down to dry by the bed: sprigs tied at their stems, crossed, on strings to the frame. */
    private static void herbs(Builder b, Builder cord) {
        // In from the wall: their strings went out through it (its side is hardly 1.7 m up there).
        float[][] where = {{0.95f, 1.5f, -2.9f}, {-0.86f, 1.52f, -2.9f}};
        for (int w = 0; w < where.length; w++) {
            float[] at = where[w];
            float[] tie = {at[0], at[1] + 0.25f, at[2]};
            for (int k = 0; k < 4; k++) {
                float turn = k * (float) Math.PI / 4f + w * 0.4f;
                float[] low = {at[0] + 0.012f * (float) Math.cos(turn * 3), at[1] - 0.01f * (k % 2), at[2] + 0.012f * (float) Math.sin(turn * 3)};
                leaf(b, low, tie, 0.17f - 0.02f * (k % 2), 0.035f, turn, 0f);
            }
            List<float[]> string = new ArrayList<>();
            string.add(new float[] {tie[0], tie[1] - 0.012f, tie[2]});
            string.add(new float[] {tie[0], 1.81f, tie[2]});
            tube(cord, string, 0.0028f, 4, 30f);
        }
    }

    // ---- Shapes made from a function over a grid ----

    /** A surface's point for t and s, each from 0 to 1 (s round a closed one, where 0 and 1 meet). */
    private interface Surface {
        float[] at(float t, float s);
    }

    /** A surface's texture coordinates for t and s. */
    private interface Mapping {
        float[] uv(float t, float s);
    }

    /** A surface over rows by columns (see the other grid), its texture's u from u0 to u1 with s and v from v0 to v1 with t. */
    private static void grid(Builder b, float[] m, Surface f, int rows, int columns, boolean closed, float u0, float u1, float v0, float v1) {
        grid(b, m, f, rows, columns, closed, (t, s) -> new float[] {u0 + (u1 - u0) * s, v0 + (v1 - v0) * t});
    }

    /**
     * A surface over rows by columns: its points from f, moved by m (which only turns and moves);
     * each normal found from its neighbours; closed: s goes round, 1 meeting 0. Where its points
     * meet (a pole), the normal is taken a little way off.
     */
    private static void grid(Builder b, float[] m, Surface f, int rows, int columns, boolean closed, Mapping uv) {
        int first = b.count();
        for (int r = 0; r <= rows; r++) {
            float t = r / (float) rows;
            for (int c = 0; c <= columns; c++) {
                float s = c / (float) columns;
                float[] p = f.at(t, s);
                float[] n = gridNormal(f, t, s, closed);
                float[] tex = uv.uv(t, s);
                b.vertex(m, p[0], p[1], p[2], n[0], n[1], n[2], tex[0], tex[1]);
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int a = first + r * (columns + 1) + c;
                int d = a + columns + 1;
                b.triangle(a, a + 1, d);
                b.triangle(a + 1, d + 1, d);
            }
        }
    }

    private static float[] gridNormal(Surface f, float t, float s, boolean closed) {
        float e = 0.002f;
        float at = t;
        for (int tries = 0; tries < 12; tries++) {
            float s0 = closed ? s - e : Math.max(0f, s - e);
            float s1 = closed ? s + e : Math.min(1f, s + e);
            float[] ds = minus(f.at(at, s1), f.at(at, s0));
            float[] dt = minus(f.at(Math.min(1f, at + e), s), f.at(Math.max(0f, at - e), s));
            float[] n = cross(ds, dt);
            float across = (float) Math.sqrt(ds[0] * ds[0] + ds[1] * ds[1] + ds[2] * ds[2]);
            if (across > 1e-7f) return normalize(n[0], n[1], n[2]);
            at += t < 0.5f ? 0.01f : -0.01f;
        }
        return new float[] {0f, 1f, 0f};
    }

    private static float[] minus(float[] a, float[] b) {
        return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    // ---- Mesh building ----

    /** A growing mesh: interleaved position, normal and texture coordinates. */
    static final class Builder {
        private float[] data = new float[8 * 1024];
        private short[] index = new short[3 * 1024];
        private int vertices;
        private int indices;

        int count() {
            return vertices;
        }

        int vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if ((vertices + 1) * 8 > data.length) data = Arrays.copyOf(data, data.length * 2);
            int at = vertices * 8;
            data[at] = x;
            data[at + 1] = y;
            data[at + 2] = z;
            data[at + 3] = nx;
            data[at + 4] = ny;
            data[at + 5] = nz;
            data[at + 6] = u;
            data[at + 7] = v;
            return vertices++;
        }

        /** A vertex moved by m (its normal turned with it). */
        int vertex(float[] m, float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            float[] p = transform(m, new float[] {x, y, z});
            float[] n = normalize(m[0] * nx + m[4] * ny + m[8] * nz, m[1] * nx + m[5] * ny + m[9] * nz, m[2] * nx + m[6] * ny + m[10] * nz);
            return vertex(p[0], p[1], p[2], n[0], n[1], n[2], u, v);
        }

        void triangle(int a, int b, int c) {
            if (indices + 3 > index.length) index = Arrays.copyOf(index, index.length * 2);
            index[indices++] = (short) a;
            index[indices++] = (short) b;
            index[indices++] = (short) c;
        }

        ArGl.Mesh build() {
            return new ArGl.Mesh(Arrays.copyOf(data, vertices * 8), Arrays.copyOf(index, indices));
        }
    }

    /** A four-cornered patch a, b, c, d (in order round it) with each corner's texture coordinates. */
    private static void quad(Builder b, float[] a, float[] bb, float[] c, float[] d,
                             float ua, float va, float ub, float vb, float uc, float vc, float ud, float vd) {
        float[] n = normalize((bb[1] - a[1]) * (d[2] - a[2]) - (bb[2] - a[2]) * (d[1] - a[1]),
            (bb[2] - a[2]) * (d[0] - a[0]) - (bb[0] - a[0]) * (d[2] - a[2]),
            (bb[0] - a[0]) * (d[1] - a[1]) - (bb[1] - a[1]) * (d[0] - a[0]));
        int i0 = b.vertex(a[0], a[1], a[2], n[0], n[1], n[2], ua, va);
        int i1 = b.vertex(bb[0], bb[1], bb[2], n[0], n[1], n[2], ub, vb);
        int i2 = b.vertex(c[0], c[1], c[2], n[0], n[1], n[2], uc, vc);
        int i3 = b.vertex(d[0], d[1], d[2], n[0], n[1], n[2], ud, vd);
        b.triangle(i0, i1, i2);
        b.triangle(i0, i2, i3);
    }

    /**
     * A surface of revolution about m's Y through the profile's (y, radius)
     * points, each step its own band so edges stay sharp. u runs round it from
     * u0 to u1 and v along the profile, vPerMetre.
     */
    private static void lathe(Builder b, float[] m, float[][] profile, int segments, float u0, float u1, float vPerMetre) {
        float along = 0f;
        for (int k = 0; k < profile.length - 1; k++) {
            float y0 = profile[k][0];
            float r0 = profile[k][1];
            float y1 = profile[k + 1][0];
            float r1 = profile[k + 1][1];
            float dy = y1 - y0;
            float dr = r1 - r0;
            float length = (float) Math.hypot(dy, dr);
            float out = length < 1e-9f ? 0f : dy / length;
            float up = length < 1e-9f ? 1f : -dr / length;
            int first = b.count();
            for (int i = 0; i <= segments; i++) {
                double angle = 2 * Math.PI * i / segments;
                float cx = (float) Math.cos(angle);
                float cz = (float) Math.sin(angle);
                float u = u0 + (u1 - u0) * i / segments;
                b.vertex(m, cx * r0, y0, cz * r0, cx * out, up, cz * out, u, along * vPerMetre);
                b.vertex(m, cx * r1, y1, cz * r1, cx * out, up, cz * out, u, (along + length) * vPerMetre);
            }
            for (int i = 0; i < segments; i++) {
                int a = first + i * 2;
                b.triangle(a, a + 1, a + 2);
                b.triangle(a + 1, a + 3, a + 2);
            }
            along += length;
        }
    }

    /** A round pole along the path, its rings kept from twisting as it bends. */
    private static void tube(Builder b, List<float[]> path, float radius, int sides, float vPerMetre) {
        float[] side = null;
        float along = 0f;
        int first = b.count();
        for (int i = 0; i < path.size(); i++) {
            float[] p = path.get(i);
            float[] prev = path.get(Math.max(0, i - 1));
            float[] next = path.get(Math.min(path.size() - 1, i + 1));
            float[] tangent = normalize(next[0] - prev[0], next[1] - prev[1], next[2] - prev[2]);
            if (side == null) {
                float[] reference = Math.abs(tangent[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
                side = normalize(tangent[1] * reference[2] - tangent[2] * reference[1], tangent[2] * reference[0] - tangent[0] * reference[2],
                    tangent[0] * reference[1] - tangent[1] * reference[0]);
            } else {
                float d = side[0] * tangent[0] + side[1] * tangent[1] + side[2] * tangent[2];
                side = normalize(side[0] - tangent[0] * d, side[1] - tangent[1] * d, side[2] - tangent[2] * d);
            }
            float[] other = {tangent[1] * side[2] - tangent[2] * side[1], tangent[2] * side[0] - tangent[0] * side[2], tangent[0] * side[1] - tangent[1] * side[0]};
            if (i > 0) along += distance(p, prev);
            for (int k = 0; k <= sides; k++) {
                double angle = 2 * Math.PI * k / sides;
                float c = (float) Math.cos(angle);
                float s = (float) Math.sin(angle);
                float nx = side[0] * c + other[0] * s;
                float ny = side[1] * c + other[1] * s;
                float nz = side[2] * c + other[2] * s;
                b.vertex(p[0] + nx * radius, p[1] + ny * radius, p[2] + nz * radius, nx, ny, nz, k / (float) sides, along * vPerMetre);
            }
        }
        for (int i = 0; i < path.size() - 1; i++) {
            for (int k = 0; k < sides; k++) {
                int a = first + i * (sides + 1) + k;
                int c = a + sides + 1;
                b.triangle(a, c, a + 1);
                b.triangle(c, c + 1, a + 1);
            }
        }
    }

    /** A flat oval facing up, its texture laid across it (perMetre: repeats a metre; 0: once across). */
    private static void disc(Builder b, float[] m, float rx, float rz, int segments, float perMetre) {
        int centre = b.vertex(m, 0f, 0f, 0f, 0f, 1f, 0f, perMetre > 0 ? 0f : 0.5f, perMetre > 0 ? 0f : 0.5f);
        int first = b.count();
        for (int i = 0; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            float x = rx * (float) Math.cos(angle);
            float z = rz * (float) Math.sin(angle);
            float u = perMetre > 0 ? x * perMetre : 0.5f + 0.5f * (float) Math.cos(angle);
            float v = perMetre > 0 ? z * perMetre : 0.5f + 0.5f * (float) Math.sin(angle);
            b.vertex(m, x, 0f, z, 0f, 1f, 0f, u, v);
        }
        for (int i = 0; i < segments; i++) b.triangle(centre, first + i + 1, first + i);
    }

    /** An axis-aligned box from (x0, y0, z0) to (x1, y1, z1), its texture perMetre on every face. */
    private static void box(Builder b, float x0, float y0, float z0, float x1, float y1, float z1, float perMetre) {
        float[][][] faces = {
            {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}},
            {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}},
            {{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}},
            {{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}},
            {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}},
        };
        for (float[][] f : faces) {
            float w = distance(f[0], f[1]) * perMetre;
            float h = distance(f[1], f[2]) * perMetre;
            quad(b, f[0], f[1], f[2], f[3], 0f, 0f, w, 0f, w, h, 0f, h);
        }
    }

    private static float[] translate(float x, float y, float z) {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, x, y, z);
        return m;
    }

    /** A frame at start whose Y runs along axis. */
    private static float[] alongY(float[] start, float[] axis) {
        float[] y = normalize(axis[0], axis[1], axis[2]);
        float[] reference = Math.abs(y[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
        float[] x = normalize(y[1] * reference[2] - y[2] * reference[1], y[2] * reference[0] - y[0] * reference[2], y[0] * reference[1] - y[1] * reference[0]);
        float[] z = {x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]};
        return new float[] {x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f, start[0], start[1], start[2], 1f};
    }

    private static float[] transform(float[] m, float[] p) {
        return new float[] {
            m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12],
            m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13],
            m[2] * p[0] + m[6] * p[1] + m[10] * p[2] + m[14]};
    }

    private static float distance(float[] a, float[] b) {
        float dx = a[0] - b[0];
        float dy = a[1] - b[1];
        float dz = a[2] - b[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-9f ? new float[] {0f, 1f, 0f} : new float[] {x / length, y / length, z / length};
    }

    // ---- Textures ----

    /** One of the wigwam's textures (textures()), drawn. */
    static Bitmap texture(String key) {
        if (key.startsWith("wig:label:")) {
            String name = key.substring("wig:label:".length());
            for (Label label : LABELS) if (label.key.equals(name)) return label(label);
        }
        if (key.startsWith("wig:flame")) return flame(key.charAt(key.length() - 1) - '0');
        switch (key) {
            case "wig:thatch":
                return ArThatch.grass();
            case "wig:pole":
                return poleBark();
            case "wig:inner":
                return inner();
            case "wig:floor":
                return floor();
            case "wig:stone":
                return stone();
            case "wig:char":
                return charred();
            case "wig:wood":
                return wood();
            case "wig:endgrain":
                return endGrain();
            case "wig:mat":
                return mat();
            case "wig:fur":
                return fur();
            case "wig:coil":
                return coil();
            case "wig:feather":
                return feather();
            case "wig:fibre":
                return fibre();
            case "wig:net":
                return net();
            case "wig:cord":
                return cord();
            case "wig:door":
                return doorHide();
            case "wig:contact":
                return contact();
            case "wig:sky":
                return sky(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY));
            case "wig:corn":
                return cornTexture();
            case "wig:husk":
                return husk();
            case "wig:iron":
                return iron();
            case "wig:whitebead":
                return bead(Color.rgb(234, 230, 216), Color.rgb(198, 192, 178), 61);
            case "wig:purplebead":
                return bead(Color.rgb(86, 50, 98), Color.rgb(156, 118, 168), 62);
            case "wig:sinew":
                return sinewTexture();
            case "wig:bubble":
                return bubble();
            case "wig:mush":
                return mush();
            case "wig:basket":
                return basket();
            case "wig:beans":
                return beans();
            case "wig:squash":
                return squashTexture();
            case "wig:gourd":
                return gourdTexture();
            case "wig:shell":
                return shell();
            case "wig:herb":
                return herb();
            case "wig:ember":
                return ember();
            case "wig:ash":
                return ash();
            case "wig:doorglow":
                return doorGlow();
            case "wig:doorspill":
                return doorSpill(255, 172, 84);
            default:
                return smoke();
        }
    }

    private static Paint paint() {
        return new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    private static int vary(Random random, int color, int amount) {
        int d = random.nextInt(amount * 2 + 1) - amount;
        return Color.rgb(clamp(Color.red(color) + d), clamp(Color.green(color) + d), clamp(Color.blue(color) + d));
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    /** Speckle: small dots of light and dark over the whole picture. */
    static void speckle(Canvas canvas, Random random, int width, int height, int count, int alpha, float size) {
        Paint p = paint();
        for (int i = 0; i < count; i++) {
            p.setColor(random.nextBoolean() ? Color.argb(alpha, 255, 255, 255) : Color.argb(alpha, 0, 0, 0));
            canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height, size * (0.4f + random.nextFloat()), p);
        }
    }

    /** Soft blotches of lighter and darker over the picture. */
    static void mottle(Canvas canvas, Random random, int width, int height, int count, int alpha, float size) {
        Paint p = paint();
        for (int i = 0; i < count; i++) {
            float x = random.nextFloat() * width;
            float y = random.nextFloat() * height;
            float r = size * (0.5f + random.nextFloat());
            int tint = random.nextBoolean() ? Color.argb(alpha, 255, 250, 240) : Color.argb(alpha, 0, 0, 0);
            p.setShader(new RadialGradient(x, y, r, tint, tint & 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, p);
        }
    }

    /** Sapling bark for poles (128 round by 512 along a metre): grey-brown, with pale lenticels across. */
    private static Bitmap poleBark() {
        int width = 128;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(2);
        canvas.drawColor(Color.rgb(98, 84, 70));
        mottle(canvas, random, width, height, 30, 30, 30f);
        Paint p = paint();
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 26; i++) {
            float x = random.nextFloat() * width;
            p.setStrokeWidth(1f + random.nextFloat() * 1.5f);
            p.setColor(Color.argb(40 + random.nextInt(50), 44, 36, 28));
            canvas.drawLine(x, 0, x + (random.nextFloat() - 0.5f) * 6f, height, p);
        }
        p.setStrokeWidth(2f);
        for (int i = 0; i < 120; i++) {
            float x = random.nextFloat() * width;
            float y = random.nextFloat() * height;
            p.setColor(Color.argb(90, 196, 184, 160));
            canvas.drawLine(x, y, x + 4f + random.nextFloat() * 6f, y, p);
        }
        return bitmap;
    }

    /**
     * Four kinds of hung mat side by side (1024 by 1024; each a quarter across,
     * about a metre of wall, from the hole down to the floor): pale straw reeds,
     * greener new cattail, darker old mats, and greyer ones with dyed stripes.
     * Each is in tiers of its own heights, the reeds upright and twined across in
     * rows, uneven in colour and width, frayed at the tiers' edges; smoke
     * darkens them up towards the hole, and they are grubby near the floor.
     */
    private static Bitmap inner() {
        int width = 1024;
        int height = 1024;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        int[] reeds = {Color.rgb(194, 172, 126), Color.rgb(180, 168, 118), Color.rgb(168, 146, 104), Color.rgb(184, 170, 136)};
        for (int variant = 0; variant < 4; variant++) {
            canvas.save();
            canvas.translate(variant * 256, 0);
            canvas.clipRect(0, 0, 256, height);
            matStrip(canvas, 256, height, reeds[variant], new Random(3 + variant * 37), variant == 3 || variant == 1);
            canvas.restore();
        }
        return bitmap;
    }

    private static void matStrip(Canvas canvas, int width, int height, int reed, Random random, boolean dyed) {
        canvas.drawColor(reed);
        Paint p = paint();
        int[] dyes = {Color.rgb(132, 62, 48), Color.rgb(92, 58, 76), Color.rgb(70, 50, 38)};
        float top = random.nextFloat() * 60f;
        int tier = 0;
        while (top < height) {
            float bottom = Math.min(height, top + 150 + random.nextInt(110));
            int tierTone = vary(random, reed, 12);
            int dye = dyes[random.nextInt(dyes.length)];
            boolean striped = dyed && top > height * 0.45f && random.nextBoolean();
            // The reeds: upright, of uneven width and colour.
            float x = 0;
            int count = 0;
            while (x < width) {
                float w = 2f + random.nextFloat() * 3f;
                int tone = vary(random, tierTone, 18);
                if (striped && (count % 23 == 3 || count % 23 == 4 || count % 23 == 9)) tone = vary(random, dye, 10);
                p.setColor(tone);
                canvas.drawRect(x, top, x + w, bottom, p);
                p.setColor(Color.argb(45, 50, 36, 20));
                canvas.drawRect(x + w - 0.8f, top, x + w, bottom, p);
                x += w;
                count++;
            }
            // Twined across in rows, not quite level.
            Paint twine = paint();
            twine.setStrokeWidth(2f + random.nextFloat());
            float rowGap = 34 + random.nextInt(22);
            for (float y = top + 14 + random.nextFloat() * 10; y < bottom - 8; y += rowGap) {
                float lean = (random.nextFloat() - 0.5f) * 6f;
                for (int tx = 0; tx < width; tx += 6) {
                    twine.setColor(vary(random, Color.rgb(112, 88, 56), 12));
                    float yy = y + lean * tx / width;
                    canvas.drawLine(tx, yy + ((tx / 6) % 2) * 2.4f, tx + 6, yy + (((tx / 6) + 1) % 2) * 2.4f, twine);
                }
            }
            // The tier below tucked under this one, and this one's frayed edge.
            p.setShader(new LinearGradient(0, top, 0, top + 16, Color.argb(130, 36, 26, 14), Color.argb(0, 36, 26, 14), Shader.TileMode.CLAMP));
            canvas.drawRect(0, top, width, top + 16, p);
            p.setShader(null);
            Paint fray = paint();
            fray.setStrokeWidth(1.6f);
            for (int tx = 0; tx < width; tx += 3) {
                fray.setColor(vary(random, tierTone, 20));
                canvas.drawLine(tx, bottom - 2, tx + (random.nextFloat() - 0.5f) * 3f, bottom + 2 + random.nextFloat() * 7f, fray);
            }
            if (bottom >= height) break;
            top = bottom - 6;
            tier++;
        }
        mottle(canvas, random, width, height, 30, 22, 40f);
        // Smoke: darkening up towards the hole, patchy, black round it.
        p.setShader(new LinearGradient(0, 0, 0, height * 0.5f,
            new int[] {Color.argb(240, 16, 12, 10), Color.argb(100, 30, 22, 16), Color.argb(0, 30, 22, 16)}, new float[] {0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height * 0.5f, p);
        p.setShader(null);
        for (int i = 0; i < 10; i++) {
            float sx = random.nextFloat() * width;
            float sy = random.nextFloat() * height * 0.55f;
            float r = 16f + random.nextFloat() * 40f;
            p.setShader(new RadialGradient(sx, sy, r, Color.argb(70, 10, 8, 6), Color.argb(0, 10, 8, 6), Shader.TileMode.CLAMP));
            canvas.drawCircle(sx, sy, r, p);
        }
        p.setShader(null);
        // Grubby towards the floor.
        p.setShader(new LinearGradient(0, height * 0.88f, 0, height, Color.argb(0, 60, 44, 30), Color.argb(120, 60, 44, 30), Shader.TileMode.CLAMP));
        canvas.drawRect(0, height * 0.88f, width, height, p);
        p.setShader(null);
    }

    /** Packed earth (512, a little under two metres a side): smooth, grey-brown, faintly gritty, a few small stones. */
    private static Bitmap floor() {
        int size = 512;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(4);
        canvas.drawColor(Color.rgb(124, 114, 102));
        mottle(canvas, random, size, size, 70, 26, 60f);
        speckle(canvas, random, size, size, 1400, 26, 0.9f);
        Paint p = paint();
        for (int i = 0; i < 40; i++) {
            p.setColor(vary(random, Color.rgb(140, 132, 120), 18));
            float x = random.nextFloat() * size;
            float y = random.nextFloat() * size;
            float r = 1.5f + random.nextFloat() * 3f;
            canvas.drawOval(new RectF(x - r, y - r * 0.7f, x + r, y + r * 0.7f), p);
        }
        // Scuffs where feet go.
        p.setStrokeWidth(10f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setMaskFilter(new BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL));
        for (int i = 0; i < 14; i++) {
            p.setColor(Color.argb(30, 60, 50, 40));
            float x = random.nextFloat() * size;
            float y = random.nextFloat() * size;
            canvas.drawLine(x, y, x + (random.nextFloat() - 0.5f) * 60f, y + (random.nextFloat() - 0.5f) * 60f, p);
        }
        return bitmap;
    }

    /** Old, peeled wood (256 by 512): grey-brown with its grain running along. */
    private static Bitmap wood() {
        int width = 256;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(7);
        canvas.drawColor(Color.rgb(132, 108, 82));
        Paint p = paint();
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 80; i++) {
            float x = random.nextFloat() * width;
            p.setStrokeWidth(0.8f + random.nextFloat() * 2.4f);
            p.setColor(random.nextFloat() < 0.6f ? Color.argb(30 + random.nextInt(50), 60, 42, 26) : Color.argb(20 + random.nextInt(30), 220, 200, 170));
            Path grain = new Path();
            grain.moveTo(x, 0);
            for (int y = 32; y <= height; y += 32) grain.lineTo(x + (float) Math.sin(y * 0.02 + i) * 3f, y);
            canvas.drawPath(grain, p);
        }
        mottle(canvas, new Random(8), width, height, 20, 22, 50f);
        return bitmap;
    }

    /** A cut log's end (256): rings, cracks out from the middle, and the bark round its edge. */
    private static Bitmap endGrain() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(9);
        float c = size / 2f;
        Paint p = paint();
        p.setColor(Color.rgb(84, 70, 58));
        canvas.drawCircle(c, c, c, p);
        p.setColor(Color.rgb(176, 146, 104));
        canvas.drawCircle(c, c, c - 9, p);
        p.setStyle(Paint.Style.STROKE);
        for (float r = 4; r < c - 10; r += 3 + random.nextFloat() * 4) {
            p.setStrokeWidth(1f + random.nextFloat());
            p.setColor(Color.argb(70 + random.nextInt(60), 110, 80, 50));
            canvas.drawOval(new RectF(c - r + 1, c - r, c + r, c + r - 1), p);
        }
        p.setStrokeWidth(1.2f);
        p.setColor(Color.argb(110, 60, 42, 28));
        for (int i = 0; i < 4; i++) {
            double a = random.nextFloat() * Math.PI * 2;
            float l = 30 + random.nextFloat() * 70;
            canvas.drawLine(c, c, c + l * (float) Math.cos(a), c + l * (float) Math.sin(a), p);
        }
        return bitmap;
    }

    /** A plaited mat (512, about 80 cm a side): strips over and under. */
    private static Bitmap mat() {
        int size = 512;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(10);
        int strip = 16;
        Paint p = paint();
        for (int y = 0; y < size; y += strip) {
            for (int x = 0; x < size; x += strip) {
                boolean across = ((x + y) / strip) % 2 == 0;
                int tone = vary(random, across ? Color.rgb(178, 152, 102) : Color.rgb(166, 140, 92), 14);
                p.setShader(across
                    ? new LinearGradient(0, y, 0, y + strip, tone, shade(tone, 0.88f), Shader.TileMode.CLAMP)
                    : new LinearGradient(x, 0, x + strip, 0, tone, shade(tone, 0.88f), Shader.TileMode.CLAMP));
                canvas.drawRect(x, y, x + strip, y + strip, p);
            }
        }
        p.setShader(null);
        mottle(canvas, random, size, size, 40, 26, 50f);
        // Worn darker in places, and a few frayed strips.
        Paint fray = paint();
        fray.setStrokeWidth(1.5f);
        for (int i = 0; i < 80; i++) {
            fray.setColor(Color.argb(90, 110, 90, 56));
            float x = random.nextFloat() * size;
            float y = random.nextFloat() * size;
            canvas.drawLine(x, y, x + (random.nextFloat() - 0.5f) * 14f, y + (random.nextFloat() - 0.5f) * 14f, fray);
        }
        return bitmap;
    }

    private static int shade(int color, float factor) {
        return Color.rgb(clamp(Math.round(Color.red(color) * factor)), clamp(Math.round(Color.green(color) * factor)), clamp(Math.round(Color.blue(color) * factor)));
    }

    /**
     * Four furs side by side (1024 by 512; each a quarter across, from where it
     * lies against the wall at the top to where it hangs at the bottom), their
     * outlines cut out: brown deer, grey-brown winter deer, pale, and dark. Hair
     * lies down the hide, paler at its belly edges, a darker line down its back;
     * two legs dangle at the hanging end.
     */
    private static Bitmap fur() {
        int width = 1024;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(12);
        int[] coats = {Color.rgb(150, 104, 66), Color.rgb(126, 110, 94), Color.rgb(212, 196, 170), Color.rgb(88, 66, 48)};
        for (int h = 0; h < 4; h++) {
            float x0 = h * 256f;
            Path outline = new Path();
            outline.moveTo(x0 + 14, 10);
            for (int x = 14; x <= 242; x += 20) outline.lineTo(x0 + x, 4 + random.nextFloat() * 14);
            outline.lineTo(x0 + 246, 60);
            for (int y = 60; y <= 420; y += 30) outline.lineTo(x0 + 240 + random.nextFloat() * 12, y);
            // A leg, then the edge between the legs, then the other leg.
            outline.lineTo(x0 + 236, 500);
            outline.lineTo(x0 + 204, 508);
            outline.lineTo(x0 + 196, 440);
            for (int x = 190; x >= 66; x -= 18) outline.lineTo(x0 + x, 430 + random.nextFloat() * 22);
            outline.lineTo(x0 + 60, 440);
            outline.lineTo(x0 + 52, 506);
            outline.lineTo(x0 + 20, 500);
            for (int y = 420; y >= 60; y -= 30) outline.lineTo(x0 + 4 + random.nextFloat() * 12, y);
            outline.close();
            canvas.save();
            canvas.clipPath(outline);
            int coat = coats[h];
            canvas.drawColor(coat);
            Paint p = paint();
            p.setShader(new LinearGradient(x0, 0, x0 + 256, 0,
                new int[] {shade(coat, 1.25f), coat, shade(coat, 0.78f), coat, shade(coat, 1.25f)}, new float[] {0f, 0.3f, 0.5f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(x0, 0, x0 + 256, height, p);
            p.setShader(null);
            p.setStrokeWidth(1.5f);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 5200; i++) {
                float x = x0 + random.nextFloat() * 256;
                float y = random.nextFloat() * height;
                p.setColor(random.nextBoolean() ? Color.argb(80, Math.max(0, Color.red(coat) - 60), Math.max(0, Color.green(coat) - 60), Math.max(0, Color.blue(coat) - 60))
                    : Color.argb(70, Math.min(255, Color.red(coat) + 60), Math.min(255, Color.green(coat) + 60), Math.min(255, Color.blue(coat) + 60)));
                float lean = (x - x0 - 128) / 128f * 3f;
                canvas.drawLine(x, y, x + lean, y + 6f + random.nextFloat() * 6f, p);
            }
            canvas.restore();
            Paint edge = paint();
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(5f);
            edge.setColor(Color.argb(150, Math.min(255, Color.red(coat) + 40), Math.min(255, Color.green(coat) + 36), Math.min(255, Color.blue(coat) + 30)));
            canvas.drawPath(outline, edge);
        }
        return bitmap;
    }

    /** Coiled grass basketry (256, repeating): round coils stacked up, sewn over at intervals. */
    private static Bitmap coil() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(26);
        Paint p = paint();
        int row = 8;
        for (int y = 0; y < size; y += row) {
            int tone = vary(random, (y / row) % 9 == 4 ? Color.rgb(128, 92, 52) : Color.rgb(204, 180, 124), 10);
            p.setShader(new LinearGradient(0, y, 0, y + row, new int[] {shade(tone, 0.7f), shade(tone, 1.12f), shade(tone, 0.72f)}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, y, size, y + row, p);
        }
        p.setShader(null);
        p.setStrokeWidth(2.2f);
        for (int y = 0; y < size; y += row) {
            for (int x = (y / row) % 2 * 8; x < size; x += 16) {
                p.setColor(Color.argb(170, 150, 120, 74));
                canvas.drawLine(x, y + 1, x + 4, y + row - 1, p);
            }
        }
        return bitmap;
    }

    /** A turkey feather (128 by 512, quill at the top): barred brown and pale, its tip rounded. */
    private static Bitmap feather() {
        int width = 128;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(27);
        Path shape = new Path();
        shape.moveTo(width / 2f - 4, 0);
        shape.cubicTo(width * 0.2f, height * 0.25f, 6, height * 0.75f, width / 2f, height - 4);
        shape.cubicTo(width - 6, height * 0.75f, width * 0.8f, height * 0.25f, width / 2f + 4, 0);
        shape.close();
        canvas.save();
        canvas.clipPath(shape);
        canvas.drawColor(Color.rgb(70, 50, 34));
        Paint p = paint();
        p.setStrokeWidth(2.2f);
        for (float y = -60; y < height; y += 3f) {
            boolean bar = ((int) ((y + 30) / 34)) % 2 == 0;
            int tone = bar ? vary(random, Color.rgb(230, 220, 200), 12) : vary(random, Color.rgb(74, 54, 36), 10);
            p.setColor(tone);
            canvas.drawLine(width / 2f, y, 0, y + 50, p);
            canvas.drawLine(width / 2f, y, width, y + 50, p);
        }
        canvas.restore();
        p.setColor(Color.rgb(226, 214, 186));
        p.setStrokeWidth(3f);
        canvas.drawLine(width / 2f, 0, width / 2f, height * 0.95f, p);
        return bitmap;
    }

    /** Bundled plant fibre (256 by 512): long pale strands, ragged at their ends, gaps between. */
    private static Bitmap fibre() {
        int width = 256;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(28);
        Paint p = paint();
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 420; i++) {
            float x = random.nextFloat() * width;
            p.setStrokeWidth(2.5f + random.nextFloat() * 3.5f);
            p.setColor(vary(random, Color.rgb(212, 196, 150), 22));
            float end = height * (0.75f + 0.25f * random.nextFloat());
            canvas.drawLine(width / 2f + (x - width / 2f) * 0.3f, 0, x, end, p);
        }
        // The tie near the top.
        p.setStrokeWidth(10f);
        p.setColor(Color.rgb(120, 92, 56));
        canvas.drawLine(width * 0.3f, 30, width * 0.7f, 30, p);
        return bitmap;
    }

    /** Netting (256, repeating): knotted twine in diamonds, open between. */
    private static Bitmap net() {
        // Thin twine knotted into diamond meshes (64 a mesh here, about 4 cm on the bag), the shells showing through.
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(31);
        Paint p = paint();
        p.setStrokeCap(Paint.Cap.ROUND);
        int cell = 64;
        for (int k = -size; k < 2 * size; k += cell) {
            for (int side = 0; side < 2; side++) {
                p.setStrokeWidth(4.2f);
                p.setColor(Color.rgb(150, 122, 80));
                if (side == 0) canvas.drawLine(k, 0, k + size, size, p);
                else canvas.drawLine(k, size, k + size, 0, p);
                p.setStrokeWidth(1.6f);
                p.setColor(Color.rgb(190, 162, 114));
                if (side == 0) canvas.drawLine(k - 0.8f, 0, k + size - 0.8f, size, p);
                else canvas.drawLine(k - 0.8f, size, k + size - 0.8f, 0, p);
            }
        }
        for (int x = 0; x <= size; x += cell) {
            for (int y = 0; y <= size; y += cell) {
                for (float[] at : new float[][] {{x, y}, {x + cell / 2f, y + cell / 2f}}) {
                    p.setColor(vary(random, Color.rgb(128, 100, 62), 10));
                    canvas.drawOval(new RectF(at[0] - 5f, at[1] - 4f, at[0] + 5f, at[1] + 4f), p);
                    p.setColor(Color.argb(150, 196, 168, 120));
                    canvas.drawCircle(at[0] - 1.5f, at[1] - 1.5f, 1.6f, p);
                }
            }
        }
        return bitmap;
    }

    /** Twisted cord (128, repeating along it): two plies winding round. */
    private static Bitmap cord() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(170, 140, 92));
        Paint p = paint();
        p.setStrokeWidth(10f);
        for (int k = -size; k < 2 * size; k += 24) {
            p.setColor(Color.rgb(132, 104, 64));
            canvas.drawLine(k, 0, k + size, size, p);
        }
        return bitmap;
    }

    /**
     * A flap of the hide door (256 by 512, from its outer edge to the middle and
     * from the lintel down): two skins sewn together, darker at the top with
     * smoke and where hands push it, its bottom edge ragged.
     */
    private static Bitmap doorHide() {
        int width = 256;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(29);
        Path shape = new Path();
        shape.moveTo(0, 0);
        shape.lineTo(width, 0);
        for (int y = 0; y <= height - 40; y += 40) shape.lineTo(width - random.nextFloat() * 6, y);
        for (int x = width; x >= 0; x -= 16) shape.lineTo(x, height - 30 + random.nextFloat() * 28);
        shape.close();
        canvas.clipPath(shape);
        canvas.drawColor(Color.rgb(132, 94, 62));
        mottle(canvas, random, width, height, 50, 16, 28f);
        Paint p = paint();
        p.setStrokeWidth(1.3f);
        for (int i = 0; i < 4200; i++) {
            p.setColor(random.nextBoolean() ? Color.argb(55, 60, 40, 24) : Color.argb(45, 214, 184, 146));
            float x = random.nextFloat() * width;
            float y = random.nextFloat() * height;
            canvas.drawLine(x, y, x + (random.nextFloat() - 0.5f) * 8f, y + random.nextFloat() * 6f, p);
        }
        // The seam between the two skins, sewn with sinew.
        float seam = height * 0.52f;
        p.setStrokeWidth(3f);
        p.setColor(Color.argb(170, 70, 46, 26));
        canvas.drawLine(0, seam, width, seam + 8, p);
        for (int x = 4; x < width; x += 12) canvas.drawLine(x, seam - 6, x + 3, seam + 8, p);
        // Smoke at the top, and the middle edge darkened by hands.
        p.setShader(new LinearGradient(0, 0, 0, height * 0.3f, Color.argb(130, 30, 22, 14), Color.argb(0, 30, 22, 14), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, p);
        p.setShader(new LinearGradient(width * 0.75f, 0, width, 0, Color.argb(0, 50, 34, 20), Color.argb(90, 50, 34, 20), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, p);
        p.setShader(null);
        return bitmap;
    }

    // The sky seen through the smoke hole from inside: this high over the floor and this wide (metres).
    private static final float SKY_HEIGHT = 9f;
    private static final float SKY_ACROSS = 30f;

    /** The sky at this hour, straight up: blue with thin cloud by day, a dusk, or stars. */
    private static Bitmap sky(int hour) {
        boolean night = hour < 6 || hour >= 18;
        // Stars are small: twice as fine a picture for them.
        Bitmap bitmap = Bitmap.createBitmap(night ? 1024 : 512, night ? 1024 : 512, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        if (night) canvas.scale(2f, 2f);
        Random random = new Random(hour);
        boolean dusk = hour == 6 || hour == 17;
        canvas.drawColor(night ? Color.rgb(12, 17, 34) : dusk ? Color.rgb(96, 108, 148) : Color.rgb(126, 168, 212));
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Thin cloud: many faint soft puffs strung out along the wind.
        for (int i = 0; i < 26; i++) {
            float x = random.nextFloat() * 512;
            float y = random.nextFloat() * 512;
            for (int k = 0; k < 9; k++) {
                float at = x + (k - 4) * 15 + 10 * (float) random.nextGaussian();
                float down = y + (k - 4) * 4 + 8 * (float) random.nextGaussian();
                float radius = 16 + 26 * random.nextFloat();
                int alpha = night ? 9 : 22;
                int tone = night ? Color.argb(alpha, 70, 80, 110) : dusk ? Color.argb(alpha, 240, 190, 170) : Color.argb(alpha, 255, 255, 255);
                p.setShader(new RadialGradient(at, down, radius, tone, tone & 0x00ffffff, Shader.TileMode.CLAMP));
                canvas.drawCircle(at, down, radius, p);
            }
        }
        p.setShader(null);
        for (int i = 0; night && i < 1500; i++) {
            float bright = (float) Math.pow(random.nextFloat(), 5);
            p.setColor(Color.argb(70 + Math.round(185 * bright), 235, 238, 255));
            canvas.drawCircle(random.nextFloat() * 512, random.nextFloat() * 512, 0.25f + 0.45f * bright, p);
        }
        return bitmap;
    }

    /** The wigwam's foot on the ground (256): clear inside, dark where the walls stand, fading out. */
    private static Bitmap contact() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint p = paint();
        float wall = RX / (RX + CONTACT_REACH);
        p.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
            new int[] {Color.argb(0, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(40, 0, 0, 0), Color.argb(200, 0, 0, 0), Color.argb(90, 0, 0, 0), Color.argb(0, 0, 0, 0)},
            new float[] {0f, wall - 0.12f, wall - 0.04f, wall, wall + 0.06f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, p);
        return bitmap;
    }

    /**
     * Four ears' kernels side by side (512 by 256; each a quarter across, round
     * one ear, butt at the top): flint corn's reds, yellows, whites and blues.
     */
    private static Bitmap cornTexture() {
        int width = 512;
        int height = 256;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(14);
        int[][] palettes = {
            {Color.rgb(156, 30, 30), Color.rgb(232, 163, 58), Color.rgb(46, 42, 74), Color.rgb(240, 214, 140)},
            {Color.rgb(150, 24, 26), Color.rgb(170, 40, 36), Color.rgb(120, 20, 24), Color.rgb(196, 70, 50)},
            {Color.rgb(236, 178, 62), Color.rgb(242, 206, 110), Color.rgb(226, 150, 50), Color.rgb(160, 34, 30)},
            {Color.rgb(46, 40, 76), Color.rgb(90, 36, 70), Color.rgb(236, 230, 210), Color.rgb(60, 50, 90)},
        };
        canvas.drawColor(Color.rgb(210, 190, 150));
        Paint p = paint();
        int columns = 12;
        int rows = 30;
        for (int e = 0; e < 4; e++) {
            float cw = 128f / columns;
            for (int r = 0; r < rows; r++) {
                float y0 = 6 + r * (height - 12f) / rows;
                float rh = (height - 12f) / rows;
                for (int c = 0; c < columns; c++) {
                    float x0 = e * 128 + c * cw;
                    int[] palette = palettes[e];
                    int color = vary(random, palette[random.nextInt(palette.length)], 12);
                    p.setShader(new RadialGradient(x0 + cw * 0.4f, y0 + rh * 0.35f, cw * 0.8f, shade(color, 1.25f), color, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(new RectF(x0 + 0.8f, y0 + 0.6f, x0 + cw - 0.8f, y0 + rh - 0.6f), 3f, 3f, p);
                }
            }
        }
        p.setShader(null);
        return bitmap;
    }

    /** A dry husk leaf (256): pale straw with fine veins, ragged at its edges. */
    private static Bitmap husk() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(15);
        Path shape = new Path();
        shape.moveTo(10, size);
        for (int y = size; y >= 0; y -= 16) shape.lineTo(10 + (random.nextFloat() - 0.5f) * 8f + (size - y) * 0.12f, y);
        for (int y = 0; y <= size; y += 16) shape.lineTo(size - 10 + (random.nextFloat() - 0.5f) * 8f - (size - y) * 0.12f, y);
        shape.close();
        canvas.clipPath(shape);
        canvas.drawColor(Color.rgb(222, 202, 152));
        Paint p = paint();
        p.setStrokeWidth(1.4f);
        for (int x = 4; x < size; x += 6) {
            p.setColor(Color.argb(60 + random.nextInt(40), 150, 126, 80));
            canvas.drawLine(x, 0, x + (random.nextFloat() - 0.5f) * 4f, size, p);
        }
        mottle(canvas, random, size, size, 10, 24, 40f);
        return bitmap;
    }

    /**
     * The kettle's iron (256): near black, with rust blooming through and soot thick round its
     * bottom (v runs from the bottom's middle up its side).
     */
    private static Bitmap iron() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(51);
        canvas.drawColor(Color.rgb(54, 49, 46));
        mottle(canvas, random, size, size, 40, 30, 36f);
        Paint p = paint();
        for (int i = 0; i < 70; i++) {
            p.setColor(Color.argb(18 + random.nextInt(40), 128, 70, 38));
            float x = random.nextFloat() * size;
            float y = random.nextFloat() * size;
            canvas.drawCircle(x, y, 3f + random.nextFloat() * 14f, p);
        }
        speckle(canvas, random, size, size, 900, 40, 0.8f);
        p.setShader(new LinearGradient(0, 0, 0, size * 0.4f, Color.argb(225, 14, 12, 11), Color.argb(0, 14, 12, 11), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, size, size * 0.4f, p);
        p.setShader(null);
        return bitmap;
    }

    /** A wampum bead's shell (32): its colour, with fine streaks of the shell's layers running round it. */
    private static Bitmap bead(int color, int streak, int seed) {
        int size = 32;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(seed);
        canvas.drawColor(color);
        Paint p = paint();
        p.setStrokeWidth(1f);
        for (int i = 0; i < 10; i++) {
            p.setColor(Color.argb(40 + random.nextInt(60), Color.red(streak), Color.green(streak), Color.blue(streak)));
            float y = random.nextFloat() * size;
            canvas.drawLine(0, y, size, y + (random.nextFloat() - 0.5f) * 4f, p);
        }
        speckle(canvas, random, size, size, 30, 30, 0.6f);
        return bitmap;
    }

    /** Dried sinew (64 round by 128 along): pale amber, in long fibres. */
    private static Bitmap sinewTexture() {
        int width = 64;
        int height = 128;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(53);
        canvas.drawColor(Color.rgb(216, 194, 150));
        Paint p = paint();
        p.setStrokeWidth(1.2f);
        for (int i = 0; i < 26; i++) {
            float x = random.nextFloat() * width;
            p.setColor(random.nextBoolean() ? Color.argb(50, 150, 118, 74) : Color.argb(60, 246, 232, 200));
            canvas.drawLine(x, 0, x + (random.nextFloat() - 0.5f) * 6f, height, p);
        }
        return bitmap;
    }

    /**
     * A quahog's shell (256 by 128): its outside on the left, grey with growth rings round
     * the middle; its inside on the right, chalk white with the purple band round the edge
     * and a purple muscle scar.
     */
    /** A bubble on the mush (64): a pale rim, a shadow under it and a glint, clear in the middle. */
    private static Bitmap bubble() {
        int size = 64;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint p = paint();
        p.setShader(new RadialGradient(32, 32, 30, new int[] {Color.argb(40, 255, 244, 200), Color.argb(60, 255, 244, 200),
            Color.argb(210, 255, 246, 214), Color.argb(0, 255, 246, 214)}, new float[] {0f, 0.6f, 0.86f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(32, 32, 30, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        p.setColor(Color.argb(90, 90, 70, 30));
        canvas.drawArc(new RectF(6, 6, 58, 58), 30, 120, false, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.argb(235, 255, 255, 255));
        canvas.drawCircle(22, 20, 4.5f, p);
        return bitmap;
    }

    /** Corn mush in the pot (128): pale yellow, flecked, a few bubbles. */
    private static Bitmap mush() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(17);
        canvas.drawColor(Color.rgb(196, 166, 98));
        mottle(canvas, random, size, size, 14, 30, 20f);
        speckle(canvas, random, size, size, 260, 50, 0.9f);
        Paint p = paint();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.4f);
        for (int i = 0; i < 9; i++) {
            p.setColor(Color.argb(120, 160, 130, 70));
            canvas.drawCircle(random.nextFloat() * size, random.nextFloat() * size, 2f + random.nextFloat() * 4f, p);
        }
        return bitmap;
    }

    /** Twined basketry (256): upright stakes with pairs of strands twisted round them in rows. */
    private static Bitmap basket() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(18);
        canvas.drawColor(Color.rgb(120, 92, 58));
        Paint p = paint();
        int row = 10;
        int stake = 16;
        for (int y = 0; y < size; y += row) {
            for (int x = 0; x < size; x += stake) {
                int tone = vary(random, (y / row) % 7 == 3 ? Color.rgb(96, 64, 40) : Color.rgb(190, 156, 104), 12);
                p.setShader(new LinearGradient(x, y, x + stake, y + row, shade(tone, 1.1f), shade(tone, 0.75f), Shader.TileMode.CLAMP));
                Path stitch = new Path();
                float lean = (y / row) % 2 == 0 ? 4f : -4f;
                stitch.moveTo(x + 1, y + row);
                stitch.lineTo(x + 1 + lean, y + 1);
                stitch.lineTo(x + stake - 1 + lean, y + 1);
                stitch.lineTo(x + stake - 1, y + row);
                stitch.close();
                canvas.drawPath(stitch, p);
            }
        }
        p.setShader(null);
        return bitmap;
    }

    /** Dried beans (256): small ovals, speckled, mottled, red, black and white. */
    private static Bitmap beans() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(19);
        canvas.drawColor(Color.rgb(70, 50, 34));
        int[] kinds = {Color.rgb(150, 50, 40), Color.rgb(36, 30, 30), Color.rgb(230, 222, 200), Color.rgb(196, 160, 110), Color.rgb(120, 80, 110)};
        Paint p = paint();
        for (int i = 0; i < 520; i++) {
            float x = random.nextFloat() * size;
            float y = random.nextFloat() * size;
            int color = kinds[random.nextInt(kinds.length)];
            canvas.save();
            canvas.rotate(random.nextFloat() * 180f, x, y);
            p.setShader(new RadialGradient(x - 2, y - 2, 9, shade(color, 1.3f), color, Shader.TileMode.CLAMP));
            canvas.drawOval(new RectF(x - 7, y - 4.5f, x + 7, y + 4.5f), p);
            p.setShader(null);
            if (random.nextBoolean()) {
                p.setColor(Color.argb(140, 60, 30, 30));
                for (int k = 0; k < 3; k++) canvas.drawCircle(x + (random.nextFloat() - 0.5f) * 10f, y + (random.nextFloat() - 0.5f) * 5f, 1.2f, p);
            }
            canvas.restore();
        }
        return bitmap;
    }

    /**
     * Four fieldstones side by side (512 by 128, 128 each): grey granite, pink granite, dark banded
     * gneiss and buff sandstone; each sooted toward its column's edges (the side toward the fire)
     * and a little at its top, earthy at its foot (v 1). A stone's round is about two and a half
     * times its height from top to foot, so each column is drawn 320 wide and squeezed into 128,
     * and its grains come out round on the stone.
     */
    private static Bitmap stone() {
        int width = 512;
        int height = 128;
        float wide = 320f;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(5);
        int[] bases = {Color.rgb(140, 138, 132), Color.rgb(170, 136, 120), Color.rgb(96, 96, 94), Color.rgb(178, 160, 130)};
        Paint p = paint();
        for (int k = 0; k < 4; k++) {
            canvas.save();
            canvas.clipRect(k * 128f, 0, k * 128f + 128, height);
            canvas.translate(k * 128f, 0);
            canvas.scale(128f / wide, 1f);
            p.setColor(bases[k]);
            canvas.drawRect(0, 0, wide, height, p);
            // Broad shading in the stone, lighter and darker.
            for (int i = 0; i < 26; i++) {
                float x = random.nextFloat() * wide;
                float y = random.nextFloat() * height;
                float r = 14f + random.nextFloat() * 30f;
                int tint = random.nextBoolean() ? Color.argb(34, 255, 250, 240) : Color.argb(40, 0, 0, 0);
                for (float shift : new float[] {-wide, 0f, wide}) {
                    p.setShader(new RadialGradient(x + shift, y, r, tint, tint & 0x00FFFFFF, Shader.TileMode.CLAMP));
                    canvas.drawCircle(x + shift, y, r, p);
                }
            }
            p.setShader(null);
            if (k == 2) {
                // Gneiss: light and dark layers, flat through the stone, so each crosses it as a tilted ring.
                for (int band = 0; band < 9; band++) {
                    float middle = -30f + band * 22f + random.nextFloat() * 8f;
                    float thick = 3f + random.nextFloat() * 8f;
                    p.setColor(random.nextBoolean() ? Color.argb(110, 196, 192, 184) : Color.argb(90, 34, 34, 34));
                    Path layer = new Path();
                    for (int x = 0; x <= wide; x += 8) {
                        float y = middle + 34f * (float) Math.sin(2 * Math.PI * x / wide + 0.6) + 2f * (float) Math.sin(x * 0.11 + band);
                        if (x == 0) layer.moveTo(x, y);
                        else layer.lineTo(x, y);
                    }
                    for (int x = (int) wide; x >= 0; x -= 8) {
                        float y = middle + thick + 34f * (float) Math.sin(2 * Math.PI * x / wide + 0.6) + 2f * (float) Math.sin(x * 0.13 + band);
                        layer.lineTo(x, y);
                    }
                    layer.close();
                    canvas.drawPath(layer, p);
                }
            }
            // Grains: dark mica, white or pink feldspar, grey quartz; in the sandstone fine sand and a rusty stain or two.
            int grains = k == 3 ? 900 : 700;
            for (int i = 0; i < grains; i++) {
                float x = random.nextFloat() * wide;
                float y = random.nextFloat() * height;
                float roll = random.nextFloat();
                int color;
                float size;
                if (k == 3) {
                    color = roll < 0.5f ? Color.argb(60, 120, 96, 66) : Color.argb(50, 230, 220, 200);
                    size = 0.7f + random.nextFloat() * 0.6f;
                } else if (roll < 0.35f) {
                    color = Color.argb(190, 34, 34, 36);
                    size = 0.9f + random.nextFloat() * 1.3f;
                } else if (roll < 0.6f) {
                    color = k == 1 ? Color.argb(160, 210, 148, 128) : Color.argb(140, 226, 224, 216);
                    size = 1.1f + random.nextFloat() * 1.7f;
                } else {
                    color = Color.argb(80, 204, 204, 200);
                    size = 0.9f + random.nextFloat() * 1.2f;
                }
                p.setColor(color);
                canvas.drawCircle(x, y, size, p);
            }
            if (k == 3) {
                for (int i = 0; i < 4; i++) {
                    float x = random.nextFloat() * wide;
                    float y = random.nextFloat() * height;
                    p.setShader(new RadialGradient(x, y, 26f, Color.argb(70, 150, 80, 30), Color.argb(0, 150, 80, 30), Shader.TileMode.CLAMP));
                    canvas.drawCircle(x, y, 26f, p);
                }
                p.setShader(null);
            }
            // Soot toward the fire (the column's edges) and over the top, earth at the foot.
            p.setShader(new LinearGradient(0, 0, 110, 0, Color.argb(225, 24, 20, 18), Color.argb(0, 24, 20, 18), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, 110, height, p);
            p.setShader(new LinearGradient(wide, 0, wide - 110, 0, Color.argb(225, 24, 20, 18), Color.argb(0, 24, 20, 18), Shader.TileMode.CLAMP));
            canvas.drawRect(wide - 110, 0, wide, height, p);
            p.setShader(new LinearGradient(0, 0, 0, 34, Color.argb(80, 24, 20, 18), Color.argb(0, 24, 20, 18), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, wide, 34, p);
            p.setShader(new LinearGradient(0, 98, 0, height, Color.argb(0, 84, 66, 48), Color.argb(170, 84, 66, 48), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 98, wide, height, p);
            p.setShader(null);
            canvas.restore();
        }
        return bitmap;
    }

    /**
     * A stick in the fire (128 round by 512 along it): grey-brown bark at its outer end (v 0),
     * scorched, then charcoal split into blocks along the grain, long cracks along it and short
     * ones across, each block's face a little silvery; toward its tip (v 1) the cracks glow orange
     * and the blocks are filmed with white ash. Drawn so its sides meet round the stick.
     */
    private static Bitmap charred() {
        int width = 128;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(6);
        Paint p = paint();
        canvas.drawColor(Color.rgb(98, 84, 68));
        // Bark: furrows along the stick, and pale lenticels across.
        p.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 80; i++) {
            float x = random.nextFloat() * width;
            float y = random.nextFloat() * 250f;
            float length = 16f + random.nextFloat() * 50f;
            p.setStrokeWidth(0.8f + random.nextFloat() * 1.5f);
            p.setColor(random.nextFloat() < 0.6f ? Color.argb(150, 54, 44, 36) : Color.argb(80, 150, 134, 114));
            float drift = (random.nextFloat() - 0.5f) * 3f;
            for (float shift : new float[] {-width, 0f, width}) canvas.drawLine(x + shift, y, x + shift + drift, y + length, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 40; i++) {
            float x = random.nextFloat() * width;
            float y = random.nextFloat() * 230f;
            p.setColor(Color.argb(110, 176, 160, 132));
            canvas.drawRect(x - 2.5f, y - 0.6f, x + 2.5f, y + 0.6f, p);
        }
        // Scorched brown into black; under the blocks the cracks: black, then glowing toward the tip.
        p.setShader(new LinearGradient(0, 196, 0, 262, Color.argb(0, 40, 28, 22), Color.argb(255, 40, 28, 22), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 196, width, 262, p);
        p.setShader(new LinearGradient(0, 262, 0, height, new int[] {Color.rgb(40, 28, 22), Color.rgb(10, 8, 8), Color.rgb(16, 8, 6),
            Color.rgb(200, 70, 16), Color.rgb(255, 128, 32)}, new float[] {0f, 0.2f, 0.5f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 262, width, height, p);
        p.setShader(null);
        // The blocks, in columns round the stick: the long cracks between columns, short ones across.
        int columns = 11;
        float[] edges = new float[columns + 1];
        for (int k = 0; k < columns; k++) edges[k] = width * (k + (random.nextFloat() - 0.5f) * 0.4f) / columns;
        edges[columns] = edges[0] + width;
        for (int k = 0; k < columns; k++) {
            float x0 = edges[k];
            float x1 = edges[k + 1];
            float gapLeft = 0.6f + random.nextFloat() * 1.4f;
            float y = 238f + random.nextFloat() * 24f;
            while (y < height) {
                float heat = smooth(380f, 500f, y);
                float step = (8f + random.nextFloat() * 12f) * (1f - 0.35f * heat);
                float burnt = smooth(238f, 300f, y);
                float gap = 0.6f + 1.4f * heat + random.nextFloat() * 0.6f;
                RectF block = new RectF(x0 + gapLeft, y + gap * 0.6f, x1 - 0.7f, y + step - gap * 0.6f);
                int dark = blend(blend(Color.rgb(64, 46, 36), Color.rgb(34, 32, 32), burnt), Color.rgb(120, 34, 10), smooth(470f, 512f, y) * 0.8f);
                int sheen = blend(Color.rgb(92, 72, 58), Color.rgb(96, 96, 102), burnt);
                if (random.nextFloat() < 0.3f) sheen = dark;
                p.setShader(new LinearGradient(block.left, block.top, block.right, block.bottom, sheen, dark, Shader.TileMode.CLAMP));
                for (float shift : new float[] {-width, 0f}) {
                    block.offset(shift, 0f);
                    canvas.drawRoundRect(block, 1.2f, 1.2f, p);
                    block.offset(-shift, 0f);
                }
                p.setShader(null);
                if (heat > 0f && random.nextFloat() < 0.12f + 0.4f * heat) {
                    // White ash filming the block.
                    p.setColor(Color.argb((int) (70 + 90 * heat * random.nextFloat()), 176, 172, 166));
                    RectF ash = new RectF(block);
                    ash.inset(block.width() * 0.15f * random.nextFloat(), block.height() * 0.2f * random.nextFloat());
                    for (float shift : new float[] {-width, 0f}) {
                        ash.offset(shift, 0f);
                        canvas.drawOval(ash, p);
                        ash.offset(-shift, 0f);
                    }
                }
                y += step;
            }
        }
        return bitmap;
    }

    private static int blend(int from, int to, float t) {
        return Color.rgb((int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t),
            (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t), (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }

    /**
     * Shellfish (512 by 256, four columns, v from the beak to the edge): the outsides of a quahog
     * (grey-tan, its growth lines crowding toward the edge), an oyster (grey and purple-brown,
     * rough with ruffled layers) and a steamer (chalky white, a brown skin at its edge); and a
     * quahog's inside, white, with its muscle scars and the purple at its back and edge.
     */
    private static Bitmap shell() {
        int width = 512;
        int height = 256;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(55);
        Paint p = paint();
        int[] bases = {Color.rgb(150, 144, 130), Color.rgb(140, 134, 128), Color.rgb(222, 218, 204)};
        for (int k = 0; k < 3; k++) {
            float x0 = k * 128f;
            canvas.save();
            canvas.clipRect(x0, 0, x0 + 128, height);
            canvas.drawColor(bases[k]);
            int lines = k == 1 ? 26 : 46;
            for (int i = 0; i < lines; i++) {
                float v = 1f - (float) Math.pow(1f - (i + random.nextFloat() * 0.6f) / lines, 1.5);
                float y = 6f + v * (height - 12f);
                boolean dark = i % 2 == 0;
                p.setStrokeWidth(k == 1 ? 2.5f + random.nextFloat() * 2f : 1f + random.nextFloat() * 0.8f);
                p.setStyle(Paint.Style.STROKE);
                if (k == 0) p.setColor(dark ? Color.argb(130, 112, 104, 92) : Color.argb(90, 214, 208, 194));
                else if (k == 1) p.setColor(dark ? Color.argb(150, 104, 84, 96) : Color.argb(140, 206, 200, 192));
                else p.setColor(Color.argb(dark ? 70 : 40, 140, 132, 118));
                Path line = new Path();
                line.moveTo(x0, y);
                for (int x = 8; x <= 128; x += 8) line.lineTo(x0 + x, y + (k == 1 ? 4f : 0.8f) * (random.nextFloat() - 0.5f));
                canvas.drawPath(line, p);
            }
            p.setStyle(Paint.Style.FILL);
            if (k == 0) {
                // A few seasons' darker bands, and the beak worn pale.
                for (float v : new float[] {0.38f, 0.62f, 0.8f, 0.9f}) {
                    float y = v * height;
                    p.setColor(Color.argb(55, 96, 84, 70));
                    canvas.drawRect(x0, y, x0 + 128, y + 5f + random.nextFloat() * 4f, p);
                }
                p.setShader(new LinearGradient(0, 0, 0, 40, Color.argb(160, 222, 216, 204), Color.argb(0, 222, 216, 204), Shader.TileMode.CLAMP));
                canvas.drawRect(x0, 0, x0 + 128, 40, p);
                p.setShader(null);
            } else if (k == 1) {
                for (int i = 0; i < 30; i++) {
                    float x = x0 + random.nextFloat() * 128;
                    float y = random.nextFloat() * height;
                    float r = 6f + random.nextFloat() * 14f;
                    int tint = random.nextBoolean() ? Color.argb(70, 120, 132, 112) : Color.argb(80, 96, 70, 90);
                    p.setShader(new RadialGradient(x, y, r, tint, tint & 0x00FFFFFF, Shader.TileMode.CLAMP));
                    canvas.drawCircle(x, y, r, p);
                }
                p.setShader(null);
            } else {
                p.setShader(new LinearGradient(0, height * 0.72f, 0, height, Color.argb(0, 140, 122, 90), Color.argb(200, 140, 122, 90), Shader.TileMode.CLAMP));
                canvas.drawRect(x0, height * 0.72f, x0 + 128, height, p);
                p.setShader(null);
            }
            canvas.restore();
        }
        // The quahog's inside, worked out point by point: s across (its back at both edges), v down.
        int[] inside = new int[128 * height];
        for (int y = 0; y < height; y++) {
            float v = y / (float) (height - 1);
            for (int x = 0; x < 128; x++) {
                float s = (x / 127f - 0.05f) / 0.9f;
                float back = (float) Math.pow(Math.cos(Math.PI * s), 2);
                float purple = smooth(0.66f, 0.93f, v) * (0.3f + 0.7f * back);
                // Muscle scars: one at the back (purple-stained), one at the front.
                float scarBack = scar(s < 0.5f ? s : s - 1f, v, 0.09f, 0.6f);
                float scarFront = scar(s - 0.5f, v, 0.08f, 0.6f);
                purple = Math.max(purple, 0.55f * scarBack);
                float shade = 0.08f * scarFront + 0.05f * smooth(0.84f, 0.86f, v) * (1f - smooth(0.86f, 0.88f, v));
                int r = (int) (240 - 166 * purple - 40 * shade);
                int g = (int) (236 - 200 * purple - 40 * shade);
                int b = (int) (228 - 136 * purple - 36 * shade);
                inside[y * 128 + x] = Color.rgb(clamp(r + random.nextInt(5) - 2), clamp(g + random.nextInt(5) - 2), clamp(b + random.nextInt(5) - 2));
            }
        }
        bitmap.setPixels(inside, 0, 128, 384, 0, 128, height);
        return bitmap;
    }

    private static float smooth(float from, float to, float x) {
        float t = Math.max(0f, Math.min(1f, (x - from) / (to - from)));
        return t * t * (3f - 2f * t);
    }

    /** A soft oval patch (1 in its middle) at s 0 and v at, wide across s. */
    private static float scar(float s, float v, float wide, float at) {
        float d = (s / wide) * (s / wide) + ((v - at) / 0.1f) * ((v - at) / 0.1f);
        return 1f - smooth(0.6f, 1f, d);
    }

    /**
     * Three squash's skins and their stems (512 by 256, four columns, v from the blossom end to the
     * stem): a pumpkin, orange with darker furrows; an acorn squash, dark green with the yellow-orange
     * patch it lay on (in the middle of the column, turned down); a scallop squash, cream; the stems,
     * corky and ridged, their cut ends pale.
     */
    private static Bitmap squashTexture() {
        int width = 512;
        int height = 256;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(20);
        int[] skins = {Color.rgb(222, 118, 34), Color.rgb(36, 60, 32), Color.rgb(234, 228, 200), Color.rgb(150, 140, 98)};
        int[] furrows = {Color.argb(170, 160, 70, 18), Color.argb(170, 16, 30, 14), Color.argb(110, 170, 182, 130), Color.argb(150, 100, 88, 56)};
        int[] ribs = {12, 10, 14, 5};
        Paint p = paint();
        for (int k = 0; k < 4; k++) {
            float x0 = k * 128f;
            canvas.save();
            canvas.clipRect(x0, 0, x0 + 128, height);
            canvas.drawColor(skins[k]);
            for (int i = 0; i < 50; i++) {
                float x = x0 + random.nextFloat() * 128;
                float y = random.nextFloat() * height;
                float r = 6f + random.nextFloat() * 16f;
                int tint = random.nextBoolean() ? Color.argb(36, 255, 240, 200) : Color.argb(34, 0, 0, 0);
                p.setShader(new RadialGradient(x, y, r, tint, tint & 0x00FFFFFF, Shader.TileMode.CLAMP));
                canvas.drawCircle(x, y, r, p);
            }
            p.setShader(null);
            if (k == 1) {
                // Where it lay in the field.
                float cx = x0 + 64f;
                p.setShader(new RadialGradient(cx, 128f, 60f, Color.argb(235, 214, 150, 46), Color.argb(0, 214, 150, 46), Shader.TileMode.CLAMP));
                canvas.save();
                canvas.scale(0.7f, 1.6f, cx, 128f);
                canvas.drawCircle(cx, 128f, 60f, p);
                canvas.restore();
                p.setShader(null);
            }
            // Furrows (and lighter crests between them), where the shapes' grooves fall.
            for (int i = 0; i < ribs[k]; i++) {
                float groove = x0 + 128f * (0.06f + 0.88f * (i + 0.5f) / ribs[k]);
                float crest = x0 + 128f * (0.06f + 0.88f * i / ribs[k]);
                p.setColor(furrows[k]);
                canvas.drawRect(groove - (k == 3 ? 1.5f : 1.2f), 0, groove + (k == 3 ? 1.5f : 1.2f), height, p);
                p.setColor(Color.argb(k == 1 ? 30 : 40, 255, 245, 210));
                canvas.drawRect(crest - 3f, 0, crest + 3f, height, p);
            }
            int specks = k == 3 ? 200 : 300;
            for (int i = 0; i < specks; i++) {
                p.setColor(random.nextBoolean() ? Color.argb(50, 255, 250, 220) : Color.argb(45, 0, 0, 0));
                canvas.drawCircle(x0 + random.nextFloat() * 128, random.nextFloat() * height, 0.6f + random.nextFloat() * 0.8f, p);
            }
            if (k < 3) {
                // The blossom end's scar, and the skin greener where it meets the stem.
                p.setShader(new LinearGradient(0, 0, 0, 22, Color.argb(120, 70, 56, 30), Color.argb(0, 70, 56, 30), Shader.TileMode.CLAMP));
                canvas.drawRect(x0, 0, x0 + 128, 22, p);
                p.setShader(new LinearGradient(0, height - 30, 0, height, Color.argb(0, 110, 120, 60), Color.argb(150, 110, 120, 60), Shader.TileMode.CLAMP));
                canvas.drawRect(x0, height - 30, x0 + 128, height, p);
                p.setShader(null);
            } else {
                p.setColor(Color.rgb(204, 190, 150));
                canvas.drawRect(x0, height * 0.86f, x0 + 128, height, p);
                for (int i = 0; i < 30; i++) {
                    p.setColor(Color.argb(90, 150, 130, 90));
                    canvas.drawCircle(x0 + random.nextFloat() * 128, height * 0.86f + random.nextFloat() * height * 0.14f, 1.5f, p);
                }
            }
            canvas.restore();
        }
        return bitmap;
    }

    /**
     * A dried gourd's shell (256, round it without a seam): tan, mottled lighter and darker, with
     * the dark brown blotches gourds get as they dry, finely speckled.
     */
    private static Bitmap gourdTexture() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(21);
        canvas.drawColor(Color.rgb(196, 160, 106));
        Paint p = paint();
        for (int i = 0; i < 90; i++) {
            float x = random.nextFloat() * size;
            float y = random.nextFloat() * size;
            float r = 8f + random.nextFloat() * 30f;
            int roll = random.nextInt(10);
            int tint = roll < 4 ? Color.argb(50, 255, 236, 200) : roll < 8 ? Color.argb(46, 90, 60, 30) : Color.argb(140, 70, 46, 26);
            if (roll >= 8) r *= 0.45f;
            for (float shift : new float[] {-size, 0f, size}) {
                p.setShader(new RadialGradient(x + shift, y, r, tint, tint & 0x00FFFFFF, Shader.TileMode.CLAMP));
                canvas.drawCircle(x + shift, y, r, p);
            }
        }
        p.setShader(null);
        for (int i = 0; i < 1400; i++) {
            p.setColor(random.nextFloat() < 0.7f ? Color.argb(70, 80, 54, 30) : Color.argb(50, 255, 240, 210));
            canvas.drawCircle(random.nextFloat() * size, random.nextFloat() * size, 0.5f + random.nextFloat() * 0.9f, p);
        }
        p.setShader(new LinearGradient(0, 0, 0, 20, Color.argb(110, 90, 62, 34), Color.argb(0, 90, 62, 34), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, size, 20, p);
        p.setShader(new LinearGradient(0, size - 16, 0, size, Color.argb(0, 90, 62, 34), Color.argb(120, 90, 62, 34), Shader.TileMode.CLAMP));
        canvas.drawRect(0, size - 16, size, size, p);
        p.setShader(null);
        return bitmap;
    }

    /**
     * A bundle of herbs hung to dry (64 by 128, clear round them), its tie at the top (v 0): stems
     * hanging down, grey-green and olive leaves drooping along them, a few dried flower heads at
     * their ends; the card's narrowing gathers them at the tie.
     */
    private static Bitmap herb() {
        int width = 128;
        int height = 256;
        // Drawn at 128 by 256 into half that: it is seen from a metre or two.
        Bitmap bitmap = Bitmap.createBitmap(width / 2, height / 2, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(0.5f, 0.5f);
        Random random = new Random(22);
        Paint p = paint();
        int stems = 13;
        for (int i = 0; i < stems; i++) {
            float x = 10f + 108f * i / (stems - 1f) + (random.nextFloat() - 0.5f) * 6f;
            float end = 190f + random.nextFloat() * 60f;
            float sway = (random.nextFloat() - 0.5f) * 10f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f + random.nextFloat());
            p.setColor(vary(random, Color.rgb(92, 76, 48), 12));
            Path stem = new Path();
            stem.moveTo(x, 18f);
            stem.quadTo(x + sway, end * 0.6f, x + sway * 0.4f, end);
            canvas.drawPath(stem, p);
            p.setStyle(Paint.Style.FILL);
            for (float y = 34f + random.nextFloat() * 10f; y < end - 6f; y += 9f + random.nextFloat() * 7f) {
                float t = y / end;
                float at = x + sway * (2f * t * (1f - t) * 0.6f * 2f) * 0.5f;
                boolean left = random.nextBoolean();
                int colour = random.nextFloat() < 0.15f ? Color.rgb(118, 96, 58) : random.nextBoolean() ? Color.rgb(112, 124, 86) : Color.rgb(132, 126, 80);
                p.setColor(vary(random, colour, 14));
                canvas.save();
                canvas.rotate((left ? 1f : -1f) * (20f + random.nextFloat() * 30f), at, y);
                canvas.drawOval(new RectF(at - 3f, y, at + 3f, y + 13f + random.nextFloat() * 5f), p);
                canvas.restore();
            }
            if (random.nextFloat() < 0.45f) {
                // A dried flower head: a cluster of tiny pale flowers.
                int flower = random.nextBoolean() ? Color.rgb(222, 214, 186) : Color.rgb(196, 160, 70);
                for (int k = 0; k < 14; k++) {
                    p.setColor(vary(random, flower, 12));
                    canvas.drawCircle(x + sway * 0.4f + (random.nextFloat() - 0.5f) * 12f, end + random.nextFloat() * 8f, 1.6f + random.nextFloat(), p);
                }
            }
        }
        // The tie: cord wound round the stems.
        p.setColor(Color.rgb(140, 112, 72));
        for (int k = 0; k < 4; k++) canvas.drawRect(0f, 4f + k * 4.5f, width, 7f + k * 4.5f, p);
        return bitmap;
    }

    /** A flame (128 by 256), one of four shapes: tongues of fire, white-yellow at the root, orange, then red, fading out. */
    private static Bitmap flame(int variant) {
        int width = 128;
        int height = 256;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(100 + variant);
        Paint p = paint();
        int tongues = 3 + random.nextInt(2);
        for (int layer = 0; layer < 3; layer++) {
            float shrink = 1f - layer * 0.28f;
            int color = layer == 0 ? Color.argb(150, 230, 70, 20) : layer == 1 ? Color.argb(220, 255, 150, 40) : Color.argb(255, 255, 236, 170);
            p.setColor(color);
            p.setMaskFilter(new BlurMaskFilter(layer == 0 ? 10f : 6f, BlurMaskFilter.Blur.NORMAL));
            Random shape = new Random(200 + variant);
            for (int t = 0; t < tongues; t++) {
                float cx = width * (0.3f + 0.4f * shape.nextFloat());
                float top = height * (0.08f + 0.35f * shape.nextFloat());
                float wide = width * (0.22f + 0.12f * shape.nextFloat()) * shrink;
                float base = height - 12;
                top = base - (base - top) * shrink;
                Path tongue = new Path();
                tongue.moveTo(cx - wide, base);
                tongue.cubicTo(cx - wide * 1.1f, base - (base - top) * 0.45f, cx - wide * 0.1f + (shape.nextFloat() - 0.5f) * 20f, top + (base - top) * 0.3f, cx, top);
                tongue.cubicTo(cx + wide * 0.1f, top + (base - top) * 0.3f, cx + wide * 1.1f, base - (base - top) * 0.45f, cx + wide, base);
                tongue.close();
                canvas.drawPath(tongue, p);
            }
        }
        return bitmap;
    }

    /** The embers' glow (256): orange light fading out from the middle, with bright coals. */
    private static Bitmap ember() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(23);
        Paint p = paint();
        p.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
            new int[] {Color.argb(230, 255, 150, 50), Color.argb(130, 230, 70, 20), Color.argb(0, 160, 30, 10)}, new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setShader(null);
        for (int i = 0; i < 70; i++) {
            float r = (float) Math.sqrt(random.nextFloat()) * size * 0.3f;
            double a = random.nextFloat() * Math.PI * 2;
            p.setColor(Color.argb(200, 255, 200 + random.nextInt(55), 90));
            canvas.drawCircle(size / 2f + r * (float) Math.cos(a), size / 2f + r * (float) Math.sin(a), 1.5f + random.nextFloat() * 3f, p);
        }
        return bitmap;
    }

    /** The doorway's firelight (256): a warm glow, brightest low in the middle where the fire shows, fading to nothing. */
    private static Bitmap doorGlow() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint p = paint();
        p.setShader(new RadialGradient(size / 2f, size * 0.62f, size * 0.5f,
            new int[] {Color.argb(235, 255, 214, 140), Color.argb(170, 255, 150, 60), Color.argb(60, 240, 110, 40), Color.argb(0, 200, 80, 30)},
            new float[] {0f, 0.32f, 0.68f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, size, size, p);
        return bitmap;
    }

    /** Light spilling out of the door onto the ground (128 x 256), in this colour: from the door (top) widening and fading away. */
    static Bitmap doorSpill(int red, int green, int blue) {
        int w = 128, h = 256;
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            float along = y / (float) (h - 1);
            float strength = (float) Math.pow(1f - along, 1.7f);
            float half = 0.32f + 0.45f * along;
            for (int x = 0; x < w; x++) {
                float across = Math.abs((x + 0.5f) / w - 0.5f) * 2f;
                float edge = Math.max(0f, Math.min(1f, (half - across) / 0.22f + 0.5f));
                edge = edge * edge * (3f - 2f * edge);
                int a = Math.round(215 * strength * edge);
                pixels[y * w + x] = Color.argb(a, red, green, blue);
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Ash round the hearth (256): pale grey, thickest in the middle, flecked with charcoal. */
    private static Bitmap ash() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(24);
        Paint p = paint();
        p.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
            new int[] {Color.argb(225, 112, 108, 104), Color.argb(150, 92, 86, 80), Color.argb(0, 80, 72, 66)}, new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, p);
        p.setShader(null);
        for (int i = 0; i < 260; i++) {
            float r = (float) Math.sqrt(random.nextFloat()) * size * 0.38f;
            double a = random.nextFloat() * Math.PI * 2;
            p.setColor(random.nextFloat() < 0.7f ? Color.argb(150, 30, 26, 24) : Color.argb(70, 200, 196, 190));
            canvas.drawCircle(size / 2f + r * (float) Math.cos(a), size / 2f + r * (float) Math.sin(a), 0.8f + random.nextFloat() * 1.6f, p);
        }
        return bitmap;
    }

    /** A puff of smoke (256): soft, billowing, pale grey with a little shade underneath. */
    private static Bitmap smoke() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(25);
        Paint p = paint();
        for (int i = 0; i < 22; i++) {
            float r = size * (0.12f + 0.16f * random.nextFloat());
            float x = size / 2f + (random.nextFloat() - 0.5f) * size * 0.42f;
            float y = size / 2f + (random.nextFloat() - 0.5f) * size * 0.42f;
            float shadeBelow = (y - size / 2f) / size;
            int grey = Math.round(196 - 46 * Math.max(0f, shadeBelow));
            p.setShader(new RadialGradient(x, y, r, Color.argb(110, grey, grey, grey + 4), Color.argb(0, grey, grey, grey + 4), Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, r, p);
        }
        p.setShader(null);
        return bitmap;
    }

    // Labels are 512 wide; this is their height over width.
    static final float LABEL_ASPECT = 0.4f;

    /** A word's label: what it is in small capitals, the word large, and where it is recorded. */
    private static Bitmap label(Label label) {
        int width = 512;
        int height = Math.round(width * LABEL_ASPECT);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint back = paint();
        back.setColor(Color.argb(215, 18, 24, 22));
        canvas.drawRoundRect(new RectF(0, 0, width, height), 30, 30, back);
        Paint edge = paint();
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(4);
        edge.setColor(Color.rgb(232, 170, 80));
        canvas.drawRoundRect(new RectF(2, 2, width - 2, height - 2), 28, 28, edge);
        TextPaint what = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        what.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        what.setTextSize(24);
        what.setLetterSpacing(0.08f);
        what.setColor(Color.rgb(232, 170, 80));
        TextPaint word = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        word.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        word.setTextSize(60);
        word.setColor(Color.WHITE);
        TextPaint source = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        source.setTextSize(20);
        source.setColor(Color.rgb(190, 204, 196));
        int pad = 24;
        canvas.drawText(label.english.toUpperCase(java.util.Locale.US), pad, pad + 22, what);
        // The word, shrunk to fit if long.
        float wordWidth = word.measureText(label.word);
        if (wordWidth > width - pad * 2) word.setTextSize(60f * (width - pad * 2) / wordWidth);
        canvas.drawText(label.word, pad, pad + 22 + 14 + 54, word);
        StaticLayout from = StaticLayout.Builder.obtain(label.source, 0, label.source.length(), source, width - pad * 2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).build();
        canvas.save();
        canvas.translate(pad, height - pad - from.getHeight() + 4);
        from.draw(canvas);
        canvas.restore();
        return bitmap;
    }

    /** The drawer's picture: the wigwam from the front, its rows of grass, dark doorway and a wisp of smoke. */
    static Bitmap tile() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        ArThatch.tile(canvas);
        Paint smokePaint = paint();
        smokePaint.setStyle(Paint.Style.STROKE);
        smokePaint.setStrokeCap(Paint.Cap.ROUND);
        smokePaint.setStrokeWidth(10f);
        smokePaint.setMaskFilter(new BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL));
        smokePaint.setColor(Color.argb(120, 220, 218, 212));
        Path wisp = new Path();
        wisp.moveTo(128, 64);
        wisp.cubicTo(118, 44, 146, 32, 140, 10);
        canvas.drawPath(wisp, smokePaint);
        return bitmap;
    }

}
