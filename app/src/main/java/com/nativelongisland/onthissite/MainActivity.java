package com.nativelongisland.onthissite;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.webkit.ConsoleMessage;
import android.webkit.GeolocationPermissions;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.MimeTypeMap;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import java.util.UUID;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final String LOG_TAG = "OnThisSite";
    private static final int LOCATION_REQUEST = 41;
    private static final int CAMERA_REQUEST = 42;
    private static final int FILE_CHOOSER_REQUEST = 43;
    private static final int PHOTO_CAMERA_REQUEST = 44;
    private static final int PLANT_BRIDGE_CAMERA_REQUEST = 45;
    static final int PLANT_BRIDGE_CAMERA_PERMISSION_REQUEST = 46;
    private static final int NOTIFICATION_REQUEST = 47;
    private static final int COMMENT_BRIDGE_CAMERA_REQUEST = 48;
    static final int COMMENT_BRIDGE_CAMERA_PERMISSION_REQUEST = 49;
    private static final int COMMENT_BRIDGE_PICKER_REQUEST = 50;
    private static final int STEPS_REQUEST = 51;
    private static final int HEALTH_REQUEST = 52;
    private static final int HEALTH_APPS_REQUEST = 53;
    private static final long MAP_TAP_BRIDGE_DELAY_MS = 90;
    private static final String NEARBY_NOTIFICATION_CHANNEL_ID = "nearby_sites";
    static final String APP_VERSION = "20261124-offline-refresh-r329";
    // Cold first loads can spend more than eight seconds preparing the land mask and map.
    // Let the page-readiness probe finish before treating a validated connection as failed.
    private static final long LIVE_STARTUP_FALLBACK_DELAY_MS = 22000;
    private static final long APP_READINESS_RETRY_DELAY_MS = 350;
    private static final int APP_READINESS_MAX_ATTEMPTS = 60;
    private static final long VALIDATED_NETWORK_STABLE_DELAY_MS = 1500;
    private static final long LIVE_RECOVERY_RETRY_DELAY_MS = 30000;
    private static final long NETWORK_LOSS_GRACE_DELAY_MS = 4000;
    private static final long ACTIVE_WORK_RECHECK_DELAY_MS = 15000;
    private static final long OFFLINE_COVER_REVEAL_DELAY_MS = 900;
    private static final long LOADING_COVER_MINIMUM_MS = 1500;
    private static final long LOADING_OUTLINE_COMPLETION_MS = 160;
    private static final long LOADING_OUTLINE_COMPLETE_HOLD_MS = 120;
    // The page's number runs to 97% while the map finishes (web PR 1131); the cover holds there until ready.
    private static final float LOADING_OUTLINE_PRE_READY_MAX = 0.97f;
    private static final float LOADING_OUTLINE_NATIVE_MAX = 0.35f;
    private static final float LOADING_OUTLINE_PAGE_MAX = 0.90f;
    private static final float LOADING_OUTLINE_MAX_RATE = 1.5f;
    private static final long LOADING_WEB_POLL_MS = 150;
    private static final String LOADING_WEB_PERCENT_SCRIPT =
        "(function(){var s=document.getElementById('loading-screen');"
            + "if(!s||!s.hasAttribute('aria-valuenow'))return -1;"
            + "if(s.hidden||s.classList.contains('hidden'))return 100;"
            + "var v=Number(s.getAttribute('aria-valuenow'));return isFinite(v)?v:-1;})()";
    private static final long STARTUP_VISUAL_STABLE_MS = 600;
    private static final long STARTUP_DOM_STABLE_MS = 350;
    private static final int OFFLINE_RENDER_MAX_ATTEMPTS = 12;
    private static final long OFFLINE_RENDER_DEADLINE_MS = 12000;
    private static final int COMMENT_PHOTO_READ_MAX_ATTEMPTS = 3;
    private static final long COMMENT_PHOTO_READ_RETRY_DELAY_MS = 350;
    static final String PREFS_NAME = "on_this_site_native_state";
    // A browser sign-in in progress (Google or Facebook): the random state the
    // return must carry, the provider and when it started.
    static final String PREF_SIGN_IN_STATE = "sign_in_state";
    static final String PREF_SIGN_IN_PROVIDER = "sign_in_provider";
    static final String PREF_SIGN_IN_STARTED_AT = "sign_in_started_at";
    static final String EXTRA_SIGN_IN_RESULT = "sign_in_result";
    private static final String PREF_PENDING_PLANT_URI = "pending_plant_camera_uri";
    private static final String PREF_PENDING_PLANT_READY = "pending_plant_camera_ready";
    private static final String PREF_RENDERER_RECOVERY_ATTEMPTED = "webview_renderer_recovery_attempted";
    private static final String PREF_PENDING_COMMENT_READY = "pending_comment_camera_ready";
    private boolean commentPhotoProcessing;
    private Uri commentPhotoDeliveryUri;
    private final Runnable retryCommentPhotoDelivery = this::dispatchPendingCommentPhoto;
    private static final String PREF_PENDING_COMMENT_URI = "pending_comment_camera_uri";
    private static final String APP_BASE_URL =
        "https://directus.nativelongisland.com/app/mobile-app-live.html";
    private static final String OFFLINE_BASE_URL =
        "https://directus.nativelongisland.com/app/";
    private final String bridgeCapabilityToken = UUID.randomUUID().toString();
    private boolean feedbackCapturePending;

    private WebView webView;
    private NativeMapController nativeMapController;
    // True while the page's 3D map is the map (setWebMapTakeover).
    private boolean webMapTakeover = false;
    private boolean nativeMapEnabled;
    private boolean nativeMapBundleQaEnabled;
    // Debug builds only: behave as if there were no network, to test the
    // offline app on a device without turning its Wi-Fi off.
    private boolean qaForceOffline;
    private AlertDialog exitConfirmationDialog;
    private boolean backNavigationPending;
    private OnBackInvokedCallback backInvokedCallback;
    // A player's own full-screen picture (YouTube in a place's page), over everything else while it lasts.
    private View fullScreenVideo;
    private WebChromeClient.CustomViewCallback fullScreenVideoCallback;
    private BillingManager billingManager;
    private View loadingCover;
    private TextView loadingCoverLabel;
    private TextView loadingCoverDetail;
    private LinearLayout loadingCoverActions;
    private TextView loadingCoverTitle;
    private TextView loadingCoverPercent;
    private LinearLayout loadingCoverStatusRow;
    private String loadingCoverStatus = "Loading";
    private int loadingCoverPercentPainted = -1;
    private LoadingIslandView loadingOutlineReveal;
    private boolean loadingOutlinePassActive;
    private boolean loadingOutlineRevealRunning;
    private boolean loadingOutlineCompletionRequested;
    private boolean loadingCoverFadeStarted;
    private long loadingOutlineRevealStartedAt;
    private long loadingOutlineCompletionStartedAt;
    private long loadingOutlineFrameAt;
    private float loadingOutlineRevealProgress;
    private float loadingOutlineCompletionStartProgress;
    // The app page's own loading number (web PR 1131: #loading-screen's aria-valuenow), read while the cover shows.
    private float loadingWebPercent = -1f;
    private boolean loadingWebPercentSeenRising;
    private boolean loadingWebPollInFlight;
    private long loadingWebPolledAt;
    private long loadingWebDoneAt;
    private final Runnable loadingOutlineRevealFrame = new Runnable() {
        @Override
        public void run() {
            if (!loadingOutlineRevealRunning || loadingOutlineReveal == null) return;
            long now = SystemClock.uptimeMillis();
            float targetProgress;
            if (loadingOutlineCompletionRequested) {
                float completionProgress = Math.min(1f,
                    Math.max(0L, now - loadingOutlineCompletionStartedAt)
                        / (float) LOADING_OUTLINE_COMPLETION_MS
                );
                targetProgress = loadingOutlineCompletionStartProgress
                    + ((1f - loadingOutlineCompletionStartProgress) * completionProgress);
            } else {
                pollWebLoadingPercent(now);
                // Until the page's number runs, ease toward the page's first step; then follow the page,
                // held under LOADING_OUTLINE_PRE_READY_MAX until the app is ready.
                float seconds = Math.max(0L, now - loadingOutlineRevealStartedAt) / 1000f;
                float estimate = LOADING_OUTLINE_NATIVE_MAX * (1f - (float) Math.exp(-seconds / 1.6f));
                // The page's 0-100 fills to LOADING_OUTLINE_PAGE_MAX; once its own screen has gone (map ready),
                // the cover keeps creeping toward LOADING_OUTLINE_PRE_READY_MAX through the app's last checks.
                float page = 0f;
                if (loadingWebPercentSeenRising && loadingWebPercent >= 100f && loadingWebDoneAt > 0L) {
                    float settling = Math.max(0L, now - loadingWebDoneAt) / 1000f;
                    page = LOADING_OUTLINE_PAGE_MAX + (LOADING_OUTLINE_PRE_READY_MAX - LOADING_OUTLINE_PAGE_MAX)
                        * (1f - (float) Math.exp(-settling / 1.2f));
                } else if (loadingWebPercentSeenRising && loadingWebPercent >= 0f) {
                    page = (loadingWebPercent / 100f) * LOADING_OUTLINE_PAGE_MAX;
                }
                float goal = Math.min(LOADING_OUTLINE_PRE_READY_MAX, Math.max(estimate, page));
                float frameSeconds = loadingOutlineFrameAt == 0L
                    ? 0f
                    : Math.min(0.05f, (now - loadingOutlineFrameAt) / 1000f);
                float step = (goal - loadingOutlineRevealProgress) * (1f - (float) Math.exp(-frameSeconds / 0.12f));
                targetProgress = loadingOutlineRevealProgress + Math.min(step, frameSeconds * LOADING_OUTLINE_MAX_RATE);
            }
            loadingOutlineFrameAt = now;
            loadingOutlineRevealProgress = Math.max(loadingOutlineRevealProgress, targetProgress);
            loadingOutlineReveal.setProgress(loadingOutlineRevealProgress);
            paintLoadingPercent();

            if (loadingOutlineCompletionRequested && loadingOutlineRevealProgress >= 1f) {
                loadingOutlineRevealRunning = false;
                long completedGeneration = loadingCoverGeneration;
                loadingOutlineReveal.postDelayed(() -> {
                    if (completedGeneration == loadingCoverGeneration
                        && loadingOutlineCompletionRequested) {
                        finishLoadingCoverDismissal();
                    }
                }, LOADING_OUTLINE_COMPLETE_HOLD_MS);
                return;
            }
            loadingOutlineReveal.postOnAnimation(this);
        }
    };
    private long loadingCoverShownAt;
    private long loadingCoverGeneration;
    private GeolocationPermissions.Callback pendingLocationCallback;
    private String pendingLocationOrigin;
    private PermissionRequest pendingCameraRequest;
    private ValueCallback<Uri[]> pendingFileChooserCallback;
    private Uri pendingCameraCaptureUri;
    private Uri pendingPlantBridgeCameraUri;
    private Uri pendingCommentBridgeCameraUri;
    private boolean pendingPlantPhotoOk;
    private String pendingPlantPhotoMessage;
    private String pendingPlantPhotoBase64;
    private String pendingPlantPhotoMimeType;
    private String pendingPlantPhotoFilename;
    private boolean hasPendingPlantPhotoDelivery;
    private boolean plantPhotoProcessing;
    private Uri plantPhotoDeliveryUri;
    private final Runnable retryPlantPhotoDelivery = this::dispatchPendingPlantPhoto;
    private boolean pendingCommentPhotoOk;
    private String pendingCommentPhotoMessage;
    private String pendingCommentPhotoBase64;
    private String pendingCommentPhotoMimeType;
    private String pendingCommentPhotoFilename;
    private boolean hasPendingCommentPhotoDelivery;
    private boolean pendingPhotoCaptureAfterPermission;
    private boolean created;
    private long lastRefreshAt;
    private float webTouchStartX;
    private float webTouchStartY;
    private long webTouchStartedAt;
    private boolean webTouchStartedOnOverlay;
    private boolean webTouchStartedOnLocationControl;
    private boolean loadingBundledFallback;
    private boolean appShellLoaded;
    // A browser sign-in's result (JSON) waiting for the page to take it.
    private String pendingSignInResult;
    private int signInDeliveryAttempts;
    private final Runnable retrySignInDelivery = this::deliverSignInResult;
    private String pendingOnThisDate;
    // Somebody is looking at the app: its page tells the news itself (FriendNotice).
    static volatile boolean inFront;
    private int onThisDateDeliveryAttempts;
    private final Runnable retryOnThisDateDelivery = this::deliverOnThisDate;
    private boolean rendererRecoveryAttempted;
    private boolean runtimePermissionPromptActive;
    final StepCounter steps = new StepCounter(this);
    private boolean locationPermissionDeniedForSession;
    private boolean notificationPermissionPromptedForSession;
    private boolean notificationPermissionRequestInFlight;
    private int appReadinessProbeAttempts;
    private boolean appReadinessProbeActive;
    private String appReadinessProbeUrl;
    private int offlineRenderProbeAttempts;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback connectivityCallback;
    private boolean connectivityCallbackRegistered;
    private boolean lastValidatedNetworkState;
    private boolean networkStateInitialized;
    private boolean liveRecoveryAttemptedForCurrentNetwork;
    private volatile float safeInsetTopCss;
    private volatile float safeInsetRightCss;
    private volatile float safeInsetBottomCss;
    private volatile float safeInsetLeftCss;
    private final Handler startupHandler = new Handler(Looper.getMainLooper());
    private final Runnable startupFallback = () -> {
        if (runtimePermissionPromptActive) {
            Log.i(LOG_TAG, "Deferring live startup fallback while a runtime permission prompt is open.");
            return;
        }
        if (webView != null && !appShellLoaded && !loadingBundledFallback) {
            String currentUrl = webView.getUrl();
            if (isAppShellUrl(currentUrl)) {
                // Some Android System WebView releases delay onPageFinished even
                // after the app DOM and map are usable. Probe the rendered page
                // before replacing it with the offline archive.
                Log.i(LOG_TAG, "Live startup timer reached; checking the rendered app before fallback.");
                prepareAndValidateAppShell(webView, currentUrl);
            } else {
                loadBundledFallback("live-startup-timeout");
            }
        }
    };
    private final Runnable validatedNetworkRecovery = () -> {
        if (nativeMapBundleQaEnabled
            || webView == null
            || !hasUsableNetwork()
            || !loadingBundledFallback
            || liveRecoveryAttemptedForCurrentNetwork) return;
        captureRuntimeStateThen(activeWork -> {
            if (activeWork) {
                Log.i(LOG_TAG, "Deferring live recovery while a capture or draft is active.");
                startupHandler.postDelayed(this.validatedNetworkRecoveryRetry, ACTIVE_WORK_RECHECK_DELAY_MS);
                return;
            }
            if (webView == null
                || !hasUsableNetwork()
                || !loadingBundledFallback
                || liveRecoveryAttemptedForCurrentNetwork) return;
            liveRecoveryAttemptedForCurrentNetwork = true;
            Log.i(LOG_TAG, "Validated network is stable; recovering the live app shell.");
            refreshApp();
        });
    };
    private final Runnable validatedNetworkRecoveryRetry = () -> {
        if (nativeMapBundleQaEnabled || webView == null || !hasUsableNetwork() || !loadingBundledFallback) return;
        liveRecoveryAttemptedForCurrentNetwork = false;
        Log.i(LOG_TAG, "Retrying live recovery after the validated-network backoff.");
        startupHandler.post(validatedNetworkRecovery);
    };
    private final Runnable unusableNetworkFallback = () -> {
        if (webView == null || hasUsableNetwork() || loadingBundledFallback) return;
        requestBundledFallbackPreservingActiveWork("validated-network-unavailable");
    };
    private final Runnable revealBundledFallback = this::probeBundledFallbackPaint;
    private boolean offlineGraceUsed;
    private final Runnable offlineRenderDeadline = this::checkOfflineRenderDeadline;
    private void checkOfflineRenderDeadline() {
        if (webView == null || !loadingBundledFallback || appShellLoaded) return;
        // A slow first native map draw can delay the WebView callbacks past
        // the timer. Give the pending probes one turn to report a usable
        // archive. A renderer that never starts still has a hard deadline.
        if (!offlineGraceUsed && (webView.getProgress() > 10 || appReadinessProbeActive || offlineRenderProbeAttempts > 0)) {
            offlineGraceUsed = true;
            Log.i(LOG_TAG, "Saved map still starting; allowing pending readiness checks to finish.");
            startupHandler.postDelayed(offlineRenderDeadline, OFFLINE_RENDER_DEADLINE_MS);
            return;
        }
        Log.w(LOG_TAG, "Bundled fallback renderer never became available; showing browser compatibility fallback.");
        showWebViewCompatibilityFallback();
    }
    private void probeBundledFallbackPaint() {
        if (webView == null || !loadingBundledFallback || appShellLoaded) return;
        // A probe sent before the bundled page commits never gets a callback,
        // which used to strand the cover until the deadline. Keep a re-probe
        // queued; a callback that does arrive replaces it.
        startupHandler.removeCallbacks(revealBundledFallback);
        startupHandler.postDelayed(revealBundledFallback, OFFLINE_COVER_REVEAL_DELAY_MS);
        webView.evaluateJavascript(
            "(function(){try{"
                + "var app=document.querySelector('.app');"
                + "var body=document.body;"
                + "var offline=body&&body.classList.contains('offline-text-mode');"
                + "var status=(document.getElementById('status')||{}).textContent||'';"
                + "var counted=/\\b[1-9]\\d*\\s+listings loaded\\b/i.test(document.querySelector('.mobile-header-instruction')?.textContent||'');"
                + "var archiveReady=offline&&!!document.querySelector('.offline-map-index')&&!!document.querySelector('[data-offline-region]')&&(counted||/\\d+\\s+(?:saved|mapped) places/i.test(status)||!!document.querySelector('#site-list .site-card:not(.empty-state)'));"
                + "return app&&archiveReady?'painted':'waiting';"
                + "}catch(error){return 'waiting';}})();",
            value -> {
                startupHandler.removeCallbacks(revealBundledFallback);
                if (webView == null || !loadingBundledFallback || appShellLoaded) return;
                if (value != null && value.contains("painted")) {
                    requestNativeMapViewportSync(0L);
                    if (nativeMapEnabled
                        && nativeMapController != null
                        && !nativeMapController.isStartupVisualStable(STARTUP_VISUAL_STABLE_MS)
                        && offlineRenderProbeAttempts < OFFLINE_RENDER_MAX_ATTEMPTS) {
                        offlineRenderProbeAttempts += 1;
                        startupHandler.postDelayed(revealBundledFallback, APP_READINESS_RETRY_DELAY_MS);
                        return;
                    }
                    appShellLoaded = true;
                    hideLoadingCover();
                    return;
                }
                offlineRenderProbeAttempts += 1;
                if (offlineRenderProbeAttempts < OFFLINE_RENDER_MAX_ATTEMPTS) {
                    startupHandler.postDelayed(revealBundledFallback, OFFLINE_COVER_REVEAL_DELAY_MS);
                    return;
                }
                // Queued callbacks can arrive together after a slow frame.
                // Only the wall-clock deadline should offer the browser.
                Log.i(LOG_TAG, "Waiting for the saved map readiness check.");
            }
        );
    }
    Uri lastStoryVideoUri;
    String lastStoryVideoMimeType = "video/webm";

    /**
     * Android's WebView can expose only the first committed character through
     * JavaScript while its IME is still composing the rest of a search term.
     * Forward the IME composition itself to the page; polling input.value is
     * too late and reproduces the first-letter autocomplete bug.
     */
    private final class SearchAwareWebView extends WebView {
        private String composingSearchText = "";

        private String readCurrentInputText(InputConnection connection, CharSequence fallback) {
            try {
                ExtractedText extracted = connection.getExtractedText(new ExtractedTextRequest(), 0);
                if (extracted != null && extracted.text != null) return extracted.text.toString();
                CharSequence beforeCursor = connection.getTextBeforeCursor(4096, 0);
                if (beforeCursor != null) return beforeCursor.toString();
            } catch (RuntimeException error) {
                Log.w(LOG_TAG, "Could not read current WebView input text", error);
            }
            return fallback == null ? "" : fallback.toString();
        }

        SearchAwareWebView(Context context) {
            super(context);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            return super.dispatchTouchEvent(event);
        }

        @Override
        public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
            InputConnection target = super.onCreateInputConnection(outAttrs);
            if (target == null) return null;
            return new InputConnectionWrapper(target, false) {
                @Override
                public boolean setComposingText(CharSequence text, int newCursorPosition) {
                    boolean handled = super.setComposingText(text, newCursorPosition);
                    composingSearchText = readCurrentInputText(this, text);
                    dispatchNativeSearchDraft(composingSearchText);
                    return handled;
                }

                @Override
                public boolean commitText(CharSequence text, int newCursorPosition) {
                    boolean handled = super.commitText(text, newCursorPosition);
                    composingSearchText = readCurrentInputText(this, text);
                    dispatchNativeSearchDraft(composingSearchText);
                    composingSearchText = "";
                    return handled;
                }

                @Override
                public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                    boolean handled = super.deleteSurroundingText(beforeLength, afterLength);
                    composingSearchText = readCurrentInputText(this, "");
                    dispatchNativeSearchDraft(composingSearchText);
                    return handled;
                }

                @Override
                public boolean performEditorAction(int editorAction) {
                    boolean handled = super.performEditorAction(editorAction);
                    dispatchNativeSearchDraft(readCurrentInputText(this, composingSearchText));
                    if (editorAction == EditorInfo.IME_ACTION_SEARCH
                        || editorAction == EditorInfo.IME_ACTION_GO
                        || editorAction == EditorInfo.IME_ACTION_DONE) {
                        dispatchNativeSearchSubmit();
                    }
                    return handled;
                }
            };
        }
    }

    private void dispatchNativeSearchDraft(String value) {
        if (webView == null) return;
        webView.post(() -> webView.evaluateJavascript(
            "window.__nliSetNativeSearchDraft&&window.__nliSetNativeSearchDraft(" + jsString(value) + ")",
            null
        ));
    }

    private void dispatchNativeSearchTextAppend(String value) {
        if (webView == null || value == null || value.isEmpty()) return;
        webView.post(() -> webView.evaluateJavascript(
            "window.__nliAppendNativeSearchText&&window.__nliAppendNativeSearchText(" + jsString(value) + ")",
            null
        ));
    }

    private void dispatchNativeSearchTextDelete(int count) {
        if (webView == null || count < 1) return;
        webView.post(() -> webView.evaluateJavascript(
            "window.__nliDeleteNativeSearchText&&window.__nliDeleteNativeSearchText(" + count + ")",
            null
        ));
    }

    private void dispatchNativeSearchSubmit() {
        if (webView == null) return;
        webView.post(() -> webView.evaluateJavascript(
            "window.__nliSubmitMobileSearch&&window.__nliSubmitMobileSearch()",
            null
        ));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // The phone's volume keys turn the recordings up and down here, also before one plays (a Samsung's keys change the
        // ringtone otherwise; Jeremy's S25, 2026-12-20).
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        current = new java.lang.ref.WeakReference<>(this);
        if (BuildConfig.DEBUG && getIntent() != null && getIntent().hasExtra("qa_on_this_date")) {
            // QA: --es qa_on_this_date YYYY-MM-DD posts that day's On This Date notification now.
            OnThisDateReminder.qaShowNow(this, getIntent().getStringExtra("qa_on_this_date"));
        }
        if (BuildConfig.DEBUG && getIntent() != null && getIntent().hasExtra("qa_friends")) {
            // QA: --es qa_friends '{"ok":true,"asked":[{"id":1,"name":"..."}]}' tells it 15 seconds later, if the app is closed then.
            FriendNotice.qaTell(this, getIntent().getStringExtra("qa_friends"));
        }
        if (BuildConfig.DEBUG && getIntent() != null && getIntent().hasExtra("qa_open_ar_nearby")) {
            // QA: nearby bubbles from a file pushed to the app's external files folder, or
            // (where Android won't let adb write there) put in its own files with run-as.
            try {
                java.io.File file = new java.io.File(getFilesDir(), "qa-ar-nearby.json");
                if (!file.exists()) file = new java.io.File(getExternalFilesDir(null), "ar-nearby.json");
                openArNearby(new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.UTF_8));
            } catch (Exception error) {
                android.util.Log.w("OnThisSiteAR", "QA nearby bubbles unavailable: " + error);
            }
        }

        // Android 16 no longer dispatches Activity.onBackPressed() to apps that
        // target API 36. Register the supported platform callback so both the
        // three-button Back key and predictive-back gesture keep using the
        // app's panel-first navigation and root exit confirmation.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backInvokedCallback = this::handleAppBackNavigation;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                backInvokedCallback
            );
        }

        if (BuildConfig.DEBUG) WebView.setWebContentsDebuggingEnabled(true);
        nativeMapEnabled = true;
        rendererRecoveryAttempted = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getBoolean(PREF_RENDERER_RECOVERY_ATTEMPTED, false);
        nativeMapBundleQaEnabled = BuildConfig.DEBUG
            && getIntent().getBooleanExtra("native_map_bundle_qa", false);
        qaForceOffline = BuildConfig.DEBUG
            && getIntent().getBooleanExtra("qa_force_offline", false);
        // Debug only: switch to the saved copy this long after launch, as a slow network's timeout does
        // (--el qa_fallback_after_ms 9000), with the native map already showing the live style.
        long qaFallbackAfterMs = BuildConfig.DEBUG ? getIntent().getLongExtra("qa_fallback_after_ms", 0L) : 0L;
        if (qaFallbackAfterMs > 0L) {
            startupHandler.postDelayed(() -> loadBundledFallback("qa-fallback-after-ms"), qaFallbackAfterMs);
        }

        FrameLayout root = new FrameLayout(this);
        webView = new SearchAwareWebView(this);
        webView.setBackgroundColor(Color.rgb(238, 243, 237));
        if (nativeMapEnabled) webView.setBackgroundColor(Color.TRANSPARENT);
        webView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        webView.setOnApplyWindowInsetsListener((view, insets) -> {
            updateNativeSafeInsets(insets);
            keepPageAboveKeyboard(insets);
            return insets;
        });
        if (nativeMapEnabled) {
            nativeMapController = new NativeMapController(this, savedInstanceState, new NativeMapController.Listener() {
                @Override
                public void onFeatureSelected(String kind, String key, double longitude, double latitude) {
                    dispatchNativeMapFeature(kind, key, longitude, latitude);
                }

                @Override
                public void onCameraChanged(double longitude, double latitude, double zoom, double bearing, double tilt) {
                    dispatchNativeMapCamera(longitude, latitude, zoom, bearing, tilt);
                }

                @Override
                public void onQuizPosition(double x, double y, double zoom) {
                    if (nativeMapEnabled && webView != null && Double.isFinite(zoom)) {
                        webView.evaluateJavascript("window.NLI_FIGURE_WALKS?.trackQuiz?.(" + x + "," + y + "," + zoom + ")", null);
                    }
                }

                @Override
                public void onGestureChanged(boolean active) {
                    dispatchNativeMapGesture(active);
                }
            });
            root.addView(nativeMapController.view(), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ));
        }
        root.addView(webView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));
        // Keep one native branded cover above the WebView until the archive is
        // actually interactive. The WebView's own loader remains behind it, so
        // slow cold starts never expose a blank frame or duplicate the logo.
        loadingCover = createLoadingCover();
        root.addView(loadingCover, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));
        setContentView(root);
        showLoadingCover("Loading On This Site");
        webView.post(webView::requestApplyInsets);
        createNotificationChannel();
        cancelRetiredScanStatusJob();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setGeolocationEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.setSafeBrowsingEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        // The app shell has a responsive viewport. Overview/wide-viewport mode
        // locks some tablet WebViews to their portrait compatibility width,
        // even after Android rotates the activity into landscape.
        settings.setLoadWithOverviewMode(false);
        settings.setUseWideViewPort(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new AppBridge(this), "AndroidApp");
        webView.addJavascriptInterface(new StoryBridge(this), "AndroidStory");
        if (isGooglePlayInstall()) {
            billingManager = new BillingManager(this);
            billingManager.start();
        }

        webView.setWebChromeClient(new WebChromeClient() {
            // Without these two a page's players have no full-screen button that works.
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                showFullScreenVideo(view, callback);
            }

            @Override
            public void onHideCustomView() {
                hideFullScreenVideo();
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                if (BuildConfig.DEBUG && message != null) {
                    Log.d(LOG_TAG, "Web console: " + message.messageLevel() + " " + message.message()
                        + " at " + message.sourceId() + ":" + message.lineNumber());
                }
                return super.onConsoleMessage(message);
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (!isTrustedAppOrigin(Uri.parse(origin))) {
                    callback.invoke(origin, false, false);
                    return;
                }
                if (hasLocationPermission()) {
                    callback.invoke(origin, true, false);
                    return;
                }
                if (locationPermissionDeniedForSession || runtimePermissionPromptActive) {
                    callback.invoke(origin, false, false);
                    return;
                }
                pendingLocationOrigin = origin;
                pendingLocationCallback = callback;
                beginRuntimePermissionPrompt();
                requestPermissions(new String[] {
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                }, LOCATION_REQUEST);
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                if (request == null || !isTrustedAppOrigin(request.getOrigin())) {
                    if (request != null) request.deny();
                    return;
                }
                // The page's camera (AR story, photos) and, for a story read aloud, the microphone.
                boolean wantsCamera = false;
                boolean wantsMicrophone = false;
                for (String resource : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) wantsCamera = true;
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) wantsMicrophone = true;
                }
                if (!wantsCamera && !wantsMicrophone) {
                    request.deny();
                    return;
                }
                java.util.List<String> missing = new java.util.ArrayList<>();
                if (wantsCamera && !hasCameraPermission()) missing.add(Manifest.permission.CAMERA);
                if (wantsMicrophone && !hasMicrophonePermission()) missing.add(Manifest.permission.RECORD_AUDIO);
                if (missing.isEmpty()) {
                    grantMediaRequest(request);
                    return;
                }
                if (pendingCameraRequest != null) pendingCameraRequest.deny();
                pendingCameraRequest = request;
                beginRuntimePermissionPrompt();
                requestPermissions(missing.toArray(new String[0]), CAMERA_REQUEST);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> filePathCallback, FileChooserParams fileChooserParams) {
                if (pendingFileChooserCallback != null) {
                    pendingFileChooserCallback.onReceiveValue(null);
                }
                pendingFileChooserCallback = filePathCallback;
                suppressResumeRefreshAfterPermissionPrompt();

                if (wantsImageCapture(fileChooserParams)) {
                    if (!hasCameraPermission()) {
                        pendingPhotoCaptureAfterPermission = true;
                        beginRuntimePermissionPrompt();
                        requestPermissions(new String[] { Manifest.permission.CAMERA }, PHOTO_CAMERA_REQUEST);
                        return true;
                    }
                    return launchImageCaptureOrPicker(filePathCallback);
                }

                return launchFileChooserIntent(filePathCallback, fileChooserParams);
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                Log.d(LOG_TAG, "WebView page started: " + safeLogUrl(url));
                // A new page starts on the flat native map.
                setWebMapTakeover(false);
                // Give the page its full readiness window. On a busy or cold
                // device WebView process creation can consume most of a timer
                // started before loadUrl() reaches the main-frame request.
                if (!loadingBundledFallback && isAppShellUrl(url)) {
                    scheduleLiveStartupFallback();
                }
                if (isSiteGroundChallengeUrl(url)) {
                    if (shouldIgnoreLifecycleMainFrameReload("siteground-challenge-start")) {
                        view.stopLoading();
                        return;
                    }
                    loadBundledFallback("siteground-challenge-start");
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openExternallyWhenNeeded(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openExternallyWhenNeeded(Uri.parse(url));
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                WebResourceResponse storyVideo = arStoryVideoResponse(request == null ? null : request.getUrl());
                if (storyVideo != null) return storyVideo;
                WebResourceResponse bundled = bundledAppResponse(request == null ? null : request.getUrl());
                return bundled != null ? bundled : super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                super.onPageCommitVisible(view, url);
                syncTabletLandscapeClass(view);
                // onPageFinished can be delayed indefinitely by long-lived map
                // resources even after the interactive shell is visible.
                prepareAndValidateAppShell(view, url);
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                Log.e(LOG_TAG, "WebView renderer ended; attempting one in-app WebView recovery.");
                if (!rendererRecoveryAttempted && !isFinishing() && !isDestroyed()) {
                    rendererRecoveryAttempted = true;
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putBoolean(PREF_RENDERER_RECOVERY_ATTEMPTED, true)
                        .apply();
                    if (pendingPlantBridgeCameraUri != null
                        && MediaStorePhotoHelper.hasPhotoData(MainActivity.this, pendingPlantBridgeCameraUri)) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            .edit()
                            .putBoolean(PREF_PENDING_PLANT_READY, true)
                            .apply();
                    }
                    if (pendingCommentBridgeCameraUri != null
                        && MediaStorePhotoHelper.hasPhotoData(MainActivity.this, pendingCommentBridgeCameraUri)) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putBoolean(PREF_PENDING_COMMENT_READY, true).commit();
                    }
                    recreate();
                } else {
                    showWebViewCompatibilityFallback();
                }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request != null && request.isForMainFrame()) {
                    Log.e(LOG_TAG, "Main WebView load error: " + error.getErrorCode() + " " + error.getDescription());
                    if (shouldIgnoreLifecycleMainFrameReload("main-frame-error")) return;
                    loadBundledFallback("main-frame-error");
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                super.onReceivedHttpError(view, request, errorResponse);
                if (request == null || !request.isForMainFrame() || errorResponse == null) return;
                int status = errorResponse.getStatusCode();
                if (status >= 400) {
                    Log.e(LOG_TAG, "Main WebView HTTP error: " + status);
                    if (shouldIgnoreLifecycleMainFrameReload("main-frame-http-" + status)) return;
                    loadBundledFallback("main-frame-http-" + status);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                Log.d(LOG_TAG, "WebView page finished: " + safeLogUrl(url));
                if (isSiteGroundChallengeUrl(url)) {
                    if (shouldIgnoreLifecycleMainFrameReload("siteground-challenge")) return;
                    loadBundledFallback("siteground-challenge");
                    return;
                }
                prepareAndValidateAppShell(view, url);
            }
        });

        registerConnectivityMonitoring();
        takeSignInResult(getIntent());
        takeOnThisDateOpen(getIntent());
        takeWidgetOpen(getIntent());
        OnThisDateReminder.schedule(this);
        if (nativeMapBundleQaEnabled) {
            restorePendingPlantCameraUri();
            restorePendingCommentCameraUri();
            loadBundledFallback("native-map-bundle-qa");
        } else if (savedInstanceState != null && hasUsableNetwork()) {
            restorePendingPlantCameraUri();
            restorePendingCommentCameraUri();
            android.webkit.WebBackForwardList restoredState = webView.restoreState(savedInstanceState);
            lastRefreshAt = System.currentTimeMillis();
            suppressResumeRefreshAfterPermissionPrompt();
            if (restoredState != null && restoredState.getSize() > 0) {
                appShellLoaded = false;
                scheduleLiveStartupFallback();
            } else {
                Log.w(LOG_TAG, "Saved WebView state was empty after restore; loading app shell.");
                refreshApp();
            }
        } else {
            restorePendingPlantCameraUri();
            restorePendingCommentCameraUri();
            refreshApp();
        }
        created = true;
    }

    private View createLoadingCover() {
        FrameLayout cover = new FrameLayout(this);
        cover.setBackgroundColor(Color.rgb(238, 243, 237));
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        // The app page's loading screen (web PR 1131): no card, the island filling west to east,
        // "On This Site" and "Loading N%" under it.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        int cardPadding = dp(22);
        card.setPadding(cardPadding, cardPadding, cardPadding, cardPadding);

        LoadingIslandView island = new LoadingIslandView(this);
        card.addView(island, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        loadingCoverTitle = new TextView(this);
        loadingCoverTitle.setText(R.string.loading_title);
        loadingCoverTitle.setTextColor(Color.rgb(0x17, 0x21, 0x19));
        loadingCoverTitle.setTextSize(28);
        loadingCoverTitle.setTypeface(Typeface.DEFAULT_BOLD);
        loadingCoverTitle.setLetterSpacing(-0.01f);
        loadingCoverTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        titleParams.topMargin = dp(24);
        card.addView(loadingCoverTitle, titleParams);

        int statusColor = Color.rgb(0x2f, 0x5a, 0x49);
        loadingCoverStatusRow = new LinearLayout(this);
        loadingCoverStatusRow.setOrientation(LinearLayout.HORIZONTAL);
        loadingCoverStatusRow.setGravity(Gravity.CENTER);
        loadingCoverLabel = new TextView(this);
        loadingCoverLabel.setText(R.string.loading_status);
        loadingCoverLabel.setTextColor(statusColor);
        loadingCoverLabel.setTextSize(15);
        loadingCoverLabel.setTypeface(Typeface.DEFAULT_BOLD);
        loadingCoverLabel.setLetterSpacing(0.02f);
        loadingCoverLabel.setGravity(Gravity.CENTER);
        loadingCoverStatusRow.addView(loadingCoverLabel, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        // The number keeps one width (tabular digits, room for "100%"), so the line doesn't shift as it counts.
        loadingCoverPercent = new TextView(this);
        loadingCoverPercent.setTextColor(statusColor);
        loadingCoverPercent.setTextSize(15);
        loadingCoverPercent.setTypeface(Typeface.DEFAULT_BOLD);
        loadingCoverPercent.setLetterSpacing(0.02f);
        loadingCoverPercent.setFontFeatureSettings("tnum");
        loadingCoverPercent.setGravity(Gravity.START);
        loadingCoverPercent.setText("0%");
        loadingCoverPercent.setMinWidth(Math.round(loadingCoverPercent.getPaint().measureText("100%")) + dp(1));
        LinearLayout.LayoutParams percentParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        percentParams.leftMargin = dp(4);
        loadingCoverStatusRow.addView(loadingCoverPercent, percentParams);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(6);
        card.addView(loadingCoverStatusRow, statusParams);

        loadingCoverDetail = new TextView(this);
        loadingCoverDetail.setTextColor(Color.rgb(57, 76, 64));
        loadingCoverDetail.setTextSize(15);
        loadingCoverDetail.setGravity(Gravity.CENTER);
        loadingCoverDetail.setVisibility(View.GONE);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        detailParams.topMargin = dp(10);
        card.addView(loadingCoverDetail, detailParams);

        loadingCoverActions = new LinearLayout(this);
        loadingCoverActions.setOrientation(LinearLayout.VERTICAL);
        loadingCoverActions.setGravity(Gravity.CENTER);
        loadingCoverActions.setVisibility(View.GONE);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        actionsParams.topMargin = dp(14);
        Button openInBrowser = new Button(this);
        openInBrowser.setAllCaps(false);
        openInBrowser.setText("Open On This Site in browser");
        openInBrowser.setOnClickListener(view -> openAppInBrowser());
        loadingCoverActions.addView(openInBrowser, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        Button retryInApp = new Button(this);
        retryInApp.setAllCaps(false);
        retryInApp.setText("Try in app again");
        retryInApp.setOnClickListener(view -> refreshApp());
        loadingCoverActions.addView(retryInApp, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        card.addView(loadingCoverActions, actionsParams);

        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        );
        cover.addView(card, cardParams);

        loadingOutlineReveal = island;
        return cover;
    }

    private void startLoadingOutlineReveal() {
        stopLoadingOutlineReveal();
        if (loadingOutlineReveal == null) return;
        loadingOutlinePassActive = true;
        loadingOutlineRevealRunning = true;
        loadingOutlineCompletionRequested = false;
        loadingCoverFadeStarted = false;
        loadingOutlineRevealStartedAt = SystemClock.uptimeMillis();
        loadingOutlineCompletionStartedAt = 0L;
        loadingOutlineRevealProgress = 0f;
        loadingOutlineCompletionStartProgress = 0f;
        loadingOutlineFrameAt = 0L;
        loadingWebPercent = -1f;
        loadingWebPercentSeenRising = false;
        loadingWebPolledAt = 0L;
        loadingWebDoneAt = 0L;
        loadingCoverPercentPainted = -1;
        loadingOutlineReveal.setProgress(0f);
        loadingOutlineReveal.setRunning(true);
        paintLoadingPercent();
        loadingOutlineReveal.postOnAnimation(loadingOutlineRevealFrame);
    }

    private void stopLoadingOutlineReveal() {
        loadingOutlineRevealRunning = false;
        loadingOutlinePassActive = false;
        loadingOutlineCompletionRequested = false;
        loadingCoverFadeStarted = false;
        if (loadingOutlineReveal != null) {
            loadingOutlineReveal.removeCallbacks(loadingOutlineRevealFrame);
            loadingOutlineReveal.setRunning(false);
        }
    }

    private void pollWebLoadingPercent(long now) {
        if (webView == null || loadingWebDoneAt != 0L || loadingWebPollInFlight
            || now - loadingWebPolledAt < LOADING_WEB_POLL_MS) return;
        loadingWebPolledAt = now;
        loadingWebPollInFlight = true;
        long generation = loadingCoverGeneration;
        webView.evaluateJavascript(LOADING_WEB_PERCENT_SCRIPT, value -> {
            loadingWebPollInFlight = false;
            if (generation != loadingCoverGeneration || value == null) return;
            float percent;
            try {
                percent = Float.parseFloat(value.replace("\"", "").trim());
            } catch (NumberFormatException error) {
                return;
            }
            if (percent < 0f) return;
            // A number under 100 shows the page now loading is the new one: a reload's previous page
            // still reports its finished 100 until the new page commits.
            if (percent < 100f) loadingWebPercentSeenRising = true;
            if (!loadingWebPercentSeenRising) return;
            if (percent >= 100f && loadingWebDoneAt == 0L) loadingWebDoneAt = SystemClock.uptimeMillis();
            loadingWebPercent = Math.max(loadingWebPercent, percent);
        });
    }

    private void paintLoadingPercent() {
        if (loadingCoverPercent == null) return;
        int percent = Math.min(100, (int) Math.floor(loadingOutlineRevealProgress * 100f));
        if (percent == loadingCoverPercentPainted) return;
        loadingCoverPercentPainted = percent;
        loadingCoverPercent.setText(percent + "%");
    }

    private void enforceExclusiveMobilePanels(WebView view) {
        if (view == null) return;
        view.evaluateJavascript(
            "(function(){"
                + "if(document.getElementById('ots-native-panel-exclusivity'))return;"
                + "var s=document.createElement('style');"
                + "s.id='ots-native-panel-exclusivity';"
                // Keep the underlying list/timeline grid rows reserved while
                // the detail drawer overlays them. Visibility avoids the
                // one-frame map stretch caused by removing those rows; the
                // shared runtime separately compacts the phone header to its
                // title. Tablets retain their full header so the map rectangle
                // does not resize while the detail drawer is opening.
                + "s.textContent='body.native-android-app:not(.tablet-device).mobile-detail-open:not(.mobile-profile-map-mode) .app header{gap:0!important;padding-top:max(7px,var(--app-top-safe))!important;padding-bottom:7px!important;}"
                    + "body.native-android-app:not(.tablet-device).mobile-detail-open:not(.mobile-profile-map-mode) .app header>:not(.title-row){display:none!important;}"
                    + "body.native-android-app:not(.tablet-landscape) .detail.drawer-half{--detail-drawer-height:min(48dvh,calc(100dvh - var(--app-top-safe) - var(--app-bottom-safe) - 12px))!important;}"
                    + "body.mobile-detail-open .mobile-view-tabs,body.mobile-detail-open .mobile-timeline,body.mobile-detail-open .list-panel{visibility:hidden!important;pointer-events:none!important;}';"
                + "var root=document.head||document.documentElement;if(!root)return;root.appendChild(s);"
                + "})();",
            null
        );
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @SuppressWarnings("deprecation")
    private void updateNativeSafeInsets(WindowInsets windowInsets) {
        if (windowInsets == null) return;
        int left;
        int top;
        int right;
        int bottom;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            int safeTypes = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
            android.graphics.Insets visibleInsets = windowInsets.getInsets(safeTypes);
            android.graphics.Insets stableInsets = windowInsets.getInsetsIgnoringVisibility(safeTypes);
            left = Math.max(visibleInsets.left, stableInsets.left);
            top = Math.max(visibleInsets.top, stableInsets.top);
            right = Math.max(visibleInsets.right, stableInsets.right);
            bottom = Math.max(visibleInsets.bottom, stableInsets.bottom);
        } else {
            left = Math.max(windowInsets.getSystemWindowInsetLeft(), windowInsets.getStableInsetLeft());
            top = Math.max(windowInsets.getSystemWindowInsetTop(), windowInsets.getStableInsetTop());
            right = Math.max(windowInsets.getSystemWindowInsetRight(), windowInsets.getStableInsetRight());
            bottom = Math.max(windowInsets.getSystemWindowInsetBottom(), windowInsets.getStableInsetBottom());
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && windowInsets.getDisplayCutout() != null) {
                android.view.DisplayCutout cutout = windowInsets.getDisplayCutout();
                left = Math.max(left, cutout.getSafeInsetLeft());
                top = Math.max(top, cutout.getSafeInsetTop());
                right = Math.max(right, cutout.getSafeInsetRight());
                bottom = Math.max(bottom, cutout.getSafeInsetBottom());
            }
        }

        float density = Math.max(1f, getResources().getDisplayMetrics().density);
        float nextLeft = left / density;
        float nextTop = top / density;
        float nextRight = right / density;
        float nextBottom = bottom / density;
        boolean changed = Math.abs(safeInsetLeftCss - nextLeft) > 0.1f
            || Math.abs(safeInsetTopCss - nextTop) > 0.1f
            || Math.abs(safeInsetRightCss - nextRight) > 0.1f
            || Math.abs(safeInsetBottomCss - nextBottom) > 0.1f;
        safeInsetLeftCss = nextLeft;
        safeInsetTopCss = nextTop;
        safeInsetRightCss = nextRight;
        safeInsetBottomCss = nextBottom;
        if (!changed || webView == null) return;
        webView.post(() -> {
            if (webView == null) return;
            webView.evaluateJavascript(
                "window.dispatchEvent(new Event('nli-native-insets-changed'));",
                null
            );
        });
    }

    /**
     * The page ends where the keyboard begins. From Android 15 on the window reaches from edge to edge and the system no
     * longer makes it shorter for the keyboard, which then covered the box somebody wrote in (their feedback, 2026-12-29).
     * The page keeps its own room for the navigation bar, so only what the keyboard takes beyond that bar comes off.
     */
    private void keepPageAboveKeyboard(WindowInsets insets) {
        if (Build.VERSION.SDK_INT < 35 || insets == null) return;
        if (!(webView.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        FrameLayout.LayoutParams place = (FrameLayout.LayoutParams) webView.getLayoutParams();
        int keyboard = Math.max(0, insets.getInsets(WindowInsets.Type.ime()).bottom
            - insets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()).bottom);
        if (place.bottomMargin == keyboard) return;
        place.bottomMargin = keyboard;
        webView.setLayoutParams(place);
    }

    float safeInsetTopCss() {
        return safeInsetTopCss;
    }

    float safeInsetRightCss() {
        return safeInsetRightCss;
    }

    float safeInsetBottomCss() {
        return safeInsetBottomCss;
    }

    float safeInsetLeftCss() {
        return safeInsetLeftCss;
    }

    private void hideLoadingCover() {
        startupHandler.removeCallbacks(startupFallback);
        startupHandler.removeCallbacks(offlineRenderDeadline);
        if (loadingCover == null || loadingCover.getVisibility() != View.VISIBLE) return;
        long remaining = LOADING_COVER_MINIMUM_MS - (System.currentTimeMillis() - loadingCoverShownAt);
        if (remaining > 0) {
            long generation = loadingCoverGeneration;
            loadingCover.postDelayed(() -> {
                if (generation == loadingCoverGeneration) hideLoadingCover();
            }, remaining);
            return;
        }
        if (loadingCoverFadeStarted || loadingOutlineCompletionRequested) return;
        loadingOutlineCompletionRequested = true;
        loadingOutlineCompletionStartProgress = loadingOutlineRevealProgress;
        loadingOutlineCompletionStartedAt = SystemClock.uptimeMillis();
        loadingOutlineRevealRunning = true;
        if (loadingOutlineReveal != null) {
            loadingOutlineReveal.removeCallbacks(loadingOutlineRevealFrame);
            loadingOutlineReveal.postOnAnimation(loadingOutlineRevealFrame);
        } else {
            finishLoadingCoverDismissal();
        }
    }

    private void finishLoadingCoverDismissal() {
        if (loadingCover == null
            || loadingCover.getVisibility() != View.VISIBLE
            || loadingCoverFadeStarted) return;
        loadingCoverFadeStarted = true;
        loadingCover.animate()
            .alpha(0f)
            .setDuration(140)
            .withEndAction(() -> {
                if (BuildConfig.DEBUG) Log.i(LOG_TAG, "Cover timing hidden after "
                    + (SystemClock.uptimeMillis() - loadingOutlineRevealStartedAt) + " ms");
                loadingCover.setVisibility(View.GONE);
                stopLoadingOutlineReveal();
                if (nativeMapController != null) nativeMapController.finishStartupVisualTracking();
            })
            .start();
    }

    private void showLoadingCover(String message) {
        if (loadingCover == null) return;
        boolean startNewPass = !loadingOutlinePassActive
            || loadingOutlineCompletionRequested
            || loadingCoverFadeStarted
            || loadingCover.getVisibility() != View.VISIBLE;
        if (startNewPass) {
            loadingCoverGeneration += 1;
            loadingCoverShownAt = System.currentTimeMillis();
            if (nativeMapController != null) nativeMapController.beginStartupVisualTracking();
        }
        if (loadingCoverDetail != null) loadingCoverDetail.setVisibility(View.GONE);
        if (loadingCoverActions != null) loadingCoverActions.setVisibility(View.GONE);
        // "Loading N%", or the fallback's own words before the number ("Opening saved map N%").
        String status = message == null ? "" : message.trim().replaceAll("\\.+$", "");
        loadingCoverStatus = status.isEmpty() || "Loading On This Site".equals(status)
            ? getString(R.string.loading_status)
            : status;
        if (loadingCoverTitle != null) {
            loadingCoverTitle.setText(R.string.loading_title);
            loadingCoverTitle.setTextSize(28);
        }
        if (loadingCoverLabel != null) loadingCoverLabel.setText(loadingCoverStatus);
        if (loadingCoverStatusRow != null) loadingCoverStatusRow.setVisibility(View.VISIBLE);
        loadingCoverPercentPainted = -1;
        paintLoadingPercent();
        loadingCover.animate().cancel();
        loadingCover.setAlpha(1f);
        loadingCover.setVisibility(View.VISIBLE);
        if (startNewPass) startLoadingOutlineReveal();
    }

    private void showWebViewCompatibilityFallback() {
        if (loadingCover == null) return;
        startupHandler.removeCallbacks(startupFallback);
        startupHandler.removeCallbacks(revealBundledFallback);
        startupHandler.removeCallbacks(offlineRenderDeadline);
        stopLoadingOutlineReveal();
        // A page stuck at the start of navigation means Android never started
        // the WebView renderer. Some tablets refuse to restart it after the
        // app is force stopped until the device restarts; a browser won't help.
        boolean rendererNeverStarted = webView != null && webView.getProgress() <= 10;
        if (rendererNeverStarted) Log.w(LOG_TAG, "WebView renderer never started; asking for a device restart.");
        if (loadingCoverTitle != null) {
            loadingCoverTitle.setText(rendererNeverStarted
                ? "Restart this device to open the map"
                : "This map needs a browser on this device");
            loadingCoverTitle.setTextSize(22);
        }
        if (loadingCoverStatusRow != null) loadingCoverStatusRow.setVisibility(View.GONE);
        if (loadingCoverDetail != null) {
            loadingCoverDetail.setText(rendererNeverStarted
                ? "Android could not start the map's web display after the app was force stopped. Restart the device, then open On This Site again."
                : "Open the same On This Site map in your browser. You can return here and try again after your device updates its web display service.");
            loadingCoverDetail.setVisibility(View.VISIBLE);
        }
        if (loadingCoverActions != null) loadingCoverActions.setVisibility(View.VISIBLE);
        loadingCover.animate().cancel();
        loadingCover.setAlpha(1f);
        loadingCover.setVisibility(View.VISIBLE);
    }

    private void openAppInBrowser() {
        Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(APP_BASE_URL));
        browserIntent.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(browserIntent);
        } catch (ActivityNotFoundException error) {
            Log.w(LOG_TAG, "No browser was available for the WebView compatibility fallback.", error);
            if (loadingCoverDetail != null) {
                loadingCoverDetail.setText("No browser is available on this device. Update Android System WebView, then choose Try in app again.");
                loadingCoverDetail.setVisibility(View.VISIBLE);
            }
        }
    }

    private WebResourceResponse bundledAppResponse(Uri uri) {
        if (uri == null) return null;
        String host = uri.getHost();
        boolean isArchiveHost = "nativelongisland.com".equalsIgnoreCase(host)
            || "directus.nativelongisland.com".equalsIgnoreCase(host);
        if (!isArchiveHost) return null;
        String path = uri.getPath();
        if (!loadingBundledFallback) return null;
        String assetName;
        String mimeType;
        if ("nativelongisland.com".equalsIgnoreCase(host) && path != null && path.startsWith("/assets/") && !path.contains("..")) {
            assetName = path.substring(1);
            mimeType = mimeTypeForAsset(assetName);
        } else if (path != null && path.startsWith("/app/assets/") && !path.contains("..")) {
            assetName = path.substring("/app/".length());
            mimeType = mimeTypeForAsset(assetName);
        } else if (loadingBundledFallback && "/app/offline-app.html".equals(path)) {
            assetName = "offline-app.html";
            mimeType = "text/html";
        } else if (loadingBundledFallback && "/app/mobile-app-live.html".equals(path)) {
            assetName = "mobile-app-live.html";
            mimeType = "text/html";
        } else if (loadingBundledFallback && "/mobile-app.html".equals(path)) {
            // The legacy fallback URL now reuses the modular offline shell.
            // Its scripts and data are already packaged and intercepted below,
            // so a second 9+ MB inline copy is unnecessary.
            assetName = "mobile-app-live.html";
            mimeType = "text/html";
        } else if ("/long-island-land-mask-lite.json".equals(path)) {
            assetName = "long-island-land-mask-lite.json";
            mimeType = "application/json";
        } else if ("/app/long-island-land-mask-lite.json".equals(path)) {
            assetName = "long-island-land-mask-lite.json";
            mimeType = "application/json";
        } else {
            return null;
        }
        try {
            InputStream stream = bundledAssetStream(assetName);
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0");
            WebResourceResponse response = new WebResourceResponse(mimeType, "UTF-8", stream);
            response.setResponseHeaders(headers);
            return response;
        } catch (IOException error) {
            Log.w(LOG_TAG, "Bundled mobile archive could not be opened.", error);
            return null;
        }
    }

    private InputStream bundledAssetStream(String assetName) throws IOException {
        if ("mobile-app-live.html".equals(assetName)) {
            return new ByteArrayInputStream(bundledMobileHtml(assetName).getBytes(StandardCharsets.UTF_8));
        }
        if ("assets/js/mobile-app.js".equals(assetName)) {
            return new ByteArrayInputStream(injectMapboxToken(readBundledTextAsset(assetName)).getBytes(StandardCharsets.UTF_8));
        }
        return getAssets().open(assetName);
    }

    private String bundledMobileHtml(String assetName) throws IOException {
        String html = injectMapboxToken(readBundledTextAsset(assetName));
        return html.replace("</head>", androidApkStartupScript() + "</head>");
    }

    private String readBundledTextAsset(String assetName) throws IOException {
        InputStream stream = getAssets().open(assetName);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        try {
            while ((read = stream.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        } finally {
            stream.close();
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    private String injectMapboxToken(String content) {
        if (BuildConfig.MAPBOX_TOKEN != null && !BuildConfig.MAPBOX_TOKEN.isEmpty()) {
            return content.replace("__NLI_MAPBOX_TOKEN__", BuildConfig.MAPBOX_TOKEN);
        }
        return content;
    }

    private boolean isSiteGroundChallengeUrl(String url) {
        if (url == null || loadingBundledFallback) return false;
        Uri uri = Uri.parse(url);
        return "nativelongisland.com".equalsIgnoreCase(uri.getHost())
            && uri.getPath() != null
            && uri.getPath().startsWith("/.well-known/sgcaptcha/");
    }

    private void logLoadedAppState() {
        if (webView == null) return;
        webView.evaluateJavascript(
            "(function(){try{return JSON.stringify({readyState:document.readyState,title:document.title,bodyText:(document.body&&document.body.innerText||'').slice(0,120),hasApp:!!document.querySelector('.app'),hasMap:!!document.getElementById('map'),url:location.href});}catch(error){return 'probe-error:'+String(error&&error.message||error);}})();",
            value -> Log.d(LOG_TAG, "WebView app probe: " + value)
        );
    }

    private void validateLoadedAppShell(String url) {
        if (!isAppShellUrl(url)) return;
        if (appReadinessProbeActive && url.equals(appReadinessProbeUrl)) return;
        appReadinessProbeActive = true;
        appReadinessProbeUrl = url;
        appReadinessProbeAttempts = 0;
        probeLoadedAppReadiness(url);
    }

    private void prepareAndValidateAppShell(WebView view, String url) {
        if (view == null || !isAppShellUrl(url)) return;
        view.evaluateJavascript(
            "window.__NLI_ANDROID_BRIDGE_TOKEN=" + jsString(bridgeCapabilityToken)
                + ";if(window.NLI_APP_SOUND)window.NLI_APP_SOUND.syncNative();",
            null
        );
        installNativeMapLayout(view);
        syncTabletLandscapeClass(view);
        view.postDelayed(() -> syncTabletLandscapeClass(view), 750);
        enforceExclusiveMobilePanels(view);
        installNativeCommentPhotoCompatibility(view);
        installNativeGoogleNavigation(view);
        validateLoadedAppShell(url);
    }

    private void installNativeMapLayout(WebView view) {
        if (!nativeMapEnabled || nativeMapController == null || view == null) return;
        String token = jsString(bridgeCapabilityToken);
        view.evaluateJavascript(
            "(function(){try{"
                + "if(window.__nliNativeMapLayoutInstalled)return true;"
                + "window.__nliNativeMapLayoutInstalled=true;"
                // Only pages in a renderer that understands the compact handoff
                // may send polygon collections as ready-to-draw GeoJSON.
                + "window.__nliNativeLayerText=1;"
                + "var token=" + token + ";"
                + "var style=document.createElement('style');"
                + "style.id='nli-native-map-style';"
                + "style.textContent='html.nli-native-map,html.nli-native-map body{background:transparent!important;}"
                    + "html.nli-native-map .app,html.nli-native-map .mobile-map-shell{background:transparent!important;}"
                    + "html.nli-native-map #map{background:transparent!important;touch-action:none;}"
                    + "html.nli-native-map #map>.offline-map-index{visibility:hidden!important;}"
                    + "html.nli-native-map #map .mapboxgl-canvas-container,html.nli-native-map #map .maplibregl-canvas-container,"
                    + "html.nli-native-map #map .mapboxgl-control-container,html.nli-native-map #map .maplibregl-control-container{visibility:hidden!important;}"
                    + "html.nli-native-map #map .mapboxgl-marker,html.nli-native-map #map .maplibregl-marker{visibility:hidden!important;}';"
                + "document.head.appendChild(style);"
                + "document.documentElement.classList.add('nli-native-map');"
                + "var sync=function(){var map=document.getElementById('map');if(!map)return false;"
                    + "var r=map.getBoundingClientRect();var visible=r.width>2&&r.height>2&&r.bottom>0&&r.right>0;"
                    + "var panel=document.getElementById('detail');if(!panel||!panel.classList.contains('open'))panel=document.querySelector('.sheet.open');"
                    + "var bottomOcclusion=0,rightOcclusion=0;"
                    + "if(panel){var panelStyle=getComputedStyle(panel);var panelRect=panel.getBoundingClientRect();var panelWidth=Math.max(panel.offsetWidth||0,panel.clientWidth||0);var panelHeight=Math.max(panel.offsetHeight||0,panel.clientHeight||0);"
                        + "var tabletLandscape=document.documentElement.dataset.nativeTabletLandscape==='true'||document.body&&document.body.dataset.nativeTabletLandscape==='true';"
                        + "var rightDocked=tabletLandscape&&panelWidth>2&&panelHeight>Math.min(window.innerHeight*0.5,r.height*0.66);"
                        + "if(panelStyle.display!=='none'&&panelStyle.visibility!=='hidden'&&rightDocked){rightOcclusion=Math.max(0,Math.min(r.right,panelRect.right)-Math.max(r.left,panelRect.left));}"
                        + "else if(panelStyle.display!=='none'&&panelStyle.visibility!=='hidden'&&panelHeight>2){bottomOcclusion=Math.max(0,Math.min(r.bottom,panelRect.bottom)-Math.max(r.top,panelRect.top));}}"
                    + "window.AndroidApp.syncNativeMapViewport(token,r.left,r.top,r.width,r.height,bottomOcclusion,rightOcclusion,window.innerWidth,window.innerHeight,visible);"
                    + "var blocked=[];var protectedElements=[];var protect=function(el){"
                        // The box first: most of the page's controls are in closed panels or off the map, and
                        // their box says so without a walk up the tree or a computed style. Every test only
                        // leaves an element out, so their order doesn't change the regions.
                        + "if(el.hidden)return;"
                        + "var b=el.getBoundingClientRect();if(b.width<2||b.height<2||b.right<=r.left||b.left>=r.right||b.bottom<=r.top||b.top>=r.bottom)return;"
                        + "if(el.closest('.mapboxgl-control-container,.maplibregl-control-container,.mapboxgl-marker,.maplibregl-marker'))return;"
                        + "if(protectedElements.some(function(parent){return parent.contains(el);}))return;"
                        + "var s=getComputedStyle(el);if(s.display==='none'||s.visibility==='hidden'||s.pointerEvents==='none')return;"
                        + "protectedElements.push(el);blocked.push({left:b.left-5,top:b.top-5,right:b.right+5,bottom:b.bottom+5});};"
                    // Scroll surfaces own the whole gesture, including label text
                    // and gaps. Collect them before controls so the native region
                    // cap cannot drop a menu behind a long article's links.
                    + "document.querySelectorAll('.mobile-more-menu[open] .mobile-more-grid,.mobile-layer-menu[open] .mobile-layer-panel,.search-suggestions:not([hidden]),.detail.open,.sheet.open,.list-panel,.mobile-timeline,[role=dialog],.language-quiz-card').forEach(protect);"
                    + "document.querySelectorAll('button,a,input,select,textarea,summary,[role=button]').forEach(protect);"
                    + "window.AndroidApp.syncNativeMapTouchRegions(token,JSON.stringify(blocked),window.innerWidth,window.innerHeight);return true;};"
                + "window.__nliSyncNativeMapViewport=sync;"
                + "window.addEventListener('resize',sync,{passive:true});window.addEventListener('scroll',sync,{passive:true});"
                + "if(window.ResizeObserver){var ro=new ResizeObserver(sync);var map=document.getElementById('map');if(map)ro.observe(map);var app=document.querySelector('.app');if(app)ro.observe(app);document.querySelectorAll('.detail,.sheet').forEach(function(panel){ro.observe(panel);});window.__nliNativeMapResizeObserver=ro;}"
                + "if(window.MutationObserver){var mt=0,mtSettled=0;var mo=new MutationObserver(function(){if(!mt)mt=setTimeout(function(){mt=0;sync();},16);clearTimeout(mtSettled);mtSettled=setTimeout(sync,420);});mo.observe(document.documentElement,{subtree:true,childList:true,attributes:true,attributeFilter:['hidden','class','open','data-native-tablet-landscape']});window.__nliNativeMapMutationObserver=mo;}"
                + "requestAnimationFrame(function(){sync();requestAnimationFrame(sync);});"
                + "setTimeout(sync,250);setTimeout(sync,900);setTimeout(sync,2200);setTimeout(sync,5000);"
                // ResizeObserver and MutationObserver own steady-state layout.
                // Keep only a short bounded poll for WebView builds that delay
                // their first observer callback; the previous 20-second DOM
                // scan repeatedly crossed the JavaScript/native bridge.
                + "var startupSyncCount=0;var startupSyncTimer=setInterval(function(){sync();startupSyncCount+=1;if(startupSyncCount>=8)clearInterval(startupSyncTimer);},500);window.__nliNativeMapStartupSyncTimer=startupSyncTimer;return true;"
            + "}catch(error){return false;}})()",
            value -> Log.d(LOG_TAG, "Native map layout installed: " + value)
        );
    }

    private void requestNativeMapViewportSync(long delayMs) {
        if (!nativeMapEnabled || nativeMapController == null || webView == null) return;
        webView.postDelayed(() -> webView.evaluateJavascript(
            "(function(){try{return !!(window.__nliSyncNativeMapViewport&&window.__nliSyncNativeMapViewport());}catch(error){return false;}})()",
            null
        ), Math.max(0L, delayMs));
    }

    private void settleNativeMapViewport() {
        requestNativeMapViewportSync(0L);
        requestNativeMapViewportSync(240L);
        requestNativeMapViewportSync(900L);
    }

    void syncNativeMapViewport(
        double cssLeft,
        double cssTop,
        double cssWidth,
        double cssHeight,
        double cssBottomOcclusion,
        double cssRightOcclusion,
        double cssViewportWidth,
        double cssViewportHeight,
        boolean visible
    ) {
        if (!nativeMapEnabled || nativeMapController == null || webView == null) return;
        double safeViewportWidth = Math.max(1.0, cssViewportWidth);
        double safeViewportHeight = Math.max(1.0, cssViewportHeight);
        float scaleX = (float) (webView.getWidth() / safeViewportWidth);
        float scaleY = (float) (webView.getHeight() / safeViewportHeight);
        int[] webViewLocation = new int[2];
        webView.getLocationOnScreen(webViewLocation);
        nativeMapController.updateViewport(
            (float) cssLeft * scaleX,
            (float) cssTop * scaleY,
            (float) cssWidth * scaleX,
            (float) cssHeight * scaleY,
            (float) Math.max(0.0, cssBottomOcclusion) * scaleY,
            (float) Math.max(0.0, cssRightOcclusion) * scaleX,
            visible && !webMapTakeover,
            webViewLocation[0],
            webViewLocation[1]
        );
    }

    // The 3D map (Jeremy, 2026-12-03): MapLibre Native 13.5.0 has no terrain, so while the page shows its 3D map the page's
    // own MapLibre map takes over. The native map is hidden (a hidden map routes no touches, so the page gets them all)
    // and comes back where the page left the camera. A page load always starts with the native map.
    void setWebMapTakeover(boolean active) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        if (webMapTakeover == active) return;
        webMapTakeover = active;
        Log.d(LOG_TAG, "Web map takeover: " + active);
        if (active) nativeMapController.setVisible(false);
        else settleNativeMapViewport();
    }

    void syncNativeMapTouchRegions(String regionsJson, double cssViewportWidth, double cssViewportHeight) {
        if (!nativeMapEnabled || nativeMapController == null || webView == null) return;
        double safeViewportWidth = Math.max(1.0, cssViewportWidth);
        double safeViewportHeight = Math.max(1.0, cssViewportHeight);
        nativeMapController.updateBlockedTouchRegions(
            regionsJson,
            (float) (webView.getWidth() / safeViewportWidth),
            (float) (webView.getHeight() / safeViewportHeight)
        );
    }

    void syncNativeMapState(String stateJson) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.applyState(stateJson);
    }

    void syncNativeMapTransientState(String stateJson) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.applyTransientState(stateJson);
    }

    void syncNativeMapMovingFeatures(String featuresJson) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.updateMovingFeatures(featuresJson);
    }

    /** Called on the page's own thread: the picture is read there, not on the one that draws. */
    boolean putMyFigurePicture(String name, String picture, int density) {
        NativeMapController controller = nativeMapController;
        return nativeMapEnabled && controller != null && controller.keepMyFigurePicture(name, picture, density);
    }

    /** On the page's own thread too. */
    boolean putPersonPicture(String slug, String picture) {
        NativeMapController controller = nativeMapController;
        return nativeMapEnabled && controller != null && controller.keepPersonPicture(slug, picture);
    }

    boolean showMyFigure(double longitude, double latitude, String name) {
        NativeMapController controller = nativeMapController;
        if (!nativeMapEnabled || controller == null || !controller.hasMyFigurePicture(name)) return false;
        runOnUiThread(() -> controller.walkMyFigure(longitude, latitude, name));
        return true;
    }

    void syncNativeMapRoamingFeatures(String featuresJson) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.updateRoamingFeatures(featuresJson);
    }

    boolean runNativeMapGestureDiagnostic(String gestureName) {
        return BuildConfig.DEBUG
            && nativeMapEnabled
            && nativeMapController != null
            && nativeMapController.runGestureDiagnostic(gestureName);
    }

    String nativeMapMovingFeatureDiagnosticsJson() {
        if (!BuildConfig.DEBUG || nativeMapController == null) return "{}";
        return nativeMapController.movingFeatureDiagnosticsJson();
    }

    void syncNativeMapCamera(double longitude, double latitude, double zoom) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.updateCamera(longitude, latitude, zoom);
    }

    void syncNativeMapCamera(double longitude, double latitude, double zoom, double bearing, double tilt) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.updateCamera(longitude, latitude, zoom, bearing, tilt);
    }

    void easeNativeMapCamera(double longitude, double latitude, double zoom, int durationMs) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.easeCamera(longitude, latitude, zoom, durationMs);
    }

    void flyNativeMapCamera(double longitude, double latitude, double zoom, int durationMs, int padTop, int padBottom) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.flyCamera(longitude, latitude, zoom, durationMs, padTop, padBottom);
    }

    void stopNativeMapCamera() {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.stopCamera();
    }

    void focusNativeSearchResult(double longitude, double latitude, double zoom, int durationMs) {
        if (!nativeMapEnabled || nativeMapController == null) return;
        nativeMapController.focusSearchResult(longitude, latitude, zoom, durationMs);
    }

    private void dispatchNativeMapFeature(String kind, String key, double longitude, double latitude) {
        if (webView == null || !nativeMapEnabled) return;
        String coordinateJson = Double.isFinite(longitude) && Double.isFinite(latitude)
            ? "[" + longitude + "," + latitude + "]"
            : "null";
        String script = "(function(){try{"
            + "var k=" + JSONObject.quote(kind == null ? "" : kind) + ";"
            + "var v=" + JSONObject.quote(key == null ? "" : key) + ";"
            + "var c=" + coordinateJson + ";"
            + "var b=window.NLI_NATIVE_MAP_BRIDGE;"
            + "if(b&&b.openFeature)return b.openFeature(k,v,c);"
            + "if(k==='wiki'&&typeof openWikiArticle==='function'){openWikiArticle(v,{focus:false,mapCenter:c});return true;}"
            + "if(k==='site'&&typeof openSite==='function'){openSite(v,{focus:false,mapCenter:c});return true;}"
            + "return false;}catch(e){return false;}})()";
        webView.evaluateJavascript(script, null);
    }

    private void dispatchNativeMapCamera(double longitude, double latitude, double zoom, double bearing, double tilt) {
        if (webView == null || !nativeMapEnabled) return;
        String script = "(function(){try{var b=window.NLI_NATIVE_MAP_BRIDGE;"
            + "return b&&b.cameraChanged?b.cameraChanged("
            + longitude + "," + latitude + "," + zoom + "," + bearing + "," + tilt
            + "):false;}catch(e){return false;}})()";
        webView.evaluateJavascript(script, null);
    }

    private int gestureSerial;
    private void dispatchNativeMapGesture(boolean active) {
        if (webView == null || !nativeMapEnabled) return;
        String script = "(function(){try{var b=window.NLI_NATIVE_MAP_BRIDGE;"
            + "if(b&&b.gestureChanged)b.gestureChanged(" + active + ");"
            + (active ? "return window.NLI_FIGURE_WALKS?.quizAnchor?.();" : "window.NLI_FIGURE_WALKS?.trackQuiz?.();")
            + "}catch(e){return false;}})()";
        int serial = ++gestureSerial;
        webView.evaluateJavascript(script, active ? value -> {
            if (serial == gestureSerial && nativeMapEnabled && nativeMapController != null) {
                nativeMapController.trackQuiz(value);
            }
        } : null);
    }

    private void probeLoadedAppReadiness(String url) {
        if (webView == null
            || appShellLoaded
            || !url.equals(appReadinessProbeUrl)
            || !isAppShellUrl(url)
            || !isAppShellUrl(webView.getUrl())) {
            if (url.equals(appReadinessProbeUrl)) appReadinessProbeActive = false;
            return;
        }
        webView.evaluateJavascript(
            "(function(){try{"
                + "var shell=!!(document.getElementById('map')&&document.querySelector('.app'));"
                + "var loader=document.getElementById('loading-screen');"
                + "var loaderHidden=!loader||loader.hidden||loader.classList.contains('hidden');"
                + "var offline=document.body&&document.body.classList.contains('offline-text-mode');"
                + "var offlineStatus=(document.getElementById('status')||{}).textContent||'';"
                + "var counted=/\\b[1-9]\\d*\\s+listings loaded\\b/i.test(document.querySelector('.mobile-header-instruction')?.textContent||'');"
                + "var offlineReady=offline&&!!document.querySelector('.offline-map-index')&&!!document.querySelector('[data-offline-region]')&&(counted||/\\d+\\s+(?:saved|mapped) places/i.test(offlineStatus)||!!document.querySelector('#site-list .site-card:not(.empty-state)'));"
                // Once archive content is present, the page's own map
                // initialization shield can safely replace the native cover.
                + "var liveStatus=((document.querySelector('.mobile-header-instruction')||{}).textContent||'').trim();"
                + "var app=document.querySelector('.app');"
                // "N listings ... loaded", or any words that count the places: on 2026-12-23 friendlier words on the website
                // made every app wait 22 s and open its saved copy.
                + "var archiveTextReady=/\\d+\\s+listings[\\s\\S]*loaded\\b|\\d+\\s+places\\b/i.test(liveStatus);"
                + "var geometryStatus=app&&app.getAttribute('data-site-geometry');"
                // The native map is visually complete only after the reviewed
                // detailed geometry payload has replaced the compact startup
                // centers. Keep the cover up so land polygons never pop in.
                + "var authoritativeGeometryReady=offline||geometryStatus==='loaded';"
                // Community activity, points, and notification counts already
                // have one idle data pass in the page runtime. Do not pull that
                // heavier request in front of the first usable map paint.
                + "var deferredReady=true;"
                + "var mapBusy=!!(app&&(app.classList.contains('mobile-map-initializing')||app.classList.contains('mobile-site-reveal-pending')||app.classList.contains('mobile-site-reveal-settling')));"
                + "var mapBox=document.getElementById('map');var mapRect=mapBox&&mapBox.getBoundingClientRect();"
                + "var mapUiReady=!!(mapRect&&mapRect.width>2&&mapRect.height>2&&!mapBusy&&window.__nliNativeMapLayoutInstalled);"
                + "var promoDock=document.getElementById('mobile-promo-dock');"
                + "var promoKinds=promoDock?[].slice.call(promoDock.querySelectorAll('[data-mobile-promo-kind]')).map(function(button){return (button.hidden?'0':'1')+':'+(button.getAttribute('data-mobile-promo-kind')||'');}).join(','):'none';"
                + "var unreadBadges=[].slice.call(document.querySelectorAll('[data-mobile-activity-unread-badge],[data-mobile-notification-unread-badge]')).map(function(badge){return (badge.hidden?'0':'1')+':'+String(badge.textContent||'').trim();}).join(',');"
                + "var startupDomSignature=(promoDock&&promoDock.hidden?'0':'1')+'|'+promoKinds+'|'+unreadBadges;var startupDomNow=Date.now();"
                + "if(window.__nliNativeStartupDomSignature!==startupDomSignature){window.__nliNativeStartupDomSignature=startupDomSignature;window.__nliNativeStartupDomChangedAt=startupDomNow;}"
                + "var startupDomStable=startupDomNow-Number(window.__nliNativeStartupDomChangedAt||startupDomNow)>=" + STARTUP_DOM_STABLE_MS + ";"
                + "var onlineReady=!offline&&shell&&loaderHidden&&archiveTextReady&&authoritativeGeometryReady&&deferredReady&&mapUiReady&&startupDomStable;"
                + "var cameraDraftReady=!offline&&shell&&loaderHidden&&!!document.querySelector('#map-story-sheet.open[data-camera-return-ready=\"true\"]');"
                + "return cameraDraftReady?'camera-ready':offlineReady||onlineReady?'ready':shell?'starting':'empty';"
                + "}catch(error){return 'empty:'+String(error&&error.message||error);}})();",
            value -> {
                if (appShellLoaded || !url.equals(appReadinessProbeUrl)) return;
                if (BuildConfig.DEBUG && appReadinessProbeAttempts == 0) logLoadedAppState();
                if (BuildConfig.DEBUG && nativeMapController != null) {
                    Log.i(LOG_TAG, "Startup readiness " + value + " native=" + nativeMapController.startupVisualStatus());
                }
                if ("\"ready\"".equals(value) || "\"camera-ready\"".equals(value)) {
                    // A fast page can finish between polls. The current page's
                    // readiness check then confirms the step even if we missed
                    // its rising percentage. Still reserve 100% for native.
                    if (!loadingBundledFallback && loadingWebDoneAt == 0L) {
                        loadingWebPercentSeenRising = true;
                        loadingWebPercent = 100f;
                        loadingWebDoneAt = SystemClock.uptimeMillis();
                    }
                    requestNativeMapViewportSync(0L);
                    if (nativeMapEnabled
                        && !value.contains("camera-ready")
                        && nativeMapController != null
                        && !nativeMapController.isStartupVisualStable(STARTUP_VISUAL_STABLE_MS)
                        && appReadinessProbeAttempts < APP_READINESS_MAX_ATTEMPTS) {
                        // Recheck both views when the last map change has
                        // settled, without rounding up to another full poll.
                        long wait = nativeMapController.startupVisualWaitMs(STARTUP_VISUAL_STABLE_MS);
                        appReadinessProbeAttempts += 1;
                        startupHandler.postDelayed(
                            () -> probeLoadedAppReadiness(url),
                            Math.min(APP_READINESS_RETRY_DELAY_MS, Math.max(32L, wait))
                        );
                        return;
                    }
                    appShellLoaded = true;
                    rendererRecoveryAttempted = false;
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .remove(PREF_RENDERER_RECOVERY_ATTEMPTED)
                        .apply();
                    appReadinessProbeActive = false;
                    startupHandler.removeCallbacks(revealBundledFallback);
                    startupHandler.removeCallbacks(offlineRenderDeadline);
                    dispatchPendingPlantPhoto();
                    deliverSignInResult();
                    deliverOnThisDate();
                    // Early document measurements can still reflect the
                    // temporary full-screen startup map. Re-measure at the
                    // exact archive-ready handoff before revealing native map
                    // pixels, then once more after the final layout settles.
                    settleNativeMapViewport();
                    hideLoadingCover();
                    if (loadingBundledFallback
                        && hasUsableNetwork()
                        && !liveRecoveryAttemptedForCurrentNetwork) {
                        startupHandler.removeCallbacks(validatedNetworkRecovery);
                        startupHandler.postDelayed(
                            validatedNetworkRecovery,
                            VALIDATED_NETWORK_STABLE_DELAY_MS
                        );
                    }
                    return;
                }

                if (value != null
                    && (value.contains("starting") || value.contains("empty"))
                    && appReadinessProbeAttempts < APP_READINESS_MAX_ATTEMPTS) {
                    appReadinessProbeAttempts += 1;
                    startupHandler.postDelayed(
                        () -> probeLoadedAppReadiness(url),
                        APP_READINESS_RETRY_DELAY_MS
                    );
                    return;
                }

                if (runtimePermissionPromptActive) {
                    appReadinessProbeActive = false;
                    Log.i(LOG_TAG, "Deferring app readiness fallback while a runtime permission prompt is open.");
                    return;
                }

                appReadinessProbeActive = false;
                Log.w(LOG_TAG, "WebView did not produce usable archive content: " + safeLogUrl(url) + " probe=" + value);
                if (!loadingBundledFallback && isAppShellUrl(url)) {
                    loadBundledFallback("app-readiness-timeout");
                    return;
                }

                // Reveal the bundled page's own error state instead of leaving
                // visitors trapped behind the native title cover.
                hideLoadingCover();
            }
        );
    }

    private boolean isAppShellUrl(String url) {
        if (url == null) return false;
        Uri uri = Uri.parse(url);
        String host = uri.getHost();
        String path = uri.getPath() == null ? "" : uri.getPath();
        if ("directus.nativelongisland.com".equalsIgnoreCase(host)) {
            return path.equals("/app") || path.startsWith("/app/");
        }
        return "nativelongisland.com".equalsIgnoreCase(host)
            && (path.equals("/mobile-app.html") || path.equals("/mobile-app-live.html"));
    }

    private boolean hasUsableNetwork() {
        if (qaForceOffline) return false;
        ConnectivityManager manager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network network = manager.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                && (
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    || capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                );
        }
        NetworkInfo networkInfo = manager.getActiveNetworkInfo();
        return networkInfo != null && networkInfo.isConnected();
    }

    private void registerConnectivityMonitoring() {
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null || connectivityCallbackRegistered) return;
        lastValidatedNetworkState = hasUsableNetwork();
        networkStateInitialized = true;
        connectivityCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                scheduleNetworkStateEvaluation("available");
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                scheduleNetworkStateEvaluation("capabilities-changed");
            }

            @Override
            public void onLost(Network network) {
                scheduleNetworkStateEvaluation("lost");
            }

            @Override
            public void onUnavailable() {
                scheduleNetworkStateEvaluation("unavailable");
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                connectivityManager.registerDefaultNetworkCallback(connectivityCallback);
            } else {
                NetworkRequest request = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
                connectivityManager.registerNetworkCallback(request, connectivityCallback);
            }
            connectivityCallbackRegistered = true;
        } catch (RuntimeException error) {
            connectivityCallback = null;
            Log.w(LOG_TAG, "Runtime connectivity monitoring could not be registered.", error);
        }
    }

    private void unregisterConnectivityMonitoring() {
        if (!connectivityCallbackRegistered || connectivityManager == null || connectivityCallback == null) return;
        try {
            connectivityManager.unregisterNetworkCallback(connectivityCallback);
        } catch (RuntimeException error) {
            Log.w(LOG_TAG, "Runtime connectivity monitoring was already unavailable.", error);
        } finally {
            connectivityCallbackRegistered = false;
            connectivityCallback = null;
        }
    }

    private void scheduleNetworkStateEvaluation(String reason) {
        startupHandler.postDelayed(() -> handleNetworkStateChange(reason), 250);
    }

    private void handleNetworkStateChange(String reason) {
        if (webView == null) return;
        if (nativeMapBundleQaEnabled) return;
        boolean validated = hasUsableNetwork();
        if (networkStateInitialized && validated == lastValidatedNetworkState) {
            if (validated && loadingBundledFallback && !liveRecoveryAttemptedForCurrentNetwork) {
                startupHandler.removeCallbacks(validatedNetworkRecovery);
                startupHandler.postDelayed(validatedNetworkRecovery, VALIDATED_NETWORK_STABLE_DELAY_MS);
            } else if (!validated && !loadingBundledFallback) {
                startupHandler.removeCallbacks(unusableNetworkFallback);
                startupHandler.postDelayed(unusableNetworkFallback, NETWORK_LOSS_GRACE_DELAY_MS);
            }
            return;
        }
        networkStateInitialized = true;
        lastValidatedNetworkState = validated;
        startupHandler.removeCallbacks(validatedNetworkRecovery);
        startupHandler.removeCallbacks(validatedNetworkRecoveryRetry);
        startupHandler.removeCallbacks(unusableNetworkFallback);
        Log.i(LOG_TAG, "Validated network state changed to " + validated + " (" + reason + ").");
        if (validated) {
            liveRecoveryAttemptedForCurrentNetwork = false;
            startupHandler.postDelayed(validatedNetworkRecovery, VALIDATED_NETWORK_STABLE_DELAY_MS);
        } else {
            liveRecoveryAttemptedForCurrentNetwork = false;
            startupHandler.postDelayed(unusableNetworkFallback, NETWORK_LOSS_GRACE_DELAY_MS);
        }
    }

    private void requestBundledFallbackPreservingActiveWork(String reason) {
        if (webView == null || hasUsableNetwork() || loadingBundledFallback) return;
        if (hasPendingCameraWork()) {
            startupHandler.postDelayed(unusableNetworkFallback, ACTIVE_WORK_RECHECK_DELAY_MS);
            return;
        }
        if (!appShellLoaded) {
            loadBundledFallback(reason);
            return;
        }
        captureRuntimeStateThen(activeWork -> {
            if (webView == null || hasUsableNetwork() || loadingBundledFallback) return;
            if (activeWork) {
                Log.i(LOG_TAG, "Keeping the live shell open while active user work is present offline.");
                startupHandler.removeCallbacks(unusableNetworkFallback);
                startupHandler.postDelayed(unusableNetworkFallback, ACTIVE_WORK_RECHECK_DELAY_MS);
                return;
            }
            loadBundledFallback(reason);
        });
    }

    private void captureRuntimeStateThen(Runnable continuation) {
        captureRuntimeStateThen(activeWork -> continuation.run());
    }

    private void captureRuntimeStateThen(ActiveWorkCallback callback) {
        if (hasPendingCameraWork()) {
            callback.onResult(true);
            return;
        }
        if (webView == null) {
            callback.onResult(false);
            return;
        }
        webView.evaluateJavascript(
            "(function(){try{"
                + "if(window.__nliCaptureAndroidLifecycleSnapshot)window.__nliCaptureAndroidLifecycleSnapshot();"
                + "var fields=Array.prototype.slice.call(document.querySelectorAll('input,textarea,select,[contenteditable=\"true\"]'));"
                + "var active=fields.some(function(el){"
                    + "if(el.disabled||el.readOnly||el.type==='hidden'||el.type==='button'||el.type==='submit'||el.type==='reset'||el.type==='search'||el.hasAttribute('data-mobile-search'))return false;"
                    + "if(el.type==='file')return !!(el.files&&el.files.length);"
                    + "if(el.type==='checkbox'||el.type==='radio')return el.checked!==el.defaultChecked;"
                    + "if(el.tagName==='SELECT')return Array.prototype.some.call(el.options,function(option){return option.selected!==option.defaultSelected;});"
                    + "if(el.isContentEditable)return String(el.textContent||'').trim().length>0;"
                    + "return String(el.value||'')!==String(el.defaultValue||'');"
                + "});"
                + "active=active||Array.prototype.some.call(document.querySelectorAll('[data-plant-observation]'),function(el){return !!(el._plantIdentifying||el._plantPhotoFile||el._plantOriginalPhotoFile);});"
                + "return active?'active-work':'idle';"
            + "}catch(error){return 'idle';}})();",
            value -> callback.onResult(value != null && value.contains("active-work"))
        );
    }

    private interface ActiveWorkCallback {
        void onResult(boolean activeWork);
    }

    private boolean hasPendingCameraWork() {
        return pendingPlantBridgeCameraUri != null || plantPhotoProcessing || hasPendingPlantPhotoDelivery
            || pendingCommentBridgeCameraUri != null || commentPhotoProcessing || hasPendingCommentPhotoDelivery;
    }

    private void scheduleLiveStartupFallback() {
        startupHandler.removeCallbacks(startupFallback);
        if (runtimePermissionPromptActive) return;
        startupHandler.postDelayed(startupFallback, LIVE_STARTUP_FALLBACK_DELAY_MS);
    }

    private String androidApkStartupScript() {
        if (nativeMapBundleQaEnabled) {
            return "<script>(function(){"
                + "window.NLI_APK_SNAPSHOT_MODE=true;"
                + "window.NLI_APK_OFFLINE_TEXT_MODE=false;"
                + "window.NLI_APK_FALLBACK_REASON='native-map-bundle-qa';"
                + "window.NLI_DISABLE_DIRECTUS_RUNTIME=false;"
                + "})();</script>";
        }
        String script = "(function(){"
            + "if(window.__nliAndroidGeoGateInstalled)return;"
            + "window.__nliAndroidGeoGateInstalled=true;"
            + "window.NLI_APK_SNAPSHOT_MODE=true;"
            + "window.NLI_APK_OFFLINE_TEXT_MODE=true;"
            + "window.NLI_APK_FALLBACK_REASON='bundled';"
            + "window.NLI_DISABLE_DIRECTUS_RUNTIME=true;"
            + "window.NLI_DIRECTUS_PAUSED_MESSAGE='Account and community updates are unavailable while the app is offline.';"
            + "if(!window.__nliAndroidDirectusPauseInstalled&&window.fetch){"
                + "window.__nliAndroidDirectusPauseInstalled=true;"
                + "var originalFetch=window.fetch.bind(window);"
                + "window.fetch=function(input,init){"
                    + "var url='';"
                    + "try{url=String((input&&input.url)||input||'');}catch(error){url='';}"
                    + "if(url.indexOf('directus.nativelongisland.com')!==-1){"
                        + "return Promise.reject(new Error(window.NLI_DIRECTUS_PAUSED_MESSAGE));"
                    + "}"
                    + "return originalFetch(input,init);"
                + "};"
            + "}"
            + "window.__nliAllowGeoUntil=Date.now()+30000;"
            + "function allowGeo(){window.__nliAllowGeoUntil=Date.now()+30000;}"
            + "document.addEventListener('click',function(event){"
                + "var target=event.target&&event.target.closest&&event.target.closest('#locate,#mobile-map-locate,#suggest-use-location,[data-allow-geolocation]');"
                + "if(target)allowGeo();"
            + "},true);"
            + "if(!navigator.geolocation)return;"
            + "var originalGet=navigator.geolocation.getCurrentPosition.bind(navigator.geolocation);"
            + "var originalWatch=navigator.geolocation.watchPosition.bind(navigator.geolocation);"
            + "function blocked(error){setTimeout(function(){if(error)error({code:1,message:'Location is available from the Near me button.'});},0);}"
            + "navigator.geolocation.getCurrentPosition=function(success,error,options){"
                + "var alreadyGranted=window.AndroidApp&&window.AndroidApp.hasLocationPermission&&window.AndroidApp.hasLocationPermission();"
                + "if(!alreadyGranted&&Date.now()>window.__nliAllowGeoUntil)return blocked(error);"
                + "return originalGet(success,error,options);"
            + "};"
            + "navigator.geolocation.watchPosition=function(success,error,options){"
                + "var alreadyGranted=window.AndroidApp&&window.AndroidApp.hasLocationPermission&&window.AndroidApp.hasLocationPermission();"
                + "if(!alreadyGranted&&Date.now()>window.__nliAllowGeoUntil){blocked(error);return 0;}"
                + "return originalWatch(success,error,options);"
            + "};"
        + "})();";
        return "<script>" + script + "</script>";
    }

    private boolean handleWebViewTap(MotionEvent event) {
        if (webView == null || event == null) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            webTouchStartX = event.getX();
            webTouchStartY = event.getY();
            webTouchStartedAt = System.currentTimeMillis();
            webTouchStartedOnOverlay = false;
            webTouchStartedOnLocationControl = false;
            cacheAndroidTouchProbe(event, "down");
            return false;
        }
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return false;
        float dx = event.getX() - webTouchStartX;
        float dy = event.getY() - webTouchStartY;
        long touchDuration = System.currentTimeMillis() - webTouchStartedAt;
        boolean startedOnLocationControl = webTouchStartedOnLocationControl;
        webTouchStartedOnLocationControl = false;
        if ((dx * dx + dy * dy) > 144f) return false;
        if (startedOnLocationControl && touchDuration >= 600L) {
            webTouchStartedOnOverlay = false;
            webView.evaluateJavascript(
                "window.onAndroidLocationControlLongPress&&window.onAndroidLocationControlLongPress()",
                value -> Log.d(LOG_TAG, "Location long-press bridge result: " + value)
            );
            return true;
        }
        if (touchDuration > 700) return false;
        final float tapX = event.getX();
        final float tapY = event.getY();
        final int viewWidth = webView.getWidth();
        final int viewHeight = webView.getHeight();
        String script = "(function(){try{"
            + "if(window.onAndroidTouchProbe&&window.onAndroidTouchProbe('up',"
            + tapX + "," + tapY + "," + viewWidth + "," + viewHeight
            + ")==='overlay')return 'ui-overlay-tap';"
            + "if(!window.onAndroidMapTap)return 'missing-map-tap-bridge';"
            + "return String(window.onAndroidMapTap("
            + tapX + ","
            + tapY + ","
            + viewWidth + ","
            + viewHeight
            + "));"
            + "}catch(error){return 'map-tap-error:'+(error&&error.message?error.message:String(error));}})()";
        Log.d(LOG_TAG, "Scheduling WebView tap for map bridge: x=" + tapX + " y=" + tapY);
        webView.postDelayed(() -> {
            if (webView == null) return;
            if (webTouchStartedOnOverlay) {
                webTouchStartedOnOverlay = false;
                Log.d(LOG_TAG, "Skipping map bridge because the touch began on a WebView control.");
                return;
            }
            Log.d(LOG_TAG, "Forwarding WebView tap to map bridge: x=" + tapX + " y=" + tapY);
            webView.evaluateJavascript(script, value -> Log.d(LOG_TAG, "Map bridge result: " + value));
        }, MAP_TAP_BRIDGE_DELAY_MS);
        return false;
    }

    private String mimeTypeForAsset(String assetName) {
        String extension = MimeTypeMap.getFileExtensionFromUrl(assetName);
        String mimeType = extension == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase(Locale.ROOT));
        if (mimeType != null && !mimeType.isEmpty()) return mimeType;
        if (assetName.endsWith(".js")) return "application/javascript";
        if (assetName.endsWith(".css")) return "text/css";
        if (assetName.endsWith(".svg")) return "image/svg+xml";
        if (assetName.endsWith(".webp")) return "image/webp";
        if (assetName.endsWith(".png")) return "image/png";
        if (assetName.endsWith(".jpg") || assetName.endsWith(".jpeg")) return "image/jpeg";
        if (assetName.endsWith(".json") || assetName.endsWith(".geojson")) return "application/json";
        return "application/octet-stream";
    }

    private void cacheAndroidTouchProbe(MotionEvent event, String phase) {
        if (webView == null || event == null) return;
        String script = "(function(){try{"
            + "if(!window.onAndroidTouchProbe)return 'missing-touch-probe-bridge';"
            + "return String(window.onAndroidTouchProbe('" + phase + "',"
            + event.getX() + ","
            + event.getY() + ","
            + webView.getWidth() + ","
            + webView.getHeight()
            + "));"
            + "}catch(error){return 'touch-probe-error:'+(error&&error.message?error.message:String(error));}})()";
        webView.evaluateJavascript(script, value -> {
            Log.d(LOG_TAG, "Touch probe bridge result: " + value);
            if ("down".equals(phase)) {
                webTouchStartedOnLocationControl = value != null && value.contains("location-control");
                webTouchStartedOnOverlay = value != null &&
                    (value.contains("overlay") || value.contains("promo") || value.contains("search-result") || value.contains("location-control"));
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        // The staged native map sits behind the transparent WebView. Route and
        // consume its gesture before the legacy WebView map-tap bridge sees it;
        // otherwise one physical tap both moves the native camera and opens a
        // stale JavaScript-map feature underneath.
        if (nativeMapController != null && nativeMapController.routeTouchEvent(event)) return true;
        int action = event == null ? MotionEvent.ACTION_CANCEL : event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
            if (handleWebViewTap(event)) return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean wantsImageCapture(WebChromeClient.FileChooserParams params) {
        if (params == null || !params.isCaptureEnabled()) return false;
        String[] acceptTypes = params.getAcceptTypes();
        if (acceptTypes == null || acceptTypes.length == 0) return true;
        for (String type : acceptTypes) {
            if (type == null || type.trim().isEmpty() || type.toLowerCase(Locale.ROOT).startsWith("image/")) return true;
        }
        return false;
    }

    private boolean launchFileChooserIntent(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params) {
        Intent intent;
        try {
            intent = params == null ? imagePickerIntent() : params.createIntent();
        } catch (Exception error) {
            intent = imagePickerIntent();
        }

        try {
            startActivityForResult(intent, FILE_CHOOSER_REQUEST);
            return true;
        } catch (ActivityNotFoundException error) {
            return launchImagePickerFallback(callback);
        }
    }

    private boolean launchImageCaptureOrPicker(ValueCallback<Uri[]> callback) {
        pendingCameraCaptureUri = null;
        try {
            pendingCameraCaptureUri = CaptureFileProvider.createWebCaptureUri(this);
            if (pendingCameraCaptureUri == null) return launchImagePickerFallback(callback);

            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCameraCaptureUri);
            intent.setClipData(ClipData.newRawUri("web-photo", pendingCameraCaptureUri));
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                for (android.content.pm.ResolveInfo activity : getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
                    grantUriPermission(activity.activityInfo.packageName, pendingCameraCaptureUri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }

            startActivityForResult(intent, FILE_CHOOSER_REQUEST);
            return true;
        } catch (Exception error) {
            if (pendingCameraCaptureUri != null) {
                getContentResolver().delete(pendingCameraCaptureUri, null, null);
                pendingCameraCaptureUri = null;
            }
            return launchImagePickerFallback(callback);
        }
    }

    private boolean launchImagePickerFallback(ValueCallback<Uri[]> callback) {
        try {
            startActivityForResult(imagePickerIntent(), FILE_CHOOSER_REQUEST);
            return true;
        } catch (ActivityNotFoundException error) {
            pendingFileChooserCallback = null;
            pendingCameraCaptureUri = null;
            callback.onReceiveValue(null);
            return false;
        }
    }

    private Intent imagePickerIntent() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        return intent;
    }

    Uri saveStoryVideo(byte[] bytes, String filename, String mimeType) throws Exception {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, filename);
        values.put(MediaStore.Video.Media.MIME_TYPE, mimeType);
        values.put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000);
        values.put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/On This Site");
            values.put(MediaStore.Video.Media.IS_PENDING, 1);
        }

        Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new Exception("Could not create local video file.");
        try (OutputStream output = getContentResolver().openOutputStream(uri)) {
            if (output == null) throw new Exception("Could not write local video file.");
            output.write(bytes);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Video.Media.IS_PENDING, 0);
            getContentResolver().update(uri, ready, null, null);
        }
        return uri;
    }

    String safeStoryFilename(String filename) {
        String value = filename == null ? "" : filename.replaceAll("[^A-Za-z0-9._-]+", "-");
        if (value.length() < 5) value = "on-this-site-ar-story.webm";
        if (!value.toLowerCase(Locale.ROOT).endsWith(".webm")) value = value + ".webm";
        return value;
    }

    String safeMimeType(String mimeType) {
        if (mimeType != null && mimeType.startsWith("video/")) return mimeType;
        return "video/webm";
    }

    void notifyStorySaved(boolean ok, String message, String uri) {
        if (webView == null) return;
        String safeMessage = jsString(message == null ? "" : message);
        String safeUri = jsString(uri == null ? "" : uri);
        webView.evaluateJavascript(
            "window.onAndroidStorySaved && window.onAndroidStorySaved(" + ok + "," + safeMessage + "," + safeUri + ")",
            null
        );
    }

    String jsString(String value) {
        return "\"" + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r") + "\"";
    }

    private String freshAppUrl() {
        return APP_BASE_URL
            + "?app-version=" + APP_VERSION
            + "&apk-version=" + Uri.encode(packageVersionName())
            + "&apk-code=" + packageVersionCode()
            + "&refresh=" + System.currentTimeMillis();
    }

    void refreshApp() {
        if (webView == null) return;
        showLoadingCover("Loading On This Site");
        lastRefreshAt = System.currentTimeMillis();
        appShellLoaded = false;
        loadingBundledFallback = false;
        if (nativeMapController != null) nativeMapController.useLivePlaces();
        appReadinessProbeActive = false;
        appReadinessProbeUrl = null;
        appReadinessProbeAttempts = 0;
        startupHandler.removeCallbacks(startupFallback);
        startupHandler.removeCallbacks(validatedNetworkRecovery);
        startupHandler.removeCallbacks(validatedNetworkRecoveryRetry);
        startupHandler.removeCallbacks(unusableNetworkFallback);
        startupHandler.removeCallbacks(revealBundledFallback);
        startupHandler.removeCallbacks(offlineRenderDeadline);
        if (!hasUsableNetwork()) {
            loadBundledFallback("offline-at-launch");
            return;
        }
        String url = freshAppUrl();
        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-cache");
        webView.loadUrl(url, headers);
        scheduleLiveStartupFallback();
    }

    private boolean shouldIgnoreLifecycleMainFrameReload(String reason) {
        if (!appShellLoaded) return false;
        String currentUrl = webView == null ? "" : webView.getUrl();
        if (currentUrl == null || currentUrl.isEmpty() || "about:blank".equals(currentUrl)) return false;
        Log.w(LOG_TAG, "Ignoring non-explicit main-frame reload after app shell loaded: " + reason);
        return true;
    }

    private void loadBundledFallback(String reason) {
        if (webView == null || loadingBundledFallback) return;
        boolean retryValidatedNetwork = liveRecoveryAttemptedForCurrentNetwork && hasUsableNetwork();
        startupHandler.removeCallbacks(startupFallback);
        startupHandler.removeCallbacks(validatedNetworkRecovery);
        startupHandler.removeCallbacks(validatedNetworkRecoveryRetry);
        startupHandler.removeCallbacks(unusableNetworkFallback);
        startupHandler.removeCallbacks(revealBundledFallback);
        loadingBundledFallback = true;
        appShellLoaded = false;
        appReadinessProbeActive = false;
        appReadinessProbeUrl = null;
        appReadinessProbeAttempts = 0;
        offlineRenderProbeAttempts = 0;
        offlineGraceUsed = false;
        startupHandler.removeCallbacks(offlineRenderDeadline);
        if (nativeMapController != null) {
            nativeMapController.beginStartupVisualTracking();
            nativeMapController.useBundledPlaces();
        }
        showLoadingCover("Opening saved map...");
        Log.w(LOG_TAG, "Loading bundled mobile archive fallback: " + reason);
        webView.stopLoading();
        // Navigate to a real app-origin URL and serve it from packaged assets
        // in shouldInterceptRequest(). This commits more reliably than
        // loadDataWithBaseURL() on older Android System WebView versions.
        // Keep the same mobile shell and native-map layout when connectivity
        // drops. androidApkStartupScript() switches this bundled copy into its
        // read-only snapshot mode and blocks Directus writes; the separate
        // legacy offline page cannot host the native map or the normal panels.
        String bundledUrl = OFFLINE_BASE_URL + "mobile-app-live.html?"
            + (nativeMapBundleQaEnabled ? "native-map-bundle-qa=" : "apk-offline=")
            + System.currentTimeMillis();
        webView.loadUrl(bundledUrl);
        startupHandler.postDelayed(revealBundledFallback, OFFLINE_COVER_REVEAL_DELAY_MS);
        startupHandler.postDelayed(offlineRenderDeadline, OFFLINE_RENDER_DEADLINE_MS);
        if (retryValidatedNetwork) {
            Log.i(LOG_TAG, "Live recovery returned to fallback; scheduling a bounded retry.");
            startupHandler.postDelayed(validatedNetworkRecoveryRetry, LIVE_RECOVERY_RETRY_DELAY_MS);
        }
    }

    void suppressResumeRefreshAfterPermissionPrompt() {
        Log.d(LOG_TAG, "Permission prompt resume will not reload the app shell.");
    }

    void beginRuntimePermissionPrompt() {
        runtimePermissionPromptActive = true;
        startupHandler.removeCallbacks(startupFallback);
        suppressResumeRefreshAfterPermissionPrompt();
        Log.d(LOG_TAG, "Runtime permission prompt paused startup fallback timers.");
    }

    /** For StepCounter, after the person has pressed "Start the walk". */
    void requestStepPermission() {
        if (runtimePermissionPromptActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
        beginRuntimePermissionPrompt();
        requestPermissions(new String[] { Manifest.permission.ACTIVITY_RECOGNITION }, STEPS_REQUEST);
    }

    /** For StepCounter, after the person has pressed "Add my watch's steps": Health Connect's own question. */
    void requestHealthPermission() {
        if (runtimePermissionPromptActive || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return;
        beginRuntimePermissionPrompt();
        requestPermissions(StepReader.healthPermissions(this), HEALTH_REQUEST);
    }

    /** For StepCounter: Android's own list of apps that can share steps, a watch's app among them. */
    void connectHealthApps(Intent screen) {
        try {
            startActivityForResult(screen, HEALTH_APPS_REQUEST);
        } catch (RuntimeException closed) {
            StepReader.openHealthConnect(this);
        }
    }

    void tellPage(String script) {
        if (webView == null) return;
        webView.post(() -> webView.evaluateJavascript(script, null));
    }

    private void finishRuntimePermissionPrompt() {
        boolean wasActive = runtimePermissionPromptActive;
        runtimePermissionPromptActive = false;
        if (!wasActive || webView == null || appShellLoaded || loadingBundledFallback) return;
        Log.d(LOG_TAG, "Runtime permission prompt resolved; restarting app readiness checks.");
        validateLoadedAppShell(webView.getUrl());
        scheduleLiveStartupFallback();
    }

    String packageVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception error) {
            return "0.0.0";
        }
    }

    long packageVersionCode() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
            }
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception error) {
            return 0;
        }
    }

    boolean isPlayBillingReady() {
        return billingManager != null && billingManager.isReady();
    }

    boolean isGooglePlayInstall() {
        try {
            String installer;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                installer = getPackageManager().getInstallSourceInfo(getPackageName()).getInstallingPackageName();
            } else {
                installer = getPackageManager().getInstallerPackageName(getPackageName());
            }
            return "com.android.vending".equals(installer);
        } catch (Exception ignored) {
            return false;
        }
    }

    void queryPlayProducts(String productType, String productIdsJson) {
        if (billingManager != null) billingManager.queryProducts(productType, productIdsJson);
    }

    void purchasePlayProduct(String productId, String productType, String obfuscatedAccountId) {
        if (billingManager != null) billingManager.launchPurchase(productId, productType, obfuscatedAccountId);
    }

    void restorePlayPurchases() {
        if (billingManager != null) billingManager.restorePurchases();
    }

    void completePlayPurchase(String purchaseToken, String productType, boolean consume) {
        if (billingManager != null) billingManager.completeVerifiedPurchase(purchaseToken, productType, consume);
    }

    void dispatchPlayBillingEvent(JSONObject event) {
        if (webView == null || event == null) return;
        String json = event.toString();
        webView.post(() -> webView.evaluateJavascript(
            "window.onAndroidPlayBillingEvent&&window.onAndroidPlayBillingEvent(" + json + ")",
            null
        ));
    }

    @Override
    protected void onStart() {
        super.onStart();
        shown = true;
        if (nativeMapController != null) nativeMapController.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        inFront = true;
        if (nativeMapController != null) nativeMapController.onResume();
        if (webView != null) {
            webView.onResume();
            webView.post(webView::requestApplyInsets);
            syncTabletLandscapeClass(webView);
            settleNativeMapViewport();
            scheduleNetworkStateEvaluation("resume");
            ArActivity.Join join = ArActivity.takePendingJoin();
            if (join != null) openArJoin(join);
            for (String said; (said = wampumSaid.poll()) != null; ) tellWampum(said, 30);
        }
        if (billingManager != null) billingManager.restorePurchases();
    }

    /**
     * Back from AR's "Visitor experiences": the place's Community Notes, ready for a
     * note, with the AR photo (at most 1600 px, as a JPEG data URL) attached.
     */
    private void openArJoin(ArActivity.Join join) {
        if (join.video != null) {
            openArStoryVideo(join);
            return;
        }
        new Thread(() -> {
            String photo = join.photo == null ? null : arJoinPhoto(join.photo);
            JSONObject args = new JSONObject();
            try {
                if (join.story) {
                    // A map story: the page's story form opens with the photo, placed where it was taken.
                    if (photo == null) return;
                    args.put("photo", photo);
                    if (Double.isFinite(join.latitude) && Double.isFinite(join.longitude)) {
                        args.put("latitude", join.latitude);
                        args.put("longitude", join.longitude);
                    }
                } else {
                    args.put("slug", join.slug);
                    if (photo != null) args.put("photo", photo);
                }
            } catch (org.json.JSONException error) {
                return;
            }
            String script = join.story
                ? "window.NLI_AR_STORY ? window.NLI_AR_STORY(" + args + ") : false"
                : "window.NLI_AR_JOIN ? window.NLI_AR_JOIN(" + args + ") : false";
            webView.postDelayed(() -> webView.evaluateJavascript(script, value -> {
                Log.d(LOG_TAG, (join.story ? "AR story: " : "AR join: ") + value);
                if (join.story && !"true".equals(value)) {
                    android.widget.Toast.makeText(this, "Your photo is in Photos. Add it to the map with the map's + button.", android.widget.Toast.LENGTH_LONG).show();
                }
            }), 300);
        }, "ar-join").start();
    }

    // An AR story video on its way to the page's story form: the page fetches it once from an
    // address only this app answers (shouldInterceptRequest), so the video never goes through
    // JavaScript as text. A new story replaces the last.
    private static final String AR_STORY_VIDEO_PATH = "/app/ar-story-video/";
    private volatile String arStoryVideoToken;
    private volatile Uri arStoryVideoUri;

    /** Back from AR's "Add to the map as a story" with a story video: the page's story form opens with it. */
    private void openArStoryVideo(ArActivity.Join join) {
        String token = UUID.randomUUID().toString().replace("-", "");
        arStoryVideoUri = join.video;
        arStoryVideoToken = token;
        JSONObject args = new JSONObject();
        try {
            JSONObject video = new JSONObject();
            video.put("url", "https://directus.nativelongisland.com" + AR_STORY_VIDEO_PATH + token + ".mp4");
            if (join.poster != null) video.put("poster", "data:image/jpeg;base64," + Base64.encodeToString(join.poster, Base64.NO_WRAP));
            video.put("mime", "video/mp4");
            video.put("filename", join.filename);
            video.put("durationMs", join.durationMs);
            video.put("caption", join.caption);
            video.put("slug", join.slug);
            args.put("video", video);
            if (Double.isFinite(join.latitude) && Double.isFinite(join.longitude)) {
                args.put("latitude", join.latitude);
                args.put("longitude", join.longitude);
            }
        } catch (org.json.JSONException error) {
            return;
        }
        String script = "window.NLI_AR_STORY && window.NLI_AR_STORY.video ? window.NLI_AR_STORY(" + args + ") : false";
        webView.postDelayed(() -> webView.evaluateJavascript(script, value -> {
            Log.d(LOG_TAG, "AR story video: " + value);
            if (!"true".equals(value)) {
                android.widget.Toast.makeText(this, "Your story video is in Photos, in the On This Site album.", android.widget.Toast.LENGTH_LONG).show();
            }
        }), 300);
    }

    /** The AR story video the page asked for, once its address matches the one just handed over. */
    private WebResourceResponse arStoryVideoResponse(Uri uri) {
        String token = arStoryVideoToken;
        Uri video = arStoryVideoUri;
        if (uri == null || token == null || video == null) return null;
        if (!"directus.nativelongisland.com".equalsIgnoreCase(uri.getHost())) return null;
        if (!(AR_STORY_VIDEO_PATH + token + ".mp4").equals(uri.getPath())) return null;
        try {
            InputStream stream = getContentResolver().openInputStream(video);
            if (stream == null) return null;
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-store");
            WebResourceResponse response = new WebResourceResponse("video/mp4", null, 200, "OK", headers, stream);
            return response;
        } catch (Exception error) {
            Log.w(LOG_TAG, "AR story video not opened: " + error.getMessage());
            return null;
        }
    }

    private String arJoinPhoto(Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= 1600) options.inSampleSize *= 2;
            Bitmap bitmap;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            if (bitmap == null) return null;
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
            return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception error) {
            Log.w(LOG_TAG, "AR photo not attached: " + error.getMessage());
            return null;
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (webView != null) {
            webView.post(webView::requestApplyInsets);
            syncTabletLandscapeClass(webView);
            settleNativeMapViewport();
        }
    }

    private void syncTabletLandscapeClass(WebView view) {
        if (view == null) return;
        view.post(() -> {
            Configuration config = getResources().getConfiguration();
            boolean tabletLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
                && config.screenWidthDp >= 600;
            view.loadUrl(
                "javascript:(function(){var enabled=" + tabletLandscape
                    + ";var root=document.documentElement;if(root){root.dataset.nativeTabletLandscape=enabled?'true':'false';"
                    + "root.classList.toggle('tablet-landscape',enabled);}"
                    + "var body=document.body;if(body){body.dataset.nativeTabletLandscape=enabled?'true':'false';"
                    + "body.classList.toggle('tablet-landscape',enabled);}"
                    + "requestAnimationFrame(function(){if(window.__nliSyncNativeMapViewport)window.__nliSyncNativeMapViewport();"
                    + "requestAnimationFrame(function(){if(window.__nliSyncNativeMapViewport)window.__nliSyncNativeMapViewport();});});})()"
            );
        });
    }

    @Override
    protected void onPause() {
        inFront = false;
        if (nativeMapController != null) nativeMapController.onPause();
        if (webView != null) {
            webView.evaluateJavascript(
                "(function(){try{if(window.__nliCaptureAndroidLifecycleSnapshot){window.__nliCaptureAndroidLifecycleSnapshot();return true;}return false;}catch(error){return false;}})();",
                value -> Log.d(LOG_TAG, "Android lifecycle snapshot saved before pause: " + value)
            );
            // A recording goes on behind the screen (ListenService); a film while it is still to be seen (the small window).
            if (!ListenService.isListening() && !filmPlaying) webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (nativeMapController != null) nativeMapController.onStop();
        // Out of sight altogether (the screen off, the small window closed): YouTube allows no film to play on there.
        if (filmPlaying && webView != null) {
            tellPlayer("pause", 0);
            webView.postDelayed(() -> { if (!shown && webView != null) webView.onPause(); }, 400);
        }
        shown = false;
        super.onStop();
    }

    // ---- Listening (shared-listen.js on the website): a recording goes on with the screen off, a film in Android's small
    // window over the phone's other apps (Jeremy, 2026-12-22: "play in the background like a podcast or music player").

    // The web shell may be ready before its bridge token. Mirror the Menu
    // preference in this install only, without changing device volume.
    static boolean appSoundEnabled(android.content.Context context) {
        return context.getSharedPreferences("app_sound", MODE_PRIVATE).getBoolean("enabled", false);
    }

    void setAppSound(boolean enabled) {
        if (appSoundEnabled(this) == enabled) return;
        getSharedPreferences("app_sound", MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply();
    }

    /** A film (a player that has to be seen) plays on the page. */
    private boolean filmPlaying;
    private boolean shown;

    /** The page's {kind: sound | film | "", playing, title, by, at, long, box: [left, top, width, height]}. */
    void setListening(String stateJson) {
        try {
            JSONObject state = new JSONObject(stateJson);
            String kind = state.optString("kind");
            boolean playing = state.optBoolean("playing");
            filmPlaying = playing && "film".equals(kind);
            if ("sound".equals(kind)) {
                ListenService.tell(this, state.optString("title"), state.optString("by"), playing, state.optDouble("at", 0), state.optDouble("long", 0));
            } else {
                ListenService.still(this);
            }
            offerSmallWindow(state.optJSONArray("box"));
        } catch (org.json.JSONException error) {
            Log.w(LOG_TAG, "What the page plays could not be read: " + error);
        }
    }

    /** Android 8 and later; whoever asks also checks the version, where the release check can see it. */
    private boolean canShrink() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.O)
    private android.app.PictureInPictureParams smallWindow(org.json.JSONArray box) {
        android.app.PictureInPictureParams.Builder params = new android.app.PictureInPictureParams.Builder()
            .setAspectRatio(new android.util.Rational(16, 9));
        if (box != null && box.length() == 4 && webView != null) {
            int[] corner = new int[2];
            webView.getLocationInWindow(corner);
            int left = corner[0] + box.optInt(0), top = corner[1] + box.optInt(1);
            params.setSourceRectHint(new android.graphics.Rect(left, top, left + box.optInt(2), top + box.optInt(3)));
        }
        if (Build.VERSION.SDK_INT >= 31) params.setAutoEnterEnabled(filmPlaying).setSeamlessResizeEnabled(true);
        return params.build();
    }

    private void offerSmallWindow(org.json.JSONArray box) {
        if (Build.VERSION.SDK_INT < 26 || !canShrink()) return;
        try {
            setPictureInPictureParams(smallWindow(box));
        } catch (RuntimeException error) {
            Log.d(LOG_TAG, "No small window here: " + error);
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        // Android 12 and later do this by themselves (setAutoEnterEnabled), also for the gesture that leads home.
        if (Build.VERSION.SDK_INT < 26 || Build.VERSION.SDK_INT >= 31 || !filmPlaying || !canShrink()) return;
        try {
            enterPictureInPictureMode(smallWindow(null));
        } catch (RuntimeException error) {
            Log.d(LOG_TAG, "No small window here: " + error);
        }
    }

    @Override
    @android.annotation.TargetApi(Build.VERSION_CODES.O)
    public void onPictureInPictureModeChanged(boolean small, Configuration newConfig) {
        super.onPictureInPictureModeChanged(small, newConfig);
        // The page shows the film alone while the window is small.
        tellPlayer("small", small ? 1 : 0);
    }

    /** A button pressed outside the page: play, pause, stop, seek (to a second), skip (by seconds), small. */
    static boolean tellPlayer(String what, double value) {
        MainActivity activity = current.get();
        if (activity == null || activity.webView == null || activity.isDestroyed()) return false;
        activity.runOnUiThread(() -> {
            if (activity.webView == null) return;
            // Paused in the app, left, and begun again from the lock screen: the page was put to rest meanwhile.
            if ("play".equals(what)) activity.webView.onResume();
            activity.webView.evaluateJavascript(
                "window.onAndroidListen&&window.onAndroidListen(" + activity.jsString(what) + "," + value + ")", null);
        });
        return true;
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (nativeMapController != null) nativeMapController.onLowMemory();
    }

    // Google Play's memory requirement (2027-02-15): keep the app's memory and pictures under
    // its limits by letting go of what can be rebuilt. Once the app is out of sight (or memory
    // runs low), AR's kept 3D models go; once Android lists the app as cached, the map's tile
    // memory too (MapLibre reads its tiles back from its disk cache on return).
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) ArActivity.releaseSharedMemory();
        if (level >= TRIM_MEMORY_BACKGROUND && nativeMapController != null) nativeMapController.onLowMemory();
    }

    @Override
    protected void onDestroy() {
        ListenService.still(this);
        hideFullScreenVideo();
        unregisterConnectivityMonitoring();
        stopLoadingOutlineReveal();
        startupHandler.removeCallbacksAndMessages(null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backInvokedCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backInvokedCallback);
            backInvokedCallback = null;
        }
        if (exitConfirmationDialog != null) exitConfirmationDialog.dismiss();
        exitConfirmationDialog = null;
        if (billingManager != null) billingManager.close();
        if (nativeMapController != null) nativeMapController.onDestroy();
        nativeMapController = null;
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        takeSignInResult(intent);
        takeOnThisDateOpen(intent);
        takeWidgetOpen(intent);
    }

    /** A press on the widget: the page opens what it was on, by the same way as a story of the day. */
    private void takeWidgetOpen(Intent intent) {
        if (intent == null || !StepsWidget.ACTION_OPEN.equals(intent.getAction())) return;
        String what = intent.getStringExtra(StepsWidget.EXTRA_OPEN);
        intent.setAction(Intent.ACTION_MAIN);
        intent.removeExtra(StepsWidget.EXTRA_OPEN);
        try {
            pendingOnThisDate = new JSONObject().put("widget", what == null ? "walk" : what).toString();
        } catch (org.json.JSONException error) {
            return;
        }
        onThisDateDeliveryAttempts = 0;
        deliverOnThisDate();
    }

    /** A tapped On This Date notification: the page opens its story (window.NLI_OPEN_ON_THIS_DATE). */
    private void takeOnThisDateOpen(Intent intent) {
        if (intent == null || !OnThisDateReminder.ACTION_FIRE.equals(intent.getAction())) return;
        String url = intent.getStringExtra(OnThisDateReminder.EXTRA_URL);
        String moment = intent.getStringExtra(OnThisDateReminder.EXTRA_MOMENT);
        // Taken once: a rotation or restart doesn't open it again.
        intent.setAction(Intent.ACTION_MAIN);
        intent.removeExtra(OnThisDateReminder.EXTRA_URL);
        intent.removeExtra(OnThisDateReminder.EXTRA_MOMENT);
        try {
            pendingOnThisDate = new JSONObject()
                .put("url", url == null ? "" : url)
                .put("moment", moment == null ? "" : moment)
                .toString();
        } catch (org.json.JSONException error) {
            return;
        }
        onThisDateDeliveryAttempts = 0;
        deliverOnThisDate();
    }

    private void deliverOnThisDate() {
        startupHandler.removeCallbacks(retryOnThisDateDelivery);
        if (pendingOnThisDate == null || webView == null || isDestroyed() || !appShellLoaded) return;
        String pageUrl = webView.getUrl();
        if (pageUrl == null || !isTrustedAppOrigin(Uri.parse(pageUrl))) return;
        final String story = pendingOnThisDate;
        webView.evaluateJavascript(
            "(function(){return typeof window.NLI_OPEN_ON_THIS_DATE==='function'"
                + "?String(window.NLI_OPEN_ON_THIS_DATE(" + story + ")):'waiting';})()",
            value -> {
                if (value != null && value.contains("true")) {
                    if (story.equals(pendingOnThisDate)) pendingOnThisDate = null;
                    return;
                }
                // The places and moments can arrive a moment after the shell; an older page never takes it.
                if (++onThisDateDeliveryAttempts < 30) startupHandler.postDelayed(retryOnThisDateDelivery, 1000);
                else if (story.equals(pendingOnThisDate)) pendingOnThisDate = null;
            });
    }

    /**
     * The account card's On This Date setting (on by default for the administrator, off for others; signed out, off).
     * Returns "on", "off", "asking" (Android's notification prompt is opening) or "blocked" (notifications are off
     * for the app in Android's settings).
     */
    String setOnThisDateNotifications(boolean enabled) {
        OnThisDateReminder.setEnabled(this, enabled);
        if (!enabled) return "off";
        return notificationStatus(true);
    }

    /**
     * Whether the app may notify: "on", "asking" (Android's prompt is opening; only when ask is true) or "blocked".
     * The account card's switches call it when turned on.
     */
    String notificationStatus(boolean ask) {
        if (!hasNotificationPermission()) {
            if (ask && Build.VERSION.SDK_INT >= 33 && !notificationPermissionPromptedForSession) {
                runOnUiThread(this::requestNotificationPermissionOnce);
                return "asking";
            }
            return "blocked";
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 24 && manager != null && !manager.areNotificationsEnabled()) return "blocked";
        return "on";
    }

    /**
     * The page's nearby site notification (the account card's switch; the page decides when, at most once a day):
     * "<Site> is nearby", the distance and the site's summary, with its picture, and a tap opens the site's page
     * (the On This Date tap's path, window.NLI_OPEN_ON_THIS_DATE). False when the app may not notify; the page then
     * falls back to its plain notice. The picture is fetched off the main thread and the notice posted after it.
     */
    boolean showSiteNotification(String title, String body, String url, String image) {
        if (!"on".equals(notificationStatus(false))) return false;
        String safeUrl = url != null && url.startsWith("https://nativelongisland.com/") ? url : "";
        String safeTitle = title == null || title.trim().isEmpty() ? "On This Site nearby" : title.trim();
        String safeBody = body == null ? "" : body.trim();
        Context app = getApplicationContext();
        new Thread(() -> {
            Intent open = new Intent(app, MainActivity.class)
                .setAction(OnThisDateReminder.ACTION_FIRE)
                .putExtra(OnThisDateReminder.EXTRA_URL, safeUrl)
                .putExtra(OnThisDateReminder.EXTRA_MOMENT, "")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent tap = PendingIntent.getActivity(
                app, 1002, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(app, NEARBY_NOTIFICATION_CHANNEL_ID)
                : new Notification.Builder(app);
            builder.setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(safeTitle)
                .setContentText(safeBody)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                // Like the On This Date notice (Jeremy, 2026-12-10): the picture once, as the top-right
                // thumbnail, and the whole text.
                .setStyle(new Notification.BigTextStyle().setBigContentTitle(safeTitle).bigText(safeBody));
            Bitmap picture = OnThisDateReminder.thumbnail(OnThisDateReminder.image(image));
            if (picture != null) builder.setLargeIcon(picture);
            NotificationManager manager = app.getSystemService(NotificationManager.class);
            if (manager != null) manager.notify(1001, builder.build());
        }, "nearby-site-notice").start();
        return true;
    }

    private void requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < 33 || hasNotificationPermission() || isFinishing() || isDestroyed()) return;
        if (notificationPermissionPromptedForSession || notificationPermissionRequestInFlight || runtimePermissionPromptActive) return;
        notificationPermissionPromptedForSession = true;
        notificationPermissionRequestInFlight = true;
        beginRuntimePermissionPrompt();
        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, NOTIFICATION_REQUEST);
    }

    /** Only pages of the site go out with the app's share list. */
    void shareLink(String words, String url) {
        if (url == null || !"nativelongisland.com".equalsIgnoreCase(Uri.parse(url).getHost()) || !isTrustedAppOrigin(Uri.parse(url))) return;
        String title = words == null ? "" : words.trim();
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, title);
        send.putExtra(Intent.EXTRA_TEXT, title.isEmpty() ? url : title + "\n" + url);
        startActivity(Intent.createChooser(send, "Share On This Site"));
    }

    /** Opens the browser to sign in with Google or Facebook; see sso-app-return.html. */
    void openSignIn(String provider) {
        if (!"google".equals(provider) && !"facebook".equals(provider)) return;
        byte[] random = new byte[24];
        new java.security.SecureRandom().nextBytes(random);
        String state = Base64.encodeToString(random, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(PREF_SIGN_IN_STATE, state)
            .putString(PREF_SIGN_IN_PROVIDER, provider)
            .putLong(PREF_SIGN_IN_STARTED_AT, System.currentTimeMillis())
            .apply();
        String back = Uri.parse("https://nativelongisland.com/sso-app-return.html").buildUpon()
            .appendQueryParameter("provider", provider)
            .appendQueryParameter("state", state)
            .appendQueryParameter("app", getPackageName())
            .build()
            .toString();
        Uri start = Uri.parse("https://directus.nativelongisland.com/auth/login/" + provider).buildUpon()
            .appendQueryParameter("redirect", back)
            .build();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, start));
        } catch (ActivityNotFoundException error) {
            try {
                takeSignInResult(new Intent().putExtra(EXTRA_SIGN_IN_RESULT,
                    new JSONObject().put("provider", provider).put("error", "NO_BROWSER").toString()));
            } catch (org.json.JSONException ignored) {
                // A fixed object; never thrown.
            }
        }
    }

    private void takeSignInResult(Intent intent) {
        String result = intent == null ? null : intent.getStringExtra(EXTRA_SIGN_IN_RESULT);
        if (result == null || result.isEmpty()) return;
        intent.removeExtra(EXTRA_SIGN_IN_RESULT);
        pendingSignInResult = result;
        signInDeliveryAttempts = 0;
        deliverSignInResult();
    }

    /** Hands a browser sign-in to the page (window.NLI_SSO_APP_RETURN), once it is ready for it. */
    private void deliverSignInResult() {
        startupHandler.removeCallbacks(retrySignInDelivery);
        if (pendingSignInResult == null || webView == null || isDestroyed() || !appShellLoaded) return;
        String pageUrl = webView.getUrl();
        if (pageUrl == null || !isTrustedAppOrigin(Uri.parse(pageUrl))) return;
        final String result = pendingSignInResult;
        webView.evaluateJavascript(
            "(function(){return typeof window.NLI_SSO_APP_RETURN==='function'"
                + "?String(window.NLI_SSO_APP_RETURN(" + result + ")):'waiting';})()",
            value -> {
                if (value != null && value.contains("true")) {
                    if (result.equals(pendingSignInResult)) pendingSignInResult = null;
                    return;
                }
                // The page's sign-in module can start a moment after the shell.
                if (++signInDeliveryAttempts < 20) startupHandler.postDelayed(retrySignInDelivery, 1000);
            });
    }

    void launchPlantBridgeCamera() {
        try {
            pendingPlantBridgeCameraUri = CaptureFileProvider.createPlantCaptureUri(this);
            if (pendingPlantBridgeCameraUri == null) {
                queuePlantPhoto(false, "Could not create a local photo file.", "", "", "");
                return;
            }
            savePendingPlantCameraUri(pendingPlantBridgeCameraUri);
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingPlantBridgeCameraUri);
            intent.setClipData(ClipData.newRawUri("plant-photo", pendingPlantBridgeCameraUri));
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                for (android.content.pm.ResolveInfo activity : getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
                    grantUriPermission(activity.activityInfo.packageName, pendingPlantBridgeCameraUri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
            startActivityForResult(intent, PLANT_BRIDGE_CAMERA_REQUEST);
        } catch (Exception error) {
            if (pendingPlantBridgeCameraUri != null) {
                getContentResolver().delete(pendingPlantBridgeCameraUri, null, null);
                pendingPlantBridgeCameraUri = null;
            }
            clearPendingPlantCameraUri();
            queuePlantPhoto(false, "Could not open the camera.", "", "", "");
        }
    }

    private void deliverPlantBridgePhoto(Uri uri) {
        deliverPlantBridgePhoto(uri, 0);
    }

    private void deliverPlantBridgePhoto(Uri uri, int attempt) {
        if (plantPhotoProcessing) return;
        plantPhotoProcessing = true;
        Log.i(LOG_TAG, "Preparing returned Plant ID photo off the UI thread.");
        // Retain the private source until JavaScript accepts it. A camera can
        // evict our process; the ready flag distinguishes a returned image
        // from a capture that is still in progress.
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putBoolean(PREF_PENDING_PLANT_READY, true).apply();
        new Thread(() -> {
            try {
                byte[] bytes = MediaStorePhotoHelper.compressedJpegBytes(this, uri);
                String base64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                startupHandler.post(() -> {
                    plantPhotoProcessing = false;
                    if (isDestroyed()) return;
                    plantPhotoDeliveryUri = uri;
                    queuePlantPhoto(true, "", base64, "image/jpeg", "plant-observation-" + System.currentTimeMillis() + ".jpg");
                });
            } catch (Exception error) {
                startupHandler.post(() -> {
                    plantPhotoProcessing = false;
                    if (isDestroyed()) return;
                    if (uri != null && attempt < COMMENT_PHOTO_READ_MAX_ATTEMPTS) {
                        startupHandler.postDelayed(() -> deliverPlantBridgePhoto(uri, attempt + 1),
                            COMMENT_PHOTO_READ_RETRY_DELAY_MS * (attempt + 1));
                        return;
                    }
                    clearPendingPlantCameraUri();
                    if (uri != null) getContentResolver().delete(uri, null, null);
                    queuePlantPhoto(false, "The captured plant photo could not be read. Please try again.", "", "", "");
                });
            }
        }, "plant-photo-prepare").start();
    }

    private void savePendingPlantCameraUri(Uri uri) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(PREF_PENDING_PLANT_URI, uri == null ? "" : uri.toString())
            .putBoolean(PREF_PENDING_PLANT_READY, false)
            .commit();
    }

    private void restorePendingPlantCameraUri() {
        String uri = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_PENDING_PLANT_URI, "");
        if (uri != null && !uri.isEmpty()) {
            pendingPlantBridgeCameraUri = Uri.parse(uri);
            if (!hasPendingPlantPhotoDelivery && !plantPhotoProcessing
                && getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_PENDING_PLANT_READY, false)) {
                deliverPlantBridgePhoto(pendingPlantBridgeCameraUri);
            }
        }
    }

    private void clearPendingPlantCameraUri() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .remove(PREF_PENDING_PLANT_URI)
            .remove(PREF_PENDING_PLANT_READY)
            .apply();
    }

    private void queuePlantPhoto(boolean ok, String message, String base64, String mimeType, String filename) {
        pendingPlantPhotoOk = ok;
        pendingPlantPhotoMessage = message == null ? "" : message;
        pendingPlantPhotoBase64 = base64 == null ? "" : base64;
        pendingPlantPhotoMimeType = mimeType == null ? "" : mimeType;
        pendingPlantPhotoFilename = filename == null ? "" : filename;
        hasPendingPlantPhotoDelivery = true;
        dispatchPendingPlantPhoto();
    }

    private void dispatchPendingPlantPhoto() {
        startupHandler.removeCallbacks(retryPlantPhotoDelivery);
        if (!hasPendingPlantPhotoDelivery || webView == null || isDestroyed()) return;
        // A restored shell can need longer than three seconds to open the form.
        startupHandler.postDelayed(retryPlantPhotoDelivery, 1000);
        notifyPlantPhoto(
            pendingPlantPhotoOk,
            pendingPlantPhotoMessage,
            pendingPlantPhotoBase64,
            pendingPlantPhotoMimeType,
            pendingPlantPhotoFilename
        );
    }

    private void notifyPlantPhoto(boolean ok, String message, String base64, String mimeType, String filename) {
        if (webView == null) return;
        webView.evaluateJavascript(
            "window.onAndroidPlantPhoto && window.onAndroidPlantPhoto("
                + ok + ","
                + jsString(message == null ? "" : message) + ","
                + jsString(base64 == null ? "" : base64) + ","
                + jsString(mimeType == null ? "" : mimeType) + ","
                + jsString(filename == null ? "" : filename) + ")",
            value -> {
                if ("true".equals(value) && filename.equals(pendingPlantPhotoFilename)) {
                    Log.i(LOG_TAG, "Plant ID photo accepted by restored content panel.");
                    hasPendingPlantPhotoDelivery = false;
                    pendingPlantPhotoBase64 = "";
                    startupHandler.removeCallbacks(retryPlantPhotoDelivery);
                    clearPendingPlantCameraUri();
                    if (plantPhotoDeliveryUri != null) {
                        getContentResolver().delete(plantPhotoDeliveryUri, null, null);
                        plantPhotoDeliveryUri = null;
                    }
                }
            }
        );
    }

    void launchCommentBridgeCamera() {
        try {
            pendingCommentBridgeCameraUri = CaptureFileProvider.createCommentCaptureUri(this);
            if (pendingCommentBridgeCameraUri == null) {
                queueCommentPhoto(false, "Could not create a local photo file.", "", "", "");
                return;
            }
            savePendingCommentCameraUri(pendingCommentBridgeCameraUri);
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCommentBridgeCameraUri);
            intent.setClipData(ClipData.newRawUri("comment-photo", pendingCommentBridgeCameraUri));
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                for (android.content.pm.ResolveInfo activity : getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
                    grantUriPermission(activity.activityInfo.packageName, pendingCommentBridgeCameraUri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
            startActivityForResult(intent, COMMENT_BRIDGE_CAMERA_REQUEST);
        } catch (Exception error) {
            if (pendingCommentBridgeCameraUri != null) getContentResolver().delete(pendingCommentBridgeCameraUri, null, null);
            pendingCommentBridgeCameraUri = null;
            clearPendingCommentCameraUri();
            queueCommentPhoto(false, "Could not open the camera.", "", "", "");
        }
    }

    private void installNativeCommentPhotoCompatibility(WebView view) {
        if (view == null) return;
        try {
            view.evaluateJavascript(readBundledTextAsset("native-comment-photo-compat.js"), value ->
                Log.d(LOG_TAG, "Native comment photo compatibility installed: " + value)
            );
        } catch (IOException error) {
            Log.e(LOG_TAG, "Could not install native comment photo compatibility.", error);
        }
    }

    private void installNativeGoogleNavigation(WebView view) {
        if (view == null) return;
        try {
            view.evaluateJavascript(readBundledTextAsset("native-google-navigation.js"), value ->
                Log.d(LOG_TAG, "Native in-app Google navigation controls installed: " + value)
            );
        } catch (IOException error) {
            Log.e(LOG_TAG, "Could not install native in-app Google navigation controls.", error);
        }
    }

    void launchCommentBridgePicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(intent, COMMENT_BRIDGE_PICKER_REQUEST);
        } catch (Exception error) {
            queueCommentPhoto(false, "Could not open the photo library.", "", "", "");
        }
    }

    private void deliverPickedCommentPhoto(Uri uri) {
        if (uri == null) {
            queueCommentPhoto(false, "Photo selection was cancelled.", "", "", "");
            return;
        }
        try {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // Some system photo providers grant only temporary access. Read and
                // copy the image now while that grant is active.
            }
            byte[] bytes = MediaStorePhotoHelper.compressedJpegBytes(this, uri);
            queueCommentPhoto(true, "", Base64.encodeToString(bytes, Base64.NO_WRAP), "image/jpeg", "comment-photo-" + System.currentTimeMillis() + ".jpg");
        } catch (Exception error) {
            queueCommentPhoto(false, "The selected photo could not be read. Please choose it again.", "", "", "");
        }
    }

    private void deliverCommentBridgePhoto(Uri uri) {
        deliverCommentBridgePhoto(uri, 0);
    }

    private void deliverCommentBridgePhoto(Uri uri, int attempt) {
        if (commentPhotoProcessing) return;
        commentPhotoProcessing = true;
        Log.i(LOG_TAG, "Preparing returned story/comment photo off the UI thread.");
        // Retain the private source until JavaScript accepts it. A camera can
        // evict our process; the ready flag distinguishes a returned image
        // from a capture that is still in progress.
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putBoolean(PREF_PENDING_COMMENT_READY, true).commit();
        new Thread(() -> {
            try {
                byte[] bytes = MediaStorePhotoHelper.compressedJpegBytes(this, uri);
                String base64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
                startupHandler.post(() -> {
                    commentPhotoProcessing = false;
                    if (isDestroyed()) return;
                    commentPhotoDeliveryUri = uri;
                    queueCommentPhoto(true, "", base64, "image/jpeg", "comment-photo-" + System.currentTimeMillis() + ".jpg");
                });
            } catch (Exception error) {
                startupHandler.post(() -> {
                    commentPhotoProcessing = false;
                    if (isDestroyed()) return;
                    if (uri != null && attempt < COMMENT_PHOTO_READ_MAX_ATTEMPTS) {
                        startupHandler.postDelayed(() -> deliverCommentBridgePhoto(uri, attempt + 1),
                            COMMENT_PHOTO_READ_RETRY_DELAY_MS * (attempt + 1));
                        return;
                    }
                    clearPendingCommentCameraUri();
                    if (uri != null) getContentResolver().delete(uri, null, null);
                    queueCommentPhoto(false, "The captured comment photo could not be read. Please try again.", "", "", "");
                });
            }
        }, "comment-photo-prepare").start();
    }

    private void savePendingCommentCameraUri(Uri uri) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(PREF_PENDING_COMMENT_URI, uri == null ? "" : uri.toString())
            .putBoolean(PREF_PENDING_COMMENT_READY, false)
            .commit();
    }

    private void restorePendingCommentCameraUri() {
        String uri = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_PENDING_COMMENT_URI, "");
        if (uri != null && !uri.isEmpty()) {
            pendingCommentBridgeCameraUri = Uri.parse(uri);
            if (!hasPendingCommentPhotoDelivery && !commentPhotoProcessing
                && getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(PREF_PENDING_COMMENT_READY, false)) {
                deliverCommentBridgePhoto(pendingCommentBridgeCameraUri);
            }
        }
    }

    private void clearPendingCommentCameraUri() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .remove(PREF_PENDING_COMMENT_URI)
            .remove(PREF_PENDING_COMMENT_READY)
            .apply();
    }

    private void queueCommentPhoto(boolean ok, String message, String base64, String mimeType, String filename) {
        pendingCommentPhotoOk = ok;
        pendingCommentPhotoMessage = message == null ? "" : message;
        pendingCommentPhotoBase64 = base64 == null ? "" : base64;
        pendingCommentPhotoMimeType = mimeType == null ? "" : mimeType;
        pendingCommentPhotoFilename = filename == null ? "" : filename;
        hasPendingCommentPhotoDelivery = true;
        dispatchPendingCommentPhoto();
    }

    private void dispatchPendingCommentPhoto() {
        startupHandler.removeCallbacks(retryCommentPhotoDelivery);
        if (!hasPendingCommentPhotoDelivery || webView == null || isDestroyed()) return;
        startupHandler.postDelayed(retryCommentPhotoDelivery, 1000);
        final String deliveryFilename = pendingCommentPhotoFilename;
        String arguments = pendingCommentPhotoOk + ","
            + jsString(pendingCommentPhotoMessage) + ","
            + jsString(pendingCommentPhotoBase64) + ","
            + jsString(pendingCommentPhotoMimeType) + ","
            + jsString(pendingCommentPhotoFilename);
        webView.evaluateJavascript(
            "(function(){"
                + "try{if(typeof window.onAndroidCommentPhoto==='function')return window.onAndroidCommentPhoto(" + arguments + ")===true;}catch(error){return false;}"
                + "try{return typeof window.__otsReceiveNativeCommentPhoto==='function'&&window.__otsReceiveNativeCommentPhoto(" + arguments + ")===true;}catch(error){return false;}"
                + "})()",
            value -> {
                if ("true".equals(value) && deliveryFilename.equals(pendingCommentPhotoFilename)) {
                    hasPendingCommentPhotoDelivery = false;
                    pendingCommentPhotoBase64 = "";
                    startupHandler.removeCallbacks(retryCommentPhotoDelivery);
                    clearPendingCommentCameraUri();
                    if (commentPhotoDeliveryUri != null) {
                        getContentResolver().delete(commentPhotoDeliveryUri, null, null);
                        commentPhotoDeliveryUri = null;
                    }
                }
            }
        );
    }

    private boolean openExternallyWhenNeeded(Uri uri) {
        if (uri == null) return true;
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        boolean isArchiveApp = "https".equals(scheme) && "nativelongisland.com".equalsIgnoreCase(host);
        if (isArchiveApp) return false;

        if (!("https".equals(scheme) || "http".equals(scheme) || "geo".equals(scheme)
            || "mailto".equals(scheme) || "tel".equals(scheme))) return true;

        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (ActivityNotFoundException ignored) {
            // Consume links that Android cannot safely route instead of crashing the shell.
        }
        return true;
    }

    private boolean isTrustedAppOrigin(Uri uri) {
        if (uri == null || !"https".equalsIgnoreCase(uri.getScheme())) return false;
        String host = uri.getHost();
        return "nativelongisland.com".equalsIgnoreCase(host)
            || "directus.nativelongisland.com".equalsIgnoreCase(host);
    }

    boolean isArSupported() {
        try {
            return com.google.ar.core.ArCoreApk.getInstance().checkAvailability(this).isSupported();
        } catch (Exception error) {
            return false;
        }
    }

    /**
     * Photogrammetry scanning was removed (2026-11-01). Installs that had it
     * keep a persisted background scan-status job; cancel it so the system
     * stops trying to run a class that no longer exists.
     */
    private void cancelRetiredScanStatusJob() {
        android.app.job.JobScheduler scheduler = (android.app.job.JobScheduler) getSystemService(JOB_SCHEDULER_SERVICE);
        if (scheduler != null) scheduler.cancel(74_201);
    }

    void openArNearby(String bubblesJson) {
        openArNearbyWhenKnown(bubblesJson, 0);
    }

    // The app's page, for AR to save a photo an admin placed (it writes with the admin's own session).
    private static java.lang.ref.WeakReference<MainActivity> current = new java.lang.ref.WeakReference<>(null);

    /**
     * Hands a placed photo (or its removal) to the web app, which saves it to Directus and answers
     * through AppBridge.arPhotoSaved. False when the app's page isn't there to take it.
     */
    static boolean saveArPhoto(String requestJson) {
        MainActivity activity = current.get();
        if (activity == null || activity.webView == null) return false;
        String script = "window.NLI_AR_PHOTO_SAVE ? (window.NLI_AR_PHOTO_SAVE(" + requestJson + "), true) : false";
        activity.webView.post(() -> activity.webView.evaluateJavascript(script, value -> {
            if (!"true".equals(value)) ArActivity.deliverPhotoSaved("{\"ok\":false,\"error\":\"Update the app's page (pull to refresh) and try again.\"}");
        }));
        return true;
    }

    // What AR has to tell the page once this screen is back in front.
    private static final java.util.concurrent.ConcurrentLinkedQueue<String> wampumSaid = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /**
     * From AR to the page, which keeps a person's beads and stickers (NLI_AR_WAMPUM in its
     * shared-profile-utils.js): "wigwam", the shells in the found wigwam were seen, at once;
     * "stickers", they want to choose one, when the page is in front again.
     */
    static void sayWampum(String said) {
        MainActivity activity = current.get();
        if ("stickers".equals(said) || activity == null || activity.webView == null) wampumSaid.add(said);
        else activity.tellWampum(said, 30);
    }

    /** Asks again every second while the page isn't ready to listen (it may be starting afresh). */
    private void tellWampum(String said, int tries) {
        if (webView == null) return;
        webView.post(() -> {
            if (webView == null) return;
            webView.evaluateJavascript("window.NLI_AR_WAMPUM ? (window.NLI_AR_WAMPUM('" + said + "'), true) : false", value -> {
                if (!"true".equals(value) && tries > 0) startupHandler.postDelayed(() -> tellWampum(said, tries - 1), 1000);
            });
        });
    }

    /**
     * Full AR where ARCore can run; elsewhere (no gyroscope, an uncertified
     * device, or ARCore missing while offline) the camera with the bubbles
     * over it. The first check on a device without ARCore asks Google Play,
     * so give that a moment.
     */
    private void openArNearbyWhenKnown(String bubblesJson, int checks) {
        com.google.ar.core.ArCoreApk.Availability availability;
        try {
            availability = com.google.ar.core.ArCoreApk.getInstance().checkAvailability(this);
        } catch (Exception error) {
            availability = com.google.ar.core.ArCoreApk.Availability.UNKNOWN_ERROR;
        }
        if (availability.isTransient() && checks < 15) {
            startupHandler.postDelayed(() -> openArNearbyWhenKnown(bubblesJson, checks + 1), 200);
            return;
        }
        startActivity(new Intent(this, ArActivity.class)
            .putExtra(ArActivity.EXTRA_NEARBY, bubblesJson)
            .putExtra(ArActivity.EXTRA_CAMERA_ONLY, !availability.isSupported()));
    }

    boolean hasArCameraMode() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }

    boolean validBridgeToken(String token) {
        return token != null && bridgeCapabilityToken.equals(token);
    }

    void captureFeedbackScreenshot(String requestId) {
        if (webView == null || isFinishing() || isDestroyed() || feedbackCapturePending) return;
        final String pageUrl = webView.getUrl();
        if (pageUrl == null || !(isTrustedAppOrigin(Uri.parse(pageUrl)) || pageUrl.startsWith("file:///android_asset/"))) return;
        feedbackCapturePending = true;
        FeedbackScreenshotHelper.capture(this, webView, (base64, error) -> {
            feedbackCapturePending = false;
            if (webView == null || isFinishing() || isDestroyed() || !pageUrl.equals(webView.getUrl())) return;
            webView.evaluateJavascript("window.onAndroidFeedbackScreenshot&&window.onAndroidFeedbackScreenshot("
                + JSONObject.quote(requestId) + "," + JSONObject.quote(base64) + "," + JSONObject.quote(error) + ")", null);
        });
    }

    private String safeLogUrl(String value) {
        if (value == null || value.trim().isEmpty()) return "";
        try {
            Uri uri = Uri.parse(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme();
            String host = uri.getHost() == null ? "" : uri.getHost();
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (!scheme.isEmpty() && !host.isEmpty()) return scheme + "://" + host + path;
            return path;
        } catch (Exception error) {
            return "unparseable-url";
        }
    }

    boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission") // Guarded by hasLocationPermission and a SecurityException-safe runtime catch.
    String cachedLocationJson(long requestedMaxAgeMs) {
        if (!hasLocationPermission()) return "";
        long maxAgeMs = Math.max(0L, Math.min(requestedMaxAgeMs, 10L * 60L * 1000L));
        LocationManager manager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (manager == null) return "";
        Location freshest = null;
        long freshestElapsedNanos = Long.MIN_VALUE;
        try {
            for (String provider : manager.getProviders(true)) {
                Location candidate = manager.getLastKnownLocation(provider);
                if (candidate == null) continue;
                long elapsedNanos = candidate.getElapsedRealtimeNanos();
                long ageMs = elapsedNanos > 0L
                    ? Math.max(0L, (SystemClock.elapsedRealtimeNanos() - elapsedNanos) / 1_000_000L)
                    : Math.max(0L, System.currentTimeMillis() - candidate.getTime());
                if (ageMs > maxAgeMs || elapsedNanos < freshestElapsedNanos) continue;
                freshest = candidate;
                freshestElapsedNanos = elapsedNanos;
            }
        } catch (RuntimeException error) {
            Log.w(LOG_TAG, "Could not read the cached device location", error);
            return "";
        }
        if (freshest == null) return "";
        long ageMs = freshestElapsedNanos > 0L
            ? Math.max(0L, (SystemClock.elapsedRealtimeNanos() - freshestElapsedNanos) / 1_000_000L)
            : Math.max(0L, System.currentTimeMillis() - freshest.getTime());
        try {
            JSONObject result = new JSONObject();
            result.put("longitude", freshest.getLongitude());
            result.put("latitude", freshest.getLatitude());
            result.put("accuracy", freshest.hasAccuracy() ? freshest.getAccuracy() : JSONObject.NULL);
            result.put("timestamp", freshest.getTime());
            result.put("ageMs", ageMs);
            return result.toString();
        } catch (Exception error) {
            Log.w(LOG_TAG, "Could not serialize the cached device location", error);
            return "";
        }
    }

    boolean hasCameraPermission() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasMicrophonePermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    /** Grants the page whichever of the camera and microphone it asked for that Android allows; else denies. */
    private void grantMediaRequest(PermissionRequest request) {
        java.util.List<String> granted = new java.util.ArrayList<>();
        for (String resource : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource) && hasCameraPermission()) granted.add(resource);
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource) && hasMicrophonePermission()) granted.add(resource);
        }
        if (granted.isEmpty()) request.deny();
        else request.grant(granted.toArray(new String[0]));
    }

    private boolean hasNotificationPermission() {
        return Build.VERSION.SDK_INT < 33
            || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(
            NEARBY_NOTIFICATION_CHANNEL_ID,
            "Nearby sites",
            NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription("Nearby On This Site visit reminders");
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.createNotificationChannel(channel);
    }

    boolean showNearbyNotification(String title, String body) {
        if (!hasNotificationPermission()) {
            // A passive location callback must never stack Android permission
            // activities. The location watcher can report several fixes while
            // one prompt is resolving, which previously produced a new dialog
            // and fallback banner for every fix and starved map input.
            if (Build.VERSION.SDK_INT >= 33
                && !notificationPermissionPromptedForSession
                && !notificationPermissionRequestInFlight
                && !runtimePermissionPromptActive) {
                notificationPermissionPromptedForSession = true;
                notificationPermissionRequestInFlight = true;
                beginRuntimePermissionPrompt();
                requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, NOTIFICATION_REQUEST);
            }
            return false;
        }
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, NEARBY_NOTIFICATION_CHANNEL_ID)
            : new Notification.Builder(this);
        Notification notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setContentTitle(title == null || title.isEmpty() ? "On This Site nearby" : title)
            .setContentText(body == null ? "" : body)
            .setStyle(new Notification.BigTextStyle().bigText(body == null ? "" : body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build();
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return false;
        manager.notify(1001, notification);
        return true;
    }

    boolean isInAppGoogleNavigationAvailable() {
        return OnThisSiteApplication.isNavigationApiConfigured();
    }

    boolean startInAppGoogleNavigation(String title, String slug, double latitude, double longitude) {
        if (!isInAppGoogleNavigationAvailable() || !Double.isFinite(latitude) || !Double.isFinite(longitude)) return false;
        try {
            startActivity(OnThisSiteNavigationActivity.createIntent(this, title, slug, latitude, longitude));
            return true;
        } catch (Exception error) {
            Log.e(LOG_TAG, "Could not open in-app Google navigation.", error);
            return false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        try {
            boolean granted = false;
            for (int result : grantResults) {
                if (result == PackageManager.PERMISSION_GRANTED) {
                    granted = true;
                    break;
                }
            }

            if (requestCode == LOCATION_REQUEST && pendingLocationCallback != null) {
                suppressResumeRefreshAfterPermissionPrompt();
                locationPermissionDeniedForSession = !granted;
                pendingLocationCallback.invoke(pendingLocationOrigin, granted, false);
                pendingLocationCallback = null;
                pendingLocationOrigin = null;
                return;
            }

            if (requestCode == CAMERA_REQUEST && pendingCameraRequest != null) {
                suppressResumeRefreshAfterPermissionPrompt();
                grantMediaRequest(pendingCameraRequest);
                pendingCameraRequest = null;
                return;
            }

            if (requestCode == PHOTO_CAMERA_REQUEST && pendingFileChooserCallback != null) {
                suppressResumeRefreshAfterPermissionPrompt();
                ValueCallback<Uri[]> callback = pendingFileChooserCallback;
                pendingPhotoCaptureAfterPermission = false;
                if (granted) {
                    launchImageCaptureOrPicker(callback);
                } else {
                    launchImagePickerFallback(callback);
                }
                return;
            }

            if (requestCode == PLANT_BRIDGE_CAMERA_PERMISSION_REQUEST) {
                suppressResumeRefreshAfterPermissionPrompt();
                if (granted) launchPlantBridgeCamera();
                else queuePlantPhoto(false, "Camera permission is needed to take a plant photo.", "", "", "");
                return;
            }

            if (requestCode == COMMENT_BRIDGE_CAMERA_PERMISSION_REQUEST) {
                suppressResumeRefreshAfterPermissionPrompt();
                if (granted) launchCommentBridgeCamera();
                else queueCommentPhoto(false, "Camera permission is needed to take a comment photo.", "", "", "");
                return;
            }

            if (requestCode == NOTIFICATION_REQUEST) {
                notificationPermissionRequestInFlight = false;
            }

            if (requestCode == STEPS_REQUEST) steps.permissionAnswered();
            if (requestCode == HEALTH_REQUEST) steps.watchAnswered();
        } finally {
            finishRuntimePermissionPrompt();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == HEALTH_APPS_REQUEST) {
            suppressResumeRefreshAfterPermissionPrompt();
            steps.appsAnswered(resultCode == RESULT_OK);
            return;
        }
        if (requestCode == COMMENT_BRIDGE_PICKER_REQUEST) {
            suppressResumeRefreshAfterPermissionPrompt();
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                deliverPickedCommentPhoto(data.getData());
            } else {
                queueCommentPhoto(false, "Photo selection was cancelled.", "", "", "");
            }
            return;
        }
        if (requestCode == COMMENT_BRIDGE_CAMERA_REQUEST) {
            suppressResumeRefreshAfterPermissionPrompt();
            if (pendingCommentBridgeCameraUri == null) restorePendingCommentCameraUri();
            // Samsung Camera can return RESULT_CANCELED after successfully writing
            // an ACTION_IMAGE_CAPTURE/EXTRA_OUTPUT photo. Trust the persisted URI
            // when it contains bytes; trust the result code only when no output
            // was produced.
            boolean hasCapturedPhoto = pendingCommentBridgeCameraUri != null
                && MediaStorePhotoHelper.hasPhotoData(this, pendingCommentBridgeCameraUri);
            // Samsung's camera can report RESULT_CANCELED and leave the
            // MediaStore stream temporarily unreadable even though the output
            // photo is valid. Let the JPEG read be the final validation in
            // that case instead of discarding the URI prematurely.
            if (hasCapturedPhoto || ((resultCode == RESULT_OK || resultCode == RESULT_CANCELED) && pendingCommentBridgeCameraUri != null)) {
                deliverCommentBridgePhoto(pendingCommentBridgeCameraUri);
            } else {
                if (pendingCommentBridgeCameraUri != null) getContentResolver().delete(pendingCommentBridgeCameraUri, null, null);
                clearPendingCommentCameraUri();
                queueCommentPhoto(false, "Comment photo was cancelled.", "", "", "");
            }
            pendingCommentBridgeCameraUri = null;
            return;
        }
        if (requestCode == PLANT_BRIDGE_CAMERA_REQUEST) {
            suppressResumeRefreshAfterPermissionPrompt();
            if (pendingPlantBridgeCameraUri == null) restorePendingPlantCameraUri();
            if (resultCode == RESULT_OK && pendingPlantBridgeCameraUri != null) {
                deliverPlantBridgePhoto(pendingPlantBridgeCameraUri);
            } else {
                // Some vendor cameras report RESULT_CANCELED immediately after a
                // completed EXTRA_OUTPUT write. Give the private file one short
                // chance to settle; Android Back still returns straight here.
                Uri cancelledUri = pendingPlantBridgeCameraUri;
                startupHandler.postDelayed(() -> {
                    if (cancelledUri != null && MediaStorePhotoHelper.hasPhotoData(this, cancelledUri)) {
                        deliverPlantBridgePhoto(cancelledUri);
                        return;
                    }
                    if (cancelledUri != null) getContentResolver().delete(cancelledUri, null, null);
                    clearPendingPlantCameraUri();
                    queuePlantPhoto(false, "Plant photo was cancelled.", "", "", "");
                }, COMMENT_PHOTO_READ_RETRY_DELAY_MS);
            }
            pendingPlantBridgeCameraUri = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != FILE_CHOOSER_REQUEST || pendingFileChooserCallback == null) return;

        Uri[] results = null;
        if (resultCode == RESULT_OK) {
            results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            if ((results == null || results.length == 0) && pendingCameraCaptureUri != null) {
                results = new Uri[] { pendingCameraCaptureUri };
            }
        } else if (pendingCameraCaptureUri != null) {
            getContentResolver().delete(pendingCameraCaptureUri, null, null);
        }
        pendingFileChooserCallback.onReceiveValue(results);
        pendingFileChooserCallback = null;
        pendingCameraCaptureUri = null;
        suppressResumeRefreshAfterPermissionPrompt();
    }

    @Override
    public void onBackPressed() {
        handleAppBackNavigation();
    }

    private void showFullScreenVideo(View view, WebChromeClient.CustomViewCallback callback) {
        if (view == null || fullScreenVideo != null || isFinishing()) {
            if (callback != null) callback.onCustomViewHidden();
            return;
        }
        fullScreenVideo = view;
        fullScreenVideoCallback = callback;
        view.setBackgroundColor(Color.BLACK);
        view.setKeepScreenOn(true);
        ((android.view.ViewGroup) getWindow().getDecorView()).addView(view, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ));
        view.requestFocus();
        setSystemBarsHidden(true);
    }

    /** Puts the page back, whether the player's own button, Back or the page itself ended the full screen. */
    private void hideFullScreenVideo() {
        View view = fullScreenVideo;
        WebChromeClient.CustomViewCallback callback = fullScreenVideoCallback;
        if (view == null) return;
        fullScreenVideo = null;
        fullScreenVideoCallback = null;
        view.setKeepScreenOn(false);
        if (view.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) view.getParent()).removeView(view);
        setSystemBarsHidden(false);
        if (callback != null) callback.onCustomViewHidden();
        if (webView != null) webView.post(webView::requestApplyInsets);
    }

    @SuppressWarnings("deprecation")
    private void setSystemBarsHidden(boolean hidden) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController bars = getWindow().getInsetsController();
            if (bars == null) return;
            if (hidden) {
                bars.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            } else {
                bars.show(WindowInsets.Type.systemBars());
            }
            return;
        }
        View decor = getWindow().getDecorView();
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        decor.setSystemUiVisibility(hidden ? decor.getSystemUiVisibility() | flags : decor.getSystemUiVisibility() & ~flags);
    }

    private void handleAppBackNavigation() {
        if (fullScreenVideo != null) {
            hideFullScreenVideo();
            return;
        }
        if (webView == null) {
            showExitConfirmation();
            return;
        }
        if (backNavigationPending) return;
        backNavigationPending = true;
        try {
            webView.evaluateJavascript(
                "(function(){try{return !!(window.onAndroidBackPressed && window.onAndroidBackPressed());}catch(error){return false;}})();",
                handled -> {
                    backNavigationPending = false;
                    if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) return;
                    if ("true".equals(handled)) return;
                    showExitConfirmation();
                }
            );
        } catch (RuntimeException error) {
            backNavigationPending = false;
            showExitConfirmation();
        }
    }

    private void showExitConfirmation() {
        if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) return;
        if (exitConfirmationDialog != null && exitConfirmationDialog.isShowing()) return;
        exitConfirmationDialog = new AlertDialog.Builder(this)
            .setTitle(R.string.exit_app_title)
            .setMessage(R.string.exit_app_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton(R.string.exit_app_feedback, (dialog, which) -> openFeedbackForm())
            .setPositiveButton(R.string.exit_app_action, (dialog, which) -> finish())
            .create();
        exitConfirmationDialog.setOnDismissListener(dialog -> exitConfirmationDialog = null);
        exitConfirmationDialog.show();
    }

    // "Have feedback?" in the exit dialog opens the page's own Feedback form, which saves the note and emails Jeremy.
    // Without the page (it failed to load), the website's Contact page opens instead.
    private void openFeedbackForm() {
        if (webView == null) {
            openContactPage();
            return;
        }
        try {
            webView.evaluateJavascript(
                "(function(){var b=document.getElementById('feedback-open-menu')||document.getElementById('feedback-open');if(!b)return false;b.click();return true;})();",
                opened -> {
                    if (isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) return;
                    if (!"true".equals(opened)) openContactPage();
                }
            );
        } catch (RuntimeException error) {
            openContactPage();
        }
    }

    private void openContactPage() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://nativelongisland.com/?page=page-contact")));
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (nativeMapController != null) nativeMapController.onSaveInstanceState(outState);
        Log.d(LOG_TAG, "Skipping oversized WebView saveState; lightweight app snapshot is stored in localStorage.");
    }
}

