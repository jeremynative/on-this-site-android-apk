// Wampum beads for a contributor's points (Jeremy, 2026-12-22: "instead of points they would get purple (3 points) and
// white (1 point) for various activities", "a series of hanging ... strands of beads that show their progress", "a quahog
// shell turned into a bead or into several beads"). For the website and the app page, loaded the first time a profile is
// shown or a bead is earned, or when the map has come to rest (it hides a bead there), from the template nli-wampum-runtime.
//
// 25 points hang on a strand, 20 strands (500 points) are woven into a belt. The number of points never goes down: a belt
// given for a gift stays on the profile, with every bead still telling what earned it. A belt's design comes from the
// person's own beads and copies no real belt.
(function (root, factory) {
  const api = factory(root);
  if (typeof module === "object" && module.exports) module.exports = api;
  if (root) root.NLI_WAMPUM = api;
})(typeof window !== "undefined" ? window : null, function (win) {
  "use strict";
  const STRAND = 25, BELT = 500, STRANDS = BELT / STRAND, ROWS = 7, PURPLE = 3;
  // A dollar given is a white bead; from 25 dollars, 3 dollars are a purple one (Jeremy, 2026-12-22).
  const GIVING = new Set(["support_gift", "print_order"]), ALL_WHITE_UNDER = 25;

  const escape = value => String(value ?? "").replace(/[&<>"']/g, character => `&#${character.charCodeAt(0)};`);
  const plural = (count, one, many = `${one}s`) => `${count} ${count === 1 ? one : many}`;

  // What was done, in words, for the note under the strands and the pop-up. `at` stands before a place's or a page's name.
  const DEEDS = {
    public_total: ["Took part in On This Site"],
    daily_open: ["Opened On This Site"],
    site_visit: ["Visited", "at"],
    site_checkin: ["Checked in", "at"],
    vocab_guess: ["Got a word right", "on"],
    approved_comment: ["Wrote a comment", "on"],
    helpful_vote: ["Someone found your comment helpful", "on"],
    suggested_site: ["Suggested a place", ":"],
    friend_invite: ["Invited a friend"],
    artwork_support: ["Bought a print"],
    monthly_supporter: ["Supported the project"],
    plant_find: ["Found a plant", ":"],
    map_story: ["Left a story", ":"],
    language_quiz: ["Finished a quiz", "on"],
    learning_path: ["Finished a learning path", ":"],
    oral_history: ["Listened to an oral history", ":"],
    suggestion_used: ["Suggested something that was used", ":"],
    friend_checkin: ["A friend you invited checked in"],
    three_things: ["Did three different things in a day"],
    found_bead: ["Found a bead hidden on the map"],
    support_gift: ["Gave to the project"],
    print_order: ["Bought a print", ":"]
  };

  // Titles the server writes when it has no place or page to name.
  const UNNAMED = /^(daily signed-in visit|approved comment|helpful comment vote|language word|visited site|monthly supporter|artwork support)$/i;

  function deed(event) {
    const [words, joint] = DEEDS[event.type] || ["Took part"], title = UNNAMED.test(event.title) ? "" : event.title;
    if (event.type === "site_visit") return title ? `Visited ${title}` : "Visited a place";
    if (!joint || !title) return words;
    return joint === ":" ? `${words}: ${title}` : `${words} ${joint} ${title}`;
  }

  function normal(record = {}) {
    return {
      type: String(record.event_type || record.type || ""),
      points: Math.max(0, Math.round(Number(record.points) || 0)),
      title: String(record.source_title || record.title || "").trim(),
      date: String(record.created_at || record.date || "")
    };
  }

  function coloursFor(event) {
    if (GIVING.has(event.type) && event.points < ALL_WHITE_UNDER) return Array(event.points).fill(1);
    return [...Array(Math.floor(event.points / PURPLE)).fill(PURPLE), ...Array(event.points % PURPLE).fill(1)];
  }

  function countWords(events) {
    const all = events.flatMap(coloursFor), purple = all.filter(value => value === PURPLE).length, white = all.length - purple;
    return [purple && plural(purple, "purple bead"), white && plural(white, "white bead")].filter(Boolean).join(" and ") || "no beads";
  }

  // Every bead in the order it was earned, on the belt and the strand it hangs on. `given`: points in belts given away.
  function arrange(records = [], given = 0) {
    const events = records.map(normal).filter(event => event.points > 0)
      .sort((a, b) => (Date.parse(a.date) || 0) - (Date.parse(b.date) || 0));
    let total = 0;
    const beads = events.flatMap((event, index) => coloursFor(event).map(value => ({ value, index, from: total, to: (total += value) })));
    const belts = Array.from({ length: Math.floor(total / BELT) }, (_, number) => ({
      number,
      given: (number + 1) * BELT <= given,
      beads: beads.filter(bead => Math.floor(bead.from / BELT) === number)
    }));
    const start = belts.length * BELT;
    const strands = Array.from({ length: STRANDS }, (_, number) => beads.filter(bead => bead.from >= start && Math.floor((bead.from - start) / STRAND) === number));
    return { events, belts, strands, earned: total, left: Math.max(0, total - given), hanging: total - start };
  }

  // A belt's design: as many white cells as it has white beads, laid out the same on both sides of the middle.
  function weave(beads) {
    const cols = Math.ceil(beads.length / ROWS), seed = beads.reduce((sum, bead, index) => (sum * 31 + bead.value * (index + 7)) % 9973, 17);
    const step = 5 + seed % 4, lean = 1 + seed % 3, middle = (cols - 1) / 2, cells = [];
    // The last column may have fewer than seven beads: they sit in its middle, so that the belt ends in a point.
    for (let x = 0; x < cols; x += 1) for (let i = 0, rows = Math.min(ROWS, beads.length - x * ROWS); i < rows; i += 1) {
      const y = i + Math.floor((ROWS - rows) / 2);
      const across = Math.abs(x - middle), down = Math.abs(y - 3), wave = Math.abs((across + step / 2) % step - step / 2);
      cells.push({ x, y, score: Math.abs(wave * 2 / lean + down - 3) + (down === 3 ? 2.5 : 0) + across / 500 });
    }
    const whites = beads.filter(bead => bead.value === 1), purples = beads.filter(bead => bead.value !== 1);
    const light = new Set([...cells].sort((a, b) => a.score - b.score).slice(0, whites.length));
    return { cols, cells: cells.map(cell => ({ ...cell, bead: light.has(cell) ? whites.shift() : purples.shift() })) };
  }

  const beadHtml = (value, turn, extra = "") => `<i class="wampum-bead ${value === PURPLE ? `p${(turn * 5) % 7}` : `w${(turn * 3) % 5}`}"${extra}></i>`;

  const shortDate = value => {
    const time = Date.parse(value);
    return Number.isFinite(time) ? new Date(time).toLocaleDateString("en-US", { month: "long", day: "numeric", year: "numeric" }) : "";
  };

  const noteHtml = event => `<strong>${escape(deed(event))}</strong><span>${escape([shortDate(event.date), countWords([event])].filter(Boolean).join(" · "))}</span>`;

  // What each loom on the page shows, by its number. A redrawn profile brings a new loom; the last few are enough.
  const looms = new Map();
  let loomNumber = 0;

  // Everything that hangs on a profile. `options.own`: it is the reader's own profile.
  function html(records = [], options = {}) {
    const state = arrange(records, Number(options.given) || 0), months = [];
    let last = "", longest = 12;
    const strands = state.strands.map(beads => {
      const groups = [];
      beads.forEach(bead => {
        const group = groups[groups.length - 1];
        if (group && group[0].index === bead.index) group.push(bead);
        else groups.push([bead]);
      });
      longest = Math.max(longest, beads.length);
      const time = beads.length ? Date.parse(state.events[beads[0].index].date) : NaN;
      const month = Number.isFinite(time) ? new Date(time).toLocaleDateString("en-US", { month: "short" }) : "";
      // Two names side by side would run together on a phone: the later month keeps its name.
      if (month && month !== last && months.length) months[months.length - 1] = "";
      months.push(month !== last ? month : "");
      last = month || last;
      return `<div class="wampum-strand${beads.length ? "" : " is-bare"}">${groups.reverse().map(group => {
        const event = state.events[group[0].index];
        return `<button type="button" class="wampum-deed" tabindex="-1" data-wampum-event="${group[0].index}" aria-label="${escape([deed(event), shortDate(event.date), countWords([event])].filter(Boolean).join(", "))}">${group.reverse().map(bead => beadHtml(bead.value, bead.to)).join("")}</button>`;
      }).join("")}</div>`;
    });
    const belts = state.belts.map(belt => {
      const { cols, cells } = weave(belt.beads), first = state.events[belt.beads[0].index], final = state.events[belt.beads[belt.beads.length - 1].index];
      const about = `${plural(belt.beads.length, "bead")}, ${shortDate(first.date)} to ${shortDate(final.date)}. ${belt.given ? "Given for a gift." : options.own ? "Yours to give." : ""}`.trim();
      return `<figure class="wampum-belt-figure${belt.given ? " is-given" : ""}"><div class="wampum-belt" style="--cols:${cols}" role="img" aria-label="A belt of ${escape(about)}">${cells.map(cell => beadHtml(cell.bead.value, cell.x * 3 + cell.y, ` style="grid-area:${cell.y + 1}/${cell.x + 1}" data-wampum-event="${cell.bead.index}"`)).join("")}</div><figcaption>${escape(about)}</figcaption></figure>`;
    }).reverse();
    const latest = state.strands.flat().pop();
    const note = latest ? noteHtml(state.events[latest.index])
      : `<strong>${state.earned ? "Ready for new beads" : "Your first bead goes here"}</strong><span>Check in at a place, find a plant, leave a story or finish a quiz.</span>`;
    const toGo = BELT - state.hanging;
    loomNumber += 1;
    looms.set(String(loomNumber), state.events);
    looms.delete(String(loomNumber - 8));
    return `<section class="wampum" data-wampum="${state.earned}" data-wampum-loom="${loomNumber}" style="--longest:${longest}">
      <div class="wampum-head"><h3>${options.own ? "Your beads" : "Beads"}</h3><p><b>${state.earned.toLocaleString("en-US")}</b> ${state.earned === 1 ? "point" : "points"}${state.left !== state.earned ? `, <b>${state.left.toLocaleString("en-US")}</b> to give` : ""}</p></div>
      <div class="wampum-loom" role="group" aria-label="${escape(`${options.own ? "Your" : "Their"} strands. Arrow keys move from bead to bead.`)}">${strands.join("")}</div>
      <div class="wampum-months" aria-hidden="true">${months.map(month => `<span>${month}</span>`).join("")}</div>
      <div class="wampum-note" data-wampum-note aria-live="polite">${note}</div>
      <p class="wampum-goal">${options.own ? `A purple bead is 3 points and a white bead is 1. ${plural(toGo, "more point")} ${toGo === 1 ? "fills" : "fill"} the loom and ${toGo === 1 ? "makes" : "make"} a belt.` : "A purple bead is 3 points and a white bead is 1."}</p>
      ${belts.length ? `<div class="wampum-belts"><h4>${belts.length === 1 ? "Belt" : "Belts"}</h4>${belts.join("")}</div>` : ""}
    </section>`;
  }

  // One set of listeners for every loom on the page, so that a profile can be drawn again at any time.
  let listening = false;
  function listen(doc) {
    if (listening || !doc) return;
    listening = true;
    const show = button => {
      const section = button.closest("[data-wampum]"), index = button.dataset.wampumEvent;
      const event = looms.get(section.dataset.wampumLoom)?.[Number(index)];
      if (!event) return;
      const belt = button.closest(".wampum-belt-figure");
      section.querySelectorAll(".is-lit").forEach(lit => { if (Boolean(lit.closest(".wampum-belt")) === Boolean(belt)) lit.classList.remove("is-lit"); });
      if (belt) {
        belt.querySelectorAll(`[data-wampum-event="${index}"]`).forEach(bead => bead.classList.add("is-lit"));
        belt.querySelector("figcaption").textContent = [deed(event), shortDate(event.date), countWords([event])].filter(Boolean).join(" · ");
      } else {
        section.querySelectorAll(`.wampum-deed[data-wampum-event="${index}"]`).forEach(deedButton => deedButton.classList.add("is-lit"));
        section.querySelector("[data-wampum-note]").innerHTML = noteHtml(event);
      }
    };
    // A bead is narrow under a finger: a press anywhere on a strand takes the nearest one.
    const nearest = event => {
      const direct = event.target.closest?.("[data-wampum-event]");
      if (direct) return direct;
      const strand = event.target.closest?.(".wampum-strand");
      return strand && [...strand.querySelectorAll(".wampum-deed")].map(button => {
        const box = button.getBoundingClientRect();
        return { button, far: Math.max(box.top - event.clientY, event.clientY - box.bottom, 0) };
      }).sort((a, b) => a.far - b.far)[0]?.button;
    };
    doc.addEventListener("pointerover", event => { const bead = event.pointerType === "touch" ? null : event.target.closest?.("[data-wampum] [data-wampum-event]"); if (bead) show(bead); });
    doc.addEventListener("click", event => { const bead = event.target.closest?.("[data-wampum]") && nearest(event); if (bead) show(bead); });
    doc.addEventListener("focusin", event => { if (event.target.matches?.(".wampum-deed")) show(event.target); });
    doc.addEventListener("keydown", event => {
      const move = { ArrowRight: 1, ArrowUp: 1, ArrowLeft: -1, ArrowDown: -1 }[event.key], button = event.target.closest?.(".wampum-deed");
      if (!move || !button) return;
      const all = [...button.closest(".wampum-loom").querySelectorAll(".wampum-deed")].sort((a, b) => a.dataset.wampumEvent - b.dataset.wampumEvent);
      const next = all[all.indexOf(button) + move];
      event.preventDefault();
      if (!next) return;
      button.tabIndex = -1;
      next.tabIndex = 0;
      next.focus();
    });
  }

  // The loom's latest bead can be reached with Tab, and the arrow keys go on from there.
  function settle(scope) {
    scope?.querySelectorAll?.(".wampum-loom").forEach(loom => {
      if (loom.querySelector('.wampum-deed[tabindex="0"]')) return;
      const all = [...loom.querySelectorAll(".wampum-deed")];
      const latest = all.sort((a, b) => b.dataset.wampumEvent - a.dataset.wampumEvent)[0];
      if (latest) latest.tabIndex = 0;
    });
  }

  // The pop-up: the beads come out of a quahog shell. It stays long enough to be seen and read (Jeremy, 2026-12-22: "more
  // noticable last longer"), waits while the pointer is on it or the page is out of sight, and a press puts it away. They wait
  // for each other.
  const waiting = [];
  let shown = null;
  function celebrate(records, options = {}) {
    const events = (Array.isArray(records) ? records : [records]).map(normal).filter(event => event.points > 0);
    if (!events.length || !win) return;
    waiting.push({ events, before: Number(options.before) });
    if (!shown) next();
  }

  // A small note with a bead, in the same line as the pop-ups.
  function tell(title, text) {
    waiting.push({ title, text });
    if (!shown) next();
  }

  function showPop(html, small, time) {
    const pop = win.document.createElement("button");
    pop.type = "button";
    pop.className = `wampum-pop${small ? " is-small" : ""}`;
    pop.innerHTML = `${html}<i class="wampum-pop-close" aria-hidden="true">×</i>`;
    pop.setAttribute("aria-live", "polite");
    pop.addEventListener("click", next);
    let timer = 0;
    const leaveIn = wait => { win.clearTimeout(timer); timer = win.setTimeout(() => { if (shown === pop) next(); }, wait); };
    pop.addEventListener("pointerenter", () => win.clearTimeout(timer));
    pop.addEventListener("pointerleave", () => leaveIn(3000));
    win.document.body.append(pop);
    shown = pop;
    leaveIn(time);
  }

  function next() {
    shown?.remove();
    shown = null;
    if (!waiting.length) return;
    if (win.document.hidden) {
      win.document.addEventListener("visibilitychange", () => { if (!shown) next(); }, { once: true });
      return;
    }
    const item = waiting.shift();
    if (item.title) return showPop(`<span class="wampum-pop-beads" aria-hidden="true">${beadHtml(PURPLE, 1)}</span><strong>${escape(item.title)}</strong><small>${escape(item.text)}</small>`, true, 9000);
    const points = item.events.reduce((sum, event) => sum + event.points, 0), beads = item.events.flatMap(coloursFor).sort((a, b) => b - a);
    const after = item.before + points, passed = size => Math.floor(after / size) > Math.floor(item.before / size);
    const goal = !Number.isFinite(item.before) ? "" : `${passed(BELT) ? " Your belt is finished." : passed(STRAND) ? " That fills a strand." : ""} You have ${after.toLocaleString("en-US")} ${after === 1 ? "point" : "points"}.`;
    showPop(`<span class="wampum-pop-shell" aria-hidden="true"></span><span class="wampum-pop-beads" aria-hidden="true">${beads.slice(0, 12).map((value, index) => beadHtml(value, index + points, ` style="--turn:${index}"`)).join("")}</span><strong>${escape(countWords(item.events))}</strong><small>${escape(item.events.length === 1 ? `${deed(item.events[0])}.` : `For ${item.events.length} things you did.`)}${goal}</small>`, false, beads.length < 4 ? 10000 : 13000);
  }

  // A purple bead hidden on the map (Jeremy, 2026-12-22: "a random purple bead hidden somewhere on the map for people to find
  // and click on", "a random 1-5 purple wampum bead reward"). It lies at one of these places, another one at each visit:
  // thousandths of a degree east of 74.1 W and north of 40.5 N, 2.6 km from one another, on land at least 450 m from the
  // sea, 200 m from any pond or creek and 400 m from any place's mark, and 1.2 km from every reservation and from every place whose page speaks of the
  // dead or of ceremony (worked out 2026-12-22; verify-wampum.js holds that they are on land).
  const SPOTS = "65,122 94,113 111,198 133,138 142,91 155,121 161,214 166,152 168,177 174,56 180,245 195,269 202,195 206,231 211,98 215,165 231,261 241,238 249,211 257,170 283,255 285,291 290,193 294,162 298,225 311,273 322,186 325,161 327,233 335,136 349,201 351,99 353,320 360,284 366,144 368,170 375,117 383,243 383,357 386,198 395,277 399,150 404,305 413,250 419,351 425,327 430,178 431,150 434,207 437,232 444,284 460,141 462,344 468,247 472,177 475,381 477,322 479,273 500,255 501,218 507,160 508,369 517,332 518,295 522,197 531,268 543,228 547,371 554,175 563,310 563,335 568,250 569,285 578,225 593,351 603,278 607,181 607,234 607,372 614,300 616,323 625,350 639,164 640,398 642,271 646,193 648,240 651,423 655,312 659,215 673,285 681,353 684,229 686,321 690,254 704,180 706,443 710,340 715,395 716,298 717,368 732,257 734,194 741,339 742,234 754,293 756,408 768,366 769,222 774,339 783,419 789,316 791,252 795,276 804,350 804,401 806,374 809,223 817,193 824,298 828,327 832,267 838,373 853,227 861,336 870,265 876,293 881,376 900,273 913,229 919,307 920,373 933,263 935,329 950,381 962,292 963,234 964,347 969,316 973,445 976,420 990,388 996,289 1003,241 1008,367 1012,339 1027,272 1030,429 1031,397 1032,461 1037,244 1038,299 1038,352 1047,324 1068,271 1070,349 1079,323 1084,390 1087,421 1090,453 1099,295 1102,358 1117,426 1120,384 1122,451 1125,260 1137,286 1137,310 1142,352 1154,449 1158,393 1170,334 1176,305 1181,411 1185,359 1198,436 1211,337 1224,404 1229,370 1231,279 1241,314 1243,346 1250,440 1266,402 1275,336 1289,461 1295,363 1295,390 1299,435 1323,374 1326,336 1328,454 1330,420 1337,303 1357,380 1357,432 1358,351 1386,406 1393,334 1401,456 1408,373 1429,470 1436,392 1447,338 1453,447 1457,366 1466,401 1468,473 1491,367 1495,447 1501,341 1514,391 1523,465 1527,364 1527,497 1545,400 1563,375 1589,526 1590,494 1595,368 1631,529 1640,557 1700,415 1703,445 1705,540 1708,587 1712,391 1728,613 1729,428 1729,473 1749,390 1749,449 1778,481 1785,436 1813,472 1829,430 1832,495 1835,648 1850,469 1863,519 1880,492 1897,450 1922,495 1942,542 1953,502 1954,465 1994,482 2027,500".split(" ");
  const spotAt = index => { const [x, y] = SPOTS[index].split(",").map(Number); return [(x - 74100) / 1000, (y + 40500) / 1000]; };

  // `page`: place(at, element, press) puts it on the map and answers with what takes it off, or nothing while there is no
  // map yet; profileId(); settle(activity) asks the server; found() remembers it for the first sign-in; account(register)
  // opens the page's form. Answers whether the bead lies on the map.
  function hide(page, random = Math.random) {
    const doc = win.document, index = Math.floor(random() * SPOTS.length), bead = doc.createElement("button");
    bead.type = "button";
    bead.className = "wampum-hidden";
    bead.setAttribute("aria-label", "A wampum bead");
    bead.innerHTML = beadHtml(PURPLE, index);
    let takeOff = null, asking = false;
    const kept = () => {
      win.removeEventListener("nli:bead-kept", kept);
      doc.querySelector(".wampum-found")?.remove();
      takeOff();
    };
    const press = async () => {
      if (asking) return;
      page.found();
      if (!page.profileId()) return invite(page, bead);
      asking = true;
      const answer = await page.settle({ found_bead: true });
      asking = false;
      if (!answer) return tell("Your bead is safe", "It could not be saved just now. It is added the next time you open the map.");
      if (!(answer.events || []).some(event => event.event_type === "found_bead")) tell("You found today's bead", "Another one is hidden tomorrow.");
    };
    bead.addEventListener("click", event => { event.preventDefault(); event.stopPropagation(); press(); });
    takeOff = page.place(spotAt(index), bead, press);
    if (takeOff) win.addEventListener("nli:bead-kept", kept);
    return Boolean(takeOff);
  }

  // Found by someone who isn't signed in.
  function invite(page, bead) {
    const doc = win.document;
    doc.querySelector(".wampum-found")?.remove();
    const card = doc.createElement("div");
    card.className = "wampum-pop wampum-found";
    card.setAttribute("role", "dialog");
    card.setAttribute("aria-label", "You found a wampum bead");
    card.innerHTML = `<span class="wampum-pop-shell" aria-hidden="true"></span><span class="wampum-pop-beads" aria-hidden="true">${beadHtml(PURPLE, 1)}</span><strong>You found a wampum bead</strong><small>Create a free account or log in, and one to five purple beads are yours. You collect more by learning, adding what you know and checking in at places.</small><span class="wampum-found-actions"><button type="button" data-account="register">Create an account</button><button type="button" data-account="login">Log in</button></span><button type="button" class="wampum-found-close" aria-label="Close">×</button>`;
    const close = () => { card.remove(); if (bead.isConnected) bead.focus({ preventScroll: true }); };
    card.addEventListener("click", event => {
      const chosen = event.target.closest("button");
      if (!chosen) return;
      if (!chosen.dataset.account) return close();
      card.remove();
      page.account(chosen.dataset.account === "register");
    });
    card.addEventListener("keydown", event => { if (event.key === "Escape") { event.stopPropagation(); close(); } });
    doc.body.append(card);
    card.querySelector("button").focus({ preventScroll: true });
  }

  if (win?.document) {
    listen(win.document);
    // Profiles are drawn by the pages; when one appears, its loom gets its place in the Tab order.
    new win.MutationObserver(() => settle(win.document)).observe(win.document.body, { childList: true, subtree: true });
  }

  return Object.freeze({ STRAND, BELT, STRANDS, GIVING, arrange, weave, html, celebrate, hide, spots: () => SPOTS.map((spot, index) => spotAt(index)), coloursFor: record => coloursFor(normal(record)), countWords: records => countWords(records.map(normal)), deed: record => deed(normal(record)), beadHtml });
});
