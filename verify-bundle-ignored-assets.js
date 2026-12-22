// Files that app/build.gradle's ignoreAssetsPattern leaves out of the APK must not be needed by anything inside it.
// When the app runs from its bundled copy, MainActivity.bundledAppResponse serves /assets/... addresses from the
// APK by path, so a packaged page or script that names a left-out file would get nothing, offline, with no error
// at build time. This check fails the release when:
//   1. a packaged page, script or style sheet names a left-out file;
//   2. the app's own code (Java) names one;
//   3. a packaged page asks for a local script or style sheet that is not packaged.
//   node verify-bundle-ignored-assets.js
const fs = require("fs");
const path = require("path");

const root = __dirname;
const assetsRoot = path.join(root, "app", "src", "main", "assets");
const javaRoot = path.join(root, "app", "src", "main", "java");
const gradle = fs.readFileSync(path.join(root, "app", "build.gradle"), "utf8");
const patternMatch = gradle.match(/ignoreAssetsPattern\s*=\s*"([^"]+)"/);
if (!patternMatch) throw new Error("app/build.gradle no longer sets ignoreAssetsPattern.");

// aapt's pattern: entries split by ":", "!" marks one that is silently skipped, "*" is a wildcard, matched against
// each file or folder name without regard to case. ".*" (hidden files) is aapt's own default and is not ours.
const entries = patternMatch[1].split(":").map(entry => entry.replace(/^!/, "")).filter(entry => entry && entry !== ".*");
const ours = entries.filter(entry => /\.(html|js|css|json|geojson)$/i.test(entry));
const toRegExp = entry => new RegExp(`^${entry.split("*").map(part => part.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")).join(".*")}$`, "i");
const ignored = [...entries, ".*"].map(toRegExp);
const isIgnored = name => ignored.some(pattern => pattern.test(name));

function walk(dir, list = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (isIgnored(entry.name)) { if (entry.isFile()) list.push({ file: path.join(dir, entry.name), packaged: false }); continue; }
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, list);
    else list.push({ file: full, packaged: true });
  }
  return list;
}

const files = walk(assetsRoot);
const packaged = files.filter(item => item.packaged);
const leftOut = files.filter(item => !item.packaged && ours.some(entry => toRegExp(entry).test(path.basename(item.file))));
const relative = file => path.relative(root, file).replace(/\\/g, "/");
const failures = [];

// Every name we list should still be a file in the source tree, so the list does not rot.
for (const entry of ours) {
  if (!files.some(item => toRegExp(entry).test(path.basename(item.file)))) failures.push(`ignoreAssetsPattern lists ${entry}, but no such file is in app/src/main/assets.`);
}

// A name counts as named when it stands as a whole file name: not as the tail of a longer one
// (shared-utils.js inside offline-shared-utils.js) and not as the head of one (mobile-app.html.bak).
// The one exception: /mobile-app.html is an old web address that the app's own code answers with the packaged
// mobile-app-live.html. That redirect must still be there for the name to be skipped.
const REDIRECTED = { "mobile-app.html": /"\/mobile-app\.html"\.equals\(path\)\)\s*\{[\s\S]{0,400}?assetName\s*=\s*"mobile-app-live\.html"/ };
const mainActivity = fs.readFileSync(path.join(javaRoot, "com", "nativelongisland", "onthissite", "MainActivity.java"), "utf8");
for (const [name, redirect] of Object.entries(REDIRECTED)) {
  if (!redirect.test(mainActivity)) failures.push(`MainActivity no longer answers /${name} with a packaged file, yet the APK leaves ${name} out.`);
}
const names = [...new Set(leftOut.map(item => path.basename(item.file)))].filter(name => !REDIRECTED[name]);
const naming = name => new RegExp(`(^|[^A-Za-z0-9._-])${name.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}(?![A-Za-z0-9_-]|\\.[A-Za-z0-9])`);

// 1. Packaged pages, scripts and style sheets.
const textFiles = packaged.filter(item => /\.(html|js|mjs|css)$/i.test(item.file));
for (const item of textFiles) {
  const source = fs.readFileSync(item.file, "utf8");
  const text = /\.css$/i.test(item.file) ? source.replace(/\/\*[\s\S]*?\*\//g, "") : source;
  for (const name of names) {
    if (!text.includes(name)) continue;
    // A whole-line comment in a script names nothing that is loaded, nor does any comment in a style sheet.
    const comment = /\.m?js$/i.test(item.file) ? /^\s*(\/\/|\*|\/\*)/ : null;
    const lines = text.split(/\r?\n/).filter(line => naming(name).test(line) && !(comment && comment.test(line)));
    if (lines.length) failures.push(`${relative(item.file)} names ${name}, which the APK leaves out: ${lines[0].trim().slice(0, 140)}`);
  }
}

// 2. The app's own code.
function walkJava(dir, list = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walkJava(full, list);
    else if (/\.(java|kt)$/.test(entry.name)) list.push(full);
  }
  return list;
}
for (const file of walkJava(javaRoot)) {
  const lines = fs.readFileSync(file, "utf8").split(/\r?\n/);
  lines.forEach((line, index) => {
    if (/^\s*(\/\/|\*|\/\*)/.test(line)) return;
    for (const name of names) {
      if (!naming(name).test(line)) continue;
      failures.push(`${relative(file)}:${index + 1} names ${name}, which the APK leaves out: ${line.trim().slice(0, 140)}`);
    }
  });
}

// 3. What the packaged pages ask for locally must be packaged.
const packagedPaths = new Set(packaged.map(item => path.relative(assetsRoot, item.file).replace(/\\/g, "/")));
let references = 0;
for (const item of packaged.filter(entry => /\.html$/i.test(entry.file) && path.dirname(entry.file) === assetsRoot)) {
  const html = fs.readFileSync(item.file, "utf8");
  for (const match of html.matchAll(/<(?:script|link)\b[^>]*?\b(?:src|href)=["']([^"']+)["']/gi)) {
    const address = match[1].split(/[?#]/)[0];
    if (/^(?:[a-z]+:)?\/\//i.test(address) || /^(?:data|blob|about|javascript):/i.test(address) || !/\.(js|mjs|css)$/i.test(address)) continue;
    const local = address.replace(/^\.?\//, "");
    references += 1;
    if (!packagedPaths.has(local)) failures.push(`${relative(item.file)} asks for ${local}, which is not in the APK.`);
  }
}

if (failures.length) {
  console.error(failures.join("\n"));
  process.exit(1);
}
const bytes = leftOut.reduce((sum, item) => sum + fs.statSync(item.file).size, 0);
console.log(`Bundle check passed: ${leftOut.length} files (${bytes} bytes) are left out of the APK and nothing packaged names them; ${references} local scripts and style sheets asked for by the packaged pages are all packaged.`);
