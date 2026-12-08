package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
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
    // "Text in video": the caption's middle as a share of the video's height. 68% unless the visitor
    // drags it; kept clear of the top bar and of the On This Site strip at the foot.
    static final float CAPTION_AT = 0.68f;
    static final float CAPTION_AT_MIN = 0.14f;
    static final float CAPTION_AT_MAX = 0.80f;
    static final long MAX_MS = 60_000;
    private static final long WORD_MS = 400;
    /** A minute's worth of words read aloud, with time to start and finish: 137, as on the page. */
    static final int MAX_WORDS = (int) ((MAX_MS - 5000) / WORD_MS);
    private static final int CAPTION_CHARS = 88;
    private static final Pattern SENTENCE = Pattern.compile("[^.!?]+[.!?]+|[^.!?]+$");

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
        if (!cleanLead.isEmpty()) texts.add(cleanLead);
        texts.addAll(split(cleanText, CAPTION_CHARS));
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

    /** Subtitle-sized lines: whole sentences where they fit, long ones cut into even parts. */
    static List<String> split(String text, int maxLength) {
        List<String> out = new ArrayList<>();
        String cleaned = clean(text);
        if (cleaned.isEmpty()) return out;
        List<String> sentences = new ArrayList<>();
        Matcher matcher = SENTENCE.matcher(cleaned);
        while (matcher.find()) sentences.add(matcher.group());
        if (sentences.isEmpty()) sentences.add(cleaned);
        String current = "";
        for (String sentence : sentences) {
            String value = sentence.trim();
            if (value.isEmpty()) continue;
            String next = current.isEmpty() ? value : current + " " + value;
            if (next.length() <= maxLength) {
                current = next;
                continue;
            }
            if (!current.isEmpty()) out.add(current);
            if (value.length() <= maxLength) {
                current = value;
                continue;
            }
            String[] parts = value.split("\\s+");
            double target = value.length() / Math.ceil(value.length() / (double) maxLength);
            String line = "";
            for (String word : parts) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && (candidate.length() > maxLength || line.length() >= target)) {
                    out.add(line);
                    line = word;
                } else {
                    line = candidate;
                }
            }
            current = line;
        }
        if (!current.isEmpty()) out.add(current);
        return out;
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
     * One caption as the video draws it: bold white words on a dark rounded panel, as wide as
     * it needs within the frame, transparent around it. The frame is videoWidth across.
     */
    static Bitmap captionBitmap(String line, int videoWidth) {
        float fontSize = Math.max(20f, videoWidth * 0.062f);
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(fontSize);
        paint.setShadowLayer(fontSize * 0.25f, 0f, fontSize * 0.07f, Color.argb(184, 0, 0, 0));
        int maxTextWidth = Math.max(1, Math.round(videoWidth - videoWidth * 0.133f));
        StaticLayout layout = StaticLayout.Builder.obtain(line, 0, line.length(), paint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .build();
        float widest = 0f;
        for (int i = 0; i < layout.getLineCount(); i++) widest = Math.max(widest, layout.getLineWidth(i));
        float pad = fontSize * 0.78f;
        int panelWidth = Math.round(Math.min(videoWidth - videoWidth * 0.1f, Math.max(widest, videoWidth * 0.42f) + fontSize * 1.6f));
        int panelHeight = Math.round(layout.getHeight() + pad);
        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, panelWidth), Math.max(1, panelHeight), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint panel = new Paint(Paint.ANTI_ALIAS_FLAG);
        panel.setColor(Color.argb(168, 5, 9, 7));
        float radius = videoWidth * 0.025f;
        canvas.drawRoundRect(new RectF(0, 0, panelWidth, panelHeight), radius, radius, panel);
        canvas.save();
        canvas.translate((panelWidth - maxTextWidth) / 2f, (panelHeight - layout.getHeight()) / 2f);
        layout.draw(canvas);
        canvas.restore();
        return bitmap;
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

    /** Camera-only videos: the caption drawn straight onto the frame, its middle at `at` of its height. */
    void drawCaption(Canvas canvas, int videoWidth, int videoHeight, long elapsedMs, float at) {
        int index = blockAt(elapsedMs);
        Bitmap caption = captionFor(index, videoWidth);
        float alpha = alphaAt(elapsedMs, index);
        if (caption == null || alpha <= 0f) return;
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        paint.setAlpha(Math.round(alpha * 255));
        canvas.drawBitmap(caption, (videoWidth - caption.getWidth()) / 2f, videoHeight * at - caption.getHeight() / 2f, paint);
    }
}
