package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.opengl.Matrix;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Things made by hand on Long Island, set down on a table or the ground to walk round and look at
 * closely: a Shinnecock herb mortar, ladle, scrub and basket, David Fowler's bowl and his family's
 * beaded pocketbook, the oak paddle from Canoe Place, and wampum from the shell to the bead. The
 * shapes, pictures and words are the website's own (its scripts/quest/build-handwork.py, brought
 * here by scripts/copy-handwork.py into assets/ar/handwork), so both say the same. Each has its name
 * over it; a tap on the name opens its card. Real size at scale 1, but the two large beads.
 */
final class ArHandwork {
    private ArHandwork() {}

    static final String MADE = "Made by hand (3D)";
    static final String WAMPUM = "Wampum (3D)";
    private static final String FOLDER = "ar/handwork/";
    private static final String PICTURE = "handwork:";
    private static final String LABEL = "handwork:label:";
    /** Ids of their cards (as AR items and draws) start with this, then the thing's key. */
    static final String ITEM_PREFIX = "handwork-";
    static final float LABEL_WIDTH = 0.2f;
    // A floor further below one than this (metres) is under the table it was set on (ArActivity.floorFor).
    static final float TABLE_DROP = 0.25f;

    /** One of them: its key, its name in the drawer, what hints call it, and whether it lies on its back. */
    static final class Thing {
        final String key;
        final String group;
        final String label;
        final String noun;
        final boolean lies;
        // What else it is found by in the drawer's search.
        final String words;
        // How far it reaches, as it stands or lies, at scale 1 (metres): across, up and towards the visitor.
        final float wide;
        final float tall;
        final float deep;

        Thing(String key, String group, String label, String noun, boolean lies, float wide, float tall, float deep, String words) {
            this.key = key;
            this.group = group;
            this.label = label;
            this.noun = noun;
            this.lies = lies;
            this.wide = wide;
            this.tall = tall;
            this.deep = deep;
            this.words = words;
        }

        String texture() {
            return PICTURE + key;
        }

        String labelTexture() {
            return LABEL + key;
        }

        String[] textures() {
            return new String[] {texture(), labelTexture()};
        }

        /** The larger of how far it reaches across and towards the visitor (metres): its ring's size. */
        float across() {
            return Math.max(wide, deep);
        }
    }

    static final Thing[] THINGS = {
        new Thing("basket", MADE, "Basket", "basket", false, 0.27f, 0.278f, 0.272f, "shinnecock splint oak maple woven kellis"),
        new Thing("tall-basket", MADE, "Tall basket", "basket", false, 0.408f, 0.373f, 0.402f, "shinnecock splint oak maple woven tall round harrington"),
        new Thing("low-basket", MADE, "Shallow basket", "basket", false, 0.476f, 0.098f, 0.476f, "shinnecock splint oak maple woven winnowing corn wide flat round"),
        new Thing("openwork-basket", MADE, "Openwork basket", "basket", false, 0.244f, 0.16f, 0.244f, "shinnecock splint fancy openwork sweetgrass holes woven"),
        new Thing("mortar", MADE, "Herb mortar", "mortar", false, 0.288f, 0.284f, 0.15f, "shinnecock pestle stone thompson herbs medicine wood"),
        new Thing("ladle", MADE, "Ladle", "ladle", true, 0.17f, 0.032f, 0.29f, "shinnecock spoon wood"),
        new Thing("scrub", MADE, "Scrub", "scrub", true, 0.095f, 0.03f, 0.429f, "shinnecock brush broom mary brewer oak pot"),
        new Thing("bowl", MADE, "David Fowler's bowl", "bowl", false, 0.368f, 0.102f, 0.356f, "montaukett brothertown wood"),
        new Thing("fowler-basket", MADE, "Fowler family basket", "basket", false, 0.24f, 0.168f, 0.232f, "montaukett fowler splint woven painted yellow brothertown"),
        new Thing("pocketbook", MADE, "Beaded pocketbook", "pocketbook", true, 0.136f, 0.01f, 0.122f, "montaukett fowler beads purse bag brothertown red"),
        new Thing("purse", MADE, "Beaded purse", "purse", true, 0.172f, 0.014f, 0.255f, "shinnecock beads beaded velvet bag pocketbook caroline brewer wedding ribbon"),
        new Thing("paddle", MADE, "Canoe paddle", "paddle", true, 0.876f, 0.032f, 0.126f, "shinnecock canoe place niamuck oak"),
        new Thing("wampum", WAMPUM, "Shell to wampum", "shells", false, 0.422f, 0.102f, 0.138f, "whelk quahog beads making corchaug massapeag"),
        new Thing("beads", WAMPUM, "Beads, close up", "beads", false, 0.215f, 0.1f, 0.112f, "wampum whelk quahog purple white bead large"),
    };

    static Thing thing(String key) {
        for (Thing thing : THINGS) if (thing.key.equals(key)) return thing;
        throw new IllegalArgumentException(key);
    }

    // ---- Their words ----

    private static volatile JSONObject words;

    private static synchronized JSONObject wordsOf(Resources resources, Thing thing) {
        try {
            if (words == null) words = new JSONObject(new String(read(resources, "words.json"), StandardCharsets.UTF_8));
            return words.getJSONObject(thing.key);
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("handwork words unreadable", error);
        }
    }

    /** The AR card for one of them, by item id (ITEM_PREFIX and its key), or null. */
    static ArScene.Item item(String id, Resources resources) {
        if (id == null || !id.startsWith(ITEM_PREFIX)) return null;
        for (Thing thing : THINGS) {
            if (!thing.key.equals(id.substring(ITEM_PREFIX.length()))) continue;
            JSONObject said = wordsOf(resources, thing);
            ArScene.Item item = new ArScene.Item();
            item.id = id;
            item.layer = ArScene.LAYER_ARCHIVAL;
            item.kind = ArScene.KIND_NOTE;
            item.kicker = said.optString("kicker");
            item.title = said.optString("title");
            item.caption = said.optString("text");
            item.more = said.optString("size") + "\n\n" + said.optString("more");
            item.credit = said.optString("credit");
            return item;
        }
        return null;
    }

    // ---- Their pictures ----

    /** A thing's picture (its shape read with it, off the GL thread, so the two are ready together), or its name's. */
    static Bitmap texture(String key, Resources resources) {
        if (key.startsWith(LABEL)) {
            Thing thing = thing(key.substring(LABEL.length()));
            JSONObject said = wordsOf(resources, thing);
            return ArMidden.face(said.optString("kicker"), said.optString("title"));
        }
        Thing thing = thing(key.substring(PICTURE.length()));
        try {
            if (!shapes.containsKey(thing.key)) shapes.put(thing.key, shape(read(resources, thing.key + ".bin"), thing.lies));
            return picture(resources, thing.key + ".webp");
        } catch (IOException | JSONException error) {
            throw new IllegalStateException("handwork " + thing.key + " unreadable", error);
        }
    }

    static Bitmap tile(Thing thing, Resources resources) {
        try {
            return picture(resources, thing.key + "-tile.webp");
        } catch (IOException error) {
            return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        }
    }

    static Bitmap picture(Resources resources, String file) throws IOException {
        try (InputStream in = resources.getAssets().open(FOLDER + file)) {
            Bitmap bitmap = ArPlace.decodeLikePng(in);
            if (bitmap == null) throw new IOException(file);
            return bitmap;
        }
    }

    static byte[] read(Resources resources, String file) throws IOException {
        try (InputStream in = resources.getAssets().open(FOLDER + file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, in.available()));
            byte[] chunk = new byte[65536];
            for (int n; (n = in.read(chunk)) > 0; ) out.write(chunk, 0, n);
            return out.toByteArray();
        }
    }

    // ---- Their shapes ----

    private static final Map<String, ArGl.Mesh> shapes = new ConcurrentHashMap<>();

    /** Lets go of the shapes kept between AR visits; the next visit reads them again (ArActivity.releaseSharedMemory). */
    static void releaseMemory() {
        shapes.clear();
    }

    /**
     * One shape in metres, its foot at the origin (the website's object-models.js reads the same file). One that
     * lies on its back has its face up and its top away from the visitor, its middle at the origin.
     */
    private static ArGl.Mesh shape(byte[] bytes, boolean lies) throws JSONException {
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int header = data.getInt(0);
        int base = header + 4;
        JSONObject head = new JSONObject(new String(bytes, 4, header, StandardCharsets.UTF_8));
        JSONObject part = head.getJSONArray("parts").getJSONObject(0);
        JSONArray at = part.getJSONArray("at");
        JSONArray uv = part.getJSONArray("uv");
        float metres = (float) part.getDouble("reach") / 32767f;
        int points = part.getInt("points");
        int corners = part.getInt("triangles") * 3;
        int p = base + part.getInt("p");
        int n = base + part.getInt("n");
        int t = base + part.getInt("t");
        int index = base + part.getInt("i");
        float back = (float) head.getJSONArray("low").getDouble(2);
        float middle = (float) (head.getJSONArray("low").getDouble(1) + head.getJSONArray("high").getDouble(1)) / 2f;
        float[] vertices = new float[points * 8];
        for (int i = 0; i < points; i++) {
            int o = i * 8;
            float x = (float) at.getDouble(0) + data.getShort(p + i * 6) * metres;
            float y = (float) at.getDouble(1) + data.getShort(p + i * 6 + 2) * metres;
            float z = (float) at.getDouble(2) + data.getShort(p + i * 6 + 4) * metres;
            float nx = data.get(n + i * 3);
            float ny = data.get(n + i * 3 + 1);
            float nz = data.get(n + i * 3 + 2);
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            float one = length > 0f ? 1f / length : 0f;
            vertices[o] = x;
            vertices[o + 1] = lies ? z - back : y;
            vertices[o + 2] = lies ? middle - y : z;
            vertices[o + 3] = nx * one;
            vertices[o + 4] = (lies ? nz : ny) * one;
            vertices[o + 5] = (lies ? -ny : nz) * one;
            vertices[o + 6] = (float) (uv.getDouble(0) + (data.getShort(t + i * 4) & 0xffff) / 65535f * uv.getDouble(2));
            vertices[o + 7] = (float) (uv.getDouble(1) + (data.getShort(t + i * 4 + 2) & 0xffff) / 65535f * uv.getDouble(3));
        }
        short[] indices = new short[corners];
        for (int i = 0; i < corners; i++) indices[i] = data.getShort(index + i * 2);
        return new ArGl.Mesh(vertices, indices);
    }

    // ---- Drawing ----

    /** Its draw, once its picture is ready, with its shadow on what it stands on from the light of the other placed things. */
    static void addMeshes(Thing thing, float[] base, float scale, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArGl.Mesh mesh = shapes.get(thing.key);
        if (mesh == null || !ready.has(thing.texture())) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {base[4], base[5], base[6]};
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(mesh, model, thing.texture());
        draw.ambient = 0.66f;
        if (WAMPUM.equals(thing.group)) {
            draw.gloss = 0.16f;
            draw.shine = 26f;
        }
        // Small and close to its table: the table's own noisy depth mustn't cut into it.
        draw.slack = ArGl.STICKER_SLACK;
        meshes.add(draw.shadow(foot, up, ArGl.SUN, Math.max(0.25f, thing.across()) * 1.4f * scale, 0.34f));
    }

    /** Where its name floats (world): over its far side, so it covers nothing as the visitor looks down at it. */
    static float[] labelPoint(Thing thing, float[] base, float scale) {
        float[] world = new float[4];
        Matrix.multiplyMV(world, 0, base, 0, new float[] {0f, thing.tall * scale + 0.11f, -thing.deep * scale / 2f, 1f}, 0);
        return new float[] {world[0], world[1], world[2]};
    }

    static float[] labelModel(Thing thing, float[] base, float scale, float[] eye) {
        return ArMonument.facing(labelPoint(thing, base, scale), eye, LABEL_WIDTH, LABEL_WIDTH * ArMidden.LABEL_ASPECT);
    }
}
