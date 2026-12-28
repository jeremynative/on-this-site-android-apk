package com.nativelongisland.onthissite.watch;

import android.app.AlarmManager;
import android.util.Log;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.Asset;
import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.DataItem;
import com.google.android.gms.wearable.DataMap;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.Wearable;
import com.google.android.gms.wearable.WearableListenerService;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/** Takes what the phone tells, whenever it is something new; also what it told while the watch was away or without this app. */
public class FromPhone extends WearableListenerService {
    static final String PATH = "/on-this-site/state";

    @Override
    public void onDataChanged(DataEventBuffer events) {
        for (DataEvent event : events) {
            if (event.getType() == DataEvent.TYPE_CHANGED && PATH.equals(event.getDataItem().getUri().getPath())) take(this, event.getDataItem());
        }
    }

    /** Not on the main thread: a picture may still have to come over. */
    static void take(android.content.Context context, DataItem item) {
        DataMap told = DataMapItem.fromDataItem(item).getDataMap();
        String name = told.getString("figure", "");
        Asset picture = told.getAsset("picture");
        try {
            if (picture == null) {
                Kept.keepFigure(context, name, null);
            } else if (!name.equals(Kept.figureName(context))) {
                try (InputStream in = Tasks.await(Wearable.getDataClient(context).getFdForAsset(picture), 30, TimeUnit.SECONDS).getInputStream()) {
                    Kept.keepFigure(context, name, in);
                }
            }
        } catch (Exception error) {
            Log.w(Kept.TAG, "The figure did not come over.", error);
        }
        Kept.keepState(context, told.getString("state", "{}"));
        Kept.show(context);
        StepsToPhone.follow(context);
        // (the words about what was earned go again after an hour)
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        if (alarms != null && !Kept.news(context).isEmpty()) {
            alarms.set(AlarmManager.RTC, System.currentTimeMillis() + Kept.NEWS_LASTS + 60000, NewsSource.over(context));
        }
    }

    /** What the phone told last, for a watch app that was just installed or opened. */
    static void ask(android.content.Context context, Runnable then) {
        Wearable.getDataClient(context).getDataItems().addOnSuccessListener(items -> {
            java.util.ArrayList<DataItem> found = new java.util.ArrayList<>();
            for (DataItem item : items) if (PATH.equals(item.getUri().getPath())) found.add(item.freeze());
            items.release();
            new Thread(() -> {
                for (DataItem item : found) take(context, item);
                then.run();
            }).start();
        }).addOnFailureListener(error -> {
            Log.w(Kept.TAG, "The phone could not be asked.", error);
            then.run();
        });
    }
}
