// The app injects native-google-navigation.js into the page. It watches every change to the page, and at each one
// asked the app three times whether in-app navigation is available; each ask holds the page until the app answers
// (about 40 ms of an opened place and 60-80 ms of a start on a tablet, 2026-12-13). It now asks once.
// That is only right while the answer cannot change during a page's life, so this holds both halves:
//   1. the app's answer is fixed before any page exists, and the token is fixed for the activity;
//   2. the script asks once, decorates as it did, and asks again only if the ask itself failed.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

const read = file => fs.readFileSync(file, "utf8").replace(/\r\n/g, "\n");
const application = read("app/src/main/java/com/nativelongisland/onthissite/OnThisSiteApplication.java");
const activity = read("app/src/main/java/com/nativelongisland/onthissite/MainActivity.java");
const script = read("app/src/main/assets/native-google-navigation.js");

// 1. The answer is fixed.
assert.equal((application.match(/navigationApiConfigured = /g) || []).length, 1, "navigationApiConfigured is set in one place");
const onCreate = application.slice(application.indexOf("public void onCreate()"), application.indexOf("static boolean isNavigationApiConfigured()"));
assert(onCreate.includes("navigationApiConfigured = true;"), "navigationApiConfigured is set as the app starts");
assert(/static boolean isNavigationApiConfigured\(\) \{\s*return navigationApiConfigured;\s*\}/.test(application), "The answer is that field alone");
assert(/boolean isInAppGoogleNavigationAvailable\(\) \{\s*return OnThisSiteApplication\.isNavigationApiConfigured\(\);\s*\}/.test(activity), "The activity answers from the application alone");
assert(activity.includes("private final String bridgeCapabilityToken = UUID.randomUUID().toString();"), "The bridge token is fixed for the activity");

// 2. The script, run against a stand-in page.
function run(answer) {
  const asks = { count: 0 };
  let observer = null;
  const anchors = [];
  const anchor = href => {
    const item = { href, dataset: {}, textContent: "Directions", listeners: 0, removed: [],
      removeAttribute(name) { this.removed.push(name); }, addEventListener() { this.listeners += 1; }, closest: () => null };
    anchors.push(item);
    return item;
  };
  const document = {
    documentElement: {},
    head: { appendChild() {} },
    getElementById: () => null,
    querySelector: () => null,
    querySelectorAll: selector => selector.startsWith("a.action") ? anchors : [],
    createElement: () => ({ dataset: {}, setAttribute() {}, addEventListener() {} })
  };
  const window = {
    __NLI_ANDROID_BRIDGE_TOKEN: "token",
    AndroidApp: {
      isInAppGoogleNavigationAvailable(token) {
        asks.count += 1;
        assert.equal(token, "token");
        if (answer === "throws") throw new Error("bridge gone");
        return answer;
      },
      startInAppGoogleNavigation: () => true
    }
  };
  const context = vm.createContext({
    window, document, location: { href: "https://nativelongisland.com/mobile-app.html?site=a" }, URL, decodeURIComponent, Number, String,
    MutationObserver: class { constructor(callback) { observer = callback; } observe() {} }
  });
  const installed = vm.runInContext(script, context);
  return { asks, anchors, anchor, installed, change: (nodes = []) => observer([{ addedNodes: nodes }]) };
}

for (const answer of [true, false]) {
  const page = run(answer);
  assert.equal(page.installed, true);
  assert.equal(page.asks.count, 1, "The first look asks the app");
  const first = page.anchor("https://www.google.com/maps/dir/?api=1&destination=40.9%2C-72.5");
  for (let change = 0; change < 60; change += 1) page.change([{ nodeType: 1, querySelectorAll: () => [] }, { nodeType: 3 }]);
  const late = page.anchor("https://www.google.com/maps/dir/?api=1&destination=40.8,-72.9");
  page.change();
  assert.equal(page.asks.count, 1, `With the answer ${answer} the app is asked once for the page's whole life`);
  for (const item of [first, late]) {
    assert.equal(item.textContent, answer ? "Navigate" : "Directions", "Directions links become Navigate only where the app can navigate");
    assert.equal(item.dataset.nliGoogleNavigation, answer ? "1" : undefined);
    assert.equal(item.listeners, answer ? 1 : 0, "A link is given its press once");
    assert.deepEqual(item.removed, answer ? ["target"] : []);
  }
}

// An ask that fails is not remembered: nothing is decorated and the next change asks again, as before.
const broken = run("throws");
const untouched = broken.anchor("https://www.google.com/maps/dir/?api=1&destination=40.9,-72.5");
const before = broken.asks.count;
broken.change();
assert(broken.asks.count > before, "A failed ask is asked again");
assert.equal(untouched.textContent, "Directions");

console.log("In-app navigation: the app's answer is fixed as it starts, and its page script asks for it once.");
