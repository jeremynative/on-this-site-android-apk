package com.nativelongisland.onthissite;

import java.util.Random;

/**
 * The surface under an AR sticker, tried on made-up depth pictures (90 by 160, as the phone gives):
 * a plain white sign walked up to, as in Jeremy's video of 2026-12-23, with depth that wavers on
 * it, smears at its edges, drops out and now and then goes quite wrong; grass, a table, a tilted
 * panel and a wall seen aslant. Run by verify-ar-surface.js.
 */
public final class VerifyArSurface {
    static final int W = 90, H = 160;
    static final double UP = Math.toRadians(32), SIDEWAYS = Math.toRadians(19);
    static final Random random = new Random(7);
    static int failed;

    interface Scene { double away(double[] eye, double[] way); }

    static void check(boolean good, String what) {
        System.out.println((good ? "ok    " : "FAIL  ") + what);
        if (!good) failed++;
    }

    /** A camera at a point, turned (yaw, pitch); rows go down the picture. */
    static final class Camera {
        final double[] eye;
        final double yaw, pitch;
        Camera(double x, double y, double z, double yaw, double pitch) { eye = new double[] {x, y, z}; this.yaw = yaw; this.pitch = pitch; }
        /** The way through a point of the view (-1 to 1 across, -1 to 1 down). */
        double[] way(double u, double v) {
            double x = u * Math.tan(SIDEWAYS), y = -v * Math.tan(UP), z = -1;
            double y2 = y * Math.cos(pitch) - z * Math.sin(pitch), z2 = y * Math.sin(pitch) + z * Math.cos(pitch);
            double x3 = x * Math.cos(yaw) + z2 * Math.sin(yaw), z3 = -x * Math.sin(yaw) + z2 * Math.cos(yaw);
            double l = Math.sqrt(x3 * x3 + y2 * y2 + z3 * z3);
            return new double[] {x3 / l, y2 / l, z3 / l};
        }
    }

    /** Smooth noise over the picture, `cell` readings to a wave, changing a share each picture. */
    static final class Waver {
        final double cell, stay; final double[][] at;
        Waver(double cell, double stay) {
            this.cell = cell; this.stay = stay; at = new double[(int) (H / cell) + 3][(int) (W / cell) + 3];
            for (double[] row : at) for (int i = 0; i < row.length; i++) row[i] = random.nextGaussian();
        }
        void next() { for (double[] row : at) for (int i = 0; i < row.length; i++) row[i] = row[i] * stay + random.nextGaussian() * Math.sqrt(1 - stay * stay); }
        double value(int x, int y) {
            double a = x / cell, b = y / cell; int i = (int) a, j = (int) b; a -= i; b -= j;
            a = a * a * (3 - 2 * a); b = b * b * (3 - 2 * b);
            return (at[j][i] * (1 - a) + at[j][i + 1] * a) * (1 - b) + (at[j + 1][i] * (1 - a) + at[j + 1][i + 1] * a) * b;
        }
    }

    /** The depth picture: inverse distances along each reading's own way, smeared, wavering, with holes. */
    static double[][] depth(Scene scene, Camera camera, Waver waver, double amount, double holes) {
        double[][] real = new double[H][W], seen = new double[H][W];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) real[y][x] = 1 / scene.away(camera.eye, camera.way((x + .5) / W * 2 - 1, (y + .5) / H * 2 - 1));
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            double sum = 0; int n = 0;
            for (int j = Math.max(0, y - 2); j <= Math.min(H - 1, y + 2); j++) for (int i = Math.max(0, x - 2); i <= Math.min(W - 1, x + 2); i++) { sum += real[j][i]; n++; }
            seen[y][x] = random.nextDouble() < holes ? Double.NaN : Math.max(.05, sum / n + amount * waver.value(x, y));
        }
        return seen;
    }

    static int steps = 0;
    /** Each block of the picture at one distance (its middle's), softly joined: the wall's slant shows only over a wide part. */
    static double[][] stepped(double[][] seen, int size) {
        double[][] out = new double[H][W];
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            int cx = Math.min(W - 1, x / size * size + size / 2), cy = Math.min(H - 1, y / size * size + size / 2);
            double sum = 0; int n = 0;
            for (int j = Math.max(0, cy - 2); j <= Math.min(H - 1, cy + 2); j++) for (int i = Math.max(0, cx - 2); i <= Math.min(W - 1, cx + 2); i++) if (!Double.isNaN(seen[j][i])) { sum += seen[j][i]; n++; }
            out[y][x] = n == 0 ? Double.NaN : sum / n;
        }
        return out;
    }

    /** The tilt read as before: from the readings right beside the crosshair. */
    static double[] oldNormal(double[][] seen, Camera camera) {
        int x = W / 2, y = H / 2;
        double[] c = spot(seen, camera, x, y), r = spot(seen, camera, x + 2, y), d = spot(seen, camera, x, y + 2);
        double[] a = {r[0] - c[0], r[1] - c[1], r[2] - c[2]}, b = {d[0] - c[0], d[1] - c[1], d[2] - c[2]};
        double[] n = {b[1] * a[2] - b[2] * a[1], b[2] * a[0] - b[0] * a[2], b[0] * a[1] - b[1] * a[0]};
        double l = Math.sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2]);
        return new double[] {n[0] / l, n[1] / l, n[2] / l};
    }
    static double[] spot(double[][] seen, Camera camera, int x, int y) {
        double[] w = camera.way((x + .5) / W * 2 - 1, (y + .5) / H * 2 - 1); double a = 1 / seen[y][x];
        return new double[] {camera.eye[0] + w[0] * a, camera.eye[1] + w[1] * a, camera.eye[2] + w[2] * a};
    }

    static double angle(double[] a, float[] b) { return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, a[0] * b[0] + a[1] * b[1] + a[2] * b[2])))); }
    static double angle(float[] a, float[] b) { return angle(new double[] {a[0], a[1], a[2]}, b); }
    static float[] f(double[] a) { return new float[] {(float) a[0], (float) a[1], (float) a[2]}; }

    static ArSurface.Look read(double[][] seen, Camera taken, float[] way, double patch, float floor) {
        float[] ways = new float[ArSurface.COUNT * 3], aways = new float[ArSurface.COUNT];
        for (int i = 0; i < ArSurface.COUNT; i++) {
            double u = ((i % ArSurface.SIDE) * 2. / (ArSurface.SIDE - 1) - 1) * patch, v = ((i / ArSurface.SIDE) * 2. / (ArSurface.SIDE - 1) - 1) * patch * Math.tan(SIDEWAYS) / Math.tan(UP);
            float[] w = f(taken.way(u, v));
            System.arraycopy(w, 0, ways, i * 3, 3);
            double value = seen[(int) ((v + 1) / 2 * H)][(int) ((u + 1) / 2 * W)];
            aways[i] = (float) (1 / value);
        }
        return ArSurface.read(f(taken.eye), ways, aways, way, floor, patch > .8);
    }

    static int known(ArSurface.Look look) { return look.kind == ArSurface.Kind.FACING ? ArSurface.GUESSED : ArSurface.SHOWN; }

    /** Both looks at a depth picture, close and wide, as AR takes them. */
    static ArSurface.Look both(double[][] seen, Camera taken, float[] way, float floor) {
        return ArSurface.join(read(seen, taken, way, .45, floor), read(seen, taken, way, .92, floor), f(taken.eye));
    }

    // Points measured on the scene (x, y, z, trust), if any, some of them on other things.
    static float[] solid;

    static final class Walk {
        double worst, meanOff, oldJump, newJump, oldWorst, slip; int shown, late, n;
    }

    /** Walks from one camera to another over some pictures, aiming at the middle, with hands that sway. */
    static Walk walk(Scene scene, double[] normal, Camera from, Camera to, int pictures, double amount, double holes, double bad, float floor, int skip) {
        return walk(scene, normal, from, to, pictures, amount, holes, bad, floor, skip, new Waver(5, .75));
    }
    static Walk walk(Scene scene, double[] normal, Camera from, Camera to, int pictures, double amount, double holes, double bad, float floor, int skip, Waver waver) {
        ArSurface.Steady steady = new ArSurface.Steady();
        Walk walk = new Walk();
        double[] oldLast = null; float[] turnLast = null; long now = 1000; Camera taken = null; double[][] seen = null;
        for (int k = 0; k < pictures; k++, now += 33) {
            double t = k / (double) Math.max(1, pictures - 1), sway = .012 * Math.sin(k * .5), nod = .01 * Math.cos(k * .37);
            Camera camera = new Camera(from.eye[0] + (to.eye[0] - from.eye[0]) * t, from.eye[1] + (to.eye[1] - from.eye[1]) * t, from.eye[2] + (to.eye[2] - from.eye[2]) * t,
                from.yaw + (to.yaw - from.yaw) * t + sway, from.pitch + (to.pitch - from.pitch) * t + nod);
            float[] eye = f(camera.eye), way = f(camera.way(0, 0));
            waver.next();
            // The depth is one picture behind.
            if (taken != null) {
                ArSurface.Look look = null;
                if (random.nextDouble() < bad) {
                    // Quite wrong: something close by, or a slope that isn't there.
                    double[][] wrong = new double[H][W];
                    boolean close = random.nextBoolean();
                    for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) wrong[y][x] = close ? 3.5 : Math.max(.06, .1 + .9 * y / H);
                    look = both(wrong, taken, way, floor);
                } else look = both(seen, taken, way, floor);
                float[] wall = solid == null || look == null || look.kind == ArSurface.Kind.LEVEL ? null
                    : ArSurface.wall(solid, Math.min(solid.length / 4, 6 + k), eye, way, (float) dot(look.point, eye, way));
                if (wall != null) steady.look(new float[] {wall[0], wall[1], wall[2]}, new float[] {wall[3], wall[4], wall[5]}, ArSurface.MEASURED, eye, way, now);
                else if (look != null) steady.look(look.normal, look.point, known(look), eye, way, now);
                double[] old = oldNormal(seen, taken);
                if (!Double.isNaN(old[0])) {
                    if (oldLast != null && k > skip) walk.oldJump = Math.max(walk.oldJump, angle(oldLast, f(old)));
                    if (k > skip) walk.oldWorst = Math.max(walk.oldWorst, angle(normal, f(old)));
                    oldLast = old;
                }
            }
            seen = depth(scene, camera, waver, amount, holes); if (steps > 0) seen = stepped(seen, steps); taken = camera;
            float[] at = steady.meets(eye, way, now);
            if (at == null) { if (k > skip) walk.late++; continue; }
            float[] turn = steady.turn(ArPlacement.placedRotation(steady.normal(), at, eye, false), now);
            float away = steady.away(eye, at, way, now);
            if (k <= skip) { turnLast = turn; continue; }
            walk.shown++;
            double off = angle(normal, yAxis(turn)); walk.worst = Math.max(walk.worst, off); walk.meanOff += off; walk.n++;
            walk.slip = Math.max(walk.slip, Math.abs(away * scene(scene, camera) - 1));
            if (turnLast != null) walk.newJump = Math.max(walk.newJump, angle(yAxis(turnLast), yAxis(turn)));
            turnLast = turn;
        }
        walk.meanOff /= Math.max(1, walk.n);
        return walk;
    }
    static double dot(float[] point, float[] eye, float[] way) { return (point[0] - eye[0]) * way[0] + (point[1] - eye[1]) * way[1] + (point[2] - eye[2]) * way[2]; }
    static double scene(Scene scene, Camera camera) { return 1 / scene.away(camera.eye, camera.way(0, 0)); }
    static float[] yAxis(float[] q) {
        return new float[] {2 * (q[0] * q[1] - q[3] * q[2]), 1 - 2 * (q[0] * q[0] + q[2] * q[2]), 2 * (q[1] * q[2] + q[3] * q[0])};
    }

    /** A flat piece (centre, normal, half width, half height; upright unless level) or the ground or a far hedge behind it. */
    static Scene scene(double[] centre, double[] normal, double wide, double high, boolean ground) {
        return (eye, way) -> {
            double best = 9 / Math.max(.2, -way[2]);
            if (ground && way[1] < -.01) best = Math.min(best, eye[1] / -way[1]);
            double lean = way[0] * normal[0] + way[1] * normal[1] + way[2] * normal[2];
            double t = ((centre[0] - eye[0]) * normal[0] + (centre[1] - eye[1]) * normal[1] + (centre[2] - eye[2]) * normal[2]) / lean;
            if (t > .1 && t < best) {
                double[] p = {eye[0] + way[0] * t - centre[0], eye[1] + way[1] * t - centre[1], eye[2] + way[2] * t - centre[2]};
                double l = Math.hypot(normal[0], normal[2]);
                double[] across = l < 1e-6 ? new double[] {1, 0, 0} : new double[] {normal[2] / l, 0, -normal[0] / l};
                double a = p[0] * across[0] + p[2] * across[2], rest = Math.sqrt(Math.max(0, p[0] * p[0] + p[1] * p[1] + p[2] * p[2] - a * a));
                if (Math.abs(a) < wide && rest < high) best = t;
            }
            return best;
        };
    }

    /** Points on a wall through (0, 1.5, 0), a couple of centimetres true, in no order with some on bushes and things before it. */
    static float[] solid(double[] side, int on, int off) {
        float[] points = new float[(on + off) * 4];
        for (int i = 0; i < on + off; i++) {
            double along = random.nextGaussian() * .7, out = random.nextGaussian() * .015; boolean stray = random.nextInt(on + off) < off;
            if (stray) out = .1 + random.nextDouble() * .9;
            points[4 * i] = (float) (side[2] * along + side[0] * out); points[4 * i + 1] = (float) (random.nextDouble() * 2.4); points[4 * i + 2] = (float) (-side[0] * along + side[2] * out); points[4 * i + 3] = .3f + random.nextFloat() * .7f;
        }
        return points;
    }

    static String say(Walk w) {
        return String.format("tilt off %.1f° on average, %.1f° at worst, most it turns in a picture %.1f° (one spot's reading: %.0f° off, %.0f° a picture), shown %d, missing %d, distance off %.0f%%",
            w.meanOff, w.worst, w.newJump, w.oldWorst, w.oldJump, w.shown, w.late, w.slip * 100);
    }

    public static void main(String[] args) {
        double pitch = -Math.toRadians(11);
        // The video: the sign, 1.2 by 0.75 m, its middle at 1.05 m, walked up to from 3 m to 1.25 m.
        for (double yaw : new double[] {0, 25, -40}) {
            double a = Math.toRadians(yaw); double[] normal = {Math.sin(a), 0, Math.cos(a)};
            Scene sign = scene(new double[] {0, 1.05, 0}, normal, .6, .375, true);
            for (int run = 0; run < 3; run++) {
                Walk w = walk(sign, normal, new Camera(0, 1.55, 3, 0, -Math.atan2(.5, 3)), new Camera(0, 1.5, 1.25, 0, -Math.atan2(.45, 1.25)), 150, .03, .15, .06, run == 1 ? Float.NaN : 0f, 12);
                System.out.println("      " + say(w));
                check(w.oldJump > 30, "the made-up depth jumps about as the video's did");
                check(w.worst < 16 && w.meanOff < 7 && w.newJump < 5 && w.late == 0 && w.slip < .12, "a plain sign turned " + (int) yaw + "°: the sticker stays flat on it");
            }
        }
        // Worse: slow broad waves in the depth, so whole parts of the sign seem to lean for a second at a time.
        for (double cell : new double[] {10, 24, 36}) for (double amount : new double[] {.02, .035, .05}) {
            double[] normal = {0, 0, 1}; double mean = 0, worst = 0, jump = 0, old = 0; int late = 0;
            for (int run = 0; run < 4; run++) {
                Walk w = walk(scene(new double[] {0, 1.05, 0}, normal, .6, .375, true), normal, new Camera(0, 1.55, 3, 0, -Math.atan2(.5, 3)), new Camera(0, 1.5, 1.25, 0, -Math.atan2(.45, 1.25)), 150, amount, .15, .06, 0f, 12, new Waver(cell, .93));
                mean += w.meanOff / 4; worst = Math.max(worst, w.worst); jump = Math.max(jump, w.newJump); old = Math.max(old, w.oldWorst); late += w.late;
            }
            System.out.printf("      waves %.0f readings long, %.3f high: off %.1f° on average, %.0f° at worst, turns %.0f° a picture (one spot's reading %.0f° off), missing %d%n", cell, amount, mean, worst, jump, old, late);
            check(late == 0 && mean < (amount < .03 ? 8 : amount < .04 ? 15 : 26) && jump < (amount < .03 ? 4 : 8), String.format("poor depth in waves (%.0f, %.3f): it wanders slowly at worst, never jumps", cell, amount));
        }
        double[] up = {0, 1, 0};
        Scene lawn = scene(new double[] {0, 50, 0}, up, 0, 0, true);
        Walk w = walk(lawn, up, new Camera(0, 1.5, 0, 0, -Math.toRadians(35)), new Camera(0, 1.5, -1, .3, -Math.toRadians(60)), 120, .02, .05, .04, Float.NaN, 12);
        System.out.println("      " + say(w)); check(w.worst < 6 && w.late == 0, "on the ground it lies level");
        Scene table = scene(new double[] {0, .75, 0}, up, .7, .5, true);
        w = walk(table, up, new Camera(0, 1.5, 1, 0, -Math.toRadians(38)), new Camera(0, 1.5, .7, 0, -Math.toRadians(48)), 90, .015, .05, .04, 0f, 12);
        System.out.println("      " + say(w)); check(w.worst < 12 && w.late == 0, "on a table it lies level");
        double lean = Math.toRadians(40); double[] panel = {0, Math.cos(lean), Math.sin(lean)};
        w = walk(scene(new double[] {0, .95, 0}, panel, .5, .35, true), panel, new Camera(0, 1.5, 1.1, 0, -Math.atan2(.55, 1.1)), new Camera(.2, 1.5, .8, Math.atan2(.2, .8), -Math.atan2(.55, .82)), 90, .012, .05, .04, 0f, 14);
        System.out.println("      " + say(w)); check(w.meanOff < 10 && w.worst < 20 && w.late == 0, "on a leaning panel it leans as the panel does");
        double slope = Math.toRadians(62); double[] wall = {Math.sin(slope), 0, Math.cos(slope)};
        w = walk(scene(new double[] {0, 1.3, 0}, wall, 4, 1.3, true), wall, new Camera(0, 1.5, 2, 0, -.05), new Camera(.3, 1.5, 1.6, .1, -.05), 90, .02, .1, .04, 0f, 12);
        System.out.println("      " + say(w)); check(w.meanOff < 8 && w.worst < 18 && w.late == 0, "on a wall seen aslant it lies along the wall");

        // A wall with little to see on it: the depth comes in patches square to the camera, so close up it seems to face
        // the visitor (Jeremy, 2026-12-23). First from the depth alone, then with a few points measured on the wall.
        for (int turned : new int[] {0, 20, 40, 60}) for (int size : new int[] {18, 30}) for (boolean points : new boolean[] {false, true}) {
            double b = Math.toRadians(turned); double[] side = {Math.sin(b), 0, Math.cos(b)};
            steps = size; double mean = 0, worst = 0, jump = 0; int late = 0;
            for (int run = 0; run < 3; run++) {
                solid = points ? solid(side, 40, 16) : null;
                w = walk(scene(new double[] {0, 1.5, 0}, side, 6, 1.5, true), side, new Camera(0, 1.5, 2.6, 0, -.05), new Camera(.3, 1.5, 1.6, .1, -.05), 120, .015, .1, .03, 0f, points ? 30 : 20);
                mean += w.meanOff / 3; worst = Math.max(worst, w.worst); jump = Math.max(jump, w.newJump); late += w.late;
            }
            steps = 0; solid = null;
            check(late == 0 && jump < 8 && (points ? mean < 5 && worst < 12 : mean < 24), String.format("a bare wall turned %d° (depth in patches of %d%s): %.0f° off on average, %.0f° at worst", turned, size, points ? ", some points measured" : "", mean, worst));
        }

        // A sign with a building's wall not far behind it, facing another way: it lies on the sign, not along the building.
        for (double gap : new double[] {.45, .8}) for (int turned : new int[] {0, 30}) for (boolean points : new boolean[] {false, true}) {
            double b = Math.toRadians(turned); double[] side = {Math.sin(b), 0, Math.cos(b)};
            Scene front = scene(new double[] {0, 1.3, 0}, side, .6, .4, true), back = scene(new double[] {0, 1.5, -gap}, new double[] {0, 0, 1}, 8, 1.5, true);
            if (points) {
                float[] on = solid(side, 14, 0), behind = solid(new double[] {0, 0, 1}, 40, 0); solid = new float[on.length + behind.length];
                for (int i = 0; i < 14; i++) { on[4 * i] *= .55f; on[4 * i + 2] *= .55f; }
                for (int i = 0; i < 40; i++) behind[4 * i + 2] -= gap;
                for (int i = 0; i < 54; i++) System.arraycopy(i % 4 == 0 && i / 4 < 14 ? on : behind, 4 * (i % 4 == 0 && i / 4 < 14 ? i / 4 : Math.min(39, i - i / 4 - 1)), solid, 4 * i, 4);
            }
            w = walk((eye, way) -> Math.min(front.away(eye, way), back.away(eye, way)), side, new Camera(0, 1.5, 2.6, 0, -.08), new Camera(.1, 1.5, 1.4, 0, -.14), 120, .015, .1, .03, 0f, points ? 30 : 20);
            solid = null;
            check(w.late == 0 && w.meanOff < 14 && w.slip < .1, String.format("a sign turned %d°, a wall %.0f cm behind it%s: %.0f° off on average, %.0f° at worst, distance off %.0f%%", turned, gap * 100, points ? ", points on both" : "", w.meanOff, w.worst, w.slip * 100));
        }

        // The aim moves from the sign down to the grass: it lies down there within a third of a second, and stays.
        Scene sign = scene(new double[] {0, 1.05, 0}, new double[] {0, 0, 1}, .6, .375, true);
        ArSurface.Steady steady = new ArSurface.Steady(); Waver waver = new Waver(5, .75); int after = -1, flips = 0; boolean wasLevel = false;
        for (int k = 0; k < 90; k++) {
            double tilt = k < 40 ? -Math.atan2(.45, 1.6) : k < 46 ? -Math.atan2(.45, 1.6) - (k - 40) / 6. * .55 : -Math.atan2(.45, 1.6) - .55;
            Camera camera = new Camera(0, 1.5, 1.6, 0, tilt); waver.next(); long now = 1000 + k * 33L;
            ArSurface.Look look = read(depth(sign, camera, waver, .02, .1), camera, f(camera.way(0, 0)), .45, 0f);
            if (look != null) steady.look(look.normal, look.point, known(look), f(camera.eye), f(camera.way(0, 0)), now);
            boolean level = steady.normal() != null && steady.normal()[1] > .9f;
            if (level != wasLevel) { flips++; wasLevel = level; }
            if (level && after < 0) after = k;
        }
        check(after >= 41 && after <= 56 && flips == 1, "from the sign to the grass it goes over once, " + (after - 46) * 33 + " ms after the aim gets there");

        // A plane ARCore detects takes over at once from a guess, and depth doesn't take it back.
        steady = new ArSurface.Steady(); float[] eye = {0, 1.5f, 2}, way = {0, 0, -1}; long now = 1000;
        for (int k = 0; k < 10; k++) steady.look(new float[] {0, .5f, .866f}, new float[] {0, 1.5f, .1f}, ArSurface.SHOWN, eye, way, now += 33);
        for (int k = 0; k < 4; k++) steady.look(new float[] {0, 0, 1}, new float[] {0, 1.5f, 0}, ArSurface.DETECTED, eye, way, now += 33);
        boolean took = steady.normal()[2] > .999f;
        for (int k = 0; k < 15; k++) steady.look(new float[] {0, .5f, .866f}, new float[] {0, 1.5f, .1f}, ArSurface.SHOWN, eye, way, now += 33);
        check(took && steady.normal()[2] > .999f, "a wall ARCore has detected wins over a guess and keeps its place");

        long began = System.nanoTime(); Camera camera = new Camera(0, 1.5, 1.6, 0, pitch); double[][] seen = depth(sign, camera, waver, .02, .1);
        for (int k = 0; k < 400; k++) read(seen, camera, f(camera.way(0, 0)), .45, 0f);
        double ms = (System.nanoTime() - began) / 400e6;
        check(ms < 2, String.format("a look takes %.2f ms here", ms));
        System.out.println(failed == 0 ? "AR surface: a sticker lies flat and still on what it is put on." : failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
