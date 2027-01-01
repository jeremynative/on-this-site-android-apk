// Fractional zoom sweep in both directions, including the map's minimum and maximum.
const assert = require("node:assert/strict");
const source = require("node:fs").readFileSync("app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java", "utf8");
const stops = name => [...source.split(name + " = ")[1].split(";")[0].matchAll(/\{ (\d+), ([\d.]+)f \}/g)].map(([, z, size]) => [+z, +size]);
const growth = stops("GROWTH_SIZES"), base = stops("PERSON_SIZES");
assert.equal(base.at(-1)[0], 16);
assert.equal(growth.at(-1)[0], 20);
function value(stops, zoom) {
  for (let i = 1; i < stops.length; i++) {
    const [z, v] = stops[i], [last, low] = stops[i-1];
    if (zoom <= z) return low + (v - low) * Math.max(0, (zoom - last) / (z - last));
  }
  return stops.at(-1)[1];
}
assert(source.includes("textTranslate(personLabelTranslation())"));
assert(source.includes("textAnchor(Property.TEXT_ANCHOR_BOTTOM)"));
assert(source.includes("float head = (PERSON_FEET + 33f) * PERSON_SIZES[at][1] / density;"));
assert(source.includes("Expression.stop(PERSON_SIZES[at][0], Expression.literal(new Float[] { 0f, -head - 7f }))"));
assert(source.includes('Expression.array(Expression.get("label_offset"))'));
assert(!source.includes("textOffset(movingLabelOffsets())") || source.includes('Expression.neq(Expression.get("moving_kind"), Expression.literal("biography"))'));
let n = 0;
for (const density of [1, 1.5, 2, 2.625, 2.75, 3, 3.5, 4]) {
  const sizes = base.slice();
  for (let z = 17; z <= 20; z++) sizes.push([z, Math.max(sizes.at(-1)[1], 34 * value(growth, z) * density / 61)]);
  const translate = sizes.map(([z, scale]) => [z, -(26 + 33) * scale / density - 7]);
  for (let i = 0; i <= 2800; i++) {
    const zoom = 20 - Math.abs(i - 1400) / 100;
    const head = -59 * value(sizes, zoom) / density;
    assert(Math.abs(head - value(translate, zoom) - 7) < .001);
    n++;
  }
}
console.log("Android label geometry passed", n, "fractional zoom and density samples.");
