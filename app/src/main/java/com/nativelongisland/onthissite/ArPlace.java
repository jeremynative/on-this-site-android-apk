package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import com.google.ar.core.Anchor;
import java.util.ArrayList;
import java.util.List;

/**
 * The "Place" drawer: things a visitor puts into their own space through AR,
 * each held by an ARCore anchor where it was placed for the rest of the AR
 * session. The stickers (#LANDBACK, Shinnecock Land, We Are Still Here, You Are
 * On Native Land, and each ancestral community's name) each come in ten looks,
 * three of them neon and two plain block letters, and lie on the wall or ground
 * that was aimed at, as does the Shinnecock flag as a 2D sticker (die-cut, flat
 * as a flag pinned up, or tattered); the 3D flag, new or tattered,
 * is a 3D pole flying the Shinnecock flag on gold, black, white or silver,
 * planted on the ground with a soft shadow. Each community also has a 3D land
 * banner ("Shinnecock Land", ArBanner) planted the same way, and 3D arrows
 * (ArArrow) stick into any surface at all. Artwork is drawn here from the
 * bundled font and flag, so nothing is downloaded.
 */
final class ArPlace {
    private ArPlace() {}

    static final String LANDBACK = "landback";
    static final String SHINNECOCK_LAND = "shinnecock-land";
    static final String STILL_HERE = "still-here";
    static final String NATIVE_LAND = "native-land";
    static final String FLAG = "flag";
    static final String TATTERED_FLAG = "flag-tattered";
    // The Shinnecock flag flat, as a 2D sticker for a wall or the ground (Jeremy's request): a die-cut
    // sticker, the flag itself pinned flat, or the tattered flag (id, name in the drawer, width in metres).
    static final String FLAG_STICKER = "flag-sticker";
    static final String[][] FLAG_STICKER_LOOKS = {{"sticker", "Sticker"}, {"flat", "Flag on the wall"}, {"tattered", "Tattered"}};
    static final float FLAG_STICKER_WIDTH = 0.45f;

    // The flag at scale 1 (metres): a pole, a ball on top, and the cloth near its top.
    static final float POLE_HEIGHT = 2.2f;
    static final float POLE_RADIUS = 0.022f;
    static final float FINIAL_RADIUS = 0.045f;
    // The usual flag shape, 3:2; the bundled image is cropped to it round the seal.
    static final float FLAG_WIDTH = 0.9f;
    static final float FLAG_HEIGHT = 0.6f;
    static final float FLAG_TOP_GAP = 0.06f;
    // The ripple at the cloth's free end (metres); the whole cloth also swings
    // about the pole by twice this, and a quicker flutter rides on top.
    static final float FLAG_WAVE = 0.08f;

    /** A sticker's words: in the graffiti face (lines with drips), plainly for the other looks, and its colour. */
    static final class Phrase {
        final String id;
        final String title;
        // Width at scale 1 (metres).
        final float width;
        final float tilt;
        final TagLine[] graffiti;
        final String[] plain;
        // The badge's ground and the digital sign's glow.
        final int color;
        // A community's colour on the map (0 for the phrases).
        int mapColor;

        Phrase(String id, String title, float width, float tilt, TagLine[] graffiti, String[] plain, int color) {
            this.id = id;
            this.title = title;
            this.width = width;
            this.tilt = tilt;
            this.graffiti = graffiti;
            this.plain = plain;
            this.color = color;
        }
    }

    static final Phrase[] PHRASES = {
        new Phrase(LANDBACK, "#LANDBACK", 0.6f, -6f,
            new TagLine[] {new TagLine("#LANDBACK", 1f, Color.rgb(255, 82, 82), Color.rgb(160, 0, 0), new int[] {2, 5, 8})},
            new String[] {"#LANDBACK"}, Color.rgb(211, 47, 47)),
        new Phrase(SHINNECOCK_LAND, "Shinnecock Land", 0.5f, -4f,
            new TagLine[] {
                new TagLine("SHINNECOCK", 1f, Color.rgb(77, 208, 196), Color.rgb(0, 105, 92), new int[] {}),
                new TagLine("LAND", 1.9f, Color.rgb(255, 224, 102), Color.rgb(242, 160, 18), new int[] {0, 2, 3})},
            new String[] {"SHINNECOCK", "LAND"}, Color.rgb(0, 137, 123)),
        // Wampum's white and purple. "Still" in lower case: this face's capital L
        // is a hook, and "STILL" read as "STIhh".
        new Phrase(STILL_HERE, "We Are Still Here", 0.55f, -3f,
            new TagLine[] {
                new TagLine("WE ARE Still", 1f, Color.WHITE, Color.rgb(209, 196, 233), new int[] {}),
                new TagLine("HERE", 1.9f, Color.rgb(179, 136, 255), Color.rgb(74, 20, 140), new int[] {0, 1, 3})},
            new String[] {"WE ARE STILL", "HERE"}, Color.rgb(142, 68, 220)),
        // "land" in lower case for the same reason: "LAND" read as "hAND".
        new Phrase(NATIVE_LAND, "You Are On Native Land", 0.6f, -4f,
            new TagLine[] {
                new TagLine("YOU ARE ON", 1f, Color.WHITE, Color.rgb(255, 224, 178), new int[] {}),
                new TagLine("NATIVE land", 1.35f, Color.rgb(105, 240, 174), Color.rgb(0, 121, 70), new int[] {1, 4, 8})},
            new String[] {"YOU ARE ON", "NATIVE LAND"}, Color.rgb(46, 125, 50)),
    };

    // The thirteen ancestral communities, west to east, named as on their homeland
    // pages (Montauk in its short form) and coloured from their homelands on the map.
    static final Phrase[] COMMUNITIES = {
        community("Canarsie", 0x081078), community("Rockaway", 0x66FF00), community("Matinecock", 0xB52CBF),
        community("Merrick", 0xF4FFAD), community("Massapequa", 0x26100D), community("Nissequogue", 0xAD6323),
        community("Secatogue", 0x08FFC5), community("Setauket", 0xFF26DB), community("Unkechaug", 0x5454FF),
        community("Corchaug", 0xFFDBF3), community("Shinnecock", 0xFFD93D), community("Montauk", 0xFF1F1F),
        community("Manhansett", 0x66FF00),
    };

    /** One community's name alone, on one line. */
    private static Phrase community(String name, int mapColor) {
        String letters = name.toUpperCase(java.util.Locale.US);
        Phrase phrase = new Phrase("community-" + name.toLowerCase(java.util.Locale.US), name, 0.6f, -4f,
            new TagLine[] {new TagLine(letters, 1f, tone(mapColor, 0.3f, 0.62f, 0.6f, 0.4f), tone(mapColor, 0.55f, 0.95f, 0.25f, 0.3f),
                dripLetters(letters))},
            new String[] {letters}, tone(mapColor, 0.6f, 0.9f, 0.42f, 0.22f));
        phrase.mapColor = 0xFF000000 | mapColor;
        return phrase;
    }

    /**
     * Up to three letters to drip paint, spread along the word, from letters with
     * straight legs only: a name must stay readable, and a drip under a U reads as
     * a Y, under a C as a cedilla, under an O as a Q.
     */
    private static int[] dripLetters(String letters) {
        List<Integer> legs = new ArrayList<>();
        for (int i = 0; i < letters.length(); i++) {
            if ("AEFHIKMNPRT".indexOf(letters.charAt(i)) >= 0) legs.add(i);
        }
        return new int[] {legs.get(0), legs.get(legs.size() / 2), legs.get(legs.size() - 1)};
    }

    /** A map colour made readable as lettering: its hue, saturation held in a range, and its depth eased towards the middle. */
    private static int tone(int mapColor, float minSaturation, float maxSaturation, float darkest, float range) {
        float[] hsv = new float[3];
        Color.colorToHSV(mapColor, hsv);
        hsv[1] = Math.max(minSaturation, Math.min(maxSaturation, hsv[1]));
        hsv[2] = darkest + range * hsv[2];
        return Color.HSVToColor(hsv);
    }

    // Every sticker comes in these looks (id, name in the drawer).
    static final String[][] LOOKS = {
        {"graffiti", "Graffiti"}, {"black", "Black letters"}, {"digital", "Digital"}, {"painted", "Black only"}, {"badge", "Badge"},
        {"neon-black", "Neon black"}, {"neon-red", "Neon red"}, {"neon-green", "Neon green"},
        {"block-white", "Block white"}, {"block-black", "Block black"},
    };
    // The flag is always the gold Shinnecock flag; its pole comes in these colours (id, name in the drawer).
    static final String[][] POLES = {{"gold", "Gold pole"}, {"black", "Black pole"}, {"white", "White pole"}, {"silver", "Silver pole"}};
    // Land banners fly from a varnished wooden pole.
    static final String BANNER_POLE = "wood";
    static final String BANNER_POLE_TEXTURE = "place:banner-pole";

    // Arrows start one size (a Smaller press) under the other 3D things: Jeremy found them
    // big at 0.8, then a little small at two sizes under, so a quarter bigger than that.
    static final float ARROW_SCALE = 0.8f / 1.25f;

    /** What a placeable thing is: a flat sticker, or a 3D flag, land banner, arrow, wigwam or monument. */
    enum Kind { STICKER, FLAG, BANNER, ARROW, WIGWAM, MONUMENT, BILLBOARD, ARCHER, LANDBACK, MIDDEN, SEAL, HANDWORK, PLANT }

    /** One placeable thing in the drawer: a sticker in one look, the flag on one colour of pole, a land banner or an arrow. */
    static final class Asset {
        final String id;
        // The drawer section it sits in, and its name there.
        final String group;
        final String label;
        final Kind kind;
        // One of the ancestral communities' names, which fold away in the drawer.
        final boolean community;
        // A sticker's width at scale 1 (metres).
        final float width;
        // A sticker's words, or the community a banner is for.
        final Phrase phrase;
        // The sticker's look, the pole's colour, or the arrow's style.
        final String look;

        Asset(String id, String group, String label, Kind kind, boolean community, float width, Phrase phrase, String look) {
            this.id = id;
            this.group = group;
            this.label = label;
            this.kind = kind;
            this.community = community;
            this.width = width;
            this.phrase = phrase;
            this.look = look;
        }

        /** A 3D thing rather than a flat sticker. */
        boolean model() {
            return kind != Kind.STICKER;
        }

        /**
         * How big it starts: 3D things one size (one Smaller press) under true
         * size, as Jeremy asked; stickers as drawn; the wigwam full size, to walk
         * into; the monument as a mini monument, half life size.
         */
        float defaultScale() {
            if (kind == Kind.ARROW) return ARROW_SCALE;
            if (kind == Kind.MIDDEN) return ArMidden.DEFAULT_SCALE;
            if (kind == Kind.SEAL || kind == Kind.HANDWORK || kind == Kind.PLANT) return 1f;
            return kind == Kind.WIGWAM ? 1f : kind == Kind.MONUMENT ? ArMonument.DEFAULT_SCALE : kind == Kind.ARCHER ? ArSkyArcher.DEFAULT_SCALE
                : kind == Kind.BILLBOARD ? ArBillboard.DEFAULT_SCALE : model() ? 0.8f : 1f;
        }

        /** How small it can be made: the Shinnecock Nation's monument is 61 ft tall, so it goes much smaller; the found wigwam stays one to walk into. */
        float minScale() {
            if (this == REWARD) return 0.7f;
            return kind == Kind.BILLBOARD ? ArBillboard.MIN_SCALE : 0.2f;
        }

        /** Planted upright on the ground (the flag and the banners) rather than stuck to whatever was aimed at. */
        boolean standsUp() {
            return kind == Kind.FLAG || kind == Kind.BANNER || kind == Kind.WIGWAM || kind == Kind.MONUMENT || kind == Kind.BILLBOARD
                || kind == Kind.ARCHER || kind == Kind.LANDBACK || kind == Kind.MIDDEN || kind == Kind.HANDWORK || kind == Kind.PLANT;
        }

        /** What it is called in hints: "flag", "banner", "arrow", or "it". */
        String noun() {
            switch (kind) {
                case FLAG:
                case LANDBACK:
                    return "flag";
                case BANNER:
                    return "banner";
                case ARROW:
                    return "arrow";
                case WIGWAM:
                    return "wigwam";
                case MONUMENT:
                case BILLBOARD:
                    return "monument";
                case ARCHER:
                    return "statue";
                case MIDDEN:
                    return "midden";
                case SEAL:
                    return "seal";
                case HANDWORK:
                    return handwork().noun;
                case PLANT:
                    return plant().name.toLowerCase(java.util.Locale.US);
                default:
                    return "it";
            }
        }

        /** Its textures' keys; the first is its main artwork. */
        String[] textures() {
            switch (kind) {
                case FLAG:
                    // Every pole flies the same cloth, new or tattered.
                    return new String[] {"place:" + (tattered() ? TATTERED_FLAG : FLAG)};
                case BANNER:
                    return new String[] {"place:banner:" + phrase.id, BANNER_POLE_TEXTURE};
                case WIGWAM:
                    return this == REWARD ? ArRewardWigwam.textures() : ArWigwam.textures();
                case MONUMENT:
                    return ArMonument.textures();
                case MIDDEN:
                    return ArMidden.textures();
                case SEAL:
                    return new String[] {ArSealRelief.TEXTURE};
                case HANDWORK:
                    return handwork().textures();
                case PLANT:
                    return new String[] {ArPlants.sheetTexture(plant()), ArPlants.labelTexture(plant())};
                case ARCHER:
                    return ArSkyArcher.textures();
                case LANDBACK:
                    return ArLandback.textures(landback());
                case BILLBOARD:
                    return ArBillboard.textures();
                case ARROW:
                    return arrow().point == ArArrow.Point.STONE
                        ? new String[] {"place:arrow-fletch:" + look, "place:arrow-shaft:" + look, "place:arrow-point:" + look}
                        : new String[] {"place:arrow-fletch:" + look, "place:arrow-shaft:" + look};
                default:
                    return new String[] {"place:" + id};
            }
        }

        String texture() {
            return textures()[0];
        }

        boolean tattered() {
            return id.startsWith(TATTERED_FLAG + ":");
        }

        /**
         * The sticker it is on the website, where stickers are earned: a flag on any pole is one, and so
         * are all the arrows, and a plant in each of its looks.
         */
        String family() {
            if (kind == Kind.PLANT) return id.substring(0, id.lastIndexOf(':'));
            return kind == Kind.FLAG || kind == Kind.ARROW ? id.substring(0, id.indexOf(':')) : id;
        }

        /**
         * The community whose land it belongs to (a title from COMMUNITIES), or "" for one that belongs on
         * all Native land, as the website sorts them (STICKERS in its shared-wampum.js): what someone made
         * is of the land of who made it, and the golf flags are for the courses on Shinnecock land.
         */
        String land() {
            switch (kind) {
                case FLAG:
                case SEAL:
                case MONUMENT:
                case BILLBOARD:
                    return "Shinnecock";
                case BANNER:
                    return phrase.title;
                case LANDBACK:
                    return look.startsWith("golf") ? "Shinnecock" : "";
                case HANDWORK:
                    return "bowl".equals(look) || "pocketbook".equals(look) || "fowler-basket".equals(look) ? "Montauk" : ArHandwork.MADE.equals(group) ? "Shinnecock" : "";
                case STICKER:
                    return community ? phrase.title : id.startsWith(FLAG_STICKER + ":") || id.startsWith(SHINNECOCK_LAND + ":") ? "Shinnecock" : "";
                default:
                    return "";
            }
        }

        ArArrow.Style arrow() {
            return ArArrow.style(look);
        }

        /** The native plant it is, and which of its looks (its place among the plant's stages). */
        ArPlants.Species plant() {
            return ArPlants.species(id.substring(id.indexOf(':') + 1, id.lastIndexOf(':')));
        }

        int plantLook() {
            return Integer.parseInt(look);
        }

        ArHandwork.Thing handwork() {
            return ArHandwork.thing(look);
        }

        ArLandback.Design landback() {
            return ArLandback.design(look);
        }
    }

    static final String MIDDEN = "midden";
    static final Asset[] ASSETS = catalog();
    /** The little wigwam found on the map, lent until its finder has been inside (ArRewardWigwam). In no list of pieces. */
    static final Asset REWARD = new Asset(ArRewardWigwam.ID, "Wigwam", "The wigwam you found", Kind.WIGWAM, false, 0f, null, "shells");

    private static Asset[] catalog() {
        List<Asset> assets = new ArrayList<>();
        for (Phrase phrase : PHRASES) addLooks(assets, phrase, false);
        // The die-cut sticker is sticker-sized; the flag flat on a wall is the 3D flag's own size. Each width
        // takes in the drawn margin round the flag (its shadow, and the sticker's white edge).
        for (String[] look : FLAG_STICKER_LOOKS) {
            float flag = "sticker".equals(look[0]) ? FLAG_STICKER_WIDTH : FLAG_WIDTH;
            float drawn = flagStickerWidthPx(look[0]);
            float art = "tattered".equals(look[0]) ? TATTERED_WIDTH_PX : FLAG_PX;
            assets.add(new Asset(FLAG_STICKER + ":" + look[0], "Shinnecock flag (sticker)", look[1], Kind.STICKER, false,
                flag * drawn / art, null, look[0]));
        }
        // The seal from the flag's centre, raised; its painter is named in the drawer.
        assets.add(new Asset(ArSealRelief.ID, "Shinnecock seal by David Bunn Martine (3D)", "Shinnecock seal", Kind.SEAL, false, 0f, null, "seal"));
        for (Phrase phrase : COMMUNITIES) addLooks(assets, phrase, true);
        for (String[] pole : POLES) {
            assets.add(new Asset(FLAG + ":" + pole[0], "Shinnecock flag (3D)", pole[1], Kind.FLAG, false, 0f, null, pole[0]));
        }
        for (String[] pole : POLES) {
            assets.add(new Asset(TATTERED_FLAG + ":" + pole[0], "Shinnecock flag, tattered (3D)", pole[1], Kind.FLAG, false, 0f, null, pole[0]));
        }
        for (ArLandback.Design flag : ArLandback.DESIGNS) {
            assets.add(new Asset("landback:" + flag.id, "LANDBACK flags (3D)", flag.label, Kind.LANDBACK, false, 0f, null, flag.id));
        }
        for (Phrase community : COMMUNITIES) {
            assets.add(new Asset("banner:" + community.id, "Land banners (3D)", community.title + " Land", Kind.BANNER, false, 0f, community, BANNER_POLE));
        }
        for (ArArrow.Style style : ArArrow.STYLES) {
            String group = style.traditional ? "Arrows, wood and feather (3D)" : "Arrows, carbon and plastic (3D)";
            assets.add(new Asset("arrow:" + style.id, group, style.label, Kind.ARROW, false, 0f, null, style.id));
        }
        assets.add(new Asset("wigwam", "Wigwam (3D, walk inside)", "Wigwam", Kind.WIGWAM, false, 0f, null, "grass"));
        assets.add(new Asset("monument:marsh", "Monuments (3D)", "Princess Nowedonah", Kind.MONUMENT, false, 0f, null, "marsh"));
        assets.add(new Asset("monument:sky-archer", "Monuments (3D)", "Archer and the sky ships", Kind.ARCHER, false, 0f, null, "bronze"));
        assets.add(new Asset("monument:shinnecock-nation", "Monuments (3D)", "Shinnecock Monument", Kind.BILLBOARD, false, 0f, null, "sign"));
        // Found first: it shows in the drawer once a visitor has walked up to one that came up by itself.
        for (ArHandwork.Thing thing : ArHandwork.THINGS) {
            assets.add(new Asset("made:" + thing.key, thing.group, thing.label, Kind.HANDWORK, false, 0f, null, thing.key));
        }
        // The native plants that also come up by themselves outdoors, each in every look of its year (Jeremy, 2026-12-25:
        // "the sticker draw doesn't have any of the plants as placeable stickers").
        for (ArPlants.Species plant : ArPlants.SPECIES) {
            for (int i = 0; i < plant.stages.length; i++) {
                String season = plant.stages[i].label.toLowerCase(java.util.Locale.US);
                assets.add(new Asset("plant:" + plant.key + ":" + plant.stages[i].file(), "Native plants (3D)", plant.name + (plant.stages.length > 1 ? ", " + season : ""),
                    Kind.PLANT, false, 0f, null, String.valueOf(i)));
            }
        }
        assets.add(new Asset(MIDDEN, "Shell midden (3D)", "Shell midden", Kind.MIDDEN, false, 0f, null, "shells"));
        return assets.toArray(new Asset[0]);
    }

    private static void addLooks(List<Asset> assets, Phrase phrase, boolean community) {
        for (String[] look : LOOKS) {
            assets.add(new Asset(phrase.id + ":" + look[0], phrase.title, look[1], Kind.STICKER, community, phrase.width, phrase, look[0]));
        }
    }

    static Asset asset(String id) {
        if (REWARD.id.equals(id)) return REWARD;
        for (Asset asset : ASSETS) if (asset.id.equals(id)) return asset;
        return null;
    }

    /**
     * Something placed. Its anchor's +Y is the surface normal (for the flag,
     * straight up); a sticker's lettering runs along +X with its top towards -Z.
     */
    static final class Placed {
        private static int nextId;
        final String id = "place:" + (++nextId);
        final Asset asset;
        // A shot arrow's anchor is replaced when it slides onto the surface (GL thread only).
        Anchor anchor;
        // Held in the air ahead because no surface was found (an arrow then shows its point).
        boolean inAir;
        // A wigwam's door: each flap's swing and parting, and their speeds (ArWigwam.stepDoor), and when it last moved.
        final float[] door = new float[8];
        float doorAt = -1f;
        // When an archer's show began (AR seconds), set the first time it is drawn.
        float startedAt = -1f;
        // The archer's show: its time last frame, and whether it has run past the AR clock's ten
        // minutes (then it is given time from 600 on, so it carries on without starting over).
        float showTime = -1f;
        boolean lapped;
        // Where it was last seen tracked, and since when (uptime ms) its anchor has been paused
        // (ArActivity.keptPose): it stays there rather than vanishing.
        com.google.ar.core.Pose lastPose;
        long pausedSince;
        float scale = 1f;
        // Turned by hand about the anchor's +Y (radians).
        float turn;
        // An arrow shot from the bow: its anchor's +Y runs back along the shaft from the
        // point, as it flew; normal is the surface it struck (world). It flew from
        // `from` (world) starting at firedAt (AR seconds), with feather variant `variant`.
        boolean shot;
        float[] normal;
        float[] from;
        float firedAt = -1f;
        int variant;
        // How fast it flew (metres a second; 0 for the full-draw speed): the further the bow
        // was drawn, the faster.
        float speed;
        // Shot upward into open air: it rose and fell back under gravity. Its launch velocity
        // (world, metres a second) and how long it flew (seconds) before it struck the ground.
        float[] arc;
        // The line it was aimed along (world: from the eye through the crosshair); how far
        // from the eye its surface was last measured; a new place on the line waiting for
        // more looks (and how many agreed); how often it has slid and whether it is now
        // left be; and a slide under way (from where, since when in AR seconds).
        float[] lineFrom;
        float[] lineWay;
        float measuredFrom = Float.NaN;
        float[] settleTo;
        int looks;
        int slides;
        boolean settled;
        // Struck where nothing was seen under the crosshair (a guess from what was near):
        // looked at again every moment until measured, and when it last was (uptime ms).
        boolean unsure;
        long lookedAt;
        float[] slideFrom;
        float slideAt = -1f;
        // A flat thing (a sticker, the seal): the surface under it as it is seen better, the plane
        // ARCore has detected there, and the turn it slides from (ArActivity.settleFlat).
        final ArSurface.Steady resting = new ArSurface.Steady();
        com.google.ar.core.Plane restingPlane;
        // How well its tilt was known when it was last put flat (ArSurface.GUESSED to DETECTED).
        int known;
        float[] slideTurn;
        // Taken away; its anchor is let go on the GL thread.
        boolean removed;
        // Breaking up out of the ground (ArEmerge; only the Shinnecock Monument): since when (uptime
        // ms; 0 once it is over or for what never did), how far below the ground a 3D piece starts
        // (metres; NaN until it is measured on its first frame), how long it rises (seconds), and
        // what it throws up.
        long emergeAt;
        float emergeDepth = Float.NaN;
        float emergeSeconds;
        ArEmerge.Burst burst;
        // Fading in where it lies (the shell midden): since when (uptime ms; 0 once it is whole).
        long fadeInAt;

        Placed(Asset asset, Anchor anchor) {
            this.asset = asset;
            this.anchor = anchor;
        }
    }

    // ---- Artwork ----

    private static Typeface graffiti;

    /** Sedgwick Ave Display, a graffiti tag face (SIL Open Font License; assets/licenses). */
    private static synchronized Typeface graffiti(Resources resources) {
        if (graffiti == null) graffiti = Typeface.createFromAsset(resources.getAssets(), "fonts/SedgwickAveDisplay-Regular.ttf");
        return graffiti;
    }

    /** What an asset looks like as placed: a sticker's face, the flag's or banner's cloth, or an arrow's fletching. */
    static Bitmap artwork(Asset asset, Resources resources) {
        return texture(asset, asset.texture(), resources);
    }

    /** One of the asset's textures (Asset.textures()), drawn. */
    static Bitmap texture(Asset asset, String key, Resources resources) {
        switch (asset.kind) {
            case FLAG:
                return asset.tattered() ? tatteredFlagCloth(resources) : flagCloth(resources);
            case BANNER:
                return BANNER_POLE_TEXTURE.equals(key) ? ArBanner.pole() : ArBanner.cloth(asset.phrase, 2048);
            case WIGWAM:
                Bitmap own = asset == REWARD ? ArRewardWigwam.texture(key, resources) : null;
                return own != null ? own : ArWigwam.texture(key);
            case MONUMENT:
                return ArMonument.texture(key, resources);
            case MIDDEN:
                return ArMidden.texture(key);
            case SEAL:
                return ArSealRelief.texture(resources);
            case HANDWORK:
                return ArHandwork.texture(key, resources);
            case PLANT:
                return ArPlants.texture(asset, key, resources.getAssets());
            case ARCHER:
                return ArSkyArcher.texture(key, resources);
            case LANDBACK:
                return ArLandback.texture(key, resources);
            case BILLBOARD:
                return ArBillboard.texture(key, resources);
            case ARROW:
                if (key.startsWith("place:arrow-shaft:")) return ArArrow.shaft(asset.arrow());
                if (key.startsWith("place:arrow-point:")) return ArArrow.stone(asset.arrow());
                // "place:arrow-fletch:<style>" or, for a shot arrow's feathers, "...:<variant>".
                String tail = key.substring("place:arrow-fletch:".length());
                int colon = tail.indexOf(':');
                return ArArrow.fletching(asset.arrow(), colon < 0 ? 0 : Integer.parseInt(tail.substring(colon + 1)));
            default:
                return sticker(asset, resources);
        }
    }

    private static Bitmap sticker(Asset asset, Resources resources) {
        if (asset.id.startsWith(FLAG_STICKER + ":")) return flagSticker(asset.look, resources);
        Phrase phrase = asset.phrase;
        switch (asset.look) {
            case "black":
                return tag(graffiti(resources), phrase.tilt, Look.BLACK, phrase.graffiti);
            case "painted":
                return tag(graffiti(resources), phrase.tilt, Look.PAINTED, phrase.graffiti);
            case "digital":
                return digital(phrase.plain, phrase.color);
            case "badge":
                return badge(phrase.plain, phrase.color);
            case "neon-black":
            case "neon-red":
            case "neon-green":
                return neon(phrase.plain, asset.look);
            case "block-white":
                return block(phrase.plain, Color.WHITE);
            case "block-black":
                return block(phrase.plain, Color.rgb(12, 12, 12));
            default:
                return tag(graffiti(resources), phrase.tilt, Look.COLOUR, phrase.graffiti);
        }
    }

    /** One line of a graffiti sticker: its words, size, top and bottom fill colours, and letters that drip. */
    static final class TagLine {
        final String text;
        final float size;
        final int top;
        final int bottom;
        final int[] drips;

        TagLine(String text, float size, int top, int bottom, int[] drips) {
            this.text = text;
            this.size = size;
            this.top = top;
            this.bottom = bottom;
            this.drips = drips;
        }
    }

    /**
     * How graffiti lettering is finished: in colour or black, as a die-cut
     * sticker (white edge, shadow, outline over a 3D extrusion, gloss), or black
     * only, sprayed straight onto the surface.
     */
    private enum Look { COLOUR, BLACK, PAINTED }

    /**
     * Graffiti lettering: each line's letters (with paint drips and splatter)
     * as one shape, finished as the look asks, tilted.
     */
    private static Bitmap tag(Typeface face, float tilt, Look look, TagLine... lines) {
        float base = 200f;
        Paint letters = new Paint(Paint.ANTI_ALIAS_FLAG);
        letters.setTypeface(face);
        Path[] paths = new Path[lines.length];
        Path all = new Path();
        java.util.Random speckle = new java.util.Random(lines[0].text.hashCode());
        float baseline = 0f;
        for (int i = 0; i < lines.length; i++) {
            TagLine line = lines[i];
            float size = base * line.size;
            letters.setTextSize(size);
            // Lines sit tight, as tags do.
            baseline += i == 0 ? size * 0.8f : size * 0.78f;
            float width = letters.measureText(line.text);
            Path path = new Path();
            letters.getTextPath(line.text, 0, line.text.length(), -width / 2f, baseline, path);
            float[] advances = new float[line.text.length()];
            letters.getTextWidths(line.text, advances);
            for (int index : line.drips) {
                if (index >= advances.length) continue;
                float x = -width / 2f;
                for (int k = 0; k < index; k++) x += advances[k];
                x += advances[index] * (0.35f + 0.3f * speckle.nextFloat());
                float drip = size * (0.05f + 0.025f * speckle.nextFloat());
                float length = size * (0.22f + 0.3f * speckle.nextFloat());
                Path run = new Path();
                run.addRoundRect(new RectF(x - drip / 2f, baseline - size * 0.2f, x + drip / 2f, baseline + length),
                    drip / 2f, drip / 2f, Path.Direction.CW);
                run.addCircle(x, baseline + length, drip * 0.75f, Path.Direction.CW);
                // A fleck of splatter beside the drip.
                run.addCircle(x + drip * (speckle.nextBoolean() ? 2.2f : -2.2f), baseline + length * 0.55f,
                    drip * 0.38f, Path.Direction.CW);
                path.op(run, Path.Op.UNION);
            }
            paths[i] = path;
            all.op(path, Path.Op.UNION);
        }
        android.graphics.Matrix turn = new android.graphics.Matrix();
        RectF bounds = new RectF();
        all.computeBounds(bounds, true);
        turn.setRotate(tilt, bounds.centerX(), bounds.centerY());
        all.transform(turn);
        for (Path path : paths) path.transform(turn);
        all.computeBounds(bounds, true);

        boolean sticker = look != Look.PAINTED;
        float cut = 22f;
        float outline = 9f;
        float extrude = 12f;
        float margin = sticker ? cut + outline + extrude + 22f : 24f;
        Bitmap bitmap = Bitmap.createBitmap(Math.round(bounds.width() + 2 * margin), Math.round(bounds.height() + 2 * margin),
            Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(margin - bounds.left, margin - bounds.top);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (!sticker) {
            // Sprayed on: a soft overspray, then the paint.
            paint.setColor(Color.argb(120, 17, 17, 17));
            paint.setMaskFilter(new BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL));
            canvas.drawPath(all, paint);
            paint.setMaskFilter(null);
            paint.setColor(Color.argb(240, 17, 17, 17));
            canvas.drawPath(all, paint);
            return bitmap;
        }
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        // A soft shadow under the sticker.
        paint.setColor(Color.argb(110, 0, 0, 0));
        paint.setStrokeWidth(2 * cut);
        paint.setMaskFilter(new BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL));
        canvas.save();
        canvas.translate(5f, 9f);
        canvas.drawPath(all, paint);
        canvas.restore();
        paint.setMaskFilter(null);
        // The white cut edge, wide enough to hold the extrusion.
        paint.setColor(Color.WHITE);
        paint.setStrokeWidth(2 * (cut + outline));
        canvas.drawPath(all, paint);
        canvas.save();
        canvas.translate(extrude * 0.6f, extrude);
        canvas.drawPath(all, paint);
        canvas.restore();
        // A 3D extrusion down and to the right (grey under black letters, so it shows), then the outline.
        paint.setStrokeWidth(2 * outline);
        for (int i = (int) extrude; i >= 0; i--) {
            paint.setColor(i > 0 && look == Look.BLACK ? Color.rgb(120, 120, 120) : Color.rgb(20, 20, 20));
            canvas.save();
            canvas.translate(i * 0.6f, i);
            canvas.drawPath(all, paint);
            canvas.restore();
        }
        // Each line's fill: a top-to-bottom gradient with a gloss across its upper part.
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < lines.length; i++) {
            RectF line = new RectF();
            paths[i].computeBounds(line, true);
            int top = look == Look.BLACK ? Color.rgb(70, 70, 70) : lines[i].top;
            int bottom = look == Look.BLACK ? Color.rgb(8, 8, 8) : lines[i].bottom;
            paint.setShader(new LinearGradient(0f, line.top, 0f, line.bottom, top, bottom, Shader.TileMode.CLAMP));
            canvas.drawPath(paths[i], paint);
            paint.setShader(null);
            canvas.save();
            canvas.clipPath(paths[i]);
            Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
            gloss.setColor(Color.argb(look == Look.BLACK ? 60 : 80, 255, 255, 255));
            Path band = new Path();
            float glossBottom = line.top + line.height() * 0.42f;
            band.moveTo(line.left, line.top);
            band.lineTo(line.right, line.top);
            band.lineTo(line.right, glossBottom - line.height() * 0.12f);
            band.lineTo(line.left, glossBottom + line.height() * 0.08f);
            band.close();
            canvas.drawPath(band, gloss);
            canvas.restore();
        }
        return bitmap;
    }

    /**
     * A digital sign: the words in square-pixel lettering, each pixel a lit dot
     * that glows, on a dark panel where the unlit dots faintly show.
     */
    private static Bitmap digital(String[] lines, int glow) {
        // The lettering drawn tiny and unsmoothed, so each of its pixels becomes one dot.
        Paint pixels = new Paint();
        pixels.setAntiAlias(false);
        pixels.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        pixels.setTextSize(14f);
        pixels.setColor(Color.WHITE);
        Rect letter = new Rect();
        pixels.getTextBounds("HW", 0, 2, letter);
        int lineHeight = letter.height();
        int gap = 3;
        int columns = 0;
        for (String line : lines) columns = Math.max(columns, (int) Math.ceil(pixels.measureText(line)));
        columns += 2;
        int rows = lines.length * lineHeight + (lines.length - 1) * gap + 2;
        Bitmap small = Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888);
        Canvas tiny = new Canvas(small);
        for (int i = 0; i < lines.length; i++) {
            float x = (columns - pixels.measureText(lines[i])) / 2f;
            tiny.drawText(lines[i], Math.round(x), 1 + i * (lineHeight + gap) - letter.top, pixels);
        }
        float cell = Math.max(10f, 1000f / columns);
        float pad = cell * 2.2f;
        int width = Math.round(columns * cell + 2 * pad);
        int height = Math.round(rows * cell + 2 * pad);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.rgb(14, 17, 19));
        canvas.drawRoundRect(new RectF(0, 0, width, height), cell * 1.6f, cell * 1.6f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(cell * 0.35f);
        paint.setColor(Color.rgb(48, 54, 58));
        canvas.drawRoundRect(new RectF(cell * 0.3f, cell * 0.3f, width - cell * 0.3f, height - cell * 0.3f), cell * 1.4f, cell * 1.4f, paint);
        paint.setStyle(Paint.Style.FILL);
        boolean[][] lit = new boolean[rows][columns];
        for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) lit[y][x] = Color.alpha(small.getPixel(x, y)) > 110;
        small.recycle();
        // Unlit dots, then the glow round the lit ones, then the lit dots.
        paint.setColor(Color.argb(38, Color.red(glow), Color.green(glow), Color.blue(glow)));
        for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) {
            if (!lit[y][x]) canvas.drawCircle(pad + (x + 0.5f) * cell, pad + (y + 0.5f) * cell, cell * 0.3f, paint);
        }
        paint.setColor(Color.argb(210, Color.red(glow), Color.green(glow), Color.blue(glow)));
        paint.setMaskFilter(new BlurMaskFilter(cell * 0.7f, BlurMaskFilter.Blur.NORMAL));
        for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) {
            if (lit[y][x]) canvas.drawCircle(pad + (x + 0.5f) * cell, pad + (y + 0.5f) * cell, cell * 0.62f, paint);
        }
        paint.setMaskFilter(null);
        int hot = Color.rgb(Math.min(255, Color.red(glow) + 150), Math.min(255, Color.green(glow) + 150), Math.min(255, Color.blue(glow) + 150));
        for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) {
            if (!lit[y][x]) continue;
            float cx = pad + (x + 0.5f) * cell;
            float cy = pad + (y + 0.5f) * cell;
            paint.setShader(new RadialGradient(cx, cy, cell * 0.47f, hot, glow, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, cell * 0.47f, paint);
        }
        paint.setShader(null);
        return bitmap;
    }

    /**
     * Neon: the words bent in glass tube. Red and green tubes are lit, with a
     * white-hot middle and a glow thrown round them onto the wall; black tubes
     * are dark glass lit from behind, so a white halo glows round each letter.
     * A short last line is drawn up to half as large again, as signs do.
     */
    private static Bitmap neon(String[] lines, String look) {
        float span = 1000f;
        Paint letters = new Paint(Paint.ANTI_ALIAS_FLAG);
        letters.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        // Tubes are bent apart, so letters stand a little wider than type.
        letters.setLetterSpacing(0.06f);
        letters.setTextSize(100f);
        float widest = 0f;
        for (String line : lines) widest = Math.max(widest, letters.measureText(line));
        float base = 100f * span / widest;
        Path all = new Path();
        float baseline = 0f;
        for (int i = 0; i < lines.length; i++) {
            letters.setTextSize(100f);
            float size = Math.min(base * 1.5f, 100f * span / letters.measureText(lines[i]));
            letters.setTextSize(size);
            // Capitals stand about 0.72 of the size; lines are a third of the first's height apart.
            baseline += (i == 0 ? 0f : base * 0.34f) + size * 0.72f;
            Path path = new Path();
            letters.getTextPath(lines[i], 0, lines[i].length(), -letters.measureText(lines[i]) / 2f, baseline, path);
            all.addPath(path);
        }
        RectF bounds = new RectF();
        all.computeBounds(bounds, true);
        float tube = base * 0.05f;
        float glow = base * 0.22f;
        float margin = glow * 2.2f + tube;
        Bitmap bitmap = Bitmap.createBitmap(Math.round(bounds.width() + 2 * margin), Math.round(bounds.height() + 2 * margin),
            Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(margin - bounds.left, margin - bounds.top);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (look.equals("neon-black")) {
            // Warm white light from behind the letters, onto the wall.
            paint.setStrokeWidth(tube * 3f);
            paint.setColor(Color.argb(150, 255, 246, 228));
            paint.setMaskFilter(new BlurMaskFilter(glow, BlurMaskFilter.Blur.NORMAL));
            canvas.drawPath(all, paint);
            paint.setColor(Color.argb(235, 255, 250, 240));
            paint.setMaskFilter(new BlurMaskFilter(glow * 0.4f, BlurMaskFilter.Blur.NORMAL));
            canvas.drawPath(all, paint);
            // The dark tube, with a soft sheen along its middle.
            paint.setMaskFilter(null);
            paint.setStrokeWidth(tube);
            paint.setColor(Color.rgb(16, 16, 18));
            canvas.drawPath(all, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(140, 120, 120, 128));
            paint.setMaskFilter(new BlurMaskFilter(tube * 0.6f, BlurMaskFilter.Blur.INNER));
            canvas.drawPath(all, paint);
            return bitmap;
        }
        boolean red = look.equals("neon-red");
        int light = red ? Color.rgb(255, 23, 68) : Color.rgb(0, 230, 118);
        int glass = red ? Color.rgb(255, 84, 112) : Color.rgb(80, 255, 152);
        int hot = red ? Color.rgb(255, 232, 236) : Color.rgb(232, 255, 240);
        // The glow thrown wide onto the wall, then close round the tube.
        paint.setStrokeWidth(tube * 2f);
        paint.setColor(Color.argb(150, Color.red(light), Color.green(light), Color.blue(light)));
        paint.setMaskFilter(new BlurMaskFilter(glow, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(all, paint);
        paint.setColor(Color.argb(230, Color.red(light), Color.green(light), Color.blue(light)));
        paint.setMaskFilter(new BlurMaskFilter(glow * 0.35f, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(all, paint);
        // The lit tube, white-hot along its middle.
        paint.setMaskFilter(null);
        paint.setStrokeWidth(tube);
        paint.setColor(glass);
        canvas.drawPath(all, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(hot);
        paint.setMaskFilter(new BlurMaskFilter(tube * 0.6f, BlurMaskFilter.Blur.INNER));
        canvas.drawPath(all, paint);
        return bitmap;
    }

    /** A die-cut badge: a white border round a coloured sign with heavy white lettering. */
    private static Bitmap badge(String[] lines, int color) {
        int width = 1024;
        float border = 26f;
        float pad = 54f;
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(Color.WHITE);
        text.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        // One size for every line, the largest that fits the longest.
        text.setTextSize(200f);
        float widest = 0f;
        for (String line : lines) widest = Math.max(widest, text.measureText(line));
        float size = Math.min(300f, 200f * (width - 2 * border - 2 * pad) / widest);
        text.setTextSize(size);
        Paint.FontMetrics metrics = text.getFontMetrics();
        float lineHeight = (metrics.descent - metrics.ascent) * 0.92f;
        int height = Math.round(2 * border + 2 * pad * 0.6f + lineHeight * lines.length);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.WHITE);
        canvas.drawRoundRect(new RectF(0, 0, width, height), 64f, 64f, fill);
        fill.setColor(color);
        canvas.drawRoundRect(new RectF(border, border, width - border, height - border), 46f, 46f, fill);
        float top = (height - lineHeight * lines.length) / 2f;
        for (int i = 0; i < lines.length; i++) {
            float baseline = top + lineHeight * i + (lineHeight - (metrics.descent - metrics.ascent)) / 2f - metrics.ascent;
            canvas.drawText(lines[i], width / 2f, baseline, text);
        }
        return bitmap;
    }

    /** The flag's cloth: the Shinnecock flag (the Great Seal on gold) as Jeremy supplied it. */
    static Bitmap flagCloth(Resources resources) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        return BitmapFactory.decodeResource(resources, R.drawable.shinnecock_flag, options);
    }

    /**
     * The flag after years outdoors: sun-faded and grimy, with a woven grain and
     * worn creases, its fly end ripped and frayed and its long edges nibbled. The
     * hoist and the seal stay whole, and the tears are the same every time.
     */
    static Bitmap tatteredFlagCloth(Resources resources) {
        Bitmap flag = flagCloth(resources);
        int width = 1024;
        int height = Math.round(width * FLAG_HEIGHT / FLAG_WIDTH);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        java.util.Random random = new java.util.Random(1790L);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        ColorMatrix dull = new ColorMatrix();
        dull.setSaturation(0.78f);
        paint.setColorFilter(new ColorMatrixColorFilter(dull));
        canvas.drawBitmap(flag, null, new Rect(0, 0, width, height), paint);
        paint.setColorFilter(null);
        flag.recycle();
        // Bleached most where it flies free.
        paint.setShader(new LinearGradient(width * 0.25f, 0f, width, 0f, Color.argb(0, 244, 234, 205), Color.argb(105, 244, 234, 205), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        // Creases: soft dark and light bands where it has folded.
        for (int i = 0; i < 11; i++) {
            float x = width * (0.06f + 0.9f * random.nextFloat());
            float band = 18f + 46f * random.nextFloat();
            double lean = (random.nextFloat() - 0.5f) * 0.5f;
            float across = band * (float) Math.cos(lean);
            float down = band * (float) Math.sin(lean);
            paint.setShader(new LinearGradient(x - across, height / 2f - down, x + across, height / 2f + down,
                new int[] {Color.argb(0, 60, 44, 16), Color.argb(26, 60, 44, 16), Color.argb(18, 255, 248, 225), Color.argb(0, 255, 248, 225)},
                new float[] {0f, 0.46f, 0.56f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, width, height, paint);
        }
        // Grime, heavier towards the fly and the bottom edge.
        for (int i = 0; i < 60; i++) {
            float x = width * (float) Math.sqrt(random.nextFloat());
            float y = height * (float) Math.pow(random.nextFloat(), 0.7);
            float radius = 24f + 110f * random.nextFloat();
            paint.setShader(new RadialGradient(x, y, radius, Color.argb(16 + random.nextInt(24), 58, 44, 22), Color.argb(0, 58, 44, 22), Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, radius, paint);
        }
        // The weave.
        Bitmap weave = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                boolean over = ((x / 2) + (y / 2)) % 2 == 0;
                weave.setPixel(x, y, over ? Color.argb(6 + random.nextInt(12), 255, 250, 232) : Color.argb(9 + random.nextInt(15), 40, 30, 12));
            }
        }
        paint.setShader(new BitmapShader(weave, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);
        weave.recycle();
        // The fly end, torn: a ragged line down the cloth with rips running in from it,
        // none reaching the seal, whose edge is at about three quarters of the width.
        float sealClear = width * 0.815f;
        List<float[]> ragged = new ArrayList<>();
        float y = -6f;
        float nextRip = height * (0.04f + 0.08f * random.nextFloat());
        while (y < height + 6f) {
            float x = width * 0.925f + 30f * (float) Math.sin(y * 0.011f + 1.3f) + 16f * (float) Math.sin(y * 0.047f) + (random.nextFloat() - 0.5f) * 26f;
            ragged.add(new float[] {x, y});
            if (y >= nextRip) {
                float depth = Math.min(40f + 120f * random.nextFloat(), x - sealClear);
                float wide = 8f + 16f * random.nextFloat();
                for (int step = 1; step <= 5; step++) ragged.add(new float[] {x - depth * step / 5f + (random.nextFloat() - 0.5f) * 10f, y + wide * step / 5f});
                for (int step = 4; step >= 0; step--) ragged.add(new float[] {x - depth * step / 5f + (random.nextFloat() - 0.5f) * 10f, y + wide + wide * (5 - step) / 5f});
                y += 2f * wide;
                nextRip = y + height * (0.07f + 0.13f * random.nextFloat());
            }
            y += 4f + 8f * random.nextFloat();
        }
        Path tear = new Path();
        tear.moveTo(width + 20f, -20f);
        for (float[] point : ragged) tear.lineTo(point[0], point[1]);
        tear.lineTo(width + 20f, height + 20f);
        tear.close();
        // The long edges, nibbled more towards the fly, with a few real bites.
        for (int side = 0; side < 2; side++) {
            float edge = side == 0 ? -12f : height + 12f;
            float inward = side == 0 ? 1f : -1f;
            float flat = side == 0 ? 0f : height;
            tear.moveTo(width * 0.42f, edge);
            float x = width * 0.42f;
            while (x < width + 12f) {
                float towardsFly = (x - width * 0.42f) / (width * 0.58f);
                float bite = random.nextFloat() < 0.07f ? 12f + 24f * random.nextFloat() : 2f + 9f * towardsFly * random.nextFloat();
                tear.lineTo(x, flat + inward * bite * (0.35f + 0.65f * towardsFly));
                x += 5f + 11f * random.nextFloat();
            }
            tear.lineTo(width + 20f, edge);
            tear.close();
        }
        // A few holes worn through near the fly.
        for (int i = 0; i < 7; i++) {
            float radius = 5f + 12f * random.nextFloat();
            float cx = sealClear + radius * 1.4f + width * 0.08f * random.nextFloat();
            float cy = height * (0.1f + 0.8f * random.nextFloat());
            for (int corner = 0; corner < 9; corner++) {
                double angle = corner * Math.PI * 2 / 9;
                float reach = radius * (0.6f + 0.7f * random.nextFloat());
                float px = cx + (float) Math.cos(angle) * reach;
                float py = cy + (float) Math.sin(angle) * reach;
                if (corner == 0) tear.moveTo(px, py);
                else tear.lineTo(px, py);
            }
            tear.close();
        }
        Paint cut = new Paint(Paint.ANTI_ALIAS_FLAG);
        cut.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        canvas.drawPath(tear, cut);
        // Dirt worked into the torn edge, on the cloth only.
        Paint worn = new Paint(Paint.ANTI_ALIAS_FLAG);
        worn.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        worn.setStyle(Paint.Style.STROKE);
        worn.setStrokeWidth(12f);
        worn.setColor(Color.argb(48, 92, 70, 32));
        worn.setMaskFilter(new BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(tear, worn);
        // Loose threads off the fly end.
        Paint thread = new Paint(Paint.ANTI_ALIAS_FLAG);
        thread.setStyle(Paint.Style.STROKE);
        thread.setStrokeCap(Paint.Cap.ROUND);
        thread.setStrokeWidth(3f);
        int[] yarn = {Color.rgb(222, 186, 84), Color.rgb(190, 152, 62), Color.rgb(206, 176, 100)};
        for (float[] point : ragged) {
            if (point[1] < 4f || point[1] > height - 4f || random.nextFloat() > 0.4f) continue;
            float length = 12f + 34f * random.nextFloat();
            float drift = (random.nextFloat() - 0.5f) * 22f;
            thread.setColor(yarn[random.nextInt(yarn.length)]);
            Path strand = new Path();
            strand.moveTo(point[0] - 5f, point[1]);
            strand.quadTo(point[0] + length * 0.5f, point[1] + drift, point[0] + length, point[1] + drift * 0.4f);
            canvas.drawPath(strand, thread);
        }
        return bitmap;
    }

    // The 2D flag stickers' drawing: the bundled flag's width, the tattered cloth's width, and the margins round them (px).
    static final int FLAG_PX = 960;
    static final int TATTERED_WIDTH_PX = 1024;
    private static final int STICKER_CUT = 30;
    private static final int STICKER_SHADOW = 26;
    private static final int FLAT_SHADOW = 22;

    /** How wide a 2D flag sticker's drawing is, margins and all (px). */
    static int flagStickerWidthPx(String look) {
        if ("sticker".equals(look)) return FLAG_PX + 2 * (STICKER_CUT + STICKER_SHADOW);
        return ("tattered".equals(look) ? TATTERED_WIDTH_PX : FLAG_PX) + 2 * FLAT_SHADOW;
    }

    /**
     * The Shinnecock flag as a flat 2D sticker: die-cut (a rounded white edge, a
     * soft shadow and a gloss across it), the flag itself pinned flat with the
     * creases of being folded, or the tattered flag with its torn edges. Each
     * keeps the flag's 3:2 shape and the seal whole.
     */
    static Bitmap flagSticker(String look, Resources resources) {
        boolean tattered = "tattered".equals(look);
        boolean sticker = "sticker".equals(look);
        Bitmap flag = tattered ? tatteredFlagCloth(resources) : flagCloth(resources);
        int flagWidth = tattered ? TATTERED_WIDTH_PX : FLAG_PX;
        int flagHeight = Math.round(flagWidth * FLAG_HEIGHT / FLAG_WIDTH);
        int edge = sticker ? STICKER_CUT : 0;
        int margin = edge + (sticker ? STICKER_SHADOW : FLAT_SHADOW);
        Bitmap bitmap = Bitmap.createBitmap(flagWidth + 2 * margin, flagHeight + 2 * margin, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF cloth = new RectF(margin, margin, margin + flagWidth, margin + flagHeight);
        if (sticker) {
            RectF cut = new RectF(cloth.left - edge, cloth.top - edge, cloth.right + edge, cloth.bottom + edge);
            float round = edge * 1.6f;
            // A soft shadow under it, then the white cut edge with a faint rim.
            paint.setColor(Color.argb(110, 0, 0, 0));
            paint.setMaskFilter(new BlurMaskFilter(12f, BlurMaskFilter.Blur.NORMAL));
            canvas.drawRoundRect(new RectF(cut.left + 5f, cut.top + 9f, cut.right + 5f, cut.bottom + 9f), round, round, paint);
            paint.setMaskFilter(null);
            paint.setColor(Color.WHITE);
            canvas.drawRoundRect(cut, round, round, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(Color.argb(60, 0, 0, 0));
            canvas.drawRoundRect(cut, round, round, paint);
            paint.setStyle(Paint.Style.FILL);
            // The flag, its corners a little rounded, with a gloss across its upper part.
            Path corners = new Path();
            corners.addRoundRect(cloth, 10f, 10f, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(corners);
            // Its own paint: the rim's leaves a faint alpha that would wash the flag out.
            canvas.drawBitmap(flag, null, cloth, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
            Path band = new Path();
            band.moveTo(cloth.left, cloth.top);
            band.lineTo(cloth.right, cloth.top);
            band.lineTo(cloth.right, cloth.top + cloth.height() * 0.22f);
            band.lineTo(cloth.left, cloth.top + cloth.height() * 0.46f);
            band.close();
            paint.setColor(Color.argb(50, 255, 255, 255));
            canvas.drawPath(band, paint);
            canvas.restore();
        } else {
            // Pinned flat: a soft shadow from its own outline (torn edges and all), then the cloth.
            Bitmap shape = flag.extractAlpha();
            Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            shade.setColor(Color.argb(80, 0, 0, 0));
            shade.setMaskFilter(new BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL));
            canvas.drawBitmap(shape, null, new RectF(cloth.left + 3f, cloth.top + 6f, cloth.right + 3f, cloth.bottom + 6f), shade);
            shape.recycle();
            canvas.drawBitmap(flag, null, cloth, paint);
            if (!tattered) {
                // The creases of being folded in thirds and in half, on the cloth only.
                paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
                float[][] folds = {{1f / 3f, 0f}, {2f / 3f, 0f}, {0.5f, 1f}};
                for (float[] fold : folds) {
                    boolean across = fold[1] > 0f;
                    float at = across ? cloth.top + cloth.height() * fold[0] : cloth.left + cloth.width() * fold[0];
                    float band = 26f;
                    int[] colours = {Color.argb(0, 60, 44, 16), Color.argb(30, 60, 44, 16), Color.argb(24, 255, 250, 232), Color.argb(0, 255, 250, 232)};
                    float[] stops = {0f, 0.46f, 0.56f, 1f};
                    paint.setShader(across
                        ? new LinearGradient(0f, at - band, 0f, at + band, colours, stops, Shader.TileMode.CLAMP)
                        : new LinearGradient(at - band, 0f, at + band, 0f, colours, stops, Shader.TileMode.CLAMP));
                    canvas.drawRect(cloth, paint);
                }
                paint.setShader(null);
                paint.setXfermode(null);
            }
        }
        flag.recycle();
        return bitmap;
    }

    /** The flag pole's colour (red, green, blue, alpha from 0 to 1) for its look. */
    static float[] poleColor(Asset asset) {
        switch (asset.look) {
            case BANNER_POLE:
                return new float[] {0.36f, 0.25f, 0.17f, 1f};
            case "gold":
                return new float[] {0.84f, 0.67f, 0.26f, 1f};
            case "black":
                return new float[] {0.12f, 0.12f, 0.13f, 1f};
            case "white":
                return new float[] {0.95f, 0.95f, 0.94f, 1f};
            default:
                return new float[] {0.78f, 0.8f, 0.82f, 1f};
        }
    }

    /** The flag's contact shadow: dark at the foot of the pole, gone by its edge. */
    static Bitmap shadowBlob() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f,
            new int[] {Color.argb(150, 0, 0, 0), Color.argb(70, 0, 0, 0), Color.argb(0, 0, 0, 0)},
            new float[] {0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        return bitmap;
    }

    /** Heavy block capitals in one flat colour and nothing else: every line the same width, short ones taller. */
    private static Bitmap block(String[] lines, int color) {
        Paint letters = new Paint(Paint.ANTI_ALIAS_FLAG);
        letters.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        letters.setTextScaleX(1.08f);
        letters.setTextSize(100f);
        float widest = 0f;
        for (String line : lines) widest = Math.max(widest, letters.measureText(line));
        float span = 1000f;
        float base = 100f * span / widest;
        Path all = new Path();
        float baseline = 0f;
        for (int i = 0; i < lines.length; i++) {
            letters.setTextSize(100f);
            float size = Math.min(base * 1.6f, 100f * span / letters.measureText(lines[i]));
            letters.setTextSize(size);
            baseline += i == 0 ? size * 0.74f : size * 0.84f;
            Path path = new Path();
            letters.getTextPath(lines[i], 0, lines[i].length(), -letters.measureText(lines[i]) / 2f, baseline, path);
            all.addPath(path);
        }
        // Fattened with square corners, which is what makes it block.
        float weight = base * 0.05f;
        RectF bounds = new RectF();
        all.computeBounds(bounds, true);
        float margin = weight + 12f;
        Bitmap bitmap = Bitmap.createBitmap(Math.round(bounds.width() + 2 * margin), Math.round(bounds.height() + 2 * margin), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(margin - bounds.left, margin - bounds.top);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeJoin(Paint.Join.MITER);
        paint.setStrokeMiter(3f);
        paint.setStrokeWidth(weight);
        paint.setColor(color);
        canvas.drawPath(all, paint);
        return bitmap;
    }

    /** A soft ring on the ground where the flag will go while aiming. */
    static Bitmap ring() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(14f);
        stroke.setColor(Color.argb(230, 255, 255, 255));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 12f, stroke);
        stroke.setStrokeWidth(8f);
        canvas.drawCircle(size / 2f, size / 2f, 18f, stroke);
        return bitmap;
    }

    /** A selected sticker's outline. */
    static Bitmap outline() {
        int width = 512;
        int height = 512;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(12f);
        stroke.setColor(Color.rgb(126, 211, 158));
        canvas.drawRoundRect(new RectF(8, 8, width - 8, height - 8), 40f, 40f, stroke);
        return bitmap;
    }

    /**
     * A lossless WebP with see-through edges (scripts/pack-ar-assets.py), decoded to exactly the
     * pixels the PNG it was made from decodes to. Android's WebP decoder rounds the multiplying by
     * alpha differently from its PNG decoder (a level here and there on soft edges), so the WebP is
     * decoded unmultiplied and multiplied the way PNGs are (Bitmap.setPixels). Null if unreadable.
     */
    static Bitmap decodeLikePng(java.io.InputStream in) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        options.inPremultiplied = false;
        Bitmap straight = BitmapFactory.decodeStream(in, null, options);
        if (straight == null) return null;
        int width = straight.getWidth();
        int height = straight.getHeight();
        int[] pixels = new int[width * height];
        straight.getPixels(pixels, 0, width, 0, 0, width, height);
        boolean alpha = straight.hasAlpha();
        straight.recycle();
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        out.setPixels(pixels, 0, width, 0, 0, width, height);
        out.setHasAlpha(alpha);
        return out;
    }

    /** A drawer tile's picture. */
    static Bitmap tile(Asset asset, Resources resources) {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        if (asset.kind == Kind.BANNER) return ArBanner.tile(asset.phrase);
        if (asset.kind == Kind.WIGWAM) return ArWigwam.tile();
        if (asset.kind == Kind.MONUMENT) return ArMonument.tile(resources);
        if (asset.kind == Kind.MIDDEN) return ArMidden.tile();
        if (asset.kind == Kind.SEAL) return ArSealRelief.tile(resources);
        if (asset.kind == Kind.HANDWORK) return ArHandwork.tile(asset.handwork(), resources);
        if (asset.kind == Kind.PLANT) return ArPlants.tile(asset.plant(), asset.plantLook(), resources.getAssets());
        if (asset.kind == Kind.ARCHER) return ArSkyArcher.tile(resources);
        if (asset.kind == Kind.LANDBACK) return ArLandback.tile(asset.landback(), resources);
        if (asset.kind == Kind.BILLBOARD) return ArBillboard.tile(resources);
        if (asset.kind == Kind.ARROW) return ArArrow.tile(asset.arrow());
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        Bitmap art = artwork(asset, resources);
        if (asset.kind == Kind.FLAG) {
            float[] pole = poleColor(asset);
            paint.setColor(Color.rgb(Math.round(pole[0] * 255), Math.round(pole[1] * 255), Math.round(pole[2] * 255)));
            canvas.drawRect(69, 30, 81, 236, paint);
            paint.setColor(Color.rgb(214, 172, 66));
            canvas.drawCircle(75, 26, 12, paint);
            canvas.drawBitmap(art, null, new RectF(80, 40, 246, 40 + 166f * FLAG_HEIGHT / FLAG_WIDTH), paint);
        } else {
            float height = 236f * art.getHeight() / art.getWidth();
            canvas.drawBitmap(art, null, new RectF(10, (size - height) / 2f, 246, (size + height) / 2f), paint);
        }
        art.recycle();
        return bitmap;
    }

    // ---- Meshes (interleaved position, normal, texture coordinates) ----

    /** A pole along +Y from 0 to height, with a flat top. */
    static ArGl.Mesh cylinder(int segments, float radius, float height) {
        float[] vertices = new float[(segments + 1) * 2 * 8 + (segments + 1) * 8 + 8];
        short[] indices = new short[segments * 6 + segments * 3];
        int v = 0;
        for (int i = 0; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            float x = (float) Math.cos(angle);
            float z = (float) Math.sin(angle);
            float u = i / (float) segments;
            v = put(vertices, v, x * radius, 0f, z * radius, x, 0f, z, u, 1f);
            v = put(vertices, v, x * radius, height, z * radius, x, 0f, z, u, 0f);
        }
        int capStart = (segments + 1) * 2;
        for (int i = 0; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            v = put(vertices, v, (float) Math.cos(angle) * radius, height, (float) Math.sin(angle) * radius, 0f, 1f, 0f, 0f, 0f);
        }
        int centre = capStart + segments + 1;
        put(vertices, v, 0f, height, 0f, 0f, 1f, 0f, 0f, 0f);
        int n = 0;
        for (int i = 0; i < segments; i++) {
            short a = (short) (i * 2);
            indices[n++] = a;
            indices[n++] = (short) (a + 1);
            indices[n++] = (short) (a + 2);
            indices[n++] = (short) (a + 1);
            indices[n++] = (short) (a + 3);
            indices[n++] = (short) (a + 2);
        }
        for (int i = 0; i < segments; i++) {
            indices[n++] = (short) centre;
            indices[n++] = (short) (capStart + i);
            indices[n++] = (short) (capStart + i + 1);
        }
        return new ArGl.Mesh(vertices, indices);
    }

    static ArGl.Mesh sphere(int rings, int segments, float radius) {
        float[] vertices = new float[(rings + 1) * (segments + 1) * 8];
        short[] indices = new short[rings * segments * 6];
        int v = 0;
        for (int r = 0; r <= rings; r++) {
            double polar = Math.PI * r / rings;
            for (int s = 0; s <= segments; s++) {
                double around = 2 * Math.PI * s / segments;
                float x = (float) (Math.sin(polar) * Math.cos(around));
                float y = (float) Math.cos(polar);
                float z = (float) (Math.sin(polar) * Math.sin(around));
                v = put(vertices, v, x * radius, y * radius, z * radius, x, y, z, s / (float) segments, r / (float) rings);
            }
        }
        int n = 0;
        for (int r = 0; r < rings; r++) {
            for (int s = 0; s < segments; s++) {
                short a = (short) (r * (segments + 1) + s);
                short b = (short) (a + segments + 1);
                indices[n++] = a;
                indices[n++] = b;
                indices[n++] = (short) (a + 1);
                indices[n++] = b;
                indices[n++] = (short) (b + 1);
                indices[n++] = (short) (a + 1);
            }
        }
        return new ArGl.Mesh(vertices, indices);
    }

    /** A ring (torus) lying in the XZ plane round the origin: its radius and its wire's. */
    static ArGl.Mesh torus(float radius, float wire, int segments, int sides) {
        float[] vertices = new float[(segments + 1) * (sides + 1) * 8];
        short[] indices = new short[segments * sides * 6];
        int v = 0;
        for (int s = 0; s <= segments; s++) {
            double around = 2 * Math.PI * s / segments;
            float cx = (float) Math.cos(around);
            float cz = (float) Math.sin(around);
            for (int t = 0; t <= sides; t++) {
                double tube = 2 * Math.PI * t / sides;
                float out = (float) Math.cos(tube);
                float up = (float) Math.sin(tube);
                float reach = radius + wire * out;
                v = put(vertices, v, cx * reach, wire * up, cz * reach, cx * out, up, cz * out, s / (float) segments, t / (float) sides);
            }
        }
        int n = 0;
        for (int s = 0; s < segments; s++) {
            for (int t = 0; t < sides; t++) {
                short a = (short) (s * (sides + 1) + t);
                short b = (short) (a + sides + 1);
                indices[n++] = a;
                indices[n++] = b;
                indices[n++] = (short) (a + 1);
                indices[n++] = b;
                indices[n++] = (short) (b + 1);
                indices[n++] = (short) (a + 1);
            }
        }
        return new ArGl.Mesh(vertices, indices);
    }

    /**
     * A unit cloth in the XY plane (x and y from 0 to 1) facing +Z, finely
     * divided so it can wave; texture u runs along x (0 at the pole).
     */
    static ArGl.Mesh cloth(int columns, int rows) {
        float[] vertices = new float[(columns + 1) * (rows + 1) * 8];
        short[] indices = new short[columns * rows * 6];
        int v = 0;
        for (int r = 0; r <= rows; r++) {
            float y = r / (float) rows;
            for (int c = 0; c <= columns; c++) {
                float x = c / (float) columns;
                v = put(vertices, v, x, y, 0f, 0f, 0f, 1f, x, 1f - y);
            }
        }
        int n = 0;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                short a = (short) (r * (columns + 1) + c);
                short b = (short) (a + columns + 1);
                indices[n++] = a;
                indices[n++] = (short) (a + 1);
                indices[n++] = b;
                indices[n++] = (short) (a + 1);
                indices[n++] = (short) (b + 1);
                indices[n++] = b;
            }
        }
        return new ArGl.Mesh(vertices, indices);
    }

    private static int put(float[] into, int at, float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        into[at] = x;
        into[at + 1] = y;
        into[at + 2] = z;
        into[at + 3] = nx;
        into[at + 4] = ny;
        into[at + 5] = nz;
        into[at + 6] = u;
        into[at + 7] = v;
        return at + 8;
    }
}
