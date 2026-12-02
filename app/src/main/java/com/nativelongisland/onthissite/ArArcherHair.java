package com.nativelongisland.onthissite;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * The sky archer's hair (ArSkyArcher): long hair, bronze like the rest of him, each lock a card of fine strands rooted
 * in his scalp (build_archer2.py places the roots), combed back over his head and hanging down his
 * back. It swings as his head and waist turn and streams back in the wind.
 *
 * <p>Each lock is a chain of NODES points kept their length apart (follow the leader). Its first
 * two are held by his scalp; the rest fall, are blown, are kept off his head and back (his low
 * body's own vertices, each in the frame it was modelled in) and, near the root, to the shape it
 * was combed into. Each placed archer keeps his own hair; the Place drawer shows it settled.
 */
final class ArArcherHair {
    static final String TEXTURE = "sky:hair";

    /** His waist's and head's turns at a moment (each: axis x, y, z and angle). */
    interface Turns {
        float[][] at(float time);
    }

    private static final int NODES = 12;
    private static final float STEP = 1f / 60f;
    private static final int MOST_STEPS = 4;
    private static final float GRAVITY = 9.8f;
    // The wind past him (metres a second): a breeze, gusts, and each lock's own flutter; how
    // strongly the air drags the hair along (a second). Light: his hair hangs with its weight and
    // only stirs (2026-12-02, Jeremy: it floated in the air).
    private static final float BREEZE = 0.25f;
    private static final float GUST = 0.55f;
    private static final float FLUTTER = 0.25f;
    private static final float DRAG = 2.6f;
    private static final float DAMPING = 0.02f;
    // How much of the way back to straight on each node goes each step (a little stiffness).
    private static final float BEND = 0.03f;
    // Near his scalp a lock keeps to its combed shape: this much of the way each step next to
    // the root, none from HELD nodes on.
    private static final float HOLD = 0.16f;
    private static final float HELD = 4f;
    // Combing (only while his hair is first laid): back over his head, this hard.
    private static final float COMB = 7f;
    // How far the hair lies off his scalp and his back, and how far off a vertex of his body can
    // be and still push it (the grids' cells).
    private static final float OFF_HEAD = 0.004f;
    private static final float OFF_BODY = 0.007f;
    private static final float CELL = 0.03f;
    // How far ahead of its root a lock's card starts.
    private static final float LEAD = 0.012f;
    // A gap between frames longer than GAP (seconds) starts his hair afresh, swinging over the
    // WARM_UP before it as he did.
    private static final float GAP = 0.5f;
    private static final float WARM_UP = 1.5f;
    // The AR clock's turn: a lock's time runs on round it.
    private static final float CLOCK = 600f;

    private final float[] waistPivot;
    private final float[] neckPivot;
    private final float[] wind;
    private final float[] side;
    private final int count;
    private final float[] roots;
    private final float[] firsts;
    private final float[] rootNormals;
    private final float[] segment;
    private final float[] width;
    private final float[] u0;
    private final float[] du;
    private final float[] phase;
    private final float[] groom;
    private final float[] headCentre;
    private final float headRadius;
    private final Grid head;
    private final Grid trunk;
    private final short[] triangles;
    private final State still;
    private final Map<String, State> states = new HashMap<>();

    /**
     * rootFile: the roots (sky-archer-hair.bin); rest and rows: his body's vertices as modelled
     * (8 floats each) and their skin rows (6 bytes each, from offset; ArSkyArcher.Skin's).
     */
    ArArcherHair(byte[] rootFile, float[] rest, byte[] rows, int offset, float[] waistPivot, float[] neckPivot, float[] windWay) {
        this.waistPivot = waistPivot;
        this.neckPivot = neckPivot;
        float[] w = {windWay[0], 0f, windWay[2]};
        normalize(w);
        wind = w;
        side = new float[] {-w[2], 0f, w[0]};
        ByteBuffer data = ByteBuffer.wrap(rootFile).order(ByteOrder.LITTLE_ENDIAN);
        if (data.getInt() != 0x4853544f) throw new IllegalStateException("not hair roots"); // "OTSH"
        if (data.getInt() != 1) throw new IllegalStateException("hair roots version");
        count = data.getInt();
        roots = new float[count * 3];
        rootNormals = new float[count * 3];
        for (int s = 0; s < count; s++) {
            for (int k = 0; k < 3; k++) roots[s * 3 + k] = data.getFloat();
            for (int k = 0; k < 3; k++) rootNormals[s * 3 + k] = data.getFloat();
        }
        headCentre = new float[3];
        headRadius = fitSphere(roots, count, headCentre);
        // Each lock's length, width and strands (one of four in its texture, either way round),
        // and when it flutters.
        Random random = new Random(73);
        segment = new float[count];
        width = new float[count];
        u0 = new float[count];
        du = new float[count];
        phase = new float[count];
        firsts = new float[count * 3];
        for (int s = 0; s < count; s++) {
            segment[s] = (0.36f + 0.12f * random.nextFloat()) / (NODES - 1);
            width[s] = 0.016f + 0.008f * random.nextFloat();
            int column = random.nextInt(4);
            boolean flip = random.nextBoolean();
            u0[s] = (column + (flip ? 1f : 0f)) / 4f;
            du[s] = (flip ? -1f : 1f) / 4f;
            phase[s] = random.nextFloat();
            // It leaves the scalp lying along it (barely raised), combed back and down.
            float[] n = {rootNormals[s * 3], rootNormals[s * 3 + 1], rootNormals[s * 3 + 2]};
            float[] back = {wind[0] * 0.35f, -1f, wind[2] * 0.35f};
            float along = dot(back, n);
            float[] d = {back[0] - along * n[0] + 0.1f * n[0], back[1] - along * n[1] + 0.1f * n[1], back[2] - along * n[2] + 0.1f * n[2]};
            normalize(d);
            for (int k = 0; k < 3; k++) firsts[s * 3 + k] = roots[s * 3 + k] + d[k] * segment[s];
            // Its card starts a little ahead of its root, lying on his scalp, so the locks along
            // the front cover his hairline.
            float[] ahead = {d[0], d[1], d[2]};
            float up = dot(ahead, n);
            for (int k = 0; k < 3; k++) ahead[k] -= up * n[k];
            normalize(ahead);
            for (int k = 0; k < 3; k++) roots[s * 3 + k] += -ahead[k] * LEAD + n[k] * 0.0025f;
        }
        // His head (what follows his head's turn) and his neck and upper back (what follows his
        // waist's whole turn and not his arms), each in the frame it was modelled in. Eyes and
        // what he wears (kind 2) don't push his hair: it goes under his headband.
        int n = rest.length / 8;
        boolean[] onHead = new boolean[n];
        boolean[] onBack = new boolean[n];
        for (int i = 0; i < n; i++) {
            int r = offset + i * 6;
            if (rows[r] != 1) continue;
            int lower = rows[r + 1];
            int upper = rows[r + 2];
            int headWeight = rows[r + 3];
            if (headWeight >= 32) {
                onHead[i] = true;
            } else if (upper == 0 && lower >= 48) {
                float dx = rest[i * 8] - neckPivot[0];
                float dy = rest[i * 8 + 1] - neckPivot[1];
                float dz = rest[i * 8 + 2] - neckPivot[2];
                onBack[i] = dx * dx + dy * dy + dz * dz < 0.5f * 0.5f;
            }
        }
        head = new Grid(rest, onHead);
        trunk = new Grid(rest, onBack);
        triangles = new short[count * (NODES - 1) * 6];
        for (int s = 0, t = 0; s < count; s++) {
            int base = s * NODES * 2;
            for (int i = 0; i < NODES - 1; i++) {
                int a = base + i * 2;
                triangles[t++] = (short) a;
                triangles[t++] = (short) (a + 1);
                triangles[t++] = (short) (a + 2);
                triangles[t++] = (short) (a + 1);
                triangles[t++] = (short) (a + 3);
                triangles[t++] = (short) (a + 2);
            }
        }
        // Lay it: straight out from each root, combed back over his head as it falls, then let
        // it hang in the breeze, as modelled.
        groom = new float[count * NODES * 3];
        State laid = new State(this);
        Frame modelled = new Frame(null);
        for (int s = 0; s < count; s++) {
            int b = s * NODES * 3;
            float[] d = {firsts[s * 3] - roots[s * 3], firsts[s * 3 + 1] - roots[s * 3 + 1], firsts[s * 3 + 2] - roots[s * 3 + 2]};
            for (int i = 0; i < NODES; i++) {
                for (int k = 0; k < 3; k++) laid.x[b + i * 3 + k] = roots[s * 3 + k] + d[k] * i;
            }
        }
        System.arraycopy(laid.x, 0, laid.px, 0, laid.x.length);
        for (int i = 0; i < 150; i++) step(laid, modelled, 0f, true, false);
        System.arraycopy(laid.x, 0, groom, 0, groom.length);
        for (int i = 0; i < 90; i++) step(laid, modelled, 0f, false, true);
        laid.build(this);
        still = laid;
    }

    /** His hair as modelled, settled in the breeze (the Place drawer's, and while placing). */
    ArGl.Mesh still() {
        return still.mesh;
    }

    /** key's archer's hair at time (seconds since placed), his body turned by turns. */
    ArGl.Mesh at(String key, float time, Turns turns) {
        State state;
        synchronized (states) {
            state = states.get(key);
            if (state == null) {
                if (states.size() > 6) states.clear();
                state = new State(this);
                states.put(key, state);
            }
        }
        synchronized (state) {
            float since = time - state.time;
            if (since < 0f && state.time - time > CLOCK - GAP) since += CLOCK;
            if (since == 0f) return state.mesh;
            if (!(since > 0f && since <= GAP)) {
                // Afresh: from his settled hair, turned as he was WARM_UP before, swinging up to now.
                float start = time - WARM_UP;
                Frame first = new Frame(turns.at(Math.max(0f, start)));
                for (int j = 0; j < state.x.length; j += 3) {
                    System.arraycopy(still.x, j, state.x, j, 3);
                    first.toPosed(state.x, j, true, true);
                }
                System.arraycopy(state.x, 0, state.px, 0, state.x.length);
                for (float t = start; t < time; t += STEP) step(state, new Frame(turns.at(Math.max(0f, t))), t, false, true);
                state.owed = 0f;
            } else {
                state.owed += since;
                Frame now = new Frame(turns.at(time));
                int steps = 0;
                while (state.owed >= STEP && steps < MOST_STEPS) {
                    step(state, now, time - state.owed, false, true);
                    state.owed -= STEP;
                    steps++;
                }
                if (steps == MOST_STEPS) state.owed = 0f;
            }
            state.time = time;
            state.build(this);
            return state.mesh;
        }
    }

    // ---- The hair's motion ----

    private void step(State state, Frame frame, float time, boolean comb, boolean hold) {
        float[] x = state.x;
        float[] px = state.px;
        float[] out = state.out;
        float gust = BREEZE + GUST * gust(time);
        float[] p = new float[3];
        float[] q = new float[3];
        float dt2 = STEP * STEP;
        for (int s = 0; s < count; s++) {
            int b = s * NODES * 3;
            // Held by his scalp.
            for (int k = 0; k < 3; k++) {
                x[b + k] = roots[s * 3 + k];
                x[b + 3 + k] = firsts[s * 3 + k];
                out[b + k] = rootNormals[s * 3 + k];
            }
            frame.toPosed(x, b, true, true);
            frame.toPosed(x, b + 3, true, true);
            frame.toPosed(out, b, false, true);
            System.arraycopy(out, b, out, b + 3, 3);
            System.arraycopy(x, b, px, b, 6);
            float seg = segment[s];
            for (int i = 2; i < NODES; i++) {
                int o = b + i * 3;
                float vx = (x[o] - px[o]) * (1f - DAMPING);
                float vy = (x[o + 1] - px[o + 1]) * (1f - DAMPING);
                float vz = (x[o + 2] - px[o + 2]) * (1f - DAMPING);
                // The air past this node (none while combing), dragging the hair along; its weight.
                float airX = 0f;
                float airY = 0f;
                float airZ = 0f;
                if (!comb) {
                    float flutter = FLUTTER * (float) Math.sin(2.0 * Math.PI * (time / 0.75 + phase[s]) - i * 0.55);
                    airX = wind[0] * gust + side[0] * flutter;
                    airY = 0.5f * FLUTTER * (float) Math.sin(2.0 * Math.PI * (time / 0.6 + phase[s] * 1.7) - i * 0.4);
                    airZ = wind[2] * gust + side[2] * flutter;
                }
                float ax = DRAG * (airX - vx / STEP);
                float ay = DRAG * (airY - vy / STEP) - GRAVITY;
                float az = DRAG * (airZ - vz / STEP);
                if (comb) {
                    // Back over his head, round it.
                    float cx = x[o] - headCentre[0];
                    float cy = x[o + 1] - headCentre[1];
                    float cz = x[o + 2] - headCentre[2];
                    float r = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                    if (r < 1.5f * headRadius && r > 1e-5f) {
                        cx /= r;
                        cy /= r;
                        cz /= r;
                        float along = wind[0] * cx + wind[2] * cz;
                        float tx = wind[0] - along * cx;
                        float ty = -along * cy;
                        float tz = wind[2] - along * cz;
                        float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
                        if (tl > 1e-4f) {
                            ax += COMB * tx / tl;
                            ay += COMB * ty / tl;
                            az += COMB * tz / tl;
                        }
                    }
                }
                px[o] = x[o];
                px[o + 1] = x[o + 1];
                px[o + 2] = x[o + 2];
                x[o] += vx + ax * dt2;
                x[o + 1] += vy + ay * dt2;
                x[o + 2] += vz + az * dt2;
                float keep = hold ? HOLD * square(Math.max(0f, 1f - (i - 1f) / HELD)) : 0f;
                if (keep > 0f) {
                    System.arraycopy(groom, o, q, 0, 3);
                    frame.toPosed(q, 0, true, true);
                    x[o] += (q[0] - x[o]) * keep;
                    x[o + 1] += (q[1] - x[o + 1]) * keep;
                    x[o + 2] += (q[2] - x[o + 2]) * keep;
                }
            }
            for (int i = 2; i < NODES; i++) {
                int o = b + i * 3;
                int a = o - 3;
                int z = o - 6;
                float bx = x[o] + (2f * x[a] - x[z] - x[o]) * BEND;
                float by = x[o + 1] + (2f * x[a + 1] - x[z + 1] - x[o + 1]) * BEND;
                float bz = x[o + 2] + (2f * x[a + 2] - x[z + 2] - x[o + 2]) * BEND;
                // Its length on from the one before (the change isn't kept as speed).
                float dx = bx - x[a];
                float dy = by - x[a + 1];
                float dz = bz - x[a + 2];
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 1e-6f) {
                    dx = 0f;
                    dy = -1f;
                    dz = 0f;
                    d = 1f;
                }
                p[0] = x[a] + dx * seg / d;
                p[1] = x[a + 1] + dy * seg / d;
                p[2] = x[a + 2] + dz * seg / d;
                System.arraycopy(out, a, out, o, 3);
                collide(p, q, frame, out, o);
                px[o] += p[0] - x[o];
                px[o + 1] += p[1] - x[o + 1];
                px[o + 2] += p[2] - x[o + 2];
                System.arraycopy(p, 0, x, o, 3);
            }
        }
    }

    /**
     * Keeps p off his head and back (q: room to work); out (at o) becomes the way out of the
     * surface nearest it, if any is near.
     */
    private void collide(float[] p, float[] q, Frame frame, float[] out, int o) {
        float nearest = Float.MAX_VALUE;
        for (int part = 0; part < 2; part++) {
            boolean onHead = part == 0;
            Grid grid = onHead ? head : trunk;
            System.arraycopy(p, 0, q, 0, 3);
            frame.toModelled(q, onHead);
            int k = grid.nearest(q[0], q[1], q[2]);
            if (k < 0) continue;
            float[] v = grid.points;
            float[] n = grid.normals;
            float dx = q[0] - v[k * 3];
            float dy = q[1] - v[k * 3 + 1];
            float dz = q[2] - v[k * 3 + 2];
            float far = dx * dx + dy * dy + dz * dz;
            if (far < nearest) {
                nearest = far;
                System.arraycopy(n, k * 3, out, o, 3);
                frame.toPosed(out, o, false, onHead);
            }
            float above = dx * n[k * 3] + dy * n[k * 3 + 1] + dz * n[k * 3 + 2];
            float off = onHead ? OFF_HEAD : OFF_BODY;
            if (above >= off) continue;
            q[0] += n[k * 3] * (off - above);
            q[1] += n[k * 3 + 1] * (off - above);
            q[2] += n[k * 3 + 2] * (off - above);
            frame.toPosed(q, 0, true, onHead);
            System.arraycopy(q, 0, p, 0, 3);
        }
    }

    /** 0 to 1: the wind's gusts (whole cycles in the AR clock's turn). */
    private static float gust(float time) {
        double a = Math.sin(2.0 * Math.PI * time / 12.0);
        double b = Math.sin(2.0 * Math.PI * time / 7.5 + 1.0);
        return (float) (0.5 + 0.5 * a * (0.65 + 0.35 * b));
    }

    // ---- The cards ----

    private static final class State {
        final float[] x;
        final float[] px;
        final float[] out;
        final float[] data;
        final ArGl.Mesh mesh;
        float time = Float.NaN;
        float owed;

        State(ArArcherHair hair) {
            int nodes = hair.count * NODES;
            x = new float[nodes * 3];
            px = new float[nodes * 3];
            out = new float[nodes * 3];
            for (int j = 1; j < out.length; j += 3) out[j] = 1f;
            data = new float[nodes * 2 * 8];
            mesh = new ArGl.Mesh(data, hair.triangles);
        }

        /** Each lock a card through its nodes, lying along the surface under it, narrowing to its tip. */
        void build(ArArcherHair hair) {
            float[] t = new float[3];
            float[] w = new float[3];
            float[] n = new float[3];
            float[] lastW = new float[3];
            for (int s = 0; s < hair.count; s++) {
                int b = s * NODES * 3;
                lastW[0] = 0f;
                lastW[1] = 0f;
                lastW[2] = 1f;
                for (int i = 0; i < NODES; i++) {
                    int o = b + i * 3;
                    int ahead = b + Math.min(i + 1, NODES - 1) * 3;
                    int behind = b + Math.max(i - 1, 0) * 3;
                    for (int k = 0; k < 3; k++) t[k] = x[ahead + k] - x[behind + k];
                    normalize(t);
                    float on = out[o] * t[0] + out[o + 1] * t[1] + out[o + 2] * t[2];
                    for (int k = 0; k < 3; k++) n[k] = out[o + k] - on * t[k];
                    if (normalize(n) < 1e-4f) System.arraycopy(out, o, n, 0, 3);
                    w[0] = t[1] * n[2] - t[2] * n[1];
                    w[1] = t[2] * n[0] - t[0] * n[2];
                    w[2] = t[0] * n[1] - t[1] * n[0];
                    if (normalize(w) < 1e-4f) System.arraycopy(lastW, 0, w, 0, 3);
                    System.arraycopy(w, 0, lastW, 0, 3);
                    float along = i / (NODES - 1f);
                    float half = 0.5f * hair.width[s] * (1f - 0.45f * along);
                    int v = (s * NODES + i) * 2 * 8;
                    for (int side = 0; side < 2; side++, v += 8) {
                        float sign = side == 0 ? 1f : -1f;
                        data[v] = x[o] + w[0] * half * sign;
                        data[v + 1] = x[o + 1] + w[1] * half * sign;
                        data[v + 2] = x[o + 2] + w[2] * half * sign;
                        data[v + 3] = n[0];
                        data[v + 4] = n[1];
                        data[v + 5] = n[2];
                        data[v + 6] = hair.u0[s] + (side == 0 ? 0f : hair.du[s]);
                        data[v + 7] = along;
                    }
                }
            }
            FloatBuffer vertices = mesh.vertices;
            vertices.position(0);
            vertices.put(data).position(0);
        }
    }

    /** His hair's look: bronze, as the rest of him (ArSkyArcher.bronze). */
    static void finish(ArGl.MeshDraw draw) {
        draw.ambient = 0.62f;
        draw.gloss = 0.5f;
        draw.shine = 40f;
        draw.metal = 0.6f;
    }

    /**
     * Four locks of fine bronze strands side by side (256 by 256; v runs root to tip), thick in the
     * middle of each and thinning to its edges, each strand ending somewhere in the last third.
     */
    static Bitmap texture() {
        int size = 256;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Random random = new Random(29);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int lock = 0; lock < 4; lock++) {
            float left = lock * 64f + 4f;
            float span = 56f;
            for (int j = 0; j < 34; j++) {
                float spread = random.nextFloat() + random.nextFloat() - 1f;
                float x = left + span * (0.5f + 0.5f * spread);
                float end = size * (0.66f + 0.34f * random.nextFloat());
                float thick = 1.3f + 1.4f * random.nextFloat();
                float wave = random.nextFloat() * 6.28f;
                float sway = 0.5f + 1.5f * random.nextFloat();
                // His bronze (build_archer2.py's): warm metal, some strands darker, some patina
                // green; shaded towards the root, as his baked body is in its hollows.
                float r;
                float g;
                float b;
                if (random.nextInt(5) == 0) {
                    r = 62f;
                    g = 70f;
                    b = 54f;
                } else {
                    float k = 0.5f + 0.35f * random.nextFloat();
                    r = 118f * k;
                    g = 82f * k;
                    b = 54f * k;
                }
                float lastX = x;
                for (float y = 6f * random.nextFloat(); y < end; y += 6f) {
                    float y2 = Math.min(end, y + 6f);
                    float x2 = x + sway * (float) Math.sin(y2 / 38f + wave);
                    float shade = 0.7f + 0.3f * Math.min(1f, y / 70f);
                    p.setColor(Color.rgb(Math.round(r * shade), Math.round(g * shade), Math.round(b * shade)));
                    p.setStrokeWidth(thick * Math.min(1f, (end - y) / 48f + 0.25f));
                    c.drawLine(lastX, y, x2, y2, p);
                    lastX = x2;
                }
            }
        }
        return bitmap;
    }

    // ---- His frames: as modelled, and as turned at a moment ----

    private final class Frame {
        final float[] waist;
        final float[] neck;
        final float waistCos;
        final float waistSin;
        final float headCos;
        final float headSin;

        /** turns: his waist's and his head's (null: as modelled). */
        Frame(float[][] turns) {
            waist = turns == null ? new float[] {0f, 1f, 0f, 0f} : turns[0];
            neck = turns == null ? new float[] {0f, 1f, 0f, 0f} : turns[1];
            waistCos = (float) Math.cos(waist[3]);
            waistSin = (float) Math.sin(waist[3]);
            headCos = (float) Math.cos(neck[3]);
            headSin = (float) Math.sin(neck[3]);
        }

        /** v (at o: a point, or a direction) as turned: by his head (if withHead), then his waist. */
        void toPosed(float[] v, int o, boolean point, boolean withHead) {
            if (withHead) rotate(v, o, neck, headCos, headSin, point ? neckPivot : null);
            rotate(v, o, waist, waistCos, waistSin, point ? waistPivot : null);
        }

        /** The point p back where it was modelled: his waist's turn undone, then his head's (if withHead). */
        void toModelled(float[] p, boolean withHead) {
            rotate(p, 0, waist, waistCos, -waistSin, waistPivot);
            if (withHead) rotate(p, 0, neck, headCos, -headSin, neckPivot);
        }
    }

    private static void rotate(float[] v, int o, float[] k, float c, float s, float[] pivot) {
        if (s == 0f && c == 1f) return;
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

    // ---- What his hair lies on ----

    /** Vertices of his body (as modelled) in cells CELL across, to find the nearest quickly. */
    private static final class Grid {
        final float[] points;
        final float[] normals;
        final float x0;
        final float y0;
        final float z0;
        final int nx;
        final int ny;
        final int nz;
        final int[] start;
        final int[] items;

        Grid(float[] rest, boolean[] chosen) {
            int count = 0;
            for (boolean c : chosen) if (c) count++;
            points = new float[count * 3];
            normals = new float[count * 3];
            float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
            float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
            for (int i = 0, j = 0; i < chosen.length; i++) {
                if (!chosen[i]) continue;
                for (int k = 0; k < 3; k++) {
                    points[j * 3 + k] = rest[i * 8 + k];
                    normals[j * 3 + k] = rest[i * 8 + 3 + k];
                    min[k] = Math.min(min[k], rest[i * 8 + k]);
                    max[k] = Math.max(max[k], rest[i * 8 + k]);
                }
                float[] n = {normals[j * 3], normals[j * 3 + 1], normals[j * 3 + 2]};
                normalize(n);
                System.arraycopy(n, 0, normals, j * 3, 3);
                j++;
            }
            if (count == 0) {
                min = new float[3];
                max = new float[3];
            }
            x0 = min[0] - CELL;
            y0 = min[1] - CELL;
            z0 = min[2] - CELL;
            nx = (int) ((max[0] - x0) / CELL) + 2;
            ny = (int) ((max[1] - y0) / CELL) + 2;
            nz = (int) ((max[2] - z0) / CELL) + 2;
            start = new int[nx * ny * nz + 1];
            int[] cellOf = new int[count];
            for (int j = 0; j < count; j++) {
                cellOf[j] = cell((int) ((points[j * 3] - x0) / CELL), (int) ((points[j * 3 + 1] - y0) / CELL), (int) ((points[j * 3 + 2] - z0) / CELL));
                start[cellOf[j] + 1]++;
            }
            for (int c = 0; c < nx * ny * nz; c++) start[c + 1] += start[c];
            items = new int[count];
            int[] fill = start.clone();
            for (int j = 0; j < count; j++) items[fill[cellOf[j]]++] = j;
        }

        private int cell(int ix, int iy, int iz) {
            return (iz * ny + iy) * nx + ix;
        }

        /** The nearest vertex to (x, y, z) among the 8 cells round it (at least half a cell off), or -1. */
        int nearest(float x, float y, float z) {
            float fx = (x - x0) / CELL;
            float fy = (y - y0) / CELL;
            float fz = (z - z0) / CELL;
            if (fx < 1f || fy < 1f || fz < 1f || fx > nx - 1 || fy > ny - 1 || fz > nz - 1) return -1;
            int ix = (int) fx;
            int iy = (int) fy;
            int iz = (int) fz;
            int sx = fx - ix < 0.5f ? ix - 1 : ix;
            int sy = fy - iy < 0.5f ? iy - 1 : iy;
            int sz = fz - iz < 0.5f ? iz - 1 : iz;
            int best = -1;
            float bestFar = CELL * CELL;
            for (int cz = sz; cz <= sz + 1; cz++) {
                for (int cy = sy; cy <= sy + 1; cy++) {
                    for (int cx = sx; cx <= sx + 1; cx++) {
                        int c = cell(cx, cy, cz);
                        for (int m = start[c]; m < start[c + 1]; m++) {
                            int j = items[m];
                            float dx = x - points[j * 3];
                            float dy = y - points[j * 3 + 1];
                            float dz = z - points[j * 3 + 2];
                            float far = dx * dx + dy * dy + dz * dz;
                            if (far < bestFar) {
                                bestFar = far;
                                best = j;
                            }
                        }
                    }
                }
            }
            return best;
        }
    }

    // ---- Small sums ----

    /** The sphere best through count points (centre into centre); returns its radius. */
    private static float fitSphere(float[] p, int count, float[] centre) {
        // Least squares: 2 c . p + (r^2 - |c|^2) = |p|^2, by the normal equations.
        double[][] a = new double[4][5];
        for (int i = 0; i < count; i++) {
            double[] row = {2 * p[i * 3], 2 * p[i * 3 + 1], 2 * p[i * 3 + 2], 1};
            double rhs = p[i * 3] * p[i * 3] + p[i * 3 + 1] * p[i * 3 + 1] + p[i * 3 + 2] * p[i * 3 + 2];
            for (int r = 0; r < 4; r++) {
                for (int k = 0; k < 4; k++) a[r][k] += row[r] * row[k];
                a[r][4] += row[r] * rhs;
            }
        }
        for (int col = 0; col < 4; col++) {
            int pivot = col;
            for (int r = col + 1; r < 4; r++) if (Math.abs(a[r][col]) > Math.abs(a[pivot][col])) pivot = r;
            double[] swap = a[col];
            a[col] = a[pivot];
            a[pivot] = swap;
            for (int r = 0; r < 4; r++) {
                if (r == col || a[col][col] == 0) continue;
                double f = a[r][col] / a[col][col];
                for (int k = col; k < 5; k++) a[r][k] -= f * a[col][k];
            }
        }
        double[] c = new double[4];
        for (int r = 0; r < 4; r++) c[r] = a[r][r] == 0 ? 0 : a[r][4] / a[r][r];
        centre[0] = (float) c[0];
        centre[1] = (float) c[1];
        centre[2] = (float) c[2];
        return (float) Math.sqrt(Math.max(0, c[3] + c[0] * c[0] + c[1] * c[1] + c[2] * c[2]));
    }

    private static float normalize(float[] v) {
        float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l > 1e-9f) {
            v[0] /= l;
            v[1] /= l;
            v[2] /= l;
        }
        return l;
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float square(float t) {
        return t * t;
    }
}
