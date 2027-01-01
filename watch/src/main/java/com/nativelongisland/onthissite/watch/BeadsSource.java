package com.nativelongisland.onthissite.watch;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.ShortTextComplicationData;

/** The points of all the wampum beads that the person has. */
public class BeadsSource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        org.json.JSONObject state = Kept.state(this);
        String key = state.has("balance") ? "balance" : "points";
        boolean known = sample || Kept.signed(this) && state.has(key);
        String points = sample ? "250" : known ? Kept.count(state.optInt(key)) : "–";
        return new ShortTextComplicationData.Builder(text(points), text(getString(R.string.points_long, points)))
            .setTitle(text(getString(R.string.points))).setSmallImage(picture(R.drawable.bead)).setMonochromaticImage(mark(R.drawable.bead)).setTapAction(open()).build();
    }
}
