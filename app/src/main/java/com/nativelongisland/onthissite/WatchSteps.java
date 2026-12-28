package com.nativelongisland.onthissite;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.DataMap;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import com.google.android.gms.wearable.WearableListenerService;
import java.util.Iterator;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The steps our own app on the person's watch counted (Jeremy, 2026-12-28: "Yes, straight from the watch"): Samsung Health
 * hands a watch's steps over when it likes, and the widget stood behind the watch until then. The watch sends one number for
 * the day once the person has pressed the button for it there (StepsToPhone in watch/), and StepReader puts it beside what
 * the phone and Health Connect know: the largest number for a day holds.
 */
public final class WatchSteps extends WearableListenerService {
    private static final String TAG = "OnThisSiteSteps";
    private static final String PATH = "/on-this-site/steps";
    private static final String PREFS = "watch_steps";
    private static final String PREF_DAYS = "days";
    private static final String PREF_LINKED = "linked";
    private static final String PREF_BEGAN = "began"; // the day on which the watch began to send
    private static final String PREF_BEFORE = "before"; // the steps of that day from before it did
    private static final int MOST = 100000;
    private static final long AGAIN = 2 * 60_000L;
    private static long asked;

    @Override
    public void onDataChanged(DataEventBuffer events) {
        for (DataEvent event : events) {
            if (!PATH.equals(event.getDataItem().getUri().getPath())) continue;
            link(getApplicationContext(), event.getType() == DataEvent.TYPE_CHANGED);
            if (event.getType() != DataEvent.TYPE_CHANGED) continue;
            DataMap told = DataMapItem.fromDataItem(event.getDataItem()).getDataMap();
            take(getApplicationContext(), told.getString("day", ""), told.getInt("steps", 0));
        }
    }

    /** The watch was allowed to send its steps, before it has any to send, or it sends them no more. */
    static void link(Context app, boolean on) {
        on &= BuildConfig.STEP_COUNTING && StepsWidget.state(app).optBoolean("walking");
        if (on == linked(app)) return;
        prefs(app).edit().putBoolean(PREF_LINKED, on).putString(PREF_BEGAN, on ? StepReader.dayName(System.currentTimeMillis()) : "").remove(PREF_BEFORE).apply();
        StepCounter.watchChanged();
    }

    static boolean linked(Context app) {
        return prefs(app).getBoolean(PREF_LINKED, false);
    }

    /**
     * The steps of the day on which the watch began to send, from before it did. Google counts a day's steps on the watch only
     * from the moment somebody asks for them (Jeremy's watch, 2026-12-28: 93, while its face said 2,545): with the first number
     * the phone's own count stands, and each step the watch counts from there on goes on top of it. No step counts twice.
     */
    private static int before(Context app, String day, int steps) {
        SharedPreferences prefs = prefs(app);
        if (!day.equals(prefs.getString(PREF_BEGAN, ""))) return 0;
        if (!prefs.contains(PREF_BEFORE)) prefs.edit().putInt(PREF_BEFORE, Math.max(0, StepsWidget.stepsOf(app, day) - steps)).apply();
        return prefs.getInt(PREF_BEFORE, 0);
    }

    /** Whether the watch began today, with steps of the day missing in its own number. */
    static boolean beganToday(Context app) {
        return prefs(app).getInt(PREF_BEFORE, 0) > 0 && StepReader.dayName(System.currentTimeMillis()).equals(prefs(app).getString(PREF_BEGAN, ""));
    }

    /** What the watch itself counted today. */
    static int ofWatch(Context app) {
        return Math.max(0, today(app) - (beganToday(app) ? prefs(app).getInt(PREF_BEFORE, 0) : 0));
    }

    /** Today's number, or yesterday's last one, from somebody who is on the walk. */
    static void take(Context app, String day, int steps) {
        long now = System.currentTimeMillis();
        if (!BuildConfig.STEP_COUNTING || !StepsWidget.state(app).optBoolean("walking") || steps <= 0 || steps > MOST) return;
        if (!day.equals(StepReader.dayName(now)) && !day.equals(StepReader.dayName(now - 86400000L))) return;
        Log.i(TAG, "The watch told its steps of " + day + ".");
        try {
            JSONObject one = new JSONObject().put(day, Math.min(MOST, steps + before(app, day, steps))), kept = new JSONObject(), all = StepReader.larger(days(app), one);
            for (Iterator<String> names = all.keys(); names.hasNext(); ) {
                String name = names.next();
                if (name.compareTo(StepReader.dayName(now - 8 * 86400000L)) >= 0) kept.put(name, all.optInt(name));
            }
            prefs(app).edit().putString(PREF_DAYS, kept.toString()).apply();
            StepsWidget.takeSteps(app, one);
            StepCounter.watchChanged();
        } catch (JSONException error) {
            Log.w(TAG, "The watch's steps could not be kept.", error);
        }
    }

    /** What the watch told of the last days; null when it told nothing. */
    static JSONObject days(Context app) {
        try {
            JSONObject days = new JSONObject(prefs(app).getString(PREF_DAYS, "{}"));
            return days.length() == 0 ? null : days;
        } catch (JSONException error) {
            return null;
        }
    }

    static int today(Context app) {
        JSONObject days = days(app);
        return days == null ? 0 : days.optInt(StepReader.dayName(System.currentTimeMillis()));
    }

    /** Asks a watch that is near for its newest number, for whoever is on the walk; it comes within seconds, by the way above. */
    static synchronized void ask(Context app) {
        long now = SystemClock.elapsedRealtime();
        if (!BuildConfig.STEP_COUNTING || !StepsWidget.state(app).optBoolean("walking") || asked > 0 && now - asked < AGAIN) return;
        asked = now;
        Wearable.getNodeClient(app).getConnectedNodes()
            .addOnSuccessListener(nodes -> {
                for (Node node : nodes) Wearable.getMessageClient(app).sendMessage(node.getId(), PATH, null);
            })
            .addOnFailureListener(none -> Log.d(TAG, "No watch to ask.", none));
    }

    static void forget(Context app) {
        prefs(app).edit().clear().apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
