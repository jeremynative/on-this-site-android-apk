package com.nativelongisland.onthissite.watch;

import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.RangedValueComplicationData;

/** The goal of steps for a day, set in the phone's app; the watch face puts the watch's own steps against it. */
public class GoalSource extends Source {
    // Only our watch face asks for the goal: this says whether it is on, which Android forgets when the face is renewed.
    @Override
    public void onComplicationActivated(int slot, ComplicationType type) {
        FacePush.keepShown(this, true);
    }

    @Override
    public void onComplicationDeactivated(int slot) {
        FacePush.keepShown(this, false);
    }

    @Override
    ComplicationData data(ComplicationType type, boolean sample) {
        int goal = sample ? 10000 : Kept.goal(this);
        // (a 1 tells the watch face to show no steps: they switched walking off)
        return new RangedValueComplicationData.Builder(!sample && Kept.state(this).optBoolean("hide") ? 1 : 0, 0, goal, text(getString(R.string.goal, Kept.count(goal))))
            .setText(text(Kept.count(goal))).setTapAction(open()).build();
    }
}
