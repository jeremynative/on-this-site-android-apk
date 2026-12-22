(function () {
  function layerExists(map, layerId) {
    return Boolean(map?.getLayer?.(layerId));
  }

  function setGeoJsonSourceData(map, sourceId, data) {
    const source = map?.getSource?.(sourceId);
    if (!source?.setData) return false;
    source.setData(data);
    return true;
  }

  function setGeoJsonSourceDataMany(map, entries = []) {
    return (entries || []).reduce((count, entry) => {
      const sourceId = Array.isArray(entry) ? entry[0] : entry?.sourceId;
      const data = Array.isArray(entry) ? entry[1] : entry?.data;
      return count + (setGeoJsonSourceData(map, sourceId, data) ? 1 : 0);
    }, 0);
  }

  function setLayerVisibility(map, layerId, visibility) {
    if (!layerExists(map, layerId)) return false;
    map.setLayoutProperty(layerId, "visibility", visibility);
    return true;
  }

  function setLayerVisibilityMany(map, layerIds = [], visibility) {
    return (layerIds || []).reduce((count, layerId) =>
      count + (setLayerVisibility(map, layerId, visibility) ? 1 : 0), 0
    );
  }

  function existingLayerIds(map, layerIds = []) {
    return (layerIds || []).filter(layerId => layerExists(map, layerId));
  }

  function basemapWaterBoundaryLayerId(map) {
    const layers = map?.getStyle?.()?.layers || [];
    const boundaryLayer = layers.find(layer =>
      ["fill", "line"].includes(layer?.type) &&
      ["water", "waterway"].includes(layer?.["source-layer"])
    );
    return boundaryLayer && layerExists(map, boundaryLayer.id) ? boundaryLayer.id : null;
  }

  function addLandLayerBeneathBasemapWater(map, layer) {
    if (!map?.addLayer || !layer) return null;
    const beforeId = basemapWaterBoundaryLayerId(map);
    if (beforeId) map.addLayer(layer, beforeId);
    else map.addLayer(layer);
    return beforeId;
  }

  function queryRenderedFeaturesAround(map, point, layerIds = [], radius = 0, options = {}) {
    if (!map?.queryRenderedFeatures || !point) return options.fallback || [];
    const x = Number(point.x);
    const y = Number(point.y);
    if (!Number.isFinite(x) || !Number.isFinite(y)) return options.fallback || [];
    const layers = existingLayerIds(map, layerIds);
    if (!layers.length) return options.fallback || [];
    const distance = Math.max(0, Number.isFinite(Number(radius)) ? Number(radius) : 0);
    return map.queryRenderedFeatures(
      [[x - distance, y - distance], [x + distance, y + distance]],
      { layers }
    );
  }

  function rebindLayerEvent(map, registry, type, layerId, handler) {
    if (!layerExists(map, layerId) || typeof handler !== "function") return false;
    const key = `${type}:${layerId}`;
    const previous = registry?.get?.(key);
    if (previous) map.off(type, layerId, previous);
    registry?.set?.(key, handler);
    map.on(type, layerId, handler);
    return true;
  }

  function bindPointerCursor(map, registry, layerIds = []) {
    existingLayerIds(map, layerIds).forEach(layerId => {
      const enter = () => {
        map.getCanvas().style.cursor = "pointer";
      };
      const leave = () => {
        map.getCanvas().style.cursor = "";
      };
      rebindLayerEvent(map, registry, "mouseenter", layerId, enter);
      rebindLayerEvent(map, registry, "mouseleave", layerId, leave);
    });
  }

  function scorePlaceSuggestion(suggestion, query, options = {}) {
    const normalize = typeof options.normalizeText === "function"
      ? options.normalizeText
      : value => String(value || "").toLowerCase().replace(/[^a-z0-9]+/g, " ").replace(/\s+/g, " ").trim();
    const weights = {
      poi: 70,
      address: 8,
      street: -45,
      place: -8,
      exactName: 60,
      prefixName: 30,
      nameTerm: 10,
      fullTerm: 4,
      missingTerm: -8,
      broadName: -45,
      ...(options.weights || {})
    };
    const featureType = String(suggestion?.feature_type || "").toLowerCase();
    const name = normalize(suggestion?.name || "");
    const full = normalize(`${suggestion?.name || ""} ${suggestion?.full_address || ""} ${suggestion?.place_formatted || ""}`);
    const queryKey = normalize(query);
    const queryTerms = queryKey.split(" ").filter(Boolean);
    if (!full) return -100;
    let score = 0;
    if (featureType === "poi") score += weights.poi;
    if (featureType === "address") score += weights.address;
    if (featureType === "street") score += weights.street;
    if (featureType === "place" || featureType === "locality" || featureType === "neighborhood") score += weights.place;
    if (name === queryKey) score += weights.exactName;
    if (name.startsWith(queryKey)) score += weights.prefixName;
    queryTerms.forEach(term => {
      if (name.includes(term)) score += weights.nameTerm;
      else if (full.includes(term)) score += weights.fullTerm;
      else score += weights.missingTerm;
    });
    if (/\b(united states|new york|long island)\b/i.test(suggestion?.name || "")) score += weights.broadName;
    return score;
  }

  function polygonUnreadBadgeOffset(title, fontSize, maxWidthEm = 8, textOffsetEm = 0) {
    const words = String(title || "").trim().split(/\s+/).filter(Boolean);
    const characterWidthEm = 0.56;
    const lines = [];
    let lineWidth = 0;
    words.forEach(word => {
      const wordWidth = Math.max(0.8, word.length * characterWidthEm);
      const nextWidth = lineWidth ? lineWidth + characterWidthEm + wordWidth : wordWidth;
      if (lineWidth && nextWidth > maxWidthEm) {
        lines.push(lineWidth);
        lineWidth = wordWidth;
      } else {
        lineWidth = nextWidth;
      }
    });
    if (lineWidth || !lines.length) lines.push(lineWidth || 1);
    const safeFontSize = Math.max(8, Number(fontSize) || 10);
    const labelWidth = Math.min(maxWidthEm, Math.max(...lines)) * safeFontSize;
    const labelHeight = lines.length * safeFontSize * 1.16;
    const badgeRadius = 6;
    return [
      Math.round(labelWidth / 2 + badgeRadius),
      Math.round(textOffsetEm * safeFontSize - labelHeight / 2 - badgeRadius)
    ];
  }

  // Illustrative homes and journeys, not sightings, migration tracks, or collecting locations.
  // research-workflow/animals-roam-20261128/build-homes.cjs places every home and every walking or
  // swimming path in the animal's habitat on both land masks: land animals never cross water, the eel
  // swims by water, duck and goose fly but rest on water, and oyster and quahog stay on one bay bed.
  // Each page load starts every animal at a random home; it rests there, then tours its homes back
  // and forth. The osprey ("perch") sits still on a nest platform at the shore and flies to its
  // shoreline nests in a random order each visit.
  // Generated data: [lng, lat] homes and, for walkers and swimmers, waypoints per leg.
  const ANIMAL_HOMES = /*ANIMAL_HOMES*/{"white-tailed-deer":{"habitat":"land","travel":"walk","radius":0.006,"homes":[[-73.48,40.8],[-73.08,40.87],[-72.84,40.87],[-72.556,40.906],[-72.22,40.97],[-71.976,41.034]],"paths":[[[-73.486,40.8],[-73.086,40.87]],[[-73.086,40.87],[-72.846,40.87]],[[-72.846,40.87],[-72.56225,40.89625],[-72.562,40.906]],[[-72.562,40.906],[-72.507,40.8852],[-72.497,40.8852],[-72.28325,40.94145],[-72.226,40.97]],[[-72.226,40.97],[-72.04225,40.99875],[-71.982,41.034]]]},"eastern-box-turtle":{"habitat":"land","travel":"walk","radius":0.002,"homes":[[-73.222,40.848],[-72.96,40.88],[-72.8,40.86],[-72.64,40.9]],"paths":[[[-73.224,40.848],[-72.962,40.88]],[[-72.962,40.88],[-72.802,40.86]],[[-72.802,40.86],[-72.64575,40.89625],[-72.642,40.9]]]},"wild-turkey":{"habitat":"land","travel":"walk","radius":0.005,"homes":[[-73.4,40.85],[-72.98,40.9],[-72.8,40.85],[-72.62,40.89]],"paths":[[[-73.405,40.85],[-73.09125,40.85125],[-72.985,40.9]],[[-72.985,40.9],[-72.87375,40.89375],[-72.805,40.85]],[[-72.805,40.85],[-72.625,40.89]]]},"raccoon":{"habitat":"land","travel":"walk","radius":0.004,"homes":[[-73.6,40.74],[-73.3,40.81],[-72.9,40.8],[-72.36,40.94],[-72.064,40.994]],"paths":[[[-73.604,40.74],[-73.304,40.81]],[[-73.304,40.81],[-72.904,40.8]],[[-72.904,40.8],[-72.86525,40.80625],[-72.507,40.8852],[-72.497,40.8852],[-72.38325,40.91895],[-72.364,40.94]],[[-72.364,40.94],[-72.068,40.994]]]},"snakes":{"habitat":"land","travel":"walk","radius":0.003,"homes":[[-73.45,40.76],[-73.15,40.82],[-72.76,40.83],[-72.4,40.89]],"paths":[[[-73.453,40.76],[-73.153,40.82]],[[-73.153,40.82],[-72.91175,40.83125],[-72.91107,40.83307],[-72.90925,40.83375],[-72.763,40.83]],[[-72.763,40.83],[-72.507,40.8852],[-72.497,40.8852],[-72.403,40.89]]]},"eastern-cottontail":{"habitat":"land","travel":"walk","radius":0.003,"homes":[[-73.68,40.73],[-73.35,40.76],[-72.96,40.83],[-72.604,40.908],[-72.26,40.96]],"paths":[[[-73.683,40.73],[-73.353,40.76]],[[-73.353,40.76],[-72.963,40.83]],[[-72.963,40.83],[-72.74925,40.84625],[-72.60925,40.90625],[-72.607,40.908]],[[-72.607,40.908],[-72.58825,40.89395],[-72.507,40.8852],[-72.497,40.8852],[-72.31325,40.93645],[-72.263,40.96]]]},"american-black-duck":{"habitat":"water","travel":"fly","radius":0.006,"homes":[[-73.522,40.632],[-73.2,40.69],[-72.914,40.748],[-72.709,40.792],[-72.476,40.858],[-72.534,40.935]]},"geese":{"habitat":"water","travel":"fly","radius":0.006,"homes":[[-73.518,40.882],[-73.366,40.914],[-73.12,40.68],[-72.61,40.922],[-72.332,41.002],[-72.106,41.058]]},"american-eel":{"habitat":"water","travel":"swim","radius":0.005,"homes":[[-73.25,40.67],[-72.96,40.73],[-72.72,40.785],[-72.486,40.864]],"paths":[[[-73.255,40.67],[-72.965,40.73]],[[-72.965,40.73],[-72.87125,40.73625],[-72.75625,40.77875],[-72.725,40.785]],[[-72.725,40.785],[-72.74125,40.78125],[-72.75375,40.76625],[-72.75375,40.76125],[-72.47625,40.83875],[-72.48125,40.84875],[-72.491,40.864]]]},"eastern-oyster":{"habitat":"water","travel":"still","radius":0.0015,"homes":[[-73.52,40.885],[-73.38,40.915],[-73.18,40.69],[-72.73,40.785],[-72.47,40.862],[-72.432,40.952],[-72.12,41.05]]},"osprey":{"habitat":"shore","travel":"fly","radius":0,"homes":[[-73.8574,40.6504],[-73.702,40.832],[-73.5304,40.8858],[-73.4524,40.6524],[-73.1672,40.9076],[-73.0292,40.9598],[-72.9332,40.7524],[-72.7608,40.7896],[-72.602,40.9152],[-72.4996,40.8596],[-72.284,41.14],[-72.3104,41.0392],[-72.1438,41.0296],[-72.0564,41.0128]],"perch":true},"gull":{"habitat":"water","travel":"fly","radius":0.004,"homes":[[-73.808,40.604],[-73.406,40.646],[-73.044,40.968],[-72.48,40.85],[-72.188,41.016],[-71.95,41.08]]},"eagle":{"habitat":"land","travel":"fly","radius":0.004,"homes":[[-73.47,40.92],[-72.88,40.802],[-72.74,40.92],[-72.324,41.054],[-71.95,41.052]]},"crow":{"habitat":"land","travel":"fly","radius":0.004,"homes":[[-73.62,40.7],[-73.2,40.85],[-72.66,40.92],[-72.4,40.92],[-72.15,40.97]]},"dove":{"habitat":"land","travel":"fly","radius":0.003,"homes":[[-73.55,40.8],[-73.1,40.8],[-72.8,40.83],[-72.438,40.934],[-72.18,40.98]]},"quail":{"habitat":"land","travel":"fly","radius":0.003,"homes":[[-73.4,40.73],[-73,40.88],[-72.7,40.85],[-72.522,40.896],[-72.25,40.95]]},"partridge":{"habitat":"land","travel":"fly","radius":0.003,"homes":[[-73.384,40.896],[-72.95,40.86],[-72.82,40.9],[-72.62,40.87],[-72.11,40.99]]},"whip-poor-will":{"habitat":"land","travel":"fly","radius":0.003,"homes":[[-73.35,40.84],[-72.92,40.84],[-72.76,40.88],[-72.58,40.86],[-72.2,40.99]]},"quahog":{"habitat":"water","travel":"still","radius":0.0015,"homes":[[-73.614,40.618],[-73.1,40.7],[-72.886,40.739],[-72.498,40.852],[-72.56,40.94],[-72.282,41.004]]}};
  const animalPlans = new WeakMap();
  const nativeAnimals = Object.freeze([
    { slug: "white-tailed-deer", title: "Deer (autuk)", stay: 480000 },
    { slug: "eastern-box-turtle", title: "Turtle (matcík)", stay: 720000 },
    { slug: "wild-turkey", title: "Turkey", stay: 540000 },
    { slug: "american-black-duck", title: "Duck (nanásecus)", stay: 540000, flight: "duck" },
    { slug: "american-eel", title: "Eel", stay: 540000 },
    { slug: "raccoon", title: "Raccoon (áhsup)", stay: 480000 },
    { slug: "snakes", title: "Snake (skuk)", stay: 600000 },
    { slug: "eastern-cottontail", title: "Rabbit (moh-tux)", stay: 600000 },
    { slug: "geese", title: "Goose (hakenah)", stay: 600000, flight: "goose" },
    // Jefferson's 1791 birds: they fly between homes; the app steps through shared flight frames.
    { slug: "osprey", title: "Osprey (manamáquas)", stay: 540000, flight: "raptor", frames: "flight-raptor", restIcon: "osprey-nest" },
    { slug: "eagle", title: "Eagle (wequaran)", stay: 600000, flight: "raptor", frames: "flight-raptor" },
    { slug: "crow", title: "Crow (concónchus)", stay: 480000, flight: "bird", frames: "flight-bird" },
    { slug: "gull", title: "Gull (arráx)", stay: 480000, flight: "gull", frames: "flight-gull" },
    { slug: "dove", title: "Dove (ma-owks)", stay: 540000, flight: "bird", frames: "flight-bird" },
    { slug: "quail", title: "Quail (ohócotees)", stay: 600000, flight: "bird", frames: "flight-bird" },
    { slug: "partridge", title: "Partridge (apacus)", stay: 600000, flight: "bird", frames: "flight-bird" },
    { slug: "whip-poor-will", title: "Whip-poor-will (whácorees)", stay: 600000, flight: "bird", frames: "flight-bird" },
    { slug: "eastern-oyster", title: "Oyster (chunkoo)" },
    { slug: "quahog", title: "Quahog (poquahoc)" }
  ].map(item => {
    const data = ANIMAL_HOMES[item.slug];
    const point = value => Object.freeze(value.slice());
    const animal = {
      ...item,
      habitat: data.habitat, travel: data.travel, radius: data.radius, perch: data.perch === true,
      homes: Object.freeze(data.homes.map(point)),
      paths: Object.freeze((data.paths || []).map(leg => Object.freeze(leg.map(point))))
    };
    animal.route = animalHomeLoop(animal, 0);
    return animal;
  }));
  // A random start per page load; window.NLI_ANIMAL_RANDOM lets checks fix it.
  const animalRandom = typeof window !== "undefined" && typeof window.NLI_ANIMAL_RANDOM === "function" ? window.NLI_ANIMAL_RANDOM : Math.random;
  nativeAnimals.forEach(animal => {
    if (animal.perch) {
      // A random walk from shore to shore (each flight to a nest within 45 km) that reaches every nest.
      const km = (a, b) => Math.hypot((a[0] - b[0]) * 84.3, (a[1] - b[1]) * 111.1), nests = [...animal.homes.keys()];
      const pick = list => list[Math.min(list.length - 1, Math.floor(animalRandom() * list.length))];
      let at = pick(nests);
      const walk = [at], seen = new Set(walk);
      while (seen.size < nests.length && walk.length < nests.length * 4) {
        const near = nests.filter(i => i !== at && km(animal.homes[at], animal.homes[i]) <= 45);
        const fresh = near.filter(i => !seen.has(i));
        // With every nearby nest visited, head for the nearest nest not yet visited.
        const goal = fresh.length ? null : nests.filter(i => !seen.has(i)).sort((a, b) => km(animal.homes[at], animal.homes[a]) - km(animal.homes[at], animal.homes[b]))[0];
        at = fresh.length ? pick(fresh) : near.sort((a, b) => km(animal.homes[a], animal.homes[goal]) - km(animal.homes[b], animal.homes[goal]))[0];
        walk.push(at); seen.add(at);
      }
      animal.order = Object.freeze(walk);
    }
    const plan = animalPlan(animal);
    animal.duration = plan.total;
    if (plan.still) {
      animal.home = Math.min(animal.homes.length - 1, Math.floor(animalRandom() * animal.homes.length));
      animal.startAt = 0;
    } else {
      const rests = plan.legs.filter(leg => leg.kind === "rest");
      const rest = rests[Math.min(rests.length - 1, Math.floor(animalRandom() * rests.length))];
      animal.startAt = Math.round(rest.from + rest.length * (0.1 + 0.8 * animalRandom()));
    }
    Object.freeze(animal);
  });
  function animalHomeLoop(animal, index) {
    const [lng, lat] = animal.homes[index], r = animal.radius, k = Math.cos(40.85 * Math.PI / 180);
    const round = v => Math.round(v * 10000) / 10000;
    return Object.freeze([[lng - r, lat], [lng, lat + r * k], [lng + r, lat], [lng, lat - r * k], [lng - r, lat]].map(p => Object.freeze(p.map(round))));
  }
  function animalRouteModel(route) {
    let total = 0;
    const segments = route.slice(1).map((end, index) => {
      const start = route[index];
      const length = Math.hypot((end[0]-start[0])*Math.cos(start[1]*Math.PI/180), end[1]-start[1]);
      const segment = {start,end,length,from:total}; total += length; return segment;
    });
    return {segments,total};
  }
  function animalLoopMotion(model, phase) {
    const distance = phase * model.total;
    const segment = model.segments.find(s => distance < s.from+s.length) || model.segments[model.segments.length-1];
    const t = Math.max(0,Math.min(1,(distance-segment.from)/segment.length));
    // Ease to rest at each turn, never flip or teleport across a loop boundary.
    const eased = t*t*(3-2*t);
    return { coordinates: segment.start.map((v,i)=>v+(segment.end[i]-v)*eased), direction: segment.end[0] < segment.start[0] ? "left" : "right", flying: false, traveling: false };
  }
  // Along a path, eased at the start and end of the whole journey.
  function animalPathMotion(model, phase) {
    const eased = phase*phase*(3-2*phase), distance = eased * model.total;
    const segment = model.segments.find(s => distance < s.from+s.length) || model.segments[model.segments.length-1];
    const t = segment.length ? Math.max(0,Math.min(1,(distance-segment.from)/segment.length)) : 1;
    return { coordinates: segment.start.map((v,i)=>v+(segment.end[i]-v)*t), direction: segment.end[0] < segment.start[0] ? "left" : "right" };
  }
  // A journey lasts its distance at an illustrative pace (flight 250 m/s, walking and swimming 150 m/s),
  // between 40 seconds and 2½ minutes.
  function animalTravelMs(points, metresPerSecond) {
    let metres = 0;
    for (let i = 1; i < points.length; i++) metres += Math.hypot((points[i][0]-points[i-1][0])*111320*Math.cos(points[i][1]*Math.PI/180), (points[i][1]-points[i-1][1])*110574);
    return Math.round(Math.max(40000, Math.min(150000, metres / metresPerSecond * 1000)) / 1000) * 1000;
  }
  function animalPlan(animal) {
    let plan = animalPlans.get(animal);
    if (plan) return plan;
    const legs = [];
    let total = 0;
    const count = animal.homes.length;
    if (animal.travel === "still" || count < 2) {
      plan = { legs: [{ kind: "rest", home: 0, from: 0, length: 1 }], total: 1, still: true };
      animalPlans.set(animal, plan);
      return plan;
    }
    if (animal.perch) {
      // Still on the nest (facing the way it flew in), then straight to the next nest of the walk,
      // there and back, so every flight is a short one.
      const walk = animal.order || [...Array(count).keys()];
      const order = [...walk.keys(), ...[...Array(Math.max(0, walk.length - 2)).keys()].map(i => walk.length - 2 - i)].map(k => walk[k]);
      order.forEach((home, index) => {
        const point = animal.homes[home], before = animal.homes[order[(index + order.length - 1) % order.length]];
        const after = animal.homes[order[(index + 1) % order.length]];
        legs.push({ kind: "rest", home, point, direction: point[0] < before[0] ? "left" : "right", from: total, length: animal.stay });
        total += animal.stay;
        const length = animalTravelMs([point, after], 250);
        legs.push({ kind: "travel", model: animalRouteModel([point, after]), from: total, length });
        total += length;
      });
      plan = { legs, total };
      animalPlans.set(animal, plan);
      return plan;
    }
    // Back and forth along the homes (0, 1, … n-1, … 1), so every journey is a short, checked leg.
    const order = [...Array(count).keys(), ...[...Array(Math.max(0, count - 2)).keys()].map(i => count - 2 - i)];
    order.forEach((home, index) => {
      const next = order[(index + 1) % order.length];
      legs.push({ kind: "rest", home, model: animalRouteModel(animalHomeLoop(animal, home)), from: total, length: animal.stay });
      total += animal.stay;
      let points = [animalHomeLoop(animal, home)[0], animalHomeLoop(animal, next)[0]];
      if (animal.travel !== "fly") {
        const leg = animal.paths[Math.min(home, next)];
        points = next > home ? leg.slice() : leg.slice().reverse();
      }
      const length = animalTravelMs(points, animal.travel === "fly" ? 250 : 150);
      legs.push({ kind: "travel", model: animalRouteModel(points), from: total, length });
      total += length;
    });
    plan = { legs, total };
    animalPlans.set(animal, plan);
    return plan;
  }
  function nativeAnimalMotion(animal, elapsed = 0, reducedMotion = false) {
    const plan = animalPlan(animal);
    // Shellfish stay on one bed for the visit, chosen at random when the page opens.
    if (plan.still) return { coordinates: animal.homes[animal.home || 0].slice(), direction: "right", flying: false, traveling: false, home: animal.home || 0 };
    // Reduced motion keeps each animal still where it first appears.
    const time = ((reducedMotion ? 0 : Math.max(0, elapsed)) + (animal.startAt || 0)) % plan.total;
    const leg = plan.legs.find(item => time < item.from + item.length) || plan.legs[plan.legs.length - 1];
    const t = Math.max(0, Math.min(1, (time - leg.from) / leg.length));
    if (leg.kind === "rest" && leg.point) return { coordinates: leg.point.slice(), direction: leg.direction, flying: false, traveling: false, home: leg.home };
    if (leg.kind === "rest") return { ...animalLoopMotion(leg.model, t), home: leg.home };
    return { ...animalPathMotion(leg.model, t), flying: animal.travel === "fly", traveling: true };
  }
  function stepNativeAnimalClock(clock, now, paused = false) {
    const delta = clock.lastAt == null ? 0 : now-clock.lastAt;
    clock.lastAt = now;
    // An interrupted/backgrounded map resumes where it was, without catch-up travel.
    if (!paused && delta > 0 && delta <= 2500) clock.elapsed = (clock.elapsed || 0)+delta;
    return clock.elapsed || 0;
  }
  function nativeAnimalIcon(animal) {
    // A distinct URL replaces the previously cached flying-duck artwork.
    // The osprey's resting picture is its nest platform.
    const name = animal.restIcon || (animal.slug === "american-black-duck" ? "american-black-duck-decoy-v2" : animal.slug);
    return `assets/map-icons/animal-${name}.png`;
  }
  // Flying duck, goose and the birds' three shapes in the icons' flat style; CSS shows them while data-flying="true" and flaps the wing.
  const NATIVE_ANIMAL_FLIGHT_SVG = Object.freeze({
    duck: '<svg class="native-animal-flight" viewBox="0 0 150 100" focusable="false"><path d="M10 56L26 50C44 46 70 45 90 48C100 45 108 39 116 35C121 31 129 30 134 33C137 35 139 37 140 39L150 42L149 45L139 46C133 47 127 47 123 46C115 51 109 57 102 61C94 67 78 70 60 69C44 68 32 65 25 61Z"/><path class="native-animal-wing" d="M50 49C55 37 50 24 40 11L30 2C46 6 60 14 70 26L76 36L83 48Z"/></svg>',
    raptor: '<svg class="native-animal-flight" viewBox="0 0 150 100" focusable="false"><path d="M8 52L26 48C44 44 66 44 86 46C96 42 106 38 116 37C124 36 130 39 133 43L141 46L139 50L131 51C125 54 118 55 110 55C102 60 92 63 76 63C56 63 36 61 24 58L6 60L12 54Z"/><path class="native-animal-wing" d="M44 48C48 34 44 20 32 6L22 0C46 2 66 12 80 26L88 36L92 46Z"/></svg>',
    gull: '<svg class="native-animal-flight" viewBox="0 0 150 100" focusable="false"><path d="M14 52L32 49C48 46 68 46 86 48C96 46 106 43 114 42C122 41 128 43 131 47L142 49L141 52L130 52C124 55 116 56 108 56C98 59 86 61 70 61C52 61 36 59 26 56Z"/><path class="native-animal-wing" d="M52 49C50 36 40 24 20 12L4 6C34 8 60 20 76 34L84 48Z"/></svg>',
    bird: '<svg class="native-animal-flight" viewBox="0 0 150 100" focusable="false"><path d="M24 56L40 50C54 45 74 44 92 47C100 44 108 42 116 42C124 42 129 45 131 50L140 52L138 55L130 56C124 60 116 62 106 62C96 66 82 68 66 67C50 66 36 63 28 60Z"/><path class="native-animal-wing" d="M56 49C58 38 54 28 44 18L38 12C54 14 68 22 78 32L86 46Z"/></svg>',
    goose: '<svg class="native-animal-flight" viewBox="0 0 150 100" focusable="false"><path d="M6 55L22 50C38 46 58 45 76 47C84 47 90 46 96 44C104 41 112 38 120 36C126 34 131 33 136 34C139 35 141 37 142 39L150 41L149 44L141 45C135 46 128 46 122 47C114 50 106 53 99 56C92 62 78 66 60 66C44 65 31 62 24 58Z"/><path class="native-animal-wing" d="M46 48C52 35 47 21 36 9L26 1C43 4 58 12 68 24L76 35L84 47Z"/></svg>'
  });
  function nativeAnimalHtml(animal) {
    return `<button type="button" class="native-animal-marker" data-native-animal="${animal.slug}" aria-label="Open ${animal.title} article"><span class="native-animal-shell" aria-hidden="true"><img src="${nativeAnimalIcon(animal)}" alt="">${NATIVE_ANIMAL_FLIGHT_SVG[animal.flight] || ""}</span></button>`;
  }
  // Writes marker state only when it changes, so a resting animal causes no style work.
  function setNativeAnimalMarkerState(button, motion) {
    if (!button || !motion) return;
    if (button.dataset.direction !== motion.direction) button.dataset.direction = motion.direction;
    const flying = motion.flying ? "true" : "false";
    if (button.dataset.flying !== flying) button.dataset.flying = flying;
  }

  // Scale artwork only: map anchors and accessible hit targets stay fixed.
  function biographyIconScale(zoom = 12) {
    return Math.max(0.5, Math.min(1, 0.5 + (Number(zoom) - 7) / 12));
  }
  const biographyScaleMaps = new WeakSet();
  function mapIconSize(base = 1) {
    return ["interpolate", ["linear"], ["zoom"], 7, base * 0.5, 13, base];
  }
  // The scale is a variable on the map's container, and every pin, label, figure and badge inherits it, so each new
  // value restyles all of them. Below zoom 13 it changes with the zoom, and Leaflet's gliding zooms (a flight, the
  // wheel camera: events carrying flyTo or pinch) wrote it on every frame: the largest cost of a zoomed-out timeline
  // flight (2026-11-29, qa/tools/map-motion-frames.mjs --attribute: 530 elements restyled a frame, 20% of the
  // flight's frames over 20 ms). While the zoom glides it moves in steps of 1/50 (under a pixel on a 30 px icon);
  // the zoom coming to rest (zoomend), and every other zoom event, write the exact scale. A value already written
  // isn't written again.
  function bindBiographyScale(map) {
    if (!map || biographyScaleMaps.has(map)) return;
    biographyScaleMaps.add(map);
    let written = "";
    const update = event => {
      const scale = biographyIconScale(event?.zoom ?? map.getZoom());
      const text = String(event?.flyTo || event?.pinch ? Math.round(scale * 50) / 50 : scale);
      if (text === written) return;
      written = text;
      map.getContainer().style.setProperty("--biography-icon-scale", text);
    };
    map.on("zoom", update);
    map.on("zoomanim", update);
    map.on("zoomend", update);
    update();
  }

  // The map's shoreline outline covers Long Island only, so the mainland across the Sound and
  // the harbor (Connecticut, Westchester, the Bronx, Manhattan, New Jersey, Staten Island, Rhode
  // Island) needs its own test, or a person walking there is drawn in a canoe. A rough outline:
  // the Sound's northern shore west to the Battery, down the bay's west side past Staten Island,
  // then the New Jersey coast. Coarse by design (river mouths and small bays count as land).
  const MAINLAND_RING = [
    [-75.5, 39.4], [-75.5, 42.5], [-71.0, 42.5], [-71.0, 41.48], [-71.4, 41.44], [-71.5, 41.36], [-71.85, 41.31],
    [-72.1, 41.31], [-72.35, 41.26], [-72.6, 41.26], [-72.95, 41.24], [-73.2, 41.13], [-73.45, 41.04], [-73.6, 40.96],
    [-73.7, 40.88], [-73.78, 40.84], [-73.84, 40.8], [-73.94, 40.77], [-73.97, 40.72], [-74.01, 40.7], [-74.04, 40.7],
    [-74.07, 40.65], [-74.06, 40.6], [-74.07, 40.57], [-74.12, 40.53], [-74.25, 40.5], [-74.27, 40.45], [-74.0, 40.4],
    [-74.05, 40.0], [-74.4, 39.4]
  ];
  // Asked for every walker on the water at every tick of the app's map (on a tablet 1.5% of a core, most of it the lists
  // made for each question): the ring is kept as plain numbers and the point is read without a new list. Same answers.
  const MAINLAND_FLAT = Float64Array.from(MAINLAND_RING.flat()), MAINLAND_POINTS = MAINLAND_RING.length;
  function isMainland(coordinates) {
    if (!Array.isArray(coordinates)) return false;
    const lng = Number(coordinates[0]), lat = Number(coordinates[1]);
    if (!Number.isFinite(lng) || !Number.isFinite(lat)) return false;
    if (lng >= -75.5 && lng <= -71 && lat >= 39.4 && lat <= 42.5) {
      let inside = false;
      for (let i = 0, j = MAINLAND_POINTS - 1; i < MAINLAND_POINTS; j = i++) {
        const x1 = MAINLAND_FLAT[i * 2], y1 = MAINLAND_FLAT[i * 2 + 1], x2 = MAINLAND_FLAT[j * 2], y2 = MAINLAND_FLAT[j * 2 + 1];
        if ((y1 > lat) !== (y2 > lat) && lng < ((x2 - x1) * (lat - y1)) / (y2 - y1) + x1) inside = !inside;
      }
      return inside;
    }
    // Farther inland across the Northeast (upstate New York, New England, Pennsylvania).
    return lat > 39.4 && lat < 47 && lng > -80 && lng < -69.5;
  }

  window.NLI_SHARED_MAP_UTILS = {
    siteTitlePadding: ["interpolate", ["linear"], ["zoom"], 9, 36, 12, 24, 15, 6],
    isMainland,
    biographyIconScale, bindBiographyScale, mapIconSize,
    nativeAnimals, nativeAnimalMotion, stepNativeAnimalClock, nativeAnimalIcon, nativeAnimalHtml, setNativeAnimalMarkerState,
    layerExists,
    setGeoJsonSourceData,
    setGeoJsonSourceDataMany,
    setLayerVisibility,
    setLayerVisibilityMany,
    existingLayerIds,
    basemapWaterBoundaryLayerId,
    addLandLayerBeneathBasemapWater,
    queryRenderedFeaturesAround,
    rebindLayerEvent,
    bindPointerCursor,
    scorePlaceSuggestion,
    polygonUnreadBadgeOffset
  };
}());
