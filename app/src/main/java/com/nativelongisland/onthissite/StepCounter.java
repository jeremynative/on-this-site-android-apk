package com.nativelongisland.onthissite;

import android.content.pm.PackageManager;
import android.os.Build;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.fitness.FitnessLocal;
import com.google.android.gms.fitness.LocalRecordingClient;
import com.google.android.gms.fitness.data.LocalDataType;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Counts steps for Stephen Talkhouse's walk on a contributor's page (web: assets/js/talkhouse-walk.js).
 * Android keeps the count itself, on the phone, for ten days, once the person has pressed "Start the walk" and allowed
 * physical activity; the app only reads it (StepReader). Nothing here knows where anybody is.
 */
final class StepCounter {
    private final MainActivity activity;

    StepCounter(MainActivity activity) {
        this.activity = activity;
    }

    /** Whether this phone can count for the walk: the page offers it only then. */
    boolean available() {
        return BuildConfig.STEP_COUNTING
            && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            // (the test build goes on without a counter, so that the question and the answer can be tried on a tablet)
            && (BuildConfig.DEBUG || activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER))
            && GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(
                activity, LocalRecordingClient.LOCAL_RECORDING_CLIENT_MIN_VERSION_CODE) == ConnectionResult.SUCCESS;
    }

    /**
     * "ask": for the permission, then read. "read": what was counted. "stop": count no more. "watch": ask for the steps a
     * watch's app left in Health Connect. "share" and "allow": open Health Connect, where that app or this one is allowed to.
     * "samsung": open Samsung Health. "widget": put the widget on the home screen.
     */
    void run(String what) {
        if ("watch".equals(what)) {
            if ("ask".equals(StepReader.watch(activity))) activity.requestHealthPermission();
            else read();
        } else if ("allow".equals(what) || "share".equals(what)) {
            StepReader.openHealthConnect(activity);
        } else if ("samsung".equals(what)) {
            StepReader.openSamsungHealth(activity);
        } else if ("widget".equals(what)) {
            StepsWidget.offer(activity);
        } else if (!available()) {
            answer("none", null);
        } else if ("stop".equals(what)) {
            StepsWidget.forgetSteps(activity);
            FitnessLocal.getLocalRecordingClient(activity).unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA)
                .addOnCompleteListener(task -> answer("off", null));
        } else if ("ask".equals(what) && !StepReader.recorderAllowed(activity)) {
            activity.requestStepPermission();
        } else {
            read();
        }
    }

    void permissionAnswered() {
        if (StepReader.recorderAllowed(activity)) read();
        else answer("denied", null);
    }

    /** Health Connect answers a second refusal without asking: the page then shows the way to its settings. */
    void watchAnswered() {
        StepReader.watchAsked(activity);
        read();
    }

    private void read() {
        if (!StepReader.recorderAllowed(activity)) {
            answer("off", null);
            return;
        }
        StepReader.read(activity, days -> {
            if (days != null) StepsWidget.takeSteps(activity, days);
            answer(days == null ? "none" : "on", days);
        });
    }

    private void answer(String state, JSONObject days) {
        JSONObject words = new JSONObject();
        try {
            words.put("state", state);
            words.put("days", days == null ? new JSONObject() : days);
            words.put("watch", StepReader.watch(activity));
            words.put("samsung", StepReader.samsungShares(activity));
            words.put("widget", StepsWidget.canOffer(activity) ? "add" : "");
        } catch (JSONException error) {
            return;
        }
        activity.tellPage("window.NLI_WALK_STEPS&&window.NLI_WALK_STEPS(" + words + ")");
    }
}
