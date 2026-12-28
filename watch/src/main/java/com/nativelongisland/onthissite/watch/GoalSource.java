package com.nativelongisland.onthissite.watch;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.RangedValueComplicationData;

/** The goal of steps for a day, set in the phone's app; the watch face puts the watch's own steps against it. */
public class GoalSource extends Source {
    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        int goal = sample ? 10000 : Kept.goal(this);
        return new RangedValueComplicationData.Builder(0, 0, goal, text(getString(R.string.goal, Kept.count(goal))))
            .setText(text(Kept.count(goal))).setTapAction(open()).build();
    }
}
