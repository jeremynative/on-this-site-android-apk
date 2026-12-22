// Hear Our Stories (2026-12-19, Jeremy: "similar to the 'How The Land Was Lost' section, it hides all content except for
// sites that have an oral story with actual audio/video available ... sound echos from that area like water drops that echo
// out from that location. The container is Long Island"). A map mode for the website, the phone website and the app page.
// Loaded the first time the button is pressed, or with ?mode=stories in the address.
//
// The echoes: each place sends out one ring, which runs slowly over the land it stands on, as far as the shore and no
// farther; then the island is quiet for a while (Jeremy, 2026-12-19: "just do one pulse and way more spaced out. Have them
// bounce off each other"). Neighbours send theirs almost together, so that the rings meet and turn back. Long Island is one
// basin; a place on a small island has that island for its own and a smaller echo.
//
// To add a place: put the player in the place's Oral History section (a YouTube, SoundCloud or PBS player; shared-html-utils.js
// keeps those three) and add a line to PLACES. qa/tools/oral-stories.mjs opens each one and looks for its player.
(function (root, factory) {
  const api = factory();
  if (typeof module === "object" && module.exports) module.exports = api;
  if (root) root.NLI_ORAL_STORIES = api;
})(typeof window !== "undefined" ? window : null, function () {
  "use strict";
  const TITLE = "Hear Our Stories", MODE = "stories";
  // Only a recording a visitor can play on the place's own page, in which people tell about that place. The two films are
  // Jeremy's choice (2026-12-19).
  const PLACES = Object.freeze([
    { siteId: 16, slug: "weeckatuck", name: "Weckatuck", at: [-72.3505, 40.9935],
      told: "Princess Nowedonah aka Lois Hunter tells two stories, 1966", length: "11 recordings, 52 minutes" },
    { siteId: 65, slug: "ayeuonganit-wampum-ayimooup", name: "Ayeuonganit Wampum Ayim\uA74Fup", at: [-72.4395, 40.8887],
      told: "Daniel Collins, Shinnecock, on hunting at Parrish Pond", length: "2 minutes" },
    { siteId: 24, slug: "shinnecock-nation-cultural-center-and-museum", name: "Shinnecock museum", at: [-72.4334, 40.8851],
      told: "The museum, told by its own people and visitors, 2009 and 2012", length: "2 videos, 10 minutes" },
    { siteId: 437, slug: "jones-beach-drift-whale-rights", name: "Jones Beach", at: [-73.54, 40.592],
      told: "Chenae Bullock and Sandi Brewster-Walker as the canoes come in, 2023", length: "17 minutes" },
    { siteId: 83, slug: "shinnecock-hills-golf-club", name: "Shinnecock Hills Golf Club", at: [-72.4398, 40.8941],
      told: "The Land We Share: the Shinnecock Nation and the golf club, 2026", length: "Golf Channel film, 49 minutes" },
    { siteId: 150, slug: "mas-house", name: "Ma's House", at: [-72.4275, 40.8672],
      told: "The First Twenty: Jeremy Dennis and the making of Ma's House, 2021", length: "PBS film, 29 minutes" }
  ]);
  const bySlug = new Map(PLACES.map(place => [place.slug, place]));
  const byId = new Map(PLACES.map(place => [String(place.siteId), place]));
  function placeFor(value) {
    const props = value?.properties || value || {};
    return bySlug.get(props.directus_site_slug || props.listing_slug || props.slug || props.site_slug)
      || byId.get(String(props.directus_site_id || props.site_id || props.id || "")) || null;
  }

  // What the mode leaves on the map beside its own marks: the stories' own shapes, and the thirteen ancestral lands in their
  // own colors, with their names (Jeremy, 2026-12-20: "keep the ancestral land territories visible").
  function belongs(value) {
    const props = value?.properties || value || {};
    return Boolean(placeFor(value)) || Boolean(globalThis.NLI_LAND_HISTORY?.ANCESTRAL_SLUGS.includes(props.directus_site_slug || props.listing_slug || props.slug || props.site_slug));
  }

  const SPEAKER = '<svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" focusable="false"><path fill="currentColor" d="M4 9.5v5h3.2L12 18.6V5.4L7.200 9.500z"/><path fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" d="M15 9.200a4 4 0 0 1 0 5.600M17.700 6.700a7.500 7.500 0 0 1 0 10.600"/></svg>';
  const escape = value => String(value).replace(/[&<>"]/g, char => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[char]));

  // ---- The land as basins -------------------------------------------------------------------------------------------
  const ringHas = (ring, [x, y]) => {
    let inside = false;
    for (let i = 0, k = ring.length - 1; i < ring.length; k = i, i += 1) {
      const [ax, ay] = ring[i], [bx, by] = ring[k];
      if ((ay > y) !== (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside;
    }
    return inside;
  };
  // The island each place stands on (index into the land's polygons), or -1 for one whose point lies off every shore.
  function basinsFor(geometry, places = PLACES) {
    const polygons = geometry?.type === "MultiPolygon" ? geometry.coordinates : geometry?.type === "Polygon" ? [geometry.coordinates] : [];
    return { polygons, of: places.map(place => polygons.findIndex(polygon => ringHas(polygon[0], place.at))) };
  }

  // ---- The echoes ---------------------------------------------------------------------------------------------------
  // One soft picture over the land, drawn by the graphics card from the map's own position at every frame, so that it
  // moves, zooms and tilts with the ground (Jeremy, 2026-12-19: "the echos are too quick and ugly, the layer over long
  // island misaligns often"). A drop's waves belong to the ground too: zoomed in on, they grow with it.
  const PACE = 30;                 // pixels a ring runs in a second
  const REACH = [170, 360];        // how far it gets, in pixels: in a small window, in a large one
  const ISLE_REACH = 110;          // and on a small island
  const REST = 45000;              // milliseconds from one ring of a place to its next
  const NEAR = 60;                 // places closer than this on the screen share a ring
  const MOST = 8;                  // rings under way at once
  const TINTS = [[0.05, 0.36, 0.50], [0.38, 0.22, 0.52], [0.66, 0.37, 0.08]];   // neighbours' rings: blue, purple, ochre
  const PIXELS = [2.2e6, 1.3e6];  // (with a mouse, with a finger)            // a larger picture is drawn smaller and stretched: the waves are soft
  const mercator = ([lng, lat]) => [(lng + 180) / 360, (1 - Math.log(Math.tan(Math.PI / 4 + lat * Math.PI / 360)) / Math.PI) / 2];

  // What falls on a pixel: the place on the ground under it (in pixels from the window's middle), whether that is land,
  // and the waves that pass there.
  const PAINT = `precision highp float;
uniform float ratio, tall, fade, bare, pool;
uniform mat3 ground;
uniform sampler2D island, shore;
uniform vec4 islandBox, shoreBox;
uniform vec4 drops[${MOST}];
uniform vec2 waves[${MOST}];
uniform vec3 tints[${MOST}];
// How much of this spot is the main island (x), a small one with stories (y), and other land (z).
vec3 at(vec2 p) {
  vec2 uv = (p - shoreBox.xy) * shoreBox.zw;
  if (shoreBox.z > 0.0 && uv.x > 0.0 && uv.y > 0.0 && uv.x < 1.0 && uv.y < 1.0) return texture2D(shore, uv).rgb;
  uv = (p - islandBox.xy) * islandBox.zw;
  return uv.x > 0.0 && uv.y > 0.0 && uv.x < 1.0 && uv.y < 1.0 ? texture2D(island, uv).rgb : vec3(0.0);
}
float sum(vec3 all) { return min(1.0, all.x + all.y); }
void main() {
  vec3 g = ground * vec3(gl_FragCoord.x / ratio, tall - gl_FragCoord.y / ratio, 1.0);
  if (g.z <= 0.0) { gl_FragColor = vec4(0.0); return; }
  vec2 p = g.xy / g.z;
  vec3 ground2 = at(p);
  float land = sum(ground2), other = min(1.0 - land, ground2.z) * bare * pool;
  if (land + other <= 0.004) { gl_FragColor = vec4(0.0); return; }
  float inland = (land + sum(at(p + vec2(5.0, 0.0))) + sum(at(p - vec2(5.0, 0.0))) + sum(at(p + vec2(0.0, 5.0))) + sum(at(p - vec2(0.0, 5.0)))) / 5.0;
  // The ring that comes to a spot first has it for its own. A neighbour's ring that comes later is drawn as the first
  // one's, thrown back from where the two met (the same curve, by the mirror rule of a hyperbola), and it soon dies away.
  float isle = step(ground2.x, ground2.y), best = -1e6;
  vec3 own = vec3(0.0);
  for (int i = 0; i < ${MOST}; i++) {
    if (drops[i].w <= 0.0 || waves[i].y != isle) continue;
    float lead = drops[i].z - distance(p, drops[i].xy);
    if (lead > best) { best = lead; own = tints[i]; }
  }
  float crest = 0.0, light = 0.0;
  for (int i = 0; i < ${MOST}; i++) {
    if (drops[i].w <= 0.0 || waves[i].y != isle) continue;
    float lead = drops[i].z - distance(p, drops[i].xy), lag = (best - lead) / waves[i].x, behind = lead / waves[i].x;
    if (behind < -6.0 || behind > 48.0) continue;
    float strong = drops[i].w * (lag > 0.01 ? 0.85 * exp(-lag / 110.0) : 1.0), at1 = (behind - 8.0) / 5.5, at2 = (behind - 24.0) / 8.0;
    crest += strong * exp(-at1 * at1);
    light += strong * exp(-at2 * at2);
  }
  // The land as a pool: a pale veil quiets the roads, a shade along the shore sets it down, and over it runs the ring, deep
  // in its own colour with a light slope behind it. While the road map under it is only the last zoom's, stretched (bare),
  // the land stands there plain, in the colour it has with the roads. The lands' own colors lie over all of it (pool); in a
  // MapLibre map, which this picture can't go under, the veil is a layer of the map's own (layVeil).
  vec3 plain = vec3(0.95, 0.957, 0.95);
  vec4 veil = vec4(mix(vec3(0.95, 0.98, 0.99), plain, bare), 1.0) * mix(0.46, 0.96, bare) * pool;
  float shade = 0.30 * (land - inland), deep = min(mix(0.42, 0.62, pool), mix(0.36, 0.56, pool) * crest);   // seen through the lands' colors it has to be deeper; faint (Jeremy, the same day: "still too bold and frequent")
  vec4 both = vec4(${TINTS[0].map(value => value.toFixed(2)).join(", ")}, 1.0) * shade + veil * (1.0 - shade);
  light = min(mix(0.35, 0.55, pool), mix(0.3, 0.5, pool) * light);
  both = vec4(vec3(1.0) * light, light) + both * (1.0 - light);
  both = vec4(own, 1.0) * deep + both * (1.0 - deep);
  // Far off in a leaning view the waves would crowd into stripes: they are gone before that.
  gl_FragColor = (both * land + vec4(plain, 1.0) * 0.96 * other) * fade * smoothstep(0.16, 0.42, g.z);
}`;

  // The land as a picture for a box of the ground ({ box: [x0, y0, x1, y1], wide, tall }): the main island red, small ones
  // with stories green, all other land blue.
  function landPicture(doc, polygons, used, main, { box, wide, tall }, canvas = doc.createElement("canvas")) {
    canvas.width = wide; canvas.height = tall;
    const context = canvas.getContext("2d"), [x0, y0, x1, y1] = box, sx = wide / (x1 - x0), sy = tall / (y1 - y0);
    context.fillRect(0, 0, wide, tall);
    context.globalCompositeOperation = "lighter";
    for (const index of polygons.keys()) {
      const { least, most } = polygons[index][0];
      if (most[0] < x0 || least[0] > x1 || most[1] < y0 || least[1] > y1 || Math.max((most[0] - least[0]) * sx, (most[1] - least[1]) * sy) < 2) continue;
      context.beginPath();
      for (const ring of polygons[index]) {
        // Ponds too small to be seen would only be specks.
        if (ring !== polygons[index][0] && Math.max((ring.most[0] - ring.least[0]) * sx, (ring.most[1] - ring.least[1]) * sy) < 14) continue;
        let lastX = -1e9, lastY = -1e9, first = true;
        for (let i = 0; i < ring.length; i += 2) {
          let x = (ring[i] - x0) * sx, y = (ring[i + 1] - y0) * sy;
          // Far outside the box a rough outline is enough; nowhere do points closer than a pixel say more.
          const out = x < -80 || y < -80 || x > wide + 80 || y > tall + 80, step = out ? 40 : 0.8;
          if (!first && i < ring.length - 2 && Math.abs(x - lastX) < step && Math.abs(y - lastY) < step) continue;
          x = Math.max(-30000, Math.min(30000, x)); y = Math.max(-30000, Math.min(30000, y));
          if (first) context.moveTo(x, y); else context.lineTo(x, y);
          lastX = x; lastY = y; first = false;
        }
        context.closePath();
      }
      context.fillStyle = index === main ? "#f00" : used.includes(index) ? "#0f0" : "#00f";
      context.fill("evenodd");
    }
    return canvas;
  }

  function invert([a, b, c, d, e, f, g, h, i]) {
    const A = e * i - f * h, B = f * g - d * i, C = d * h - e * g, det = a * A + b * B + c * C;
    return det ? [A, c * h - b * i, b * f - c * e, B, a * i - c * g, c * d - a * f, C, b * g - a * h, a * e - b * d].map(value => value / det) : null;
  }

  // view: { mount(canvas), frame(canvas), project(lng, lat) }. frame() puts the canvas where the map is now and answers how
  // the ground falls on it: { wide, tall, ground: nine numbers, row by row, from Mercator (0 to 1) to the canvas's pixels
  // (times depth), scale: pixels for the whole Mercator square, middle: [x, y] in Mercator, leans and lifted: a 3D view,
  // with hills, bare: how much of the road map is still to come, 0 to 1, map: the MapLibre map it lies over }; null while the map stretches the canvas itself,
  // and false while there is nothing to draw on.
  // Null where the graphics card can't be had: the places' marks beat softly instead (is-plain).
  function createRipples(view, places, land, doc) {
    const win = doc.defaultView, canvas = doc.createElement("canvas");
    canvas.className = "oral-stories-ripples";
    canvas.setAttribute("aria-hidden", "true");
    const { polygons, of } = basinsFor(land, places), used = [...new Set(of.filter(index => index >= 0))];
    const main = used.slice().sort((a, b) => polygons[b][0].length - polygons[a][0].length)[0];
    // Where drawing has no graphics card behind it, it would hold up the whole page.
    const gl = used.length ? canvas.getContext("webgl", { alpha: true, antialias: false, depth: false, stencil: false, premultipliedAlpha: true, failIfMajorPerformanceCaveat: true }) : null;
    if (!gl) return null;
    const shader = (type, source) => { const made = gl.createShader(type); gl.shaderSource(made, source); gl.compileShader(made); return made; };
    const program = gl.createProgram();
    gl.attachShader(program, shader(gl.VERTEX_SHADER, "attribute vec2 corner; void main() { gl_Position = vec4(corner, 0.0, 1.0); }"));
    gl.attachShader(program, shader(gl.FRAGMENT_SHADER, PAINT));
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) return null;
    gl.useProgram(program);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    const corner = gl.getAttribLocation(program, "corner");
    gl.enableVertexAttribArray(corner);
    gl.vertexAttribPointer(corner, 2, gl.FLOAT, false, 0, 0);
    const name = key => gl.getUniformLocation(program, key), put = Object.fromEntries(["ratio", "tall", "fade", "bare", "pool", "ground", "island", "shore", "islandBox", "shoreBox", "drops", "waves", "tints"].map(key => [key, name(key)]));
    const texture = (unit, picture) => {
      gl.activeTexture(gl.TEXTURE0 + unit);
      gl.bindTexture(gl.TEXTURE_2D, gl.createTexture());
      for (const [key, value] of [[gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE], [gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR]]) gl.texParameteri(gl.TEXTURE_2D, key, value);
      if (picture) gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, picture);
    };

    // All the land, in Mercator, and the whole of it as one picture.
    const whole = [1, 1, 0, 0];
    const flat = polygons.map(polygon => polygon.map(ring => {
      const made = new Float64Array(ring.length * 2);
      // The ring's own box, in four plain numbers until it is whole: two new lists a point were most of this step's time.
      let west = 1, north = 1, east = 0, south = 0;
      for (let i = 0; i < ring.length; i += 1) {
        const [x, y] = mercator(ring[i]);
        made[i * 2] = x; made[i * 2 + 1] = y;
        west = Math.min(west, x); north = Math.min(north, y); east = Math.max(east, x); south = Math.max(south, y);
      }
      made.least = [west, north]; made.most = [east, south];
      whole[0] = Math.min(whole[0], west); whole[1] = Math.min(whole[1], north); whole[2] = Math.max(whole[2], east); whole[3] = Math.max(whole[3], south);
      return made;
    }));
    const spots = places.map(place => mercator(place.at));
    const WHOLE = 2048;
    texture(0, landPicture(doc, flat, used, main, { box: whole, wide: WHOLE, tall: Math.max(1, Math.round(WHOLE * (whole[3] - whole[1]) / (whole[2] - whole[0]))) }));
    texture(1, null);
    gl.uniform1i(put.island, 0);
    gl.uniform1i(put.shore, 1);

    const still = Boolean(win.matchMedia?.("(prefers-reduced-motion: reduce)").matches);
    const shoreCanvas = doc.createElement("canvas"), most = PIXELS[win.matchMedia?.("(pointer: coarse)").matches ? 1 : 0];
    let seen = null, near = null, drawnNear = null, sharpening = 0, waiting = 0, loop = 0, last = 0, ended = false, shown = 0;
    let drops = [], stands = spots, calm = false, bare = 0;
    const veiled = new Set();   // the MapLibre maps that have the veil
    let due = 0;   // when the next rings come: the same quiet for everyone, however the map is moved
    // The first ones wait for the map to stand still: pressed, the website flies to the whole island, and rings begun at the
    // zoom it left were gone on the way, with the next 45 seconds off (seen by the refactor session, 2026-12-20).
    let rung = false, movedAt = 0;

    // Closer in than the one picture shows, the shore of the window and a good way round it is drawn as sharp as the screen.
    function sharpen() {
      sharpening = 0;
      if (ended || !seen) return;
      const { scale, middle, wide, tall } = seen;
      if (scale * (whole[2] - whole[0]) < WHOLE * 1.15) { near = null; return; }
      const halfX = wide * 0.9, halfY = tall * (seen.leans ? 1.5 : 0.9), fine = Math.min(1, 1200 / halfX, 1200 / halfY);
      const box = [middle[0] - halfX / scale, middle[1] - halfY / scale, middle[0] + halfX / scale, middle[1] + halfY / scale];
      const picture = landPicture(doc, flat, used, main, { box, wide: Math.round(halfX * 2 * fine), tall: Math.round(halfY * 2 * fine) }, shoreCanvas);
      gl.activeTexture(gl.TEXTURE1);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, picture);
      near = { box, scale };
    }
    function sharpEnough() {
      const { scale, middle, wide, tall } = seen, halfX = wide / 2 / scale, halfY = tall / 2 / scale;
      if (!near) return scale * (whole[2] - whole[0]) < WHOLE * 1.15;
      return Math.abs(Math.log2(scale / near.scale)) < 0.25 && middle[0] - halfX > near.box[0] && middle[0] + halfX < near.box[2] && middle[1] - halfY > near.box[1] && middle[1] + halfY < near.box[3];
    }

    // Where a Mercator point stands on the canvas.
    const onCanvas = ([x, y]) => { const m = seen.ground, w = m[6] * x + m[7] * y + m[8]; return w > 0 ? { x: (m[0] * x + m[1] * y + m[2]) / w, y: (m[3] * x + m[4] * y + m[5]) / w } : null; };
    // Where each place stands on the sea's level under the picture. In 3D its mark is up on its hill, so the waves start
    // from the spot that lies behind the mark.
    function stand() {
      if (!seen.lifted) return spots;
      return places.map((place, i) => {
        const at = view.project(...place.at), b = seen.back;
        if (!at) return spots[i];
        const w = b[6] * at.x + b[7] * at.y + b[8];
        return w > 0 ? [seen.middle[0] + (b[0] * at.x + b[1] * at.y + b[2]) / w / seen.scale, seen.middle[1] + (b[3] * at.x + b[4] * at.y + b[5]) / w / seen.scale] : spots[i];
      });
    }
    // The places in view, those close together as one.
    function groups() {
      const made = [];
      places.forEach((place, i) => {
        const point = of[i] >= 0 && onCanvas(stands[i]);
        if (!point || point.x < -200 || point.y < -200 || point.x > seen.wide + 200 || point.y > seen.tall + 200) return;
        const beside = made.find(group => of[group[0].i] === of[i] && group.some(one => Math.hypot(one.point.x - point.x, one.point.y - point.y) < NEAR));
        if (beside) beside.push({ i, point }); else made.push([{ i, point }]);
      });
      return made.map(group => group.map(one => one.i));
    }
    function fall(who, now, n) {
      const isle = of[who[0]] !== main, reach = isle ? ISLE_REACH : Math.max(REACH[0], Math.min(REACH[1], seen.wide * 0.27));
      drops = [...drops, { who, isle, born: now, scale: seen.scale, reach, tint: TINTS[n % TINTS.length] }].slice(-MOST);
    }
    // One ring from each place, neighbours so close after each other that their rings meet; then the whole map is quiet
    // until the next time.
    function rain(now) {
      drops = drops.filter(drop => now - drop.born < drop.reach / PACE * 1000);
      if (now < due || (!rung && now - movedAt < 350)) return;
      const here = groups().sort((a, b) => places[b[0]].at[1] - places[a[0]].at[1]);
      if (!here.length) { due = now + 600; return; }
      const at = here.map(who => onCanvas(stands[who[0]]));
      const gap = Math.min(900, ...at.slice(1).map((one, i) => Math.hypot(one.x - at[i].x, one.y - at[i].y) / PACE * 280));
      here.forEach((who, n) => fall(who, now + n * gap, n));
      due = now + REST;
      rung = true;
    }

    function draw(now, onlyMoved = false) {
      if (ended) return;
      const next = view.frame(canvas);
      if (next === false) { if (canvas.classList.contains("is-shown")) canvas.classList.remove("is-shown"); return; }
      if (!next) movedAt = now;
      if (next) {
        if (onlyMoved && seen && now - last < 31 && next.scale === seen.scale && next.ground.every((value, i) => value === seen.ground[i])) return;
        // A quiet island under a still map is not drawn again.
        const same = seen && next.scale === seen.scale && next.wide === seen.wide && next.tall === seen.tall && next.ground.every((value, i) => value === seen.ground[i]);
        if (same && calm && near === drawnNear && shown >= 1 && !still && now < due && bare === (next.bare || 0)) return;
        if (!same) movedAt = now;
        const { ground: m, scale, middle: [cx, cy], wide, tall } = next;
        // From a pixel to the ground, in pixels from the window's middle: small numbers, which the graphics card keeps exact.
        next.back = invert([m[0] / scale, m[1] / scale, m[0] * cx + m[1] * cy + m[2], m[3] / scale, m[4] / scale, m[3] * cx + m[4] * cy + m[5], m[6] / scale, m[7] / scale, m[6] * cx + m[7] * cy + m[8]]);
        if (!next.back) return;
        // (and how near it is: 1 at the window's middle, less behind it)
        const middleNear = m[6] * cx + m[7] * cy + m[8];
        next.back = next.back.map(value => value * middleNear);
        seen = next;
        const ratio = Math.min(win.devicePixelRatio || 1, 2, Math.sqrt(most / (wide * tall))), w = Math.round(wide * ratio), h = Math.round(tall * ratio);
        if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; canvas.style.width = `${wide}px`; canvas.style.height = `${tall}px`; gl.viewport(0, 0, w, h); }
        if (!sharpEnough() && !sharpening) sharpening = win.setTimeout(sharpen, 90);
      }
      if (!seen) return;
      if (seen.map) { veiled.add(seen.map); layVeil(seen.map, land, seen.bare); }
      const { back, scale, middle: [cx, cy] } = seen;
      const boxOf = box => [(box[0] - cx) * scale, (box[1] - cy) * scale, 1 / ((box[2] - box[0]) * scale), 1 / ((box[3] - box[1]) * scale)];
      stands = stand();
      if (still) { if (!drops.length) groups().forEach((who, n) => fall(who, 0, n)); } else rain(now);
      calm = !drops.length;
      drawnNear = near;
      const where = new Float32Array(MOST * 4), long = new Float32Array(MOST * 2), tint = new Float32Array(MOST * 3);
      drops.forEach((drop, i) => {
        const grown = scale / drop.scale, front = still ? drop.reach * 0.35 : (now - drop.born) / 1000 * PACE, left = 1 - front / drop.reach;
        // Soft as it begins, gone where its reach ends, and gone when the map has come far closer or farther since.
        const strength = Math.max(0, Math.min(1, front / 24)) * Math.max(0, left) ** 0.9 * Math.max(0, Math.min(1, 2 - Math.abs(Math.log2(grown)) * 1.25));
        const spot = [0, 1].map(axis => drop.who.reduce((sum, one) => sum + stands[one][axis], 0) / drop.who.length);
        where.set([(spot[0] - cx) * scale, (spot[1] - cy) * scale, front * grown, strength], i * 4);
        long.set([grown, drop.isle ? 1 : 0], i * 2);
        tint.set(drop.tint, i * 3);
      });
      shown = still ? 1 : Math.min(1, shown + 0.07);
      // The plain land comes quickly and goes softly, as the roads arrive.
      const wanted = seen.bare || 0, past = Math.min(120, Math.max(0, now - last));
      bare = still || Math.abs(wanted - bare) < 0.01 ? wanted : bare + (wanted - bare) * (1 - Math.exp(-past / (wanted > bare ? 60 : 130)));
      if (still && wanted) { win.clearTimeout(waiting); waiting = win.setTimeout(() => draw(0), 120); }
      gl.uniform1f(put.ratio, canvas.width / seen.wide);
      gl.uniform1f(put.tall, seen.tall);
      gl.uniform1f(put.fade, shown);
      gl.uniform1f(put.bare, bare);
      gl.uniform1f(put.pool, seen.map ? 0 : 1);
      gl.uniformMatrix3fv(put.ground, false, [back[0], back[3], back[6], back[1], back[4], back[7], back[2], back[5], back[8]]);
      gl.uniform4fv(put.islandBox, boxOf(whole));
      gl.uniform4fv(put.shoreBox, near ? boxOf(near.box) : [0, 0, 0, 0]);
      gl.uniform4fv(put.drops, where);
      gl.uniform2fv(put.waves, long);
      gl.uniform3fv(put.tints, tint);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
      last = now;
      // Only when it is missing: adding a class the canvas has is still a change to the page for whoever watches it, and
      // the Android app looks over the whole page's buttons at each one (58 times in 15 s on a tablet, with every picture).
      if (!canvas.classList.contains("is-shown")) canvas.classList.add("is-shown");
    }
    // Thirty pictures a second while the map rests; while it moves, one with each of its own.
    function tick(now) {
      loop = win.requestAnimationFrame(tick);
      if (now - last >= 31) draw(now);
    }

    view.mount(canvas);
    // Where the picture has a place now, in the window's pixels (qa/tools/stories-motion.mjs).
    canvas.placeAt = slug => { const i = places.findIndex(place => place.slug === slug), point = seen && onCanvas(stands[i]), box = canvas.getBoundingClientRect(); return point && { x: box.left + point.x * box.width / seen.wide, y: box.top + point.y * box.height / seen.tall }; };
    canvas.addEventListener("webglcontextlost", () => { end(); view.lost?.(); });
    if (still) draw(0); else loop = win.requestAnimationFrame(tick);
    function end() { if (ended) return; ended = true; win.cancelAnimationFrame(loop); win.clearTimeout(sharpening); win.clearTimeout(waiting); veiled.forEach(map => layVeil(map, null)); canvas.remove(); gl.getExtension("WEBGL_lose_context")?.loseContext(); }
    return {
      // The map has moved: drawn again in the same frame.
      moved: () => draw(still ? 0 : win.performance.now(), true),
      end
    };
  }

  // How much of the road map in a Leaflet layer is still only another zoom's, stretched or shrunk (0 to 1), for frame(). A
  // stretched one steps back meanwhile: its letters had stood there several times their size (Jeremy, 2026-12-20: "why does
  // it look so bad when you zoom in"); one step closer is left alone, or the land would blink. Off: as it was.
  function roadsToCome(layer, zoom, off = false) {
    let asked = 0, here = 0, nearest = 9;
    for (const tile of off ? [] : Object.values(layer?._tiles || {})) {
      if (tile.coords.z !== layer._tileZoom) { if (tile.loaded) nearest = Math.min(nearest, Math.abs(zoom - tile.coords.z)); }
      else if (tile.current) { asked += 1; if (tile.loaded) here += 1; }
    }
    for (const [level, { el }] of Object.entries(layer?._levels || {})) {
      const past = off ? 0 : zoom - level, opacity = past > 1.1 ? String(Math.max(0.15, Math.round((2.3 - past * 1.2) * 20) / 20)) : "";
      if (el.style.opacity !== opacity) el.style.opacity = opacity;
    }
    return asked ? (1 - here / asked) * Math.max(0, Math.min(1, (nearest - 1.1) / 0.7)) : 0;
  }

  // Where the website's flat map is now, for frame().
  function flatGround(map) {
    const { x: wide, y: tall } = map.getSize(), zoom = map.getZoom(), scale = 256 * 2 ** zoom, origin = map.getPixelOrigin(), pane = map._getMapPanePos(), center = map.getCenter();
    return { wide, tall, scale, ground: [scale, 0, pane.x - origin.x, 0, scale, pane.y - origin.y, 0, 0, 1], middle: mercator([center.lng, center.lat]) };
  }
  // The same for a MapLibre map's road map, from its source: how far the map has come since that was last whole.
  function sourceToCome(map) {
    const id = ["mobile-terrain-basemap", "mobile-raster-basemap", "nli-base"].find(one => /openstreetmap/.test(map.getSource(one)?.tiles));
    if (!id) return 0;
    const zoom = map.getZoom();
    if (map.isSourceLoaded(id)) map.nliRoadsAt = zoom;
    return Math.max(0, Math.min(1, (Math.abs(zoom - (map.nliRoadsAt ?? zoom)) - 1.1) / 0.7));
  }
  // The pale veil over the roads as a layer of a MapLibre map, under its shapes, and the plain land while the road map is
  // still to come. Without a land: off again.
  const VEIL = "nli-oral-stories-land";
  function layVeil(map, land, bare = 0) {
    try {
      if (!land) {
        if (map.getLayer(VEIL)) map.removeLayer(VEIL);
        if (map.getSource(VEIL)) map.removeSource(VEIL);
        return;
      }
      if (!map.getLayer(VEIL)) {
        const above = map.getStyle().layers.find(layer => !["background", "raster", "hillshade", "color-relief"].includes(layer.type))?.id;
        if (!map.getSource(VEIL)) map.addSource(VEIL, { type: "geojson", data: { type: "Feature", properties: {}, geometry: land } });
        map.addLayer({ id: VEIL, type: "fill", source: VEIL, paint: { "fill-color": "#f2f6f6", "fill-opacity": 0.46, "fill-opacity-transition": { duration: 160 } } }, above);
        map.nliVeil = 0.46;
      }
      const wanted = bare > 0.5 ? 0.96 : bare > 0 ? map.nliVeil : 0.46;
      if (wanted !== map.nliVeil) map.setPaintProperty(VEIL, "fill-opacity", map.nliVeil = wanted);
    } catch { /* the map's style is not there yet, or no longer: at the next frame */ }
  }
  // Room for the marks among a MapLibre map's own names: an empty picture of each mark's size, which the names keep clear of.
  const GUARD = "nli-oral-stories-marks";
  // Where a land's name may stand when its own spot is taken, in its letters' height: close by, and closer in, where the
  // lands are wide, clear of a whole button. Each side only once: the map remembers a name's side, and forgets a second of it.
  const NAMES = "mobile-territory-labels", CLOSE = ["center", [0, 0], "top", [0, 0.7], "bottom", [0, -0.7]];
  const ASIDE = ["step", ["zoom"], ["literal", [...CLOSE, "left", [0.7, 0], "right", [-0.7, 0]]],
    9.5, ["literal", [...CLOSE, "left", [2.4, 0], "right", [-2.4, 0], "top-left", [-4, 2.4], "bottom-left", [-4, -2.4]]]];
  const OVER_MAP = "#mobile-activity-open, #mobile-notifications-open, #mobile-ar-open, #mobile-map-3d, #mobile-map-locate, #oral-stories-toggle, #land-history-toggle, .mobile-map-shell > .oral-stories-guide";
  function guardNames(map, marks) {
    try {
      if (map.getLayer(NAMES) && Boolean(map.getLayer(GUARD)) !== Boolean(marks)) map.setLayoutProperty(NAMES, "text-variable-anchor-offset", marks ? ASIDE : undefined);
      if (!marks) {
        if (map.getLayer(GUARD)) map.removeLayer(GUARD);
        if (map.getSource(GUARD)) map.removeSource(GUARD);
        return;
      }
      const data = { type: "FeatureCollection", features: marks.map(({ at, wide, tall = 34, offset = [0, 0] }) => {
        const icon = `${GUARD}-${wide}-${tall}`;
        if (!map.hasImage(icon)) map.addImage(icon, { width: wide, height: tall, data: new Uint8Array(wide * tall * 4) });
        return { type: "Feature", geometry: { type: "Point", coordinates: at }, properties: { icon, offset } };
      }) };
      if (map.getSource(GUARD)) return void map.getSource(GUARD).setData(data);
      map.addSource(GUARD, { type: "geojson", data });
      map.addLayer({ id: GUARD, type: "symbol", source: GUARD, layout: { "icon-image": ["get", "icon"], "icon-offset": ["get", "offset"], "icon-allow-overlap": true } });
    } catch { /* the map's style is not there yet: at the next rest */ }
  }
  // And a MapLibre map, flat or leaning.
  function tiltedGround(map) {
    const camera = map.transform.currentTransform || map.transform, m = camera._pixelMatrix3D || camera._pixelMatrix, size = camera.worldSize;
    if (!m || !(size > 0)) return false;
    return { map, wide: camera.width, tall: camera.height, scale: size, leans: map.getPitch() > 1, bare: sourceToCome(map), lifted: Boolean(map.getTerrain?.()), middle: mercator([camera.center.lng, camera.center.lat]),
      ground: [m[0] * size, m[4] * size, m[12], m[1] * size, m[5] * size, m[13], m[3] * size, m[7] * size, m[15]] };
  }

  // ---- The mode ----------------------------------------------------------------------------------------------------
  // The mode's styles, named beside this script in the page's inert template.
  function ready(doc = document) {
    const named = doc.getElementById("nli-oral-stories-runtime")?.content.querySelector("link");
    if (!named || doc.querySelector(`link[href="${named.getAttribute("href")}"]`)) return Promise.resolve();
    return new Promise(done => {
      const link = doc.importNode(named, true);
      link.addEventListener("load", done, { once: true });
      link.addEventListener("error", done, { once: true });
      doc.head.append(link);
    });
  }

  // page: { button, guideHost(), host(), mount(canvas), frame(canvas) (both for createRipples), project(), ensureLand(),
  //         fitGuide(guide)? (the list's room in a small map, where it starts folded),
  //         watch({ moved, moving, settled }) -> stop (moved: at each of the map's own frames; moving: the picture can't
  //         follow, so it steps out until settled),
  //         names()? (the lands' names on the page: { element, holds(x, y): is that spot on its land }) or map()? (the MapLibre map that draws them),
  //         addMarker(place, element) -> { remove } | null, openStory(slug), redraw(enabled), leaveOthers(), showIsland(),
  //         showPlaces([[west, south], [east, north]]) }
  function createController(page) {
    const { button } = page, doc = button.ownerDocument, win = doc.defaultView;
    let enabled = false, guide = null, markers = [], ripples = null, unwatch = null, settling = 0, leaving = 0, turn = 0, joined = "";

    function open(slug) {
      page.openStory(slug);
      if (guide) guide.open = false;   // the map shows the place now, where the list would stand over it
      // The recording, not the top of the page: the section is drawn once the place's full text has arrived.
      const until = win.performance.now() + 9000, mine = turn += 1;
      let first = 0, settled = false;
      // A visitor who scrolls meanwhile has the page to themself.
      for (const name of ["pointerdown", "wheel", "keydown"]) win.addEventListener(name, () => { if (mine === turn) turn += 1; }, { once: true, passive: true, capture: true });
      const look = () => {
        if (mine !== turn || !enabled) return;
        const player = [...doc.querySelectorAll('iframe[src*="youtube.com/embed"], iframe[src*="soundcloud.com/player"], iframe[src*="player.pbs.org"]')].find(frame => frame.getClientRects().length);
        if (player) {
          // The section's heading with the player under it, or the player alone where words or a picture come first.
          const card = player.closest(".section, section") || player, height = player.offsetHeight;
          const near = player.getBoundingClientRect().bottom - card.getBoundingClientRect().top < height + 120;
          // Looked at again for two seconds, since the rest of the page may still be coming in over it.
          first ||= win.performance.now();
          const { top, bottom } = player.getBoundingClientRect();
          if (!settled || top < 60 || bottom > win.innerHeight) {
            (near ? card : player.closest("figure") || player).scrollIntoView({ block: near ? "start" : "center", behavior: "auto" });
            // In the app's short sheet the player's own foot comes first: its play button is in the lower half.
            if (player.getBoundingClientRect().bottom > win.innerHeight - 24) player.scrollIntoView({ block: "end", behavior: "auto" });
          }
          settled = true;
          if (win.performance.now() - first < 2000) win.setTimeout(look, 300);
          return;
        }
        if (win.performance.now() < until) win.setTimeout(look, 250);
      };
      win.setTimeout(look, 400);
    }

    function makeGuide() {
      const made = doc.createElement("details");
      made.className = "oral-stories-guide";
      // In the app's smaller map it waits folded, so that the island shows.
      made.open = !page.fitGuide;
      made.addEventListener("toggle", () => page.fitGuide?.(made));
      made.innerHTML = `<summary>${TITLE}<small>${PLACES.length} places with a recording you can play</small></summary><ul>${PLACES.map(place =>
        `<li><button type="button" data-story="${place.slug}">${SPEAKER}<span><strong>${escape(place.name)}</strong>${escape(place.told)}<small>${escape(place.length)}</small></span></button></li>`).join("")}</ul>`;
      made.addEventListener("click", event => { const pressed = event.target.closest("[data-story]"); if (pressed) open(pressed.dataset.story); });
      // Pointed at in the list, a place shows itself on the map.
      for (const row of made.querySelectorAll("[data-story]")) {
        const mark = on => markers.forEach(({ place, places, element }) => element.classList.toggle("is-called", on && (places || [place]).some(one => one.slug === row.dataset.story)));
        row.addEventListener("pointerenter", () => mark(true));
        row.addEventListener("pointerleave", () => mark(false));
      }
      for (const name of ["pointerdown", "dblclick", "wheel", "touchstart"]) made.addEventListener(name, event => event.stopPropagation(), { passive: true });
      page.guideHost().append(made);
      return made;
    }

    function makeMarker(place) {
      const made = doc.createElement("button");
      made.type = "button";
      made.className = "oral-story-marker";
      made.title = `${place.told} (${place.length})`;
      made.innerHTML = `<i>${SPEAKER}</i><span>${escape(place.name)}</span>`;
      made.addEventListener("click", event => { event.stopPropagation(); open(place.slug); });
      const marker = page.addMarker(place, made);
      return marker && { place, element: made, remove: () => void marker.remove() };
    }
    function makeShared(places) {
      const made = doc.createElement("button"), at = [0, 1].map(axis => places.reduce((sum, place) => sum + place.at[axis], 0) / places.length);
      made.type = "button";
      made.className = "oral-story-marker";
      made.title = places.map(place => place.name).join(", ");
      made.setAttribute("aria-label", `${places.length} stories here: ${made.title}`);
      made.innerHTML = `<i>${SPEAKER}</i><span>${places.length} stories<em> here</em></span>`;
      made.addEventListener("click", event => {
        event.stopPropagation();
        const edge = (axis, pick) => pick(...places.map(place => place.at[axis]));
        page.showPlaces([[edge(0, Math.min), edge(1, Math.min)], [edge(0, Math.max), edge(1, Math.max)]]);
      });
      const marker = page.addMarker({ at }, made);
      return { places, at, element: made, remove: () => void marker.remove() };
    }

    // Places that would stand on one another share one mark, which flies to them where it is pressed. Names that only touch
    // step apart, north to south; one that would run off the window stands on its place's other side.
    function spread() {
      const box = page.host().getBoundingClientRect(), step = 38;
      const spots = markers.filter(marker => marker.place).map(marker => ({ marker, at: page.project(...marker.place.at) })).filter(spot => spot.at);
      const sets = [];
      for (const spot of spots) {
        const near = sets.filter(set => set.some(one => Math.hypot(one.at.x - spot.at.x, one.at.y - spot.at.y) < 30));
        for (const set of near) sets.splice(sets.indexOf(set), 1);
        sets.push([spot, ...near.flat()]);
      }
      const many = sets.filter(set => set.length > 1).map(set => set.map(spot => spot.marker.place)).map(places => places.sort((a, b) => b.at[1] - a.at[1]));
      const key = many.map(places => places.map(place => place.slug).join()).sort().join("|");
      if (key !== joined) {
        joined = key;
        markers = markers.filter(marker => marker.place || marker.remove());
        for (const places of many) markers.push(makeShared(places));
      }
      const together = new Set(many.flat());
      const stands = markers.map(({ place, at: middle, element }) => {
        const hidden = place && together.has(place);
        element.classList.toggle("is-joined", Boolean(hidden));
        if (hidden) return null;
        const at = page.project(...(place?.at || middle)), wide = element.offsetWidth || 120;
        if (!at) return null;
        const left = at.x + wide - 17 > box.width - 58;   // the map's own buttons stand at this edge
        return { element, left, place: place?.at || middle, point: at.x, north: (place?.at || middle)[1], x: left ? at.x + 17 - wide : at.x - 17, wide, spot: at.y, y: at.y };
      }).filter(Boolean);
      const meet = (a, b) => a.x < b.x + b.wide + 4 && b.x < a.x + a.wide + 4 && Math.abs(a.y - b.y) < step - 0.5;
      const stacks = stands.map(one => [one]);
      for (let i = 0; i < stacks.length; i += 1) for (let k = i + 1; k < stacks.length; k += 1) {
        if (!stacks[i].some(a => stacks[k].some(b => meet(a, b)))) continue;
        const stack = [...stacks[i], ...stacks[k]].sort((a, b) => b.north - a.north);
        const middle = stack.reduce((sum, one) => sum + one.spot, 0) / stack.length;
        stack.forEach((one, n) => { one.y = middle + (n - (stack.length - 1) / 2) * step; });
        stacks.splice(k, 1);
        stacks[i] = stack;
        i = -1;   // a taller stack may reach another one
        break;
      }
      for (const one of stands) {
        one.element.classList.toggle("is-left", one.left);
        one.element.style.setProperty("--shift", `${Math.round(one.y - one.spot)}px`);
      }
      const list = guide?.open && guide.checkVisibility?.() ? [guide.getBoundingClientRect()] : [];
      clearNames([...stands.map(one => ({ left: box.left + one.x, right: box.left + one.x + one.wide, top: box.top + one.y - 17, bottom: box.top + one.y + 17 })), ...list]);
      const map = page.map?.();
      if (map) guardNames(map, [...stands.map(one => ({ at: one.place, wide: Math.round(one.wide), offset: [one.x + one.wide / 2 - one.point, one.y - one.spot] })), ...controls(map, box)]);
    }

    // What lies over the app page's map keeps its room too: a land's name stood half under the buttons (Jeremy's S25,
    // 2026-12-20). So do the strips beside the map: free to the map library, where a name would stand off the screen.
    function controls(map, box) {
      const room = (x, y, wide, tall) => ({ at: map.unproject([x, y]).toArray(), wide: Math.round(wide), tall: Math.round(tall) });
      return [
        ...[...doc.querySelectorAll(OVER_MAP)].filter(one => one.checkVisibility?.({ visibilityProperty: true }) && !one.open).map(one => {
          const { left, top, width, height } = one.getBoundingClientRect();
          return room(left + width / 2 - box.left, top + height / 2 - box.top, width, height);
        }),
        room(-61, box.height / 2, 120, box.height), room(box.width + 61, box.height / 2, 120, box.height)
      ];
    }

    // The lands' names stand clear of the marks and the list: moved aside as little as it takes, with their middle still on
    // their own land; where that can't be, out.
    function clearNames(taken) {
      const stands = (page.names?.() || []).map(({ element, holds }) => {
        element.style.translate = element.style.visibility = "";
        const { left, right, top, bottom } = element.getBoundingClientRect();
        return { element, holds, left, right, top, bottom };
      });
      const meet = (a, b) => a.left < b.right + 4 && b.left < a.right + 4 && a.top < b.bottom + 2 && b.top < a.bottom + 2;
      for (const one of stands) {
        const over = taken.filter(other => meet(one, other));
        if (!over.length) continue;
        const moved = ([x, y]) => ({ left: one.left + x, right: one.right + x, top: one.top + y, bottom: one.bottom + y });
        const others = [...taken, ...stands.filter(other => other !== one && !other.out)], steps = [0, 12, -12, 24, -24, 36, -36, 48, -48];
        const ways = over.flatMap(other => steps.flatMap(step => [[other.right + 5 - one.left, step], [other.left - 5 - one.right, step], [step * 2, other.bottom + 3 - one.top], [step * 2, other.top - 3 - one.bottom]]));
        const way = ways.filter(([x, y]) => Math.hypot(x, y) < 130).sort((a, b) => Math.hypot(...a) - Math.hypot(...b))
          .find(([x, y]) => !others.some(other => meet(moved([x, y]), other)) && one.holds((one.left + one.right) / 2 + x, (one.top + one.bottom) / 2 + y));
        if (way) { one.element.style.translate = way.map(value => `${Math.round(value)}px`).join(" "); Object.assign(one, moved(way)); }
        else { one.element.style.visibility = "hidden"; one.out = true; }
      }
    }

    function start() {
      markers = PLACES.map(makeMarker).filter(Boolean);
      const settle = () => {
        win.clearTimeout(settling);
        settling = win.setTimeout(() => {
          if (!enabled) return;
          spread();
        }, 140);
      };
      unwatch = page.watch({ moved: () => ripples?.moved(), settled: settle });
      page.ensureLand().then(mask => {
        if (!enabled || ripples || !mask?.geometry) return;
        const plain = () => { ripples = null; if (enabled) doc.body.classList.add("oral-stories-plain"); };
        ripples = createRipples({ ...page, lost: plain }, PLACES, mask.geometry, doc);
        if (!ripples) plain();
      }).catch(() => null);
      settle();
    }

    function stop() {
      win.clearTimeout(settling);
      turn += 1;
      unwatch?.(); unwatch = null;
      ripples?.end(); ripples = null;
      if (page.map) guardNames(page.map(), null);
      doc.body.classList.remove("oral-stories-plain");
      markers.forEach(marker => marker.remove()); markers = []; joined = "";
    }

    function setEnabled(next, { writeRoute = true, show = true } = {}) {
      next = Boolean(next);
      if (next === enabled) return false;
      if (next) page.leaveOthers();
      enabled = next;
      button.setAttribute("aria-pressed", String(enabled));
      button.title = enabled ? "Return to the normal map" : "Places with a recording you can play";
      doc.body.classList.toggle("oral-stories-active", enabled);
      // While the Android app's own map comes back, this page's keeps its picture: the normal map's markers stay out of it.
      win.clearTimeout(leaving);
      doc.body.classList.toggle("oral-stories-leaving", !enabled);
      if (!enabled) leaving = win.setTimeout(() => doc.body.classList.remove("oral-stories-leaving"), 1500);
      guide ||= makeGuide();
      guide.hidden = !enabled;
      if (enabled) guide.open = !page.fitGuide;
      page.fitGuide?.(guide);
      page.redraw(enabled);
      if (enabled) { if (show) page.showIsland(); start(); } else stop();
      if (writeRoute) {
        const url = new URL(win.location.href);
        if (enabled) url.searchParams.set("mode", MODE);
        else if (url.searchParams.get("mode") === MODE) url.searchParams.delete("mode");
        win.history.replaceState(win.history.state, "", `${url.pathname}${url.search}${url.hash}`);
      }
      return true;
    }

    return Object.freeze({ get enabled() { return enabled; }, setEnabled, includes: belongs, open, arrange: () => { if (enabled && markers.length) spread(); } });
  }

  return Object.freeze({ TITLE, MODE, PLACES, placeFor, belongs, basinsFor, roadsToCome, flatGround, tiltedGround, ready, createController });
});
