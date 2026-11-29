package com.nativelongisland.onthissite;

import android.opengl.Matrix;
import java.util.List;

/**
 * The 3D things from the Place drawer as meshes to draw: the flag and the land
 * banners (a pole, its ball and the waving cloth) and the arrows (shaft,
 * fletching, nock, and their point when in the air), each with the shadow it
 * casts. Used by AR and by QA builds' model pictures, so both draw the same.
 */
final class ArModels {
    private ArModels() {}

    static final ArGl.Mesh POLE = ArPlace.cylinder(18, ArPlace.POLE_RADIUS, ArPlace.POLE_HEIGHT);
    static final ArGl.Mesh FINIAL = ArPlace.sphere(8, 12, ArPlace.FINIAL_RADIUS);
    static final ArGl.Mesh CLOTH = ArPlace.cloth(24, 12);
    // Long and narrow, so more columns than rows.
    static final ArGl.Mesh BANNER_CLOTH = ArPlace.cloth(40, 6);
    private static final float[] GOLD = {0.84f, 0.67f, 0.26f, 1f};
    // An arrow in a wall is lit from in front and this much from above (towards the
    // light: the wall's facing plus this much straight up), about 63 degrees up like
    // the sun on the ground, so its shadow falls straight down the wall, below the
    // arrow even when it was shot steeply down into it.
    private static final float WALL_LIGHT_RISE = 2f;
    // An arrow's soft shadow (addSoftShadow): its picture, its width and longest
    // reach at size 1 (6.4 cm and 29 cm at the arrows' usual size), and how dark it
    // is where it is darkest, by the arrow.
    static final String SHADOW_TEXTURE = "shadow:arrow";
    private static final float SHADOW_WIDTH_M = 0.1f;
    private static final float SHADOW_MAX_M = 0.45f;
    private static final float SHADOW_ALPHA = 0.34f;
    private static final float[] BRASS = {0.76f, 0.6f, 0.3f, 1f};
    // A banner's rings: round the pole and through a grommet 22.5 mm into the cloth.
    static final ArGl.Mesh RING = ArPlace.torus(
        (ArPlace.POLE_RADIUS + ArBanner.GROMMET_U * ArBanner.LENGTH + ArPlace.POLE_RADIUS + 0.004f) / 2f, 0.0026f, 28, 8);

    // An arrow leans from its surface's normal: back towards where it came from
    // when in the ground, tail up a little when in a wall (it was dropping).
    static final float ARROW_LEAN_GROUND = 32f;
    static final float ARROW_LEAN_WALL = -11f;

    /** Whether a texture is ready to draw with. */
    interface Ready {
        boolean has(String texture);
    }

    /**
     * The meshes for a placed 3D thing. base is its anchor (with the visitor's
     * turn): +Y up for the flag and banners, the surface's normal for an arrow.
     * Parts whose texture isn't ready yet are left out for now.
     */
    static void add(ArPlace.Asset asset, float[] base, float scale, boolean inAir, Ready ready, List<ArGl.MeshDraw> meshes) {
        if (asset.kind == ArPlace.Kind.ARROW) {
            addArrow(asset, base, scale, inAir, ready, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.WIGWAM) {
            ArWigwam.addMeshes(base, scale, null, ready, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.MONUMENT) {
            ArMonument.addMeshes(base, scale, ready, meshes);
            return;
        }
        if (asset.kind == ArPlace.Kind.BILLBOARD) {
            ArBillboard.addMeshes(base, scale, 0f, ready, meshes);
            return;
        }
        boolean banner = asset.kind == ArPlace.Kind.BANNER;
        float[] pole = base.clone();
        Matrix.scaleM(pole, 0, scale, scale, scale);
        int first = meshes.size();
        if (banner && ready.has(ArPlace.BANNER_POLE_TEXTURE)) {
            // Varnished wood.
            meshes.add(finish(ArGl.MeshDraw.textured(POLE, pole.clone(), ArPlace.BANNER_POLE_TEXTURE), 0.14f, 18f));
        } else {
            meshes.add(ArGl.MeshDraw.solid(POLE, pole.clone(), ArPlace.poleColor(asset)));
        }
        float[] finial = pole.clone();
        Matrix.translateM(finial, 0, 0f, ArPlace.POLE_HEIGHT + ArPlace.FINIAL_RADIUS * 0.6f, 0f);
        ArGl.MeshDraw ball = ArGl.MeshDraw.solid(FINIAL, finial, GOLD);
        meshes.add(banner ? metal(ball, 0.7f, 40f) : ball);
        // The cloth shows once its artwork is ready (a moment after it is first chosen).
        if (ready.has(asset.texture())) {
            float length = banner ? ArBanner.LENGTH : ArPlace.FLAG_WIDTH;
            float high = banner ? ArBanner.HEIGHT : ArPlace.FLAG_HEIGHT;
            float gap = banner ? ArBanner.TOP_GAP : ArPlace.FLAG_TOP_GAP;
            float[] cloth = pole.clone();
            Matrix.translateM(cloth, 0, ArPlace.POLE_RADIUS, ArPlace.POLE_HEIGHT - gap - high, 0f);
            Matrix.scaleM(cloth, 0, length, high, 1f);
            ArGl.MeshDraw draw = ArGl.MeshDraw.cloth(banner ? BANNER_CLOTH : CLOTH, cloth, asset.texture(),
                (banner ? ArBanner.WAVE : ArPlace.FLAG_WAVE) * scale);
            if (banner) {
                draw.calm = true;
                draw.mirror = ArBanner.mirror(asset.phrase);
                // Woven polyester: a soft, broad sheen along its folds.
                draw.ambient = 0.72f;
                finish(draw, 0.07f, 6f);
            }
            meshes.add(draw);
        }
        if (banner) {
            // A brass ring through each grommet and round the pole.
            float grommetX = ArPlace.POLE_RADIUS + ArBanner.GROMMET_U * ArBanner.LENGTH;
            float behind = -(ArPlace.POLE_RADIUS + 0.004f);
            for (float v : ArBanner.GROMMET_V) {
                float[] ring = pole.clone();
                Matrix.translateM(ring, 0, (grommetX + behind) / 2f, ArPlace.POLE_HEIGHT - ArBanner.TOP_GAP - v * ArBanner.HEIGHT, 0f);
                meshes.add(metal(ArGl.MeshDraw.solid(RING, ring, BRASS), 0.75f, 44f));
            }
        }
        float[] foot = {pole[12], pole[13], pole[14]};
        for (int index = first; index < meshes.size(); index++) {
            meshes.get(index).shadow(foot, new float[] {0f, 1f, 0f}, ArGl.SUN, 3.5f * scale, 0.42f);
        }
    }

    /** A metal surface: its highlight takes its own colour. */
    private static ArGl.MeshDraw metal(ArGl.MeshDraw draw, float gloss, float shine) {
        finish(draw, gloss, shine);
        draw.metal = 1f;
        return draw;
    }

    private static ArGl.MeshDraw finish(ArGl.MeshDraw draw, float gloss, float shine) {
        draw.gloss = gloss;
        draw.shine = shine;
        return draw;
    }

    /**
     * An arrow, leaning from its surface (its frame: ArArrow), scaled. In the
     * air it has its point and casts no shadow; in a surface the point is
     * hidden in it and the arrow's shadow falls on the surface. In the ground
     * it is cast by the same light as a flag's; on a wall the light comes from
     * above and in front of the wall, so the shadow falls straight down it,
     * short, and always shows, whichever way the wall faces. Each part shines as its material
     * does: lacquered wood softly, carbon and plastic sharply, metal in its
     * own colour, feathers and rubber hardly at all.
     */
    private static void addArrow(ArPlace.Asset asset, float[] base, float scale, boolean inAir, Ready ready, List<ArGl.MeshDraw> meshes) {
        float[] normal = normalize(new float[] {base[4], base[5], base[6]});
        float[] arrow = lean(base, normal);
        Matrix.scaleM(arrow, 0, scale, scale, scale);
        drawArrow(asset, arrow, inAir, inAir, asset.textures()[0], inAir ? null : new float[] {base[12], base[13], base[14]},
            normal, scale, ready, meshes);
    }

    /** The feathers' texture for a shot arrow's variant (0 is the drawer's own). */
    static String fletchKey(ArPlace.Asset asset, int variant) {
        String key = asset.textures()[0];
        return variant <= 0 ? key : key + ":" + variant;
    }

    /**
     * An arrow shot from the bow. frame's origin is its point, and its +Y runs
     * back along the shaft, as it flew. Flying, its point shows and it casts no
     * shadow; stuck in a surface (normal, world), the point is in the surface
     * and the arrow's shadow falls on it.
     */
    static void addShot(ArPlace.Asset asset, float[] frame, float[] normal, float scale, int variant, boolean flying,
                        Ready ready, List<ArGl.MeshDraw> meshes) {
        float[] arrow = frame.clone();
        Matrix.scaleM(arrow, 0, scale, scale, scale);
        // Its shadow starts where it goes into the surface: its point is a couple of centimetres in (ArActivity.shotSink).
        float[] back = normalize(new float[] {frame[4], frame[5], frame[6]});
        float sink = 0.02f * scale / ArPlace.ARROW_SCALE;
        float[] entry = {frame[12] + back[0] * sink, frame[13] + back[1] * sink, frame[14] + back[2] * sink};
        drawArrow(asset, arrow, flying, flying, fletchKey(asset, variant), flying ? null : entry, normal, scale, ready, meshes);
    }

    /**
     * An arrow's parts in its frame (arrow, already scaled), each with its
     * material's shine; with a foot, its shadow on the surface through it facing normal.
     */
    /**
     * The arrow drawn back on the bow (ArBow): its whole shaft, no point of its
     * own (the bow gives it a plain broad head) and no shadow.
     */
    static void addNocked(ArPlace.Asset asset, float[] frame, float scale, int variant, Ready ready, List<ArGl.MeshDraw> meshes) {
        float[] arrow = frame.clone();
        Matrix.scaleM(arrow, 0, scale, scale, scale);
        drawArrow(asset, arrow, true, false, fletchKey(asset, variant), null, new float[] {0f, 1f, 0f}, scale, ready, meshes);
    }

    private static void drawArrow(ArPlace.Asset asset, float[] arrow, boolean inAir, boolean withPoint, String fletch, float[] foot, float[] normal,
                                  float scale, Ready ready, List<ArGl.MeshDraw> meshes) {
        ArArrow.Style style = asset.arrow();
        ArArrow.Parts parts = ArArrow.parts(style);
        String[] textures = asset.textures();
        String shaft = textures[1];
        if (!ready.has(fletch)) fletch = textures[0];
        if (!ready.has(shaft) || !ready.has(fletch)) return;
        ArGl.MeshDraw shaftDraw = ArGl.MeshDraw.textured(inAir ? parts.shaftInAir : parts.shaftInSurface, arrow, shaft);
        switch (style.shaft) {
            case "carbon":
                finish(shaftDraw, 0.55f, 60f);
                break;
            case "aluminum":
                metal(shaftDraw, 0.6f, 40f).metal = 0.6f;
                break;
            case "fiberglass":
                finish(shaftDraw, 0.35f, 30f);
                break;
            default:
                finish(shaftDraw, style.gloss, 18f);
                break;
        }
        meshes.add(shaftDraw);
        ArGl.MeshDraw nock = ArGl.MeshDraw.solid(parts.nock, arrow, rgba(style.nock));
        meshes.add(style.traditional ? finish(nock, style.gloss, 18f) : finish(nock, 0.45f, 50f));
        ArGl.MeshDraw vanes = ArGl.MeshDraw.textured(parts.fletching, arrow, fletch);
        meshes.add(style.traditional ? finish(vanes, "crow".equals(style.bird) ? 0.14f : 0.05f, 8f) : finish(vanes, 0.3f, 30f));
        if (inAir && withPoint) {
            ArGl.MeshDraw point;
            if (style.point == ArArrow.Point.STONE) {
                // Knapped stone, its broad face turned to the visitor (an arrow in
                // the air is placed with its frame's X towards them): glassy flake scars.
                float[] flat = arrow.clone();
                Matrix.rotateM(flat, 0, 90f, 0f, 1f, 0f);
                point = textures.length > 2 && ready.has(textures[2])
                    ? finish(ArGl.MeshDraw.textured(parts.point, flat, textures[2]), 0.3f, 40f)
                    : finish(ArGl.MeshDraw.solid(parts.point, flat, rgba(style.pointColor)), 0.3f, 40f);
            } else if (style.point == ArArrow.Point.STEEL) {
                point = metal(ArGl.MeshDraw.solid(parts.point, arrow, rgba(style.pointColor)), 0.9f, 60f);
            } else {
                point = finish(ArGl.MeshDraw.solid(parts.point, arrow, rgba(style.pointColor)), 0.06f, 8f);
            }
            meshes.add(point);
        }
        if (foot == null) return;
        // Lit from above, like a room's ceiling lights or the sun. The surface is taken
        // as level ground, an upright wall or a ceiling, facing the side the arrow
        // stands out of, so no tilted or turned-round facing can throw a shadow upward.
        float[] back = normalize(new float[] {arrow[4], arrow[5], arrow[6]});
        float[] plane;
        if (normal[1] >= 0.6f) {
            plane = new float[] {0f, 1f, 0f};
        } else if (normal[1] <= -0.6f) {
            return;  // In a ceiling, lit from above, its shadow is out of sight.
        } else {
            plane = normalize(new float[] {normal[0], 0f, normal[2]});
            if (Float.isNaN(plane[0])) return;
            if (dot(back, plane) < 0f) plane = new float[] {-plane[0], 0f, -plane[2]};
        }
        // In a wall, from in front and steeply above (as high as the sun on the
        // ground), so every arrow's shadow falls below it, whichever way it was shot.
        float[] cast = plane[1] < 0.5f ? normalize(new float[] {plane[0], WALL_LIGHT_RISE, plane[2]}) : ArGl.SUN;
        addSoftShadow(arrow, foot, plane, cast, scale, ready, meshes);
    }

    /**
     * An arrow's shadow on its surface (facing plane, through foot, where the
     * arrow goes in), cast along cast: one soft streak, the SHADOW_TEXTURE picture,
     * from where the arrow goes in towards where the light throws its nock. It
     * starts narrow, rounded and nearly sharp at the arrow and grows wider,
     * blurrier and fainter towards its end, with a hint of the feathers, and it is
     * never longer than SHADOW_MAX_M at size 1, so it seldom runs off its wall. It
     * lies only on the side the shadow falls (nothing where the point is buried).
     */
    private static void addSoftShadow(float[] arrow, float[] foot, float[] plane, float[] cast, float scale, Ready ready,
                                      List<ArGl.MeshDraw> meshes) {
        if (!ready.has(SHADOW_TEXTURE)) return;
        float[] nock = {arrow[12] + arrow[4] * ArArrow.NOCK_TOP, arrow[13] + arrow[5] * ArArrow.NOCK_TOP, arrow[14] + arrow[6] * ArArrow.NOCK_TOP};
        float[] out = {nock[0] - foot[0], nock[1] - foot[1], nock[2] - foot[2]};
        float height = dot(out, plane);
        float facing = dot(cast, plane);
        if (height <= 0.005f * scale || facing <= 0.05f) return;
        float[] along = {out[0] - cast[0] * height / facing, out[1] - cast[1] * height / facing, out[2] - cast[2] * height / facing};
        float reach = (float) Math.sqrt(dot(along, along));
        float[] way;
        if (reach < 0.01f * scale) {
            // Thrown straight back at it: a short shadow down the surface (or away, on the ground).
            way = plane[1] < 0.5f ? new float[] {0f, -1f, 0f} : normalize(new float[] {-ArGl.SUN[0], 0f, -ArGl.SUN[2]});
        } else {
            way = new float[] {along[0] / reach, along[1] / reach, along[2] / reach};
        }
        float length = Math.max(0.04f * scale, Math.min(reach, SHADOW_MAX_M * scale));
        float width = SHADOW_WIDTH_M * scale;
        float[] side = normalize(new float[] {plane[1] * way[2] - plane[2] * way[1], plane[2] * way[0] - plane[0] * way[2],
            plane[0] * way[1] - plane[1] * way[0]});
        float[] model = {
            side[0] * width, side[1] * width, side[2] * width, 0f,
            way[0] * length, way[1] * length, way[2] * length, 0f,
            plane[0], plane[1], plane[2], 0f,
            foot[0], foot[1], foot[2], 1f};
        ArGl.MeshDraw shadow = ArGl.MeshDraw.textured(ArGl.SHADOW_STRIP, model, SHADOW_TEXTURE);
        shadow.shadowOnly = true;
        shadow.softShadow = true;
        meshes.add(shadow.shadow(foot, plane, plane, 1000f, SHADOW_ALPHA));
    }

    /**
     * The soft shadow's picture (alpha only): across (u) the shaft's shadow, about
     * 8 mm wide at the arrow, its edges blurring from about 3 mm to 2 cm along
     * the way, widening a little for the feathers near the end; along (v, from
     * the arrow) it comes in softly over the first few percent (a rounded start)
     * and fades away to nothing at the end.
     */
    static android.graphics.Bitmap shadowTexture() {
        int wide = 64;
        int tall = 256;
        int[] pixels = new int[wide * tall];
        float half = SHADOW_WIDTH_M / 2f;
        for (int j = 0; j < tall; j++) {
            float t = (j + 0.5f) / tall;
            float feathers = smooth(0.66f, 0.74f, t) * (1f - smooth(0.86f, 0.95f, t));
            float core = (0.0042f + 0.003f * t) / ArPlace.ARROW_SCALE + 0.008f / ArPlace.ARROW_SCALE * feathers;
            float blur = (0.0025f + 0.017f * t) / ArPlace.ARROW_SCALE;
            float alongFade = smooth(0f, 0.04f, t) * (1f - t);
            // A wider blur spreads the same shadow thinner.
            float strength = alongFade * Math.min(1f, (core + 0.003f / ArPlace.ARROW_SCALE) / (core + blur * 0.45f));
            for (int i = 0; i < wide; i++) {
                float across = Math.abs((i + 0.5f) / wide - 0.5f) * 2f * half;
                float a = strength * (1f - smooth(core - blur, core + blur, across));
                pixels[j * wide + i] = Math.round(Math.max(0f, Math.min(1f, a)) * 255f) << 24;
            }
        }
        return android.graphics.Bitmap.createBitmap(pixels, wide, tall, android.graphics.Bitmap.Config.ARGB_8888);
    }

    private static float smooth(float from, float to, float x) {
        float t = Math.max(0f, Math.min(1f, (x - from) / (to - from)));
        return t * t * (3f - 2f * t);
    }

    /** The arrow's frame: base leaned about its own X, towards +Z in the ground (the visitor) or up in a wall. */
    static float[] lean(float[] base, float[] normal) {
        float[] arrow = base.clone();
        boolean ground = Math.abs(normal[1]) > 0.7f;
        Matrix.rotateM(arrow, 0, ground ? ARROW_LEAN_GROUND : ARROW_LEAN_WALL, 1f, 0f, 0f);
        return arrow;
    }

    /** The middle of a placed arrow (world), for its tap box. */
    static float[] arrowMiddle(float[] base, float scale) {
        float[] arrow = lean(base, normalize(new float[] {base[4], base[5], base[6]}));
        float[] middle = new float[4];
        Matrix.multiplyMV(middle, 0, arrow, 0, new float[] {0f, ArArrow.SHAFT_TOP * scale / 2f, 0f, 1f}, 0);
        return new float[] {middle[0], middle[1], middle[2]};
    }

    static float[] rgba(int color) {
        return new float[] {android.graphics.Color.red(color) / 255f, android.graphics.Color.green(color) / 255f,
            android.graphics.Color.blue(color) / 255f, 1f};
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float[] normalize(float[] v) {
        float length = (float) Math.sqrt(dot(v, v));
        return length < 1e-6f ? new float[] {0f, 1f, 0f} : new float[] {v[0] / length, v[1] / length, v[2] / length};
    }
}
