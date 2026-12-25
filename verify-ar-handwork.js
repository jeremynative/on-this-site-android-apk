// The things made by hand in AR's Place drawer (ArHandwork): every one has its shape, picture, drawer picture and words, its
// size in the code is its shape's own (the ring, the tap box and the name's height come from it), and its shape reads whole.
// Refresh them from the website with scripts/copy-handwork.py.
const assert = require("assert");
const fs = require("fs");
const path = require("path");

const folder = path.join(__dirname, "app/src/main/assets/ar/handwork");
const code = fs.readFileSync(path.join(__dirname, "app/src/main/java/com/nativelongisland/onthissite/ArHandwork.java"), "utf8");
const words = JSON.parse(fs.readFileSync(path.join(folder, "words.json"), "utf8"));
const things = [...code.matchAll(/new Thing\("([a-z-]+)", (?:MADE|WAMPUM), "([^"]+)", "([^"]+)", (true|false), ([\d.]+)f, ([\d.]+)f, ([\d.]+)f, "[^"]+"\)/g)];
assert.strictEqual(things.length, 14, "fourteen things");
assert.deepStrictEqual(things.map((thing) => thing[1]).sort(), Object.keys(words).sort(), "each thing has its words");
for (const [, key, , , lies, wide, tall, deep] of things) {
  const said = words[key];
  for (const part of ["kicker", "title", "size", "text", "more", "credit"]) assert(said[part] && said[part].trim(), `${key} has its ${part}`);
  assert(/^(Size: |Shown at ).+\.$/.test(said.size), `${key}'s size reads as a sentence: ${said.size}`);
  assert(!/sacred|burial|grave|skw[aá]/i.test(Object.values(said).join(" ")), `${key}'s words`);
  const raw = fs.readFileSync(path.join(folder, `${key}.bin`));
  const length = raw.readUInt32LE(0);
  const head = JSON.parse(raw.toString("utf8", 4, 4 + length));
  assert.strictEqual(head.parts.length, 1, `${key} is one part`);
  const [part] = head.parts;
  const base = 4 + length;
  assert(!part.wide && part.points < 65536, `${key}'s corners fit short indices`);
  assert(base + part.i + part.triangles * 6 <= raw.length, `${key}'s file is whole`);
  for (let i = 0; i < part.triangles * 3; i++) assert(raw.readUInt16LE(base + part.i + i * 2) < part.points, `${key} points at its own corners`);
  const reach = head.high.map((high, axis) => high - head.low[axis]);
  const [across, up, towards] = lies === "true" ? [reach[0], reach[2], reach[1]] : reach;
  for (const [name, coded, real] of [["wide", wide, across], ["tall", tall, up], ["deep", deep, towards]]) {
    assert(Math.abs(Number(coded) - real) < 0.006, `${key} is ${real.toFixed(3)} m ${name}, the code says ${coded}`);
  }
  for (const file of [`${key}.webp`, `${key}-tile.webp`]) {
    assert.strictEqual(fs.readFileSync(path.join(folder, file)).toString("latin1", 8, 12), "WEBP", `${file} is a WebP picture`);
  }
}
console.log(`AR handwork verified: ${things.length} things, each with its shape, pictures, size and words.`);
