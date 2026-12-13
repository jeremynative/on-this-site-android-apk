// The native map swaps the canoe's paddle picture every 150 ms, and each swap makes the map lay out and draw
// again. Canoes are being paddled somewhere on the island at all times (13 to 20 of them in the page's markers on
// 2026-12-13), so the swaps kept the map drawing at rest wherever the visitor was looking: on a tablet the app at
// rest used 181% of one core at town level and 80% zoomed in close with no canoe near; 105% and 60% without the
// swaps. Since APK PR 379 the swap is left out while no travelling canoe is on the screen or within half a screen.
// This holds what makes that invisible:
//   1. only the canoe layer shows the swapped picture, and only for a marker on the water that is travelling;
//   2. the tick goes on every 150 ms and swaps whenever a travelling canoe is near, or whenever that isn't known;
//   3. paddlingCanoesIn reads the same canoes out of the page's marker text as a full parse does (run with javac
//      where there is one: the release runner has it), and answers "not known" for text in another shape.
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

// 1. The swapped picture's only user.
assert.equal((source.match(/Expression\.literal\(CANOE_PADDLING_IMAGE\)/g) || []).length, 1, "One layer shows the paddling picture");
const layer = source.slice(source.indexOf('new SymbolLayer("nli-moving-biography-canoes"'), source.indexOf("Expression.literal(CANOE_PADDLING_IMAGE)"));
assert(layer.includes('Expression.eq(Expression.get("on_water"), Expression.literal(true))'), "The canoe layer shows markers on the water");
assert(layer.includes('Expression.eq(Expression.get("motion_phase"), Expression.literal("moving"))'), "The paddling picture is for a travelling canoe");
assert.equal((source.match(/style\.addImage\(CANOE_PADDLING_IMAGE/g) || []).length, 2, "The picture is swapped in one place (right and left)");

// 2. The tick.
const tick = method("    private void tickCanoePaddles() {");
assert(tick.includes("if (!canoesOnWater || !mapResumed) return;"));
assert(tick.includes("&& paddlingCanoeNearView()) showCanoePaddleFrame(map.getStyle());"), "The swap waits for a travelling canoe near the view");
assert(/showCanoePaddleFrame\(map\.getStyle\(\)\);\n\s+mapView\.postDelayed\(canoePaddleTask, CANOE_PADDLE_FRAME_MS\);/.test(tick), "The tick goes on whether or not it swapped");
assert(method("    private boolean paddlingCanoeNearView() {").includes("return anyNearView(paddlingCanoes, CANOE_PADDLE_VIEW_PAD);"), "The canoes are tested against the view");
const near = method("    private boolean anyNearView(double[] places, float pad) {");
assert(near.includes("if (places == null) return true;"), "Not known means a canoe may be anywhere");
assert(near.includes("if (places.length == 0) return false;"));
assert(near.includes("if (map == null || width <= 0 || height <= 0) return true;"));
assert(/catch \(RuntimeException error\) \{\s+return true;/.test(near), "A failed projection means a canoe may be anywhere");
assert(near.includes("point.x >= -padX && point.x <= width + padX && point.y >= -padY && point.y <= height + padY"));
assert(/CANOE_PADDLE_VIEW_PAD = 0\.5f;/.test(source), "Half a screen of room round the view");
assert(source.includes('paddlingCanoes = anyCanoe ? paddlingCanoesIn(movingFeaturesJson) : new double[0];'), "The canoes are read from each set of markers applied");

// 3. The reading of the page's marker text.
const scan = method("    static double[] paddlingCanoesIn(String json) {");
const feature = (coordinates, properties) => ({ type: "Feature", geometry: { type: "Point", coordinates }, properties });
const walker = (index, phase, water) => feature([-73.9 + index * 0.027, 40.6 + (index % 9) * 0.05], {
  native_kind: "wiki", native_key: `person-${index}`, moving_kind: "biography", icon_key: "nli-icon-person-biography-marker",
  title: `Person ${index}`, label: `Person ${index}\nwalking, to [a place]`, show_label: index % 2 === 0, motion_opacity: 1,
  motion_phase: phase, direction: index % 2 ? "left" : "right", display_offset: [0, index % 3], on_water: water, followed: false
});
const asPage = features => JSON.stringify({ type: "FeatureCollection", features });
const page = Array.from({ length: 51 }, (_, index) => walker(index, ["moving", "resting", "arriving"][index % 3], index % 4 === 0))
  .concat(Array.from({ length: 19 }, (_, index) => feature([-72.5 - index / 50, 40.9], { native_kind: "wiki", native_key: `animal-${index}`, moving_kind: "animal", icon_key: "nli-icon-animal-duck", title: "Duck", label: "Duck", show_label: false, direction: "left", flying: index % 2 === 0 })));
const cases = {
  "the page's shape, 70 markers": asPage(page),
  "no canoe travelling": asPage([walker(0, "resting", true), walker(1, "moving", false)]),
  "the last marker only": asPage([walker(0, "moving", false), feature([1e-7, -40.5], { motion_phase: "moving", on_water: true })]),
  "forty canoes": asPage(Array.from({ length: 40 }, (_, index) => walker(index, "moving", true))),
  "no markers": asPage([]),
  "spaced text": JSON.stringify({ type: "FeatureCollection", features: [walker(0, "moving", true)] }, null, 1),
  "a height in the point": asPage([feature([-72.6, 40.8, 3], { motion_phase: "moving", on_water: true })])
};
const notKnown = new Set(["no markers", "spaced text", "a height in the point"]);
const expected = text => JSON.parse(text).features.filter(item => item.properties.on_water === true && item.properties.motion_phase === "moving").flatMap(item => item.geometry.coordinates);

const javac = [process.env.JAVA_HOME && path.join(process.env.JAVA_HOME, "bin", "javac"), "javac"].filter(Boolean)
  .find(command => spawnSync(command, ["-version"], { stdio: "ignore" }).status === 0);
if (!javac) {
  assert(!process.env.CI, "The release runner must have javac so that paddlingCanoesIn is run");
  console.log("Canoe paddles: the layer and the tick hold. No javac here, so paddlingCanoesIn was not run (the release runner runs it).");
} else {
  const folder = fs.mkdtempSync(path.join(os.tmpdir(), "canoe-paddles-"));
  const names = Object.keys(cases);
  names.forEach((name, index) => fs.writeFileSync(path.join(folder, `case-${index}.json`), cases[name]));
  fs.writeFileSync(path.join(folder, "CanoeScan.java"), `import java.nio.file.*;
public class CanoeScan {
${scan}
  public static void main(String[] files) throws Exception {
    for (String file : files) {
      double[] found = paddlingCanoesIn(new String(Files.readAllBytes(Paths.get(file)), "UTF-8"));
      StringBuilder line = new StringBuilder();
      if (found == null) line.append("null"); else for (double value : found) line.append(value).append(' ');
      System.out.println(line.toString().trim());
    }
  }
}
`);
  execFileSync(javac, ["-d", folder, path.join(folder, "CanoeScan.java")], { stdio: "pipe" });
  const java = javac.replace(/javac(\.exe)?$/, "java$1");
  const lines = execFileSync(java, ["-cp", folder, "CanoeScan", ...names.map((_, index) => path.join(folder, `case-${index}.json`))], { encoding: "utf8" }).replace(/\r/g, "").split("\n");
  let canoes = 0;
  names.forEach((name, index) => {
    if (notKnown.has(name)) return assert.equal(lines[index], "null", `"${name}" must be answered as not known`);
    const want = expected(cases[name]);
    const got = lines[index] === "" ? [] : lines[index].split(" ").map(Number);
    assert.deepEqual(got, want, `paddlingCanoesIn differs from a full parse for "${name}"`);
    canoes += want.length / 2;
  });
  fs.rmSync(folder, { recursive: true, force: true });
  console.log(`Canoe paddles: the layer and the tick hold, and paddlingCanoesIn reads the same ${canoes} canoes as a full parse in ${names.length - notKnown.size} sets of markers (${notKnown.size} odd shapes answered as not known).`);
}
