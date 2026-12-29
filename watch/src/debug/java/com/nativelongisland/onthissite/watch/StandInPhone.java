package com.nativelongisland.onthissite.watch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import com.google.android.gms.wearable.Asset;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Test app only: says what the phone's WatchLink would say, by the same road, so that a watch without a phone can be tried.
 * am broadcast -n com.nativelongisland.onthissite.qa/com.nativelongisland.onthissite.watch.StandInPhone --ei points 4270 --ei done 3
 *   --ei earned 20 [--ez walking true | --ez hide true] [--ei steps 3200 as if the watch had counted them] [--es figure NAME --es picture /data/data/.../files/other.png | --ez signed false]
 */
public class StandInPhone extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent.hasExtra("steps")) {
            StepsToPhone.counted(context.getApplicationContext(), java.time.LocalDate.now().toString(), intent.getIntExtra("steps", 0));
            return;
        }
        boolean signed = intent.getBooleanExtra("signed", true);
        int done = intent.getIntExtra("done", 0), earned = intent.getIntExtra("earned", 0);
        String state = !signed ? "{\"signed\":false}" : "{\"signed\":true,\"walking\":" + intent.getBooleanExtra("walking", false) + ",\"hide\":" + intent.getBooleanExtra("hide", false) + ",\"goal\":" + intent.getIntExtra("goal", 10000) + ",\"points\":" + intent.getIntExtra("points", 4250)
            + ",\"day\":\"" + Kept.newYorkDay() + "\",\"tasks\":[[\"Read about a place near you\"," + (done > 0) + "],[\"Learn the word of the day\"," + (done > 1) + "],[\"Walk to a digital wigwam\"," + (done > 2) + "]]"
            + ",\"next\":{},\"week\":[[\"The wigwam near the shore\",true],[\"The wigwam near the pond\",false]]"
            + (earned > 0 ? ",\"news\":{\"words\":\"+" + earned + " Wampum\",\"at\":" + System.currentTimeMillis() + "}" : "") + "}";
        PutDataMapRequest request = PutDataMapRequest.create("/on-this-site/state");
        request.getDataMap().putString("state", state);
        request.getDataMap().putString("figure", signed ? intent.getStringExtra("figure") == null ? "stand-in" : intent.getStringExtra("figure") : "");
        if (signed) {
            String from = intent.getStringExtra("picture");
            try (InputStream in = new FileInputStream(from == null ? new File(context.getFilesDir(), "figure.png") : new File(from)); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] part = new byte[16384];
                for (int read; (read = in.read(part)) > 0; ) out.write(part, 0, read);
                request.getDataMap().putAsset("picture", Asset.createFromBytes(out.toByteArray()));
            } catch (IOException none) {
                Log.d(Kept.TAG, "The stand-in phone has no figure.");
            }
        }
        Wearable.getDataClient(context).putDataItem(request.asPutDataRequest().setUrgent())
            .addOnSuccessListener(item -> Log.d(Kept.TAG, "The stand-in phone told: " + state))
            .addOnFailureListener(error -> Log.w(Kept.TAG, "The stand-in phone could not tell.", error));
    }
}
