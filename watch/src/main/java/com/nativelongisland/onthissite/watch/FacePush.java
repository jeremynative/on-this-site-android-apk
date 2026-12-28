package com.nativelongisland.onthissite.watch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import androidx.wear.watchfacepush.WatchFacePushManager;
import androidx.wear.watchfacepush.WatchFacePushManagerFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import kotlin.ResultKt;
import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlinx.coroutines.Dispatchers;
import kotlin.coroutines.intrinsics.IntrinsicsKt;

/**
 * Puts our watch face on the watch, or a newer one in its place (Watch Face Push, Wear OS 6). The face lies in this app as
 * face.apk, with the word of Google's checker in face-token.txt; watch/build.gradle makes both.
 */
final class FacePush {
    enum Outcome { ON, CHOOSE, FAILED, TOO_OLD }

    private interface Ask<T> { Object ask(Continuation<? super T> then) throws Exception; }

    private FacePush() {}

    static boolean supported() {
        return WatchFacePushManagerFactory.isSupported();
    }

    static String faceName(Context context) {
        return context.getPackageName() + ".watchfacepush.character";
    }

    /** Whether our face is on now. Not on the main thread. */
    static boolean on(Context context) {
        try {
            WatchFacePushManager manager = WatchFacePushManagerFactory.createWatchFacePushManager(context);
            Boolean said = FacePush.<Boolean>answer(then -> manager.isWatchFaceActive(faceName(context), then));
            Log.d(Kept.TAG, "Our face is on: " + said + ", asked for the goal: " + prefs(context).getBoolean("shown", false));
            return Boolean.TRUE.equals(said) || prefs(context).getBoolean("shown", false);
        } catch (WatchFacePushManager.IsWatchFaceActiveException notThere) {
            Log.d(Kept.TAG, "Our face is not there: " + notThere.getMessage());
            return false;
        } catch (Exception error) {
            Log.w(Kept.TAG, "Which watch face is on could not be read.", error);
            return false;
        }
    }

    /** This app was brought up to date: so is the face that it put on the watch. */
    public static class Renewed extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
            PendingResult later = goAsync();
            new Thread(() -> {
                try {
                    renew(context.getApplicationContext());
                } finally {
                    later.finish();
                }
            }).start();
        }
    }

    /** Not on the main thread. Puts the face of this version in the place of an older one; a watch without ours is left alone. */
    static synchronized void renew(Context context) {
        if (!supported() || version(context).equals(prefs(context).getString("version", ""))) return;
        try {
            WatchFacePushManager manager = WatchFacePushManagerFactory.createWatchFacePushManager(context);
            if (!FacePush.<WatchFacePushManager.ListWatchFacesResponse>answer(manager::listWatchFaces).getInstalledWatchFaceDetails().isEmpty()) put(context, false);
            Kept.show(context);
        } catch (Exception error) {
            Log.w(Kept.TAG, "The watch face could not be renewed.", error);
        }
    }

    static void keepShown(Context context, boolean shown) {
        Log.d(Kept.TAG, "The goal is " + (shown ? "asked for." : "no longer asked for."));
        prefs(context).edit().putBoolean("shown", shown).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("face", Context.MODE_PRIVATE);
    }

    private static String version(Context context) {
        try {
            return "" + context.getPackageManager().getPackageInfo(context.getPackageName(), 0).lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException impossible) {
            return "";
        }
    }

    /** Not on the main thread. `choose`: whether this app may also switch to it; once, Android asks the person. */
    static Outcome put(Context context, boolean choose) {
        if (!supported()) return Outcome.TOO_OLD;
        try {
            WatchFacePushManager manager = WatchFacePushManagerFactory.createWatchFacePushManager(context);
            String token = token(context);
            List<WatchFacePushManager.WatchFaceDetails> there = FacePush.<WatchFacePushManager.ListWatchFacesResponse>answer(manager::listWatchFaces).getInstalledWatchFaceDetails();
            WatchFacePushManager.WatchFaceDetails face;
            try (ParcelFileDescriptor apk = apk(context)) {
                if (there.isEmpty()) face = answer(then -> manager.addWatchFace(apk, token, then));
                else face = answer(then -> manager.updateWatchFace(there.get(0).getSlotId(), apk, token, then));
            }
            prefs(context).edit().putString("version", version(context)).apply();
            if (on(context)) return Outcome.ON;
            if (!choose) return Outcome.CHOOSE;
            FacePush.<kotlin.Unit>answer(then -> manager.setWatchFaceAsActive(face.getSlotId(), then));
            return Outcome.ON;
        } catch (WatchFacePushManager.SetWatchFaceAsActiveException only) {
            Log.d(Kept.TAG, "The watch face is there, but only the person can switch to it: " + only.getMessage());
            return on(context) ? Outcome.ON : Outcome.CHOOSE;
        } catch (Exception error) {
            Log.w(Kept.TAG, "The watch face could not be put on.", error);
            return Outcome.FAILED;
        }
    }

    private static String token(Context context) throws IOException {
        try (InputStream in = context.getAssets().open("face-token.txt")) {
            byte[] all = new byte[in.available()];
            int read = in.read(all);
            return new String(all, 0, Math.max(0, read), StandardCharsets.UTF_8).trim();
        }
    }

    private static ParcelFileDescriptor apk(Context context) throws IOException {
        File file = new File(context.getCacheDir(), "face.apk");
        try (InputStream in = context.getAssets().open("face.apk"); FileOutputStream out = new FileOutputStream(file)) {
            byte[] part = new byte[16384];
            for (int read; (read = in.read(part)) > 0; ) out.write(part, 0, read);
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    // The library is written for Kotlin's waiting functions; this waits for one of them.
    @SuppressWarnings("unchecked")
    private static <T> T answer(Ask<T> ask) throws Exception {
        CompletableFuture<T> answer = new CompletableFuture<>();
        Object now = ask.ask(new Continuation<T>() {
            @Override
            public CoroutineContext getContext() {
                return Dispatchers.getDefault(); // (the library asks for one of these)
            }

            @Override
            public void resumeWith(Object result) {
                try {
                    ResultKt.throwOnFailure(result);
                    answer.complete((T) result);
                } catch (Throwable error) {
                    answer.completeExceptionally(error);
                }
            }
        });
        if (now != IntrinsicsKt.getCOROUTINE_SUSPENDED()) return (T) now;
        try {
            return answer.get(60, TimeUnit.SECONDS);
        } catch (java.util.concurrent.ExecutionException error) {
            if (error.getCause() instanceof Exception) throw (Exception) error.getCause();
            throw error;
        }
    }
}
