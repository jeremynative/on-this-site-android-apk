// How the people on the map look: one list for the flat icons and the 3D figures, by the slug of the person's
// article (Jeremy, 2026-12-26: "give each person a little bit of a customization over their bio icon ... if the article has a
// header image of what the person looks like, maybe it could pull inspiration from that ... if you're not confident or if it
// feels too stereotypical, then just leave them as they are").
//
// What somebody wears here is in a picture of them on their own page. The people of the 1600s who have none wear a plainer
// form of what Wyandanch, Mocomanto and Mandush wear in their paintings (his words: "a simplified variation ... less
// accessory, so they don't overwhelm or overshadow those bigger, more described native people"): long hair, a mantle over one
// shoulder, and at most a plain band or one feather. Whoever lived later and has no picture wears plain clothes of their
// time and work, and anybody without a line here a plain shirt and trousers: nobody stands there undressed (Jeremy, the
// same day: "make sure no one is truly naked ... some sort of vague clothing if they have none at all. depending on their
// time period"). A Native person or another person of color has one of six browns, always the same; whoever is not, the
// cream all of them had. Each biography says who someone is.
(function () {
  "use strict";
  const BROWNS = ["#8a5537", "#9d6641", "#744528", "#ab7349", "#93603c", "#814d30"], CREAM = "#f0dcc3", PALE = new Set(["william-wallace-tooker", "john-a-strong"]);
  const toneOf = slug => PALE.has(slug) ? CREAM : BROWNS[[...String(slug)].reduce((sum, letter) => (sum * 31 + letter.charCodeAt(0)) % 9973, 7) % BROWNS.length];

  // hair: [how it falls, its color]. hat, band, roach, feathers, glasses, lip (a mustache), ears. wears: [what, its color, and
  // what goes with it]. holds: what is in the hand.
  const BLACK = "#211c19", GREY = "#a9a49b", WHITE = "#ece7dc", SHIRT = "#f3eee2", NIGHT = "#33353d";
  const LOOKS = {
    "alice-bunn-martinez": { hair: ["back", "#5d5752"], wears: ["dress", "#8f9aa3", { apron: "#3b4654", checks: "#dfe4e6" }] },
    "anthony-beaman-chief-running-bull": { hair: ["short", BLACK], wears: ["jacket", "#dccfb4", { under: SHIRT, legs: "#2c2a2c" }] },
    "betty-lewis-cromwell-shinnecock": { hair: ["long", BLACK], band: ["#b23a2e", "#1f1b1a"], wears: ["dress", "#f1dcb6", { fringe: "#cf9a6e", beads: "#b8b4ae" }] },
    "charles-sumner-bunn": { hair: ["short", BLACK], lip: BLACK, wears: ["jacket", "#9aa0a0", { under: "#3d4147" }] },
    "chief-harry-wallace-of-the-unkechaug": { hair: ["back", BLACK], wears: ["jacket", "#27406b", { under: "#e9e4d8" }] },
    "eliza-fowler-beaman": { hair: ["sides", BLACK], hat: ["wide", "#26231f"], wears: ["dress", "#f2ecdf", { belt: "#d8cdb8" }] },
    "elizabeth-thunder-bird-haile-shinnecock": { hair: ["braids", BLACK], band: ["#f3efe4", "#2f6f9b"], ears: "#35a7a0", wears: ["dress", "#cda46d", { fringe: "#a87f4c" }] },
    "elliott-alphonso-kellis": { wears: ["jacket", "#d3a968", { under: "#efe5cd", fringe: "#8d6638" }] },
    "george-lewis-fowler": { hair: ["short", BLACK], wears: ["suit", "#2b2b30", { tie: "#4c4450" }] },
    "henry-bess-chief-thunder-bird": { wears: ["jacket", "#dfa53c", { under: "#dfa53c", beads: "#f7f3ea", legs: "#f0ebe0" }] },
    "jeremy-dennis": { holds: "camera", wears: ["jacket", "#4a6076", { under: "#4a6076", legs: "#34383f" }] },
    "john-a-strong": { glasses: "#2a2723", wears: ["suit", "#6d6355", { tie: "#5b3434" }] },
    "lois-princess-nowedonah-hunter": { hair: ["braids", BLACK], band: ["#f4f0e6", "#26211e"], feather: "#c33a2f", wears: ["dress", "#f6f2e7", { fringe: "#d9d0bb" }] },
    "mandush-17th-century-sachem-of-shinnecock": { hair: ["long", BLACK], roach: ["#b4562a", "#2a211b"], feathers: "#d79a3c", ears: "#f2ede2", wears: ["robe", "#c9a468", { stripe: "#a2342b", collar: "#e9e2d2" }] },
    "mary-emma-cuffee-bunn": { hair: ["soft", "#d9cbb0"], wears: ["dress", "#454a55", { shawl: "#8391a6" }] },
    "mary-rebecca-bunn-aunt-becky": { hair: ["soft", WHITE], wears: ["jacket", "#2c2a2c", { under: SHIRT, ribbon: "#2c2a2c", sleeves: SHIRT }] },
    "mocomanto-shinnecock-sachem-1640": { hair: ["long", BLACK], band: ["#4b4038", "#e9e0cc"], feathers: "#c08a55", ears: "#e8e4ee", wears: ["robe", "#3c4038", { collar: "#f1ebdc" }] },
    "nathan-jeffrey-cuffee": { hair: ["short", BLACK], lip: BLACK, wears: ["suit", "#3d4350", { bow: BLACK }] },
    "rev-paul-cuffee": { hair: ["braids", BLACK], wears: ["jacket", SHIRT, { under: SHIRT, legs: "#7d6a52", sash: "#c4502f" }] },
    "richard-ward-unkechaug-sachem": { hair: ["sides", "#cfcac0"], hat: ["bowler", "#2b2927"], wears: ["suit", "#55524d", {}] },
    "samson-occom": { hair: ["high", BLACK], wears: ["cloth", "#f1ece0", { over: "#2f4f8c", neck: "#4a5564" }] },
    "stephen-talkhouse-pharoah": { hair: ["long", BLACK], holds: "staff", wears: ["suit", "#3a3936", { bow: BLACK, vest: "#d9d3c6" }] },
    "sylvester-pharoah": { hair: ["short", "#4c4036"], wears: ["suit", "#3a3835", { vest: "#57524b", legs: "#8d877b" }] },
    "wickham-cuffee": { hair: ["tufts", WHITE], wears: ["suit", "#2f2d2e", { bow: SHIRT }] },
    "william-wallace-tooker": { hair: ["short", "#b9b5ad"], lip: "#dedad0", wears: ["suit", "#2f2e30", { tie: "#a7a39b" }] },
    "wyandanch": { hair: ["long", BLACK], roach: ["#c25a34", "#2a211b"], feathers: "#8a6f4d", ears: "#efe9dc", wears: ["robe", "#c7a878", { collar: "#a9a08c", disc: "#cfcbd4" }] }
  };

  // The people of the 1600s without a picture. Three of them are sunksquas.
  const SUNKSQUAS = ["quashawam", "sunksqua-weany-pametsechs", "wuchikittawbut"];
  // Deerskin, light or smoked dark: the first of these in turn that stands off the person's own skin, or at the size of the
  // map they would look bare. A seam runs along its edge.
  const HIDES = ["#d3b88c", "#4b4339", "#c4ad80", "#dccba8", "#5a5348"], apart = (a, b) => Math.hypot(...[1, 3, 5].map(i => parseInt(a.slice(i, i + 2), 16) - parseInt(b.slice(i, i + 2), 16)));
  [...SUNKSQUAS, "adam-achitteronose", "artor-shinnecock-whaler", "chief-mahue-mayhew-of-unkechaug", "cockenoe", "keeossechok-sachem-of-the-secatogue",
    "mangwobe-sachem-of-rockaway", "momoweta", "nasseconset-sachem-of-the-nissequogue", "ninigret-eastern-niantic-sachem", "papasaquin-montaukett-whaler", "paucamp",
    "penhawitz-sachem-of-the-canarsie", "poggatacut-sachem-of-the-manhassets-of-shelter-island", "pongumo-shinnecock-sachem", "sachem-aquash-of-the-montaukett",
    "sachem-tackapousha", "sachem-warawakmy-of-the-setauket", "sagamore-raseokan-ratiocanof-matinnicoke-matinecock", "sasarataicko-sassakataka", "tobacus-sachem-of-the-unkechaug",
    "wobetom", "worison-unkechaug-whaler", "wyancombone-montaukett-sachem"].forEach((slug, i) => {
    const woman = i < SUNKSQUAS.length, hide = [0, 1, 2, 3].map(more => HIDES[(i + more) % HIDES.length]).find(color => apart(color, toneOf(slug)) > 72), seam = parseInt(hide.slice(1, 3), 16) < 120 ? "#8f7f66" : "#8d6f49";
    LOOKS[slug] = { plain: true, hair: [woman ? "long" : ["long", "back", "high"][i % 3], slug === "paucamp" ? "#8d877e" : BLACK],
      wears: woman ? ["dress", hide, { hem: seam }] : ["robe", hide, { left: i % 2 === 1, hem: seam }] };
    if (i % 4 === 1) LOOKS[slug].band = [woman ? "#e6dfcf" : "#8c6a48"];
    if (i % 4 === 3) LOOKS[slug].quill = "#a98a62";
  });

  // Later people without a picture: plain clothes of their time and work, and nothing that would say more than is known.
  const shirt = (color, legs) => ["jacket", color, { under: color, legs }], coat = (color, legs, under = SHIRT) => ["jacket", color, { under, legs }];
  Object.entries({
    // The 1700s: ministers, teachers, a soldier of the Revolution, a whaler.
    "peter-john-cuffee": coat("#46413a", "#5d564b"), "david-fowler-montaukett": coat("#c0a26a", "#5a4b3a"),
    "jacob-fowler-montaukett": coat("#4d5d4c", "#8c8068"), "joshua-and-hannah-simmons": coat("#3c4f73", "#d2c8b0"), "jeremiah-pharoah-montaukett-whaler": coat("#2f4359", "#c0b190", "#b5524a"),
    // The 1900s until today.
    "charles-martinez": coat("#5f6f79", "#3d3c3c", "#e3dccb"), "theodore-blue-medicine-green": coat("#b59a63", "#3c3f47"),
    "donald-treadwell-lone-otter": shirt("#7a8a63", "#43403b"), "chief-robert-pharaoh": shirt("#3f7a68", "#3b4152"), "helen-sells-setalcott-history-and-stewardship": shirt("#a4708a", "#474552"),
    "kevin-sells-setalcott-family-history": shirt("#5779a3", "#4a4640")
  }).forEach(([slug, wears]) => { LOOKS[slug] = { plain: true, wears }; });
  LOOKS["princess-sun-tama-ann-harding-murdock"] = { plain: true, hair: ["back", BLACK], wears: ["dress", "#3f7480", { belt: "#e9e2d1" }] };
  const ANYBODY = { wears: shirt("#8d8877", "#4a4a4d") };

  // ---- The flat icon: the map's own figure, as it always was, with a little room over the head and beside it.
  // Everything that shows past the figure is drawn twice: first wide in the dark of the edge, then in its own color.
  const INK = "#2e2b20", WIDE = 100, TALL = 200;
  const BODY = "M50 77C32 77 23 88 23 104 23 124 26 136 31 146L35 180C36 187 39 190 45 190H55C61 190 64 187 65 180L69 146C74 136 77 124 77 104 77 88 68 77 50 77Z";
  const HEAD = [50, 47, 19];
  function shapes(slug, holds = true) {
    const look = LOOKS[slug] || ANYBODY, tone = toneOf(slug), [kind, color, more = {}] = look.wears || [], [falls, dark] = look.hair || [];
    const behind = [], body = [], front = [], face = [], over = [];
    const put = (list, d, fill, edge = true) => list.push({ d, fill, edge });
    const [x, y, r] = HEAD, disc = (cx, cy, rr) => `M${cx - rr} ${cy}a${rr} ${rr} 0 1 0 ${2 * rr} 0a${rr} ${rr} 0 1 0 ${-2 * rr} 0Z`;
    // Hair behind the head and the body.
    if (falls === "long") put(behind, "M28 46C28 24 38 22 50 22S72 24 72 46L78 88C79 96 70 97 66 92L50 80 34 92C30 97 21 96 22 88Z", dark);
    if (falls === "back" || falls === "high") put(behind, falls === "high" ? "M30 42C30 25 38 24 50 24S70 25 70 42L74 74C74 80 68 82 64 78L50 72 36 78C32 82 26 80 26 74Z" : "M29 44C28 25 39 22 50 22S72 25 71 44L68 58H32Z", dark);
    if (falls === "soft") put(behind, "M27 50C22 40 28 32 32 28 38 18 62 18 68 28 72 32 78 40 73 50 74 58 68 62 64 62H36C32 62 26 58 27 50Z", dark);
    if (falls === "short") put(behind, "M30 44C27 26 38 20 52 21 66 21 73 30 70 44Z", dark);
    if (falls === "sides") put(behind, "M28 44C24 52 26 62 34 64H66C74 62 76 52 72 44Z", dark);
    if (falls === "tufts") put(behind, "M34 31C26 28 20 35 22 42 16 47 18 55 24 57 25 64 33 66 38 62H62C67 66 75 64 76 57 82 55 84 47 78 42 80 35 74 28 66 31Z", dark);
    // The one who has a staff or a camera.
    if (look.holds === "staff") put(over, "M83 66H88V188H83Z", "#a77b48");
    // Clothes, inside the figure's edge.
    const cloth = (d, fill) => body.push({ d, fill, inside: true });
    if (kind) {
      cloth("M0 70H100V200H0Z", kind === "robe" ? tone : color);
      if (kind === "dress") {
        if (more.apron) { cloth("M36 100H64L68 172H32Z", more.apron); for (const at of [112, 126, 140, 154]) cloth(`M32 ${at}H68V${at + 3}H32Z`, more.checks); for (const at of [42, 51, 60]) cloth(`M${at} 100H${at + 3}V172H${at}Z`, more.checks); }
        if (more.belt) cloth("M20 122H80V128H20Z", more.belt);
        if (more.hem) cloth("M20 166H80V171H20Z", more.hem);
        if (more.shawl) cloth("M20 70H80V138L60 112 50 92 40 112 20 138Z", more.shawl);
        if (more.fringe) { for (let at = 25; at < 76; at += 7) cloth(`M${at} 160H${at + 3}V176H${at}Z`, more.fringe); cloth("M38 78 50 100 62 78 57 78 50 91 43 78Z", more.fringe); }
        if (more.beads) cloth("M34 76C36 104 64 104 66 76H60C59 95 41 95 40 76Z", more.beads);
        cloth("M43 70H57L50 86Z", tone);
      }
      if (kind === "suit" || kind === "jacket") {
        const shirt = kind === "suit" ? "#f3eee2" : more.under;
        if (more.legs) cloth("M20 144H80V200H20Z", more.legs);
        if (more.sash) { cloth("M20 139H80V147H20Z", more.sash); cloth("M59 143H66V172H59Z", more.sash); }
        cloth("M36 70H64L55 130 50 138 45 130Z", more.vest || shirt);
        if (kind === "suit") cloth("M39 70H61L50 104Z", shirt);
        if (more.sleeves) { cloth("M20 80H32V150H20Z", more.sleeves); cloth("M68 80H80V150H68Z", more.sleeves); }
        if (more.fringe) for (let at = 25; at < 76; at += 7) cloth(`M${at} 140H${at + 3}V154H${at}Z`, more.fringe);
        if (more.beads) cloth("M34 76C36 112 64 112 66 76H59C58 101 42 101 41 76Z", more.beads);
        if (more.tie) cloth("M47 80H53L56 112 50 120 44 112Z", more.tie);
        if (more.ribbon) { cloth("M50 80 38 76V90Z", more.ribbon); cloth("M50 80 62 76V90Z", more.ribbon); cloth("M47 82H53V114H47Z", more.ribbon); }
        if (more.bow) { if (more.bow === SHIRT) cloth("M50 85 32 71V99ZM50 85 68 71V99ZM43 76H57V94H43Z", INK); cloth("M50 85 35 75V95ZM50 85 65 75V95ZM46 80H54V90H46Z", more.bow); body.at(-1).bow = true; if (more.bow === SHIRT) body.at(-2).bow = true; }
        if (!more.legs) cloth("M49 138H51V200H49Z", INK);
      }
      if (kind === "robe") {
        cloth(more.left ? "M20 70 62 92 80 150V200H20Z" : "M80 70 38 92 20 150V200H80Z", color);
        if (more.hem) cloth(more.left ? "M24 71 62 91 81 150H76L58 95 20 76Z" : "M76 71 38 91 19 150H24L42 95 80 76Z", more.hem);
        if (more.stripe) cloth("M80 84 46 104 28 158 36 162 53 110 80 95Z", more.stripe);
        if (more.collar) cloth("M34 72C36 98 64 98 66 72H58C57 86 43 86 42 72Z", more.collar);
        if (more.disc) { cloth(disc(50, 98, 8), more.disc); cloth(disc(50, 116, 6), more.disc); }
      }
      if (kind === "cloth") {
        cloth("M20 70H37L34 122 80 134V200H20Z", more.over); cloth("M41 70H59L50 100Z", tone);
        cloth("M38 70H62V79H38Z", more.neck);
      }
    }
    // The face, and what lies over it.
    const within = (d, fill) => face.push({ d, fill, skull: true });
    if (falls === "long" || falls === "braids") within("M26 24H74V56H68C68 42 60 36 50 34 40 36 32 42 32 56H26Z", dark);
    if (falls === "back" || falls === "sides") within(falls === "back" ? "M26 22H74V46C66 36 58 34 50 34S34 36 26 46Z" : "M26 40H34V64H26ZM66 40H74V64H66Z", dark);
    if (falls === "high") within("M26 34 36 28H64L74 34V66H67C68 50 64 38 50 36 36 38 32 50 33 66H26Z", dark);
    if (falls === "soft") within("M26 22H74V52C70 42 64 38 56 38 46 40 36 38 30 52H26Z", dark);
    if (falls === "short") within("M26 22H74V46H69C67 38 58 38 46 35 38 36 33 40 31 46H26Z", dark);
    if (falls === "tufts") within("M26 38C33 38 35 46 34 66H26ZM74 38C67 38 65 46 66 66H74Z", dark);
    if (look.lip) within("M38 55C42 50 47 51 50 53 53 51 58 50 62 55 57 59 53 57 50 57 47 57 43 59 38 55Z", look.lip);
    if (look.band) { within(look.plain ? "M26 35H74V40H26Z" : "M26 33H74V42H26Z", look.band[0]); if (look.band[1]) for (let at = 31; at < 70; at += 9) within(`M${at} 34.500 ${at + 4.5} 41 ${at + 9} 34.500Z`.replace(/\.500/g, ".5"), look.band[1]); }
    if (look.glasses) front.push({ d: `${disc(41.5, 48, 6.5)}${disc(58.5, 48, 6.5)}M48 47H52`, line: look.glasses });
    if (falls === "braids") for (const side of [31, 69]) put(over, `M${side - 5} 58H${side + 5}V104C${side + 5} 112 ${side - 5} 112 ${side - 5} 104Z`, dark);
    if (falls === "braids") for (const side of [31, 69]) over.push({ d: `M${side - 5} 98H${side + 5}V103H${side - 5}Z`, fill: look.band ? look.band[0] : dark });
    if (look.ears) for (const side of [30, 70]) put(over, disc(side, 61, 3), look.ears);
    if (look.feather) put(behind, "M56 30C52 16 54 6 60 3 66 8 66 20 62 31Z", look.feather);
    if (look.feathers) { put(behind, "M34 34C22 30 10 32 5 38 10 46 24 46 35 42Z", look.feathers); put(behind, "M33 42C22 46 13 54 11 61 20 63 31 55 37 47Z", look.feathers); }
    if (look.quill) put(behind, "M35 41C26 45 19 53 17 61 25 61 34 54 39 46Z", look.quill);
    if (look.roach) { put(behind, "M41 36 32 15 38 18 38 7 44 13 47 2 51 11 56 3 58 13 65 8 63 18 69 16 59 36Z", look.roach[0]); put(behind, "M42 36 40 22 45 26 48 17 51 25 56 18 56 26 61 23 58 36Z", look.roach[1], false); }
    if (look.hat?.[0] === "wide") { put(over, "M33 33C33 18 67 18 67 33Z", look.hat[1]); put(over, "M17 34C30 27 70 27 83 34 72 41 28 41 17 34Z", look.hat[1]); }
    if (look.hat?.[0] === "bowler") { put(over, "M31 33C29 10 71 10 69 33Z", look.hat[1]); put(over, "M23 32C36 37 64 37 77 32 76 41 64 42 50 42S24 41 23 32Z", look.hat[1]); }
    if (holds && look.holds === "camera") { over.push({ d: "M31 78 38 102H42L35 76ZM69 78 62 102H58L65 76Z", fill: "#3a332b" }); put(over, "M31 101H41L44 95H56L59 101H69V125H31Z", "#4a4a4e"); over.push({ d: "M31 107H69V119H31Z", fill: "#2b2a2b" }, { d: disc(50, 113, 9.5), fill: "#d9d6cd" }, { d: disc(50, 113, 6.5), fill: "#26313f" }, { d: disc(47.5, 110.5, 2), fill: "#dfe9f2" }, { d: "M61 102H66V105H61Z", fill: "#f1e7c4" }); }
    return { tone, behind, body, face, front, over };
  }
  function svg(slug, holds = true) {
    const { tone, behind, body, face, front, over } = shapes(slug, holds), [x, y, r] = HEAD, head = `<circle cx="${x}" cy="${y}" r="${r}"`;
    const wide = list => list.filter(one => one.edge).map(one => `<path d="${one.d}"/>`).join(""), fill = list => list.map(one => `<path d="${one.d}" ${one.line ? `fill="none" stroke="${one.line}" stroke-width="3"` : `fill="${one.fill}"`}/>`).join("");
    const edge = (inner, thick = 10) => inner && `<g fill="${INK}" stroke="${INK}" stroke-width="${thick}" stroke-linejoin="round">${inner}</g>`;
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${WIDE} ${TALL}" width="${WIDE}" height="${TALL}"><defs><clipPath id="b"><path d="${BODY}"/></clipPath><clipPath id="h">${head}/></clipPath></defs>`
      + edge(wide(behind) + `<path d="${BODY}"/>${head}/>`) + fill(behind) + `<path d="${BODY}" fill="${tone}"/><g clip-path="url(#b)">${fill(body)}</g>`
      + `${head} fill="${tone}"/><g clip-path="url(#h)">${fill(face)}</g>` + fill(front) + over.map(one => (one.edge ? edge(`<path d="${one.d}"/>`, 7) : "") + fill([one])).join("") + "</svg>";
  }
  const icons = new Map();
  const icon = slug => { if (!icons.has(slug)) icons.set(slug, `data:image/svg+xml,${encodeURIComponent(svg(slug))}`); return icons.get(slug); };

  // Puts somebody's own look on their marker on the map, as a finished picture (a drawing would be drawn again as the map
  // moves). The marker has the plain figure until then, and keeps it where this file can't be had. On the website Jeremy's
  // camera goes to his eye when he takes a picture, so it is the marker's own and is left out of his figure there.
  const TALL_ON_MAP = 26, finished = new Map();
  function picture(slug, name) {
    if (!finished.has(name)) finished.set(name, (async () => {
      const drawn = new Image(), canvas = document.createElement("canvas");
      drawn.src = `data:image/svg+xml,${encodeURIComponent(svg(slug, name === slug))}`;
      await drawn.decode();
      // Sharp at the largest they are drawn, 1.65 times this, on a screen of three pixels to one.
      canvas.width = TALL_ON_MAP * 5 / 2; canvas.height = TALL_ON_MAP * 5;
      canvas.getContext("2d").drawImage(drawn, 0, 0, canvas.width, canvas.height);
      const ready = new Image();
      ready.src = canvas.toDataURL();
      await ready.decode();
      return ready.src;
    })());
    return finished.get(name);
  }
  async function dress(marker, slug) {
    const image = marker?.querySelector("img");
    if (!image) return;
    const shown = await picture(slug, marker.querySelector(".jeremy-bio-camera") ? `${slug} without a camera` : slug);
    for (const [name, value] of Object.entries({ height: `${TALL_ON_MAP}px`, "max-height": `${TALL_ON_MAP}px`, margin: "-2px auto 0" })) image.style.setProperty(name, value, "important");
    image.src = shown;
  }

  const kit = Object.freeze({ LOOKS, BROWNS, CREAM, toneOf, shapes, svg, icon, dress });
  if (typeof window !== "undefined") window.NLI_PEOPLE_LOOKS = kit;
  if (typeof module !== "undefined") module.exports = kit;
})();
