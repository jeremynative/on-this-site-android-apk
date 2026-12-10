package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.media.Image;
import android.os.Build;

import com.google.mlkit.genai.common.FeatureStatus;
import com.google.mlkit.genai.imagedescription.ImageDescriber;
import com.google.mlkit.genai.imagedescription.ImageDescriberOptions;
import com.google.mlkit.genai.imagedescription.ImageDescription;
import com.google.mlkit.genai.imagedescription.ImageDescriptionRequest;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Recognizes what the camera is pointed at and names it in Algonquian
 * languages: a door (a house's, a car's) is sqôt in Mohegan and quont in
 * Natick; a turtle, a house, a beach and the rest of the Knowledgebase's
 * word lists have their Shinnecock and Poosepatuck words. The middle of the camera image is described on the device itself
 * (Gemini Nano through ML Kit's image description), so no picture leaves the
 * phone. It needs Android 8 and a phone with on-device AI (the Galaxy S25,
 * recent Pixels); elsewhere it stays off.
 */
final class ArObjects {
    /** A word for a thing, and the language it is in. */
    static final class Word {
        final String language;
        final String word;

        Word(String language, String word) {
            this.language = language;
            this.word = word;
        }
    }

    /**
     * A thing the camera can name: how a description mentions it, its words,
     * what its opened card says about where the words come from, and the
     * sources (the card's small print).
     */
    static final class Thing {
        final String key;
        final String english;
        final Pattern mention;
        final Word[] words;
        final String about;
        final String credit;

        Thing(String key, String english, String mention, String about, String credit, Word... words) {
            this.key = key;
            this.english = english;
            this.mention = Pattern.compile(mention, Pattern.CASE_INSENSITIVE);
            this.about = about;
            this.credit = credit;
            this.words = words;
        }

        /** "sqôt · quont" */
        String headline() {
            StringBuilder text = new StringBuilder();
            for (Word word : words) text.append(text.length() > 0 ? "  ·  " : "").append(word.word);
            return text.toString();
        }

        /** "sqôt (Mohegan) · quont (Natick)" */
        String wordsLine() {
            StringBuilder text = new StringBuilder();
            for (Word word : words) text.append(text.length() > 0 ? "  ·  " : "").append(word.word).append(" (").append(word.language).append(")");
            return text.toString();
        }

        /** "Door" */
        String title() {
            return english.substring(0, 1).toUpperCase(Locale.US) + english.substring(1);
        }

        /** The opened card's text: where the word comes from, then the languages' story. */
        String notes() {
            return about + "\n\n" + LANGUAGE_NOTES;
        }

        /** The opened card's small print. */
        String sources() {
            return credit + "; " + LANGUAGE_SOURCES;
        }
    }

    // What every opened label teaches about Long Island's languages. Drawn from On
    // This Site's "Algonquian Language" Knowledgebase article and its sources
    // (LANGUAGE_SOURCES); nothing here is new.
    static final String LANGUAGE_NOTES = "Long Island's languages\n"
        + "There was no single language across Long Island: eastern communities kept language ties with peoples across "
        + "Long Island Sound and southern New England, and much of western Long Island had close Munsee and Lenape ties.\n\n"
        + "What happened to Long Island's languages?\n"
        + "Colonialism, schooling, land loss and pressure to use English interrupted everyday fluency. Surviving word lists "
        + "and family memories remain important records, and language reclamation treats dormancy as a condition that can "
        + "change, not as disappearance.\n\n"
        + "Learn the languages\n"
        + "Stony Brook University's Algonquian Language Revitalization Project works with Montaukett, Shinnecock and "
        + "Unkechaug community members and leaders. The university offers language courses, and opened an Algonquian "
        + "library in 2023 for teaching, research, dictionaries, grammars and community learning.";

    static final String LANGUAGE_SOURCES = "On This Site, \"Algonquian Language\"; John A. Strong, The Montaukett Indians of "
        + "Eastern Long Island (2001), pp. 28-32, 159-160; Gaynell Stone, The Shinnecock Indians: A Culture History (1983), "
        + "pp. 314, 338, 351";

    // The word lists the Knowledgebase article gives, and how a word from each is introduced.
    private static final String SHINNECOCK_POOSEPATUCK = "Shinnecock and Poosepatuck";
    static final String HARRINGTON_ABOUT = "About this word\n"
        + "It is from M. R. Harrington's 1903 Shinnecock notes, reprinted in Bonvillain and Stone, Languages and Lore of the "
        + "Long Island Indians (p. 22): a short Poosepatuck and Shinnecock word list. Lists like it are useful for "
        + "environmental education, but they are not a complete dictionary.";
    static final String HARRINGTON_CREDIT = "M. R. Harrington (1903), in Bonvillain and Stone, Languages and Lore "
        + "of the Long Island Indians, p. 22";
    static final String ELDERS_ABOUT = "About this word\n"
        + "It is recorded in Natural Resources Identified by Shinnecock Elders (Shinnecock Environmental Department, 2014).";
    static String eldersCredit(int page) {
        return "Shinnecock Environmental Department, Natural Resources Identified by Shinnecock Elders, April 4, 2014, PDF p. " + page;
    }

    static final Thing[] THINGS = {
        // A house's front door, a car door, a doorway, a doorknob or frame, an entrance;
        // and the side of a car (its doors), which a description may name only as the car.
        new Thing("door", "door",
            "\\bdoor(s|way|ways|knob|knobs|frame|frames|step|steps)?\\b|\\b(entrance|entranceway|entryway)\\b"
                + "|\\b(car|truck|van|suv|vehicle)\\b[^.]*\\b(side|handle|handles)\\b",
            "About these words\n"
                + "Mohegan and Natick are Southern New England Algonquian languages, related to the languages once spoken "
                + "across Long Island. Long Island's own languages were never documented completely; language reclamation, "
                + "including Unkechaug and Shinnecock efforts, uses surviving word lists, related Eastern Algonquian languages "
                + "and community teaching.",
            "Mohegan and Natick words for door",
            new Word("Mohegan", "sqôt"), new Word("Natick", "quont")),
        new Thing("turtle", "turtle", "\\b(turtle|turtles|tortoise|tortoises|terrapin|terrapins)\\b",
            HARRINGTON_ABOUT + " Shinnecock Elders recorded it too, as Matcik: turtles as a group, not only box turtles.",
            HARRINGTON_CREDIT + "; " + eldersCredit(9),
            new Word(SHINNECOCK_POOSEPATUCK, "matcík")),
        new Thing("snake", "snake", "\\b(snake|snakes|serpent|serpents)\\b",
            HARRINGTON_ABOUT + " Shinnecock Elders recorded it too, as Skuk: snakes as a group.",
            HARRINGTON_CREDIT + "; " + eldersCredit(10),
            new Word(SHINNECOCK_POOSEPATUCK, "skúk")),
        new Thing("deer", "deer", "\\b(deer|fawn|fawns)\\b",
            ELDERS_ABOUT, eldersCredit(9),
            new Word("Shinnecock", "Autuk")),
        new Thing("raccoon", "raccoon", "\\b(raccoon|raccoons)\\b",
            ELDERS_ABOUT + " Its original question mark makes this a tentative form.", eldersCredit(11),
            new Word("Shinnecock", "Ahrahoon?")),
        new Thing("oysters", "oysters", "\\b(oyster|oysters)\\b",
            ELDERS_ABOUT, eldersCredit(4),
            new Word("Shinnecock", "Chunckoo")),
        new Thing("shellfish", "shellfish", "\\b(shellfish|shell fish|clam|clams|mussel|mussels|scallop|scallops|quahog|quahogs|whelk|whelks|seashell|seashells)\\b",
            HARRINGTON_ABOUT, HARRINGTON_CREDIT,
            new Word(SHINNECOCK_POOSEPATUCK, "sétcawa")),
        new Thing("beach", "sea beach", "\\b(beach|beaches|seashore|shore|shoreline|seaside)\\b",
            HARRINGTON_ABOUT, HARRINGTON_CREDIT,
            new Word(SHINNECOCK_POOSEPATUCK, "síwã a")),
        new Thing("rain", "rain", "\\b(rain|raining|rainy|rainfall|raindrops)\\b",
            HARRINGTON_ABOUT, HARRINGTON_CREDIT,
            new Word(SHINNECOCK_POOSEPATUCK, "kémio")),
        new Thing("house", "house", "\\b(house|houses|home|homes|cottage|cottages|cabin|cabins)\\b",
            HARRINGTON_ABOUT, HARRINGTON_CREDIT,
            new Word(SHINNECOCK_POOSEPATUCK, "wíkam")),
        new Thing("corn-mush", "corn mush", "\\b(corn mush|mush|porridge|grits|polenta|cornmeal)\\b",
            HARRINGTON_ABOUT, HARRINGTON_CREDIT,
            new Word(SHINNECOCK_POOSEPATUCK, "suppán")),
        // No word for woman: the list's form is too close to a derogatory term, and
        // Jeremy asked that it never be shown (2026-11-29).
        // A related-language comparison the article gives (the Whale's Fin entry), not a
        // documented local Shinnecock word.
        new Thing("whale", "whale", "\\b(whale|whales)\\b",
            "About this word\n"
                + "Potab is a Natick dictionary form, a related-language comparison rather than a documented local "
                + "Shinnecock word. On This Site's Whale's Fin entry discusses it, with wapwekan (fish fin).",
            "Natick dictionary forms, in On This Site, \"Whale's Fin\"",
            new Word("Natick", "potab")),
        new Thing("child", "child", "\\b(child|children|kid|kids|toddler|toddlers)\\b",
            HARRINGTON_ABOUT + " Some words in such lists may reflect borrowing or later language contact.", HARRINGTON_CREDIT,
            new Word(SHINNECOCK_POOSEPATUCK, "papús")),
    };

    /**
     * The thing a description names first (the picture's subject usually comes
     * first: "a turtle on a beach" is the turtle), or null.
     */
    static Thing thingIn(String description) {
        if (description == null) return null;
        Thing first = null;
        int firstAt = Integer.MAX_VALUE;
        for (Thing thing : THINGS) {
            java.util.regex.Matcher match = thing.mention.matcher(description);
            if (match.find() && match.start() < firstAt) {
                first = thing;
                firstAt = match.start();
            }
        }
        return first;
    }

    // A description of a picture of something (a painting of the sea on a sign, a poster of a
    // whale, a door on a screen) is not the thing itself.
    private static final Pattern PICTURE = Pattern.compile(
        "\\b(picture|pictures|painting|paintings|poster|posters|photo|photos|photograph|photographs|print|prints|drawing|drawings|"
            + "illustration|illustrations|artwork|mural|murals|sign|signs|signboard|logo|logos|emblem|emblems|seal|crest|badge|sticker|"
            + "stickers|label|screen(?!\\s*doors?)|screens|television|tv|monitor|display|book|books|magazine|map|maps|calendar|cartoon)\\b",
        Pattern.CASE_INSENSITIVE);
    // Before "door", words that make it something else (a cabinet door) or make the door a
    // passing mention of a bigger subject (a wall with a door, a window by a door): upright
    // rectangles a description may call a door.
    private static final Pattern NOT_A_DOOR = Pattern.compile(
        "\\b(cabinet|cabinets|cupboard|cupboards|closet|closets|wardrobe|wardrobes|refrigerator|fridge|freezer|locker|lockers|"
            + "shower|oven|microwave|dishwasher|bookcase|bookshelf|shelf|shelves|window|windows|mirror|mirrors|wall|walls|"
            + "hallway|corridor|room|elevator|appliance|machine|box|boxes|crate|furniture)\\b",
        Pattern.CASE_INSENSITIVE);

    // How the describer opens on the camera's own picture, before its subject (S25, December
    // 2026): "This is a photograph of a white interior door", "This image shows a room with",
    // "A close-up view of a white interior door". The camera's picture is a photograph; these
    // words are not the subject's, so they are taken off first (a picture in the picture, "This
    // is a photograph of a painting of the sea", still reads as a painting).
    private static final Pattern FRAMING = Pattern.compile(
        "^(?:(?:this|the|it)\\s+(?:is|shows|depicts|features|captures)\\s+)?"
            + "(?:(?:this|the)\\s+)?(?:(?:an?|the)\\s+)?"
            + "(?:(?:close|closer)[-\\s]?up\\s+|wide\\s+|interior\\s+|indoor\\s+|outdoor\\s+|exterior\\s+|low[-\\s]angle\\s+|high[-\\s]angle\\s+|"
            + "eye[-\\s]level\\s+|blurry\\s+|blurred\\s+|dark\\s+|dimly\\s+lit\\s+|grainy\\s+|cropped\\s+|candid\\s+|color\\s+|colour\\s+)*"
            + "(?:photograph|photo|picture|image|shot|view|snapshot|scene)\\s*"
            + "(?:(?:shows|depicts|features|captures|displays|contains|presents|of|showing|depicting|featuring|capturing|displaying|"
            + "containing|taken\\s+of)\\s+)?",
        Pattern.CASE_INSENSITIVE);

    /** The description's first sentence without the describer's framing words ("This is a photograph of"). */
    static String withoutFraming(String first) {
        String trimmed = first.trim();
        java.util.regex.Matcher framing = FRAMING.matcher(trimmed);
        if (framing.lookingAt() && framing.end() > 0) {
            String rest = trimmed.substring(framing.end()).trim();
            if (!rest.isEmpty()) return rest;
        }
        return trimmed;
    }

    /**
     * What a whole description is of, strictly: the thing it names as its subject (named in
     * its first sentence's opening words: "A white wooden door with a brass knob"), not one in
     * passing ("a hallway leading to a door") or in a picture ("a painting of the sea"); a door
     * only when nothing before it makes it a cabinet's, a closet's, or part of a wall or window.
     * Null when it is none of the Knowledgebase's things.
     */
    static Thing judge(String description) {
        if (description == null) return null;
        String first = description.trim();
        int stop = first.indexOf('.');
        if (stop > 0) first = first.substring(0, stop);
        first = withoutFraming(first);
        if (PICTURE.matcher(first).find()) return null;
        Thing thing = thingIn(first);
        if (thing == null) return null;
        java.util.regex.Matcher match = thing.mention.matcher(first);
        if (!match.find()) return null;
        String before = first.substring(0, match.start()).trim();
        int words = before.isEmpty() ? 0 : before.split("\\s+").length;
        boolean door = "door".equals(thing.key);
        if (words > (door ? 5 : 7)) return null;
        if (door && NOT_A_DOOR.matcher(before).find()) return null;
        return thing;
    }

    interface Result {
        /** Called on the recognizer's own thread, once the whole description is in; thing is null when nothing known is its subject (judge). */
        void described(String description, Thing thing);
    }

    private final ImageDescriber describer;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean available;
    private volatile boolean busy;
    private volatile boolean closed;

    /** The recognizer, or null on a phone that can't run it. */
    static ArObjects create(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null;
        try {
            return new ArObjects(context.getApplicationContext());
        } catch (Throwable error) {
            android.util.Log.i("OnThisSiteAR", "On-device recognition unavailable: " + error);
            return null;
        }
    }

    private ArObjects(Context context) {
        describer = ImageDescription.getClient(ImageDescriberOptions.builder(context).build());
        worker.execute(() -> {
            try {
                int status = describer.checkFeatureStatus().get();
                // A downloadable model fetches itself with the first description.
                available = status == FeatureStatus.AVAILABLE || status == FeatureStatus.DOWNLOADABLE || status == FeatureStatus.DOWNLOADING;
                android.util.Log.i("OnThisSiteAR", "On-device recognition status " + status);
            } catch (Throwable error) {
                android.util.Log.i("OnThisSiteAR", "On-device recognition unavailable: " + error);
            }
        });
    }

    /** Whether it can look at a new picture now. */
    boolean ready() {
        return available && !busy && !closed;
    }

    boolean available() {
        return available && !closed;
    }

    /** Describes a whole picture in the background (QA: a saved photo of a door). */
    void describe(Bitmap picture, Result result) {
        if (!ready() || picture == null) return;
        busy = true;
        worker.execute(() -> finish(describeNow(picture), result));
    }

    /**
     * Describes the middle of a camera image (its NV21 bytes, copied while the
     * frame was current) in the background: cropped, turned upright and
     * described on the recognizer's thread.
     */
    void describeCenter(byte[] nv21, int width, int height, int rotationDegrees, Result result) {
        if (!ready() || nv21 == null) return;
        busy = true;
        worker.execute(() -> {
            Bitmap picture = null;
            StringBuilder text = new StringBuilder();
            try {
                // Most of the view (80% of its short side): a door is big, and a tight crop
                // of its panel alone may not read as a door. The whole description is waited
                // for, so what it is of (not just a word in it) decides.
                picture = centerOf(nv21, width, height, rotationDegrees, 0.8f);
                describer.runInference(ImageDescriptionRequest.builder(picture).build(), text::append).get();
            } catch (Throwable error) {
                android.util.Log.w("OnThisSiteAR", "On-device recognition failed: " + error);
            } finally {
                if (picture != null) picture.recycle();
            }
            busy = false;
            String description = text.toString();
            Thing thing = judge(description);
            android.util.Log.i("OnThisSiteAR", "Seen: " + (description.length() > 200 ? description.substring(0, 200) + "..." : description)
                + " -> " + (thing == null ? "nothing" : thing.key));
            if (!closed) result.described(description, thing);
        });
    }

    private String describeNow(Bitmap picture) {
        try {
            return describer.runInference(ImageDescriptionRequest.builder(picture).build()).get().getDescription();
        } catch (Throwable error) {
            android.util.Log.w("OnThisSiteAR", "On-device recognition failed: " + error);
            return null;
        }
    }

    private void finish(String description, Result result) {
        busy = false;
        if (!closed) result.described(description, judge(description));
    }

    void close() {
        closed = true;
        worker.execute(() -> {
            try {
                describer.close();
            } catch (Throwable ignored) {
                // Already gone with the activity.
            }
        });
        worker.shutdown();
    }

    /**
     * The middle of a camera image (a square, `share` of its short side), turned
     * upright for the screen: what the visitor is pointing the phone at.
     */
    static Bitmap centerOf(byte[] nv21, int width, int height, int rotationDegrees, float share) {
        int side = Math.round(Math.min(width, height) * share) & ~1;
        int left = ((width - side) / 2) & ~1;
        int top = ((height - side) / 2) & ~1;
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        new YuvImage(nv21, ImageFormat.NV21, width, height, null).compressToJpeg(new Rect(left, top, left + side, top + side), 88, jpeg);
        byte[] bytes = jpeg.toByteArray();
        Bitmap square = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (square == null || rotationDegrees % 360 == 0) return square;
        Matrix turn = new Matrix();
        turn.postRotate(rotationDegrees);
        Bitmap upright = Bitmap.createBitmap(square, 0, 0, square.getWidth(), square.getHeight(), turn, true);
        if (upright != square) square.recycle();
        return upright;
    }

    /** A YUV_420_888 camera image as NV21 bytes (Y, then V and U interleaved), whatever its strides. */
    static byte[] nv21(Image image) {
        int width = image.getWidth();
        int height = image.getHeight();
        Image.Plane[] planes = image.getPlanes();
        byte[] out = new byte[width * height * 3 / 2];
        ByteBuffer y = planes[0].getBuffer();
        int yRow = planes[0].getRowStride();
        int index = 0;
        for (int row = 0; row < height; row++) {
            y.position(row * yRow);
            y.get(out, index, width);
            index += width;
        }
        ByteBuffer u = planes[1].getBuffer();
        ByteBuffer v = planes[2].getBuffer();
        int uRow = planes[1].getRowStride();
        int uPixel = planes[1].getPixelStride();
        int vRow = planes[2].getRowStride();
        int vPixel = planes[2].getPixelStride();
        for (int row = 0; row < height / 2; row++) {
            for (int col = 0; col < width / 2; col++) {
                out[index++] = v.get(row * vRow + col * vPixel);
                out[index++] = u.get(row * uRow + col * uPixel);
            }
        }
        return out;
    }
}
