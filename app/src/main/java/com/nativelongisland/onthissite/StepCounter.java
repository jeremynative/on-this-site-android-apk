package com.nativelongisland.onthissite;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.fitness.FitnessLocal;
import com.google.android.gms.fitness.LocalRecordingClient;
import com.google.android.gms.fitness.data.LocalBucket;
import com.google.android.gms.fitness.data.LocalDataPoint;
import com.google.android.gms.fitness.data.LocalDataSet;
import com.google.android.gms.fitness.data.LocalDataType;
import com.google.android.gms.fitness.data.LocalField;
import com.google.android.gms.fitness.request.LocalDataReadRequest;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Counts steps for Stephen Talkhouse's walk on a contributor's page (web: assets/js/talkhouse-walk.js).
 * Android keeps the count itself, on the phone, for ten days, once the person has pressed "Start the walk" and allowed
 * physical activity; the app only reads it while it is open. Nothing here knows where anybody is.
 */
final class StepCounter {
    private static final String TAG = "OnThisSiteSteps";
    private static final int DAYS = 9;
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

    private boolean allowed() {
        return activity.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    /** "ask": for the permission, then read. "read": what was counted. "stop": count no more. */
    void run(String what) {
        if (!available()) {
            answer("none", null);
        } else if ("stop".equals(what)) {
            FitnessLocal.getLocalRecordingClient(activity).unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA)
                .addOnCompleteListener(task -> answer("off", null));
        } else if ("ask".equals(what) && !allowed()) {
            activity.requestStepPermission();
        } else {
            read();
        }
    }

    void permissionAnswered() {
        if (allowed()) read();
        else answer("denied", null);
    }

    // Asking to be counted again changes nothing, and renews what Android would forget after ten days.
    private void read() {
        if (activity.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            answer("off", null);
            return;
        }
        LocalRecordingClient client = FitnessLocal.getLocalRecordingClient(activity);
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.add(Calendar.DAY_OF_MONTH, -DAYS);
        client.subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .onSuccessTask(nothing -> client.readData(new LocalDataReadRequest.Builder()
                .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
                .bucketByTime(1, TimeUnit.HOURS)
                .setTimeRange(start.getTimeInMillis(), System.currentTimeMillis(), TimeUnit.MILLISECONDS)
                .build()))
            .addOnSuccessListener(response -> {
                // By the hour, so that a day in which the clocks change still begins at midnight.
                SimpleDateFormat dayName = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                JSONObject days = new JSONObject();
                try {
                    for (LocalBucket hour : response.getBuckets()) {
                        int steps = 0;
                        for (LocalDataSet set : hour.getDataSets()) {
                            for (LocalDataPoint point : set.getDataPoints()) steps += point.getValue(LocalField.FIELD_STEPS).asInt();
                        }
                        String day = dayName.format(new Date(hour.getStartTime(TimeUnit.MILLISECONDS)));
                        if (steps > 0) days.put(day, days.optInt(day) + steps);
                    }
                } catch (JSONException error) {
                    Log.w(TAG, "The steps could not be written down.", error);
                }
                answer("on", days);
            })
            .addOnFailureListener(error -> {
                Log.w(TAG, "The steps could not be read.", error);
                answer("none", null);
            });
    }

    private void answer(String state, JSONObject days) {
        JSONObject words = new JSONObject();
        try {
            words.put("state", state);
            words.put("days", days == null ? new JSONObject() : days);
        } catch (JSONException error) {
            return;
        }
        activity.tellPage("window.NLI_WALK_STEPS&&window.NLI_WALK_STEPS(" + words + ")");
    }
}
