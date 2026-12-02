package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The Village of Southampton seal, retold (Jeremy's piece, 2026-11-29). The seal is on signs
 * and bins all over downtown Southampton: a Native man and a colonist face each other on a beach,
 * with a ship and a rowboat behind them, and "VILLAGE OF SOUTHAMPTON, N.Y." and "Settled 1640 •
 * 1894 Incorporated" round them. When AR finds it (ArActivity, an ARCore augmented image), this
 * plays over it, drawn on a Canvas each frame:
 * <ul>
 *   <li>it starts as the seal itself, so at first nothing seems to change;
 *   <li>the ring's words turn, in a sweep round the ring, to SHINNECOCK LAND and "Here Before
 *       1640 • 1894 Still Here", and the year counts up to this one;
 *   <li>the two figures turn and walk out of the seal, left and right;
 *   <li>Shinnecock people come onto the beach: most crowd the shore facing the ship, waving
 *       goodbye, on either side of a bare path down the middle; one fire is lit and a circle
 *       dances round it clockwise (sunwise);
 *   <li>the rowboat comes in to the end of the path; the last colonist walks down it, boards,
 *       and is rowed out to the ship, which sails away over the horizon;
 *   <li>the people keep waving and dancing.
 * </ul>
 * Its pictures are cut from Jeremy's photo of the seal (research-workflow/ar-southampton-seal-20261129):
 * the seal itself (also ARCore's reference image), the scene with the figures, ship and rowboat
 * painted out and the ring blank, and those four as cut-outs. seal.json says where they, the
 * circles, the horizon and the shore are (1024 px square).
 */
final class ArSealStory {
    // The seal comes in two prints: the older white ring with black words, and the newer red
    // ring with white words outlined dark (Jeremy's photo, 2026-11-30; red_assets.py). Their
    // paintings are the same and sit the same in their pictures, so one geometry (seal.json)
    // fits both; each has its own photo and blank.
    static final int WHITE = 0;
    static final int RED = 1;
    private static final String[] PHOTOS = {"seal-photo.jpg", "seal-photo-red.jpg"};
    private static final String[] BLANKS = {"seal-blank.jpg", "seal-blank-red.jpg"};

    /**
     * A picture ARCore looks for: a print's whole seal, or a part of it (its left or right half,
     * or the painting alone), so a seal still turns up when part of it is peeled, torn, scratched
     * or painted over. x, y, w and h are the part's place in the 1024 px picture.
     */
    static final class Target {
        final String name;
        final int look;
        final int x, y, w, h;

        Target(String name, int look, int x, int y, int w, int h) {
            this.name = name;
            this.look = look;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        int area() {
            return w * h;
        }
    }

    static final Target[] TARGETS = {
        new Target("southampton-seal", WHITE, 0, 0, 1024, 1024),
        new Target("southampton-seal-red", RED, 0, 0, 1024, 1024),
        new Target("southampton-seal-white-left", WHITE, 0, 0, 560, 1024),
        new Target("southampton-seal-red-left", RED, 0, 0, 560, 1024),
        new Target("southampton-seal-white-right", WHITE, 464, 0, 560, 1024),
        new Target("southampton-seal-red-right", RED, 464, 0, 560, 1024),
        new Target("southampton-seal-white-painting", WHITE, 133, 161, 752, 752),
        new Target("southampton-seal-red-painting", RED, 133, 161, 752, 752),
    };

    // The red print as stuck on the Village's garbage cans is 14.5 inches across its red ring
    // (Jeremy, 2026-12-01), and the ring's outer edge is 502 px from the middle of the 1024 px
    // picture (seal.json). The white print's size isn't known.
    private static final float RED_RING_M = 14.5f * 0.0254f;
    private static final float RING_RADIUS_PX = 502f;

    /**
     * How wide the target's part of the seal is printed, in metres, or 0 when not known. ARCore
     * finds a picture of known size sooner, and still refines the size it is given, so a red
     * seal printed bigger or smaller elsewhere is still found.
     */
    static float printedWidth(Target target) {
        return target.look == RED ? target.w * RED_RING_M / (2f * RING_RADIUS_PX) : 0f;
    }

    /** The target ARCore calls name, or null. */
    static Target target(String name) {
        for (Target target : TARGETS) if (target.name.equals(name)) return target;
        return null;
    }

    // Where on the ring (px from the seal's middle, 1024 px picture) its colour is read to tell the
    // prints apart: inside the words' band and just outside it, clear of the painting's edge.
    static final float[] RING_SAMPLES = {440f, 487f};
    static final String TEXTURE = "seal:story";
    static final int SIZE = 1024;
    private static final String DIR = "ar/seal/";

    // When things happen (seconds since the seal was first seen).
    static final float SWAP0 = 1.6f, SWAP1 = 2.1f;      // the photo gives way to the drawn seal
    static final float WIPE0 = 2.1f, WIPE1 = 4.3f;      // the ring's words change: the old fade, the new come letter by letter
    // The old words fade out over this long, then the new letters come in, each over LETTER_S.
    private static final float FADE_OUT_S = 0.55f;
    private static final float LETTER_S = 0.3f;
    // As the drawn seal takes over, it grows this much bigger than the print and takes a dark
    // edge, as the sticker has: it covers the print's own edge wherever ARCore's fit is a little off.
    static final float GROW = 0.03f;
    private static final int EDGE = Color.rgb(26, 22, 22);
    static final float COUNT0 = 4.3f, COUNT1 = 6.2f;    // the year counts up
    static final float LEAVE0 = 5.4f, LEAVE1 = 9.6f;    // the two figures walk out
    static final float ARRIVE0 = 8.6f;                  // the people come onto the beach
    static final float FIRE0 = 10.4f;                   // the fire is lit
    static final float DANCE0 = 12.0f;                  // the circle starts dancing
    static final float BOAT_IN0 = 11.8f, BOAT_IN1 = 15.6f;
    static final float WALK0 = 13.8f, WALK1 = 19.0f;    // the last colonist down the path
    static final float BOAT_OUT0 = 19.6f, BOAT_OUT1 = 30.0f;
    static final float SAIL0 = 30.4f, SAIL1 = 46.0f;
    static final float END = 48f;

    private final Resources resources;
    private final Bitmap[] photos = new Bitmap[2];
    private final Bitmap[] blanks = new Bitmap[2];
    // The print drawn now (setLook), and its photo and blank.
    private int look = -1;
    private Bitmap photo;
    private Bitmap blank;
    private final Bitmap nativeFigure;
    private final Bitmap colonist;
    private final Bitmap rowboat;
    private final Bitmap ship;
    private final RectF nativeBox;
    private final RectF colonistBox;
    private final RectF rowboatBox;
    private final RectF shipBox;
    private final float ix, iy, ir;  // the scene's circle
    private final float ox, oy, or;  // the seal's edge
    private final float horizonA, horizonB, beachA, beachB;

    private final Path outer = new Path();
    private final Path inner = new Path();
    private final Path ring = new Path();
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bottomText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final Matrix matrix = new Matrix();
    private final List<Person> people = new ArrayList<>();
    private final List<Person> dancers = new ArrayList<>();
    // The fire and the dance circle round it, on the left of the beach.
    private final float fireX = 362f, fireY = 846f, danceRx = 70f, danceRy = 18f;

    ArSealStory(Resources resources) throws IOException {
        this.resources = resources;
        nativeFigure = image(resources, "sprite-native.webp");
        colonist = image(resources, "sprite-colonist.webp");
        rowboat = image(resources, "sprite-rowboat.webp");
        ship = image(resources, "sprite-ship.webp");
        try {
            JSONObject geo = new JSONObject(text(resources, "seal.json"));
            JSONArray in = geo.getJSONArray("inner");
            JSONArray out = geo.getJSONArray("outer");
            ix = (float) in.getDouble(0); iy = (float) in.getDouble(1); ir = (float) in.getDouble(2);
            ox = (float) out.getDouble(0); oy = (float) out.getDouble(1); or = (float) out.getDouble(2);
            horizonA = (float) geo.getJSONArray("horizon").getDouble(0);
            horizonB = (float) geo.getJSONArray("horizon").getDouble(1);
            beachA = (float) geo.getJSONArray("beach").getDouble(0);
            beachB = (float) geo.getJSONArray("beach").getDouble(1);
            JSONObject sprites = geo.getJSONObject("sprites");
            nativeBox = box(sprites.getJSONArray("native"));
            colonistBox = box(sprites.getJSONArray("colonist"));
            rowboatBox = box(sprites.getJSONArray("rowboat"));
            shipBox = box(sprites.getJSONArray("ship"));
        } catch (Exception error) {
            throw new IOException("seal.json unreadable", error);
        }
        outer.addCircle(ox, oy, or + 3f, Path.Direction.CW);
        inner.addCircle(ix, iy, ir - 1f, Path.Direction.CW);
        ring.addCircle(ox, oy, or + 3f, Path.Direction.CW);
        ring.addCircle(ix, iy, ir + 5f, Path.Direction.CCW);
        ring.setFillType(Path.FillType.EVEN_ODD);
        topText.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        bottomText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        bottomText.setFontFeatureSettings("tnum");
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        cast();
        setLook(WHITE);
    }

    /** A target's picture for ARCore: its print as photographed (a 1024 px square), or the part of it. */
    static Bitmap reference(Resources resources, Target target) throws IOException {
        Bitmap photo = image(resources, PHOTOS[target.look]);
        if (target.w == SIZE && target.h == SIZE) return photo;
        Bitmap part = Bitmap.createBitmap(photo, target.x, target.y, target.w, target.h);
        photo.recycle();
        return part;
    }

    private static final int INK = Color.rgb(28, 29, 23);
    // The new words' fill and outline on each print (0: no outline), as its own are printed.
    private static final int[] WORDS = {INK, Color.rgb(250, 248, 242)};
    private static final int[] WORD_EDGES = {0, Color.rgb(34, 26, 28)};

    /** Draws as the white or the red print (WHITE, RED) from the next frame on. */
    void setLook(int which) throws IOException {
        if (which == look) return;
        if (photos[which] == null) {
            photos[which] = image(resources, PHOTOS[which]);
            blanks[which] = image(resources, BLANKS[which]);
        }
        look = which;
        photo = photos[which];
        blank = blanks[which];
        topText.setColor(WORDS[which]);
        bottomText.setColor(WORDS[which]);
    }

    // ---- The people ----

    /** Someone on the beach: where they end up, how they look, and how they wave or dance. */
    private static final class Person {
        float x, y, h;
        int skin, hair, top, bottom, accent, accent2;
        boolean skirt, shawl, braids, feather, ribbons, child, gray;
        int wave;          // the waving arm: -1 left, 1 right, 0 none
        float phase, speed;
        boolean fromLeft;
        float delay;       // seconds after ARRIVE0 they set off
        int style;         // dancers: 0 shawl, 1 bustle, 2 jingle dress
        float angle;       // dancers: where on the circle they start (radians)
    }

    private static final int[] SKIN = {Color.rgb(141, 92, 62), Color.rgb(160, 108, 74), Color.rgb(122, 78, 52), Color.rgb(176, 124, 88),
        Color.rgb(104, 66, 45)};
    private static final int[] HAIR = {Color.rgb(24, 19, 16), Color.rgb(36, 26, 20), Color.rgb(18, 16, 15), Color.rgb(52, 38, 28)};
    private static final int[] CLOTH = {Color.rgb(176, 36, 44), Color.rgb(32, 74, 140), Color.rgb(236, 190, 40), Color.rgb(28, 112, 84),
        Color.rgb(116, 44, 120), Color.rgb(222, 222, 214), Color.rgb(30, 30, 34), Color.rgb(212, 96, 34), Color.rgb(64, 150, 176),
        Color.rgb(140, 102, 62)};

    /** The crowd and the dancers, the same every time (a fixed seed). */
    private void cast() {
        Random random = new Random(1640);
        // Along the shore both sides of the path, then fuller rows in front on the right and by the path on the left.
        List<float[]> spots = new ArrayList<>();
        for (float x = 262f; x < 772f; x += 21f + random.nextFloat() * 7f) {
            spots.add(new float[] {x, beach(x) + 8f + random.nextFloat() * 7f});
        }
        for (float x = 560f; x < 712f; x += 24f + random.nextFloat() * 8f) spots.add(new float[] {x, 832f + random.nextFloat() * 14f});
        for (float x = 572f; x < 668f; x += 30f + random.nextFloat() * 8f) spots.add(new float[] {x, 866f + random.nextFloat() * 10f});
        for (float x = 412f; x < 474f; x += 24f + random.nextFloat() * 6f) spots.add(new float[] {x, 838f + random.nextFloat() * 16f});
        for (float[] spot : spots) {
            if (inside(spot[0], spot[1]) > -6f) continue;  // not right at the circle's edge
            if (onPath(spot[0], spot[1])) continue;  // the bare path, open wide at the shore for the boat
            float dx = (spot[0] - fireX) / 124f, dy = (spot[1] - fireY) / 52f;
            if (spot[1] > 812f && dx * dx + dy * dy < 1f) continue;  // room for the dance circle
            Person p = new Person();
            p.x = spot[0];
            p.y = spot[1];
            p.child = random.nextFloat() < 0.18f;
            p.h = height(p.y) * (p.child ? 0.62f : 0.92f + random.nextFloat() * 0.16f);
            dress(p, random);
            p.wave = random.nextFloat() < 0.8f ? (random.nextBoolean() ? 1 : -1) : 0;
            p.phase = random.nextFloat() * 6.28f;
            p.speed = 5.5f + random.nextFloat() * 3f;
            p.fromLeft = p.x < 512f;
            p.delay = random.nextFloat() * 2.6f + Math.abs(p.x - 512f) / 400f;
            people.add(p);
        }
        for (int i = 0; i < 7; i++) {
            Person d = new Person();
            d.style = i % 3;
            d.angle = (float) (i * Math.PI * 2 / 7);
            d.h = height(fireY) * (0.74f + random.nextFloat() * 0.1f);
            dress(d, random);
            d.skirt = d.style != 1;
            d.shawl = d.style == 0;
            d.feather = d.style == 1;
            d.phase = random.nextFloat() * 6.28f;
            d.fromLeft = true;
            d.delay = 0.3f + i * 0.25f;
            dancers.add(d);
        }
    }

    private void dress(Person p, Random random) {
        p.skin = SKIN[random.nextInt(SKIN.length)];
        p.gray = !p.child && random.nextFloat() < 0.12f;
        p.hair = p.gray ? Color.rgb(170, 168, 164) : HAIR[random.nextInt(HAIR.length)];
        p.top = CLOTH[random.nextInt(CLOTH.length)];
        p.bottom = random.nextFloat() < 0.5f ? Color.rgb(46, 52, 70) : CLOTH[random.nextInt(CLOTH.length)];
        p.accent = CLOTH[random.nextInt(CLOTH.length)];
        p.accent2 = CLOTH[random.nextInt(CLOTH.length)];
        p.skirt = random.nextFloat() < 0.45f;
        p.shawl = p.skirt && random.nextFloat() < 0.5f;
        p.braids = random.nextFloat() < 0.55f;
        p.feather = !p.skirt && random.nextFloat() < 0.3f;
        p.ribbons = !p.skirt && random.nextFloat() < 0.6f;
    }

    /** Whether (x, y) is on the bare path: from the shore, wide enough for the boat, narrowing to the foot of the scene. */
    private static boolean onPath(float x, float y) {
        float k = Math.max(0f, Math.min(1f, (y - 796f) / 117f));
        float half = 108f + (42f - 108f) * k;
        return Math.abs(x - 514f) < half;
    }

    /** How tall someone standing at y looks (the beach is seen from above and in front). */
    private static float height(float y) {
        return 74f + (y - 790f) * 1.05f;
    }

    private float beach(float x) {
        return beachA + beachB * x;
    }

    private float horizon(float x) {
        return horizonA + horizonB * x;
    }

    /** How far a point is outside the scene's circle (below zero: inside). */
    private float inside(float x, float y) {
        return (float) Math.hypot(x - ix, y - iy) - ir;
    }

    /** Where the circle's edge is on row y, on the left (side -1) or right (1). */
    private float edge(float y, int side) {
        float d = (float) Math.sqrt(Math.max(0f, ir * ir - (y - iy) * (y - iy)));
        return ix + side * d;
    }

    // ---- Drawing ----

    /** The frame at time t (seconds since the seal was found), year being this one. */
    void draw(Canvas canvas, float t, int year) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        canvas.save();
        canvas.clipPath(outer);
        if (t < SWAP0) {
            canvas.drawBitmap(photo, 0f, 0f, bitmapPaint);
            canvas.restore();
            return;
        }
        canvas.drawBitmap(blank, 0f, 0f, bitmapPaint);
        canvas.save();
        canvas.clipPath(inner);
        drawScene(canvas, t);
        canvas.restore();
        drawRing(canvas, t, year);
        drawLeaving(canvas, t);
        if (t < SWAP1) {
            bitmapPaint.setAlpha(Math.round(255 * (1f - smooth(SWAP0, SWAP1, t))));
            canvas.drawBitmap(photo, 0f, 0f, bitmapPaint);
            bitmapPaint.setAlpha(255);
        }
        canvas.restore();
        drawEdge(canvas, t);
    }

    // -- The ring --

    /** How much bigger than the print the story is drawn at time t: from 1 as the drawn seal takes over, to 1 + GROW. */
    static float grow(float t) {
        return 1f + GROW * smooth(SWAP0, SWAP1, t);
    }

    /**
     * The ring's words change cleanly (Jeremy, 2026-12-01: a sweep round the ring cut through
     * letters, half SOUTHAMPTON and half SHINNECOCK): the seal's own words fade off the blank
     * ring, then SHINNECOCK LAND and the line below it come in a letter at a time, each fading
     * in whole.
     */
    private void drawRing(Canvas canvas, float t, int year) {
        if (t < WIPE0 + FADE_OUT_S) {
            float old = 1f - smooth(WIPE0, WIPE0 + FADE_OUT_S, t);
            canvas.save();
            canvas.clipPath(ring);
            bitmapPaint.setAlpha(Math.round(255 * old));
            canvas.drawBitmap(photo, 0f, 0f, bitmapPaint);
            bitmapPaint.setAlpha(255);
            canvas.restore();
        }
        float start = WIPE0 + FADE_OUT_S * 0.8f;
        if (t <= start) return;
        int shown = 1894;
        if (t > COUNT0) shown = 1894 + Math.round((year - 1894) * easeInOut(clamp01((t - COUNT0) / (COUNT1 - COUNT0))));
        String top = "SHINNECOCK LAND";
        String bottom = "Here Before 1640 • " + shown + " Still Here";
        // One letter after another, the top line and then the one below, over the rest of the change.
        int letters = top.length() + bottom.length();
        float step = (WIPE1 - start - LETTER_S) / Math.max(1, letters - 1);
        arcText(canvas, top, topText, 86f, 408f, 146f, true, t, start, step);
        arcText(canvas, bottom, bottomText, 44f, 482f, 140f, false, t, start + step * top.length(), step);
    }

    /** The dark edge round the drawn seal, as the sticker has, coming in as the drawn seal takes over. */
    private void drawEdge(Canvas canvas, float t) {
        float in = smooth(SWAP0, SWAP1, t);
        if (in <= 0f) return;
        float outside = Math.min(Math.min(ox, oy), Math.min(SIZE - ox, SIZE - oy)) - 0.5f;
        float from = or - 4f;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(outside - from);
        stroke.setColor(EDGE);
        stroke.setAlpha(Math.round(240 * in));
        canvas.drawCircle(ox, oy, (from + outside) / 2f, stroke);
        stroke.setAlpha(255);
    }

    /**
     * Words round the ring, centred on its top (outward, reading left to right) or its foot
     * (inward, reading left to right), at radius from the seal's centre, spread over about
     * spread degrees by their letter spacing; each letter fading in whole, the first from time
     * from, the next step seconds later.
     */
    private void arcText(Canvas canvas, String words, Paint paint, float size, float radius, float spread, boolean top,
                         float t, float from, float step) {
        paint.setTextSize(size);
        float target = (float) Math.toRadians(spread) * radius;
        float spacing = 0f;
        paint.setLetterSpacing(0f);
        float width = paint.measureText(words);
        if (width < target) {
            spacing = (target - width) / (size * Math.max(1, words.length() - 1));
            paint.setLetterSpacing(Math.min(0.6f, spacing));
            width = paint.measureText(words);
        }
        float sweep = (float) Math.toDegrees(width / radius);
        rect.set(ox - radius, oy - radius, ox + radius, oy + radius);
        Path arc = new Path();
        if (top) arc.addArc(rect, -90f - sweep / 2f, sweep);
        else arc.addArc(rect, 90f + sweep / 2f, -sweep);
        int edge = WORD_EDGES[look];
        int color = paint.getColor();
        for (int i = 0; i < words.length(); i++) {
            float shown = clamp01((t - from - i * step) / LETTER_S);
            if (shown <= 0f) break;
            if (words.charAt(i) == ' ') continue;
            String letter = words.substring(i, i + 1);
            float at = paint.measureText(words, 0, i);
            int alpha = Math.round(255 * shown * shown * (3f - 2f * shown));
            if (edge != 0) {
                // The red print's words are outlined: the outline first, the letter over it.
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(size * 0.1f);
                paint.setColor(edge);
                paint.setAlpha(alpha);
                canvas.drawTextOnPath(letter, arc, at, 0f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(color);
            paint.setAlpha(alpha);
            canvas.drawTextOnPath(letter, arc, at, 0f, paint);
        }
        paint.setColor(color);
    }

    // -- The two figures leaving --

    private void drawLeaving(Canvas canvas, float t) {
        figure(canvas, nativeFigure, nativeBox, t, -1, LEAVE0);
        figure(canvas, colonist, colonistBox, t, 1, LEAVE0 + 0.35f);
    }

    /**
     * One of the seal's figures: standing as painted, then turning (a flip, as a paper figure
     * turns) and walking out of the seal on its side (-1 left, 1 right), bobbing with each step.
     */
    private void figure(Canvas canvas, Bitmap sprite, RectF box, float t, int side, float start) {
        if (t < start) {
            canvas.drawBitmap(sprite, null, box, bitmapPaint);
            return;
        }
        float walk = t - start;
        float turn = clamp01(walk / 0.35f);
        float faceX = turn < 0.5f ? 1f - 2f * turn : -(2f * turn - 1f);
        float along = Math.max(0f, walk - 0.35f);
        float distance = 420f * easeIn(clamp01(along / (LEAVE1 - start - 0.35f)));
        if (distance > 400f) return;
        float steps = along * 1.9f;
        float bob = along > 0f ? -(float) Math.abs(Math.sin(Math.PI * steps)) * 7f : 0f;
        float tilt = along > 0f ? (float) Math.sin(Math.PI * steps) * 1.6f : 0f;
        float footX = box.centerX();
        float footY = box.bottom;
        matrix.reset();
        matrix.setRectToRect(new RectF(0, 0, sprite.getWidth(), sprite.getHeight()), box, Matrix.ScaleToFit.FILL);
        matrix.postScale(Math.abs(faceX) < 0.04f ? 0.04f : faceX, 1f, footX, footY);
        matrix.postRotate(tilt, footX, footY);
        matrix.postTranslate(side * distance, bob);
        canvas.drawBitmap(sprite, matrix, bitmapPaint);
    }

    // -- The scene --

    private final List<float[]> order = new ArrayList<>();

    private void drawScene(Canvas canvas, float t) {
        drawShip(canvas, t);
        float[] boat = boat(t);
        if (boat != null && boat[1] < 790f) drawBoat(canvas, boat);
        // Everyone on the beach, back to front.
        order.clear();
        for (int i = 0; i < people.size(); i++) {
            float[] at = arrival(people.get(i), t);
            if (at != null) order.add(new float[] {at[1], 0, i, at[0], at[2]});
        }
        if (t >= ARRIVE0) {
            for (int i = 0; i < dancers.size(); i++) {
                float[] at = dancerAt(dancers.get(i), t);
                if (at != null) order.add(new float[] {at[1], 1, i, at[0], at[2]});
            }
        }
        if (t >= FIRE0) order.add(new float[] {fireY, 2, 0, fireX, 0});
        if (boat != null && boat[1] >= 790f) order.add(new float[] {boat[1], 3, 0, 0, 0});
        float[] last = lastColonist(t);
        if (last != null) order.add(new float[] {last[1], 4, 0, last[0], last[2]});
        Collections.sort(order, (a, b) -> Float.compare(a[0], b[0]));
        for (float[] o : order) {
            switch ((int) o[1]) {
                case 0: {
                    Person p = people.get((int) o[2]);
                    boolean walking = o[4] > 0f;
                    person(canvas, p, o[3], o[0], p.h, t, walking ? o[4] : -1f, walking ? 0f : waving(t));
                    break;
                }
                case 1: {
                    Person d = dancers.get((int) o[2]);
                    dancer(canvas, d, o[3], o[0], t, o[4]);
                    break;
                }
                case 2:
                    fire(canvas, t);
                    break;
                case 3:
                    drawBoat(canvas, boat);
                    break;
                default:
                    walkerColonist(canvas, o[3], o[0], o[4], t);
                    break;
            }
        }
    }

    /** How hard the crowd waves: a little at first, most as the boat goes out and the ship leaves. */
    private static float waving(float t) {
        return 0.55f + 0.45f * smooth(BOAT_OUT0 - 1f, BOAT_OUT0 + 2f, t);
    }

    /** Where someone is: walking in from their side (x, y, walk phase) or standing (x, y, 0); null before they come. */
    private float[] arrival(Person p, float t) {
        float start = ARRIVE0 + p.delay;
        if (t < start) return null;
        float from = edge(p.y, p.fromLeft ? -1 : 1) + (p.fromLeft ? -40f : 40f);
        float distance = Math.abs(p.x - from);
        float duration = distance / 70f;
        float k = clamp01((t - start) / duration);
        if (k >= 1f) return new float[] {p.x, p.y, 0f};
        return new float[] {from + (p.x - from) * k, p.y, 0.001f + (t - start) * 2.2f};
    }

    /** A dancer: walking in to the circle, then round it clockwise; (x, y, step). */
    private float[] dancerAt(Person d, float t) {
        float start = ARRIVE0 + 0.6f + d.delay;
        if (t < start) return null;
        float circling = Math.max(0f, t - DANCE0);
        double angle = d.angle + circling * (Math.PI * 2 / 18.0) * smooth(DANCE0, DANCE0 + 2f, t);
        float cx = fireX + danceRx * (float) Math.cos(angle);
        float cy = fireY + danceRy * (float) Math.sin(angle);
        float from = edge(cy, -1) - 40f;
        float duration = Math.abs(cx - from) / 75f;
        float k = clamp01((t - start) / duration);
        return new float[] {from + (cx - from) * k, cy, (t - start) * 2.4f};
    }

    /** The rowboat: (x of its middle, y of its keel, scale, rock degrees), null once it is aboard. */
    private float[] boat(float t) {
        float baseX = rowboatBox.centerX(), baseY = rowboatBox.bottom - 4f;
        float rock = (float) Math.sin(t * 2.4f) * 1.3f;
        float shoreX = 514f, shoreY = beach(514f) - 1f;
        if (t < BOAT_IN0) return new float[] {baseX, baseY + (float) Math.sin(t * 1.3f), 1f, rock * 0.5f};
        if (t < BOAT_IN1) {
            float k = easeInOut(clamp01((t - BOAT_IN0) / (BOAT_IN1 - BOAT_IN0)));
            return new float[] {baseX + (shoreX - baseX) * k, baseY + (shoreY - baseY) * k, 1f + 0.28f * k, rock};
        }
        if (t < BOAT_OUT0) return new float[] {shoreX, shoreY + (float) Math.sin(t * 1.7f) * 0.8f, 1.28f, rock * 0.4f};
        float shipX = shipBox.left + 0.3f * shipBox.width(), shipY = shipBox.bottom - 6f;
        float k = clamp01((t - BOAT_OUT0) / (BOAT_OUT1 - BOAT_OUT0));
        if (k >= 1f) return null;
        float e = easeInOut(k);
        // Shrinks as it goes out (it is getting farther away), and is gone alongside the ship.
        float scale = 1.28f * (float) Math.pow(0.24f / 1.28f, e);
        return new float[] {shoreX + (shipX - shoreX) * e, shoreY + (shipY - shoreY) * e, scale, rock, 1f - smooth(0.9f, 1f, k)};
    }

    private void drawBoat(Canvas canvas, float[] b) {
        float w = rowboatBox.width() * b[2], h = rowboatBox.height() * b[2];
        rect.set(b[0] - w / 2f, b[1] - h + 4f * b[2], b[0] + w / 2f, b[1] + 4f * b[2]);
        canvas.save();
        canvas.rotate(b[3], b[0], b[1]);
        if (b.length > 4) bitmapPaint.setAlpha(Math.round(255 * b[4]));
        canvas.drawBitmap(rowboat, null, rect, bitmapPaint);
        bitmapPaint.setAlpha(255);
        canvas.restore();
    }

    /** The ship: rocking at anchor, then sailing off to the right over the horizon. */
    private void drawShip(Canvas canvas, float t) {
        float footX = shipBox.centerX(), footY = shipBox.bottom - 6f;
        float k = clamp01((t - SAIL0) / (SAIL1 - SAIL0));
        if (k >= 1f) return;
        float e = easeIn(k);
        float x = footX + 210f * e;
        float y = footY + (horizon(x) + 3f - footY) * e;
        float scale = 1f - 0.72f * e;
        float alpha = 1f - smooth(0.78f, 1f, k);
        canvas.save();
        canvas.translate(x, y + (float) Math.sin(t * 0.9f) * 1.2f);
        canvas.rotate((float) Math.sin(t * 0.75f) * 0.8f);
        canvas.scale(scale, scale);
        rect.set(shipBox.left - footX, shipBox.top - footY, shipBox.right - footX, shipBox.bottom - footY);
        bitmapPaint.setAlpha(Math.round(255 * alpha));
        canvas.drawBitmap(ship, null, rect, bitmapPaint);
        bitmapPaint.setAlpha(255);
        canvas.restore();
    }

    /** The last colonist: (x, y, step), walking up the path from the foot of the scene to the boat; null when aboard. */
    private float[] lastColonist(float t) {
        if (t < WALK0 || t > WALK1 + 0.6f) return null;
        float k = clamp01((t - WALK0) / (WALK1 - WALK0));
        float y = 932f + (beach(512f) + 4f - 932f) * k;
        return new float[] {512f + (float) Math.sin(k * 3f) * 3f, y, k < 1f ? (t - WALK0) * 1.8f : 0f};
    }

    /** Him from behind: black hat, grey coat and breeches, as on the seal; he shrinks as he goes, and steps into the boat. */
    private void walkerColonist(Canvas canvas, float x, float y, float step, float t) {
        float h = height(y) * 1.02f;
        float gone = clamp01((t - WALK1) / 0.6f);
        if (gone >= 1f) return;
        int alpha = Math.round(255 * (1f - gone));
        float bob = step > 0f ? -(float) Math.abs(Math.sin(Math.PI * step)) * 0.02f * h : 0f;
        y += bob;
        float swing = step > 0f ? (float) Math.sin(Math.PI * step) * 0.025f * h : 0f;
        int coat = Color.rgb(84, 86, 96), breeches = Color.rgb(102, 104, 114), black = Color.rgb(24, 24, 26);
        // Legs and shoes.
        leg(canvas, x - 0.045f * h, y - swing, h, breeches, black, alpha);
        leg(canvas, x + 0.045f * h, y + swing, h, breeches, black, alpha);
        // Coat with its skirts.
        path.reset();
        path.moveTo(x - 0.15f * h, y - 0.82f * h);
        path.lineTo(x + 0.15f * h, y - 0.82f * h);
        path.lineTo(x + 0.17f * h, y - 0.4f * h);
        path.lineTo(x - 0.17f * h, y - 0.4f * h);
        path.close();
        fillPath(canvas, coat, alpha);
        // Arms at his sides.
        arm(canvas, x - 0.16f * h, y - 0.8f * h, x - 0.18f * h, y - 0.5f * h, h, coat, Color.rgb(222, 196, 170), alpha);
        arm(canvas, x + 0.16f * h, y - 0.8f * h, x + 0.18f * h, y - 0.5f * h, h, coat, Color.rgb(222, 196, 170), alpha);
        // White collar, head (hair at the back), hat.
        fill.setColor(Color.rgb(232, 232, 226));
        fill.setAlpha(alpha);
        rect.set(x - 0.11f * h, y - 0.86f * h, x + 0.11f * h, y - 0.8f * h);
        canvas.drawRoundRect(rect, 0.03f * h, 0.03f * h, fill);
        fill.setColor(Color.rgb(96, 70, 48));
        fill.setAlpha(alpha);
        canvas.drawCircle(x, y - 0.91f * h, 0.066f * h, fill);
        fill.setColor(black);
        fill.setAlpha(alpha);
        rect.set(x - 0.15f * h, y - 0.975f * h, x + 0.15f * h, y - 0.935f * h);
        canvas.drawOval(rect, fill);
        rect.set(x - 0.075f * h, y - 1.08f * h, x + 0.075f * h, y - 0.95f * h);
        canvas.drawRoundRect(rect, 0.02f * h, 0.02f * h, fill);
    }

    // -- People, drawn from behind (they face the water) --

    /**
     * Someone from behind at (x, y) (their feet), h tall: walking (step 0 up) or standing
     * (step below 0) and waving (wave 0 to 1, how hard).
     */
    private void person(Canvas canvas, Person p, float x, float y, float h, float t, float step, float wave) {
        boolean walking = step >= 0f;
        float bob = walking ? -(float) Math.abs(Math.sin(Math.PI * step)) * 0.025f * h : 0f;
        y += bob;
        float swing = walking ? (float) Math.sin(Math.PI * step) * 0.03f * h : 0f;
        int shoes = Color.rgb(58, 42, 30);
        // Legs (under a skirt, only the moccasins and a little legging show).
        leg(canvas, x - 0.045f * h, y - swing, h, p.skirt ? p.bottom : p.bottom, shoes, 255);
        leg(canvas, x + 0.045f * h, y + swing, h, p.skirt ? p.bottom : p.bottom, shoes, 255);
        if (p.skirt) skirt(canvas, p, x, y, h);
        // Back and shoulders.
        path.reset();
        path.moveTo(x - 0.15f * h, y - 0.8f * h);
        path.quadTo(x, y - 0.86f * h, x + 0.15f * h, y - 0.8f * h);
        path.lineTo(x + 0.12f * h, y - (p.skirt ? 0.52f : 0.47f) * h);
        path.lineTo(x - 0.12f * h, y - (p.skirt ? 0.52f : 0.47f) * h);
        path.close();
        fillPath(canvas, p.top, 255);
        if (p.ribbons) {
            // A ribbon shirt: ribbons across the yoke, their ends hanging down the back.
            fill.setColor(p.accent);
            rect.set(x - 0.14f * h, y - 0.765f * h, x + 0.14f * h, y - 0.74f * h);
            canvas.drawRect(rect, fill);
            fill.setColor(p.accent2);
            rect.set(x - 0.14f * h, y - 0.735f * h, x + 0.14f * h, y - 0.715f * h);
            canvas.drawRect(rect, fill);
            float flutter = (float) Math.sin(t * 3f + p.phase) * 0.012f * h;
            for (int i = -1; i <= 1; i++) {
                stroke.setStrokeWidth(0.016f * h);
                stroke.setColor(i == 0 ? p.accent2 : p.accent);
                canvas.drawLine(x + i * 0.07f * h, y - 0.72f * h, x + i * 0.07f * h + flutter, y - 0.6f * h, stroke);
            }
        }
        // Arms: one waving high over the head, or both at the sides.
        float sx = 0.14f * h, sy = y - 0.79f * h;
        if (p.wave != 0 && !walking) {
            int side = p.wave;
            arm(canvas, x - side * sx, sy, x - side * 0.17f * h, y - 0.5f * h, h, p.top, p.skin, 255);
            float sway = (float) Math.sin(t * p.speed + p.phase) * 0.05f * h * wave;
            float ex = x + side * 0.22f * h, ey = y - 0.98f * h;
            raisedArm(canvas, x + side * sx, sy, ex, ey, ex + side * 0.02f * h + sway, y - 1.13f * h, h, p.top, p.skin);
        } else {
            float arms = walking ? swing : 0f;
            arm(canvas, x - sx, sy, x - 0.17f * h - arms, y - 0.5f * h, h, p.top, p.skin, 255);
            arm(canvas, x + sx, sy, x + 0.17f * h + arms, y - 0.5f * h, h, p.top, p.skin, 255);
        }
        if (p.shawl) shawl(canvas, p, x, y, h, t, false, 0f);
        head(canvas, p, x, y, h);
    }

    private void leg(Canvas canvas, float x, float y, float h, int color, int shoe, int alpha) {
        fill.setColor(color);
        fill.setAlpha(alpha);
        rect.set(x - 0.042f * h, y - 0.5f * h, x + 0.042f * h, y - 0.025f * h);
        canvas.drawRoundRect(rect, 0.02f * h, 0.02f * h, fill);
        fill.setColor(shoe);
        fill.setAlpha(alpha);
        rect.set(x - 0.048f * h, y - 0.04f * h, x + 0.048f * h, y);
        canvas.drawRoundRect(rect, 0.02f * h, 0.02f * h, fill);
    }

    private void skirt(Canvas canvas, Person p, float x, float y, float h) {
        path.reset();
        path.moveTo(x - 0.13f * h, y - 0.54f * h);
        path.lineTo(x + 0.13f * h, y - 0.54f * h);
        path.lineTo(x + 0.19f * h, y - 0.1f * h);
        path.lineTo(x - 0.19f * h, y - 0.1f * h);
        path.close();
        fillPath(canvas, p.bottom == Color.rgb(46, 52, 70) ? p.accent2 : p.bottom, 255);
        // Ribbon bands near the hem.
        fill.setColor(p.accent);
        path.reset();
        path.moveTo(x - 0.178f * h, y - 0.2f * h);
        path.lineTo(x + 0.178f * h, y - 0.2f * h);
        path.lineTo(x + 0.181f * h, y - 0.175f * h);
        path.lineTo(x - 0.181f * h, y - 0.175f * h);
        path.close();
        canvas.drawPath(path, fill);
        fill.setColor(p.top);
        path.reset();
        path.moveTo(x - 0.183f * h, y - 0.16f * h);
        path.lineTo(x + 0.183f * h, y - 0.16f * h);
        path.lineTo(x + 0.186f * h, y - 0.14f * h);
        path.lineTo(x - 0.186f * h, y - 0.14f * h);
        path.close();
        canvas.drawPath(path, fill);
    }

    /**
     * A shawl over the shoulders with its fringe: hanging down the back, or (spread) held
     * out like wings by a dancer, its ends lifting with flutter.
     */
    private void shawl(Canvas canvas, Person p, float x, float y, float h, float t, boolean spread, float flutter) {
        path.reset();
        float top = y - 0.82f * h;
        if (!spread) {
            path.moveTo(x - 0.16f * h, top);
            path.lineTo(x + 0.16f * h, top);
            path.lineTo(x + 0.2f * h, y - 0.5f * h);
            path.lineTo(x, y - 0.44f * h);
            path.lineTo(x - 0.2f * h, y - 0.5f * h);
            path.close();
        } else {
            float lift = flutter * 0.08f * h;
            path.moveTo(x - 0.14f * h, top);
            path.lineTo(x + 0.14f * h, top);
            path.lineTo(x + 0.36f * h, y - 0.7f * h - lift);
            path.lineTo(x + 0.3f * h, y - 0.46f * h - lift * 0.5f);
            path.lineTo(x, y - 0.42f * h);
            path.lineTo(x - 0.3f * h, y - 0.46f * h + lift * 0.5f);
            path.lineTo(x - 0.36f * h, y - 0.7f * h + lift);
            path.close();
        }
        fillPath(canvas, p.accent, 255);
        // A band of the second colour inside its edge, and the fringe.
        stroke.setColor(p.accent2);
        stroke.setStrokeWidth(0.02f * h);
        canvas.drawPath(path, stroke);
        stroke.setColor(p.accent);
        stroke.setStrokeWidth(0.008f * h);
        float[] lows = spread
            ? new float[] {-0.3f, -0.46f, 0f, -0.42f, 0.3f, -0.46f}
            : new float[] {-0.2f, -0.5f, 0f, -0.44f, 0.2f, -0.5f};
        for (int i = 0; i < 2; i++) {
            float ax = x + lows[i * 2] * h, ay = y + lows[i * 2 + 1] * h;
            float bx = x + lows[i * 2 + 2] * h, by = y + lows[i * 2 + 3] * h;
            for (int k = 0; k <= 6; k++) {
                float u = k / 6f;
                float fx = ax + (bx - ax) * u, fy = ay + (by - ay) * u;
                float sway = (float) Math.sin(t * 5f + k + p.phase) * 0.01f * h;
                canvas.drawLine(fx, fy, fx + sway, fy + 0.07f * h, stroke);
            }
        }
    }

    /** The back of the head: hair, braids or a gathered bun, and a feather for some. */
    private void head(Canvas canvas, Person p, float x, float y, float h) {
        fill.setColor(p.skin);
        rect.set(x - 0.03f * h, y - 0.86f * h, x + 0.03f * h, y - 0.8f * h);
        canvas.drawRect(rect, fill);
        fill.setColor(p.hair);
        canvas.drawCircle(x, y - 0.905f * h, 0.068f * h, fill);
        if (p.braids) {
            stroke.setColor(p.hair);
            stroke.setStrokeWidth(0.026f * h);
            canvas.drawLine(x - 0.04f * h, y - 0.88f * h, x - 0.05f * h, y - 0.66f * h, stroke);
            canvas.drawLine(x + 0.04f * h, y - 0.88f * h, x + 0.05f * h, y - 0.66f * h, stroke);
            fill.setColor(p.accent);
            canvas.drawCircle(x - 0.05f * h, y - 0.66f * h, 0.016f * h, fill);
            canvas.drawCircle(x + 0.05f * h, y - 0.66f * h, 0.016f * h, fill);
        } else if (!p.child && p.skirt) {
            fill.setColor(p.hair);
            canvas.drawCircle(x, y - 0.86f * h, 0.04f * h, fill);
        }
        if (p.feather) {
            canvas.save();
            canvas.rotate(12f, x + 0.03f * h, y - 0.94f * h);
            fill.setColor(Color.rgb(238, 234, 222));
            rect.set(x + 0.015f * h, y - 1.1f * h, x + 0.045f * h, y - 0.93f * h);
            canvas.drawOval(rect, fill);
            fill.setColor(Color.rgb(40, 32, 28));
            rect.set(x + 0.017f * h, y - 1.1f * h, x + 0.043f * h, y - 1.05f * h);
            canvas.drawOval(rect, fill);
            canvas.restore();
        }
    }

    /** An arm hanging to (hx, hy), its sleeve to the elbow and a hand. */
    private void arm(Canvas canvas, float sx, float sy, float hx, float hy, float h, int sleeve, int skin, int alpha) {
        stroke.setStrokeWidth(0.06f * h);
        stroke.setColor(sleeve);
        stroke.setAlpha(alpha);
        float mx = (sx + hx) / 2f, my = (sy + hy) / 2f;
        canvas.drawLine(sx, sy, mx, my, stroke);
        stroke.setColor(skin);
        stroke.setAlpha(alpha);
        stroke.setStrokeWidth(0.05f * h);
        canvas.drawLine(mx, my, hx, hy, stroke);
        fill.setColor(skin);
        fill.setAlpha(alpha);
        canvas.drawCircle(hx, hy, 0.03f * h, fill);
        stroke.setAlpha(255);
        fill.setAlpha(255);
    }

    /** A raised arm: shoulder (sx, sy) up to the elbow (sleeve), then the forearm up to the waving hand (wx, wy). */
    private void raisedArm(Canvas canvas, float sx, float sy, float ex, float ey, float wx, float wy, float h, int sleeve, int skin) {
        stroke.setStrokeWidth(0.06f * h);
        stroke.setColor(sleeve);
        canvas.drawLine(sx, sy, ex, ey, stroke);
        stroke.setColor(skin);
        stroke.setStrokeWidth(0.05f * h);
        canvas.drawLine(ex, ey, wx, wy, stroke);
        fill.setColor(skin);
        canvas.drawCircle(wx, wy, 0.034f * h, fill);
    }

    /** A dancer going round the fire (clockwise from above): shawl spread, a feather bustle, or a jingle dress. */
    private void dancer(Canvas canvas, Person d, float x, float y, float t, float step) {
        float h = height(y) * (d.h / height(fireY));
        float bounce = -(float) Math.abs(Math.sin(Math.PI * step)) * 0.05f * h;
        float flutter = (float) Math.sin(t * 4.2f + d.phase);
        float yy = y + bounce;
        float swing = (float) Math.sin(Math.PI * step) * 0.035f * h;
        int shoes = Color.rgb(58, 42, 30);
        leg(canvas, x - 0.045f * h, yy - swing, h, d.style == 1 ? Color.rgb(232, 226, 210) : d.bottom, shoes, 255);
        leg(canvas, x + 0.045f * h, yy + swing, h, d.style == 1 ? Color.rgb(232, 226, 210) : d.bottom, shoes, 255);
        if (d.style == 1) bustle(canvas, x, yy, h, flutter);
        if (d.skirt) skirt(canvas, d, x, yy, h);
        if (d.style == 2) jingles(canvas, x, yy, h, t);
        path.reset();
        path.moveTo(x - 0.15f * h, yy - 0.8f * h);
        path.quadTo(x, yy - 0.86f * h, x + 0.15f * h, yy - 0.8f * h);
        path.lineTo(x + 0.12f * h, yy - 0.5f * h);
        path.lineTo(x - 0.12f * h, yy - 0.5f * h);
        path.close();
        fillPath(canvas, d.top, 255);
        if (d.style == 0) {
            // Arms out under the spread shawl.
            arm(canvas, x - 0.14f * h, yy - 0.78f * h, x - 0.34f * h, yy - 0.7f * h + flutter * 0.03f * h, h, d.top, d.skin, 255);
            arm(canvas, x + 0.14f * h, yy - 0.78f * h, x + 0.34f * h, yy - 0.7f * h - flutter * 0.03f * h, h, d.top, d.skin, 255);
            shawl(canvas, d, x, yy, h, t, true, flutter);
        } else {
            float lift = (float) Math.sin(Math.PI * step + 1f) * 0.05f * h;
            arm(canvas, x - 0.14f * h, yy - 0.78f * h, x - 0.22f * h, yy - 0.56f * h - lift, h, d.top, d.skin, 255);
            arm(canvas, x + 0.14f * h, yy - 0.78f * h, x + 0.22f * h, yy - 0.56f * h + lift, h, d.top, d.skin, 255);
        }
        head(canvas, d, x, yy, h);
        if (d.style == 1) {
            // A roach on the head.
            fill.setColor(Color.rgb(168, 30, 36));
            rect.set(x - 0.02f * h, yy - 1.03f * h, x + 0.02f * h, yy - 0.9f * h);
            canvas.drawOval(rect, fill);
        }
    }

    /** A dancer's feather bustle on the back: a fan of white feathers with dark tips. */
    private void bustle(Canvas canvas, float x, float y, float h, float flutter) {
        float cx = x, cy = y - 0.55f * h;
        for (int i = 0; i < 11; i++) {
            float a = (float) Math.toRadians(-165 + i * 15 + flutter * 3f);
            float r = 0.24f * h;
            float tx = cx + (float) Math.cos(a) * r, ty = cy + (float) Math.sin(a) * r;
            stroke.setColor(Color.rgb(240, 236, 226));
            stroke.setStrokeWidth(0.035f * h);
            canvas.drawLine(cx, cy, tx, ty, stroke);
            stroke.setColor(Color.rgb(36, 30, 28));
            stroke.setStrokeWidth(0.035f * h);
            canvas.drawLine(cx + (tx - cx) * 0.8f, cy + (ty - cy) * 0.8f, tx, ty, stroke);
        }
        fill.setColor(Color.rgb(176, 36, 44));
        canvas.drawCircle(cx, cy, 0.04f * h, fill);
    }

    /** Rows of jingle cones on a dress, catching the light as she steps. */
    private void jingles(Canvas canvas, float x, float y, float h, float t) {
        for (int row = 0; row < 3; row++) {
            float ry = y - (0.48f - row * 0.11f) * h;
            float half = (0.14f + row * 0.025f) * h;
            for (float cx = x - half; cx <= x + half; cx += 0.04f * h) {
                boolean shine = Math.sin(t * 9f + cx * 0.4f + row) > 0.6f;
                fill.setColor(shine ? Color.rgb(250, 248, 236) : Color.rgb(176, 178, 182));
                path.reset();
                path.moveTo(cx - 0.012f * h, ry + 0.05f * h);
                path.lineTo(cx + 0.012f * h, ry + 0.05f * h);
                path.lineTo(cx, ry);
                path.close();
                canvas.drawPath(path, fill);
            }
        }
    }

    /** The fire: its glow, two logs, flickering flames, sparks rising and a little smoke; it grows as it is lit. */
    private void fire(Canvas canvas, float t) {
        float grow = smooth(FIRE0, FIRE0 + 1.6f, t);
        if (grow <= 0f) return;
        float x = fireX, y = fireY;
        // Glow on the sand.
        glow.setShader(new RadialGradient(x, y - 14f, 86f * grow, Color.argb(Math.round(130 * grow), 255, 150, 60),
            Color.argb(0, 255, 120, 40), Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y - 14f, 86f * grow, glow);
        glow.setShader(null);
        stroke.setColor(Color.rgb(70, 44, 28));
        stroke.setStrokeWidth(5f);
        canvas.drawLine(x - 20f, y + 2f, x + 20f, y - 4f, stroke);
        canvas.drawLine(x - 19f, y - 4f, x + 19f, y + 2f, stroke);
        int[][] colours = {{236, 92, 30}, {252, 156, 40}, {255, 214, 96}};
        float[] heights = {50f, 38f, 24f};
        float[] widths = {14f, 10f, 6f};
        for (int layer = 0; layer < 3; layer++) {
            for (int i = -2; i <= 2; i++) {
                float n = (float) (Math.sin(t * 7.3f + i * 1.7f + layer) * 0.5f + Math.sin(t * 11.1f + i * 2.9f) * 0.3f);
                float fh = heights[layer] * grow * (0.75f + 0.25f * n) * (1f - Math.abs(i) * 0.18f);
                float fw = widths[layer] * grow * (1f - Math.abs(i) * 0.12f);
                float bx = x + i * 7f * grow;
                float tip = (float) Math.sin(t * 5f + i) * 4f * grow;
                path.reset();
                path.moveTo(bx - fw, y - 2f);
                path.quadTo(bx - fw, y - fh * 0.6f, bx + tip, y - fh);
                path.quadTo(bx + fw, y - fh * 0.6f, bx + fw, y - 2f);
                path.close();
                fill.setColor(Color.rgb(colours[layer][0], colours[layer][1], colours[layer][2]));
                fill.setAlpha(225);
                canvas.drawPath(path, fill);
            }
        }
        fill.setAlpha(255);
        // Sparks and smoke rising.
        for (int i = 0; i < 6; i++) {
            float life = (t * 0.7f + i * 0.37f) % 1f;
            float sx = x + (float) Math.sin(i * 2.1f + t) * 8f + i - 3f;
            float sy = y - 18f - life * 70f;
            fill.setColor(Color.argb(Math.round(220 * (1f - life) * grow), 255, 200, 90));
            canvas.drawCircle(sx, sy, 1.6f, fill);
        }
        for (int i = 0; i < 4; i++) {
            float life = (t * 0.25f + i * 0.25f) % 1f;
            fill.setColor(Color.argb(Math.round(40 * (1f - life) * grow), 200, 200, 200));
            canvas.drawCircle(x + life * 18f + (float) Math.sin(t + i) * 5f, y - 40f - life * 90f, 6f + life * 16f, fill);
        }
        fill.setAlpha(255);
    }

    private void fillPath(Canvas canvas, int color, int alpha) {
        fill.setColor(color);
        fill.setAlpha(alpha);
        canvas.drawPath(path, fill);
        // A slightly darker edge, as paint gathers at an edge.
        stroke.setColor(darker(color));
        stroke.setAlpha(Math.round(alpha * 0.7f));
        stroke.setStrokeWidth(1.2f);
        canvas.drawPath(path, stroke);
        stroke.setAlpha(255);
        fill.setAlpha(255);
    }

    private static int darker(int color) {
        return Color.rgb(Math.round(Color.red(color) * 0.7f), Math.round(Color.green(color) * 0.7f), Math.round(Color.blue(color) * 0.7f));
    }

    // ---- Helpers ----

    private static float clamp01(float v) {
        return v < 0f ? 0f : v > 1f ? 1f : v;
    }

    private static float smooth(float a, float b, float t) {
        float k = clamp01((t - a) / (b - a));
        return k * k * (3f - 2f * k);
    }

    private static float easeInOut(float k) {
        return k * k * (3f - 2f * k);
    }

    private static float easeIn(float k) {
        return k * k;
    }

    private static RectF box(JSONArray a) throws Exception {
        float x = (float) a.getDouble(0), y = (float) a.getDouble(1), w = (float) a.getDouble(2), h = (float) a.getDouble(3);
        return new RectF(x, y, x + w, y + h);
    }

    private static Bitmap image(Resources resources, String name) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream in = resources.getAssets().open(DIR + name)) {
            Bitmap bitmap = name.endsWith(".webp") ? ArPlace.decodeLikePng(in) : BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IOException(name + " unreadable");
            return bitmap;
        }
    }

    private static String text(Resources resources, String name) throws IOException {
        try (InputStream in = resources.getAssets().open(DIR + name); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /**
     * QA: the story's frames at fps from 0 to END, drawn as the white or red print, as JPEGs at half size, into out
     * (seal-0000.jpg ...), to be strung into a preview video.
     */
    static int renderQaFrames(Resources resources, java.io.File out, float fps, int year, int look) throws IOException {
        ArSealStory story = new ArSealStory(resources);
        story.setLook(look);
        Bitmap frame = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Bitmap half = Bitmap.createBitmap(SIZE / 2, SIZE / 2, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        Canvas small = new Canvas(half);
        Paint scale = new Paint(Paint.FILTER_BITMAP_FLAG);
        int n = 0;
        for (float t = 0f; t <= END; t += 1f / fps) {
            story.draw(canvas, t, year);
            small.drawColor(Color.rgb(16, 16, 16));
            small.drawBitmap(frame, null, new RectF(0, 0, SIZE / 2f, SIZE / 2f), scale);
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(out, String.format(java.util.Locale.US,
                "seal-%04d.jpg", n)))) {
                half.compress(Bitmap.CompressFormat.JPEG, 88, stream);
            }
            n++;
        }
        return n;
    }
}
