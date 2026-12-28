package com.nativelongisland.onthissite.watch;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationText;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.LongTextComplicationData;
import androidx.wear.watchface.complications.data.TimeFormatComplicationText;

/** The day; and for an hour after something was earned, that. */
public class NewsSource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        String news = sample ? "+5 wampum earned" : Kept.news(this);
        ComplicationText words = news.isEmpty() ? new TimeFormatComplicationText.Builder("EEE, MMM d").build() : text(news);
        return new LongTextComplicationData.Builder(words, words).setTapAction(open()).build();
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
