package com.nativelongisland.onthissite;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Only in the test app: the home screen widget in all its layouts and at the sizes that phones give it, on one page, to see
 * whether every word fits. adb shell am start -n com.nativelongisland.onthissite.qa/com.nativelongisland.onthissite.WidgetSheet --ei left 3 --ei found 1
 */
public class WidgetSheet extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        int left = getIntent().getIntExtra("left", 3), found = getIntent().getIntExtra("found", 1), points = getIntent().getIntExtra("points", 4250);
        String day = StepsWidget.newYorkDay(), tasks = "[[\"Read about a place near you\"," + (left < 3) + "],[\"Learn the word of the day\"," + (left < 2) + "],[\"Walk to a digital wigwam\"," + (left < 1) + "]]";
        getSharedPreferences("steps_widget", Context.MODE_PRIVATE).edit().putString("state", "{\"id\":1,\"day\":\"" + day + "\",\"walking\":true,\"goal\":10000,\"points\":" + points + ",\"tasks\":" + tasks
            + ",\"week\":[[\"The wigwam near the shore\"," + (found > 0) + "],[\"The wigwam near the pond\"," + (found > 1) + "]]}").apply();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xff777777);
        Bitmap ring = StepsWidget.ring(this);
        int row = R.layout.widget_steps_row, medium = R.layout.widget_steps_medium, large = R.layout.widget_steps_large;
        for (int[] one : new int[][] { { row, 240, 52 }, { row, 270, 62 }, { row, 320, 70 }, { row, 384, 88 }, { medium, 240, 130 }, { medium, 320, 150 }, { medium, 384, 180 }, { large, 320, 320 } }) {
            float dp = getResources().getDisplayMetrics().density;
            TextView size = new TextView(this);
            size.setText(one[1] + " × " + one[2]);
            size.setTextSize(9);
            page.addView(size);
            FrameLayout frame = new FrameLayout(this);
            page.addView(frame, new LinearLayout.LayoutParams(Math.round(one[1] * dp), Math.round(one[2] * dp)));
            frame.addView(StepsWidget.views(this, one[0], ring, one[0] != large && one[1] < (one[0] == row ? StepsWidget.WIDE_ROW : StepsWidget.WIDE)).apply(getApplicationContext(), frame));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        scroll.setFitsSystemWindows(true);
    }
}
