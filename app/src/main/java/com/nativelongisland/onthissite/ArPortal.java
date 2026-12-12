package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

/**
 * A doorway to Long Island, far from it (Jeremy, 2026-12-11: "step into portal to see glimpse of
 * highlights ... if photos available to turn into fake panos"). A gold oval doorway stands on the
 * ground; through it a place's photo is seen wrapped round a sphere behind it, made into a
 * panorama (the photo in front, its sides carried round mirrored and softened, its sky and ground
 * spread above and below). Walking through the doorway puts the visitor inside it, the real
 * world showing back through the door.
 *
 * In the portal's own frame the doorway stands at the origin on the ground in the plane z = 0,
 * facing +z (the side it is entered from); the place lies towards -z. The sphere's shader keeps
 * it to the doorway (ArGl.drawPano): from outside only what is seen through the doorway, from
 * inside everything but what is seen back out through it.
 */
final class ArPortal {
    private ArPortal() {}

    // The doorway: an oval this wide and tall (half sizes, metres), its foot on the ground.
    static final float HALF_WIDTH = 0.55f;
    static final float HALF_HEIGHT = 1.05f;
    // The gold edge round it.
    static final float RIM = 0.045f;
    // The place's sphere: its middle (about where a visitor stands once through) and size.
    static final float[] CENTRE = {0f, 1.5f, -1.2f};
    static final float RADIUS = 7f;

    static final String PANO = "portal:pano";
    static final String GLOW = "portal:glow";
    static final String LABEL = "portal:label";

    private static ArGl.Mesh sphere;
    private static ArGl.Mesh rim;

    /** The place's sphere, seen from inside: texture u round from behind (0.5 straight ahead, into -z), v from the top. */
    static synchronized ArGl.Mesh sphere() {
        if (sphere != null) return sphere;
        int rings = 36;
        int segments = 72;
        float[] vertices = new float[(rings + 1) * (segments + 1) * 8];
        short[] indices = new short[rings * segments * 6];
        int v = 0;
        for (int r = 0; r <= rings; r++) {
            double latitude = Math.PI / 2 - Math.PI * r / rings;
            for (int s = 0; s <= segments; s++) {
                double longitude = -Math.PI + 2 * Math.PI * s / segments;
                float x = (float) (Math.cos(latitude) * Math.sin(longitude));
                float y = (float) Math.sin(latitude);
                float z = (float) (-Math.cos(latitude) * Math.cos(longitude));
                vertices[v++] = CENTRE[0] + RADIUS * x;
                vertices[v++] = CENTRE[1] + RADIUS * y;
                vertices[v++] = CENTRE[2] + RADIUS * z;
                vertices[v++] = -x;
                vertices[v++] = -y;
                vertices[v++] = -z;
                vertices[v++] = (float) s / segments;
                vertices[v++] = (float) r / rings;
            }
        }
        int n = 0;
        for (int r = 0; r < rings; r++) {
            for (int s = 0; s < segments; s++) {
                int a = r * (segments + 1) + s;
                int b = a + segments + 1;
                indices[n++] = (short) a;
                indices[n++] = (short) b;
                indices[n++] = (short) (a + 1);
                indices[n++] = (short) (a + 1);
                indices[n++] = (short) b;
                indices[n++] = (short) (b + 1);
            }
        }
        sphere = new ArGl.Mesh(vertices, indices);
        return sphere;
    }

    /** A point on the doorway's oval at angle t (radians from its right side, counter-clockwise). */
    private static float[] oval(double t) {
        return new float[] {(float) (HALF_WIDTH * Math.cos(t)), (float) (HALF_HEIGHT + HALF_HEIGHT * Math.sin(t)), 0f};
    }

    /** The gold edge: a tube round the oval. */
    static synchronized ArGl.Mesh rim() {
        if (rim != null) return rim;
        int around = 96;
        int sides = 10;
        float[] vertices = new float[(around + 1) * (sides + 1) * 8];
        short[] indices = new short[around * sides * 6];
        int v = 0;
        for (int i = 0; i <= around; i++) {
            double t = 2 * Math.PI * i / around;
            float[] c = oval(t);
            float tx = (float) (-HALF_WIDTH * Math.sin(t));
            float ty = (float) (HALF_HEIGHT * Math.cos(t));
            float length = (float) Math.hypot(tx, ty);
            float ox = ty / length;
            float oy = -tx / length;
            for (int j = 0; j <= sides; j++) {
                double a = 2 * Math.PI * j / sides;
                float nx = (float) (Math.cos(a) * ox);
                float ny = (float) (Math.cos(a) * oy);
                float nz = (float) Math.sin(a);
                vertices[v++] = c[0] + RIM * nx;
                vertices[v++] = c[1] + RIM * ny;
                vertices[v++] = RIM * nz;
                vertices[v++] = nx;
                vertices[v++] = ny;
                vertices[v++] = nz;
                vertices[v++] = (float) i / around;
                vertices[v++] = (float) j / sides;
            }
        }
        int n = 0;
        for (int i = 0; i < around; i++) {
            for (int j = 0; j < sides; j++) {
                int a = i * (sides + 1) + j;
                int b = a + sides + 1;
                indices[n++] = (short) a;
                indices[n++] = (short) b;
                indices[n++] = (short) (a + 1);
                indices[n++] = (short) (a + 1);
                indices[n++] = (short) b;
                indices[n++] = (short) (b + 1);
            }
        }
        rim = new ArGl.Mesh(vertices, indices);
        return rim;
    }

    // ---- Pictures ----

    // The panorama's size, and how much of the view a photo fills up and down (degrees).
    private static final int PANO_W = 2048;
    private static final int PANO_H = 1024;
    private static final float PHOTO_TALL_DEG = 64f;

    /**
     * A photo made into a panorama round the visitor (equirectangular: across, all the way round
     * with straight ahead in the middle; down, from straight up to straight down). The photo fills
     * the middle about as wide as a phone sees (a panorama photo, more of the way round). Round the
     * rest, each side carries on as a softened mirror of the photo's nearer half, so both meet
     * behind on the photo's middle column with no seam; above and below, the whole band carries on
     * as a softened reflection fading into the colours of the photo's top and bottom rows.
     */
    static Bitmap fakePano(Bitmap photo) {
        float aspect = photo.getWidth() / (float) photo.getHeight();
        float wideDeg = Math.max(70f, Math.min(340f, aspect * PHOTO_TALL_DEG));
        float tallDeg = Math.min(150f, wideDeg / aspect);
        int w = Math.round(PANO_W * wideDeg / 360f);
        int h = Math.round(PANO_H * tallDeg / 180f);
        int top = Math.max(0, Math.round(PANO_H / 2f - h * 0.55f));
        int left = (PANO_W - w) / 2;
        int side = PANO_W - w - left;
        Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);
        // The band round the visitor at the photo's height: the photo, its sides mirrored.
        Bitmap band = Bitmap.createBitmap(PANO_W, h, Bitmap.Config.ARGB_8888);
        Canvas bandCanvas = new Canvas(band);
        Bitmap small = Bitmap.createScaledBitmap(photo, Math.max(16, w / 12), Math.max(8, h / 12), true);
        int half = small.getWidth() / 2;
        if (left > 0) {
            Bitmap leftHalf = mirror(Bitmap.createBitmap(small, 0, 0, half, small.getHeight()));
            bandCanvas.drawBitmap(leftHalf, null, new RectF(0, 0, left + 2, h), smooth);
            leftHalf.recycle();
        }
        if (side > 0) {
            Bitmap rightHalf = mirror(Bitmap.createBitmap(small, half, 0, small.getWidth() - half, small.getHeight()));
            bandCanvas.drawBitmap(rightHalf, null, new RectF(left + w - 2, 0, PANO_W, h), smooth);
            rightHalf.recycle();
        }
        // Under the photo's feathered sides, the same photo softened (nothing shows through them).
        bandCanvas.drawBitmap(small, null, new RectF(left, 0, left + w, h), smooth);
        small.recycle();
        Bitmap sharp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas sharpCanvas = new Canvas(sharp);
        sharpCanvas.drawBitmap(photo, null, new RectF(0, 0, w, h), smooth);
        Paint mask = new Paint();
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        float feather = wideDeg > 300f ? 0.03f : 0.08f;
        mask.setShader(new LinearGradient(0, 0, w, 0, new int[] {0, Color.BLACK, Color.BLACK, 0},
            new float[] {0f, feather, 1f - feather, 1f}, Shader.TileMode.CLAMP));
        sharpCanvas.drawRect(0, 0, w, h, mask);
        bandCanvas.drawBitmap(sharp, left, 0, null);
        sharp.recycle();
        // Above and below: the band reflected and softened, fading into the sky and the ground.
        Bitmap out = Bitmap.createBitmap(PANO_W, PANO_H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        int sky = rowColour(photo, 0.02f);
        int ground = rowColour(photo, 0.98f);
        Bitmap softBand = Bitmap.createScaledBitmap(band, PANO_W / 24, Math.max(4, h / 24), true);
        Bitmap flipped = flip(softBand);
        int reach = Math.round(h * 0.75f);
        // Under the band's feathered top and bottom, the band itself softened.
        canvas.drawBitmap(softBand, null, new RectF(0, top, PANO_W, top + h), smooth);
        if (top > 0) {
            canvas.drawBitmap(flipped, null, new RectF(0, top - h, PANO_W, top + 1), smooth);
            fadeTo(canvas, sky, top, Math.max(0, top - reach));
        }
        if (top + h < PANO_H) {
            canvas.drawBitmap(flipped, null, new RectF(0, top + h - 1, PANO_W, top + 2 * h), smooth);
            fadeTo(canvas, ground, top + h, Math.min(PANO_H, top + h + reach));
        }
        softBand.recycle();
        flipped.recycle();
        // Beyond the reflections, plain sky and ground.
        Paint fill = new Paint();
        int skyEnd = Math.max(0, top - reach);
        if (skyEnd > 0) {
            fill.setShader(new LinearGradient(0, 0, 0, skyEnd, new int[] {lighten(sky, 0.18f), sky}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, PANO_W, skyEnd, fill);
        }
        int groundStart = Math.min(PANO_H, top + h + reach);
        if (groundStart < PANO_H) {
            fill.setShader(new LinearGradient(0, groundStart, 0, PANO_H, new int[] {ground, darken(ground, 0.4f)}, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, groundStart, PANO_W, PANO_H, fill);
        }
        // The band itself, its top and bottom edges feathered into the reflections.
        Paint edges = new Paint();
        edges.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        edges.setShader(new LinearGradient(0, 0, 0, h, new int[] {0, Color.BLACK, Color.BLACK, 0},
            new float[] {0f, 0.1f, 0.9f, 1f}, Shader.TileMode.CLAMP));
        bandCanvas.drawRect(0, 0, PANO_W, h, edges);
        canvas.drawBitmap(band, 0, top, null);
        band.recycle();
        // A soft darkening behind, so the eye stays on the place.
        Paint shade = new Paint();
        shade.setShader(new LinearGradient(0, 0, PANO_W, 0,
            new int[] {Color.argb(70, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(0, 0, 0, 0), Color.argb(70, 0, 0, 0)},
            new float[] {0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, PANO_W, PANO_H, shade);
        return out;
    }

    /** From y0 (clear) to y1 (solid), the colour laid over what is drawn: the reflection fading into sky or ground. */
    private static void fadeTo(Canvas canvas, int colour, int y0, int y1) {
        if (y0 == y1) return;
        Paint paint = new Paint();
        int clear = Color.argb(0, Color.red(colour), Color.green(colour), Color.blue(colour));
        paint.setShader(new LinearGradient(0, y0, 0, y1, clear, colour, Shader.TileMode.CLAMP));
        canvas.drawRect(0, Math.min(y0, y1), PANO_W, Math.max(y0, y1), paint);
    }

    private static Bitmap flip(Bitmap picture) {
        Matrix turn = new Matrix();
        turn.preScale(1f, -1f);
        return Bitmap.createBitmap(picture, 0, 0, picture.getWidth(), picture.getHeight(), turn, true);
    }

    /** While a place's photo loads: a deep blue fading to gold at the horizon. */
    static Bitmap waiting() {
        Bitmap out = Bitmap.createBitmap(256, 128, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint fill = new Paint();
        fill.setShader(new LinearGradient(0, 0, 0, 128, new int[] {Color.rgb(10, 22, 48), Color.rgb(196, 150, 60), Color.rgb(16, 20, 26)},
            new float[] {0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, 256, 128, fill);
        return out;
    }

    /** A soft oval glow round the doorway (white; tinted gold and added to what is behind when drawn). */
    static Bitmap glow() {
        int w = 256;
        int h = 448;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 14; i++) {
            float spread = i / 13f;
            paint.setStrokeWidth(4f + 26f * spread);
            paint.setColor(Color.argb(Math.round(150 * (1f - spread) * (1f - spread)) + 6, 255, 255, 255));
            canvas.drawOval(new RectF(w * 0.17f, h * 0.1f, w * 0.83f, h * 0.9f), paint);
        }
        return out;
    }

    /** The name over the doorway: which place, how many there are, and what to do. */
    static Bitmap label(String title, int index, int count, boolean inside) {
        int w = 1024;
        int h = 248;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.argb(222, 16, 22, 20));
        canvas.drawRoundRect(new RectF(6, 6, w - 6, h - 6), 48, 48, back);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(5);
        line.setColor(Color.rgb(242, 196, 70));
        canvas.drawRoundRect(new RectF(6, 6, w - 6, h - 6), 48, 48, line);
        TextPaint kicker = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        kicker.setColor(Color.rgb(242, 196, 70));
        kicker.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        kicker.setTextSize(38);
        kicker.setLetterSpacing(0.08f);
        String top = "LONG ISLAND · " + (index + 1) + " OF " + count;
        canvas.drawText(top, 48, 70, kicker);
        TextPaint name = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        name.setColor(Color.WHITE);
        name.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        name.setTextSize(64);
        canvas.drawText(TextUtils.ellipsize(title, name, w - 96, TextUtils.TruncateAt.END).toString(), 48, 148, name);
        TextPaint hint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        hint.setColor(Color.argb(220, 255, 255, 255));
        hint.setTextSize(34);
        canvas.drawText(inside ? "Tap for the next place · step back out through the door" : "Walk through the door · tap it for the next place",
            48, 212, hint);
        return out;
    }

    private static Bitmap mirror(Bitmap photo) {
        Matrix flip = new Matrix();
        flip.preScale(-1f, 1f);
        return Bitmap.createBitmap(photo, 0, 0, photo.getWidth(), photo.getHeight(), flip, true);
    }

    /** The average colour of a row of a photo (at a share of its height from the top). */
    private static int rowColour(Bitmap photo, float at) {
        int y = Math.max(0, Math.min(photo.getHeight() - 1, Math.round(at * (photo.getHeight() - 1))));
        int step = Math.max(1, photo.getWidth() / 64);
        long r = 0;
        long g = 0;
        long b = 0;
        int n = 0;
        for (int x = 0; x < photo.getWidth(); x += step) {
            int c = photo.getPixel(x, y);
            r += Color.red(c);
            g += Color.green(c);
            b += Color.blue(c);
            n++;
        }
        return Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
    }

    private static int lighten(int colour, float by) {
        return Color.rgb(Math.round(Color.red(colour) + (255 - Color.red(colour)) * by),
            Math.round(Color.green(colour) + (255 - Color.green(colour)) * by), Math.round(Color.blue(colour) + (255 - Color.blue(colour)) * by));
    }

    private static int darken(int colour, float by) {
        return Color.rgb(Math.round(Color.red(colour) * (1 - by)), Math.round(Color.green(colour) * (1 - by)), Math.round(Color.blue(colour) * (1 - by)));
    }
}
