package com.nativelongisland.onthissite;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.util.Base64;
import android.util.Log;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The widget on the home screen (Jeremy, 2026-12-27: "the step count and the goal ... their character ... the points that
 * they've earned, along with the daily and weekly challenge remaining"). The page tells it everything but the steps
 * (widget() in the web's assets/js/talkhouse-walk.js); those it reads itself (StepReader), about every five minutes
 * while the phone is in use (Jeremy, 2026-12-27: "my watch has 100 steps more than the widget"). A new day brings three new things to do and a new week two digital wigwams, also when the app
 * isn't opened. No name stands on it: anybody may look at a home screen.
 */
public class StepsWidget extends AppWidgetProvider {
    static final String ACTION_OPEN = "com.nativelongisland.onthissite.action.WIDGET_OPEN";
    static final String EXTRA_OPEN = "widget_open";
    private static final String ACTION_REFRESH = "com.nativelongisland.onthissite.action.WIDGET_REFRESH";
    private static final String TAG = "OnThisSiteWidget";
    private static final String PREFS = "steps_widget";
    private static final String PREF_STATE = "state";
    private static final String PREF_FIGURE = "figure";
    private static final String PREF_DAYS = "days";
    private static final String FIGURE_FILE = "widget-figure.png";
    private static final int MAX_PICTURE = 600000;
    private static final int GOAL = 10000;
    private static final long EVERY = 5 * 60 * 1000L;
    private static final int RING = 420;

    // ---- What the page tells ----

    /**
     * Takes what the page knows. `figure`: the name of the person's figure, "none" when they have none, "" when the page
     * doesn't know yet; `picture`: its picture. Answers with the name of the figure it has, so that the page draws one only
     * when it is another.
     */
    static synchronized String take(Context context, String state, String figure, String picture) {
        Context app = context.getApplicationContext();
        try {
            JSONObject said = new JSONObject(state), had = state(app);
            SharedPreferences.Editor edit = prefs(app).edit();
            boolean another = said.optInt("id") != had.optInt("id"), changed = another || !said.toString().equals(had.toString());
            String name = another ? "" : prefs(app).getString(PREF_FIGURE, "");
            if (another) forgetFigure(app);
            if ("none".equals(figure) && !"none".equals(name)) {
                forgetFigure(app);
                name = "none";
                changed = true;
            } else if (!figure.isEmpty() && !figure.equals(name) && !picture.isEmpty() && keepFigure(app, picture)) {
                name = figure;
                changed = true;
            }
            edit.putString(PREF_STATE, said.toString()).putString(PREF_FIGURE, name).apply();
            if (!said.optBoolean("walking")) WatchSteps.forget(app);
            // Switched off, on whichever device: this phone counts no more either.
            if (said.optBoolean("hide") && !(!another && had.optBoolean("hide"))) {
                prefs(app).edit().remove(PREF_DAYS).apply();
                StepReader.stop(app);
            }
            StepsTeller.follow(app, said);
            WatchLink.tell(app, said, name, new File(app.getFilesDir(), FIGURE_FILE));
            // (Google Play's copy has no widget to draw, but it tells the person's watch the same)
            if (changed) new Handler(Looper.getMainLooper()).post(() -> draw(app));
            return name;
        } catch (JSONException error) {
            Log.w(TAG, "The page's words for the widget could not be read.", error);
            return "";
        }
    }

    /** The steps just read, by the page or by the widget itself. A day's number only grows. */
    static void takeSteps(Context context, JSONObject days) {
        Context app = context.getApplicationContext();
        if (keepSteps(app, days)) draw(app);
    }

    /** The key is no longer good (StepsTeller). */
    static synchronized void forgetKey(Context app, String key) {
        JSONObject state = state(app);
        if (!key.equals(state.optString("key"))) return;
        state.remove("key");
        prefs(app).edit().putString(PREF_STATE, state.toString()).apply();
        StepsTeller.follow(app, state);
    }

    /** The walk is over, and every step of it is forgotten. */
    static void forgetSteps(Context context) {
        prefs(context).edit().remove(PREF_DAYS).apply();
        WatchSteps.forget(context.getApplicationContext());
        forgetKey(context.getApplicationContext(), state(context).optString("key"));
        draw(context.getApplicationContext());
    }

    // ---- Putting it on the home screen ----

    static boolean canOffer(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        return manager != null && manager.isRequestPinAppWidgetSupported() && placed(context, manager).length == 0;
    }

    /** Android asks whether to put it there, and shows it as it will look: the one row, which a pull at its edge makes larger. */
    static void offer(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !canOffer(context)) return;
        Bundle extras = new Bundle();
        extras.putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, views(context, R.layout.widget_steps_row, ring(context), true));
        AppWidgetManager.getInstance(context).requestPinAppWidget(new ComponentName(context, StepsRowWidget.class), extras, null);
    }

    // ---- When it is drawn ----

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        String action = intent == null ? "" : String.valueOf(intent.getAction());
        if (AppWidgetManager.ACTION_APPWIDGET_DISABLED.equals(action)) {
            // (the last of one kind; there may be one of the other)
            AlarmManager alarms = app.getSystemService(AlarmManager.class);
            if (alarms != null && placed(app, AppWidgetManager.getInstance(app)).length == 0) alarms.cancel(refreshing(app));
            return;
        }
        if (AppWidgetManager.ACTION_APPWIDGET_DELETED.equals(action)) return;
        draw(app);
        if (AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED.equals(action) || !StepReader.recorderAllowed(app) || !state(app).optBoolean("walking")) return;
        // Reading takes a moment, and Android waits ten seconds for a receiver.
        PendingResult pending = goAsync();
        Handler hand = new Handler(Looper.getMainLooper());
        boolean[] ended = { false };
        Runnable end = () -> {
            if (ended[0]) return;
            ended[0] = true;
            pending.finish();
        };
        hand.postDelayed(end, 8000);
        WatchSteps.ask(app);
        StepReader.read(app, days -> hand.post(() -> {
            if (days != null) takeSteps(app, days);
            StepsTeller.tell(app, days, false, end);
        }));
    }

    private static void draw(Context app) {
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        if (manager == null) return;
        int[] ids = placed(app, manager);
        if (ids.length == 0) return;
        // It wakes nothing: while the phone sleeps the reading waits until somebody takes it up.
        AlarmManager alarms = app.getSystemService(AlarmManager.class);
        if (alarms != null) {
            alarms.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + EVERY, EVERY, refreshing(app));
        }
        Bitmap ring = ring(app);
        for (int id : ids) {
            try {
                manager.updateAppWidget(id, sized(app, manager, id, ring));
            } catch (RuntimeException error) {
                Log.w(TAG, "The widget could not be drawn.", error);
            }
        }
    }

    private static int[] placed(Context context, AppWidgetManager manager) {
        int[] some = manager.getAppWidgetIds(new ComponentName(context, StepsWidget.class)), rows = manager.getAppWidgetIds(new ComponentName(context, StepsRowWidget.class)), all = Arrays.copyOf(some, some.length + rows.length);
        System.arraycopy(rows, 0, all, some.length, rows.length);
        return all;
    }

    private static PendingIntent refreshing(Context app) {
        return PendingIntent.getBroadcast(app, 0, new Intent(app, StepsWidget.class).setAction(ACTION_REFRESH), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // ---- How it looks ----

    private static RemoteViews sized(Context app, AppWidgetManager manager, int id, Bitmap ring) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Of those that fit, Android takes the one nearest to the widget's size.
            Map<SizeF, RemoteViews> sizes = new HashMap<>();
            sizes.put(new SizeF(100, 40), views(app, R.layout.widget_steps_brief, ring, true));
            sizes.put(new SizeF(100, 110), views(app, R.layout.widget_steps_small, ring, true));
            sizes.put(new SizeF(240, 40), views(app, R.layout.widget_steps_row, ring, true));
            sizes.put(new SizeF(WIDE_ROW, 40), views(app, R.layout.widget_steps_row, ring, false));
            sizes.put(new SizeF(240, 130), views(app, R.layout.widget_steps_medium, ring, true));
            sizes.put(new SizeF(WIDE, 130), views(app, R.layout.widget_steps_medium, ring, false));
            sizes.put(new SizeF(240, 300), views(app, R.layout.widget_steps_large, ring, false));
            return new RemoteViews(sizes);
        }
        Bundle options = manager.getAppWidgetOptions(id);
        int width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (width < 240) return views(app, height < 110 ? R.layout.widget_steps_brief : R.layout.widget_steps_small, ring, true);
        return views(app, height < 130 ? R.layout.widget_steps_row : height < 300 ? R.layout.widget_steps_medium : R.layout.widget_steps_large, ring, width < (height < 130 ? WIDE_ROW : WIDE) && height < 300);
    }

    // From these widths on (dp) there is room for all the beads and wigwams beside the words; narrower, for one of each.
    static final int WIDE = 300, WIDE_ROW = 360;
    private static final int[] BEADS = { R.id.widget_bead_1, R.id.widget_bead_2, R.id.widget_bead_3 };
    private static final int[] TASKS = { R.id.widget_task_1, R.id.widget_task_2, R.id.widget_task_3 };
    private static final int[] WIGWAMS = { R.id.widget_wigwam_1, R.id.widget_wigwam_2 };
    private static final int[] FINDS = { R.id.widget_find_1, R.id.widget_find_2 };

    static RemoteViews views(Context app, int layout, Bitmap ring, boolean narrow) {
        RemoteViews views = new RemoteViews(app.getPackageName(), layout);
        JSONObject state = state(app);
        // `hide`: they switched walking off (Jeremy, 2026-12-28), and the widget is about their wampum alone.
        boolean signed = state.optInt("id") > 0, walking = signed && state.optBoolean("walking"), hide = signed && state.optBoolean("hide"), points = signed && state.has("points"), small = layout == R.layout.widget_steps_small, brief = layout == R.layout.widget_steps_brief, row = brief || layout == R.layout.widget_steps_row, large = layout == R.layout.widget_steps_large;
        int steps = stepsToday(app), goal = Math.max(1, state.optInt("goal", GOAL));
        views.setImageViewBitmap(R.id.widget_ring, ring);
        // (the narrowest card gives its words the room that its height would give the picture)
        if (narrow && layout == R.layout.widget_steps_medium && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) views.setViewLayoutWidth(R.id.widget_ring, 92, android.util.TypedValue.COMPLEX_UNIT_DIP);
        views.setOnClickPendingIntent(R.id.widget_root, opening(app, 1, hide ? "beads" : "walk"));
        views.setViewVisibility(R.id.widget_goal, hide && !(brief && points) ? View.GONE : View.VISIBLE);
        if (walking) {
            String count = count(steps);
            SpannableString words = new SpannableString(count + (steps == 1 ? " step" : " steps"));
            words.setSpan(new RelativeSizeSpan(.55f), count.length(), words.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            views.setTextViewText(R.id.widget_steps, words);
            views.setTextViewText(R.id.widget_goal, app.getString(steps >= goal ? (row ? R.string.widget_goal_reached_short : R.string.widget_goal_reached) : small || row ? R.string.widget_goal_short : R.string.widget_goal, count(goal)));
            views.setContentDescription(R.id.widget_ring, app.getString(R.string.widget_ring, count, count(goal)));
        } else {
            views.setTextViewText(R.id.widget_steps, app.getString(R.string.widget_name));
            if (hide) views.setTextViewText(R.id.widget_goal, points ? app.getString(R.string.widget_points, count(state.optInt("points"))) : "");
            else views.setTextViewText(R.id.widget_goal, app.getString(signed ? (brief ? R.string.widget_begin_short : R.string.widget_begin) : brief ? R.string.widget_sign_in_short : R.string.widget_sign_in));
            views.setContentDescription(R.id.widget_ring, "");
        }
        if (brief) return views;

        views.setViewVisibility(R.id.widget_points_row, points ? View.VISIBLE : View.GONE);
        if (points) {
            views.setTextViewText(R.id.widget_points, app.getString(R.string.widget_points, count(state.optInt("points"))));
            views.setOnClickPendingIntent(R.id.widget_points_row, opening(app, 2, "beads"));
        }
        // (somebody not logged in reads one sentence, over the whole of the row)
        if (row) views.setViewVisibility(R.id.widget_side, signed ? View.VISIBLE : View.GONE);
        if (small) return views;

        JSONArray tasks = signed ? tasksToday(state) : null, week = signed ? wigwams(state) : null;
        views.setViewVisibility(R.id.widget_today, tasks == null ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.widget_week, week == null ? View.GONE : View.VISIBLE);
        if (tasks != null) {
            int left = left(tasks);
            for (int index = 0; index < BEADS.length; index++) {
                views.setImageViewResource(BEADS[index], narrow ? (left == 0 ? R.drawable.widget_bead : R.drawable.widget_bead_open) : index < tasks.length() - left ? R.drawable.widget_bead : R.drawable.widget_bead_open);
                if (index > 0) views.setViewVisibility(BEADS[index], narrow ? View.GONE : View.VISIBLE);
                if (large) task(views, TASKS[index], tasks.optJSONArray(index));
            }
            String words = left == 0 ? app.getString(R.string.widget_today_done) : app.getResources().getQuantityString(R.plurals.widget_beads_left, left, left);
            views.setTextViewText(R.id.widget_today_words, words);
            views.setContentDescription(R.id.widget_today, words);
            views.setOnClickPendingIntent(R.id.widget_today, opening(app, 3, "today"));
        }
        if (week != null) {
            int found = week.length() - left(week);
            Bitmap wigwam = wigwam(app);
            for (int index = 0; index < WIGWAMS.length; index++) {
                if (wigwam != null) views.setImageViewBitmap(WIGWAMS[index], wigwam);
                views.setInt(WIGWAMS[index], "setImageAlpha", index < found ? 255 : 90);
                if (index > 0) views.setViewVisibility(WIGWAMS[index], narrow ? View.GONE : View.VISIBLE);
                if (large) task(views, FINDS[index], week.optJSONArray(index));
            }
            String words = app.getResources().getQuantityString(R.plurals.widget_wigwams_found, found, found);
            views.setTextViewText(R.id.widget_week_words, row || narrow ? app.getResources().getQuantityString(R.plurals.widget_wigwams_found_short, found, found) : words);
            views.setContentDescription(R.id.widget_week, words);
            views.setOnClickPendingIntent(R.id.widget_week, opening(app, 4, "week"));
        }
        return views;
    }

    // A thing to do by its name, with a mark once it is done.
    private static void task(RemoteViews views, int id, JSONArray task) {
        views.setViewVisibility(id, task == null ? View.GONE : View.VISIBLE);
        if (task == null) return;
        boolean done = task.optBoolean(1);
        views.setTextViewText(id, task.optString(0));
        views.setTextViewCompoundDrawablesRelative(id, done ? R.drawable.widget_done : R.drawable.widget_open, 0, 0, 0);
        views.setTextColor(id, done ? 0xffcdbbe2 : Color.WHITE);
    }

    private static PendingIntent opening(Context app, int code, String what) {
        Intent open = new Intent(app, MainActivity.class).setAction(ACTION_OPEN).putExtra(EXTRA_OPEN, what)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(app, 2300 + code, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // The person's figure on green ground under a light sky, as on their profile, within a ring that fills toward the goal.
    static Bitmap ring(Context app) {
        JSONObject state = state(app);
        float goal = Math.max(1, state.optInt("goal", GOAL)), far = state.optBoolean("walking") && state.optInt("id") > 0 ? Math.min(1f, stepsToday(app) / goal) : 0f, middle = RING / 2f, wide = 34, radius = middle - wide / 2 - 2, inner = radius - wide / 2 - 10;
        Bitmap picture = Bitmap.createBitmap(RING, RING, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG), paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(wide);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setColor(0x38ffffff);
        canvas.drawCircle(middle, middle, radius, line);
        if (far > 0) {
            line.setColor(Color.WHITE);
            line.setShader(new LinearGradient(0, 0, 0, RING, 0xfffffaf0, 0xffe6d8bd, Shader.TileMode.CLAMP));
            canvas.drawArc(new RectF(middle - radius, middle - radius, middle + radius, middle + radius), -90, Math.max(2f, 360 * far), false, line);
        }
        Path circle = new Path();
        circle.addCircle(middle, middle, inner, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(circle);
        paint.setShader(new LinearGradient(0, middle - inner, 0, middle + inner * .6f, 0xffbfdcea, 0xffeaf4f4, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, RING, RING, paint);
        paint.setShader(null);
        paint.setColor(0xff86a96c);
        canvas.drawOval(new RectF(middle - inner * 1.5f, middle + inner * .56f, middle + inner * 1.5f, middle + inner * 2), paint);
        Bitmap figure = figure(app);
        float foot = middle + inner * .84f, tall = inner * 1.58f;
        if (figure != null) {
            // (somebody in a car or a canoe is wider than tall)
            float size = Math.min(tall / figure.getHeight(), inner * 1.5f / figure.getWidth()), half = figure.getWidth() * size / 2;
            canvas.drawBitmap(figure, null, new RectF(middle - half, foot - figure.getHeight() * size, middle + half, foot), paint);
        } else {
            walker(canvas, middle, foot, tall / 24);
        }
        canvas.restore();
        // (the edge of the clipped circle is rough; a thin line over it isn't)
        line.setShader(null);
        line.setStrokeWidth(4);
        line.setColor(0xff4e3073);
        canvas.drawCircle(middle, middle, inner, line);
        return picture;
    }

    // Until somebody has made a figure: the walking figure of the app's own buttons.
    private static void walker(Canvas canvas, float middle, float foot, float size) {
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setColor(0xff3d2160);
        canvas.save();
        canvas.translate(middle - 12.4f * size, foot - 21.6f * size);
        canvas.scale(size, size);
        canvas.drawCircle(13.2f, 3.9f, 2.1f, line);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        for (float[] way : new float[][] { { 12.7f, 8.2f, 11.4f, 13.8f, 14.6f, 16.9f, 15.7f, 21.2f }, { 11.4f, 13.8f, 9.8f, 17.6f, 6.9f, 20.8f }, { 12.5f, 8.7f, 9, 10.5f, 8, 13.6f }, { 12.7f, 8.7f, 15, 11.6f, 17.9f, 12.2f } }) {
            Path path = new Path();
            path.moveTo(way[0], way[1]);
            for (int at = 2; at < way.length; at += 2) path.lineTo(way[at], way[at + 1]);
            canvas.drawPath(path, line);
        }
        canvas.restore();
    }

    // ---- What it knows ----

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static JSONObject state(Context app) {
        try {
            return new JSONObject(prefs(app).getString(PREF_STATE, "{}"));
        } catch (JSONException error) {
            return new JSONObject();
        }
    }

    private static synchronized boolean keepSteps(Context app, JSONObject days) {
        SharedPreferences prefs = prefs(app);
        try {
            String had = prefs.getString(PREF_DAYS, "{}"), first = StepReader.dayName(System.currentTimeMillis() - 86400000L);
            JSONObject both = StepReader.larger(new JSONObject(had), days), kept = new JSONObject();
            // (yesterday and today: more is never shown)
            for (Iterator<String> names = both.keys(); names.hasNext(); ) {
                String day = names.next();
                if (day.compareTo(first) >= 0) kept.put(day, both.optInt(day));
            }
            if (kept.toString().equals(had)) return false;
            prefs.edit().putString(PREF_DAYS, kept.toString()).apply();
            return true;
        } catch (JSONException error) {
            return false;
        }
    }

    private static int stepsToday(Context app) {
        return stepsOf(app, StepReader.dayName(System.currentTimeMillis()));
    }

    static int stepsOf(Context app, String day) {
        try {
            return new JSONObject(prefs(app).getString(PREF_DAYS, "{}")).optInt(day);
        } catch (JSONException error) {
            return 0;
        }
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

    /** Today's three, [name, done]; those of a later day than the page's own from what it said of the days to come. Null: unknown. */
    private static JSONArray tasksToday(JSONObject state) {
        String today = newYorkDay();
        if (today.equals(state.optString("day"))) return state.optJSONArray("tasks");
        JSONObject next = state.optJSONObject("next");
        JSONArray names = next == null ? null : next.optJSONArray(today);
        if (names == null) return null;
        JSONArray tasks = new JSONArray();
        for (int index = 0; index < names.length(); index++) tasks.put(new JSONArray().put(names.optString(index)).put(false));
        return tasks;
    }

    /** The week's two digital wigwams, [name, found]; in a new week both are hidden again. */
    private static JSONArray wigwams(JSONObject state) {
        JSONArray week = state.optJSONArray("week");
        if (week == null || mondayOf(newYorkDay()).equals(mondayOf(state.optString("day")))) return week;
        JSONArray hidden = new JSONArray();
        for (int index = 0; index < week.length(); index++) hidden.put(new JSONArray().put(week.optJSONArray(index).optString(0)).put(false));
        return hidden;
    }

    private static int left(JSONArray tasks) {
        int left = 0;
        for (int index = 0; index < tasks.length(); index++) if (!tasks.optJSONArray(index).optBoolean(1)) left++;
        return left;
    }

    private static String count(int number) {
        return NumberFormat.getIntegerInstance(Locale.US).format(number);
    }

    // ---- Pictures ----

    private static Bitmap wigwam(Context app) {
        try (InputStream input = app.getAssets().open("assets/map-icons/animal-little-wigwam.png")) {
            return BitmapFactory.decodeStream(input);
        } catch (IOException missing) {
            return null;
        }
    }

    private static Bitmap figure(Context app) {
        File file = new File(app.getFilesDir(), FIGURE_FILE);
        return file.isFile() ? BitmapFactory.decodeFile(file.getPath()) : null;
    }

    private static void forgetFigure(Context app) {
        File file = new File(app.getFilesDir(), FIGURE_FILE);
        if (file.isFile() && !file.delete()) Log.w(TAG, "The old figure is still there.");
    }

    // Keeps the page's picture without the empty space around the figure.
    private static boolean keepFigure(Context app, String picture) {
        int comma = picture.indexOf(',');
        if (!picture.startsWith("data:image/") || comma < 0 || picture.length() > MAX_PICTURE) return false;
        try {
            byte[] bytes = Base64.decode(picture.substring(comma + 1), Base64.DEFAULT);
            Bitmap whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (whole == null || whole.getWidth() > 1200 || whole.getHeight() > 1200) return false;
            Rect seen = new Rect(whole.getWidth(), whole.getHeight(), -1, -1);
            int[] row = new int[whole.getWidth()];
            for (int y = 0; y < whole.getHeight(); y++) {
                whole.getPixels(row, 0, row.length, 0, y, row.length, 1);
                for (int x = 0; x < row.length; x++) {
                    if (Color.alpha(row[x]) > 24) seen.set(Math.min(seen.left, x), Math.min(seen.top, y), Math.max(seen.right, x), Math.max(seen.bottom, y));
                }
            }
            if (seen.right <= seen.left || seen.bottom <= seen.top) return false;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Bitmap.createBitmap(whole, seen.left, seen.top, seen.width() + 1, seen.height() + 1).compress(Bitmap.CompressFormat.PNG, 100, out);
            try (FileOutputStream file = new FileOutputStream(new File(app.getFilesDir(), FIGURE_FILE))) {
                out.writeTo(file);
            }
            return true;
        } catch (IOException | IllegalArgumentException error) {
            Log.w(TAG, "The figure's picture could not be kept.", error);
            return false;
        }
    }
}
