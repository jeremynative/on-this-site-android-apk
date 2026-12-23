// A recorded story goes on with the screen off, a film in Android's small window (Jeremy, 2026-12-22). The page's half is
// shared-listen.js in the web repository; `node qa/tools/device-press.mjs --part 7` there presses both on a real tablet.
const assert = require("node:assert/strict"), fs = require("node:fs");
const D = "app/src/main/java/com/nativelongisland/onthissite/", read = file => fs.readFileSync(file, "utf8").replace(/\r\n/g, "\n");
const manifest = read("app/src/main/AndroidManifest.xml"), service = read(D + "ListenService.java"), activity = read(D + "MainActivity.java"), bridge = read(D + "AppBridge.java");

// Android's own terms for sound behind the screen: the permission, the service's type, a notification at once.
assert.match(manifest, /FOREGROUND_SERVICE_MEDIA_PLAYBACK/);
assert.match(manifest, /<service\s+android:name="\.ListenService"\s+android:exported="false"\s+android:foregroundServiceType="mediaPlayback" \/>/);
assert.match(service, /public int onStartCommand\([^)]*\) \{\n\s+running = this;\n\s+wanted = false;\n(\s+\/\/[^\n]*\n)*\s+show\(\);/, "A service that shows no notification first is closed with the app");
assert.match(service, /public void onTaskRemoved\([^)]*\) \{\n\s+MainActivity\.tellPlayer\("stop", 0\);\n\s+finish\(\);/, "Swiped away, it is quiet");
assert.match(service, /if \(!playing\) clock\.postDelayed\(end, PAUSED_FOR\);/, "A pause doesn't hold the phone awake for ever");

// Only the page may say what plays, and only sound alone starts the service: YouTube allows no film out of sight.
assert.match(bridge, /public void setListening\(String token, String stateJson\) \{\n\s+if \(!activity\.validBridgeToken\(token\)\) return;/);
assert.match(activity, /if \("sound"\.equals\(kind\)\) \{\n\s+ListenService\.tell\(/);
assert.match(activity, /if \(!ListenService\.isListening\(\) && !filmPlaying\) webView\.onPause\(\);/);
assert.match(activity, /if \(filmPlaying && webView != null\) \{\n\s+tellPlayer\("pause", 0\);/, "Out of sight, a film stops");
assert.match(manifest, /android:supportsPictureInPicture="true"/);
console.log("Listening: a recording goes on behind the screen, a film only where it can be seen.");
