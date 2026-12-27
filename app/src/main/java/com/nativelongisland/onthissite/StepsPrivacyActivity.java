package com.nativelongisland.onthissite;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/** "Read the privacy policy" in Health Connect's question about steps: opens it, and goes. Android asks only for an app that has one. */
public final class StepsPrivacyActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://nativelongisland.com/privacy-policy.html")));
        } catch (ActivityNotFoundException noBrowser) {
            Log.w("OnThisSiteSteps", "No browser for the privacy policy.");
        }
        finish();
    }
}
