package com.nativelongisland.onthissite;

import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * QA builds only: the 3D things the off-screen renders draw (ArModelPreview), saved as glTF
 * binary files (.glb) that open in Windows 3D Viewer, Blender or a Quest (Jeremy, 2026-12-14:
 * "put the models so far in a folder"). With files/qa-ar-export listing picture names (one a
 * line, without .png; a trailing * matches any ending), each listed picture also gets a .glb of
 * everything ArGl.drawMesh drew for it: each piece where it stood, with its picture (texture)
 * or colour. A cloth the shader waves is saved with that wave as it was at that moment. The
 * flat sprites (words, glows, smoke, cards) are not meshes and are left out.
 */
final class ArExport {
    static volatile boolean on;

    private static final Set<String> wanted = new HashSet<>();
    private static final List<String> prefixes = new ArrayList<>();
    private static final Map<String, Bitmap> textures = new HashMap<>();
    private static final List<Draw> draws = new ArrayList<>();
    private static final Map<ArGl.Mesh, float[]> snapshots = new IdentityHashMap<>();

    private static final class Draw {
        ArGl.Mesh mesh;
        float[] vertices;
        short[] indices;
        boolean own;
        float[] model;
        String texture;
        float[] color;
    }

    private ArExport() {
    }

    /** Starts saving the pictures named (see the class comment). */
    static synchronized void start(Collection<String> names) {
        wanted.clear();
        prefixes.clear();
        for (String name : names) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) continue;
            if (trimmed.endsWith("*")) prefixes.add(trimmed.substring(0, trimmed.length() - 1));
            else wanted.add(trimmed);
        }
        textures.clear();
        draws.clear();
        snapshots.clear();
        on = !wanted.isEmpty() || !prefixes.isEmpty();
    }

    static synchronized void stop() {
        on = false;
        textures.clear();
        draws.clear();
        snapshots.clear();
    }

    /** A texture's picture, kept by its key while saving (ArGl.queueTexture). */
    static void texture(String key, Bitmap bitmap) {
        if (!on || key == null || bitmap == null) return;
        synchronized (ArExport.class) {
            textures.put(key, bitmap);
        }
    }

    /** One piece drawn (ArGl.drawMesh), as it is now. */
    static void draw(ArGl.MeshDraw draw, float time) {
        if (!on || draw.mesh == null || draw.shadowOnly || draw.model == null) return;
        if (draw.color != null && draw.color.length > 3 && draw.color[3] <= 0.01f) return;
        synchronized (ArExport.class) {
            Draw piece = new Draw();
            piece.mesh = draw.mesh;
            float[] vertices = snapshots.get(draw.mesh);
            if (vertices == null) {
                FloatBuffer buffer = draw.mesh.vertices.duplicate();
                buffer.position(0);
                vertices = new float[buffer.remaining()];
                buffer.get(vertices);
                snapshots.put(draw.mesh, vertices);
            }
            ShortBuffer indexBuffer = draw.mesh.indices.duplicate();
            indexBuffer.position(0);
            piece.indices = new short[draw.mesh.count];
            indexBuffer.get(piece.indices, 0, Math.min(piece.indices.length, indexBuffer.remaining()));
            if (draw.wave > 0f) {
                piece.vertices = waved(vertices, draw.wave, draw.calm, time);
                piece.own = true;
            } else {
                piece.vertices = vertices;
            }
            piece.model = draw.model.clone();
            piece.texture = draw.texture;
            piece.color = draw.color != null ? draw.color.clone() : new float[] {1f, 1f, 1f, 1f};
            draws.add(piece);
        }
    }

    /**
     * After a picture is saved: if it is one of those wanted, what was drawn for it goes beside it
     * as a .glb. Either way the next picture starts afresh. Returns the files written (0 or 1).
     */
    static int saved(File picture) {
        if (!on) return 0;
        synchronized (ArExport.class) {
            try {
                String name = picture.getName();
                if (name.endsWith(".png")) name = name.substring(0, name.length() - 4);
                if (draws.isEmpty() || !wants(name)) return 0;
                File glb = new File(picture.getParentFile(), name + ".glb");
                write(glb);
                android.util.Log.i("OnThisSiteAR", "QA export " + glb.getName() + ": " + draws.size() + " pieces, " + glb.length() + " bytes");
                return 1;
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA export failed for " + picture.getName() + ": " + error, error);
                return 0;
            } finally {
                draws.clear();
                snapshots.clear();
            }
        }
    }

    private static boolean wants(String name) {
        if (wanted.contains(name)) return true;
        for (String prefix : prefixes) if (name.startsWith(prefix)) return true;
        return false;
    }

    /** The mesh shader's cloth wave (ArGl.MESH_VERTEX, u_Wave above 0) at time, worked out here. */
    private static float[] waved(float[] vertices, float wave, boolean calm, float time) {
        float[] out = vertices.clone();
        for (int i = 0; i + 7 < out.length; i += 8) {
            float along = out[i + 6];
            float across = out[i + 7];
            float bend;
            float slope;
            if (calm) {
                float breeze = (float) (0.6 * Math.sin(0.21 * time) + 0.4 * Math.sin(0.53 * time + 1.7));
                float gust = 0.4f + 0.6f * smoothstep(-0.3f, 0.8f, breeze);
                float swing = (float) (0.45 * Math.sin(0.37 * time));
                float phase = 2.4f * along - 1.15f * time + 1.3f * across;
                float flutter = 7.0f * along - 3.1f * time + 2.2f * across;
                bend = swing + gust * (float) (Math.sin(phase) + 0.12 * Math.sin(flutter));
                slope = bend + along * gust * (float) (2.4 * Math.cos(phase) + 0.84 * Math.cos(flutter));
                out[i + 1] -= 0.07f * (1f - 0.6f * gust) * along * along;
            } else {
                float swing = (float) (2.0 * Math.sin(0.8 * time));
                float phase = 5.0f * along - 3.4f * time + 0.9f * across;
                float flutter = 11.0f * along - 6.5f * time + 2.0f * across;
                bend = swing + (float) (Math.sin(phase) + 0.3 * Math.sin(flutter));
                slope = bend + along * (float) (5.0 * Math.cos(phase) + 3.3 * Math.cos(flutter));
            }
            out[i + 2] += wave * along * bend;
            float nx = -wave * slope;
            float length = (float) Math.sqrt(nx * nx + 1f);
            out[i + 3] = nx / length;
            out[i + 4] = 0f;
            out[i + 5] = 1f / length;
        }
        return out;
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - edge0) / (edge1 - edge0)));
        return t * t * (3f - 2f * t);
    }

    // ---- glTF 2.0 binary ----

    private static void write(File file) throws IOException, JSONException {
        ByteArrayOutputStream bin = new ByteArrayOutputStream();
        JSONArray bufferViews = new JSONArray();
        JSONArray accessors = new JSONArray();
        JSONArray meshes = new JSONArray();
        JSONArray materials = new JSONArray();
        JSONArray images = new JSONArray();
        JSONArray gltfTextures = new JSONArray();
        JSONArray nodes = new JSONArray();
        JSONArray sceneNodes = new JSONArray();

        Map<Object, int[]> geometry = new IdentityHashMap<>();  // vertices/indices -> {position, normal, uv, index} accessors
        Map<String, Integer> materialIndex = new HashMap<>();
        Map<String, Integer> imageIndex = new HashMap<>();
        Map<String, Integer> meshIndex = new HashMap<>();

        for (Draw piece : draws) {
            if (piece.indices.length == 0 || piece.vertices.length < 8) continue;
            Object geometryKey = piece.own ? piece : piece.mesh;
            int[] accessorsFor = geometry.get(geometryKey);
            if (accessorsFor == null) {
                accessorsFor = addGeometry(piece.vertices, piece.indices, bin, bufferViews, accessors);
                geometry.put(geometryKey, accessorsFor);
            }
            Bitmap picture = piece.texture != null ? textures.get(piece.texture) : null;
            if (picture != null && picture.isRecycled()) picture = null;
            String materialKey = (picture != null ? piece.texture : "") + "|" + piece.color[0] + "," + piece.color[1] + "," + piece.color[2] + "," + piece.color[3];
            Integer material = materialIndex.get(materialKey);
            if (material == null) {
                JSONObject pbr = new JSONObject();
                pbr.put("baseColorFactor", new JSONArray(new double[] {piece.color[0], piece.color[1], piece.color[2], piece.color[3]}));
                pbr.put("metallicFactor", 0);
                pbr.put("roughnessFactor", 0.8);
                String alphaMode = piece.color[3] < 0.99f ? "BLEND" : "OPAQUE";
                if (picture != null) {
                    Integer image = imageIndex.get(piece.texture);
                    if (image == null) {
                        image = addImage(picture, bin, bufferViews, images);
                        imageIndex.put(piece.texture, image);
                        gltfTextures.put(new JSONObject().put("source", image).put("sampler", 0));
                    }
                    pbr.put("baseColorTexture", new JSONObject().put("index", textureFor(gltfTextures, image)));
                    if (picture.hasAlpha() && alphaMode.equals("OPAQUE")) alphaMode = "MASK";
                }
                JSONObject entry = new JSONObject();
                entry.put("name", picture != null ? piece.texture : "colour");
                entry.put("pbrMetallicRoughness", pbr);
                entry.put("doubleSided", true);
                entry.put("alphaMode", alphaMode);
                if (alphaMode.equals("MASK")) entry.put("alphaCutoff", 0.5);
                material = materials.length();
                materials.put(entry);
                materialIndex.put(materialKey, material);
            }
            String meshKey = System.identityHashCode(geometryKey) + "#" + accessorsFor[0] + "|" + material;
            Integer mesh = meshIndex.get(meshKey);
            if (mesh == null) {
                JSONObject attributes = new JSONObject()
                    .put("POSITION", accessorsFor[0]).put("NORMAL", accessorsFor[1]).put("TEXCOORD_0", accessorsFor[2]);
                JSONObject primitive = new JSONObject().put("attributes", attributes).put("indices", accessorsFor[3]).put("material", material);
                mesh = meshes.length();
                meshes.put(new JSONObject().put("primitives", new JSONArray().put(primitive)));
                meshIndex.put(meshKey, mesh);
            }
            JSONObject node = new JSONObject().put("mesh", mesh);
            if (!identity(piece.model)) {
                JSONArray matrix = new JSONArray();
                for (float value : piece.model) matrix.put((double) value);
                node.put("matrix", matrix);
            }
            sceneNodes.put(nodes.length());
            nodes.put(node);
        }

        JSONObject gltf = new JSONObject();
        gltf.put("asset", new JSONObject().put("version", "2.0").put("generator", "On This Site AR (ArExport)"));
        gltf.put("scene", 0);
        gltf.put("scenes", new JSONArray().put(new JSONObject().put("nodes", sceneNodes)));
        gltf.put("nodes", nodes);
        gltf.put("meshes", meshes);
        gltf.put("materials", materials);
        if (images.length() > 0) {
            gltf.put("images", images);
            gltf.put("textures", gltfTextures);
            gltf.put("samplers", new JSONArray().put(new JSONObject()
                .put("magFilter", 9729).put("minFilter", 9987).put("wrapS", 10497).put("wrapT", 10497)));
        }
        gltf.put("accessors", accessors);
        gltf.put("bufferViews", bufferViews);
        pad(bin, (byte) 0);
        gltf.put("buffers", new JSONArray().put(new JSONObject().put("byteLength", bin.size())));

        byte[] json = gltf.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int jsonLength = (json.length + 3) & ~3;
        byte[] binary = bin.toByteArray();
        int total = 12 + 8 + jsonLength + 8 + binary.length;
        ByteBuffer header = ByteBuffer.allocate(12 + 8).order(ByteOrder.LITTLE_ENDIAN);
        header.putInt(0x46546C67).putInt(2).putInt(total).putInt(jsonLength).putInt(0x4E4F534A);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            stream.write(header.array());
            stream.write(json);
            for (int i = json.length; i < jsonLength; i++) stream.write(' ');
            ByteBuffer binHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
            binHeader.putInt(binary.length).putInt(0x004E4942);
            stream.write(binHeader.array());
            stream.write(binary);
        }
    }

    /** The texture entry for image (one per image, in order). */
    private static int textureFor(JSONArray gltfTextures, int image) throws JSONException {
        for (int i = 0; i < gltfTextures.length(); i++) {
            if (gltfTextures.getJSONObject(i).getInt("source") == image) return i;
        }
        throw new JSONException("no texture for image " + image);
    }

    /** Positions, normals and texture coordinates (one interleaved view) and the indices; returns their accessors. */
    private static int[] addGeometry(float[] vertices, short[] indices, ByteArrayOutputStream bin, JSONArray bufferViews,
        JSONArray accessors) throws JSONException {
        int count = vertices.length / 8;
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        ByteBuffer data = ByteBuffer.allocate(count * 32).order(ByteOrder.LITTLE_ENDIAN);
        for (int v = 0; v < count; v++) {
            for (int k = 0; k < 8; k++) {
                float value = vertices[v * 8 + k];
                if (Float.isNaN(value) || Float.isInfinite(value)) value = 0f;
                if (k == 3 || k == 4 || k == 5) {
                    // Normals must be unit length (glTF); a zero one points up.
                    if (k == 3) {
                        float x = vertices[v * 8 + 3];
                        float y = vertices[v * 8 + 4];
                        float z = vertices[v * 8 + 5];
                        float length = (float) Math.sqrt(x * x + y * y + z * z);
                        if (!(length > 1e-6f) || Float.isNaN(length)) {
                            x = 0f;
                            y = 1f;
                            z = 0f;
                            length = 1f;
                        }
                        data.putFloat(x / length).putFloat(y / length).putFloat(z / length);
                    }
                    continue;
                }
                data.putFloat(value);
                if (k < 3) {
                    min[k] = Math.min(min[k], value);
                    max[k] = Math.max(max[k], value);
                }
            }
        }
        pad(bin, (byte) 0);
        int vertexOffset = bin.size();
        bin.write(data.array(), 0, data.position());
        int vertexView = bufferViews.length();
        bufferViews.put(new JSONObject().put("buffer", 0).put("byteOffset", vertexOffset).put("byteLength", count * 32)
            .put("byteStride", 32).put("target", 34962));
        int position = accessors.length();
        accessors.put(new JSONObject().put("bufferView", vertexView).put("byteOffset", 0).put("componentType", 5126)
            .put("count", count).put("type", "VEC3")
            .put("min", new JSONArray(new double[] {min[0], min[1], min[2]}))
            .put("max", new JSONArray(new double[] {max[0], max[1], max[2]})));
        int normal = accessors.length();
        accessors.put(new JSONObject().put("bufferView", vertexView).put("byteOffset", 12).put("componentType", 5126)
            .put("count", count).put("type", "VEC3"));
        int uv = accessors.length();
        accessors.put(new JSONObject().put("bufferView", vertexView).put("byteOffset", 24).put("componentType", 5126)
            .put("count", count).put("type", "VEC2"));

        // AR lights both sides of every face (it turns the normal toward the eye), so its meshes
        // wind either way. Viewers light a face by its winding, so each triangle is turned to
        // wind the way its normals point; otherwise half a heap is drawn dark.
        ByteBuffer indexData = ByteBuffer.allocate(indices.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int t = 0; t + 2 < indices.length; t += 3) {
            int a = indices[t] & 0xFFFF;
            int b = indices[t + 1] & 0xFFFF;
            int c = indices[t + 2] & 0xFFFF;
            if (Math.max(a, Math.max(b, c)) < count && facesAway(vertices, a, b, c)) {
                int swap = b;
                b = c;
                c = swap;
            }
            indexData.putShort((short) a).putShort((short) b).putShort((short) c);
        }
        for (int t = indices.length - indices.length % 3; t < indices.length; t++) indexData.putShort(indices[t]);
        pad(bin, (byte) 0);
        int indexOffset = bin.size();
        bin.write(indexData.array(), 0, indexData.position());
        int indexView = bufferViews.length();
        bufferViews.put(new JSONObject().put("buffer", 0).put("byteOffset", indexOffset).put("byteLength", indices.length * 2)
            .put("target", 34963));
        int index = accessors.length();
        accessors.put(new JSONObject().put("bufferView", indexView).put("byteOffset", 0).put("componentType", 5123)
            .put("count", indices.length).put("type", "SCALAR"));
        return new int[] {position, normal, uv, index};
    }

    /** A picture as PNG (with see-through parts) or JPEG; returns its image index. */
    private static int addImage(Bitmap picture, ByteArrayOutputStream bin, JSONArray bufferViews, JSONArray images) throws JSONException {
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        boolean png = picture.hasAlpha();
        picture.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, png ? 100 : 92, encoded);
        pad(bin, (byte) 0);
        int offset = bin.size();
        byte[] bytes = encoded.toByteArray();
        bin.write(bytes, 0, bytes.length);
        int view = bufferViews.length();
        bufferViews.put(new JSONObject().put("buffer", 0).put("byteOffset", offset).put("byteLength", bytes.length));
        int image = images.length();
        images.put(new JSONObject().put("bufferView", view).put("mimeType", png ? "image/png" : "image/jpeg"));
        return image;
    }

    /** Whether triangle a, b, c winds against its vertices' normals. */
    private static boolean facesAway(float[] v, int a, int b, int c) {
        float ux = v[b * 8] - v[a * 8];
        float uy = v[b * 8 + 1] - v[a * 8 + 1];
        float uz = v[b * 8 + 2] - v[a * 8 + 2];
        float wx = v[c * 8] - v[a * 8];
        float wy = v[c * 8 + 1] - v[a * 8 + 1];
        float wz = v[c * 8 + 2] - v[a * 8 + 2];
        float fx = uy * wz - uz * wy;
        float fy = uz * wx - ux * wz;
        float fz = ux * wy - uy * wx;
        float nx = v[a * 8 + 3] + v[b * 8 + 3] + v[c * 8 + 3];
        float ny = v[a * 8 + 4] + v[b * 8 + 4] + v[c * 8 + 4];
        float nz = v[a * 8 + 5] + v[b * 8 + 5] + v[c * 8 + 5];
        return fx * nx + fy * ny + fz * nz < 0f;
    }

    private static void pad(ByteArrayOutputStream bin, byte with) {
        while (bin.size() % 4 != 0) bin.write(with);
    }

    private static boolean identity(float[] m) {
        for (int i = 0; i < 16; i++) {
            float expected = i % 5 == 0 ? 1f : 0f;
            if (Math.abs(m[i] - expected) > 1e-7f) return false;
        }
        return true;
    }
}
