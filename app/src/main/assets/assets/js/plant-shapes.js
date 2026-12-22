// The native plants' shapes (assets/quest/pieces/plant-*.bin, made by scripts/quest/plants). A file holds the plant's stems
// once, each small shape (a leaf, a flower, a berry) once, and for every leaf, flower and berry where it stands, how it is
// turned, how large it is and how light. This puts them together into one shape for three.js. Used by the website's 3D
// window (object-models.js) and the headset map (quest-pieces.js). The app does the same in ArPlantShapes.java.
(function (root) {
  "use strict";
  if (root.NLI_PLANT_SHAPES) return;

  function build(THREE, raw, base, head) {
    const { points, triangles, reach: whole, stems, kinds } = head;
    const position = new Int16Array(points * 3), normal = new Int8Array(points * 3), place = new Uint16Array(points * 2), light = new Uint8Array(points * 3), index = new Uint16Array(triangles * 3);
    let at = 0, next = 0;
    if (stems) {
      position.set(new Int16Array(raw, base + stems.p, stems.points * 3));
      normal.set(new Int8Array(raw, base + stems.n, stems.points * 3));
      place.set(new Uint16Array(raw, base + stems.t, stems.points * 2));
      const bright = new Uint8Array(raw, base + stems.c, stems.points);
      for (let i = 0; i < stems.points; i++) light[i * 3] = light[i * 3 + 1] = light[i * 3 + 2] = bright[i];
      index.set(new Uint16Array(raw, base + stems.i, stems.triangles * 3));
      at = stems.points;
      next = stems.triangles * 3;
    }
    const where = new Int16Array(raw, base + head.where, head.set * 3), turn = new Int8Array(raw, base + head.turn, head.set * 4), size = new Uint8Array(raw, base + head.size, head.set);
    const bright = new Uint8Array(raw, base + head.light, head.set), kind = new Uint8Array(raw, base + head.kind, head.set);
    const small = kinds.map(one => ({
      ...one, p: new Int16Array(raw, base + one.p, one.points * 3), n: new Int8Array(raw, base + one.n, one.points * 3), t: new Uint16Array(raw, base + one.t, one.points * 2), i: new Uint16Array(raw, base + one.i, one.triangles * 3)
    }));
    for (let s = 0; s < head.set; s++) {
      const one = small[kind[s]], grown = size[s] / 255 * head.most * one.reach / whole, px = where[s * 3], py = where[s * 3 + 1], pz = where[s * 3 + 2];
      let x = turn[s * 4], y = turn[s * 4 + 1], z = turn[s * 4 + 2], w = turn[s * 4 + 3];
      const long = 1 / (Math.hypot(x, y, z, w) || 1);
      x *= long; y *= long; z *= long; w *= long;
      const a = 1 - 2 * (y * y + z * z), b = 2 * (x * y - z * w), c = 2 * (x * z + y * w), d = 2 * (x * y + z * w), e = 1 - 2 * (x * x + z * z), f = 2 * (y * z - x * w), g = 2 * (x * z - y * w), h = 2 * (y * z + x * w), k = 1 - 2 * (x * x + y * y);
      for (let i = 0; i < one.points; i++) {
        const j = i * 3, o = (at + i) * 3, ux = one.p[j] * grown, uy = one.p[j + 1] * grown, uz = one.p[j + 2] * grown, nx = one.n[j], ny = one.n[j + 1], nz = one.n[j + 2];
        position[o] = Math.round(Math.max(-32767, Math.min(32767, px + a * ux + b * uy + c * uz)));
        position[o + 1] = Math.round(Math.max(-32767, Math.min(32767, py + d * ux + e * uy + f * uz)));
        position[o + 2] = Math.round(Math.max(-32767, Math.min(32767, pz + g * ux + h * uy + k * uz)));
        normal[o] = Math.max(-127, Math.min(127, a * nx + b * ny + c * nz));
        normal[o + 1] = Math.max(-127, Math.min(127, d * nx + e * ny + f * nz));
        normal[o + 2] = Math.max(-127, Math.min(127, g * nx + h * ny + k * nz));
        light[o] = light[o + 1] = light[o + 2] = bright[s];
      }
      place.set(one.t, at * 2);
      for (let i = 0; i < one.i.length; i++) index[next + i] = one.i[i] + at;
      at += one.points;
      next += one.i.length;
    }
    const geometry = new THREE.BufferGeometry();
    geometry.setAttribute("position", new THREE.BufferAttribute(position, 3, true));
    geometry.setAttribute("normal", new THREE.BufferAttribute(normal, 3, true));
    geometry.setAttribute("uv", new THREE.BufferAttribute(place, 2, true));
    geometry.setAttribute("color", new THREE.BufferAttribute(light, 3, true));
    geometry.setIndex(new THREE.BufferAttribute(index, 1));
    return { name: undefined, geometry, at: head.at, reach: whole };
  }

  // Leaves and petals: light comes through them, and thin ones keep their shape in the sheet's small copies, seen from afar.
  function material(THREE, map, more = {}) {
    const made = new THREE.MeshLambertMaterial({ map, side: THREE.DoubleSide, alphaTest: 0.5, vertexColors: true, ...more });
    // A leaf's soft edge covers part of a pixel; the pixel itself stays solid, or the page would shine through it.
    if (more.alphaToCoverage) Object.assign(made, { blending: THREE.CustomBlending, blendSrc: THREE.OneFactor, blendDst: THREE.ZeroFactor, blendSrcAlpha: THREE.OneFactor, blendDstAlpha: THREE.OneFactor });
    made.onBeforeCompile = shader => {
      shader.fragmentShader = shader.fragmentShader.replace("#include <map_fragment>", `#include <map_fragment>
        { vec2 sheet = vMapUv * vec2(textureSize(map, 0)), across = dFdx(sheet), down = dFdy(sheet);
          diffuseColor.a *= 1.0 + 0.4 * max(0.0, 0.5 * log2(max(dot(across, across), dot(down, down)))); }`)
        // Leaves and petals are thin: what falls on one side also lights the other, a little yellower, and none goes black.
        .replace("#include <lights_fragment_end>", `#include <lights_fragment_end>
        #if NUM_DIR_LIGHTS > 0
          { float facing = dot(normal, directionalLights[0].direction), petal = smoothstep(0.55, 0.9, min(diffuseColor.r, diffuseColor.g)), through = max(0.0, -facing) * (0.62 + 0.3 * petal) + (0.22 + 0.3 * petal) * (1.0 - abs(facing));
            reflectedLight.directDiffuse += through * directionalLights[0].color * BRDF_Lambert(diffuseColor.rgb * mix(vec3(1.03, 1.06, 0.82), vec3(1.0), petal));
            reflectedLight.indirectDiffuse = max(reflectedLight.indirectDiffuse, 0.56 * petal * diffuseColor.rgb); }
        #endif`);
    };
    made.customProgramCacheKey = () => "nli-plant";
    return made;
  }

  root.NLI_PLANT_SHAPES = { build, material };
})(typeof window === "undefined" ? globalThis : window);
