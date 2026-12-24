// The words of a release, shown by Obtainium and GitHub: the lines of WHATS_NEW.md the release before didn't have, then
// the last few before them for people who skipped a version. (Jeremy, 2026-12-23: "list the new updates in the description".)
//   node scripts/release-notes.js 0.1.942 <file with the last release's words> [title of the change, if it added no line]
const fs = require("fs"), path = require("path");

function releaseNotes({ version, list, before = "", title = "" }) {
  const lines = list.split(/\r?\n/).filter(line => line.startsWith("- ")).map(line => line.trim());
  const known = before.split(/\r?\n/).map(line => line.trim());
  // A new line counts wherever it stands among the ones the last release showed: two were put under the top line, and
  // the release showed its title instead (0.1.943). The last release's words unknown: only the newest line is surely new.
  const last = lines.findLastIndex(line => known.includes(line));
  const added = last < 0 ? lines.slice(0, 1) : lines.slice(0, last).filter(line => !known.includes(line));
  const fresh = added.length ? added : [`- ${title.trim() || "Fixes and small improvements."}`];
  const lately = lines.filter(line => !added.includes(line)).slice(0, 5);
  return [`**New in ${version}**`, "", ...fresh, "", ...(lately.length ? ["**Also new lately**", "", ...lately, ""] : []),
    "Places, stories and pictures on the map update by themselves. A new version is only needed when the app itself changes.", ""].join("\n");
}

module.exports = { releaseNotes };
if (require.main === module) {
  const [, , version, beforeFile = "", title = ""] = process.argv;
  const before = beforeFile && fs.existsSync(beforeFile) ? fs.readFileSync(beforeFile, "utf8") : "";
  process.stdout.write(releaseNotes({ version, before, title, list: fs.readFileSync(path.join(__dirname, "..", "WHATS_NEW.md"), "utf8") }));
}
