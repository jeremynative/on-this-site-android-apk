package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.opengl.Matrix;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * The Shinnecock Nation's monument on Sunrise Highway as a 3D thing to place:
 * a tall, deep black cabinet with the Great Seal of the Shinnecock Indian
 * Nation set flush in its top, a tall LED screen on each face, a stone base
 * with "On This Site" lettering between its temperature and time readouts, on
 * a river-rock platform. The Nation's monuments are about 61 ft tall, with a
 * screen on both sides (news reports, 2019-2024); the proportions here are
 * measured from Jeremy's photos: a screen about 40 by 24 ft, the seal cap
 * about 13 ft, the stone base about 7 ft.
 *
 * Its screens change every eight seconds: the seal on yellow, "Return our
 * stolen sacred Shinnecock Hills", #LANDBACK, On This Site, a visit to Ma's
 * House, the events page's current and upcoming events (ArBillboardEvents,
 * from the page), and photographs shared by the Shinnecock Portrait Project,
 * each filling the screen (assets/ar/billboard, made by
 * research-workflow/ar-billboard-20261129/make_slides.py). The readouts show
 * the phone's time and the temperature near the monuments (Hampton Bays).
 * The screens, seal, lettering and readouts are drawn as decals on the faces
 * they sit flush with, so they never flicker through them in stripes from afar.
 */
final class ArBillboard {
    private ArBillboard() {}

    // Life size (scale 1), metres.
    static final float PLATFORM_H = 0.35f;
    static final float PLATFORM_W = 9.4f;
    static final float PLATFORM_D = 4.0f;
    static final float BASE_H = 2.1f;
    static final float BASE_W = 7.8f;
    static final float BASE_D = 2.6f;
    static final float CABINET_W = 7.2f;
    static final float CABINET_D = 2.2f;
    static final float SCREEN_H = 12.1f;
    static final float BAND_H = 0.15f;
    static final float CAP_H = 3.9f;
    static final float BEZEL = 0.12f;
    static final float SEAL_D = 3.35f;
    static final float HEIGHT = PLATFORM_H + BASE_H + SCREEN_H + BAND_H + CAP_H;
    // It starts about 2 m tall; ten Larger presses (or a pinch) make it life size.
    static final float DEFAULT_SCALE = 0.11f;
    static final float MIN_SCALE = 0.03f;
    // Each slide shows this long.
    static final float SLIDE_SECONDS = 8f;

    static final String[] SLIDES = {
        "slide-1-seal.jpg", "slide-2-return-the-hills.jpg", "slide-3-landback.jpg", "slide-4-on-this-site.jpg",
        "slide-11-mas-house.jpg", "slide-5-wickham.jpg", "slide-6-aunt-becky.jpg", "slide-7-fowler-beaman.jpg", "slide-8-kellis-pageant.jpg",
        "slide-9-lois-hunter.jpg", "slide-10-charles-bunn.jpg",
    };
    static final String SEAL = "bb:seal";
    static final String STONE = "bb:stone";
    static final String LETTERS = "bb:letters";
    static final String TIME = "bb:time";
    static final String TEMPERATURE = "bb:temperature";
    private static final String SLIDE = "bb:slide:";
    private static final String EVENT = "bb:event:";
    // The events come after the first five slides (seal, Return the Hills, #LANDBACK, On This
    // Site, Visit Ma's House) and before the portraits.
    private static final int EVENTS_AFTER = 5;

    // The events page's events, as the page sent them with this AR visit (none from older pages).
    static volatile List<ArBillboardEvents.Event> events = java.util.Collections.emptyList();
    private static final String TILE_ASSET = "ar/billboard/tile.webp";

    // The temperature near the monuments ("47°"), once fetched; empty until then.
    static volatile String temperature = "";

    // ---- Meshes (life size, its anchor at the middle of the platform's foot, the front towards +Z) ----

    // The stone texture is a 2:1 patch of the sign's base, about this many metres across and down.
    private static final float STONE_TILE_U = 4.3f;
    private static final float STONE_TILE_V = 2.15f;
    private static final ArGl.Mesh PLATFORM = box(PLATFORM_W, PLATFORM_H, PLATFORM_D, STONE_TILE_U, STONE_TILE_V);
    private static final ArGl.Mesh BASE = box(BASE_W, BASE_H, BASE_D, STONE_TILE_U, STONE_TILE_V);
    private static final ArGl.Mesh CABINET = box(CABINET_W, SCREEN_H + BAND_H + CAP_H, CABINET_D, 0f, 0f);
    private static final ArGl.Mesh BAND = box(CABINET_W + 0.06f, BAND_H, CABINET_D + 0.06f, 0f, 0f);
    private static final ArGl.Mesh QUAD = quad();
    // The seal is set flush with the cap's face (Jeremy): a disc only thick enough to sit on it.
    private static final ArGl.Mesh SEAL_DISC = disc(SEAL_D / 2f, 0.004f, 64);
    private static final ArGl.Mesh BRACKET = box(0.22f, 0.16f, 0.42f, 0f, 0f);

    static String[] textures() {
        // The sign's own slides first, the events' (their pictures downloaded) last.
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < SLIDES.length; i++) keys.add(SLIDE + i);
        keys.add(SEAL);
        keys.add(STONE);
        keys.add(LETTERS);
        keys.add(TIME);
        keys.add(TEMPERATURE);
        for (int i = 0; i < events.size(); i++) keys.add(EVENT + i);
        return keys.toArray(new String[0]);
    }

    /** An event's slide, whose picture is downloaded as it is drawn. */
    static boolean isFetched(String key) {
        return key.startsWith(EVENT);
    }

    /** The stone repeats round the base and platform. */
    static boolean repeats(String key) {
        return STONE.equals(key);
    }

    static Bitmap texture(String key, Resources resources) {
        if (key.startsWith(SLIDE)) return asset(resources, "ar/billboard/" + SLIDES[Integer.parseInt(key.substring(SLIDE.length()))]);
        if (key.startsWith(EVENT)) {
            List<ArBillboardEvents.Event> list = events;
            int index = Integer.parseInt(key.substring(EVENT.length()));
            if (index >= list.size()) throw new IllegalArgumentException(key);
            return ArBillboardEvents.slide(list.get(index), resources);
        }
        switch (key) {
            case SEAL:
                return asset(resources, "ar/billboard/seal.jpg");
            case STONE:
                return asset(resources, "ar/billboard/stone.jpg");
            case LETTERS:
                return letters();
            case TIME:
                return readout(clock());
            case TEMPERATURE:
                return readout(temperature.isEmpty() ? "--°" : temperature);
            default:
                throw new IllegalArgumentException(key);
        }
    }

    static Bitmap tile(Resources resources) {
        try (InputStream in = resources.getAssets().open(TILE_ASSET)) {
            Bitmap bitmap = ArPlace.decodeLikePng(in);
            if (bitmap != null) return bitmap;
        } catch (IOException ignored) {
            // Falls through to an empty tile.
        }
        return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    }

    private static Bitmap asset(Resources resources, String path) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        try (InputStream in = resources.getAssets().open(path)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IllegalStateException(path + " unreadable");
            return bitmap;
        } catch (IOException error) {
            throw new IllegalStateException(path + " missing", error);
        }
    }

    /** The phone's time as the sign shows it: "10:44", twelve-hour, no AM or PM. */
    static String clock() {
        Calendar now = Calendar.getInstance();
        int hour = now.get(Calendar.HOUR);
        return String.format(Locale.US, "%d:%02d", hour == 0 ? 12 : hour, now.get(Calendar.MINUTE));
    }

    /** The screen's slides in order: the first five, the events, then the portraits. */
    static List<String> sequence() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < EVENTS_AFTER; i++) keys.add(SLIDE + i);
        for (int i = 0; i < events.size(); i++) keys.add(EVENT + i);
        for (int i = EVENTS_AFTER; i < SLIDES.length; i++) keys.add(SLIDE + i);
        return keys;
    }

    /** Which slide shows at this moment. */
    static String slideKey(float time) {
        List<String> keys = sequence();
        return keys.get((int) Math.floor(Math.max(0f, time) / SLIDE_SECONDS) % keys.size());
    }

    /**
     * Its draws: the platform and stone base, the black cabinet with its silver
     * band, side brackets, and on both faces the screen's current slide, the
     * seal on its disc, the lettering and the readouts. The screens light
     * themselves (full ambient); the rest is shaded by the sun, and the whole
     * casts its shadow.
     */
    static void addMeshes(float[] base, float scale, float time, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {0f, 1f, 0f};
        int first = meshes.size();
        boolean stone = ready.has(STONE);
        meshes.add(stone ? ambient(ArGl.MeshDraw.textured(PLATFORM, at(model, 0f, PLATFORM_H / 2f, 0f), STONE), 0.55f)
            : ArGl.MeshDraw.solid(PLATFORM, at(model, 0f, PLATFORM_H / 2f, 0f), STONE_COLOR));
        float baseY = PLATFORM_H + BASE_H / 2f;
        meshes.add(stone ? ambient(ArGl.MeshDraw.textured(BASE, at(model, 0f, baseY, 0f), STONE), 0.55f)
            : ArGl.MeshDraw.solid(BASE, at(model, 0f, baseY, 0f), STONE_COLOR));
        float bottom = PLATFORM_H + BASE_H;
        ArGl.MeshDraw cabinet = ArGl.MeshDraw.solid(CABINET, at(model, 0f, bottom + (SCREEN_H + BAND_H + CAP_H) / 2f, 0f), BLACK);
        cabinet.gloss = 0.12f;
        cabinet.shine = 18f;
        cabinet.ambient = 0.42f;
        meshes.add(cabinet);
        float bandY = bottom + SCREEN_H + BAND_H / 2f;
        ArGl.MeshDraw band = ArGl.MeshDraw.solid(BAND, at(model, 0f, bandY, 0f), SILVER);
        band.gloss = 0.6f;
        band.shine = 40f;
        band.metal = 1f;
        meshes.add(band);
        // Lamp brackets down both sides of the screen.
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 7; i++) {
                float y = bottom + 1.1f + i * (SCREEN_H - 1.6f) / 6f;
                ArGl.MeshDraw bracket = ArGl.MeshDraw.solid(BRACKET, at(model, side * (CABINET_W / 2f + 0.11f), y, 0f), BLACK);
                bracket.ambient = 0.4f;
                meshes.add(bracket);
            }
        }
        for (int index = first; index < meshes.size(); index++) {
            meshes.get(index).shadow(foot, up, ArGl.SUN, 26f * scale, 0.4f);
        }
        // An event's slide still being drawn (its picture downloading) shows the seal meanwhile.
        String slide = slideKey(time);
        if (!ready.has(slide)) slide = SLIDE + 0;
        for (int face = 0; face < 2; face++) {
            // The back face is the front turned round, so its pictures and words read the right way.
            float[] side = model.clone();
            if (face == 1) Matrix.rotateM(side, 0, 180f, 0f, 1f, 0f);
            if (ready.has(slide)) {
                float[] screen = at(side, 0f, bottom + SCREEN_H / 2f, CABINET_D / 2f + 0.012f);
                Matrix.scaleM(screen, 0, CABINET_W - 2f * BEZEL, SCREEN_H - 2f * BEZEL, 1f);
                meshes.add(decal(ambient(ArGl.MeshDraw.textured(QUAD, screen, slide), 1f)));
            }
            float sealY = bottom + SCREEN_H + BAND_H + CAP_H / 2f;
            float[] disc = at(side, 0f, sealY, CABINET_D / 2f);
            if (ready.has(SEAL)) {
                ArGl.MeshDraw seal = decal(ambient(ArGl.MeshDraw.textured(SEAL_DISC, disc, SEAL), 0.85f));
                seal.gloss = 0.12f;
                meshes.add(seal);
            }
            float lettersY = PLATFORM_H + BASE_H * 0.5f;
            if (ready.has(LETTERS)) {
                float[] letters = at(side, 0f, lettersY, BASE_D / 2f + 0.01f);
                Matrix.scaleM(letters, 0, LETTERS_WIDTH, LETTERS_WIDTH * LETTERS_ASPECT, 1f);
                // Lit like the readouts, so the words stay bright whichever way the sun falls.
                meshes.add(decal(ambient(ArGl.MeshDraw.textured(QUAD, letters, LETTERS), 1f)));
            }
            for (int r = -1; r <= 1; r += 2) {
                String key = r < 0 ? TEMPERATURE : TIME;
                if (!ready.has(key)) continue;
                float[] panel = at(side, r * 3.0f, lettersY + 0.05f, BASE_D / 2f + 0.012f);
                Matrix.scaleM(panel, 0, 1.35f, 1.35f * READOUT_ASPECT, 1f);
                meshes.add(decal(ambient(ArGl.MeshDraw.textured(QUAD, panel, key), 1f)));
            }
        }
    }

    private static final float[] BLACK = {0.075f, 0.078f, 0.085f, 1f};
    private static final float[] SILVER = {0.8f, 0.8f, 0.78f, 1f};
    private static final float[] STONE_COLOR = {0.52f, 0.48f, 0.43f, 1f};

    private static ArGl.MeshDraw ambient(ArGl.MeshDraw draw, float ambient) {
        draw.ambient = ambient;
        return draw;
    }

    /** Drawn over the face it sits flush with, never striped through it from afar. */
    private static ArGl.MeshDraw decal(ArGl.MeshDraw draw) {
        draw.decal = true;
        return draw;
    }

    private static float[] at(float[] model, float x, float y, float z) {
        float[] m = model.clone();
        Matrix.translateM(m, 0, x, y, z);
        return m;
    }

    // ---- Lettering and readouts ----

    static final float LETTERS_ASPECT = 0.2f;
    // As wide as the base allows between the readouts (which start 2.33 m out).
    static final float LETTERS_WIDTH = 4.4f;
    static final float READOUT_ASPECT = 0.5f;

    /**
     * "ON THIS SITE" in bold white capitals, as "ICONIC" was set on the sign's base: a dark
     * outline and drop shadow keep them clear against the stones.
     */
    private static Bitmap letters() {
        int width = 1024;
        int height = Math.round(width * LETTERS_ASPECT);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(150);
        text.setLetterSpacing(0.1f);
        text.setTextScaleX(1.08f);
        // Sized to fill most of the panel, whatever the phone's font.
        float wide = text.measureText("ON THIS SITE");
        text.setTextSize(150f * Math.min(1f, width * 0.92f / wide));
        float baseline = height / 2f + text.getTextSize() * 0.36f;
        float x = width / 2f;
        // A soft drop shadow, then a dark outline, then the white face (slightly warm at its foot).
        text.setColor(Color.argb(170, 0, 0, 0));
        canvas.drawText("ON THIS SITE", x + 7f, baseline + 7f, text);
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeWidth(12f);
        text.setStrokeJoin(Paint.Join.ROUND);
        text.setColor(Color.rgb(18, 18, 18));
        canvas.drawText("ON THIS SITE", x, baseline, text);
        text.setStyle(Paint.Style.FILL);
        text.setShader(new LinearGradient(0, baseline - text.getTextSize() * 0.75f, 0, baseline,
            Color.rgb(255, 255, 255), Color.rgb(236, 236, 232), Shader.TileMode.CLAMP));
        canvas.drawText("ON THIS SITE", x, baseline, text);
        return bitmap;
    }

    /** A red LED readout on its black panel, as on the sign's base. */
    static Bitmap readout(String value) {
        int width = 256;
        int height = Math.round(width * READOUT_ASPECT);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint back = new Paint(Paint.ANTI_ALIAS_FLAG);
        back.setColor(Color.rgb(16, 12, 12));
        canvas.drawRoundRect(new RectF(0, 0, width, height), 10, 10, back);
        Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG);
        digits.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        digits.setTextAlign(Paint.Align.CENTER);
        digits.setTextSize(80);
        digits.setColor(Color.rgb(255, 64, 36));
        digits.setShadowLayer(10f, 0f, 0f, Color.argb(200, 255, 40, 20));
        canvas.drawText(value, width / 2f, height / 2f + 28f, digits);
        return bitmap;
    }

    // ---- Shapes ----

    /** A box centred on the origin; tiles above 0 repeat its texture every tileU by tileV metres (the stone). */
    private static ArGl.Mesh box(float w, float h, float d, float tileU, float tileV) {
        float x = w / 2f, y = h / 2f, z = d / 2f;
        // Each face: its normal, and its four corners (counter-clockwise from outside), with its size for the texture.
        float[][] faces = {
            {0, 0, 1, -x, -y, z, x, -y, z, x, y, z, -x, y, z, w, h},
            {0, 0, -1, x, -y, -z, -x, -y, -z, -x, y, -z, x, y, -z, w, h},
            {1, 0, 0, x, -y, z, x, -y, -z, x, y, -z, x, y, z, d, h},
            {-1, 0, 0, -x, -y, -z, -x, -y, z, -x, y, z, -x, y, -z, d, h},
            {0, 1, 0, -x, y, z, x, y, z, x, y, -z, -x, y, -z, w, d},
            {0, -1, 0, -x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z, w, d},
        };
        float[] vertices = new float[6 * 4 * 8];
        short[] indices = new short[6 * 6];
        for (int f = 0; f < 6; f++) {
            float[] face = faces[f];
            float u = tileU > 0 ? face[15] / tileU : 1f;
            float v = tileV > 0 ? face[16] / tileV : 1f;
            float[][] uv = {{0, v}, {u, v}, {u, 0}, {0, 0}};
            for (int c = 0; c < 4; c++) {
                int o = (f * 4 + c) * 8;
                vertices[o] = face[3 + c * 3];
                vertices[o + 1] = face[4 + c * 3];
                vertices[o + 2] = face[5 + c * 3];
                vertices[o + 3] = face[0];
                vertices[o + 4] = face[1];
                vertices[o + 5] = face[2];
                vertices[o + 6] = uv[c][0];
                vertices[o + 7] = uv[c][1];
            }
            int i = f * 6, b = f * 4;
            indices[i] = (short) b;
            indices[i + 1] = (short) (b + 1);
            indices[i + 2] = (short) (b + 2);
            indices[i + 3] = (short) b;
            indices[i + 4] = (short) (b + 2);
            indices[i + 5] = (short) (b + 3);
        }
        return new ArGl.Mesh(vertices, indices);
    }

    /** A unit quad in the XY plane facing +Z (texture v grows downwards). */
    private static ArGl.Mesh quad() {
        float[] vertices = {
            -0.5f, -0.5f, 0f, 0f, 0f, 1f, 0f, 1f,
            0.5f, -0.5f, 0f, 0f, 0f, 1f, 1f, 1f,
            0.5f, 0.5f, 0f, 0f, 0f, 1f, 1f, 0f,
            -0.5f, 0.5f, 0f, 0f, 0f, 1f, 0f, 0f,
        };
        return new ArGl.Mesh(vertices, new short[] {0, 1, 2, 0, 2, 3});
    }

    /**
     * A disc of the given radius standing out thick from its back (z 0) towards
     * +Z: its face shows the square texture's inscribed circle; its rim takes
     * the texture's edge (the seal's dark ring).
     */
    private static ArGl.Mesh disc(float radius, float thick, int segments) {
        int faceVerts = segments + 2;
        int rimVerts = (segments + 1) * 2;
        float[] vertices = new float[(faceVerts + rimVerts) * 8];
        short[] indices = new short[segments * 3 + segments * 6];
        int o = 0;
        vertices[o++] = 0f; vertices[o++] = 0f; vertices[o++] = thick;
        vertices[o++] = 0f; vertices[o++] = 0f; vertices[o++] = 1f;
        vertices[o++] = 0.5f; vertices[o++] = 0.5f;
        for (int s = 0; s <= segments; s++) {
            double a = 2 * Math.PI * s / segments;
            float c = (float) Math.cos(a), n = (float) Math.sin(a);
            vertices[o++] = c * radius; vertices[o++] = n * radius; vertices[o++] = thick;
            vertices[o++] = 0f; vertices[o++] = 0f; vertices[o++] = 1f;
            vertices[o++] = 0.5f + 0.5f * c; vertices[o++] = 0.5f - 0.5f * n;
        }
        for (int s = 0; s <= segments; s++) {
            double a = 2 * Math.PI * s / segments;
            float c = (float) Math.cos(a), n = (float) Math.sin(a);
            for (int k = 0; k < 2; k++) {
                vertices[o++] = c * radius; vertices[o++] = n * radius; vertices[o++] = k == 0 ? thick : 0f;
                vertices[o++] = c; vertices[o++] = n; vertices[o++] = 0f;
                vertices[o++] = 0.5f + 0.49f * c; vertices[o++] = 0.5f - 0.49f * n;
            }
        }
        int i = 0;
        for (int s = 0; s < segments; s++) {
            indices[i++] = 0;
            indices[i++] = (short) (1 + s);
            indices[i++] = (short) (2 + s);
        }
        for (int s = 0; s < segments; s++) {
            int a = faceVerts + s * 2;
            indices[i++] = (short) a;
            indices[i++] = (short) (a + 1);
            indices[i++] = (short) (a + 3);
            indices[i++] = (short) a;
            indices[i++] = (short) (a + 3);
            indices[i++] = (short) (a + 2);
        }
        return new ArGl.Mesh(vertices, indices);
    }
}
