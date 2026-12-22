package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.Matrix;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * The great seal of the Shinnecock Indian Nation, from the centre of the flag, as a raised disc
 * that lies on a wall or the ground like a sticker. Modelled from David Bunn Martine's painting of
 * the seal for Jeremy's print of it (New project 5: outputs/flag-seal-2026-12, ar/ for this light
 * version): one packed mesh (ArMonument.readPacked) of radius 1, its face up +Y and the top of the
 * picture towards -Z, as a placed sticker lies, with its colours in one picture.
 */
final class ArSealRelief {
    private ArSealRelief() {}

    static final String ID = "shinnecock-seal";
    static final String TEXTURE = "place:shinnecock-seal";
    // As wide as the die-cut flag sticker, at scale 1 (metres).
    static final float WIDTH = 0.45f;
    // How high its highest part stands off the surface, at scale 1 (metres).
    static final float DEPTH = 0.022f;
    private static final String MESH_ASSET = "ar/shinnecock-seal.bin";
    private static final String PICTURE_ASSET = "ar/shinnecock-seal.jpg";
    private static final String TILE_ASSET = "ar/shinnecock-seal-tile.webp";

    private static volatile ArMonument.Part[] parts;
    // What casts its shadow: one plain disc at the rim's height. The relief's own thousands of folds
    // laid over each other came out speckled.
    private static final ArGl.Mesh SHADE = disc(0.05f, 96);

    static Bitmap texture(Resources resources) {
        load(resources);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        try (InputStream in = resources.getAssets().open(PICTURE_ASSET)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IllegalStateException("seal picture unreadable");
            return bitmap;
        } catch (IOException error) {
            throw new IllegalStateException("seal picture missing", error);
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

    private static synchronized void load(Resources resources) {
        if (parts == null) parts = ArMonument.readPacked(resources, MESH_ASSET);
    }

    /** Lets go of the mesh kept between AR visits; the next visit builds it again (ArActivity.releaseSharedMemory). */
    static synchronized void releaseMemory() {
        parts = null;
    }

    /**
     * Its draws, once its picture is ready. On a wall the light comes from in front and above, as an
     * arrow's does (ArModels), so its shadow falls just below it; on the ground it is the flag's light.
     */
    static void addMeshes(float[] base, float scale, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        ArMonument.Part[] loaded = parts;
        if (loaded == null || !ready.has(TEXTURE)) return;
        float[] foot = {base[12], base[13], base[14]};
        float[] normal = {base[4], base[5], base[6]};
        float[] cast = ArGl.SUN;
        if (normal[1] < 0.6f) {
            float length = (float) Math.sqrt(normal[0] * normal[0] + 4f + normal[2] * normal[2]);
            cast = new float[] {normal[0] / length, 2f / length, normal[2] / length};
        }
        float[] model = base.clone();
        float radius = WIDTH / 2f * scale;
        Matrix.scaleM(model, 0, radius, radius, radius);
        for (ArMonument.Part part : loaded) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(part.mesh, model, TEXTURE);
            draw.ambient = 0.84f;
            draw.gloss = 0.08f;
            draw.shine = 14f;
            // It lies on its surface like a sticker, so that surface's own noisy depth mustn't cut into it.
            draw.slack = ArGl.STICKER_SLACK;
            meshes.add(draw);
        }
        // Under a ceiling the shadow would fall the wrong way: none.
        if (normal[0] * cast[0] + normal[1] * cast[1] + normal[2] * cast[2] > 0.15f) {
            ArGl.MeshDraw shade = ArGl.MeshDraw.solid(SHADE, model, new float[] {0f, 0f, 0f, 1f});
            shade.shadowOnly = true;
            meshes.add(shade.shadow(foot, normal, cast, 0.6f * scale, 0.5f));
        }
    }

    /** A flat disc of radius 1 facing +Y at a height. */
    private static ArGl.Mesh disc(float height, int around) {
        float[] vertices = new float[(around + 1) * 8];
        short[] indices = new short[around * 3];
        vertices[1] = height;
        vertices[4] = 1f;
        for (int i = 0; i < around; i++) {
            double angle = 2 * Math.PI * i / around;
            int o = (i + 1) * 8;
            vertices[o] = (float) Math.cos(angle);
            vertices[o + 1] = height;
            vertices[o + 2] = (float) Math.sin(angle);
            vertices[o + 4] = 1f;
            indices[i * 3 + 1] = (short) ((i + 1) % around + 1);
            indices[i * 3 + 2] = (short) (i + 1);
        }
        return new ArGl.Mesh(vertices, indices);
    }
}
