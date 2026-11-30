package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.opengl.Matrix;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The archer and the sky ships, from the Place drawer. A bronze archer kneels on a rock, his body
 * twisting up from the hips, drawing an arrow straight up at the sky. He is an original figure,
 * not a copy of any sculpture, modelled in Blender
 * (research-workflow/ar-sky-archer-20261130: build_archer.py, then export_archer.py) and shipped
 * in ArMonument's packed mesh format.
 *
 * Once he is placed, colonial sailing ships drop out of warp far off, a streak and a flash, then
 * sail slowly in, one after another, high in the sky. As each comes over him he looses an
 * arrow; when it strikes, after its flight, the ship turns into a cloud, which sails on the same
 * way over the visitor and away into the distance, growing smaller. The fleet comes round again.
 *
 * Its frame: the figure faces -X, side on to the visitor, who stands towards +Z (the bow arm
 * nearest them); the ships come from -Z, over him, and on over the visitor. The sky is drawn at
 * true size whatever the figure's scale.
 */
final class ArSkyArcher {
    private ArSkyArcher() {}

    static final String TEXTURE = "sky:archer";
    private static final String WOOD = "sky:wood";
    private static final String SAIL = "sky:sail";
    private static final String ARROW = "sky:arrow";
    // Three cumulus clouds (sky:cloud0 to 2), one for each ship's run.
    private static final String CLOUD = "sky:cloud";
    private static final int CLOUDS = 3;
    private static final String STREAK = "sky:streak";
    private static final String FLASH = "sky:flash";
    private static final String TRAIL = "sky:trail";
    private static final String MESH_ASSET = "ar/sky-archer.bin";
    private static final String ATLAS_ASSET = "ar/sky-archer.jpg";
    private static final String TILE_ASSET = "ar/sky-archer-tile.png";

    // His size at scale 1 (life size, metres): the bow's top, and how far the rock reaches.
    static final float HEIGHT = 1.95f;
    static final float RADIUS = 0.95f;
    static final float DEFAULT_SCALE = 0.8f;
    // The arrow on his string (model, at scale 1): its nock and the way it points (build_archer.py).
    private static final float[] NOCK = {0.0638f, 1.439f, -0.231f};
    private static final float[] AIM = normalize(-0.1189f, 0.9911f, 0.0595f);
    private static final float ARROW_LENGTH = 0.8f;

    // The show (seconds since he was placed; world metres in his frame, unscaled). Five ships, one
    // every APART seconds; the fleet comes round every PERIOD (600 s, the AR clock's turn, holds
    // a whole number of them).
    static final float PERIOD = 50f;
    private static final int SHIPS = 5;
    private static final float FIRST = 1.5f;
    private static final float APART = 7f;
    // Dropping out of warp: from WARP_FROM to ARRIVE metres short of overhead in WARP seconds,
    // then sailing in at SPEED; the arrow's flight; and the ship's change into a cloud.
    private static final float WARP = 0.7f;
    private static final float WARP_FROM = 600f;
    private static final float ARRIVE = 90f;
    private static final float SPEED = 5.5f;
    private static final float FLIGHT = 1.5f;
    // The ships sail 28 to 36 m up, over most tree lines, half again their 12 m (18 m long), so
    // they look as big as they did lower down.
    private static final float SHIP_SCALE = 1.5f;
    private static final float CHANGE = 1.4f;
    private static final float OVER = WARP + ARRIVE / SPEED;
    // The cloud: born round the ship, it rises over RISE seconds to a real cloud's height
    // (CLOUD_HIGH metres, and a little more), growing to CLOUD_WIDE across, while it gathers
    // speed (CLOUD_SPEED, over CLOUD_EASE seconds) on the ship's way, over the visitor and
    // away; it fades out CLOUD_GONE metres past him, smaller and smaller in the distance.
    private static final float RISE = 8f;
    private static final float CLOUD_HIGH = 230f;
    private static final float CLOUD_WIDE = 110f;
    private static final float CLOUD_SPEED = 14f;
    private static final float CLOUD_EASE = 4f;
    private static final float CLOUD_GONE = 650f;
    private static final float CLOUD_LIFE = (CLOUD_GONE + (CLOUD_SPEED - SPEED) * CLOUD_EASE) / CLOUD_SPEED + 1f;
    // A run lasts longer than the fleet's round: up to this many rounds are under way at once.
    private static final int ROUNDS = 3;
    // Above this height (metres over his rock's foot) the show keeps to the camera's sky.
    private static final float SKY_ABOVE = 4f;
    // The bare string between a shot and the next arrow on it.
    private static final float RENOCK = 1.6f;

    private static final class Part {
        final ArGl.Mesh mesh;
        final boolean shiny;

        Part(ArGl.Mesh mesh, boolean shiny) {
            this.mesh = mesh;
            this.shiny = shiny;
        }
    }

    private static volatile Part[] parts;
    private static ArGl.Mesh hull;
    private static ArGl.Mesh sails;
    private static ArGl.Mesh arrow;

    // ---- What is drawn ----

    /** The figure, the arrow on his string, the ships and the arrows in flight (time: seconds since placed, -1 in the preview). */
    static void addMeshes(float[] base, float scale, float time, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        Part[] loaded = parts;
        if (loaded == null || !ready.has(TEXTURE)) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {model[4] / scale, model[5] / scale, model[6] / scale};
        for (Part part : loaded) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(part.mesh, model, TEXTURE);
            draw.ambient = 0.62f;
            if (part.shiny) {
                // Bronze: a warm metal highlight.
                draw.gloss = 0.5f;
                draw.shine = 40f;
                draw.metal = 0.6f;
            }
            draw.shadow(foot, up, ArGl.SUN, 2.6f * scale, 0.36f);
            meshes.add(draw);
        }
        if (!ready.has(ARROW) || !ready.has(WOOD) || !ready.has(SAIL)) return;
        buildShapes();
        // The arrow on the string, but for a moment after each shot.
        if (time < 0f || !justShot(time)) {
            float[] nocked = model.clone();
            Matrix.multiplyMM(nocked, 0, model, 0, alongY(NOCK, AIM), 0);
            meshes.add(finish(ArGl.MeshDraw.textured(arrow, nocked, ARROW), 0.2f, 20f));
        }
        if (time < 0f) return;
        for (int slot = 0; slot < SHIPS; slot++) {
            for (int back = 0; back < ROUNDS; back++) {
                Run run = run(slot, time, back);
                if (run == null) continue;
                float[] ship = shipModel(base, run, time);
                if (ship != null) {
                    // In the sky only: a tree or building in front of the sky hides it.
                    ArGl.MeshDraw wood = finish(ArGl.MeshDraw.textured(hull, ship, WOOD), 0.12f, 14f);
                    ArGl.MeshDraw cloth = sailDraw(ArGl.MeshDraw.textured(sails, ship, SAIL));
                    wood.skyOnly = true;
                    cloth.skyOnly = true;
                    meshes.add(wood);
                    meshes.add(cloth);
                }
                float[] flying = arrowModel(base, model, run);
                if (flying != null) {
                    ArGl.MeshDraw shot = finish(ArGl.MeshDraw.textured(arrow, flying, ARROW), 0.2f, 20f);
                    shot.skyOnly = flying[13] - base[13] > SKY_ABOVE;
                    meshes.add(shot);
                }
            }
        }
    }

    /** The warp streaks and flashes, the arrows' trails, the strike's flash, and the clouds (world). */
    static void addQuads(float[] base, float scale, float time, float[] eye, float[] right, float[] up, ArModels.Ready ready,
                         List<ArWigwam.Quad> quads) {
        if (time < 0f || !ready.has(CLOUD + 0)) return;
        int first = quads.size();
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        for (int slot = 0; slot < SHIPS; slot++) {
            for (int back = 0; back < ROUNDS; back++) {
                Run run = run(slot, time, back);
                if (run == null) continue;
                float age = run.age;
                float[] at = local(base, run.position(along(age)));
                float[] way = direction(base, run.way);
                if (age < WARP + 0.3f) {
                    // Out of warp: a long streak behind it shrinking to nothing, then a flash.
                    float u = Math.min(1f, age / WARP);
                    float length = 6f + 220f * (1f - u) * (1f - u);
                    float wide = 0.8f + 3f * (1f - u);
                    float glow = age < WARP ? 0.95f : 0.95f * (1f - (age - WARP) / 0.3f);
                    float[] tail = {at[0] - way[0] * length, at[1] - way[1] * length, at[2] - way[2] * length};
                    quads.add(beam(tail, at, wide, eye, STREAK, glow, 1f));
                    // Lines of light rushing past it, all round: seen head-on they burst out
                    // from where it appears, as a ship jumps out of warp.
                    float[] side = normalize(way[2], 0f, -way[0]);
                    float[] high = direction(base, new float[] {0f, 1f, 0f});
                    Random random = new Random(run.seed + 5);
                    for (int k = 0; k < 14; k++) {
                        double angle = 2 * Math.PI * k / 14 + random.nextFloat() * 0.3;
                        float reach = 5f + 10f * random.nextFloat();
                        float sx = (float) Math.cos(angle) * reach;
                        float sy = (float) Math.sin(angle) * reach;
                        float lead = 2f + 40f * u;
                        float[] head = {at[0] + side[0] * sx + high[0] * sy - way[0] * lead, at[1] + side[1] * sx + high[1] * sy - way[1] * lead,
                            at[2] + side[2] * sx + high[2] * sy - way[2] * lead};
                        float streak = (25f + 180f * (1f - u) * (1f - u)) * (0.6f + 0.8f * random.nextFloat());
                        float[] back0 = {head[0] - way[0] * streak, head[1] - way[1] * streak, head[2] - way[2] * streak};
                        quads.add(beam(back0, head, 0.45f, eye, STREAK, 0.8f * glow, 1f));
                    }
                }
                if (age > WARP - 0.15f && age < WARP + 0.6f) {
                    float flash = 1f - Math.abs(age - WARP) / 0.6f;
                    quads.add(new ArWigwam.Quad(facing(at, right, up, 34f * flash, 34f * flash), at, FLASH, Math.min(1f, flash * 1.4f), 1f));
                }
                float sinceShot = age - (OVER - FLIGHT);
                if (sinceShot >= 0f && sinceShot < FLIGHT) {
                    // The arrow's trail of light, so it can be followed up into the sky.
                    float[] from = nockWorld(model);
                    float[] to = local(base, run.position(0f));
                    float[] head = lerp(from, to, flight(sinceShot / FLIGHT));
                    float[] tail = lerp(from, to, flight(Math.max(0f, sinceShot - 0.18f) / FLIGHT));
                    quads.add(beam(tail, head, 0.22f, eye, TRAIL, 0.9f, 1f));
                }
                float sinceHit = age - OVER;
                if (sinceHit >= 0f && sinceHit < 0.7f) {
                    float flash = 1f - sinceHit / 0.7f;
                    float[] hit = local(base, run.position(along(age)));
                    quads.add(new ArWigwam.Quad(facing(hit, right, up, 6f * (0.4f + flash), 6f * (0.4f + flash)), hit, FLASH, 0.8f * flash, 1f));
                }
                if (sinceHit >= 0f) addCloud(base, run, sinceHit, eye, quads);
            }
        }
        // All of it in the sky only (trees and buildings stand in front), but for the arrow's
        // trail while it is still low, by him.
        for (int i = first; i < quads.size(); i++) {
            ArWigwam.Quad quad = quads.get(i);
            quad.skyOnly = quad.point[1] - base[13] > SKY_ABOVE;
        }
    }

    /**
     * The ship's cloud: one soft cumulus, born round the ship as it shrinks away, rising to a
     * real cloud's height and growing, then sailing on over the visitor and into the distance.
     */
    private static void addCloud(float[] base, Run run, float sinceHit, float[] eye, List<ArWigwam.Quad> quads) {
        float d = cloudAlong(sinceHit);
        if (d > CLOUD_GONE) return;
        float rise = smooth(Math.min(1f, sinceHit / RISE));
        float high = run.height + (run.cloudHigh - run.height) * rise;
        float wide = 24f + (run.cloudWide - 24f) * rise;
        float fade = Math.min(1f, sinceHit / 0.7f) * Math.min(1f, (CLOUD_GONE - d) / 80f);
        float[] p = run.position(d);
        p[1] = high;
        float[] at = local(base, p);
        float[] way = direction(base, run.way);
        String texture = CLOUD + ((run.seed % CLOUDS) + CLOUDS) % CLOUDS;
        quads.add(new ArWigwam.Quad(upright(at, eye, way, wide, wide * 0.55f), at, texture, 0.96f * fade, 0f));
    }

    /** How far along its way (metres from overhead) the cloud has sailed, sinceHit seconds after the strike. */
    private static float cloudAlong(float sinceHit) {
        return CLOUD_SPEED * sinceHit - (CLOUD_SPEED - SPEED) * CLOUD_EASE * (1f - (float) Math.exp(-sinceHit / CLOUD_EASE));
    }

    // ---- The timeline ----

    /** One ship's run: which ship and which time round, its way across the sky and how far into its run it is. */
    private static final class Run {
        final int seed;
        final float age;
        final float heading;
        final float[] way;
        final float height;
        final float side;
        final float cloudHigh;
        final float cloudWide;

        Run(int slot, int round, float age) {
            this.seed = slot * 7919 + round * 104729 + 13;
            this.age = age;
            Random random = new Random(seed);
            heading = (float) Math.toRadians((random.nextFloat() - 0.5f) * 36f);
            way = new float[] {(float) Math.sin(heading), 0f, (float) Math.cos(heading)};
            height = 28f + 8f * random.nextFloat();
            side = (random.nextFloat() - 0.5f) * 2.4f;
            cloudHigh = CLOUD_HIGH + 60f * random.nextFloat();
            cloudWide = CLOUD_WIDE + 40f * random.nextFloat();
        }

        /** Where it is (his frame), d metres along its way from straight over him. */
        float[] position(float d) {
            return new float[] {way[0] * d + way[2] * side, height, way[2] * d - way[0] * side};
        }
    }

    /** The ship in slot's run `back` rounds ago (0 the current one), or null if it isn't under way. */
    private static Run run(int slot, float time, int back) {
        float start = FIRST + slot * APART;
        if (time < start) return null;
        int round = (int) Math.floor((time - start) / PERIOD) - back;
        if (round < 0) return null;
        float age = time - start - round * PERIOD;
        if (age > OVER + CLOUD_LIFE) return null;
        return new Run(slot, round, age);
    }

    /** How far along its way it is (metres from overhead, negative while coming) at age seconds into its run. */
    private static float along(float age) {
        if (age < WARP) {
            float rest = 1f - age / WARP;
            return -(ARRIVE + (WARP_FROM - ARRIVE) * rest * rest * rest * rest);
        }
        return -ARRIVE + SPEED * (age - WARP);
    }

    /** Whether an arrow has just been loosed (the string is bare). */
    private static boolean justShot(float time) {
        for (int slot = 0; slot < SHIPS; slot++) {
            for (int back = 0; back < ROUNDS; back++) {
                Run run = run(slot, time, back);
                if (run == null) continue;
                float since = run.age - (OVER - FLIGHT);
                if (since >= 0f && since < RENOCK) return true;
            }
        }
        return false;
    }

    /** The ship's model (world), stretched as it drops out of warp, shrinking away into its cloud; null when gone. */
    private static float[] shipModel(float[] base, Run run, float time) {
        float sinceHit = run.age - OVER;
        float keep = sinceHit < 0f ? 1f : 1f - smooth(Math.min(1f, sinceHit / CHANGE));
        if (keep <= 0.01f) return null;
        float[] at = run.position(along(run.age));
        float[] m = base.clone();
        Matrix.translateM(m, 0, at[0], at[1], at[2]);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(run.heading), 0f, 1f, 0f);
        // A slow roll and pitch as it sails the sky.
        Matrix.rotateM(m, 0, 2.5f * (float) Math.sin(time * 0.6f + run.seed), 0f, 0f, 1f);
        Matrix.rotateM(m, 0, 1.5f * (float) Math.sin(time * 0.45f + run.seed * 0.3f), 1f, 0f, 0f);
        float u = Math.min(1f, run.age / WARP);
        float stretch = 1f + 6f * (1f - u) * (1f - u) * (1f - u);
        Matrix.translateM(m, 0, 0f, 3f * (1f - keep), 0f);
        Matrix.scaleM(m, 0, keep * SHIP_SCALE, keep * SHIP_SCALE, keep * stretch * SHIP_SCALE);
        return m;
    }

    /** The arrow in flight (world), from his nock to the ship's hull, slowing as it climbs; null when not flying. */
    private static float[] arrowModel(float[] base, float[] model, Run run) {
        float since = run.age - (OVER - FLIGHT);
        if (since < 0f || since >= FLIGHT) return null;
        float[] from = nockWorld(model);
        float[] to = local(base, run.position(0f));
        float[] at = lerp(from, to, flight(since / FLIGHT));
        float[] way = {to[0] - from[0], to[1] - from[1], to[2] - from[2]};
        float[] m = alongY(at, way);
        // The arrow flies at true size, a little larger than his, to be seen high up.
        Matrix.scaleM(m, 0, 1.6f, 1.6f, 1.6f);
        return m;
    }

    private static float flight(float s) {
        return 1f - (float) Math.pow(1f - Math.min(1f, s), 1.6);
    }

    private static float[] nockWorld(float[] model) {
        return local(model, NOCK);
    }

    // ---- Shapes ----

    private static synchronized void buildShapes() {
        if (hull != null) return;
        Builder h = new Builder();
        Builder s = new Builder();
        buildShip(h, s);
        hull = h.build();
        sails = s.build();
        Builder a = new Builder();
        buildArrow(a);
        arrow = a.build();
    }

    /**
     * A colonial sailing ship, 12 m long, its middle at the deck (+Z its bow, +Y up): a wooden
     * hull with a raised stern castle and forecastle, three masts with their yards, a bowsprit;
     * square sails filled by the wind, and a jib.
     */
    private static void buildShip(Builder wood, Builder canvas) {
        int stations = 16;
        int around = 10;
        int first = wood.count();
        for (int i = 0; i <= stations; i++) {
            float zn = -1f + 2f * i / stations;
            float z = zn * 6f;
            float wide = zn < 0f ? 1.9f * (float) Math.sqrt(Math.max(0f, 1f - zn * zn * 0.6f))
                : 1.9f * (float) Math.pow(Math.max(0f, 1f - zn * zn), 0.6) + 0.02f;
            float deck = 1.7f * smoothRange(-0.25f, -0.95f, zn) + 0.8f * smoothRange(0.55f, 0.95f, zn);
            float deep = 2.3f * (1f - 0.3f * zn * zn);
            for (int k = 0; k <= around; k++) {
                float a = -1f + 2f * k / around;
                double theta = a * Math.PI / 2;
                float x = (float) (wide * Math.signum(Math.sin(theta)) * Math.pow(Math.abs(Math.sin(theta)), 0.6));
                float y = deck - deep * (float) Math.pow(Math.cos(theta), 0.8);
                float[] n = normalize(x / Math.max(0.1f, wide), -(float) Math.cos(theta) * 0.8f, 0f);
                wood.vertex(x, y, z, n[0], n[1], n[2], z / 3f, k / (float) around);
            }
        }
        for (int i = 0; i < stations; i++) {
            for (int k = 0; k < around; k++) {
                int a = first + i * (around + 1) + k;
                int b = a + around + 1;
                wood.triangle(a, b, a + 1);
                wood.triangle(b, b + 1, a + 1);
            }
        }
        // The deck, edge to edge at each station, and the flat stern.
        for (int i = 0; i < stations; i++) {
            int a = first + i * (around + 1);
            int b = a + around + 1;
            wood.triangle(a, a + around, b);
            wood.triangle(b, a + around, b + around);
        }
        int stern = first;
        for (int k = 1; k < around; k++) wood.triangle(stern, stern + k, stern + k + 1);
        // Masts, yards and the bowsprit.
        float[][] masts = {{3.2f, 9.5f}, {0f, 11.5f}, {-3.6f, 8.2f}};
        for (float[] mast : masts) {
            cylinder(wood, new float[] {0f, -0.5f, mast[0]}, new float[] {0f, mast[1], mast[0]}, 0.17f, 0.08f);
        }
        float[][] yards = {{3.2f, 3.9f, 6.2f}, {3.2f, 7.0f, 4.8f}, {0f, 4.4f, 7.2f}, {0f, 8.2f, 5.6f}, {-3.6f, 4.6f, 4.6f}};
        for (float[] yard : yards) {
            cylinder(wood, new float[] {-yard[2] / 2f, yard[1], yard[0]}, new float[] {yard[2] / 2f, yard[1], yard[0]}, 0.09f, 0.06f);
        }
        cylinder(wood, new float[] {0f, 0.9f, 5.4f}, new float[] {0f, 3.1f, 9.6f}, 0.14f, 0.06f);
        // Square sails hanging from each yard to the one below (or near the deck), full of wind.
        float[][] sailSpans = {{3.2f, 3.9f, 6.2f, 1.6f}, {3.2f, 7.0f, 4.8f, 4.2f}, {0f, 4.4f, 7.2f, 1.4f}, {0f, 8.2f, 5.6f, 4.7f},
            {-3.6f, 4.6f, 4.6f, 2.4f}};
        for (float[] span : sailSpans) sail(canvas, span[0], span[1], span[2], span[3]);
        // The jib, from the bowsprit's end up to the foremast.
        int j = canvas.count();
        canvas.vertex(0f, 3.0f, 9.4f, 1f, 0f, 0f, 0f, 1f);
        canvas.vertex(0f, 8.6f, 3.4f, 1f, 0f, 0f, 0.5f, 0f);
        canvas.vertex(0f, 1.6f, 4.2f, 1f, 0f, 0f, 1f, 1f);
        canvas.triangle(j, j + 1, j + 2);
    }

    /** A square sail under a yard at height top (wide across), down to bottom, bellied forward by the wind. */
    private static void sail(Builder b, float z, float top, float wide, float bottom) {
        int columns = 8;
        int rows = 6;
        int first = b.count();
        for (int r = 0; r <= rows; r++) {
            float v = r / (float) rows;
            float y = top - 0.15f - (top - 0.15f - bottom) * v;
            float across = wide * (0.92f + 0.12f * v);
            for (int c = 0; c <= columns; c++) {
                float u = c / (float) columns;
                float x = (u - 0.5f) * across;
                float belly = 0.9f * (float) (Math.sin(Math.PI * u) * Math.sin(Math.PI * (0.15f + 0.85f * v)));
                float[] n = normalize((0.5f - u) * 0.6f, 0.2f, 1f);
                b.vertex(x, y, z + 0.25f + belly, n[0], n[1], n[2], u, v);
            }
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int a = first + r * (columns + 1) + c;
                int d = a + columns + 1;
                b.triangle(a, d, a + 1);
                b.triangle(d, d + 1, a + 1);
            }
        }
    }

    /** An arrow 0.8 m long from its nock (the origin) up +Y to its point: shaft, stone head and three feathers. */
    private static void buildArrow(Builder b) {
        float length = ARROW_LENGTH;
        // The shaft (texture v 0.2 to 0.9) and the head (v 0.92 on).
        lathe(b, new float[][] {{0f, 0.004f}, {length - 0.06f, 0.004f}}, 6, 0.25f, 0.88f);
        lathe(b, new float[][] {{length - 0.065f, 0.0f}, {length - 0.06f, 0.012f}, {length, 0f}}, 6, 0.93f, 0.99f);
        for (int f = 0; f < 3; f++) {
            double a = f * 2 * Math.PI / 3;
            float cx = (float) Math.cos(a);
            float cz = (float) Math.sin(a);
            int i = b.count();
            b.vertex(cx * 0.004f, 0.02f, cz * 0.004f, -cz, 0f, cx, 0f, 0.02f);
            b.vertex(cx * 0.004f, 0.15f, cz * 0.004f, -cz, 0f, cx, 0f, 0.18f);
            b.vertex(cx * 0.03f, 0.04f, cz * 0.03f, -cz, 0f, cx, 1f, 0.05f);
            b.vertex(cx * 0.022f, 0.12f, cz * 0.022f, -cz, 0f, cx, 1f, 0.15f);
            b.triangle(i, i + 2, i + 1);
            b.triangle(i + 1, i + 2, i + 3);
        }
    }

    /** A round piece from (y, radius) to (y, radius) up +Y, its texture v running from v0 to v1. */
    private static void lathe(Builder b, float[][] profile, int segments, float v0, float v1) {
        for (int k = 0; k < profile.length - 1; k++) {
            float y0 = profile[k][0];
            float r0 = profile[k][1];
            float y1 = profile[k + 1][0];
            float r1 = profile[k + 1][1];
            float slope = (r0 - r1) / Math.max(1e-4f, y1 - y0);
            int first = b.count();
            for (int i = 0; i <= segments; i++) {
                double angle = 2 * Math.PI * i / segments;
                float cx = (float) Math.cos(angle);
                float cz = (float) Math.sin(angle);
                float[] n = normalize(cx, slope, cz);
                float u = i / (float) segments;
                b.vertex(cx * r0, y0, cz * r0, n[0], n[1], n[2], u, v0 + (v1 - v0) * k / (profile.length - 1f));
                b.vertex(cx * r1, y1, cz * r1, n[0], n[1], n[2], u, v0 + (v1 - v0) * (k + 1) / (profile.length - 1f));
            }
            for (int i = 0; i < segments; i++) {
                int a = first + i * 2;
                b.triangle(a, a + 1, a + 2);
                b.triangle(a + 1, a + 3, a + 2);
            }
        }
    }

    /** A pole from one point to another, tapering from radius r0 to r1. */
    private static void cylinder(Builder b, float[] from, float[] to, float r0, float r1) {
        float[] axis = {to[0] - from[0], to[1] - from[1], to[2] - from[2]};
        float length = (float) Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        float[] m = alongY(from, axis);
        int segments = 8;
        int first = b.count();
        float[] p = new float[4];
        float[] q = new float[4];
        for (int i = 0; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            float cx = (float) Math.cos(angle);
            float cz = (float) Math.sin(angle);
            Matrix.multiplyMV(p, 0, m, 0, new float[] {cx * r0, 0f, cz * r0, 1f}, 0);
            Matrix.multiplyMV(q, 0, m, 0, new float[] {cx * r1, length, cz * r1, 1f}, 0);
            float[] n = new float[4];
            Matrix.multiplyMV(n, 0, m, 0, new float[] {cx, 0f, cz, 0f}, 0);
            b.vertex(p[0], p[1], p[2], n[0], n[1], n[2], i / (float) segments, 0f);
            b.vertex(q[0], q[1], q[2], n[0], n[1], n[2], i / (float) segments, length / 3f);
        }
        for (int i = 0; i < segments; i++) {
            int a = first + i * 2;
            b.triangle(a, a + 1, a + 2);
            b.triangle(a + 1, a + 3, a + 2);
        }
    }

    /** Vertices (x, y, z, normal, u, v) and triangles, made into a mesh. */
    private static final class Builder {
        private float[] data = new float[4096];
        private short[] index = new short[4096];
        private int floats;
        private int indices;

        int count() {
            return floats / 8;
        }

        void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            if (floats + 8 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            float[] d = {x, y, z, nx, ny, nz, u, v};
            System.arraycopy(d, 0, data, floats, 8);
            floats += 8;
        }

        void triangle(int a, int b, int c) {
            if (indices + 3 > index.length) index = java.util.Arrays.copyOf(index, index.length * 2);
            index[indices++] = (short) a;
            index[indices++] = (short) b;
            index[indices++] = (short) c;
        }

        ArGl.Mesh build() {
            return new ArGl.Mesh(java.util.Arrays.copyOf(data, floats), java.util.Arrays.copyOf(index, indices));
        }
    }

    private static ArGl.MeshDraw finish(ArGl.MeshDraw draw, float gloss, float shine) {
        draw.gloss = gloss;
        draw.shine = shine;
        draw.ambient = 0.6f;
        return draw;
    }

    private static ArGl.MeshDraw sailDraw(ArGl.MeshDraw draw) {
        // Canvas: lit through from behind as much as in front, so it reads from below.
        draw.ambient = 0.78f;
        draw.gloss = 0.05f;
        return draw;
    }

    // ---- Geometry helpers ----

    /** A frame at start (model) whose +Y runs along axis. */
    private static float[] alongY(float[] start, float[] axis) {
        float[] y = normalize(axis[0], axis[1], axis[2]);
        float[] reference = Math.abs(y[1]) < 0.9f ? new float[] {0f, 1f, 0f} : new float[] {1f, 0f, 0f};
        float[] x = normalize(y[1] * reference[2] - y[2] * reference[1], y[2] * reference[0] - y[0] * reference[2],
            y[0] * reference[1] - y[1] * reference[0]);
        float[] z = {x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]};
        return new float[] {x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f, start[0], start[1], start[2], 1f};
    }

    private static float[] local(float[] m, float[] p) {
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, m, 0, new float[] {p[0], p[1], p[2], 1f}, 0);
        return new float[] {out[0], out[1], out[2]};
    }

    private static float[] direction(float[] m, float[] d) {
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, m, 0, new float[] {d[0], d[1], d[2], 0f}, 0);
        return normalize(out[0], out[1], out[2]);
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    /** A picture at point facing the camera squarely (right and up are its axes). */
    private static float[] facing(float[] point, float[] right, float[] up, float wide, float high) {
        float[] normal = {right[1] * up[2] - right[2] * up[1], right[2] * up[0] - right[0] * up[2], right[0] * up[1] - right[1] * up[0]};
        return new float[] {
            right[0] * wide, right[1] * wide, right[2] * wide, 0f,
            up[0] * high, up[1] * high, up[2] * high, 0f,
            normal[0], normal[1], normal[2], 0f,
            point[0], point[1], point[2], 1f};
    }

    /**
     * A picture at point turned to the eye but kept upright with the world (its up the sky's,
     * as far as the eye's angle allows); seen from straight below, its up runs along way instead.
     */
    private static float[] upright(float[] point, float[] eye, float[] way, float wide, float high) {
        float[] normal = normalize(eye[0] - point[0], eye[1] - point[1], eye[2] - point[2]);
        float[] sky = {0f, 1f, 0f};
        float lift = sky[0] * normal[0] + sky[1] * normal[1] + sky[2] * normal[2];
        float[] up = {sky[0] - normal[0] * lift, sky[1] - normal[1] * lift, sky[2] - normal[2] * lift};
        float upLength = (float) Math.sqrt(up[0] * up[0] + up[1] * up[1] + up[2] * up[2]);
        float along = way[0] * normal[0] + way[1] * normal[1] + way[2] * normal[2];
        float[] fallback = {way[0] - normal[0] * along, way[1] - normal[1] * along, way[2] - normal[2] * along};
        float blend = Math.min(1f, upLength / 0.35f);
        up = normalize(up[0] * blend + fallback[0] * (1f - blend), up[1] * blend + fallback[1] * (1f - blend),
            up[2] * blend + fallback[2] * (1f - blend));
        float[] right = normalize(up[1] * normal[2] - up[2] * normal[1], up[2] * normal[0] - up[0] * normal[2], up[0] * normal[1] - up[1] * normal[0]);
        return new float[] {
            right[0] * wide, right[1] * wide, right[2] * wide, 0f,
            up[0] * high, up[1] * high, up[2] * high, 0f,
            normal[0], normal[1], normal[2], 0f,
            point[0], point[1], point[2], 1f};
    }

    /** A beam of light from tail to head, wide across and turned to the eye (its texture's u runs tail to head). */
    private static ArWigwam.Quad beam(float[] tail, float[] head, float wide, float[] eye, String texture, float alpha, float additive) {
        float[] mid = lerp(tail, head, 0.5f);
        float[] along = {head[0] - tail[0], head[1] - tail[1], head[2] - tail[2]};
        float length = (float) Math.sqrt(along[0] * along[0] + along[1] * along[1] + along[2] * along[2]);
        float[] toEye = normalize(eye[0] - mid[0], eye[1] - mid[1], eye[2] - mid[2]);
        float[] x = normalize(along[0], along[1], along[2]);
        float[] y = normalize(x[1] * toEye[2] - x[2] * toEye[1], x[2] * toEye[0] - x[0] * toEye[2], x[0] * toEye[1] - x[1] * toEye[0]);
        float[] z = {x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0]};
        float[] m = {
            x[0] * length, x[1] * length, x[2] * length, 0f,
            y[0] * wide, y[1] * wide, y[2] * wide, 0f,
            z[0], z[1], z[2], 0f,
            mid[0], mid[1], mid[2], 1f};
        return new ArWigwam.Quad(m, mid, texture, alpha, additive);
    }

    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3f - 2f * t);
    }

    /** 0 at edge0 rising to 1 at edge1 (either way round). */
    private static float smoothRange(float edge0, float edge1, float x) {
        return smooth((x - edge0) / (edge1 - edge0));
    }

    private static float[] normalize(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-9f ? new float[] {0f, 1f, 0f} : new float[] {x / length, y / length, z / length};
    }

    // ---- Textures ----

    static String[] textures() {
        return new String[] {TEXTURE, WOOD, SAIL, ARROW, CLOUD + 0, CLOUD + 1, CLOUD + 2, STREAK, FLASH, TRAIL};
    }

    /** The ship's planks and canvas tile; the rest are drawn once. */
    static boolean repeats(String key) {
        return WOOD.equals(key) || SAIL.equals(key);
    }

    static Bitmap texture(String key, Resources resources) {
        switch (key) {
            case WOOD:
                return planks();
            case SAIL:
                return canvas();
            case ARROW:
                return arrowTexture();
            case CLOUD + 0:
                return cumulus(71);
            case CLOUD + 1:
                return cumulus(73);
            case CLOUD + 2:
                return cumulus(79);
            case STREAK:
                return beamTexture(Color.rgb(190, 220, 255));
            case TRAIL:
                return beamTexture(Color.rgb(255, 214, 140));
            case FLASH:
                return flash();
            default:
                load(resources);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inScaled = false;
                try (InputStream in = resources.getAssets().open(ATLAS_ASSET)) {
                    Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                    if (bitmap != null) return bitmap;
                } catch (IOException error) {
                    throw new IllegalStateException("archer atlas missing", error);
                }
                throw new IllegalStateException("archer atlas unreadable");
        }
    }

    static Bitmap tile(Resources resources) {
        try (InputStream in = resources.getAssets().open(TILE_ASSET)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap != null) return bitmap;
        } catch (IOException ignored) {
            // Falls through to an empty tile.
        }
        return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    }

    private static synchronized void load(Resources resources) {
        if (parts != null) return;
        ArMonument.Part[] read = ArMonument.readPacked(resources, MESH_ASSET);
        Part[] own = new Part[read.length];
        for (int i = 0; i < read.length; i++) own[i] = new Part(read[i].mesh, read[i].shiny);
        parts = own;
    }

    private static Paint paint() {
        return new Paint(Paint.ANTI_ALIAS_FLAG);
    }

    /** Ship's planking (256): weathered brown boards running along the hull, a band of gun ports, tarred seams. */
    private static Bitmap planks() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Random random = new Random(61);
        c.drawColor(Color.rgb(112, 74, 44));
        Paint p = paint();
        for (int row = 0; row < 16; row++) {
            int shade = random.nextInt(30) - 15;
            p.setColor(Color.rgb(112 + shade, 74 + shade, 44 + shade / 2));
            c.drawRect(0, row * 16, size, row * 16 + 15, p);
            p.setColor(Color.argb(150, 40, 26, 16));
            c.drawRect(0, row * 16 + 15, size, row * 16 + 16, p);
            for (int k = 0; k < 2; k++) {
                float x = random.nextFloat() * size;
                c.drawRect(x, row * 16, x + 1.5f, row * 16 + 15, p);
            }
        }
        // Gun ports along the upper hull, and a yellow-ochre band, on both sides (v runs from
        // the port rail round the keel to the starboard rail).
        for (int side = 0; side < 2; side++) {
            float flip = side == 0 ? 0f : size;
            float sign = side == 0 ? 1f : -1f;
            p.setColor(Color.rgb(168, 128, 60));
            c.drawRect(0, Math.min(flip + sign * 22, flip + sign * 32), size, Math.max(flip + sign * 22, flip + sign * 32), p);
            p.setColor(Color.rgb(30, 20, 14));
            for (int x = 8; x < size; x += 32) {
                c.drawRect(x, Math.min(flip + sign * 36, flip + sign * 48), x + 14, Math.max(flip + sign * 36, flip + sign * 48), p);
            }
        }
        for (int i = 0; i < 400; i++) {
            p.setColor(random.nextBoolean() ? Color.argb(30, 0, 0, 0) : Color.argb(25, 255, 240, 220));
            c.drawCircle(random.nextFloat() * size, random.nextFloat() * size, 1f + random.nextFloat() * 3f, p);
        }
        return bitmap;
    }

    /** Sailcloth (256): off-white canvas in vertical panels, a little stained. */
    private static Bitmap canvas() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Random random = new Random(63);
        c.drawColor(Color.rgb(236, 230, 214));
        Paint p = paint();
        for (int x = 0; x < size; x += 32) {
            p.setColor(Color.argb(60, 150, 140, 120));
            c.drawRect(x, 0, x + 2, size, p);
        }
        for (int i = 0; i < 60; i++) {
            p.setColor(Color.argb(14, 120, 100, 70));
            c.drawCircle(random.nextFloat() * size, random.nextFloat() * size, 6f + random.nextFloat() * 22f, p);
        }
        return bitmap;
    }

    /** The arrow (64 round by 256 along): grey feathers at its foot, the cane shaft, a dark stone head. */
    private static Bitmap arrowTexture() {
        Bitmap bitmap = Bitmap.createBitmap(64, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        c.drawColor(Color.rgb(196, 168, 120));
        p.setColor(Color.rgb(84, 78, 74));
        c.drawRect(0, 0, 64, 52, p);
        p.setColor(Color.rgb(150, 40, 36));
        c.drawRect(0, 50, 64, 58, p);
        p.setColor(Color.rgb(48, 44, 42));
        c.drawRect(0, 234, 64, 256, p);
        return bitmap;
    }

    /**
     * A fair-weather cumulus (512 by 288): heaped, rounded tops, brightest where the sun is (above
     * and to the left), softly shaded grey-blue towards its flat base; one solid cloud, its edge
     * soft.
     */
    private static Bitmap cumulus(int seed) {
        int w = 512;
        int h = 288;
        float base = h * 0.8f;
        Random random = new Random(seed);
        List<float[]> heaps = new ArrayList<>();
        // The heaps: big in the middle and low at the ends, all resting on the base.
        for (int i = 0; i < 34; i++) {
            float x = w * (0.1f + 0.8f * random.nextFloat());
            float middle = 1f - Math.abs(x - w / 2f) / (w / 2f);
            float r = h * (0.08f + 0.2f * middle * middle + 0.06f * random.nextFloat());
            float y = base - r * (0.55f + 0.35f * random.nextFloat()) - h * 0.28f * middle * middle * random.nextFloat();
            heaps.add(new float[] {x, y, r});
        }
        Bitmap shape = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(shape);
        Paint p = paint();
        // The shaded body first, then each heap's sunlit face over it.
        for (float[] heap : heaps) {
            p.setShader(new RadialGradient(heap[0], heap[1] + heap[2] * 0.25f, heap[2] * 1.05f,
                new int[] {Color.rgb(214, 222, 234), Color.rgb(188, 198, 214)}, null, Shader.TileMode.CLAMP));
            c.drawCircle(heap[0], heap[1], heap[2], p);
        }
        for (float[] heap : heaps) {
            p.setShader(new RadialGradient(heap[0] - heap[2] * 0.3f, heap[1] - heap[2] * 0.35f, heap[2] * 0.95f,
                new int[] {Color.argb(255, 255, 255, 255), Color.argb(235, 246, 248, 252), Color.argb(0, 232, 238, 246)},
                new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(heap[0], heap[1], heap[2] * 0.92f, p);
        }
        // The base: flat, and greyer towards it.
        p.setShader(new LinearGradient(0, base - h * 0.25f, 0, base, Color.argb(0, 160, 172, 192), Color.argb(130, 150, 164, 186),
            Shader.TileMode.CLAMP));
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP));
        c.drawRect(0, 0, w, base, p);
        p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        p.setShader(null);
        c.drawRect(0, base, w, h, p);
        p.setXfermode(null);
        // A soft edge: the whole cloud, blurred a little round its outline.
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas oc = new Canvas(out);
        Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        soft.setMaskFilter(new android.graphics.BlurMaskFilter(5f, android.graphics.BlurMaskFilter.Blur.NORMAL));
        int[] offset = new int[2];
        Bitmap alpha = shape.extractAlpha(soft, offset);
        Paint fill = new Paint(Paint.FILTER_BITMAP_FLAG);
        fill.setShader(new android.graphics.BitmapShader(shape, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        android.graphics.Matrix shift = new android.graphics.Matrix();
        shift.setTranslate(-offset[0], -offset[1]);
        fill.getShader().setLocalMatrix(shift);
        oc.translate(offset[0], offset[1]);
        oc.drawBitmap(alpha, 0f, 0f, fill);
        alpha.recycle();
        shape.recycle();
        return out;
    }

    /** A beam of light (256 by 32): its colour, brightest at the head (right), fading to nothing at the tail. */
    private static Bitmap beamTexture(int color) {
        Bitmap bitmap = Bitmap.createBitmap(256, 32, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        p.setShader(new LinearGradient(0, 0, 256, 0, Color.argb(0, Color.red(color), Color.green(color), Color.blue(color)),
            color, Shader.TileMode.CLAMP));
        c.drawRect(0, 6, 256, 26, p);
        p.setShader(new LinearGradient(0, 0, 256, 0, Color.argb(0, 255, 255, 255), Color.WHITE, Shader.TileMode.CLAMP));
        c.drawRect(0, 13, 256, 19, p);
        p.setShader(null);
        return bitmap;
    }

    /** A flash (256): white at the middle with a blue-white glow and four soft rays. */
    private static Bitmap flash() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        p.setShader(new RadialGradient(128, 128, 128, new int[] {Color.WHITE, Color.argb(200, 200, 225, 255), Color.argb(0, 150, 190, 255)},
            new float[] {0f, 0.25f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(128, 128, 128, p);
        p.setShader(new LinearGradient(0, 128, 256, 128, new int[] {Color.argb(0, 255, 255, 255), Color.argb(200, 255, 255, 255),
            Color.argb(0, 255, 255, 255)}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 124, 256, 132, p);
        p.setShader(new LinearGradient(128, 0, 128, 256, new int[] {Color.argb(0, 255, 255, 255), Color.argb(200, 255, 255, 255),
            Color.argb(0, 255, 255, 255)}, null, Shader.TileMode.CLAMP));
        c.drawRect(124, 0, 132, 256, p);
        p.setShader(null);
        return bitmap;
    }
}
