// The animals of the 3D map in three dimensions (Jeremy, 2026-12-16: "start on the 3d animals for the 3d map"): the deer,
// the birds, the whale, the dog and the others in place of their flat icons, on the same ways at the same places. The
// models are the headset map's own (assets/quest/animals.bin, made by scripts/quest/build-animals.py; how they move is
// assets/js/quest-animals.js there, followed here).
//
// Each animal is drawn into a small canvas inside its own marker, so everything the marker does stays as it was: nearer
// things in front, the haze and the horizon, hills, hover cards, clicks, the tour. One WebGL canvas, never on the page,
// draws all that are due side by side and each marker takes its piece. The flat icon stays in the marker, hidden, and
// comes back when 3D is turned off or anything here fails.
//
// Loaded by shared-terrain-map.js once the 3D view has settled, with the woods and the buildings. ?animals=flat leaves
// the flat icons. qa/tools/map-animals-3d.mjs checks it.
//
// The app page's 3D map has them too, and its people ("bio icons") in three dimensions (Jeremy, 2026-12-19: "put the 3d
// animals and bio icons into the mobile app 3d mode"): attachTo takes MapLibre's own markers, which the app's script
// keeps. qa/tools/app-figures-3d.mjs checks that one.
(function () {
  "use strict";

  // Beside this script, on the website and at the app's address alike. Both may keep it for a year: the version is the
  // file's own (verify-map-animals-3d.js).
  const MODELS_URL = new URL("../quest/animals.bin?v=2a17241e", document.currentScript?.src || `${location.origin}/assets/js/`).href;
  const TURN = Math.PI * 2, RAD = Math.PI / 180;
  const clamp = (value, low, high) => Math.max(low, Math.min(high, value));
  const lerp = (a, b, t) => a + (b - a) * t;
  const smoothstep = (value, from, to) => { const t = clamp((value - from) / (to - from), 0, 1); return t * t * (3 - 2 * t); };
  const pulse = (from, to, t) => smoothstep(t, from, from + (to - from) * 0.25) * (1 - smoothstep(t, to - (to - from) * 0.25, to));
  // The short way from one angle to another.
  const between = (from, to) => Math.atan2(Math.sin(to - from), Math.cos(to - from));

  // ---- Size
  // One unit of the models, in CSS pixels, at the map's zoom (Leaflet's): about the flat icons' size far out, growing as
  // the visitor comes down to the ground.
  const UNIT_STOPS = [[8, 11], [9, 12.5], [10, 15], [11, 18], [12, 21.5], [13, 25], [15, 34], [17, 46], [19, 54]];
  // The whale keeps its size beside the others; the smallest and the thinnest are drawn larger, or the woods hide them.
  const LARGER = {
    whaling: 1.35, snakes: 1.55, "american-eel": 1.4, quail: 1.6, partridge: 1.5, "whip-poor-will": 1.5, dove: 1.4, crow: 1.3,
    gull: 1.25, "american-black-duck": 1.2, "eastern-cottontail": 1.2, "eastern-box-turtle": 1.15
  };
  function unitAt(zoom, stops = UNIT_STOPS) {
    if (zoom <= stops[0][0]) return stops[0][1];
    for (let i = 1; i < stops.length; i++) {
      const [z1, u1] = stops[i], [z0, u0] = stops[i - 1];
      if (zoom <= z1) return lerp(u0, u1, (zoom - z0) / (z1 - z0));
    }
    return stops[stops.length - 1][1];
  }

  // The people, from the soles up: the flat figure's size far out, where fifty of them stand on the island, and by a deer
  // about as tall as they should be near the ground. One in a canoe, and the app page's animals (its flat icons are smaller
  // than the website's), are drawn smaller far out for the same reason.
  const PERSON_STOPS = [[8, 14], [10, 17], [11, 20], [12, 24], [13, 30], [15, 47], [17, 68], [19, 80]];
  const AFLOAT_STOPS = [[10, 0.68], [14, 1]], APP_STOPS = [[10, 0.86], [14, 1]];

  // ---- The models

  let reading = null;
  function readModels() {
    return reading ||= fetch(MODELS_URL).then(answer => {
      if (!answer.ok) throw new Error(`animals.bin answered ${answer.status}`);
      return answer.arrayBuffer();
    }).then(raw => {
      const long = new DataView(raw).getUint32(0, true), base = long + 4;
      return new Map(JSON.parse(new TextDecoder().decode(new Uint8Array(raw, 4, long))).map(one => [one.name, { ...one, raw, base: base + one.at }]));
    }).catch(error => { reading = null; throw error; });
  }
  // The people aren't in the file: the map's own cream figure, made here in the round, and the same one kneeling in a
  // dugout, a log hollowed with fire: blunt ends, straight sides, charred inside (how Shinnecock elders told M. R.
  // Harrington in 1902 the old canoes were made; the paddle is after the one from Canoe Place he drew). One unit tall, x
  // forward, the paddle on joint 1.
  const CREAM = [205, 188, 163], WOOD = [126, 84, 46], CHAR = [58, 42, 31], OAK = [176, 133, 80];
  function makePeople() {
    const parts = [];
    let points = [], faces = [];
    const spot = (x, y, z, colour, limb = 0) => points.push([x, y, z, colour, limb]) - 1;
    // Rings of spots joined one to the next, each ring a closed loop or (open) a strip; `back` turns its outside round.
    const join = (rings, open, back) => {
      for (let i = 1; i < rings.length; i++) for (let k = 0, n = rings[i].length; k < n - (open ? 1 : 0); k++) {
        const a = rings[i - 1][k], b = rings[i - 1][(k + 1) % n], c = rings[i][k], d = rings[i][(k + 1) % n];
        faces.push(...(back ? [[a, b, c], [b, d, c]] : [[a, c, b], [b, c, d]]));
      }
    };
    const turned = (profile, x, y, colour) => join(profile.map(([r, h]) => Array.from({ length: 14 }, (_, k) => spot(x + Math.cos(k / 14 * TURN) * r, y + h, -Math.sin(k / 14 * TURN) * r, colour))), false, true);
    const figure = (x, y, from) => {
      turned([[0.001, 0], [0.1, 0.005], [0.135, 0.04], [0.15, 0.2], [0.195, 0.42], [0.21, 0.54], [0.18, 0.64], [0.1, 0.695], [0.001, 0.71]].filter(([, h]) => h >= from), x, y, CREAM);
      turned(Array.from({ length: 9 }, (_, k) => [Math.max(0.001, Math.sin(k / 8 * Math.PI) * 0.12), 0.87 - Math.cos(k / 8 * Math.PI) * 0.12]), x, y, CREAM);
    };
    const keep = (name, about) => { parts.push(packed(name, points, faces, about)); points = []; faces = []; };
    figure(0, 0, 0);
    keep("person", {});
    figure(-0.2, -0.17, 0.2);
    // The dugout: its sides from rim to rim under the log, then the hollow.
    const LONG = 0.82, HALF = 0.215, stations = [-1, -0.96, -0.86, -0.66, -0.3, 0, 0.3, 0.66, 0.86, 0.96, 1];
    const hull = (thin, floor, colour, back) => join(stations.map(s => {
      const full = Math.pow(1 - Math.pow(Math.abs(s), 5), 0.5), half = Math.max(0.03, full * HALF) - thin, rise = 0.03 * s * s;
      return Array.from({ length: 9 }, (_, k) => { const a = k / 8 * Math.PI, deep = Math.pow(Math.abs(Math.sin(a)), 0.6); return spot(s * (LONG - thin), 0.25 + rise - deep * (0.25 + rise - floor) * Math.max(0.35, full), Math.cos(a) * Math.max(half, 0.005), colour); });
    }), true, back);
    hull(0, 0, WOOD, true);
    hull(0.04, 0.07, CHAR, false);
    // The rim between the two.
    const outer = stations.length * 9, first = points.length - outer * 2;
    for (const side of [0, 8]) for (let i = 1; i < stations.length; i++) {
      const a = first + (i - 1) * 9 + side, b = first + i * 9 + side, c = a + outer, d = b + outer;
      const rim = [a, b, c, d].map(at => spot(...points[at].slice(0, 3), [154, 108, 62]));
      faces.push(...(side ? [[rim[0], rim[2], rim[1]], [rim[1], rim[2], rim[3]]] : [[rim[0], rim[1], rim[2]], [rim[1], rim[3], rim[2]]]));
    }
    // The paddle: a pole and a long blade, flat ahead and behind.
    const pole = [[0.62, 0.016, 0.016], [0.2, 0.016, 0.016], [0.14, 0.02, 0.05], [-0.02, 0.014, 0.058], [-0.12, 0.012, 0.03]];
    join(pole.map(([y, x, z]) => [[x, z], [x, -z], [-x, -z], [-x, z]].map(([px, pz]) => spot(0.08 + px, y, 0.29 + pz, OAK, 1))));
    keep("person+canoe", { joints: [[0, 0, 0], [0.08, 0.52, 0.29]] });
    return parts;
  }
  // A made model as the file has them: places, colours and joints, how far each follows its joint, and the triangles.
  function packed(name, points, faces, about) {
    const n = points.length, raw = new ArrayBuffer(Math.ceil(n * 13 / 4) * 4 + faces.length * 6), places = new Int16Array(raw, 0, n * 4), shades = new Uint8Array(raw, n * 8, n * 4);
    const reach = Math.max(...points.map(([x, y, z]) => Math.max(Math.abs(x), Math.abs(y), Math.abs(z))));
    points.forEach(([x, y, z, colour, limb], i) => {
      places.set([x, y, z].map(value => Math.round(value / reach * 32767)), i * 4);
      shades.set([...colour, limb], i * 4);
    });
    new Uint8Array(raw, n * 12, n).fill(255);
    new Uint16Array(raw, Math.ceil(n * 13 / 4) * 4).set(faces.flat());
    return { name, raw, base: 0, points: n, triangles: faces.length, reach, high: Math.max(...points.map(([, y]) => y)), size: 1, edge: [0.2, 0.19, 0.145, 1], ...about };
  }
  // A model's points as they lie in the file, with the way each faces worked out (as the headset's does), on its first use.
  function unpack(gl, model) {
    if (model.drawn) return model.drawn;
    const { raw, base, points: n, triangles, reach } = model;
    const spots = new Int16Array(raw, base, n * 4), index = new Uint16Array(raw, base + Math.ceil(n * 13 / 4) * 4, triangles * 3);
    const facing = new Float32Array(n * 3), bytes = new Int8Array(n * 4);
    let round = 0, low = 0;
    for (let i = 0; i < n; i++) {
      const x = spots[i * 4], y = spots[i * 4 + 1], z = spots[i * 4 + 2];
      round = Math.max(round, x * x + z * z);
      low = Math.min(low, y);
    }
    for (let t = 0; t < index.length; t += 3) {
      const a = index[t] * 4, b = index[t + 1] * 4, c = index[t + 2] * 4;
      const ux = spots[b] - spots[a], uy = spots[b + 1] - spots[a + 1], uz = spots[b + 2] - spots[a + 2];
      const vx = spots[c] - spots[a], vy = spots[c + 1] - spots[a + 1], vz = spots[c + 2] - spots[a + 2];
      const nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
      for (const k of [a, b, c]) { const at = k / 4 * 3; facing[at] += nx; facing[at + 1] += ny; facing[at + 2] += nz; }
    }
    for (let i = 0; i < n; i++) {
      const size = Math.hypot(facing[i * 3], facing[i * 3 + 1], facing[i * 3 + 2]) || 1;
      for (let k = 0; k < 3; k++) bytes[i * 4 + k] = Math.round(facing[i * 3 + k] / size * 127);
    }
    const buffer = (kind, data) => { const made = gl.createBuffer(); gl.bindBuffer(kind, made); gl.bufferData(kind, data, gl.STATIC_DRAW); return made; };
    return model.drawn = {
      points: buffer(gl.ARRAY_BUFFER, new Uint8Array(raw, base, n * 13)), faces: buffer(gl.ARRAY_BUFFER, bytes), index: buffer(gl.ELEMENT_ARRAY_BUFFER, index),
      count: index.length, n, round: Math.sqrt(round) / 32767 * reach, low: low / 32767 * reach
    };
  }

  // ---- Drawing
  // Right, up, and toward the viewer along the ground; `eye` is the cosine and sine of how high the viewer looks from.

  const VERTEX = `
attribute vec4 spot;
attribute vec4 shade;
attribute float follow;
attribute vec3 face;
uniform float reach;
uniform float angles[9];
uniform vec3 joints[9];
uniform vec4 wave;
uniform float wag;
uniform vec4 stance;
uniform float lift;
uniform vec2 eye;
uniform vec4 fit;
uniform float shadow;
uniform float edge;
varying vec3 colour;
varying vec3 facing;
varying float height;
vec3 limbTurned(vec3 p, int n, float by) {
  float a = angles[n] * by, c = cos(a), s = sin(a);
  return n > 6 ? vec3(p.x, p.y * c + p.z * s, p.z * c - p.y * s) : vec3(p.x * c - p.y * s, p.x * s + p.y * c, p.z);
}
vec3 stood(vec3 p) {
  p = vec3(p.x * stance.z - p.y * stance.w, p.x * stance.w + p.y * stance.z, p.z);
  return vec3(p.x * stance.x + p.z * stance.y, p.y, p.z * stance.x - p.x * stance.y);
}
void main() {
  vec3 at = spot.xyz * reach, moved = at, way = face;
  int limb = int(shade.a * 255.0 + 0.5);
  if (limb > 0) {
    moved = joints[limb] + limbTurned(moved - joints[limb], limb, follow);
    way = limbTurned(way, limb, follow);
  }
  if (limb == 5) moved.z += wag * follow * (joints[5].x - at.x);
  if (wave.x != 0.0) {
    float late = smoothstep(0.45, -0.5, at.x), sway = wave.x * (0.18 + 0.82 * late * late) * sin(wave.y * at.x + wave.z);
    if (wave.w > 0.5) moved.y += sway * late; else moved.z += sway;
  }
  vec3 p = stood(moved + normalize(way) * edge);
  p.y += lift;
  height = p.y;
  if (shadow > 0.5) p = vec3(p.x + p.y * 0.55, 0.0, p.z + p.y * 0.12);
  facing = stood(way);
  colour = shade.rgb * shade.rgb;
  gl_Position = vec4(p.x * fit.x + fit.z, (p.y * eye.x - p.z * eye.y) * fit.y + fit.w, -(p.y * eye.y + p.z * eye.x) * 0.12, 1.0);
}`;
  // Lit from the upper left, in front of the animal. Below the water it is seen through the water.
  const FRAGMENT = `
precision mediump float;
uniform vec4 flat_;
uniform float water;
varying vec3 colour;
varying vec3 facing;
varying float height;
void main() {
  if (flat_.a > 0.0) { gl_FragColor = vec4(flat_.rgb * flat_.a, flat_.a); return; }
  vec3 n = normalize(facing);
  float sun = max(dot(n, vec3(-0.42, 0.74, 0.53)), 0.0);
  vec3 lit = colour * (mix(vec3(0.40, 0.38, 0.36), vec3(0.80, 0.84, 0.90), n.y * 0.5 + 0.5) + vec3(0.95, 0.90, 0.80) * sun) + 0.012;
  vec3 seen = pow(min(lit, 1.0), vec3(0.4545));
  float clear = 1.0;
  if (water > 0.5 && height < 0.0) {
    float deep = clamp(-height * 7.0, 0.0, 1.0);
    seen = mix(seen, vec3(0.42, 0.62, 0.72), 0.35 + 0.4 * deep);
    clear = 0.62 - 0.4 * deep;
  }
  gl_FragColor = vec4(seen * clear, clear);
}`;

  const EDGE = 0.5;      // in CSS pixels
  // Copying from a WebGL canvas makes Firefox wait for the graphics card, each time (62 ms for all the animals, measured
  // 2026-12-16; Chrome 0.2 ms). There the drawing's pixels are asked for, and fetched a frame later when they are ready.
  // On an Android tablet the copies hold up the whole page instead (2026-12-19: the resting map at 6 pictures a second,
  // 43 this way and 45 with flat icons).
  const PIXELS_LATER = Boolean(window.WebGL2RenderingContext && (window.CSS?.supports?.("-moz-appearance", "none") || /Android/.test(navigator.userAgent)));
  async function makePainter() {
    const canvas = document.createElement("canvas");
    const gl = canvas.getContext(PIXELS_LATER ? "webgl2" : "webgl", { alpha: true, antialias: true, stencil: true, depth: true, premultipliedAlpha: true, powerPreference: "low-power" });
    if (!gl) throw new Error("no WebGL for the animals");
    const program = gl.createProgram();
    for (const [kind, text] of [[gl.VERTEX_SHADER, VERTEX], [gl.FRAGMENT_SHADER, FRAGMENT]]) {
      const shader = gl.createShader(kind);
      gl.shaderSource(shader, text);
      gl.compileShader(shader);
      gl.attachShader(program, shader);
    }
    gl.linkProgram(program);
    // Made ready beside the page where the browser can: asking too early would hold the page until it is.
    const beside = gl.getExtension("KHR_parallel_shader_compile"), until = performance.now() + 4000;
    while (beside && !gl.getProgramParameter(program, beside.COMPLETION_STATUS_KHR) && !gl.isContextLost() && performance.now() < until) await new Promise(next => window.setTimeout(next, 30));
    if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw new Error(`the animals' program: ${gl.getProgramInfoLog(program) || gl.getAttachedShaders(program).map(one => gl.getShaderInfoLog(one)).join(" ")}`);
    const at = Object.fromEntries(["spot", "shade", "follow", "face"].map(name => [name, gl.getAttribLocation(program, name)]));
    const to = Object.fromEntries(["reach", "angles", "joints", "wave", "wag", "stance", "lift", "eye", "fit", "shadow", "edge", "flat_", "water"].map(name => [name, gl.getUniformLocation(program, name)]));
    gl.useProgram(program);
    for (const place of Object.values(at)) gl.enableVertexAttribArray(place);
    gl.enable(gl.DEPTH_TEST);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    const spray = { points: gl.createBuffer(), faces: gl.createBuffer(), count: 0 };
    function bind(shape, n) {
      gl.bindBuffer(gl.ARRAY_BUFFER, shape.points);
      gl.vertexAttribPointer(at.spot, 4, gl.SHORT, true, 8, 0);
      gl.vertexAttribPointer(at.shade, 4, gl.UNSIGNED_BYTE, true, 4, n * 8);
      gl.vertexAttribPointer(at.follow, 1, gl.UNSIGNED_BYTE, true, 1, n * 12);
      gl.bindBuffer(gl.ARRAY_BUFFER, shape.faces);
      gl.vertexAttribPointer(at.face, 3, gl.BYTE, true, 4, 0);
    }
    // A right whale's breath goes up in two, like a V: t from 0 to 1.
    function blow(pose, t) {
      const spots = [], wide = 0.075 * (0.5 + 0.7 * t), tall = 0.36 * Math.min(1, t * 5) * (1 - 0.25 * t);
      for (const side of [1, -1]) for (let i = 0; i < 7; i++) {
        const ring = a => [0.3 + Math.cos(a) * wide - tall * 0.12, 0.085 + tall, side * tall * 0.45 + Math.sin(a) * wide];
        spots.push([0.3, 0.085, 0], ring(i / 7 * TURN), ring((i + 1) / 7 * TURN));
      }
      const n = spots.length, data = new ArrayBuffer(n * 13), points = new Int16Array(data, 0, n * 4);
      spots.forEach((spot, i) => spot.forEach((value, k) => { points[i * 4 + k] = value * 32767; }));
      gl.bindBuffer(gl.ARRAY_BUFFER, spray.points);
      gl.bufferData(gl.ARRAY_BUFFER, data, gl.DYNAMIC_DRAW);
      gl.bindBuffer(gl.ARRAY_BUFFER, spray.faces);
      gl.bufferData(gl.ARRAY_BUFFER, new Int8Array(n * 4), gl.DYNAMIC_DRAW);
      bind(spray, n);
      gl.uniform1f(to.reach, 1);
      gl.uniform4f(to.wave, 0, 0, 0, 0);
      gl.uniform4f(to.flat_, 1, 1, 1, 0.7 * Math.min(1, t * 8) * (1 - t) ** 1.2);
      gl.enable(gl.BLEND);
      gl.depthMask(false);
      gl.drawArrays(gl.TRIANGLES, 0, n);
      gl.depthMask(true);
      gl.disable(gl.BLEND);
    }
    let store = null, room = 0;
    return {
      canvas, gl,
      get lost() { return gl.isContextLost(); },
      // Asks for the pixels of what was just drawn, and gives a function that answers them (premultiplied, the lowest row
      // first) once they are there, and null until then.
      pixels() {
        const { width, height } = canvas;
        gl.bindBuffer(gl.PIXEL_PACK_BUFFER, store ||= gl.createBuffer());
        if (room !== width * height * 4) gl.bufferData(gl.PIXEL_PACK_BUFFER, room = width * height * 4, gl.STREAM_READ);
        gl.readPixels(0, 0, width, height, gl.RGBA, gl.UNSIGNED_BYTE, 0);
        gl.bindBuffer(gl.PIXEL_PACK_BUFFER, null);
        const done = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0);
        gl.flush();
        return () => {
          if (gl.getSyncParameter(done, gl.SYNC_STATUS) !== gl.SIGNALED) return null;
          gl.deleteSync(done);
          const data = new Uint8Array(room);
          gl.bindBuffer(gl.PIXEL_PACK_BUFFER, store);
          gl.getBufferSubData(gl.PIXEL_PACK_BUFFER, 0, data);
          gl.bindBuffer(gl.PIXEL_PACK_BUFFER, null);
          return { data, width, height };
        };
      },
      // Draws every one of `list` in its own cell; each has {model, pose, box} (box in device pixels) and is told its cell.
      paint(list) {
        const wide = Math.max(...list.map(one => one.box.w)), tall = Math.max(...list.map(one => one.box.h));
        const across = Math.max(1, Math.min(list.length, Math.floor(2048 / wide))), rows = Math.ceil(list.length / across);
        // The canvas grows in steps and never shrinks by itself: giving it a new size clears and remakes all of it.
        const need = [across * wide, rows * tall].map(size => Math.ceil(size / 128) * 128);
        if (canvas.width < need[0] || canvas.height < need[1] || canvas.width * canvas.height > need[0] * need[1] * 6) {
          canvas.width = Math.max(need[0], 128);
          canvas.height = Math.max(need[1], 128);
        }
        gl.viewport(0, 0, canvas.width, canvas.height);
        gl.clearColor(0, 0, 0, 0);
        gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT | gl.STENCIL_BUFFER_BIT);
        gl.enable(gl.SCISSOR_TEST);
        list.forEach((one, i) => {
          const { model, pose, box } = one, shape = unpack(gl, model);
          const x = i % across * wide, y = Math.floor(i / across) * tall;
          one.cell = { x, y };
          gl.viewport(x, canvas.height - y - box.h, box.w, box.h);
          gl.scissor(x, canvas.height - y - box.h, box.w, box.h);
          bind(shape, shape.n);
          gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, shape.index);
          gl.uniform1f(to.reach, model.reach);
          gl.uniform1fv(to.angles, pose.angles);
          gl.uniform3fv(to.joints, jointsOf(model));
          gl.uniform4f(to.wave, ...pose.wave);
          gl.uniform1f(to.wag, pose.wag);
          gl.uniform4f(to.stance, Math.cos(pose.way), Math.sin(pose.way), Math.cos(pose.pitch), Math.sin(pose.pitch));
          gl.uniform1f(to.lift, pose.lift);
          gl.uniform2f(to.eye, Math.cos(pose.eye), Math.sin(pose.eye));
          gl.uniform4f(to.fit, box.unit * 2 / box.w, box.unit * 2 / box.h, box.x * 2 / box.w - 1, 1 - box.y * 2 / box.h);
          gl.uniform1f(to.water, pose.water ? 1 : 0);
          if (!pose.water) {
            // Its shadow on the ground, each spot of it once.
            gl.uniform1f(to.shadow, 1);
            gl.uniform4f(to.flat_, 0.05, 0.1, 0.16, pose.aloft > 0.2 ? 0.2 : 0.3);
            gl.enable(gl.STENCIL_TEST);
            gl.stencilFunc(gl.EQUAL, 0, 255);
            gl.stencilOp(gl.KEEP, gl.KEEP, gl.INCR);
            gl.disable(gl.DEPTH_TEST);
            gl.enable(gl.BLEND);
            gl.drawElements(gl.TRIANGLES, shape.count, gl.UNSIGNED_SHORT, 0);
            gl.disable(gl.BLEND);
            gl.disable(gl.STENCIL_TEST);
            // A thin light edge, so that a brown bird stands out from brown land; the people's is dark, as in their flat icon.
            gl.uniform1f(to.shadow, 0);
            gl.uniform1f(to.edge, (model.edge ? 1 : EDGE) / one.unit);
            gl.uniform4f(to.flat_, ...(model.edge || [1, 0.985, 0.94, 0.8]));
            gl.drawElements(gl.TRIANGLES, shape.count, gl.UNSIGNED_SHORT, 0);
            gl.uniform1f(to.edge, 0);
            gl.enable(gl.DEPTH_TEST);
          }
          gl.uniform1f(to.shadow, 0);
          gl.uniform4f(to.flat_, 0, 0, 0, 0);
          gl.drawElements(gl.TRIANGLES, shape.count, gl.UNSIGNED_SHORT, 0);
          if (pose.breath < 1) blow(pose, pose.breath);
        });
        gl.disable(gl.SCISSOR_TEST);
      },
      end() { gl.getExtension("WEBGL_lose_context")?.loseContext(); }
    };
  }
  function jointsOf(model) {
    if (!model.jointList) {
      model.jointList = new Float32Array(27);
      for (let n = 0; n < 9; n++) if (model.joints?.[n]) model.jointList.set(model.joints[n], n * 3);
    }
    return model.jointList;
  }

  // ---- How they move (quest-animals.js, in units of the animal's own length)

  function makeBody(name, all) {
    const standing = all.get(name), airborne = all.get(`${name}+fly`), swims = standing.wave?.[2] === 1, seed = name.length * 1.7 + name.charCodeAt(0);
    const angles = new Float32Array(9), shellfish = !standing.stride;
    let gait = seed, hurry = 0, aloft = 0, heading = null, model = standing;
    return {
      name, standing, airborne, swims, get moving() { return hurry > 0.06 || aloft > 0.02; },
      // `come`: how far it went since the last time, in its own lengths; `toward`: the way it went on the map (east is 0,
      // north a quarter turn), or null; `facing`: which way its flat icon looks.
      pose({ time, seconds, come, toward, facing, flying, afloat, still }) {
        const next = flying && airborne ? airborne : standing;
        if (next !== model) { model = next; angles.fill(0); }
        if (heading === null) heading = shellfish ? -Math.PI / 2 + Math.sin(seed * 7) * 0.5 : toward ?? (facing === "left" ? Math.PI : 0) + Math.sin(seed * 7) * 0.5;
        else if (toward !== null && !shellfish) heading += between(heading, toward) * (1 - Math.exp(-3.5 * seconds));
        const beat = (still ? 0 : time) + seed;
        const step = model.stride && !still ? clamp(come / model.stride * TURN, 0, 11 * seconds) : 0;
        gait += step;
        hurry += (clamp(step / Math.max(seconds, 1e-3) / 3, 0, 1) - hurry) * (1 - Math.exp(-4 * seconds));
        aloft += ((flying ? 0.85 : 0) - aloft) * (seconds ? 1 - Math.exp(-1.6 * seconds) : 1);
        const a = angles, swing = Math.sin(gait), quiet = 1 - hurry, look = beat % 19 / 19;
        const pose = { angles: a, wave: [0, 0, 0, 0], wag: 0, way: heading, pitch: 0, lift: 0, aloft, water: afloat && !flying, breath: 1 };
        if (flying && airborne) {
          const [rate, wide, glide] = model.beat, rest = glide ? smoothstep(Math.sin(beat * 0.55) + (glide - 0.5) * 1.6, 0, 0.5) : 0, flap = Math.sin(beat * Math.min(rate, 9)) * wide * (1 - rest) + 0.1;
          a[7] = flap;
          a[8] = -flap;
          a[6] = 0.06 * Math.sin(beat * 0.7);
          a[5] = 0.08 * Math.sin(beat * 0.9);
          pose.lift = -0.07 * Math.sin(beat * Math.min(rate, 9)) * wide * (1 - rest);
        } else if (model.gait === "hop") {
          a[1] = a[2] = 0.7 * swing * hurry;
          a[3] = a[4] = -0.8 * swing * hurry;
          pose.lift = 0.22 * Math.max(swing, 0) * hurry;
          pose.pitch = 0.2 * Math.cos(gait) * hurry;
          a[6] = 0.06 * Math.sin(beat * 1.1) - 0.28 * pulse(0.2, 0.5, look) * quiet;
        } else if (model.wave) {
          pose.wave = [model.wave[0] * (swims ? 1 : 0.45 + 0.55 * hurry), model.wave[1], beat * (swims ? 1.15 : 1.5) + gait, model.wave[2]];
        } else if (model.stride) {
          const far = (name === "eastern-box-turtle" ? 0.35 : airborne || name === "wild-turkey" ? 0.6 : 0.46) * hurry;
          a[1] = a[4] = far * swing;
          a[2] = a[3] = -far * swing;
          pose.lift = 0.012 * Math.abs(Math.cos(gait)) * hurry;
          a[6] = 0.04 * Math.sin(gait * 2) * hurry + (0.05 * Math.sin(beat * 0.8) - 0.42 * pulse(0.15, 0.4, look) - 0.3 * pulse(0.6, 0.72, look)) * quiet;      // now and then it bends to the ground
          a[5] = 0.12 * Math.sin(beat * 0.6) * quiet;
          pose.wag = name === "dog" ? 0.5 * Math.sin(beat * 7) * (quiet > 0.5 ? 1 : 0.4) : name === "raccoon" ? 0.25 * Math.sin(beat * 1.3) : 0;
        }
        if (swims) {
          a[7] = 0.22 * Math.sin(beat * 0.9);
          a[8] = -a[7];
          // Its back shows above the water; every half minute it leaps clear of it.
          const leap = still ? 0 : clamp(beat % 34 / 3.6, 0, 1), over = leap < 1 ? Math.sin(leap * Math.PI) : 0;
          pose.lift = -0.045 + 0.02 * Math.sin(beat * 0.7) + over * 0.42;
          pose.pitch = leap > 0 && leap < 1 ? 0.95 * Math.cos(leap * Math.PI) * Math.min(1, leap * 8, (1 - leap) * 8) : 0.05 * Math.sin(beat * 0.7);
          pose.breath = leap < 1 ? 1 : Math.min(1, beat % 34 % 8.5 / 2.4);
        } else if (afloat && !flying) {
          pose.lift += (model.floats ? 0.018 * Math.sin(beat * 1.3) : model.wave ? -0.05 : shellfish ? 0 : -0.2);      // a gull at rest sits on the water, its legs under it
          if (model.floats) pose.pitch += 0.03 * Math.sin(beat * 1.1);
          if (shellfish) pose.water = false;
        } else if (!flying && model.drawn) pose.lift -= model.drawn.low;
        pose.lift += aloft;
        return pose;
      },
      get model() { return model; }, get heading() { return heading; }
    };
  }

  // A person on foot looks the same from every side, so one is drawn anew only as the view of it changes; close by, one
  // who walks rocks from side to side. On the water: the dugout, pointing the way it goes, and the paddle's stroke.
  function makePerson(all, button) {
    const onFoot = all.get("person"), afloat = all.get("person+canoe"), angles = new Float32Array(9), seed = (button.getAttribute("aria-label") || "").length * 1.3;
    let heading = null, model = onFoot, going = false;
    return {
      name: "person", standing: onFoot, get model() { return model; }, get moving() { return going; },
      look() { model = button.dataset.onWater === "true" ? afloat : onFoot; return model === afloat ? heading : 0; },
      pace(tall) { return !going || (tall < 34 && model === onFoot) ? Infinity : tall < 22 ? 240 : 100; },
      pose({ time, seconds, come, toward, facing, unit, still }) {
        const beat = time * 2.4 + seed, pose = { angles, wave: [0, 0, 0, 0], wag: 0, way: 0, pitch: 0, lift: 0, aloft: 0, water: false, breath: 1 };
        going = come > 0 && !still;
        if (model === onFoot) {
          pose.facing = true;
          if (going && unit >= 34) { pose.pitch = 0.07 * Math.sin(beat); pose.lift = 0.035 * Math.abs(Math.cos(beat)); }
          return pose;
        }
        if (heading === null) heading = toward ?? (facing === "left" ? Math.PI : 0);
        else if (toward !== null) heading += between(heading, toward) * (1 - Math.exp(-3.5 * seconds));
        angles[1] = going ? 0.5 * Math.sin(beat * 0.8) : 0.3;
        pose.way = heading;
        return pose;
      }
    };
  }

  // ---- On the map

  const WHO = [
    [".native-animal-marker", marker => marker.dataset.nativeAnimal],
    [".whaling-whale-marker, .mobile-moving-whale-marker", () => "whaling"],
    [".moving-dog-marker, .mobile-moving-dog-marker", () => "dog"],
    [".mobile-moving-biography-marker", () => "person"]
  ];

  // The website's map: Leaflet's markers, which shared-terrain-map.js places over the land.
  const leafletMarkers = (lmap, m) => ({
    container: lmap.getContainer(),
    each(visit) {
      lmap.eachLayer(layer => { if (layer._icon && layer._latlng && layer._nliFarKind !== "person" && /native-animal|whale|moving-dog/.test(layer._icon.className)) visit(layer, layer._icon); });
    },
    place: marker => marker._latlng,
    spot: marker => marker._icon?._leaflet_pos,
    shown: marker => marker._nliInView !== false && marker._nliFar !== "hidden" && !marker._icon.classList.contains("nli-far"),
    far: marker => (typeof marker._nliFar === "number" ? marker._nliFar : 1),
    // Leaflet's "move" comes as setLatLng has placed it.
    follow(marker, stepped) { marker.on("move", stepped); return () => marker.off("move", stepped); },
    size: () => lmap._nliTerrain?.size || lmap.getSize(),
    pane: () => lmap._getMapPanePos(),
    moving: () => lmap._nliTerrain?.moving || m.isMoving(),
    // What "Nearer things in front" in shared-terrain-map.js takes as its size; it scales it as it does the flat icon's.
    art(marker, wide, tall) { marker._nliArtSize = wide && [wide / view3d(this.container), tall / view3d(this.container)]; }
  });
  const view3d = container => Number(container.style.getPropertyValue("--nli-3d-icon-scale")) || 1;

  // The app page's 3D map: MapLibre's own markers, in a set its script keeps of what stands on the ground.
  const mapLibreMarkers = (m, markers) => ({
    small: true,
    container: m.getContainer(),
    each(visit) { for (const marker of markers) if (marker._map === m) visit(marker, marker._element); },
    place: marker => marker._lngLat,
    spot: marker => marker._pos,
    shown(marker) {
      const { x, y } = marker._pos, { clientWidth: w, clientHeight: h } = this.container;
      return x > -60 && y > -60 && x < w + 60 && y < h + 60 && !marker._element.classList.contains("nli-far");
    },
    far: marker => marker._nliScale || 1,
    follow(marker, stepped) {
      marker.setLngLat = function (place) { Object.getPrototypeOf(this).setLngLat.call(this, place); stepped(); return this; };
      // Placed between whole pixels too: by whole ones a slow walker went in little jumps.
      const whole = marker._subpixelPositioning;
      marker._subpixelPositioning = true;
      return () => { delete marker.setLngLat; marker._subpixelPositioning = whole; };
    },
    size: () => ({ x: m.transform.width, y: m.transform.height }),
    pane: () => ({ x: 0, y: 0 }),
    moving: () => m.isMoving(),
    // How far it reaches past the marker's own box on each side, for the app's stacking and the pins it draws in front.
    art(marker, wide, tall) {
      const box = marker._element, reach = wide ? Math.max(0, Math.ceil((Math.max(wide - box.offsetWidth, tall - box.offsetHeight)) / 2)) : 0;
      if ((marker._nliReach || 0) === reach) return;
      marker._nliReach = reach;
      if (marker._nliBox) marker._nliBox.zoom = -1;      // read again at the next look
      box.style.setProperty("--nli-reach", `${reach}px`);
    }
  });

  const attach = (lmap, m) => stand(leafletMarkers(lmap, m), m);
  const attachTo = (m, markers) => stand(mapLibreMarkers(m, markers), m);

  async function stand(host, m) {
    const all = new Map(await readModels()), { container } = host;
    let painter = await makePainter(), remade = 0, remaking = false;
    for (const model of makePeople()) all.set(model.name, model);
    const still = window.matchMedia?.("(prefers-reduced-motion: reduce)");
    const habitats = new Map((window.NLI_SHARED_MAP_UTILS?.nativeAnimals || []).map(animal => [animal.slug, animal.habitat]));
    const animals = new Map(), counts = { paints: 0, drawn: 0, ms: 0, worst: 0 };
    let ended = false, timer = 0, frame = 0, looked = -Infinity, lastTick = 0, view = null, coming = null;

    // The markers that are animals: looked for again now and then, as one can be made anew.
    function gather(now) {
      looked = now;
      const here = new Set();
      host.each((marker, icon) => {
        for (const [selector, nameOf] of WHO) {
          const button = icon.matches(selector) ? icon : icon.querySelector(selector), name = button && nameOf(button);
          if (!name || !all.has(name)) continue;
          here.add(marker);
          const one = animals.get(marker);
          if (one?.button === button) { one.seen = button.checkVisibility?.({ visibilityProperty: true }) !== false; break; }      // hidden in Labels, or by land-loss mode
          if (one) one.leave();
          animals.set(marker, join(marker, button, name));
          break;
        }
      });
      for (const [marker, one] of animals) if (!here.has(marker)) { one.leave(); animals.delete(marker); }
    }
    function join(marker, button, name) {
      const canvas = document.createElement("canvas");
      canvas.className = "nli-animal-3d";
      canvas.setAttribute("aria-hidden", "true");
      const one = {
        marker, button, name, canvas, context: canvas.getContext("2d"), body: name === "person" ? makePerson(all, button) : makeBody(name, all), afloat: name === "whaling" || habitats.get(name) === "water",
        seen: true, drawnAt: 0, due: 0, spot: null, spotAt: 0, speed: 0, toward: null, key: "", shape: "", glide: null,
        leave() {
          unfollow();
          this.glide?.run?.cancel();
          button.classList.remove("is-3d");
          button.style.removeProperty("--nli-animal-top");
          canvas.remove();
          host.art(marker, 0, 0);
        }
      };
      // The glide starts as the marker steps, in the same frame. Begun
      // at the next look, up to 66 ms later, the picture stood a frame or two at the new spot, then went back to glide
      // there: about once a second, by 2 px at street zoom (Jeremy, 2026-12-17: "the bunny movement is kinda glitchy in 3d
      // vibrating"; qa/tools/follow-and-steady.mjs).
      const stepped = () => { if (view && canvas.parentNode && host.spot(marker)) follow(one, performance.now(), true); };
      const unfollow = host.follow(marker, stepped);
      return one;
    }

    // What the marker's own timer did since the last look: how fast it goes, and which way. The marker steps along a few
    // times a second; the picture glides from where it was, as the marker steps (`stepping`).
    function follow(one, now, stepping = false) {
      const { lat, lng } = host.place(one.marker), pos = host.spot(one.marker), last = one.spot;
      if (last && last.lat === lat && last.lng === lng) {
        if (now - one.spotAt > 2600) { one.speed = 0; one.toward = null; }
        if (pos) { last.x = pos.x; last.y = pos.y; }
        return;
      }
      one.spot = { lat, lng, x: pos?.x, y: pos?.y };
      const seconds = (now - one.spotAt) / 1000;
      one.spotAt = now;
      if (!last || seconds > 2.6) return;
      const east = (lng - last.lng) * Math.cos(lat * RAD), north = lat - last.lat;
      if (Math.hypot(east, north) < 1e-9) return;
      one.toward = Math.atan2(north, east);
      one.speed = Math.hypot(east, north) * 111320 / seconds;      // metres a second
      const dx = last.x - pos?.x, dy = last.y - pos?.y, far = Math.hypot(dx, dy);
      const moving = stepping ? host.moving() : view.moving;
      // Up to 300 px a step: the dog runs about 100 m a second and steps once a second, 130 px at street zoom (with 90, it
      // hopped there). The animals' ways have no breaks to glide across.
      if (moving || still?.matches || seconds < 0.08 || !(far > 0.4) || far > 300) return;
      // From where the picture is: a glide still under way when the next step comes has some way left to go.
      const { glide } = one, left = glide ? Math.max(0, 1 - (now - glide.at) / glide.ms) : 0;
      const x = dx + (glide?.x || 0) * left, y = dy + (glide?.y || 0) * left, ms = Math.min(1100, seconds * 1000);
      glide?.run?.cancel();
      // The marker's button glides, its picture in it: what takes the click is where the animal is seen (the picture
      // takes none). Only the picture gliding, the button was up to a step ahead of it: 60 px for the dog at street zoom,
      // and a click on the dog opened the land under it.
      const run = one.button.animate?.([{ translate: `${x.toFixed(2)}px ${y.toFixed(2)}px` }, { translate: "0px 0px" }], { duration: ms, easing: "linear" });
      one.glide = run ? { x, y, at: now, ms, run } : null;
    }

    // How the camera stands: its tilt and turn, and what a pixel is at the middle of the view.
    function look() {
      const size = host.size(), fov = (m.getVerticalFieldOfView?.() || 36.87) * RAD, zoom = m.getZoom();
      return {
        size, pane: host.pane(), lens: size.y / 2 / Math.tan(fov / 2), tilt: m.getPitch() * RAD, bearing: m.getBearing() * RAD, unit: unitAt(zoom + 1), person: unitAt(zoom + 1, PERSON_STOPS), afloat: unitAt(zoom + 1, AFLOAT_STOPS), less: host.small ? unitAt(zoom + 1, APP_STOPS) : 1,
        metres: 40075017 * Math.cos(m.getCenter().lat * RAD) / (512 * 2 ** zoom), moving: host.moving()
      };
    }
    // From where one is seen: how high above it, and how far round to its side, for its place on the screen. It is drawn as
    // if seen from lower than it is: from straight above there would be only its back.
    function sight(one) {
      const pos = host.spot(one.marker), x = (pos.x + view.pane.x - view.size.x / 2) / view.lens, y = (view.size.y / 2 - pos.y - view.pane.y) / view.lens;
      const ahead = Math.sin(view.tilt) + y * Math.cos(view.tilt), down = Math.cos(view.tilt) - y * Math.sin(view.tilt);
      const high = Math.atan2(down, Math.hypot(ahead, x)), round = clamp(Math.atan2(x, Math.max(ahead, 0.35)) * 0.8, -0.5, 0.5);
      return { eye: clamp(high * 0.6, 0.1, 0.8), round };
    }

    function tick() {
      frame = 0;
      if (ended) return;
      if (painter.lost) { again(); return; }
      const now = performance.now(), began = now;
      if (coming) {
        const pixels = coming.ready();
        if (!pixels && now - coming.since < 1000) { frame = requestAnimationFrame(tick); return; }
        const { list, ratio } = coming;
        coming = null;
        if (pixels) for (const one of list) if (one.button.isConnected) show(one, ratio, pixels);
        count(began);
        plan(Math.max(0, lastTick + soonestOf.wait - now));
        return;
      }
      if (now - looked > 1000) gather(now);
      view = look();
      const list = [], ratio = Math.min(3, window.devicePixelRatio || 1), finer = shrink();
      let soonest = 1000, fresh = 0;
      for (const one of animals.values()) {
        const { marker, body } = one, person = one.name === "person";
        if (!one.seen || !host.spot(marker) || !host.shown(marker)) continue;
        follow(one, now);
        const unit = person ? view.person * (body.model === body.standing ? 1 : view.afloat) : view.unit * body.standing.size * (LARGER[one.name] || view.less), far = host.far(marker);
        const { eye, round } = sight(one), flying = one.button.dataset.flying === "true";
        // Redrawn when the view of it has changed by three degrees or its size by a twentieth, and as often as its own
        // movement needs: a small one far off seldom.
        // A person on foot looks the same from every side; one in a canoe turns with it.
        const turned = person ? body.look() : 0, sides = person && body.model === body.standing ? 0 : Math.round((view.bearing + round + turned) / 0.052);
        const key = `${body.model.name},${Math.round(eye / 0.052)},${sides},${Math.round(Math.log(unit) / 0.05)},${flying}`;
        const changed = key !== one.key, pace = person ? (still?.matches ? Infinity : body.pace(unit * far)) : still?.matches ? Infinity : unit * far < 13 ? 400 : flying ? 45 : body.moving ? 66 : unit * far < 22 ? 200 : 110;
        const wait = changed ? 48 : pace;
        if (one.drawnAt && now - one.drawnAt < wait - 6) { soonest = Math.min(soonest, wait - (now - one.drawnAt)); continue; }
        // A few new models a frame: their points are read on their first use.
        if (!body.model.drawn && fresh++ > 3) { soonest = 0; continue; }
        soonest = Math.min(soonest, pace);
        const seconds = one.drawnAt ? Math.min((now - one.drawnAt) / 1000, 0.6) : 0;
        const pose = body.pose({ time: now / 1000, seconds, come: one.speed * seconds / view.metres / unit, toward: one.toward, facing: one.button.dataset.direction, flying, afloat: one.afloat, unit: unit * far, still: still?.matches });
        Object.assign(pose, { eye, way: pose.facing ? 0 : pose.way + view.bearing + round });
        one.key = key;
        one.drawnAt = now;
        one.model = body.model;
        one.pose = pose;
        one.unit = unit;
        one.far = far;
        one.flying = flying;
        fitBox(one, ratio * finer);
        list.push(one);
      }
      if (list.length) {
        painter.paint(list);
        counts.paints++;
        counts.drawn += list.length;
        if (PIXELS_LATER) {
          coming = { list, ratio: ratio * finer, ready: painter.pixels(), since: now };
          frame = requestAnimationFrame(tick);
        } else for (const one of list) show(one, ratio * finer);
        count(began);
      }
      lastTick = now;
      soonestOf.wait = soonest;
      if (!coming) plan(Math.max(soonest, Math.min(rest(), 1000)));
    }
    const soonestOf = { wait: 0 };
    // On a slow phone a picture can cost more than its turn: never more than about a tenth of the time goes to them.
    let cost = 0;
    // Where the map itself is slow to move, its own frames come first: the figures are drawn again every fourth one.
    let movedAt = 0, gap = 0;
    const rest = () => Math.max(Math.min(400, cost * 9), gap > 60 && host.moving() ? Math.min(1200, gap * 4) : 0);
    function count(began) {
      const ms = performance.now() - began;
      cost = cost ? cost * 0.8 + ms * 0.2 : ms;
      counts.ms += ms;
      counts.worst = Math.max(counts.worst, ms);
    }
    // On an ordinary screen an animal is drawn twice as large and made smaller, for finer edges.
    const shrink = () => ((window.devicePixelRatio || 1) < 1.5 && !PIXELS_LATER ? 2 : 1);

    // The canvas an animal needs at its size: room for it turned any way, its shadow, and the air under a bird.
    function fitBox(one, ratio) {
      const { model, unit, body } = one, drawn = unpack(painter.gl, model), up = one.flying || one.pose.aloft > 0.02 ? 0.95 : body.swims ? 0.5 : 0;
      const half = drawn.round * 1.04 + 0.04, right = one.pose.water ? half : half + (Math.max(model.high, 0.2) + up) * 0.55, ce = Math.cos(one.pose.eye), se = Math.sin(one.pose.eye);
      // In steps, so that a small change of the view keeps the canvas (a new size clears it and lays it out again).
      const step = value => Math.ceil(value * unit * ratio / 8) * 8;
      const left = step(half), top = step((model.high * 1.04 + up) * ce + half * se), bottom = step(half * se + 0.12 + up * 0.12), w = left + step(right);
      one.box = { w, h: top + bottom, x: left, y: top, unit: unit * ratio };
      one.high = model.high * unit * ce;
      one.wide = drawn.round * unit;
    }
    function show(one, ratio, pixels) {
      const { canvas, context, box, cell, button, marker, unit } = one;
      const shown = shrink(), w = Math.round(box.w / shown), h = Math.round(box.h / shown);
      if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; } else if (!pixels) context.clearRect(0, 0, w, h);
      if (pixels) context.putImageData(pieceOf(pixels, cell, w, h, context), 0, 0);
      else {
        context.imageSmoothingQuality = "high";
        context.drawImage(painter.canvas, cell.x, cell.y, box.w, box.h, 0, 0, w, h);
      }
      // Its feet stand a little under the marker's middle, where the flat icon's were.
      const low = one.flying ? one.high * 0.2 : Math.min(one.high / 2, 9);
      const label = `${Math.round(one.high - low + 6)}px`;
      if (one.label !== label) button.style.setProperty("--nli-animal-top", one.label = label);
      const shape = `left:calc(50% - ${(box.x / ratio).toFixed(1)}px);top:calc(50% - ${(box.y / ratio - low).toFixed(1)}px);width:${(box.w / ratio).toFixed(1)}px;height:${(box.h / ratio).toFixed(1)}px;transform-origin:${(box.x / ratio).toFixed(1)}px ${(box.y / ratio - low).toFixed(1)}px`;
      if (one.shape !== shape) canvas.style.cssText = one.shape = shape;
      const deep = one.wide * Math.sin(one.pose.eye), reach = Math.max(one.high + deep - low + one.pose.aloft * unit, low + deep);
      host.art(marker, one.wide * 2 + 3, reach * 2 + 3);
      if (!canvas.parentNode) {
        button.appendChild(canvas);
        button.classList.add("is-3d");
      }
    }

    // One animal's piece of the fetched pixels, the right way up, its colours as a 2D canvas holds them.
    function pieceOf({ data, width, height }, cell, w, h, context) {
      const image = context.createImageData(w, h), out = image.data;
      for (let y = 0; y < h; y++) {
        let from = ((height - 1 - cell.y - y) * width + cell.x) * 4, to = y * w * 4;
        for (let x = 0; x < w; x++, from += 4, to += 4) {
          const a = data[from + 3];
          if (!a) continue;
          const by = a === 255 ? 1 : 255 / a;
          out[to] = data[from] * by;
          out[to + 1] = data[from + 1] * by;
          out[to + 2] = data[from + 2] * by;
          out[to + 3] = a;
        }
      }
      return image;
    }

    function plan(wait) {
      if (ended || document.hidden || frame) return;
      window.clearTimeout(timer);
      timer = window.setTimeout(() => { timer = 0; frame ||= requestAnimationFrame(tick); }, Math.max(0, wait - 8));
    }
    const moved = () => {
      const now = performance.now();
      gap = now - movedAt < 1500 ? now - movedAt : 0;
      movedAt = now;
      if (!frame && now - lastTick > Math.max(40, rest())) { window.clearTimeout(timer); frame = requestAnimationFrame(tick); } else plan(Math.max(45, rest()));
    };
    const stopped = () => { if (!host.moving()) { gap = 0; plan(0); } };
    // A phone takes a page's WebGL canvases away when it needs the memory: the figures are drawn by a new one.
    function again() {
      if (remaking) return;
      if (remade++ >= 3) { end(); return; }
      remaking = true;
      coming = null;
      for (const model of all.values()) model.drawn = null;
      makePainter().then(made => {
        remaking = false;
        if (ended) { made.end(); return; }
        painter = made;
        for (const one of animals.values()) one.key = "";
        plan(0);
      }, end);
    }
    const back = () => { if (!document.hidden) plan(0); };
    function end() {
      if (ended) return;
      ended = true;
      window.clearTimeout(timer);
      if (frame) cancelAnimationFrame(frame);
      m.off("move", moved);
      m.off("moveend", stopped);
      document.removeEventListener("visibilitychange", back);
      for (const one of animals.values()) one.leave();
      animals.clear();
      for (const model of all.values()) model.drawn = null;
      painter.end();
    }
    m.on("move", moved);
    m.on("moveend", stopped);
    document.addEventListener("visibilitychange", back);
    plan(0);
    return { end, animals, counts, get painter() { return painter; } };
  }

  window.NLI_MAP_ANIMALS_3D = { attach, attachTo, readModels };
})();
