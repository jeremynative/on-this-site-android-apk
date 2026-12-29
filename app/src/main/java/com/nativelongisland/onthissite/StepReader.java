package com.nativelongisland.onthissite;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.health.connect.AggregateRecordsGroupedByPeriodResponse;
import android.health.connect.AggregateRecordsRequest;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.HealthPermissions;
import android.health.connect.LocalTimeRangeFilter;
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
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The steps of the last days, for the page (StepCounter), the widget (StepsWidget) and the website (StepsTeller). They come
 * from three places: Android's own recorder, which counts what this phone feels, Health Connect, where a watch's app leaves
 * the steps the watch counted (Jeremy, 2026-12-27: his watch had 777 and the app 354), and our own app on the watch, which
 * sends them at once (WatchSteps). Of all the numbers for a day the largest holds, so a step that both felt counts once.
 * Only numbers of steps are read, never a place.
 */
final class StepReader {
    private static final String TAG = "OnThisSiteSteps";
    private static final int DAYS = 9;
    private static final String PREFS = "steps";
    private static final String PREF_WATCH = "watch";
    private static final String PREF_ASKED = "watch_asked";
    private static final String PREF_CONNECTED = "watch_connected";
    private static final String SAMSUNG_HEALTH = "com.sec.android.app.shealth";

    // Today's steps of the app that a watch leaves them with: { "name": "Samsung Health", "steps": 3195 }.
    private static volatile JSONObject fromWatch;

    private StepReader() {}

    /** What a watch's app brought today, so that the page can say that it works; null before the first steps came. */
    static JSONObject fromWatch() {
        return fromWatch;
    }

    static String dayName(long when) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(when));
    }

    static boolean recorderAllowed(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            && context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean healthHere(Context context) {
        return BuildConfig.HEALTH_CONNECT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && Health.here(context);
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

    /**
     * Whether Samsung Health, the app of a Samsung watch, may leave its steps in Health Connect: "yes", "no", or "" where it
     * isn't on this phone. It begins with "no", and nothing says so to whoever wears the watch (Jeremy's S25, 2026-12-27).
     */
    static String samsungShares(Context context) {
        PackageManager apps = context.getPackageManager();
        if (!healthHere(context) || apps.getLaunchIntentForPackage(SAMSUNG_HEALTH) == null) return "";
        return apps.checkPermission("android.permission.health.WRITE_STEPS", SAMSUNG_HEALTH) == PackageManager.PERMISSION_GRANTED ? "yes" : "no";
    }

    /**
     * Android's own screen "Sync your apps and devices": the apps that can share steps, a watch's among them, each with its
     * switch (Jeremy, 2026-12-27, on the way through Health Connect's settings: "i was confused"). Gives null where Android
     * doesn't have it, where no app is left to switch on, or before this app may read steps.
     */
    static void appsToConnect(Context context, Consumer<Intent> answer) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && healthAllowed(context)) Health.appsToConnect(context, answer);
        else answer.accept(null);
    }

    /** Samsung Health hands over what it has once it is opened after the permission was given. */
    static void openSamsungHealth(Context context) {
        Intent open = context.getPackageManager().getLaunchIntentForPackage(SAMSUNG_HEALTH);
        if (open != null) context.startActivity(open);
    }

    static void watchAsked(Context context) {
        prefs(context).edit().putBoolean(PREF_ASKED, true).apply();
    }

    /** Whether an app was switched on in Android's list: its first steps can take half an hour, so the page must know. */
    static boolean connected(Context context) {
        return healthAllowed(context) && prefs(context).getBoolean(PREF_CONNECTED, false);
    }

    static void appConnected(Context context) {
        prefs(context).edit().putBoolean(PREF_CONNECTED, true).apply();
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

    /**
     * Health Connect's first page, for phones without the screen above. Android opens the page of a single app only for
     * itself, so the card on the website says what to press there; so it begins on that page each time, not where it was
     * left. In a task of its own: else a press on our icon would bring back Health Connect and not the map.
     */
    static void openHealthConnect(Context context) {
        try {
            context.startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        } catch (RuntimeException closed) {
            Log.w(TAG, "Health Connect did not open.", closed);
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
            answer.accept(found[0] == null ? null : larger(found[0], WatchSteps.days(context)));
        };
        Consumer<JSONObject> take = days -> hand.post(() -> {
            if (waiting[0] < 0) return;
            found[0] = larger(found[0], days);
            if (--waiting[0] == 0) end.run();
        });
        hand.postDelayed(end, 5000);
        if (waiting[0] == 2 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) Health.read(context, take);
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

    private static void add(JSONObject days, String day, long steps) {
        if (steps <= 0) return;
        try {
            days.put(day, days.optLong(day) + steps);
        } catch (JSONException error) {
            Log.w(TAG, "The steps could not be written down.", error);
        }
    }

    /** Google's step counter counts no more for us. */
    static void stop(Context context) {
        if (recorderAllowed(context)) FitnessLocal.getLocalRecordingClient(context).unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA);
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
                    add(days, dayName(hour.getStartTime(TimeUnit.MILLISECONDS)), steps);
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

        // Public since Android 14's 21st extension, which reaches phones with Google's monthly updates; called by its names
        // because we build against Android 16. It has to be opened for a result, or it closes again at once.
        static void appsToConnect(Context context, Consumer<Intent> answer) {
            HealthConnectManager manager = context.getSystemService(HealthConnectManager.class);
            if (manager == null || SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) < 21) {
                answer.accept(null);
                return;
            }
            try {
                Class<?> builder = Class.forName("android.health.connect.MatchmakingRequest$Builder");
                Object steps = builder.getMethod("addRecordType", Class.class).invoke(builder.getConstructor().newInstance(), StepsRecord.class);
                Object request = builder.getMethod("build").invoke(steps);
                Intent screen = (Intent) HealthConnectManager.class.getMethod("createMatchmakingIntent", request.getClass()).invoke(manager, request);
                HealthConnectManager.class.getMethod("isMatchmakingPossible", request.getClass(), Executor.class, OutcomeReceiver.class)
                    .invoke(manager, request, context.getMainExecutor(), new OutcomeReceiver<Object, Exception>() {
                        @Override
                        public void onResult(Object found) {
                            boolean some = false;
                            try {
                                some = (Boolean) found.getClass().getMethod("isMatchmakingPossible").invoke(found);
                            } catch (ReflectiveOperationException changed) {
                                Log.w(TAG, "Android's list of apps could not be asked for.", changed);
                            }
                            answer.accept(some ? screen : null);
                        }

                        @Override
                        public void onError(Exception error) {
                            Log.w(TAG, "Android's list of apps could not be asked for.", error);
                            answer.accept(null);
                        }
                    });
            } catch (ReflectiveOperationException | RuntimeException missing) {
                Log.w(TAG, "Android's list of apps is not here.", missing);
                answer.accept(null);
            }
        }

        // Each app alone, and of their numbers for a day the largest: the phone's own steps may lie there beside a watch's, and
        // added up together a watch's one entry for a whole day would count again in the hours the phone knows nothing of.
        static void read(Context context, Consumer<JSONObject> answer) {
            HealthConnectManager manager = context.getSystemService(HealthConnectManager.class);
            if (manager == null || context.checkSelfPermission(HealthPermissions.READ_STEPS) != PackageManager.PERMISSION_GRANTED) {
                answer.accept(null);
                return;
            }
            total(context, manager, null, (days, apps) -> {
                if (days == null) {
                    answer.accept(null);
                    return;
                }
                // An Android 14 without its later updates can't say which app a step is from; there the phone's own steps
                // aren't in Health Connect, so whatever is there came from an app.
                boolean watch = apps == null ? days.length() > 0 : apps.keySet().stream().anyMatch(app -> !phoneItself(app));
                prefs(context).edit().putBoolean(PREF_WATCH, watch).apply();
                JSONObject[] brought = { null };
                if (apps == null || apps.size() < 2) {
                    if (watch) brought[0] = brought(context, apps == null ? "" : apps.keySet().iterator().next(), days, null);
                    fromWatch = brought[0];
                    answer.accept(days);
                    return;
                }
                JSONObject[] most = { null };
                int[] waiting = { apps.size() };
                apps.forEach((name, app) -> total(context, manager, app, (own, same) -> {
                    most[0] = larger(most[0], own);
                    if (own != null && !phoneItself(name)) brought[0] = brought(context, name, own, brought[0]);
                    if (--waiting[0] > 0) return;
                    fromWatch = brought[0];
                    answer.accept(most[0]);
                }));
            });
        }

        // Of the apps that brought steps today, the one with the most.
        private static JSONObject brought(Context context, String app, JSONObject days, JSONObject before) {
            int steps = days.optInt(LocalDate.now().toString());
            if (steps <= 0 || before != null && before.optInt("steps") >= steps) return before;
            String name = "";
            try {
                PackageManager apps = context.getPackageManager();
                name = String.valueOf(apps.getApplicationLabel(apps.getApplicationInfo(app, 0)));
            } catch (PackageManager.NameNotFoundException unseen) {
                Log.d(TAG, "Android doesn't show us the name of the app the steps are from.");
            }
            try {
                return new JSONObject().put("name", name).put("steps", steps);
            } catch (JSONException error) {
                return before;
            }
        }

        private static boolean phoneItself(String app) {
            return "android".equals(app) || app.startsWith("com.android.healthconnect.phone");
        }

        // By whole days, today to its end: an app may leave one entry for a day, from midnight to midnight, and Health Connect
        // gives of an entry only the part that lies within the time asked for. Of one app, or of all; with the apps they are
        // from, or null where Android can't say.
        private static void total(Context context, HealthConnectManager manager, DataOrigin only, BiConsumer<JSONObject, Map<String, DataOrigin>> answer) {
            AggregateRecordsRequest.Builder<Long> asked = new AggregateRecordsRequest.Builder<Long>(new LocalTimeRangeFilter.Builder()
                .setStartTime(LocalDate.now().minusDays(DAYS).atStartOfDay())
                .setEndTime(LocalDate.now().plusDays(1).atStartOfDay())
                .build()).addAggregationType(StepsRecord.STEPS_COUNT_TOTAL);
            if (only != null) asked.addDataOriginsFilter(only);
            try {
                manager.aggregateGroupByPeriod(asked.build(), Period.ofDays(1), context.getMainExecutor(),
                    new OutcomeReceiver<List<AggregateRecordsGroupedByPeriodResponse<Long>>, HealthConnectException>() {
                        @Override
                        public void onResult(List<AggregateRecordsGroupedByPeriodResponse<Long>> found) {
                            JSONObject days = new JSONObject();
                            Map<String, DataOrigin> apps = null;
                            for (AggregateRecordsGroupedByPeriodResponse<Long> day : found) {
                                Long steps = day.get(StepsRecord.STEPS_COUNT_TOTAL);
                                if (steps == null) continue;
                                add(days, day.getStartTime().toLocalDate().toString(), steps);
                                if (SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 10) {
                                    if (apps == null) apps = new HashMap<>();
                                    for (DataOrigin from : day.getDataOrigins(StepsRecord.STEPS_COUNT_TOTAL)) apps.put(String.valueOf(from.getPackageName()), from);
                                }
                            }
                            answer.accept(days, apps);
                        }

                        @Override
                        public void onError(HealthConnectException error) {
                            // Also while the app is closed, on an Android that lets only an open app read.
                            Log.w(TAG, "Health Connect could not be read: " + error.getErrorCode());
                            answer.accept(null, null);
                        }
                    });
            } catch (RuntimeException refused) {
                Log.w(TAG, "Health Connect refused.", refused);
                answer.accept(null, null);
            }
        }
    }
}
