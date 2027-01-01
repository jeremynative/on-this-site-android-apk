package com.nativelongisland.onthissite;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Log;
import com.google.android.gms.wearable.Asset;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Tells the app on the person's own Wear OS watch what the home screen widget knows (Jeremy, 2026-12-27: "a custom watchface
 * that features my character from the app ... customize it and have it sync rewards"): the figure, the goal, the points,
 * what is left today and this week, and whether there is a walk to count for. No name, no account number, no steps and no
 * place. The watch counts for itself, and for somebody on the walk it sends its number back (WatchSteps). It goes through Google Play services: straight over when the two are near each other, otherwise by way
 * of Google's servers, as the privacy page says. Without a watch it goes nowhere.
 */
final class WatchLink {
    private static final String TAG = "OnThisSiteWatchLink";
    private static final String PATH = "/on-this-site/state";
    private static final String PREFS = "watch_link";
    // (the page tells its state each minute: a phone that cannot tell a watch is not asked again at once)
    private static final long AGAIN = 30 * 60 * 1000L;
    private static long failedAt;

    private WatchLink() {}

    /** `said`: the state as StepsWidget keeps it; `figure`: the name of the figure, "none" or "" without one; `file`: its picture. */
    static synchronized void tell(Context app, JSONObject said, String figure, File file) {
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            int id = said.optInt("id"), points = said.optInt("points", -1), had = prefs.getInt("id", 0) == id ? prefs.getInt("points", -1) : -1;
            JSONObject news = new JSONObject(prefs.getInt("id", 0) == id ? prefs.getString("news", "{}") : "{}");
            // Points that came since the last time, not those of the first time or of another person.
            if (id > 0 && had >= 0 && points > had) news = new JSONObject().put("words", app.getString(R.string.watch_earned, points - had)).put("at", System.currentTimeMillis());
            JSONObject state = new JSONObject().put("signed", id > 0);
            if (id > 0) {
                for (String name : new String[] { "goal", "points", "balance", "earnedToday", "day", "tasks", "next", "week" }) if (said.has(name)) state.put(name, said.get(name));
                if (news.has("words")) state.put("news", news);
                if (said.optBoolean("walking")) state.put("walking", true);
                // (they switched walking off: the watch face shows no steps then)
                if (said.optBoolean("hide")) state.put("hide", true);
            }
            boolean drawn = id > 0 && !figure.isEmpty() && !"none".equals(figure) && file.isFile();
            String told = state + "|" + (drawn ? figure : "");
            prefs.edit().putInt("id", id).putInt("points", points >= 0 ? points : had).putString("news", news.toString()).apply();
            if (told.equals(prefs.getString("told", "")) || failedAt > 0 && SystemClock.elapsedRealtime() - failedAt < AGAIN) return;
            PutDataMapRequest request = PutDataMapRequest.create(PATH);
            request.getDataMap().putString("state", state.toString());
            request.getDataMap().putString("figure", drawn ? figure : "");
            if (drawn) request.getDataMap().putAsset("picture", Asset.createFromBytes(bytes(file)));
            Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent())
                .addOnSuccessListener(item -> prefs.edit().putString("told", told).apply())
                .addOnFailureListener(error -> {
                    failedAt = SystemClock.elapsedRealtime();
                    Log.d(TAG, "No watch to tell.", error);
                });
        } catch (JSONException | IOException | RuntimeException error) {
            Log.w(TAG, "The watch could not be told.", error);
        }
    }

    private static byte[] bytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] part = new byte[16384];
            for (int read; (read = in.read(part)) > 0; ) out.write(part, 0, read);
            return out.toByteArray();
        }
    }
}
