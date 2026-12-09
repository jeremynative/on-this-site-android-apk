package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A place's story in an AR video: the same words as the page's AR story (scene.story, built by
 * the page from the place's live article, with no references or citations). Two ways to use it:
 * "Read aloud" shows the whole text on screen to read from (never in the video), and "Text in
 * video" writes timed captions into the video, so the story reads when it is shared with the
 * sound off. Paced as on the page: 0.4 s a word, each caption at least 2.6 s, all within a
 * minute. A story video is at most a minute, so the words are at most a minute's worth read
 * aloud (MAX_WORDS, whole sentences). Every story video ends its frame with "On This Site"
 * and nativelongisland.com.
 */
final class ArStoryTrack {
    static final int MODE_OFF = 0;
    static final int MODE_READ = 1;
    static final int MODE_TEXT = 2;
    // "Text in video": where the caption's last line ends, as a share of the video's height. Low and
    // centred like a film's subtitles, just above "On This Site" at the foot (86%), unless the
    // visitor drags it higher. Longer captions grow upwards from there.
    static final float CAPTION_FOOT = 0.86f;
    static final float CAPTION_FOOT_MIN = 0.30f;
    static final float CAPTION_FOOT_MAX = 0.86f;
    static final long MAX_MS = 60_000;
    private static final long WORD_MS = 400;
    /** A minute's worth of words read aloud, with time to start and finish: 137, as on the page. */
    static final int MAX_WORDS = (int) ((MAX_MS - 5000) / WORD_MS);
    // Subtitle words are 5.4% of the video's width (about 30 letters a line across a portrait
    // video), and each subtitle fills two lines.
    static final float CAPTION_SIZE = 0.054f;
    static final int CAPTION_LINES = 2;
    // Subtitles are drawn 92% of the width across; they are measured at 90%, so a subtitle
    // measured as two lines never wraps to a third.
    static final float CAPTION_WIDTH = 0.92f;
    private static final float CAPTION_MEASURE_WIDTH = 0.90f;
    private static final Pattern SENTENCE = Pattern.compile("[^.!?]+[.!?]+|[^.!?]+$");
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?][\"'”’)\\]]*$");
    private static final Pattern CLAUSE_END = Pattern.compile("([,;:]|—|–)[\"'”’)\\]]*$|^[—–-]$");
    // Small words a subtitle should not end on (they go to the next one with the words they lead into).
    private static final Pattern LEADING_WORD = Pattern.compile("(?i)a|an|the|and|or|but|nor|of|on|in|to|at|by|for|with|from|as|into|than|its|their|his|her|our|your|my|this|that");
    private static final Pattern ABBREVIATION = Pattern.compile("^(St|Rev|Mr|Mrs|Ms|Dr|Jr|Sr|ca|c|Mt|Ft|No|vs|p|pp)\\.$", Pattern.CASE_INSENSITIVE);

    static final class Block {
        final String text;
        final long start;
        final long end;

        Block(String text, long start, long end) {
            this.text = text;
            this.start = start;
            this.end = end;
        }
    }

    final String title;
    final String slug;
    final String lead;
    final String text;
    final List<Block> blocks;
    // The caption drawn last (by whichever thread draws the video), kept for the next frames.
    private int drawnIndex = -1;
    private Bitmap drawn;

    private ArStoryTrack(String title, String slug, String lead, String text, List<Block> blocks) {
        this.title = title;
        this.slug = slug;
        this.lead = lead;
        this.text = text;
        this.blocks = blocks;
    }

    /** The scene's story, or null when it has no words. */
    static ArStoryTrack from(String title, String slug, String lead, String text) {
        String cleanLead = clean(lead);
        String cleanText = withinWords(clean(text), MAX_WORDS - words(cleanLead));
        if (cleanText.isEmpty()) return null;
        List<String> texts = new ArrayList<>();
        // The "I am on ..." line is its own subtitle (two if it is longer than two lines).
        texts.addAll(captionBlocks(cleanLead));
        texts.addAll(captionBlocks(cleanText));
        List<Block> blocks = new ArrayList<>();
        long start = 600;
        for (String line : texts) {
            long length = Math.max(2600, words(line) * WORD_MS + 700);
            blocks.add(new Block(line, start, start + length));
            start += length;
        }
        float fit = (MAX_MS - 2000) / (float) start;
        if (fit < 1f) {
            List<Block> fitted = new ArrayList<>();
            for (Block block : blocks) fitted.add(new Block(block.text, Math.round(block.start * fit), Math.round(block.end * fit)));
            blocks = fitted;
        }
        return new ArStoryTrack(clean(title), slug == null ? "" : slug.trim(), cleanLead, cleanText,
            Collections.unmodifiableList(blocks));
    }

    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }

    /** The text cut after its last whole sentence within this many words (the first sentence is always kept). */
    static String withinWords(String text, int maxWords) {
        if (words(text) <= maxWords) return text;
        StringBuilder kept = new StringBuilder();
        int count = 0;
        Matcher matcher = SENTENCE.matcher(text);
        while (matcher.find()) {
            String sentence = matcher.group().trim();
            int length = words(sentence);
            if (sentence.isEmpty()) continue;
            if (kept.length() > 0 && count + length > maxWords) break;
            if (kept.length() > 0) kept.append(' ');
            kept.append(sentence);
            count += length;
        }
        return kept.toString();
    }

    private static int words(String value) {
        String trimmed = clean(value);
        return trimmed.isEmpty() ? 0 : trimmed.split(" ").length;
    }

    /**
     * Subtitles that each fill two lines at the video's caption size: words are added while they
     * still fit in two lines. A full subtitle ends after a sentence when one ends in its last
     * third, else after a comma, semicolon, colon or dash in its last fifth, else at its last
     * word (not a small word such as "and" or "the"), so few subtitles open on a sentence's
     * last words. Lines are measured at the caption's
     * size for its width, which is the same for any video or screen width.
     */
    static List<String> captionBlocks(String text) {
        List<String> out = new ArrayList<>();
        String cleaned = clean(text);
        if (cleaned.isEmpty()) return out;
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(100f);
        int width = Math.round(100f * CAPTION_MEASURE_WIDTH / CAPTION_SIZE);
        List<String> current = new ArrayList<>();
        for (String word : cleaned.split(" ")) {
            current.add(word);
            if (current.size() == 1 || lineCount(String.join(" ", current), paint, width) <= CAPTION_LINES) continue;
            current.remove(current.size() - 1);
            int cut = breakAt(current, word);
            out.add(String.join(" ", current.subList(0, cut)));
            current = new ArrayList<>(current.subList(cut, current.size()));
            current.add(word);
        }
        if (!current.isEmpty()) out.add(String.join(" ", current));
        return out;
    }

    private static int lineCount(String text, TextPaint paint, int width) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
            .setIncludePad(false)
            .build()
            .getLineCount();
    }

    /**
     * How many of a full subtitle's words to keep: up to a sentence's end in its last third, or a
     * clause's in its last fifth, else all but the start of a name that goes on in the next
     * word and a trailing "and", "of", "the" and the like.
     */
    private static int breakAt(List<String> words, String next) {
        int total = String.join(" ", words).length();
        int tail = 0;
        int clause = -1;
        for (int i = words.size() - 1; i > 0; i--) {
            tail += words.get(i).length() + 1;
            if (tail > total / 3f) break;
            String last = words.get(i - 1);
            if (SENTENCE_END.matcher(last).find() && !ABBREVIATION.matcher(last).matches()) return i;
            if (clause < 0 && tail <= total / 5f && CLAUSE_END.matcher(last).find()) clause = i;
        }
        if (clause > 0) return clause;
        int keep = words.size();
        // A name is not split between subtitles: "the Shinnecock Indian | Reservation" goes on whole.
        if (capitalized(next)) {
            while (keep > 3 && keep > words.size() - 3 && capitalized(words.get(keep - 1))
                && !SENTENCE_END.matcher(words.get(keep - 1)).find() && !CLAUSE_END.matcher(words.get(keep - 1)).find()) keep--;
        }
        int named = keep;
        while (keep > 3 && keep > named - 2 && LEADING_WORD.matcher(words.get(keep - 1)).matches()) keep--;
        return keep;
    }

    private static boolean capitalized(String word) {
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isLetter(c)) return Character.isUpperCase(c);
            if (Character.isDigit(c)) return false;
        }
        return false;
    }

    /** "Read aloud": the whole story, as it is read. */
    String prompterText() {
        return lead.isEmpty() ? text : lead + " " + text;
    }

    /** How long the read-aloud words take to scroll by: 2 s to start, then 0.4 s a word. */
    long prompterDurationMs() {
        return Math.min(MAX_MS, 2000 + words(prompterText()) * WORD_MS);
    }

    /** The caption on screen at this time into the video, or -1 between and after them. */
    int blockAt(long elapsedMs) {
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            if (elapsedMs >= block.start && elapsedMs < block.end) return i;
        }
        return -1;
    }

    /** A caption fades in over its first eighth and out over its last tenth, as on the page. */
    float alphaAt(long elapsedMs, int index) {
        if (index < 0 || index >= blocks.size()) return 0f;
        Block block = blocks.get(index);
        float progress = (elapsedMs - block.start) / (float) Math.max(1, block.end - block.start);
        return Math.max(0f, Math.min(1f, Math.min(progress / 0.12f, (1f - progress) / 0.1f)));
    }

    /**
     * One caption as the video draws it: bold white subtitle words with a thin dark outline and no
     * panel behind them, centred in a band as wide as the frame (videoWidth across), transparent
     * around them. The words end captionMargin(videoWidth) above the bitmap's foot.
     */
    static Bitmap captionBitmap(String line, int videoWidth) {
        float fontSize = Math.max(16f, videoWidth * CAPTION_SIZE);
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(fontSize);
        int textWidth = Math.max(1, Math.round(videoWidth * CAPTION_WIDTH));
        StaticLayout layout = StaticLayout.Builder.obtain(line, 0, line.length(), paint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.06f)
            .setIncludePad(false)
            .build();
        int margin = captionMargin(videoWidth);
        Bitmap bitmap = Bitmap.createBitmap(textWidth + margin * 2, Math.max(1, layout.getHeight() + margin * 2), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(margin, margin);
        drawOutlined(canvas, layout, paint, outlineWidth(fontSize), Color.WHITE);
        return bitmap;
    }

    /** The clear edge round a caption's words in its bitmap (room for the outline and its shade). */
    static int captionMargin(int videoWidth) {
        return Math.max(4, Math.round(videoWidth * 0.012f));
    }

    /** A slight outline for subtitle words of this size: about a twentieth of the size outside each letter. */
    static float outlineWidth(float fontSize) {
        return Math.max(2f, fontSize * 0.11f);
    }

    /**
     * Words drawn as subtitles: a dark outline (with a little soft shade under it) first, then the
     * letters in their colour over it. The layout must have been built with this paint.
     */
    static void drawOutlined(Canvas canvas, Layout layout, TextPaint paint, float outline, int color) {
        Paint.Style style = paint.getStyle();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(outline);
        paint.setColor(Color.argb(230, 0, 0, 0));
        paint.setShadowLayer(outline * 1.1f, 0f, outline * 0.35f, Color.argb(130, 0, 0, 0));
        layout.draw(canvas);
        paint.clearShadowLayer();
        paint.setStyle(style);
        paint.setColor(color);
        layout.draw(canvas);
    }

    /**
     * The bottom of every story video: a soft shade, "On This Site" and, under it,
     * nativelongisland.com, centred (as on the page's AR story). As wide as the video and
     * 22% of its height.
     */
    static Bitmap brandStrip(int videoWidth, int videoHeight) {
        int height = Math.max(1, Math.round(videoHeight * 0.22f));
        Bitmap strip = Bitmap.createBitmap(videoWidth, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(strip);
        Paint shade = new Paint();
        shade.setShader(new LinearGradient(0, 0, 0, height, Color.argb(0, 0, 0, 0), Color.argb(148, 0, 0, 0), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, videoWidth, height, shade);
        float bottom = height - videoHeight * 0.05f;
        float nameSize = videoWidth * 0.058f;
        float siteSize = videoWidth * 0.04f;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(videoWidth * 0.011f, 0f, videoWidth * 0.003f, Color.argb(178, 0, 0, 0));
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(nameSize);
        canvas.drawText("On This Site", videoWidth / 2f, bottom - siteSize * 1.45f, paint);
        paint.setColor(Color.argb(235, 255, 255, 255));
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(siteSize);
        canvas.drawText("nativelongisland.com", videoWidth / 2f, bottom, paint);
        return strip;
    }

    /**
     * The caption for this time into the video, drawn on its first use and kept while it
     * shows (null between captions). Called by the thread drawing the video.
     */
    synchronized Bitmap captionFor(int index, int videoWidth) {
        if (index < 0 || index >= blocks.size()) return null;
        if (index != drawnIndex || drawn == null) {
            drawn = captionBitmap(blocks.get(index).text, videoWidth);
            drawnIndex = index;
        }
        return drawn;
    }

    /** Camera-only videos: the caption drawn straight onto the frame, its words ending at `foot` of its height. */
    void drawCaption(Canvas canvas, int videoWidth, int videoHeight, long elapsedMs, float foot) {
        int index = blockAt(elapsedMs);
        Bitmap caption = captionFor(index, videoWidth);
        float alpha = alphaAt(elapsedMs, index);
        if (caption == null || alpha <= 0f) return;
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setAlpha(Math.round(alpha * 255));
        float top = videoHeight * foot - caption.getHeight() + captionMargin(videoWidth);
        canvas.drawBitmap(caption, (videoWidth - caption.getWidth()) / 2f, top, paint);
    }
}
