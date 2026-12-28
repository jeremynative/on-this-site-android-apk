package com.nativelongisland.onthissite.watch;

import android.content.Context;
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
import kotlin.coroutines.EmptyCoroutineContext;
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
            return Boolean.TRUE.equals(FacePush.<Boolean>answer(then -> manager.isWatchFaceActive(faceName(context), then)));
        } catch (Exception error) {
            Log.w(Kept.TAG, "Which watch face is on could not be read.", error);
            return false;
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
            if (on(context)) return Outcome.ON;
            if (!choose) return Outcome.CHOOSE;
            FacePush.<kotlin.Unit>answer(then -> manager.setWatchFaceAsActive(face.getSlotId(), then));
            return Outcome.ON;
        } catch (WatchFacePushManager.SetWatchFaceAsActiveException only) {
            Log.w(Kept.TAG, "The watch face is there, but only the person can switch to it.", only);
            return Outcome.CHOOSE;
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
                return EmptyCoroutineContext.INSTANCE;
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
