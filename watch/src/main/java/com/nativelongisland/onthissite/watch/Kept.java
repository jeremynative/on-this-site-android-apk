package com.nativelongisland.onthissite.watch;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What the phone told last (WatchLink in the phone's app): whether somebody is logged in, the goal, the points, the day's
 * three and the week's two things to find, what was just earned, whether there is a walk to count for, and the picture of the
 * person's figure. No name, no steps and no place: the watch face counts with the watch's own steps, and only those of
 * somebody on the walk go back to the phone (StepsToPhone).
 */
final class Kept {
    static final String TAG = "OnThisSiteWatch";
    static final long NEWS_LASTS = 60 * 60 * 1000L;
    private static final String FIGURE = "figure.png";

    private Kept() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("kept", Context.MODE_PRIVATE);
    }

    static JSONObject state(Context context) {
        try {
            return new JSONObject(prefs(context).getString("state", "{}"));
        } catch (JSONException error) {
            return new JSONObject();
        }
    }

    static void keepState(Context context, String state) {
        prefs(context).edit().putString("state", state).apply();
    }

    static String figureName(Context context) {
        return prefs(context).getString("figure", "");
    }

    /** `picture` null: there is no figure (any more). */
    static void keepFigure(Context context, String name, InputStream picture) throws IOException {
        File file = new File(context.getFilesDir(), FIGURE), fresh = new File(context.getFilesDir(), FIGURE + ".new");
        if (picture == null) {
            if (file.exists() && !file.delete()) Log.w(TAG, "The figure could not be forgotten.");
        } else {
            try (FileOutputStream out = new FileOutputStream(fresh)) {
                byte[] part = new byte[16384];
                for (int read; (read = picture.read(part)) > 0; ) out.write(part, 0, read);
            }
            if (!fresh.renameTo(file)) throw new IOException("The figure could not be kept.");
        }
        prefs(context).edit().putString("figure", name).apply();
    }

    static Bitmap figure(Context context) {
        File file = new File(context.getFilesDir(), FIGURE);
        return file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    static boolean signed(Context context) {
        return state(context).optBoolean("signed");
    }

    static int goal(Context context) {
        return Math.max(1, state(context).optInt("goal", 10000));
    }

    // The beads go by the day in New York, as everywhere in the project.
    static String newYorkDay() {
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        day.setTimeZone(TimeZone.getTimeZone("America/New_York"));
        return day.format(new Date());
    }

    private static String mondayOf(String day) {
        SimpleDateFormat form = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        form.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Calendar when = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
            when.setTime(form.parse(day));
            when.add(Calendar.DAY_OF_MONTH, -(when.get(Calendar.DAY_OF_WEEK) + 5) % 7);
            return form.format(when.getTime());
        } catch (java.text.ParseException error) {
            return "";
        }
    }

    /** Today's three, [name, done]. After midnight three new ones wait, by the names the phone gave for the coming days. Null: unknown. */
    static JSONArray today(Context context) {
        JSONObject state = state(context), next = state.optJSONObject("next");
        String today = newYorkDay();
        if (today.equals(state.optString("day"))) return state.optJSONArray("tasks");
        return undone(next == null ? null : next.optJSONArray(today));
    }

    /** The week's two digital wigwams, [name, found]; in a new week both are hidden again. */
    static JSONArray week(Context context) {
        JSONObject state = state(context);
        JSONArray week = state.optJSONArray("week");
        if (week == null || mondayOf(newYorkDay()).equals(mondayOf(state.optString("day")))) return week;
        JSONArray names = new JSONArray();
        for (int index = 0; index < week.length(); index++) names.put(week.optJSONArray(index).optString(0));
        return undone(names);
    }

    private static JSONArray undone(JSONArray names) {
        if (names == null) return null;
        JSONArray all = new JSONArray();
        for (int index = 0; index < names.length(); index++) all.put(new JSONArray().put(names.optString(index)).put(false));
        return all;
    }

    static int done(JSONArray things) {
        int done = 0;
        for (int index = 0; index < things.length(); index++) if (things.optJSONArray(index).optBoolean(1)) done++;
        return done;
    }

    /** What was earned within the last hour, "+5 Wampum"; "" otherwise. */
    static String news(Context context) {
        JSONObject news = state(context).optJSONObject("news");
        return news == null || System.currentTimeMillis() - news.optLong("at") > NEWS_LASTS ? "" : news.optString("words");
    }

    static String count(int number) {
        return NumberFormat.getIntegerInstance(Locale.US).format(number);
    }

    /** Asks the watch face to take everything anew. */
    static void show(Context context) {
        for (Class<?> source : new Class<?>[] { FigureSource.class, GoalSource.class, BeadsSource.class, TodaySource.class, NewsSource.class }) {
            ComplicationDataSourceUpdateRequester.create(context, new ComponentName(context, source)).requestUpdateAll();
        }
    }
}
