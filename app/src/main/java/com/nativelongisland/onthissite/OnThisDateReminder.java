package com.nativelongisland.onthissite;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A notification at 10 AM on days the Poster calendar has an On This Date story (Jeremy, 2026-12-09): on by default
 * for the administrator's account, off for every other account until turned on in its account card. The page says
 * which (AppBridge.setOnThisDateNotifications); signed out, it is off.
 *
 * The days come from poster-media/on-this-date-days.json, written hourly by the Prepare Poster Site Media workflow
 * (scripts/poster-on-this-date-days.mjs) for a year ahead, and kept here so a morning without a connection still
 * finds the day. Two alarms ask for 10:00: a window alarm (10:00 to 10:10 while the phone is in use) and one allowed
 * while the phone dozes (at most an hour late). Whichever comes first posts; the other finds the day already done.
 */
public final class OnThisDateReminder extends BroadcastReceiver {
    static final String CHANNEL_ID = "on_this_date";
    static final String EXTRA_URL = "on_this_date_url";
    static final String EXTRA_MOMENT = "on_this_date_moment";
    static final String ACTION_FIRE = "com.nativelongisland.onthissite.action.ON_THIS_DATE";
    private static final String LOG_TAG = "OnThisDate";
    private static final String DAYS_URL = "https://nativelongisland.com/poster-media/on-this-date-days.json";
    private static final String PREFS = "on_this_date_reminder";
    private static final String PREF_ENABLED = "enabled";
    private static final String PREF_DONE_DATE = "done_date";
    private static final String PREF_DAYS = "days_json";
    private static final int HOUR = 10;
    private static final int NOTIFICATION_ID = 2201;
    private static final int REQUEST_WINDOW = 2201;
    private static final int REQUEST_IDLE = 2202;
    private static final int REQUEST_OPEN = 2203;
    private static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024;

    static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(PREF_ENABLED, false);
    }

    /** Turns the 10 AM notice on or off for this phone. On also refreshes the saved days in the background. */
    static void setEnabled(Context context, boolean enabled) {
        Context app = context.getApplicationContext();
        boolean was = isEnabled(app);
        prefs(app).edit().putBoolean(PREF_ENABLED, enabled).apply();
        if (!enabled) {
            cancel(app);
            return;
        }
        schedule(app);
        if (!was) new Thread(() -> fetchDays(app), "on-this-date-days").start();
    }

    /** Arms the next 10 AM. Started between 10 AM and noon on a day not yet done, it checks within a minute. */
    static void schedule(Context context) {
        schedule(context, 60_000L);
    }

    private static void schedule(Context context, long soon) {
        Context app = context.getApplicationContext();
        if (!isEnabled(app)) return;
        AlarmManager alarms = app.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        Calendar now = Calendar.getInstance();
        Calendar at = (Calendar) now.clone();
        at.set(Calendar.HOUR_OF_DAY, HOUR);
        at.set(Calendar.MINUTE, 0);
        at.set(Calendar.SECOND, 0);
        at.set(Calendar.MILLISECOND, 0);
        long when = at.getTimeInMillis();
        boolean doneToday = dateKey(now).equals(prefs(app).getString(PREF_DONE_DATE, ""));
        if (now.getTimeInMillis() >= when) {
            if (!doneToday && now.get(Calendar.HOUR_OF_DAY) < 12) {
                when = now.getTimeInMillis() + soon;
            } else {
                at.add(Calendar.DAY_OF_MONTH, 1);
                when = at.getTimeInMillis();
            }
        }
        alarms.setWindow(AlarmManager.RTC_WAKEUP, when, 10 * 60_000L, fireIntent(app, REQUEST_WINDOW));
        if (Build.VERSION.SDK_INT >= 23) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, fireIntent(app, REQUEST_IDLE));
        }
    }

    private static void cancel(Context app) {
        AlarmManager alarms = app.getSystemService(AlarmManager.class);
        if (alarms == null) return;
        alarms.cancel(fireIntent(app, REQUEST_WINDOW));
        alarms.cancel(fireIntent(app, REQUEST_IDLE));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        String action = intent == null ? "" : String.valueOf(intent.getAction());
        if (!ACTION_FIRE.equals(action)) {
            // Restarted, updated, or the clock or time zone changed: alarms are re-armed.
            schedule(app);
            return;
        }
        if (!isEnabled(app)) return;
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                check(app);
            } catch (Exception error) {
                Log.w(LOG_TAG, "On This Date check failed", error);
            } finally {
                // A day not done (no connection and nothing saved) is tried again every 15 minutes until noon.
                schedule(app, 15 * 60_000L);
                pending.finish();
            }
        }, "on-this-date-check").start();
    }

    /** Posts today's On This Date story, once a day. A day with no story is done too. One at a time: both alarms can
     *  come at once, and the second must find the day done. */
    private static synchronized void check(Context app) {
        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.HOUR_OF_DAY) < HOUR) return;
        String today = dateKey(now);
        if (today.equals(prefs(app).getString(PREF_DONE_DATE, ""))) return;
        JSONObject days = fetchDays(app);
        if (days == null) days = savedDays(app);
        if (days == null) return; // Never fetched and no connection: tried again at the next alarm.
        JSONObject story = storyOn(days, today);
        prefs(app).edit().putString(PREF_DONE_DATE, today).apply();
        if (story == null) return;
        post(app, story, now);
    }

    /** Debug builds only: posts a day's notification now, whatever the hour or the setting (MainActivity, qa_on_this_date). */
    static void qaShowNow(Context context, String date) {
        if (!BuildConfig.DEBUG) return;
        Context app = context.getApplicationContext();
        new Thread(() -> {
            JSONObject days = fetchDays(app);
            if (days == null) days = savedDays(app);
            JSONObject story = days == null ? null : storyOn(days, date == null ? "" : date);
            Log.i(LOG_TAG, "QA " + date + ": " + (days == null ? "no days" : story == null ? "no story" : story.optString("title")));
            if (story == null) return;
            Calendar day = Calendar.getInstance();
            try {
                day.setTime(new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date));
            } catch (Exception ignored) {
            }
            post(app, story, day);
        }, "on-this-date-qa").start();
    }

    private static JSONObject storyOn(JSONObject days, String date) {
        JSONArray list = days.optJSONArray("days");
        if (list == null) return null;
        for (int i = 0; i < list.length(); i++) {
            JSONObject day = list.optJSONObject(i);
            if (day != null && date.equals(day.optString("date")) && !day.optString("title").isEmpty()) return day;
        }
        return null;
    }

    private static void post(Context app, JSONObject story, Calendar now) {
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return;
        createChannel(manager);
        String title = story.optString("title");
        // "#OnThisDay December 10, 2013: <the whole summary>" from the days file (onThisDateBody, which knows when
        // the month and day are the story's own); a file without it: the hashtag before the summary as written.
        String body = story.optString("body");
        if (body.isEmpty()) {
            String text = story.optString("text");
            body = "#OnThisDay " + (text.isEmpty() ? String.format(Locale.US, "%tB %<te", now) : text);
        }
        Intent open = new Intent(app, MainActivity.class)
            .setAction(ACTION_FIRE)
            .putExtra(EXTRA_URL, story.optString("url"))
            .putExtra(EXTRA_MOMENT, story.optString("moment_id"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(
            app, REQUEST_OPEN, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(app, CHANNEL_ID)
            : new Notification.Builder(app);
        builder.setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title.isEmpty() ? "On This Date" : title)
            .setContentText(body)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            // Jeremy (2026-12-10): the picture once, as the thumbnail at the top right, and the whole summary in
            // full rather than two lines over a second, large copy of the picture.
            .setStyle(new Notification.BigTextStyle().bigText(body));
        Bitmap picture = thumbnail(image(story.optString("image")));
        if (picture != null) builder.setLargeIcon(picture);
        manager.notify(NOTIFICATION_ID, builder.build());
    }

    private static void createChannel(NotificationManager manager) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "On This Date", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("A notification at 10 AM on days with an On This Date story");
        manager.createNotificationChannel(channel);
    }

    /** The year of days ahead, saved for mornings without a connection. Null when it can't be read. */
    private static JSONObject fetchDays(Context app) {
        try {
            byte[] bytes = download(DAYS_URL + "?d=" + System.currentTimeMillis() / 3_600_000L, 512 * 1024);
            if (bytes == null) return null;
            String json = new String(bytes, StandardCharsets.UTF_8);
            JSONObject days = new JSONObject(json);
            if (days.optJSONArray("days") == null) return null;
            prefs(app).edit().putString(PREF_DAYS, json).apply();
            return days;
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not read the On This Date days: " + error.getMessage());
            return null;
        }
    }

    private static JSONObject savedDays(Context app) {
        String json = prefs(app).getString(PREF_DAYS, "");
        if (json.isEmpty()) return null;
        try {
            return new JSONObject(json);
        } catch (Exception error) {
            return null;
        }
    }

    /** The story's picture, at most 1080 px across; null without a connection. */
    static Bitmap image(String url) {
        if (url == null || !url.startsWith("https://")) return null;
        try {
            byte[] bytes = download(url, MAX_IMAGE_BYTES);
            if (bytes == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= 1080) sample *= 2;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        } catch (Exception | OutOfMemoryError error) {
            return null;
        }
    }

    /** The notification's thumbnail: at most 480 px on its long side (the system draws it far smaller). */
    static Bitmap thumbnail(Bitmap picture) {
        if (picture == null) return null;
        int longest = Math.max(picture.getWidth(), picture.getHeight());
        if (longest <= 480) return picture;
        float scale = 480f / longest;
        Bitmap small = Bitmap.createScaledBitmap(picture,
            Math.max(1, Math.round(picture.getWidth() * scale)), Math.max(1, Math.round(picture.getHeight() * scale)), true);
        if (small != picture) picture.recycle();
        return small;
    }

    private static byte[] download(String address, int maxBytes) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("Cache-Control", "no-cache");
        try {
            if (connection.getResponseCode() != 200) return null;
            try (InputStream in = connection.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    if (out.size() > maxBytes) return null;
                }
                return out.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }

    private static PendingIntent fireIntent(Context app, int requestCode) {
        Intent intent = new Intent(app, OnThisDateReminder.class).setAction(ACTION_FIRE);
        return PendingIntent.getBroadcast(app, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String dateKey(Calendar day) {
        return String.format(Locale.US, "%04d-%02d-%02d",
            day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH));
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
