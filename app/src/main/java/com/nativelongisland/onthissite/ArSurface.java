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
        float[] inverse = new float[COUNT];
        float[] weight = new float[COUNT];
        float all = 0f;
        float seen = 0f;
        for (int i = 0; i < COUNT; i++) {
            float u = (i % SIDE) * 2f / (SIDE - 1) - 1f;
            float v = (i / SIDE) * 2f / (SIDE - 1) - 1f;
            float w = (float) Math.exp(-(u * u + v * v) / (2f * 0.5f * 0.5f));
            all += w;
            if (Float.isNaN(aways[i]) || aways[i] < 0.25f) continue;
            inverse[i] = 1f / aways[i];
            weight[i] = w;
            seen += w;
        }
        if (seen < 0.25f * all) return null;
        float centre = middle(inverse, weight);
        if (Float.isNaN(centre)) return null;
        float[] wall = best(ways, inverse, weight, seen, way, centre, Kind.WALL);
        float[] level = best(ways, inverse, weight, seen, way, centre, Kind.LEVEL);
        float[] tilted = best(ways, inverse, weight, seen, way, centre, Kind.TILTED);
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
    private static float[] best(float[] ways, float[] inverse, float[] weight, float seen, float[] way, float centre, Kind kind) {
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
            if (m != null) keep(best, m, ways, inverse, weight, seen, way, centre);
        }
        float[] m = {best[0], best[1], best[2]};
        for (int round = 0; round < 4 && best[3] > 0f; round++) {
            m = settle(m, ways, inverse, weight, kind, way);
            if (m == null) break;
            keep(best, m, ways, inverse, weight, seen, way, centre);
        }
        return best;
    }

    private static void keep(float[] best, float[] m, float[] ways, float[] inverse, float[] weight, float seen, float[] way, float centre) {
        float ahead = m[0] * way[0] + m[1] * way[1] + m[2] * way[2];
        if (ahead < 0.05f || Math.abs(ahead - centre) > 2f * ON) return;
        // Never one seen almost edge on.
        float size = (float) Math.sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2]);
        if (ahead < 0.1f * size) return;
        float agree = 0f;
        for (int i = 0; i < COUNT; i++) {
            if (weight[i] == 0f) continue;
            float off = (m[0] * ways[i * 3] + m[1] * ways[i * 3 + 1] + m[2] * ways[i * 3 + 2] - inverse[i]) / ON;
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
    private static float[] settle(float[] m, float[] ways, float[] inverse, float[] weight, Kind kind, float[] way) {
        double[][] sums = new double[3][4];
        double counted = 0;
        for (int i = 0; i < COUNT; i++) {
            if (weight[i] == 0f) continue;
            float x = ways[i * 3];
            float y = ways[i * 3 + 1];
            float z = ways[i * 3 + 2];
            float off = (m[0] * x + m[1] * y + m[2] * z - inverse[i]) / (1.5f * ON);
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
        // How much one look counts at least, once there have been many.
        private static final float LEAST = 0.03f;
        // With no look at all for this long, or for this long nothing where the crosshair points.
        private static final long HELD_MS = 900;
        // How soon the drawn sticker eases onto a changed surface.
        private static final float EASE_MS = 130f;
        // The most it turns (radians a millisecond): over from a wall to the ground in under half a second.
        private static final float TURNS = 0.0036f;

        private float[] normal;
        private float offset;
        private int looks;
        private boolean sure;
        private long seenAt;
        private float[] otherNormal;
        private float otherOffset;
        private int otherLooks;
        private boolean otherSure;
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
            return normal != null && sure;
        }

        /** How far away it was last drawn (metres), or a usual arm's reach and a half. */
        float lastAway() {
            return Float.isNaN(drawnAway) ? 1.5f : drawnAway;
        }

        /**
         * One look at what is under the crosshair (the line from eye along way): the surface's
         * normal, a point on it, and whether it is a plane ARCore has detected (sure).
         */
        void look(float[] found, float[] point, boolean surely, float[] eye, float[] way, long now) {
            float[] facing = dot(found, way) > 0f ? new float[] {-found[0], -found[1], -found[2]} : found;
            float at = dot(facing, point);
            float away = along(facing, at, eye, way);
            if (Float.isNaN(away)) return;
            if (normal == null) {
                normal = facing.clone();
                offset = at;
                looks = 1;
                sure = surely;
                seenAt = now;
                return;
            }
            float held = along(normal, offset, eye, way);
            boolean near = !Float.isNaN(held) && Math.abs(1f / away - 1f / held) < SAME_AWAY;
            boolean upright = Math.abs(facing[1]) < 0.02f && Math.abs(normal[1]) < 0.02f;
            if (near && dot(facing, normal) > (upright && !surely ? SAME_WALL : SAME_WAY)) {
                looks++;
                seenAt = now;
                // A detected plane outweighs any number of depth readings.
                if (surely && !sure) {
                    sure = true;
                    looks = Math.max(looks, 4);
                    move(facing, at, eye, way, 1f);
                } else if (surely || !sure) {
                    move(facing, at, eye, way, surely ? 0.3f : Math.max(LEAST, 1f / looks));
                }
                if (otherNormal != null && --otherLooks <= 0) otherNormal = null;
                return;
            }
            // Something else: another surface, or a bad look.
            if (otherNormal != null) {
                float other = along(otherNormal, otherOffset, eye, way);
                if (!Float.isNaN(other) && Math.abs(1f / away - 1f / other) < SAME_AWAY && dot(facing, otherNormal) > SAME_WAY) {
                    otherLooks++;
                    otherSure |= surely;
                    float share = 1f / Math.min(otherLooks, 8);
                    float[] mixed = unit(otherNormal[0] + (facing[0] - otherNormal[0]) * share,
                        otherNormal[1] + (facing[1] - otherNormal[1]) * share, otherNormal[2] + (facing[2] - otherNormal[2]) * share);
                    float mixedAway = 1f / (1f / other + (1f / away - 1f / other) * share);
                    otherNormal = mixed;
                    otherOffset = dot(mixed, reach(eye, way, mixedAway));
                } else if ((otherLooks -= 2) <= 0) {
                    otherNormal = null;
                }
            }
            if (otherNormal == null) {
                otherNormal = facing.clone();
                otherOffset = at;
                otherLooks = 1;
                otherSure = surely;
                otherSince = now;
            }
            // The same place seen at another tilt needs more looks than another place; a surface
            // seen only once or twice gives way sooner, and one ARCore has detected later.
            int needed = otherSure ? 2 : Math.min(near ? 14 : 5, 2 + looks);
            long wait = otherSure ? 50 : Math.min(near ? 450 : 130, 40L * looks);
            if (sure && !otherSure && near) {
                needed = 20;
                wait = 700;
            }
            if (otherLooks < needed || now - otherSince < wait) return;
            normal = otherNormal;
            offset = otherOffset;
            looks = otherLooks;
            sure = otherSure;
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
