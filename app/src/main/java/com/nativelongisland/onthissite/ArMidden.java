package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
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
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * A shell midden (Jeremy, 2026-12-12: "a shell midden that can appear on the ground when a user is
 * using AR outdoors ... reward the user when approached and appear rarely"; then "Make the pile
 * more uniform ... more clear local shellfish in the pile"): an even, rounded heap about two
 * metres across of crushed shell, covered in whole shells of Long Island's shellfish: hard clams
 * (quahogs), soft clams, oysters and bay scallops, many lying open (the quahogs with their purple
 * on one side), the white cores of whelk shells (columellae, which white wampum was cut from),
 * and a few fire-cracked stones, bits of charcoal and bones.
 *
 * Built here from code (no packed mesh), the same every visit, in two parts: the matte one (the
 * heap, the shells' outsides, stone, charcoal, bone) and a glossy one (the shells' polished
 * insides), over one painted atlas.
 *
 * Five cards stand round it, as Princess Nowedonah's stand round her (ArMonument): what a midden
 * is, why middens matter, why they are hard to find, what happened to them on Long Island, and
 * shells and Native people. Every line comes from On This Site's Shell Midden article (wiki 40)
 * and its place entries (Wading River, Garvie's Point, Canarsie, Fort Corchaug, Ayeuonganit, the
 * Shinnecock Oyster Project, Quahog), with their sources; no midden's location is given.
 */
final class ArMidden {
    private ArMidden() {}

    static final String TEXTURE = "midden:atlas";

    // Its size at scale 1 (metres): how far its foot reaches from its middle, and how high it is.
    static final float RADIUS = 1.05f;
    static final float HEIGHT = 0.42f;
    static final float DEFAULT_SCALE = 1f;
    private static final long SEED = 1859L;

    /** A card: its kicker, its title, what the floating card and the opened card say, and its sources. */
    static final class Card {
        final String key;
        final String tag;
        final String title;
        final String caption;
        final String more;
        final String credit;

        Card(String key, String tag, String title, String caption, String more, String credit) {
            this.key = key;
            this.tag = tag;
            this.title = title;
            this.caption = caption;
            this.more = more;
            this.credit = credit;
        }
    }

    private static final String CECI = "Lynn Ceci, \"Shell Midden Deposits as Coastal Resources,\" World Archaeology 16, no. 1 (1984)";

    static final Card[] CARDS = {
        new Card("what", "WHAT IT IS", "A shell midden",
            "A shell midden is a heap or layer of shells left where Native families opened, cooked and ate shellfish, "
                + "often over many generations.",
            "Long Island's middens hold the shells of hard and soft clams, oysters and scallops, with stone tools, "
                + "pottery, animal bones and pits. At Wading River one was several feet thick: oyster, clam and scallop "
                + "shells mixed with the bones of deer and waterfowl and the remains of cooking fires.\n\n"
                + "Archaeologists have studied shell heaps as the work of people since 1849, when Danish scholars showed "
                + "that the heaps on their coast were refuse from meals, not natural shell beds.",
            CECI + ", p. 63; Gaynell Stone, The Shinnecock Indians: A Culture History (1983), pp. 11–12; "
                + "On This Site, Shell Midden and Wading River Site"),
        new Card("matters", "WHY THEY MATTER", "A record of daily life",
            "A midden is a record of daily life: what people ate, in which seasons, where they lived and how they made "
                + "their tools.",
            "Shell, bone, charcoal, tools and soil lie in the layers they were left in. From them archaeologists learn "
                + "about diet, the seasons, settlement, trade and Long Island's bays and estuaries. At Wading River, "
                + "shellfish remains showed people there in spring and summer, and its sheltered spot pointed to winters "
                + "too: the place was lived in all year.\n\n"
                + "Taking even one shell or tool without recording its layer destroys information that can't be "
                + "replaced. Some shell deposits lie close to burials, so they are places to treat with care.",
            "William Wallace Tooker, Some Indian Fishing Stations Upon Long Island (1901), pp. 1–3; Gaynell Stone, "
                + "The Shinnecock Indians: A Culture History (1983), pp. 11–12, 55; Allison Manfra McGovern, Disrupting "
                + "the Narrative: Labor and Survivance for the Montaukett (2015), pp. 43–44; On This Site, Wading River Site"),
        new Card("hidden", "WHY THEY'RE HARD TO FIND", "Hidden and protected",
            "Few middens can still be seen. Many are gone, others are buried, built over or worn away by the water, "
                + "and the places of those left are kept private.",
            "Middens sat along shores, creeks and bluffs, where the land keeps changing. At Garvies Point an Archaic "
                + "midden, thousands of years old, came to light on an eroding bluff.\n\n"
                + "Exact midden locations are kept private, because digging and collecting destroy them. The midden in "
                + "front of you is a 3D model, not a real one under your feet. If you ever find shells and tools in a "
                + "bank, leave them in place and tell the land's manager or an archaeologist.",
            "On This Site, Shell Midden, Garvie's Point Site and Duke Site"),
        new Card("lost", "WHAT HAPPENED TO THEM", "Many are gone",
            "Many of Long Island's shell middens have been destroyed.",
            "In the 1800s collectors such as Gabriel Furman and William Wallace Tooker dug into the great shell heaps "
                + "around Jamaica Bay and carted away what they found without recording it. Around the world, middens "
                + "were also dug away for farming, building and commerce.\n\n"
                + "Then came roads and houses. Brooklyn's first scientific excavations, in the 1940s, were at small "
                + "sites in the way of the Belt Parkway. At Hook Creek, near Valley Stream, Arthur Parker recorded a "
                + "village site and shell heap in 1922; both have since been destroyed by development. Eroding shores "
                + "take others.",
            "Robert S. Grumet, New World Encounters (Brooklyn Historical Society, 1986); " + CECI + "; Arthur C. Parker, "
                + "The Archeological History of New York (1922), as told by the Village of Valley Stream"),
        new Card("shells", "SHELLS AND NATIVE PEOPLE", "Food, tools and wampum",
            "For thousands of years shellfish fed Long Island's Native families, and their shells became tools and "
                + "wampum.",
            "White wampum beads were made from whelk shells, and purple beads from the purple edge inside the quahog. "
                + "In 1859 Daniel Tredwell wrote that the south shore's shell heaps were \"the results of wampum "
                + "manufacturers.\" At Fort Corchaug, whelk columellae, abrading stones and finished beads show wampum "
                + "being made, and a 1998 excavation at the Parrish Pond site found a wampum workshop.\n\n"
                + "The relationship goes on. Unkechaug artists make wampum at Poospatuck, and the Shinnecock Oyster "
                + "Project began in 1974 to restore shellfish in Shinnecock Bay.",
            "Daniel M. Tredwell, Personal Reminiscences of Men and Things (1912), p. 259, entry for April 12, 1859; "
                + "Fort Corchaug's National Historic Landmark study; Robert Kalin, Parrish Pond excavation (1998); "
                + "On This Site, Quahog, Ayeuonganit and Shinnecock Oyster Project"),
    };

    /** Ids of its cards (as AR items and draws) start with this, then the card's key. */
    static final String ITEM_PREFIX = "midden-";
    private static final String CARD_TEXTURE = "midden:card:";
    static final float LABEL_ASPECT = 0.42f;
    static final float LABEL_WIDTH = 0.3f;
    static final float CARD_WIDTH = 0.46f;
    // Walking this close to a card opens it, as a bubble opens.
    static final float OPEN_WITHIN = 1.2f;
    // Walking this close to the middle of one that came up by itself (across the ground, beyond its
    // foot) is finding it.
    static final float FOUND_WITHIN = 1.1f;

    private static final java.util.Map<String, ArScene.Item> ITEMS = new java.util.HashMap<>();

    static String[] textures() {
        String[] keys = new String[CARDS.length + 1];
        keys[0] = TEXTURE;
        for (int i = 0; i < CARDS.length; i++) keys[i + 1] = labelTexture(CARDS[i]);
        return keys;
    }

    static String labelTexture(Card card) {
        return CARD_TEXTURE + card.key;
    }

    /** The AR card for one of its cards, by item id (ITEM_PREFIX and its key), or null. */
    static synchronized ArScene.Item item(String id) {
        ArScene.Item cached = ITEMS.get(id);
        if (cached != null) return cached;
        for (Card card : CARDS) {
            if (!(ITEM_PREFIX + card.key).equals(id)) continue;
            ArScene.Item item = new ArScene.Item();
            item.id = id;
            item.layer = ArScene.LAYER_ARCHIVAL;
            item.kind = ArScene.KIND_NOTE;
            item.kicker = "SHELL MIDDEN · " + card.tag;
            item.title = card.title;
            item.caption = card.caption;
            item.more = card.more;
            item.credit = card.credit;
            item.image = "";
            ITEMS.put(id, item);
            return item;
        }
        return null;
    }

    /**
     * Where card i floats (world): standing round the midden in a ring beyond its foot, leaving its
     * cut bank (the front) open, at reading height, with a gentle rise and fall.
     */
    static float[] cardPoint(float[] base, float scale, int i, float time) {
        double angle = Math.toRadians(52 + 256.0 * i / (CARDS.length - 1));
        float ring = RADIUS * scale + 0.75f;
        float height = 0.95f + 0.22f * (i % 3) + 0.035f * (float) Math.sin(time * 0.8f + i * 1.7f);
        float[] world = new float[4];
        Matrix.multiplyMV(world, 0, base, 0, new float[] {(float) Math.sin(angle) * ring, height, (float) Math.cos(angle) * ring, 1f}, 0);
        return new float[] {world[0], world[1], world[2]};
    }

    /** QA pictures: every card as it floats before it is opened. */
    static void addLabels(float[] base, float scale, float time, float[] eye, ArModels.Ready ready, List<ArWigwam.Quad> quads) {
        for (int i = 0; i < CARDS.length; i++) {
            String key = labelTexture(CARDS[i]);
            if (!ready.has(key)) continue;
            float[] point = cardPoint(base, scale, i, time);
            quads.add(new ArWigwam.Quad(ArMonument.facing(point, eye, LABEL_WIDTH, LABEL_WIDTH * LABEL_ASPECT), point, key, 0.96f, 0f));
        }
    }

    /** A card's face as it floats before it is opened: its kicker over its title, on dark glass with a shell-white edge. */
    private static Bitmap cardFace(Card card) {
        return face(card.tag, card.title);
    }

    static Bitmap face(String kicker, String name) {
        int width = 512;
        int height = Math.round(width * LABEL_ASPECT);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.argb(218, 22, 20, 26));
        canvas.drawRoundRect(new RectF(0, 0, width, height), 30, 30, back);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(4);
        edge.setColor(Color.rgb(238, 232, 220));
        canvas.drawRoundRect(new RectF(2, 2, width - 2, height - 2), 28, 28, edge);
        // The quahog's purple, along the top edge.
        Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
        band.setColor(Color.rgb(122, 64, 140));
        canvas.drawRect(30, 6, width - 30, 12, band);
        TextPaint tag = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tag.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        tag.setTextSize(25);
        tag.setLetterSpacing(0.06f);
        tag.setColor(Color.rgb(196, 160, 214));
        TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        title.setTextSize(44);
        title.setColor(Color.WHITE);
        int pad = 26;
        canvas.drawText(kicker, pad, pad + 28, tag);
        StaticLayout lines = titleLines(name, title, width - pad * 2);
        if (lines.getLineCount() > 1) {
            title.setTextSize(38);
            lines = titleLines(name, title, width - pad * 2);
        }
        canvas.save();
        canvas.translate(pad, pad + 44);
        lines.draw(canvas);
        canvas.restore();
        return bitmap;
    }

    private static StaticLayout titleLines(String text, TextPaint paint, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(2).setLineSpacing(0f, 0.95f).build();
    }

    /** The atlas (built with the mesh, off the GL thread, so the two are ready together), or a card's face. */
    static Bitmap texture(String key) {
        if (key.startsWith(CARD_TEXTURE)) {
            String name = key.substring(CARD_TEXTURE.length());
            for (Card card : CARDS) if (card.key.equals(name)) return cardFace(card);
            throw new IllegalArgumentException(key);
        }
        load();
        return atlas();
    }

    // ---- The mesh ----

    private static volatile ArGl.Mesh[] parts;

    private static synchronized void load() {
        if (parts == null) parts = build();
    }

    /** Lets go of the mesh kept between AR visits; the next visit builds it again (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        parts = null;
    }

    /**
     * Its draws, once its atlas is ready: the soil, shells, stone and bone matte, and the shells'
     * polished insides with a soft highlight. Its shadow falls on the ground from the same light
     * as the other placed things'.
     */
    static void addMeshes(float[] base, float scale, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArGl.Mesh[] loaded = parts;
        if (loaded == null || !ready.has(TEXTURE)) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {model[4] / scale, model[5] / scale, model[6] / scale};
        for (int i = 0; i < loaded.length; i++) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(loaded[i], model, TEXTURE);
            draw.ambient = 0.6f;
            if (i == 1) {
                draw.gloss = 0.2f;
                draw.shine = 30f;
            }
            draw.shadow(foot, up, ArGl.SUN, 1.6f * scale, 0.3f);
            meshes.add(draw);
        }
    }

    /** Where the mound's foot reaches at angle a (metres; x = cos a, z = sin a). */
    private static float footAt(double a) {
        return RADIUS * (1f + 0.035f * (float) Math.sin(3 * a + 1.1) + 0.02f * (float) Math.sin(5 * a + 0.4));
    }

    /** The heap's height at (x, z) (metres): an even rounded dome, 0 beyond its foot. */
    static float surfaceAt(float x, float z) {
        double a = Math.atan2(z, x);
        float t = (float) Math.hypot(x, z) / footAt(a);
        if (t >= 1f) return 0f;
        float body = (float) Math.pow(1f - t * t, 1.15);
        float lumps = 1f + 0.025f * (float) Math.sin(x * 9f + z * 4f) + 0.015f * (float) Math.sin(x * 17f - z * 13f + 1f);
        return HEIGHT * body * lumps;
    }

    /** Where the soil atlas is sampled for a point on the mound: by how far out it is towards the foot. */
    private static float[] soilUv(float x, float z) {
        double a = Math.atan2(z, x);
        float t = (float) Math.hypot(x, z) / footAt(a);
        return new float[] {0.25f + 0.245f * t * (float) Math.cos(a), 0.25f + 0.245f * t * (float) Math.sin(a)};
    }

    /** Which way a face's normal should point, from its middle (a piece's outside). */
    private interface Outward {
        void at(float x, float y, float z, float[] out);
    }

    /** Vertices (position, normal, texture coordinates) and triangles, gathered piece by piece. */
    private static final class Builder {
        float[] data = new float[8 * 8192];
        int[] index = new int[3 * 8192];
        int vertices;
        int indices;

        int vertex(float x, float y, float z, float u, float v) {
            if ((vertices + 1) * 8 > data.length) data = Arrays.copyOf(data, data.length * 2);
            int o = vertices * 8;
            data[o] = x;
            data[o + 1] = y;
            data[o + 2] = z;
            data[o + 3] = 0f;
            data[o + 4] = 0f;
            data[o + 5] = 0f;
            data[o + 6] = u;
            data[o + 7] = v;
            return vertices++;
        }

        int copy(int from) {
            int o = from * 8;
            return vertex(data[o], data[o + 1], data[o + 2], data[o + 6], data[o + 7]);
        }

        void triangle(int a, int b, int c) {
            if (indices + 3 > index.length) index = Arrays.copyOf(index, index.length * 2);
            index[indices++] = a;
            index[indices++] = b;
            index[indices++] = c;
        }

        /** Smooth normals for triangles from triangle `from` on, each face's turned towards outward at its middle. */
        void normals(int fromVertex, int fromIndex, Outward outward) {
            float[] out = new float[3];
            for (int t = fromIndex; t < indices; t += 3) {
                int a = index[t] * 8;
                int b = index[t + 1] * 8;
                int c = index[t + 2] * 8;
                float ux = data[b] - data[a];
                float uy = data[b + 1] - data[a + 1];
                float uz = data[b + 2] - data[a + 2];
                float vx = data[c] - data[a];
                float vy = data[c + 1] - data[a + 1];
                float vz = data[c + 2] - data[a + 2];
                float nx = uy * vz - uz * vy;
                float ny = uz * vx - ux * vz;
                float nz = ux * vy - uy * vx;
                outward.at((data[a] + data[b] + data[c]) / 3f, (data[a + 1] + data[b + 1] + data[c + 1]) / 3f,
                    (data[a + 2] + data[b + 2] + data[c + 2]) / 3f, out);
                if (nx * out[0] + ny * out[1] + nz * out[2] < 0f) {
                    nx = -nx;
                    ny = -ny;
                    nz = -nz;
                }
                for (int k : new int[] {a, b, c}) {
                    data[k + 3] += nx;
                    data[k + 4] += ny;
                    data[k + 5] += nz;
                }
            }
            for (int v = fromVertex; v < vertices; v++) {
                int o = v * 8;
                float length = (float) Math.sqrt(data[o + 3] * data[o + 3] + data[o + 4] * data[o + 4] + data[o + 5] * data[o + 5]);
                if (length < 1e-12f) {
                    data[o + 4] = 1f;
                    continue;
                }
                data[o + 3] /= length;
                data[o + 4] /= length;
                data[o + 5] /= length;
            }
        }

        /** Moves the vertices from `from` on by m (turning their normals with it). */
        void transform(int from, float[] m) {
            float[] p = new float[4];
            float[] q = new float[4];
            for (int v = from; v < vertices; v++) {
                int o = v * 8;
                p[0] = data[o];
                p[1] = data[o + 1];
                p[2] = data[o + 2];
                p[3] = 1f;
                Matrix.multiplyMV(q, 0, m, 0, p, 0);
                data[o] = q[0];
                data[o + 1] = q[1];
                data[o + 2] = q[2];
                p[0] = data[o + 3];
                p[1] = data[o + 4];
                p[2] = data[o + 5];
                p[3] = 0f;
                Matrix.multiplyMV(q, 0, m, 0, p, 0);
                float length = (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2]);
                if (length > 1e-12f) {
                    data[o + 3] = q[0] / length;
                    data[o + 4] = q[1] / length;
                    data[o + 5] = q[2] / length;
                }
            }
        }

        ArGl.Mesh mesh() {
            if (vertices > 65535) throw new IllegalStateException("midden part has " + vertices + " vertices");
            short[] triangles = new short[indices];
            for (int i = 0; i < indices; i++) triangles[i] = (short) index[i];
            return new ArGl.Mesh(Arrays.copyOf(data, vertices * 8), triangles);
        }
    }

    private static final Outward UP = (x, y, z, out) -> {
        out[0] = 0f;
        out[1] = 1f;
        out[2] = 0f;
    };
    private static final Outward DOWN = (x, y, z, out) -> {
        out[0] = 0f;
        out[1] = -1f;
        out[2] = 0f;
    };
    // Away from the long axis (x), for shells and bones built round it.
    private static final Outward ROUND_X = (x, y, z, out) -> {
        out[0] = 0f;
        out[1] = y;
        out[2] = z;
    };
    private static final Outward FROM_MIDDLE = (x, y, z, out) -> {
        out[0] = x;
        out[1] = y;
        out[2] = z;
    };

    // The shells that lie as single valves, and where each one's outside and inside are in the atlas
    // (a cell's top-left; cells are a quarter of the atlas across). A scallop's inside is a soft clam's.
    private static final int QUAHOG = 0;
    private static final int CLAM = 1;
    private static final int OYSTER = 2;
    private static final int SCALLOP = 3;
    private static final float CELL = 0.25f;
    private static final float[][] OUTSIDE = {{0f, 0.5f}, {0.25f, 0.75f}, {0.5f, 0.5f}, {0f, 0.75f}};
    private static final float[][] INSIDE = {{0.25f, 0.5f}, {0.25f, 0.75f}, {0.75f, 0.5f}, {0.25f, 0.75f}};
    // Half its width, half its length (hinge to lip) and how high it domes, as fractions of its size.
    private static final float[][] SHAPE = {{0.5f, 0.45f, 0.17f}, {0.5f, 0.29f, 0.11f}, {0.34f, 0.5f, 0.09f}, {0.5f, 0.47f, 0.1f}};
    private static final float[] COLUMELLA = {0.25f, 0.75f};

    /** How far a kind's outline reaches at angle a, 0 to 1 (sin a = -1 is the hinge). */
    private static float outline(int kind, double a, float wobble) {
        float s = (float) Math.sin(a);
        switch (kind) {
            case QUAHOG:
                return 1f - 0.08f * Math.max(0f, -s);
            case OYSTER:
                return 0.86f + 0.1f * (float) Math.sin(3 * a + wobble) + 0.05f * (float) Math.sin(7 * a + 2 * wobble);
            case SCALLOP:
                // A round fan cut straight across at its hinge.
                return s < -0.1f ? Math.min(1f, 0.72f / -s) : 1f;
            default:
                return 1f;
        }
    }

    /**
     * One valve of a kind (or a broken piece of one, from angle a0 through span), size across,
     * lying in its own space with its rim on y = 0 and its back doming up: its outside into outer,
     * its inside into inner, and the thin edge between them into outer. Returns where its vertices
     * begin in each builder, for moving it into place.
     */
    private static void valve(Builder outer, Builder inner, int kind, float size, double a0, double span, float wobble, float[] m) {
        boolean whole = span >= Math.PI * 2 - 1e-3;
        int rings = whole ? 5 : 3;
        int segments = whole ? 14 : Math.max(3, (int) Math.round(span / (Math.PI * 2) * 14));
        int columns = whole ? segments : segments + 1;
        float halfWide = SHAPE[kind][0] * size;
        float halfLong = SHAPE[kind][1] * size;
        float dome = SHAPE[kind][2] * size;
        float thick = Math.max(0.0015f, 0.1f * dome);
        int outerFrom = outer.vertices;
        int outerIndex = outer.indices;
        int innerFrom = inner.vertices;
        int innerIndex = inner.indices;
        int[][] o = new int[rings + 1][];
        int[][] n = new int[rings + 1][];
        for (int r = 0; r <= rings; r++) {
            int count = r == 0 ? 1 : columns;
            o[r] = new int[count];
            n[r] = new int[count];
            for (int c = 0; c < count; c++) {
                double a = a0 + (whole ? span * c / segments : span * c / segments);
                float radius = r / (float) rings;
                float reach = r == 0 ? 0f : radius * outline(kind, a, wobble);
                float p = reach * (float) Math.cos(a);
                float q = reach * (float) Math.sin(a);
                float rise = (float) Math.pow(Math.max(0f, 1f - radius * radius), 0.9) * (1f - 0.25f * q);
                if (kind == SCALLOP) rise *= 1f + 0.22f * radius * (float) Math.cos(a * 20);
                if (kind == OYSTER) rise *= 1f + 0.3f * (float) Math.sin(p * 9 + wobble) * (float) Math.sin(q * 7 + 1);
                float x = p * halfWide;
                float z = q * halfLong;
                float y = dome * rise;
                o[r][c] = outer.vertex(x, y, z, OUTSIDE[kind][0] + CELL * (0.5f + 0.46f * p), OUTSIDE[kind][1] + CELL * (0.5f + 0.46f * q));
                n[r][c] = inner.vertex(x, y - thick, z, INSIDE[kind][0] + CELL * (0.5f - 0.46f * p), INSIDE[kind][1] + CELL * (0.5f + 0.46f * q));
            }
        }
        for (int r = 0; r < rings; r++) {
            for (int c = 0; c < segments; c++) {
                int c1 = whole ? (c + 1) % columns : c + 1;
                if (r == 0) {
                    outer.triangle(o[0][0], o[1][c], o[1][c1]);
                    inner.triangle(n[0][0], n[1][c1], n[1][c]);
                } else {
                    outer.triangle(o[r][c], o[r + 1][c], o[r + 1][c1]);
                    outer.triangle(o[r][c], o[r + 1][c1], o[r][c1]);
                    inner.triangle(n[r][c], n[r + 1][c1], n[r + 1][c]);
                    inner.triangle(n[r][c], n[r][c1], n[r + 1][c1]);
                }
            }
        }
        outer.normals(outerFrom, outerIndex, UP);
        inner.normals(innerFrom, innerIndex, DOWN);
        // The edge all round: the lip, and a broken piece's broken sides too.
        int rimFrom = outer.vertices;
        int rimIndex = outer.indices;
        java.util.List<int[]> loop = new java.util.ArrayList<>();
        if (whole) {
            for (int c = 0; c <= segments; c++) loop.add(new int[] {o[rings][c % columns], n[rings][c % columns]});
        } else {
            loop.add(new int[] {o[0][0], n[0][0]});
            for (int r = 1; r <= rings; r++) loop.add(new int[] {o[r][0], n[r][0]});
            for (int c = 1; c < columns; c++) loop.add(new int[] {o[rings][c], n[rings][c]});
            for (int r = rings - 1; r >= 1; r--) loop.add(new int[] {o[r][columns - 1], n[r][columns - 1]});
            loop.add(new int[] {o[0][0], n[0][0]});
        }
        float[] middle = new float[2];
        for (int v = outerFrom; v < rimFrom; v++) {
            middle[0] += outer.data[v * 8];
            middle[1] += outer.data[v * 8 + 2];
        }
        middle[0] /= Math.max(1, rimFrom - outerFrom);
        middle[1] /= Math.max(1, rimFrom - outerFrom);
        for (int i = 0; i + 1 < loop.size(); i++) {
            int a = outer.copy(loop.get(i)[0]);
            int b = outer.copy(loop.get(i + 1)[0]);
            int bi = outer.vertex(inner.data[loop.get(i + 1)[1] * 8], inner.data[loop.get(i + 1)[1] * 8 + 1], inner.data[loop.get(i + 1)[1] * 8 + 2],
                outer.data[b * 8 + 6], outer.data[b * 8 + 7]);
            int ai = outer.vertex(inner.data[loop.get(i)[1] * 8], inner.data[loop.get(i)[1] * 8 + 1], inner.data[loop.get(i)[1] * 8 + 2],
                outer.data[a * 8 + 6], outer.data[a * 8 + 7]);
            outer.triangle(a, b, bi);
            outer.triangle(a, bi, ai);
        }
        float mx = middle[0];
        float mz = middle[1];
        outer.normals(rimFrom, rimIndex, (x, y, z, out) -> {
            out[0] = x - mx;
            out[1] = 0f;
            out[2] = z - mz;
        });
        outer.transform(outerFrom, m);
        inner.transform(innerFrom, m);
    }

    /**
     * A shape turned round the x axis (a whelk, a columella, a bone), length long: radius(t, angle)
     * as a fraction of the length, t from 0 at one end to 1 at the other; closed at both ends.
     * The atlas cell's u runs round it and v along it.
     */
    private interface Profile {
        float radius(float t, double angle);
    }

    private static void turned(Builder into, float length, int steps, int segments, Profile profile, float u0, float v0, float uSpan, float vSpan,
                               float[] m) {
        int from = into.vertices;
        int fromIndex = into.indices;
        int[][] ring = new int[steps + 1][segments + 1];
        for (int s = 0; s <= steps; s++) {
            float t = s / (float) steps;
            for (int c = 0; c <= segments; c++) {
                double angle = Math.PI * 2 * c / segments;
                float r = profile.radius(t, angle) * length;
                ring[s][c] = into.vertex((t - 0.5f) * length, r * (float) Math.cos(angle), r * (float) Math.sin(angle),
                    u0 + uSpan * c / segments, v0 + vSpan * (1f - t));
            }
        }
        int start = into.vertex(-0.5f * length, 0f, 0f, u0 + uSpan / 2f, v0 + vSpan);
        int end = into.vertex(0.5f * length, 0f, 0f, u0 + uSpan / 2f, v0);
        for (int s = 0; s < steps; s++) {
            for (int c = 0; c < segments; c++) {
                into.triangle(ring[s][c], ring[s + 1][c], ring[s + 1][c + 1]);
                into.triangle(ring[s][c], ring[s + 1][c + 1], ring[s][c + 1]);
            }
        }
        for (int c = 0; c < segments; c++) {
            into.triangle(start, ring[0][c + 1], ring[0][c]);
            into.triangle(end, ring[steps][c], ring[steps][c + 1]);
        }
        into.normals(from, fromIndex, (x, y, z, out) -> {
            float axial = Math.abs(x) > 0.49f * length ? Math.signum(x) : 0f;
            out[0] = axial;
            out[1] = y;
            out[2] = z;
        });
        into.transform(from, m);
    }

    /** A lump of stone, charcoal or the like: a rough ball, flattened, its atlas a region of the given size. */
    private static void lump(Builder into, float size, float flatten, float rough, Random random, float u0, float v0, float uSpan, float vSpan,
                             float[] m) {
        int from = into.vertices;
        int fromIndex = into.indices;
        float g = (1f + (float) Math.sqrt(5)) / 2f;
        float[][] corners = {
            {-1, g, 0}, {1, g, 0}, {-1, -g, 0}, {1, -g, 0}, {0, -1, g}, {0, 1, g}, {0, -1, -g}, {0, 1, -g},
            {g, 0, -1}, {g, 0, 1}, {-g, 0, -1}, {-g, 0, 1},
        };
        int[][] faces = {
            {0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
            {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1},
        };
        // One subdivision (42 corners), each pushed in or out a little.
        java.util.List<float[]> points = new java.util.ArrayList<>();
        for (float[] c : corners) points.add(unit(c[0], c[1], c[2]));
        java.util.Map<Long, Integer> halves = new java.util.HashMap<>();
        java.util.List<int[]> split = new java.util.ArrayList<>();
        for (int[] f : faces) {
            int ab = half(points, halves, f[0], f[1]);
            int bc = half(points, halves, f[1], f[2]);
            int ca = half(points, halves, f[2], f[0]);
            split.add(new int[] {f[0], ab, ca});
            split.add(new int[] {f[1], bc, ab});
            split.add(new int[] {f[2], ca, bc});
            split.add(new int[] {ab, bc, ca});
        }
        int[] ids = new int[points.size()];
        for (int i = 0; i < points.size(); i++) {
            float[] p = points.get(i);
            float push = 1f + rough * (random.nextFloat() * 2f - 1f);
            float r = size * 0.5f * push;
            ids[i] = into.vertex(p[0] * r, p[1] * r * flatten, p[2] * r, u0 + uSpan * (0.5f + 0.45f * p[0]), v0 + vSpan * (0.5f + 0.45f * p[2]));
        }
        for (int[] f : split) into.triangle(ids[f[0]], ids[f[1]], ids[f[2]]);
        into.normals(from, fromIndex, FROM_MIDDLE);
        into.transform(from, m);
    }

    private static float[] unit(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[] {x / l, y / l, z / l};
    }

    private static int half(java.util.List<float[]> points, java.util.Map<Long, Integer> halves, int a, int b) {
        long key = a < b ? ((long) a << 32) | b : ((long) b << 32) | a;
        Integer known = halves.get(key);
        if (known != null) return known;
        float[] p = points.get(a);
        float[] q = points.get(b);
        points.add(unit(p[0] + q[0], p[1] + q[1], p[2] + q[2]));
        halves.put(key, points.size() - 1);
        return points.size() - 1;
    }

    /**
     * Where a piece goes: at (x, z) on the heap, lifted along the surface's normal by lift, tipped
     * by tilt degrees, turned by yaw, upside down if flip (its own space is already in metres).
     */
    private static float[] pose(float x, float z, float lift, float tilt, float yaw, boolean flip, Random random) {
        float e = 0.02f;
        float dx = (surfaceAt(x + e, z) - surfaceAt(x - e, z)) / (2 * e);
        float dz = (surfaceAt(x, z + e) - surfaceAt(x, z - e)) / (2 * e);
        float y = surfaceAt(x, z);
        float[] normal = {-dx, 1f, -dz};
        normal = unit(normal[0], normal[1], normal[2]);
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, x + normal[0] * lift, y + normal[1] * lift, z + normal[2] * lift);
        float angle = (float) Math.toDegrees(Math.acos(Math.max(-1f, Math.min(1f, normal[1]))));
        if (angle > 0.01f) Matrix.rotateM(m, 0, angle, normal[2], 0f, -normal[0]);
        double around = random.nextDouble() * Math.PI * 2;
        Matrix.rotateM(m, 0, tilt, (float) Math.cos(around), 0f, (float) Math.sin(around));
        Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f);
        if (flip) Matrix.rotateM(m, 0, 180f, 1f, 0f, 0f);
        return m;
    }

    /** A place on the heap for a piece, spread evenly over it, a few spilled just beyond its foot. */
    private static float[] spot(Random random, float spill) {
        double a = random.nextDouble() * Math.PI * 2;
        float t = random.nextFloat() < spill ? 1f + 0.18f * random.nextFloat() : 0.96f * (float) Math.sqrt(random.nextFloat());
        float reach = t * footAt(a);
        return new float[] {reach * (float) Math.cos(a), reach * (float) Math.sin(a)};
    }

    private static ArGl.Mesh[] build() {
        long started = android.os.SystemClock.uptimeMillis();
        Random random = new Random(SEED);
        Builder matte = new Builder();
        Builder shiny = new Builder();
        addMound(matte);
        // A few fire-cracked stones and bits of charcoal from cooking fires, and bones.
        for (int i = 0; i < 6; i++) {
            float[] at = spot(random, 0.15f);
            float size = 0.06f + 0.04f * random.nextFloat();
            lump(matte, size, 0.6f, 0.25f, random, 0.75f, 0.75f, 0.125f, 0.25f,
                pose(at[0], at[1], -0.2f * size, 20f * random.nextFloat(), 360f * random.nextFloat(), false, random));
        }
        for (int i = 0; i < 10; i++) {
            float[] at = spot(random, 0f);
            float size = 0.02f + 0.02f * random.nextFloat();
            lump(matte, size, 0.6f, 0.35f, random, 0.875f, 0.75f, 0.125f, 0.125f,
                pose(at[0], at[1], -0.15f * size, 25f * random.nextFloat(), 360f * random.nextFloat(), false, random));
        }
        for (int i = 0; i < 3; i++) {
            float[] at = spot(random, 0.05f);
            float length = 0.06f + 0.04f * random.nextFloat();
            turned(matte, length, 10, 8, (t, angle) -> 0.06f * (1f + 0.7f * (float) (Math.exp(-Math.pow(t / 0.1f, 2)) + Math.exp(-Math.pow((1f - t) / 0.1f, 2)))),
                0.875f, 0.875f, 0.125f, 0.125f,
                pose(at[0], at[1], 0.02f * length, 10f * random.nextFloat(), 360f * random.nextFloat(), false, random));
        }
        // Whole valves of Long Island's shellfish, shown a little larger than life so they read from
        // a few steps away: quahogs, soft clams, oysters and bay scallops, many lying open.
        int[][] counts = {{QUAHOG, 104}, {CLAM, 62}, {OYSTER, 72}, {SCALLOP, 54}};
        float[][] sizes = {{0.095f, 0.035f}, {0.085f, 0.03f}, {0.11f, 0.05f}, {0.08f, 0.02f}};
        float[] open = {0.5f, 0.5f, 0.45f, 0.45f};
        for (int[] kindCount : counts) {
            int kind = kindCount[0];
            for (int i = 0; i < kindCount[1]; i++) {
                float[] at = spot(random, 0.08f);
                float size = sizes[kind][0] + sizes[kind][1] * random.nextFloat();
                boolean up = random.nextFloat() < open[kind];
                float dome = SHAPE[kind][2] * size;
                valve(matte, shiny, kind, size, 0.0, Math.PI * 2, random.nextFloat() * 6f,
                    pose(at[0], at[1], up ? dome + 0.004f : -0.3f * dome, 18f * random.nextFloat(), 360f * random.nextFloat(), up, random));
            }
        }
        // A few broken halves.
        for (int i = 0; i < 50; i++) {
            int kind = random.nextInt(4);
            float[] at = spot(random, 0.1f);
            float size = sizes[kind][0] * (0.8f + 0.3f * random.nextFloat());
            boolean up = random.nextBoolean();
            float dome = SHAPE[kind][2] * size;
            valve(matte, shiny, kind, size, random.nextDouble() * Math.PI * 2, Math.toRadians(150 + 60 * random.nextFloat()), random.nextFloat() * 6f,
                pose(at[0], at[1], up ? dome + 0.004f : -0.35f * dome, 25f * random.nextFloat(), 360f * random.nextFloat(), up, random));
        }
        // The white cores (columellae) of whelk shells, which white wampum was cut from.
        for (int i = 0; i < 5; i++) {
            float[] at = spot(random, 0.05f);
            float length = 0.07f + 0.03f * random.nextFloat();
            float twist = random.nextFloat() * 6f;
            turned(matte, length, 10, 10, (t, angle) -> 0.085f * (1f + 0.22f * (float) Math.sin(2 * angle + t * 14 + twist))
                    * (0.55f + 0.45f * (float) Math.sin(Math.PI * Math.min(1f, 0.15f + t * 0.85f))),
                COLUMELLA[0], COLUMELLA[1], CELL, CELL,
                pose(at[0], at[1], 0.04f * length, 12f * random.nextFloat(), 360f * random.nextFloat(), false, random));
        }
        ArGl.Mesh[] built = {matte.mesh(), shiny.mesh()};
        android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "Shell midden built: %d + %d vertices, %d + %d triangles in %d ms",
            matte.vertices, shiny.vertices, matte.indices / 3, shiny.indices / 3, android.os.SystemClock.uptimeMillis() - started));
        return built;
    }

    /** The heap: one even dome over the whole disc. */
    private static void addMound(Builder into) {
        int rings = 24;
        int segments = 64;
        int from = into.vertices;
        int fromIndex = into.indices;
        int[][] ids = new int[rings + 1][];
        for (int r = 0; r <= rings; r++) {
            int count = r == 0 ? 1 : segments;
            ids[r] = new int[count];
            for (int c = 0; c < count; c++) {
                double a = Math.PI * 2 * c / segments;
                float t = r / (float) rings;
                float x = t * footAt(a) * (float) Math.cos(a);
                float z = t * footAt(a) * (float) Math.sin(a);
                float[] uv = soilUv(x, z);
                ids[r][c] = into.vertex(x, surfaceAt(x, z), z, uv[0], uv[1]);
            }
        }
        for (int r = 0; r < rings; r++) {
            for (int c = 0; c < segments; c++) {
                int c1 = (c + 1) % segments;
                if (r == 0) {
                    into.triangle(ids[0][0], ids[1][c], ids[1][c1]);
                    continue;
                }
                into.triangle(ids[r][c], ids[r + 1][c], ids[r + 1][c1]);
                into.triangle(ids[r][c], ids[r + 1][c1], ids[r][c1]);
            }
        }
        into.normals(from, fromIndex, UP);
    }

    // ---- The atlas ----

    private static final int SIZE = 1024;

    /**
     * The atlas, painted: the heap's crushed shell (top left; a disc whose ragged edge is cut away
     * where it meets the ground), then the shells' outsides and insides, and stone, charcoal and
     * bone (each a quarter of the atlas across, below). The top right is unused.
     */
    private static Bitmap atlas() {
        Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(SEED + 1);
        paintSoil(canvas, random);
        cutSoilEdge(bitmap, random);
        int cell = SIZE / 4;
        paintValve(canvas, random, 0, 2 * cell, QUAHOG, false);
        paintValve(canvas, random, cell, 2 * cell, QUAHOG, true);
        paintValve(canvas, random, 2 * cell, 2 * cell, OYSTER, false);
        paintValve(canvas, random, 3 * cell, 2 * cell, OYSTER, true);
        paintValve(canvas, random, 0, 3 * cell, SCALLOP, false);
        paintValve(canvas, random, cell, 3 * cell, CLAM, false);
        paintStoneCharcoalBone(canvas, random, 3 * cell, 3 * cell);
        return bitmap;
    }

    private static int shade(int colour, float by) {
        return Color.rgb(clamp(Color.red(colour) * by), clamp(Color.green(colour) * by), clamp(Color.blue(colour) * by));
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /**
     * The heap's surface: crushed shell, pale grey and cream with broken bits of white, grey and a
     * little purple, and a little dark earth showing between them.
     */
    private static void paintSoil(Canvas canvas, Random random) {
        int half = SIZE / 2;
        canvas.save();
        canvas.clipRect(0, 0, half, half);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.rgb(150, 142, 128));
        canvas.drawRect(0, 0, half, half, paint);
        int[] earth = {Color.rgb(96, 82, 64), Color.rgb(120, 106, 86), Color.rgb(138, 128, 112), Color.rgb(84, 72, 58)};
        for (int i = 0; i < 1200; i++) {
            paint.setColor(earth[random.nextInt(earth.length)]);
            paint.setAlpha(110 + random.nextInt(100));
            canvas.drawCircle(random.nextFloat() * half, random.nextFloat() * half, 1.5f + random.nextFloat() * 6f, paint);
        }
        int[] crumbs = {Color.rgb(240, 237, 230), Color.rgb(226, 222, 212), Color.rgb(204, 198, 186), Color.rgb(232, 222, 198),
            Color.rgb(176, 170, 160), Color.rgb(214, 206, 192), Color.rgb(132, 82, 146)};
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(0.8f);
        for (int i = 0; i < 9000; i++) {
            int colour = crumbs[random.nextInt(crumbs.length - 1)];
            if (random.nextInt(40) == 0) colour = crumbs[crumbs.length - 1];
            paint.setColor(colour);
            paint.setAlpha(255);
            float x = random.nextFloat() * half;
            float y = random.nextFloat() * half;
            float w = colour == crumbs[crumbs.length - 1] ? 1.2f + random.nextFloat() * 2.5f : 1.5f + random.nextFloat() * random.nextFloat() * 8f;
            canvas.save();
            canvas.rotate(random.nextFloat() * 180f, x, y);
            RectF bit = new RectF(x - w, y - w * 0.6f, x + w, y + w * 0.6f);
            canvas.drawOval(bit, paint);
            edge.setColor(shade(colour, 0.7f));
            canvas.drawArc(bit, 20, 140, false, edge);
            canvas.restore();
        }
        // A few flecks of charcoal.
        for (int i = 0; i < 120; i++) {
            paint.setColor(Color.rgb(30, 26, 24));
            canvas.drawCircle(random.nextFloat() * half, random.nextFloat() * half, 0.8f + random.nextFloat() * 1.8f, paint);
        }
        // Thin dry grass at its foot.
        Paint grass = new Paint(Paint.ANTI_ALIAS_FLAG);
        grass.setStrokeWidth(1.4f);
        for (int i = 0; i < 500; i++) {
            float a = random.nextFloat() * 6.283f;
            float t = 0.8f + 0.17f * random.nextFloat();
            float x = half / 2f + t * 250f * (float) Math.cos(a);
            float y = half / 2f + t * 250f * (float) Math.sin(a);
            grass.setColor(random.nextBoolean() ? Color.rgb(132, 120, 76) : Color.rgb(98, 104, 60));
            float l = 4f + random.nextFloat() * 9f;
            float d = random.nextFloat() * 6.283f;
            canvas.drawLine(x, y, x + l * (float) Math.cos(d), y + l * (float) Math.sin(d), grass);
        }
        canvas.restore();
    }

    /** Clears the soil disc beyond a ragged edge (the shader drops what is under half opaque), so the mound's foot ends in crumbs, not a circle. */
    private static void cutSoilEdge(Bitmap bitmap, Random random) {
        int half = SIZE / 2;
        int[] pixels = new int[half * half];
        bitmap.getPixels(pixels, 0, half, 0, 0, half, half);
        float centre = 0.25f * SIZE;
        float reach = 0.245f * SIZE;
        float phase = random.nextFloat() * 6f;
        for (int y = 0; y < half; y++) {
            for (int x = 0; x < half; x++) {
                float dx = x + 0.5f - centre;
                float dy = y + 0.5f - centre;
                float t = (float) Math.hypot(dx, dy) / reach;
                double a = Math.atan2(dy, dx);
                float edge = 0.95f + 0.02f * (float) Math.sin(a * 23 + phase) + 0.015f * (float) Math.sin(a * 61 + 2 * phase)
                    + 0.01f * (random.nextFloat() * 2f - 1f);
                if (t > edge) pixels[y * half + x] = 0;
            }
        }
        bitmap.setPixels(pixels, 0, half, 0, 0, half, half);
    }

    /** The outline of a valve in its cell, as the mesh samples it (0.46 of the cell out from its middle). */
    private static Path valvePath(int kind, float cx, float cy, float reach, float wobble) {
        Path path = new Path();
        for (int i = 0; i <= 96; i++) {
            double a = Math.PI * 2 * i / 96;
            float r = reach * outline(kind, a, wobble);
            float x = cx + r * (float) Math.cos(a);
            float y = cy + r * (float) Math.sin(a);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    /**
     * A valve's outside (growth rings out from its hinge) or inside (smooth and polished; the
     * quahog's with its purple edge). The whole cell is filled first with the shell's edge colour,
     * so nothing else bleeds in at its rim.
     */
    private static void paintValve(Canvas canvas, Random random, int left, int top, int kind, boolean inside) {
        int cell = SIZE / 4;
        float cx = left + cell / 2f;
        float cy = top + cell / 2f;
        float reach = 0.5f * cell;
        canvas.save();
        canvas.clipRect(left, top, left + cell, top + cell);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int base;
        int ring;
        switch (kind) {
            case QUAHOG:
                base = inside ? Color.rgb(242, 239, 232) : Color.rgb(206, 200, 188);
                ring = Color.rgb(150, 142, 128);
                break;
            case OYSTER:
                base = inside ? Color.rgb(232, 230, 224) : Color.rgb(138, 130, 116);
                ring = Color.rgb(96, 90, 78);
                break;
            case SCALLOP:
                base = Color.rgb(196, 140, 88);
                ring = Color.rgb(150, 98, 56);
                break;
            default:
                base = Color.rgb(228, 223, 212);
                ring = Color.rgb(170, 162, 148);
                break;
        }
        paint.setColor(base);
        canvas.drawRect(left, top, left + cell, top + cell, paint);
        float hingeX = cx;
        float hingeY = cy - reach * 0.9f;
        if (!inside) {
            if (kind == SCALLOP) {
                // Ribs fanning out from the hinge, light and dark, with a mottle of red-brown.
                for (int i = 0; i < 40; i++) {
                    double a = Math.toRadians(20 + 140.0 * i / 39);
                    paint.setColor(i % 2 == 0 ? Color.rgb(222, 176, 124) : Color.rgb(150, 96, 54));
                    paint.setStrokeWidth(i % 2 == 0 ? 4.5f : 3f);
                    canvas.drawLine(hingeX, hingeY, hingeX + (float) Math.cos(a) * cell, hingeY + (float) Math.sin(a) * cell, paint);
                }
                for (int i = 0; i < 60; i++) {
                    paint.setColor(Color.argb(110, 140, 60, 40));
                    canvas.drawCircle(left + random.nextFloat() * cell, top + random.nextFloat() * cell, 2f + random.nextFloat() * 5f, paint);
                }
            }
            // Growth rings: the outline again and again, smaller towards the hinge.
            Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
            line.setStyle(Paint.Style.STROKE);
            int rings = kind == OYSTER ? 16 : 26;
            for (int i = 1; i <= rings; i++) {
                float f = i / (float) rings;
                line.setColor(ring);
                line.setAlpha(kind == SCALLOP ? 60 : 70 + random.nextInt(90));
                line.setStrokeWidth(kind == OYSTER ? 2.4f + random.nextFloat() * 2.5f : 0.8f + random.nextFloat() * 1.4f);
                canvas.save();
                canvas.translate(hingeX, hingeY);
                canvas.scale(f, f);
                canvas.translate(-hingeX, -hingeY);
                Path p = valvePath(kind, cx, cy, reach, random.nextFloat() * 0.6f);
                canvas.drawPath(p, line);
                canvas.restore();
            }
            if (kind == OYSTER) {
                // Rough layered scales and a greenish tinge.
                for (int i = 0; i < 90; i++) {
                    paint.setColor(random.nextBoolean() ? Color.argb(90, 92, 104, 84) : Color.argb(110, 190, 184, 170));
                    float x = left + random.nextFloat() * cell;
                    float y = top + random.nextFloat() * cell;
                    canvas.drawOval(new RectF(x - 9, y - 3, x + 9, y + 3), paint);
                }
            }
            if (kind == QUAHOG || kind == CLAM) {
                // Brownish skin worn thin, and the worn white beak.
                paint.setShader(new RadialGradient(cx, cy + reach * 0.2f, reach, new int[] {Color.argb(0, 150, 130, 100), Color.argb(80, 150, 128, 96)},
                    null, Shader.TileMode.CLAMP));
                canvas.drawRect(left, top, left + cell, top + cell, paint);
                paint.setShader(null);
                paint.setColor(Color.argb(160, 244, 242, 236));
                canvas.drawCircle(hingeX, hingeY + reach * 0.12f, reach * 0.12f, paint);
            }
        } else {
            // Its hollow: a little shadow deepest in the middle, under the hinge.
            paint.setShader(new RadialGradient(cx, cy - reach * 0.15f, reach, new int[] {Color.argb(46, 90, 84, 76), Color.argb(0, 90, 84, 76)},
                null, Shader.TileMode.CLAMP));
            canvas.drawRect(left, top, left + cell, top + cell, paint);
            paint.setShader(null);
            if (kind == QUAHOG) {
                // The purple wampum makers look for: a stain along one end of the inner margin
                // (the mesh mirrors the inside, so the shell's back end is the cell's left), deepest
                // at the edge, with a faint purple muscle scar near it.
                canvas.save();
                canvas.clipPath(valvePath(kind, cx, cy, reach, 0f));
                Paint purple = new Paint(Paint.ANTI_ALIAS_FLAG);
                purple.setStyle(Paint.Style.STROKE);
                purple.setStrokeCap(Paint.Cap.ROUND);
                for (int i = 0; i < 40; i++) {
                    float from = 70f + 140f * i / 40f;
                    float strength = (float) Math.sin(Math.PI * i / 39f);
                    for (int band = 0; band < 3; band++) {
                        float f = 1f - band * 0.07f;
                        purple.setColor(Color.argb(clamp(255 * strength * (1f - band * 0.3f)), 104, 52, 122));
                        purple.setStrokeWidth(reach * (0.16f - band * 0.04f));
                        RectF oval = new RectF(cx - reach * f, cy - reach * f, cx + reach * f, cy + reach * f);
                        canvas.drawArc(oval, from, 140f / 40f + 0.5f, false, purple);
                    }
                }
                canvas.restore();
                paint.setColor(Color.argb(45, 112, 62, 128));
                canvas.drawOval(new RectF(cx - reach * 0.66f, cy - reach * 0.44f, cx - reach * 0.32f, cy - reach * 0.06f), paint);
            } else if (kind == OYSTER) {
                // Pearly, with a dark muscle scar.
                for (int i = 0; i < 40; i++) {
                    paint.setColor(random.nextBoolean() ? Color.argb(40, 170, 200, 210) : Color.argb(40, 210, 190, 220));
                    float x = left + random.nextFloat() * cell;
                    float y = top + random.nextFloat() * cell;
                    canvas.drawOval(new RectF(x - 16, y - 6, x + 16, y + 6), paint);
                }
                paint.setColor(Color.argb(170, 84, 70, 92));
                canvas.drawOval(new RectF(cx + reach * 0.05f, cy + reach * 0.05f, cx + reach * 0.35f, cy + reach * 0.32f), paint);
            }
        }
        canvas.restore();
    }

    /** Fire-cracked rock (left half), charcoal (top right) and bone (bottom right). */
    private static void paintStoneCharcoalBone(Canvas canvas, Random random, int left, int top) {
        int cell = SIZE / 4;
        int halfCell = cell / 2;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        canvas.save();
        canvas.clipRect(left, top, left + halfCell, top + cell);
        paint.setColor(Color.rgb(124, 116, 104));
        canvas.drawRect(left, top, left + halfCell, top + cell, paint);
        for (int i = 0; i < 900; i++) {
            int pick = random.nextInt(5);
            paint.setColor(pick == 0 ? Color.rgb(196, 190, 180) : pick == 1 ? Color.rgb(64, 60, 56) : pick == 2 ? Color.rgb(150, 92, 70)
                : Color.rgb(108, 100, 90));
            canvas.drawCircle(left + random.nextFloat() * halfCell, top + random.nextFloat() * cell, 0.8f + random.nextFloat() * 2f, paint);
        }
        // Reddened and sooted by the fire, and cracked by it.
        for (int i = 0; i < 6; i++) {
            paint.setColor(i % 2 == 0 ? Color.argb(90, 150, 70, 46) : Color.argb(120, 20, 18, 16));
            canvas.drawCircle(left + random.nextFloat() * halfCell, top + random.nextFloat() * cell, 10f + random.nextFloat() * 20f, paint);
        }
        Paint crack = new Paint(Paint.ANTI_ALIAS_FLAG);
        crack.setColor(Color.rgb(34, 30, 28));
        crack.setStrokeWidth(1.6f);
        for (int i = 0; i < 8; i++) {
            float x = left + random.nextFloat() * halfCell;
            float y = top + random.nextFloat() * cell;
            for (int k = 0; k < 5; k++) {
                float nx = x + (random.nextFloat() - 0.5f) * 30f;
                float ny = y + (random.nextFloat() - 0.5f) * 30f;
                canvas.drawLine(x, y, nx, ny, crack);
                x = nx;
                y = ny;
            }
        }
        canvas.restore();
        canvas.save();
        canvas.clipRect(left + halfCell, top, left + cell, top + halfCell);
        paint.setColor(Color.rgb(20, 18, 17));
        canvas.drawRect(left + halfCell, top, left + cell, top + halfCell, paint);
        for (int i = 0; i < 80; i++) {
            paint.setColor(Color.argb(120, 90, 88, 86));
            float x = left + halfCell + random.nextFloat() * halfCell;
            float y = top + random.nextFloat() * halfCell;
            canvas.drawLine(x, y, x + 8, y + 2, paint);
        }
        canvas.restore();
        canvas.save();
        canvas.clipRect(left + halfCell, top + halfCell, left + cell, top + cell);
        paint.setColor(Color.rgb(222, 210, 184));
        canvas.drawRect(left + halfCell, top + halfCell, left + cell, top + cell, paint);
        for (int i = 0; i < 200; i++) {
            paint.setColor(Color.argb(90, 150, 132, 100));
            canvas.drawCircle(left + halfCell + random.nextFloat() * halfCell, top + halfCell + random.nextFloat() * halfCell, 0.8f + random.nextFloat() * 1.6f, paint);
        }
        canvas.restore();
    }

    /** The drawer's tile: a rounded heap of pale crushed shell, with an open quahog (purple on one side) and a scallop on it. */
    static Bitmap tile() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(SEED + 2);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path mound = new Path();
        mound.moveTo(14, 196);
        mound.cubicTo(52, 86, 204, 86, 242, 196);
        mound.close();
        paint.setShader(new LinearGradient(0, 100, 0, 200, Color.rgb(196, 190, 178), Color.rgb(140, 132, 118), Shader.TileMode.CLAMP));
        canvas.drawPath(mound, paint);
        paint.setShader(null);
        canvas.save();
        canvas.clipPath(mound);
        for (int i = 0; i < 110; i++) {
            float x = 24 + random.nextFloat() * 208;
            float y = 104 + random.nextFloat() * 92;
            float w = 5 + random.nextFloat() * 8;
            int pick = random.nextInt(6);
            paint.setColor(pick == 0 ? Color.rgb(150, 142, 128) : pick == 1 ? Color.rgb(222, 210, 186) : Color.rgb(242, 239, 232));
            canvas.save();
            canvas.rotate(random.nextFloat() * 180f, x, y);
            canvas.drawOval(new RectF(x - w, y - w * 0.7f, x + w, y + w * 0.7f), paint);
            canvas.restore();
        }
        canvas.restore();
        // A quahog lying open: white inside, purple along one end.
        RectF quahog = new RectF(122, 116, 186, 166);
        paint.setColor(Color.rgb(196, 190, 178));
        canvas.drawOval(quahog, paint);
        paint.setColor(Color.rgb(246, 243, 236));
        canvas.drawOval(new RectF(126, 120, 182, 162), paint);
        Paint purple = new Paint(Paint.ANTI_ALIAS_FLAG);
        purple.setStyle(Paint.Style.STROKE);
        purple.setStrokeWidth(7f);
        purple.setColor(Color.rgb(108, 54, 126));
        canvas.drawArc(new RectF(129, 123, 179, 159), 100, 120, false, purple);
        // A bay scallop: a ribbed fan.
        Path fan = new Path();
        fan.moveTo(84, 150);
        fan.arcTo(new RectF(54, 108, 114, 162), 200, 140);
        fan.close();
        paint.setColor(Color.rgb(200, 146, 96));
        canvas.drawPath(fan, paint);
        Paint rib = new Paint(Paint.ANTI_ALIAS_FLAG);
        rib.setStrokeWidth(2f);
        rib.setColor(Color.rgb(150, 98, 58));
        for (int i = -3; i <= 3; i++) {
            double a = Math.toRadians(-90 + i * 17);
            canvas.drawLine(84, 150, 84 + (float) Math.cos(a) * 30, 150 + (float) Math.sin(a) * 40, rib);
        }
        return bitmap;
    }
}
