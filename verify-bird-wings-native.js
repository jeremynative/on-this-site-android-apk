// A flying bird's wing was drawn by the page naming a new frame every 125 ms, and every new name sent the native map
// all 80 markers again: nine sets a second with a bird in view, each laid out and drawn (the app at 255-265% of one
// core on a tablet, whatever else was done). The page now names "<shape>-flying-flap" once, in builds that say they
// have it, and the map steps that picture through the shape's bundled up, mid and down frames itself, as it strokes
// the canoes' paddles. This holds what keeps the flap the same and the map at rest:
//   1. the frames, their order and their pace are the web's (up, mid, down, mid; 125 ms);
//   2. a build says it has "<shape>-flying-flap" exactly when it bundles the shape's frames;
//   3. pictures are swapped only for the birds named in the page's markers, only while one is on or near the screen,
//      and never while the map is paused; a page that still names frames gets no swapping at all;
//   4. flappingBirdsIn reads the pictures and places out of the page's text (run with javac: the release runner has
//      it), and answers "not known" for the places when the text is in another shape.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { execFileSync, spawnSync } = require("node:child_process");

const read = file => fs.readFileSync(file, "utf8").replace(/\r\n/g, "\n");
const source = read("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java");
const bridge = read("app/src/main/java/com/nativelongisland/onthissite/AppBridge.java");
const method = (signature, close = "\n    }\n") => {
  const start = source.indexOf(signature);
  assert(start >= 0, `${signature} is missing`);
  return source.slice(start, source.indexOf(close, start) + close.length);
};

// 1. The web's frames, order and pace.
assert(source.includes('private static final String[] BIRD_FLAP_ORDER = { "up", "mid", "down", "mid" };'), "The web's order of frames");
assert(source.includes("private static final long BIRD_FLAP_FRAME_MS = 125L;"), "The web's 125 ms a frame");
assert(source.includes('private static final String BIRD_FLAP_SUFFIX = "-flying-flap";'));
const icons = fs.readdirSync("app/src/main/assets/assets/map-icons");
const shapes = [...new Set(icons.map(name => /^(animal-.+)-flying-up\.png$/.exec(name)?.[1]).filter(Boolean))];
assert(shapes.length >= 5, "The duck, the goose and the three shared flight shapes are bundled");
for (const shape of shapes) for (const frame of ["up", "mid", "down"]) assert(icons.includes(`${shape}-flying-${frame}.png`), `${shape} is missing its ${frame} frame`);
assert(!icons.some(name => /-flying-flap/.test(name)), "No bundled file may take the flap picture's name");

// 2. What a build tells the page.
assert(bridge.includes('String asset = name.endsWith("-flying-flap") ? name.substring(0, name.length() - "flap".length()) + "up" : name;')
  && bridge.includes('activity.getAssets().open("assets/map-icons/" + asset + ".png")'), "A build has a shape's flap picture exactly when it bundles the shape's frames");

// 3. The pictures and the tick.
const keep = method("    private void keepBirdFlapFrame(Style style, String base, Bitmap right, Bitmap left) {");
assert(keep.includes('if (!"up".equals(frame) && !"mid".equals(frame) && !"down".equals(frame)) return;') && keep.includes("if (frames.size() < 3) return;"), "A shape gets its flap picture once all three frames are in");
assert(keep.includes('style.addImage(shape + BIRD_FLAP_SUFFIX, now[0]);') && keep.includes('style.addImage(shape + BIRD_FLAP_SUFFIX + "-left", now[1]);'), "Facing right and facing left");
assert(source.includes("keepBirdFlapFrame(style, base, normalized, mirrored);"), "The frames kept are the very pictures the map shows for the page's frame names");
assert(/birdFlapFrames\.clear\(\);\s+mapView\.post\(\(\) -> addBundledMapIconBatch\(style, assets, 0, 0\)\);/.test(source), "A new style starts its frames again");
const tick = method("    private void tickBirdWings() {");
assert(tick.includes("if (flappingBirdImages.length == 0 || !mapResumed) return;"), "No tick without a flapping bird named, or while paused");
assert(tick.includes("frame != birdFlapFrame && anyNearView(flappingBirds, BIRD_FLAP_VIEW_PAD)"), "A swap waits for a flapping bird on or near the screen");
assert(tick.includes("for (String image : flappingBirdImages) {") && tick.includes("if (now != null) style.addImage(image, now[left ? 1 : 0]);"), "Only the pictures the page names are swapped");
assert(/\n\s+\}\n\s+mapView\.postDelayed\(birdFlapTask, BIRD_FLAP_FRAME_MS\);\n    \}\n$/.test(tick), "The tick goes on whether or not it swapped");
assert(/BIRD_FLAP_VIEW_PAD = 0\.5f;/.test(source), "Half a screen of room round the view, as for the paddles");
const apply = method("    private void applyMovingFeaturesToStyle(boolean mayHold) {");
const roamingApply = method("    private void applyRoamingFeaturesToStyle(boolean mayHold) {");
assert(/\n        readFlappingBirds\(\);\n        lastMovingFeatureApplyAt = /.test(apply) && /mapView\.postInvalidateOnAnimation\(\);\n        readFlappingBirds\(\);\n    \}\n$/.test(roamingApply), "The birds are read again from each set applied");
const reading = method("    private void readFlappingBirds() {");
assert(/String text = roamingFeaturesJson\.contains\(BIRD_FLAP_SUFFIX\) \? roamingFeaturesJson\s+: movingFeaturesJson != null && movingFeaturesJson\.contains\(BIRD_FLAP_SUFFIX\) \? movingFeaturesJson : null;/.test(reading), "From the animals' own set where the page sends one, else from the markers");
assert(/if \(text != null\) \{\s+Object\[\] birds = flappingBirdsIn\(text\);\s+flappingBirdImages = \(String\[\]\) birds\[0\];\s+flappingBirds = \(double\[\]\) birds\[1\];\s+\} else \{\s+flappingBirdImages = new String\[0\];\s+flappingBirds = new double\[0\];\s+\}\s+if \(flappingBirdImages\.length > 0 && !wereFlapping\) tickBirdWings\(\);/.test(reading),
  "A set without the flap picture stops the tick; the first one with it starts the tick");
assert(source.includes("mapResumed = true; tickCanoePaddles(); tickBirdWings(); }") && source.includes("mapView.removeCallbacks(birdFlapTask); mapView.onPause(); }"), "The tick follows the map's pause and resume");

// 4. The reading of the page's marker text.
const scan = method("    static Object[] flappingBirdsIn(String json) {");
const feature = (coordinates, properties) => ({ type: "Feature", geometry: { type: "Point", coordinates }, properties });
const animal = (index, icon, flying) => feature([-72.5 - index / 50, 40.9 + index / 400], { native_kind: "wiki", native_key: `animal-${index}`, moving_kind: "animal", icon_key: icon, title: "Bird", label: "Bird", show_label: false, direction: "right", flying });
const walker = index => feature([-73.9 + index * 0.027, 40.6], { native_kind: "wiki", native_key: `person-${index}`, moving_kind: "biography", icon_key: "nli-icon-person-biography-marker", title: `Person ${index}`, label: `Person ${index}`, on_water: index % 2 === 0, motion_phase: "moving" });
const asPage = features => JSON.stringify({ type: "FeatureCollection", features });
const duck = "nli-icon-animal-american-black-duck-flying-flap";
const cases = {
  "the page's shape": asPage([...Array.from({ length: 51 }, (_, index) => walker(index)), animal(0, "nli-icon-animal-white-tailed-deer", false), animal(1, duck, true),
    animal(2, "nli-icon-animal-flight-gull-flying-flap-left", true), animal(3, `${duck}`, true), animal(4, "nli-icon-animal-osprey-nest", false), feature([-72, 41], { moving_kind: "dog", icon_key: "nli-icon-dog-moving-icon" })]),
  "a page that names frames": asPage([animal(0, "nli-icon-animal-american-black-duck-flying-up", true), animal(1, "nli-icon-animal-flight-bird-flying-mid-left", true)]),
  "the last marker only": asPage([walker(0), animal(1, `${duck}-left`, true)]),
  "no markers": asPage([]),
  "a height in the point": asPage([feature([-72.6, 40.8, 3], { icon_key: duck, flying: true })]),
  "spaced text": JSON.stringify({ type: "FeatureCollection", features: [animal(1, duck, true)] }, null, 1)
};
const expected = name => {
  const birds = JSON.parse(cases[name]).features.filter(item => /-flying-flap(-left)?$/.test(item.properties.icon_key || ""));
  const places = ["a height in the point", "spaced text"].includes(name) ? "null" : birds.flatMap(item => item.geometry.coordinates).join(" ");
  // Text the page never writes (spaced) names no picture: the bird keeps the frame it has.
  return `${name === "spaced text" ? "" : [...new Set(birds.map(item => item.properties.icon_key))].join(",")}|${places}`;
};
const javac = [process.env.JAVA_HOME && path.join(process.env.JAVA_HOME, "bin", "javac"), "javac"].filter(Boolean)
  .find(command => spawnSync(command, ["-version"], { stdio: "ignore" }).status === 0);
if (!javac) {
  assert(!process.env.CI, "The release runner must have javac so that flappingBirdsIn is run");
  console.log("Bird wings: the frames, the bridge and the tick hold. No javac here, so flappingBirdsIn was not run (the release runner runs it).");
} else {
  const folder = fs.mkdtempSync(path.join(os.tmpdir(), "bird-wings-"));
  const names = Object.keys(cases);
  names.forEach((name, index) => fs.writeFileSync(path.join(folder, `case-${index}.json`), cases[name]));
  fs.writeFileSync(path.join(folder, "BirdScan.java"), `import java.nio.file.*;
public class BirdScan {
  private static final String BIRD_FLAP_SUFFIX = "-flying-flap";
${scan}
  public static void main(String[] files) throws Exception {
    for (String file : files) {
      Object[] found = flappingBirdsIn(new String(Files.readAllBytes(Paths.get(file)), "UTF-8"));
      StringBuilder line = new StringBuilder(String.join(",", (String[]) found[0])).append('|');
      double[] places = (double[]) found[1];
      if (places == null) line.append("null"); else for (int i = 0; i < places.length; i++) line.append(i > 0 ? " " : "").append(places[i]);
      System.out.println(line);
    }
  }
}
`);
  execFileSync(javac, ["-d", folder, path.join(folder, "BirdScan.java")], { stdio: "pipe" });
  const java = javac.replace(/javac(\.exe)?$/, "java$1");
  const lines = execFileSync(java, ["-cp", folder, "BirdScan", ...names.map((_, index) => path.join(folder, `case-${index}.json`))], { encoding: "utf8" }).trim().split(/\r?\n/);
  names.forEach((name, index) => {
    const [images, places] = lines[index].split("|");
    const [wantImages, wantPlaces] = expected(name).split("|");
    assert.equal(images, wantImages, `${name}: the pictures named`);
    if (wantPlaces === "null") assert.equal(places, "null", `${name}: the places are not known`);
    else assert.deepEqual(places.split(" ").filter(Boolean).map(Number), wantPlaces.split(" ").filter(Boolean).map(Number), `${name}: the birds' places`);
  });
  fs.rmSync(folder, { recursive: true, force: true });
  console.log(`Bird wings: the frames, the bridge and the tick hold, and flappingBirdsIn read ${names.length} marker texts as a full parse does.`);
}
