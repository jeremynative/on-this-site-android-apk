// The newest release's words as a picture, for Obtainium's own page of the app. Obtainium shows a release's words only
// when the date under the version is pressed, but shows its "About" box (Additional options) openly, and that box takes
// a picture by its address. In it, once on each phone:
//   ![What is new](https://github.com/jeremynative/on-this-site-android-apk/releases/latest/download/whats-new.png)
//   node scripts/release-picture.js release-notes.md release/whats-new.png      (CHROME=<path> where Chrome is not found)
const fs = require("fs"), os = require("os"), path = require("path"), { execFileSync } = require("child_process");

const plain = text => text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;");

// The parts a phone's page has room for: what is new and what to test, not the older lines.
function pictureHtml(words) {
  const body = [];
  for (const line of words.split("**Also new lately**")[0].split(/\r?\n/)) {
    if (/^\*\*.*\*\*$/.test(line)) body.push(`<h2>${plain(line.slice(2, -2))}</h2>`);
    else if (/^(- |\d+\. )/.test(line)) { const [, mark, text] = line.match(/^(-|\d+\.) (.*)$/); body.push(`<p><b>${mark === "-" ? "•" : mark}</b><span>${plain(text)}</span></p>`); }
  }
  return `<!doctype html><meta charset="utf-8"><style>html,body{margin:0;background:transparent}
main{box-sizing:border-box;width:990px;padding:42px 45px 48px;border-radius:36px;background:#17231d;color:#f1f5f0;font:42px/1.36 Roboto,"Liberation Sans",Arial,sans-serif}
h2{margin:0 0 18px;font-size:46px;color:#a9d8bd}p+h2{margin-top:42px}p{display:flex;gap:18px;margin:0 0 18px}p:last-child{margin:0}p b{flex:0 0 42px;font-weight:400;color:#a9d8bd}</style>
<main>${body.join("")}</main><script>document.title="height:"+Math.ceil(document.querySelector("main").getBoundingClientRect().height)</script>`;
}

module.exports = { pictureHtml };
if (require.main === module) {
  const [, , wordsFile, target] = process.argv;
  const chrome = process.env.CHROME || ["/usr/bin/google-chrome", "/usr/bin/chromium", "C:/Program Files/Google/Chrome/Application/chrome.exe"].find(file => fs.existsSync(file));
  const folder = fs.mkdtempSync(path.join(os.tmpdir(), "whats-new-")), page = path.join(folder, "page.html"), out = path.resolve(target);
  fs.writeFileSync(page, pictureHtml(fs.readFileSync(wordsFile, "utf8")));
  const run = (...more) => execFileSync(chrome, ["--headless", "--no-sandbox", "--disable-gpu", "--hide-scrollbars", `--user-data-dir=${path.join(folder, "profile")}`, ...more, `file://${page.replace(/\\/g, "/").replace(/^(?=[A-Za-z]:)/, "/")}`], { encoding: "utf8", stdio: ["ignore", "pipe", "ignore"], timeout: 60000 });
  const height = Number(run("--window-size=990,600", "--dump-dom").match(/height:(\d+)/)?.[1]);
  if (!(height > 100 && height < 6000)) throw new Error(`The picture's height is ${height}.`);
  run(`--window-size=990,${height}`, "--default-background-color=00000000", `--screenshot=${out}`);
  console.log(`${target}: 990x${height}, ${fs.statSync(out).size} bytes`);
}
