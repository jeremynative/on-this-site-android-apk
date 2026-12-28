package com.nativelongisland.onthissite;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;
import org.json.JSONObject;

/**
 * Test app only: a watch, a page and a server that aren't there, so that the way of the steps can be followed.
 * am broadcast -n com.nativelongisland.onthissite.qa/com.nativelongisland.onthissite.StandInWatch
 *   --es state '{"id":7,"walking":true,...}' as the page tells the widget; --es server http://127.0.0.1:8099/ (with adb reverse)
 *   --ei steps 3200 as our watch app sends them, by Google's way where this device has it; --es phone N: the phone itself counted N today; --ez link true|false: it may send them, or no more; --ez tell true: a quarter of an hour is over
 */
public class StandInWatch extends BroadcastReceiver {
    private static final String TAG = "OnThisSiteSteps";

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        if (intent.hasExtra("server")) StepsTeller.qaServer = intent.getStringExtra("server");
        if (intent.hasExtra("state")) StepsWidget.take(app, intent.getStringExtra("state"), "", "");
        if (intent.hasExtra("phone")) {
            try {
                StepsWidget.takeSteps(app, new JSONObject().put(StepReader.dayName(System.currentTimeMillis()), Integer.parseInt(intent.getStringExtra("phone"))));
            } catch (org.json.JSONException impossible) {
                Log.w(TAG, "QA", impossible);
            }
        }
        if (intent.hasExtra("steps")) {
            String day = StepReader.dayName(System.currentTimeMillis());
            int steps = intent.getIntExtra("steps", 0);
            PutDataMapRequest request = PutDataMapRequest.create("/on-this-site/steps");
            request.getDataMap().putString("day", day);
            request.getDataMap().putInt("steps", steps);
            Wearable.getDataClient(app).putDataItem(request.asPutDataRequest().setUrgent())
                .addOnSuccessListener(item -> Log.i(TAG, "The stand-in watch sent " + steps + " by Google's way."))
                .addOnFailureListener(none -> {
                    Log.i(TAG, "No way for a watch on this device; " + steps + " handed over.");
                    WatchSteps.take(app, day, steps);
                });
        }
        if (intent.hasExtra("link")) WatchSteps.link(app, intent.getBooleanExtra("link", false));
        if (intent.getBooleanExtra("tell", false)) {
            PendingResult later = goAsync();
            StepReader.read(app, days -> StepsTeller.tell(app, days == null ? new JSONObject() : days, true, later::finish));
        }
        Log.i(TAG, "QA: the watch today " + WatchSteps.today(app) + ", the walk's key " + (StepsWidget.state(app).has("key") ? "is there" : "is gone") + ".");
    }
}
