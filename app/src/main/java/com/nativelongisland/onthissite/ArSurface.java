package com.nativelongisland.onthissite;

/**
 * The flat surface a sticker lies on, read from a whole patch of the camera's depth and held
 * steady from picture to picture. ARCore gives a surface's tilt from a few depth readings round
 * one point; on a plain sign or wall those are a guess that changes every picture, so a sticker
 * being placed spun, lay down flat and jumped nearer (Jeremy's video, 2026-12-23: "placing flat
 * stickers on flat surfaces in AR is glitching badly"). Pure maths, checked by VerifyArSurface.
 *
 * A plane is kept as m, where the inverse distance (1/metres) along a unit way w from the place
 * the depth was taken is m·w: a straight line fit, and in it the depth's own error is even
 * (it grows with the square of the distance).
 */
final class ArSurface {
    private ArSurface() {}

    // Depth readings a side of the patch looked at.
    static final int SIDE = 15;
    static final int COUNT = SIDE * SIDE;
    // A reading is on a plane within this (1/m): 3 cm at 1 m, 12 cm at 2 m, 27 cm at 3 m.
    private static final float ON = 0.03f;
    // In a look over most of the view, where patches of the depth stand off the wall by more.
    private static final float ON_WIDE = 0.07f;
    // Too little of the patch agrees on anything below this share.
    private static final float LEAST_SHARE = 0.3f;

    enum Kind { WALL, LEVEL, TILTED, FACING }

    /** What a patch of depth shows: the surface's normal (toward the visitor), a point on it, and what it is. */
    static final class Look {
        Kind kind;
        float[] normal;
        float[] point;
        // How much of the patch agrees with a wall, a level surface and one tilted any way (0 to 1).
        float wall;
        float level;
        float tilted;
    }

    /**
     * Reads a patch: ways are unit directions from `from` (three floats a reading, SIDE rows of
     * SIDE), aways the distances along them (NaN where there is none), way the crosshair's own
     * direction. What stands up straight or lies level is taken over a tilt the depth shows only
     * a little better, since nearly every sign, wall, floor and table is one or the other; a
     * level surface up in the air needs clearer signs than ground. floor: the height of the
     * ground, if known (else NaN). Null with too few readings.
     */
    static Look read(float[] from, float[] ways, float[] aways, float[] way, float floor) {
        return read(from, ways, aways, way, floor, false);
    }

    /** The same, or over most of the view (wide), where every part counts more alike. */
    static Look read(float[] from, float[] ways, float[] aways, float[] way, float floor, boolean wide) {
        float on = wide ? ON_WIDE : ON;
        float falls = wide ? 0.8f : 0.5f;
        float[] inverse = new float[COUNT];
        float[] weight = new float[COUNT];
        float all = 0f;
        float seen = 0f;
        for (int i = 0; i < COUNT; i++) {
            float u = (i % SIDE) * 2f / (SIDE - 1) - 1f;
            float v = (i / SIDE) * 2f / (SIDE - 1) - 1f;
            float w = (float) Math.exp(-(u * u + v * v) / (2f * falls * falls));
            all += w;
            if (Float.isNaN(aways[i]) || aways[i] < 0.25f) continue;
            inverse[i] = 1f / aways[i];
            weight[i] = w;
            seen += w;
        }
        if (seen < 0.25f * all) return null;
        float centre = middle(inverse, weight);
        if (Float.isNaN(centre)) return null;
        float[] wall = best(ways, inverse, weight, seen, way, centre, Kind.WALL, on);
        float[] level = best(ways, inverse, weight, seen, way, centre, Kind.LEVEL, on);
        float[] tilted = best(ways, inverse, weight, seen, way, centre, Kind.TILTED, on);
        Look look = new Look();
        look.wall = wall[3];
        look.level = level[3];
        look.tilted = tilted[3];
        float height = from[1] + way[1] / centre;
        boolean ground = Float.isNaN(floor) ? way[1] / centre < -1f : height < floor + 0.25f;
        float forWall = look.wall;
        float forLevel = look.level * (ground ? 1f : 0.8f);
        // Half the patch on a wall is a wall: a true slope leaves far less of it there.
        float forTilted = look.tilted * (Math.max(look.wall, look.level) > 0.5f ? 0.55f : 0.72f);
        float[] m;
        if (Math.max(forWall, Math.max(forLevel, forTilted)) < LEAST_SHARE * 0.72f) {
            look.kind = Kind.FACING;
            look.normal = facing(way);
            m = null;
        } else if (forWall >= forLevel && forWall >= forTilted) {
            look.kind = Kind.WALL;
            m = wall;
        } else if (forLevel >= forTilted) {
            look.kind = Kind.LEVEL;
            m = level;
        } else {
            look.kind = Kind.TILTED;
            m = tilted;
        }
        float inverseAway = centre;
        if (m != null) {
            float size = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
            look.normal = new float[] {-m[0] / size, -m[1] / size, -m[2] / size};
            inverseAway = m[0] * way[0] + m[1] * way[1] + m[2] * way[2];
            if (look.kind == Kind.TILTED) {
                // Nearly upright is upright, nearly level is level.
                if (Math.abs(look.normal[1]) < 0.26f) look.normal = unit(look.normal[0], 0f, look.normal[2]);
                else if (Math.abs(look.normal[1]) > 0.985f) look.normal = new float[] {0f, Math.signum(look.normal[1]), 0f};
            }
        }
        look.point = new float[] {from[0] + way[0] / inverseAway, from[1] + way[1] / inverseAway, from[2] + way[2] / inverseAway};
        return look;
    }

    // How well a surface's tilt is known: it is taken to face the visitor; the smoothed depth shows
    // it; solid points measured on it show it; ARCore has detected it as a plane.
    static final int GUESSED = 0;
    static final int SHOWN = 1;
    static final int MEASURED = 2;
    static final int DETECTED = 3;

    /**
     * A wall's own slant, from a close look and one over most of the view. On a wall with little to
     * see on it ARCore's smoothed depth comes in patches square to the camera, so close up every
     * wall seems to face the visitor (Jeremy, 2026-12-23: "on some surface it just stays pointed too
     * directly back at the user ... instead of following the surface of wall"); over a wide part the
     * slant shows. Where the surface is, and what it is when it is no wall, is the close look's to say.
     */
    static Look join(Look close, Look wide, float[] eye) {
        if (close == null) return wide != null && wide.kind == Kind.WALL && wide.wall >= 0.5f ? wide : null;
        if (wide == null || wide.kind != Kind.WALL || wide.wall < 0.45f || close.kind != Kind.WALL && close.kind != Kind.FACING) return close;
        if (Math.abs(1f / away(close, eye) - 1f / away(wide, eye)) > 0.06f) return close;
        Look look = new Look();
        look.kind = Kind.WALL;
        look.normal = wide.normal;
        look.point = close.point;
        look.wall = wide.wall;
        look.level = close.level;
        look.tilted = close.tilted;
        return look;
    }

    private static float away(Look look, float[] eye) {
        return Math.max(0.1f, (float) Math.sqrt((look.point[0] - eye[0]) * (look.point[0] - eye[0])
            + (look.point[1] - eye[1]) * (look.point[1] - eye[1]) + (look.point[2] - eye[2]) * (look.point[2] - eye[2])));
    }

    /**
     * The upright plane that points measured in the world lie on, near where the depth says the
     * crosshair meets something: ARCore's feature points and its confident depth readings, a few
     * centimetres true, unlike the smoothed depth. points: x, y, z and how far each is to be
     * trusted (0 to 1). Gives the wall's normal (toward the visitor) and a point where the line
     * from eye along way meets it, six floats, or null unless enough points, spread along it,
     * agree well enough to tell its slant.
     */
    static float[] wall(float[] points, int count, float[] eye, float[] way, float away) {
        float flat = (float) Math.hypot(way[0], way[2]);
        if (flat < 0.3f || Float.isNaN(away)) return null;
        float atX = eye[0] + way[0] * away;
        float atZ = eye[2] + way[2] * away;
        float near = 0.02f + 0.01f * away * away;
        float slack = 0.06f + 0.03f * away * away;
        float reach = Math.max(0.5f, 0.45f * away);
        float[] weight = new float[count];
        int[] kept = new int[count];
        int some = 0;
        float all = 0f;
        for (int i = 0; i < count; i++) {
            float dx = points[4 * i] - atX;
            float dz = points[4 * i + 2] - atZ;
            float off = (dx * dx + dz * dz) / (2f * reach * reach);
            if (off > 4f || points[4 * i + 3] <= 0f) continue;
            weight[i] = points[4 * i + 3] * (float) Math.exp(-off);
            all += weight[i];
            kept[some++] = i;
        }
        if (some < 8) return null;
        float bestScore = 0f;
        float[] best = null;
        int seed = 20261223;
        for (int t = 0; t < 160; t++) {
            seed = seed * 1103515245 + 12345;
            int a = kept[((seed >>> 8) & 0x7fffff) % some];
            seed = seed * 1103515245 + 12345;
            int b = kept[((seed >>> 8) & 0x7fffff) % some];
            float dx = points[4 * b] - points[4 * a];
            float dz = points[4 * b + 2] - points[4 * a + 2];
            float apart = (float) Math.hypot(dx, dz);
            if (apart < 0.12f) continue;
            float[] line = {dz / apart, -dx / apart, 0f};
            line[2] = line[0] * points[4 * a] + line[1] * points[4 * a + 2];
            float score = agree(line, points, weight, kept, some, near, eye, way, away, slack);
            if (score > bestScore) {
                bestScore = score;
                best = line;
            }
        }
        for (int round = 0; round < 3 && best != null; round++) {
            float[] line = straighten(best, points, weight, kept, some, near);
            if (line == null) break;
            float score = agree(line, points, weight, kept, some, near, eye, way, away, slack);
            if (score < bestScore) break;
            bestScore = score;
            best = line;
        }
        if (best == null || bestScore < 0.35f * all) return null;
        // How well the points tell the slant: how many lie on it, how far along it they reach.
        float on = 0f;
        float middle = 0f;
        float square = 0f;
        float stray = 0f;
        int lie = 0;
        for (int k = 0; k < some; k++) {
            int i = kept[k];
            float off = best[0] * points[4 * i] + best[1] * points[4 * i + 2] - best[2];
            if (Math.abs(off) > near) continue;
            float along = -best[1] * points[4 * i] + best[0] * points[4 * i + 2];
            on += weight[i];
            middle += weight[i] * along;
            square += weight[i] * along * along;
            stray += weight[i] * off * off;
            lie++;
        }
        middle /= on;
        float spread = (float) Math.sqrt(Math.max(0f, square / on - middle * middle));
        float unsure = (float) Math.sqrt(stray / on + 1e-5f) / (Math.max(1e-3f, spread) * (float) Math.sqrt(Math.min(lie, 25)));
        if (lie < 8 || spread < 0.1f || unsure > 0.09f) return null;
        float lean = best[0] * way[0] + best[1] * way[2];
        float meets = (best[2] - best[0] * eye[0] - best[1] * eye[2]) / lean;
        float sign = lean > 0f ? -1f : 1f;
        return new float[] {sign * best[0], 0f, sign * best[1], eye[0] + way[0] * meets, eye[1] + way[1] * meets, eye[2] + way[2] * meets};
    }

    private static float agree(float[] line, float[] points, float[] weight, int[] kept, int some, float near, float[] eye, float[] way, float away, float slack) {
        float lean = line[0] * way[0] + line[1] * way[2];
        if (Math.abs(lean) < 0.17f) return 0f;
        float meets = (line[2] - line[0] * eye[0] - line[1] * eye[2]) / lean;
        if (Math.abs(meets - away) > slack) return 0f;
        // The nearer to where the depth says it is, the better: not the wall behind a sign.
        float far = (meets - away) / slack;
        float score = 0f;
        for (int k = 0; k < some; k++) {
            int i = kept[k];
            float off = (line[0] * points[4 * i] + line[1] * points[4 * i + 2] - line[2]) / near;
            if (off < 1f && off > -1f) score += weight[i] * (1f - off * off);
        }
        return score * (1f - 0.7f * far * far);
    }

    /** The line (seen from above) best through the points near this one. */
    private static float[] straighten(float[] line, float[] points, float[] weight, int[] kept, int some, float near) {
        double all = 0;
        double mx = 0;
        double mz = 0;
        for (int pass = 0; pass < 2; pass++) {
            double xx = 0;
            double xz = 0;
            double zz = 0;
            for (int k = 0; k < some; k++) {
                int i = kept[k];
                double off = (line[0] * points[4 * i] + line[1] * points[4 * i + 2] - line[2]) / (1.5 * near);
                if (off >= 1 || off <= -1) continue;
                double w = weight[i] * (1 - off * off);
                if (pass == 0) {
                    all += w;
                    mx += w * points[4 * i];
                    mz += w * points[4 * i + 2];
                } else {
                    double x = points[4 * i] - mx;
                    double z = points[4 * i + 2] - mz;
                    xx += w * x * x;
                    xz += w * x * z;
                    zz += w * z * z;
                }
            }
            if (all < 1e-6) return null;
            if (pass == 0) {
                mx /= all;
                mz /= all;
                continue;
            }
            // Across the way they spread most.
            double turn = 0.5 * Math.atan2(2 * xz, xx - zz);
            float[] better = {(float) -Math.sin(turn), (float) Math.cos(turn), 0f};
            better[2] = (float) (better[0] * mx + better[1] * mz);
            return better;
        }
        return null;
    }

    /** With nothing to tell the tilt by: upright facing the visitor, or level when looking well down. */
    static float[] facing(float[] way) {
        if (way[1] < -0.72f) return new float[] {0f, 1f, 0f};
        float[] back = unit(-way[0], 0f, -way[2]);
        return Float.isNaN(back[0]) ? new float[] {0f, 1f, 0f} : back;
    }

    /** The middle one of the readings nearest the crosshair. */
    private static float middle(float[] inverse, float[] weight) {
        for (int reach = 1; reach <= SIDE / 2; reach++) {
            float[] near = new float[(2 * reach + 1) * (2 * reach + 1)];
            int count = 0;
            for (int row = SIDE / 2 - reach; row <= SIDE / 2 + reach; row++) {
                for (int column = SIDE / 2 - reach; column <= SIDE / 2 + reach; column++) {
                    int i = row * SIDE + column;
                    if (weight[i] > 0f) near[count++] = inverse[i];
                }
            }
            if (count >= 5) {
                java.util.Arrays.sort(near, 0, count);
                return near[count / 2];
            }
        }
        return Float.NaN;
    }

    /** The plane of this kind the most readings agree on: m and its share (0 with none through the crosshair). */
    private static float[] best(float[] ways, float[] inverse, float[] weight, float seen, float[] way, float centre, Kind kind, float on) {
        float[] best = {0f, 0f, 0f, 0f};
        int tries = kind == Kind.LEVEL ? 24 : kind == Kind.WALL ? 40 : 90;
        // The same tries every time, so the same depth always gives the same answer.
        int seed = 20261223;
        for (int t = 0; t < tries; t++) {
            int[] at = new int[3];
            for (int k = 0; k < 3; k++) {
                seed = seed * 1103515245 + 12345;
                at[k] = ((seed >>> 8) & 0x7fffff) % COUNT;
            }
            float[] m = through(ways, inverse, weight, at, kind);
            if (m != null) keep(best, m, ways, inverse, weight, seen, way, centre, on);
        }
        float[] m = {best[0], best[1], best[2]};
        for (int round = 0; round < 4 && best[3] > 0f; round++) {
            m = settle(m, ways, inverse, weight, kind, way, on);
            if (m == null) break;
            keep(best, m, ways, inverse, weight, seen, way, centre, on);
        }
        return best;
    }

    private static void keep(float[] best, float[] m, float[] ways, float[] inverse, float[] weight, float seen, float[] way, float centre, float on) {
        float ahead = m[0] * way[0] + m[1] * way[1] + m[2] * way[2];
        if (ahead < 0.05f || Math.abs(ahead - centre) > 2f * on) return;
        // Never one seen almost edge on.
        float size = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
        if (ahead < 0.1f * size) return;
        float agree = 0f;
        for (int i = 0; i < COUNT; i++) {
            if (weight[i] == 0f) continue;
            float off = (m[0] * ways[i * 3] + m[1] * ways[i * 3 + 1] + m[2] * ways[i * 3 + 2] - inverse[i]) / on;
            if (off < 1f && off > -1f) agree += weight[i] * (1f - off * off);
        }
        agree /= seen;
        if (agree > best[3]) {
            best[0] = m[0];
            best[1] = m[1];
            best[2] = m[2];
            best[3] = agree;
        }
    }

    /** The plane through one, two or three readings: level, a wall, or tilted any way. */
    private static float[] through(float[] ways, float[] inverse, float[] weight, int[] at, Kind kind) {
        int a = at[0] * 3;
        if (weight[at[0]] == 0f) return null;
        if (kind == Kind.LEVEL) {
            return Math.abs(ways[a + 1]) < 0.02f ? null : new float[] {0f, inverse[at[0]] / ways[a + 1], 0f};
        }
        int b = at[1] * 3;
        if (weight[at[1]] == 0f) return null;
        if (kind == Kind.WALL) {
            float across = ways[a] * ways[b + 2] - ways[a + 2] * ways[b];
            if (Math.abs(across) < 0.02f) return null;
            return new float[] {(inverse[at[0]] * ways[b + 2] - inverse[at[1]] * ways[a + 2]) / across, 0f,
                (inverse[at[1]] * ways[a] - inverse[at[0]] * ways[b]) / across};
        }
        int c = at[2] * 3;
        if (weight[at[2]] == 0f) return null;
        return solve(new double[][] {
            {ways[a], ways[a + 1], ways[a + 2], inverse[at[0]]},
            {ways[b], ways[b + 1], ways[b + 2], inverse[at[1]]},
            {ways[c], ways[c + 1], ways[c + 2], inverse[at[2]]}}, 5e-4);
    }

    // How strongly a wall is taken to face the visitor where the depth hardly tells which way it turns.
    private static final double FACES = 0.0006;

    /** The plane best through all the readings near m, those nearest it counting most. */
    private static float[] settle(float[] m, float[] ways, float[] inverse, float[] weight, Kind kind, float[] way, float on) {
        double[][] sums = new double[3][4];
        double counted = 0;
        for (int i = 0; i < COUNT; i++) {
            if (weight[i] == 0f) continue;
            float x = ways[i * 3];
            float y = ways[i * 3 + 1];
            float z = ways[i * 3 + 2];
            float off = (m[0] * x + m[1] * y + m[2] * z - inverse[i]) / (1.5f * on);
            if (off >= 1f || off <= -1f) continue;
            double w = weight[i] * (1f - off * off);
            counted += w;
            double[] row = {x, y, z, inverse[i]};
            for (int j = 0; j < 3; j++) for (int k = 0; k < 4; k++) sums[j][k] += w * row[j] * row[k];
        }
        if (kind == Kind.LEVEL) return sums[1][1] < 1e-6 ? null : new float[] {0f, (float) (sums[1][3] / sums[1][1]), 0f};
        if (kind == Kind.WALL) {
            double flat = Math.max(1e-6, way[0] * way[0] + way[2] * way[2]);
            double faces = FACES * counted / flat;
            sums[0][0] += faces * way[2] * way[2];
            sums[2][2] += faces * way[0] * way[0];
            sums[0][2] -= faces * way[0] * way[2];
            sums[2][0] -= faces * way[0] * way[2];
            double across = sums[0][0] * sums[2][2] - sums[0][2] * sums[2][0];
            if (Math.abs(across) < 1e-9) return null;
            return new float[] {(float) ((sums[0][3] * sums[2][2] - sums[2][3] * sums[0][2]) / across), 0f,
                (float) ((sums[2][3] * sums[0][0] - sums[0][3] * sums[2][0]) / across)};
        }
        return solve(sums, 1e-12);
    }

    /** Three equations in three unknowns, or null when they don't pin them down. */
    private static float[] solve(double[][] r, double least) {
        double whole = det(r, 0, 1, 2);
        if (Math.abs(whole) < least) return null;
        return new float[] {(float) (det(r, 3, 1, 2) / whole), (float) (det(r, 0, 3, 2) / whole), (float) (det(r, 0, 1, 3) / whole)};
    }

    private static double det(double[][] r, int a, int b, int c) {
        return r[0][a] * (r[1][b] * r[2][c] - r[1][c] * r[2][b])
            - r[0][b] * (r[1][a] * r[2][c] - r[1][c] * r[2][a])
            + r[0][c] * (r[1][a] * r[2][b] - r[1][b] * r[2][a]);
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float[] unit(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-6f ? new float[] {Float.NaN, Float.NaN, Float.NaN} : new float[] {x / length, y / length, z / length};
    }

    /** Turned part of the way (share, 0 to 1) from one turn to another, the short way round. */
    static float[] turnBetween(float[] a, float[] b, float share) {
        float same = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
        float sign = same < 0f ? -1f : 1f;
        same = Math.min(1f, Math.abs(same));
        double angle = Math.acos(same);
        float forA = 1f - share;
        float forB = share;
        if (angle > 1e-3) {
            forA = (float) (Math.sin((1f - share) * angle) / Math.sin(angle));
            forB = (float) (Math.sin(share * angle) / Math.sin(angle));
        }
        float[] turn = new float[4];
        float size = 0f;
        for (int i = 0; i < 4; i++) {
            turn[i] = forA * a[i] + forB * sign * b[i];
            size += turn[i] * turn[i];
        }
        size = (float) Math.sqrt(size);
        for (int i = 0; i < 4; i++) turn[i] /= size;
        return turn;
    }

    /**
     * The surface under the crosshair from look to look. It is held in the world, so the sticker
     * glides over it as the phone moves; looks that agree refine it, one or two that don't are let
     * go, and only several in a row that agree with each other put another surface in its place.
     */
    static final class Steady {
        // Looks agree when their planes meet the crosshair's line this near each other (1/m) and
        // face within this of each other (cosine of 25 degrees).
        private static final float SAME_AWAY = 0.05f;
        private static final float SAME_WAY = 0.906f;
        // Two uprights at one place this near each other (50 degrees) are one wall, seen poorly.
        private static final float SAME_WALL = 0.64f;
        // A wall known better than a look that turns it by less than this (80 degrees) keeps its slant.
        private static final float SAME_UPRIGHT = 0.17f;
        // How much one look counts at least, once there have been many.
        private static final float LEAST = 0.03f;
        // A slant measured is trusted over what the smoothed depth shows for this long after it was last measured.
        private static final long TRUSTED_MS = 2500;
        // With no look at all for this long, or for this long nothing where the crosshair points.
        private static final long HELD_MS = 900;
        // How soon the drawn sticker eases onto a changed surface.
        private static final float EASE_MS = 130f;
        // The most it turns (radians a millisecond): over from a wall to the ground in under half a second.
        private static final float TURNS = 0.0036f;

        private float[] normal;
        private float offset;
        private int looks;
        private int trust;
        private long trustedAt;
        private long seenAt;
        private float[] otherNormal;
        private float otherOffset;
        private int otherLooks;
        private int otherTrust;
        private long otherSince;
        // What is drawn: its turn, and how far (a ratio, as a logarithm) it still is from where it belongs.
        private float[] turn;
        private float lag;
        private float drawnAway = Float.NaN;
        private long drawnAt;
        private boolean changed;

        void clear() {
            normal = null;
            otherNormal = null;
            looks = 0;
            otherLooks = 0;
            turn = null;
            lag = 0f;
            drawnAway = Float.NaN;
        }

        /** How many looks agree on the surface held (0 with none). */
        int looks() {
            return normal == null ? 0 : looks;
        }

        float[] normal() {
            return normal;
        }

        /** Whether the surface held is a plane ARCore has detected. */
        boolean sure() {
            return normal != null && trust == DETECTED;
        }

        /** How well its tilt is known (GUESSED to DETECTED). */
        int trust() {
            return normal == null ? GUESSED : trust;
        }

        /** How far away it was last drawn (metres), or a usual arm's reach and a half. */
        float lastAway() {
            return Float.isNaN(drawnAway) ? 1.5f : drawnAway;
        }

        /**
         * One look at what is under the crosshair (the line from eye along way): the surface's
         * normal, a point on it, and how well its tilt is known (GUESSED to DETECTED). What is known
         * better decides a wall's slant; poorer looks only say that it is still there.
         */
        void look(float[] found, float[] point, int known, float[] eye, float[] way, long now) {
            float[] facing = dot(found, way) > 0f ? new float[] {-found[0], -found[1], -found[2]} : found;
            float at = dot(facing, point);
            float away = along(facing, at, eye, way);
            if (Float.isNaN(away)) return;
            if (normal == null) {
                normal = facing.clone();
                offset = at;
                looks = 1;
                trust = known;
                trustedAt = now;
                seenAt = now;
                return;
            }
            float held = along(normal, offset, eye, way);
            boolean near = !Float.isNaN(held) && Math.abs(1f / away - 1f / held) < SAME_AWAY;
            float same = dot(facing, normal);
            boolean upright = Math.abs(facing[1]) < 0.02f && Math.abs(normal[1]) < 0.02f;
            int believed = trust == MEASURED && now - trustedAt > TRUSTED_MS ? SHOWN : trust;
            if (near && upright && known < believed && same > SAME_UPRIGHT) {
                looks++;
                seenAt = now;
                if (otherNormal != null && --otherLooks <= 0) otherNormal = null;
                return;
            }
            boolean merges = upright && known <= SHOWN && believed <= SHOWN && known >= believed;
            if (near && same > (merges ? SAME_WALL : SAME_WAY)) {
                looks++;
                seenAt = now;
                if (known > believed) {
                    // Better known now: what was guessed before counts for little.
                    trust = known;
                    trustedAt = now;
                    looks = known == DETECTED ? Math.max(looks, 4) : 2;
                    move(facing, at, eye, way, known == DETECTED ? 1f : 0.5f);
                } else if (known == believed) {
                    trust = known;
                    trustedAt = now;
                    move(facing, at, eye, way, known == DETECTED ? 0.3f : Math.max(LEAST, 1f / looks));
                }
                if (otherNormal != null && --otherLooks <= 0) otherNormal = null;
                return;
            }
            // Something else: another surface, or a bad look.
            if (otherNormal != null) {
                float other = along(otherNormal, otherOffset, eye, way);
                if (!Float.isNaN(other) && Math.abs(1f / away - 1f / other) < SAME_AWAY && dot(facing, otherNormal) > SAME_WAY) {
                    otherLooks++;
                    otherTrust = Math.max(otherTrust, known);
                    float share = 1f / Math.min(otherLooks, 8);
                    float[] mixed = unit(otherNormal[0] + (facing[0] - otherNormal[0]) * share,
                        otherNormal[1] + (facing[1] - otherNormal[1]) * share, otherNormal[2] + (facing[2] - otherNormal[2]) * share);
                    float mixedAway = 1f / (1f / other + (1f / away - 1f / other) * share);
                    otherNormal = mixed;
                    otherOffset = dot(mixed, reach(eye, way, mixedAway));
                } else if (known > otherTrust || (otherLooks -= 2) <= 0) {
                    otherNormal = null;
                }
            }
            if (otherNormal == null) {
                otherNormal = facing.clone();
                otherOffset = at;
                otherLooks = 1;
                otherTrust = known;
                otherSince = now;
            }
            // The same place seen at another tilt needs more looks than another place; a surface
            // seen only once or twice gives way sooner, one better known sooner, a detected one later.
            int needed = otherTrust == DETECTED ? 2 : Math.min(near ? 14 : 5, 2 + looks);
            long wait = otherTrust == DETECTED ? 50 : Math.min(near ? 450 : 130, 40L * looks);
            if (near && otherTrust > believed && otherTrust == MEASURED) {
                needed = Math.min(needed, 4);
                wait = Math.min(wait, 130);
            } else if (near && believed == DETECTED && otherTrust < DETECTED) {
                needed = 20;
                wait = 700;
            }
            if (otherLooks < needed || now - otherSince < wait) return;
            normal = otherNormal;
            offset = otherOffset;
            looks = otherLooks;
            trust = otherTrust;
            trustedAt = now;
            seenAt = now;
            otherNormal = null;
            otherLooks = 0;
            changed = true;
        }

        private void move(float[] toward, float at, float[] eye, float[] way, float share) {
            float held = along(normal, offset, eye, way);
            float away = along(toward, at, eye, way);
            float[] mixed = unit(normal[0] + (toward[0] - normal[0]) * share,
                normal[1] + (toward[1] - normal[1]) * share, normal[2] + (toward[2] - normal[2]) * share);
            normal = mixed;
            offset = dot(mixed, reach(eye, way, 1f / (1f / held + (1f / away - 1f / held) * share)));
        }

        /** Where the crosshair's line meets the surface held, and its normal there; null when there is none to show. */
        float[] meets(float[] eye, float[] way, long now) {
            if (normal == null || looks < 2) return null;
            if (now - seenAt > HELD_MS && otherNormal == null || now - seenAt > 2 * HELD_MS) {
                clear();
                return null;
            }
            float away = along(normal, offset, eye, way);
            return Float.isNaN(away) || away > 12f ? null : reach(eye, way, away);
        }

        /** The turn a thing lying there is drawn at now, eased onto `belongs`. */
        float[] turn(float[] belongs, long now) {
            float share = turn == null || now - drawnAt > 400 ? 1f : 1f - (float) Math.exp(-(now - drawnAt) / EASE_MS);
            if (turn != null && share < 1f) {
                float same = Math.abs(turn[0] * belongs[0] + turn[1] * belongs[1] + turn[2] * belongs[2] + turn[3] * belongs[3]);
                double left = 2 * Math.acos(Math.min(1f, same));
                if (left > 1e-3) share = Math.min(share, (float) (TURNS * (now - drawnAt) / left));
            }
            turn = turn == null ? belongs.clone() : turnBetween(turn, belongs, share);
            return turn;
        }

        /**
         * How far along the crosshair's line it is drawn now: where the surface is, eased there
         * when the surface held has changed, and with no lag as the phone moves over the same one.
         * Call after turn(), once a picture.
         */
        float away(float[] eye, float[] at, float[] way, long now) {
            float[] to = {at[0] - eye[0], at[1] - eye[1], at[2] - eye[2]};
            float away = dot(to, way);
            if (changed && !Float.isNaN(drawnAway) && now - drawnAt <= 400) lag = (float) Math.log(drawnAway / away);
            else lag *= (float) Math.exp(-Math.min(400, now - drawnAt) / EASE_MS);
            if (now - drawnAt > 400) lag = 0f;
            changed = false;
            drawnAt = now;
            drawnAway = away * (float) Math.exp(lag);
            return drawnAway;
        }

        private static float along(float[] normal, float offset, float[] eye, float[] way) {
            float lean = dot(normal, way);
            if (lean > -0.05f) return Float.NaN;
            float away = (offset - dot(normal, eye)) / lean;
            return away < 0.2f ? Float.NaN : away;
        }

        private static float[] reach(float[] eye, float[] way, float away) {
            return new float[] {eye[0] + way[0] * away, eye[1] + way[1] * away, eye[2] + way[2] * away};
        }
    }
}
