package com.nativelongisland.onthissite.watch;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;

/** The watch app's one page: the figure, the points, what is left today and this week, and the button for the watch face. */
public class WatchActivity extends Activity {
    private static final String SWITCH = "com.google.wear.permission.SET_PUSHED_WATCH_FACE_AS_ACTIVE";
    private View drawn;
    private String said = "";
    private boolean busy, on, looked;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        draw();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Kept.show(this);
        FromPhone.ask(this, () -> {
            FacePush.renew(getApplicationContext());
            boolean now = FacePush.supported() && FacePush.on(this);
            runOnUiThread(() -> {
                on = now;
                looked = true;
                if (on && !busy) said = "";
                draw();
            });
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] answers) {
        putOn(answers.length > 0 && answers[0] == PackageManager.PERMISSION_GRANTED);
    }

    private void press() {
        if (busy) return;
        if (FacePush.supported() && checkSelfPermission(SWITCH) != PackageManager.PERMISSION_GRANTED) requestPermissions(new String[] { SWITCH }, 1);
        else putOn(true);
    }

    private void putOn(boolean choose) {
        busy = true;
        said = getString(R.string.putting_on);
        draw();
        new Thread(() -> {
            FacePush.Outcome outcome = FacePush.put(getApplicationContext(), choose);
            runOnUiThread(() -> {
                busy = false;
                on = outcome == FacePush.Outcome.ON;
                said = getString(on ? R.string.is_on : outcome == FacePush.Outcome.CHOOSE ? R.string.choose : outcome == FacePush.Outcome.TOO_OLD ? R.string.too_old : R.string.not_put_on);
                draw();
            });
        }).start();
    }

    private int dp(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private void draw() {
        if (isFinishing()) return;
        View before = drawn;
        int at = before == null ? 0 : before.getScrollY();
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(28), dp(18), dp(28), dp(48));
        Bitmap figure = Kept.figure(this);
        ImageView picture = new ImageView(this);
        if (figure == null) picture.setImageResource(R.drawable.walker);
        else picture.setImageBitmap(figure);
        page.addView(picture, new LinearLayout.LayoutParams(dp(110), dp(84)));
        if (!Kept.signed(this)) words(page, getString(R.string.log_in), 14, false, 8);
        else {
            if (Kept.state(this).has("points")) words(page, getString(R.string.points_long, Kept.count(Kept.state(this).optInt("points"))), 20, true, 4);
            String news = Kept.news(this);
            if (!news.isEmpty()) words(page, news, 14, false, 0);
        }
        if (!said.isEmpty() || on) words(page, said.isEmpty() ? getString(R.string.is_on) : said, 13, false, 8);
        if (looked && !on && !busy) {
            Button button = new Button(this);
            button.setText(R.string.put_on);
            button.setAllCaps(false);
            button.setTextSize(15);
            button.setTextColor(0xff2c1846);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(0xfffffaf0);
            shape.setCornerRadius(dp(26));
            button.setBackground(shape);
            button.setOnClickListener(pressed -> press());
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
            place.topMargin = dp(10);
            page.addView(button, place);
        }
        if (Kept.signed(this)) {
            things(page, R.string.heading_today, Kept.today(this));
            things(page, R.string.heading_week, Kept.week(this));
        }
        ScrollView scroll = new ScrollView(this);
        drawn = scroll;
        scroll.setBackgroundColor(0xff2c1846);
        scroll.setFillViewport(true);
        scroll.addView(page);
        setContentView(scroll);
        // (the watch's turning edge scrolls whatever has the focus)
        scroll.setFocusableInTouchMode(true);
        scroll.requestFocus();
        scroll.post(() -> scroll.scrollTo(0, at));
    }

    private void things(LinearLayout page, int heading, JSONArray things) {
        if (things == null) return;
        words(page, getString(heading), 15, true, 16);
        for (int index = 0; index < things.length(); index++) {
            JSONArray thing = things.optJSONArray(index);
            TextView line = new TextView(this);
            line.setText(thing.optString(0));
            line.setTextSize(13);
            line.setTextColor(thing.optBoolean(1) ? 0xffcdbbe2 : Color.WHITE);
            line.setCompoundDrawablesRelativeWithIntrinsicBounds(thing.optBoolean(1) ? R.drawable.bead : R.drawable.bead_open, 0, 0, 0);
            line.setCompoundDrawablePadding(dp(7));
            line.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            place.topMargin = dp(7);
            page.addView(line, place);
        }
    }

    private void words(LinearLayout page, String words, int size, boolean bold, int above) {
        TextView view = new TextView(this);
        view.setText(words);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        view.setGravity(Gravity.CENTER);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        place.topMargin = dp(above);
        page.addView(view, place);
    }
}
