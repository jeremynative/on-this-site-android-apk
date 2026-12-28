package com.nativelongisland.onthissite.watch;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.health.services.client.HealthServices;
import androidx.health.services.client.PassiveListenerService;
import androidx.health.services.client.PassiveMonitoringClient;
import androidx.health.services.client.data.DataPointContainer;
import androidx.health.services.client.data.DataType;
import androidx.health.services.client.data.IntervalDataPoint;
import androidx.health.services.client.data.PassiveListenerConfig;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;
import com.google.android.gms.wearable.WearableListenerService;
import com.google.common.util.concurrent.ListenableFuture;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

/**
 * The steps this watch counted today, for the app on the person's phone (Jeremy, 2026-12-28: "the steps from my watch and
 * the app widget and the website are still out of sync"; "Yes, straight from the watch"). Without it the phone hears of them
 * only when the watch's own maker hands them over. It begins with the button on this app's page and Android's question about
 * physical activity, and only for somebody on the walk; when the walk is over, or nobody is logged in, it ends. One number
 * for the day goes over: no place, no time, nothing else.
 */
public class StepsToPhone extends PassiveListenerService {
    static final String PATH = "/on-this-site/steps";
    private static final long REST = 60_000L;

    /** Whether the page offers it: a build that may count, and somebody on the walk. */
    static boolean wanted(Context context) {
        return BuildConfig.STEP_COUNTING && Kept.signed(context) && Kept.state(context).optBoolean("walking");
    }

    static boolean allowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Begins, goes on or ends, as it stands now. Asking to be told again changes nothing. */
    static void follow(Context context) {
        if (!BuildConfig.STEP_COUNTING) return;
        Context app = context.getApplicationContext();
        boolean on = wanted(app) && allowed(app);
        if (!on && !prefs(app).getBoolean("on", false)) return;
        try {
            PassiveMonitoringClient steps = HealthServices.getClient(app).getPassiveMonitoringClient();
            if (on) {
                after(app, "The watch tells its steps", steps.setPassiveListenerServiceAsync(StepsToPhone.class, PassiveListenerConfig.builder().setDataTypes(Set.of(DataType.STEPS_DAILY)).build()), () -> {
                    prefs(app).edit().putBoolean("on", true).apply();
                    String today = LocalDate.now().toString();
                    // (somebody who sits still gives no steps yet: the phone hears at once that they will come)
                    if (!today.equals(prefs(app).getString("day", ""))) put(app, today, 0);
                    after(app, "The newest steps are asked for", steps.flushAsync(), null);
                });
            } else {
                after(app, "The watch tells no more steps", steps.clearPassiveListenerServiceAsync(), null);
                prefs(app).edit().clear().apply();
                Wearable.getDataClient(app).deleteDataItems(new Uri.Builder().scheme("wear").path(PATH).build());
            }
        } catch (RuntimeException missing) {
            Log.w(Kept.TAG, "This watch gives no steps.", missing);
        }
    }

    private static void after(Context app, String what, ListenableFuture<?> asked, Runnable then) {
        asked.addListener(() -> {
            try {
                asked.get();
                Log.d(Kept.TAG, what + ".");
                if (then != null) then.run();
            } catch (Exception error) {
                Log.w(Kept.TAG, what + ": not done.", error);
            }
        }, app.getMainExecutor());
    }

    @Override
    public void onNewDataPointsReceived(DataPointContainer points) {
        Instant started = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime());
        LocalDate day = null;
        long steps = 0;
        // (the watch gives the day's sum again and again: of the newest day the largest)
        for (IntervalDataPoint<Long> point : points.getData(DataType.STEPS_DAILY)) {
            LocalDate of = point.getEndInstant(started).atZone(ZoneId.systemDefault()).toLocalDate();
            if (day != null && of.isBefore(day)) continue;
            steps = of.equals(day) ? Math.max(steps, point.getValue()) : point.getValue();
            day = of;
            Log.d(Kept.TAG, "The watch counted " + point.getValue() + " steps since " + point.getStartInstant(started).atZone(ZoneId.systemDefault()).toLocalDateTime() + ".");
        }
        if (day != null) counted(getApplicationContext(), day.toString(), (int) Math.min(steps, 100000));
    }

    /** Sent on at once, or a minute after the last ones; whatever comes in between goes along. */
    static synchronized void counted(Context app, String day, int steps) {
        SharedPreferences kept = prefs(app);
        if (!wanted(app) || day.equals(kept.getString("day", "")) && steps <= kept.getInt("steps", 0)) return;
        kept.edit().putString("day", day).putInt("steps", steps).apply();
        long now = SystemClock.elapsedRealtime(), last = kept.getLong("at", 0), next = last > now ? now : Math.max(now, last + REST);
        if (next == now) {
            send(app);
            return;
        }
        AlarmManager alarms = app.getSystemService(AlarmManager.class);
        if (alarms != null) alarms.set(AlarmManager.ELAPSED_REALTIME, next, PendingIntent.getBroadcast(app, 0, new Intent(app, Again.class).setAction("send"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }

    private static void send(Context app) {
        SharedPreferences kept = prefs(app);
        if (!wanted(app) || kept.getInt("steps", 0) <= 0) return;
        put(app, kept.getString("day", ""), kept.getInt("steps", 0));
        kept.edit().putLong("at", SystemClock.elapsedRealtime()).apply();
    }

    private static void put(Context app, String day, int steps) {
        PutDataMapRequest request = PutDataMapRequest.create(PATH);
        request.getDataMap().putString("day", day);
        request.getDataMap().putInt("steps", steps);
        Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent())
            .addOnSuccessListener(item -> Log.d(Kept.TAG, steps == 0 ? "The phone knows that steps will come." : "The phone was told the steps."))
            .addOnFailureListener(error -> Log.w(Kept.TAG, "The phone could not be told the steps.", error));
    }

    /** The phone's app or its widget is being looked at and wants the newest number; the answer goes the way above. */
    public static class Asked extends WearableListenerService {
        @Override
        public void onMessageReceived(MessageEvent message) {
            if (PATH.equals(message.getPath()) && wanted(this) && allowed(this)) follow(this);
        }
    }

    /** The watch was switched on, this app was brought up to date, or a minute is over since the last number. */
    public static class Again extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            if ("send".equals(intent.getAction())) {
                send(app);
                return;
            }
            PendingResult later = goAsync();
            follow(app);
            new Handler(Looper.getMainLooper()).postDelayed(later::finish, 8000);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("steps", Context.MODE_PRIVATE);
    }
}
