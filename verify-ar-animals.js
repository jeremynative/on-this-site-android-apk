// Animals come by in AR once the phone sees it is outdoors: those of the land on the ground, birds in the sky (Jeremy,
// 2026-12-25). This plays every kind's visit with the app's own code (scripts/VerifyArAnimals.java) and holds what makes
// it work outside: AR looks for the sky by itself, and each animal has its model, its card and where that was written down.
// Needs a JDK.
const fs = require("node:fs"), os = require("node:os"), path = require("node:path"), assert = require("node:assert/strict"), { spawnSync } = require("node:child_process");
const source = "app/src/main/java/com/nativelongisland/onthissite/", read = name => fs.readFileSync(source + name, "utf8").replace(/\r\n/g, "\n");
const activity = read("ArActivity.java"), animals = read("ArAnimals.java"), models = "app/src/main/assets/ar/animals/";
const method = from => { const at = activity.indexOf(from), end = activity.indexOf("\n    }\n", at); assert(at > 0 && end > at, `Not found: ${from}`); return activity.slice(at, end); };

// The scene labels ran only while the archer was out until 2026-12-25, so nothing that waits for the outdoors ever came.
// Since 2026-12-25 they stay on 90 s after the last need (each change configures ARCore again, which held a frame).
const skyMask = method("    private void updateSkyMask(");
assert(/boolean wantedNow = masked \|\| lookingForSky\(\);/.test(skyMask) && /boolean wanted = wantedNow \|\| \(skyLabelsWanted && /.test(skyMask),
  "The camera looks for the sky by itself, not only while something flies, and keeps looking a while.");
assert(method("    private void lookForSky(").includes("skyLabelsRefused") && method("    private void startLight(").includes("TYPE_LIGHT"), "A phone without scene labels knows the outdoors by the daylight.");
assert(/!outdoors\(\) && !quick/.test(method("    private void collectAnimals(")) && /!outdoors\(\) && !quick/.test(method("    private boolean animalsWelcome(")), "Animals come only outdoors.");
assert(animals.includes("draw.skyOnly = true;"), "Birds keep to the sky, behind trees and roofs.");

const kinds = animals.slice(animals.indexOf("KINDS = {"), animals.indexOf("\n    };", animals.indexOf("KINDS = {"))).split(/\n        new Kind\(/).slice(1).map(text => {
  const [, key, name, file] = /^"([^"]+)", "([^"]+)", "([^"]+)"/.exec(text), numbers = call => new RegExp(`\\.${call}\\(([^)]*)\\)`).exec(text)?.[1].split(",").map(one => parseFloat(one));
  const walks = numbers("walks"), circles = numbers("circles"), crosses = numbers("crosses");
  const ways = walks ? [0, walks[0], walks[1], walks[2], walks[3], 12, 28, 8, 1, 80] : circles ? [1, circles[0], circles[1], 0, 1.6, circles[2], circles[3], circles[4], 1, 55] : [2, crosses[0], crosses[1], 0, 1.6, crosses[2], crosses[3], 8, crosses[4], 80];
  return { key, name, file, text, sky: !walks, ways };
});
assert(kinds.filter(kind => kind.sky).length >= 7 && kinds.filter(kind => !kind.sky).length >= 8, "Animals of the land and of the sky.");
for (const kind of kinds) {
  assert(fs.existsSync(`${models}${kind.file}.bin`), `${kind.key}: no model.`);
  assert(kind.sky === kind.file.endsWith("-fly"), `${kind.key}: a bird in the sky flies, an animal on the ground walks.`);
  assert(kind.sky ? /\.says\("Look up: /.test(kind.text) : /\.says\("(A|An) .* ahead of you"/.test(kind.text), `${kind.key}: its notice says where to look.`);
  assert(/CATALOGUE|DICTIONARY|JEFFERSON|Newsday|\(19\d\d\)|, 19\d\d\)/.test(kind.text.slice(-420)), `${kind.key}: its card says where that was written down.`);
}
assert.equal(fs.readdirSync(models).length, kinds.length, "Every model is one of the animals.");

const local = [process.env.JAVA_HOME, "../.tools/jdk-17"].filter(Boolean).map(home => path.join(home, "bin")).find(bin => fs.existsSync(path.join(bin, process.platform === "win32" ? "javac.exe" : "javac")));
const tool = name => local ? path.join(local, name) : name, out = fs.mkdtempSync(path.join(os.tmpdir(), "ar-animals-"));
const run = (name, args) => { const done = spawnSync(tool(name), args, { encoding: "utf8" }); if (done.error || done.status) { console.error(done.stdout || "", done.stderr || "", done.error || ""); process.exit(1); } return done.stdout; };
run("javac", ["-encoding", "UTF-8", "-d", out, source + "ArAnimalShape.java", source + "ArAnimalVisit.java", "scripts/VerifyArAnimals.java"]);
console.log(run("java", ["-Dfile.encoding=UTF-8", "-cp", out, "com.nativelongisland.onthissite.VerifyArAnimals", models, ...kinds.map(kind => [kind.file, ...kind.ways].join())]).trim().split("\n").at(-1));
