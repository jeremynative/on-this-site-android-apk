package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The monument's event slides (2026-12-08, Jeremy: "actually shows some of the events that are
 * featured on the nativelongisland.com events page"). The page sends its events page's current
 * and upcoming dated events with the AR scene ("monument_events": title, "On view now" or
 * "Coming up", the page's date range, venue, cover picture), at most six. Each becomes a slide
 * the shape of the screen (600 by 1000, like the others). The words stand at the foot, on black
 * as on the sign's other slides: the kicker in its yellow, the title, a yellow rule, the dates and
 * the venue, then "Events · nativelongisland.com". The event's own picture fills everything above
 * them, whole and never cropped (flyers keep their words, artworks their edges), over a blurred
 * and darkened fill of itself. Without its picture (offline, or none in the CMS) that part is the
 * seal on the sign's yellow.
 */
final class ArBillboardEvents {
    private ArBillboardEvents() {}

    static final int MAX = 6;
    static final int W = 600;
    static final int H = 1000;
    private static final int YELLOW = Color.rgb(236, 190, 26);
    private static final int WHITE = Color.rgb(250, 248, 240);
    private static final int GREY = Color.rgb(222, 222, 216);
    private static final int BLACK = Color.rgb(10, 10, 10);
    private static final int MARGIN = 40;
    // The footer line's top, the space above it, the space under the picture, and the least
    // picture the title may leave (it shrinks to keep this, and to stay within three lines).
    private static final int FOOT_TOP = H - 64;
    private static final int FOOT_GAP = 28;
    private static final int GAP = 24;
    private static final int PICTURE_LEAST = 400;

    static final class Event {
        final String title;
        final String kicker;
        final String dates;
        final String venue;
        final String image;

        Event(String title, String kicker, String dates, String venue, String image) {
            this.title = title;
            this.kicker = kicker;
            this.dates = dates;
            this.venue = venue;
            this.image = image;
        }
    }

    /** The scene's "monument_events" (none in older pages). Only https pictures are fetched. */
    static List<Event> parse(JSONArray array) {
        if (array == null) return Collections.emptyList();
        List<Event> events = new ArrayList<>();
        for (int i = 0; i < array.length() && events.size() < MAX; i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String title = clean(item.optString("title", ""));
            if (title.isEmpty()) continue;
            String image = item.optString("image", "").trim();
            if (!image.startsWith("https://")) image = "";
            events.add(new Event(title, clean(item.optString("kicker", "")), clean(item.optString("dates", "")),
                clean(item.optString("venue", "")), image));
        }
        return Collections.unmodifiableList(events);
    }

    private static String clean(String value) {
        return value == null ? "" : value.replaceAll("\\s+", " ").trim();
    }

    /** The event's slide; its picture is fetched here (call off the main and GL threads). */
    static Bitmap slide(Event event, Resources resources) {
        Bitmap picture = event.image.isEmpty() ? null : download(event.image);
        Bitmap seal = picture == null ? seal(resources) : null;
        try {
            return draw(event, picture, seal);
        } finally {
            if (picture != null) picture.recycle();
            if (seal != null) seal.recycle();
        }
    }

    static Bitmap draw(Event event, Bitmap picture, Bitmap seal) {
        Bitmap slide = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(slide);
        canvas.drawColor(BLACK);

        // The words at the foot; the title shrinks to stay within three lines and leave the picture room.
        TextPaint kickerPaint = paint(Typeface.create("sans-serif-black", Typeface.NORMAL), 34, YELLOW);
        kickerPaint.setLetterSpacing(0.06f);
        TextPaint datesPaint = paint(Typeface.create("sans-serif-black", Typeface.NORMAL), 30, YELLOW);
        TextPaint venuePaint = paint(Typeface.create("sans-serif", Typeface.BOLD), 27, GREY);
        TextPaint footPaint = paint(Typeface.create("sans-serif", Typeface.BOLD), 24, WHITE);
        String kicker = event.kicker.toUpperCase(Locale.US);
        fitLine(kickerPaint, kicker, 22);
        fitLine(datesPaint, event.dates, 20);
        StaticLayout venue = layout(event.venue, venuePaint, 2);
        int kickerHeight = kicker.isEmpty() ? 0 : lineHeight(kickerPaint) + 8;
        int datesHeight = event.dates.isEmpty() ? 0 : lineHeight(datesPaint) + 6;
        int textBottom = FOOT_TOP - FOOT_GAP;
        StaticLayout title = null;
        int block = 0;
        for (int size = 56; size >= 34; size -= 2) {
            title = layout(event.title, paint(Typeface.create("sans-serif-condensed", Typeface.BOLD), size, WHITE), 4);
            block = kickerHeight + title.getHeight() + 14 + 4 + 14 + datesHeight + (venue == null ? 0 : venue.getHeight());
            if (title.getLineCount() <= 3 && textBottom - block - GAP >= PICTURE_LEAST) break;
        }
        int area = Math.max(240, textBottom - block - GAP);

        // The picture whole, over a blurred and darkened fill of itself; or the seal on yellow.
        if (picture != null) {
            Rect fill = coverSource(picture, W, area);
            Bitmap tiny = Bitmap.createBitmap(Math.max(1, W / 24), Math.max(1, area / 24), Bitmap.Config.ARGB_8888);
            new Canvas(tiny).drawBitmap(picture, fill, new Rect(0, 0, tiny.getWidth(), tiny.getHeight()), new Paint(Paint.FILTER_BITMAP_FLAG));
            canvas.drawBitmap(tiny, null, new Rect(0, 0, W, area), new Paint(Paint.FILTER_BITMAP_FLAG));
            tiny.recycle();
            Paint dim = new Paint();
            dim.setColor(Color.argb(120, 0, 0, 0));
            canvas.drawRect(0, 0, W, area, dim);
            float fit = Math.min(W / (float) picture.getWidth(), area / (float) picture.getHeight());
            float w = picture.getWidth() * fit;
            float h = picture.getHeight() * fit;
            RectF at = new RectF((W - w) / 2f, (area - h) / 2f, (W + w) / 2f, (area + h) / 2f);
            canvas.drawBitmap(picture, null, at, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        } else {
            Paint yellow = new Paint();
            yellow.setColor(YELLOW);
            canvas.drawRect(0, 0, W, area, yellow);
            if (seal != null) {
                float d = Math.min(area, W) * 0.78f;
                RectF at = new RectF((W - d) / 2f, (area - d) / 2f, (W + d) / 2f, (area + d) / 2f);
                canvas.drawBitmap(seal, null, at, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
            }
        }
        // A soft shade into the black under the picture.
        Paint shade = new Paint();
        shade.setShader(new LinearGradient(0, area - 40, 0, area, Color.argb(0, 10, 10, 10), Color.argb(200, 10, 10, 10), Shader.TileMode.CLAMP));
        canvas.drawRect(0, area - 40, W, area, shade);

        // The words, under the picture and ending above the foot.
        float y = area + GAP;
        if (!kicker.isEmpty()) {
            canvas.drawText(kicker, W / 2f, y - kickerPaint.getFontMetrics().ascent, centred(kickerPaint));
            y += kickerHeight;
        }
        y = drawLayout(canvas, title, y) + 14;
        Paint rule = new Paint();
        rule.setColor(YELLOW);
        canvas.drawRect(60, y, W - 60, y + 4, rule);
        y += 4 + 14;
        if (!event.dates.isEmpty()) {
            canvas.drawText(event.dates, W / 2f, y - datesPaint.getFontMetrics().ascent, centred(datesPaint));
            y += datesHeight;
        }
        if (venue != null) drawLayout(canvas, venue, y);
        Paint.FontMetrics foot = footPaint.getFontMetrics();
        canvas.drawText("Events · nativelongisland.com", W / 2f, H - 34 - foot.descent, centred(footPaint));
        return slide;
    }

    private static int lineHeight(TextPaint paint) {
        Paint.FontMetrics metrics = paint.getFontMetrics();
        return Math.round(metrics.descent - metrics.ascent);
    }

    private static TextPaint paint(Typeface face, float size, int color) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setColor(color);
        return paint;
    }

    private static Paint centred(TextPaint paint) {
        paint.setTextAlign(Paint.Align.CENTER);
        return paint;
    }

    /** One line, made smaller until it fits the screen's width. */
    private static void fitLine(TextPaint paint, String text, float smallest) {
        while (paint.getTextSize() > smallest && paint.measureText(text) > W - 2 * MARGIN) paint.setTextSize(paint.getTextSize() - 1);
    }

    private static StaticLayout layout(String text, TextPaint paint, int lines) {
        if (text == null || text.isEmpty()) return null;
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, W - 2 * MARGIN)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.02f)
            .setIncludePad(false)
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build();
    }

    private static float drawLayout(Canvas canvas, StaticLayout layout, float y) {
        if (layout == null) return y;
        canvas.save();
        canvas.translate(MARGIN, y);
        layout.draw(canvas);
        canvas.restore();
        return y + layout.getHeight();
    }

    /** The part of the picture that covers w by h, from its middle. */
    private static Rect coverSource(Bitmap picture, int w, int h) {
        float scale = Math.max(w / (float) picture.getWidth(), h / (float) picture.getHeight());
        int sw = Math.round(w / scale);
        int sh = Math.round(h / scale);
        int x = (picture.getWidth() - sw) / 2;
        int y = (picture.getHeight() - sh) / 2;
        return new Rect(x, y, x + sw, y + sh);
    }

    private static Bitmap seal(Resources resources) {
        try (InputStream in = resources.getAssets().open("ar/billboard/seal.jpg")) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception error) {
            return null;
        }
    }

    /** The event's picture (the page asks Directus for it 720 wide), or null when it can't be had. */
    private static Bitmap download(String address) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(12000);
            if (connection.getResponseCode() != 200) return null;
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[16384];
                int read;
                while ((read = in.read(buffer)) > 0) {
                    body.write(buffer, 0, read);
                    if (body.size() > 6 * 1024 * 1024) return null;
                }
            }
            byte[] bytes = body.toByteArray();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= 1200) options.inSampleSize *= 2;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (Exception error) {
            android.util.Log.i("OnThisSiteAR", "Monument event picture unavailable: " + error);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
