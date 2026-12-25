package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.List;

/**
 * AR's walk through time (Jeremy, 2026-12-25: "maybe the timeline itself can be like a snake on the
 * floor, and you can actually walk around the room from the earliest historic moments laid out on the
 * ground by date, and a pop-up above it as you go through"). A place's dated moments (the page's
 * scene.timeline, twelve at most) are laid on the ground one after another from the earliest, a
 * stop every 1.1 m: in an S across open ground, and turning the same way at each wall in a room, so
 * the path goes round it, never back over itself (scratchpad simulation 2026-12-25: in a 6 x 5 m room
 * twelve stops stay inside, at least 0.96 m apart). Each stop is a faint disc with its year beside it; reaching one, its card
 * rises over it. The path is laid from one anchor, at its first stop.
 */
final class ArTimelinePath {
    static final String ITEM_ID = "timeline-walk";
    static final String STOP_PREFIX = "timeline-stop-";
    static final String DOT = "path:dot";
    static final String DISC = "path:disc";
    private static final float SPACING_M = 1.1f;
    private static final float TIGHT_SPACING_M = 0.8f;
    // No stop nearer than this to one laid before it (but the one just before).
    private static final float APART_M = 0.85f;
    static final float START_M = 1.4f;
    // A wall nearer than a step and this much more turns the path.
    private static final float WALL_ROOM_M = 0.5f;
    // In the open the path swings this far either way, so it lies as an S.
    private static final double SWAY_DEG = 32;
    static final float NEAR_M = 0.9f;
    static final long LAY_EACH_MS = 420;
    static final long GROW_MS = 650;
    static final long SEEN_MS = 1200;
    static final long RISE_MS = 700;

    final List<ArScene.Item> stops;
    final String[] years;
    // Each stop's place on the floor from the anchor (x, y, z), and the way the path goes through it.
    final float[][] offsets;
    final double[] headings;
    final int turns;
    final com.google.ar.core.Anchor anchor;
    final long laidAt;
    final boolean[] seen;
    int seenCount;
    int near = -1;
    long nearSince;
    boolean doneTold;

    private ArTimelinePath(List<ArScene.Item> stops, String[] years, float[][] offsets, double[] headings, int turns,
                           com.google.ar.core.Anchor anchor, long laidAt) {
        this.stops = stops;
        this.years = years;
        this.offsets = offsets;
        this.headings = headings;
        this.turns = turns;
        this.anchor = anchor;
        this.laidAt = laidAt;
        this.seen = new boolean[stops.size()];
    }

    /** The cards of the scene's timeline: one item for each stop, its date over its title. */
    static List<ArScene.Item> items(ArScene.Timeline timeline) {
        List<ArScene.Item> items = new ArrayList<>();
        for (ArScene.TimelineStop stop : timeline.stops) {
            ArScene.Item item = new ArScene.Item();
            item.id = STOP_PREFIX + stop.id;
            item.layer = ArScene.LAYER_ARCHIVAL;
            item.kind = ArScene.KIND_NOTE;
            item.kicker = (stop.date.isEmpty() ? stop.year : stop.date).toUpperCase(java.util.Locale.US);
            item.title = stop.title;
            item.caption = stop.caption;
            item.credit = stop.credit;
            item.action = "timeline-away";
            items.add(item);
        }
        return items;
    }

    /**
     * GL thread: the path laid from just ahead of the visitor on the floor at floorY, heading
     * `heading` (radians, 0 = -z). Walls ARCore has seen (ArReach) turn it, always the same way, so
     * in a room it goes round; the first turn goes the way with more room.
     */
    static ArTimelinePath lay(ArScene.Timeline timeline, com.google.ar.core.Session session, ArReach reach,
                              float[] cameraPoint, double heading, float floorY, long now) {
        List<ArScene.Item> stops = items(timeline);
        int count = stops.size();
        if (count < 2) return null;
        float startX = cameraPoint[0] + (float) Math.sin(heading) * START_M;
        float startZ = cameraPoint[2] - (float) Math.cos(heading) * START_M;
        double right = heading + Math.PI / 2;
        double left = heading - Math.PI / 2;
        int turn = reach.wallAhead(startX, startZ, (float) Math.sin(right), (float) -Math.cos(right))
            >= reach.wallAhead(startX, startZ, (float) Math.sin(left), (float) -Math.cos(left)) ? 1 : -1;
        float[][] offsets = new float[count][];
        double[] headings = new double[count];
        offsets[0] = new float[] {0f, 0f, 0f};
        headings[0] = heading;
        float x = startX;
        float z = startZ;
        double along = heading;
        int turns = 0;
        for (int i = 1; i < count; i++) {
            double want = along + Math.toRadians(SWAY_DEG) * Math.sin(i * 0.55);
            // The way on: ahead in its S, else turning (the same way first, so in a room it goes
            // round), and never back onto the path already laid; a shorter step where it's tight.
            double[] ways = {want, along + turn * Math.PI / 2, along + turn * Math.PI / 4, along - turn * Math.PI / 4,
                along - turn * Math.PI / 2, along + turn * Math.PI};
            float step = SPACING_M;
            boolean found = false;
            for (float tryStep : new float[] {SPACING_M, TIGHT_SPACING_M}) {
                for (int k = 0; k < ways.length && !found; k++) {
                    if (!free(reach, offsets, i, startX, startZ, x, z, ways[k], tryStep)) continue;
                    if (k > 0) {
                        along = ways[k];
                        turns++;
                    }
                    want = ways[k];
                    step = tryStep;
                    found = true;
                }
                if (found) break;
            }
            if (!found) step = TIGHT_SPACING_M;
            x += (float) Math.sin(want) * step;
            z -= (float) Math.cos(want) * step;
            offsets[i] = new float[] {x - startX, 0f, z - startZ};
            headings[i] = want;
        }
        String[] years = new String[count];
        for (int i = 0; i < count; i++) years[i] = timeline.stops.get(i).year;
        com.google.ar.core.Anchor anchor = session.createAnchor(com.google.ar.core.Pose.makeTranslation(startX, floorY, startZ));
        return new ArTimelinePath(stops, years, offsets, headings, turns, anchor, now);
    }

    /** Whether a step from (x, z) along heading stays clear of the walls and of the stops before the last. */
    private static boolean free(ArReach reach, float[][] offsets, int count, float startX, float startZ, float x, float z,
                                double heading, float step) {
        if (reach.wallAhead(x, z, (float) Math.sin(heading), (float) -Math.cos(heading)) < step + WALL_ROOM_M) return false;
        float nx = x + (float) Math.sin(heading) * step - startX;
        float nz = z - (float) Math.cos(heading) * step - startZ;
        for (int i = 0; i < count - 1; i++) {
            if (Math.hypot(nx - offsets[i][0], nz - offsets[i][2]) < APART_M) return false;
        }
        return true;
    }

    /** A stop's place in the world this frame (the anchor's, moved by its offset), or null while it isn't tracked. */
    float[] point(int index) {
        if (anchor.getTrackingState() != com.google.ar.core.TrackingState.TRACKING) return null;
        float[] base = anchor.getPose().getTranslation();
        float[] offset = offsets[index];
        return new float[] {base[0] + offset[0], base[1] + offset[1], base[2] + offset[2]};
    }

    /** 0 before the stop is laid, then up to 1 as it grows (eased). */
    float grown(int index, long now) {
        long start = laidAt + index * LAY_EACH_MS;
        if (now < start) return 0f;
        float t = Math.min(1f, (now - start) / (float) GROW_MS);
        return 1f - (1f - t) * (1f - t);
    }

    /** The first stop not yet reached, or -1 once all have been. */
    int next() {
        for (int i = 0; i < seen.length; i++) if (!seen[i]) return i;
        return -1;
    }

    boolean done() {
        return seenCount >= seen.length;
    }

    ArScene.Item item(String id) {
        for (ArScene.Item stop : stops) if (stop.id.equals(id)) return stop;
        return null;
    }

    String firstYear() {
        return years[0];
    }

    String lastYear() {
        return years[years.length - 1];
    }

    // ---- Pictures ----

    /** A soft round light for each stop, white so it can be tinted. */
    static Bitmap disc() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float c = size / 2f;
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(c, c, c, new int[] {Color.argb(150, 255, 255, 255), Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)},
            new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(c, c, c, glow);
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(size * 0.035f);
        ring.setColor(Color.argb(230, 255, 255, 255));
        canvas.drawCircle(c, c, size * 0.3f, ring);
        return bitmap;
    }

    /** One of the small dots between stops. */
    static Bitmap dot() {
        int size = 64;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float c = size / 2f;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new RadialGradient(c, c, c, new int[] {Color.argb(230, 255, 255, 255), Color.argb(0, 255, 255, 255)},
            new float[] {0.35f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(c, c, c, paint);
        return bitmap;
    }

    /** A stop's year, written to lie on the floor beside it. */
    static Bitmap year(String year) {
        Paint words = new Paint(Paint.ANTI_ALIAS_FLAG);
        words.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        words.setTextSize(88f);
        words.setColor(Color.WHITE);
        words.setShadowLayer(10f, 0f, 3f, Color.argb(220, 0, 0, 0));
        int width = Math.max(160, Math.round(words.measureText(year)) + 48);
        Bitmap bitmap = Bitmap.createBitmap(width, 128, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint.FontMetrics metrics = words.getFontMetrics();
        canvas.drawText(year, (width - words.measureText(year)) / 2f, 64f - (metrics.ascent + metrics.descent) / 2f, words);
        return bitmap;
    }
}
