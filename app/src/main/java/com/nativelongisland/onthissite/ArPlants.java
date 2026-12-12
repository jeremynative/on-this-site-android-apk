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
import android.graphics.Typeface;
import android.opengl.Matrix;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Native plants that come up out of the ground in AR outdoors, each in the look of the season the
 * visitor is in: in flower, in fruit, in fall colour or in winter (Jeremy, 2026-12-12: "seasonal
 * plants in that season outdoors start. Native plants"). Walking up to one brings its card: what
 * Shinnecock elders remembered of it in the Shinnecock Environmental Department's 2014 catalogue
 * (On This Site's Knowledgebase plant pages), the word recorded for it where there is one, and how
 * to know it. Built in code: stems and berries as geometry, leaves and flowers cut out of one
 * drawn atlas. Only plants native to Long Island; never a foraging guide.
 */
final class ArPlants {
    private ArPlants() {}

    static final String ATLAS = "plants:atlas";
    static final String SHADE = "plants:shade";
    static final String MOTE = "plants:mote";
    static final String FACE = "plants:face:";
    static final String ITEM_PREFIX = "plant-";
    static final float CARD_WIDTH = 0.46f;
    static final float CARD_ASPECT = 460f / 512f;
    // How near the visitor comes before a plant's card stands up beside it (metres).
    static final float WAKE_WITHIN = 1.7f;

    // ---- Colours ----

    static final int SPRING = 0, SUMMER = 1, DEEP = 2, YELLOW = 3, ORANGE = 4, RED = 5, TAN = 6, REDBROWN = 7, GREYGREEN = 8, BLUEGREEN = 9;
    private static final int[] PALETTE = {
        Color.rgb(132, 182, 76), Color.rgb(76, 136, 54), Color.rgb(44, 100, 48), Color.rgb(214, 176, 58), Color.rgb(214, 116, 44),
        Color.rgb(180, 48, 42), Color.rgb(178, 150, 104), Color.rgb(122, 58, 42), Color.rgb(134, 160, 120), Color.rgb(60, 108, 90)};

    // Stems, berries and the other solid colours: small squares in the atlas's last row.
    static final int S_BARK = 0, S_BARK_DARK = 1, S_STEM_GREEN = 2, S_STEM_RED = 3, S_STEM_TAN = 4, S_PINE_BARK = 5, S_CONE = 6,
        S_BERRY_RED = 7, S_CHERRY = 8, S_BLUEBERRY = 9, S_BLACK = 10, S_PLUM = 11, S_PURPLE = 12, S_UNRIPE = 13, S_POD_GREEN = 14,
        S_POD_BROWN = 15, S_SPIKE = 16, S_BLADE_GREEN = 17, S_BLADE_TAN = 18, S_SNAG = 19, S_SHADBERRY = 20, S_FLUFF = 21, S_STRAWBERRY = 22,
        S_CANE = 23;
    private static final int[] SWATCHES = {
        Color.rgb(104, 84, 66), Color.rgb(70, 56, 46), Color.rgb(96, 140, 64), Color.rgb(168, 44, 110), Color.rgb(168, 142, 100),
        Color.rgb(92, 78, 70), Color.rgb(132, 96, 60), Color.rgb(206, 34, 30), Color.rgb(96, 18, 30), Color.rgb(70, 96, 150),
        Color.rgb(26, 22, 34), Color.rgb(92, 70, 128), Color.rgb(52, 26, 62), Color.rgb(188, 60, 54), Color.rgb(112, 146, 88),
        Color.rgb(132, 104, 72), Color.rgb(92, 56, 34), Color.rgb(98, 138, 66), Color.rgb(186, 162, 112), Color.rgb(150, 140, 128),
        Color.rgb(64, 40, 84), Color.rgb(238, 234, 226), Color.rgb(214, 30, 40), Color.rgb(112, 52, 56)};

    // ---- Leaves and flowers in the atlas (8 x 8 cells of 128 px) ----

    static final int OVAL = 0, TOOTHED = 1, TRIFOLIATE = 2, COMPOUND = 3, LOBED = 4, MITTEN = 5, TRILOBE = 6, LANCE = 7, BROAD = 8,
        TINY = 9, NEEDLES = 10;
    private static final int[] LEAF_ROW = {0, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6};
    private static final int[] LEAF_COL = {0, 0, 0, 4, 0, 4, 0, 4, 0, 4, 0};
    private static final int[][] LEAF_COLOURS = {
        {SPRING, SUMMER, DEEP, YELLOW, ORANGE, RED, TAN, REDBROWN},
        {SPRING, SUMMER, DEEP, YELLOW, ORANGE, RED, TAN, REDBROWN},
        {SPRING, SUMMER, RED, REDBROWN},
        {SPRING, SUMMER, DEEP, RED},
        {SPRING, SUMMER, YELLOW, TAN},
        {SUMMER, YELLOW, ORANGE, RED},
        {SUMMER, YELLOW, ORANGE, RED},
        {SPRING, SUMMER, DEEP, TAN},
        {SUMMER, GREYGREEN, YELLOW, TAN},
        {SUMMER, DEEP, REDBROWN, RED},
        {DEEP, BLUEGREEN}};

    static final int F_WHITE5 = 0, F_UMBEL_WHITE = 1, F_UMBEL_PINK = 2, F_YELLOW = 3, F_WHORL = 4, F_RACEME = 5, F_BELL = 6;
    private static final int[][] FLOWER_CELL = {{2, 6}, {3, 6}, {4, 6}, {5, 6}, {6, 6}, {7, 6}, {0, 7}};
    private static final int[] FLUFF_CELL = {1, 7};
    private static final int CELL = 128;
    private static final int SIZE = 1024;

    // ---- What grows ----

    static final int SHRUB = 0, LOW_SHRUB = 1, STRAWBERRY = 2, CRANBERRY = 3, BRAMBLE = 4, VINE = 5, MILKWEED = 6, MINT = 7,
        POKEWEED = 8, CATTAIL = 9, PINE = 10, SAPLING = 11;
    // How its fruit hangs.
    static final int BERRIES = 0, PLUMS = 1, RACEMES = 2, BUNCHES = 3, FLAT_CLUSTERS = 4, PODS = 5, CONES = 6, SPIKES = 7;

    /** One look of a plant through the year: its label, the months it shows (bit m-1 for month m), and what it bears. */
    static final class Stage {
        final String label;
        final int months;
        // The leaves' colour (PALETTE index), or -1 for none (bare twigs, a winter stem).
        final int leaf;
        final int flower;
        final int fruit;
        final int fruitKind;
        // Winter: dry and bent (cattails, milkweed); pods split with their silk out.
        boolean dry;
        boolean open;
        // Some leaves of another colour among them (fall), or the leaves only half out (early spring).
        int mixed = -1;
        float leafScale = 1f;

        Stage(String label, int months, int leaf, int flower, int fruit, int fruitKind) {
            this.label = label;
            this.months = months;
            this.leaf = leaf;
            this.flower = flower;
            this.fruit = fruit;
            this.fruitKind = fruitKind;
        }

        Stage dry() {
            dry = true;
            return this;
        }

        Stage open() {
            open = true;
            return this;
        }

        Stage mixed(int colour) {
            mixed = colour;
            return this;
        }

        Stage small(float scale) {
            leafScale = scale;
            return this;
        }

        boolean in(int month) {
            return (months & (1 << (month - 1))) != 0;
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
        int page;
        String caption = "";
        String more = "";
        String caution = "";
        String[] marks = {};
        int form;
        float height;
        float spread;
        int leaf;
        float leafLength;
        float leafWidth;
        float flowerSize = 0.04f;
        float fruitSize = 0.007f;
        int fruitCount = 14;
        int stem = S_BARK;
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

        Species grows(int how, float tall, float wide, int stemColour) {
            form = how;
            height = tall;
            spread = wide;
            stem = stemColour;
            return this;
        }

        Species leaves(int shape, float length, float width) {
            leaf = shape;
            leafLength = length;
            leafWidth = width;
            return this;
        }

        Species bears(float flower, float fruit, int count) {
            flowerSize = flower;
            fruitSize = fruit;
            fruitCount = count;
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
            .grows(SHRUB, 1.65f, 0.95f, S_BARK).leaves(TOOTHED, 0.08f, 0.045f).bears(0.04f, 0.0078f, 26)
            .stages(new Stage("In flower", months(4), SPRING, F_WHITE5, -1, BERRIES).small(0.6f),
                new Stage("In fruit", months(6), SUMMER, -1, S_SHADBERRY, BERRIES)),
        new Species("strawberry", "Wild strawberry").word("wótahomon", "strawberry").page(20)
            .says("Small wild strawberries are remembered through gathering close to the ground at the time of the Strawberry Moon.",
                "The elders' catalogue connects the fruit with the heart and with a Shinnecock story of Strawberry Woman.")
            .marks("Leaves in threes, toothed", "White five-petalled flowers", "Runners creeping along the ground")
            .grows(STRAWBERRY, 0.16f, 0.62f, S_STEM_GREEN).leaves(TRIFOLIATE, 0.075f, 0.075f).bears(0.03f, 0.012f, 9)
            .stages(new Stage("In flower", months(5), SPRING, F_WHITE5, -1, BERRIES),
                new Stage("In fruit", months(6), SUMMER, -1, S_STRAWBERRY, BERRIES)),
        new Species("beach-plum", "Beach plum").word("sassemenac", "plum tree").page(15)
            .says("A hardy shrub of dunes and bay shores. It blooms from mid-May to June, and its plums are ready in August to early "
                    + "September.",
                "Shinnecock elders remembered gathering beach plums to make jam for their households and to sell in town, and noticed "
                    + "fewer plants along the water as building increased. Plum Island, Manittuwond, was once a place where Native people "
                    + "from the North and South Forks, and Pequot people from New England, came to harvest beach plums.")
            .marks("White flowers in spring", "Small oval, toothed leaves", "Round purple-blue plums")
            .grows(SHRUB, 1.1f, 1.05f, S_BARK_DARK).leaves(TOOTHED, 0.07f, 0.038f).bears(0.036f, 0.0125f, 40)
            .stages(new Stage("In flower", months(5, 6), SPRING, F_WHITE5, -1, PLUMS).small(0.75f),
                new Stage("In fruit", months(8, 9), SUMMER, -1, S_PLUM, PLUMS)),
        new Species("blueberry", "Blueberry").page(19)
            .says("Elders recalled berry picking in the woods and the Pine Barrens.",
                "The elders' catalogue describes blueberries dried for later use, used with meat, and added to samp with corn. "
                    + "Gathering and keeping the berries made a short season last.")
            .marks("Small white bell-shaped flowers", "Blue berries with a little crown at the end", "Leaves turn red in fall")
            .grows(SHRUB, 1.25f, 0.9f, S_BARK).leaves(OVAL, 0.065f, 0.032f).bears(0.04f, 0.007f, 32)
            .stages(new Stage("In flower", months(5), SPRING, F_BELL, -1, BERRIES).small(0.8f),
                new Stage("In fruit", months(7, 8), SUMMER, -1, S_BLUEBERRY, BERRIES),
                new Stage("Fall colour", months(10), RED, -1, -1, BERRIES).mixed(ORANGE)),
        new Species("huckleberry", "Huckleberry").page(18)
            .says("Huckleberries were an important part of Shinnecock food life, gathered with other berries and baked in pies.",
                "The elders' catalogue names dwarf and blue huckleberries, and ties knowing the berries to the edges of the woods.")
            .marks("A low, twiggy shrub", "Small oval leaves", "Dark blue-black berries")
            .grows(LOW_SHRUB, 0.55f, 0.8f, S_BARK).leaves(OVAL, 0.05f, 0.026f).bears(0.025f, 0.006f, 32)
            .stages(new Stage("In fruit", months(7, 8), SUMMER, -1, S_BLACK, BERRIES),
                new Stage("Fall colour", months(10), RED, -1, -1, BERRIES).mixed(REDBROWN)),
        new Species("blackberry", "Wild blackberry").page(19)
            .says("Bramble fruits went into jams, pies, flavorings and dried foods, and fed wildlife as well as people.",
                "The elders' catalogue lists blackberries and raspberries together. By 2014 the elders were concerned that wild "
                    + "blackberries had become harder to find.")
            .marks("Arching, prickly canes", "Leaves of three to five leaflets", "Berries red at first, then black")
            .grows(BRAMBLE, 1.0f, 1.2f, S_CANE).leaves(COMPOUND, 0.12f, 0.1f).bears(0.04f, 0.011f, 14)
            .stages(new Stage("In flower", months(6), SUMMER, F_WHITE5, -1, BERRIES),
                new Stage("In fruit", months(7, 8), SUMMER, -1, S_BLACK, BERRIES)),
        new Species("elderberry", "Elderberry").page(20)
            .says("Elderberry blossoms, fruit drinks, pies and flavorings are remembered in the elders' catalogue.",
                "The catalogue also notes historical medicinal uses.")
            .marks("Flat clusters of tiny white flowers", "Leaves of five to nine leaflets", "Drooping clusters of dark purple berries")
            .grows(SHRUB, 1.6f, 1.15f, S_BARK).leaves(COMPOUND, 0.15f, 0.12f).bears(0.16f, 0.0048f, 9)
            .stages(new Stage("In flower", months(6, 7), SUMMER, F_UMBEL_WHITE, -1, FLAT_CLUSTERS),
                new Stage("In fruit", months(8, 9), SUMMER, -1, S_PURPLE, FLAT_CLUSTERS)),
        new Species("chokecherry", "Chokecherry").page(15)
            .says("Chokecherries appear in memories of jams, sauces, seasonings and meals with meat.",
                "The elders' catalogue describes drying and storing the fruit as part of a wider food tradition, and records caution "
                    + "about different parts of the plant.")
            .marks("Long sprays of small white flowers", "Oval, finely toothed leaves", "Hanging strings of dark red to black cherries")
            .grows(SHRUB, 1.5f, 0.9f, S_BARK_DARK).leaves(TOOTHED, 0.09f, 0.045f).bears(0.14f, 0.0068f, 14)
            .stages(new Stage("In flower", months(5), SPRING, F_RACEME, -1, RACEMES),
                new Stage("In fruit", months(8), SUMMER, -1, S_CHERRY, RACEMES)),
        new Species("grape", "Wild grape").word("catémenón", "grape vine").page(17)
            .says("Elders described gathering grapes together and making preserves in one another's kitchens.",
                "In the elders' account, shared work and passing knowledge on are at the heart of the fruit's story. The vines were also "
                    + "used in basket weaving.")
            .marks("A climbing vine with curling tendrils", "Broad, lobed, toothed leaves", "Bunches of small dark grapes")
            .grows(VINE, 1.15f, 0.9f, S_BARK).leaves(LOBED, 0.14f, 0.14f).bears(0.03f, 0.0078f, 8)
            .stages(new Stage("In fruit", months(9), SUMMER, -1, S_PURPLE, BUNCHES),
                new Stage("In fruit", months(10), YELLOW, -1, S_PURPLE, BUNCHES).mixed(SUMMER)),
        new Species("cranberry", "Cranberry").page(18)
            .says("Elders remembered cranberry places that changed after the 1938 hurricane.",
                "The elders' catalogue connects cranberries with keeping food and with dyes for woven materials, and records concern "
                    + "about changes to the places the berries grow.")
            .marks("Low, trailing stems", "Tiny leathery leaves", "Shiny red berries into winter")
            .grows(CRANBERRY, 0.1f, 0.66f, S_BARK).leaves(TINY, 0.07f, 0.05f).bears(0.03f, 0.0095f, 18)
            .stages(new Stage("In fruit", months(9, 10, 11, 12, 1), DEEP, -1, S_BERRY_RED, BERRIES).mixed(REDBROWN)),
        new Species("milkweed", "Milkweed").page(23)
            .says("Shinnecock elders recorded milkweed as a food and medicine plant and as a home for butterflies.",
                "They also noticed that a familiar milkweed patch was growing smaller.")
            .caution("Butterfly weed, on the same page of the catalogue, can be toxic when taken improperly.")
            .marks("A tall stem with broad paired leaves", "Round clusters of pink flowers", "Pods that split to free silky seeds")
            .grows(MILKWEED, 1.05f, 0.5f, S_STEM_GREEN).leaves(BROAD, 0.14f, 0.065f).bears(0.085f, 0.02f, 7)
            .stages(new Stage("In flower", months(6, 7, 8), SUMMER, F_UMBEL_PINK, -1, PODS),
                new Stage("Seed pods", months(9, 10), YELLOW, -1, S_POD_GREEN, PODS).mixed(SUMMER),
                new Stage("Winter", months(11, 12, 1, 2), -1, -1, S_POD_BROWN, PODS).dry().open()),
        new Species("cattail", "Cattail").page(7)
            .says("Cattails were sewn into dwelling coverings and woven into baskets and carrying bags.",
                "The elders' catalogue also records food, medicinal and personal-care uses: a wetland plant that supported many parts "
                    + "of household life.")
            .marks("Long, flat, upright leaves", "Brown, sausage-shaped seed heads", "Grows in wet places")
            .grows(CATTAIL, 1.5f, 0.5f, S_BLADE_GREEN).bears(0f, 0.018f, 4)
            .stages(new Stage("In leaf", months(5), SPRING, -1, -1, SPIKES),
                new Stage("Seed heads", months(6, 7, 8, 9), SUMMER, -1, S_SPIKE, SPIKES),
                new Stage("Winter", months(10, 11, 12, 1, 2, 3, 4), TAN, -1, S_SPIKE, SPIKES).dry().open()),
        new Species("white-pine", "Eastern white pine").page(16)
            .says("Pine pitch sealed containers and structures, and pine supplied building material.",
                "The elders' catalogue also records food and medicinal traditions, placing the tree within the work of making and "
                    + "keeping a home.")
            .marks("Soft needles in bundles of five", "Branches in tiers around the trunk", "Long, slender cones")
            .grows(PINE, 1.75f, 1.0f, S_PINE_BARK).leaves(NEEDLES, 0.13f, 0.1f).bears(0f, 0.022f, 3)
            .stages(new Stage("Evergreen", months(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12), BLUEGREEN, -1, S_CONE, CONES)),
        new Species("sassafras", "Sassafras").page(21)
            .says("A culturally important tree. Elders remembered sharing sassafras tea with newcomers during sickness.",
                "The elders' catalogue describes sassafras used for flavoring, aromatic products and historical remedies.")
            .marks("Leaves in three shapes: oval, mitten and three-lobed", "Green twigs", "Bright orange and red in fall")
            .grows(SAPLING, 1.55f, 0.95f, S_STEM_GREEN).leaves(MITTEN, 0.15f, 0.11f).bears(0f, 0f, 0)
            .stages(new Stage("In leaf", months(5, 6, 7, 8, 9), SUMMER, -1, -1, BERRIES),
                new Stage("Fall colour", months(10, 11), ORANGE, -1, -1, BERRIES).mixed(RED)),
        new Species("spicebush", "Spicebush").page(21)
            .says("Elders remembered spicebush, with sassafras and evergreen shrubs, for flavor and around their homes.",
                "The elders' catalogue sets the remembered use of spicebush, sassafras and evergreen shrubs beside culinary bay leaves, "
                    + "which came from elsewhere.")
            .marks("Tiny yellow flowers on bare twigs in early spring", "Smooth oval, fragrant leaves", "Shiny red berries in fall")
            .grows(SHRUB, 1.3f, 1.0f, S_BARK).leaves(OVAL, 0.1f, 0.05f).bears(0.05f, 0.007f, 26)
            .stages(new Stage("In flower", months(3, 4), -1, F_YELLOW, -1, BERRIES),
                new Stage("In fruit", months(9, 10), YELLOW, -1, S_BERRY_RED, BERRIES).mixed(SUMMER)),
        new Species("mint", "Wild mint").page(22)
            .says("Mint gathering was remembered as shared work, guided by its scent and flowers.",
                "The elders' catalogue records flavoring, aromatic and ceremonial uses, and concern that building or spraying may have "
                    + "reduced familiar patches.")
            .marks("Square stems", "Paired, toothed leaves", "Rings of small pale purple flowers")
            .grows(MINT, 0.5f, 0.55f, S_STEM_GREEN).leaves(LANCE, 0.07f, 0.03f).bears(0.075f, 0f, 0)
            .stages(new Stage("In leaf", months(6), SUMMER, -1, -1, BERRIES),
                new Stage("In flower", months(7, 8, 9), SUMMER, F_WHORL, -1, BERRIES)),
        new Species("pokeweed", "Pokeweed").page(14)
            .says("Pokeweed appears in food, medicine and dye traditions, and knowing it mattered because it is poisonous.",
                "The elders' catalogue repeatedly warns that pokeweed can be poisonous and that careful preparation was essential. The "
                    + "berries' colour was used for marking and dyeing.")
            .caution("Poisonous: never touch the berries to your mouth or eat any part.")
            .marks("Thick magenta stems", "Large smooth leaves", "Drooping strings of dark purple berries")
            .grows(POKEWEED, 1.4f, 1.0f, S_STEM_RED).leaves(OVAL, 0.22f, 0.09f).bears(0f, 0.0075f, 9)
            .stages(new Stage("In fruit", months(8, 9, 10), SUMMER, -1, S_PURPLE, RACEMES).mixed(YELLOW))};

    static final String NOT_A_GUIDE = "This is not a foraging guide: look, don't pick, and never eat or use a plant because of this app.";
    private static final String CATALOGUE = "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders, "
        + "April 4, 2014, PDF p. ";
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
    static synchronized ArScene.Item item(String id, int month) {
        if (id == null || !id.startsWith(ITEM_PREFIX)) return null;
        Species species = species(id.substring(ITEM_PREFIX.length()));
        if (species == null) return null;
        int look = Math.max(0, stage(species, month));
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
        if (!species.word.isEmpty()) {
            more.append("\n\nThomas Jefferson wrote down ").append(species.word).append(", \u201c").append(species.wordMeaning)
                .append("\u201d, among the Unquachog (Poospatuck) words he recorded at Brookhaven in 1791. The spelling is his.");
        }
        StringBuilder marks = new StringBuilder();
        for (String mark : species.marks) {
            if (marks.length() > 0) marks.append("; ");
            marks.append(Character.toLowerCase(mark.charAt(0))).append(mark.substring(1));
        }
        more.append("\n\nHow to know it: ").append(marks).append('.');
        if (!species.caution.isEmpty()) more.append("\n\n").append(species.caution);
        more.append("\n\n").append(NOT_A_GUIDE);
        item.more = more.toString();
        item.credit = CATALOGUE + species.page + (species.word.isEmpty() ? "" : "; " + JEFFERSON) + ".";
        ITEMS.put(cacheKey, item);
        return item;
    }

    static String faceTexture(Species species, int look) {
        return FACE + species.key + ":" + look;
    }

    /** Every texture the plants use: the atlas, the shade and motes, and each look's card face. */
    static List<String> textures() {
        List<String> keys = new ArrayList<>();
        keys.add(ATLAS);
        keys.add(SHADE);
        keys.add(MOTE);
        for (Species species : SPECIES) for (int i = 0; i < species.stages.length; i++) keys.add(faceTexture(species, i));
        return keys;
    }

    static Bitmap texture(String key) {
        if (key.startsWith(FACE)) {
            String rest = key.substring(FACE.length());
            int colon = rest.lastIndexOf(':');
            Species species = species(rest.substring(0, colon));
            if (species == null) throw new IllegalArgumentException(key);
            return face(species, Integer.parseInt(rest.substring(colon + 1)));
        }
        switch (key) {
            case ATLAS: return atlas();
            case SHADE: return shade();
            case MOTE: return mote();
            default: throw new IllegalArgumentException(key);
        }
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

    /** Its draw, fading in or out with alpha; nothing until its mesh and the atlas are ready. */
    static void addMesh(Species species, int look, float[] model, float alpha, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArGl.Mesh mesh = built(species, look);
        if (mesh == null || !ready.has(ATLAS) || alpha <= 0.01f) return;
        ArGl.MeshDraw draw = ArGl.MeshDraw.textured(mesh, model, ATLAS);
        draw.ambient = 0.58f;
        draw.gloss = 0.1f;
        draw.shine = 18f;
        draw.color = new float[] {1f, 1f, 1f, alpha};
        meshes.add(draw);
    }

    /** How tall a plant stands (metres), for its card and tap box. */
    static float height(Species species) {
        return species.height;
    }

    // ---- The meshes, built when first needed (off the GL thread) and kept for the visit ----

    private static final Map<String, ArGl.Mesh> MESHES = new HashMap<>();

    static synchronized ArGl.Mesh mesh(Species species, int look) {
        String key = species.key + ":" + look;
        ArGl.Mesh mesh = MESHES.get(key);
        if (mesh == null) {
            mesh = build(species, species.stages[look], 7300L + 131L * index(species.key) + 17L * look);
            MESHES.put(key, mesh);
        }
        return mesh;
    }

    static synchronized ArGl.Mesh built(Species species, int look) {
        return MESHES.get(species.key + ":" + look);
    }

    /** Lets go of the meshes kept between AR visits (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        MESHES.clear();
    }

    private static ArGl.Mesh build(Species species, Stage stage, long seed) {
        Builder b = new Builder();
        Random random = new Random(seed);
        switch (species.form) {
            case SHRUB: shrub(b, random, species, stage, false); break;
            case LOW_SHRUB: shrub(b, random, species, stage, true); break;
            case STRAWBERRY: strawberry(b, random, species, stage); break;
            case CRANBERRY: cranberry(b, random, species, stage); break;
            case BRAMBLE: bramble(b, random, species, stage); break;
            case VINE: vine(b, random, species, stage); break;
            case MILKWEED: milkweed(b, random, species, stage); break;
            case MINT: mint(b, random, species, stage); break;
            case POKEWEED: pokeweed(b, random, species, stage); break;
            case CATTAIL: cattail(b, random, species, stage); break;
            case PINE: pine(b, random, species, stage); break;
            case SAPLING: sapling(b, random, species, stage); break;
            default: break;
        }
        return b.mesh();
    }

    // A place on a stem where a leaf, flower or fruit can grow: the point and the way out from it.
    private static final class Node {
        final float[] at;
        final float[] out;

        Node(float[] at, float[] out) {
            this.at = at;
            this.out = out;
        }
    }

    private static int leafColour(Stage stage, Random random) {
        return stage.mixed >= 0 && random.nextFloat() < 0.35f ? stage.mixed : stage.leaf;
    }

    /** Several stems from the root, each bending outward and branching twice, leafy along their upper parts. */
    private static void shrub(Builder b, Random r, Species s, Stage st, boolean low) {
        List<Node> nodes = new ArrayList<>();
        int stems = low ? 12 : 7;
        float spacing = low ? 0.035f : 0.045f;
        for (int i = 0; i < stems; i++) {
            double angle = 2 * Math.PI * i / stems + r.nextFloat() * 0.6f;
            float[] out = {(float) Math.cos(angle), 0f, (float) Math.sin(angle)};
            float[] side = {-out[2], 0f, out[0]};
            float baseR = (low ? 0.08f : 0.06f) * r.nextFloat();
            float tall = s.height * (low ? 0.6f + 0.45f * r.nextFloat() : 0.7f + 0.32f * r.nextFloat());
            float lean = s.spread * 0.42f * (0.5f + 0.5f * r.nextFloat());
            float wobble = (r.nextFloat() - 0.5f) * 0.1f;
            float[][] path = new float[8][];
            float[] radii = new float[8];
            for (int k = 0; k < 8; k++) {
                float t = k / 7f;
                float bend = lean * (float) Math.pow(t, 1.4f);
                float sideways = wobble * (float) Math.sin(t * 3f);
                path[k] = new float[] {out[0] * (baseR + bend) + side[0] * sideways, tall * t, out[2] * (baseR + bend) + side[2] * sideways};
                radii[k] = (low ? 0.0055f : 0.014f) * (1f - 0.75f * t) + 0.0012f;
            }
            b.tube(path, radii, s.stem);
            leavesAlong(b, r, s, st, path, 0.55f, spacing, 2, nodes);
            int branches = low ? 2 : 4;
            for (int j = 0; j < branches; j++) {
                float t0 = 0.3f + 0.58f * j / branches + 0.06f * r.nextFloat();
                float[] start = along(path, t0);
                float turn = (r.nextFloat() - 0.5f) * 2.4f;
                float[] dir = normalize(new float[] {out[0] * 0.8f + side[0] * turn * 0.6f, 0.7f + 0.3f * r.nextFloat(), out[2] * 0.8f + side[2] * turn * 0.6f});
                float length = s.height * (0.24f + 0.16f * r.nextFloat()) * (low ? 0.7f : 1f) * (1.2f - 0.45f * t0);
                float[][] twig = new float[5][];
                float[] twigRadii = new float[5];
                for (int k = 0; k < 5; k++) {
                    float t = k / 4f;
                    twig[k] = new float[] {start[0] + dir[0] * length * t, start[1] + dir[1] * length * t + 0.03f * t * t, start[2] + dir[2] * length * t};
                    twigRadii[k] = (low ? 0.003f : 0.0065f) * (1f - 0.7f * t) + 0.001f;
                }
                b.tube(twig, twigRadii, s.stem);
                leavesAlong(b, r, s, st, twig, 0.2f, spacing, 2, nodes);
                if (low) continue;
                for (int k = 0; k < 2; k++) {
                    float t1 = 0.35f + 0.35f * k + 0.1f * r.nextFloat();
                    float[] from = along(twig, t1);
                    float sway = (k == 0 ? 1f : -1f) * (0.6f + 0.4f * r.nextFloat());
                    float[] d2 = normalize(new float[] {dir[0] + side[0] * sway, dir[1] + 0.35f, dir[2] + side[2] * sway});
                    float l2 = length * (0.4f + 0.2f * r.nextFloat());
                    float[][] sub = {from, add(from, scale(d2, l2 * 0.5f)), add(from, scale(d2, l2))};
                    b.tube(sub, new float[] {0.0035f, 0.0025f, 0.0012f}, s.stem);
                    leavesAlong(b, r, s, st, sub, 0.15f, spacing, 2, nodes);
                }
            }
        }
        flowersAndFruit(b, r, s, st, nodes, s.height * (low ? 0.3f : 0.35f));
    }

    /** Leaves (or, bare, only the places for flowers) every so far along a stem from fraction start, alternating sides. */
    private static void leavesAlong(Builder b, Random r, Species s, Stage st, float[][] path, float start, float spacing, List<Node> nodes) {
        leavesAlong(b, r, s, st, path, start, spacing, 1, nodes);
    }

    private static void leavesAlong(Builder b, Random r, Species s, Stage st, float[][] path, float start, float spacing, int perNode, List<Node> nodes) {
        float length = pathLength(path);
        int count = Math.max(1, (int) ((1f - start) * length / spacing));
        for (int i = 0; i <= count; i++) {
            float t = start + (1f - start) * (i + 0.3f * r.nextFloat()) / (count + 0.3f);
            float[] at = along(path, Math.min(1f, t));
            float[] tangent = tangentAlong(path, Math.min(0.999f, t));
            double spin = i * 2.4 + r.nextFloat() * 0.8;
            float[] across = perpendicular(tangent);
            float[] across2 = cross(tangent, across);
            float c = (float) Math.cos(spin);
            float sn = (float) Math.sin(spin);
            float[] outward = normalize(new float[] {across[0] * c + across2[0] * sn, across[1] * c + across2[1] * sn, across[2] * c + across2[2] * sn});
            float[] dir = normalize(new float[] {outward[0] + tangent[0] * 0.55f, outward[1] + tangent[1] * 0.55f + 0.3f, outward[2] + tangent[2] * 0.55f});
            nodes.add(new Node(at, dir));
            if (st.leaf < 0) continue;
            for (int k = 0; k < perNode; k++) {
                float[] leafDir = dir;
                if (k > 0) {
                    double turn = spin + k * 2.3 + r.nextFloat() * 0.5;
                    float tc = (float) Math.cos(turn);
                    float ts = (float) Math.sin(turn);
                    float[] o = normalize(new float[] {across[0] * tc + across2[0] * ts, across[1] * tc + across2[1] * ts, across[2] * tc + across2[2] * ts});
                    leafDir = normalize(new float[] {o[0] + tangent[0] * 0.7f, o[1] + tangent[1] * 0.7f + 0.3f, o[2] + tangent[2] * 0.7f});
                }
                float scale = st.leafScale * (0.78f + 0.42f * r.nextFloat()) * (t > 0.92f ? 0.75f : 1f) * (k > 0 ? 0.85f : 1f);
                int shape = s.leaf;
                if (s.form == SAPLING) shape = new int[] {OVAL, MITTEN, TRILOBE}[r.nextInt(3)];
                b.leaf(at, leafDir, s.leafLength * scale, s.leafWidth * scale, shape, leafColour(st, r), r);
            }
        }
    }

    /** Flowers or fruit at the stems' upper nodes, as this look has them. */
    private static void flowersAndFruit(Builder b, Random r, Species s, Stage st, List<Node> nodes, float above) {
        List<Node> high = new ArrayList<>();
        for (Node node : nodes) if (node.at[1] > above) high.add(node);
        if (high.isEmpty()) high = new ArrayList<>(nodes);
        // On the outside of the plant, where they show: the outer part by height and reach from its middle.
        high.sort((x, y) -> Float.compare(outward(y), outward(x)));
        if (high.size() > 12) high = new ArrayList<>(high.subList(0, Math.max(12, (int) (high.size() * 0.6f))));
        java.util.Collections.shuffle(high, r);
        if (st.flower >= 0) {
            int count = st.flower == F_UMBEL_WHITE ? s.fruitCount + 8 : Math.min(high.size(), s.fruitCount * (st.flower == F_RACEME ? 2 : 4));
            for (int i = 0; i < count && i < high.size(); i++) {
                Node node = high.get(i);
                float size = s.flowerSize * (0.8f + 0.4f * r.nextFloat());
                float[] at = add(node.at, scale(node.out, size * 0.3f));
                if (st.flower == F_WHITE5) {
                    b.facing(at, normalize(new float[] {node.out[0], node.out[1] + 0.8f, node.out[2]}), size, flowerCell(F_WHITE5), r);
                    if (s.form != BRAMBLE && s.form != STRAWBERRY) {
                        float[] twin = add(at, new float[] {(r.nextFloat() - 0.5f) * size, size * 0.5f, (r.nextFloat() - 0.5f) * size});
                        b.facing(twin, normalize(new float[] {-node.out[0], 1f, -node.out[2]}), size * 0.85f, flowerCell(F_WHITE5), r);
                    }
                }
                else if (st.flower == F_YELLOW) b.crossed(at, size, flowerCell(F_YELLOW), r);
                else if (st.flower == F_UMBEL_WHITE) b.crossedBall(add(at, new float[] {0f, size * 0.35f, 0f}), size, flowerCell(F_UMBEL_WHITE), r);
                else b.crossedHanging(at, size, flowerCell(st.flower), r, st.flower == F_RACEME || st.flower == F_BELL);
            }
        }
        if (st.fruit < 0) return;
        for (int i = 0; i < s.fruitCount && i < high.size(); i++) {
            Node node = high.get(i);
            float[] hang = add(node.at, scale(node.out, 0.012f));
            switch (st.fruitKind) {
                case PLUMS:
                    b.sphere(add(hang, new float[] {0f, -s.fruitSize, 0f}), s.fruitSize * (0.85f + 0.3f * r.nextFloat()), s.fruitSize * 1.05f, st.fruit);
                    break;
                case RACEMES: raceme(b, r, hang, s, st); break;
                case FLAT_CLUSTERS: flatCluster(b, r, hang, s, st); break;
                default: {
                    int berries = 2 + r.nextInt(4);
                    for (int k = 0; k < berries; k++) {
                        float[] at = {hang[0] + (r.nextFloat() - 0.5f) * 0.035f, hang[1] - 0.01f - r.nextFloat() * 0.025f, hang[2] + (r.nextFloat() - 0.5f) * 0.035f};
                        int colour = st.fruit == S_BLACK && s.form == BRAMBLE && r.nextFloat() < 0.3f ? S_UNRIPE : st.fruit;
                        float radius = s.fruitSize * (0.8f + 0.35f * r.nextFloat());
                        b.sphere(at, radius, radius * (s.form == BRAMBLE ? 1.25f : 1f), colour);
                    }
                }
            }
        }
    }

    private static float outward(Node node) {
        return (float) Math.hypot(node.at[0], node.at[2]) + 0.45f * node.at[1];
    }

    /** A hanging string of berries (chokecherry, pokeweed). */
    private static void raceme(Builder b, Random r, float[] from, Species s, Stage st) {
        float length = s.form == POKEWEED ? 0.13f + 0.04f * r.nextFloat() : 0.08f + 0.03f * r.nextFloat();
        float[] lean = normalize(new float[] {(r.nextFloat() - 0.5f), 0f, (r.nextFloat() - 0.5f)});
        float[][] path = new float[5][];
        float[] radii = new float[5];
        for (int k = 0; k < 5; k++) {
            float t = k / 4f;
            path[k] = new float[] {from[0] + lean[0] * length * 0.35f * t, from[1] + 0.02f * t - length * t * t, from[2] + lean[2] * length * 0.35f * t};
            radii[k] = 0.0016f;
        }
        b.tube(path, radii, s.form == POKEWEED ? S_STEM_RED : S_STEM_GREEN);
        int berries = (int) (length / 0.011f);
        for (int k = 1; k <= berries; k++) {
            float[] at = along(path, k / (float) berries);
            double a = k * 2.3;
            float[] off = {(float) Math.cos(a) * 0.006f, -0.004f, (float) Math.sin(a) * 0.006f};
            float radius = s.fruitSize * (0.85f + 0.25f * r.nextFloat()) * (s.form == POKEWEED ? 1.15f - 0.4f * k / berries : 1f);
            int colour = s.form == POKEWEED && k > berries * 0.75f ? S_POD_GREEN : st.fruit;
            b.sphere(add(at, off), radius, radius * 0.9f, colour);
        }
    }

    /** A flat, drooping cluster of tiny berries (elderberry). */
    private static void flatCluster(Builder b, Random r, float[] from, Species s, Stage st) {
        float wide = 0.06f + 0.025f * r.nextFloat();
        float[] middle = add(from, new float[] {0f, -0.03f, 0f});
        for (int k = 0; k < 64; k++) {
            double a = k * 2.399;
            float d = wide * (float) Math.sqrt((k + 0.5f) / 64f);
            float[] at = {middle[0] + d * (float) Math.cos(a), middle[1] - 0.25f * d * d / wide - 0.004f * r.nextFloat(), middle[2] + d * (float) Math.sin(a)};
            b.sphere(at, s.fruitSize, s.fruitSize, st.fruit);
        }
        b.tube(new float[][] {from, middle}, new float[] {0.0018f, 0.0014f}, S_STEM_RED);
    }

    /** Rosettes of three-part leaves on a low patch, with runners, flowers and hanging berries. */
    private static void strawberry(Builder b, Random r, Species s, Stage st) {
        List<float[]> crowns = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            double a = i * 2.4 + r.nextFloat();
            float d = s.spread * 0.42f * (float) Math.sqrt((i + 0.5f) / 6f);
            crowns.add(new float[] {d * (float) Math.cos(a), 0f, d * (float) Math.sin(a)});
        }
        for (int i = 0; i < crowns.size(); i++) {
            float[] crown = crowns.get(i);
            int leaves = 4 + r.nextInt(3);
            for (int k = 0; k < leaves; k++) {
                double a = 2 * Math.PI * k / leaves + r.nextFloat() * 0.5;
                float reach = 0.05f + 0.04f * r.nextFloat();
                float rise = 0.09f + 0.06f * r.nextFloat();
                float[] tip = {crown[0] + reach * (float) Math.cos(a), rise, crown[2] + reach * (float) Math.sin(a)};
                float[] mid = {crown[0] + reach * 0.4f * (float) Math.cos(a), rise * 0.75f, crown[2] + reach * 0.4f * (float) Math.sin(a)};
                b.tube(new float[][] {crown, mid, tip}, new float[] {0.0022f, 0.0018f, 0.0014f}, S_STEM_GREEN);
                float[] dir = normalize(new float[] {(float) Math.cos(a), 0.45f + 0.3f * r.nextFloat(), (float) Math.sin(a)});
                b.leaf(tip, dir, s.leafLength * (0.8f + 0.35f * r.nextFloat()), s.leafWidth * (0.8f + 0.35f * r.nextFloat()), TRIFOLIATE, leafColour(st, r), r);
            }
            // A runner on to the next crown.
            float[] next = crowns.get((i + 1) % crowns.size());
            float[] middle = {(crown[0] + next[0]) / 2f, 0.012f, (crown[2] + next[2]) / 2f};
            b.tube(new float[][] {{crown[0], 0.004f, crown[2]}, middle, {next[0], 0.004f, next[2]}}, new float[] {0.0016f, 0.0016f, 0.0016f}, S_STEM_RED);
            if (st.flower >= 0 || st.fruit >= 0) {
                int stalks = 1 + r.nextInt(2);
                for (int k = 0; k < stalks; k++) {
                    double a = r.nextFloat() * 2 * Math.PI;
                    float reach = 0.035f + 0.03f * r.nextFloat();
                    float top = st.flower >= 0 ? 0.11f + 0.04f * r.nextFloat() : 0.06f;
                    float[] end = {crown[0] + reach * (float) Math.cos(a), top, crown[2] + reach * (float) Math.sin(a)};
                    float[] bend = {crown[0] + reach * 0.5f * (float) Math.cos(a), top + 0.02f, crown[2] + reach * 0.5f * (float) Math.sin(a)};
                    if (st.flower >= 0) {
                        b.tube(new float[][] {crown, bend, end}, new float[] {0.0015f, 0.0013f, 0.0012f}, S_STEM_GREEN);
                        b.facing(end, normalize(new float[] {(float) Math.cos(a) * 0.5f, 1f, (float) Math.sin(a) * 0.5f}), s.flowerSize, flowerCell(F_WHITE5), r);
                    } else {
                        float[] low = {end[0] * 1.05f, 0.025f + 0.01f * r.nextFloat(), end[2] * 1.05f};
                        b.tube(new float[][] {crown, bend, low}, new float[] {0.0015f, 0.0013f, 0.0012f}, S_STEM_GREEN);
                        b.sphere(add(low, new float[] {0f, -s.fruitSize * 0.9f, 0f}), s.fruitSize * 0.85f, s.fruitSize * 1.15f, st.fruit);
                    }
                }
            }
        }
    }

    /** Trailing stems over the ground with short uprights of tiny leaves, and red berries among them. */
    private static void cranberry(Builder b, Random r, Species s, Stage st) {
        int runners = 9;
        for (int i = 0; i < runners; i++) {
            double a = 2 * Math.PI * i / runners + r.nextFloat() * 0.5;
            float reach = s.spread * (0.32f + 0.18f * r.nextFloat());
            float[][] path = new float[6][];
            float[] radii = new float[6];
            for (int k = 0; k < 6; k++) {
                float t = k / 5f;
                double bend = a + 0.35 * Math.sin(t * 3 + i);
                path[k] = new float[] {reach * t * (float) Math.cos(bend), 0.008f + 0.006f * (float) Math.sin(t * 7 + i), reach * t * (float) Math.sin(bend)};
                radii[k] = 0.0022f;
            }
            b.tube(path, radii, S_BARK);
            for (int k = 1; k <= 6; k++) {
                float[] at = along(path, k / 6.5f);
                float tall = 0.05f + 0.035f * r.nextFloat();
                float[] top = {at[0], at[1] + tall, at[2]};
                b.tube(new float[][] {at, top}, new float[] {0.0018f, 0.0012f}, S_BARK);
                b.crossedUpright(at, tall * 1.5f, tall * 1.1f, leafCell(TINY, leafColour(st, r)), r);
                if (st.fruit >= 0 && r.nextFloat() < 0.75f) {
                    float[] berry = {at[0] + (r.nextFloat() - 0.5f) * 0.03f, at[1] + s.fruitSize + 0.004f, at[2] + (r.nextFloat() - 0.5f) * 0.03f};
                    b.sphere(berry, s.fruitSize * (0.85f + 0.3f * r.nextFloat()), s.fruitSize, st.fruit);
                }
            }
        }
    }

    /** Arching canes with leaves of several leaflets, berries in clusters near the ends. */
    private static void bramble(Builder b, Random r, Species s, Stage st) {
        List<Node> nodes = new ArrayList<>();
        int canes = 6;
        for (int i = 0; i < canes; i++) {
            double a = 2 * Math.PI * i / canes + r.nextFloat() * 0.5;
            float[] out = {(float) Math.cos(a), 0f, (float) Math.sin(a)};
            float reach = s.spread * (0.35f + 0.2f * r.nextFloat());
            float top = s.height * (0.75f + 0.3f * r.nextFloat());
            float[][] path = new float[8][];
            float[] radii = new float[8];
            for (int k = 0; k < 8; k++) {
                float t = k / 7f;
                float y = top * (float) Math.sin(Math.PI * Math.min(1f, t * 0.82f)) * (t < 0.6f ? 1f : 1f - 0.5f * (t - 0.6f));
                path[k] = new float[] {out[0] * reach * t, Math.max(0.05f, y), out[2] * reach * t};
                radii[k] = 0.0075f * (1f - 0.6f * t) + 0.0015f;
            }
            b.tube(path, radii, s.stem);
            leavesAlong(b, r, s, st, path, 0.2f, 0.1f, nodes);
        }
        flowersAndFruit(b, r, s, st, nodes, s.height * 0.4f);
    }

    /** A grey forked snag with a grape vine climbing it and draping over, bunches hanging under the leaves. */
    private static void vine(Builder b, Random r, Species s, Stage st) {
        float h = s.height;
        float[][] snag = {{0f, 0f, 0f}, {0.02f, h * 0.35f, 0.01f}, {0.0f, h * 0.7f, -0.02f}, {-0.05f, h, -0.03f}};
        b.tube(snag, new float[] {0.03f, 0.026f, 0.02f, 0.012f}, S_SNAG);
        float[][] fork = {{0.0f, h * 0.62f, -0.015f}, {0.14f, h * 0.82f, 0.03f}, {0.25f, h * 0.9f, 0.08f}};
        b.tube(fork, new float[] {0.016f, 0.012f, 0.007f}, S_SNAG);
        List<Node> nodes = new ArrayList<>();
        for (int v = 0; v < 2; v++) {
            float[][] path = new float[14][];
            float[] radii = new float[14];
            for (int k = 0; k < 14; k++) {
                float t = k / 13f;
                double a = t * 9 + v * Math.PI;
                float climb = Math.min(1f, t * 1.25f);
                float[] on = along(snag, climb);
                float spread = t > 0.78f ? (t - 0.78f) * 1.6f : 0f;
                path[k] = new float[] {on[0] + 0.032f * (float) Math.cos(a) + (v == 0 ? spread : -spread * 0.6f), on[1] - spread * 0.5f,
                    on[2] + 0.032f * (float) Math.sin(a) + spread * 0.4f};
                radii[k] = 0.006f * (1f - 0.6f * t) + 0.0015f;
            }
            b.tube(path, radii, S_BARK);
            leavesAlong(b, r, s, st, path, 0.2f, 0.06f, 2, nodes);
        }
        // Grapes hang below the leaves.
        if (st.fruit >= 0) {
            List<Node> high = new ArrayList<>();
            for (Node node : nodes) if (node.at[1] > h * 0.4f) high.add(node);
            java.util.Collections.shuffle(high, r);
            for (int i = 0; i < s.fruitCount && i < high.size(); i++) {
                float[] top = add(high.get(i).at, new float[] {0f, -0.02f, 0f});
                float length = 0.08f + 0.04f * r.nextFloat();
                int rings = 7;
                for (int k = 0; k < rings; k++) {
                    float t = k / (float) (rings - 1);
                    float ring = 0.026f * (1f - 0.8f * t);
                    int around = Math.max(1, (int) (6 * (1f - 0.7f * t)));
                    for (int j = 0; j < around; j++) {
                        double a = 2 * Math.PI * j / around + k * 0.7;
                        float[] at = {top[0] + ring * (float) Math.cos(a), top[1] - length * t, top[2] + ring * (float) Math.sin(a)};
                        b.sphere(at, s.fruitSize * (0.85f + 0.25f * r.nextFloat()), s.fruitSize, st.fruit);
                    }
                }
            }
        }
    }

    /** A few tall stems with broad paired leaves: pink flower balls in summer, pods in fall, split pods and silk in winter. */
    private static void milkweed(Builder b, Random r, Species s, Stage st) {
        int stems = 4;
        for (int i = 0; i < stems; i++) {
            double a = 2 * Math.PI * i / stems + r.nextFloat();
            float[] base = {0.12f * (float) Math.cos(a) * r.nextFloat(), 0f, 0.12f * (float) Math.sin(a) * r.nextFloat()};
            float tall = s.height * (0.75f + 0.3f * r.nextFloat());
            float lean = st.dry ? 0.12f : 0.04f;
            float[] top = {base[0] + lean * (float) Math.cos(a), tall, base[2] + lean * (float) Math.sin(a)};
            float[][] path = {base, {base[0], tall * 0.5f, base[2]}, top};
            b.tube(path, new float[] {0.0075f, 0.006f, 0.0035f}, st.dry ? S_STEM_TAN : S_STEM_GREEN);
            int pairs = 6;
            for (int k = 0; k < pairs; k++) {
                float t = 0.2f + 0.72f * k / pairs;
                float[] at = along(path, t);
                double turn = k * Math.PI / 2 + r.nextFloat() * 0.3;
                for (int side = -1; side <= 1; side += 2) {
                    float[] dir = normalize(new float[] {side * (float) Math.cos(turn), 0.55f, side * (float) Math.sin(turn)});
                    if (st.leaf >= 0) {
                        b.leaf(at, dir, s.leafLength * (1f - 0.3f * t), s.leafWidth * (1f - 0.25f * t), BROAD, leafColour(st, r), r);
                    }
                    if (k >= 3 && side == 1) {
                        float[] near = add(at, scale(dir, 0.03f));
                        if (st.flower >= 0 && k >= 4) {
                            b.crossedBall(add(near, new float[] {0f, 0.02f, 0f}), s.flowerSize * (0.8f + 0.3f * r.nextFloat()), flowerCell(F_UMBEL_PINK), r);
                        } else if (st.fruit >= 0 && k <= 5) {
                            float[] axis = normalize(new float[] {dir[0] * 0.6f, 1f, dir[2] * 0.6f});
                            float[] middle = add(near, scale(axis, 0.05f));
                            b.ellipsoid(middle, axis, 0.05f, s.fruitSize * (st.open ? 0.85f : 1f), st.fruit);
                            if (st.open) b.crossed(add(middle, scale(axis, 0.04f)), 0.07f, FLUFF_CELL, r);
                        }
                    }
                }
            }
        }
    }

    /** Many thin square stems with small paired leaves, rings of pale flowers near the top in summer. */
    private static void mint(Builder b, Random r, Species s, Stage st) {
        int stems = 15;
        for (int i = 0; i < stems; i++) {
            double a = i * 2.4 + r.nextFloat();
            float d = s.spread * 0.4f * (float) Math.sqrt((i + 0.5f) / stems);
            float[] base = {d * (float) Math.cos(a), 0f, d * (float) Math.sin(a)};
            float tall = s.height * (0.65f + 0.4f * r.nextFloat());
            float[] top = {base[0] + 0.03f * (float) Math.cos(a), tall, base[2] + 0.03f * (float) Math.sin(a)};
            float[][] path = {base, {base[0], tall * 0.5f, base[2]}, top};
            b.tube(path, new float[] {0.0028f, 0.0024f, 0.0016f}, S_STEM_GREEN);
            int pairs = 7;
            for (int k = 0; k < pairs; k++) {
                float t = 0.18f + 0.78f * k / pairs;
                float[] at = along(path, t);
                double turn = k * Math.PI / 2;
                for (int side = -1; side <= 1; side += 2) {
                    float[] dir = normalize(new float[] {side * (float) Math.cos(turn), 0.5f, side * (float) Math.sin(turn)});
                    b.leaf(at, dir, s.leafLength * (1f - 0.35f * t), s.leafWidth * (1f - 0.3f * t), LANCE, leafColour(st, r), r);
                }
                if (st.flower >= 0 && k >= pairs - 3) b.crossed(add(at, new float[] {0f, 0.01f, 0f}), s.flowerSize * (1f - 0.15f * (pairs - 1 - k)), flowerCell(F_WHORL), r);
            }
        }
    }

    /** One or two thick magenta stems branching into large leaves, strings of dark berries hanging. */
    private static void pokeweed(Builder b, Random r, Species s, Stage st) {
        List<Node> nodes = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            double a = i * Math.PI + r.nextFloat();
            float[] base = {0.05f * (float) Math.cos(a), 0f, 0.05f * (float) Math.sin(a)};
            float fork = s.height * (0.5f + 0.1f * r.nextFloat());
            float[][] trunk = {base, {base[0], fork * 0.5f, base[2]}, {base[0] * 1.5f, fork, base[2] * 1.5f}};
            b.tube(trunk, new float[] {0.017f, 0.014f, 0.011f}, S_STEM_RED);
            leavesAlong(b, r, s, st, trunk, 0.45f, 0.12f, 2, nodes);
            for (int j = 0; j < 3; j++) {
                double ba = a + (j - 1) * 1.1 + r.nextFloat() * 0.4;
                float length = s.height * (0.4f + 0.15f * r.nextFloat());
                float[] start = trunk[2];
                float[][] branch = new float[4][];
                for (int k = 0; k < 4; k++) {
                    float t = k / 3f;
                    branch[k] = new float[] {start[0] + length * 0.55f * t * (float) Math.cos(ba), start[1] + length * t * (0.9f - 0.25f * t),
                        start[2] + length * 0.55f * t * (float) Math.sin(ba)};
                }
                b.tube(branch, new float[] {0.009f, 0.007f, 0.005f, 0.003f}, S_STEM_RED);
                leavesAlong(b, r, s, st, branch, 0.1f, 0.08f, 2, nodes);
            }
        }
        flowersAndFruit(b, r, s, st, nodes, s.height * 0.55f);
    }

    /** A clump of long blades with seed heads on tall stalks; in winter tan, bent and bursting into fluff. */
    private static void cattail(Builder b, Random r, Species s, Stage st) {
        int blades = 16;
        int colour = st.leaf == TAN ? S_BLADE_TAN : S_BLADE_GREEN;
        for (int i = 0; i < blades; i++) {
            double a = i * 2.4 + r.nextFloat();
            float[] base = {0.08f * (float) Math.cos(a) * r.nextFloat(), 0f, 0.08f * (float) Math.sin(a) * r.nextFloat()};
            float tall = s.height * (0.7f + 0.35f * r.nextFloat()) * (st.leaf == SPRING ? 0.7f : 1f);
            float lean = 0.05f + 0.18f * r.nextFloat();
            boolean bent = st.dry && r.nextFloat() < 0.45f;
            float[][] path = new float[9][];
            for (int k = 0; k < 9; k++) {
                float t = k / 8f;
                float y = tall * t;
                float out = lean * t * t;
                if (bent && t > 0.55f) {
                    float over = (t - 0.55f) / 0.45f;
                    y = tall * 0.55f + tall * 0.45f * (float) Math.cos(over * 1.9f) * 0.6f;
                    out += tall * 0.45f * (float) Math.sin(over * 1.9f) * 0.7f;
                }
                path[k] = new float[] {base[0] + out * (float) Math.cos(a), y, base[2] + out * (float) Math.sin(a)};
            }
            b.blade(path, 0.019f, a + 0.5 * r.nextFloat(), colour);
        }
        if (st.fruit < 0) return;
        for (int i = 0; i < s.fruitCount; i++) {
            double a = i * 2.1 + r.nextFloat();
            float[] base = {0.05f * (float) Math.cos(a), 0f, 0.05f * (float) Math.sin(a)};
            float tall = s.height * (0.85f + 0.2f * r.nextFloat());
            float[] top = {base[0] + 0.05f * (float) Math.cos(a), tall, base[2] + 0.05f * (float) Math.sin(a)};
            b.tube(new float[][] {base, {base[0], tall * 0.5f, base[2]}, top}, new float[] {0.005f, 0.004f, 0.0025f}, st.dry ? S_STEM_TAN : S_STEM_GREEN);
            float[] head = along(new float[][] {base, {base[0], tall * 0.5f, base[2]}, top}, 0.82f);
            float[] axis = normalize(new float[] {top[0] - head[0], top[1] - head[1], top[2] - head[2]});
            boolean burst = st.open && r.nextFloat() < 0.6f;
            b.ellipsoid(head, axis, 0.085f, s.fruitSize * (burst ? 1.35f : 1f), burst ? S_STEM_TAN : st.fruit);
            if (burst) {
                b.crossed(add(head, scale(axis, 0.02f)), 0.11f, FLUFF_CELL, r);
                b.crossed(add(head, scale(axis, -0.04f)), 0.09f, FLUFF_CELL, r);
            }
        }
    }

    /** A young pine: a tapering trunk with tiers of branches, tufts of needles along them and a few cones. */
    private static void pine(Builder b, Random r, Species s, Stage st) {
        float h = s.height;
        float[][] trunk = {{0f, 0f, 0f}, {0.01f, h * 0.35f, 0f}, {0f, h * 0.7f, 0.01f}, {0f, h, 0f}};
        b.tube(trunk, new float[] {0.035f, 0.026f, 0.015f, 0.004f}, S_PINE_BARK);
        int cell = 0;
        float[] tiers = {0.24f, 0.42f, 0.58f, 0.72f, 0.84f, 0.93f};
        List<float[]> cones = new ArrayList<>();
        for (int t = 0; t < tiers.length; t++) {
            float y = tiers[t];
            float length = s.spread * 0.55f * (1f - y) * 1.15f + 0.08f;
            int count = 5;
            for (int k = 0; k < count; k++) {
                double a = 2 * Math.PI * k / count + t * 0.6 + r.nextFloat() * 0.3;
                float[] start = along(trunk, y);
                float[] dir = {(float) Math.cos(a), 0.25f, (float) Math.sin(a)};
                float[][] branch = new float[4][];
                for (int j = 0; j < 4; j++) {
                    float f = j / 3f;
                    branch[j] = new float[] {start[0] + dir[0] * length * f, start[1] + dir[1] * length * f - 0.03f * f * f, start[2] + dir[2] * length * f};
                }
                b.tube(branch, new float[] {0.009f, 0.006f, 0.004f, 0.002f}, S_PINE_BARK);
                int tufts = Math.max(2, (int) (length / 0.06f));
                for (int j = 1; j <= tufts; j++) {
                    float[] at = along(branch, j / (float) tufts);
                    float[] up = normalize(new float[] {dir[0] * 0.8f, 0.9f, dir[2] * 0.8f});
                    b.tuft(at, up, s.leafLength * (0.8f + 0.3f * r.nextFloat()), leafCell(NEEDLES, j % 2 == 0 ? DEEP : BLUEGREEN), r);
                }
                if (t >= 3 && k % 2 == 0) cones.add(along(branch, 0.7f));
            }
        }
        for (int j = 0; j < 4; j++) {
            float[] at = along(trunk, 0.93f + 0.07f * j / 3f);
            b.tuft(at, new float[] {0f, 1f, 0f}, s.leafLength, leafCell(NEEDLES, DEEP), r);
        }
        if (st.fruit >= 0) {
            java.util.Collections.shuffle(cones, r);
            for (int i = 0; i < s.fruitCount && i < cones.size(); i++) {
                float[] at = add(cones.get(i), new float[] {0f, -0.06f, 0f});
                b.ellipsoid(at, normalize(new float[] {0.15f, 1f, 0.1f}), 0.06f, s.fruitSize, st.fruit);
            }
        }
    }

    /** A young tree (sassafras): a slim trunk, green twigs at the top, leaves in three shapes. */
    private static void sapling(Builder b, Random r, Species s, Stage st) {
        float h = s.height;
        float[][] trunk = {{0f, 0f, 0f}, {0.015f, h * 0.4f, 0f}, {0f, h * 0.8f, 0.012f}, {0.01f, h, 0f}};
        b.tube(trunk, new float[] {0.026f, 0.019f, 0.011f, 0.004f}, S_BARK);
        List<Node> nodes = new ArrayList<>();
        leavesAlong(b, r, s, st, trunk, 0.75f, 0.05f, 2, nodes);
        for (int k = 0; k < 8; k++) {
            double a = k * 2.4 + r.nextFloat();
            float y = 0.42f + 0.45f * k / 8f;
            float[] start = along(trunk, y);
            float length = s.spread * (0.32f + 0.12f * r.nextFloat()) * (1.1f - 0.4f * k / 5f);
            float[][] twig = new float[4][];
            for (int j = 0; j < 4; j++) {
                float f = j / 3f;
                twig[j] = new float[] {start[0] + length * f * (float) Math.cos(a), start[1] + length * f * 0.55f + 0.05f * f * f,
                    start[2] + length * f * (float) Math.sin(a)};
            }
            b.tube(twig, new float[] {0.008f, 0.006f, 0.004f, 0.002f}, S_STEM_GREEN);
            leavesAlong(b, r, s, st, twig, 0.25f, 0.045f, 2, nodes);
        }
    }

    // ---- Geometry helpers ----

    private static float[] along(float[][] path, float t) {
        float f = Math.max(0f, Math.min(1f, t)) * (path.length - 1);
        int i = Math.min(path.length - 2, (int) f);
        float u = f - i;
        return new float[] {path[i][0] + (path[i + 1][0] - path[i][0]) * u, path[i][1] + (path[i + 1][1] - path[i][1]) * u,
            path[i][2] + (path[i + 1][2] - path[i][2]) * u};
    }

    private static float[] tangentAlong(float[][] path, float t) {
        float f = Math.max(0f, Math.min(1f, t)) * (path.length - 1);
        int i = Math.min(path.length - 2, (int) f);
        return normalize(new float[] {path[i + 1][0] - path[i][0], path[i + 1][1] - path[i][1], path[i + 1][2] - path[i][2]});
    }

    private static float pathLength(float[][] path) {
        float total = 0f;
        for (int i = 1; i < path.length; i++) {
            total += (float) Math.sqrt(sq(path[i][0] - path[i - 1][0]) + sq(path[i][1] - path[i - 1][1]) + sq(path[i][2] - path[i - 1][2]));
        }
        return total;
    }

    private static float sq(float v) {
        return v * v;
    }

    private static float[] normalize(float[] v) {
        float length = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (length < 1e-6f) return new float[] {0f, 1f, 0f};
        return new float[] {v[0] / length, v[1] / length, v[2] / length};
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float[] add(float[] a, float[] b) {
        return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]};
    }

    private static float[] scale(float[] a, float s) {
        return new float[] {a[0] * s, a[1] * s, a[2] * s};
    }

    private static float[] perpendicular(float[] v) {
        float[] other = Math.abs(v[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
        return normalize(cross(v, other));
    }

    private static int[] leafCell(int shape, int colour) {
        int[] colours = LEAF_COLOURS[shape];
        int at = 0;
        for (int i = 0; i < colours.length; i++) if (colours[i] == colour) at = i;
        return new int[] {LEAF_COL[shape] + at, LEAF_ROW[shape]};
    }

    private static int[] flowerCell(int flower) {
        return FLOWER_CELL[flower];
    }

    /** UV rectangle of a cell, inset a little so mipmaps don't bleed from its neighbours. */
    private static float[] cellUv(int[] cell) {
        float inset = 3f;
        return new float[] {(cell[0] * CELL + inset) / SIZE, (cell[1] * CELL + inset) / SIZE, ((cell[0] + 1) * CELL - inset) / SIZE,
            ((cell[1] + 1) * CELL - inset) / SIZE};
    }

    private static float[] swatchUv(int swatch) {
        int col = 4 + swatch / 16;
        int sub = swatch % 16;
        float x = col * CELL + (sub % 4) * 32 + 16;
        float y = 7 * CELL + (sub / 4) * 32 + 16;
        return new float[] {x / SIZE, y / SIZE};
    }

    /** Collects vertices (x, y, z, nx, ny, nz, u, v) and triangles. */
    private static final class Builder {
        float[] data = new float[8 * 4096];
        int vertices;
        short[] indices = new short[6 * 4096];
        int indexCount;

        int vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if ((vertices + 1) * 8 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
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

        void tri(int a, int b, int c) {
            if (indexCount + 3 > indices.length) indices = java.util.Arrays.copyOf(indices, indices.length * 2);
            indices[indexCount++] = (short) a;
            indices[indexCount++] = (short) b;
            indices[indexCount++] = (short) c;
        }

        boolean full(int more) {
            return vertices + more > 65000;
        }

        ArGl.Mesh mesh() {
            return new ArGl.Mesh(java.util.Arrays.copyOf(data, vertices * 8), java.util.Arrays.copyOf(indices, indexCount));
        }

        /** A tapering tube along a path, five-sided, in one solid colour. */
        void tube(float[][] path, float[] radii, int swatch) {
            int sides = 5;
            if (full(path.length * (sides + 1))) return;
            float[] uv = swatchUv(swatch);
            int first = vertices;
            for (int i = 0; i < path.length; i++) {
                float[] tangent = i < path.length - 1
                    ? normalize(new float[] {path[i + 1][0] - path[i][0], path[i + 1][1] - path[i][1], path[i + 1][2] - path[i][2]})
                    : normalize(new float[] {path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1], path[i][2] - path[i - 1][2]});
                float[] a = perpendicular(tangent);
                float[] c = cross(tangent, a);
                for (int k = 0; k <= sides; k++) {
                    double angle = 2 * Math.PI * k / sides;
                    float cs = (float) Math.cos(angle);
                    float sn = (float) Math.sin(angle);
                    float nx = a[0] * cs + c[0] * sn;
                    float ny = a[1] * cs + c[1] * sn;
                    float nz = a[2] * cs + c[2] * sn;
                    vertex(path[i][0] + nx * radii[i], path[i][1] + ny * radii[i], path[i][2] + nz * radii[i], nx, ny, nz, uv[0], uv[1]);
                }
            }
            for (int i = 0; i < path.length - 1; i++) {
                for (int k = 0; k < sides; k++) {
                    int p = first + i * (sides + 1) + k;
                    int q = p + sides + 1;
                    tri(p, q, p + 1);
                    tri(p + 1, q, q + 1);
                }
            }
        }

        /** A ball (or an egg along y) in one solid colour. */
        void sphere(float[] centre, float radius, float tall, int swatch) {
            ellipsoid(centre, new float[] {0f, 1f, 0f}, tall, radius, swatch);
        }

        /** An ellipsoid: half-length along axis, radius across, in one solid colour. */
        void ellipsoid(float[] centre, float[] axis, float half, float radius, int swatch) {
            int rings = 5;
            int around = 8;
            if (full((rings + 1) * (around + 1))) return;
            float[] uv = swatchUv(swatch);
            float[] a = perpendicular(axis);
            float[] c = cross(axis, a);
            int first = vertices;
            for (int i = 0; i <= rings; i++) {
                double lat = Math.PI * i / rings - Math.PI / 2;
                float along = (float) Math.sin(lat);
                float across = (float) Math.cos(lat);
                for (int k = 0; k <= around; k++) {
                    double lon = 2 * Math.PI * k / around;
                    float cs = (float) Math.cos(lon);
                    float sn = (float) Math.sin(lon);
                    float nx = axis[0] * along + (a[0] * cs + c[0] * sn) * across;
                    float ny = axis[1] * along + (a[1] * cs + c[1] * sn) * across;
                    float nz = axis[2] * along + (a[2] * cs + c[2] * sn) * across;
                    float x = centre[0] + axis[0] * along * half + (a[0] * cs + c[0] * sn) * across * radius;
                    float y = centre[1] + axis[1] * along * half + (a[1] * cs + c[1] * sn) * across * radius;
                    float z = centre[2] + axis[2] * along * half + (a[2] * cs + c[2] * sn) * across * radius;
                    vertex(x, y, z, nx, ny, nz, uv[0], uv[1]);
                }
            }
            for (int i = 0; i < rings; i++) {
                for (int k = 0; k < around; k++) {
                    int p = first + i * (around + 1) + k;
                    int q = p + around + 1;
                    tri(p, q, p + 1);
                    tri(p + 1, q, q + 1);
                }
            }
        }

        /**
         * A leaf: a cut-out from the atlas from its stalk at base out along dir, folded a little
         * along its midrib, its face tipped up so it takes the light like a real leaf.
         */
        void leaf(float[] base, float[] dir, float length, float width, int shape, int colour, Random r) {
            if (full(6)) return;
            float[] uv = cellUv(leafCell(shape, colour));
            float[] side = cross(dir, new float[] {0f, 1f, 0f});
            if (side[0] * side[0] + side[1] * side[1] + side[2] * side[2] < 1e-4f) side = new float[] {1f, 0f, 0f};
            side = normalize(side);
            double twist = (r.nextFloat() - 0.5f) * 0.9f;
            float[] up = cross(side, dir);
            side = normalize(new float[] {side[0] * (float) Math.cos(twist) + up[0] * (float) Math.sin(twist),
                side[1] * (float) Math.cos(twist) + up[1] * (float) Math.sin(twist), side[2] * (float) Math.cos(twist) + up[2] * (float) Math.sin(twist)});
            float[] normal = normalize(cross(side, dir));
            if (normal[1] < 0f) normal = scale(normal, -1f);
            float[] lit = normalize(new float[] {normal[0], normal[1] + 0.7f, normal[2]});
            // The atlas cell is square and the leaf is drawn to its own shape inside it, so the quad is square too.
            float fold = length * 0.07f;
            float half = length / 2f;
            float droop = length * 0.12f;
            float[] tip = {base[0] + dir[0] * length, base[1] + dir[1] * length - droop, base[2] + dir[2] * length};
            float[] midBase = add(base, scale(normal, fold * 0.3f));
            float[] midTip = add(tip, scale(normal, fold * 0.3f));
            int b0 = vertex(base[0] - side[0] * half, base[1] - side[1] * half, base[2] - side[2] * half, lit[0], lit[1], lit[2], uv[0], uv[3]);
            int b1 = vertex(midBase[0], midBase[1] + fold, midBase[2], lit[0], lit[1], lit[2], (uv[0] + uv[2]) / 2f, uv[3]);
            int b2 = vertex(base[0] + side[0] * half, base[1] + side[1] * half, base[2] + side[2] * half, lit[0], lit[1], lit[2], uv[2], uv[3]);
            int t0 = vertex(tip[0] - side[0] * half, tip[1] - side[1] * half, tip[2] - side[2] * half, lit[0], lit[1], lit[2], uv[0], uv[1]);
            int t1 = vertex(midTip[0], midTip[1] + fold, midTip[2], lit[0], lit[1], lit[2], (uv[0] + uv[2]) / 2f, uv[1]);
            int t2 = vertex(tip[0] + side[0] * half, tip[1] + side[1] * half, tip[2] + side[2] * half, lit[0], lit[1], lit[2], uv[2], uv[1]);
            tri(b0, b1, t0);
            tri(b1, t1, t0);
            tri(b1, b2, t1);
            tri(b2, t2, t1);
        }

        /** A square cut-out centred at a point, facing along normal. */
        void facing(float[] centre, float[] normal, float size, int[] cell, Random r) {
            if (full(4)) return;
            float[] uv = cellUv(cell);
            float[] a = perpendicular(normal);
            double spin = r.nextFloat() * Math.PI * 2;
            float[] c = cross(normal, a);
            float[] u = normalize(new float[] {a[0] * (float) Math.cos(spin) + c[0] * (float) Math.sin(spin),
                a[1] * (float) Math.cos(spin) + c[1] * (float) Math.sin(spin), a[2] * (float) Math.cos(spin) + c[2] * (float) Math.sin(spin)});
            float[] v = cross(normal, u);
            quad(centre, u, v, size, size, normal, uv);
        }

        private void quad(float[] centre, float[] u, float[] v, float w, float h, float[] normal, float[] uv) {
            float hw = w / 2f;
            float hh = h / 2f;
            float[] lit = normalize(new float[] {normal[0], normal[1] + 0.5f, normal[2]});
            int p0 = vertex(centre[0] - u[0] * hw - v[0] * hh, centre[1] - u[1] * hw - v[1] * hh, centre[2] - u[2] * hw - v[2] * hh, lit[0], lit[1], lit[2], uv[0], uv[3]);
            int p1 = vertex(centre[0] + u[0] * hw - v[0] * hh, centre[1] + u[1] * hw - v[1] * hh, centre[2] + u[2] * hw - v[2] * hh, lit[0], lit[1], lit[2], uv[2], uv[3]);
            int p2 = vertex(centre[0] + u[0] * hw + v[0] * hh, centre[1] + u[1] * hw + v[1] * hh, centre[2] + u[2] * hw + v[2] * hh, lit[0], lit[1], lit[2], uv[2], uv[1]);
            int p3 = vertex(centre[0] - u[0] * hw + v[0] * hh, centre[1] - u[1] * hw + v[1] * hh, centre[2] - u[2] * hw + v[2] * hh, lit[0], lit[1], lit[2], uv[0], uv[1]);
            tri(p0, p1, p2);
            tri(p0, p2, p3);
        }

        /** Two upright cut-outs crossed at right angles, centred at a point (flower clusters, fluff). */
        void crossed(float[] centre, float size, int[] cell, Random r) {
            if (full(8)) return;
            float[] uv = cellUv(cell);
            double a = r.nextFloat() * Math.PI;
            for (int k = 0; k < 2; k++) {
                double angle = a + k * Math.PI / 2;
                float[] u = {(float) Math.cos(angle), 0f, (float) Math.sin(angle)};
                float[] normal = {-u[2], 0f, u[0]};
                quad(centre, u, new float[] {0f, 1f, 0f}, size, size, normal, uv);
            }
        }

        /** Three cut-outs crossed round a point, so a ball of flowers looks round from every side. */
        void crossedBall(float[] centre, float size, int[] cell, Random r) {
            crossed(centre, size, cell, r);
            if (full(4)) return;
            facing(centre, new float[] {0f, 1f, 0f}, size * 0.9f, cell, r);
        }

        /** Crossed cut-outs hanging from a point (a spray of flowers, bells), their top at it. */
        void crossedHanging(float[] top, float size, int[] cell, Random r, boolean hanging) {
            float[] centre = add(top, new float[] {0f, hanging ? -size * 0.35f : size * 0.3f, 0f});
            crossed(centre, size, cell, r);
        }

        /** Crossed upright cut-outs standing on a point, their foot at it (tiny-leaved uprights). */
        void crossedUpright(float[] foot, float tall, float wide, int[] cell, Random r) {
            if (full(8)) return;
            float[] uv = cellUv(cell);
            double a = r.nextFloat() * Math.PI;
            float[] centre = add(foot, new float[] {0f, tall / 2f, 0f});
            for (int k = 0; k < 2; k++) {
                double angle = a + k * Math.PI / 2;
                float[] u = {(float) Math.cos(angle), 0f, (float) Math.sin(angle)};
                quad(centre, u, new float[] {0f, 1f, 0f}, wide, tall, new float[] {-u[2], 0f, u[0]}, uv);
            }
        }

        /** A tuft of pine needles: two crossed cut-outs fanning out from a point along up. */
        void tuft(float[] base, float[] up, float length, int[] cell, Random r) {
            if (full(8)) return;
            float[] uv = cellUv(cell);
            float[] a = perpendicular(up);
            double spin = r.nextFloat() * Math.PI;
            float[] c = cross(up, a);
            for (int k = 0; k < 2; k++) {
                double angle = spin + k * Math.PI / 2;
                float[] u = normalize(new float[] {a[0] * (float) Math.cos(angle) + c[0] * (float) Math.sin(angle),
                    a[1] * (float) Math.cos(angle) + c[1] * (float) Math.sin(angle), a[2] * (float) Math.cos(angle) + c[2] * (float) Math.sin(angle)});
                float[] centre = add(base, scale(up, length * 0.45f));
                quad(centre, u, up, length * 0.9f, length, cross(u, up), uv);
            }
        }

        /** A long flat blade along a path (cattail leaves), narrowing to its tip, in one solid colour. */
        void blade(float[][] path, float width, double facing, int swatch) {
            if (full(path.length * 2)) return;
            float[] uv = swatchUv(swatch);
            int first = vertices;
            float[] across = {(float) Math.cos(facing), 0f, (float) Math.sin(facing)};
            for (int i = 0; i < path.length; i++) {
                float t = i / (float) (path.length - 1);
                float w = width * (t < 0.8f ? 1f : 1f - (t - 0.8f) / 0.2f * 0.95f) / 2f;
                float[] tangent = tangentAlong(path, Math.min(0.999f, t));
                float[] normal = normalize(cross(across, tangent));
                float[] lit = normalize(new float[] {normal[0], normal[1] + 0.4f, normal[2]});
                vertex(path[i][0] - across[0] * w, path[i][1], path[i][2] - across[2] * w, lit[0], lit[1], lit[2], uv[0], uv[1]);
                vertex(path[i][0] + across[0] * w, path[i][1], path[i][2] + across[2] * w, lit[0], lit[1], lit[2], uv[0], uv[1]);
            }
            for (int i = 0; i < path.length - 1; i++) {
                int p = first + i * 2;
                tri(p, p + 1, p + 2);
                tri(p + 1, p + 3, p + 2);
            }
        }
    }

    // ---- The atlas: leaves, flowers, fluff and solid colours ----

    private static Bitmap atlas() {
        Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        for (int shape = 0; shape < LEAF_ROW.length; shape++) {
            int[] colours = LEAF_COLOURS[shape];
            for (int i = 0; i < colours.length; i++) {
                canvas.save();
                canvas.translate((LEAF_COL[shape] + i) * CELL, LEAF_ROW[shape] * CELL);
                drawLeaf(canvas, shape, PALETTE[colours[i]], 1f, 7L * shape + i);
                canvas.restore();
            }
        }
        for (int f = 0; f < FLOWER_CELL.length; f++) {
            canvas.save();
            canvas.translate(FLOWER_CELL[f][0] * CELL, FLOWER_CELL[f][1] * CELL);
            drawFlower(canvas, f, 1f);
            canvas.restore();
        }
        canvas.save();
        canvas.translate(FLUFF_CELL[0] * CELL, FLUFF_CELL[1] * CELL);
        drawFluff(canvas);
        canvas.restore();
        Paint solid = new Paint();
        for (int s = 0; s < SWATCHES.length; s++) {
            int col = 4 + s / 16;
            int sub = s % 16;
            float x = col * CELL + (sub % 4) * 32;
            float y = 7 * CELL + (sub / 4) * 32;
            solid.setColor(SWATCHES[s]);
            canvas.drawRect(x, y, x + 32, y + 32, solid);
        }
        return bitmap;
    }

    private static int shadeOf(int colour, float factor) {
        return Color.rgb(Math.min(255, (int) (Color.red(colour) * factor)), Math.min(255, (int) (Color.green(colour) * factor)),
            Math.min(255, (int) (Color.blue(colour) * factor)));
    }

    private static int mixWith(int colour, int other, float amount) {
        return Color.rgb((int) (Color.red(colour) + (Color.red(other) - Color.red(colour)) * amount),
            (int) (Color.green(colour) + (Color.green(other) - Color.green(colour)) * amount),
            (int) (Color.blue(colour) + (Color.blue(other) - Color.blue(colour)) * amount));
    }

    /** A leaf outline from its stalk at (bx, by) pointing up, length long, widest width, toothed or not, as a closed path. */
    private static Path leaflet(float bx, float by, float length, float width, boolean toothed, float bluntness) {
        Path path = new Path();
        int steps = 28;
        float[] xs = new float[steps + 1];
        float[] ys = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float w = width / 2f * (float) Math.pow(Math.sin(Math.PI * Math.pow(t, 0.85f + 0.3f * bluntness)), 0.7f + 0.3f * bluntness);
            if (toothed && i > 1 && i < steps - 1) w += (i % 2 == 0 ? 1f : -0.4f) * Math.min(3.2f, width * 0.06f);
            xs[i] = w;
            ys[i] = by - length * t;
        }
        path.moveTo(bx, by);
        for (int i = 1; i <= steps; i++) path.lineTo(bx + xs[i], ys[i]);
        for (int i = steps - 1; i >= 1; i--) path.lineTo(bx - xs[i], ys[i]);
        path.close();
        return path;
    }

    private static void fillLeaf(Canvas canvas, Path shape, int colour, float top, float bottom) {
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setShader(new LinearGradient(0, top, 0, bottom, shadeOf(colour, 1.12f), shadeOf(colour, 0.86f), Shader.TileMode.CLAMP));
        canvas.drawPath(shape, fill);
        Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(2f);
        edge.setColor(shadeOf(colour, 0.68f));
        canvas.drawPath(shape, edge);
    }

    private static void vein(Canvas canvas, int colour, float x0, float y0, float x1, float y1, float width) {
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(width);
        line.setColor(mixWith(colour, Color.WHITE, 0.28f));
        canvas.drawLine(x0, y0, x1, y1, line);
    }

    /** One leaf of a shape filling a 128-px cell, its stalk at the bottom middle and its tip at the top (scaled by size). */
    private static void drawLeaf(Canvas canvas, int shape, int colour, float size, long seed) {
        canvas.save();
        canvas.scale(size, size);
        Paint stalk = new Paint(Paint.ANTI_ALIAS_FLAG);
        stalk.setStyle(Paint.Style.STROKE);
        stalk.setStrokeCap(Paint.Cap.ROUND);
        stalk.setStrokeWidth(3.2f);
        stalk.setColor(shadeOf(colour, 0.75f));
        switch (shape) {
            case OVAL:
            case TOOTHED: {
                canvas.drawLine(64, 127, 64, 114, stalk);
                Path leaf = leaflet(64, 116, 110, 62, shape == TOOTHED, 0.3f);
                fillLeaf(canvas, leaf, colour, 6, 116);
                vein(canvas, colour, 64, 116, 64, 12, 2.2f);
                for (int i = 1; i <= 5; i++) {
                    float y = 112 - i * 17;
                    vein(canvas, colour, 64, y, 64 - 22, y - 13, 1.2f);
                    vein(canvas, colour, 64, y, 64 + 22, y - 13, 1.2f);
                }
                break;
            }
            case LANCE: {
                canvas.drawLine(64, 127, 64, 116, stalk);
                Path leaf = leaflet(64, 118, 112, 46, true, 0.2f);
                fillLeaf(canvas, leaf, colour, 6, 118);
                vein(canvas, colour, 64, 118, 64, 12, 2f);
                break;
            }
            case BROAD: {
                canvas.drawLine(64, 127, 64, 116, stalk);
                Path leaf = leaflet(64, 118, 114, 78, false, 1f);
                fillLeaf(canvas, leaf, colour, 4, 118);
                vein(canvas, mixWith(colour, Color.rgb(230, 200, 210), 0.3f), 64, 118, 64, 8, 2.8f);
                for (int i = 1; i <= 7; i++) {
                    float y = 114 - i * 13;
                    vein(canvas, colour, 64, y, 64 - 32, y - 8, 1.3f);
                    vein(canvas, colour, 64, y, 64 + 32, y - 8, 1.3f);
                }
                break;
            }
            case TRIFOLIATE: {
                canvas.drawLine(64, 127, 64, 80, stalk);
                for (int k = -1; k <= 1; k++) {
                    canvas.save();
                    canvas.rotate(k * 52f, 64, 80);
                    Path leaf = leaflet(64, 82, k == 0 ? 74 : 62, k == 0 ? 44 : 40, true, 0.6f);
                    fillLeaf(canvas, leaf, colour, 6, 82);
                    vein(canvas, colour, 64, 82, 64, k == 0 ? 12 : 24, 1.6f);
                    canvas.restore();
                }
                break;
            }
            case COMPOUND: {
                canvas.drawLine(64, 127, 64, 30, stalk);
                float[][] pairs = {{98, 52, 38, 20}, {70, 56, 42, 22}};
                for (float[] pair : pairs) {
                    for (int side = -1; side <= 1; side += 2) {
                        canvas.save();
                        canvas.rotate(side * pair[1], 64, pair[0]);
                        Path leaf = leaflet(64, pair[0], pair[2], pair[3], true, 0.4f);
                        fillLeaf(canvas, leaf, colour, pair[0] - pair[2], pair[0]);
                        canvas.restore();
                    }
                }
                Path end = leaflet(64, 46, 42, 26, true, 0.4f);
                fillLeaf(canvas, end, colour, 4, 46);
                break;
            }
            case LOBED: {
                canvas.drawLine(64, 127, 64, 104, stalk);
                Path leaf = new Path();
                int steps = 90;
                for (int i = 0; i <= steps; i++) {
                    double a = -Math.PI + 2 * Math.PI * i / steps;
                    double r = 50 * (0.8 + 0.2 * Math.cos(3 * a)) * (1 - 0.55 * Math.pow(Math.max(0, Math.abs(a) / Math.PI - 0.82) / 0.18, 2));
                    r += (i % 2 == 0 ? 2.2 : -1.0);
                    float x = 64 + (float) (r * Math.sin(a));
                    float y = 60 - (float) (r * Math.cos(a));
                    if (i == 0) leaf.moveTo(x, y);
                    else leaf.lineTo(x, y);
                }
                leaf.close();
                fillLeaf(canvas, leaf, colour, 8, 112);
                for (int k = -2; k <= 2; k++) {
                    double a = k * 1.0;
                    vein(canvas, colour, 64, 104, 64 + (float) (44 * Math.sin(a)), 60 - (float) (44 * Math.cos(a)), 1.4f);
                }
                break;
            }
            case MITTEN: {
                canvas.drawLine(64, 127, 64, 116, stalk);
                Path leaf = leaflet(70, 118, 108, 56, false, 0.6f);
                Path thumb = leaflet(60, 98, 58, 30, false, 0.6f);
                rotatePath(thumb, -38f, 64, 96);
                leaf.op(thumb, Path.Op.UNION);
                fillLeaf(canvas, leaf, colour, 8, 118);
                vein(canvas, colour, 66, 116, 70, 14, 1.8f);
                break;
            }
            case TRILOBE: {
                canvas.drawLine(64, 127, 64, 114, stalk);
                Path leaf = leaflet(64, 116, 110, 46, false, 0.6f);
                for (int side = -1; side <= 1; side += 2) {
                    Path lobe = leaflet(64, 104, 64, 32, false, 0.6f);
                    rotatePath(lobe, side * 44f, 64, 104);
                    leaf.op(lobe, Path.Op.UNION);
                }
                fillLeaf(canvas, leaf, colour, 8, 116);
                vein(canvas, colour, 64, 116, 64, 14, 1.8f);
                break;
            }
            case TINY: {
                canvas.drawLine(64, 127, 64, 8, stalk);
                for (int i = 0; i < 8; i++) {
                    float y = 118 - i * 13;
                    int side = i % 2 == 0 ? 1 : -1;
                    Path leaf = leaflet(64, y, 40, 21, false, 0.6f);
                    rotatePath(leaf, side * 55f, 64, y);
                    fillLeaf(canvas, leaf, colour, y - 26, y);
                }
                break;
            }
            case NEEDLES: {
                Random random = new Random(seed);
                Paint needle = new Paint(Paint.ANTI_ALIAS_FLAG);
                needle.setStyle(Paint.Style.STROKE);
                needle.setStrokeCap(Paint.Cap.ROUND);
                needle.setStrokeWidth(2.6f);
                for (int i = 0; i < 30; i++) {
                    double a = Math.toRadians(-34 + 68 * i / 29f + (random.nextFloat() - 0.5f) * 5);
                    float length = 100 + 18 * random.nextFloat();
                    needle.setColor(shadeOf(colour, 0.8f + 0.45f * random.nextFloat()));
                    Path curve = new Path();
                    curve.moveTo(64, 122);
                    float ex = 64 + length * (float) Math.sin(a);
                    float ey = 122 - length * (float) Math.cos(a);
                    curve.quadTo(64 + length * 0.5f * (float) Math.sin(a * 0.6), 122 - length * 0.55f, ex, ey);
                    canvas.drawPath(curve, needle);
                }
                Paint sheath = new Paint(Paint.ANTI_ALIAS_FLAG);
                sheath.setColor(Color.rgb(110, 84, 60));
                canvas.drawRect(60, 112, 68, 126, sheath);
                break;
            }
            default:
                break;
        }
        canvas.restore();
    }

    /** Rotates a path about a point (degrees). */
    private static void rotatePath(Path path, float degrees, float px, float py) {
        android.graphics.Matrix turn = new android.graphics.Matrix();
        turn.setRotate(degrees, px, py);
        path.transform(turn);
    }

    /** A flower or cluster of flowers filling a 128-px cell (scaled by size). */
    private static void drawFlower(Canvas canvas, int flower, float size) {
        canvas.save();
        canvas.scale(size, size);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random random = new Random(91L + flower);
        switch (flower) {
            case F_WHITE5: {
                for (int k = 0; k < 5; k++) {
                    double a = 2 * Math.PI * k / 5 - Math.PI / 2;
                    float x = 64 + 27 * (float) Math.cos(a);
                    float y = 64 + 27 * (float) Math.sin(a);
                    paint.setShader(new RadialGradient(x, y, 30, Color.WHITE, Color.rgb(226, 224, 216), Shader.TileMode.CLAMP));
                    canvas.drawCircle(x, y, 28, paint);
                }
                paint.setShader(null);
                paint.setColor(Color.rgb(230, 196, 60));
                canvas.drawCircle(64, 64, 14, paint);
                paint.setColor(Color.rgb(196, 150, 40));
                for (int k = 0; k < 12; k++) {
                    double a = 2 * Math.PI * k / 12;
                    canvas.drawCircle(64 + 9 * (float) Math.cos(a), 64 + 9 * (float) Math.sin(a), 2.2f, paint);
                }
                break;
            }
            case F_UMBEL_WHITE: {
                Paint stalk = new Paint(Paint.ANTI_ALIAS_FLAG);
                stalk.setColor(Color.rgb(120, 150, 80));
                stalk.setStrokeWidth(1.6f);
                for (int k = 0; k < 9; k++) canvas.drawLine(64, 120, 14 + k * 12.5f, 74, stalk);
                for (int k = 0; k < 220; k++) {
                    double a = random.nextFloat() * 2 * Math.PI;
                    float d = (float) Math.sqrt(random.nextFloat());
                    float x = 64 + 56 * d * (float) Math.cos(a);
                    float y = 62 + 22 * d * (float) Math.sin(a) - 8 * (1 - d * d);
                    paint.setColor(mixWith(Color.WHITE, Color.rgb(236, 232, 200), random.nextFloat()));
                    canvas.drawCircle(x, y, 3.6f, paint);
                }
                break;
            }
            case F_UMBEL_PINK: {
                for (int k = 0; k < 70; k++) {
                    double a = random.nextFloat() * 2 * Math.PI;
                    float d = (float) Math.sqrt(random.nextFloat()) * 50;
                    float x = 64 + d * (float) Math.cos(a);
                    float y = 64 + d * (float) Math.sin(a);
                    paint.setColor(mixWith(Color.rgb(214, 120, 170), Color.rgb(170, 70, 120), random.nextFloat()));
                    canvas.drawCircle(x, y, 6.5f, paint);
                    paint.setColor(Color.rgb(246, 210, 228));
                    canvas.drawCircle(x, y - 1.5f, 2.6f, paint);
                }
                break;
            }
            case F_YELLOW: {
                Paint twig = new Paint(Paint.ANTI_ALIAS_FLAG);
                twig.setColor(Color.rgb(96, 80, 60));
                twig.setStrokeWidth(4f);
                canvas.drawLine(64, 124, 64, 8, twig);
                for (int k = 0; k < 60; k++) {
                    float y = 20 + random.nextFloat() * 96;
                    float x = 64 + (random.nextFloat() - 0.5f) * 46;
                    paint.setColor(mixWith(Color.rgb(242, 212, 50), Color.rgb(214, 180, 30), random.nextFloat()));
                    canvas.drawCircle(x, y, 4.2f + 2f * random.nextFloat(), paint);
                }
                break;
            }
            case F_WHORL: {
                Paint stem = new Paint(Paint.ANTI_ALIAS_FLAG);
                stem.setColor(Color.rgb(96, 134, 70));
                stem.setStrokeWidth(3f);
                canvas.drawLine(64, 124, 64, 8, stem);
                for (int ring = 0; ring < 3; ring++) {
                    float y = 92 - ring * 32;
                    float w = 52 - ring * 10;
                    for (int k = 0; k < 40; k++) {
                        double a = 2 * Math.PI * k / 40;
                        float x = 64 + w * (float) Math.cos(a) * (0.35f + 0.65f * random.nextFloat());
                        float yy = y + 11 * (float) Math.sin(a) * random.nextFloat();
                        paint.setColor(mixWith(Color.rgb(200, 168, 228), Color.rgb(168, 132, 208), random.nextFloat()));
                        canvas.drawCircle(x, yy, 6.5f, paint);
                    }
                }
                break;
            }
            case F_RACEME: {
                Paint stalk = new Paint(Paint.ANTI_ALIAS_FLAG);
                stalk.setColor(Color.rgb(110, 140, 76));
                stalk.setStrokeWidth(2.4f);
                stalk.setStyle(Paint.Style.STROKE);
                Path line = new Path();
                line.moveTo(64, 124);
                line.quadTo(52, 64, 66, 6);
                canvas.drawPath(line, stalk);
                for (int k = 0; k < 18; k++) {
                    float t = k / 17f;
                    float y = 116 - 104 * t;
                    float x = 64 - 10 * (float) Math.sin(t * 3.0) + (k % 2 == 0 ? 13 : -13) * (1 - 0.45f * t);
                    paint.setColor(Color.rgb(246, 244, 236));
                    canvas.drawCircle(x, y, 11f - 4f * t, paint);
                    paint.setColor(Color.rgb(222, 206, 130));
                    canvas.drawCircle(x, y, 2.6f, paint);
                }
                break;
            }
            case F_BELL: {
                Paint twig = new Paint(Paint.ANTI_ALIAS_FLAG);
                twig.setColor(Color.rgb(140, 90, 70));
                twig.setStrokeWidth(3f);
                canvas.drawLine(20, 30, 108, 40, twig);
                for (int k = 0; k < 5; k++) {
                    float x = 28 + k * 18;
                    float y = 56 + (k % 2) * 16;
                    canvas.drawLine(x, 32 + k * 2, x, y - 10, twig);
                    paint.setColor(Color.rgb(246, 240, 236));
                    canvas.drawOval(new RectF(x - 9, y - 12, x + 9, y + 12), paint);
                    paint.setColor(Color.rgb(226, 190, 196));
                    canvas.drawOval(new RectF(x - 5, y + 7, x + 5, y + 13), paint);
                }
                break;
            }
            default:
                break;
        }
        canvas.restore();
    }

    private static void drawFluff(Canvas canvas) {
        Random random = new Random(5L);
        Paint wisp = new Paint(Paint.ANTI_ALIAS_FLAG);
        wisp.setStyle(Paint.Style.STROKE);
        wisp.setStrokeCap(Paint.Cap.ROUND);
        Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
        soft.setShader(new RadialGradient(64, 70, 50, Color.argb(220, 246, 242, 232), Color.argb(0, 246, 242, 232), Shader.TileMode.CLAMP));
        canvas.drawCircle(64, 70, 50, soft);
        for (int i = 0; i < 70; i++) {
            double a = -Math.PI / 2 + (random.nextFloat() - 0.5f) * 3.2;
            float length = 30 + 30 * random.nextFloat();
            wisp.setStrokeWidth(1.4f + random.nextFloat());
            wisp.setColor(Color.argb(200 + random.nextInt(55), 248, 246, 240));
            Path line = new Path();
            line.moveTo(64, 96);
            float ex = 64 + length * (float) Math.cos(a);
            float ey = 96 + length * (float) Math.sin(a) * 1.3f;
            line.quadTo(64 + length * 0.4f * (float) Math.cos(a + 0.4), 96 + length * 0.5f * (float) Math.sin(a), ex, ey);
            canvas.drawPath(line, wisp);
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

    /** The card's face for one look: the season, the name, the recorded word, a drawing of the plant and how to know it. */
    private static Bitmap face(Species species, int look) {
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
        if (!species.word.isEmpty()) {
            TextPaint word = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            word.setColor(Color.rgb(242, 206, 120));
            word.setTextSize(20f);
            word.setTypeface(Typeface.create(Typeface.SERIF, Typeface.ITALIC));
            canvas.drawText(species.word + " · " + species.wordMeaning + " (Unquachog, 1791)", 24, 116, word);
            top = 132f;
        }
        // The drawing: a leaf in this season's colour (or summer's, bare), and the flower or fruit.
        float boxTop = top + 6;
        float boxBottom = height - 46;
        canvas.save();
        float leafSize = Math.min(1.75f, (boxBottom - boxTop) / 128f);
        canvas.translate(28, boxTop);
        int leafColour = PALETTE[stage.leaf >= 0 ? stage.leaf : stage.dry ? TAN : SUMMER];
        if (species.form == CATTAIL) drawBlade(canvas, leafColour, leafSize);
        else drawLeaf(canvas, species.form == SAPLING ? MITTEN : species.leaf, leafColour, leafSize, 3L);
        canvas.restore();
        canvas.save();
        canvas.translate(110, boxBottom - 120);
        if (stage.flower >= 0) drawFlower(canvas, stage.flower, 0.95f);
        else if (stage.fruit >= 0) drawFruit(canvas, stage, species);
        canvas.restore();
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
        String hint = "Tap to read more";
        canvas.drawText(hint, width - 22 - more.measureText(hint), height - 20, more);
        TextPaint note = new TextPaint(more);
        note.setColor(Color.rgb(150, 160, 150));
        canvas.drawText("Look, don't pick", 24, height - 20, note);
        return bitmap;
    }

    private static void drawBlade(Canvas canvas, int colour, float size) {
        canvas.save();
        canvas.scale(size, size);
        Paint blade = new Paint(Paint.ANTI_ALIAS_FLAG);
        blade.setColor(colour);
        Path path = new Path();
        path.moveTo(52, 128);
        path.quadTo(46, 60, 70, 2);
        path.quadTo(58, 62, 64, 128);
        path.close();
        canvas.drawPath(path, blade);
        canvas.restore();
    }

    private static void drawFruit(Canvas canvas, Stage stage, Species species) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int colour = SWATCHES[stage.fruit];
        switch (stage.fruitKind) {
            case PODS: {
                paint.setColor(colour);
                canvas.save();
                canvas.rotate(-20f, 64, 64);
                canvas.drawOval(new RectF(46, 10, 82, 118), paint);
                canvas.restore();
                if (stage.open) {
                    canvas.save();
                    canvas.translate(10, -40);
                    drawFluff(canvas);
                    canvas.restore();
                }
                break;
            }
            case CONES: {
                paint.setColor(colour);
                canvas.drawOval(new RectF(48, 8, 80, 120), paint);
                Paint scale = new Paint(Paint.ANTI_ALIAS_FLAG);
                scale.setStyle(Paint.Style.STROKE);
                scale.setStrokeWidth(2f);
                scale.setColor(shadeOf(colour, 0.6f));
                for (int k = 0; k < 9; k++) canvas.drawArc(new RectF(48, 10 + k * 12, 80, 30 + k * 12), 20, 140, false, scale);
                break;
            }
            case SPIKES: {
                paint.setColor(colour);
                canvas.drawRoundRect(new RectF(50, 20, 78, 110), 14, 14, paint);
                Paint stalk = new Paint(Paint.ANTI_ALIAS_FLAG);
                stalk.setColor(Color.rgb(120, 110, 80));
                stalk.setStrokeWidth(3f);
                canvas.drawLine(64, 20, 64, 0, stalk);
                canvas.drawLine(64, 110, 64, 128, stalk);
                if (stage.open) {
                    canvas.save();
                    canvas.translate(16, -30);
                    drawFluff(canvas);
                    canvas.restore();
                }
                break;
            }
            case RACEMES: {
                Paint stalk = new Paint(Paint.ANTI_ALIAS_FLAG);
                stalk.setStyle(Paint.Style.STROKE);
                stalk.setStrokeWidth(2.5f);
                stalk.setColor(species.form == POKEWEED ? SWATCHES[S_STEM_RED] : Color.rgb(110, 130, 80));
                canvas.drawLine(40, 6, 76, 124, stalk);
                for (int k = 0; k < 12; k++) {
                    float t = k / 11f;
                    berry(canvas, 40 + 36 * t + (k % 2 == 0 ? 9 : -9), 10 + 112 * t, 9f, colour);
                }
                break;
            }
            case BUNCHES: {
                for (int row = 0; row < 6; row++) {
                    int count = 5 - row * 4 / 5;
                    for (int k = 0; k < count; k++) berry(canvas, 64 + (k - (count - 1) / 2f) * 17, 24 + row * 17, 9.5f, colour);
                }
                break;
            }
            case FLAT_CLUSTERS: {
                Random random = new Random(4L);
                for (int k = 0; k < 60; k++) {
                    double a = random.nextFloat() * Math.PI * 2;
                    float d = (float) Math.sqrt(random.nextFloat());
                    berry(canvas, 64 + 54 * d * (float) Math.cos(a), 60 + 24 * d * (float) Math.sin(a) + 14 * d * d, 5f, colour);
                }
                break;
            }
            case PLUMS: {
                berry(canvas, 48, 70, 24f, colour);
                berry(canvas, 86, 82, 21f, colour);
                break;
            }
            default: {
                float r = species.form == STRAWBERRY ? 18f : species.form == CRANBERRY ? 15f : 12f;
                berry(canvas, 50, 62, r, colour);
                berry(canvas, 78, 70, r * 0.95f, colour);
                berry(canvas, 62, 92, r * 0.9f, colour);
                if (species.form != STRAWBERRY) berry(canvas, 88, 98, r * 0.85f, colour);
            }
        }
    }

    private static void berry(Canvas canvas, float x, float y, float r, int colour) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(x - r * 0.35f, y - r * 0.35f, r * 1.4f, mixWith(colour, Color.WHITE, 0.35f), shadeOf(colour, 0.7f),
            Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, r, paint);
        paint.setShader(null);
        paint.setColor(Color.argb(150, 255, 255, 255));
        canvas.drawCircle(x - r * 0.35f, y - r * 0.35f, r * 0.22f, paint);
    }
}
