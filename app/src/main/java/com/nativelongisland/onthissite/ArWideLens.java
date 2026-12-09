package com.nativelongisland.onthissite;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Build;
import android.util.Size;
import android.util.SizeF;

import com.google.ar.core.Pose;

import java.util.Locale;

/**
 * The phone's ultrawide (".6" on a Galaxy S25, ".5" on a Pixel) beside the main lens (1×), in
 * full AR that still tracks: ARCore keeps watching through the main lens while the ultrawide's
 * own picture streams beside it from the same camera (ArSharedCamera), and the scene is drawn
 * from where ARCore says the phone is, moved to the ultrawide's own spot on the phone.
 *
 * That needs a back camera that is a logical camera (the main lens and the ultrawide together,
 * as Android 9 and later describe them), where the ultrawide is one of its physical lenses. This
 * finds it, its picture's size and field of view, and where it sits against the main lens.
 */
final class ArWideLens {
    private static final String TAG = "OnThisSiteAR";

    /** The ultrawide: its camera, picture and place on the phone. */
    static final class Lens {
        /** The logical camera ARCore should use, and the ultrawide among its lenses. */
        final String cameraId;
        final String physicalId;
        /** The ultrawide against the main lens's view (0.6 on the S25), for its label. */
        final float factor;
        /** The stream's size, sensor side up (width the long side). */
        final Size size;
        /** Half-angle tangents of the stream's picture, along its long and short sides. */
        final float tanLong;
        final float tanShort;
        /**
         * The ultrawide's camera in ARCore's camera frame (Camera.getPose(): +X right along the
         * picture as read out, +Y up, looking along -Z): where it sits and how it is turned.
         */
        final Pose offset;
        /** The ultrawide's whole picture on its sensor, asked for in each request (else a camera may crop it to the main lens's view). */
        final Rect activeArray;

        Lens(String cameraId, String physicalId, float factor, Size size, float tanLong, float tanShort, Pose offset, Rect activeArray) {
            this.cameraId = cameraId;
            this.physicalId = physicalId;
            this.factor = factor;
            this.size = size;
            this.tanLong = tanLong;
            this.tanShort = tanShort;
            this.offset = offset;
            this.activeArray = activeArray;
        }

        /** ".6", as a phone's camera labels its ultrawide. */
        String label() {
            float rounded = Math.round(factor * 10f) / 10f;
            String text = String.valueOf(rounded);
            if (text.startsWith("0.")) text = text.substring(1);
            if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
            return text;
        }

        @Override public String toString() {
            float[] at = offset.getTranslation();
            float[] turn = offset.getRotationQuaternion();
            double degrees = Math.toDegrees(2 * Math.acos(Math.min(1.0, Math.abs(turn[3]))));
            return String.format(Locale.US, "camera %s lens %s (%sx) %dx%d, %.1f by %.1f degrees, %.1f cm from the main lens (%.1f, %.1f, %.1f), turned %.2f degrees",
                cameraId, physicalId, label(), size.getWidth(), size.getHeight(),
                Math.toDegrees(2 * Math.atan(tanLong)), Math.toDegrees(2 * Math.atan(tanShort)),
                100 * Math.sqrt(at[0] * at[0] + at[1] * at[1] + at[2] * at[2]), 100 * at[0], 100 * at[1], 100 * at[2], degrees);
        }
    }

    /**
     * The ultrawide of the phone's first back camera (the one ARCore uses), when that camera is a
     * logical camera with one; else null. screenAspect is the screen's long side over its short
     * side: the stream is chosen to fill it with few pixels lost. Android 10 or later (the camera
     * is asked whether it can stream ARCore's pictures and this one at once).
     */
    static Lens find(Context context, float screenAspect) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null;
        CameraManager manager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
        if (manager == null) return null;
        try {
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics logical = manager.getCameraCharacteristics(id);
                Integer facing = logical.get(CameraCharacteristics.LENS_FACING);
                if (facing == null || facing != CameraCharacteristics.LENS_FACING_BACK || !backwardCompatible(logical)) continue;
                // ARCore takes the first back camera; only its lenses count.
                return logicalWide(manager, id, logical, screenAspect);
            }
        } catch (Exception error) {
            android.util.Log.w(TAG, "AR wide lens: can't read the cameras: " + error);
        }
        return null;
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.Q)
    private static Lens logicalWide(CameraManager manager, String id, CameraCharacteristics logical, float screenAspect) throws Exception {
        float[] mainTan = tangents(logical);
        java.util.Set<String> lenses = logical.getPhysicalCameraIds();
        if (mainTan == null || lenses.size() < 2) return null;
        // The main lens: the one that sees as the logical camera does at 1×. The ultrawide: the
        // widest, if it sees at least a fifth wider.
        String mainId = null;
        CameraCharacteristics main = null;
        float mainMiss = Float.MAX_VALUE;
        String wideId = null;
        CameraCharacteristics wide = null;
        float[] wideTan = null;
        for (String lens : lenses) {
            CameraCharacteristics one = manager.getCameraCharacteristics(lens);
            float[] tan = tangents(one);
            if (tan == null) continue;
            float miss = Math.abs(tan[0] - mainTan[0]);
            if (miss < mainMiss) {
                mainMiss = miss;
                mainId = lens;
                main = one;
            }
            if (tan[0] >= mainTan[0] * 1.2f && (wideTan == null || tan[0] > wideTan[0])) {
                wideId = lens;
                wide = one;
                wideTan = tan;
            }
        }
        if (wide == null || main == null || mainId.equals(wideId)) return null;
        StreamConfigurationMap map = wide.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        Size size = streamSize(map == null ? null : map.getOutputSizes(SurfaceTexture.class), screenAspect);
        if (size == null) return null;
        // The camera crops its picture to the stream's shape, about the middle.
        float aspect = (float) size.getWidth() / size.getHeight();
        float tanLong = wideTan[0];
        float tanShort = wideTan[0] / aspect;
        if (tanShort > wideTan[1]) {
            tanShort = wideTan[1];
            tanLong = wideTan[1] * aspect;
        }
        Pose offset = offset(main, wide);
        if (offset == null) return null;
        Rect active = wide.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        Rect whole = active == null ? null : new Rect(0, 0, active.width(), active.height());
        return new Lens(id, wideId, mainTan[0] / wideTan[0], size, tanLong, tanShort, offset, whole);
    }

    /**
     * The ultrawide's camera in ARCore's camera frame, from where Android says each lens sits
     * (android.lens.poseTranslation, in the phone's axes) and how it is turned (poseRotation: p'
     * = R p from the phone's axes into the lens's, +X along the picture, +Y down it, +Z out).
     * ARCore's frame is the main lens's with Y and Z flipped (F). Null without both lenses' poses.
     */
    private static Pose offset(CameraCharacteristics main, CameraCharacteristics wide) {
        float[] mainAt = main.get(CameraCharacteristics.LENS_POSE_TRANSLATION);
        float[] wideAt = wide.get(CameraCharacteristics.LENS_POSE_TRANSLATION);
        float[] mainTurn = main.get(CameraCharacteristics.LENS_POSE_ROTATION);
        float[] wideTurn = wide.get(CameraCharacteristics.LENS_POSE_ROTATION);
        if (mainAt == null || wideAt == null || mainTurn == null || wideTurn == null || mainAt.length < 3 || wideAt.length < 3
            || mainTurn.length < 4 || wideTurn.length < 4) return null;
        float[] rMain = rotation(mainTurn);
        float[] rWide = rotation(wideTurn);
        // Where the ultrawide sits, in ARCore's frame: F · Rmain · (wideAt − mainAt).
        float[] apart = {wideAt[0] - mainAt[0], wideAt[1] - mainAt[1], wideAt[2] - mainAt[2]};
        float[] inMain = times(rMain, apart);
        float[] at = {inMain[0], -inMain[1], -inMain[2]};
        // How it is turned, in ARCore's frame: F · Rmain · Rwideᵀ · F.
        float[] turn = new float[9];
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                float sum = 0f;
                for (int k = 0; k < 3; k++) sum += rMain[row * 3 + k] * rWide[col * 3 + k];
                float sign = (row == 0 ? 1f : -1f) * (col == 0 ? 1f : -1f);
                turn[row * 3 + col] = sign * sum;
            }
        }
        return new Pose(at, quaternion(turn));
    }

    /** A 3×3 rotation, row by row, from Android's quaternion (x, y, z, w). */
    private static float[] rotation(float[] q) {
        float x = q[0], y = q[1], z = q[2], w = q[3];
        return new float[] {
            1 - 2 * y * y - 2 * z * z, 2 * x * y - 2 * z * w, 2 * x * z + 2 * y * w,
            2 * x * y + 2 * z * w, 1 - 2 * x * x - 2 * z * z, 2 * y * z - 2 * x * w,
            2 * x * z - 2 * y * w, 2 * y * z + 2 * x * w, 1 - 2 * x * x - 2 * y * y};
    }

    private static float[] times(float[] r, float[] v) {
        return new float[] {
            r[0] * v[0] + r[1] * v[1] + r[2] * v[2],
            r[3] * v[0] + r[4] * v[1] + r[5] * v[2],
            r[6] * v[0] + r[7] * v[1] + r[8] * v[2]};
    }

    /** A rotation's quaternion (x, y, z, w) from a 3×3 matrix, row by row. */
    private static float[] quaternion(float[] m) {
        float trace = m[0] + m[4] + m[8];
        float x, y, z, w;
        if (trace > 0f) {
            float t = (float) Math.sqrt(trace + 1f) * 2f;
            w = 0.25f * t;
            x = (m[7] - m[5]) / t;
            y = (m[2] - m[6]) / t;
            z = (m[3] - m[1]) / t;
        } else if (m[0] > m[4] && m[0] > m[8]) {
            float t = (float) Math.sqrt(1f + m[0] - m[4] - m[8]) * 2f;
            w = (m[7] - m[5]) / t;
            x = 0.25f * t;
            y = (m[1] + m[3]) / t;
            z = (m[2] + m[6]) / t;
        } else if (m[4] > m[8]) {
            float t = (float) Math.sqrt(1f + m[4] - m[0] - m[8]) * 2f;
            w = (m[2] - m[6]) / t;
            x = (m[1] + m[3]) / t;
            y = 0.25f * t;
            z = (m[5] + m[7]) / t;
        } else {
            float t = (float) Math.sqrt(1f + m[8] - m[0] - m[4]) * 2f;
            w = (m[3] - m[1]) / t;
            x = (m[2] + m[6]) / t;
            y = (m[5] + m[7]) / t;
            z = 0.25f * t;
        }
        float length = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        return new float[] {x / length, y / length, z / length, w / length};
    }

    /**
     * The stream: no wider in shape than the screen (so the screen is filled along its length and
     * keeps the lens's whole height), as wide in shape as that allows (fewer pixels cut off at the
     * sides), about 1080 across.
     */
    private static Size streamSize(Size[] sizes, float screenAspect) {
        if (sizes == null || sizes.length == 0) return null;
        Size best = null;
        float bestAspect = 0f;
        int bestMiss = Integer.MAX_VALUE;
        for (Size size : sizes) {
            int longSide = Math.max(size.getWidth(), size.getHeight());
            int shortSide = Math.min(size.getWidth(), size.getHeight());
            if (longSide > 2560 || shortSide < 720) continue;
            float aspect = (float) longSide / shortSide;
            if (aspect > screenAspect + 0.02f) continue;
            float roundedAspect = Math.round(aspect * 100f) / 100f;
            int miss = Math.abs(shortSide - 1080);
            if (best == null || roundedAspect > bestAspect || (roundedAspect == bestAspect && miss < bestMiss)) {
                best = size;
                bestAspect = roundedAspect;
                bestMiss = miss;
            }
        }
        if (best != null) return best;
        // None of those: the largest up to 1920 across.
        for (Size size : sizes) {
            if (Math.max(size.getWidth(), size.getHeight()) > 1920) continue;
            if (best == null || size.getWidth() * size.getHeight() > best.getWidth() * best.getHeight()) best = size;
        }
        return best;
    }

    /** Half-angle tangents of the camera's whole picture at 1×, along the sensor's width and height. */
    private static float[] tangents(CameraCharacteristics camera) {
        Rect active = camera.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if (active == null || active.width() <= 0 || active.height() <= 0) return null;
        float[] intrinsics = camera.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION);
        if (intrinsics != null && intrinsics.length >= 2 && intrinsics[0] > 1f && intrinsics[1] > 1f) {
            Rect array = camera.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE);
            if (array == null || array.width() <= 0) array = active;
            return new float[] {array.width() / 2f / intrinsics[0], array.height() / 2f / intrinsics[1]};
        }
        float[] focal = camera.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
        SizeF physical = camera.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        Size pixels = camera.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
        if (focal == null || focal.length == 0 || focal[0] <= 0f || physical == null || pixels == null || pixels.getWidth() <= 0) return null;
        float width = physical.getWidth() * active.width() / pixels.getWidth();
        float height = physical.getHeight() * active.height() / pixels.getHeight();
        return new float[] {width / 2f / focal[0], height / 2f / focal[0]};
    }

    private static boolean backwardCompatible(CameraCharacteristics camera) {
        int[] capabilities = camera.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
        if (capabilities == null) return false;
        for (int capability : capabilities) {
            if (capability == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) return true;
        }
        return false;
    }
}
