const fs=require('fs'),vm=require('vm'),assert=require('assert/strict');
const base='app/src/main/assets/';const ctx={window:{}};vm.runInNewContext(fs.readFileSync(base+'assets/js/shared-map-utils.js','utf8'),ctx);
const source=fs.readFileSync('app/src/main/java/com/nativelongisland/onthissite/NativeMapController.java','utf8');
assert(source.includes('base.startsWith("animal-")'),'Animal facing variants absent');assert(/Expression\.eq\(Expression\.get\("moving_kind"\), Expression\.literal\("animal"\)\)/.test(source),'Native animal layer filter absent');
const snapshot=JSON.parse(fs.readFileSync(base+'mobile-app.html','utf8').match(/window\.NLI_MOBILE_DATA\s*=\s*(\{[\s\S]*?\});\s*<\/script>/)[1]);
const index=JSON.parse(fs.readFileSync(base+'assets/data/mobile-wiki-index.json','utf8'));
for(const a of ctx.window.NLI_SHARED_MAP_UTILS.nativeAnimals){const png=fs.readFileSync(base+ctx.window.NLI_SHARED_MAP_UTILS.nativeAnimalIcon(a));assert.equal(png.readUInt32BE(16),150);assert.equal(png.readUInt32BE(20),140);assert(snapshot.wikiArticles.some(x=>x.slug===a.slug&&x.content.includes('References')));assert(index.rows.some(x=>x.slug===a.slug));}
assert(!source.includes('nli-moving-animal-icons'),'Reuse dog layer to retain hit testing and visibility controls');
console.log('Native animal symbols, mirrored assets, offline citations and wiki index pass.');
assert(snapshot.wikiArticles.some(x=>x.slug==='duck-decoys'&&x.content.includes('Lyle G. Smith')),'Offline decoy history missing');
assert(snapshot.timelineEvents.some(x=>x.wiki_article===138&&x.start_year===2021),'Decoy attribution moment missing');
assert(!ctx.window.NLI_SHARED_MAP_UTILS.nativeAnimalHtml(ctx.window.NLI_SHARED_MAP_UTILS.nativeAnimals[0]).includes(' title='),'Duplicate animal tooltip');

assert(source.includes('if (base.startsWith("animal-") && !base.startsWith("animal-dog-walking-") && !base.startsWith("animal-whale-walking-")) normalized.setDensity((int) (2 * android.util.DisplayMetrics.DENSITY_DEFAULT / (base.contains("-flying-") ? WINGS_ROOM : 1f)))'), 'Native animal sprites must retain logical size on high-density screens');
// (Each of these layers is one definition used for the markers' source and for the animals' own: verify-roaming-markers-set.js.)
for (const layer of ['dog', 'whale']) {
  assert(source.includes('style.addLayerBelow(moving'+(layer==='dog'?'Animal':'Whale')+'Layer("nli-moving-'+layer+'-icons", MOVING_FEATURE_SOURCE_ID), NAMES_BEGIN_LAYER_ID);'), layer+' layer missing');
  const block=source.split('private static SymbolLayer moving'+(layer==='dog'?'Animal':'Whale')+'Layer(String id, String source) {')[1].split('\n    }')[0];
  assert(block.includes('iconSize(Expression.interpolate('), layer+' needs zoom scaling');
  assert(block.includes('Expression.linear(), Expression.zoom()'), layer+' must interpolate on camera zoom');
  assert(block.includes('Expression.zoom(), animalSizes(zoom ->') && block.includes('zoom < 13 ? ') && block.includes('* sizeAt(GROWTH_SIZES, zoom)'), layer+' must grow near the ground as one\'s own figure does');
}
assert(source.includes('0.40f * sizeAt(GROWTH_SIZES, zoom)') && source.includes('0.42f * sizeAt(GROWTH_SIZES, zoom) * screenPixelsAt(zoom)'), 'Wildlife maximum must be smaller while preserving dog size');
// Icons the live web app sends only when hasMapIcon says this build bundles them: the six newer map
// animals (web PR 904) and the duck's and goose's flight frames.
for (const name of ['american-black-duck-flying-up', 'american-black-duck-flying-mid', 'american-black-duck-flying-down',
  'raccoon', 'snakes', 'eastern-cottontail', 'geese', 'eastern-oyster', 'quahog', 'geese-flying-up', 'geese-flying-mid', 'geese-flying-down',
  // Jefferson's birds (web PR 906) and their three shared flight shapes.
  'osprey', 'eagle', 'crow', 'gull', 'dove', 'quail', 'partridge', 'whip-poor-will',
  // The osprey resting on its nest platform (sent only when hasMapIcon finds it).
  'osprey-nest',
  // Every bird that flies has wings of its own (web scripts/draw-animals.py, 2026-12-29).
  ...['osprey', 'eagle', 'crow', 'gull', 'dove', 'quail', 'partridge', 'whip-poor-will'].flatMap(bird => ['up', 'mid', 'down'].map(frame => `${bird}-flying-${frame}`)),
  ...['raptor', 'gull', 'bird'].flatMap(shape => ['up', 'mid', 'down'].map(frame => `flight-${shape}-flying-${frame}`))]) {
  const png = fs.readFileSync(base + `assets/map-icons/animal-${name}.png`);
  assert.equal(png.readUInt32BE(16), 150); assert.equal(png.readUInt32BE(20), 140);
  assert(png.length < 6000, `${name} is ${png.length} bytes`);
}
// The hidden wampum bead (web shared-wampum.js) goes on the animals' layer, small in its square: a quarter of a figure's size.
const bead = fs.readFileSync(base + 'assets/map-icons/animal-wampum-bead.png');
assert.equal(bead.readUInt32BE(16), 112); assert.equal(bead.readUInt32BE(20), 112);
const bridge = fs.readFileSync('app/src/main/java/com/nativelongisland/onthissite/AppBridge.java', 'utf8');
assert(/@JavascriptInterface\s+public boolean hasMapIcon\(String name\)/.test(bridge), 'hasMapIcon bridge missing');
assert(bridge.includes('name.matches("[a-z0-9-]{1,80}")'), 'hasMapIcon must accept icon names only');
