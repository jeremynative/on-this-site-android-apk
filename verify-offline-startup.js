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


// The saved map has no WebGL map object. Exercise its actual packaged
// controllers with a native-only camera and no network or speaker.
{
  const root = "app/src/main/assets/";
  const runtime = fs.readFileSync(root + "assets/js/mobile-app.js", "utf8");
  const extract = name => {
    const start = runtime.indexOf("    function " + name + "(");
    assert.notEqual(start, -1, name);
    return runtime.slice(start, runtime.indexOf("\n    }", start) + 6);
  };
  const calls = [];
  const betty = {slug: "betty"};
  const state = {
    map: null, mobileMovingBiographyMarkers: new Map(), nativeMovingBiographyItems: [],
    mobileBiographyFollowUserStoppedSlug: "", mobileMovingMarkerPauseReasons: new Set()
  };
  const ctx = {
    state, window: { AndroidApp: { syncNativeMapCamera: (...args) => calls.push(args), syncNativeMapMovingFeatures() {} } },
    document: {hidden:false}, isOfflineTextMode: () => true, nativeMapBridgeAvailable: () => true,
    androidBridgeToken: () => "mock", mobileBiographyIconsEnabled: () => true,
    mobileMovingBiographyItem: slug => slug === betty.slug ? betty : null,
    mobileBiographyMotionFor: () => ({coordinates: [-72.432, 40.884]}),
    installNativeMapBridge() {}, syncBiographyTrackingButton() {}, syncNativeMovingFeaturesToAndroid() {},
    startMobileMovingFeatureAnimation() {}, stopMobileMovingFeatureAnimation() {},
    performance: { now: () => 800 }, mobileMapCameraIsInteracting: () => false,
    MOBILE_MOVING_MARKER_INTERVAL_MS: 120, removeMobileMovingDomMarkers() {}
  };
  vm.runInNewContext(["canFollowSavedWalker","startMobileBiographyFollow","stopMobileBiographyFollow",
    "followMobileCameraTo","syncMobileFollowedBiographyCamera","updateMobileMovingFeatureMarkers"].map(extract).join("\n"), ctx);
  assert.equal(ctx.startMobileBiographyFollow("missing"), false);
  assert.equal(ctx.startMobileBiographyFollow(betty.slug), true);
  assert.equal(state.nativeMovingBiographyItems.length, 1);
  assert.deepEqual(calls[0], ["mock", -72.432, 40.884, 12]);
  ctx.updateMobileMovingFeatureMarkers(1200);
  assert.equal(calls.length, 2);
  ctx.stopMobileBiographyFollow({user:true});
  ctx.updateMobileMovingFeatureMarkers(1800);
  assert.equal(calls.length, 2);
  assert.equal(ctx.startMobileBiographyFollow(betty.slug), false);
  state.mobileBiographyFollowUserStoppedSlug = "";
  state.offlineCameraZoom = 14;
  assert.equal(ctx.startMobileBiographyFollow(betty.slug), true);
  assert.equal(calls.at(-1)[3], 14);
  ctx.stopMobileBiographyFollow();
  assert.equal(state.nativeMovingBiographyItems.length, 0);
  ctx.nativeMapBridgeAvailable = () => false;
  assert.equal(ctx.startMobileBiographyFollow(betty.slug), false);
  assert.equal(JSON.parse(fs.readFileSync(root + "long-island-land-mask-lite.json", "utf8")).type, "Feature");
}

// Back dismisses the contents menu before leaving the current article.
{
  const start = runtime.indexOf('      if (detailEl?.classList.contains("open")) {',runtime.indexOf("window.onAndroidBackPressed ="));
  const branch = runtime.slice(start,runtime.indexOf("\n      }",start)+8);
  assert.ok(branch.includes("closeDetail()"));
  let open = true, left = false;
  const back = vm.runInNewContext("(() => {" + branch + "})", {
    state:{pagesUnder:0}, closeDetail(){left=true;},
    detailEl:{classList:{contains:()=>true},querySelector:()=>open?{click(){open=false;}}:null}
  });
  assert.equal(back(),true);
  assert.equal(open,false);
  assert.equal(left,false);
  assert.equal(back(),true);
  assert.equal(left,true);
}
console.log("Saved map startup, map following, menu and Back checks passed.");
