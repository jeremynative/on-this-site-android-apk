package com.nativelongisland.onthissite;

import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Lines the AR world up with true north so a bubble for a nearby place can
 * float in the real direction of that place. ARCore's world has an
 * arbitrary heading; the phone's rotation sensor knows where north is. Each
 * frame compares the camera's heading in both and keeps a smoothed offset.
 *
 * Angles: an AR heading is atan2(x, -z) of a horizontal direction (0 =
 * looking down -Z, increasing clockwise seen from above), the same sense as
 * a compass bearing (0 = north, 90 = east).
 */
final class ArCompass implements SensorEventListener {
    private static final int SAMPLES_NEEDED = 30;
    // ARCore's world keeps its heading while it tracks, so the offset is one number for the
    // visit: it is a long average (about the last 250 looks), not the sensor's latest reading.
    // Indoors the rotation sensor's north swings near metal and wiring; followed closely (the
    // old 0.05 a frame, a third of a second) a find placed at a bad moment came out in the
    // wrong direction.
    private static final int SAMPLES_AVERAGED = 250;
    // Not while turning (over about 2 degrees since the last look): the sensor and ARCore's
    // picture are tens of milliseconds apart, a few degrees in a quick turn.
    private static final float STEADY_DOT = 0.9994f;

    private final float[] rotation = new float[9];
    private boolean haveRotation;
    private float declinationDeg;
    private double sumCos;
    private double sumSin;
    private int samples;
    private float[] lastForward;

    void setLocation(double lat, double lng) {
        declinationDeg = new GeomagneticField((float) lat, (float) lng, 0f, System.currentTimeMillis()).getDeclination();
    }

    void start(SensorManager sensors) {
        Sensor sensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (sensor != null) sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME);
    }

    void stop(SensorManager sensors) {
        if (sensors != null) sensors.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        synchronized (rotation) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values);
            haveRotation = true;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }

    /** How the phone is turned (its axes in a world of east, north and up, by rows), or null before the sensors have said. */
    float[] rotation() {
        synchronized (rotation) {
            return haveRotation ? rotation.clone() : null;
        }
    }

    /** Adds one comparison; cameraForward is the camera's look direction in the AR world. */
    void sample(float[] cameraForward) {
        float[] last = lastForward;
        lastForward = cameraForward.clone();
        if (last != null && last[0] * cameraForward[0] + last[1] * cameraForward[1] + last[2] * cameraForward[2] < STEADY_DOT) return;
        double ar = arHeading(cameraForward);
        Double north = trueHeadingDeg();
        if (Double.isNaN(ar) || north == null) return;
        double offset = Math.toRadians(north) - ar;
        float weight = 1f / (Math.min(samples, SAMPLES_AVERAGED) + 1);
        sumCos = sumCos * (1 - weight) + Math.cos(offset) * weight;
        sumSin = sumSin * (1 - weight) + Math.sin(offset) * weight;
        samples++;
    }

    boolean ready() {
        return samples >= SAMPLES_NEEDED;
    }

    /**
     * After ARCore lost and found its place again (its world may have turned a little): the
     * next looks count for more again, as at the start, without losing readiness.
     */
    void relearn() {
        samples = Math.min(samples, SAMPLES_NEEDED);
    }

    /** How well the looks agree, 0 to 1 (1: every look gave the same north). */
    double agreement() {
        return Math.hypot(sumSin, sumCos);
    }

    /** The AR heading (radians) that points toward a compass bearing. */
    double arHeadingFor(double bearingDeg) {
        return Math.toRadians(bearingDeg) - Math.atan2(sumSin, sumCos);
    }

    /** The compass bearing (degrees) the camera faces, or NaN. */
    double facingDeg(float[] cameraForward) {
        double ar = arHeading(cameraForward);
        if (Double.isNaN(ar) || !ready()) return Double.NaN;
        return (Math.toDegrees(ar + Math.atan2(sumSin, sumCos)) % 360 + 360) % 360;
    }

    /** Heading of a horizontal direction in the AR world, or NaN when looking up or down. */
    static double arHeading(float[] direction) {
        double length = Math.hypot(direction[0], direction[2]);
        return length < 0.5 ? Double.NaN : Math.atan2(direction[0], -direction[2]);
    }

    /** True-north bearing of the back camera from the rotation sensor, or null. */
    private Double trueHeadingDeg() {
        float east;
        float north;
        synchronized (rotation) {
            if (!haveRotation) return null;
            // The back camera looks along the device's -Z axis.
            east = -rotation[2];
            north = -rotation[5];
        }
        if (Math.hypot(east, north) < 0.5) return null;
        return Math.toDegrees(Math.atan2(east, north)) + declinationDeg;
    }
}
