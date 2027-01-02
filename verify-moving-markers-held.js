// Each time the native map is given the page's moving markers it lays its symbols out and draws for about a third
// of a second (the symbols' fade), and the page sends them once a second while nothing near the view moves. With
// no marker anywhere near the screen the map still drew about ten frames a second: on a tablet the app at rest,
// zoomed in, used 53-54% of one core; 35-36% with those sets kept back. Since APK PR 380 a set that comes from the
// page while the view is still is kept back when none of its markers, and none of those on the map, is within a
// whole screen of the view; it goes onto the map the moment the view starts to change, or when a later set has a
// marker near. This holds what makes that invisible:
//   1. only sets from the page may be kept back, never while the camera moves or a gesture runs, and only when
//      both the new markers' places and those on the map are known;
//   2. kept-back markers go on at a camera move's start, at every camera move and at a change of the map's size;
//   3. a newly loaded style, which is given the latest markers, forgets where the map's markers are;
//   4. movingPositionsIn reads every marker's place out of the page's text as a full parse does (run with javac:
//      the release runner has it), and answers "not known" for text in another shape.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { execFileSync, spawnSync } = require("node:child_process");

const source = fs.readFileSync("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java", "utf8").replace(/\r\n/g, "\n");
const method = (signature, close = "\n    }\n") => {
  const start = source.indexOf(signature);
  assert(start >= 0, `${signature} is missing`);
  return source.slice(start, source.indexOf(close, start) + close.length);
};

// 1. When a set may be kept back.
assert.equal((source.match(/applyMovingFeaturesToStyle\(true\)/g) || []).length, 2, "Only the page's sets (at once, or after the shortest wait) may be kept back");
const update = method("    void updateMovingFeatures(String featuresJson) {");
assert(update.includes("applyMovingFeaturesToStyle(true);") && update.includes("mapView.postDelayed(applyLatestMovingFeaturesTask,"));
assert(source.includes("private final Runnable applyLatestMovingFeaturesTask = () -> applyMovingFeaturesToStyle(true);"));
assert(method("    private void applyMovingFeaturesToStyle() {").includes("applyMovingFeaturesToStyle(false);"), "Every other caller puts the markers on the map");
const apply = method("    private void applyMovingFeaturesToStyle(boolean mayHold) {");
assert(apply.includes(`if (mayHold && !cameraMoving && !nativeGestureInProgress() && positions != null && appliedMovingPositions != null
            && !anyNearView(positions, MOVING_FEATURE_VIEW_PAD) && !anyNearView(appliedMovingPositions, MOVING_FEATURE_VIEW_PAD)) {
            movingFeaturesHeld = true;
            return;
        }
        movingFeaturesHeld = false;`), "Kept back only with the view still, both sets of places known and none near the view");
assert(apply.includes("double[] positions = movingPositionsIn(movingFeaturesJson);"));
assert(apply.indexOf("appliedMovingPositions = positions;") > apply.indexOf("source.setGeoJson(withNearPictures(movingFeaturesJson));"), "The map's places are those of the set it was given");
assert(/MOVING_FEATURE_VIEW_PAD = 1f;/.test(source), "A whole screen of room round the view, the page's own rule");
const near = method("    private boolean anyNearView(double[] places, float pad) {");
assert(near.includes("if (places == null) return true;") && near.includes("if (map == null || width <= 0 || height <= 0) return true;"));
assert(/catch \(RuntimeException error\) \{\s+return true;/.test(near), "A failed projection means a marker may be anywhere");
assert(near.includes("point.x >= -padX && point.x <= width + padX && point.y >= -padY && point.y <= height + padY"));

// 2. When kept-back markers go on.
assert(method("    private void applyHeldMovingFeatures() {").includes("if (movingFeaturesHeld) applyMovingFeaturesToStyle(false);"));
const prepare = method("    private void prepareMap(MapLibreMap readyMap) {");
assert(/map\.addOnCameraMoveStartedListener\(reason -> \{\s+cameraMoving = true;\s+wakeSymbolFade\(\);\s+applyHeldMovingFeatures\(\);\s+\}\);/.test(prepare), "At a camera move's start");
assert(/map\.addOnCameraMoveListener\(\(\) -> \{\s+cameraMoving = true;\s+projectQuiz\(\);\s+applyHeldMovingFeatures\(\);\s+\}\);/.test(prepare), "At every camera move, project the quiz and apply held markers");
assert(/mapView\.addOnLayoutChangeListener\([^)]*\) -> \{\s+if \(right - left != oldRight - oldLeft \|\| bottom - top != oldBottom - oldTop\) applyHeldMovingFeatures\(\);/.test(prepare), "At a change of the map's size");
assert(method("    private void notifyCameraChanged() {").startsWith("    private void notifyCameraChanged() {\n        cameraMoving = false;\n"), "The camera's idle ends the move");

// 3. A newly loaded style.
assert(source.includes(`addSource(style, MOVING_FEATURE_SOURCE_ID, movingFeaturesJson);
            appliedMovingPositions = null;
            movingFeaturesHeld = false;`), "A new style holds the latest markers; where they are is worked out at the next set");

// 4. The reading of the page's marker text.
const scan = method("    static double[] movingPositionsIn(String json) {");
const feature = (coordinates, properties) => ({ type: "Feature", geometry: { type: "Point", coordinates }, properties });
const walker = (index, water) => feature([-73.9 + index * 0.027, 40.6 + (index % 9) * 0.05], {
  native_kind: "wiki", native_key: `person-${index}`, moving_kind: "biography", icon_key: "nli-icon-person-biography-marker",
  title: `Person ${index}`, label: `Person ${index}\non the way to [a place], "coordinates":[1,2]`, show_label: index % 2 === 0, motion_opacity: 1,
  motion_phase: "moving", direction: "right", display_offset: [0, index % 3], on_water: water, followed: false
});
const asPage = features => JSON.stringify({ type: "FeatureCollection", features });
const page = Array.from({ length: 51 }, (_, index) => walker(index, index % 4 === 0))
  .concat(Array.from({ length: 19 }, (_, index) => feature([-72.5 - index / 50, 40.9], { native_kind: "wiki", native_key: `animal-${index}`, moving_kind: "animal", icon_key: "nli-icon-animal-duck", title: "Duck", label: "Duck", show_label: false, direction: "left", flying: index % 2 === 0 })));
const cases = {
  "the page's shape, 70 markers": asPage(page),
  "one marker": asPage([feature([1e-7, -40.5], { moving_kind: "ship" })]),
  "two hundred markers": asPage(Array.from({ length: 200 }, (_, index) => walker(index, false))),
  "no markers": asPage([]),
  "spaced text": JSON.stringify({ type: "FeatureCollection", features: [walker(0, true)] }, null, 1),
  "a height in the point": asPage([feature([-72.6, 40.8, 3], {})]),
  "a marker with no point": asPage([walker(0, false), { type: "Feature", geometry: null, properties: {} }]),
  "not markers": "[]"
};
const notKnown = new Set(["spaced text", "a height in the point", "a marker with no point", "not markers"]);
const expected = text => JSON.parse(text).features.flatMap(item => item.geometry.coordinates);

const javac = [process.env.JAVA_HOME && path.join(process.env.JAVA_HOME, "bin", "javac"), "javac"].filter(Boolean)
  .find(command => spawnSync(command, ["-version"], { stdio: "ignore" }).status === 0);
if (!javac) {
  assert(!process.env.CI, "The release runner must have javac so that movingPositionsIn is run");
  console.log("Moving markers kept back: the rules hold. No javac here, so movingPositionsIn was not run (the release runner runs it).");
} else {
  const folder = fs.mkdtempSync(path.join(os.tmpdir(), "moving-held-"));
  const names = Object.keys(cases);
  names.forEach((name, index) => fs.writeFileSync(path.join(folder, `case-${index}.json`), cases[name]));
  fs.writeFileSync(path.join(folder, "PositionScan.java"), `import java.nio.file.*;
public class PositionScan {
${scan}
  public static void main(String[] files) throws Exception {
    for (String file : files) {
      double[] found = movingPositionsIn(new String(Files.readAllBytes(Paths.get(file)), "UTF-8"));
      StringBuilder line = new StringBuilder();
      if (found == null) line.append("null"); else for (double value : found) line.append(value).append(' ');
      System.out.println(line.toString().trim());
    }
  }
}
`);
  execFileSync(javac, ["-d", folder, path.join(folder, "PositionScan.java")], { stdio: "pipe" });
  const java = javac.replace(/javac(\.exe)?$/, "java$1");
  const lines = execFileSync(java, ["-cp", folder, "PositionScan", ...names.map((_, index) => path.join(folder, `case-${index}.json`))], { encoding: "utf8" }).replace(/\r/g, "").split("\n");
  let markers = 0;
  names.forEach((name, index) => {
    if (notKnown.has(name)) return assert.equal(lines[index], "null", `"${name}" must be answered as not known`);
    const want = expected(cases[name]);
    const got = lines[index] === "" ? [] : lines[index].split(" ").map(Number);
    assert.deepEqual(got, want, `movingPositionsIn differs from a full parse for "${name}"`);
    markers += want.length / 2;
  });
  fs.rmSync(folder, { recursive: true, force: true });
  console.log(`Moving markers kept back: the rules hold, and movingPositionsIn reads the same ${markers} places as a full parse in ${names.length - notKnown.size} sets of markers (${notKnown.size} odd shapes answered as not known).`);
}
