// The models in the website's 3D window (Jeremy, 2026-12-16): the wigwam a visitor can step into, the shell midden, the
// stone points and the native plants of the app's AR. Shapes, pictures and words are the headset map's
// (assets/quest/pieces, made by scripts/quest/build-pieces.py; the plants by scripts/quest/plants, put together by
// plant-shapes.js); the window is object-viewer.js, which loads each model
// the first time it is chosen. These are our own models, not museum objects, and each one says so.
(function () {
  "use strict";
  if (window.NLI_OBJECT_MODELS) return;

  const FILES = "assets/quest/pieces/", PICTURES = "assets/models/";
  const file = path => new URL(path, document.baseURI).href;
  const clamp = (value, low, high) => Math.min(Math.max(value, low), high);
  // Each plant's own page, by the name on the app's card.
  const PLANT_PAGES = {
    "Shadbush": "shadbush-serviceberry", "Wild strawberry": "wild-strawberries", "Beach plum": "beach-plum", "Blueberry": "blueberries", "Huckleberry": "huckleberries",
    "Wild blackberry": "bramble-berries", "Elderberry": "elderberry", "Chokecherry": "chokecherry", "Wild grape": "wild-grapes", "Cranberry": "cranberries", "Milkweed": "milkweeds",
    "Cattail": "cattails", "Eastern white pine": "eastern-white-pine", "Sassafras": "sassafras", "Spicebush": "aromatic-plants", "Wild mint": "mints", "Pokeweed": "pokeweed"
  };
  const TREES = ["Eastern white pine", "Sassafras"];
  const POINTS = ["fluted", "brewerton", "bare-island", "wading-river", "orient-fishtail", "triangle"];
  // What our models are and aren't. The wigwam's grass (Jeremy, 2026-12-16) is made by scripts/quest/thatch.py. The grass houses: M. R. Harrington (1924), p. 249, and Rebecca Bunn Kellis in David Martine's timeline.
  const MADE = {
    wigwam: "This is our own model, not a copy of one house. Its covering follows what Shinnecock people remembered: grass in overlapping rows, the last one ending loose at the smoke hole, as on the museum model William Orchard made while Wickham Cuffee taught him.",
    midden: "This is our own model, not a copy of a real midden.",
    point: "This is our own model of the type, larger than life. It is not a real point.",
    plant: "This is our own model, not a guide for telling plants apart."
  };
  const GRASS = "On the grass houses: M. R. Harrington, An Ancient Village Site of the Shinnecock Indians (1924), p. 249; David Martine, Shinnecock Timeline, p. 8.";

  const metres = m => m < 0.995 ? `${Math.round(m * 100)} cm` : `${+m.toFixed(1)} m`;
  const feet = m => m < 0.6 ? `${Math.round(m / 0.0254)} in` : `${+(m / 0.3048).toFixed(1)} ft`;
  const both = m => `${metres(m)} (${feet(m)})`;
  const slugOf = name => name.toLowerCase().replace(/[^a-z]+/g, "-");
  const look = name => name === "Fall colour" ? "Fall color" : name;
  // The cards' small capitals, as a line to read: "LATE ARCHAIC · ABOUT 4000-1300 BC" is "Late Archaic · about 4000–1300 BC".
  const era = kicker => kicker.split(" · ").slice(1).join(" · ").toLowerCase().replace(/\bbc\b/g, "BC").replace(/(\d)-(\d)/g, "$1–$2")
    .replace(/paleoindian|late(?= archaic)|archaic|woodland|orient|transitional/g, word => word[0].toUpperCase() + word.slice(1));
  const sources = credit => String(credit || "").replace(/\s*Picture: .*$/s, "").trim();

  // ---- The list, with its words

  let reading = null;
  function read() {
    return reading ||= fetch(file(`${FILES}pieces.json`), { cache: "no-cache" }).then(answer => {
      if (!answer.ok) throw new Error(`pieces.json: ${answer.status}`);
      return answer.json();
    }).then(({ pieces }) => {
      const piece = Object.fromEntries(pieces.map(one => [one.id, one])), month = new Date().getMonth() + 1;
      const item = (key, more) => ({ key, standing: true, picture: file(`${PICTURES}${key}.webp`), ...more });
      const house = piece.wigwam.cards[0], [midden, ...others] = piece.midden.cards;
      const plants = [];
      for (const choice of piece.plants.choices) {
        const before = plants.find(one => one.name === choice.name), [card] = choice.cards;
        const season = { name: look(choice.look), months: choice.months, model: choice.model };
        const same = before?.looks.find(one => one.model === season.model);
        if (same) same.months = [...same.months, ...season.months];
        else if (before) before.looks.push(season);
        else plants.push(item(slugOf(choice.name), {
          name: choice.name, tray: "Native plants", looks: [season], pitch: 0.2,
          kicker: "Native plant", words: [{ text: card.text, more: card.more }], credit: card.credit, made: TREES.includes(choice.name) ? `${MADE.plant} It is shown as a young tree.` : MADE.plant,
          home: { type: "wiki", slug: PLANT_PAGES[choice.name], label: `About ${choice.name === "Spicebush" ? "spicebush and aromatic plants" : choice.name.toLowerCase().replace("eastern", "Eastern")}` },
          size: box => `${both(box.tall)} tall`
        }));
      }
      for (const plant of plants) plant.look = Math.max(plant.looks.findIndex(one => one.months.includes(month)), 0);
      return [
        item("wigwam", {
          name: "Wigwam", tray: "House", model: "wigwam", pitch: 0.16, yaw: -0.42, fire: piece.wigwam.fire,
          kicker: house.kicker, words: [{ text: house.text, more: house.more }], credit: `${house.credit} ${GRASS}`, made: MADE.wigwam,
          spots: piece.wigwam.spots.filter(spot => spot.second !== "house"), eye: [0, 1.42, -0.5],
          home: { type: "wiki", slug: "wickham-cuffee", label: "Wickham Cuffee, who taught how the old houses were built" },
          size: box => `${both(box.wide)} wide, ${both(box.tall)} high`
        }),
        item("shell-midden", {
          name: "Shell midden", tray: "Shell midden", model: "midden", pitch: 0.42, kicker: "",
          words: [midden, ...others].map((card, n) => ({ title: n ? card.title : "", text: card.text, more: card.more.replace("The midden in front of you is a 3D model, not a real one under your feet. ", ""), credit: card.credit })), credit: "", made: MADE.midden,
          home: { type: "wiki", slug: "shell-midden", label: "About shell middens" }, size: box => `${both(box.wide)} across`
        }),
        ...piece.points.spots.map(({ card, label }, n) => item(`point-${POINTS[n]}`, {
          name: card.title, short: label, tray: "Stone points", model: "points", part: n, standing: false, ruler: false,
          kicker: era(card.kicker), words: [{ text: card.text, more: card.more }], credit: sources(card.credit), made: MADE.point,
          home: { type: "wiki", slug: "projectile-points", label: "About projectile points" }, size: () => "A model, larger than life"
        })),
        ...plants
      ];
    }).catch(error => { reading = null; throw error; });
  }

  // ---- The shapes (the same files quest-pieces.js reads). Lengths are in centimetres here, like the museum objects'.

  const pictures = new Map(), models = new Map(), bodies = new Map();
  const once = (kept, key, make) => {
    if (!kept.has(key)) kept.set(key, make().catch(error => { kept.delete(key); throw error; }));
    return kept.get(key);
  };
  const texture = (THREE, name) => once(pictures, name, async () => {
    const answer = await fetch(file(FILES + name), { cache: "no-cache" });          // the newest, like its shape below
    if (!answer.ok) throw new Error(`${name}: ${answer.status}`);
    const map = new THREE.Texture(await createImageBitmap(await answer.blob(), { colorSpaceConversion: "none", premultiplyAlpha: "none" }));
    map.flipY = false;
    map.colorSpace = THREE.SRGBColorSpace;
    map.wrapS = map.wrapT = THREE.RepeatWrapping;
    map.anisotropy = 8;
    map.needsUpdate = true;
    return map;
  });
  const model = (THREE, name) => once(models, name, async () => {
    const answer = await fetch(file(`${FILES}${name}.bin`), { cache: "no-cache" });
    if (!answer.ok) throw new Error(`${name}.bin: ${answer.status}`);
    const raw = await answer.arrayBuffer(), words = new DataView(raw).getUint32(0, true), base = words + 4;
    const head = JSON.parse(new TextDecoder().decode(new Uint8Array(raw, 4, words))), { parts, low, high } = head;
    if (head.plant) return { low, high, parts: [{ ...window.NLI_PLANT_SHAPES.build(THREE, raw, base, head), material: window.NLI_PLANT_SHAPES.material(THREE, await texture(THREE, head.map), { alphaToCoverage: true }) }] };
    return { low, high, parts: await Promise.all(parts.map(async part => {
      const geometry = new THREE.BufferGeometry(), places = new Uint16Array(raw, base + part.t, part.points * 2), uv = new Float32Array(part.points * 2);
      for (let i = 0; i < uv.length; i++) uv[i] = part.uv[i % 2] + places[i] / 65535 * part.uv[2 + i % 2];
      geometry.setAttribute("position", new THREE.BufferAttribute(new Int16Array(raw, base + part.p, part.points * 3), 3, true));
      geometry.setAttribute("normal", new THREE.BufferAttribute(new Int8Array(raw, base + part.n, part.points * 3), 3, true));
      geometry.setAttribute("uv", new THREE.BufferAttribute(uv, 2));
      geometry.setIndex(new THREE.BufferAttribute(new (part.wide ? Uint32Array : Uint16Array)(raw, base + part.i, part.triangles * 3), 1));
      const material = new THREE.MeshLambertMaterial({ color: new THREE.Color(...part.color), map: part.map ? await texture(THREE, part.map) : null, side: THREE.DoubleSide, alphaTest: part.cut ? 0.5 : 0, alphaToCoverage: Boolean(part.cut) });
      return { name: part.name, geometry, material, at: part.at, reach: part.reach };
    })) };
  });

  function canvasTexture(THREE, wide, high, paint) {
    const canvas = document.createElement("canvas");
    canvas.width = wide;
    canvas.height = high;
    paint(canvas.getContext("2d"));
    const map = new THREE.CanvasTexture(canvas);
    map.colorSpace = THREE.SRGBColorSpace;
    return map;
  }
  function shade(THREE, wide, deep) {                      // the soft shadow it stands in
    const map = canvasTexture(THREE, 128, 128, c => {
      const g = c.createRadialGradient(64, 64, 8, 64, 64, 64);
      g.addColorStop(0, "rgba(40,34,20,.62)"); g.addColorStop(0.6, "rgba(40,34,20,.34)"); g.addColorStop(1, "rgba(40,34,20,0)");
      c.fillStyle = g;
      c.fillRect(0, 0, 128, 128);
    });
    const disc = new THREE.Mesh(new THREE.PlaneGeometry(wide, deep), new THREE.MeshBasicMaterial({ map, transparent: true, depthWrite: false }));
    disc.rotation.x = -Math.PI / 2;
    disc.renderOrder = -1;
    return disc;
  }

  // The wigwam's fire: three flickering tongues, a glow on the floor, and its light on everything round it.
  function makeFire(THREE) {
    const flames = [1, 2, 3, 4].map(seed => {
      let at = seed * 7919 + 13;
      const random = () => (at = (at * 16807) % 2147483647) / 2147483647, tongues = Array.from({ length: 3 + seed % 2 }, () => [0.3 + 0.4 * random(), 0.08 + 0.35 * random(), 0.22 + 0.12 * random(), random()]);
      const sharp = document.createElement("canvas");
      sharp.width = 128;
      sharp.height = 256;
      const c = sharp.getContext("2d");
      for (const [shrink, colour] of [[1, "rgba(230,70,20,.6)"], [0.72, "rgba(255,150,40,.86)"], [0.44, "rgb(255,236,170)"]]) {
        c.fillStyle = colour;
        for (const [x, high, width, lean] of tongues) {
          const cx = 128 * x, half = 128 * width * shrink, foot = 244, top = foot - (foot - 256 * high) * shrink, tall = foot - top;
          c.beginPath();
          c.moveTo(cx - half, foot);
          c.bezierCurveTo(cx - half * 1.1, foot - tall * 0.45, cx - half * 0.1 + (lean - 0.5) * 20, top + tall * 0.3, cx, top);
          c.bezierCurveTo(cx + half * 0.1, top + tall * 0.3, cx + half * 1.1, foot - tall * 0.45, cx + half, foot);
          c.fill();
        }
      }
      return canvasTexture(THREE, 20, 40, small => small.drawImage(sharp, 1, 2, 18, 37));      // small, so that it is soft when it is drawn large
    });
    const fire = new THREE.Group(), tongues = [[0, 0, 38], [7, 5, 28], [-6, -4, 26]].map(([x, z, width]) => {
      const one = new THREE.Sprite(new THREE.SpriteMaterial({ map: flames[0], blending: THREE.AdditiveBlending, depthWrite: false }));
      one.center.set(0.5, 0.04);
      one.position.set(x, 3, z);
      one.userData.width = width;
      fire.add(one);
      return one;
    });
    const glow = new THREE.Mesh(new THREE.PlaneGeometry(60, 60), new THREE.MeshBasicMaterial({ transparent: true, blending: THREE.AdditiveBlending, depthWrite: false, map: canvasTexture(THREE, 128, 128, c => {
      const g = c.createRadialGradient(64, 64, 4, 64, 64, 64);
      g.addColorStop(0, "rgba(255,150,50,.9)"); g.addColorStop(0.45, "rgba(230,70,20,.5)"); g.addColorStop(1, "rgba(160,30,10,0)");
      c.fillStyle = g;
      c.fillRect(0, 0, 128, 128);
    }) }));
    glow.rotation.x = -Math.PI / 2;
    glow.position.y = 4;
    const light = new THREE.PointLight(0xff9a45, 0, 520, 1.6);
    light.position.y = 50;
    fire.add(glow, light, ashBed(THREE, 66, 0.9));
    // `near` is 1 for someone inside, whose eyes have grown used to the dark.
    fire.userData.burn = (time, near) => {
      const pulse = 0.82 + 0.12 * Math.sin(time * 2.3) + 0.06 * Math.sin(time * 5.7 + 1);
      glow.material.opacity = pulse;
      light.intensity = (3800 + 4600 * near) * pulse;
      tongues.forEach((one, i) => {
        const flicker = 0.86 + 0.14 * Math.sin(time * 9 + i * 2.1) + 0.06 * Math.sin(time * 23 + i), { width } = one.userData;
        one.material.map = flames[(Math.floor(time * 11 + i * 1.7) % 4 + 4) % 4];
        one.scale.set(width, width * 1.75 * flicker, 1);
      });
    };
    return fire;
  }

  // The bed of ash and charcoal the fire burns in, as the app draws it (ArWigwam.ash): wide across, at height.
  function ashBed(THREE, wide, height) {
    const bed = new THREE.Mesh(new THREE.PlaneGeometry(wide, wide), new THREE.MeshLambertMaterial({ transparent: true, depthWrite: false, opacity: 0.85, map: canvasTexture(THREE, 128, 128, paintAsh) }));
    bed.rotation.x = -Math.PI / 2;
    bed.position.y = height;
    return bed;
  }
  function paintAsh(c) {
    const g = c.createRadialGradient(64, 64, 0, 64, 64, 64);
    g.addColorStop(0, "rgba(112,108,104,.88)"); g.addColorStop(0.55, "rgba(92,86,80,.59)"); g.addColorStop(1, "rgba(80,72,66,0)");
    c.fillStyle = g;
    c.fillRect(0, 0, 128, 128);
    let at = 24;
    const random = () => (at = (at * 16807) % 2147483647) / 2147483647;
    for (let i = 0; i < 160; i++) {
      const r = Math.sqrt(random()) * 49, a = random() * Math.PI * 2;
      c.fillStyle = random() < 0.7 ? "rgba(30,26,24,.59)" : "rgba(200,196,190,.27)";
      c.beginPath();
      c.arc(64 + r * Math.cos(a), 64 + r * Math.sin(a), 0.4 + random() * 0.8, 0, Math.PI * 2);
      c.fill();
    }
  }

  // One item as the window draws it: { object, wide, tall, deep, reach, size, ... }, standing about its own middle.
  function load(THREE, item) {
    const season = item.looks?.[item.look], name = season?.model || item.model;
    return once(bodies, `${name} ${item.part ?? ""}`, async () => {
      const made = await model(THREE, name), object = new THREE.Group(), body = new THREE.Group(), doors = [];
      const parts = item.part === undefined ? made.parts : [made.parts[item.part]];
      let { low, high } = made;
      if (item.part !== undefined) {
        const box = new THREE.Box3().setFromBufferAttribute(parts[0].geometry.attributes.position), { at, reach } = parts[0];
        low = box.min.toArray().map((v, i) => v * reach + at[i]);
        high = box.max.toArray().map((v, i) => v * reach + at[i]);
      }
      for (const { name: part, geometry, material, at, reach } of parts) {
        const mesh = new THREE.Mesh(geometry, material);
        mesh.position.fromArray(at);
        mesh.scale.setScalar(reach);
        if (part === "door") {                             // its two flaps swing on their hinges
          const side = Math.sign(at[0]), hinge = new THREE.Group();
          hinge.position.set(side * 2 * Math.abs(at[0]), 0, at[2]);
          mesh.position.sub(hinge.position);
          hinge.add(mesh);
          doors.push([hinge, side]);
          body.add(hinge);
        } else body.add(mesh);
      }
      const middle = low.map((v, i) => (v + high[i]) / 2), [wide, tall, deep] = high.map((v, i) => v - low[i]);
      body.scale.setScalar(100);
      body.position.set(...middle.map(v => -v * 100));
      object.add(body);
      if (item.standing) {
        const ground = shade(THREE, wide * 132, deep * 132);
        ground.position.y = (Math.max(low[1], 0) - middle[1]) * 100 - 0.3;
        object.add(ground);
      }
      const fire = item.fire && makeFire(THREE), inner = at => at.map((v, i) => (v - middle[i]) * 100);
      if (fire) {
        fire.position.set(...inner(item.fire));
        object.add(fire);
      }
      // A standing thing is seen a little from above, which makes it look taller than it is.
      const across = Math.max(wide, deep), lean = item.pitch || 0;
      return {
        object, wide: (item.standing ? Math.hypot(wide, deep) * 0.5 + across * 0.5 : Math.max(wide, tall)) * 100, tall: (item.standing ? tall * Math.cos(lean) + deep * Math.sin(lean) : Math.max(wide, tall)) * 100,
        deep: deep * 100, reach: Math.hypot(wide, tall, deep) * 50, says: item.size({ wide, tall: high[1] - Math.max(low[1], 0), deep }), burn: fire && fire.userData.burn,
        open: part => { for (const [hinge, side] of doors) hinge.rotation.y = -side * (0.12 + 1.3 * clamp(part, 0, 1)); },
        inside: item.eye && { eye: inner(item.eye), gate: [inner([0, 0.95, 0.45]), inner([0, 0.95, -0.3])], spots: item.spots.map(spot => ({ ...spot, at: inner([spot.at[0], spot.at[1] - 0.2, spot.at[2]]) })) }
      };
    });
  }

  window.NLI_OBJECT_MODELS = { read, load };
})();
