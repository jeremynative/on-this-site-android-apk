// MapLibre fades every symbol in and out over 0.3 s, and draws frames for that long after each change to a symbol
// source even when nothing fades. The page gives the native map its walkers, animals and canoes about once a second
// while any is near the view, so at rest the map drew for fades nobody sees. Jeremy, 2026-12-14: "Fade off at rest".
// The fade is on from the moment the view starts to move or the page sends new places, and goes off once the view
// has been still for SYMBOL_FADE_REST_MS. This holds what keeps that to the map at rest:
//   1. the fade comes back before anything a visitor does is drawn (a camera move's start) and for new places;
//   2. it goes off only by the rest task, never while the camera moves or a gesture runs;
//   3. a newly loaded style, which fades as MapLibre's default does, is known to fade;
//   4. the switch changes only placement transitions: the 300 ms property transitions stay.
const assert = require("node:assert/strict");
const fs = require("node:fs");

const source = fs.readFileSync("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java", "utf8").replace(/\r\n/g, "\n");
const method = (signature, close = "\n    }\n") => {
  const start = source.indexOf(signature);
  assert(start >= 0, `${signature} is missing`);
  return source.slice(start, source.indexOf(close, start) + close.length);
};

assert(source.includes("import org.maplibre.android.style.layers.TransitionOptions;"));
assert(/private static final long SYMBOL_FADE_REST_MS = (\d+)L;/.test(source));
const restMs = Number(source.match(/SYMBOL_FADE_REST_MS = (\d+)L;/)[1]);
assert(restMs >= 600 && restMs <= 5000, "The fade must outlast what a move brings in (0.3 s fades) and still go off soon after.");
assert(source.includes("private boolean symbolFadeOn = true;"), "A style starts with MapLibre's fade on.");

const set = method("    private void setSymbolFade(boolean on) {");
assert(set.includes("if (symbolFadeOn == on || !styleReady || style == null) return;"), "No change without a ready style, and none repeated.");
assert(set.includes("style.setTransition(new TransitionOptions(300L, 0L, on));"), "Only placement transitions change; 300 ms and no delay are MapLibre's defaults.");
assert.equal((source.match(/new TransitionOptions\(/g) || []).length, 1, "The transition is set in one place.");
assert.equal((source.match(/setSymbolFade\(false\)/g) || []).length, 1, "The fade goes off in one place.");

const wake = method("    private void wakeSymbolFade() {");
assert(/setSymbolFade\(true\);[\s\S]*mapView\.removeCallbacks\(restSymbolFadeTask\);\s+mapView\.postDelayed\(restSymbolFadeTask, SYMBOL_FADE_REST_MS\);/.test(wake), "Waking turns the fade on and starts the wait for rest again.");

const rest = method("    private void restSymbolFade() {");
assert(/if \(cameraMoving \|\| nativeGestureInProgress\(\)\) \{\s+if \(mapView != null\) mapView\.postDelayed\(restSymbolFadeTask, SYMBOL_FADE_REST_MS\);\s+return;\s+\}\s+setSymbolFade\(false\);/.test(rest),
  "The fade goes off only when no camera move or gesture is running; otherwise the wait starts again.");

const prepare = method("    private void prepareMap(MapLibreMap readyMap) {");
assert(/map\.addOnCameraMoveStartedListener\(reason -> \{\s+cameraMoving = true;\s+wakeSymbolFade\(\);/.test(prepare), "The fade is back at a camera move's start, before the kept-back markers go on.");
assert(/private void notifyCameraChanged\(\) \{\s+cameraMoving = false;\s+if \(map == null\) return;\s+[^\n]*\n\s+wakeSymbolFade\(\);/.test(source), "When the view comes to rest the wait for rest starts from then.");
assert(/styleReady = true;\s+[^\n]*\n\s+symbolFadeOn = true;\s+wakeSymbolFade\(\);/.test(source), "A newly loaded style is known to fade, then rests.");
assert(/boolean baseStateChanged = [^\n]+\n\s+[^\n]*\n\s+wakeSymbolFade\(\);\s+if \(baseStateChanged\) \{/.test(source), "New places from the page fade as before.");
assert(!/wakeSymbolFade\(\)/.test(method("    private void applyMovingFeaturesToStyle(boolean mayHold) {")), "The page's moving markers must not wake the fade: that is the cost this removes.");
// A debug build can keep the fade on at rest (qa-fade-rest:0) to measure the two in one build; nothing else may.
assert.equal((source.match(/symbolFadeNeverRests = /g) || []).length, 1, "The keep-on switch is set in one place.");
const diagnostic = method("    boolean runGestureDiagnostic(String gestureName) {");
assert(/if \(!BuildConfig\.DEBUG \|\|[^\n]+\) return false;[\s\S]*symbolFadeNeverRests = gesture\.endsWith\(":0"\);/.test(diagnostic), "Only a debug build's diagnostic sets it, after the debug test.");
assert(/private void wakeSymbolFade\(\) \{\s+if \(BuildConfig\.DEBUG\) \{/.test(source), "The wake counter is counted in debug builds only.");

console.log(`The symbols' fade is on for moves and new places and off after ${restMs} ms at rest.`);
