package com.nativelongisland.onthissite;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.fitness.FitnessLocal;
import com.google.android.gms.fitness.LocalRecordingClient;
import com.google.android.gms.fitness.data.LocalDataType;
import com.google.android.gms.wearable.Node;
import java.lang.ref.WeakReference;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Counts steps for Stephen Talkhouse's walk on a contributor's page (web: assets/js/talkhouse-walk.js).
 * Android keeps the count itself, on the phone, for ten days, once the person has pressed "Start the walk" and allowed
 * physical activity; the app only reads it (StepReader). Nothing here knows where anybody is.
 */
final class StepCounter {
    private final MainActivity activity;
    private Intent appsToConnect;
    // The page on the screen, for a watch that is allowed to send its steps this very moment (WatchSteps).
    private static WeakReference<StepCounter> latest = new WeakReference<>(null);
    // What became of the last press on "Connect my watch": "opened", "away" or "".
    private String onWatch = "";
    private Node watch;

    StepCounter(MainActivity activity) {
        this.activity = activity;
        latest = new WeakReference<>(this);
    }

    /** The watch sent steps, or began or ended to: the page says so at once. */
    static void watchChanged() {
        StepCounter counter = latest.get();
        if (counter == null || !MainActivity.inFront) return;
        counter.activity.runOnUiThread(() -> {
            counter.onWatch = "";
            if (counter.available()) counter.read();
        });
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
     * watch's app left in Health Connect. "share": Android's list of apps that can leave steps there, or Health Connect itself
     * where Android has no such list. "allow": Health Connect, where this app is allowed to read them.
     * "samsung": open Samsung Health. "widget": put the widget on the home screen. "mywatch": open the question on the watch
     * that has our own app.
     */
    void run(String what) {
        if ("watch".equals(what)) {
            if ("ask".equals(watch())) activity.requestHealthPermission();
            else read();
        } else if ("share".equals(what) && appsToConnect != null) {
            activity.connectHealthApps(appsToConnect);
        } else if ("allow".equals(what) || "share".equals(what)) {
            StepReader.openHealthConnect(activity);
        } else if ("samsung".equals(what)) {
            StepReader.openSamsungHealth(activity);
        } else if ("widget".equals(what)) {
            StepsWidget.offer(activity);
        } else if (!available()) {
            answer("none", null);
        } else if ("mywatch".equals(what)) {
            WatchApp.askForSteps(activity.getApplicationContext(), opened -> {
                onWatch = opened ? "opened" : "away";
                read();
            });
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

    /** Back from Android's list of apps; `some` when at least one was switched on there. */
    void appsAnswered(boolean some) {
        if (some) StepReader.appConnected(activity);
        read();
    }

    // Whoever refused once is asked again on a press; only after a second refusal Android doesn't show its question any more.
    private String watch() {
        String state = StepReader.watch(activity);
        return "denied".equals(state) && activity.shouldShowRequestPermissionRationale("android.permission.health.READ_STEPS") ? "ask" : state;
    }

    private void read() {
        if (!StepReader.recorderAllowed(activity)) {
            answer("off", null);
            return;
        }
        WatchSteps.ask(activity.getApplicationContext());
        StepReader.read(activity, days -> {
            if (days != null) StepsWidget.takeSteps(activity, days);
            StepReader.appsToConnect(activity, screen -> {
                appsToConnect = screen;
                WatchApp.withSteps(activity.getApplicationContext(), node -> {
                    watch = node;
                    answer(days == null ? "none" : "on", days);
                });
            });
        });
    }

    private void answer(String state, JSONObject days) {
        JSONObject words = new JSONObject();
        try {
            words.put("state", state);
            words.put("days", days == null ? new JSONObject() : days);
            words.put("watch", watch());
            words.put("connect", appsToConnect != null);
            words.put("connected", StepReader.connected(activity));
            words.put("from", StepReader.fromWatch());
            words.put("ours", WatchSteps.ofWatch(activity));
            words.put("began", WatchSteps.beganToday(activity));
            words.put("mine", WatchSteps.linked(activity) ? "linked" : !onWatch.isEmpty() ? onWatch : watch != null ? "near" : "");
            words.put("name", watch == null ? "" : watch.getDisplayName());
            words.put("samsung", StepReader.samsungShares(activity));
            words.put("widget", StepsWidget.canOffer(activity) ? "add" : "");
        } catch (JSONException error) {
            return;
        }
        activity.tellPage("window.NLI_WALK_STEPS&&window.NLI_WALK_STEPS(" + words + ")");
    }
}
