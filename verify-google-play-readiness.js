const fs = require("fs");

const read = path => fs.readFileSync(path, "utf8");
const rootGradle = read("build.gradle");
const appGradle = read("app/build.gradle");
const manifest = read("app/src/main/AndroidManifest.xml");
const workflow = read(".github/workflows/build-release-apk.yml");
const activity = read("app/src/main/java/com/nativelongisland/onthissite/MainActivity.java");
const mobile = read("app/src/main/assets/assets/js/mobile-app.js");
const supportUtils = read("app/src/main/assets/assets/js/shared-support-utils.js");
const supportConfig = read("app/src/main/assets/assets/js/support-public-config.js");
const appBridge = read("app/src/main/java/com/nativelongisland/onthissite/AppBridge.java");
const billingManager = read("app/src/main/java/com/nativelongisland/onthissite/BillingManager.java");

function requireMatch(source, pattern, message) {
  if (!pattern.test(source)) throw new Error(message);
}

function forbid(source, text, message) {
  if (source.includes(text)) throw new Error(message);
}

requireMatch(rootGradle, /com\.android\.application"\s+version\s+"8\.(?:1[0-9]|[2-9][0-9])\./,
  "Android Gradle Plugin must support API 36.");
requireMatch(appGradle, /compileSdk\s*=\s*36/, "Google Play build must compile with API 36.");
requireMatch(appGradle, /targetSdk\s*=\s*36/, "Google Play build must target API 36.");
requireMatch(workflow, /platforms;android-36/, "CI must install Android platform 36.");
requireMatch(workflow, /RELEASE_ABIS="arm64-v8a" gradle :app:lintRelease :app:assembleRelease/,
  "CI must build and lint the compact Obtainium APK with 64-bit ARM only.");
// Step counting (StepCounter) is in the APK from GitHub, not in the Google Play bundle.
forbid(manifest, "ACTIVITY_RECOGNITION", "The permission to count steps belongs in app/src/steps/AndroidManifest.xml.");
requireMatch(read("app/src/steps/AndroidManifest.xml"), /android\.permission\.ACTIVITY_RECOGNITION/, "The step permission is missing.");
requireMatch(appGradle, /if \(!playStoreBuild\) variant\.sources\.manifests\.addStaticManifestFile\("src\/steps\/AndroidManifest\.xml"\)/,
  "Only builds that are not for Google Play may take in the step permission.");
requireMatch(read("build-play-bundle.ps1"), /PLAY_STORE_BUILD = "true"\s+& \$localGradle :app:bundleRelease/, "A Play bundle built here must leave out step counting.");
requireMatch(workflow, /PLAY_STORE_BUILD="true" RELEASE_ABIS="arm64-v8a,armeabi-v7a,x86,x86_64" gradle :app:bundleRelease/,
  "CI must build the Play AAB with all supported ABIs for per-device delivery.");
// The watch app lies in Google Play under the phone app's name, and no version number may come twice there.
requireMatch(workflow, /PLAY_STORE_BUILD="true" gradle :watch:bundleRelease/, "CI must build the watch app's Play AAB with a number of its own.");
const watchGradle = read("watch/build.gradle");
requireMatch(watchGradle, /def playStoreBuild = System\.getenv\("PLAY_STORE_BUILD"\) == "true"[\s\S]*?versionCode = [^\n]*playStoreBuild \? 1000000 : 0/, "The watch app's Play version number must stay apart from the phone app's.");
// The watch's own steps (StepsToPhone) are sent by the copy from GitHub only, as the phone's.
forbid(read("watch/src/main/AndroidManifest.xml"), "android.permission.ACTIVITY_RECOGNITION", "The watch's permission to count steps belongs in watch/src/steps/AndroidManifest.xml.");
requireMatch(watchGradle, /if \(!playStoreBuild\) variant\.sources\.manifests\.addStaticManifestFile\("src\/steps\/AndroidManifest\.xml"\)/,
  "Only watch apps that are not for Google Play may take in the step permission.");
requireMatch(read("watch/src/steps/AndroidManifest.xml"), /android\.permission\.ACTIVITY_RECOGNITION/, "The watch's step permission is missing.");
// The phone finds the watch app, and the watch app the phone's, by these words.
for (const [file, word, other] of [["watch/src/main/res/values/wear.xml", "on_this_site_watch", "app/src/main/java/com/nativelongisland/onthissite/WatchApp.java"],
  ["app/src/main/res/values/wear.xml", "on_this_site_phone", "watch/src/main/java/com/nativelongisland/onthissite/watch/WatchActivity.java"],
  ["watch/src/steps/res/values/wear.xml", "on_this_site_watch_steps", "app/src/main/java/com/nativelongisland/onthissite/WatchApp.java"]]) {
  requireMatch(read(file), new RegExp(`<item>${word}</item>`), `${file} must say ${word}.`);
  requireMatch(read(other), new RegExp(`"${word}"`), `${other} must ask for ${word}.`);
}
requireMatch(watchGradle, /if \(!playStoreBuild\) \[sourceSets\.debug, sourceSets\.release\]\.each \{ it\.res\.srcDir "src\/steps\/res" \}/,
  "Only watch apps that are not for Google Play may say that they can send steps.");
// "Connect my watch" on the phone opens this address on the watch.
requireMatch(read("watch/src/steps/AndroidManifest.xml"), /android:scheme="onthissite-watch" android:host="steps"/, "The watch must open the question that the phone asks for.");
requireMatch(read("app/src/main/java/com/nativelongisland/onthissite/WatchApp.java"), /"onthissite-watch:\/\/steps"/, "The phone must open the watch's question.");
requireMatch(appGradle, /releaseNativeAbis[\s\S]*?RELEASE_ABIS[\s\S]*?abiFilters\.addAll\(releaseNativeAbis\)/,
  "Release packaging must accept the audited distribution-specific ABI list.");
requireMatch(workflow, /verify-native-library-compat\.js "\$apk_native_root\/lib" --expected=arm64-v8a(?![,\w-])/,
  "CI must audit the exact production native ABIs and ELF segment alignment.");
requireMatch(workflow, /apk-native-audit[\s\S]*?app-release\.apk[\s\S]*?apk_native_root\/lib/,
  "CI must audit libraries extracted from the exact signed Obtainium APK rather than stale intermediates.");
requireMatch(workflow, /"\$ANDROID_HOME\/build-tools\/35\.0\.0\/zipalign" -c -P 16 -v 4 app\/build\/outputs\/apk\/release\/app-release\.apk/,
  "CI must verify 16 KB ZIP alignment on the signed Obtainium APK.");
requireMatch(workflow, /aab-native-audit[\s\S]*?base\/lib[\s\S]*?--expected=arm64-v8a,armeabi-v7a,x86,x86_64/,
  "CI must audit all four native architectures packaged in the Play App Bundle.");
requireMatch(workflow, /app\/build\/outputs\/bundle\/release\/app-release\.aab/,
  "CI must retain the Play App Bundle as an artifact.");
requireMatch(manifest, /android:allowBackup="false"/, "Backups must remain disabled for account-bearing app data.");
requireMatch(manifest, /android:usesCleartextTraffic="false"/, "Cleartext network traffic must remain disabled.");
requireMatch(manifest, /android:icon="@mipmap\/ic_launcher"/, "Manifest must use the adaptive launcher icon resource.");
requireMatch(manifest, /android:roundIcon="@mipmap\/ic_launcher_round"/, "Manifest must provide a round launcher icon.");
requireMatch(manifest, /android:dataExtractionRules="@xml\/data_extraction_rules"/,
  "Android 12+ backup and device-transfer exclusions must be explicit.");
requireMatch(manifest, /com\.android\.vending\.BILLING/, "Google Play Billing permission is missing.");
requireMatch(appGradle, /com\.android\.billingclient:billing:8\.2\.1/,
  "Google Play Billing 8.2.1 dependency is missing.");
requireMatch(appGradle, /org\.maplibre\.gl:android-sdk-opengl:13\.5\.0/,
  "Production MapLibre must use the OpenGL backend for broad Play device compatibility.");
forbid(appGradle, "org.maplibre.gl:android-sdk:13.5.0",
  "The default MapLibre 13 artifact requires Vulkan and removes thousands of supported Play devices.");
forbid(appGradle, "org.maplibre.gl:android-sdk-vulkan",
  "The Vulkan-only MapLibre artifact cannot be used for the production Play build.");
requireMatch(manifest, /android:name="\.CaptureFileProvider"[\s\S]*?android:exported="false"/,
  "The capture provider must remain private.");
requireMatch(manifest, /android:name="android\.permission\.ACCESS_BACKGROUND_LOCATION"[\s\S]*?tools:node="remove"/,
  "Google Play build must remove the Navigation SDK's optional unrestricted background-location permission.");
for (const permission of [
  "MANAGE_EXTERNAL_STORAGE",
  "READ_EXTERNAL_STORAGE",
  "WRITE_EXTERNAL_STORAGE",
  "QUERY_ALL_PACKAGES"
]) forbid(manifest, permission, `Forbidden broad permission is present: ${permission}`);
requireMatch(activity, /setMixedContentMode\(WebSettings\.MIXED_CONTENT_NEVER_ALLOW\)/,
  "WebView mixed content must remain blocked.");
requireMatch(activity, /window\.__nliAllowGeoUntil=Date\.now\(\)\+30000/,
  "Bundled fallback must grant only the short requested startup location window.");
requireMatch(activity, /validateLoadedAppShell\(String url\) \{\s*if \(!isAppShellUrl\(url\)\) return;/,
  "Privacy and account-deletion pages must not be rejected by the app-shell watchdog.");
requireMatch(mobile, /function requestStartupLocation\(\)[\s\S]*?const request = isNativeAndroidApp\(\)[\s\S]*?requestUserLocation\(\{[\s\S]*?centerMap: true,[\s\S]*?silent: true,[\s\S]*?mapZoom: NEAR_ME_ZOOM/,
  "APK must request startup location and center the map when permission is available.");
requireMatch(mobile, /data-find-nearby-sites/,
  "APK Nearby must offer a dedicated location action instead of showing an alphabetical archive list.");
requireMatch(mobile, /let mobileMapReady;[\s\S]*?await Promise\.all\(\[[\s\S]*?initMap\(\)[\s\S]*?startupGeometryReady[\s\S]*?requestStartupLocation\(\);/,
  "APK must begin startup location centering after both map construction and authoritative geometry are ready.");
requireMatch(mobile, /if \(\/Android\/i\.test\(navigator\.userAgent\)\) window\.setTimeout\(\(\) => \{\s*if \(!state\.userLocation\) requestStartupLocation\(\);\s*\}, 15000\);/,
  "APK must retry startup location after the WebView settles.");
for (const productId of ["support_10", "support_25", "support_50", "support_100", "support_monthly_10", "support_monthly_25", "support_monthly_50", "support_monthly_100"]) {
  requireMatch(billingManager, new RegExp(`"${productId}"`), `Billing product is missing from the native allowlist: ${productId}`);
}
requireMatch(appBridge, /completePlayPurchase\(String token, String purchaseToken/,
  "The guarded WebView bridge cannot complete verified Play purchases.");
requireMatch(supportUtils, /playVerificationEndpoint/, "APK support form cannot request server-side Google Play verification.");
requireMatch(supportUtils, /completePlayPurchase/, "APK support form cannot consume or acknowledge a verified purchase.");
requireMatch(supportConfig, /\/support\/google-play\/verify/, "APK support config is missing the Google Play verification endpoint.");
for (const icon of [
  "app/src/main/res/mipmap-anydpi/ic_launcher.xml",
  "app/src/main/res/mipmap-anydpi/ic_launcher_round.xml",
  "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
  "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml"
]) {
  if (!fs.existsSync(icon)) throw new Error(`Launcher icon resource is missing: ${icon}`);
}
for (const file of [
  "app/src/main/res/drawable/ic_launcher_monochrome.xml",
  "app/src/main/res/xml/backup_rules.xml",
  "app/src/main/res/xml/data_extraction_rules.xml"
]) {
  if (!fs.existsSync(file)) throw new Error(`Play quality resource is missing: ${file}`);
}

console.log("Google Play code-readiness verifier passed (API 36, AAB, permissions, icons, WebView).");
