package com.nativelongisland.onthissite;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import androidx.core.content.ContextCompat;
import androidx.wear.remote.interactions.RemoteActivityHelper;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.CapabilityClient;
import com.google.android.gms.wearable.CapabilityInfo;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The way onto the person's own Wear OS watch (Jeremy, 2026-12-28: "find an easy process for others"): whether a watch is
 * near, whether our watch app is on it, and the press that opens our page of the Play Store there. A phone may open a page
 * on a watch and never put an app on it, so the person presses Install on the watch.
 */
final class WatchApp {
    private static final String TAG = "OnThisSiteWatchApp";
    // What our watch app says about itself: watch/src/main/res/values/wear.xml.
    private static final String CAPABILITY = "on_this_site_watch";

    // And that its copy may send the watch's steps to this phone (StepsToPhone).
    private static final String SENDS_STEPS = "on_this_site_watch_steps";

    private WatchApp() {}

    /** A watch that is near and whose copy of our app could send its steps; null when there is none. */
    static void withSteps(Context app, Consumer<Node> then) {
        Wearable.getCapabilityClient(app).getCapability(SENDS_STEPS, CapabilityClient.FILTER_REACHABLE).addOnCompleteListener(asked -> {
            Node watch = null;
            if (asked.isSuccessful()) for (Node node : asked.getResult().getNodes()) if (watch == null || node.isNearby() && !watch.isNearby()) watch = node;
            then.accept(watch);
        });
    }

    /**
     * Brings Android's question about physical activity up on that watch, so that nobody has to look for our button there
     * (Jeremy, 2026-12-28: "make sure for other users they dont have to go thru all this struggle"). Says whether it opened.
     */
    static void askForSteps(Context app, Consumer<Boolean> then) {
        withSteps(app, watch -> {
            if (watch == null) {
                then.accept(false);
                return;
            }
            bringUp(app, watch, "onthissite-watch://steps", then);
        });
    }

    /** Opens an address on that watch, and says whether it opened. */
    private static void bringUp(Context app, Node watch, String address, Consumer<Boolean> then) {
        Intent page = new Intent(Intent.ACTION_VIEW, Uri.parse(address)).addCategory(Intent.CATEGORY_BROWSABLE);
        ListenableFuture<Void> opening = new RemoteActivityHelper(app).startRemoteActivity(page, watch.getId());
        opening.addListener(() -> {
            boolean opened = false;
            try {
                opening.get();
                opened = true;
            } catch (Exception error) {
                Log.w(TAG, address + " could not be opened on the watch.", error);
            }
            then.accept(opened);
        }, ContextCompat.getMainExecutor(app));
    }

    /**
     * "look": say what is there. "get": open the Play Store on the watch, then say so. "open": our own app there, which
     * puts the watch face on (Jeremy, 2026-12-28: no "easy or obvious way to instruct the user to use the app's watch face").
     */
    static void run(MainActivity activity, String what) {
        Context app = activity.getApplicationContext();
        Task<List<Node>> near = Wearable.getNodeClient(app).getConnectedNodes();
        Task<CapabilityInfo> with = Wearable.getCapabilityClient(app).getCapability(CAPABILITY, CapabilityClient.FILTER_ALL);
        Tasks.whenAll(near, with).addOnCompleteListener(done -> {
            if (!done.isSuccessful()) {
                // (a phone that never had a watch has nobody to ask)
                Log.d(TAG, "No watch to ask.", done.getException());
                answer(activity, null, false, "");
                return;
            }
            Set<String> have = new HashSet<>();
            for (Node node : with.getResult().getNodes()) have.add(node.getId());
            Node watch = null;
            // The one that still lacks the app comes first, and one beside the phone before one that is away.
            for (Node node : near.getResult()) if (watch == null || rank(node, have) > rank(watch, have)) watch = node;
            boolean has = watch != null && have.contains(watch.getId());
            Node there = watch;
            Consumer<Boolean> say = opened -> answer(activity, there, has, opened ? "opened" : "away");
            if (has && "open".equals(what)) {
                // (our watch app of before knows only the other address, and its page has the button for the watch face)
                bringUp(app, there, "onthissite-watch://face", opened -> {
                    if (opened) say.accept(true);
                    else bringUp(app, there, "onthissite-watch://steps", say);
                });
            } else if (there != null && "get".equals(what) && fromStore(app)) bringUp(app, there, "market://details?id=com.nativelongisland.onthissite", say);
            else answer(activity, there, has, "");
        });
    }

    private static int rank(Node node, Set<String> have) {
        return (have.contains(node.getId()) ? 0 : 2) + (node.isNearby() ? 1 : 0);
    }

    /**
     * Our watch app in the Play Store meets only a phone app from the Play Store: Google signs both, and a copy from
     * elsewhere has another signature.
     */
    private static boolean fromStore(Context app) {
        if (BuildConfig.DEBUG) return true;
        try {
            String from = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? app.getPackageManager().getInstallSourceInfo(app.getPackageName()).getInstallingPackageName()
                : installerBefore11(app);
            return "com.android.vending".equals(from);
        } catch (Exception unknown) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static String installerBefore11(Context app) {
        return app.getPackageManager().getInstallerPackageName(app.getPackageName());
    }

    private static void answer(MainActivity activity, Node watch, boolean has, String said) {
        try {
            JSONObject words = new JSONObject().put("watch", watch == null ? "" : watch.getDisplayName()).put("has", has)
                .put("store", fromStore(activity.getApplicationContext())).put("said", said);
            activity.tellPage("window.NLI_WATCH&&window.NLI_WATCH(" + words + ")");
        } catch (JSONException error) {
            Log.w(TAG, "The page could not be told.", error);
        }
    }
}
