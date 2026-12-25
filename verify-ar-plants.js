// The native plants as pieces to set down in AR (Jeremy, 2026-12-25: "make that part of the admin draw to have those available for
// placement, and also as possible rewards for users who spend their beads to get those stickers too"): every plant that grows
// beside the visitor (ArPlants) is in the Place drawer too, each look with its picture, and is owned as one sticker, "plant:<key>",
// the id the website's STICKERS sell it under.
const assert = require("node:assert/strict"), fs = require("node:fs");
const source = "app/src/main/java/com/nativelongisland/onthissite/", read = name => fs.readFileSync(source + name, "utf8").replace(/\r\n/g, "\n");
const place = read("ArPlace.java"), plants = read("ArPlants.java"), activity = read("ArActivity.java"), folder = "app/src/main/assets/ar/plants/";
// The website's stickers, in the order of its STICKERS (shared-wampum.js and support/engagement-service.js).
const sold = "shadbush strawberry beach-plum blueberry huckleberry blackberry elderberry chokecherry grape cranberry milkweed cattail white-pine sassafras spicebush mint pokeweed".split(" ");
const species = [...plants.matchAll(/new Species\("([a-z-]+)"/g)].map(found => found[1]);
assert.deepEqual([...species].sort(), [...sold].sort(), "Every plant is one of the website's stickers.");
assert(place.includes('"plant:" + plant.key + ":" + plant.stages[i].file()'), "Each look of a plant is a piece in the drawer.");
assert(/String family\(\) \{\n\s+if \(kind == Kind\.PLANT\) return id\.substring\(0, id\.lastIndexOf\(':'\)\);/.test(place), "All looks of a plant come with its one sticker.");
let looks = 0;
for (const key of species) {
  const cards = fs.readdirSync(folder).filter(name => name.startsWith(`${key}-`) && name.endsWith("-card.webp"));
  assert(cards.length > 0, `${key} has its pictures.`);
  looks += cards.length;
}
assert(activity.includes("addPlacedPlantDraws("), "A plant set down is drawn as the plant itself.");
console.log(`AR plants verified: ${species.length} stickers, ${looks} looks to set down.`);
