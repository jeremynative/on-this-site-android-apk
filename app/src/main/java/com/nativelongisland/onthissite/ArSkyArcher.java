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
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The archer and the sky ships, from the Place drawer. A bronze archer kneels on a rock. He is an
 * original figure, not a copy of any sculpture, modelled in Blender
 * (research-workflow/ar-sky-archer-20261130: build_archer.py, then export_archer.py) and shipped
 * in ArMonument's packed mesh format. Here his body is posed each frame from his skeleton (each
 * vertex follows his waist, bow arm, head, draw arm, bow or string), so he is alive: his legs and
 * the rock stay still while he twists and leans at his waist towards each ship coming, swings his
 * bow arm onto it and turns his head to watch it; he draws, holds on it, looses and follows
 * through, and as his hand comes back to the string the next arrow is there on it.
 *
 * Once he is placed, colonial sailing ships drop out of warp far off, bursting out of a cloud, and
 * sail in high over him from different ways. As each comes within reach he aims a little ahead of
 * it and looses; the arrow strikes, the ship bursts like a firework and breaks into flying pieces,
 * and its smoke gathers into a cumulus cloud that rises and sails on over the visitor and away.
 * The fleet comes round again. Every cloud is a heap of soft puffs, each turned to the eye and
 * shaded by its height in the cloud, so the clouds have depth as the visitor moves, and no two
 * are alike.
 *
 * Its frame: the figure faces -X, side on to the visitor, who stands towards +Z (the bow arm
 * nearest them); the ships come from the -Z side. The sky is drawn at true size whatever the
 * figure's scale.
 */
final class ArSkyArcher {
    private ArSkyArcher() {}

    static final String TEXTURE = "sky:archer";
    private static final String WOOD = "sky:wood";
    private static final String SAIL = "sky:sail";
    private static final String ARROW = "sky:arrow";
    // Soft round puffs of cloud (sky:puff0 to 3): every cloud is a heap of them.
    private static final String PUFF = "sky:puff";
    private static final int PUFFS = 4;
    private static final String STREAK = "sky:streak";
    private static final String GLOW = "sky:glow";
    private static final String TRAIL = "sky:trail";
    private static final String SPARK = "sky:spark";
    private static final String CHIP = "sky:chip";
    // The soft dark ring round his rock's foot (footPatch).
    static final String FOOT = "sky:foot";
    private static final String MESH_ASSET = "ar/sky-archer.bin";
    private static final String SKIN_ASSET = "ar/sky-archer-skin.bin";
    private static final String HAIR_ASSET = "ar/sky-archer-hair.bin";
    private static final String ATLAS_ASSET = "ar/sky-archer.jpg";
    private static final String TILE_ASSET = "ar/sky-archer-tile.webp";

    // His size at scale 1 (life size, metres): the bow's top, and how far the rock reaches.
    static final float HEIGHT = 2.07f;
    static final float RADIUS = 0.93f;
    static final float DEFAULT_SCALE = 0.8f;
    // His shadow, cast along the placed things' light turned lower (40° up instead of about 64°),
    // so it reaches out past his rock instead of falling under it; darker, and fading out further
    // (Jeremy, 2026-12-02: he couldn't see a shadow). A soft dark ring also hugs the rock's foot,
    // reaching out to FOOT_REACH times RADIUS.
    private static final float[] SHADOW_LIGHT = lowered(ArGl.SUN, 40f);
    private static final float SHADOW_ALPHA = 0.55f;
    private static final float SHADOW_FADE = 4f;
    private static final float FOOT_REACH = 1.5f;

    // ---- His skeleton, as modelled (his frame at scale 1, fully drawn) ----
    // From build_archer2.py's pose (research-workflow/ar-sky-archer-20261130/build_archer2.py prints them).
    private static final float[] WAIST = {0.1000f, 1.0000f, 0f};
    private static final float[] CHEST_C = {0.1359f, 1.2727f, -0.0562f};
    private static final float[] L_SH = {0.2725f, 1.4718f, 0.0103f};
    private static final float[] R_SH = {-0.0343f, 1.3294f, -0.1711f};
    private static final float[] NECK_BASE = {0.1127f, 1.4384f, -0.0808f};
    private static final float[] HEAD_C = {0.1471f, 1.5774f, -0.1731f};
    private static final float[] NAPE = {0.1939f, 1.4818f, -0.1699f};
    private static final float[] R_EL = {-0.1790f, 1.0601f, -0.1236f};
    // The arrow on his string as modelled: its nock (his draw hand) and the way it points,
    // through his bow hand (the grip); the bow's tips, and the way its limbs run.
    private static final float[] NOCK = {-0.0678f, 1.3304f, 0.0194f};
    private static final float[] GRIP = {0.1257f, 2.0419f, -0.1174f};
    private static final float[] AIM = normalize(0.2581f, 0.9487f, -0.1824f);
    private static final float[] ACROSS = {0.7269f, -0.0663f, 0.6835f};
    private static final float[] TIP0 = {-0.4386f, 1.8844f, -0.5566f};
    private static final float[] TIP1 = {0.5791f, 1.7915f, 0.4003f};
    // His chest's own axes: its back, its right (his draw side) and up his spine.
    private static final float[] CHEST_X = {0.6364f, -0.3090f, -0.7068f};
    private static final float[] CHEST_Y = {-0.7699f, -0.1977f, -0.6068f};
    private static final float[] CHEST_Z = {0.0477f, 0.9303f, -0.3637f};
    // Which way his face looks as modelled (up past his bow hand, not along the arrow: no neck
    // bends that far back), and the way up his neck, which his head turns about.
    private static final float[] GAZE = normalize(-0.6991f, 0.6295f, 0.3392f);
    private static final float[] NECK_UP = normalize(HEAD_C[0] - NECK_BASE[0], HEAD_C[1] - NECK_BASE[1], HEAD_C[2] - NECK_BASE[2]);
    // The way the wind blows past him, from in front of him to behind (his hair and breechcloth stream with it).
    private static final float[] WIND = {0.8993f, -0.2328f, -0.3703f};

    // The bow: modelled fully drawn (the nock DRAWN from the grip); at rest the string is BRACE
    // from it and the limbs' tips stand TIP_FLEX further forward.
    private static final float DRAWN = 0.750f;
    private static final float BRACE = 0.17f;
    private static final float TIP_FLEX = 0.06f;
    private static final float[] NOCK0 = add(GRIP, AIM, -BRACE);
    private static final float[][] BOW_LINE = bowLine();
    // The arrow he shoots, bronze like him, true to size in flight too.
    private static final float ARROW_LENGTH = 0.83f;

    // His draw arm's two bones.
    private static final float UPPER_ARM = distance(R_SH, R_EL);
    private static final float FOREARM = distance(R_EL, NOCK);

    // Where his draw hand goes as he looses: on back past his jaw (his frame, before he turns); and
    // where its elbow points.
    private static final float[] FOLLOW = add(add(NOCK, AIM, -0.05f), CHEST_Y, 0.05f);
    private static final float[] POLE_DRAW = add(R_EL, sub(R_EL, R_SH), 0.5f);

    // How he aims: his waist turns his whole upper body (chest, both arms, the bow and his head
    // together, so his arms keep their sculpted shape): round about the upright towards where he
    // aims (up to TWIST either way), then leaning the rest of the way (up to LEAN). His head turns
    // to watch, as a neck can: round (up to TURN either way) and nodding down (up to NOD) or a
    // little further back (up to TIP). His legs, hips and the rock never move. (2026-12-12,
    // Jeremy: his arms contorted; his bow arm had swung from the shoulder, carrying his draw hand
    // off the string's line, the string down to his waist and his shoulder into a hump.)
    private static final float TWIST = (float) Math.toRadians(40);
    private static final float LEAN = (float) Math.toRadians(26);
    private static final float[] UPRIGHT = {0f, 1f, 0f};
    // His modelled aim's way round (from +Z) and height (radians above the ground).
    private static final float AIM_ROUND = (float) Math.atan2(AIM[0], AIM[2]);
    private static final float AIM_RISE = (float) Math.asin(AIM[1]);
    private static final float TURN = (float) Math.toRadians(55);
    private static final float NOD = (float) Math.toRadians(35);
    private static final float TIP = (float) Math.toRadians(12);
    // How near the arrow and string may come to his skin (metres; less if he was modelled nearer),
    // how near (as modelled) a point of him must be to them to be watched, and how far apart the
    // watched points are (one in each cell of this size).
    private static final float CLEAR = 0.02f;
    private static final float GUARD_NEAR = 0.26f;
    private static final float GUARD_CELL = 0.018f;
    // Which way his chest faces along the ground (round from +Z): his twist turns it towards a ship.
    private static final float FACING = (float) Math.atan2(-CHEST_X[0], -CHEST_X[2]);
    // After a ship bursts he watches it this long before turning to the next.
    private static final float WATCH = 0.8f;
    // Where he looks from (his frame, true metres): about his nock at his usual size.
    private static final float[] EYE = {0f, 1.2f, 0f};

    // ---- The show (seconds since he was placed; metres in his frame, true size) ----

    // Five ships, one every APART seconds (one at a time: each is struck before the next comes);
    // the fleet comes round every PERIOD (600 s, the AR clock's turn, holds a whole number of them).
    static final float PERIOD = 50f;
    private static final int SHIPS = 5;
    private static final float FIRST = 1.5f;
    private static final float APART = 10f;
    // Dropping out of warp: from WARP_FROM metres back along its way in WARP seconds, bursting out
    // of a cloud that thins over BURST_LIFE, then sailing on at SPEED.
    private static final float WARP = 0.7f;
    private static final float WARP_FROM = 600f;
    private static final float SPEED = 3.5f;
    private static final float BURST_LIFE = 4.5f;
    // The ships sail 30 to 42 m up. Each drops out of warp where he can already aim at it (low in
    // his reach, 37 to 51 m off) and is struck high in it, SAIL_LEAST to SAIL_MOST seconds later,
    // so he turns to it as soon as it shows and follows it all the way (2026-12-12, Jeremy: he
    // aimed at nothing for a long time, then snapped onto a ship; "as soon as ship in view after
    // placing ... he should prep and aim at it"). Drawn half again their 12 m (18 m long), so they
    // look as big up there.
    private static final float SAIL_LEAST = 6.5f;
    private static final float SAIL_MOST = 8.6f;
    private static final float SHIP_SCALE = 1.5f;
    // The arrow's flight; how long he takes to turn to a ship as it shows (his head is quicker),
    // and how far he has drawn while he follows it, before his full draw.
    private static final float FLIGHT = 1.0f;
    private static final float SPOT = 1.0f;
    private static final float SPOT_LOOK = 0.6f;
    private static final float SET_DRAW = 0.3f;
    // His shot: he draws over DRAWING and holds on his mark HOLD; loosed, he follows through
    // (FOLLOW_THROUGH) and by RECOVER his hand is back at the string, the next arrow on it.
    private static final float DRAWING = 1.1f;
    private static final float HOLD = 0.6f;
    private static final float FOLLOW_THROUGH = 0.35f;
    private static final float RECOVER = 0.95f;
    // Placed fully drawn, as modelled, he lets the string down to rest.
    private static final float LET_DOWN = 0.6f;
    private static final float LET_DOWN_TIME = 1.2f;
    // The strike: the ship fades over FADE as it bursts into sparks and flying pieces of hull and
    // sail, and its smoke gathers into the cloud.
    private static final float FADE = 0.12f;
    private static final int SPARKS = 56;
    private static final float SPARK_LIFE = 1.8f;
    private static final int CHIPS = 36;
    private static final float CHIP_LIFE = 1.8f;
    // The cloud: its puffs gather from the ship as it rises over RISE seconds to a real cloud's
    // height (CLOUD_HIGH metres, and a little more), growing to CLOUD_WIDE across, while it gathers
    // speed (CLOUD_SPEED, over CLOUD_EASE seconds) on the ship's way, over the visitor and away; it
    // fades out CLOUD_GONE metres on, smaller and smaller in the distance, where only its biggest
    // puffs are drawn.
    private static final float RISE = 8f;
    private static final float CLOUD_HIGH = 230f;
    private static final float CLOUD_WIDE = 110f;
    private static final float CLOUD_SPEED = 14f;
    private static final float CLOUD_EASE = 4f;
    private static final float CLOUD_GONE = 650f;
    private static final float CLOUD_LIFE = (CLOUD_GONE + (CLOUD_SPEED - SPEED) * CLOUD_EASE) / CLOUD_SPEED + 1f;
    private static final float CLOUD_FAR = 380f;
    private static final int FAR_PUFFS = 16;
    // A run lasts longer than the fleet's round: up to this many rounds are under way at once.
    private static final int ROUNDS = 3;
    // The fleet's rounds in the AR clock's ten minutes: their pattern repeats with it.
    private static final int ROUNDS_A_CLOCK = Math.round(600f / PERIOD);
    // Above this height (metres over his rock's foot) the show keeps to the camera's sky.
    private static final float SKY_ABOVE = 4f;

    // Colours (tints of white textures).
    private static final float[] CLOUD_SHADE = {0.68f, 0.72f, 0.8f};
    private static final float[] STRUCK_GLOW = {1f, 0.92f, 0.8f};
    private static final float[] FIRE = {1f, 0.7f, 0.38f};
    private static final float[] WARM = {1f, 0.88f, 0.66f};
    private static final float[][] SPARK_COLOURS = {{1f, 0.74f, 0.3f}, {1f, 0.92f, 0.68f}, {1f, 0.4f, 0.18f}};
    private static final float[] SAILCLOTH = {0.93f, 0.9f, 0.82f};
    private static final float[] TIMBER = {0.46f, 0.31f, 0.19f};
    private static final float[] OCHRE = {0.7f, 0.53f, 0.25f};

    private static final class Part {
        final ArGl.Mesh mesh;
        final boolean shiny;

        Part(ArGl.Mesh mesh, boolean shiny) {
            this.mesh = mesh;
            this.shiny = shiny;
        }
    }

    private static volatile Part[] parts;
    private static volatile Skin[] skins;
    // His chest, neck and head where the arrow or string could come near them (guardPoints).
    private static volatile float[] guard;
    private static volatile float clearAt = CLEAR;
    private static volatile ArArcherHair hair;
    private static ArGl.Mesh hull;
    private static ArGl.Mesh sails;
    private static ArGl.Mesh arrow;

    // ---- What is drawn ----

    /** As modelled, fully drawn (the Place drawer's preview). */
    static void addMeshes(float[] base, float scale, float time, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        addMeshes(null, base, scale, time, ready, meshes);
    }

    /**
     * The figure and the arrow on his string, the ships and the arrows in flight (time:
     * seconds since placed, -1 while placing). key names the placed archer: each keeps his own
     * posed body; null draws him as modelled.
     */
    static void addMeshes(String key, float[] base, float scale, float time, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        Part[] loaded = parts;
        if (loaded == null || !ready.has(TEXTURE)) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {model[4] / scale, model[5] / scale, model[6] / scale};
        Pose pose = key != null && time >= 0f ? pose(time) : null;
        ArGl.Mesh[] body = pose != null ? posed(key, loaded, pose) : null;
        for (int i = 0; i < loaded.length; i++) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(body != null && body[i] != null ? body[i] : loaded[i].mesh, model, TEXTURE);
            bronze(draw, loaded[i].shiny);
            draw.shadow(foot, up, SHADOW_LIGHT, SHADOW_FADE * scale, SHADOW_ALPHA);
            meshes.add(draw);
        }
        ArArcherHair locks = hair;
        if (locks != null && ready.has(ArArcherHair.TEXTURE)) {
            // His hair swings with his head and blows in the wind once he is placed.
            ArGl.Mesh strands = pose != null ? locks.at(key, time, ArSkyArcher::turns) : locks.still();
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(strands, model, ArArcherHair.TEXTURE);
            ArArcherHair.finish(draw);
            draw.shadow(foot, up, SHADOW_LIGHT, SHADOW_FADE * scale, SHADOW_ALPHA);
            meshes.add(draw);
        }
        if (!ready.has(ARROW) || !ready.has(WOOD) || !ready.has(SAIL)) return;
        buildShapes();
        float[] nock = pose != null ? pose.arrowNock : NOCK;
        if (nock != null) {
            // The arrow on the string turns with his waist and swings with his bow arm; a new one
            // shows as his hand comes back to the string.
            float[] arms = model;
            if (pose != null) {
                arms = new float[16];
                Matrix.multiplyMM(arms, 0, model, 0, bodyMatrix(pose, true), 0);
            }
            float[] m = new float[16];
            Matrix.multiplyMM(m, 0, arms, 0, alongY(nock, pose != null ? pose.arrowWay : AIM), 0);
            ArGl.MeshDraw held = ArGl.MeshDraw.textured(arrow, m, ARROW);
            bronze(held, true);
            if (pose != null && pose.arrowShows < 1f) held.color = new float[] {1f, 1f, 1f, pose.arrowShows};
            meshes.add(held);
        }
        if (time < 0f) return;
        for (int slot = 0; slot < SHIPS; slot++) {
            for (int back = 0; back < ROUNDS; back++) {
                Run run = run(slot, time, back);
                if (run == null) continue;
                float[] ship = shipModel(base, run, time);
                if (ship != null) {
                    // In the sky only: a tree or building in front of the sky hides it. Struck,
                    // it fades into its burst.
                    float sinceHit = run.age - run.hitAge;
                    float keep = sinceHit < 0f ? 1f : 1f - smooth(sinceHit / FADE);
                    ArGl.MeshDraw wood = finish(ArGl.MeshDraw.textured(hull, ship, WOOD), 0.12f, 14f);
                    ArGl.MeshDraw cloth = sailDraw(ArGl.MeshDraw.textured(sails, ship, SAIL));
                    wood.color = new float[] {1f, 1f, 1f, keep};
                    cloth.color = new float[] {1f, 1f, 1f, keep};
                    wood.skyOnly = true;
                    cloth.skyOnly = true;
                    meshes.add(wood);
                    meshes.add(cloth);
                }
                float[] flying = arrowModel(base, model, run);
                if (flying != null) {
                    ArGl.MeshDraw shot = ArGl.MeshDraw.textured(arrow, flying, ARROW);
                    bronze(shot, true);
                    shot.skyOnly = flying[13] - base[13] > SKY_ABOVE;
                    meshes.add(shot);
                }
            }
        }
    }

    /** The light the same way round, raised degrees above the ground. */
    private static float[] lowered(float[] light, float degrees) {
        float across = (float) Math.hypot(light[0], light[2]);
        double angle = Math.toRadians(degrees);
        float level = (float) Math.cos(angle);
        return new float[] {light[0] / across * level, (float) Math.sin(angle), light[2] / across * level};
    }

    /**
     * Where the soft dark ring round his rock's foot lies (a quad facing +Z, turned to lie on the
     * ground under him), drawn with FOOT.
     */
    static float[] footPatch(float[] base, float scale) {
        float[] patch = base.clone();
        Matrix.translateM(patch, 0, 0f, 0.002f, 0f);
        Matrix.rotateM(patch, 0, -90f, 1f, 0f, 0f);
        float wide = 2f * FOOT_REACH * RADIUS * scale;
        Matrix.scaleM(patch, 0, wide, wide, 1f);
        return patch;
    }

    private static void bronze(ArGl.MeshDraw draw, boolean shiny) {
        draw.ambient = 0.62f;
        if (shiny) {
            // Bronze: a warm metal highlight.
            draw.gloss = 0.5f;
            draw.shine = 40f;
            draw.metal = 0.6f;
        }
    }

    /**
     * The warp streaks and the clouds the ships burst out of, the arrows' trails, the strikes'
     * sparks, flash and flying pieces, and the clouds (world).
     */
    static void addQuads(float[] base, float scale, float time, float[] eye, float[] right, float[] up, ArModels.Ready ready,
                         List<ArWigwam.Quad> quads) {
        if (time < 0f || !ready.has(PUFF + 0)) return;
        int first = quads.size();
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        for (int slot = 0; slot < SHIPS; slot++) {
            for (int back = 0; back < ROUNDS; back++) {
                Run run = run(slot, time, back);
                if (run == null) continue;
                float age = run.age;
                if (age < WARP + 0.3f) {
                    // Out of warp: a long streak behind it shrinking to nothing.
                    float[] at = local(base, run.position(run.along(age)));
                    float[] way = direction(base, run.way);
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
                addBurst(base, run, age, right, up, quads);
                float sinceShot = age - (run.hitAge - FLIGHT);
                if (sinceShot >= 0f && sinceShot < FLIGHT) {
                    // A faint streak behind the arrow, so it can be followed up into the sky.
                    float[] from = releaseNock(model, run);
                    float[] to = local(base, run.position(run.hitAt));
                    float[] head = lerp(from, to, flight(sinceShot / FLIGHT));
                    float[] tail = lerp(from, to, flight(Math.max(0f, sinceShot - 0.1f) / FLIGHT));
                    quads.add(beam(tail, head, 0.035f, eye, TRAIL, 0.3f, 1f));
                }
                float sinceHit = age - run.hitAge;
                if (sinceHit >= 0f) {
                    if (sinceHit < 0.4f) {
                        // The strike's fireball flash, as big as the ship, warm.
                        float flash = 1f - sinceHit / 0.4f;
                        float[] hit = local(base, run.position(run.hitAt));
                        ArWigwam.Quad light = new ArWigwam.Quad(facing(hit, right, up, 22f * (0.4f + flash), 22f * (0.4f + flash)), hit,
                            GLOW, 0.85f * flash, 1f);
                        light.tint = WARM;
                        quads.add(light);
                    }
                    addSparks(base, run, sinceHit, eye, quads);
                    addChips(base, run, sinceHit, right, up, quads);
                    addCloud(base, run, sinceHit, eye, right, up, quads);
                }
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
     * The cloud a ship bursts out of as it drops out of warp: lit from within for a moment, then
     * blown out round and behind it, thinning as the ship sails on out of it.
     */
    private static void addBurst(float[] base, Run run, float age, float[] right, float[] up, List<ArWigwam.Quad> quads) {
        float t = age - (WARP - 0.12f);
        if (t < 0f || t > BURST_LIFE) return;
        float[] centre = run.position(run.arrive);
        centre[1] += 3f;
        float[] w = run.way;
        float[] across = {w[2], 0f, -w[0]};
        float grow = 1f - (float) Math.exp(-t / 0.9f);
        float fade = Math.min(1f, t / 0.18f) * (1f - smoothRange(BURST_LIFE * 0.4f, BURST_LIFE, t));
        float glow = (float) Math.exp(-t / 0.45f);
        Random random = new Random(run.seed + 17);
        for (int k = 0; k < 18; k++) {
            double angle = 2 * Math.PI * k / 18 + random.nextFloat() * 0.5;
            float out = 3f + 5f * random.nextFloat() + 10f * grow * (0.5f + random.nextFloat());
            float sx = (float) Math.cos(angle) * out;
            float sy = (float) Math.sin(angle) * out * 0.6f;
            float behind = -(2f + 8f * random.nextFloat()) * grow - 3f * random.nextFloat();
            float size = 4f + 3f * random.nextFloat();
            float spin = (random.nextFloat() - 0.5f) * 50f;
            float[] p = {centre[0] + across[0] * sx + w[0] * behind, centre[1] + sy, centre[2] + across[2] * sx + w[2] * behind};
            float r = size * (0.55f + 0.8f * grow);
            float light = 0.8f + 0.2f * clamp01(0.5f + sy / 16f);
            float[] tint = {Math.min(1f, light + 0.1f * glow), Math.min(1f, light + 0.13f * glow), Math.min(1f, light + 0.2f * glow)};
            // Lit from within as it bursts.
            ArWigwam.Quad puff = sprite(local(base, p), 2.5f * r, spin + 3f * t, PUFF + (k % PUFFS), 0.82f * fade, tint, right, up);
            ArWigwam.Quad lit = new ArWigwam.Quad(puff.model, puff.point, puff.texture, puff.alpha, 0.45f * glow);
            lit.tint = tint;
            quads.add(lit);
        }
        if (t < 1f) {
            float[] c = local(base, centre);
            float size = 14f * (0.5f + t);
            ArWigwam.Quad light = new ArWigwam.Quad(facing(c, right, up, size, size), c, GLOW, 0.6f * (1f - t), 1f);
            light.tint = new float[] {0.85f, 0.92f, 1f};
            quads.add(light);
        }
    }

    /** The strike's sparks, t seconds on: bursting out all round like a firework, slowing, drooping, twinkling out. */
    private static void addSparks(float[] base, Run run, float t, float[] eye, List<ArWigwam.Quad> quads) {
        if (t > SPARK_LIFE) return;
        float[] centre = run.position(run.hitAt);
        centre[1] += 2f;
        Random random = new Random(run.seed + 29);
        for (int k = 0; k < SPARKS; k++) {
            float[] dir = randomUnit(random);
            float speed = 22f + 18f * random.nextFloat();
            float life = 1.0f + 0.8f * random.nextFloat();
            float pick = random.nextFloat();
            float twinkle = 6.28f * random.nextFloat();
            if (t >= life) continue;
            float reach = speed * (1f - (float) Math.exp(-1.6f * t)) / 1.6f;
            float sag = 2.5f * t * t;
            float v = speed * (float) Math.exp(-1.6f * t);
            float[] head = {centre[0] + dir[0] * reach, centre[1] + dir[1] * reach - sag, centre[2] + dir[2] * reach};
            float[] moving = normalize(dir[0] * v, dir[1] * v - 5f * t, dir[2] * v);
            float streak = Math.max(1.2f, v * 0.16f);
            float[] tail = add(head, moving, -streak);
            float alpha = (float) Math.pow(1f - t / life, 1.3) * (0.75f + 0.25f * (float) Math.sin(38f * t + twinkle));
            // Partly covering, not only adding light, so they show against a bright sky; and drawn
            // over the smoke (sorted as if nearer), as glowing sparks shine through it.
            ArWigwam.Quad beam = beam(local(base, tail), local(base, head), 0.7f, eye, SPARK, alpha, 0.35f);
            ArWigwam.Quad spark = new ArWigwam.Quad(beam.model, lerp(beam.point, eye, 0.35f), SPARK, alpha, 0.35f);
            spark.tint = SPARK_COLOURS[pick < 0.5f ? 0 : pick < 0.85f ? 1 : 2];
            quads.add(spark);
        }
    }

    /** The struck ship breaking up, t seconds on: bits of hull and sail flung out, tumbling, falling and fading. */
    private static void addChips(float[] base, Run run, float t, float[] right, float[] up, List<ArWigwam.Quad> quads) {
        if (t > CHIP_LIFE) return;
        float[] struck = run.position(run.hitAt);
        float[] w = run.way;
        float[] across = {w[2], 0f, -w[0]};
        Random random = new Random(run.seed + 37);
        for (int k = 0; k < CHIPS; k++) {
            boolean canvas = random.nextFloat() < 0.55f;
            float x = canvas ? (random.nextFloat() - 0.5f) * 5.5f : (random.nextFloat() - 0.5f) * 3.6f;
            float y = canvas ? 2f + 9f * random.nextFloat() : -1.5f + 3.2f * random.nextFloat();
            float z = canvas ? (random.nextFloat() - 0.5f) * 7.5f : (random.nextFloat() - 0.5f) * 11f;
            float speed = 2f + 6f * random.nextFloat();
            float size = (canvas ? 0.8f : 0.45f) + (canvas ? 0.9f : 0.6f) * random.nextFloat();
            float spin = 360f * random.nextFloat();
            float rate = (random.nextFloat() - 0.5f) * 600f;
            float[] colour = canvas ? SAILCLOTH : random.nextFloat() < 0.2f ? OCHRE : TIMBER;
            float[] out = normalize(x, y - 3f, z);
            float go = speed * (1f - (float) Math.exp(-1.4f * t)) / 1.4f;
            float px = x * SHIP_SCALE + out[0] * go;
            float py = y * SHIP_SCALE + out[1] * go - 1.2f * t * t;
            float pz = z * SHIP_SCALE + out[2] * go + SPEED * 0.8f * t;
            float[] p = {struck[0] + across[0] * px + w[0] * pz, struck[1] + py, struck[2] + across[2] * px + w[2] * pz};
            float alpha = 1f - smoothRange(0.5f, CHIP_LIFE, t);
            float shown = size * (1f - 0.45f * smooth(t / CHIP_LIFE));
            quads.add(sprite(local(base, p), shown, spin + rate * t, CHIP, alpha, colour, right, up));
        }
    }

    /**
     * The ship's cloud, sinceHit seconds after the strike: its puffs billow out of the burst round
     * the ship, warm in its light, and gather into the cumulus as it rises to a real cloud's height
     * and grows, then sails on over the visitor and into the distance.
     */
    private static void addCloud(float[] base, Run run, float sinceHit, float[] eye, float[] right, float[] up,
                                 List<ArWigwam.Quad> quads) {
        float travelled = cloudAlong(sinceHit);
        if (travelled > CLOUD_GONE) return;
        Cloud cloud = cloud(run.seed);
        float rise = smooth(Math.min(1f, sinceHit / RISE));
        float[] middle = run.position(run.hitAt + travelled);
        middle[1] = run.height + (run.cloudHigh - run.height) * rise;
        float wide = run.cloudWide;
        float fade = Math.min(1f, (CLOUD_GONE - travelled) / 80f) * Math.min(1f, sinceHit / 0.12f);
        float[] struck = run.position(run.hitAt);
        float[] w = run.way;
        float[] across = {w[2], 0f, -w[0]};
        // Carried on by the ship's way, slowing, and blown out by the burst.
        float carried = SPEED * 2f * (1f - (float) Math.exp(-sinceHit / 2f));
        float burst = 6f * (1f - (float) Math.exp(-sinceHit / 0.35f));
        float warm = 1f - smooth(sinceHit / 2f);
        float fire = (float) Math.exp(-sinceHit / 0.3f);
        float far = distance(local(base, middle), eye);
        float thin = smoothRange(CLOUD_FAR - 60f, CLOUD_FAR, far);
        for (int i = 0; i < cloud.count; i++) {
            float alpha = 0.9f * fade * (i < FAR_PUFFS ? 1f : 1f - thin);
            if (alpha <= 0.01f) continue;
            float g = smooth((sinceHit - cloud.delay[i]) / (RISE * cloud.pace[i]));
            float sx = cloud.sx[i] * SHIP_SCALE + cloud.ox[i] * burst;
            float sy = cloud.sy[i] * SHIP_SCALE + cloud.oy[i] * burst;
            float sz = cloud.sz[i] * SHIP_SCALE + cloud.oz[i] * burst + carried;
            float[] from = {struck[0] + across[0] * sx + w[0] * sz, struck[1] + sy, struck[2] + across[2] * sx + w[2] * sz};
            float[] to = {middle[0] + (across[0] * cloud.x[i] + w[0] * cloud.z[i]) * wide, middle[1] + cloud.y[i] * wide,
                middle[2] + (across[2] * cloud.x[i] + w[2] * cloud.z[i]) * wide};
            float r0 = cloud.r0[i] * Math.min(1f, 0.55f + sinceHit / 0.3f);
            float r = r0 + (cloud.size[i] * wide - r0) * g;
            float[] tint = lerp(lerp(cloud.tint[i], STRUCK_GLOW, warm), FIRE, fire);
            ArWigwam.Quad puff = sprite(local(base, lerp(from, to, g)), 2.5f * r, cloud.spin[i] + cloud.turn[i] * sinceHit,
                PUFF + cloud.which[i], alpha, tint, right, up);
            if (fire > 0.02f) {
                puff = new ArWigwam.Quad(puff.model, puff.point, puff.texture, puff.alpha, 0.5f * fire);
                puff.tint = tint;
            }
            quads.add(puff);
        }
    }

    /** How far along its way (metres from where it was struck) the cloud has sailed, sinceHit seconds after the strike. */
    private static float cloudAlong(float sinceHit) {
        return CLOUD_SPEED * sinceHit - (CLOUD_SPEED - SPEED) * CLOUD_EASE * (1f - (float) Math.exp(-sinceHit / CLOUD_EASE));
    }

    /** A picture wide across at point, turned to the eye and spun by spin degrees, tinted. */
    private static ArWigwam.Quad sprite(float[] point, float wide, float spin, String texture, float alpha, float[] tint, float[] right,
                                        float[] up) {
        float c = (float) Math.cos(Math.toRadians(spin));
        float s = (float) Math.sin(Math.toRadians(spin));
        float[] x = {right[0] * c + up[0] * s, right[1] * c + up[1] * s, right[2] * c + up[2] * s};
        float[] y = {up[0] * c - right[0] * s, up[1] * c - right[1] * s, up[2] * c - right[2] * s};
        ArWigwam.Quad quad = new ArWigwam.Quad(facing(point, x, y, wide, wide), point, texture, alpha, 0f);
        quad.tint = tint;
        return quad;
    }

    // ---- The clouds ----

    /**
     * One cloud's puffs (seeded, so each ship's is its own): where each sits in the grown cloud
     * (its width 1: x across the ship's way, y up from its flat base, z along the way) and how big
     * it is; its shade (brighter up its heaps, greyer at the base); and where on the ship it
     * starts, which way the burst throws it, how soon and how fast it gathers, and its turn.
     * Biggest first, so far off the first few stand for it.
     */
    private static final class Cloud {
        final int count;
        final float[] x;
        final float[] y;
        final float[] z;
        final float[] size;
        final float[][] tint;
        final float[] sx;
        final float[] sy;
        final float[] sz;
        final float[] ox;
        final float[] oy;
        final float[] oz;
        final float[] r0;
        final float[] delay;
        final float[] pace;
        final float[] spin;
        final float[] turn;
        final int[] which;

        Cloud(int seed) {
            Random random = new Random(seed * 31L + 7L);
            float tall = 0.3f + 0.25f * random.nextFloat();
            float deep = 0.3f + 0.2f * random.nextFloat();
            float lean = (random.nextFloat() - 0.5f) * 0.25f;
            int n = 30 + random.nextInt(9);
            float[][] made = new float[n][];
            for (int i = 0; i < n; i++) {
                float r;
                float px;
                float py;
                float pz;
                if (i < n / 4) {
                    // The flat base.
                    pz = (random.nextFloat() - 0.5f) * 0.82f;
                    px = (random.nextFloat() - 0.5f) * deep * 0.8f;
                    r = 0.09f + 0.04f * random.nextFloat();
                    py = r * 0.5f;
                } else {
                    // Heaped on it, highest round its crown.
                    pz = (random.nextFloat() - 0.5f) * 0.78f;
                    float q = (pz - lean) / 0.46f;
                    float roof = tall * (float) Math.pow(Math.max(0.05f, 1f - q * q), 0.7);
                    r = 0.07f + (0.05f + 0.06f * random.nextFloat()) * (0.6f + 0.6f * roof / tall);
                    py = Math.max(r * 0.6f, (roof - r * 0.8f) * (0.3f + 0.7f * random.nextFloat()));
                    px = (random.nextFloat() - 0.5f) * deep * (0.45f + 0.55f * (1f - py / tall));
                }
                float light = Math.max(0.5f, Math.min(1f, 0.55f + 0.45f * (py + r * 0.4f) / tall + 0.08f * (random.nextFloat() - 0.5f)));
                // Where on the ship (its metres, unscaled) it billows from: the sails or the hull.
                boolean canvas = random.nextFloat() < 0.6f;
                float shipX = canvas ? (random.nextFloat() - 0.5f) * 5.5f : (random.nextFloat() - 0.5f) * 3.6f;
                float shipY = canvas ? 2f + 9f * random.nextFloat() : -1.5f + 3.2f * random.nextFloat();
                float shipZ = canvas ? (random.nextFloat() - 0.5f) * 7.5f : (random.nextFloat() - 0.5f) * 11f;
                float[] out = randomUnit(random);
                made[i] = new float[] {r, px, py, pz, light, shipX, shipY, shipZ, out[0], out[1], out[2],
                    1.5f + 2.5f * random.nextFloat(), 0.15f + 0.9f * random.nextFloat(), 0.55f + 0.45f * random.nextFloat(),
                    (random.nextFloat() - 0.5f) * 50f, (random.nextFloat() - 0.5f) * 1.2f, random.nextInt(PUFFS)};
            }
            java.util.Arrays.sort(made, (a, b) -> Float.compare(b[0], a[0]));
            count = n;
            x = new float[n];
            y = new float[n];
            z = new float[n];
            size = new float[n];
            tint = new float[n][];
            sx = new float[n];
            sy = new float[n];
            sz = new float[n];
            ox = new float[n];
            oy = new float[n];
            oz = new float[n];
            r0 = new float[n];
            delay = new float[n];
            pace = new float[n];
            spin = new float[n];
            turn = new float[n];
            which = new int[n];
            for (int i = 0; i < n; i++) {
                float[] m = made[i];
                size[i] = m[0];
                x[i] = m[1];
                y[i] = m[2];
                z[i] = m[3];
                tint[i] = lerp(CLOUD_SHADE, new float[] {1f, 1f, 1f}, m[4]);
                sx[i] = m[5];
                sy[i] = m[6];
                sz[i] = m[7];
                ox[i] = m[8];
                oy[i] = m[9];
                oz[i] = m[10];
                r0[i] = m[11];
                delay[i] = m[12];
                pace[i] = m[13];
                spin[i] = m[14];
                turn[i] = m[15];
                which[i] = (int) m[16];
            }
        }
    }

    private static final Map<Integer, Cloud> clouds = new HashMap<>();

    private static Cloud cloud(int seed) {
        synchronized (clouds) {
            Cloud cloud = clouds.get(seed);
            if (cloud == null) {
                if (clouds.size() > 40) clouds.clear();
                cloud = new Cloud(seed);
                clouds.put(seed, cloud);
            }
            return cloud;
        }
    }

    // ---- The timeline ----

    /**
     * One ship's run: which ship and which time round; its way across the sky, how high, how far
     * to one side of him it passes, where along its way his arrow meets it and when; its cloud;
     * and how far into its run it is.
     */
    private static final class Run {
        final int seed;
        final float age;
        final float heading;
        final float[] way;
        final float height;
        final float side;
        final float arrive;
        final float hitAt;
        final float hitAge;
        final float cloudHigh;
        final float cloudWide;

        Run(int slot, int round, float age) {
            this.seed = slot * 7919 + round % ROUNDS_A_CLOCK * 104729 + 13;
            this.age = age;
            float[] path = path(seed);
            height = path[0];
            way = new float[] {path[1], 0f, path[2]};
            heading = (float) Math.atan2(way[0], way[2]);
            side = path[3];
            arrive = path[4];
            hitAt = path[5];
            cloudHigh = path[6];
            cloudWide = path[7];
            hitAge = WARP + (hitAt - arrive) / SPEED;
        }

        /** Where it is (his frame), d metres along its way from where it passes nearest him. */
        float[] position(float d) {
            return new float[] {way[0] * d + way[2] * side, height, way[2] * d - way[0] * side};
        }

        /** How far along its way it is (metres) at age seconds into its run: out of warp at arrive, then sailing on. */
        float along(float age) {
            if (age < WARP) {
                float rest = 1f - age / WARP;
                return arrive - WARP_FROM * rest * rest * rest * rest;
            }
            return arrive + SPEED * (age - WARP);
        }
    }

    private static final Map<Integer, float[]> paths = new HashMap<>();

    /**
     * A ship's way across the sky (seed's own, the same every time): {height, its way x and z,
     * how far to one side of him it passes, where along its way it drops out of warp and where
     * his arrow meets it, its cloud's height and width}. It drops out of warp low in his reach
     * and is struck high in it, the whole way between within it, SAIL_LEAST to SAIL_MOST seconds
     * apart.
     */
    private static float[] path(int seed) {
        synchronized (paths) {
            float[] known = paths.get(seed);
            if (known != null) return known;
        }
        Random random = new Random(seed);
        float height = 36f;
        float[] from = null;
        float[] to = null;
        for (int attempt = 0; attempt < 64 && from == null; attempt++) {
            height = 30f + 12f * random.nextFloat();
            float[] a = skyWay((random.nextFloat() * 2f - 1f) * TWIST * 0.95f, AIM_RISE - LEAN * (0.6f + 0.3f * random.nextFloat()));
            float[] b = skyWay((random.nextFloat() * 2f - 1f) * TWIST * 0.95f, AIM_RISE + (random.nextFloat() * 2f - 1f) * LEAN * 0.35f);
            float[] pa = add(EYE, a, (height - EYE[1]) / a[1]);
            float[] pb = add(EYE, b, (height - EYE[1]) / b[1]);
            float sail = distance(pa, pb) / SPEED;
            if (sail < SAIL_LEAST || sail > SAIL_MOST) continue;
            boolean reach = true;
            for (int k = 0; k <= 6 && reach; k++) reach = leanFor(towards(lerp(pa, pb, k / 6f))) <= LEAN * 0.95f;
            if (!reach) continue;
            from = pa;
            to = pb;
        }
        if (from == null) {
            // (Never seen in 400 seeds; a sure way all the same: straight in at his modelled aim.)
            from = add(EYE, skyWay(0f, AIM_RISE - LEAN * 0.75f), (height - EYE[1]) / (float) Math.sin(AIM_RISE - LEAN * 0.75f));
            to = add(EYE, AIM, (height - EYE[1]) / AIM[1]);
        }
        float[] way = normalize(to[0] - from[0], 0f, to[2] - from[2]);
        float[] path = {
            height, way[0], way[2],
            to[0] * way[2] - to[2] * way[0],
            from[0] * way[0] + from[2] * way[2],
            to[0] * way[0] + to[2] * way[2],
            CLOUD_HIGH + 60f * random.nextFloat(),
            CLOUD_WIDE + 40f * random.nextFloat(),
        };
        synchronized (paths) {
            if (paths.size() > 80) paths.clear();
            paths.put(seed, path);
        }
        return path;
    }

    /** The way round (radians from his modelled aim's) and up (radians above the ground). */
    private static float[] skyWay(float round, float rise) {
        float a = AIM_ROUND + round;
        float flat = (float) Math.cos(rise);
        return new float[] {flat * (float) Math.sin(a), (float) Math.sin(rise), flat * (float) Math.cos(a)};
    }

    /** The ship in slot's run `back` rounds ago (0 the current one), or null if it isn't under way. */
    private static Run run(int slot, float time, int back) {
        float start = FIRST + slot * APART;
        if (time < start) return null;
        int round = (int) Math.floor((time - start) / PERIOD) - back;
        if (round < 0) return null;
        float age = time - start - round * PERIOD;
        Run run = new Run(slot, round, age);
        return age > run.hitAge + CLOUD_LIFE ? null : run;
    }

    /** The ship's model (world), stretched as it drops out of warp, swelling a little as it bursts; null when gone. */
    private static float[] shipModel(float[] base, Run run, float time) {
        float sinceHit = run.age - run.hitAge;
        if (sinceHit > FADE) return null;
        float[] at = run.position(run.along(run.age));
        float[] m = base.clone();
        Matrix.translateM(m, 0, at[0], at[1], at[2]);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(run.heading), 0f, 1f, 0f);
        // A slow roll and pitch as it sails the sky.
        Matrix.rotateM(m, 0, 2.5f * (float) Math.sin(time * 0.6f + run.seed), 0f, 0f, 1f);
        Matrix.rotateM(m, 0, 1.5f * (float) Math.sin(time * 0.45f + run.seed * 0.3f), 1f, 0f, 0f);
        float u = Math.min(1f, run.age / WARP);
        float stretch = 1f + 6f * (1f - u) * (1f - u) * (1f - u);
        float swell = SHIP_SCALE * (1f + 0.08f * smooth(Math.max(0f, sinceHit) / FADE));
        Matrix.scaleM(m, 0, swell, swell, stretch * swell);
        return m;
    }

    /** The arrow in flight (world), from his nock to the ship, slowing as it climbs; null when not flying. */
    private static float[] arrowModel(float[] base, float[] model, Run run) {
        float since = run.age - (run.hitAge - FLIGHT);
        if (since < 0f || since >= FLIGHT) return null;
        float[] from = releaseNock(model, run);
        float[] to = local(base, run.position(run.hitAt));
        float[] at = lerp(from, to, flight(since / FLIGHT));
        return alongY(at, sub(to, from));
    }

    private static float flight(float s) {
        return 1f - (float) Math.pow(1f - Math.min(1f, s), 1.6);
    }

    /** Where (world) the arrow leaves his string for run's ship: his nock, as he is turned to aim at it. */
    private static float[] releaseNock(float[] model, Run run) {
        float[] way = towards(run.position(run.hitAt));
        Pose pose = new Pose();
        keepClear(pose, way, way);
        float[] m = new float[16];
        Matrix.multiplyMM(m, 0, model, 0, bodyMatrix(pose, true), 0);
        return local(m, NOCK);
    }

    /** One of his shots: its ship's run, when that ship set out, when he looses, and which way he aims. */
    private static final class Shot {
        final Run run;
        final float start;
        final float release;
        final float[] way;

        Shot(Run run, float start) {
            this.run = run;
            this.start = start;
            release = start + run.hitAge - FLIGHT;
            way = towards(run.position(run.hitAt));
        }
    }

    /** His last shot at or before time and his next after it (either null). */
    private static Shot[] shotsAround(float time) {
        Shot before = null;
        Shot after = null;
        int round = (int) Math.floor((time - FIRST) / PERIOD);
        for (int r = Math.max(0, round - 1); r <= round + 1; r++) {
            for (int slot = 0; slot < SHIPS; slot++) {
                float start = FIRST + slot * APART + r * PERIOD;
                Run plan = new Run(slot, r, 0f);
                float release = start + plan.hitAge - FLIGHT;
                if (release <= time) {
                    if (before == null || release > before.release) before = new Shot(plan, start);
                } else if (after == null || release < after.release) {
                    after = new Shot(plan, start);
                }
            }
        }
        return new Shot[] {before, after};
    }

    // ---- His pose ----

    /**
     * How he is at a moment (his frame): his waist's turn (twist and lean, about WAIST), his bow
     * arm's swing (about his left shoulder; none since 2026-12-12: his waist turns his arms with
     * him) and his head's turn to watch (about the base of his neck), each {axis x, y, z,
     * radians}; his draw hand and where its elbow points, the string's middle, and the arrow on
     * the string (its nock and the way it points; null: none) and how much of it shows.
     */
    private static final class Pose {
        float[] waist = {0f, 0f, 1f, 0f};
        float[] bowArm = {0f, 0f, 1f, 0f};
        float[] head = {0f, 0f, 1f, 0f};
        float[] hand = NOCK;
        float[] pole = POLE_DRAW;
        float[] string = NOCK;
        float[] arrowNock = NOCK;
        float[] arrowWay = AIM;
        float arrowShows = 1f;
    }

    /** His waist's and head's turns at time (for his hair). */
    private static float[][] turns(float time) {
        Pose pose = pose(time);
        return new float[][] {pose.waist, pose.head};
    }

    /** His pose at time (seconds since placed). */
    private static Pose pose(float time) {
        Shot[] shots = shotsAround(time);
        Shot before = shots[0];
        Shot after = shots[1];
        Pose pose = new Pose();
        float[] want = aim(time, before, after);
        float[] waist = waistFor(want);
        float[] look = look(time, before, after, turned(GAZE, waist, waist[3], null));
        // How far he has drawn while he follows a ship (SET_DRAW once he has turned to it, and his
        // hand is back at the string after his last shot).
        float set = 0f;
        if (after != null) {
            set = SET_DRAW * smoothRange(WARP, WARP + SPOT, time - after.start);
            if (before != null) set *= smoothRange(before.release + RECOVER, before.release + RECOVER + 0.5f, time);
        }
        if (before != null && time < before.release + RECOVER) {
            recover(pose, time - before.release);
        } else if (after != null && time > drawWindow(before, after)[0]) {
            // Drawing, then on his mark, settling the last few millimetres.
            float[] window = drawWindow(before, after);
            float drawing = easeInOut(clamp01((time - window[0]) / Math.max(0.05f, window[1] - window[0])));
            drawn(pose, set + (1f - set) * drawing + 0.012f * clamp01((time - window[1]) / Math.max(0.05f, after.release - window[1])));
        } else if (before == null) {
            // Placed fully drawn, as modelled: he lets down to the string's rest (or his set, a ship in sight).
            drawn(pose, set + (1f - set) * (1f - easeInOut(clamp01((time - LET_DOWN) / LET_DOWN_TIME))));
        } else {
            drawn(pose, set);
        }
        keepClear(pose, want, look);
        return pose;
    }

    /**
     * His waist's turn to aim along want: round about the upright to where it lies (up to TWIST,
     * less near straight up), then leaning the rest of the way (up to LEAN: no further).
     */
    private static float[] waistFor(float[] want) {
        float twist = twistFor(want);
        float[] turn = {0f, 1f, 0f, twist};
        float[] lean = rotation(AIM, turned(want, UPRIGHT, -twist, null));
        lean[3] = Math.min(lean[3], LEAN);
        return compose(turn, lean);
    }

    /** His waist's turn round the upright towards want (radians): less the nearer it is straight up, where a lean is the smaller move. */
    private static float twistFor(float[] want) {
        float flat = (float) Math.hypot(want[0], want[2]);
        if (flat < 1e-4f) return 0f;
        float round = (float) Math.atan2(want[0], want[2]) - AIM_ROUND;
        round = (float) Math.atan2(Math.sin(round), Math.cos(round));
        return Math.max(-TWIST, Math.min(TWIST, round)) * flat * flat / (0.12f + flat * flat);
    }

    /** How far he leans to aim along want, once turned round to it (radians; past LEAN it is out of his reach). */
    private static float leanFor(float[] want) {
        return rotation(AIM, turned(want, UPRIGHT, -twistFor(want), null))[3];
    }

    /** Aims him along want (his whole upper body, from his waist) and turns his head towards look, heed of the way. */
    private static void aimAt(Pose pose, float[] want, float[] look, float heed) {
        pose.waist = waistFor(want);
        pose.head = headTowards(turned(look, pose.waist, -pose.waist[3], null));
        pose.head[3] *= heed;
    }

    /**
     * Aims him along want, his head towards look, keeping the arrow and string off his face
     * (2026-12-02, Jeremy: the string went into his body and neck): if his head's turn would
     * bring his face nearer than clearAt, it turns less.
     */
    private static void keepClear(Pose pose, float[] want, float[] look) {
        aimAt(pose, want, look, 1f);
        float clear = clearAt;
        if (clearOf(pose, clear)) return;
        float heed = 0f;
        float most = 1f;
        for (int i = 0; i < 5; i++) {
            float mid = 0.5f * (heed + most);
            aimAt(pose, want, look, mid);
            if (clearOf(pose, clear)) heed = mid; else most = mid;
        }
        aimAt(pose, want, look, heed);
    }

    /**
     * His chest, neck and head as modelled wherever the arrow or the string could come near them
     * (GUARD_NEAR of where they are drawn or braced): each point and the 64ths of his bow arm's
     * swing and of his head's turn it takes.
     */
    private static float[] guardPoints(Skin[] skin) {
        float[] drawnTip = add(NOCK, AIM, ARROW_LENGTH);
        float[] bracedTip = add(NOCK0, AIM, ARROW_LENGTH);
        float[] p = new float[3];
        float[] out = new float[0];
        int count = 0;
        for (int pass = 0; pass < 2; pass++) {
            count = 0;
            java.util.HashSet<Long> cells = new java.util.HashSet<>();
            for (Skin part : skin) {
                if (part == null) continue;
                for (int i = 0; i < part.kind.length; i++) {
                    if (part.kind[i] != TRUNK || part.upper[i] > LEVELS / 3) continue;
                    System.arraycopy(part.rest, i * 8, p, 0, 3);
                    float near = Math.min(segmentDistance(p, NOCK, drawnTip), segmentDistance(p, NOCK0, bracedTip));
                    near = Math.min(near, Math.min(segmentDistance(p, NOCK, TIP0), segmentDistance(p, NOCK, TIP1)));
                    near = Math.min(near, Math.min(segmentDistance(p, NOCK0, TIP0), segmentDistance(p, NOCK0, TIP1)));
                    if (near > GUARD_NEAR) continue;
                    long cell = ((long) Math.floor(p[0] / GUARD_CELL) + 512L) * 1048576L
                            + ((long) Math.floor(p[1] / GUARD_CELL) + 512L) * 1024L + ((long) Math.floor(p[2] / GUARD_CELL) + 512L);
                    if (!cells.add(cell)) continue;
                    if (pass == 1) {
                        int o = count * 5;
                        System.arraycopy(p, 0, out, o, 3);
                        out[o + 3] = part.upper[i];
                        out[o + 4] = part.head[i];
                    }
                    count++;
                }
            }
            if (pass == 0) out = new float[count * 5];
        }
        guard = out;
        float modelled = clearance(new Pose());
        clearAt = Math.min(CLEAR, modelled - 0.005f);
        android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US,
                "archer guard points %d, modelled clearance %.4f m, kept to %.4f m", count, modelled, clearAt));
        return out;
    }

    /** Whether the arrow on his string and the string keep clear (metres) of his chest, neck and head in pose. */
    private static boolean clearOf(Pose pose, float clear) {
        return clearance(pose, clear) >= clear;
    }

    /** How near (metres) the arrow on his string and the string come to his chest, neck and head in pose. */
    private static float clearance(Pose pose) {
        return clearance(pose, -1f);
    }

    /** As clearance(pose), but stopping (with what it found) once anything is nearer than enough. */
    private static float clearance(Pose pose, float enough) {
        float[] points = guard;
        if (points == null) return Float.MAX_VALUE;
        float[] arm = pose.bowArm;
        float[] a = turned(pose.string, arm, arm[3], L_SH);
        float[] t0 = turned(TIP0, arm, arm[3], L_SH);
        float[] t1 = turned(TIP1, arm, arm[3], L_SH);
        float[] b = pose.arrowNock != null ? turned(add(pose.string, AIM, ARROW_LENGTH), arm, arm[3], L_SH) : null;
        float[][] swing = steps(arm[3]);
        float[][] nod = steps(pose.head[3]);
        float[] v = new float[3];
        float near = Float.MAX_VALUE;
        for (int i = 0; i < points.length; i += 5) {
            System.arraycopy(points, i, v, 0, 3);
            int up = (int) points[i + 3];
            int hd = (int) points[i + 4];
            if (up > 0 && swing[0][up] < 1f) rodrigues(v, 0, arm, swing[0][up], swing[1][up], L_SH);
            if (hd > 0 && nod[0][hd] < 1f) rodrigues(v, 0, pose.head, nod[0][hd], nod[1][hd], NECK_BASE);
            float d = Math.min(segmentDistance(v, a, t0), segmentDistance(v, a, t1));
            if (b != null) d = Math.min(d, segmentDistance(v, a, b));
            near = Math.min(near, d);
            if (near < enough) return near;
        }
        return near;
    }

    /**
     * His head's turn (about NECK_BASE) to look along way (his frame before his waist turns): round
     * about his neck from GAZE, then nodding about the way across it, each eased towards its limit.
     */
    private static float[] headTowards(float[] way) {
        float[] gazeFlat = add(GAZE, NECK_UP, -dot(GAZE, NECK_UP));
        float[] wayFlat = add(way, NECK_UP, -dot(way, NECK_UP));
        float round = 0f;
        if (length(wayFlat) > 1e-3f && length(gazeFlat) > 1e-3f) {
            round = (float) Math.atan2(dot(cross(gazeFlat, wayFlat), NECK_UP), dot(gazeFlat, wayFlat));
        }
        // Straight behind him he would have to choose a side: his head eases back round instead.
        round = TURN * (float) Math.tanh(round / TURN) * smooth((float) (Math.PI - Math.abs(round)) / 0.8f);
        float[] yaw = {NECK_UP[0], NECK_UP[1], NECK_UP[2], round};
        float[] facing = turned(GAZE, NECK_UP, round, null);
        float rise = (float) (Math.asin(Math.max(-1f, Math.min(1f, dot(way, NECK_UP))))
                - Math.asin(Math.max(-1f, Math.min(1f, dot(facing, NECK_UP)))));
        float limit = rise > 0f ? TIP : NOD;
        rise = limit * (float) Math.tanh(rise / limit);
        float[] across = cross(facing, NECK_UP);
        float span = length(across);
        if (span < 1e-5f) return yaw;
        float[] pitch = {across[0] / span, across[1] / span, across[2] / span, rise};
        return compose(pitch, yaw);
    }

    /**
     * Where he looks at time: at the next ship as soon as it drops out of warp; after a shot, at
     * the ship he shot until it has burst and a moment after (WATCH), then as his body faces
     * (gaze: his modelled gaze, turned with his waist).
     */
    private static float[] look(float time, Shot before, Shot after, float[] gaze) {
        float[] rest = gaze;
        if (before != null) {
            float struck = before.start + before.run.hitAge;
            float[] shot = towards(before.run.position(before.run.along(Math.min(time - before.start, before.run.hitAge))));
            rest = slerp(shot, gaze, smoothRange(struck + WATCH, struck + WATCH + 1.5f, time));
        }
        if (after == null) return rest;
        float age = time - after.start;
        float seen = smoothRange(WARP, WARP + SPOT_LOOK, age);
        return seen > 0f ? slerp(rest, towards(after.run.position(after.run.along(age))), seen) : rest;
    }

    /**
     * Which way he aims at time: as a ship drops out of warp he turns to it (over SPOT) and
     * follows it, leading it by his arrow's flight (where it will be when an arrow loosed now
     * would reach it), so when he looses he is on the point where his arrow meets it. Between
     * ships he stays where he last shot (at first, his modelled aim).
     */
    private static float[] aim(float time, Shot before, Shot after) {
        float[] want = before != null ? before.way : AIM;
        if (after == null) return want;
        float age = time - after.start;
        float seen = smoothRange(WARP, WARP + SPOT, age);
        if (seen <= 0f) return want;
        float[] ahead = towards(after.run.position(after.run.along(Math.min(age + FLIGHT, after.run.hitAge))));
        return slerp(want, ahead, seen);
    }

    /**
     * When he draws for after's shot, {from, drawn by}: DRAWING and HOLD before he looses, but not
     * before his hand is back at the string after before's shot (two ships close together: then
     * he draws quicker and holds less).
     */
    private static float[] drawWindow(Shot before, Shot after) {
        float start = after.release - DRAWING - HOLD;
        if (before != null) start = Math.max(start, before.release + RECOVER);
        float end = Math.min(after.release, Math.max(start + 0.5f, after.release - HOLD));
        return new float[] {start, end};
    }

    /** The arrow on the string, drawn this far from rest (0) to his full draw (1). */
    private static void drawn(Pose pose, float drawing) {
        float[] at = lerp(NOCK0, NOCK, drawing);
        pose.hand = at;
        pose.string = at;
        pose.pole = POLE_DRAW;
        pose.arrowNock = at;
        pose.arrowWay = normalize(GRIP[0] - at[0], GRIP[1] - at[1], GRIP[2] - at[2]);
    }

    /**
     * since seconds after he looses: the string springs back to rest and shivers; his hand
     * follows through past his jaw, then comes back to the string, and the next arrow is there on
     * it, showing as his fingers reach it.
     */
    private static void recover(Pose pose, float since) {
        float spring = (float) Math.exp(-since / 0.015f);
        float shiver = 0.012f * (float) Math.sin(2 * Math.PI * 14 * since) * (float) Math.exp(-since / 0.15f);
        pose.string = add(lerp(NOCK0, NOCK, spring), AIM, shiver);
        pose.pole = POLE_DRAW;
        pose.arrowNock = null;
        if (since < FOLLOW_THROUGH) {
            pose.hand = lerp(NOCK, FOLLOW, 1f - (float) Math.pow(1f - clamp01(since / 0.12f), 3));
            return;
        }
        float back = smooth(clamp01((since - FOLLOW_THROUGH) / (RECOVER - FOLLOW_THROUGH)));
        pose.hand = lerp(FOLLOW, NOCK0, back);
        float shows = smoothRange(0.7f, 1f, back);
        if (shows <= 0f) return;
        pose.arrowNock = pose.hand;
        pose.arrowWay = normalize(GRIP[0] - pose.hand[0], GRIP[1] - pose.hand[1], GRIP[2] - pose.hand[2]);
        pose.arrowShows = shows;
    }

    /**
     * His draw arm reaching hand (his frame, before the turn) with its elbow towards pole: the
     * upper arm's turn about his shoulder and the forearm's about his elbow (each an axis and an
     * angle; the forearm's as before the upper arm's turn).
     */
    private static float[][] arm(float[] hand, float[] pole) {
        float[] reach = sub(hand, R_SH);
        float d = length(reach);
        float[] dir = d > 1e-5f ? times(reach, 1f / d) : normalize(R_EL[0] - R_SH[0], R_EL[1] - R_SH[1], R_EL[2] - R_SH[2]);
        d = Math.max(Math.abs(UPPER_ARM - FOREARM) + 0.01f, Math.min(UPPER_ARM + FOREARM - 0.002f, d));
        float a = (UPPER_ARM * UPPER_ARM - FOREARM * FOREARM + d * d) / (2f * d);
        float h = (float) Math.sqrt(Math.max(0f, UPPER_ARM * UPPER_ARM - a * a));
        float[] toPole = sub(pole, R_SH);
        float[] side = add(toPole, dir, -dot(toPole, dir));
        if (length(side) < 1e-4f) side = cross(dir, CHEST_X);
        side = normalize(side[0], side[1], side[2]);
        float[] elbow = add(add(R_SH, dir, a), side, h);
        float[] wrist = add(R_SH, dir, d);
        float[] upper = rotation(sub(R_EL, R_SH), sub(elbow, R_SH));
        float[] handBack = turned(wrist, upper, -upper[3], R_SH);
        float[] fore = rotation(sub(NOCK, R_EL), sub(handBack, R_EL));
        return new float[][] {upper, fore};
    }

    /** His body's turn as a matrix (his frame): his waist's about WAIST, and with arm his bow arm's too, about his left shoulder. */
    private static float[] bodyMatrix(Pose pose, boolean arm) {
        float[] m = new float[16];
        Matrix.setIdentityM(m, 0);
        turnAbout(m, pose.waist, WAIST);
        if (arm) turnAbout(m, pose.bowArm, L_SH);
        return m;
    }

    private static void turnAbout(float[] m, float[] turn, float[] pivot) {
        if (Math.abs(turn[3]) < 1e-6f) return;
        Matrix.translateM(m, 0, pivot[0], pivot[1], pivot[2]);
        Matrix.rotateM(m, 0, (float) Math.toDegrees(turn[3]), turn[0], turn[1], turn[2]);
        Matrix.translateM(m, 0, -pivot[0], -pivot[1], -pivot[2]);
    }

    /** The turn b then a, as one {axis x, y, z, radians}. */
    private static float[] compose(float[] a, float[] b) {
        float sa = (float) Math.sin(a[3] / 2);
        float sb = (float) Math.sin(b[3] / 2);
        float aw = (float) Math.cos(a[3] / 2);
        float bw = (float) Math.cos(b[3] / 2);
        float ax = a[0] * sa, ay = a[1] * sa, az = a[2] * sa;
        float bx = b[0] * sb, by = b[1] * sb, bz = b[2] * sb;
        float w = aw * bw - ax * bx - ay * by - az * bz;
        float x = aw * bx + ax * bw + ay * bz - az * by;
        float y = aw * by - ax * bz + ay * bw + az * bx;
        float z = aw * bz + ax * by - ay * bx + az * bw;
        float sine = (float) Math.sqrt(x * x + y * y + z * z);
        if (sine < 1e-7f) return new float[] {0f, 0f, 1f, 0f};
        return new float[] {x / sine, y / sine, z / sine, 2f * (float) Math.atan2(sine, w)};
    }

    // ---- Posing his body ----

    // What each vertex of his bronze follows: nothing (his legs, hips and the rock), his trunk
    // (turning up from his waist), the rest of his upper body, his draw arm, his bow, or the string.
    private static final byte STILL = 0;
    private static final byte TRUNK = 1;
    private static final byte UPPER_BODY = 2;
    private static final byte DRAW_ARM = 3;
    private static final byte BOW = 4;
    private static final byte STRING = 5;
    // A vertex whose kind the weights leave to the app: the bow's or the string's.
    private static final int WORK_OUT = 255;

    /**
     * How each vertex of a part (its data as modelled, 8 floats each) follows his pose: what it
     * belongs to, and how much of his waist's turn (lower), his bow arm's swing (upper), his
     * head's turn, and his draw arm's shoulder and elbow it takes (from his rig's weights,
     * export_archer2.py); along the bow (-1 to 1 tip to tip) or the string (0 at its tip, 1 at the
     * nock). The weights are kept in 64ths (LEVELS), so each frame works out each turn once for
     * each 64th rather than once for each vertex.
     */
    private static final class Skin {
        final float[] rest;
        final byte[] kind;
        final byte[] lower;
        final byte[] upper;
        final byte[] head;
        final byte[] shoulder;
        final byte[] elbow;
        final float[] along;

        /** rows: six bytes a vertex (kind, lower, upper, head, shoulder, elbow), from offset. */
        Skin(float[] rest, byte[] rows, int offset) {
            this.rest = rest;
            int n = rest.length / 8;
            kind = new byte[n];
            lower = new byte[n];
            upper = new byte[n];
            head = new byte[n];
            shoulder = new byte[n];
            elbow = new byte[n];
            along = new float[n];
            float[] p = new float[3];
            for (int i = 0; i < n; i++) {
                int r = offset + i * 6;
                if ((rows[r] & 0xff) != WORK_OUT) {
                    kind[i] = rows[r];
                    lower[i] = rows[r + 1];
                    upper[i] = rows[r + 2];
                    head[i] = rows[r + 3];
                    shoulder[i] = rows[r + 4];
                    elbow[i] = rows[r + 5];
                    continue;
                }
                // The bow and string turn with his waist and swing with his bow arm; the string
                // and the bow's limbs also bend as he draws (each nearest its own line).
                p[0] = rest[i * 8];
                p[1] = rest[i * 8 + 1];
                p[2] = rest[i * 8 + 2];
                lower[i] = level(1f);
                upper[i] = level(1f);
                float d0 = segmentDistance(p, TIP0, NOCK);
                float d1 = segmentDistance(p, TIP1, NOCK);
                if (Math.min(d0, d1) < 0.0065f) {
                    kind[i] = STRING;
                    along[i] = d0 <= d1 ? segmentT(p, TIP0, NOCK) : segmentT(p, TIP1, NOCK);
                    continue;
                }
                float[] b = onBow(p);
                if (b[0] < b[2] + 0.006f && distance(p, GRIP) > 0.055f) {
                    kind[i] = BOW;
                    along[i] = b[1];
                } else {
                    kind[i] = UPPER_BODY;
                }
            }
        }
    }

    // Each placed archer's own posed body: its meshes, their data, and the pose they were last posed in.
    private static final class Posed {
        final ArGl.Mesh[] meshes;
        final float[][] data;
        final float[] last = new float[21];

        Posed(Part[] loaded, Skin[] skin) {
            meshes = new ArGl.Mesh[loaded.length];
            data = new float[loaded.length][];
            for (int i = 0; i < loaded.length; i++) {
                if (skin[i] == null) continue;
                ShortBuffer source = loaded[i].mesh.indices.duplicate();
                source.position(0);
                short[] triangles = new short[source.remaining()];
                source.get(triangles);
                data[i] = skin[i].rest.clone();
                meshes[i] = new ArGl.Mesh(data[i], triangles);
            }
            last[0] = Float.NaN;
        }
    }

    private static final Map<String, Posed> posedByKey = new HashMap<>();

    /** key's archer's body in pose (meshes for the parts that move, null for the rest). */
    private static ArGl.Mesh[] posed(String key, Part[] loaded, Pose pose) {
        Skin[] skin = skins;
        if (skin == null) return null;
        Posed posed;
        synchronized (posedByKey) {
            posed = posedByKey.get(key);
            if (posed == null) {
                if (posedByKey.size() > 6) posedByKey.clear();
                posed = new Posed(loaded, skin);
                posedByKey.put(key, posed);
            }
        }
        float[] now = new float[21];
        System.arraycopy(pose.waist, 0, now, 0, 4);
        System.arraycopy(pose.bowArm, 0, now, 4, 4);
        System.arraycopy(pose.head, 0, now, 8, 4);
        System.arraycopy(pose.hand, 0, now, 12, 3);
        System.arraycopy(pose.pole, 0, now, 15, 3);
        System.arraycopy(pose.string, 0, now, 18, 3);
        if (java.util.Arrays.equals(now, posed.last)) return posed.meshes;
        System.arraycopy(now, 0, posed.last, 0, now.length);
        float[][] arm = arm(pose.hand, pose.pole);
        for (int i = 0; i < loaded.length; i++) {
            if (skin[i] == null) continue;
            pose(skin[i], pose, arm, posed.data[i]);
            FloatBuffer vertices = posed.meshes[i].vertices;
            vertices.position(0);
            vertices.put(posed.data[i]).position(0);
        }
        return posed.meshes;
    }

    // How finely the weights are kept (in 64ths).
    private static final int LEVELS = 64;

    private static byte level(float weight) {
        return (byte) Math.round(clamp01(weight) * LEVELS);
    }

    /** The cosines and sines of angle taken in 64ths, 0 to all of it. */
    private static float[][] steps(float angle) {
        float[][] out = new float[2][LEVELS + 1];
        for (int j = 0; j <= LEVELS; j++) {
            out[0][j] = (float) Math.cos(angle * j / LEVELS);
            out[1][j] = (float) Math.sin(angle * j / LEVELS);
        }
        return out;
    }

    /** Poses one part: each vertex as modelled, bent by the bow and string, turned by his draw arm, bow arm, head and waist. */
    private static void pose(Skin skin, Pose pose, float[][] arm, float[] out) {
        float[][] waistTurn = steps(pose.waist[3]);
        float[][] swingTurn = steps(pose.bowArm[3]);
        float[][] headTurn = steps(pose.head[3]);
        float[] upperArm = arm[0];
        float[] forearm = arm[1];
        float[][] shoulderTurn = steps(upperArm[3]);
        float[][] elbowTurn = steps(forearm[3]);
        float flex = clamp01((dot(sub(GRIP, pose.string), AIM) - BRACE) / (DRAWN - BRACE));
        float[] tips = times(AIM, TIP_FLEX * (1f - flex));
        float[] pull = sub(pose.string, NOCK);
        float[] rest = skin.rest;
        float[] v = new float[6];
        int n = skin.kind.length;
        for (int i = 0, o = 0; i < n; i++, o += 8) {
            byte kind = skin.kind[i];
            // His legs never move (out already holds them as modelled).
            if (kind == STILL) continue;
            System.arraycopy(rest, o, v, 0, 6);
            if (kind == BOW) {
                float t2 = skin.along[i] * skin.along[i];
                v[0] += tips[0] * t2;
                v[1] += tips[1] * t2;
                v[2] += tips[2] * t2;
            } else if (kind == STRING) {
                float u = skin.along[i];
                v[0] += tips[0] * (1f - u) + pull[0] * u;
                v[1] += tips[1] * (1f - u) + pull[1] * u;
                v[2] += tips[2] * (1f - u) + pull[2] * u;
            } else if (kind == DRAW_ARM) {
                turn(v, forearm, elbowTurn, skin.elbow[i], R_EL);
                turn(v, upperArm, shoulderTurn, skin.shoulder[i], R_SH);
            }
            turn(v, pose.bowArm, swingTurn, skin.upper[i], L_SH);
            turn(v, pose.head, headTurn, skin.head[i], NECK_BASE);
            turn(v, pose.waist, waistTurn, skin.lower[i], WAIST);
            System.arraycopy(v, 0, out, o, 6);
        }
    }

    /** Turns v (a point and its normal) about axis through pivot by step 64ths of a turn (its cosines and sines). */
    private static void turn(float[] v, float[] axis, float[][] turn, int step, float[] pivot) {
        if (step <= 0) return;
        float c = turn[0][step];
        float s = turn[1][step];
        if (c >= 1f) return;
        rodrigues(v, 0, axis, c, s, pivot);
        rodrigues(v, 3, axis, c, s, null);
    }

    private static void rodrigues(float[] v, int o, float[] k, float c, float s, float[] pivot) {
        float x = v[o];
        float y = v[o + 1];
        float z = v[o + 2];
        if (pivot != null) {
            x -= pivot[0];
            y -= pivot[1];
            z -= pivot[2];
        }
        float d = (k[0] * x + k[1] * y + k[2] * z) * (1f - c);
        float rx = x * c + (k[1] * z - k[2] * y) * s + k[0] * d;
        float ry = y * c + (k[2] * x - k[0] * z) * s + k[1] * d;
        float rz = z * c + (k[0] * y - k[1] * x) * s + k[2] * d;
        if (pivot != null) {
            rx += pivot[0];
            ry += pivot[1];
            rz += pivot[2];
        }
        v[o] = rx;
        v[o + 1] = ry;
        v[o + 2] = rz;
    }

    /** p turned about axis (unit) by angle (radians), about pivot (null: a direction). */
    private static float[] turned(float[] p, float[] axis, float angle, float[] pivot) {
        float[] v = {p[0], p[1], p[2]};
        if (Math.abs(angle) < 1e-6f) return v;
        rodrigues(v, 0, axis, (float) Math.cos(angle), (float) Math.sin(angle), pivot);
        return v;
    }

    /** The turn taking from to the way of to: its axis and angle {x, y, z, radians}. */
    private static float[] rotation(float[] from, float[] to) {
        float[] axis = cross(from, to);
        float sine = length(axis);
        float angle = (float) Math.atan2(sine, dot(from, to));
        if (sine < 1e-7f) return new float[] {0f, 0f, 1f, 0f};
        return new float[] {axis[0] / sine, axis[1] / sine, axis[2] / sine, angle};
    }

    /** How far along the segment a to b (0 to 1) the nearest point to p is. */
    private static float segmentT(float[] p, float[] a, float[] b) {
        float bx = b[0] - a[0];
        float by = b[1] - a[1];
        float bz = b[2] - a[2];
        return clamp01(((p[0] - a[0]) * bx + (p[1] - a[1]) * by + (p[2] - a[2]) * bz) / Math.max(1e-9f, bx * bx + by * by + bz * bz));
    }

    /** How far p is from the segment a to b. */
    private static float segmentDistance(float[] p, float[] a, float[] b) {
        float t = segmentT(p, a, b);
        float dx = p[0] - a[0] - (b[0] - a[0]) * t;
        float dy = p[1] - a[1] - (b[1] - a[1]) * t;
        float dz = p[2] - a[2] - (b[2] - a[2]) * t;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** How far p is from the bow's line, where along it (-1 to 1, tip to tip), and the bow's thickness there. */
    private static float[] onBow(float[] p) {
        float best = Float.MAX_VALUE;
        float at = 0f;
        int last = BOW_LINE.length - 1;
        for (int i = 0; i < last; i++) {
            float d = segmentDistance(p, BOW_LINE[i], BOW_LINE[i + 1]);
            if (d < best) {
                best = d;
                at = -1f + 2f * (i + segmentT(p, BOW_LINE[i], BOW_LINE[i + 1])) / last;
            }
        }
        return new float[] {best, at, 0.009f + 0.011f * (float) Math.pow(1f - Math.abs(at), 1.5)};
    }

    /** The bow's line as build_archer.py draws it: from the grip out to each tip, curving back, its ends recurved. */
    private static float[][] bowLine() {
        float[][] line = new float[29][3];
        for (int i = -14; i <= 14; i++) {
            float t = i / 14f;
            float k = 0.07f * Math.max(0f, Math.abs(t) - 0.8f) / 0.2f + 0.015f - 0.3f * t * t;
            for (int c = 0; c < 3; c++) line[i + 14][c] = GRIP[c] + ACROSS[c] * 0.7f * t + AIM[c] * k;
        }
        return line;
    }

    // ---- Small helpers ----

    private static float[] add(float[] p, float[] d, float k) {
        return new float[] {p[0] + d[0] * k, p[1] + d[1] * k, p[2] + d[2] * k};
    }

    private static float[] sub(float[] a, float[] b) {
        return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    private static float[] times(float[] a, float k) {
        return new float[] {a[0] * k, a[1] * k, a[2] * k};
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float[] cross(float[] a, float[] b) {
        return new float[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static float length(float[] a) {
        return (float) Math.sqrt(dot(a, a));
    }

    private static float distance(float[] a, float[] b) {
        return length(sub(a, b));
    }

    private static float clamp01(float t) {
        return Math.max(0f, Math.min(1f, t));
    }

    private static float easeInOut(float t) {
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    /** The way from where he looks to p (his frame). */
    private static float[] towards(float[] p) {
        return normalize(p[0] - EYE[0], p[1] - EYE[1], p[2] - EYE[2]);
    }

    /** From way a towards way b (unit), t of the way round. */
    private static float[] slerp(float[] a, float[] b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        float c = Math.max(-1f, Math.min(1f, dot(a, b)));
        float angle = (float) Math.acos(c);
        float s = (float) Math.sin(angle);
        if (s < 1e-4f) return t < 0.5f ? a : b;
        float wa = (float) Math.sin((1f - t) * angle) / s;
        float wb = (float) Math.sin(t * angle) / s;
        return normalize(a[0] * wa + b[0] * wb, a[1] * wa + b[1] * wb, a[2] * wa + b[2] * wb);
    }

    /** A way picked evenly over all directions. */
    private static float[] randomUnit(Random random) {
        float z = 2f * random.nextFloat() - 1f;
        float a = (float) (2 * Math.PI * random.nextFloat());
        float r = (float) Math.sqrt(Math.max(0f, 1f - z * z));
        return new float[] {r * (float) Math.cos(a), z, r * (float) Math.sin(a)};
    }

    // ---- QA (ArModelPreview) ----

    /** The first round's shot at the ship in slot: {when he looses, where it strikes (x, y, z, his frame), when the ship set out}. */
    static float[] qaShot(int slot) {
        Run run = new Run(slot, 0, 0f);
        float start = FIRST + slot * APART;
        float[] hit = run.position(run.hitAt);
        return new float[] {start + run.hitAge - FLIGHT, hit[0], hit[1], hit[2], start, FLIGHT};
    }

    /** How long posing his body takes on this phone (ms a frame, over a shot's draw, loose and recovery). */
    static float qaPoseMillis() {
        Part[] loaded = parts;
        if (loaded == null) return -1f;
        float release = qaShot(0)[0];
        int frames = 120;
        long start = System.nanoTime();
        for (int i = 0; i < frames; i++) posed("qa-timing", loaded, pose(release - 1.5f + i / 30f));
        return (System.nanoTime() - start) / 1e6f / frames;
    }

    /**
     * QA log of the fleet's first round, every half second: how far off the ship in sight his aim
     * is, and off where it will be an arrow's flight on (degrees; "-" with none in sight), how far
     * he leans and twists, and how far he has drawn.
     */
    static void qaLogAim() {
        for (float t = 0f; t <= PERIOD + 0.01f; t += 0.5f) {
            Pose pose = pose(t);
            float[] aimed = turned(AIM, pose.waist, pose.waist[3], null);
            Shot[] shots = shotsAround(t);
            String off = "-";
            if (shots[1] != null && t - shots[1].start > WARP) {
                Run run = shots[1].run;
                float age = t - shots[1].start;
                float[] ship = towards(run.position(run.along(age)));
                float[] ahead = towards(run.position(run.along(Math.min(age + FLIGHT, run.hitAge))));
                off = String.format(java.util.Locale.US, "%.1f/%.1f", Math.toDegrees(Math.acos(Math.max(-1f, Math.min(1f, dot(aimed, ship))))),
                    Math.toDegrees(Math.acos(Math.max(-1f, Math.min(1f, dot(aimed, ahead))))));
            }
            float drawn = clamp01((dot(sub(GRIP, pose.string), AIM) - BRACE) / (DRAWN - BRACE));
            android.util.Log.i("OnThisSiteAR", String.format(java.util.Locale.US, "QA archer aim t=%.1f off %s lean %.1f twist %.1f head %.1f drawn %.2f",
                t, off, Math.toDegrees(leanFor(aimed)), Math.toDegrees(twistFor(aimed)), Math.toDegrees(pose.head[3]), drawn));
        }
    }

    /** Where the first round's ship in slot drops out of warp (his frame). */
    static float[] qaArrival(int slot) {
        Run run = new Run(slot, 0, 0f);
        float[] at = run.position(run.arrive);
        at[1] += 3f;
        return at;
    }

    /** The middle of the first round's slot ship's cloud, sinceHit seconds after the strike (his frame). */
    static float[] qaCloud(int slot, float sinceHit) {
        Run run = new Run(slot, 0, 0f);
        float rise = smooth(Math.min(1f, sinceHit / RISE));
        float[] middle = run.position(run.hitAt + cloudAlong(sinceHit));
        middle[1] = run.height + (run.cloudHigh - run.height) * rise + 0.15f * run.cloudWide * rise;
        return middle;
    }

    // ---- Shapes ----

    /** Lets go of the meshes kept between AR visits; the next visit builds them again (ArActivity.releaseSharedMemory). */
    static void releaseMemory() {
        synchronized (ArSkyArcher.class) {
            parts = null;
            skins = null;
            guard = null;
            hair = null;
            hull = null;
            sails = null;
            arrow = null;
        }
        synchronized (clouds) {
            clouds.clear();
        }
        synchronized (posedByKey) {
            posedByKey.clear();
        }
    }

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

    /** An arrow ARROW_LENGTH long from its nock (the origin) up +Y to its point: shaft, stone head and three feathers. */
    private static void buildArrow(Builder b) {
        float length = ARROW_LENGTH;
        // The shaft (texture v 0.2 to 0.9) and the head (v 0.92 on).
        lathe(b, new float[][] {{0f, 0.004f}, {length - 0.06f, 0.004f}}, 6, 0.25f, 0.88f);
        lathe(b, new float[][] {{length - 0.055f, 0.0f}, {length - 0.05f, 0.009f}, {length, 0f}}, 6, 0.93f, 0.99f);
        for (int f = 0; f < 3; f++) {
            double a = f * 2 * Math.PI / 3;
            float cx = (float) Math.cos(a);
            float cz = (float) Math.sin(a);
            int i = b.count();
            b.vertex(cx * 0.004f, 0.02f, cz * 0.004f, -cz, 0f, cx, 0f, 0.02f);
            b.vertex(cx * 0.004f, 0.12f, cz * 0.004f, -cz, 0f, cx, 0f, 0.18f);
            b.vertex(cx * 0.017f, 0.035f, cz * 0.017f, -cz, 0f, cx, 1f, 0.05f);
            b.vertex(cx * 0.013f, 0.1f, cz * 0.013f, -cz, 0f, cx, 1f, 0.15f);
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
        String[] keys = {TEXTURE, ArArcherHair.TEXTURE, WOOD, SAIL, ARROW, STREAK, GLOW, TRAIL, SPARK, CHIP, FOOT};
        String[] all = java.util.Arrays.copyOf(keys, keys.length + PUFFS);
        for (int i = 0; i < PUFFS; i++) all[keys.length + i] = PUFF + i;
        return all;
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
            case STREAK:
                return beamTexture(Color.rgb(190, 220, 255));
            case TRAIL:
                return beamTexture(Color.rgb(236, 228, 212));
            case SPARK:
                return spark();
            case CHIP:
                return chip();
            case FOOT:
                return foot();
            case ArArcherHair.TEXTURE:
                return ArArcherHair.texture();
            case GLOW:
                return glow();
            default:
                if (key.startsWith(PUFF)) return puff(key.charAt(key.length() - 1) - '0');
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
            Bitmap bitmap = ArPlace.decodeLikePng(in);
            if (bitmap != null) return bitmap;
        } catch (IOException ignored) {
            // Falls through to an empty tile.
        }
        return Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
    }

    /**
     * Reads his mesh (off the GL thread, with his atlas) and how his bronze follows his pose (his
     * rig's weights; the rock stays still), and lays his hair on his scalp.
     */
    private static synchronized void load(Resources resources) {
        if (parts != null) return;
        ArMonument.Part[] read = ArMonument.readPacked(resources, MESH_ASSET);
        ByteBuffer weights = ByteBuffer.wrap(asset(resources, SKIN_ASSET)).order(ByteOrder.LITTLE_ENDIAN);
        if (weights.getInt() != 0x5753544f) throw new IllegalStateException("not his weights"); // "OTSW"
        if (weights.getInt() != 1 || weights.getInt() != read.length) throw new IllegalStateException("his weights don't fit his mesh");
        byte[] rows = weights.array();
        Part[] own = new Part[read.length];
        Skin[] skin = new Skin[read.length];
        ArArcherHair laid = null;
        for (int i = 0; i < read.length; i++) {
            own[i] = new Part(read[i].mesh, read[i].shiny);
            int vertices = weights.getInt();
            int offset = weights.position();
            weights.position(offset + vertices * 6);
            if (!read[i].shiny) continue;
            FloatBuffer data = read[i].mesh.vertices.duplicate();
            data.position(0);
            float[] rest = new float[data.remaining()];
            data.get(rest);
            if (rest.length / 8 != vertices) throw new IllegalStateException("his weights don't fit his mesh");
            skin[i] = new Skin(rest, rows, offset);
            if (laid == null) laid = new ArArcherHair(asset(resources, HAIR_ASSET), rest, rows, offset, WAIST, NECK_BASE, WIND);
        }
        hair = laid;
        guard = guardPoints(skin);
        skins = skin;
        parts = own;
    }

    private static byte[] asset(Resources resources, String name) {
        try (InputStream in = resources.getAssets().open(name)) {
            return ArMonument.readAll(in);
        } catch (IOException error) {
            throw new IllegalStateException(name + " missing", error);
        }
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
        // Bronze, as he is: the shaft, the feathers a little darker, a patina band, the head darker still.
        c.drawColor(Color.rgb(122, 86, 56));
        p.setColor(Color.rgb(92, 64, 44));
        c.drawRect(0, 0, 64, 52, p);
        p.setColor(Color.rgb(62, 70, 54));
        c.drawRect(0, 50, 64, 58, p);
        p.setColor(Color.rgb(70, 50, 34));
        c.drawRect(0, 234, 64, 256, p);
        return bitmap;
    }

    /**
     * One puff of cloud (256): a soft, lumpy ball of white, its edge broken into wisps, lit from
     * above like a ball (brighter on top, a little shaded underneath and blue in the shade), so
     * that heaped together they read as a cloud with depth. Each of the four is its own shape;
     * the last is flatter.
     */
    private static Bitmap puff(int which) {
        int size = 256;
        int[] pixels = new int[size * size];
        float seed = 17.3f * which + 3.1f;
        float squash = which == 3 ? 0.72f : 1f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float u = (x + 0.5f) / size * 2f - 1f;
                float v = (y + 0.5f) / size * 2f - 1f;
                float vs = v / squash;
                float d = (float) Math.sqrt(u * u + vs * vs);
                if (d >= 1f) continue;
                float lumps = clamp01((fbm(u * 2.2f + seed, v * 2.2f - seed, 4) - 0.5f) * 1.8f + 0.5f);
                float fine = fbm(u * 6f - seed * 1.7f, v * 6f + seed, 3);
                float edge = 0.6f + 0.32f * lumps;
                float a = (1f - smoothRange(edge - 0.45f, edge, d)) * (0.7f + 0.3f * fine);
                if (a <= 0.004f) continue;
                float nz = (float) Math.sqrt(Math.max(0f, 1f - d * d));
                float lit = clamp01(-0.3f * u - 0.8f * vs + 0.5f * nz);
                float shade = Math.min(1f, 0.72f + 0.3f * lit + 0.08f * (fine - 0.5f));
                float blue = (1f - shade) * 0.25f;
                pixels[y * size + x] = Color.argb(Math.round(255 * a), Math.round(255 * Math.min(1f, shade - blue * 0.3f)),
                    Math.round(255 * Math.min(1f, shade)), Math.round(255 * Math.min(1f, shade + blue)));
            }
        }
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size);
        return bitmap;
    }

    /** Smooth value noise (0 to 1) at x, y. */
    private static float noise(float x, float y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float fx = x - xi;
        float fy = y - yi;
        float sx = fx * fx * (3f - 2f * fx);
        float sy = fy * fy * (3f - 2f * fy);
        float a = hash(xi, yi);
        float b = hash(xi + 1, yi);
        float c = hash(xi, yi + 1);
        float d = hash(xi + 1, yi + 1);
        return a + (b - a) * sx + (c - a) * sy + (a - b - c + d) * sx * sy;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xffffff) / (float) 0x1000000;
    }

    /** Value noise in octaves (0 to 1, mostly near the middle). */
    private static float fbm(float x, float y, int octaves) {
        float sum = 0f;
        float amp = 0.5f;
        float norm = 0f;
        for (int i = 0; i < octaves; i++) {
            sum += amp * noise(x, y);
            norm += amp;
            x = x * 2.03f + 17.1f;
            y = y * 2.03f - 9.7f;
            amp *= 0.5f;
        }
        return sum / norm;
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

    /** A spark (128 by 32, white, tinted as drawn): a bright round head (right) and a fading streak behind it. */
    private static Bitmap spark() {
        Bitmap bitmap = Bitmap.createBitmap(128, 32, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        p.setShader(new LinearGradient(0, 0, 112, 0, Color.argb(0, 255, 255, 255), Color.argb(210, 255, 255, 255), Shader.TileMode.CLAMP));
        c.drawRect(0, 13, 112, 19, p);
        p.setShader(new RadialGradient(110, 16, 16, new int[] {Color.WHITE, Color.argb(230, 255, 255, 255), Color.argb(0, 255, 255, 255)},
            new float[] {0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(110, 16, 16, p);
        p.setShader(null);
        return bitmap;
    }

    /** A broken-off piece (64, white, tinted plank-brown, ochre or sailcloth as drawn): ragged, lit from one side. */
    private static Bitmap chip() {
        Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        android.graphics.Path piece = new android.graphics.Path();
        piece.moveTo(9, 15);
        piece.lineTo(30, 4);
        piece.lineTo(41, 12);
        piece.lineTo(59, 27);
        piece.lineTo(50, 44);
        piece.lineTo(44, 58);
        piece.lineTo(22, 52);
        piece.lineTo(5, 38);
        piece.close();
        p.setShader(new LinearGradient(0, 0, 64, 64, Color.WHITE, Color.rgb(150, 150, 150), Shader.TileMode.CLAMP));
        c.drawPath(piece, p);
        p.setShader(null);
        return bitmap;
    }

    /**
     * The shade round his rock's foot (256, black): even under the rock, darkest where it meets
     * the ground, fading out to nothing at the edge.
     */
    private static Bitmap foot() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        float rock = 1f / FOOT_REACH;
        p.setShader(new RadialGradient(128, 128, 128, new int[] {Color.argb(90, 0, 0, 0), Color.argb(90, 0, 0, 0),
            Color.argb(78, 0, 0, 0), Color.argb(28, 0, 0, 0), Color.argb(0, 0, 0, 0)},
            new float[] {0f, 0.85f * rock, rock, rock + 0.45f * (1f - rock), 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(128, 128, 128, p);
        p.setShader(null);
        return bitmap;
    }

    /** A soft round glow (128, white, tinted as drawn): no rays, fading smoothly from its middle. */
    private static Bitmap glow() {
        int size = 128;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = paint();
        p.setShader(new RadialGradient(64, 64, 64, new int[] {Color.WHITE, Color.argb(150, 255, 255, 255), Color.argb(40, 255, 255, 255),
            Color.argb(0, 255, 255, 255)}, new float[] {0f, 0.25f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(64, 64, 64, p);
        p.setShader(null);
        return bitmap;
    }
}
