package com.nativelongisland.onthissite;

import java.io.File;
import java.nio.file.Files;

/**
 * The animals of AR (ArAnimals), tried without a phone: every model read and moved, and whole visits played: they walk without
 * sliding or jumping, keep their distance, and are gone in the end. Run by verify-ar-animals.js, which hands over each kind's
 * ways as it stands in ArAnimals.java (file, manner, length, speed, shy, roam, height, ahead, radius, flock, stays).
 */
public final class VerifyArAnimals {
    static int failed;

    static void check(boolean good, String what) {
        if (!good) {
            failed++;
            System.out.println("FAIL  " + what);
        }
    }

    public static void main(String[] args) throws Exception {
        File folder = new File(args[0]);
        int visits = 0;
        for (int i = 1; i < args.length; i++) {
            String[] parts = args[i].split(",");
            ArAnimalVisit.Ways ways = new ArAnimalVisit.Ways();
            ways.manner = Integer.parseInt(parts[1]);
            ways.length = Float.parseFloat(parts[2]);
            ways.speed = Float.parseFloat(parts[3]);
            ways.shy = Float.parseFloat(parts[4]);
            ways.roam = Float.parseFloat(parts[5]);
            ways.height = Float.parseFloat(parts[6]);
            ways.ahead = Float.parseFloat(parts[7]);
            ways.radius = Float.parseFloat(parts[8]);
            ways.flock = Integer.parseInt(parts[9]);
            ways.stays = Float.parseFloat(parts[10]);
            ArAnimalShape shape = ArAnimalShape.read(Files.readAllBytes(new File(folder, parts[0] + ".bin").toPath()));
            model(parts[0], shape, ways);
            for (int seed = 0; seed < 60; seed++) {
                if (ways.manner == ArAnimalVisit.LAND) land(parts[0], shape, ways, seed);
                else sky(parts[0], shape, ways, seed);
                visits++;
            }
        }
        System.out.println(failed == 0 ? "AR animals: " + (args.length - 1) + " models move and " + visits + " visits play out" : failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    /** Every point stays by the body however its limbs turn; the feet stand on the ground; and something moves. */
    static void model(String name, ArAnimalShape shape, ArAnimalVisit.Ways ways) {
        float[] rest = new float[shape.points * ArAnimalShape.FLOATS];
        float[] moved = new float[rest.length];
        shape.pose(new float[ArAnimalShape.LIMBS], 0f, 0f, 0f, rest);
        float[] angles = new float[ArAnimalShape.LIMBS];
        for (int limb = 1; limb < angles.length; limb++) angles[limb] = limb % 2 == 0 ? 0.5f : -0.5f;
        shape.pose(angles, 0.2f, shape.wave[0], 1f, moved);
        double most = 0;
        boolean sound = true;
        for (int i = 0; i < shape.points; i++) {
            int at = i * ArAnimalShape.FLOATS;
            double way = Math.sqrt(sq(moved[at] - rest[at]) + sq(moved[at + 1] - rest[at + 1]) + sq(moved[at + 2] - rest[at + 2]));
            most = Math.max(most, way);
            double bright = Math.sqrt(sq(moved[at + 3]) + sq(moved[at + 4]) + sq(moved[at + 5]));
            sound &= way < 0.9 && bright > 0.02 && bright < 3.01 && moved[at + 6] >= 0 && moved[at + 7] >= 0 && moved[at + 6] + moved[at + 7] < 1.001;
        }
        check(sound, name + ": a point flies off, or has no colour");
        check(most > 0.03, name + ": nothing moves (" + most + ")");
        if (ways.manner == ArAnimalVisit.LAND) check(Math.abs(shape.lowest) < 0.06, name + ": its feet aren't on the ground (" + shape.lowest + ")");
        for (short corner : shape.corners) if ((corner & 0xffff) >= shape.points) {
            check(false, name + ": a triangle beyond its points");
            break;
        }
    }

    static void land(String name, ArAnimalShape shape, ArAnimalVisit.Ways ways, int seed) {
        float eyeZ = ways.length > 0.9f ? 5.2f : ways.shy > 0f ? 3.4f : 2.6f;
        ArAnimalVisit visit = new ArAnimalVisit(ways, shape, 0f, eyeZ, seed % 2 == 0 ? 1f : -1f, seed * 7919L);
        float dt = 1f / 30f;
        float atZ = eyeZ;
        float lastX = visit.x, lastZ = visit.z, lastHeading = visit.heading, lastAlpha = 0f, walked = 0f, nearest = 99f, still = 0f, farthest = 0f;
        boolean walksUp = seed % 3 == 2;
        while (!visit.gone && visit.seconds() < 200f) {
            // Every third visitor walks up to it after a while.
            if (walksUp && visit.seconds() > 25f && atZ > 0.6f) atZ -= 0.7f * dt;
            visit.step(dt, 0f, atZ);
            double way = Math.hypot(visit.x - lastX, visit.z - lastZ);
            check(way <= ways.speed * 2.35f * dt + 1e-4, name + " " + seed + ": jumps " + way + " m at " + visit.seconds() + " s");
            check(Math.abs(Math.atan2(Math.sin(visit.heading - lastHeading), Math.cos(visit.heading - lastHeading))) < 0.16, name + " " + seed + ": spins round");
            check(Math.abs(visit.alpha - lastAlpha) < 0.06f, name + " " + seed + ": blinks");
            if (failed > 5) return;
            // It goes the way it faces.
            if (way > 1e-4) {
                double facing = Math.atan2(-(visit.z - lastZ), visit.x - lastX) - visit.heading;
                check(Math.abs(Math.atan2(Math.sin(facing), Math.cos(facing))) < 0.05, name + " " + seed + ": slides sideways");
            }
            walked += way;
            if (visit.resting()) still += dt;
            if (!visit.leaving()) {
                nearest = Math.min(nearest, (float) Math.hypot(visit.x, visit.z - atZ));
                farthest = Math.max(farthest, (float) Math.hypot(visit.x, visit.z));
            }
            lastX = visit.x;
            lastZ = visit.z;
            lastHeading = visit.heading;
            lastAlpha = visit.alpha;
        }
        check(visit.gone, name + " " + seed + ": never leaves");
        check(lastAlpha < 0.05f, name + " " + seed + ": vanishes while it can be seen");
        check(visit.seconds() < ways.stays * 1.2f + 8f, name + " " + seed + ": stays too long");
        check(still > 5f && walked > ways.speed * 3f, name + " " + seed + ": doesn't both walk (" + walked + " m) and rest (" + still + " s)");
        if (!walksUp) check(nearest > Math.min(1.2f, eyeZ * 0.45f), name + " " + seed + ": comes too near, " + nearest);
        else if (ways.shy > 0f) check(nearest > ways.shy * 0.45f, name + " " + seed + ": lets the visitor walk into it, " + nearest);
        check(farthest < Math.max(ways.speed * 7.4f, eyeZ) + (walksUp ? 9f : 2.5f), name + " " + seed + ": wanders off, " + farthest);
    }

    static void sky(String name, ArAnimalShape shape, ArAnimalVisit.Ways ways, int seed) {
        ArAnimalVisit visit = new ArAnimalVisit(ways, shape, 0f, ways.ahead, seed % 2 == 0 ? 1f : -1f, seed * 104729L);
        float dt = 1f / 30f;
        float lastX = visit.x, lastZ = visit.z, lastAlpha = 0f, inView = 0f;
        while (!visit.gone && visit.seconds() < 200f) {
            visit.step(dt, 0f, ways.ahead);
            double way = Math.hypot(visit.x - lastX, visit.z - lastZ);
            if (visit.alpha > 0f && lastAlpha > 0f) {
                check(way <= ways.speed * 1.15f * dt, name + " " + seed + ": jumps " + way + " m at " + visit.seconds() + " s");
                double facing = Math.atan2(-(visit.z - lastZ), visit.x - lastX) - visit.heading;
                check(Math.abs(Math.atan2(Math.sin(facing), Math.cos(facing))) < 0.12, name + " " + seed + ": flies sideways");
                if (failed > 5) return;
            }
            check(Math.abs(visit.alpha - lastAlpha) < 0.06f, name + " " + seed + ": blinks");
            // Seen from the visitor: how far to the side and how high up.
            double aside = Math.toDegrees(Math.atan2(Math.abs(visit.x), ways.ahead - visit.z));
            double up = Math.toDegrees(Math.atan2(ways.height + visit.y, Math.hypot(visit.x, ways.ahead - visit.z)));
            if (visit.alpha > 0.5f) {
                check(up > 9 && up < 45, name + " " + seed + ": at " + up + " degrees up");
                // Half of what a phone held upright shows from side to side (ARCore's picture is some 40 degrees wide).
                if (aside < 20) inView += dt;
            }
            lastX = visit.x;
            lastZ = visit.z;
            lastAlpha = visit.alpha;
        }
        check(visit.gone, name + " " + seed + ": never leaves");
        check(inView > 6f, name + " " + seed + ": in view ahead only " + inView + " s");
    }

    static double sq(double a) {
        return a * a;
    }
}
