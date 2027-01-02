package com.nativelongisland.onthissite;

import android.Manifest;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

class AppBridge {
    private final MainActivity activity;

    AppBridge(MainActivity activity) {
        this.activity = activity;
    }

    @JavascriptInterface
    public String getBuildId() {
        return MainActivity.APP_VERSION;
    }

    @JavascriptInterface
    public String getVersionName() {
        return activity.packageVersionName();
    }

    @JavascriptInterface
    public long getVersionCode() {
        return activity.packageVersionCode();
    }

    @JavascriptInterface
    public boolean isArSupported() {
        return activity.isArSupported();
    }

    /** The camera-only bubbles, for devices that can't run full AR. */
    @JavascriptInterface
    public boolean hasArCameraMode() {
        return activity.hasArCameraMode();
    }

    /**
     * True when this build bundles assets/map-icons/<name>.png (registered on the native map as
     * nli-icon-<name>), so the live web app only uses newer map art in builds that have it.
     */
    @JavascriptInterface
    public boolean hasMapIcon(String name) {
        if (name == null || !name.matches("[a-z0-9-]{1,80}")) return false;
        // "<shape>-flying-flap" is the picture the map flaps itself from the shape's frames (NativeMapController):
        // a build has it when it bundles those frames. The page then names it once instead of a frame every 125 ms.
        String asset = name.endsWith("-flying-flap") ? name.substring(0, name.length() - "flap".length()) + "up" : name;
        try (java.io.InputStream ignored = activity.getAssets().open("assets/map-icons/" + asset + ".png")) {
            return true;
        } catch (java.io.IOException missing) {
            return false;
        }
    }

    /** The phone's own share list for a page of the site, with Messages and Instagram: a web view can't open it. */
    @JavascriptInterface
    public void shareLink(String token, String words, String url) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.shareLink(words, url));
    }

    /** WebView runs this on its bridge thread. Accept a bounded portrait card, never a file or URL. */
    @JavascriptInterface
    public boolean exportWordResult(String token, String jpeg, boolean save) {
        if (!activity.validBridgeToken(token) || jpeg == null || jpeg.length() > 1500000) return false;
        try {
            byte[] input = android.util.Base64.decode(jpeg, android.util.Base64.NO_WRAP);
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(input, 0, input.length, bounds);
            if (bounds.outWidth != 1080 || bounds.outHeight != 1920 || !"image/jpeg".equals(bounds.outMimeType)) return false;
            Bitmap card = BitmapFactory.decodeByteArray(input, 0, input.length);
            if (card == null) return false;
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            try {
                if (!card.compress(Bitmap.CompressFormat.JPEG, 96, output)) return false;
            } finally {
                card.recycle();
            }
            byte[] image = output.toByteArray();
            if (save) {
                String name = "Native-word-" + System.currentTimeMillis() + ".jpg";
                return CaptureFileProvider.savePhotoToGallery(activity, image, name) != null;
            }
            Uri uri = CaptureFileProvider.savePhotoForSharing(activity, image);
            if (uri == null) return false;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                Intent send = new Intent(Intent.ACTION_SEND).setType("image/jpeg");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.setClipData(android.content.ClipData.newRawUri("", uri));
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                try {
                    activity.startActivity(Intent.createChooser(send, "Share your word result"));
                } catch (android.content.ActivityNotFoundException error) {
                    android.widget.Toast.makeText(activity, "Try saving the image instead.", android.widget.Toast.LENGTH_SHORT).show();
                }
            });
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    /**
     * Google or Facebook sign-in, in the browser: both refuse app web views.
     * The browser hands the result back through SignInReturnActivity.
     */
    @JavascriptInterface
    public void openSignIn(String token, String provider) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.openSignIn(provider));
    }

    /** Opens AR with bubbles from places near the visitor (an ArScene JSON built by the web app). */
    @JavascriptInterface
    public void openArNearby(String token, String bubblesJson) {
        if (!activity.validBridgeToken(token) || bubblesJson == null || bubblesJson.isEmpty() || bubblesJson.length() > 200_000) return;
        activity.runOnUiThread(() -> activity.openArNearby(bubblesJson));
    }

    /** The web app's answer to an AR photo save (NLI_AR_PHOTO_SAVE): {request_id, ok, id, error}. */
    @JavascriptInterface
    public void arPhotoSaved(String token, String resultJson) {
        if (!activity.validBridgeToken(token) || resultJson == null || resultJson.length() > 4_000) return;
        ArActivity.deliverPhotoSaved(resultJson);
    }

    @JavascriptInterface
    public boolean isDebugBuild() {
        return BuildConfig.DEBUG;
    }

    @JavascriptInterface
    public boolean hasLocationPermission() {
        return activity.hasLocationPermission();
    }

    @JavascriptInterface
    public String getCachedLocation(String token, long maxAgeMs) {
        if (!activity.validBridgeToken(token)) return "";
        return activity.cachedLocationJson(maxAgeMs);
    }

    @JavascriptInterface
    public void syncNativeMapViewport(
        String token,
        double left,
        double top,
        double width,
        double height,
        double bottomOcclusion,
        double rightOcclusion,
        double viewportWidth,
        double viewportHeight,
        boolean visible
    ) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapViewport(
            left,
            top,
            width,
            height,
            bottomOcclusion,
            rightOcclusion,
            viewportWidth,
            viewportHeight,
            visible
        ));
    }

    @JavascriptInterface
    public void syncNativeMapTouchRegions(
        String token,
        String regionsJson,
        double viewportWidth,
        double viewportHeight
    ) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapTouchRegions(
            regionsJson,
            viewportWidth,
            viewportHeight
        ));
    }

    @JavascriptInterface
    public void syncNativeMapState(String token, String stateJson) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapState(stateJson));
    }

    @JavascriptInterface
    public void captureFeedbackScreenshot(String token, String requestId) {
        if (!activity.validBridgeToken(token) || requestId == null || !requestId.matches("[a-zA-Z0-9-]{1,64}")) return;
        activity.runOnUiThread(() -> activity.captureFeedbackScreenshot(requestId));
    }

    @JavascriptInterface
    public void syncNativeMapTransientState(String token, String stateJson) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapTransientState(stateJson));
    }

    @JavascriptInterface
    public void syncNativeMapMovingFeatures(String token, String featuresJson) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapMovingFeatures(featuresJson));
    }

    /** The animals, dog, whale and ship, in a set of their own (NativeMapController.updateRoamingFeatures). */
    @JavascriptInterface
    public void syncNativeMapRoamingFeatures(String token, String featuresJson) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapRoamingFeatures(featuresJson));
    }

    /**
     * A picture of the contributor's own figure for the map: standing, with a foot up, or riding. False when it could not be read.
     */
    @JavascriptInterface
    public boolean putMyFigurePicture(String token, String name, String picture, int density) {
        return activity.validBridgeToken(token) && activity.putMyFigurePicture(name, picture, density);
    }

    /** The picture of somebody on everybody's map whose look comes from the page (Jeremy Dennis wears his own figure's). */
    @JavascriptInterface
    public boolean putPersonPicture(String token, String slug, String picture, int density) {
        return activity.validBridgeToken(token) && activity.putPersonPicture(slug, picture);
    }

    /**
     * Stands the figure somewhere on this person's own map, with one of those pictures. The place goes no further than the
     * map. False when the map doesn't have that picture: the page then sends it again.
     */
    @JavascriptInterface
    public boolean showMyFigure(String token, double longitude, double latitude, String name) {
        return activity.validBridgeToken(token) && activity.showMyFigure(longitude, latitude, name);
    }

    /** A slow eased move of the native map: the idle screensaver while offline. */
    @JavascriptInterface
    public void easeNativeMapCamera(String token, double longitude, double latitude, double zoom, int durationMs) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.easeNativeMapCamera(longitude, latitude, zoom, durationMs));
    }

    /**
     * Zooms out while panning and back in on arrival: the screensaver's flight
     * between sites. padTop/padBottom (pixels, or -1) frame where the site lands.
     */
    @JavascriptInterface
    public void flyNativeMapCamera(String token, double longitude, double latitude, double zoom, int durationMs, int padTop, int padBottom) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.flyNativeMapCamera(longitude, latitude, zoom, durationMs, padTop, padBottom));
    }

    @JavascriptInterface
    public void stopNativeMapCamera(String token) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(activity::stopNativeMapCamera);
    }

    @JavascriptInterface
    public void syncNativeMapCamera(String token, double longitude, double latitude, double zoom) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapCamera(longitude, latitude, zoom));
    }

    @JavascriptInterface
    public void syncNativeMapCameraPose(String token, double longitude, double latitude, double zoom, double bearing, double tilt) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.syncNativeMapCamera(longitude, latitude, zoom, bearing, tilt));
    }

    @JavascriptInterface
    public void setAppSound(String token, boolean enabled) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.setAppSound(enabled));
    }

    /** What plays on the page (shared-listen.js); see MainActivity.setListening. */
    @JavascriptInterface
    public void setListening(String token, String stateJson) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.setListening(stateJson));
    }

    // The page's 3D map (web PR "app 3D toggle"): while active, the page's own MapLibre map is the map, so the native
    // map is hidden and every touch goes to the page. The page checks for this method before offering 3D.
    /** The account card's 10 AM On This Date notification; see MainActivity.setOnThisDateNotifications. */
    @JavascriptInterface
    public String setOnThisDateNotifications(String token, boolean enabled) {
        if (!activity.validBridgeToken(token)) return "";
        return activity.setOnThisDateNotifications(enabled);
    }

    /** Friends while the app is closed: the key to ask with, "" for none, and what the page shows now; see FriendNotice. */
    @JavascriptInterface
    public String friendNotices(String token, String key, String known, boolean ask) {
        if (!activity.validBridgeToken(token)) return "";
        FriendNotice.set(activity, key, known);
        return activity.notificationStatus(ask);
    }

    /** "on", "asking" or "blocked"; see MainActivity.notificationStatus. */
    @JavascriptInterface
    public String notificationStatus(String token, boolean ask) {
        if (!activity.validBridgeToken(token)) return "";
        return activity.notificationStatus(ask);
    }

    /** Whether this phone can count steps for Stephen Talkhouse's walk; see StepCounter. */
    @JavascriptInterface
    public boolean canCountSteps() {
        return activity.steps.available();
    }

    /** What the widget on the home screen shows besides the steps; answers which figure it has. See StepsWidget.take. */
    @JavascriptInterface
    public String setWidget(String token, String state, String figure, String picture) {
        if (!activity.validBridgeToken(token) || state == null || figure == null || picture == null) return "";
        return StepsWidget.take(activity, state, figure, picture);
    }

    /** Our app on the person's watch; see WatchApp.run. The answer comes to the page's NLI_WATCH. */
    @JavascriptInterface
    public void watchApp(String token, String what) {
        if (activity.validBridgeToken(token)) WatchApp.run(activity, what);
    }

    /** See StepCounter.run; the answer comes to the page's NLI_WALK_STEPS. */
    @JavascriptInterface
    public void walkSteps(String token, String what) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.steps.run(what));
    }

    /** The account card's nearby site notification, with the site's picture; a tap opens the site. */
    @JavascriptInterface
    public boolean showSiteNotification(String token, String title, String body, String url, String image) {
        if (!activity.validBridgeToken(token)) return false;
        return activity.showSiteNotification(title, body, url, image);
    }

    @JavascriptInterface
    public void setWebMapTakeover(String token, boolean active) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.setWebMapTakeover(active));
    }

    @JavascriptInterface
    public void focusNativeSearchResult(String token, double longitude, double latitude, double zoom, int durationMs) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.focusNativeSearchResult(longitude, latitude, zoom, durationMs));
    }

    @JavascriptInterface
    public boolean runNativeMapGestureDiagnostic(String token, String gestureName) {
        if (!BuildConfig.DEBUG || !activity.validBridgeToken(token)) return false;
        if (Looper.myLooper() == Looper.getMainLooper()) return activity.runNativeMapGestureDiagnostic(gestureName);
        AtomicBoolean completed = new AtomicBoolean(false);
        CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> {
            completed.set(activity.runNativeMapGestureDiagnostic(gestureName));
            latch.countDown();
        });
        try {
            latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        return completed.get();
    }

    @JavascriptInterface
    public String getNativeMapMovingFeatureDiagnostics(String token) {
        if (!BuildConfig.DEBUG || !activity.validBridgeToken(token)) return "{}";
        return activity.nativeMapMovingFeatureDiagnosticsJson();
    }

    @JavascriptInterface
    public float getSafeInsetTop() {
        return activity.safeInsetTopCss();
    }

    @JavascriptInterface
    public float getSafeInsetRight() {
        return activity.safeInsetRightCss();
    }

    @JavascriptInterface
    public float getSafeInsetBottom() {
        return activity.safeInsetBottomCss();
    }

    @JavascriptInterface
    public float getSafeInsetLeft() {
        return activity.safeInsetLeftCss();
    }

    @JavascriptInterface
    public void refreshNow(String token) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(activity::refreshApp);
    }

    @JavascriptInterface
    public boolean showNotification(String token, String title, String body) {
        if (!activity.validBridgeToken(token)) return false;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return activity.showNearbyNotification(title, body);
        }
        AtomicBoolean sent = new AtomicBoolean(false);
        CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> {
            sent.set(activity.showNearbyNotification(title, body));
            latch.countDown();
        });
        try {
            latch.await(1500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        return sent.get();
    }

    @JavascriptInterface
    public boolean isInAppGoogleNavigationAvailable(String token) {
        return activity.validBridgeToken(token) && activity.isInAppGoogleNavigationAvailable();
    }

    @JavascriptInterface
    public boolean startInAppGoogleNavigation(
        String token,
        String title,
        String slug,
        double latitude,
        double longitude
    ) {
        if (!activity.validBridgeToken(token)) return false;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return activity.startInAppGoogleNavigation(title, slug, latitude, longitude);
        }
        AtomicBoolean opened = new AtomicBoolean(false);
        CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> {
            opened.set(activity.startInAppGoogleNavigation(title, slug, latitude, longitude));
            latch.countDown();
        });
        try {
            latch.await(1500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        return opened.get();
    }

    @JavascriptInterface
    public void takePlantPhoto(String token) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> {
            if (!activity.hasCameraPermission()) {
                activity.beginRuntimePermissionPrompt();
                activity.requestPermissions(
                    new String[] { Manifest.permission.CAMERA },
                    MainActivity.PLANT_BRIDGE_CAMERA_PERMISSION_REQUEST
                );
                return;
            }
            activity.suppressResumeRefreshAfterPermissionPrompt();
            activity.launchPlantBridgeCamera();
        });
    }

    @JavascriptInterface
    public void takeCommentPhoto(String token) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> {
            if (!activity.hasCameraPermission()) {
                activity.beginRuntimePermissionPrompt();
                activity.requestPermissions(
                    new String[] { Manifest.permission.CAMERA },
                    MainActivity.COMMENT_BRIDGE_CAMERA_PERMISSION_REQUEST
                );
                return;
            }
            activity.suppressResumeRefreshAfterPermissionPrompt();
            activity.launchCommentBridgeCamera();
        });
    }

    @JavascriptInterface
    public void chooseCommentPhoto(String token) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(activity::launchCommentBridgePicker);
    }

    @JavascriptInterface
    public boolean isPlayBillingReady(String token) {
        return activity.validBridgeToken(token) && activity.isPlayBillingReady();
    }

    @JavascriptInterface
    public boolean isGooglePlayInstall(String token) {
        return activity.validBridgeToken(token) && activity.isGooglePlayInstall();
    }

    @JavascriptInterface
    public void queryPlayProducts(String token, String productType, String productIdsJson) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.queryPlayProducts(productType, productIdsJson));
    }

    @JavascriptInterface
    public void purchasePlayProduct(String token, String productId, String productType, String obfuscatedAccountId) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.purchasePlayProduct(productId, productType, obfuscatedAccountId));
    }

    @JavascriptInterface
    public void restorePlayPurchases(String token) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(activity::restorePlayPurchases);
    }

    @JavascriptInterface
    public void completePlayPurchase(String token, String purchaseToken, String productType, boolean consume) {
        if (!activity.validBridgeToken(token)) return;
        activity.runOnUiThread(() -> activity.completePlayPurchase(purchaseToken, productType, consume));
    }
}
