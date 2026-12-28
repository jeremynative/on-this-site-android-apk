package com.nativelongisland.onthissite.watch;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.ShortTextComplicationData;
import org.json.JSONArray;

/** How many of the day's three beads are earned. */
public class TodaySource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        JSONArray today = sample || !Kept.signed(this) ? null : Kept.today(this);
        String words = sample ? "1 of 3" : today == null ? "–" : getString(R.string.done_of, Kept.done(today), today.length());
        return new ShortTextComplicationData.Builder(text(words), text(getString(R.string.today_long, words)))
            .setTitle(text(getString(R.string.today))).setSmallImage(picture(today != null && Kept.done(today) == today.length() ? R.drawable.bead : R.drawable.bead_open)).setTapAction(open()).build();
    }
}
