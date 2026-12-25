package com.nativelongisland.onthissite;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.opengl.Matrix;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The animals that come by in AR once the phone sees it is outdoors (Jeremy, 2026-12-25: "the different animals that belong
 * on land to appear on land, the animals that appear in the sky to appear in the sky"): our own 3D models from the headset
 * map (ArAnimalShape), one on the ground at a time (ArAnimalVisit walks it) and one kind in the sky. A tap opens a card with
 * its name in our languages and what is told of it on its page of the site, with where that was written down.
 */
final class ArAnimals {
    static final String ITEM_PREFIX = "animal-";
    static final String LABEL = "animals:label:";
    private static final String FOLDER = "ar/animals/";

    private static final String CATALOGUE = "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders, "
        + "April 4, 2014, PDF ";
    private static final String DICTIONARY = "Stephanie Fielding with Chief Harry Wallace, Modern Unkechaug Grammar and Dictionary "
        + "(2021 edition), p. ";
    private static final String JEFFERSON = "Thomas Jefferson, vocabulary of the Unquachog recorded at Poospatuck, June 1791, transcribed in "
        + "John A. Strong, The Unkechaug Indians of Eastern Long Island: A History (University of Oklahoma Press, 2011), pp. 282\u2013283";

    /** One kind: its model, how it lives (ArAnimalVisit.Ways), the months it is about, and its card. */
    static final class Kind {
        final String key;
        final String name;
        final String file;
        final ArAnimalVisit.Ways ways = new ArAnimalVisit.Ways();
        String notice = "";
        String caption = "";
        String more = "";
        String credit = "";
        // How far ahead it comes on the ground: where there is room, and the nearest it will do with (metres).
        float ahead() {
            return ways.length > 0.9f ? 5.2f : ways.shy > 0f ? 3.4f : 2.6f;
        }

        float nearest() {
            return ways.length > 0.9f ? 2.9f : ways.shy > 0f ? 2.2f : 1.7f;
        }

        // The first and last month it is about (1 to 12); over the new year when the first is later.
        private int from = 1;
        private int to = 12;

        Kind(String key, String name, String file) {
            this.key = key;
            this.name = name;
            this.file = file;
        }

        boolean sky() {
            return ways.manner != ArAnimalVisit.LAND;
        }

        boolean about(int month) {
            return from <= to ? month >= from && month <= to : month >= from || month <= to;
        }

        private Kind months(int first, int last) {
            from = first;
            to = last;
            return this;
        }

        private Kind walks(float length, float speed, float shy, float roam) {
            ways.length = length;
            ways.speed = speed;
            ways.shy = shy;
            ways.roam = roam;
            return this;
        }

        private Kind circles(float length, float speed, float height, float ahead, float radius) {
            ways.manner = ArAnimalVisit.CIRCLES;
            ways.length = length;
            ways.speed = speed;
            ways.height = height;
            ways.ahead = ahead;
            ways.radius = radius;
            ways.stays = 55f;
            return this;
        }

        private Kind crosses(float length, float speed, float height, float ahead, int flock) {
            ways.manner = ArAnimalVisit.CROSSES;
            ways.length = length;
            ways.speed = speed;
            ways.height = height;
            ways.ahead = ahead;
            ways.flock = flock;
            return this;
        }

        private Kind says(String notice, String caption, String more, String credit) {
            this.notice = notice;
            this.caption = caption;
            this.more = more;
            this.credit = credit;
            return this;
        }
    }

    // Lengths are real ones (a deer 1.6 m to its antlers' tips); the smallest, and the birds far up, are drawn a little
    // larger so they can be seen on a phone.
    static final Kind[] KINDS = {
        new Kind("deer", "Deer", "white-tailed-deer").walks(0.92f, 0.75f, 2.2f, 1.8f)
            .says("A deer is walking ahead of you",
                "Shinnecock elders told how deer hides became clothing, blankets, door coverings and moccasins.",
                "The sinew was used for sewing, and bone and antler became tools and jewelry. Deer hide is still worked into regalia today.\n\n"
                    + "The elders\u2019 word written down for the deer is autuk.",
                CATALOGUE + "pp. 9\u201310."),
        new Kind("raccoon", "Raccoon", "raccoon").walks(0.52f, 0.45f, 1.3f, 1.6f)
            .says("A raccoon is looking for food ahead of you",
                "Shinnecock elders respect raccoons as foragers that help people find nuts and plants that are good to eat.",
                "Families here ate raccoon meat and wore the fur in winter. The fat was rubbed on the skin for warmth in winter, and against "
                    + "mosquitoes and sunburn in summer.\n\nThe Unkechaug word for raccoon is \u00e1hsup.",
                CATALOGUE + "p. 11; " + DICTIONARY + "79."),
        new Kind("rabbit", "Rabbit", "eastern-cottontail").walks(0.42f, 0.8f, 1.5f, 1.7f)
            .says("A rabbit is hopping ahead of you",
                "Where rabbits live, medicinal plants and good food plants grow, Shinnecock elders say.",
                "Rabbit fur sheds water, so it lined shoes and hoods and covered pouches. Shinnecock cooks made rabbit stew or roasted the "
                    + "meat.\n\nThe Unkechaug word written down at Poospatuck in 1791 is moh-tux.",
                CATALOGUE + "p. 10; " + JEFFERSON + "."),
        new Kind("turtle", "Turtle", "eastern-box-turtle").walks(0.2f, 0.09f, 0f, 0.7f).months(4, 10)
            .says("A turtle is crossing the ground ahead of you",
                "Shinnecock elders teach that turtles are keepers of the earth, and that the patterns of their shells go with the cycles of the moon.",
                "Turtle shells were used for bowls, games, dance shields and rattles. This one is an eastern box turtle, which lives on land and "
                    + "can close itself inside its shell. If you meet a real one, let it go on its way.\n\n"
                    + "The elders\u2019 word written down for turtles is matc\u00edk.",
                CATALOGUE + "p. 9."),
        new Kind("snake", "Snake", "snakes").walks(0.62f, 0.3f, 0f, 1.2f).months(4, 10)
            .says("A snake is moving through the grass ahead of you",
                "Shinnecock elders call snakes friends of farmers, because they eat the rodents and insects around farms and homes.",
                "Seventeen kinds live on Long Island and across New York State. If you meet a real one, let it go on its way.\n\n"
                    + "The elders\u2019 word written down for snakes is skuk.",
                CATALOGUE + "p. 10."),
        new Kind("turkey", "Turkey", "wild-turkey").walks(1.05f, 0.55f, 1.9f, 1.8f)
            .says("A wild turkey is walking ahead of you",
                "Turkey, corn and acorn squash belong to Nanawau, the fall harvest festival, said Montaukett spiritual leader Winnona Redbird Jackson.",
                "She described Nanawau as older than the arrival of Europeans: a time for giving, dancing and getting ready for winter.\n\n"
                    + "Wild turkeys had disappeared from Long Island. They were brought back in the 1990s.",
                "Stuart Vincent, \u201cTurkey but No Pilgrims: LI\u2019s natives recall the first thanks-givings,\u201d Newsday, 1994."),
        new Kind("quail", "Quail", "quail").walks(0.32f, 0.35f, 1.3f, 1.2f)
            .says("A quail is walking ahead of you",
                "The fields and brush of the Shinnecock Reservation were full of quail.",
                "Shinnecock guide and decoy carver Eugene Cuffee trained bird dogs there. In summer, listen for the quail\u2019s whistle, which "
                    + "sounds like its English name, bobwhite.\n\nThe Unkechaug word written down at Poospatuck in 1791 is oh\u00f3cotees.",
                "Robert S. Gerard Jr., \u201cShinnecock Indian Duck Decoys,\u201d in Gaynell Stone, ed., The Shinnecock Indians: A Culture History "
                    + "(Suffolk County Archaeological Association, 1983), p. 298; " + JEFFERSON + "."),
        new Kind("partridge", "Partridge", "partridge").walks(0.48f, 0.4f, 1.5f, 1.4f)
            .says("A partridge is walking ahead of you",
                "The partridge\u2019s Unkechaug name, apacus, was written down at Poospatuck in 1791.",
                "In the Unkechaug dictionary of today the word is kutq\u00e1s. Partridges live on the ground at the edge of the woods and hide in "
                    + "leaves and brush.",
                JEFFERSON + "; " + DICTIONARY + "102."),
        new Kind("eagle", "Eagle", "eagle-fly").circles(1.35f, 4.8f, 9.5f, 24f, 7f)
            .says("Look up: an eagle is circling",
                "The cross in the Shinnecock Presbyterian Church has a carved eagle head, made by tribal member Dennis King.",
                "It stands for the belief that the eagle, which flies highest of all birds, helps carry prayers to God.\n\n"
                    + "When Manquaup and other Native leaders confirmed the old land sales at Jamaica in 1681, they wrote in that no one may cut "
                    + "down a tree where eagles make their nests.\n\nThe Unkechaug word written down at Poospatuck in 1791 is wequaran.",
                "Beverly Jensen, Shinnecock Indian Nation, Images of America (Arcadia Publishing, 2015), p. 52; Records of the Town of Jamaica, Long "
                    + "Island, New York, 1656\u20131751, vol. I (1914), pp. 207\u2013208; " + JEFFERSON + "."),
        new Kind("osprey", "Osprey", "osprey-fly").circles(1.1f, 4.6f, 8.5f, 21f, 6.2f).months(3, 10)
            .says("Look up: an osprey is circling",
                "In the Unkechaug language, an osprey is manam\u00e1qas.",
                "The word was written down at Poospatuck in 1791, as manam\u00e1quas, and it stands in the Unkechaug dictionary of today.\n\n"
                    + "The osprey, or fish hawk, dives feet first for fish. It comes back to Long Island each March and leaves in the fall.",
                JEFFERSON + "; " + DICTIONARY + "104."),
        new Kind("gull", "Gull", "gull-fly").circles(1.05f, 4.4f, 7.5f, 19f, 5.6f)
            .says("Look up: a gull is circling",
                "In the Unkechaug language of today, a gull is upucacup.",
                "Another word, arr\u00e1x, was written down at Poospatuck in 1791.\n\nGulls stay on Long Island\u2019s shores all year.",
                JEFFERSON + "; " + DICTIONARY + "186."),
        new Kind("crow", "Crow", "crow-fly").circles(0.86f, 4.2f, 7f, 17f, 5f)
            .says("Look up: a crow is flying over",
                "Long Island\u2019s ancestors told that corn came to them from a crow, who dropped the seeds from its beak over the village.",
                "So crows were driven from the cornfields at harvest but not harmed.\n\nThe Unkechaug word written down at Poospatuck in 1791 is "
                    + "conc\u00f3nchus. In the Unkechaug dictionary of today it is k\u00f4k\u00f4c.",
                "John A. Strong, The Algonquian Peoples of Long Island from Earliest Times to 1700 (Empire State Books, 1997), pp. 94\u201396; "
                    + JEFFERSON + "; " + DICTIONARY + "99."),
        new Kind("dove", "Dove", "dove-fly").crosses(0.7f, 4.2f, 5.4f, 14f, 3)
            .says("Look up: doves are flying over",
                "In 1916 James Waters, called Wild Pigeon, was chief of the Montauk Tribal Council while the Montaukett fought in court for their land.",
                "The Unkechaug word for dove written down at Poospatuck in 1791 is ma-owks. In the Unkechaug dictionary of today it is wusqhun.",
                "\u201cHow the Montauk Lost Their Land,\u201d in Gaynell Stone, ed., The History and Archaeology of the Montauk, 2nd ed. (Suffolk County "
                    + "Archaeological Association, 1993), p. 113; " + JEFFERSON + "; " + DICTIONARY + "205."),
        new Kind("duck", "Duck", "american-black-duck-fly").crosses(0.95f, 5.2f, 7.4f, 19f, 5)
            .says("Look up: ducks are flying over",
                "Shinnecock ancestors made decoys of reeds to draw ducks in. Later carvers used cedar, pine and black walnut.",
                "Charles Sumner Bunn and his cousin Eugene Cuffee were known for the decoys they carved on the Shinnecock "
                    + "Reservation.\n\nThe Unkechaug word written down at Poospatuck in 1791 is nan\u00e1secus. In the Unkechaug dictionary of today "
                    + "it is qiqikum.",
                CATALOGUE + "p. 13; " + JEFFERSON + "; " + DICTIONARY + "157; Robert S. Gerard Jr., \u201cShinnecock Indian Duck Decoys,\u201d in Gaynell Stone, ed., The "
                    + "Shinnecock Indians: A Culture History (Suffolk County Archaeological Association, 1983), pp. 297\u2013299."),
        new Kind("goose", "Goose", "geese-fly").crosses(1.4f, 5.6f, 10.5f, 26f, 7).months(10, 3)
            .says("Look up: geese are flying over",
                "Shinnecock ancestors fanned goose wings to start fires and to smoke food.",
                "Geese have long fed Shinnecock families, and their feathers are still made into fans and worn in clothing. Hunters take care not "
                    + "to disturb the nests.\n\nThe Unkechaug word written down at Poospatuck in 1791 is hakenah.",
                CATALOGUE + "pp. 12\u201313; " + JEFFERSON + "."),
    };

    static Kind kind(String key) {
        for (Kind kind : KINDS) if (kind.key.equals(key)) return kind;
        return null;
    }

    private static final Map<String, ArScene.Item> ITEMS = new HashMap<>();

    /** The card of an animal, by item id (ITEM_PREFIX and its key), or null. */
    static synchronized ArScene.Item item(String id) {
        if (id == null || !id.startsWith(ITEM_PREFIX)) return null;
        Kind kind = kind(id.substring(ITEM_PREFIX.length()));
        if (kind == null) return null;
        ArScene.Item item = ITEMS.get(id);
        if (item != null) return item;
        item = new ArScene.Item();
        item.id = id;
        item.layer = ArScene.LAYER_ARCHIVAL;
        item.kind = ArScene.KIND_NOTE;
        item.kicker = kind.sky() ? "ANIMALS OF THE SKY" : "ANIMALS OF THE LAND";
        item.title = kind.name;
        item.caption = kind.caption;
        item.more = kind.more;
        item.credit = kind.credit;
        ITEMS.put(id, item);
        return item;
    }

    static String labelTexture(Kind kind) {
        return LABEL + kind.key;
    }

    /** Its name on a small dark plate, no wider than the name. */
    static Bitmap label(Kind kind) {
        Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
        words.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        words.setTextSize(54);
        words.setColor(Color.WHITE);
        int width = Math.round(words.measureText(kind.name)) + 68;
        int height = 92;
        Bitmap plate = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(plate);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.argb(190, 22, 20, 26));
        canvas.drawRoundRect(new RectF(1, 1, width - 1, height - 1), 45, 45, back);
        canvas.drawText(kind.name, 34, 65, words);
        return plate;
    }

    /** How tall that plate is in the world, seen from this far: about the same size on the screen wherever the animal is. */
    static float labelHeight(float away) {
        return Math.max(0.05f, away * 0.03f);
    }

    private static final Map<String, ArAnimalShape> SHAPES = new HashMap<>();

    /** The model if it has been read already, or null. */
    static ArAnimalShape read(Kind kind) {
        synchronized (SHAPES) {
            return SHAPES.get(kind.key);
        }
    }

    /** Off the GL thread: the model, read once (about 25 KB). */
    static ArAnimalShape read(Kind kind, AssetManager assets) throws IOException {
        ArAnimalShape shape = read(kind);
        if (shape != null) return shape;
        try (InputStream in = assets.open(FOLDER + kind.file + ".bin")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(40_000);
            byte[] part = new byte[16_384];
            for (int count; (count = in.read(part)) > 0; ) bytes.write(part, 0, count);
            shape = ArAnimalShape.read(bytes.toByteArray());
        }
        synchronized (SHAPES) {
            SHAPES.put(kind.key, shape);
        }
        return shape;
    }

    /** Lets the models go (ArActivity.releaseSharedMemory). */
    static void releaseMemory() {
        synchronized (SHAPES) {
            SHAPES.clear();
        }
    }

    /**
     * What an animal is drawn with while it is here: a mesh moved to its limbs' places before each picture. A flock shares three,
     * its birds' wings not all beating together.
     */
    static final class Body {
        final ArAnimalShape shape;
        private final ArGl.Mesh[] meshes;
        private final float[] moved;
        private final float[] angles = new float[ArAnimalShape.LIMBS];

        Body(ArAnimalShape shape, int flock) {
            this.shape = shape;
            moved = new float[shape.points * ArAnimalShape.FLOATS];
            meshes = new ArGl.Mesh[Math.min(3, flock)];
            for (int i = 0; i < meshes.length; i++) meshes[i] = new ArGl.Mesh(moved, shape.corners);
        }

        private void pose(int i, float[] turned, ArAnimalVisit visit) {
            shape.pose(turned, visit.wag, visit.sway, visit.phase, moved);
            meshes[i].vertices.position(0);
            meshes[i].vertices.put(moved).position(0);
        }

        /**
         * GL thread: adds the animal as its visit has it now, `home` in the world; true when anything of it shows. On the ground it
         * casts its shadow; in the sky it shows only where the camera sees sky.
         */
        boolean add(Kind kind, ArAnimalVisit visit, float[] home, float shown, List<ArGl.MeshDraw> draws) {
            float alpha = visit.alpha * shown;
            if (alpha < 0.01f) return false;
            boolean sky = kind.sky();
            if (!sky) {
                pose(0, visit.angles, visit);
                float[] foot = {home[0] + visit.x, home[1] + visit.y, home[2] + visit.z};
                float[] model = model(foot, visit, 0f, 0f, kind.ways.length, visit.rise - shape.lowest * kind.ways.length);
                ArGl.MeshDraw draw = painted(meshes[0], model, alpha);
                draw.shadow(foot, new float[] {0f, 1f, 0f}, ArGl.SUN, kind.ways.length * 1.9f, 0.34f * alpha);
                draws.add(draw);
                return true;
            }
            for (int i = 0; i < meshes.length; i++) {
                if (i == 0) {
                    pose(0, visit.angles, visit);
                } else {
                    java.util.Arrays.fill(angles, 0f);
                    visit.wings(visit.seconds() + i * 2.3f, angles);
                    pose(i, angles, visit);
                }
            }
            float[] middle = {home[0] + visit.x, home[1] + visit.y, home[2] + visit.z};
            for (int k = 0; k < kind.ways.flock; k++) {
                float[] at = ArAnimalVisit.place(k, kind.ways.length);
                float bob = k == 0 ? 0f : 0.16f * kind.ways.length * (float) Math.sin(visit.seconds() * 0.8f + k * 1.9f);
                ArGl.MeshDraw draw = painted(meshes[k % meshes.length], model(middle, visit, at[0], at[1], kind.ways.length, visit.rise + bob), alpha);
                draw.skyOnly = true;
                draws.add(draw);
            }
            return true;
        }

        private static ArGl.MeshDraw painted(ArGl.Mesh mesh, float[] model, float alpha) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.solid(mesh, model, new float[] {1f, 1f, 1f, alpha});
            draw.painted = true;
            draw.lightInNormal = true;
            draw.ambient = 0.62f;
            return draw;
        }
    }

    /** Where it stands: `back` metres behind and `right` metres beside the spot, turned its way, banked and tipped. */
    private static float[] model(float[] spot, ArAnimalVisit visit, float back, float right, float length, float lift) {
        float c = (float) Math.cos(visit.heading);
        float s = (float) Math.sin(visit.heading);
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        Matrix.translateM(m, 0, spot[0] - c * back + s * right, spot[1] + lift, spot[2] + s * back + c * right);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(visit.heading), 0f, 1f, 0f);
        if (visit.pitch != 0f) Matrix.rotateM(m, 0, (float) Math.toDegrees(visit.pitch), 0f, 0f, 1f);
        if (visit.roll != 0f) Matrix.rotateM(m, 0, (float) Math.toDegrees(visit.roll), 1f, 0f, 0f);
        Matrix.scaleM(m, 0, length, length, length);
        return m;
    }

    /** The kinds about in this month, on the ground or in the sky. */
    static List<Kind> about(int month, boolean sky) {
        List<Kind> out = new ArrayList<>();
        for (Kind kind : KINDS) if (kind.sky() == sky && kind.about(month)) out.add(kind);
        return out;
    }

    static String describe(Kind kind, float away) {
        return String.format(Locale.US, "Animal %s comes by, %.1f m ahead", kind.key, away);
    }
}
