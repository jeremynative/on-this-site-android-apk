package com.nativelongisland.onthissite;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.opengl.Matrix;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Native plants that come up out of the ground in AR outdoors, each in the look of the season the
 * visitor is in: in flower, in fruit, in fall colour or in winter (Jeremy, 2026-12-12: "seasonal
 * plants in that season outdoors start. Native plants"). Walking up to one brings its card: what
 * Shinnecock elders remembered of it in the Shinnecock Environmental Department's 2014 catalogue
 * (On This Site's Knowledgebase plant pages), the word recorded for it where there is one, and how
 * to know it. The plants themselves are the website's (assets/ar/plants, read by ArPlantShapes):
 * one shape a look and one painted sheet a plant, made by the website's scripts/quest/plants from
 * photographs of the real plants, the same ones its 3D window and the headset map show (Jeremy,
 * 2026-12-16: "Many of them look absolutely nothing like their real life equivalent"). Only plants
 * native to Long Island; never a foraging guide.
 */
final class ArPlants {
    private ArPlants() {}

    static final String SHADE = "plants:shade";
    static final String MOTE = "plants:mote";
    static final String SHEET = "plants:sheet:";
    static final String FACE = "plants:face:";
    static final String ITEM_PREFIX = "plant-";
    // The name over one set down from the Place drawer, and its card: the plant's key and the number of its look.
    static final String PLACED_PREFIX = "placed-plant-";
    private static final String LABEL = "plants:label:";
    static final float LABEL_WIDTH = 0.24f;
    static final float CARD_WIDTH = 0.46f;
    static final float CARD_ASPECT = 460f / 512f;
    // How near the visitor comes before a plant's card stands up beside it (metres).
    static final float WAKE_WITHIN = 1.7f;
    private static final String FOLDER = "ar/plants/";

    /** One look of a plant through the year: its label (as the website names it) and the months it shows (bit m-1 for month m). */
    static final class Stage {
        final String label;
        final int months;
        // Winter: the pods split and the heads gone to fluff, so its specks are seeds blowing sideways.
        boolean open;

        Stage(String label, int months) {
            this.label = label;
            this.months = months;
        }

        Stage open() {
            open = true;
            return this;
        }

        boolean in(int month) {
            return (months & (1 << (month - 1))) != 0;
        }

        /** Its part of the file names: "In flower" is in-flower. */
        String file() {
            return label.toLowerCase(Locale.US).replaceAll("[^a-z]+", "-");
        }
    }

    static int months(int... list) {
        int bits = 0;
        for (int month : list) bits |= 1 << (month - 1);
        return bits;
    }

    static final class Species {
        final String key;
        final String name;
        String word = "";
        String wordMeaning = "";
        // Its name in the Unkechaug dictionary, and the medicine Shinnecock elders told for their catalogue: the same words and pages as the
        // website's (scripts/quest/own_words.py there). A plant with none recorded has none.
        String unkechaug = "";
        String unkechaugSays = "";
        int unkechaugPage;
        String medicine = "";
        String medicinePage = "";
        int page;
        String caption = "";
        String more = "";
        String caution = "";
        String[] marks = {};
        // How tall it stands and how wide it spreads (metres), its tallest and widest look.
        float height;
        float spread;
        Stage[] stages = {};

        Species(String key, String name) {
            this.key = key;
            this.name = name;
        }

        Species word(String recorded, String meaning) {
            word = recorded;
            wordMeaning = meaning;
            return this;
        }

        Species unkechaug(String name, String words, int dictionaryPage) {
            unkechaug = name;
            unkechaugSays = words;
            unkechaugPage = dictionaryPage;
            return this;
        }

        Species medicine(String words, String pdfPage) {
            medicine = words;
            medicinePage = pdfPage;
            return this;
        }

        Species page(int pdfPage) {
            page = pdfPage;
            return this;
        }

        Species says(String lead, String rest) {
            caption = lead;
            more = rest;
            return this;
        }

        Species caution(String words) {
            caution = words;
            return this;
        }

        Species marks(String... identifiers) {
            marks = identifiers;
            return this;
        }

        Species size(float tall, float wide) {
            height = tall;
            spread = wide;
            return this;
        }

        Species stages(Stage... looks) {
            stages = looks;
            return this;
        }
    }

    // Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders (2014),
    // through On This Site's Knowledgebase pages (wiki 28, 148, 160, 162, 164-174, 177, 178); words
    // from Thomas Jefferson's Unquachog vocabulary (1791) on the Native Plants page (wiki 66).
    static final Species[] SPECIES = {
        new Species("shadbush", "Shadbush").page(17)
            .says("Its flowering was a sign that frost was over and the spring shad run was coming.",
                "Shinnecock elders' 2014 catalogue remembers the fruit as food and as an ingredient in pemmican: the plant is a seasonal "
                    + "sign connecting land, water and work. \"Wild pear,\" \"June berry\" and \"serviceberry\" are names listed with it.")
            .marks("White five-petalled flowers early in spring", "Small oval, finely toothed leaves", "Small dark purple berries")
            .size(1.66f, 1.32f)
            .stages(new Stage("In flower", months(4)),
                new Stage("In fruit", months(6))),
        new Species("strawberry", "Wild strawberry").word("wótahomon", "strawberry").page(20)
            .unkechaug("wutáhim", "The Unkechaug word for strawberry is wutáhim, \u201cheart-berry.\u201d Its moon is "
                    + "Wutáhim Wiyon.", 206)
            .says("Small wild strawberries are remembered through gathering close to the ground at the time of the Strawberry Moon.",
                "The elders' catalogue connects the fruit with the heart and with a Shinnecock story of Strawberry Woman.")
            .marks("Leaves in threes, toothed", "White five-petalled flowers", "Runners creeping along the ground")
            .size(0.16f, 0.64f)
            .stages(new Stage("In flower", months(5)),
                new Stage("In fruit", months(6))),
        new Species("beach-plum", "Beach plum").word("sassemenac", "plum tree").page(15)
            .says("A hardy shrub of dunes and bay shores. It blooms from mid-May to June, and its plums are ready in August to early "
                    + "September.",
                "Shinnecock elders remembered gathering beach plums to make jam for their households and to sell in town, and noticed "
                    + "fewer plants along the water as building increased. Plum Island, Manittuwond, was once a place where Native people "
                    + "from the North and South Forks, and Pequot people from New England, came to harvest beach plums.")
            .marks("White flowers in spring", "Small oval, toothed leaves", "Round purple-blue plums")
            .size(1.04f, 1.28f)
            .stages(new Stage("In flower", months(5, 6)),
                new Stage("In fruit", months(8, 9))),
        new Species("blueberry", "Blueberry").page(19)
            .unkechaug("sôht", "The Unkechaug word for blueberry is sôht.", 173)
            .says("Elders recalled berry picking in the woods and the Pine Barrens.",
                "The elders' catalogue describes blueberries dried for later use, used with meat, and added to samp with corn. "
                    + "Gathering and keeping the berries made a short season last.")
            .marks("Small white bell-shaped flowers", "Blue berries with a little crown at the end", "Leaves turn red in fall")
            .size(1.31f, 1.32f)
            .stages(new Stage("In flower", months(5)),
                new Stage("In fruit", months(7, 8)),
                new Stage("Fall colour", months(10))),
        new Species("huckleberry", "Huckleberry").page(18)
            .says("Huckleberries were an important part of Shinnecock food life, gathered with other berries and baked in pies.",
                "The elders' catalogue names dwarf and blue huckleberries, and ties knowing the berries to the edges of the woods.")
            .marks("A low, twiggy shrub", "Small oval leaves", "Dark blue-black berries")
            .size(0.59f, 1.12f)
            .stages(new Stage("In fruit", months(7, 8)),
                new Stage("Fall colour", months(10))),
        new Species("blackberry", "Wild blackberry").page(19)
            .medicine("Women drank a tea of raspberry for the pains of giving birth, and blackberry was used the same "
                    + "way.", "19")
            .says("Bramble fruits went into jams, pies, flavorings and dried foods, and fed wildlife as well as people.",
                "The elders' catalogue lists blackberries and raspberries together. By 2014 the elders were concerned that wild "
                    + "blackberries had become harder to find.")
            .marks("Arching, prickly canes", "Leaves of three to five leaflets", "Berries red at first, then black")
            .size(1.23f, 1.58f)
            .stages(new Stage("In flower", months(6)),
                new Stage("In fruit", months(7, 8))),
        new Species("elderberry", "Elderberry").page(20)
            .medicine("Elderberry tea is remembered for keeping off colds and the flu.", "20")
            .says("Elderberry blossoms, fruit drinks, pies and flavorings are remembered in the elders' catalogue.",
                "The catalogue also notes historical medicinal uses.")
            .marks("Flat clusters of tiny white flowers", "Leaves of five to nine leaflets", "Drooping clusters of dark purple berries")
            .size(1.52f, 1.66f)
            .stages(new Stage("In flower", months(6, 7)),
                new Stage("In fruit", months(8, 9))),
        new Species("chokecherry", "Chokecherry").page(15)
            .medicine("The bark was used for teas, and the berries for teas and syrups. The leaves, the pits and "
                    + "other parts of the tree can be poisonous.", "15")
            .says("Chokecherries appear in memories of jams, sauces, seasonings and meals with meat.",
                "The elders' catalogue describes drying and storing the fruit as part of a wider food tradition, and records caution "
                    + "about different parts of the plant.")
            .marks("Long sprays of small white flowers", "Oval, finely toothed leaves", "Hanging strings of dark red to black cherries")
            .size(1.51f, 1.22f)
            .stages(new Stage("In flower", months(5)),
                new Stage("In fruit", months(8))),
        new Species("grape", "Wild grape").word("catémenón", "grape vine").page(17)
            .unkechaug("winom", "The Unkechaug word for grape is winom.", 195)
            .says("Elders described gathering grapes together and making preserves in one another's kitchens.",
                "In the elders' account, shared work and passing knowledge on are at the heart of the fruit's story. The vines were also "
                    + "used in basket weaving.")
            .marks("A climbing vine with curling tendrils", "Broad, lobed, toothed leaves", "Bunches of small dark grapes")
            .size(1.21f, 1.34f)
            .stages(new Stage("In fruit", months(9)),
                new Stage("Fall colour", months(10))),
        new Species("cranberry", "Cranberry").page(18)
            .unkechaug("pôcum", "The Unkechaug word for cranberry is pôcum.", 150)
            .medicine("Cranberries were laid on open wounds to help them heal, and taken for pains of the belly.", "18")
            .says("Elders remembered cranberry places that changed after the 1938 hurricane.",
                "The elders' catalogue connects cranberries with keeping food and with dyes for woven materials, and records concern "
                    + "about changes to the places the berries grow.")
            .marks("Low, trailing stems", "Tiny leathery leaves", "Shiny red berries into winter")
            .size(0.11f, 0.52f)
            .stages(new Stage("In fruit", months(9, 10, 11, 12, 1))),
        new Species("milkweed", "Milkweed").page(23)
            .medicine("The sticky white juice was put on cuts, and used for infections of the ear.", "23")
            .says("Shinnecock elders recorded milkweed as a food and medicine plant and as a home for butterflies.",
                "They also noticed that a familiar milkweed patch was growing smaller.")
            .caution("Butterfly weed, on the same page of the catalogue, can be toxic when taken improperly.")
            .marks("A tall stem with broad paired leaves", "Round clusters of pink flowers", "Pods that split to free silky seeds")
            .size(1.09f, 0.88f)
            .stages(new Stage("In flower", months(6, 7, 8)),
                new Stage("Seed pods", months(9, 10)),
                new Stage("Winter", months(11, 12, 1, 2)).open()),
        new Species("cattail", "Cattail").page(7)
            .medicine("The roots were ground into a flour that helped wounds heal, or drunk as a tea.", "7")
            .says("Cattails were sewn into dwelling coverings and woven into baskets and carrying bags.",
                "The elders' catalogue also records food, medicinal and personal-care uses: a wetland plant that supported many parts "
                    + "of household life.")
            .marks("Long, flat, upright leaves", "Brown, sausage-shaped seed heads", "Grows in wet places")
            .size(1.54f, 0.9f)
            .stages(new Stage("In leaf", months(5)),
                new Stage("Seed heads", months(6, 7, 8, 9)),
                new Stage("Winter", months(10, 11, 12, 1, 2, 3, 4)).open()),
        new Species("white-pine", "Eastern white pine").page(16)
            .unkechaug("kow", "The Unkechaug word for pine is kow. Among the pines is kowák.", 99)
            .medicine("Tea from the pine is rich in vitamin C. The inner bark was mixed with other medicines and laid "
                    + "on wounds.", "16")
            .says("Pine pitch sealed containers and structures, and pine supplied building material.",
                "The elders' catalogue also records food and medicinal traditions, placing the tree within the work of making and "
                    + "keeping a home.")
            .marks("Soft needles in bundles of five", "Branches in tiers around the trunk", "Long, slender cones")
            .size(1.82f, 1.2f)
            .stages(new Stage("Evergreen", months(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12))),
        new Species("sassafras", "Sassafras").page(21)
            .unkechaug("sasôkapámuk", "The Unkechaug name of the sassafras tree is sasôkapámuk.", 164)
            .medicine("The roots were boiled for a tea that people came to call \u201cthe cure all.\u201d The inner "
                    + "bark was chewed to clean the teeth. The tree's oils can be harmful in the fall.", "21")
            .says("A culturally important tree. Elders remembered sharing sassafras tea with newcomers during sickness.",
                "The elders' catalogue describes sassafras used for flavoring, aromatic products and historical remedies.")
            .marks("Leaves in three shapes: oval, mitten and three-lobed", "Green twigs", "Bright orange and red in fall")
            .size(1.5f, 0.98f)
            .stages(new Stage("In leaf", months(5, 6, 7, 8, 9)),
                new Stage("Fall colour", months(10, 11))),
        new Species("spicebush", "Spicebush").page(21)
            .says("Elders remembered spicebush, with sassafras and evergreen shrubs, for flavor and around their homes.",
                "The elders' catalogue sets the remembered use of spicebush, sassafras and evergreen shrubs beside culinary bay leaves, "
                    + "which came from elsewhere.")
            .marks("Tiny yellow flowers on bare twigs in early spring", "Smooth oval, fragrant leaves", "Shiny red berries in fall")
            .size(1.39f, 1.42f)
            .stages(new Stage("In flower", months(3, 4)),
                new Stage("In fruit", months(9, 10))),
        new Species("mint", "Wild mint").page(22)
            .medicine("Mint went into medicine teas, and was burned or steeped. With tree oils and other plants it "
                    + "made a lotion that kept insects away.", "22-23")
            .says("Mint gathering was remembered as shared work, guided by its scent and flowers.",
                "The elders' catalogue records flavoring, aromatic and ceremonial uses, and concern that building or spraying may have "
                    + "reduced familiar patches.")
            .marks("Square stems", "Paired, toothed leaves", "Rings of small pale purple flowers")
            .size(0.5f, 0.52f)
            .stages(new Stage("In leaf", months(6)),
                new Stage("In flower", months(7, 8, 9))),
        new Species("pokeweed", "Pokeweed").page(14)
            .medicine("The dried berries, mixed with other medicine plants and gum from the stem, cleaned wounds. It "
                    + "took careful preparation by people who knew the plant.", "14")
            .says("Pokeweed appears in food, medicine and dye traditions, and knowing it mattered because it is poisonous.",
                "The elders' catalogue repeatedly warns that pokeweed can be poisonous and that careful preparation was essential. The "
                    + "berries' colour was used for marking and dyeing.")
            .caution("Poisonous: never touch the berries to your mouth or eat any part.")
            .marks("Thick magenta stems", "Large smooth leaves", "Drooping strings of dark purple berries")
            .size(1.31f, 1.2f)
            .stages(new Stage("In fruit", months(8, 9, 10)))};


    static final String NOT_A_GUIDE = "This is not a foraging guide: look, don't pick, and never eat or use a plant because of this app.";
    private static final String CATALOGUE = "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders, "
        + "April 4, 2014, PDF p. ";
    static final String REMEMBERED = "This is what elders remember, not advice.";
    private static final String DICTIONARY = "Stephanie Fielding with Chief Harry Wallace, Modern Unkechaug Grammar and Dictionary "
        + "(2021 edition), p. ";
    private static final String JEFFERSON = "Thomas Jefferson, Unquachog vocabulary collected at Brookhaven, June 13, 1791, in Bonvillain "
        + "and Stone, Languages and Lore of the Long Island Indians, pp. 17-18";

    static Species species(String key) {
        for (Species species : SPECIES) if (species.key.equals(key)) return species;
        return null;
    }

    static int index(String key) {
        for (int i = 0; i < SPECIES.length; i++) if (SPECIES[i].key.equals(key)) return i;
        return -1;
    }

    /** Which of a plant's looks shows in this month (1-12), or -1 when it shows in none. */
    static int stage(Species species, int month) {
        for (int i = 0; i < species.stages.length; i++) if (species.stages[i].in(month)) return i;
        return -1;
    }

    /** The plants that show in this month, by index. */
    static List<Integer> inSeason(int month) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < SPECIES.length; i++) if (stage(SPECIES[i], month) >= 0) out.add(i);
        return out;
    }

    private static final Map<String, ArScene.Item> ITEMS = new HashMap<>();

    /** The AR card for a plant in this month's look, by item id (ITEM_PREFIX and its key), or null. */
    static ArScene.Item item(String id, int month) {
        if (id == null || !id.startsWith(ITEM_PREFIX)) return null;
        Species species = species(id.substring(ITEM_PREFIX.length()));
        if (species == null) return null;
        return card(id, species, Math.max(0, stage(species, month)));
    }

    /** The same card for a plant set down from the Place drawer, in the look it was set down in, by its name's id; or null. */
    static ArScene.Item placedItem(String id) {
        if (id == null || !id.startsWith(PLACED_PREFIX)) return null;
        int colon = id.lastIndexOf(':');
        Species species = species(id.substring(PLACED_PREFIX.length(), colon));
        return species == null ? null : card(id, species, Integer.parseInt(id.substring(colon + 1)));
    }

    static String placedId(Species species, int look) {
        return PLACED_PREFIX + species.key + ":" + look;
    }

    private static synchronized ArScene.Item card(String id, Species species, int look) {
        String cacheKey = id + ":" + look;
        ArScene.Item cached = ITEMS.get(cacheKey);
        if (cached != null) return cached;
        ArScene.Item item = new ArScene.Item();
        item.id = id;
        item.layer = ArScene.LAYER_ARCHIVAL;
        item.kind = ArScene.KIND_NOTE;
        item.kicker = "NATIVE PLANT · " + species.stages[look].label.toUpperCase(Locale.US);
        item.title = species.name;
        item.caption = species.caption;
        StringBuilder more = new StringBuilder(species.more);
        if (!species.unkechaug.isEmpty()) more.append("\n\n").append(species.unkechaugSays);
        if (!species.word.isEmpty()) {
            more.append("\n\nThomas Jefferson wrote down ").append(species.word).append(", \u201c").append(species.wordMeaning)
                .append("\u201d, among the Unquachog (Poospatuck) words he recorded at Brookhaven in 1791. The spelling is his.");
        }
        if (!species.medicine.isEmpty()) more.append("\n\nAs medicine: ").append(species.medicine).append(' ').append(REMEMBERED);
        StringBuilder marks = new StringBuilder();
        for (String mark : species.marks) {
            if (marks.length() > 0) marks.append("; ");
            marks.append(Character.toLowerCase(mark.charAt(0))).append(mark.substring(1));
        }
        more.append("\n\nHow to know it: ").append(marks).append('.');
        if (!species.caution.isEmpty()) more.append("\n\n").append(species.caution);
        more.append("\n\n").append(NOT_A_GUIDE);
        item.more = more.toString();
        item.credit = CATALOGUE + (species.medicinePage.isEmpty() ? species.page : species.medicinePage)
            + (species.unkechaug.isEmpty() ? "" : "; " + DICTIONARY + species.unkechaugPage)
            + (species.word.isEmpty() ? "" : "; " + JEFFERSON) + ".";
        ITEMS.put(cacheKey, item);
        return item;
    }

    static String faceTexture(Species species, int look) {
        return FACE + species.key + ":" + look;
    }

    static String sheetTexture(Species species) {
        return SHEET + species.key;
    }

    static String labelTexture(Species species) {
        return LABEL + species.key;
    }

    /** What one from the Place drawer is drawn with (off the GL thread): its shape is read with its sheet, so the two are ready together. */
    static Bitmap texture(ArPlace.Asset asset, String key, AssetManager assets) {
        try {
            if (key.startsWith(LABEL)) return ArMidden.face("NATIVE PLANT", asset.plant().name);
            mesh(assets, asset.plant(), asset.plantLook());
            return texture(assets, key);
        } catch (IOException error) {
            throw new IllegalStateException(asset.id + " unreadable", error);
        }
    }

    /** Its picture in the drawer: the plant in this look, as its card shows it. */
    static Bitmap tile(Species species, int look, AssetManager assets) {
        Bitmap tile = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Bitmap picture = cardPicture(assets, species, look);
        if (picture == null) return tile;
        float fit = 236f / Math.max(picture.getWidth(), picture.getHeight());
        float wide = picture.getWidth() * fit;
        float tall = picture.getHeight() * fit;
        new Canvas(tile).drawBitmap(picture, null, new RectF((256 - wide) / 2, (256 - tall) / 2, (256 + wide) / 2, (256 + tall) / 2),
            new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        picture.recycle();
        return tile;
    }

    /** Every texture the plants use: the shade and motes, each plant's sheet and each look's card face. */
    static List<String> textures() {
        List<String> keys = new ArrayList<>();
        keys.add(SHADE);
        keys.add(MOTE);
        for (Species species : SPECIES) {
            keys.add(sheetTexture(species));
            for (int i = 0; i < species.stages.length; i++) keys.add(faceTexture(species, i));
        }
        return keys;
    }

    static Bitmap texture(AssetManager assets, String key) throws IOException {
        if (key.startsWith(FACE)) {
            String rest = key.substring(FACE.length());
            int colon = rest.lastIndexOf(':');
            Species species = species(rest.substring(0, colon));
            if (species == null) throw new IllegalArgumentException(key);
            return face(assets, species, Integer.parseInt(rest.substring(colon + 1)));
        }
        if (key.startsWith(SHEET)) {
            try (InputStream in = assets.open(FOLDER + key.substring(SHEET.length()) + ".webp")) {
                Bitmap sheet = ArPlace.decodeLikePng(in);
                if (sheet == null) throw new IOException(key + " unreadable");
                return sheet;
            }
        }
        switch (key) {
            case SHADE: return shade();
            case MOTE: return mote();
            default: throw new IllegalArgumentException(key);
        }
    }

    /**
     * A plant's sheet and its smaller copies, each half the last down to 1 x 1, for the GPU to read at
     * a distance (ArGl.queueTexture with levels). A leaf's or a needle's edge thins out in each smaller
     * copy until it falls below the cut; as the website does for the same sheets (plant-shapes.js),
     * each copy's cover is made more solid by 0.4 for every halving (colours kept, as GLUtils keeps them
     * multiplied by it), so a pine seen from a few metres keeps its needles.
     */
    static Bitmap[] sheetLevels(Bitmap sheet) {
        int count = 1 + (int) Math.floor(Math.log(Math.max(sheet.getWidth(), sheet.getHeight())) / Math.log(2) + 1e-6);
        Bitmap[] levels = new Bitmap[count];
        levels[0] = sheet;
        for (int level = 1; level < count; level++) {
            Bitmap before = levels[level - 1];
            Bitmap half = Bitmap.createScaledBitmap(before, Math.max(1, before.getWidth() / 2), Math.max(1, before.getHeight() / 2), true);
            if (half == before) half = before.copy(Bitmap.Config.ARGB_8888, true);
            levels[level] = half;
        }
        for (int level = 1; level < count; level++) {
            Bitmap copy = levels[level];
            float boost = 1f + 0.4f * level;
            int width = copy.getWidth();
            int height = copy.getHeight();
            int[] pixels = new int[width * height];
            copy.getPixels(pixels, 0, width, 0, 0, width, height);
            for (int i = 0; i < pixels.length; i++) {
                int colour = pixels[i];
                int alpha = colour >>> 24;
                if (alpha == 0 || alpha == 255) continue;
                pixels[i] = (Math.min(255, Math.round(alpha * boost)) << 24) | (colour & 0xffffff);
            }
            Bitmap boosted = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            boosted.setPixels(pixels, 0, width, 0, 0, width, height);
            copy.recycle();
            levels[level] = boosted;
        }
        return levels;
    }

    // ---- Where a plant stands ----

    /**
     * A plant's model matrix: standing at foot (world), turned to yaw (radians), grown this far out
     * of the ground (0 to 1, a little past full and back as it finishes) and swaying in the air.
     */
    static float[] model(float[] foot, float yaw, float grow, float time, float sway) {
        float g = Math.max(0f, Math.min(1f, grow));
        float up = 1f - (float) Math.pow(1f - g, 2.4f);
        float wide = (1f - (float) Math.pow(1f - g, 3f)) * (1f + 0.07f * (float) Math.sin(Math.PI * g));
        float[] model = new float[16];
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, foot[0], foot[1], foot[2]);
        Matrix.rotateM(model, 0, (float) Math.toDegrees(yaw), 0f, 1f, 0f);
        Matrix.rotateM(model, 0, sway * (1.3f * (float) Math.sin(time * 1.15f) + 0.5f * (float) Math.sin(time * 2.7f + 1f)), 1f, 0f, 0f);
        Matrix.rotateM(model, 0, sway * 1.0f * (float) Math.sin(time * 0.83f + 2f), 0f, 0f, 1f);
        Matrix.scaleM(model, 0, Math.max(0.02f, wide), Math.max(0.02f, up), Math.max(0.02f, wide));
        return model;
    }

    /** Its draw, fading in or out with alpha; nothing until its shape and its sheet are ready. */
    static void addMesh(Species species, int look, float[] model, float alpha, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArPlantShapes.Shape shape = built(species, look);
        String sheet = sheetTexture(species);
        if (shape == null || !ready.has(sheet) || alpha <= 0.01f) return;
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(shape.mesh, model, sheet);
        draw.lightInNormal = true;
        draw.ambient = 0.58f;
        draw.gloss = 0.06f;
        draw.shine = 18f;
        draw.color = new float[] {1f, 1f, 1f, alpha};
        meshes.add(draw);
    }

    /** Its matrix where it was set down (base is its anchor, with the visitor's turn), swaying a little in the air. */
    static float[] placedModel(float[] base, float scale, float time) {
        float[] model = new float[16];
        Matrix.multiplyMM(model, 0, base, 0, model(new float[] {0f, 0f, 0f}, 0f, 1f, time, 1f), 0);
        Matrix.scaleM(model, 0, scale, scale, scale);
        return model;
    }

    /** How tall a plant stands (metres), for its card and tap box: its tallest look. */
    static float height(Species species) {
        return species.height;
    }

    // ---- The shapes, read when first needed (off the GL thread) and kept for the visit ----

    private static final Map<String, ArPlantShapes.Shape> SHAPES = new HashMap<>();

    static ArPlantShapes.Shape mesh(AssetManager assets, Species species, int look) throws IOException {
        String key = species.key + ":" + look;
        synchronized (SHAPES) {
            ArPlantShapes.Shape shape = SHAPES.get(key);
            if (shape != null) return shape;
        }
        ArPlantShapes.Shape shape = ArPlantShapes.read(assets, FOLDER + species.key + "-" + species.stages[look].file() + ".bin");
        synchronized (SHAPES) {
            SHAPES.put(key, shape);
        }
        return shape;
    }

    static ArPlantShapes.Shape built(Species species, int look) {
        synchronized (SHAPES) {
            return SHAPES.get(species.key + ":" + look);
        }
    }

    /** Lets go of the shapes kept between AR visits (ArActivity.releaseSharedMemory). */
    static void releaseMemory() {
        synchronized (SHAPES) {
            SHAPES.clear();
        }
    }

    /** A soft dark pool for under a plant (premultiplied: black, fading to nothing at the edge). */
    private static Bitmap shade() {
        Bitmap bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(64, 64, 64, new int[] {Color.argb(150, 0, 0, 0), Color.argb(70, 0, 0, 0), Color.argb(0, 0, 0, 0)},
            new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(64, 64, 64, paint);
        return bitmap;
    }

    /** A soft white speck (a drifting seed or pollen, drawn additive). */
    private static Bitmap mote() {
        Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(32, 32, 32, new int[] {Color.argb(255, 255, 255, 255), Color.argb(90, 255, 255, 255), Color.argb(0, 255, 255, 255)},
            new float[] {0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(32, 32, 32, paint);
        return bitmap;
    }

    // ---- The card that stands beside a plant ----

    private static final int GREEN = Color.rgb(156, 204, 112);

    private static StaticLayout lines(String text, TextPaint paint, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.0f).setIncludePad(false).build();
    }

    /** The card's face for one look: the season, the name, the recorded word, the plant in this look and how to know it. */
    private static Bitmap face(AssetManager assets, Species species, int look) {
        Stage stage = species.stages[look];
        int width = 512;
        int height = 460;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.argb(244, 24, 28, 26));
        RectF card = new RectF(3, 3, width - 3, height - 3);
        canvas.drawRoundRect(card, 30, 30, back);
        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(5f);
        border.setColor(GREEN);
        canvas.drawRoundRect(card, 30, 30, border);
        TextPaint kicker = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        kicker.setColor(GREEN);
        kicker.setTextSize(19f);
        kicker.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        kicker.setLetterSpacing(0.06f);
        canvas.drawText(("NATIVE PLANT · " + stage.label).toUpperCase(Locale.US), 24, 44, kicker);
        TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        title.setColor(Color.WHITE);
        title.setTextSize(36f);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        canvas.drawText(species.name, 24, 86, title);
        float top = 104f;
        String named = !species.unkechaug.isEmpty() ? species.unkechaug + " · its Unkechaug name"
            : species.word.isEmpty() ? "" : species.word + " · " + species.wordMeaning + " (Unquachog, 1791)";
        if (!named.isEmpty()) {
            TextPaint word = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            word.setColor(Color.rgb(242, 206, 120));
            word.setTextSize(20f);
            word.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
            canvas.drawText(named, 24, 116, word);
            top = 132f;
        }
        // The plant itself in this look, as it stands in AR (rendered from the same shape by the website's
        // scripts/render-model-pictures.mjs --app).
        float boxTop = top + 6;
        float boxBottom = height - 46;
        Bitmap picture = cardPicture(assets, species, look);
        if (picture != null) {
            float fit = Math.min(226f / picture.getWidth(), (boxBottom - boxTop) / picture.getHeight());
            float w = picture.getWidth() * fit;
            float h = picture.getHeight() * fit;
            RectF place = new RectF(24 + (226 - w) / 2, boxTop + (boxBottom - boxTop - h) / 2, 24 + (226 + w) / 2, boxTop + (boxBottom - boxTop + h) / 2);
            canvas.drawBitmap(picture, null, place, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
            picture.recycle();
        }
        // How to know it.
        TextPaint mark = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        mark.setColor(Color.WHITE);
        mark.setTextSize(20.5f);
        mark.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(GREEN);
        float y = boxTop + 6;
        int textX = 262;
        int textWidth = width - textX - 22;
        float room = (boxBottom - boxTop) / Math.max(1, species.marks.length);
        for (String words : species.marks) {
            StaticLayout layout = lines(words, mark, textWidth);
            canvas.drawCircle(textX - 14, y + 13, 5f, dot);
            canvas.save();
            canvas.translate(textX, y);
            layout.draw(canvas);
            canvas.restore();
            y += Math.max(room, layout.getHeight() + 10);
        }
        TextPaint more = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        more.setColor(Color.rgb(170, 178, 172));
        more.setTextSize(16f);
        String hint = species.medicine.isEmpty() ? "Tap to read more" : "Tap to read about its medicine";
        canvas.drawText(hint, width - 22 - more.measureText(hint), height - 20, more);
        TextPaint note = new TextPaint(more);
        note.setColor(Color.rgb(150, 160, 150));
        canvas.drawText("Look, don't pick", 24, height - 20, note);
        return bitmap;
    }

    /** The plant in this look as the card shows it (assets/ar/plants/<key>-<look>-card.webp), or null. */
    private static Bitmap cardPicture(AssetManager assets, Species species, int look) {
        try (InputStream in = assets.open(FOLDER + species.key + "-" + species.stages[look].file() + "-card.webp")) {
            return android.graphics.BitmapFactory.decodeStream(in);
        } catch (IOException error) {
            return null;
        }
    }
}
