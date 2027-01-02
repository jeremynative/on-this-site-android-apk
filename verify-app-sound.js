// Source contracts for the Android audio sinks. No device or audio output.
const fs = require("node:fs");
const assert = require("node:assert/strict");
const read = name => fs.readFileSync("app/src/main/java/com/nativelongisland/onthissite/" + name + ".java", "utf8").replace(/\r\n/g, "\n");
const bridge = read("AppBridge"), main = read("MainActivity"), ar = read("ArActivity"), nav = read("OnThisSiteNavigationActivity");
assert.match(bridge, /@JavascriptInterface\s+public void setAppSound\(String token, boolean enabled\) \{\s+if \(!activity.validBridgeToken\(token\)\) return;\s+activity.runOnUiThread\(\(\) -> activity.setAppSound\(enabled\)\);/);
assert.match(main, /window.__NLI_ANDROID_BRIDGE_TOKEN=.{0,70}\n\s*\+ ".{0,60}NLI_APP_SOUND.syncNative\(\)/);
assert.match(main, /getSharedPreferences\("app_sound", MODE_PRIVATE\).getBoolean\("enabled", false\)/);
assert.match(main, /getSharedPreferences\("app_sound", MODE_PRIVATE\).edit\(\).putBoolean\("enabled", enabled\).apply\(\)/);
assert.match(ar, /onResume\(\) \{\s+super.onResume\(\);\s+soundEnabled = MainActivity.appSoundEnabled\(this\);/);
assert.match(ar, /onPause\(\) \{\s+soundEnabled = false;/);
for (const method of ["clinks", "chime", "rustle", "rumble", "updateFireSound", "loadBowSound", "playBowRelease", "playAudio"]) {
  const start = ar.indexOf("private void " + method + "(");
  assert(start >= 0 && ar.slice(start, start + 150).includes("if (!soundEnabled) return;"), method + " should honor Menu sound before loading or playing");
}
assert.match(ar, /if \(soundEnabled && player == ready\) ready.start\(\)/);
assert.match(nav, /setAudioGuidance\(voiceGuidanceMuted \|\| !MainActivity.appSoundEnabled\(this\)\s+\? Navigator.AudioGuidance.SILENT/);
const bundle = "app/src/main/assets/";
const shell = fs.readFileSync(bundle + "mobile-app-live.html", "utf8");
assert.match(shell, /id="mobile-sound-toggle".*?aria-checked="false"/);
for (const name of ["shared-html-utils", "garden", "shared-map-story-utils"]) {
  const asset = shell.match(new RegExp("assets/js/" + name + "\\.[a-f0-9]{12}\\.js"))[0];
  assert(fs.readFileSync(bundle + asset, "utf8").includes("NLI_APP_SOUND"), asset);
}
console.log("Native sound preference checks passed for the shell, fallback, AR and voice directions.");
