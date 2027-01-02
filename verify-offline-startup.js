// Exercise both embedded JavaScript probes with and without nearby cards.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const java = fs.readFileSync("app/src/main/java/com/nativelongisland/onthissite/MainActivity.java", "utf8");
const expression = name => {
  const at = java.indexOf('"var ' + name + '=');
  assert(at > 0, name);
  return JSON.parse(java.slice(at, java.indexOf("\n", at)).trim());
};
for (const key of ["offlineReady", "archiveReady"]) {
  const script = expression("counted") + expression(key) + key;
  function ready({ offline = true, header = "535 listings loaded", regions = true, status = "Use your location to find the closest sites", card = false } = {}) {
    const document = { querySelector(selector) {
      if (selector === ".mobile-header-instruction") return { textContent: header };
      if (selector === ".offline-map-index") return {};
      if (selector === "[data-offline-region]") return regions ? {} : null;
      if (selector.startsWith("#site-list")) return card ? {} : null;
      throw Error("Unknown selector: " + selector);
    } };
    return vm.runInNewContext(script, { document, offline, status, offlineStatus: status });
  }
  assert.equal(ready(), true, "An empty Nearby list can coexist with a ready saved map");
  assert.equal(ready({ offline: false }), false);
  assert.equal(ready({ regions: false }), false);
  assert.equal(ready({ header: "0 listings loaded" }), false);
  assert.equal(ready({ header: "Loading" }), false);
  assert.equal(ready({ header: "", card: true }), true);
  assert.equal(ready({ header: "", status: "535 mapped places" }), true);
}
assert.match(java, /if \(!offlineGraceUsed && [^{]+\{\s+offlineGraceUsed = true;/);
assert.match(java, /offlineRenderProbeAttempts = 0;\s+offlineGraceUsed = false;/);
const runtime = fs.readFileSync("app/src/main/assets/assets/js/mobile-app.js", "utf8");
assert.equal(runtime.includes("nliLayerMenu"), false, "Both menus share the same history entry");
assert.equal((runtime.match(/rememberMobileMenu\(\);/g) || []).length, 2);
assert(runtime.includes('!event.target.closest(".mobile-more-menu, .mobile-layer-menu")'));
console.log("Saved map startup and shared menu history checks passed.");
