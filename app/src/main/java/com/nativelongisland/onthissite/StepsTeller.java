package com.nativelongisland.onthissite;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Tells the website the day's steps while the app is closed (Jeremy, 2026-12-28: "the steps from my watch and the app widget
 * and the website are still out of sync"; the website stood still until the app was opened). About every quarter of an hour,
 * the shortest time Android gives, and never while the app is in front: there its page tells them itself. The page hands over
 * a key that only adds steps to this person's walk, and the first day that counts (setWidget in the web's talkhouse-walk.js);
 * both are gone once the walk is over or somebody logs out. Only a number for each day is sent.
 */
public final class StepsTeller extends JobService {
    private static final String TAG = "OnThisSiteSteps";
    private static final String TELL_URL = "https://on-this-site-support.onthissiteny.workers.dev/engagement-action?steps=1";
    private static final String PREFS = "steps_teller";
    private static final String PREF_TOLD = "told";
    private static final String PREF_AT = "at";
    private static final long EVERY = 15 * 60_000L;
    private static final int JOB_ID = 74_230;
    private static boolean busy;
    /** Debug builds only (StandInWatch). */
    static volatile String qaServer;

    /** After each word from the page: the job is there for as long as there is a walk to tell of. */
    static void follow(Context app, JSONObject state) {
        JobScheduler jobs = app.getSystemService(JobScheduler.class);
        if (jobs == null) return;
        if (!BuildConfig.STEP_COUNTING || key(state).isEmpty()) {
            jobs.cancel(JOB_ID);
            prefs(app).edit().clear().apply();
        } else if (jobs.getPendingJob(JOB_ID) == null) {
            jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(app, StepsTeller.class))
                .setPeriodic(EVERY)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build());
        }
    }

    @Override
    public boolean onStartJob(JobParameters job) {
        Context app = getApplicationContext();
        if (MainActivity.inFront || key(StepsWidget.state(app)).isEmpty() || !StepReader.recorderAllowed(app)) return false;
        WatchSteps.ask(app);
        StepReader.read(app, days -> {
            if (days != null) StepsWidget.takeSteps(app, days);
            tell(app, days, true, () -> jobFinished(job, false));
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters job) {
        return false;
    }

    /** The steps just read, when they are new and the last ones were told long enough ago. `due`: Android's own quarter of an hour is over. */
    static void tell(Context app, JSONObject days, boolean due, Runnable then) {
        JSONObject state = StepsWidget.state(app), news = days == null ? new JSONObject() : since(days, state.optString("since"));
        String key = key(state), words = key + news;
        long ago = System.currentTimeMillis() - prefs(app).getLong(PREF_AT, 0);
        synchronized (StepsTeller.class) {
            if (busy || MainActivity.inFront || key.isEmpty() || news.length() == 0 || words.equals(prefs(app).getString(PREF_TOLD, "")) || !due && ago >= 0 && ago < EVERY) {
                then.run();
                return;
            }
            busy = true;
        }
        new Thread(() -> {
            try {
                int code = send(key, new JSONObject().put("days", news).toString());
                if (code == 200) prefs(app).edit().putString(PREF_TOLD, words).putLong(PREF_AT, System.currentTimeMillis()).apply();
                // The walk was ended elsewhere. If there is one again, the page brings the key the next time it is opened.
                if (code == 403) StepsWidget.forgetKey(app, key);
                Log.i(TAG, "The website was told the steps: " + code);
            } catch (Exception offline) {
                Log.d(TAG, "The website could not be told the steps now.", offline);
            }
            synchronized (StepsTeller.class) {
                busy = false;
            }
            new Handler(Looper.getMainLooper()).post(then);
        }, "steps-teller").start();
    }

    // A phone may know days from before the walk or the account: those stay on it.
    static JSONObject since(JSONObject days, String first) {
        JSONObject news = new JSONObject();
        if (!first.matches("\\d{4}-\\d\\d-\\d\\d")) return news;
        try {
            for (Iterator<String> names = days.keys(); names.hasNext(); ) {
                String day = names.next();
                if (day.compareTo(first) >= 0) news.put(day, days.optInt(day));
            }
        } catch (JSONException error) {
            Log.w(TAG, "The steps could not be written down.", error);
        }
        return news;
    }

    private static int send(String key, String words) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(BuildConfig.DEBUG && qaServer != null ? qaServer : TELL_URL).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setRequestProperty("Authorization", "Steps " + key);
            connection.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = connection.getOutputStream()) {
                out.write(words.getBytes(StandardCharsets.UTF_8));
            }
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
        }
    }

    private static String key(JSONObject state) {
        String key = state.optBoolean("walking") ? state.optString("key") : "";
        return key.matches("\\d{1,9}\\.[0-9a-f]{40}") ? key : "";
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
