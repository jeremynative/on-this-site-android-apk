package com.nativelongisland.onthissite.watch;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.LongTextComplicationData;

/** What was just earned, for an hour; then nothing, and the watch face shows the day in its place. */
public class NewsSource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        String news = sample ? "+5 points" : Kept.news(this);
        return news.isEmpty() ? null : new LongTextComplicationData.Builder(text(news), text(news)).setTapAction(open()).build();
    }

    static PendingIntent over(Context context) {
        return PendingIntent.getBroadcast(context, 2, new Intent(context, Over.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The hour is over. */
    public static class Over extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Kept.show(context);
        }
    }
}
