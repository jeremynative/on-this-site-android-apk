package com.nativelongisland.onthissite;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.health.connect.AggregateRecordsGroupedByDurationResponse;
import android.health.connect.AggregateRecordsRequest;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.HealthPermissions;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.DataOrigin;
import android.health.connect.datatypes.StepsRecord;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.OutcomeReceiver;
import android.os.ext.SdkExtensions;
import android.util.Log;
import androidx.annotation.RequiresApi;
import com.google.android.gms.fitness.FitnessLocal;
import com.google.android.gms.fitness.LocalRecordingClient;
import com.google.android.gms.fitness.data.LocalBucket;
import com.google.android.gms.fitness.data.LocalDataPoint;
import com.google.android.gms.fitness.data.LocalDataSet;
import com.google.android.gms.fitness.data.LocalDataType;
import com.google.android.gms.fitness.data.LocalField;
import com.google.android.gms.fitness.request.LocalDataReadRequest;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The steps of the last days, for the page (StepCounter) and for the widget (StepsWidget). They come from two places:
 * Android's own recorder, which counts what this phone feels, and Health Connect, where a watch's app leaves the steps the
 * watch counted (Jeremy, 2026-12-27: his watch had 777 and the app 354). Health Connect counts a step that both felt once;
 * of the two numbers for a day the larger one holds. Only numbers of steps are read, never a place.
 */
final class StepReader {
    private static final String TAG = "OnThisSiteSteps";
    private static final int DAYS = 9;
    private static final String PREFS = "steps";
    private static final String PREF_WATCH = "watch";
    private static final String PREF_ASKED = "watch_asked";
    static final String SAMSUNG_HEALTH = "com.sec.android.app.shealth";

    private StepReader() {}

    static String dayName(long when) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(when));
    }

    static boolean recorderAllowed(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            && context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean healthHere(Context context) {
        return BuildConfig.STEP_COUNTING && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && Health.here(context);
    }

    private static boolean healthAllowed(Context context) {
        return healthHere(context) && context.checkSelfPermission("android.permission.health.READ_STEPS") == PackageManager.PERMISSION_GRANTED;
    }

    /** What the page can offer: "" nothing, "ask" it was not asked yet, "denied", "empty" no watch's app gives steps, "on" one does. */
    static String watch(Context context) {
        if (!healthHere(context)) return "";
        if (!healthAllowed(context)) return prefs(context).getBoolean(PREF_ASKED, false) ? "denied" : "ask";
        return prefs(context).getBoolean(PREF_WATCH, false) ? "on" : "empty";
    }

    static void watchAsked(Context context) {
        prefs(context).edit().putBoolean(PREF_ASKED, true).apply();
    }

    /** The permissions to ask for: the steps, and to read them for the widget while the app is closed, where Android has that. */
    static String[] healthPermissions(Context context) {
        List<String> names = new ArrayList<>();
        names.add("android.permission.health.READ_STEPS");
        try {
            context.getPackageManager().getPermissionInfo("android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND", 0);
            names.add("android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND");
        } catch (PackageManager.NameNotFoundException older) {
            Log.d(TAG, "This Android reads Health Connect only while the app is open.");
        }
        return names.toArray(new String[0]);
    }

    /** Health Connect's page of one app, a watch's or this one, where a person says what it may do; else its first page. */
    static void openHealthConnect(Context context, String app) {
        Intent[] ways = {
            new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, app),
            new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"),
        };
        for (Intent way : ways) {
            try {
                context.startActivity(way);
                return;
            } catch (RuntimeException closed) {
                Log.d(TAG, "Not opened: " + way.getAction());
            }
        }
    }

    /**
     * Asks both at once, and gives { "2026-12-27": 5321 }; null when neither could be read. One that says nothing (Google's
     * recorder does so on a device without a step counter) is not waited for longer than five seconds.
     */
    static void read(Context given, Consumer<JSONObject> answer) {
        Context context = given.getApplicationContext();
        Handler hand = new Handler(Looper.getMainLooper());
        JSONObject[] found = { null };
        int[] waiting = { healthAllowed(context) ? 2 : 1 };
        Runnable end = () -> {
            if (waiting[0] < 0) return;
            waiting[0] = -1;
            answer.accept(found[0]);
        };
        Consumer<JSONObject> take = days -> hand.post(() -> {
            if (waiting[0] < 0) return;
            found[0] = larger(found[0], days);
            if (--waiting[0] == 0) end.run();
        });
        hand.postDelayed(end, 5000);
        if (waiting[0] == 2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Health.read(context, startOfDays(), take);
        readRecorder(context, take);
    }

    /** Of two numbers for a day the larger. Either may be null. */
    static JSONObject larger(JSONObject one, JSONObject other) {
        if (one == null || other == null) return one == null ? other : one;
        JSONObject days = new JSONObject();
        try {
            for (JSONObject side : new JSONObject[] { one, other }) {
                for (Iterator<String> names = side.keys(); names.hasNext(); ) {
                    String day = names.next();
                    days.put(day, Math.max(days.optInt(day), side.optInt(day)));
                }
            }
        } catch (JSONException error) {
            return one;
        }
        return days;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static long startOfDays() {
        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.add(Calendar.DAY_OF_MONTH, -DAYS);
        return start.getTimeInMillis();
    }

    private static void add(JSONObject days, long when, long steps) {
        if (steps <= 0) return;
        String day = dayName(when);
        try {
            days.put(day, days.optLong(day) + steps);
        } catch (JSONException error) {
            Log.w(TAG, "The steps could not be written down.", error);
        }
    }

    // Asking to be counted again changes nothing, and renews what Android would forget after ten days. By the hour, so that a
    // day in which the clocks change still begins at midnight.
    private static void readRecorder(Context context, Consumer<JSONObject> answer) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
            || context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            answer.accept(null);
            return;
        }
        LocalRecordingClient client = FitnessLocal.getLocalRecordingClient(context);
        client.subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .onSuccessTask(nothing -> client.readData(new LocalDataReadRequest.Builder()
                .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
                .bucketByTime(1, TimeUnit.HOURS)
                .setTimeRange(startOfDays(), System.currentTimeMillis(), TimeUnit.MILLISECONDS)
                .build()))
            .addOnSuccessListener(response -> {
                JSONObject days = new JSONObject();
                for (LocalBucket hour : response.getBuckets()) {
                    int steps = 0;
                    for (LocalDataSet set : hour.getDataSets()) {
                        for (LocalDataPoint point : set.getDataPoints()) steps += point.getValue(LocalField.FIELD_STEPS).asInt();
                    }
                    add(days, hour.getStartTime(TimeUnit.MILLISECONDS), steps);
                }
                answer.accept(days);
            })
            .addOnFailureListener(error -> {
                Log.w(TAG, "The phone's recorder could not be read.", error);
                answer.accept(null);
            });
    }

    /** Apart, for phones before Android 14 have none of these classes. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private static final class Health {
        static boolean here(Context context) {
            return context.getSystemService(HealthConnectManager.class) != null;
        }

        static void read(Context context, long start, Consumer<JSONObject> answer) {
            HealthConnectManager manager = context.getSystemService(HealthConnectManager.class);
            if (manager == null || context.checkSelfPermission(HealthPermissions.READ_STEPS) != PackageManager.PERMISSION_GRANTED) {
                answer.accept(null);
                return;
            }
            AggregateRecordsRequest<Long> request = new AggregateRecordsRequest.Builder<Long>(new TimeInstantRangeFilter.Builder()
                .setStartTime(Instant.ofEpochMilli(start))
                .setEndTime(Instant.ofEpochMilli(System.currentTimeMillis()))
                .build()).addAggregationType(StepsRecord.STEPS_COUNT_TOTAL).build();
            try {
                manager.aggregateGroupByDuration(request, Duration.ofHours(1), context.getMainExecutor(),
                    new OutcomeReceiver<List<AggregateRecordsGroupedByDurationResponse<Long>>, HealthConnectException>() {
                        @Override
                        public void onResult(List<AggregateRecordsGroupedByDurationResponse<Long>> hours) {
                            JSONObject days = new JSONObject();
                            boolean watch = false;
                            for (AggregateRecordsGroupedByDurationResponse<Long> hour : hours) {
                                Long steps = hour.get(StepsRecord.STEPS_COUNT_TOTAL);
                                if (steps == null) continue;
                                add(days, hour.getStartTime().toEpochMilli(), steps);
                                // An Android 14 without its later updates can't say which app a step is from; there the
                                // phone's own steps aren't in Health Connect, so whatever is there came from an app.
                                if (SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 10) {
                                    for (DataOrigin from : hour.getDataOrigins(StepsRecord.STEPS_COUNT_TOTAL)) {
                                        // (the phone's own steps come from Android itself)
                                        String app = String.valueOf(from.getPackageName());
                                        if (!"android".equals(app) && !app.startsWith("com.android.healthconnect.phone")) watch = true;
                                    }
                                } else if (steps > 0) {
                                    watch = true;
                                }
                            }
                            prefs(context).edit().putBoolean(PREF_WATCH, watch).apply();
                            answer.accept(days);
                        }

                        @Override
                        public void onError(HealthConnectException error) {
                            // Also while the app is closed, on an Android that lets only an open app read.
                            Log.w(TAG, "Health Connect could not be read: " + error.getErrorCode());
                            answer.accept(null);
                        }
                    });
            } catch (RuntimeException refused) {
                Log.w(TAG, "Health Connect refused.", refused);
                answer.accept(null);
            }
        }
    }
}
