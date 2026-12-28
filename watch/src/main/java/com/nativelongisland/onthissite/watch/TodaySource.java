package com.nativelongisland.onthissite.watch;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationText;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.RangedValueComplicationData;
import androidx.wear.watchface.complications.data.ShortTextComplicationData;
import org.json.JSONArray;

/** How many of the day's three tasks are done, for the three beads on our watch face, and how many are left in words. */
public class TodaySource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        JSONArray today = sample || !Kept.signed(this) ? null : Kept.today(this);
        int all = today == null || today.length() == 0 ? 3 : today.length(), done = sample ? 1 : today == null ? 0 : Kept.done(today), left = all - done;
        boolean known = sample || today != null;
        String words = !known ? "–" : left == 0 ? getString(R.string.all_done) : getString(R.string.left, left);
        ComplicationText said = text(getString(R.string.today_long, getString(R.string.done_of, done, all))), title = text(getString(R.string.today));
        if (type == ComplicationType.RANGED_VALUE) return new RangedValueComplicationData.Builder(done, 0, all, said).setText(text(words)).setTitle(title).setTapAction(open()).build();
        return new ShortTextComplicationData.Builder(text(words), said).setTitle(title).setMonochromaticImage(mark(known && left == 0 ? R.drawable.bead : R.drawable.bead_open)).setTapAction(open()).build();
    }
}
