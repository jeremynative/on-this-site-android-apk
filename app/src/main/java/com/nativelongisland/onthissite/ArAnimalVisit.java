package com.nativelongisland.onthissite;

import java.util.Random;

/**
 * One animal's visit in AR (ArAnimals), from coming to going: where it is, which way it faces and how its limbs are at
 * this moment. A land animal walks in from the side, stops to feed or look about, wanders a little, keeps its distance
 * from a visitor who walks up to it, and walks off again. A bird circles in the sky ahead, or crosses it. Places are
 * metres from `home` (a point on the ground ahead, or of the sky), y up, headings radians about y with +x at 0, as
 * the models face. Plain Java, so verify-ar-animals.js can play whole visits without a phone.
 */
final class ArAnimalVisit {
    static final int LAND = 0;
    static final int CIRCLES = 1;
    static final int CROSSES = 2;
    private static final float TURN = (float) (Math.PI * 2);
    private static final float FADE_S = 1.6f;

    /** How one kind of animal lives here: how long it is (metres a model unit), how fast it goes and when it keeps away. */
    static final class Ways {
        int manner = LAND;
        float length = 1f;
        // Metres a second.
        float speed = 0.6f;
        // It moves off when the visitor comes this near (0: it doesn't mind).
        float shy;
        // How far from its first spot it wanders.
        float roam = 1.6f;
        // Birds: how high over the phone, how far ahead, how wide they circle, and how many fly together.
        float height = 12f;
        float ahead = 28f;
        float radius = 8f;
        int flock = 1;
        // How long it stays (seconds).
        float stays = 80f;
    }

    final Ways ways;
    final ArAnimalShape shape;
    private final Random random;
    private final float seed;

    // Where it is now, for the drawing.
    float x;
    float y;
    float z;
    float heading;
    float pitch;
    float roll;
    // How far its body is lifted with its step (metres).
    float rise;
    float alpha;
    float speed;
    final float[] angles = new float[ArAnimalShape.LIMBS];
    float wag;
    float sway;
    float phase;
    boolean gone;

    private float age;
    private float gait;
    private float hurry;
    // Land: where it is going, until when it rests, how often it was startled, and when it began to leave.
    private float toX;
    private float toZ;
    private float restUntil = -1f;
    private boolean running;
    private int startled;
    private float leftAt = -1f;
    private float leaveAfter;
    // Its first spot is `home` itself; the visitor stood here (from home) when it came.
    private final float eyeX;
    private final float eyeZ;
    // Birds: the way round a circle, or the line it crosses along.
    private float round;
    private final float side;
    private float passLeft;
    private float along;
    private float gap;
    private int passes;

    /**
     * eyeX, eyeZ: where the visitor is, from home. side: 1 when it comes from the visitor's right, -1 from the left.
     */
    ArAnimalVisit(Ways ways, ArAnimalShape shape, float eyeX, float eyeZ, float side, long seed) {
        this.ways = ways;
        this.shape = shape;
        this.eyeX = eyeX;
        this.eyeZ = eyeZ;
        this.side = side;
        random = new Random(seed);
        this.seed = random.nextFloat() * 40f;
        gait = this.seed;
        leaveAfter = ways.stays * (0.85f + 0.3f * random.nextFloat());
        float away = Math.max(0.1f, (float) Math.hypot(eyeX, eyeZ));
        // Towards the visitor's right, seen from the visitor looking at home.
        float ahX = -eyeX / away, ahZ = -eyeZ / away;
        float rightX = -ahZ, rightZ = ahX;
        if (ways.manner == LAND) {
            // From just out of view beside its first spot, a little farther off; a slow one from close by.
            float from = Math.min(ways.speed * 7f, Math.max(1.2f, away * 0.75f));
            x = rightX * side * from + ahX * 0.4f;
            z = rightZ * side * from + ahZ * 0.4f;
            heading = (float) Math.atan2(z, -x);
        } else if (ways.manner == CIRCLES) {
            round = (float) Math.atan2(-(rightZ * side), rightX * side);
            circle();
        } else {
            passes = 2;
            startPass(side);
        }
    }

    float seconds() {
        return age;
    }

    boolean leaving() {
        return leftAt >= 0f;
    }

    boolean resting() {
        return ways.manner == LAND && speed < 0.03f;
    }

    /** The visit goes on by some seconds; the visitor is at atX, atZ (from home). */
    void step(float seconds, float atX, float atZ) {
        seconds = Math.min(seconds, 0.1f);
        age += seconds;
        if (ways.manner == LAND) walk(seconds, atX, atZ);
        else fly(seconds);
        limbs(seconds);
    }

    // ---- On the ground ----

    private void walk(float seconds, float atX, float atZ) {
        float near = (float) Math.hypot(x - atX, z - atZ);
        if (leftAt < 0f && age > leaveAfter) leave(atX, atZ);
        if (ways.shy > 0f && near < ways.shy && !running && leftAt < 0f) {
            startled++;
            if (startled > 2) leave(atX, atZ);
            else {
                // Straight away from the visitor, a little to one side.
                float turn = (random.nextFloat() - 0.5f) * 1.1f;
                float dx = (x - atX) / Math.max(near, 0.1f), dz = (z - atZ) / Math.max(near, 0.1f);
                float c = (float) Math.cos(turn), s = (float) Math.sin(turn);
                float far = ways.shy + 1.4f;
                toX = x + (dx * c - dz * s) * far;
                toZ = z + (dx * s + dz * c) * far;
            }
            running = true;
            restUntil = -1f;
        }
        if (leftAt >= 0f && age - leftAt > FADE_S + 3.4f) gone = true;
        float dx = toX - x, dz = toZ - z;
        float left = (float) Math.hypot(dx, dz);
        float wanted = 0f;
        if (age < restUntil && leftAt < 0f) {
            // It feeds or looks about where it stands.
        } else if (left < Math.max(0.08f, ways.length * 0.12f)) {
            if (restUntil < age) {
                boolean first = restUntil < 0f && !running;
                restUntil = age + (first ? 7f : 5f) + random.nextFloat() * 7f;
                running = false;
                wander(atX, atZ);
            }
        } else {
            float turn = angle((float) Math.atan2(-dz, dx) - heading);
            float quick = running ? 4.2f : 2.1f;
            heading += Math.max(-quick, Math.min(quick, turn * 2.6f)) * seconds;
            // It turns before it steps out, and slows as it arrives.
            float facing = Math.max(0f, (float) Math.cos(turn));
            wanted = ways.speed * (running ? 2.3f : 1f) * facing * Math.min(1f, left / (ways.speed * 0.9f) + 0.25f);
        }
        speed += (wanted - speed) * (1f - (float) Math.exp(-(running ? 5f : 3f) * seconds));
        if (wanted == 0f && speed < 0.004f) speed = 0f;
        x += Math.cos(heading) * speed * seconds;
        z -= Math.sin(heading) * speed * seconds;
        float shown = ArAnimalShape.smooth(age / FADE_S);
        if (leftAt >= 0f) shown *= 1f - ArAnimalShape.smooth((age - leftAt - 3.4f) / FADE_S);
        alpha = shown;
    }

    /** The next spot to walk to: near its first one, not under the visitor's feet, and not behind the first spot's line. */
    private void wander(float atX, float atZ) {
        float clear = Math.max(ways.shy + 0.5f, 1.5f);
        for (int tries = 0; tries < 14; tries++) {
            float way = random.nextFloat() * TURN;
            float far = ways.roam * (0.35f + 0.65f * random.nextFloat());
            toX = (float) Math.cos(way) * far;
            toZ = (float) Math.sin(way) * far;
            if (Math.hypot(toX - atX, toZ - atZ) > clear && Math.hypot(toX - x, toZ - z) > ways.length * 0.6f) return;
        }
        toX = x;
        toZ = z;
    }

    /** Off to the side it came to face, away from the visitor. */
    private void leave(float atX, float atZ) {
        leftAt = age;
        restUntil = -1f;
        float dx = x - atX, dz = z - atZ;
        float away = Math.max(0.1f, (float) Math.hypot(dx, dz));
        dx /= away;
        dz /= away;
        toX = x + (-dz * -side * 0.9f + dx * 0.6f) * 12f;
        toZ = z + (dx * -side * 0.9f + dz * 0.6f) * 12f;
    }

    // ---- In the sky ----

    private void circle() {
        float drift = 0.25f * age * side;
        float away = Math.max(0.1f, (float) Math.hypot(eyeX, eyeZ));
        x = ways.radius * (float) Math.cos(round) + eyeZ / away * drift;
        z = -ways.radius * (float) Math.sin(round) - eyeX / away * drift;
        y = 0.9f * (float) Math.sin(age * 0.31f + seed);
        heading = round + side * TURN / 4f;
    }

    // One crossing: from far off on one side of the view to nearer on the other, seen the longer for coming towards the visitor
    // (in shares of `ahead`: how far it goes across, and from how much farther to how much nearer).
    private static final float ACROSS = 1.1f;
    private static final float FROM_FAR = 0.9f;
    private static final float TO_NEAR = -0.45f;

    private void startPass(float from) {
        along = 0f;
        passLeft = from;
    }

    private float crossing() {
        return ways.ahead * (float) Math.hypot(ACROSS, FROM_FAR - TO_NEAR);
    }

    private void fly(float seconds) {
        speed = ways.speed;
        if (ways.manner == CIRCLES) {
            round += side * ways.speed / ways.radius * seconds;
            circle();
            float bank = (float) Math.atan(ways.speed * ways.speed / (ways.radius * 9.8f));
            roll = -side * bank;
            pitch = 0.04f * (float) Math.sin(age * 0.5f);
            float ends = leaveAfter - 3f;
            alpha = ArAnimalShape.smooth(age / 3f) * (1f - ArAnimalShape.smooth((age - ends) / 3f));
            if (age > leaveAfter) gone = true;
            return;
        }
        if (gap > 0f) {
            gap -= seconds;
            alpha = 0f;
            if (gap <= 0f) startPass(-passLeft);
            return;
        }
        along += ways.speed * seconds;
        float whole = crossing();
        float t = along / whole;
        if (t >= 1f) {
            if (--passes <= 0) gone = true;
            else gap = 6f + 6f * random.nextFloat();
            alpha = 0f;
            return;
        }
        float away = Math.max(0.1f, (float) Math.hypot(eyeX, eyeZ));
        float ahX = -eyeX / away, ahZ = -eyeZ / away;
        float rightX = -ahZ, rightZ = ahX;
        float across = passLeft * ways.ahead * ACROSS * (0.5f - t);
        float deep = ways.ahead * (FROM_FAR + (TO_NEAR - FROM_FAR) * t);
        x = rightX * across + ahX * deep;
        z = rightZ * across + ahZ * deep;
        y = 0.7f * (float) Math.sin(age * 0.5f + seed);
        float wayX = -passLeft * rightX * ACROSS + ahX * (TO_NEAR - FROM_FAR);
        float wayZ = -passLeft * rightZ * ACROSS + ahZ * (TO_NEAR - FROM_FAR);
        heading = (float) Math.atan2(-wayZ, wayX);
        roll = 0.05f * (float) Math.sin(age * 0.7f);
        pitch = 0.03f * (float) Math.sin(age * 0.5f);
        alpha = ArAnimalShape.smooth(t * whole / (ways.speed * 2f)) * ArAnimalShape.smooth((1f - t) * whole / (ways.speed * 2f));
    }

    /** Where the k-th bird of a flock flies from the first (metres: back along the way it goes, and to its right). */
    static float[] place(int k, float length) {
        int rank = (k + 1) / 2;
        int hand = k % 2 == 0 ? 1 : -1;
        return new float[] {rank * length * 1.5f + (k % 3) * 0.12f * length, hand * rank * length * 1.7f};
    }

    // ---- Its limbs ----

    private static float pulse(float from, float to, float t) {
        float soft = (to - from) * 0.25f;
        return ArAnimalShape.smooth((t - from) / soft) * (1f - ArAnimalShape.smooth((t - (to - soft)) / soft));
    }

    /** As the headset map's animals move theirs (quest-animals.js): the legs turn as far as the body has come. */
    private void limbs(float seconds) {
        java.util.Arrays.fill(angles, 0f);
        float beat = age + seed;
        rise = 0f;
        if (ways.manner != LAND) {
            wings(beat, angles);
            rise = flap(beat) * -0.07f * ways.length;
            return;
        }
        float step = shape.stride > 0f ? Math.min(14f * seconds, speed * seconds / (ways.length * shape.stride) * TURN) : 0f;
        gait += step;
        hurry += (Math.max(0f, Math.min(1f, step / Math.max(seconds, 1e-3f) / 3f)) - hurry) * (1f - (float) Math.exp(-4f * seconds));
        float swing = (float) Math.sin(gait);
        float quiet = 1f - hurry;
        float look = beat % 19f / 19f;
        pitch = 0f;
        if (shape.gait == ArAnimalShape.HOPS) {
            angles[1] = angles[2] = 0.7f * swing * hurry;
            angles[3] = angles[4] = -0.8f * swing * hurry;
            rise = 0.22f * Math.max(swing, 0f) * hurry * ways.length;
            pitch = 0.2f * (float) Math.cos(gait) * hurry;
            angles[6] = 0.06f * (float) Math.sin(beat * 1.1f) - 0.28f * pulse(0.2f, 0.5f, look) * quiet;
        } else if (shape.wave[0] != 0f) {
            sway = shape.wave[0] * (0.35f + 0.65f * hurry);
            phase += (0.5f + 6f * hurry) * seconds;
        } else {
            float far = (ways.speed < 0.2f ? 0.35f : shape.high < 0.9f && shape.stride < 0.41f ? 0.6f : 0.46f) * hurry;
            angles[1] = far * swing;
            angles[2] = -far * swing;
            angles[3] = -far * swing;
            angles[4] = far * swing;
            rise = 0.012f * Math.abs((float) Math.cos(gait)) * hurry * ways.length;
            // Now and then it bends its head to the ground.
            angles[6] = 0.04f * (float) Math.sin(gait * 2f) * hurry
                + (0.05f * (float) Math.sin(beat * 0.8f) - 0.42f * pulse(0.15f, 0.4f, look) - 0.3f * pulse(0.6f, 0.72f, look)) * quiet;
            angles[5] = 0.12f * (float) Math.sin(beat * 0.6f) * quiet;
        }
    }

    private float flap(float beat) {
        float rest = shape.beat[2] > 0f ? ArAnimalShape.smooth(((float) Math.sin(beat * 0.55f) + (shape.beat[2] - 0.5f) * 1.6f) / 0.5f) : 0f;
        return (float) Math.sin(beat * shape.beat[0]) * shape.beat[1] * (1f - rest);
    }

    /** A flying bird's wings, head and tail at a moment (a flock's birds each have their own). */
    void wings(float beat, float[] into) {
        float flap = flap(beat) + 0.1f;
        into[7] = flap;
        into[8] = -flap;
        into[6] = 0.06f * (float) Math.sin(beat * 0.7f);
        into[5] = 0.08f * (float) Math.sin(beat * 0.9f);
    }

    private static float angle(float a) {
        return (float) Math.atan2(Math.sin(a), Math.cos(a));
    }
}
