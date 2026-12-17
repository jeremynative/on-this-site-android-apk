package com.nativelongisland.onthissite;

import android.content.res.AssetManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Reads one look of a native plant (assets/ar/plants/<key>-<look>.bin), the same files the website's
 * 3D window and the headset map show, made by the website's scripts/quest/plants from photographs of
 * the real plants. A file holds the stems once, each small shape (a leaf, a petal, a berry) once, and
 * for every leaf, flower and berry where it stands, how it is turned, how large it is and how light.
 * This puts them together into one mesh, as the website's plant-shapes.js does, in metres with the
 * plant's foot at the origin. How light each part is rides in the length of its normal, which the
 * mesh shader reads when the draw asks for it (ArGl.MeshDraw.lightInNormal).
 */
final class ArPlantShapes {
    private ArPlantShapes() {}

    /** A look's mesh, its height (metres) and how far it reaches out from its stem (metres). */
    static final class Shape {
        final ArGl.Mesh mesh;
        final float tall;
        final float wide;

        Shape(ArGl.Mesh mesh, float tall, float wide) {
            this.mesh = mesh;
            this.tall = tall;
            this.wide = wide;
        }
    }

    static Shape read(AssetManager assets, String file) throws IOException {
        byte[] bytes;
        try (InputStream in = assets.open(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, in.available()));
            byte[] chunk = new byte[65536];
            for (int n; (n = in.read(chunk)) > 0; ) out.write(chunk, 0, n);
            bytes = out.toByteArray();
        }
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int words = data.getInt(0);
        int base = words + 4;
        try {
            return build(data, base, new JSONObject(new String(bytes, 4, words, StandardCharsets.UTF_8)));
        } catch (JSONException error) {
            throw new IOException(file + ": " + error.getMessage());
        }
    }

    private static Shape build(ByteBuffer data, int base, JSONObject head) throws JSONException {
        int points = head.getInt("points");
        int triangles = head.getInt("triangles");
        JSONArray atList = head.getJSONArray("at");
        float[] at = {(float) atList.getDouble(0), (float) atList.getDouble(1), (float) atList.getDouble(2)};
        float whole = (float) head.getDouble("reach");
        float metres = whole / 32767f;
        float[] vertices = new float[points * 8];
        short[] indices = new short[triangles * 3];
        int done = 0;
        int next = 0;
        JSONObject stems = head.optJSONObject("stems");
        if (stems != null) {
            int count = stems.getInt("points");
            int p = base + stems.getInt("p");
            int n = base + stems.getInt("n");
            int t = base + stems.getInt("t");
            int c = base + stems.getInt("c");
            for (int i = 0; i < count; i++) {
                float light = (data.get(c + i) & 0xff) / 255f;
                put(vertices, i, at, metres, data.getShort(p + i * 6), data.getShort(p + i * 6 + 2), data.getShort(p + i * 6 + 4),
                    data.get(n + i * 3), data.get(n + i * 3 + 1), data.get(n + i * 3 + 2), light,
                    (data.getShort(t + i * 4) & 0xffff) / 65535f, (data.getShort(t + i * 4 + 2) & 0xffff) / 65535f);
            }
            int index = base + stems.getInt("i");
            int corners = stems.getInt("triangles") * 3;
            for (int i = 0; i < corners; i++) indices[i] = data.getShort(index + i * 2);
            done = count;
            next = corners;
        }
        int set = head.optInt("set", 0);
        JSONArray kinds = head.optJSONArray("kinds");
        if (set > 0 && kinds != null) {
            float most = (float) head.getDouble("most");
            int where = base + head.getInt("where");
            int turn = base + head.getInt("turn");
            int size = base + head.getInt("size");
            int bright = base + head.getInt("light");
            int kind = base + head.getInt("kind");
            int[][] small = new int[kinds.length()][];
            float[] reach = new float[kinds.length()];
            for (int k = 0; k < kinds.length(); k++) {
                JSONObject one = kinds.getJSONObject(k);
                small[k] = new int[] {one.getInt("points"), one.getInt("triangles"), base + one.getInt("p"), base + one.getInt("n"),
                    base + one.getInt("t"), base + one.getInt("i")};
                reach[k] = (float) one.getDouble("reach");
            }
            for (int s = 0; s < set; s++) {
                int k = data.get(kind + s) & 0xff;
                int[] one = small[k];
                float grown = (data.get(size + s) & 0xff) / 255f * most * reach[k] / whole;
                float px = data.getShort(where + s * 6);
                float py = data.getShort(where + s * 6 + 2);
                float pz = data.getShort(where + s * 6 + 4);
                float x = data.get(turn + s * 4);
                float y = data.get(turn + s * 4 + 1);
                float z = data.get(turn + s * 4 + 2);
                float w = data.get(turn + s * 4 + 3);
                float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);
                float scale = length > 0f ? 1f / length : 1f;
                x *= scale;
                y *= scale;
                z *= scale;
                w *= scale;
                float a = 1 - 2 * (y * y + z * z), b = 2 * (x * y - z * w), c = 2 * (x * z + y * w);
                float d = 2 * (x * y + z * w), e = 1 - 2 * (x * x + z * z), f = 2 * (y * z - x * w);
                float g = 2 * (x * z - y * w), h = 2 * (y * z + x * w), m = 1 - 2 * (x * x + y * y);
                float light = (data.get(bright + s) & 0xff) / 255f;
                for (int i = 0; i < one[0]; i++) {
                    float ux = data.getShort(one[2] + i * 6) * grown;
                    float uy = data.getShort(one[2] + i * 6 + 2) * grown;
                    float uz = data.getShort(one[2] + i * 6 + 4) * grown;
                    float nx = data.get(one[3] + i * 3);
                    float ny = data.get(one[3] + i * 3 + 1);
                    float nz = data.get(one[3] + i * 3 + 2);
                    put(vertices, done + i, at, metres,
                        clamp(Math.round(px + a * ux + b * uy + c * uz), 32767), clamp(Math.round(py + d * ux + e * uy + f * uz), 32767),
                        clamp(Math.round(pz + g * ux + h * uy + m * uz), 32767),
                        clamp(a * nx + b * ny + c * nz, 127), clamp(d * nx + e * ny + f * nz, 127), clamp(g * nx + h * ny + m * nz, 127), light,
                        (data.getShort(one[4] + i * 4) & 0xffff) / 65535f, (data.getShort(one[4] + i * 4 + 2) & 0xffff) / 65535f);
                }
                int corners = one[1] * 3;
                for (int i = 0; i < corners; i++) indices[next + i] = (short) ((data.getShort(one[5] + i * 2) & 0xffff) + done);
                done += one[0];
                next += corners;
            }
        }
        JSONArray low = head.getJSONArray("low");
        JSONArray high = head.getJSONArray("high");
        float tall = (float) high.getDouble(1);
        float wide = Math.max(Math.max(-(float) low.getDouble(0), (float) high.getDouble(0)), Math.max(-(float) low.getDouble(2), (float) high.getDouble(2)));
        return new Shape(new ArGl.Mesh(vertices, indices), tall, wide);
    }

    private static float clamp(float value, float most) {
        return Math.max(-most, Math.min(most, value));
    }

    /** One point: its place in metres, its normal as long as the part is light (never quite none), and its place in the sheet. */
    private static void put(float[] out, int i, float[] at, float metres, float px, float py, float pz, float nx, float ny, float nz,
            float light, float u, float v) {
        int o = i * 8;
        out[o] = at[0] + px * metres;
        out[o + 1] = at[1] + py * metres;
        out[o + 2] = at[2] + pz * metres;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        float scale = Math.max(0.05f, light) / (length > 0f ? length : 1f);
        if (length == 0f) ny = 1f;
        out[o + 3] = nx * scale;
        out[o + 4] = ny * scale;
        out[o + 5] = nz * scale;
        out[o + 6] = u;
        out[o + 7] = v;
    }
}
