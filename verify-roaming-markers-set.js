// An animal crossing the view moves at every tick of the page (a bird in flight, a deer or a turkey on its way, the
// whale), and each move gave the map all 80 markers again: nine sets a second, each parsed, laid out and drawn, for
// as long as any was in view, which at the whole-island view is always. The page now sends the animals, dog, whale
// and ship in a set of their own (syncNativeMapRoamingFeatures) and the people only when one of them changes.
// Tablet, East End view, same build: 199% -> 169% of one core with the page that uses it. This holds what keeps the
// map looking and answering the same:
//   1. the set's source is drawn by twins of the very layers that draw those markers from the markers' source
//      (one definition each, used twice), each twin directly above its original, so the stacking by kind is as before;
//   2. a tap, the touch regions and the profile map's hiding count the twins wherever they count the originals;
//   3. the set is given to the map when its text changes, and kept back by the markers' own rule (view still, none
//      of them near) until the view moves; a new style starts with the latest set;
//   4. a page that never calls the method leaves the set empty and its animals among the markers, drawn as before.
const assert = require("node:assert/strict");
const fs = require("node:fs");

const read = file => fs.readFileSync(file, "utf8").replace(/\r\n/g, "\n");
const source = read("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java");
const bridge = read("app/src/main/java/com/nativelongisland/onthissite/AppBridge.java");
const activity = read("app/src/main/java/com/nativelongisland/onthissite/MainActivity.java");
const method = (signature, close = "\n    }\n") => {
  const start = source.indexOf(signature);
  assert(start >= 0, `${signature} is missing`);
  return source.slice(start, source.indexOf(close, start) + close.length);
};
const count = (text, part) => text.split(part).length - 1;

// 1. One definition for each layer, used for both sources, twin directly above original.
const twins = [["movingAnimalLayer", '"nli-moving-dog-icons"', "ROAMING_ANIMAL_LAYER_ID"], ["movingWhaleLayer", '"nli-moving-whale-icons"', "ROAMING_WHALE_LAYER_ID"],
  ["movingShipLayer", '"nli-moving-ship-icons"', "ROAMING_SHIP_LAYER_ID"], ["movingLabelLayer", '"nli-moving-feature-labels"', "ROAMING_LABEL_LAYER_ID"]];
// (Whatever moves stands under the names of the places; only its own name stands over them. Jeremy, 2026-12-29.)
const order = twins.map(([make, original, twin]) => [[original, "MOVING"], [twin, "ROAMING"]].map(([id, kind]) => { const layer = `${make}(${id}, ${kind}_FEATURE_SOURCE_ID)`; return make === "movingLabelLayer" ? `            style.addLayer(${layer});\n` : `            style.addLayerBelow(${layer}, NAMES_BEGIN_LAYER_ID);\n`; }).join("")).join("");
assert(source.includes(order), "Each twin is added directly after its original, in the originals' order: animals and dog, whale, ship, names");
assert(source.includes('NAMES_BEGIN_LAYER_ID = "nli-territory-labels"') && source.indexOf('new SymbolLayer("nli-territory-labels"') < source.indexOf('new SymbolLayer("nli-map-labels"') && source.indexOf('new SymbolLayer("nli-map-labels"') < source.indexOf('new SymbolLayer("nli-site-point-labels"'), "every name of a place stands over them");
assert(/style\.addLayerBelow\(new SymbolLayer\(MY_FIGURE_LAYER_ID,[^;]*NAMES_BEGIN_LAYER_ID\);\s*style\.addLayer\(new SymbolLayer\(MY_FIGURE_WORDS_LAYER_ID,/.test(source), "one's own character stands under the names, what it says over them");
for (const [make] of twins) {
  assert.equal(count(source, `${make}(`), 3, `${make} is defined once and used twice`);
  assert(method(`    private static SymbolLayer ${make}(String id, String source) {`).includes("return new SymbolLayer(id, source)"), `${make} builds the layer for the source it is given`);
}
assert.equal(count(source, "ROAMING_FEATURE_SOURCE_ID)"), 5, "The roaming source has the four twins and its own look-up, no other layer");
assert(method("    private static SymbolLayer movingAnimalLayer(String id, String source) {").includes('Expression.eq(Expression.get("moving_kind"), Expression.literal("dog")),\n                Expression.eq(Expression.get("moving_kind"), Expression.literal("animal"))'));
assert(method("    private static SymbolLayer movingLabelLayer(String id, String source) {").includes('Expression.eq(Expression.get("show_label"), Expression.literal(true))'), "The dog's name shows by the same rule");

// 2. Wherever the originals are counted.
assert(/"nli-moving-dog-icons", ROAMING_ANIMAL_LAYER_ID,\n\s+"nli-moving-whale-icons", ROAMING_WHALE_LAYER_ID,\n\s+"nli-moving-ship-icons", ROAMING_SHIP_LAYER_ID\n\s+\);/.test(source), "A tap finds an animal, the whale or the ship in either source");
assert.equal(count(source, '"nli-moving-dog-icons", "nli-moving-whale-icons", "nli-moving-ship-icons",\n                ROAMING_LABEL_LAYER_ID, ROAMING_ANIMAL_LAYER_ID, ROAMING_WHALE_LAYER_ID, ROAMING_SHIP_LAYER_ID,'), 2, "Both lists of layers that take touches name the twins");
for (const twin of ["ROAMING_ANIMAL_LAYER_ID", "ROAMING_WHALE_LAYER_ID", "ROAMING_SHIP_LAYER_ID", "ROAMING_LABEL_LAYER_ID"]) {
  assert(source.includes(`setLayerVisibility(style, ${twin}, !profileMode);`), `${twin} is hidden on the profile map like its original`);
}

// 3. Given, kept back, and started again with a style.
const update = method("    void updateRoamingFeatures(String featuresJson) {");
assert(update.includes("if (featuresJson == null || featuresJson.isEmpty() || featuresJson.length() > 128 * 1024) return;") && update.includes("roamingFeaturesJson = featuresJson;") && update.includes("applyRoamingFeaturesToStyle(true);"));
const apply = method("    private void applyRoamingFeaturesToStyle(boolean mayHold) {");
assert(/if \(roamingFeaturesJson\.equals\(appliedRoamingFeaturesJson\)\) \{\s+roamingFeaturesHeld = false;\s+return;\s+\}/.test(apply), "The same text again changes nothing on the map");
assert(apply.includes("double[] positions = movingPositionsIn(roamingFeaturesJson);")
  && /if \(mayHold && !cameraMoving && !nativeGestureInProgress\(\) && positions != null && appliedRoamingPositions != null\s+&& !anyNearView\(positions, MOVING_FEATURE_VIEW_PAD\) && !anyNearView\(appliedRoamingPositions, MOVING_FEATURE_VIEW_PAD\)\) \{\s+roamingFeaturesHeld = true;\s+return;\s+\}/.test(apply),
  "Kept back by the markers' own rule: the view still and none of the set, new or shown, within a screen of it");
assert(/source\.setGeoJson\(withNearPictures\(roamingFeaturesJson\)\);[\s\S]+appliedRoamingFeaturesJson = roamingFeaturesJson;\s+appliedRoamingPositions = positions;/.test(apply), "What was given is what is remembered");
assert(/private void applyHeldMovingFeatures\(\) \{\s+if \(movingFeaturesHeld\) applyMovingFeaturesToStyle\(false\);\s+if \(roamingFeaturesHeld\) applyRoamingFeaturesToStyle\(false\);\s+\}/.test(source), "A kept-back set goes onto the map the moment the view moves, with the markers");
assert(/addSource\(style, ROAMING_FEATURE_SOURCE_ID, roamingFeaturesJson\);\s+appliedRoamingFeaturesJson = roamingFeaturesJson;\s+appliedRoamingPositions = null;\s+roamingFeaturesHeld = false;/.test(source), "A new style starts with the latest set");

// 4. The bridge, and a page that does not use it.
assert(/@JavascriptInterface\s+public void syncNativeMapRoamingFeatures\(String token, String featuresJson\) \{\s+if \(!activity\.validBridgeToken\(token\)\) return;\s+activity\.runOnUiThread\(\(\) -> activity\.syncNativeMapRoamingFeatures\(featuresJson\)\);\s+\}/.test(bridge), "The page's method, behind the bridge's token like the markers'");
assert(/void syncNativeMapRoamingFeatures\(String featuresJson\) \{\s+if \(!nativeMapEnabled \|\| nativeMapController == null\) return;\s+nativeMapController\.updateRoamingFeatures\(featuresJson\);\s+\}/.test(activity));
assert(source.includes("private String roamingFeaturesJson = EMPTY_FEATURE_COLLECTION;"), "Empty until a page sends a set: its animals are then among the markers, drawn by the originals");
assert.equal(count(source, "roamingFeaturesJson = "), 2, "Only the page's set changes the text");

console.log("The animals' own set: four twin layers above their originals, counted for taps, touches and the profile map, given and kept back by the markers' rule.");
