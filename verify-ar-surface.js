// A sticker being placed in AR lies flat and still on what the phone is aimed at. Its tilt once came from the few depth
// readings round one point, a guess that changes every picture on a plain sign, so it spun, lay down and jumped nearer
// (Jeremy's video, 2026-12-23). ArSurface reads a whole patch and holds it; this tries it on made-up depth pictures like
// the video's (scripts/VerifyArSurface.java) and checks that AR's placing goes through it. Needs a JDK.
const fs = require("node:fs"), os = require("node:os"), path = require("node:path"), assert = require("node:assert/strict"), { spawnSync } = require("node:child_process");
const source = "app/src/main/java/com/nativelongisland/onthissite/", java = fs.readFileSync(source + "ArActivity.java", "utf8").replace(/\r\n/g, "\n");
const method = from => { const at = java.indexOf(from), end = java.indexOf("\n    }\n", at); assert(at > 0 && end > at, `Not found: ${from}`); return java.slice(at, end); };

assert(/Aim aim = flat \? steadyAim\(/.test(method("    private void placeChosen(")), "What lies flat is placed on the surface held steady.");
const preview = method("    private void collectPlaced(");
assert(/Aim aim = flat \? steadyAim\(/.test(preview) && preview.includes("if (flat) easedAim("), "The preview shows the surface held steady, eased.");
assert(method("    private void settleArrows(").includes("settleFlat(frame, viewProjection, eye, lying)"), "A sticker put on is turned flat once its surface is seen better.");
// A wall with little to see on it seems to face the visitor in the smoothed depth (0.1.938, "it just stays pointed too directly back at the user").
const look = method("    private FlatLook lookFlat(");
assert(look.indexOf("planeUnder(") > 0 && look.indexOf("ArSurface.MEASURED") > look.indexOf("planeUnder(") && look.indexOf("ArSurface.SHOWN") > look.indexOf("ArSurface.MEASURED"), "A wall's slant comes from a detected plane first, then measured points, then the smoothed depth.");
assert(look.includes("ArSurface.join("), "The smoothed depth is looked at over most of the view too.");

const local = [process.env.JAVA_HOME, "../.tools/jdk-17"].filter(Boolean).map(home => path.join(home, "bin")).find(bin => fs.existsSync(path.join(bin, process.platform === "win32" ? "javac.exe" : "javac")));
const tool = name => local ? path.join(local, name) : name, out = fs.mkdtempSync(path.join(os.tmpdir(), "ar-surface-"));
const run = (name, args) => { const done = spawnSync(tool(name), args, { encoding: "utf8" }); if (done.error || done.status) { console.error(done.stdout || "", done.stderr || "", done.error || ""); process.exit(1); } return done.stdout; };
run("javac", ["-encoding", "UTF-8", "-d", out, source + "ArPlacement.java", source + "ArSurface.java", "scripts/VerifyArSurface.java"]);
console.log(run("java", ["-Dfile.encoding=UTF-8", "-cp", out, "com.nativelongisland.onthissite.VerifyArSurface"]).trim().split("\n").at(-1));
