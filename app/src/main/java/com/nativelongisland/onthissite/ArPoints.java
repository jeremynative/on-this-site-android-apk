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
import java.util.List;
import java.util.Random;

/**
 * Glowing projectile points (Jeremy, 2026-12-12: "Add subtle glowing arrow heads too as something
 * people can approach and activate on the floor and it talks about the different eras of projectile
 * points with identifiers and images"): six knapped stone points, one for each era of Long Island's
 * points, oldest first: a fluted Clovis point (Paleoindian), a Brewerton notched point (Archaic), a
 * Bare Island point (Late Archaic), a Wading River point (named for the Long Island site), an Orient
 * Fishtail point (the Orient, or Transitional, period) and a Levanna triangle (Woodland, the bow and
 * arrow).
 *
 * One at a time lies on the floor a few steps ahead with a soft gold glow under it. Walking up to it
 * (or tapping it) wakes it: it rises, stands up to face the visitor and turns slowly, and its card
 * floats beside it: the era, the type's name and a drawing of the point with what identifies it
 * (the flute, the notches, the fishtail stem...). A tap opens the whole card, with a picture from On
 * This Site's Projectile Points article (Ritchie's type drawings, Strong's Clovis point, the
 * Smithsonian's Montauk-area points) and its sources.
 *
 * Every line comes from On This Site's Projectile Points article (wiki 55), its era articles
 * (Paleoindian 59, Archaic 47, Orient 23, Woodland 46) and the New York State chart of major point
 * types in Golder's Long Island's First Inhabitants (1983). No site's location is given.
 *
 * The meshes are built here from code: each point is a thin lens of stone, its outline from the
 * type's half-width along its length, its faces scalloped by flake scars (and the Clovis point's
 * flute), over a painted atlas of six stones.
 */
final class ArPoints {
    private ArPoints() {}

    static final String STONE = "points:stone";
    static final String GLOW = "points:glow";
    static final String MOTE = "points:mote";
    static final String RING = "points:ring";
    private static final String FACE = "points:face:";
    /** Ids of the points and their cards (as AR items and draws) start with this, then the type's key. */
    static final String ITEM_PREFIX = "point-";

    // The floating card: its width (metres) and height over width.
    static final float CARD_WIDTH = 0.42f;
    static final float CARD_ASPECT = 460f / 512f;
    // Walking this close (across the floor, metres) to a point wakes it.
    static final float WAKE_WITHIN = 1.0f;

    private static final int JASPER = 0;
    private static final int FLINT = 1;
    private static final int CHERT = 2;
    private static final int QUARTZ = 3;
    private static final int QUARTZITE = 4;
    private static final int PALE_FLINT = 5;
    // Each stone's colour, light and dark, for the card's drawing (and the atlas's base).
    private static final int[][] STONE_COLOURS = {
        {Color.rgb(170, 92, 66), Color.rgb(104, 52, 38)},
        {Color.rgb(132, 134, 138), Color.rgb(74, 76, 82)},
        {Color.rgb(78, 76, 76), Color.rgb(34, 33, 34)},
        {Color.rgb(238, 236, 230), Color.rgb(184, 186, 186)},
        {Color.rgb(206, 170, 146), Color.rgb(150, 118, 98)},
        {Color.rgb(176, 174, 166), Color.rgb(118, 116, 112)},
    };

    /** A point's half-width (over its length) at t, from its base (0) to its tip (1). */
    private interface Profile {
        float at(float t);
    }

    /** What the card's drawing points out: a feature's name, a few words on it, and where it is. */
    static final class Mark {
        final String name;
        final String detail;
        // Along the point (0 base, 1 tip), and whether on its edge (true) or down its middle.
        final float t;
        final boolean edge;

        Mark(String name, String detail, float t, boolean edge) {
            this.name = name;
            this.detail = detail;
            this.t = t;
            this.edge = edge;
        }
    }

    /** One type of point: its era, name, card text and sources, picture, and its shape and stone. */
    static final class Type {
        final String key;
        final String era;
        final String name;
        final String caption;
        final String more;
        final String credit;
        final String image;
        // Shown this long (metres; larger than life, to be seen on a floor).
        final float length;
        final int stone;
        // Half its thickness, over its length, and how far its base is hollowed (over its length).
        final float half;
        final float hollow;
        // How far up its middle a flute (channel) runs from the base (0: none).
        final float flute;
        final Profile width;
        final Mark[] marks;

        Type(String key, String era, String name, String caption, String more, String credit, String image,
             float length, int stone, float half, float hollow, float flute, Profile width, Mark... marks) {
            this.key = key;
            this.era = era;
            this.name = name;
            this.caption = caption;
            this.more = more;
            this.credit = credit;
            this.image = image;
            this.length = length;
            this.stone = stone;
            this.half = half;
            this.hollow = hollow;
            this.flute = flute;
            this.width = width;
            this.marks = marks;
        }
    }

    private static final String UPLOADS = "https://nativelongisland.com/wp-content/uploads/";
    private static final String RITCHIE = "William A. Ritchie, A Typology and Nomenclature for New York Projectile Points (1961)";
    private static final String GOLDER = "\"Major Projectile Points in New York State\" (Office of the State Archaeologist; text, layout and design "
        + "by Phil Lord, Jr.), in William Golder, Long Island's First Inhabitants (1983), pp. 86-87";
    private static final String KEEP = "If you see a real point on the ground, leave it where it lies and tell the landowner or an "
        + "archaeologist. A point found without its place and layer can't tell who made it or how it was used.";

    private static float smooth(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    private static float taper(float t, float from, float widest, float bulge) {
        return widest * (float) Math.pow(Math.max(0f, (1f - t) / (1f - from)), bulge);
    }

    /** The six, oldest first. */
    static final Type[] TYPES = {
        new Type("fluted", "PALEOINDIAN · ABOUT 10,000-8000 BC", "Fluted point (Clovis)",
            "The oldest points found on Long Island, from the end of the last Ice Age, about 12,000 to 10,000 years ago. "
                + "Rare fluted points have been reported from Brooklyn eastward to Riverhead.",
            "Look for the flute: a long, shallow channel struck up from the base on each face, above a hollowed base.\n\n"
                + "Clovis points were used for about 2,000 years by hunting and gathering bands across North America. The "
                + "preferred stone was chert, a kind of quartz.\n\n"
                + "On Long Island, several fluted points were made from local quartz or quartzite, stones that are hard to shape. "
                + "Others were chert, chalcedony or jasper, stones not found on the island, so together they show skilled work "
                + "with local stone and ties beyond the island. Most were found on the surface rather than in layers that can be "
                + "dated, and none here has been found with mammoth or mastodon bones.\n\n"
                + "Projectile point is a truer name than arrowhead: many points tipped spears or atlatl darts, and some were also "
                + "knives. Type names like Clovis are archaeologists' classifications, not the names of the people who made them. "
                + "The point here is a model, larger than life, in jasper.\n\n" + KEEP,
            "John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700 (1997), pp. 35-38; Walter Saxon, "
                + "\"The Paleo-Indian on Long Island\" (1973), in The Coastal Archaeology Reader (1978), pp. 251-261; Gaynell Stone, "
                + "ed., The History & Archaeology of the Montauk (1993), p. 604. Picture: a Clovis point, from Strong (1997), p. 37.",
            UPLOADS + "2017/03/Clovis-Point-from-John-Strong-The-Alogonquian-Peoples-from-1700-pp-37.jpg",
            0.19f, JASPER, 0.045f, 0.06f, 0.46f,
            t -> {
                float body = 0.165f + 0.02f * smooth(0f, 0.4f, t);
                return t < 0.42f ? body : taper(t, 0.42f, 0.185f, 0.55f) * (1f - 0.08f * smooth(0.42f, 1f, t));
            },
            new Mark("Flute", "a channel struck up from the base", 0.25f, false),
            new Mark("Long, leaf-shaped blade", "edges nearly parallel", 0.62f, true),
            new Mark("Hollowed base", null, 0.0f, false)),
        new Type("brewerton", "ARCHAIC · ABOUT 8000-1500 BC", "Brewerton notched point",
            "Notches cut into the sides or corners held the point to its shaft. Brewerton points are among the Archaic types "
                + "recorded for Long Island and the region around it.",
            "Look for the notches: in the sides (Brewerton Side-Notched) or at the corners (Brewerton Corner-Notched), above a "
                + "wide base. Vosburg and Normanskill points are other notched Archaic types from the region.\n\n"
                + "In the Archaic, people lived in camps near the tidal bays, where they could harvest shellfish, and some "
                + "households probably moved to sheltered places among trees and low hills for the winter. They made dug-out "
                + "canoes and tools and utensils of stone, bone and fiber: wooden bowls, grinding stones, mats, bone drills and "
                + "awls. Later Archaic hunters threw their spears with an atlatl, a spear thrower.\n\n"
                + "The point here is a model, larger than life, in grey flint.",
            "John A. Strong, \"Indians of Eastern Long Island\" (lecture, 2002); " + RITCHIE + "; " + GOLDER + ". Picture: the same "
                + "chart, with the Brewerton points among the Archaic types.",
            UPLOADS + "2017/03/Major-Aboriginal-Projectile-Points-In-New-York-State-Long-Islands-First-Inhabitants-William-Golder.jpg",
            0.135f, FLINT, 0.075f, 0.0f, 0f,
            t -> {
                float base = t < 0.25f ? 0.285f + 0.025f * smooth(0.2f, 0.25f, t) : taper(t, 0.25f, 0.31f, 0.88f);
                return base - 0.115f * (float) Math.exp(-Math.pow((t - 0.165f) / 0.038f, 2));
            },
            new Mark("Side notches", "where it was bound to the shaft", 0.165f, true),
            new Mark("Triangular blade", null, 0.6f, true),
            new Mark("Wide, straight base", null, 0.02f, true)),
        new Type("bare-island", "LATE ARCHAIC · ABOUT 4000-1300 BC", "Bare Island point",
            "A slender point on a narrow stem, found in some abundance on Long Island and Staten Island, and less often up the "
                + "Hudson Valley.",
            "Bare Island points run from about 1.2 to 3.8 inches long. They are found at Archaic sites in the lower Susquehanna "
                + "valley, most of all on its islands. William Ritchie placed them in a varied and complex Late Archaic, as they "
                + "were made in the same times as stone (steatite) bowls.\n\n"
                + "The Late Archaic was a time of a thriving population in the Northeast, with many regional ways of life and "
                + "trade in stone and other materials between areas. On Long Island most Late Archaic sites are along the coast, "
                + "tied to gathering shellfish.\n\n"
                + "The point here is a model, larger than life, in black chert.",
            RITCHIE + ", pp. 14-15. Picture: a Bare Island point, from Ritchie (1961), p. 14.",
            UPLOADS + "2017/03/bare-island-point-from-william-a-ritchie-a-typology-and-nomenclature-1961.jpg",
            0.155f, CHERT, 0.07f, 0.0f, 0f,
            t -> {
                float stem = 0.15f - 0.02f * (1f - t / 0.3f);
                float blade = taper(t, 0.36f, 0.205f, 0.82f);
                if (t < 0.28f) return stem;
                if (t < 0.36f) return stem + (0.205f - stem) * smooth(0.28f, 0.36f, t);
                return blade;
            },
            new Mark("Slender blade", null, 0.62f, true),
            new Mark("Shoulders", "where the blade meets the stem", 0.33f, true),
            new Mark("Narrow stem", null, 0.12f, true)),
        new Type("wading-river", "LATE ARCHAIC AND LATER", "Wading River point",
            "Named for the Wading River site on Long Island (Pahquahkossit), where William Ritchie first dug up a group of tools "
                + "led by this narrow-stemmed point.",
            "Most Wading River points are made of quartz pebbles, shaped by striking them directly (percussion chipping). The few "
                + "made of other stone, flint above all, are thinner, more even and better made. Long Island has no natural chert, "
                + "and its toolmakers worked the island's hard quartz and quartzite beach cobbles with great skill.\n\n"
                + "The type is much associated with the Late Archaic, but it was made into the Contact period. It is a common point "
                + "on Long Island, abundant along the Connecticut coast near Shelter Island, and found across New England and south "
                + "through eastern Pennsylvania. Squibnocket points, stemmed and triangular (the triangles 3/4 to 1-1/2 inches long), are found with it at Wading River.\n\n"
                + "The point here is a model, larger than life, in white quartz.",
            RITCHIE + ", pp. 126, 131; William A. Ritchie (1959), pp. 78-88; Lucianne Lavin (1984), p. 31; Edward S. Rutsch, "
                + "\"An Analysis of the Lithic Materials Used in the Manufacture of Projectile Points in Coastal New York\" (1970), in "
                + "The Coastal Archaeology Reader (1978), pp. 182-193. Picture: a Wading River point, from Ritchie (1961), p. 126.",
            UPLOADS + "2017/03/wading-river-point-from-william-a-ritchie-a-typology-and-nomenclature-1961.jpg",
            0.13f, QUARTZ, 0.085f, 0.0f, 0f,
            t -> {
                float stem = 0.13f + 0.03f * (t / 0.3f);
                if (t < 0.3f) return stem;
                if (t < 0.4f) return 0.16f + 0.08f * smooth(0.3f, 0.4f, t);
                return taper(t, 0.4f, 0.24f, 0.72f);
            },
            new Mark("Narrow blade", null, 0.62f, true),
            new Mark("Short stem", null, 0.14f, true),
            new Mark("White quartz", "chipped by striking", 0.42f, false)),
        new Type("orient-fishtail", "ORIENT (TRANSITIONAL) · 1300-1000 BC", "Orient Fishtail point",
            "A narrow point whose stem flares out at the base like a fish's tail. It tipped the short throwing spears hurled with "
                + "an atlatl to hunt deer.",
            "Orient Fishtail points run from about 1-3/16 to 4 inches long, most often 2 to 2-1/2. They belong to the Late "
                + "Archaic and the Transitional, or Orient, period, into the Early Woodland, and are found in eastern and southern "
                + "New York, above all the middle and lower Hudson Valley and Long Island. On Long Island they were made of quartz "
                + "or quartzite pebbles.\n\n"
                + "The Orient culture takes its name from sites on the North Fork and reached its height on Long Island. Hard and "
                + "soft clams, oysters, scallops and other shellfish gave much of its food, and deer were hunted with the javelin, a "
                + "short throwing spear tipped with this point and hurled with an atlatl weighted with a bannerstone. Its people "
                + "cooked in stone pots and made some pottery in the same shape.\n\n"
                + "The point here is a model, larger than life, in quartzite.",
            RITCHIE + ", p. 39; William A. Ritchie, Indian History of New York State, Part I: Pre-Iroquoian Cultures (1969). "
                + "Picture: an Orient Fishtail point, from Ritchie (1961), p. 39.",
            UPLOADS + "2017/03/orient-fishtail-point-from-william-a-ritchie-a-typology-and-nomenclature-1961.jpg",
            0.15f, QUARTZITE, 0.065f, 0.035f, 0f,
            t -> {
                if (t < 0.13f) return 0.085f + 0.065f * (float) Math.pow(1f - t / 0.13f, 1.5);
                if (t < 0.45f) return 0.085f + 0.085f * smooth(0.13f, 0.45f, t);
                return taper(t, 0.45f, 0.17f, 0.78f);
            },
            new Mark("Long, narrow blade", null, 0.62f, true),
            new Mark("Narrow neck", null, 0.13f, true),
            new Mark("Fishtail stem", "flares out at the base", 0.02f, true)),
        new Type("levanna", "WOODLAND · ABOUT 1000 BC TO THE 1600s", "Triangle point (Levanna)",
            "Triangles with no stem or notches are the points most often linked with the bow and arrow, which came into use "
                + "in the Woodland period.",
            "In the Woodland period, from about 3,000 years ago, Long Island communities made pottery, grew corn, beans and "
                + "squash, hunted, fished and gathered coastal foods, and came to use the bow and arrow. Triangles like the Levanna "
                + "type are among the Woodland period's points.\n\n"
                + "Triangle points were made earlier too: Squibnocket Triangle points, 3/4 to 1-1/2 inches long, are found with "
                + "Wading River points at the Wading River site.\n\n"
                + "In the Contact period that followed, trade with European settlers slowly brought European styles, goods and "
                + "materials into use.\n\n"
                + "The point here is a model, larger than life, in pale flint. " + KEEP,
            "Gaynell Stone, \"The Material History of the Montaukett\" (lecture, 1998); John A. Strong, \"Indians of Eastern Long "
                + "Island\" (lecture, 2002); " + RITCHIE + ", p. 126; " + GOLDER + ". Picture: Arrow Points, Montauk area. National "
                + "Museum of the American Indian, Smithsonian Institution (068271.000). Photo by NMAI Photo Services.",
            UPLOADS + "2016/06/068271.000-Arrow-Points-Montauk-Area-NMAI-Smithsonian.jpg",
            0.125f, PALE_FLINT, 0.042f, 0.045f, 0f,
            t -> 0.36f * (1f - t) * (1f + 0.04f * (float) Math.sin(Math.PI * t)),
            new Mark("A flat triangle", null, 0.5f, true),
            new Mark("Light", "made for an arrow", 0.86f, true),
            new Mark("No stem or notches", null, 0.02f, true)),
    };

    static Type type(String key) {
        for (Type type : TYPES) if (type.key.equals(key)) return type;
        return null;
    }

    static int index(String key) {
        for (int i = 0; i < TYPES.length; i++) if (TYPES[i].key.equals(key)) return i;
        return -1;
    }

    private static final java.util.Map<String, ArScene.Item> ITEMS = new java.util.HashMap<>();

    /** The AR card for a point, by item id (ITEM_PREFIX and its key), or null. */
    static synchronized ArScene.Item item(String id) {
        ArScene.Item cached = ITEMS.get(id);
        if (cached != null) return cached;
        if (id == null || !id.startsWith(ITEM_PREFIX)) return null;
        Type type = type(id.substring(ITEM_PREFIX.length()));
        if (type == null) return null;
        ArScene.Item item = new ArScene.Item();
        item.id = id;
        item.layer = ArScene.LAYER_ARCHIVAL;
        item.kind = ArScene.KIND_NOTE;
        item.kicker = "PROJECTILE POINT · " + type.era;
        item.title = type.name;
        item.caption = type.caption;
        item.more = type.more;
        item.credit = type.credit;
        item.image = type.image;
        ITEMS.put(id, item);
        return item;
    }

    static String faceTexture(Type type) {
        return FACE + type.key;
    }

    static String[] textures() {
        String[] keys = new String[TYPES.length + 4];
        keys[0] = STONE;
        keys[1] = GLOW;
        keys[2] = MOTE;
        keys[3] = RING;
        for (int i = 0; i < TYPES.length; i++) keys[i + 4] = faceTexture(TYPES[i]);
        return keys;
    }

    /** The stones' atlas (built with the meshes, off the GL thread), the glows, or a card's face. */
    static Bitmap texture(String key) {
        if (key.startsWith(FACE)) {
            Type type = type(key.substring(FACE.length()));
            if (type == null) throw new IllegalArgumentException(key);
            return face(type);
        }
        switch (key) {
            case GLOW: return glow();
            case MOTE: return mote();
            case RING: return ring();
            case STONE:
                load();
                return atlas();
            default: throw new IllegalArgumentException(key);
        }
    }

    // ---- Where a point is drawn ----

    /**
     * A point's model matrix: lying flat on the floor at foot (world), turned to yaw (radians), or,
     * once woken (rise 0 to 1), lifted to hover this high over the floor, stood up to face the
     * visitor and turned gently back and forth. Its middle is at the returned matrix's origin.
     */
    static float[] model(Type type, float[] foot, float yaw, float rise, float hover, float[] eye, float time) {
        float ease = rise * rise * (3f - 2f * rise);
        float faceYaw = (float) Math.atan2(-(eye[0] - foot[0]), -(eye[2] - foot[2]));
        float turn = shortest(yaw, faceYaw);
        float y = yaw + turn * ease + ease * 0.38f * (float) Math.sin(time * 0.9f);
        float lying = type.half * type.length + 0.004f;
        float height = lying * (1f - ease) + hover * ease + ease * 0.025f * (float) Math.sin(time * 1.7f);
        float[] model = new float[16];
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, foot[0], foot[1] + height, foot[2]);
        Matrix.rotateM(model, 0, (float) Math.toDegrees(y), 0f, 1f, 0f);
        Matrix.rotateM(model, 0, -90f * ease, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, type.length, type.length, type.length);
        return model;
    }

    private static float shortest(float from, float to) {
        double d = (to - from) % (2 * Math.PI);
        if (d > Math.PI) d -= 2 * Math.PI;
        if (d < -Math.PI) d += 2 * Math.PI;
        return (float) d;
    }

    /** Its draw: the stone, brighter as it glows (0 to 1), fading in or out with alpha. */
    static void addMesh(int index, float[] model, float glow, float alpha, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArGl.Mesh[] loaded = parts;
        if (loaded == null || !ready.has(STONE) || alpha <= 0.01f) return;
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(loaded[index], model, STONE);
        draw.ambient = 0.62f + 0.3f * glow;
        draw.gloss = TYPES[index].stone == QUARTZITE ? 0.12f : 0.32f;
        draw.shine = 44f;
        draw.color = new float[] {1f + 0.26f * glow, 1f + 0.2f * glow, 1f + 0.1f * glow, alpha};
        meshes.add(draw);
    }

    // ---- The meshes ----

    private static volatile ArGl.Mesh[] parts;

    static synchronized void load() {
        if (parts != null) return;
        ArGl.Mesh[] built = new ArGl.Mesh[TYPES.length];
        for (int i = 0; i < TYPES.length; i++) built[i] = build(TYPES[i], 1640L + 97L * i);
        parts = built;
    }

    static boolean loaded() {
        return parts != null;
    }

    /** Lets go of the meshes kept between AR visits (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        parts = null;
    }

    private static final int ALONG = 64;
    private static final int ACROSS = 32;

    /** A flake scar: where on the edge it was struck (t, side), how far in it reaches (across), how long, and how deep. */
    private static final class Scar {
        float t;
        int side;
        float reach;
        float span;
        float depth;
    }

    /**
     * One point, at unit length: two faces over a grid (along its length from base to tip, across
     * from edge to edge), meeting at sharp edges. Its outline is the type's half-width with a scallop
     * where each flake came off the edge; each face is a lens thinned by its own flake scars, and the
     * Clovis point's by its flute. x is across, y is up from its middle plane, z along (tip at +z).
     */
    private static ArGl.Mesh build(Type type, long seed) {
        Random random = new Random(seed);
        Scar[][] scars = new Scar[2][];
        for (int f = 0; f < 2; f++) {
            int count = 22;
            scars[f] = new Scar[count];
            for (int k = 0; k < count; k++) {
                Scar scar = new Scar();
                scar.side = k % 2 == 0 ? 1 : -1;
                scar.t = (k / 2 + 0.25f + 0.5f * random.nextFloat()) / (count / 2f);
                scar.reach = 0.55f + 0.5f * random.nextFloat();
                scar.span = 0.05f + 0.035f * random.nextFloat();
                scar.depth = 0.32f + 0.18f * random.nextFloat();
                scars[f][k] = scar;
            }
        }
        // Each edge's scallops: where the flakes (on either face) came off it, looked up along its length.
        float[][] scallops = new float[2][257];
        for (int e = 0; e < 2; e++) {
            int side = e == 0 ? 1 : -1;
            for (int k = 0; k <= 256; k++) {
                float t = k / 256f;
                float most = 0f;
                for (Scar[] face : scars) {
                    for (Scar scar : face) {
                        if (scar.side != side) continue;
                        float d = (t - scar.t) / (scar.span * 0.8f);
                        if (Math.abs(d) < 1f) most = Math.max(most, 0.05f * (1f - d * d));
                    }
                }
                scallops[e][k] = most;
            }
        }
        int columns = ACROSS + 1;
        int perFace = (ALONG + 1) * columns;
        float[] data = new float[perFace * 2 * 8];
        float cellU = (type.stone % 4) * 0.25f;
        float cellV = (type.stone / 4) * 0.5f;
        for (int f = 0; f < 2; f++) {
            float sign = f == 0 ? 1f : -1f;
            for (int i = 0; i <= ALONG; i++) {
                float u = i / (float) ALONG;
                for (int j = 0; j <= ACROSS; j++) {
                    float s = -1f + 2f * j / ACROSS;
                    float baseAt = type.hollow * (1f - s * s);
                    float t = baseAt + u * (1f - baseAt);
                    int side = s >= 0f ? 1 : -1;
                    float scallop = scallops[side > 0 ? 0 : 1][Math.round(Math.max(0f, Math.min(1f, t)) * 256f)];
                    float half = type.width.at(t) * (1f - scallop * Math.abs(s) * Math.abs(s));
                    float x = s * half;
                    float across = (float) Math.pow(Math.max(0f, 1f - s * s), 0.55);
                    float along = (float) Math.sqrt(smooth(0f, 0.07f, u)) * (float) Math.pow(Math.max(0f, Math.min(1f, (1f - t) / 0.32f)), 0.6);
                    float thinned = 0f;
                    for (Scar scar : scars[f]) {
                        if (scar.side != side) continue;
                        float e = (1f - Math.abs(s)) / scar.reach;
                        float d = (t - scar.t) / scar.span;
                        float bowl = 1f - e * e - d * d;
                        if (bowl > 0f) thinned = Math.max(thinned, scar.depth * bowl);
                    }
                    if (type.flute > 0f) {
                        float a = t / type.flute;
                        float b = s / 0.34f;
                        float bowl = (1f - a * a) * (1f - b * b);
                        if (a < 1f && Math.abs(b) < 1f) thinned = Math.max(thinned, 0.5f * (float) Math.sqrt(bowl));
                    }
                    float thick = type.half * across * along * (1f - Math.min(0.62f, thinned));
                    int o = (f * perFace + i * columns + j) * 8;
                    data[o] = x;
                    data[o + 1] = sign * thick;
                    data[o + 2] = t - 0.5f;
                    data[o + 6] = cellU + 0.25f * (0.5f + x / 0.8f);
                    data[o + 7] = cellV + 0.5f * (0.03f + 0.94f * t);
                }
            }
        }
        short[] index = new short[ALONG * ACROSS * 6 * 2];
        int n = 0;
        for (int f = 0; f < 2; f++) {
            for (int i = 0; i < ALONG; i++) {
                for (int j = 0; j < ACROSS; j++) {
                    int a = f * perFace + i * columns + j;
                    int b = a + 1;
                    int c = a + columns;
                    int d = c + 1;
                    index[n++] = (short) a;
                    index[n++] = (short) c;
                    index[n++] = (short) b;
                    index[n++] = (short) b;
                    index[n++] = (short) c;
                    index[n++] = (short) d;
                }
            }
        }
        // Smooth normals for each face, turned to point away from the middle plane.
        for (int t = 0; t < n; t += 3) {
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
            boolean top = index[t] < perFace;
            if ((top && ny < 0f) || (!top && ny > 0f)) {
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
        for (int v = 0; v < perFace * 2; v++) {
            int o = v * 8;
            float length = (float) Math.sqrt(data[o + 3] * data[o + 3] + data[o + 4] * data[o + 4] + data[o + 5] * data[o + 5]);
            if (length < 1e-12f) {
                data[o + 4] = v < perFace ? 1f : -1f;
                continue;
            }
            data[o + 3] /= length;
            data[o + 4] /= length;
            data[o + 5] /= length;
        }
        return new ArGl.Mesh(data, index);
    }

    // ---- Pictures ----

    /** Six stones in a 4 x 2 atlas of 256 px cells: jasper, grey flint, black chert, quartz, quartzite, pale flint. */
    private static Bitmap atlas() {
        Bitmap bitmap = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Random random = new Random(1611L);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int stone = 0; stone < STONE_COLOURS.length; stone++) {
            int x0 = (stone % 4) * 256;
            int y0 = (stone / 4) * 256;
            canvas.save();
            canvas.clipRect(x0, y0, x0 + 256, y0 + 256);
            int light = STONE_COLOURS[stone][0];
            int dark = STONE_COLOURS[stone][1];
            paint.setShader(null);
            paint.setColor(mix(light, dark, 0.35f));
            canvas.drawRect(x0, y0, x0 + 256, y0 + 256, paint);
            // Soft mottling, lighter and darker.
            for (int k = 0; k < 900; k++) {
                float r = 4f + 22f * random.nextFloat() * random.nextFloat();
                int colour = mix(light, dark, random.nextFloat());
                paint.setColor(Color.argb(28 + random.nextInt(40), Color.red(colour), Color.green(colour), Color.blue(colour)));
                canvas.drawCircle(x0 + random.nextFloat() * 256, y0 + random.nextFloat() * 256, r, paint);
            }
            if (stone == FLINT || stone == CHERT || stone == PALE_FLINT || stone == JASPER) {
                // Faint bands through the stone.
                paint.setStyle(Paint.Style.STROKE);
                for (int k = 0; k < 9; k++) {
                    paint.setStrokeWidth(2f + 7f * random.nextFloat());
                    int colour = random.nextBoolean() ? light : dark;
                    paint.setColor(Color.argb(30 + random.nextInt(30), Color.red(colour), Color.green(colour), Color.blue(colour)));
                    Path band = new Path();
                    float y = y0 + random.nextFloat() * 256;
                    band.moveTo(x0 - 10, y);
                    band.cubicTo(x0 + 80, y + 40 * (random.nextFloat() - 0.5f), x0 + 170, y + 60 * (random.nextFloat() - 0.5f), x0 + 266,
                        y + 30 * (random.nextFloat() - 0.5f));
                    canvas.drawPath(band, paint);
                }
                paint.setStyle(Paint.Style.FILL);
            }
            if (stone == QUARTZ) {
                // Milky white with clear grey patches and tiny glints.
                for (int k = 0; k < 60; k++) {
                    paint.setColor(Color.argb(30 + random.nextInt(40), 150, 154, 158));
                    float cx = x0 + random.nextFloat() * 256;
                    float cy = y0 + random.nextFloat() * 256;
                    float w = 6 + 26 * random.nextFloat();
                    canvas.drawOval(new RectF(cx - w, cy - w * 0.4f, cx + w, cy + w * 0.4f), paint);
                }
            }
            if (stone == QUARTZ || stone == QUARTZITE) {
                for (int k = 0; k < 700; k++) {
                    paint.setColor(Color.argb(60 + random.nextInt(120), 255, 252, 244));
                    canvas.drawCircle(x0 + random.nextFloat() * 256, y0 + random.nextFloat() * 256, 0.6f + random.nextFloat(), paint);
                }
            }
            canvas.restore();
        }
        return bitmap;
    }

    private static int mix(int a, int b, float f) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * f),
            Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * f),
            Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    /** A soft round glow (white; tinted gold and added to what is under it when drawn). */
    private static Bitmap glow() {
        Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(128, 128, 128, new int[] {Color.argb(255, 255, 255, 255), Color.argb(120, 255, 255, 255),
            Color.argb(34, 255, 255, 255), Color.argb(0, 255, 255, 255)}, new float[] {0f, 0.22f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(128, 128, 128, paint);
        return bitmap;
    }

    /** A tiny bright mote. */
    private static Bitmap mote() {
        Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(32, 32, 32, new int[] {Color.argb(255, 255, 255, 255), Color.argb(90, 255, 255, 255),
            Color.argb(0, 255, 255, 255)}, new float[] {0f, 0.3f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(32, 32, 32, paint);
        return bitmap;
    }

    /** A thin bright ring, spreading over the floor as a point wakes. */
    private static Bitmap ring() {
        Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(128, 128, 128, new int[] {Color.argb(0, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Color.argb(230, 255, 255, 255), Color.argb(0, 255, 255, 255)}, new float[] {0f, 0.7f, 0.86f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(128, 128, 128, paint);
        return bitmap;
    }

    /** A point's outline at drawing scale, tip up: its right edge up to the tip, its left edge down, and its hollowed base across. */
    private static Path outline(Type type, float cx, float baseY, float scale) {
        Path path = new Path();
        int steps = 80;
        for (int i = 0; i <= steps; i++) {
            float t = type.hollow + (1f - type.hollow) * i / steps;
            float x = cx + type.width.at(t) * scale;
            float y = baseY - t * scale;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        for (int i = steps; i >= 0; i--) {
            float t = type.hollow + (1f - type.hollow) * i / steps;
            path.lineTo(cx - type.width.at(t) * scale, baseY - t * scale);
        }
        for (int i = 0; i <= 24; i++) {
            float s = -1f + 2f * i / 24;
            float t = type.hollow * (1f - s * s);
            path.lineTo(cx + s * type.width.at(t) * scale, baseY - t * scale);
        }
        path.close();
        return path;
    }

    /**
     * A point's floating card: its era, its name, and a drawing of it (tip up, in its stone's colour,
     * with flake scars) with what identifies it named beside it on gold leader lines.
     */
    private static Bitmap face(Type type) {
        int width = 512;
        int height = Math.round(width * CARD_ASPECT);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.argb(224, 18, 20, 24));
        canvas.drawRoundRect(new RectF(0, 0, width, height), 30, 30, back);
        int gold = Color.rgb(236, 192, 98);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(4);
        edge.setColor(gold);
        canvas.drawRoundRect(new RectF(2, 2, width - 2, height - 2), 28, 28, edge);
        int pad = 24;
        TextPaint tag = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tag.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        tag.setTextSize(19);
        tag.setLetterSpacing(0.05f);
        tag.setColor(gold);
        while (tag.measureText(type.era) > width - 2 * pad && tag.getTextSize() > 14) tag.setTextSize(tag.getTextSize() - 1);
        canvas.drawText(type.era, pad, pad + 20, tag);
        TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        title.setTextSize(36);
        title.setColor(Color.WHITE);
        while (title.measureText(type.name) > width - 2 * pad && title.getTextSize() > 24) title.setTextSize(title.getTextSize() - 1);
        canvas.drawText(type.name, pad, pad + 62, title);

        // The drawing, tip up, in the left part of the card.
        float top = 104f;
        float bottom = height - 44f;
        float maxHalf = 0f;
        for (int i = 0; i <= 50; i++) maxHalf = Math.max(maxHalf, type.width.at(i / 50f));
        float scale = Math.min(bottom - top, 82f / maxHalf);
        float cx = 30f + maxHalf * scale + 6f;
        float baseY = bottom - (bottom - top - scale) / 2f;
        Path shape = outline(type, cx, baseY, scale);
        int light = STONE_COLOURS[type.stone][0];
        int dark = STONE_COLOURS[type.stone][1];
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(cx - maxHalf * scale, baseY - scale, cx + maxHalf * scale, baseY, light, dark, Shader.TileMode.CLAMP));
        canvas.drawPath(shape, fill);
        // Flake scars: the ridges between them, running in from both edges and up toward the middle,
        // a little lighter just above each ridge; and the flute up the middle.
        canvas.save();
        canvas.clipPath(shape);
        Paint ridge = new Paint(Paint.ANTI_ALIAS_FLAG);
        ridge.setStyle(Paint.Style.STROKE);
        ridge.setStrokeCap(Paint.Cap.ROUND);
        ridge.setStrokeWidth(1.5f);
        ridge.setColor(Color.argb(105, Color.red(dark) / 2, Color.green(dark) / 2, Color.blue(dark) / 2));
        Paint sheen = new Paint(ridge);
        sheen.setStrokeWidth(2.5f);
        sheen.setColor(Color.argb(50, 255, 250, 240));
        Random random = new Random(type.key.hashCode());
        for (int k = 0; k < 22; k++) {
            float t = (k / 2 + 0.2f + 0.6f * random.nextFloat()) / 11f;
            int side = k % 2 == 0 ? 1 : -1;
            float w = type.width.at(t) * scale;
            float x0 = cx + side * w;
            float y0 = baseY - t * scale;
            float reach = 0.55f + 0.4f * random.nextFloat();
            float x1 = cx + side * w * (1f - reach);
            float y1 = y0 - (0.03f + 0.05f * random.nextFloat()) * scale;
            Path line = new Path();
            line.moveTo(x0, y0);
            line.quadTo((x0 + x1) / 2f, y0 - 0.01f * scale, x1, y1);
            canvas.save();
            canvas.translate(0f, -2.5f);
            canvas.drawPath(line, sheen);
            canvas.restore();
            canvas.drawPath(line, ridge);
        }
        if (type.flute > 0f) {
            Paint flute = new Paint(Paint.ANTI_ALIAS_FLAG);
            flute.setColor(Color.argb(70, 255, 236, 220));
            float w = 0.34f * type.width.at(0.1f) * scale;
            canvas.drawOval(new RectF(cx - w, baseY - type.flute * scale, cx + w, baseY + 0.2f * type.flute * scale), flute);
        }
        canvas.restore();
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2f);
        line.setColor(Color.argb(200, 30, 22, 18));
        canvas.drawPath(shape, line);

        // What identifies it, each named beside it with a leader line to the place.
        float textX = Math.max(cx + maxHalf * scale + 40f, 236f);
        int textWidth = (int) (width - pad - textX);
        TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        name.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        name.setTextSize(22);
        name.setColor(Color.WHITE);
        TextPaint detail = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        detail.setTextSize(18);
        detail.setColor(Color.rgb(196, 200, 204));
        Paint leader = new Paint(Paint.ANTI_ALIAS_FLAG);
        leader.setStyle(Paint.Style.STROKE);
        leader.setStrokeWidth(2f);
        leader.setColor(gold);
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(gold);
        // Top to bottom down the card, as the marks run from tip to base.
        Mark[] marks = type.marks.clone();
        java.util.Arrays.sort(marks, (a, b) -> Float.compare(b.t, a.t));
        // Each label as near its feature as it can be, none overlapping, all between top and bottom.
        int count = marks.length;
        StaticLayout[] named = new StaticLayout[count];
        StaticLayout[] said = new StaticLayout[count];
        float[] blockHeight = new float[count];
        float[] targetX = new float[count];
        float[] targetY = new float[count];
        float[] y = new float[count];
        float gap = 10f;
        for (int k = 0; k < count; k++) {
            Mark mark = marks[k];
            targetY[k] = baseY - (mark.edge ? mark.t : Math.max(mark.t, type.hollow * 0.6f)) * scale;
            targetX[k] = mark.edge ? cx + type.width.at(mark.t) * scale : cx;
            named[k] = lines(mark.name, name, textWidth);
            said[k] = mark.detail == null ? null : lines(mark.detail, detail, textWidth);
            blockHeight[k] = named[k].getHeight() + (said[k] == null ? 0 : said[k].getHeight());
            y[k] = targetY[k] - named[k].getHeight() / 2f;
        }
        for (int k = 0; k < count; k++) y[k] = Math.max(y[k], k == 0 ? top : y[k - 1] + blockHeight[k - 1] + gap);
        for (int k = count - 1; k >= 0; k--) y[k] = Math.min(y[k], k == count - 1 ? bottom - blockHeight[k] : y[k + 1] - gap - blockHeight[k]);
        for (int k = 0; k < count; k++) y[k] = Math.max(y[k], k == 0 ? top : y[k - 1] + blockHeight[k - 1] + gap);
        for (int k = 0; k < count; k++) {
            canvas.save();
            canvas.translate(textX, y[k]);
            named[k].draw(canvas);
            if (said[k] != null) {
                canvas.translate(0, named[k].getHeight());
                said[k].draw(canvas);
            }
            canvas.restore();
            float lineY = y[k] + named[k].getHeight() / 2f;
            Path path = new Path();
            path.moveTo(textX - 8f, lineY);
            path.lineTo(textX - 22f, lineY);
            path.lineTo(targetX[k] + 4f, targetY[k]);
            canvas.drawPath(path, leader);
            canvas.drawCircle(targetX[k], targetY[k], 4.5f, dot);
        }
        TextPaint more = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        more.setTextSize(16);
        more.setColor(Color.rgb(170, 174, 178));
        String hint = "Tap to read more";
        canvas.drawText(hint, width - pad - more.measureText(hint), height - 16, more);
        return bitmap;
    }

    private static StaticLayout lines(String text, TextPaint paint, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, Math.max(40, width))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setMaxLines(3).setLineSpacing(0f, 0.95f).build();
    }
}
