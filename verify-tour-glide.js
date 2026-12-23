// The map's own tour (a stop every few seconds while nobody touches the map) glides at one soft pace, its names sitting
// still on their places, and nothing but a finger or a new view ends a flight. All three went wrong before (2026-12-23):
// MapLibre's own easing rushed off and then crept; a view set picture by picture made it round every name to whole
// pixels, so the names shook; and a small layout change, or the view the page still had, sent the map back to where the
// flight began, with the tour's card open beside nothing.
const fs = require("node:fs"), assert = require("node:assert/strict");
const java = fs.readFileSync("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java", "utf8").replace(/\r\n/g, "\n");
const between = (from, to) => { const at = java.indexOf(from), end = java.indexOf(to, at + from.length); assert(at > 0 && end > at, `Not found: ${from}`); return java.slice(at, end); };

assert(java.includes("else if (fly) startGlide(desired, duration);"), "A tour flight uses the glide, not MapLibre's own easing.");
const step = between("private void stepGlide(", "\n    private ");
assert(/map\.easeCamera\([\s\S]*?false\)/.test(step), "The glide is handed to MapLibre as short even moves (it must know the map is moving, or it rounds names to whole pixels).");
assert(!/map\.setCameraPosition\(/.test(step), "The glide never sets the view picture by picture.");
assert(/nativeGestureInProgress\(\) \|\| glideRevision != cameraIntentRevision/.test(step), "A finger on the map or a new view ends the glide.");

const viewport = between("    void updateViewport(", "\n    void updateBlockedTouchRegions(");
assert(viewport.includes("if (boundsChanged && !gliding && cameraToPreserve != null) {") && viewport.includes("if (map == null || gliding"), "A layout change in a flight doesn't put the old view back.");
assert(java.includes("JSONObject camera = !gliding && cameraRevision == cameraIntentRevision ?"), "The page's view, the one the flight left, doesn't end the flight.");
assert(/addOnCameraIdleListener\(\(\) -> \{\s*(?:\/\/[^\n]*\n\s*)*if \(!gliding\) notifyCameraChanged\(\);/.test(java), "The page hears of a flight when it lands, not at every step.");
console.log("Tour glide: soft and even, names still, and only a finger or a new view ends it.");
