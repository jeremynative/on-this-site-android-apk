// Turn a museum object in 3D (Jeremy, 2026-12-16): the website's Material Culture objects, picked up with a mouse or a
// finger. The shapes, pictures and words are the headset map's museum drawer (assets/quest/objects, made by
// scripts/quest/build-objects.py from the museums' own photographs and the rulers in them). Opened by the "Turn in 3D"
// buttons (native-long-island-map.js); this script, its styles, three.js and the objects all load on the first press.
// The same window shows our own models (object-models.js): a wigwam to step into, a shell midden, stone points, plants.
(function () {
  "use strict";
  if (window.NLI_OBJECT_VIEWER) return;

  const THREE_FILE = "assets/vendor/three-0.180.0/three.module.min.js", FILES = "assets/quest/objects/";
  const THREE_CORE = "assets/vendor/three-0.180.0/three.core.min.js";       // what THREE_FILE imports: asked for beside it, not after it
  const VIEW = 26;                                          // degrees the camera takes in, top to bottom
  const CLOSEST = 6, SHARP = 3.4;                           // how close: times the size it opens at, and screen dots to one of its photograph's
  const ROOM = 1.16;                                        // how much wider than the object the view opens
  const SUN = 1.9, SKY = 1.9;
  const INWARD = -0.36;                                     // how far down someone looks who comes into the wigwam: at the fire
  const file = path => new URL(path, document.baseURI).href;
  const clamp = (value, low, high) => Math.min(Math.max(value, low), high);
  const stillness = window.matchMedia("(prefers-reduced-motion: reduce)");
  const el = (tag, className, text) => {
    const made = document.createElement(tag);
    if (className) made.className = className;
    if (text) made.textContent = text;
    return made;
  };

  // ---- The objects, read once

  let reading = null, drawing = null;
  const three = () => drawing ||= (beside(THREE_CORE), import(file(THREE_FILE))).catch(error => { drawing = null; throw error; });
  function beside(path) {
    const link = el("link");
    link.rel = "modulepreload";
    link.href = file(path);
    document.head.append(link);
  }
  function read() {
    return reading ||= (async () => {
      const [THREE, answer] = await Promise.all([three(), fetch(file(`${FILES}objects.bin`), { cache: "no-cache" })]);
      if (!answer.ok) throw new Error(`objects.bin: ${answer.status}`);
      const raw = await answer.arrayBuffer(), words = new DataView(raw).getUint32(0, true), base = words + 4;
      const data = JSON.parse(new TextDecoder().decode(new Uint8Array(raw, 4, words)));
      const picture = await fetch(file(FILES + data.picture), { cache: "no-cache" });
      if (!picture.ok) throw new Error(`${data.picture}: ${picture.status}`);
      const sheet = await createImageBitmap(await picture.blob(), { colorSpaceConversion: "none", premultiplyAlpha: "none" });
      const map = new THREE.Texture(sheet);
      map.flipY = false;
      map.colorSpace = THREE.SRGBColorSpace;
      map.anisotropy = 8;
      map.needsUpdate = true;
      // Clay and wood, flaked stone, and what gleams as it is turned (as in the headset's drawer).
      const made = [new THREE.MeshLambertMaterial({ map }), new THREE.MeshStandardMaterial({ map, roughness: 0.58 }), new THREE.MeshStandardMaterial({ map, roughness: 0.34 })];
      for (const item of data.items) {
        const geometry = item.geometry = new THREE.BufferGeometry();
        geometry.setAttribute("position", new THREE.BufferAttribute(new Int16Array(raw, base + item.p, item.points * 3), 3, true));
        geometry.setAttribute("normal", new THREE.BufferAttribute(new Int8Array(raw, base + item.v, item.points * 3), 3, true));
        geometry.setAttribute("uv", new THREE.BufferAttribute(new Uint16Array(raw, base + item.t, item.points * 2), 2, true));
        geometry.setIndex(new THREE.BufferAttribute(new Uint16Array(raw, base + item.i, item.triangles * 3), 1));
        item.dots = (Math.max(...uvs(item)) - Math.min(...uvs(item))) * sheet.width / item.size[0];        // of its photograph, to a centimetre
        item.material = made[data.sets[item.set].shine];
        const words = item.words = data.sets[item.set], side = longest(item), object = new THREE.Mesh(geometry, item.material);
        object.scale.setScalar(item.reach);
        item.body = { object, wide: side, tall: side, deep: item.size[2], reach: item.reach, says: `${+side.toFixed(1)} cm (${+(side / 2.54).toFixed(1)} in) long` };
        item.back = item.both ? "The other side, from its own photograph." : "Our estimate: this side was not photographed.";
        item.says = {
          kicker: [words.from, item.of > 1 ? `${item.n} of ${item.of}` : ""].filter(Boolean).join(" · "), words: [{ text: words.text }], credit: `${words.credit} ${howMade(item)}`,
          home: words.home && { type: "site", slug: words.home, label: "About the place it comes from" }
        };
      }
      return { THREE, items: data.items, sheet };
    })().catch(error => { reading = null; throw error; });
  }

  const uvs = item => Array.from({ length: item.rim }, (_, i) => item.geometry.attributes.uv.getX(i));
  const longest = item => Math.max(item.size[0], item.size[1]);
  // What is known of its shape and what isn't, in the words of the headset's card.
  const howMade = item => `${item.set === "7" ? "Its length is the museum’s." : "Its size was measured from the ruler in the photograph."} ${item.both
    ? "Its thickness is an estimate." : "Its back and its thickness are our estimate: only the front was photographed."}`;

  // ---- The window

  let parts = null;
  function build() {
    const dialog = el("dialog", "object-viewer");
    dialog.setAttribute("aria-labelledby", "object-viewer-title");
    dialog.innerHTML = `
      <div class="object-viewer-stage">
        <canvas tabindex="0" role="img" aria-describedby="object-viewer-hint"></canvas>
        <div class="object-viewer-labels"></div>
        <p class="object-viewer-status" role="status"></p>
        <p class="object-viewer-back" aria-live="polite" hidden></p>
        <div class="object-viewer-scale" aria-hidden="true" hidden><i></i><span></span></div>
        <p class="object-viewer-hint" id="object-viewer-hint"></p>
        <div class="object-viewer-tools" role="group" aria-label="Turn and look closer">
          <button type="button" data-tool="over">Turn it over</button>
          <button type="button" data-tool="step" hidden>Step inside</button>
          <button type="button" data-tool="closer" aria-label="Look closer">+</button>
          <button type="button" data-tool="farther" aria-label="Step back">−</button>
          <button type="button" data-tool="start">Start again</button>
        </div>
      </div>
      <div class="object-viewer-words">
        <p class="object-viewer-kicker"></p>
        <h2 id="object-viewer-title"></h2>
        <p class="object-viewer-size"></p>
        <div class="object-viewer-looks" role="group" aria-label="Through the year" hidden></div>
        <div class="object-viewer-text"></div>
        <p class="object-viewer-place"><a href="#"></a></p>
        <p class="object-viewer-credit"></p>
      </div>
      <div class="object-viewer-drawer" role="group"></div>
      <button class="object-viewer-close" type="button" aria-label="Close">×</button>`;
    const find = name => dialog.querySelector(`.object-viewer-${name}`);
    parts = {
      dialog, canvas: dialog.querySelector("canvas"), title: dialog.querySelector("h2"), stage: find("stage"), status: find("status"), back: find("back"), scale: find("scale"),
      hint: find("hint"), tools: find("tools"), labels: find("labels"), looks: find("looks"), kicker: find("kicker"), size: find("size"), text: find("text"), place: find("place"), credit: find("credit"), drawer: find("drawer"), words: find("words")
    };
    document.body.append(dialog);
    find("close").addEventListener("click", () => dialog.close());
    dialog.addEventListener("click", event => { if (event.target === dialog) dialog.close(); });      // outside the window
    dialog.addEventListener("close", () => { stage?.rest(); document.documentElement.classList.remove("object-viewer-open"); });
    // The map under the window has keys of its own.
    dialog.addEventListener("keydown", event => { if (event.key !== "Escape") event.stopPropagation(); });
    parts.place.querySelector("a").addEventListener("click", event => {
      if (event.ctrlKey || event.metaKey || event.shiftKey || !options.openPlace) return;
      event.preventDefault();
      dialog.close();
      options.openPlace(shown.says.home);
    });
    parts.tools.addEventListener("click", event => {
      const tool = event.target.closest("button")?.dataset.tool;
      if (tool === "over") stage?.over();
      else if (tool === "step") step();
      else if (tool === "closer") stage?.closer(1.5);
      else if (tool === "farther") stage?.closer(1 / 1.5);
      else if (tool === "start") stage?.start();
    });
    return parts;
  }

  // ---- The object on its stage. A frame is drawn only when something has changed.

  let stage = null, shown = null, options = {};
  function createStage(THREE) {
    const { canvas } = parts;
    // An opaque canvas with its ground painted in: the edges of leaves and grass are smoothed against it.
    const renderer = new THREE.WebGLRenderer({ canvas, context: canvas.getContext("webgl2", { alpha: false, antialias: true, powerPreference: "high-performance" }) || undefined });
    const scene = new THREE.Scene(), camera = new THREE.PerspectiveCamera(VIEW, 1, 0.1, 1000), holder = new THREE.Group();
    const sun = new THREE.DirectionalLight(0xffffff, SUN), sky = new THREE.HemisphereLight(0xffffff, 0x9a9a88, SKY);
    sun.position.set(-2, 3, 3.2);
    camera.rotation.order = "YXZ";
    scene.add(sky, sun, holder);
    const X = new THREE.Vector3(1, 0, 0), Y = new THREE.Vector3(0, 1, 0), q = new THREE.Quaternion(), v = new THREE.Vector3(), slope = Math.tan(VIEW * Math.PI / 360);
    const turn = new THREE.Quaternion(), from = new THREE.Quaternion(), shift = { x: 0, y: 0 }, spin = { x: 0, y: 0 }, hands = new Map();
    // A thing that stands on the ground is turned by `pose`, so that it never tips over. Inside the wigwam, `eye` looks round.
    const pose = { yaw: 0, pitch: 0 }, eye = { yaw: 0, pitch: 0, close: 1 };
    let item = null, body = null, close = 1, size = [1, 1], foot = 0, head = 0, asked = 0, last = 0, clock = 0, swayed = 0, move = null, backShown = null, within = 0, walk = null, marks = [];

    // What stands behind it: paper, or for the plants a pale sky, so that white flowers show.
    const backdrop = colours => {
      const c = document.createElement("canvas").getContext("2d"), light = c.createRadialGradient(118, 108, 0, 118, 108, 200), map = new THREE.CanvasTexture(c.canvas);
      c.canvas.width = c.canvas.height = 256;
      colours.forEach((colour, i) => light.addColorStop([0, 0.62, 1][i], colour));
      c.fillStyle = light;
      c.fillRect(0, 0, 256, 256);
      map.colorSpace = THREE.SRGBColorSpace;
      return map;
    };
    const paper = backdrop(["#f6f1e4", "#e6dfcd", "#d3cab4"]), outdoors = backdrop(["#c3d0d3", "#a9babf", "#8fa3a8"]);

    const far = () => {                                      // how far off the camera is, in centimetres of the object
      const high = body.tall / (1 - (foot + head) / size[1]), wide = body.wide * size[1] / size[0];
      return Math.max(high, wide) / 2 * ROOM / slope / close + body.deep / 2;
    };
    const unit = () => 2 * slope * far() / size[1];           // centimetres to a screen dot, where the object stands
    const ask = () => { asked ||= requestAnimationFrame(draw); };
    const ease = t => t * t * (3 - 2 * t);
    function hold() { swayed = 0; move = null; spin.x = spin.y = 0; }
    function steady() {                                      // looked at closely, it can't be moved out of sight
      const room = Math.max(body.wide, body.tall) / 2 * Math.max(1 - 1 / close, 0);
      shift.x = clamp(shift.x, -room, room);
      shift.y = clamp(shift.y, -room, room);
    }
    const posed = () => turn.setFromAxisAngle(X, pose.pitch).multiply(q.setFromAxisAngle(Y, pose.yaw));
    function turnBy(dx, dy) {
      if (within) {
        eye.yaw += dx;
        eye.pitch = clamp(eye.pitch + dy, -1.2, 1.35);
      } else if (item.standing) {
        pose.yaw += dx;
        pose.pitch = clamp(pose.pitch + dy, 0.015, 1.4);
        posed();
      } else turn.premultiply(q.setFromAxisAngle(Y, dx)).premultiply(q.setFromAxisAngle(X, dy)).normalize();
    }
    // Closer or farther, with the spot under (x, y) staying where it is on the screen.
    function zoom(times, x = size[0] / 2, y = (size[1] - foot + head) / 2) {
      if (walk) return;
      if (within) { eye.close = clamp(eye.close * times, 1, 3); ask(); return; }
      const before = unit(), dx = x - size[0] / 2, dy = (size[1] - foot + head) / 2 - y, most = item.dots ? SHARP * item.dots * body.wide * ROOM / Math.min(size[0], size[1] - foot - head) : CLOSEST;
      close = clamp(close * times, 0.6, clamp(most, 2.2, CLOSEST));
      const gone = before - unit();
      shift.x += dx * gone;
      shift.y += dy * gone;
      steady();
      ask();
    }
    function fit() {
      const box = canvas.getBoundingClientRect();
      if (!box.width || !box.height) return;
      size = [box.width, box.height];
      [head, foot] = size[0] < 620 ? [30, 62] : [0, 0];      // on a small stage it stands between the words and the buttons
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.setSize(...size, false);
      camera.aspect = size[0] / size[1];
      ask();
    }
    function measure() {                                     // a ruler beside it, as long as a round number of centimetres
      const ruler = item.ruler !== false && !within;
      parts.scale.hidden = !ruler;
      if (!ruler) return;
      const dots = 1 / unit(), length = [0.1, 0.2, 0.5, 1, 2, 5, 10, 20, 50, 100, 200].findLast(cm => cm * dots <= 130) || 0.1;
      parts.scale.firstElementChild.style.width = `${(length * dots).toFixed(1)}px`;
      const text = length < 1 ? `${Math.round(length * 10)} mm` : length < 100 ? `${length} cm` : `${length / 100} m`;
      if (parts.scale.lastElementChild.textContent !== text) parts.scale.lastElementChild.textContent = text;
    }

    // ---- Inside the wigwam: the eye goes in by the door, looks round, and the things in there carry their words

    const wide = () => Math.min(camera.aspect >= 1 ? 62 : 2 * Math.atan(Math.tan(29 * Math.PI / 180) / camera.aspect) * 180 / Math.PI, 88);      // degrees, top to bottom
    function enter() {
      hold();
      const { eye: to, gate } = body.inside, start = v.set(shift.x, shift.y, far()).clone();
      walk = { gone: 0, turned: 0, long: stillness.matches ? 0.001 : 2.8, yaw: Math.atan2(Math.sin(pose.yaw), Math.cos(pose.yaw)), pitch: pose.pitch, path: new THREE.CatmullRomCurve3([start, ...[...gate, to].map(at => new THREE.Vector3(...at))], false, "centripetal") };
      Object.assign(eye, { yaw: 0, pitch: INWARD, close: 1 });
      ask();
    }
    function leave() {
      hold();
      canvas.classList.add("fading");
      setTimeout(() => {
        within = 0;
        walk = null;
        close = 1;
        shift.x = shift.y = 0;
        Object.assign(pose, { yaw: item.yaw || 0, pitch: item.pitch || 0 });
        posed();
        canvas.classList.remove("fading");
        ask();
      }, stillness.matches ? 0 : 220);
    }
    function look(step) {                                    // the camera on its way in, or inside
      const { path } = walk || {}, t = walk ? ease(walk.gone) : 1;
      if (walk && !walk.gone) {                              // first the door comes round to the front
        walk.turned = Math.min(walk.turned + step / Math.min(walk.long, 0.7), 1);
        const left = 1 - ease(walk.turned);
        pose.yaw = walk.yaw * left;
        pose.pitch = walk.pitch * left;
        posed();
      }
      if (walk?.turned === 1) walk.gone = Math.min(walk.gone + step / walk.long, 1);
      const inner = walk ? clamp((t - 0.62) / 0.3, 0, 1) : 1;
      camera.position.copy(walk ? path.getPointAt(t, v) : v.set(...body.inside.eye));
      camera.rotation.set(eye.pitch * t, eye.yaw * t, 0);
      const view = VIEW + (wide() - VIEW) * t;
      camera.fov = walk ? view : 2 * Math.atan(Math.tan(view * Math.PI / 360) / eye.close) * 180 / Math.PI;
      camera.near = 3;
      camera.far = 4000;
      body.open(walk ? t * 2.4 : 0.5);
      if (walk?.gone === 1) { walk = null; within = 1; said(); }
      return inner;
    }
    function said() {                                        // the words over the things inside, each a button
      marks = body.inside.spots.map(spot => {
        const button = el("button"), word = el("b", "", spot.label);
        button.type = "button";
        button.append(word, el("span", "", spot.second));
        button.addEventListener("click", () => { tell(spot); turnTo(spot); });
        return { spot, button };
      });
      parts.labels.replaceChildren(...marks.map(mark => mark.button));
      stepped(true);
    }
    function turnTo(spot) {
      const [x, y, z] = spot.at.map((at, i) => at - body.inside.eye[i]);
      hold();
      const yaw = Math.atan2(-x, -z), round = Math.PI * 2;
      move = { eye: { ...eye }, to: { yaw: eye.yaw + ((yaw - eye.yaw + Math.PI) % round + round) % round - Math.PI, pitch: clamp(Math.atan2(y, Math.hypot(x, z)) - 0.1, -1.2, 1.35) }, long: stillness.matches ? 0.001 : 0.8, gone: 0 };
      ask();
    }
    function place() {                                       // each word where its thing is; of two that would cover each other, the nearer to the middle
      const taken = [], spots = marks.map(({ spot, button }) => {
        v.set(...spot.at).project(camera);
        return { spot, button, x: (v.x + 1) / 2 * size[0], y: (1 - v.y) / 2 * size[1], seen: v.z < 1 && Math.abs(v.x) < 1 && Math.abs(v.y) < 1, off: spot === told ? -1 : Math.hypot(v.x, v.y) };
      }).sort((a, b) => a.off - b.off);
      for (const one of spots) {
        const w = one.button.offsetWidth / 2 + 3, h = one.button.offsetHeight / 2 + 3, x = clamp(one.x, w, size[0] - w), y = clamp(one.y, h, size[1] - h - 56);
        const free = one.seen && !taken.some(other => Math.abs(other.x - x) < other.w + w && Math.abs(other.y - y) < other.h + h);
        one.button.style.transform = `translate(${x.toFixed(1)}px, ${y.toFixed(1)}px) translate(-50%, -50%)`;
        one.button.classList.toggle("away", !free);
        one.button.toggleAttribute("inert", !free);
        if (free) taken.push({ x, y, w, h });
      }
    }

    function draw(now) {
      asked = 0;
      if (!body || !parts.dialog.open) return;
      const step = last ? Math.min((now - last) / 1000, 0.05) : 0.016;
      last = now;
      clock += step;
      let more = Boolean(body.burn && !stillness.matches);
      if (walk) more = true;
      else if (move) {
        move.gone = Math.min(move.gone + step / move.long, 1);
        const t = ease(move.gone);
        if (move.to) {
          eye.yaw = move.eye.yaw + (move.to.yaw - move.eye.yaw) * t;
          eye.pitch = move.eye.pitch + (move.to.pitch - move.eye.pitch) * t;
          if (move.to.close) eye.close = move.eye.close + (move.to.close - move.eye.close) * t;
        } else if (move.axis) turn.copy(from).premultiply(q.setFromAxisAngle(move.axis, Math.PI * t));
        else {
          if (item.standing) {
            pose.yaw = move.yaw + ((item.yaw || 0) - move.yaw) * t;
            pose.pitch = move.pitch + ((item.pitch || 0) - move.pitch) * t;
            posed();
          } else turn.copy(from).slerp(q.identity(), t);
          close = move.close + (1 - move.close) * t;
          shift.x = move.x * (1 - t);
          shift.y = move.y * (1 - t);
        }
        if (move.gone === 1) move = null;
        more = true;
      } else if (swayed) {                                   // it opens swaying a little, to show that it is round
        swayed += step;
        const t = swayed - 1, left = clamp((11 - t) / 3, 0, 1), round = 0.62 * Math.sin(t * 1.15) * Math.min(t * 2, 1) * left;
        if (item.standing) { pose.yaw = (item.yaw || 0) + round; posed(); } else turn.setFromAxisAngle(Y, round);
        if (left) more = true; else swayed = 0;
      } else if (!hands.size && Math.hypot(spin.x, spin.y) > 0.02) {
        turnBy(spin.x * step, spin.y * step);
        const slower = Math.exp(-step * 3.2);
        spin.x *= slower;
        spin.y *= slower;
        more = true;
      }
      const inner = walk || within ? look(step) : 0;
      if (!walk && !within) {
        camera.fov = VIEW;
        camera.rotation.set(0, 0, 0);
        camera.position.set(shift.x, shift.y - (foot - head) / 2 * unit(), far());
        camera.near = Math.max(camera.position.z - body.reach * 1.6, 0.05);
        camera.far = camera.position.z + body.reach * 2;
        body.open?.(0);
      }
      holder.quaternion.copy(turn);
      sun.intensity = SUN * (1 - inner);
      sky.intensity = SKY * (1 - 0.62 * inner);
      body.burn?.(stillness.matches ? 1 : clock, inner);
      camera.updateProjectionMatrix();
      renderer.render(scene, camera);
      measure();
      if (within && !walk) place();
      const back = !within && Boolean(item.back) && v.set(0, 0, 1).applyQuaternion(turn).z < -0.1;
      if (back !== backShown) {
        backShown = back;
        parts.back.hidden = !back;
        parts.back.textContent = back ? item.back : "";
      }
      if (more) ask(); else last = 0;
    }

    // ---- Hands: one turns it; two, or one with Shift or the right button, look closer and move it
    const middle = () => {
      const all = [...hands.values()], x = all.reduce((sum, one) => sum + one.x, 0) / all.length, y = all.reduce((sum, one) => sum + one.y, 0) / all.length;
      return { x, y, apart: all.length > 1 ? Math.hypot(all[0].x - all[1].x, all[0].y - all[1].y) : 0 };
    };
    const spot = event => { const box = canvas.getBoundingClientRect(); return { x: event.clientX - box.left, y: event.clientY - box.top, at: event.timeStamp, slide: event.shiftKey || event.button > 0 }; };
    canvas.addEventListener("pointerdown", event => {
      if (hands.size > 1 || !body || walk) return;
      canvas.setPointerCapture(event.pointerId);
      hands.set(event.pointerId, spot(event));
      hold();
      canvas.classList.add("held");
      parts.stage.classList.add("touched");
    });
    canvas.addEventListener("pointermove", event => {
      const hand = hands.get(event.pointerId);
      if (!hand) return;
      const before = middle(), next = spot(event);
      if (next.x === hand.x && next.y === hand.y) return;    // sent when the page behind is drawn again: the hand is still
      hands.set(event.pointerId, { ...next, slide: hand.slide });
      const after = middle(), dx = after.x - before.x, dy = after.y - before.y;
      if (hands.size > 1 || (hand.slide && !within)) {
        if (!within) {
          shift.x -= dx * unit();
          shift.y += dy * unit();
        }
        if (before.apart && after.apart) zoom(after.apart / before.apart, after.x, after.y);
        if (!within) steady();
      } else {
        const each = within ? camera.fov * Math.PI / 180 / size[1] : 4.2 / Math.min(...size) / Math.sqrt(Math.max(close, 1)), time = Math.max((next.at - hand.at) / 1000, 0.004);
        turnBy(dx * each, dy * each);
        spin.x += (dx * each / time - spin.x) * 0.35;
        spin.y += (dy * each / time - spin.y) * 0.35;
      }
      ask();
    });
    const letGo = event => {
      const hand = hands.get(event.pointerId);
      if (!hand) return;
      hands.delete(event.pointerId);
      if (hands.size) return;
      if (event.timeStamp - hand.at > 60 || stillness.matches) spin.x = spin.y = 0;      // it was held still before it was let go
      canvas.classList.remove("held");
      ask();
    };
    for (const name of ["pointerup", "pointercancel", "lostpointercapture"]) canvas.addEventListener(name, letGo);
    canvas.addEventListener("contextmenu", event => event.preventDefault());
    canvas.addEventListener("wheel", event => {
      event.preventDefault();
      if (!body || walk) return;
      hold();
      const { x, y } = spot(event), dots = event.deltaY * (event.deltaMode === 1 ? 18 : event.deltaMode === 2 ? 400 : 1);
      zoom(Math.exp(-clamp(dots, -160, 160) * (event.ctrlKey ? 0.01 : 0.0022)), x, y);
    }, { passive: false });
    canvas.addEventListener("keydown", event => {
      const way = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, -1], ArrowDown: [0, 1] }[event.key];
      if (!body || walk || event.altKey || event.ctrlKey || event.metaKey) return;
      const each = within ? -0.16 : 0.22;                    // inside, an arrow looks that way
      if (way) { hold(); turnBy(way[0] * each, way[1] * each); ask(); }
      else if (event.key === "+" || event.key === "=") { hold(); zoom(1.3); }
      else if (event.key === "-") { hold(); zoom(1 / 1.3); }
      else if (event.key === "Home") actions.start();
      else return;
      event.preventDefault();
    });
    new ResizeObserver(fit).observe(canvas);

    const actions = {
      show(next, made) {
        item = next;
        body = made;
        scene.background = item.looks ? outdoors : paper;
        holder.clear();
        if (!body) { cancelAnimationFrame(asked); asked = 0; renderer.render(scene, camera); parts.scale.hidden = parts.back.hidden = true; return; }
        holder.add(body.object);
        hold();
        hands.clear();
        turn.identity();
        close = 1;
        within = shift.x = shift.y = last = 0;
        walk = null;
        backShown = null;
        swayed = stillness.matches ? 0 : 1;
        Object.assign(pose, { yaw: item.yaw || 0, pitch: item.pitch || 0 });
        if (item.standing) posed(); else if (stillness.matches) turn.setFromAxisAngle(Y, 0.45);
        fit();
        ask();
      },
      swap(made) {                                           // another season of the same plant, seen from where it was seen
        body = made;
        holder.clear();
        holder.add(body.object);
        ask();
      },
      over() {                                               // the coin was turned top to bottom between its two photographs
        hold();
        from.copy(turn);
        move = { axis: item.both ? X : Y, long: stillness.matches ? 0.001 : 0.9, gone: 0 };
        ask();
      },
      closer(times) { if (body && !walk) { hold(); zoom(times); } },
      start() {
        if (!body || walk) return;
        hold();
        from.copy(turn);
        pose.yaw = Math.atan2(Math.sin(pose.yaw), Math.cos(pose.yaw));
        eye.yaw = Math.atan2(Math.sin(eye.yaw), Math.cos(eye.yaw));
        move = { axis: null, long: stillness.matches ? 0.001 : 0.5, gone: 0, close, ...shift, ...pose, ...(within ? { eye: { ...eye }, to: { yaw: 0, pitch: INWARD, close: 1 } } : {}) };
        ask();
      },
      get inside() { return Boolean(within || walk); },
      step() { if (walk || !body?.inside) return; if (within) leave(); else enter(); },
      lookAt(spot) { if (within) turnTo(spot); },
      spots: () => body?.inside?.spots || [],
      rest() { cancelAnimationFrame(asked); asked = last = 0; hold(); hands.clear(); canvas.classList.remove("held"); }
    };
    return actions;
  }

  // ---- The drawer along the foot: every object, cut from its own photograph, by the place it comes from; or every
  // model, by what it is. A button at its end brings out the other one.

  const drawers = {};
  function fillDrawer(kind, items, pictureOf) {
    const drawer = drawers[kind] = document.createDocumentFragment(), groups = new Map();
    for (const item of items) {
      const name = item.tray || item.words.from;
      groups.set(name, [...(groups.get(name) || []), item]);
    }
    for (const [from, all] of groups) {
      const group = el("div", "object-viewer-tray"), row = el("div");
      for (const item of all) {
        const button = item.button = el("button");
        button.type = "button";
        button.setAttribute("aria-label", `${item.name}${item.of > 1 ? `, ${item.n} of ${item.of}` : ""}`);
        button.title = item.name;
        button.addEventListener("click", () => show(item));
        button.append(pictureOf(item));
        row.append(button);
      }
      group.append(row, el("p", "", from));
      drawer.append(group);
    }
    const other = el("button", "object-viewer-other", kind === "objects" ? "Models: a wigwam, a shell midden, stone points and plants" : "46 objects from museums");
    other.type = "button";
    other.addEventListener("click", () => bring(kind === "objects" ? "models" : "objects"));
    drawer.append(other);
    drawers[kind] = [...drawer.childNodes];
  }
  function cutOut(item, sheet, picture) {
    const { position, uv } = item.geometry.attributes, dots = 104, side = longest(item), k = dots * 0.94 / side;
    picture.width = picture.height = dots;
    const draw = picture.getContext("2d"), at = i => [dots / 2 + position.getX(i) * item.reach * k, dots / 2 - position.getY(i) * item.reach * k];
    draw.beginPath();
    let left = 0, right = 0, low = 0, high = 0;
    for (let i = 0; i < item.rim; i++) {
      draw.lineTo(...at(i));
      if (position.getX(i) < position.getX(left)) left = i;
      if (position.getX(i) > position.getX(right)) right = i;
      if (position.getY(i) < position.getY(low)) low = i;
      if (position.getY(i) > position.getY(high)) high = i;
    }
    draw.clip();
    // Its picture lies straight in the sheet, so two edges each way say where.
    const [u0, u1, v0, v1] = [uv.getX(left) * sheet.width, uv.getX(right) * sheet.width, uv.getY(high) * sheet.height, uv.getY(low) * sheet.height];
    const [x0, x1, y0, y1] = [at(left)[0], at(right)[0], at(high)[1], at(low)[1]];
    draw.drawImage(sheet, u0, v0, u1 - u0, v1 - v0, x0, y0, x1 - x0, y1 - y0);
  }

  // ---- The words beside it

  let told = null;                                          // what inside the wigwam is being told about
  // Paragraphs; one that begins with a line of its own has that line as its heading.
  const prose = text => text.split("\n\n").flatMap(part => {
    const [first, ...rest] = part.split("\n");
    return rest.length ? [el("h3", "", first), el("p", "", rest.join(" "))] : [el("p", "", part)];
  });
  function write(says, title) {
    parts.kicker.textContent = says.kicker || "";
    parts.title.textContent = title;
    parts.text.replaceChildren(...says.words.flatMap(({ title: heading, text, more, credit }) => [
      ...(heading ? [el("h3", "", heading)] : []), ...prose(text), ...(more ? prose(more) : []), ...(credit ? [el("p", "object-viewer-source", credit)] : [])
    ]));
    const spots = shown.spots || [];
    if (spots.length) {
      const list = el("div", "object-viewer-inside");
      for (const spot of spots) {
        const button = el("button"), word = el("b", "", spot.label);
        button.type = "button";
        button.append(word, ` ${spot.second}`);
        if (spot.label === told?.label) button.setAttribute("aria-current", "true");
        button.addEventListener("click", () => {
          const there = stage?.spots().find(one => one.label === spot.label) || spot;
          tell(there);
          if (!stage) return;
          if (stage.inside) stage.lookAt(there); else { wanted = there; step(); }
        });
        list.append(button);
      }
      parts.text.append(el("h3", "", "Inside"), list);
    }
    parts.credit.textContent = [says.credit, says.made].filter(Boolean).join(" ");
    parts.words.scrollTop = 0;
  }
  function tell(spot) {
    told = spot;
    const { card } = spot;
    write({ kicker: card.kicker, words: [{ text: card.text, more: card.more }], credit: card.credit, made: shown.says.made }, card.title);
    parts.size.textContent = "";
  }

  // In by the wigwam's door, and out again.
  let wanted = null;
  function step() {
    if (!stage) return;
    const { inside } = stage;
    stage.step();
    if (inside) stepped(false);
    else parts.tools.querySelector('[data-tool="step"]').disabled = true;
  }
  function stepped(inside) {
    const button = parts.tools.querySelector('[data-tool="step"]');
    button.disabled = false;
    button.textContent = inside ? "Step outside" : "Step inside";
    parts.dialog.classList.toggle("within", inside);
    parts.stage.classList.remove("touched");
    parts.hint.textContent = hintFor(inside);
    if (inside) { if (wanted) stage.lookAt(wanted); wanted = null; return; }
    parts.labels.replaceChildren();
    if (told) { told = null; write(shown.says, shown.name); parts.size.textContent = shown.body?.says || ""; }
  }
  const hintFor = inside => {
    const finger = window.matchMedia("(pointer: coarse)").matches;
    if (inside) return finger ? "Drag to look round. Press a word to read." : "Drag to look round. Click a word to read.";
    return finger ? "Drag to turn it. Pinch to look closer." : "Drag to turn it. Scroll to look closer.";
  };

  function show(item) {
    shown?.button.removeAttribute("aria-current");
    shown = item;
    told = wanted = null;
    const { says, body } = item, link = parts.place.querySelector("a"), tool = name => parts.tools.querySelector(`[data-tool="${name}"]`);
    write(says, item.name);
    parts.size.textContent = body?.says || "";
    parts.place.hidden = !says.home || (says.home.slug === options.here?.slug && says.home.type === options.here?.type);
    if (says.home) {
      link.href = `/?${says.home.type}=${encodeURIComponent(says.home.slug)}`;
      link.textContent = says.home.label;
    }
    parts.looks.hidden = !(item.looks?.length > 1);
    parts.looks.replaceChildren(...(parts.looks.hidden ? [] : item.looks.map((season, n) => {
      const button = el("button", "", season.name);
      button.type = "button";
      button.setAttribute("aria-pressed", String(n === item.look));
      button.addEventListener("click", () => {
        item.look = n;
        for (const [i, one] of [...parts.looks.children].entries()) one.setAttribute("aria-pressed", String(i === n));
        void bringIn(item, true);
      });
      return button;
    })));
    tool("over").hidden = Boolean(item.standing);
    tool("step").hidden = !item.eye;
    stepped(false);
    parts.canvas.setAttribute("aria-label", `${item.name}, in 3D. The arrow keys turn it; plus and minus look closer and step back.`);
    item.button.setAttribute("aria-current", "true");
    const { drawer } = parts, box = item.button.getBoundingClientRect(), all = drawer.getBoundingClientRect();
    if (box.left < all.left + 40 || box.right > all.right - 40) drawer.scrollBy({ left: box.left + box.width / 2 - all.left - all.width / 2, behavior: drawer.dataset.seen && !stillness.matches ? "smooth" : "instant" });
    drawer.dataset.seen = "1";
    if (item.looks || !body) void bringIn(item);
    else { parts.status.textContent = ""; stage?.show(item, body); }
  }
  // A model is fetched the first time it is chosen; what was chosen since then wins.
  async function bringIn(item, swap = false) {
    const look = item.look, late = setTimeout(() => { if (shown === item) parts.status.textContent = "Bringing it in…"; }, 250);
    if (!swap) stage?.show(item, null);
    try {
      const body = stage ? await window.NLI_OBJECT_MODELS.load(await three(), item) : null;
      if (shown !== item || item.look !== look || !body) return;
      item.body = body;
      parts.status.textContent = "";
      parts.size.textContent = body.says;
      if (swap) stage.swap(body); else stage.show(item, body);
    } catch (error) {
      console.warn("A 3D model could not be read.", error);
      if (shown === item) parts.status.textContent = "This model can’t be opened just now. Please try another one.";
    } finally { clearTimeout(late); }
  }

  // Everything of one kind, with its drawer: { items }.
  const kinds = {
    async objects() {
      const all = await read();
      if (!drawers.objects) fillDrawer("objects", all.items, item => { const picture = el("canvas"); cutOut(item, all.sheet, picture); return picture; });
      return all.items;
    },
    async models() {
      const items = await window.NLI_OBJECT_MODELS.read();
      for (const item of items) item.says ||= { kicker: item.kicker, words: item.words, credit: item.credit, made: item.made, home: item.home };
      if (!drawers.models) fillDrawer("models", items, item => {
        const picture = el("img");
        picture.src = item.picture;
        picture.alt = "";
        picture.width = picture.height = 54;
        return picture;
      });
      return items;
    }
  };
  async function bring(kind, find = () => false) {
    const { dialog, status, drawer } = parts;
    const [items, THREE] = await Promise.all([kinds[kind](), three()]);
    if (drawer.dataset.kind !== kind) {
      drawer.replaceChildren(...drawers[kind]);
      drawer.setAttribute("aria-label", kind === "objects" ? "All the objects" : "All the models");
      drawer.scrollLeft = 0;
      drawer.dataset.seen = "";
      drawer.dataset.kind = kind;
    }
    if (!stage) {
      try { stage = createStage(THREE); } catch (error) { console.warn(error); }
      if (!stage) dialog.classList.add("flat");
    }
    dialog.classList.add("ready");
    if (!dialog.open) return;
    show(items.find(find) || items[0]);
    if (!stage) status.textContent = "This browser can’t draw in 3D just now. The words are still here to read.";
  }

  // Opens on the first object of a photograph (`set`), on a model (`set` "model:wigwam"), or on the drawer's first.
  // `here` is the page that is open ({ type, slug }), which needs no link to itself; `openPlace` opens another.
  async function open({ set = "", ...more } = {}) {
    options = more;
    parts || build();
    const { dialog, status } = parts, model = String(set).startsWith("model:") && String(set).slice(6);
    if (!dialog.open) dialog.showModal();
    document.documentElement.classList.add("object-viewer-open");
    parts.canvas.focus({ preventScroll: true });
    if (!shown) status.textContent = model ? "Opening…" : "Opening the drawer…";
    try {
      await (model ? bring("models", item => item.key === model) : bring("objects", item => item.set === String(set)));
    } catch (error) {
      console.warn("The 3D objects could not be read.", error);
      status.textContent = "The objects can’t be opened just now. Please close this window and try again.";
    }
  }

  // A head start before the press (shared-media-utils.js): three.js, and with `data` what the button will open (the
  // museum's objects, or the list of our models). Nothing is shown, and a press finds the same downloads under way.
  function warm({ set = "", data = false } = {}) {
    three().catch(() => {});
    if (data) (String(set).startsWith("model:") ? window.NLI_OBJECT_MODELS.read() : read()).catch(() => {});
  }

  window.NLI_OBJECT_VIEWER = { open, warm };
})();
