package com.nativelongisland.onthissite;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Friends, while the app is closed (Jeremy, 2026-12-28: "the other friend gets a notification on their desktop or mobile app").
 * About once an hour the phone asks the server whether somebody invited this person or accepted their invitation, and says so.
 * The app's page (shared-friends.js) hands over the key for that question, which opens nothing else, and which news it has
 * shown already: that is not told again, and a notice about it goes away. An empty key ends it: logged out, or switched off.
 */
public final class FriendNotice extends JobService {
    private static final String LOG_TAG = "FriendNotice";
    private static final String NEWS_URL = "https://on-this-site-support.onthissiteny.workers.dev/engagement-action?friends=1";
    private static final String OPENS = "https://nativelongisland.com/?page=friends";
    private static final String CHANNEL_ID = "friends";
    private static final String PREFS = "friend_notice";
    private static final String PREF_KEY = "key";
    private static final String PREF_KNOWN = "known";
    private static final int JOB_ID = 74_210;
    private static final int NOTIFICATION_ID = 2210;
    private static final int REQUEST_OPEN = 2211;
    private static final int MAX_BYTES = 512 * 1024;

    /** From the page: the key, "" for none, and what it shows now, as "a12,y7" (invited by 12, accepted by 7). */
    static synchronized void set(Context context, String key, String known) {
        Context app = context.getApplicationContext();
        String wanted = key != null && key.matches("\\d{1,9}\\.[0-9a-f]{40}") ? key : "";
        if (wanted.isEmpty()) {
            forget(app);
            return;
        }
        Set<String> now = new HashSet<>(Arrays.asList((known == null ? "" : known).split(",")));
        now.remove("");
        SharedPreferences kept = prefs(app);
        // The page is open and shows it all: no notice stays, neither of these nor of what is over.
        clearNotices(app, now);
        clearNotices(app, kept.getStringSet(PREF_KNOWN, new HashSet<>()));
        kept.edit().putString(PREF_KEY, wanted).putStringSet(PREF_KNOWN, now).apply();
        schedule(app);
    }

    private static void schedule(Context app) {
        JobScheduler jobs = app.getSystemService(JobScheduler.class);
        if (jobs == null || jobs.getPendingJob(JOB_ID) != null) return;
        jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(app, FriendNotice.class))
            .setPeriodic(60 * 60_000L)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build());
    }

    private static void forget(Context app) {
        JobScheduler jobs = app.getSystemService(JobScheduler.class);
        if (jobs != null) jobs.cancel(JOB_ID);
        clearNotices(app, prefs(app).getStringSet(PREF_KNOWN, new HashSet<>()));
        prefs(app).edit().clear().apply();
    }

    @Override
    public boolean onStartJob(JobParameters job) {
        new Thread(() -> {
            try {
                look(getApplicationContext());
            } catch (Exception error) {
                Log.w(LOG_TAG, "Friends could not be asked for", error);
            }
            jobFinished(job, false);
        }, "friend-notice").start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters job) {
        return false;
    }

    /** Asks once. While the app is in front, its page shows the news itself. */
    static void look(Context app) throws Exception {
        String key = prefs(app).getString(PREF_KEY, "");
        if (key.isEmpty() || MainActivity.inFront) return;
        HttpURLConnection connection = (HttpURLConnection) new URL(NEWS_URL).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(10000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Authorization", "Friends " + key);
        JSONObject news;
        try {
            int code = connection.getResponseCode();
            if (code == 403) {
                // The key is no longer good: the page brings a new one the next time it is opened.
                forget(app);
                return;
            }
            if (code != 200) return;
            news = new JSONObject(read(connection.getInputStream()));
        } finally {
            connection.disconnect();
        }
        tell(app, key, news);
    }

    private static synchronized void tell(Context app, String key, JSONObject news) {
        SharedPreferences kept = prefs(app);
        // (logged out, or somebody else logged in, while the answer was on its way)
        if (!news.optBoolean("ok") || !key.equals(kept.getString(PREF_KEY, "")) || MainActivity.inFront) return;
        Set<String> known = new HashSet<>(kept.getStringSet(PREF_KNOWN, new HashSet<>()));
        Map<String, String> now = new LinkedHashMap<>();
        gather(now, news.optJSONArray("asked"), "a");
        gather(now, news.optJSONArray("accepted"), "y");
        // Answered on another device, or taken back: the notice goes.
        Set<String> gone = new HashSet<>(known);
        gone.removeAll(now.keySet());
        clearNotices(app, gone);
        for (Map.Entry<String, String> one : now.entrySet()) {
            if (known.contains(one.getKey())) continue;
            boolean asks = one.getKey().startsWith("a");
            post(app, one.getKey(), one.getValue() + (asks ? " wants to be your friend" : " accepted your invitation"),
                asks ? "Open On This Site to accept or decline." : "You are friends now.");
        }
        kept.edit().putStringSet(PREF_KNOWN, new HashSet<>(now.keySet())).apply();
    }

    private static void gather(Map<String, String> into, JSONArray people, String kind) {
        for (int at = 0; people != null && at < people.length(); at++) {
            JSONObject person = people.optJSONObject(at);
            if (person != null && person.optInt("id") > 0) into.put(kind + person.optInt("id"), person.optString("name", "A contributor"));
        }
    }

    private static void post(Context app, String tag, String title, String words) {
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Friends", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("When somebody invites you to be friends, or accepts your invitation");
            manager.createNotificationChannel(channel);
        }
        // The page opens its friends, by the same way as a story of the day.
        Intent open = new Intent(app, MainActivity.class)
            .setAction(OnThisDateReminder.ACTION_FIRE)
            .putExtra(OnThisDateReminder.EXTRA_URL, OPENS)
            .putExtra(OnThisDateReminder.EXTRA_MOMENT, "")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(app, REQUEST_OPEN, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(app, CHANNEL_ID) : new Notification.Builder(app);
        manager.notify(tag, NOTIFICATION_ID, builder.setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(words)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .build());
    }

    private static void clearNotices(Context app, Set<String> tags) {
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        if (manager != null) for (String tag : tags) manager.cancel(tag, NOTIFICATION_ID);
    }

    /** Debug builds only: an answer as the server would give it (MainActivity, qa_friends), or a real question with "ask". */
    static void qaTell(Context context, String news) {
        if (!BuildConfig.DEBUG) return;
        Context app = context.getApplicationContext();
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> new Thread(() -> {
            try {
                if ("ask".equals(news)) look(app);
                else tell(app, prefs(app).getString(PREF_KEY, ""), new JSONObject(news));
                Log.i(LOG_TAG, "QA: known " + prefs(app).getStringSet(PREF_KNOWN, new HashSet<>()));
            } catch (Exception error) {
                Log.w(LOG_TAG, "QA", error);
            }
        }, "friend-notice-qa").start(), 15000);
    }

    private static String read(InputStream in) throws Exception {
        try (InputStream from = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16 * 1024];
            int count;
            while ((count = from.read(buffer)) != -1) {
                out.write(buffer, 0, count);
                if (out.size() > MAX_BYTES) throw new java.io.IOException("Too long an answer");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
