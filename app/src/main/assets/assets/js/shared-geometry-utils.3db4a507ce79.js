(function () {
  function normalizeHex(value, fallback) {
    const text = String(value || "").trim();
    if (/^#[0-9a-f]{6}$/i.test(text)) return text;
    if (/^[0-9a-f]{6}$/i.test(text)) return `#${text}`;
    return fallback;
  }

  function collectCoordinates(value, output = []) {
    if (!Array.isArray(value)) return output;
    if (typeof value[0] === "number" && typeof value[1] === "number") {
      output.push(value);
      return output;
    }
    value.forEach(item => collectCoordinates(item, output));
    return output;
  }

  function pointWithinBounds(point, bounds) {
    if (!Array.isArray(point) || !Array.isArray(bounds)) return false;
    const [lng, lat] = point;
    return Number.isFinite(lng) && Number.isFinite(lat)
      && lng >= bounds[0][0] && lng <= bounds[1][0]
      && lat >= bounds[0][1] && lat <= bounds[1][1];
  }

  function coordinateWithinBounds(lng, lat, bounds) {
    return pointWithinBounds([Number(lng), Number(lat)], bounds);
  }

  function milesBetweenPoints(a, b) {
    if (!Array.isArray(a) || !Array.isArray(b)) return null;
    const lngA = Number(a[0]);
    const latA = Number(a[1]);
    const lngB = Number(b[0]);
    const latB = Number(b[1]);
    if (![lngA, latA, lngB, latB].every(Number.isFinite)) return null;
    const toRad = value => value * Math.PI / 180;
    const earthMiles = 3958.8;
    const dLat = toRad(latB - latA);
    const dLng = toRad(lngB - lngA);
    const startLat = toRad(latA);
    const endLat = toRad(latB);
    const h = Math.sin(dLat / 2) ** 2 + Math.cos(startLat) * Math.cos(endLat) * Math.sin(dLng / 2) ** 2;
    const miles = earthMiles * 2 * Math.atan2(Math.sqrt(h), Math.sqrt(1 - h));
    return Number.isFinite(miles) ? miles : null;
  }

  function distanceLabelMiles(miles) {
    return Number.isFinite(miles) ? `${miles < 10 ? miles.toFixed(1) : Math.round(miles)} mi` : "";
  }

  // One pass over the same points collectCoordinates finds, in the same order, each kept or not by the same test as
  // pointWithinBounds, folded from the first kept point as before: the same bounds without copying every point into a
  // list and a filtered list, and a new [lng, lat] array per point for the test (138 ms of a 170 ms task when the flat
  // map is refreshed, mid profile, 2026-11-30, qa/tools/flat-reload.mjs).
  function geometryBounds(geometry, options = {}) {
    if (!geometry || geometry.type === "Point") return null;
    const within = options.withinBounds;
    // 0: every point; 1: points inside within; 2: none (within isn't a list, so pointWithinBounds kept none).
    const filter = within ? (Array.isArray(within) ? 1 : 2) : 0;
    // Corners that are lists are read once; otherwise they are read per point as before (so a malformed one throws
    // at the same point).
    const corners = filter === 1 && Array.isArray(within[0]) && Array.isArray(within[1]);
    const west = corners ? within[0][0] : 0, south = corners ? within[0][1] : 0;
    const east = corners ? within[1][0] : 0, north = corners ? within[1][1] : 0;
    let found = false;
    let minLng, maxLng, minLat, maxLat;
    const take = point => {
      const lng = point[0], lat = point[1];
      if (filter === 2) return;
      if (filter === 1 && !(Number.isFinite(lng) && Number.isFinite(lat) && (corners
        ? lng >= west && lng <= east && lat >= south && lat <= north
        : lng >= within[0][0] && lng <= within[1][0] && lat >= within[0][1] && lat <= within[1][1]))) return;
      if (!found) {
        found = true;
        minLng = maxLng = lng;
        minLat = maxLat = lat;
      }
      minLng = Math.min(minLng, lng);
      maxLng = Math.max(maxLng, lng);
      minLat = Math.min(minLat, lat);
      maxLat = Math.max(maxLat, lat);
    };
    const isPoint = value => typeof value[0] === "number" && typeof value[1] === "number";
    // A ring's points are taken in its own loop (not one call down per point).
    const visit = value => {
      if (!Array.isArray(value)) return;
      if (isPoint(value)) return take(value);
      for (let index = 0; index < value.length; index++) {
        const item = value[index];
        if (Array.isArray(item) && isPoint(item)) take(item);
        else visit(item);
      }
    };
    visit(geometry.coordinates);
    return found ? [[minLng, minLat], [maxLng, maxLat]] : null;
  }

  function geometryBoundsCenter(geometry) {
    if (!geometry) return null;
    if (geometry.type === "Point" && Array.isArray(geometry.coordinates)) return geometry.coordinates;
    const bounds = geometryBounds(geometry);
    return bounds ? [(bounds[0][0] + bounds[1][0]) / 2, (bounds[0][1] + bounds[1][1]) / 2] : null;
  }

  function geometryAverageCenter(geometry) {
    if (!geometry) return null;
    if (geometry.type === "Point" && Array.isArray(geometry.coordinates)) return geometry.coordinates;
    const coords = collectCoordinates(geometry.coordinates, []);
    if (!coords.length) return null;
    const lng = coords.reduce((sum, point) => sum + point[0], 0) / coords.length;
    const lat = coords.reduce((sum, point) => sum + point[1], 0) / coords.length;
    return [lng, lat];
  }

  function geometryBoundsArea(geometry) {
    const bounds = geometryBounds(geometry);
    if (!bounds) return 0;
    return Math.abs(bounds[1][0] - bounds[0][0]) * Math.abs(bounds[1][1] - bounds[0][1]);
  }

  function ringBounds(ring = []) {
    if (!ring?.length) return null;
    // One pass, no temporary arrays (the same result as min/max over the finite longitudes and latitudes).
    let minLng = Infinity, minLat = Infinity, maxLng = -Infinity, maxLat = -Infinity;
    for (let i = 0; i < ring.length; i++) {
      const point = ring[i];
      const lng = Number(point?.[0]);
      const lat = Number(point?.[1]);
      if (Number.isFinite(lng)) { if (lng < minLng) minLng = lng; if (lng > maxLng) maxLng = lng; }
      if (Number.isFinite(lat)) { if (lat < minLat) minLat = lat; if (lat > maxLat) maxLat = lat; }
    }
    if (minLng === Infinity || minLat === Infinity) return null;
    return [[minLng, minLat], [maxLng, maxLat]];
  }

  function ringCenter(ring = [], options = {}) {
    if (!ring?.length) return null;
    if (options.method === "bounds") {
      // options.centers (a WeakMap) keeps each ring's center for callers whose rings never change in place.
      const cached = options.centers?.get(ring);
      if (cached !== undefined) return cached && [cached[0], cached[1]];
      const bounds = ringBounds(ring);
      const center = bounds ? [(bounds[0][0] + bounds[1][0]) / 2, (bounds[0][1] + bounds[1][1]) / 2] : null;
      options.centers?.set(ring, center && [center[0], center[1]]);
      return center;
    }
    const coords = ring
      .map(point => [Number(point?.[0]), Number(point?.[1])])
      .filter(point => point.every(Number.isFinite));
    if (!coords.length) return null;
    const lng = coords.reduce((sum, point) => sum + point[0], 0) / coords.length;
    const lat = coords.reduce((sum, point) => sum + point[1], 0) / coords.length;
    return Number.isFinite(lng) && Number.isFinite(lat) ? [lng, lat] : null;
  }

  function ringKey(ring = [], options = {}) {
    const center = ringCenter(ring, options);
    return center ? `${center[0].toFixed(4)},${center[1].toFixed(4)},${ring.length}` : "";
  }

  function appendPolygonToGeometry(geometry, polygonCoordinates, options = {}) {
    if (!geometry || !polygonCoordinates?.length) return geometry;
    if (geometry.type === "Polygon") {
      return { type: "MultiPolygon", coordinates: [geometry.coordinates, polygonCoordinates] };
    }
    if (geometry.type === "MultiPolygon") {
      if (options.dedupe) {
        const key = ringKey(polygonCoordinates[0] || [], options);
        const exists = (geometry.coordinates || []).some(rings => ringKey(rings?.[0] || [], options) === key);
        if (exists) return geometry;
      }
      return { type: "MultiPolygon", coordinates: [...(geometry.coordinates || []), polygonCoordinates] };
    }
    return geometry;
  }

  function barrierBeachMatchesTerritory(site, center, sourceGeometry, options = {}) {
    if (!center || center[1] > 40.86) return false;
    const normalizeText = typeof options.normalizeText === "function"
      ? options.normalizeText
      : value => String(value || "").toLowerCase().replace(/[^a-z0-9]+/g, " ").replace(/\s+/g, " ").trim();
    const title = normalizeText(site?.title || "");
    if (!/canarsie|rockaway|merrick|massapequa|secatogue|unkechaug|shinnecock|montaukett/.test(title)) return false;
    const bounds = geometryBounds(sourceGeometry);
    if (!bounds) return false;
    return center[0] >= bounds[0][0] - 0.08 && center[0] <= bounds[1][0] + 0.08;
  }

  function pointInRing(point, ring = []) {
    const [x, y] = point || [];
    if (!Number.isFinite(x) || !Number.isFinite(y) || ring.length < 4) return false;
    let inside = false;
    for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
      const [xi, yi] = ring[i];
      const [xj, yj] = ring[j];
      const intersects = ((yi > y) !== (yj > y)) && (x < ((xj - xi) * (y - yi)) / ((yj - yi) || Number.EPSILON) + xi);
      if (intersects) inside = !inside;
    }
    return inside;
  }

  function pointInPolygonCoordinates(point, polygon = []) {
    if (!polygon.length || !pointInRing(point, polygon[0])) return false;
    return !polygon.slice(1).some(ring => pointInRing(point, ring));
  }

  function pointInGeometry(point, geometry) {
    if (!point || !geometry) return false;
    if (geometry.type === "Polygon") return pointInPolygonCoordinates(point, geometry.coordinates || []);
    if (geometry.type === "MultiPolygon") return (geometry.coordinates || []).some(polygon => pointInPolygonCoordinates(point, polygon));
    return false;
  }

  // Bucket edges by latitude without simplifying coordinates or polygon holes. The answers are pointInGeometry's own
  // (verify-event-land-index.js asks both, on the real shoreline). Asked tens of thousands of times when the event
  // cards look for their places at a wide view, so nothing is made anew for a question (2026-12-19: three Sets a
  // question and every edge of a 1/500 degree row were most of that search's time).
  function createPointInGeometryTester(geometry) {
    const polygons=geometry?.type==="MultiPolygon"?geometry.coordinates:geometry?.type==="Polygon"?[geometry.coordinates]:[];
    // An edge that neither rises nor falls is never crossed, nor one with a height that is no number.
    const each=visit=>{let id=0;for(let pi=0;pi<polygons.length;pi++)for(const ring of polygons[pi]){
      for(let i=0,j=ring.length-1;i<ring.length;j=i++){const y1=ring[j][1],y2=ring[i][1];if(y1!==y2&&Number.isFinite(y1)&&Number.isFinite(y2))visit(ring[j][0],y1,ring[i][0],y2,id);}
      id++;
    }};
    const ringPolygon=[],ringHole=[];
    polygons.forEach((polygon,pi)=>polygon.forEach((ring,ri)=>{ringPolygon.push(pi);ringHole.push(ri>0);}));
    let edges=0,rise=0,low=Infinity,high=-Infinity;
    each((x1,y1,x2,y2)=>{edges++;rise+=y1<y2?y2-y1:y1-y2;if(y1<low)low=y1;if(y2<low)low=y2;if(y1>high)high=y1;if(y2>high)high=y2;});
    if(!edges)return()=>false;
    // Thin rows for a detailed outline (a shoreline's edges are short, so each still falls in a row or two); 1/500 of a
    // degree for a plain one, whose long edges would otherwise be listed in thousands of rows. About three listings an edge.
    const per=Math.max(500,Math.min(8000,Math.round(2*edges/rise)||500)),base=Math.floor(low*per),rowCount=Math.floor(high*per)-base+1;
    // Each edge once, six numbers (x1, y1, x2, y2, its ring, and how far east it can be met), and each row's edges listed
    // one row after another: starts[row] to starts[row + 1].
    const data=new Float64Array(edges*6),starts=new Int32Array(rowCount+1);
    each((x1,y1,x2,y2)=>{for(let row=Math.floor((y1<y2?y1:y2)*per)-base,last=Math.floor((y1<y2?y2:y1)*per)-base;row<=last;row++)starts[row+1]++;});
    for(let row=0;row<rowCount;row++)starts[row+1]+=starts[row];
    const listed=new Int32Array(starts[rowCount]),next=starts.slice(0,rowCount);
    let edge=0;
    each((x1,y1,x2,y2,id)=>{
      const most=x1>x2?x1:x2;
      data[edge]=x1;data[edge+1]=y1;data[edge+2]=x2;data[edge+3]=y2;data[edge+4]=id;
      // A hair past the edge's own east end: the crossing is worked out in rounded steps and can land a few last places
      // beyond it. An edge with a point that is no number is never met, as before.
      data[edge+5]=most===most?most+Math.abs(most)*1e-9+1e-9:Infinity;
      for(let row=Math.floor((y1<y2?y1:y2)*per)-base,last=Math.floor((y1<y2?y2:y1)*per)-base;row<=last;row++)listed[next[row]++]=edge;
      edge+=6;
    });
    // A row is put in order the first time it is asked, from the east to the west: a point is then tested against the
    // edges east of it alone.
    const ordered=new Uint8Array(rowCount);
    function order(row){
      ordered[row]=1;
      for(let i=starts[row]+1,end=starts[row+1];i<end;i++){
        const moved=listed[i],reach=data[moved+5];let k=i-1;
        for(;k>=starts[row]&&data[listed[k]+5]<reach;k--)listed[k+1]=listed[k];
        listed[k+1]=moved;
      }
    }
    const odd=new Uint8Array(ringPolygon.length),met=[];
    return point=>{
      const [x,y]=point||[];if(!Number.isFinite(x)||!Number.isFinite(y))return false;
      const row=Math.floor(y*per)-base;if(!(row>=0&&row<rowCount))return false;
      if(!ordered[row])order(row);
      let count=0;
      for(let i=starts[row],end=starts[row+1];i<end;i++){
        const e=listed[i];if(!(data[e+5]>x))break;
        const y1=data[e+1],y2=data[e+3];
        if((y1>y)!==(y2>y)&&x<(data[e+2]-data[e])*(y-y1)/(y2-y1)+data[e])met[count++]=data[e+4];
      }
      if(!count)return false;
      // Inside a polygon's outline and in none of its holes: a ring crossed an odd number of times holds the point.
      for(let i=0;i<count;i++)odd[met[i]]^=1;
      let inside=false;
      for(let i=0;i<count&&!inside;i++){
        const id=met[i];if(!odd[id]||ringHole[id])continue;
        let holed=false;
        for(let k=0;k<count&&!holed;k++)holed=odd[met[k]]===1&&ringHole[met[k]]&&ringPolygon[met[k]]===ringPolygon[id];
        inside=!holed;
      }
      for(let i=0;i<count;i++)odd[met[i]]=0;
      return inside;
    };
  }

  // Geometry records are replaced on refresh; presentation-only changes reuse them.
  function cacheSiteDisplayGeometry(compute, getMask, usesBluePin) {
    const cache = new WeakMap();
    return site => {
      if (!site) return null;
      const key = [site.geojson, site.display_geojson, getMask(), site.title, site.slug, site.site_type, usesBluePin(site)];
      const cached = cache.get(site);
      if (cached && key.every((value, index) => value === cached.key[index])) return cached.geometry;
      const geometry = compute(site);
      cache.set(site, { key, geometry });
      return geometry;
    };
  }

  // Shape chunks (assets/data/map-geometry) store each ring as whole-number steps of 1e-6 degrees ("c6" in place of
  // "coordinates"), or of 1e-7 ("c7") for a shape with a 7-decimal point. At the server's brotli level they are about 40%
  // smaller than decimal GeoJSON, and exact: an integer over 1e6 or 1e7 rounds to the same number as the decimal it came
  // from, and the build checks that every chunk expands back to its shapes. A geometry whose points fit neither (more
  // decimals, or a third value) stays as it is.
  const COMPACT_SCALES = [["c6", 1e6], ["c7", 1e7]];
  const COMPACT_DEPTH = { LineString: 0, MultiPoint: 0, Polygon: 1, MultiLineString: 1, MultiPolygon: 2 };

  function compactRing(positions, scale) {
    const steps = new Array(positions.length * 2);
    let x = 0;
    let y = 0;
    for (let index = 0; index < positions.length; index++) {
      const position = positions[index];
      if (!Array.isArray(position) || position.length !== 2) return null;
      const nextX = Math.round(position[0] * scale);
      const nextY = Math.round(position[1] * scale);
      if (nextX / scale !== position[0] || nextY / scale !== position[1]) return null;
      steps[index * 2] = nextX - x;
      steps[index * 2 + 1] = nextY - y;
      x = nextX;
      y = nextY;
    }
    return steps;
  }

  function compactGeometry(geometry) {
    const depth = COMPACT_DEPTH[geometry?.type];
    if (depth === undefined || !Array.isArray(geometry.coordinates)) return geometry;
    for (const [name, scale] of COMPACT_SCALES) {
      let exact = true;
      const walk = (value, level) => {
        if (!exact || !Array.isArray(value)) {
          exact = false;
          return null;
        }
        if (level === 0) {
          const steps = compactRing(value, scale);
          if (!steps) exact = false;
          return steps;
        }
        return value.map(item => walk(item, level - 1));
      };
      const steps = walk(geometry.coordinates, depth);
      if (!exact) continue;
      const compact = {};
      for (const key of Object.keys(geometry)) {
        if (key === "coordinates") compact[name] = steps;
        else compact[key] = geometry[key];
      }
      return compact;
    }
    return geometry;
  }

  function expandRing(steps, scale) {
    const positions = new Array(steps.length / 2);
    let x = 0;
    let y = 0;
    for (let index = 0, point = 0; index < steps.length; index += 2, point++) {
      x += steps[index];
      y += steps[index + 1];
      positions[point] = [x / scale, y / scale];
    }
    return positions;
  }

  function expandGeometry(geometry) {
    const entry = geometry && COMPACT_SCALES.find(([name]) => Array.isArray(geometry[name]));
    if (!entry) return geometry;
    const depth = COMPACT_DEPTH[geometry.type];
    if (depth === undefined) return geometry;
    const [name, scale] = entry;
    const walk = (value, level) => (level === 0 ? expandRing(value, scale) : value.map(item => walk(item, level - 1)));
    const expanded = {};
    for (const key of Object.keys(geometry)) {
      if (key === name) expanded.coordinates = walk(geometry[name], depth);
      else expanded[key] = geometry[key];
    }
    return expanded;
  }

  // A shape chunk: { sites: [{ id, slug, geometry }], placeNameAreas: [GeoJSON features] }.
  function convertMapGeometryPayload(payload, convert) {
    if (!payload || typeof payload !== "object") return payload;
    const converted = { ...payload };
    if (Array.isArray(payload.sites)) {
      converted.sites = payload.sites.map(site => (site?.geometry ? { ...site, geometry: convert(site.geometry) } : site));
    }
    if (Array.isArray(payload.placeNameAreas)) {
      converted.placeNameAreas = payload.placeNameAreas.map(feature => (feature?.geometry ? { ...feature, geometry: convert(feature.geometry) } : feature));
    }
    return converted;
  }

  const compactMapGeometryPayload = payload => convertMapGeometryPayload(payload, compactGeometry);
  const expandMapGeometryPayload = payload => convertMapGeometryPayload(payload, expandGeometry);

  window.NLI_GEOMETRY_UTILS = {
    compactMapGeometryPayload,
    expandMapGeometryPayload,
    cacheSiteDisplayGeometry,
    createPointInGeometryTester,
    normalizeHex,
    collectCoordinates,
    pointWithinBounds,
    coordinateWithinBounds,
    milesBetweenPoints,
    distanceLabelMiles,
    geometryBounds,
    geometryBoundsCenter,
    geometryAverageCenter,
    geometryBoundsArea,
    ringBounds,
    ringCenter,
    ringKey,
    appendPolygonToGeometry,
    barrierBeachMatchesTerritory,
    pointInRing,
    pointInPolygonCoordinates,
    pointInGeometry
  };
}());
