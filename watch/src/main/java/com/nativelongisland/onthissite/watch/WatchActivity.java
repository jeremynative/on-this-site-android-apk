package com.nativelongisland.onthissite.watch;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.wear.remote.interactions.RemoteActivityHelper;
import com.google.android.gms.wearable.CapabilityClient;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import com.google.common.util.concurrent.ListenableFuture;
import org.json.JSONArray;
import org.json.JSONObject;

/** The watch app's one page: the figure, the points, what is left today and this week, and the button for the watch face. */
public class WatchActivity extends Activity {
    private static final String SWITCH = "com.google.wear.permission.SET_PUSHED_WATCH_FACE_AS_ACTIVE";
    private static final int STEPS = 2;
    private View drawn;
    private String said = "", ofPhone = "";
    private boolean busy, on, looked, stepsShut, called, faceCalled;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        called = state == null && isCall(getIntent(), "steps");
        faceCalled = state == null && isCall(getIntent(), "face");
        draw();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        called = isCall(intent, "steps");
        faceCalled = isCall(intent, "face");
    }

    /**
     * The presses on "Connect my watch" and "Put the watch face on my watch" on the phone (WatchApp in app/): Android's
     * question comes without a search for our button.
     */
    private static boolean isCall(Intent intent, String what) {
        return intent != null && intent.getData() != null && "onthissite-watch".equals(intent.getData().getScheme()) && what.equals(intent.getData().getHost());
    }

    private void askWhenCalled() {
        if (faceCalled && looked) {
            faceCalled = false;
            if (!on) press();
        }
        if (!called || !StepsToPhone.wanted(this)) return;
        called = false;
        if (!StepsToPhone.allowed(this)) requestPermissions(new String[] { Manifest.permission.ACTIVITY_RECOGNITION }, STEPS);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Kept.show(this);
        StepsToPhone.follow(this);
        askWhenCalled();
        FromPhone.ask(this, () -> {
            FacePush.renew(getApplicationContext());
            boolean now = FacePush.supported() && FacePush.on(this);
            runOnUiThread(() -> {
                on = now;
                looked = true;
                if (on && !busy) said = "";
                draw();
                askWhenCalled();
            });
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] answers) {
        if (code == STEPS) {
            // Refused twice, Android asks no more: then the way through the watch's settings is told.
            stepsShut = !StepsToPhone.allowed(this) && !shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION);
            StepsToPhone.follow(this);
            draw();
            return;
        }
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

    /** Our app on the phone, or its page in the Play Store when the phone doesn't have it. */
    private void openPhone() {
        Wearable.getCapabilityClient(this).getCapability("on_this_site_phone", CapabilityClient.FILTER_REACHABLE).addOnCompleteListener(asked -> {
            Node phone = null;
            if (asked.isSuccessful()) for (Node node : asked.getResult().getNodes()) phone = node;
            Intent page = new Intent(Intent.ACTION_VIEW, Uri.parse(phone != null ? "onthissite://open" : "market://details?id=com.nativelongisland.onthissite")).addCategory(Intent.CATEGORY_BROWSABLE);
            ListenableFuture<Void> opening = new RemoteActivityHelper(this).startRemoteActivity(page, phone == null ? null : phone.getId());
            opening.addListener(() -> {
                try {
                    opening.get();
                    ofPhone = getString(R.string.look_phone);
                } catch (Exception error) {
                    Log.w(Kept.TAG, "The phone could not be opened.", error);
                    ofPhone = getString(R.string.no_phone);
                }
                draw();
            }, getMainExecutor());
        });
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
        page.setPadding(dp(28), dp(16), dp(28), dp(52));
        Bitmap figure = Kept.figure(this);
        ImageView picture = new ImageView(this);
        if (figure == null) picture.setImageResource(R.drawable.walker);
        else picture.setImageBitmap(figure);
        page.addView(picture, new LinearLayout.LayoutParams(dp(110), dp(84)));
        if (!Kept.signed(this)) {
            words(page, getString(R.string.log_in), 14, false, 8);
            if (ofPhone.isEmpty()) button(page, R.string.open_phone, this::openPhone);
            else words(page, ofPhone, 14, true, 8);
        } else {
            JSONObject state = Kept.state(this);
            boolean today = Kept.newYorkDay().equals(state.optString("day")) && state.has("earnedToday");
            words(page, getString(R.string.points_today, today ? Kept.count(state.optInt("earnedToday")) : "–"), 15, true, 4);
            words(page, getString(R.string.balance, state.has("balance") ? Kept.count(state.optInt("balance")) : "–"), 16, true, 4);
            if (!today || !state.has("balance")) words(page, getString(R.string.sync_balance), 13, false, 4);
            String news = Kept.news(this);
            if (!news.isEmpty()) words(page, news, 14, false, 0);
            if (StepsToPhone.wanted(this)) {
                boolean allowed = StepsToPhone.allowed(this);
                words(page, getString(allowed ? R.string.steps_go : stepsShut ? R.string.steps_shut : R.string.steps_words), 13, false, 8);
                if (!allowed && !stepsShut) {
                    button(page, R.string.steps_send, () -> requestPermissions(new String[] { Manifest.permission.ACTIVITY_RECOGNITION }, STEPS));
                    words(page, getString(R.string.steps_only), 13, false, 6);
                }
            }
        }
        if (!said.isEmpty() || on) words(page, said.isEmpty() ? getString(R.string.is_on) : said, 13, false, 8);
        if (looked && !on && !busy) button(page, R.string.put_on, this::press);
        if (Kept.signed(this)) {
            things(page, R.string.heading_today, Kept.today(this));
            things(page, R.string.heading_week, Kept.week(this));
        }
        ScrollView scroll = new ScrollView(this);
        drawn = scroll;
        // (black, as Google asks of every watch app)
        scroll.setBackgroundColor(Color.BLACK);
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

    /** As tall as its words need: whoever set large letters on the watch gets a taller button. */
    private void button(LinearLayout page, int words, Runnable press) {
        Button button = new Button(this);
        button.setText(words);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTextColor(0xff2c1846);
        button.setMinHeight(dp(52));
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(0xfffffaf0);
        shape.setCornerRadius(dp(26));
        button.setBackground(shape);
        button.setOnClickListener(pressed -> press.run());
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        place.topMargin = dp(10);
        page.addView(button, place);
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
