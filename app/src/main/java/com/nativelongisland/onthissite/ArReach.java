package com.nativelongisland.onthissite;

import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.TrackingState;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * The space the visitor can walk to, mapped as they walk (Jeremy, 2026-12-10: three orbs "way in
 * the distance in an impossible to access place"; "map out the possible space as users are
 * walking through it and place the orbs in areas that are actually part of the possible path of
 * that space ... especially when you're indoors, don't put it in other rooms").
 *
 * A floor map of 30 cm cells: walked (the phone passed over it) or floor (inside a floor plane
 * ARCore found at the visitor's floor height, not a table's or a shelf's top). The walls are
 * ARCore's upright planes, as lines on the floor. A point is in reach when no wall stands between
 * it and the visitor and, indoors, the floor under it is mapped or it is close by. The camera's
 * depth (ArActivity.depthAt) adds what the planes miss.
 *
 * GL thread only.
 */
final class ArReach {
    private static final float CELL = 0.3f;
    private static final byte WALKED = 1;
    private static final byte FLOOR = 2;
    // The phone's height over the floor until a floor plane is found (held up to look).
    private static final float EYE_OVER_FLOOR_M = 1.35f;
    // A floor is this far under the phone (a table's top, about 0.7 m under it, isn't one).
    private static final float FLOOR_UNDER_MIN_M = 0.9f;
    private static final float FLOOR_UNDER_MAX_M = 2.2f;
    // Planes at the floor's height, within this, are floor.
    private static final float FLOOR_BAND_M = 0.25f;
    // Indoors, a point this near the visitor (along the floor) needs no mapped floor under it.
    static final float NEAR_FREE_M = 2.2f;
    // Mapped floor this near a point counts as under it.
    private static final float UNDER_PAD_M = 0.6f;
    // Walls: upright planes at least this wide and tall, whose top is at least this far over the
    // floor (a cabinet's front under a counter isn't one; a bookcase's is).
    private static final float WALL_MIN_SIZE_M = 0.4f;
    private static final float WALL_TOP_OVER_FLOOR_M = 1.0f;
    // A floor plane's outline over this many cells is a misreading, left out.
    private static final int FILL_MAX_CELLS = 40000;

    private final HashMap<Long, Byte> cells = new HashMap<>();
    // Each wall as a line on the floor: x1, z1, x2, z2.
    private final List<float[]> walls = new ArrayList<>();
    private float floorY = Float.NaN;
    private int walked;
    private int floor;

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private static int cell(float metres) {
        return (int) Math.floor(metres / CELL);
    }

    /** Forgets what was mapped (ARCore may have started a new map). */
    void clear() {
        cells.clear();
        walls.clear();
        floorY = Float.NaN;
        walked = 0;
        floor = 0;
    }

    /** The visitor's place this frame: the floor round the phone (about 45 cm each way) is walked. */
    void walk(float[] eye) {
        int x = cell(eye[0]);
        int z = cell(eye[2]);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                long k = key(x + dx, z + dz);
                if (!cells.containsKey(k)) {
                    cells.put(k, WALKED);
                    walked++;
                }
            }
        }
    }

    /** ARCore's planes now (about once a second): the floor's height, its floor planes, and the walls. */
    void planes(Collection<Plane> all, float[] eye) {
        // The floor: the widest upward plane well under the phone. (The lowest was a small
        // stray plane half a metre under the real floor in apk-892's log, and the floor's
        // height jumped between them.)
        float widest = Float.NaN;
        float widestArea = 0f;
        for (Plane plane : all) {
            if (!live(plane) || plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING) continue;
            float y = plane.getCenterPose().ty();
            if (y > eye[1] - FLOOR_UNDER_MIN_M || y < eye[1] - FLOOR_UNDER_MAX_M) continue;
            float area = plane.getExtentX() * plane.getExtentZ();
            if (area < 0.25f || area <= widestArea) continue;
            widest = y;
            widestArea = area;
        }
        if (!Float.isNaN(widest)) {
            floorY = widest;
        } else if (!Float.isNaN(floorY) && (floorY > eye[1] - FLOOR_UNDER_MIN_M || floorY < eye[1] - FLOOR_UNDER_MAX_M)) {
            // Up or down a stair: that floor isn't this one.
            floorY = Float.NaN;
        }
        float level = floorLevel(eye);
        walls.clear();
        for (Plane plane : all) {
            if (!live(plane)) continue;
            if (plane.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING) {
                if (Math.abs(plane.getCenterPose().ty() - level) <= FLOOR_BAND_M) fill(plane);
            } else if (plane.getType() == Plane.Type.VERTICAL) {
                float[] wall = wallLine(plane, level);
                if (wall != null) walls.add(wall);
            }
        }
    }

    /** The floor's height (world y): the floor plane's, else the usual height under the phone. */
    float floorLevel(float[] eye) {
        return Float.isNaN(floorY) ? eye[1] - EYE_OVER_FLOOR_M : floorY;
    }

    private static boolean live(Plane plane) {
        return plane.getTrackingState() == TrackingState.TRACKING && plane.getSubsumedBy() == null;
    }

    /** Marks the cells inside a floor plane's outline. */
    private void fill(Plane plane) {
        FloatBuffer polygon = plane.getPolygon();
        int n = polygon.limit() / 2;
        if (n < 3) return;
        Pose center = plane.getCenterPose();
        float[] xs = new float[n];
        float[] zs = new float[n];
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        float[] local = new float[3];
        for (int i = 0; i < n; i++) {
            local[0] = polygon.get(2 * i);
            local[1] = 0f;
            local[2] = polygon.get(2 * i + 1);
            float[] world = center.transformPoint(local);
            xs[i] = world[0];
            zs[i] = world[2];
            minX = Math.min(minX, world[0]);
            maxX = Math.max(maxX, world[0]);
            minZ = Math.min(minZ, world[2]);
            maxZ = Math.max(maxZ, world[2]);
        }
        int x0 = cell(minX);
        int x1 = cell(maxX);
        int z0 = cell(minZ);
        int z1 = cell(maxZ);
        if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) > FILL_MAX_CELLS) return;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                long k = key(x, z);
                if (cells.containsKey(k)) continue;
                if (inside(xs, zs, (x + 0.5f) * CELL, (z + 0.5f) * CELL)) {
                    cells.put(k, FLOOR);
                    floor++;
                }
            }
        }
    }

    private static boolean inside(float[] xs, float[] zs, float x, float z) {
        boolean in = false;
        for (int i = 0, j = xs.length - 1; i < xs.length; j = i++) {
            if ((zs[i] > z) != (zs[j] > z) && x < (xs[j] - xs[i]) * (z - zs[i]) / (zs[j] - zs[i]) + xs[i]) in = !in;
        }
        return in;
    }

    /** An upright plane as a line on the floor (x1, z1, x2, z2), or null when it isn't a wall. */
    private static float[] wallLine(Plane plane, float level) {
        if (plane.getExtentX() < WALL_MIN_SIZE_M || plane.getExtentZ() < WALL_MIN_SIZE_M) return null;
        FloatBuffer polygon = plane.getPolygon();
        int n = polygon.limit() / 2;
        if (n < 3) return null;
        Pose center = plane.getCenterPose();
        // A plane's normal is its local y; along the wall is across it, level.
        float[] normal = center.getYAxis();
        float alongX = -normal[2];
        float alongZ = normal[0];
        float length = (float) Math.hypot(alongX, alongZ);
        if (length < 0.7f) return null;  // leaning, not a wall
        alongX /= length;
        alongZ /= length;
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        float top = -Float.MAX_VALUE;
        float bottom = Float.MAX_VALUE;
        float[] local = new float[3];
        for (int i = 0; i < n; i++) {
            local[0] = polygon.get(2 * i);
            local[1] = 0f;
            local[2] = polygon.get(2 * i + 1);
            float[] world = center.transformPoint(local);
            float s = (world[0] - center.tx()) * alongX + (world[2] - center.tz()) * alongZ;
            low = Math.min(low, s);
            high = Math.max(high, s);
            top = Math.max(top, world[1]);
            bottom = Math.min(bottom, world[1]);
        }
        if (top < level + WALL_TOP_OVER_FLOOR_M || top - bottom < WALL_MIN_SIZE_M || high - low < WALL_MIN_SIZE_M) return null;
        return new float[] {center.tx() + alongX * low, center.tz() + alongZ * low, center.tx() + alongX * high, center.tz() + alongZ * high};
    }

    /** Whether a wall stands on the floor between two points. */
    boolean wallBetween(float[] from, float[] to) {
        return wallAlong(from[0], from[2], to[0] - from[0], to[2] - from[2]) <= 1f;
    }

    /** Metres along the floor from a point, heading (dx, dz) (unit), to the first wall, or MAX_VALUE. */
    float wallAhead(float x, float z, float dx, float dz) {
        return wallAlong(x, z, dx, dz);
    }

    /** The share of the way (dx, dz) from (x, z) where it first meets a wall (above 0.02), or MAX_VALUE. */
    private float wallAlong(float x, float z, float dx, float dz) {
        float best = Float.MAX_VALUE;
        for (float[] wall : walls) {
            float ex = wall[2] - wall[0];
            float ez = wall[3] - wall[1];
            float across = dx * ez - dz * ex;
            if (Math.abs(across) < 1e-6f) continue;  // side by side
            float wx = wall[0] - x;
            float wz = wall[1] - z;
            float t = (wx * ez - wz * ex) / across;
            float u = (wx * dz - wz * dx) / across;
            if (t > 0.02f && u >= 0f && u <= 1f && t < best) best = t;
        }
        return best;
    }

    /** Whether mapped floor (walked, or a floor plane) lies within pad metres of a point. */
    boolean mapped(float x, float z, float pad) {
        int reach = (int) Math.ceil(pad / CELL);
        int cx = cell(x);
        int cz = cell(z);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (cells.containsKey(key(cx + dx, cz + dz))) return true;
            }
        }
        return false;
    }

    /**
     * Whether a point is in reach of the visitor at eye: no wall between them on the floor and,
     * indoors, mapped floor under it unless it is close by. Outdoors only the walls limit it.
     */
    boolean allows(float[] point, float[] eye, boolean outdoors) {
        if (wallBetween(eye, point)) return false;
        if (outdoors) return true;
        float along = (float) Math.hypot(point[0] - eye[0], point[2] - eye[2]);
        return along <= NEAR_FREE_M || mapped(point[0], point[2], UNDER_PAD_M);
    }

    /** For the log: what is mapped so far. */
    String describe(float[] eye) {
        return String.format(Locale.US, "%d walked and %d floor cells (%.0f m2), %d walls, floor %.2f m under the phone%s",
            walked, floor, (walked + floor) * CELL * CELL, walls.size(), eye[1] - floorLevel(eye), Float.isNaN(floorY) ? " (guessed)" : "");
    }
}
