package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/**
 * The Story helper's little picture of a choice: two phones side by side, "On your screen" and
 * "In your video", playing the place's own first words.
 * - Text in video: subtitles low on both (on screen just above the story's choices, in the video just
 *   above "On This Site").
 * - Read aloud: a three-line strip near the top of the screen, scrolling, to read from; the video
 *   has no words, only a voice.
 */
final class ArStoryPreview extends View {
    private static final long LINE_MS = 2400;
    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fade = new Paint();
    private final TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint label = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final List<String> lines = new ArrayList<>();
    private final List<StaticLayout> lineLayouts = new ArrayList<>();
    private String scrollText = "";
    private StaticLayout scrollLayout;
    private float layoutFrameWidth;
    private int mode = ArStoryTrack.MODE_TEXT;
    private long shownAt = SystemClock.uptimeMillis();

    ArStoryPreview(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        words.setColor(Color.WHITE);
        words.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        label.setColor(Color.rgb(200, 214, 205));
        label.setTextAlign(Paint.Align.CENTER);
        label.setTextSize(11.5f * context.getResources().getDisplayMetrics().scaledDensity);
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        setContentDescription("A preview of the choice");
    }

    /** Plays this choice with the story's first words, from the start. */
    void show(int mode, ArStoryTrack story) {
        this.mode = mode;
        lines.clear();
        if (story != null) {
            for (ArStoryTrack.Block block : story.blocks) {
                lines.add(block.text);
                if (lines.size() == 4) break;
            }
            String read = ArStoryTrack.withinWords(story.prompterText(), 60);
            scrollText = read;
        }
        if (lines.isEmpty()) lines.add("The story of this place, as subtitles.");
        if (scrollText.isEmpty()) scrollText = lines.get(0);
        lineLayouts.clear();
        scrollLayout = null;
        shownAt = SystemClock.uptimeMillis();
        setContentDescription(mode == ArStoryTrack.MODE_READ
            ? "Preview: the words scroll on your screen to read aloud; the video has your voice and no words"
            : "Preview: the story as subtitles low in your video");
        invalidate();
    }

    private float frameWidth(int width) {
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        return Math.min(Math.min(dp(106), (width - dp(18)) / 2f), screenHeight * 0.24f * 9f / 16f);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        float frame = frameWidth(width);
        setMeasuredDimension(width, Math.round(frame * 16f / 9f + dp(24)));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float fw = frameWidth(getWidth());
        float fh = fw * 16f / 9f;
        float gap = Math.min(dp(18), getWidth() - fw * 2f);
        float left = (getWidth() - fw * 2f - gap) / 2f;
        if (fw != layoutFrameWidth) {
            layoutFrameWidth = fw;
            lineLayouts.clear();
            scrollLayout = null;
        }
        long t = SystemClock.uptimeMillis() - shownAt;
        drawFrame(canvas, left, 0f, fw, fh, false, t);
        drawFrame(canvas, left + fw + gap, 0f, fw, fh, true, t);
        float labelY = fh + dp(17);
        canvas.drawText("On your screen", left + fw / 2f, labelY, label);
        canvas.drawText("In your video", left + fw * 1.5f + gap, labelY, label);
        if (isShown()) postInvalidateOnAnimation();
    }

    private void drawFrame(Canvas canvas, float x, float y, float fw, float fh, boolean video, long t) {
        float radius = fw * 0.09f;
        canvas.save();
        canvas.translate(x, y);
        clip.reset();
        box.set(0, 0, fw, fh);
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        drawScene(canvas, fw, fh);
        if (video) {
            // The recording mark, and the video's foot: a soft shade, On This Site, the address.
            boolean on = (t / 600) % 2 == 0;
            fill.setShader(null);
            fill.setColor(Color.rgb(226, 52, 52));
            if (on) canvas.drawCircle(fw * 0.11f, fh * 0.055f, fw * 0.03f, fill);
            label.setTextAlign(Paint.Align.LEFT);
            float labelSize = label.getTextSize();
            label.setTextSize(fw * 0.07f);
            label.setColor(Color.WHITE);
            canvas.drawText("REC", fw * 0.17f, fh * 0.055f + fw * 0.025f, label);
            fill.setShader(new LinearGradient(0, fh * 0.78f, 0, fh, Color.argb(0, 0, 0, 0), Color.argb(148, 0, 0, 0), Shader.TileMode.CLAMP));
            canvas.drawRect(0, fh * 0.78f, fw, fh, fill);
            fill.setShader(null);
            label.setTextAlign(Paint.Align.CENTER);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setTextSize(fw * 0.075f);
            canvas.drawText("On This Site", fw / 2f, fh * 0.915f, label);
            label.setTypeface(Typeface.DEFAULT);
            label.setTextSize(fw * 0.052f);
            canvas.drawText("nativelongisland.com", fw / 2f, fh * 0.955f, label);
            label.setTextSize(labelSize);
            label.setColor(Color.rgb(200, 214, 205));
        } else {
            drawControls(canvas, fw, fh);
        }
        if (mode == ArStoryTrack.MODE_READ) {
            if (video) drawVoice(canvas, fw, fh, t);
            else drawScrolling(canvas, fw, fh, t);
        } else {
            // Subtitles: in the video just above On This Site; on screen just above the controls.
            drawCaption(canvas, fw, video ? fh * 0.86f : fh * 0.725f, t);
        }
        canvas.restore();
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(dp(1.2f));
        fill.setColor(Color.argb(110, 255, 255, 255));
        box.set(x, y, x + fw, y + fh);
        canvas.drawRoundRect(box, radius, radius, fill);
        fill.setStyle(Paint.Style.FILL);
    }

    /** A plain landscape: sky, the sun, hills and the near ground. */
    private void drawScene(Canvas canvas, float fw, float fh) {
        fill.setShader(new LinearGradient(0, 0, 0, fh * 0.62f, Color.rgb(78, 118, 152), Color.rgb(196, 204, 196), Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, fw, fh, fill);
        fill.setShader(null);
        fill.setColor(Color.argb(200, 242, 196, 70));
        canvas.drawCircle(fw * 0.74f, fh * 0.34f, fw * 0.06f, fill);
        fill.setColor(Color.rgb(74, 102, 80));
        Path hills = new Path();
        hills.moveTo(0, fh * 0.62f);
        hills.quadTo(fw * 0.25f, fh * 0.55f, fw * 0.5f, fh * 0.61f);
        hills.quadTo(fw * 0.78f, fh * 0.66f, fw, fh * 0.58f);
        hills.lineTo(fw, fh);
        hills.lineTo(0, fh);
        hills.close();
        canvas.drawPath(hills, fill);
        fill.setColor(Color.rgb(40, 58, 44));
        Path ground = new Path();
        ground.moveTo(0, fh * 0.7f);
        ground.quadTo(fw * 0.55f, fh * 0.66f, fw, fh * 0.72f);
        ground.lineTo(fw, fh);
        ground.lineTo(0, fh);
        ground.close();
        canvas.drawPath(ground, fill);
    }

    /** The screen's controls, small: the story's two choices, the cameras (Video in use) and the record button. */
    private void drawControls(Canvas canvas, float fw, float fh) {
        boolean read = mode == ArStoryTrack.MODE_READ;
        fill.setColor(Color.argb(170, 20, 26, 23));
        box.set(fw * 0.2f, fh * 0.74f, fw * 0.8f, fh * 0.78f);
        canvas.drawRoundRect(box, fh * 0.02f, fh * 0.02f, fill);
        fill.setColor(Color.rgb(46, 125, 84));
        box.set(fw * (read ? 0.21f : 0.46f), fh * 0.745f, fw * (read ? 0.45f : 0.7f), fh * 0.775f);
        canvas.drawRoundRect(box, fh * 0.015f, fh * 0.015f, fill);
        fill.setColor(Color.argb(170, 20, 26, 23));
        box.set(fw * 0.18f, fh * 0.79f, fw * 0.82f, fh * 0.835f);
        canvas.drawRoundRect(box, fh * 0.02f, fh * 0.02f, fill);
        fill.setColor(Color.rgb(46, 125, 84));
        box.set(fw * 0.4f, fh * 0.795f, fw * 0.6f, fh * 0.83f);
        canvas.drawRoundRect(box, fh * 0.015f, fh * 0.015f, fill);
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(fw * 0.018f);
        fill.setColor(Color.WHITE);
        canvas.drawCircle(fw / 2f, fh * 0.9f, fw * 0.07f, fill);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(Color.rgb(226, 52, 52));
        canvas.drawCircle(fw / 2f, fh * 0.9f, fw * 0.045f, fill);
    }

    /** "Text in video": the story's lines in turn, ending at `foot`, fading in and out. */
    private void drawCaption(Canvas canvas, float fw, float foot, long t) {
        int index = (int) ((t / LINE_MS) % lines.size());
        while (lineLayouts.size() < lines.size()) lineLayouts.add(null);
        StaticLayout layout = lineLayouts.get(index);
        if (layout == null) {
            words.setTextSize(fw * 0.068f);
            String line = lines.get(index);
            layout = StaticLayout.Builder.obtain(line, 0, line.length(), words, Math.max(1, Math.round(fw * 0.88f)))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.04f).setIncludePad(false).build();
            lineLayouts.set(index, layout);
        }
        float progress = (t % LINE_MS) / (float) LINE_MS;
        float alpha = Math.max(0f, Math.min(1f, Math.min(progress / 0.12f, (1f - progress) / 0.1f)));
        canvas.saveLayerAlpha(0, foot - layout.getHeight() - fw * 0.05f, fw, foot + fw * 0.05f, Math.round(alpha * 255));
        canvas.translate(fw * 0.06f, foot - layout.getHeight());
        words.setTextSize(fw * 0.068f);
        ArStoryTrack.drawOutlined(canvas, layout, words, ArStoryTrack.outlineWidth(words.getTextSize()), Color.WHITE);
        canvas.restore();
    }

    /** "Read aloud" on screen: the words rolling up through a three-line strip near the top, faded at its ends. */
    private void drawScrolling(Canvas canvas, float fw, float fh, long t) {
        if (scrollLayout == null) {
            words.setTextSize(fw * 0.075f);
            scrollLayout = StaticLayout.Builder.obtain(scrollText, 0, scrollText.length(), words, Math.max(1, Math.round(fw * 0.86f)))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.1f).setIncludePad(false).build();
        }
        float line = scrollLayout.getLineCount() > 1 ? scrollLayout.getLineTop(1) : fw * 0.09f;
        float top = fh * 0.1f;
        float bottom = top + line * 3.1f;
        float room = bottom - top;
        // About reading pace for words this size, from a few lines down, round and round.
        float travel = scrollLayout.getHeight() + room * 0.3f;
        float scrolled = (t * fw * 0.00009f) % travel;
        int layer = canvas.saveLayer(0, top, fw, bottom, null);
        canvas.save();
        canvas.translate(fw * 0.07f, top + room * 0.3f - scrolled);
        words.setTextSize(fw * 0.075f);
        ArStoryTrack.drawOutlined(canvas, scrollLayout, words, ArStoryTrack.outlineWidth(words.getTextSize()), Color.WHITE);
        canvas.restore();
        float edge = line * 0.6f;
        fade.setShader(new LinearGradient(0, top, 0, top + edge, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRect(0, top, fw, top + edge, fade);
        fade.setShader(new LinearGradient(0, bottom - edge, 0, bottom, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP));
        canvas.drawRect(0, bottom - edge, fw, bottom, fade);
        canvas.restoreToCount(layer);
    }

    /** "Read aloud" in the video: no words, only a voice (bars rising and falling). */
    private void drawVoice(Canvas canvas, float fw, float fh, long t) {
        float center = fh * 0.8f;
        float bar = fw * 0.035f;
        fill.setColor(Color.argb(230, 255, 255, 255));
        for (int i = 0; i < 5; i++) {
            double phase = t / 170.0 + i * 1.3;
            float height = fw * (0.05f + 0.07f * (float) Math.abs(Math.sin(phase) * Math.cos(phase * 0.37)));
            float cx = fw / 2f + (i - 2) * bar * 1.9f;
            box.set(cx - bar / 2f, center - height / 2f, cx + bar / 2f, center + height / 2f);
            canvas.drawRoundRect(box, bar / 2f, bar / 2f, fill);
        }
    }

    private float dp(float value) {
        return value * density;
    }
}
