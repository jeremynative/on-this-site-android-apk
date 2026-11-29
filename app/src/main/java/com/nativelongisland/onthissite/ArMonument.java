package com.nativelongisland.onthissite;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.Matrix;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

/**
 * The mini monument from the Place drawer: Princess Nowedonah (Lois Hunter), in
 * a white fringed buckskin dress, holding a woven splint basket, on a fieldstone
 * in dry marsh grass.
 * Modelled and baked in Blender (research-workflow/ar-monument-statue-20261129:
 * build_statue.py, then export_ar.py), shipped as one packed mesh and one
 * colour atlas whose soft shadowing is baked in.
 *
 * The mesh file (assets/ar/monument-marsh.bin, little-endian): "OTSM", version,
 * part count; each part: shiny (0/1), vertex count, index count, then per
 * vertex int16 x, y, z (0.1 mm, Y up, the front towards +Z), int8 normal x, y,
 * z and a pad byte, uint16 u, v; then uint16 indices.
 */
final class ArMonument {
    private ArMonument() {}

    static final String TEXTURE = "mon:marsh";
    private static final String MESH_ASSET = "ar/monument-marsh.bin";
    private static final String ATLAS_ASSET = "ar/monument-marsh.jpg";
    private static final String TILE_ASSET = "ar/monument-marsh-tile.png";

    // Its size at scale 1 (life size, metres): the top of the feather, and how
    // far the grass round the stone reaches.
    static final float HEIGHT = 2.0f;
    static final float RADIUS = 0.87f;
    // It starts as a mini monument, half life size; Larger three times is life size.
    static final float DEFAULT_SCALE = 0.5f;

    private static final class Part {
        final ArGl.Mesh mesh;
        final boolean shiny;

        Part(ArGl.Mesh mesh, boolean shiny) {
            this.mesh = mesh;
            this.shiny = shiny;
        }
    }

    private static volatile Part[] parts;

    static String[] textures() {
        return new String[] {TEXTURE};
    }

    /** The atlas, read once the mesh is (both off the GL thread), so the two are ready together. */
    static Bitmap texture(String key, Resources resources) {
        load(resources);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream in = resources.getAssets().open(ATLAS_ASSET)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
            if (bitmap == null) throw new IllegalStateException("monument atlas unreadable");
            return bitmap;
        } catch (IOException error) {
            throw new IllegalStateException("monument atlas missing", error);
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
        ByteBuffer data;
        try (InputStream in = resources.getAssets().open(MESH_ASSET)) {
            data = ByteBuffer.wrap(readAll(in)).order(ByteOrder.LITTLE_ENDIAN);
        } catch (IOException error) {
            throw new IllegalStateException("monument mesh missing", error);
        }
        if (data.getInt() != 0x4d53544f) throw new IllegalStateException("not a monument mesh"); // "OTSM"
        if (data.getInt() != 1) throw new IllegalStateException("monument mesh version");
        Part[] read = new Part[data.getInt()];
        for (int p = 0; p < read.length; p++) {
            boolean shiny = data.getInt() == 1;
            int vertices = data.getInt();
            int indices = data.getInt();
            float[] interleaved = new float[vertices * 8];
            for (int v = 0, o = 0; v < vertices; v++, o += 8) {
                interleaved[o] = data.getShort() / 10000f;
                interleaved[o + 1] = data.getShort() / 10000f;
                interleaved[o + 2] = data.getShort() / 10000f;
                interleaved[o + 3] = data.get() / 127f;
                interleaved[o + 4] = data.get() / 127f;
                interleaved[o + 5] = data.get() / 127f;
                data.get();
                interleaved[o + 6] = (data.getShort() & 0xffff) / 65535f;
                interleaved[o + 7] = (data.getShort() & 0xffff) / 65535f;
            }
            short[] triangles = new short[indices];
            data.asShortBuffer().get(triangles);
            data.position(data.position() + indices * 2);
            read[p] = new Part(new ArGl.Mesh(interleaved, triangles), shiny);
        }
        parts = read;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
        byte[] buffer = new byte[1 << 16];
        int count;
        while ((count = in.read(buffer)) > 0) out.write(buffer, 0, count);
        return out.toByteArray();
    }

    /**
     * Its draws, once its atlas is ready. The soft shadowing is in the atlas,
     * so the light shades it gently (a high ambient); the bracelet, its
     * turquoise and the eyes catch a highlight. Its shadow falls on the
     * ground from the same light as the flag's.
     */
    static void addMeshes(float[] base, float scale, ArModels.Ready ready, List<ArGl.MeshDraw> meshes) {
        Part[] loaded = parts;
        if (loaded == null || !ready.has(TEXTURE)) return;
        float[] model = base.clone();
        Matrix.scaleM(model, 0, scale, scale, scale);
        float[] foot = {model[12], model[13], model[14]};
        float[] up = {model[4] / scale, model[5] / scale, model[6] / scale};
        for (Part part : loaded) {
            ArGl.MeshDraw draw = ArGl.MeshDraw.textured(part.mesh, model, TEXTURE);
            draw.ambient = 0.66f;
            if (part.shiny) {
                draw.gloss = 0.45f;
                draw.shine = 48f;
                draw.metal = 0.35f;
            }
            draw.shadow(foot, up, ArGl.SUN, 2.4f * scale, 0.36f);
            meshes.add(draw);
        }
    }
}
