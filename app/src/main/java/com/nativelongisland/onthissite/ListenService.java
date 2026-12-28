package com.nativelongisland.onthissite;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

/**
 * A recording from Hear Our Stories goes on with the screen off or another app in front, like a podcast (Jeremy,
 * 2026-12-22), with its buttons on the lock screen, in the notifications and on headphones.
 *
 * The sound is the page's own player's (shared-listen.js on the website). This service only keeps the app awake while it
 * plays and passes the buttons on to the page. It is for sound alone: YouTube allows no player out of sight, so its films
 * never start it. It ends when the page stops, ten minutes after a pause, or when the app is swiped away.
 */
public final class ListenService extends Service {
    private static final String CHANNEL = "listening", LOG = "OnThisSite";
    private static final int ID = 4316;
    private static final long PAUSED_FOR = 10 * 60 * 1000L;
    private static final String PLAY = "play", PAUSE = "pause", BACK = "back", STOP = "stop";

    /** What plays, as the page last told it. */
    private static String title = "", by = "";
    private static boolean playing;
    private static long at, length, toldAt;

    private static ListenService running;
    private static boolean wanted;

    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable end = this::finish;
    private MediaSession session;

    /** The page says what it plays. On the main thread. */
    static void tell(Context context, String newTitle, String newBy, boolean nowPlaying, double seconds, double lasts) {
        title = newTitle;
        by = newBy;
        playing = nowPlaying;
        at = Math.round(seconds * 1000);
        length = Math.round(lasts * 1000);
        toldAt = android.os.SystemClock.elapsedRealtime();
        if (running != null) {
            running.show();
        } else if (nowPlaying && !wanted) {
            // Started while the app is on the screen, as Android asks; from then on it may play behind it.
            try {
                Intent intent = new Intent(context, ListenService.class);
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
                else context.startService(intent);
                wanted = true;
            } catch (RuntimeException error) {
                Log.w(LOG, "The recording can only play while the app is open: " + error);
            }
        }
    }

    /** Nothing plays any more. */
    static void still(Context context) {
        playing = false;
        if (running != null) running.finish();
    }

    /** True while a recording may go on without the app on the screen. */
    static boolean isListening() {
        return running != null && playing;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Listening", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("The recording that is playing, with its buttons");
            channel.setShowBadge(false);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
        session = new MediaSession(this, "On This Site");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { press(PLAY); }
            @Override public void onPause() { press(PAUSE); }
            @Override public void onStop() { press(STOP); }
            @Override public void onRewind() { press(BACK); }
            @Override public void onSkipToPrevious() { press(BACK); }
            @Override public void onCustomAction(String what, android.os.Bundle extras) { press(what); }
            @Override public void onSeekTo(long to) { MainActivity.tellPlayer("seek", to / 1000.0); }
        });
        session.setSessionActivity(openApp());
        session.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        running = this;
        wanted = false;
        // Always first: Android closes an app that starts a service like this and shows no notification for it.
        show();
        String pressed = intent == null ? null : intent.getAction();
        if (pressed != null) press(pressed);
        else if (!playing) finish();      // it was stopped while this was starting
        return START_NOT_STICKY;
    }

    private void press(String what) {
        if (STOP.equals(what)) {
            MainActivity.tellPlayer("stop", 0);
            finish();
        } else if (!(BACK.equals(what) ? MainActivity.tellPlayer("skip", -15) : MainActivity.tellPlayer(what, 0))) {
            finish();      // the app's page is gone, and the player with it
        }
    }

    // (The manifest names the type, mediaPlayback; lint misses it since src/steps/AndroidManifest.xml has services of its own.)
    @SuppressLint("ForegroundServiceType")
    private void show() {
        session.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, by)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "On This Site")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, length > 0 ? length : -1)
            .build());
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP)
            // (Android 13 and later draw the lock screen's buttons from here, not from the notification's own)
            .addCustomAction(BACK, "Back 15 seconds", android.R.drawable.ic_media_rew)
            .addCustomAction(STOP, "Stop", android.R.drawable.ic_menu_close_clear_cancel)
            .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, at, playing ? 1f : 0f, toldAt)
            .build());
        Notification.Builder made = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        made.setSmallIcon(R.drawable.ic_ar_story)
            .setContentTitle(title)
            .setContentText(by)
            .setContentIntent(openApp())
            .setDeleteIntent(button(STOP))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setShowWhen(false)
            .setOngoing(playing)
            .addAction(action(android.R.drawable.ic_media_rew, "Back 15 seconds", BACK))
            .addAction(playing ? action(android.R.drawable.ic_media_pause, "Pause", PAUSE)
                : action(android.R.drawable.ic_media_play, "Play", PLAY))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Stop", STOP))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0, 1));
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, made.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else startForeground(ID, made.build());
        } catch (RuntimeException error) {
            Log.w(LOG, "The recording's notification could not be shown: " + error);
        }
        clock.removeCallbacks(end);
        if (!playing) clock.postDelayed(end, PAUSED_FOR);
    }

    private Notification.Action action(int icon, String name, String what) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), name, button(what)).build();
    }

    private PendingIntent button(String what) {
        return PendingIntent.getService(this, what.hashCode(), new Intent(this, ListenService.class).setAction(what),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent openApp() {
        return PendingIntent.getActivity(this, ID, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void finish() {
        clock.removeCallbacks(end);
        running = null;
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent root) {
        MainActivity.tellPlayer("stop", 0);
        finish();
    }

    @Override
    public void onDestroy() {
        clock.removeCallbacks(end);
        if (running == this) running = null;
        wanted = false;
        session.setActive(false);
        session.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
