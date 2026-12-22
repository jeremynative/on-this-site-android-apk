/* Learn's hands-on part and its ways to take part (Jeremy, 2026-12-16: "implement improvements from the features we have
   been implementing especially the AR elements and 3d inspect objects"; "allyship with tribal communities and how people
   can learn and be active and have better relationships"). shared-learning-hub.js loads it, with its styles, the first
   time Learn opens. Where the words come from: research-workflow/learn-adults-3d-20261216/README.md. */
(function (root) {
  "use strict";
  const document = root.document;
  const esc = value => String(value ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const out = (href, text) => `<a href="${href}" target="_blank" rel="noopener">${text}</a>`;
  const article = (slug, text) => `<a href="?wiki=${slug}" data-learn-open="wiki:${slug}">${text}</a>`;
  const place = (slug, text) => `<a href="?site=${slug}" data-learn-open="site:${slug}">${text}</a>`;

  // ---- Things to turn in 3D (object-viewer.js). "set" is what its window opens with; the plant is one to see this month.
  const plants = ["eastern-white-pine", "eastern-white-pine", "eastern-white-pine", "shadbush", "wild-strawberry", "blueberry", "elderberry", "beach-plum", "wild-grape", "cranberry", "cranberry", "cranberry"];
  const ours = "Our own model";
  const museum = "Photograph: National Museum of the American Indian, Smithsonian Institution";
  const things = () => [
    { set: "model:wigwam", picture: "wigwam", title: "Step inside a wigwam", text: "The fire, the bed, the food and the words for them.", by: ours },
    { set: "17", picture: "object-17", title: "Stone tools from Montauk", text: "Twelve of them, made by striking and pressing off small flakes.", by: museum },
    { set: "3", picture: "object-3", title: "A pot brush from Shinnecock", text: "Made about 1940 from a single stick.", by: museum },
    { set: "model:shell-midden", picture: "shell-midden", title: "A shell midden, close up", text: "Quahogs, oysters, scallops and whelks, and what they can tell.", by: ours },
    { set: "model:point-fluted", picture: "point-fluted", title: "Six kinds of stone points", text: "From the end of the Ice Age to the 1600s.", by: ours },
    { set: "8", picture: "object-8", title: "Clay pots from Fort Corchaug", text: "Pieces of their rims, with the lines their makers pressed in.", by: "Photograph: National Museum of Natural History, Smithsonian Institution" },
    { set: "6", picture: "object-6", title: "A coin with a Thunderbird", text: "Turn it over to find what someone scratched into it at Sylvester Manor in the 1600s.", by: "From photographs of both its sides" },
    { set: `model:${plants[new Date().getMonth()]}`, picture: plants[new Date().getMonth()], title: "Native plants through the year", text: "Seventeen plants, in flower, in fruit, in fall color and in winter.", by: ours }
  ];
  // One thing to do with them for each choice of learner, in the hub's order.
  const tries = [
    { title: "Find the fire", minutes: 10, set: "model:wigwam", start: "Step inside", steps: ["Open the wigwam with a grown-up and go in.", "Find the fire, the bed and three things to eat.", "Where does the smoke go?", "Draw the room where you eat, and tell someone what is the same."] },
    { title: "Museum detective", minutes: 20, set: "17", start: "Open a stone tool", steps: ["Open a stone tool from Montauk and turn it all the way round.", "Where was it chipped? Which edge is sharp? What could it do?", "The museum photographed one side only. Find the side we had to guess, and the line that says so.", "Write a museum label: what is known, and what is a guess."] },
    { title: "Six points in time", minutes: 25, set: "model:point-fluted", start: "Open the points", steps: ["Turn the six kinds of stone points, from the oldest to the newest.", "List what changes: the size, the base, and how it was tied to a shaft.", "What stayed useful for thousands of years?", `Compare your list with ${article("projectile-points", "Projectile Points")} and its sources. If you ever find a real point, leave it where it lies: the spot is part of what it can tell.`] },
    { title: "Who keeps it now?", minutes: 40, set: "15", start: "Open the mica tablet", steps: ["Open three objects: the pot brush from Shinnecock, the stone tools from Montauk and the mica tablet from Brookhaven.", "For each, write down who made it, where it was found, who keeps it now, and what its label says is not known.", "Find out what a federal law of 1990, NAGPRA, lets Native Nations ask museums to return.", "Who should decide where each one is kept? Support your answer with a detail about the object."] },
    { title: "Ten minutes with one object", minutes: 10, set: "3", start: "Open the pot brush", steps: ["Choose one object and turn it slowly. What did its maker have to know?", "Read which museum keeps it. How far is that from where it was made?", "Open the page of the place it comes from. Who lives there today?", "Tell one person what you found, and where you read it."] }
  ];
  function thingsHtml(level, grade) {
    const t = tries[level], app = root.AndroidApp || document.getElementById("mobile-ar-open");
    return `<p class="learn-eyebrow">PICK IT UP</p><h3 tabindex="-1">Turn it in 3D</h3><p>Press a picture, then drag to turn it. No app or headset needed.</p>
      <div class="learn-thing-grid">${things().map(x => `<button type="button" class="learn-thing" data-turn-object="${x.set}"><img src="assets/models/${x.picture}.webp" alt="" width="180" height="180" loading="lazy" decoding="async"><b>${x.title}</b><span>${x.text}</span><small>${x.by}</small></button>`).join("")}</div>
      <button type="button" class="learn-all-things" data-turn-object="">See all 46 museum objects</button>
      <p class="learn-small">Our own models follow the sources named beside them. Most museum objects were photographed from one side, so their backs are our estimate. Each one says which it is.</p>
      <article class="learn-activity learn-try"><p class="learn-activity-meta">TRY THIS · ${grade} · about ${t.minutes} minutes</p><h4>${t.title}</h4><ol>${t.steps.map(s => `<li>${s}</li>`).join("")}</ol><button type="button" class="learn-start" data-turn-object="${t.set}">${t.start}<span aria-hidden="true">↗</span></button></article>
      <h3>Stories around you</h3>
      <div class="learn-way-grid">
        <article class="learn-way"><h4>On your phone, where you stand</h4><p>The free app sets a place’s stories in the air around you: its name, its people and their words. It works at home too, and begins with the land you are on.</p><p>On Android phones that can measure a room, you can also set a life-size wigwam in front of you and walk in. Outdoors, native plants grow in their season.</p>${app && !document.getElementById("mobile-ar-open")?.hidden ? '<button type="button" data-learn-ar>Open AR</button>' : '<button type="button" data-learn-app>Get the app</button>'}</article>
        <article class="learn-way"><h4>The map in 3D</h4><p>Hills and shores, with people from Long Island’s history and its animals on the move.</p>${document.getElementById("mobile-ar-open") ? "<p>Close Learn and press 3D on the map.</p>" : '<a href="?map=3d">Open the 3D map</a>'}</article>
        <article class="learn-way"><h4>In a headset</h4><p>The whole island stands in your room. Walk beside the people on it, pick up museum objects at their real size, and watch how the land was lost, place by place.</p><p>Open nativelongisland.com/quest in the browser of a Quest 3.</p>${out("https://nativelongisland.com/quest", "See it here first")}</article>
      </div>`;
  }

  // ---- Ways to take part
  // The Montaukett bill, in Take part and in the answer for Montaukett land. Change it when the next bill moves.
  const SENATE = "https://www.nysenate.gov/legislation/bills/2025/A10129", GOVERNOR = "https://www.governor.ny.gov/content/governor-contact-form";
  const BILL = `The Montauketts have long asked New York State to restore its recognition of them. The Legislature passed a bill to do so in 2026, and the Governor vetoed it on December 18: the eighth veto since 2013. ${out(SENATE, "Read the bill")}, and tell ${out(GOVERNOR, "the Governor")}, your state senator and your Assembly member what you think.`;
  const steps = [
    { title: "Learn whose homeland you live on", html: `<p>Look up your address, or your school, library or workplace, and open the homeland around it. Learn the Nation’s own name, who leads it today and what it is asking for. A Nation’s own website comes first, such as ${out("https://www.shinnecock-nsn.gov/", "the Shinnecock Nation’s")}.</p>` },
    { title: "Come when everyone is invited", html: `<p>${out("https://www.shinnecock-nsn.gov/annual-powwow", "The Shinnecock Powwow")} is open to the public every Labor Day weekend. ${out("https://www.mashouse.studio/contact/", "Ma’s House")}, a Native-led art space at Shinnecock, is open Thursdays and Sundays, 10 AM to 5 PM. The <a href="?page=events" data-learn-open="page:events">calendar</a> lists exhibitions, talks and gatherings.</p>` },
    { title: "Buy, give and pay", html: `<p>Buy from Native artists and businesses. Give to work that Native people lead, for instance ${out("https://www.niamucklandtrust.com/donate", "Niamuck Land Trust")}, an Indigenous women-led trust that buys and protects ancestral land, ${out("https://www.shinnecockkelpfarmers.com/donate", "Shinnecock Kelp Farmers")}, who grow kelp to draw carbon and nitrogen out of Shinnecock Bay, or ${out("https://www.mashouse.studio/", "Ma’s House")}.</p><p>Some people give every year to the people whose land they live on. In California, ${out("https://sogoreate-landtrust.org/shuumi-land-tax-faqs/", "the Shuumi Land Tax")} is a voluntary yearly contribution of this kind.</p>` },
    { title: "Speak up for what Nations ask", html: `<p>${BILL}</p><p>When your town, school or library plans something about Native history or land, ask whether the Nation concerned was asked first.</p>` },
    { title: "Keep going", html: "<p>A relationship takes years. Choose one thing for each season, write it down, and look back at what you did. If you got something wrong, say so and carry on.</p>" }
  ];
  const manners = [
    "The Shinnecock and Unkechaug reservations are people’s homes, not parks. Come for public events and open hours, and stay out of the streets where people live.",
    "Ask before you photograph anyone. Never touch a dancer’s regalia. At a powwow, put the camera away when the announcer says so.",
    "Read first, then ask. Nobody owes a stranger a history lesson.",
    "When you ask an elder, an artist or a scholar for their time, offer to pay. If the answer is no, that is the answer.",
    "Start with what people already ask for, not with a project of your own."
  ];
  const plan = [
    ["homeland", "Learn whose homeland I live on, and who leads that Nation today"],
    ["today", "Read about a Native community living on Long Island now"],
    ["come", "Go to one public event this season"],
    ["buy", "Buy something from a Native artist or business"],
    ["give", "Give to one Native-led group, once or every year"],
    ["speak", "Write or speak up once for something a Nation is asking for"]
  ];
  const KEY = "nli-learn-plan";
  function kept() {
    try { const saved = JSON.parse(root.localStorage.getItem(KEY)); return { done: Array.isArray(saved?.done) ? saved.done.map(String) : [], next: String(saved?.next || "").slice(0, 300) }; } catch { return { done: [], next: "" }; }
  }
  function partHtml(withWhere) {
    const mine = kept();
    return `<p class="learn-eyebrow">FROM LEARNING TO RELATIONSHIP</p><h3 tabindex="-1">Ways to take part</h3><p>Shinnecock, Unkechaug, Montaukett, Matinecock, Setalcott and other Native people live on Long Island today. Knowing that history is a beginning. Here is what can follow.</p>
      <ol class="learn-steps">${steps.map((s, i) => `<li><h4>${s.title}</h4>${s.html}${i === 0 && withWhere ? whereHtml() : ""}</li>`).join("")}</ol>
      <div class="learn-way-grid"><section class="learn-way"><h4>Before you visit or ask</h4><ul>${manners.map(m => `<li>${m}</li>`).join("")}</ul><p>More: ${article("visiting-indigenous-led-spaces-respectfully", "visiting")}, ${article("supporting-indigenous-led-work", "supporting")}.</p></section>
      <section class="learn-way learn-plan"><h4>My plan</h4>${plan.map(([key, text]) => `<label><input type="checkbox" data-learn-plan="${key}"${mine.done.includes(key) ? " checked" : ""}><span>${text}</span></label>`).join("")}<label class="learn-next">What I’ll do next, and when<input type="text" maxlength="300" data-learn-next value="${esc(mine.next)}"></label><button type="button" data-learn-copy>Copy my plan</button><p class="learn-small" role="status" data-learn-plan-note>Kept on this device only.</p></section></div>
      <details class="learn-more-places"><summary>More places to learn</summary><ul>
        <li>${out("https://nativegov.org/resources/beyond-land-acknowledgment-a-guide/", "Beyond Land Acknowledgment")}, Native Governance Center: how to move from words to a plan. Several of the steps above follow it.</li>
        <li>${out("https://native-land.ca/resources/teachers-guide/", "Teacher’s guide")}, Native Land Digital: for using its map of homelands around the world, which it calls a starting point and not an official source.</li>
        <li>${out("https://upstanderproject.org/", "Upstander Project")}: documentary films on Native New England and beyond, with learning guides.</li>
        <li>${out("https://www.ualberta.ca/en/admissions-programs/online-courses/indigenous-canada/index.html", "Indigenous Canada")}, University of Alberta: an online course of twelve weeks.</li>
        <li>On this map: ${article("further-learning-indigenous-long-island", "books, museums and archives for Long Island")}.</li></ul></details>`;
  }

  // ---- Whose homeland is it? (Jeremy, 2026-12-17: "a search box that lets users put their address or institution on long
  // island and lets them learn the ancestral history and how they can help tribal communities or descendants associated
  // with that area ... and these could also mention the nearby events"). The page hands over options.where: search (the
  // map search box's own lookup, OpenStreetMap's Photon), landAt (the homeland drawn around a point, as "You are on")
  // and events (its current and coming events). Nothing typed is saved; the last answer stays while the page is open.
  const CLASSES = `${out("https://www.stonybrook.edu/languages-cultural-studies/programs/long-island-algonquian.html", "Stony Brook University’s Algonquian Language Revitalization classes")} are open to the public: anyone can enroll and relearn Unkechaug, Shinnecock and Mohegan alongside members of the Nations.`;
  const helps = {
    "montaukett-ancestral-land": [BILL, `Visit the Montauk Indian Museum on the grounds of Second House in Montauk. Check its hours with the ${out("https://montaukhistoricalsociety.org/montauk-indian-museum/", "Montauk Historical Society")} before you go.`],
    "shinnecock-ancestral-land": [`Come to ${out("https://www.shinnecock-nsn.gov/annual-powwow", "the Shinnecock Powwow")}, open to the public every Labor Day weekend.`, `Visit ${out("https://www.mashouse.studio/contact/", "Ma’s House")}, a Native-led art space at Shinnecock, open Thursdays and Sundays, 10 AM to 5 PM.`, `Give to ${out("https://www.niamucklandtrust.com/donate", "Niamuck Land Trust")}, an Indigenous women-led trust that buys and protects ancestral land, or to ${out("https://www.shinnecockkelpfarmers.com/donate", "Shinnecock Kelp Farmers")}, who grow kelp to draw carbon and nitrogen out of Shinnecock Bay.`],
    "unkechaug-ancestral-land": [`See the exhibit on Unkechaug Nation history in the visitor center at ${place("wertheim-national-wildlife-refuge", "Wertheim National Wildlife Refuge")} in Shirley (${out("https://www.fws.gov/refuge/wertheim", "its hours")}).`, `Learn Unkechaug words: ${CLASSES}`],
    "setauket-ancestral-land": [`Take a class: ${CLASSES}`]
  };
  let last = { query: "", answer: "" };
  function whereHtml() {
    return `<form class="learn-where" data-learn-where role="search" aria-label="Whose homeland is it?"><label><span>An address, school, library or workplace on Long Island</span><span class="learn-where-row"><input type="search" name="where" maxlength="160" value="${esc(last.query)}" placeholder="Southampton Library, or a street and town" enterkeyhint="search"><button type="submit">Look it up</button></span></label><p class="learn-small">Looked up through OpenStreetMap, as in the map’s search box. Nothing you type is saved.</p><div class="learn-where-answer" data-learn-where-answer aria-live="polite">${last.answer}</div></form>`;
  }
  const miles = (a, b) => { const r = Math.PI / 180, x = Math.sin((b[1] - a[1]) * r / 2) ** 2 + Math.cos(a[1] * r) * Math.cos(b[1] * r) * Math.sin((b[0] - a[0]) * r / 2) ** 2; return 7918 * Math.asin(Math.sqrt(x)); };
  function answerHtml(found, index, where) {
    const spot = found[index], land = where.landAt(spot.center), ways = land && helps[land.slug];
    const opening = String(land?.summary || "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim().split(/(?<=[.!?])\s+/).slice(0, 2).join(" ");
    const near = (where.events() || []).filter(e => Array.isArray(e.center)).map(e => ({ e, d: miles(spot.center, e.center) })).filter(x => x.d <= 25).sort((a, b) => a.d - b.d).slice(0, 3);
    const away = d => (d < 1 ? "under a mile away" : `${Math.round(d)} ${Math.round(d) === 1 ? "mile" : "miles"} away`);
    const said = land
      ? `<h4>${esc(land.title)}</h4>${opening ? `<p>${esc(opening)}</p>` : ""}<p>${place(esc(land.slug), `Read about ${esc(land.title)}`)}: its place names, its people today, and the deeds and moments near you.</p>${ways ? `<h5>Ways to help</h5><ul>${ways.map(w => `<li>${w}</li>`).join("")}</ul>` : `<p>Learn the Nation’s own name and what it is asking for, then choose one of the <button type="button" class="learn-link" data-learn-view="part">ways to take part</button>.</p>`}`
      : `<h4>Outside the homelands drawn on this map</h4><p>Begin with the words of the Nation whose land it is. ${out("https://native-land.ca/", "Native Land Digital")} is a starting point, not an official source.</p>`;
    return `<p class="learn-where-spot">${esc(spot.placeName || spot.name)}</p>${said}${near.length ? `<h5>Coming up nearby</h5><ul class="learn-where-events">${near.map(({ e, d }) => `<li><a href="?calendar=${esc(e.slug || e.id)}" data-learn-open="calendar:${esc(e.slug || e.id)}">${esc(e.title)}</a><span>${esc([root.NLI_CALENDAR_UTILS?.eventDateRange?.(e), e.venue || e.address_label, away(d)].filter(Boolean).join(" · "))}</span></li>`).join("")}</ul>` : ""}${found.length > 1 ? `<details class="learn-where-others"><summary>Not the right place?</summary>${found.map((f, i) => (i === index ? "" : `<button type="button" data-learn-where-pick="${i}">${esc(f.placeName || f.name)}</button>`)).join("")}</details>` : ""}`;
  }
  async function lookUp(form, where) {
    const box = form.querySelector("[data-learn-where-answer]"), query = form.elements.where.value.trim();
    if (!query) return;
    box.innerHTML = '<p class="learn-small">Looking…</p>';
    try { form.found = await where.search(query.replace(/\bstonybrook\b/gi, "stony brook")); }
    catch { box.innerHTML = "<p>The search can’t be reached just now. It needs an internet connection.</p>"; return; }
    box.innerHTML = form.found.length ? answerHtml(form.found, 0, where) : `<p>Nothing on Long Island matched “${esc(query)}”. Try a street with its town, or the name of a school or library.</p>`;
    last = { query, answer: box.innerHTML };
  }

  // ---- Additional reading (Jeremy, 2026-12-17: "'additional reading' sections for the books this project references ... for
  // each grade level ... mostly focus on Long Island focused books but also any others like history of the united states
  // books"). f: the learners it suits (0 K–2 … 4 adults); li: a Long Island book; c: cited on this map. Ages are the
  // publishers' (or the award lists'). Sources for every line: research-workflow/learn-adults-3d-20261216/README.md.
  const OTS = "https://www.amazon.com/This-Site-Native-Long-Island/dp/B0CG83BZ2M", SCAA = "Suffolk County Archaeological Association";
  const books = [
    { t: "On This Site: Native Long Island", a: "Jeremy Dennis (Shinnecock)", p: "Edition 2", f: "01234", li: 1, c: 1, d: "Photographs of the places on this map, with their stories.", get: [OTS, "Get the book"] },
    { t: "Shinnecock Indian Nation", a: "Beverly Jensen (Shinnecock)", p: "Arcadia Publishing, Images of America, 2015", f: "234", li: 1, c: 1, d: "The Shinnecock Nation's history in old photographs, with their captions.", on: ["site", "shinnecock-ancestral-land", "Shinnecock Ancestral Land"] },
    { t: "Good Neighbors: A Shinnecock History From a Shinnecock Perspective", a: "Shane Weeks (Shinnecock)", p: "2022", f: "34", li: 1, d: "The Shinnecock story told by a Shinnecock writer.", get: ["https://www.blurb.com/b/11086916-good-neighbors-a-shinnecock-history-from-a-shinne", "Get the book"] },
    { t: "“We Are Still Here!” The Algonquian Peoples of Long Island Today", a: "John A. Strong", p: "Empire State Books, 1998", f: "34", li: 1, c: 1, d: "Long Island's Native communities in the twentieth century, with interviews with their leaders." },
    { t: "The Shinnecock Indians", a: "Princess Nowedonah aka Lois Hunter (Shinnecock)", p: "Buys Bros., 1950", f: "4", li: 1, c: 1, d: "A Shinnecock woman's history of her Nation.", on: ["wiki", "lois-princess-nowedonah-hunter", "Her page"] },
    { t: "The Collected Writings of Samson Occom, Mohegan", a: "Joanna Brooks, editor", p: "Oxford University Press, 2006", f: "4", li: 1, c: 1, d: "Samson Occom taught at Montauk from 1749 to 1761. His letters, sermons and life story, in his own words.", on: ["wiki", "samson-occom", "His page"] },
    { t: "The Algonquian Peoples of Long Island from Earliest Times to 1700", a: "John A. Strong", p: "Empire State Books, 1997", f: "4", li: 1, c: 1, d: "From the first people on Long Island to the land sales of the 1600s." },
    { t: "The Montaukett Indians of Eastern Long Island", a: "John A. Strong", p: "Syracuse University Press, 2001", f: "4", li: 1, c: 1, d: "The history of the Montaukett Nation.", on: ["site", "montaukett-ancestral-land", "Montaukett Ancestral Land"] },
    { t: "The Unkechaug Indians of Eastern Long Island: A History", a: "John A. Strong", p: "University of Oklahoma Press, 2011", f: "4", li: 1, c: 1, d: "The history of the Unkechaug Nation.", on: ["site", "unkechaug-ancestral-land", "Unkechaug Ancestral Land"] },
    { t: "America's Early Whalemen: Indian Shore Whalers on Long Island, 1650–1750", a: "John A. Strong", p: "University of Arizona Press, 2018", f: "4", li: 1, c: 1, d: "Native whalemen who rowed out from the beaches, and the contracts they signed.", on: ["site", "whaling", "Whaling"] },
    { t: "The Shinnecock Indians: A Culture History", a: "Gaynell Stone, editor", p: SCAA + ", 1983", f: "4", li: 1, c: 1, d: "Papers and records on Shinnecock life and history in one volume." },
    { t: "The History and Archaeology of the Montauk", a: "Gaynell Stone, editor", p: SCAA + ", 1993", f: "4", li: 1, c: 1, d: "Papers and records on Montaukett history in one volume." },
    { t: "Languages and Lore of the Long Island Indians", a: "Gaynell Stone, editor", p: SCAA + ", 1980", f: "4", li: 1, c: 1, d: "Papers on Long Island's Native languages and stories.", on: ["wiki", "language", "Algonquian Languages of Long Island"] },
    { t: "The Indian Place-Names on Long Island and Islands Adjacent", a: "William Wallace Tooker", p: "G. P. Putnam's Sons, 1911", f: "4", li: 1, c: 1, d: "One scholar's readings of Long Island's Native place names and their “probable significations”.", get: ["https://archive.org/details/indianplacenames00tookiala", "Read it free"] },
    { t: "We Are Grateful: Otsaliheliga", a: "Traci Sorell (Cherokee); pictures by Frané Lessac", p: "Charlesbridge, 2018", f: "0", age: "Ages 3 to 7", d: "A Cherokee community says otsaliheliga, “we are grateful”, through a whole year.", get: ["https://www.charlesbridge.com/products/we-are-grateful-otsaliheliga", "Publisher"] },
    { t: "Keepunumuk: Weeâchumun's Thanksgiving Story", a: "Danielle Greendeer (Mashpee Wampanoag), Anthony Perry (Chickasaw) and Alexis Bunten (Unangan/Yup'ik); pictures by Garry Meeches Sr.", p: "Charlesbridge, 2022", f: "0", age: "Ages 3 to 7", d: "A Wampanoag grandmother tells how the corn asked her people to help the Pilgrims. With a recipe." },
    { t: "Berry Song", a: "Michaela Goade (Tlingit)", p: "Little, Brown, 2022", f: "0", age: "Ages 4 to 8", d: "A Tlingit grandmother and granddaughter gather berries as their ancestors did.", on: ["wiki", "blueberries", "Long Island's blueberries"] },
    { t: "We Are Still Here! Native American Truths Everyone Should Know", a: "Traci Sorell (Cherokee); pictures by Frané Lessac", p: "Charlesbridge, 2021", f: "1", age: "Ages 7 to 10", d: "Twelve Native students tell their class about history and today, from boarding schools to bringing languages back." },
    { t: "The People Shall Continue", a: "Simon J. Ortiz (Acoma Pueblo); pictures by Sharol Graves", p: "Lee & Low Books, first published 1977", f: "1", age: "Grades 4 to 8", d: "The history of North America from the Native side, from the beginning to now, told as one story.", get: ["https://www.leeandlow.com/books/the-people-shall-continue", "Publisher"] },
    { t: "1621: A New Look at Thanksgiving", a: "Catherine O'Neill Grace and Margaret M. Bruchac, with Plimoth Plantation", p: "National Geographic, 2001", f: "1", age: "Ages 8 to 12", d: "The harvest gathering of 1621 from the Wampanoag side as well as the English, with photographs of a reenactment." },
    { t: "Ancestor Approved: Intertribal Stories for Kids", a: "Cynthia Leitich Smith (Muscogee), editor", p: "Heartdrum, 2021", f: "1", age: "Ages 8 to 12", d: "Stories by Native writers, all set at one powwow." },
    { t: "Indian No More", a: "Charlene Willing McManis (Umpqua) with Traci Sorell (Cherokee)", p: "Tu Books, 2019", f: "1", age: "Ages 9 to 12", d: "A novel. In 1954 the United States stops recognizing Regina's tribe, and her family moves to Los Angeles.", on: ["site", "montaukett-ancestral-land", "The Montaukett story"] },
    { t: "An Indigenous Peoples' History of the United States for Young People", a: "Roxanne Dunbar-Ortiz; adapted by Jean Mendoza and Debbie Reese (Nambé Pueblo)", p: "Beacon Press, 2019", f: "23", age: "Ages 12 and up", d: "The history of the United States told from the side of the Native Nations." },
    { t: "Everything You Wanted to Know About Indians But Were Afraid to Ask (Young Readers Edition)", a: "Anton Treuer (Ojibwe)", p: "Levine Querido, 2021", f: "23", age: "Ages 12 to 18", d: "Plain answers to the questions people ask about Native people: words, history, culture, powwows." },
    { t: "An Indigenous Peoples' History of the United States", a: "Roxanne Dunbar-Ortiz", p: "Beacon Press, 2014", f: "4", d: "The book for adults that the young readers' edition comes from." },
    { t: "The Rediscovery of America: Native Peoples and the Unmaking of U.S. History", a: "Ned Blackhawk (Western Shoshone)", p: "Yale University Press, 2023", f: "4", d: "United States history with Native peoples at its center. National Book Award, 2023." },
    { t: "Wisdom Sits in Places: Landscape and Language Among the Western Apache", a: "Keith H. Basso", p: "University of New Mexico Press, 1996", f: "4", c: 1, d: "Why the names of places matter, learned from Western Apache people. The map's “Why Place Names Matter” quotes it." }
  ];
  const surname = a => a.split(/[(,;]| and | with /)[0].trim().split(" ").pop();
  const bookHtml = b => `<li class="learn-book"><cite>${b.t}</cite><span class="learn-book-by">${b.a}</span><span class="learn-book-by">${[b.p, b.age].filter(Boolean).join(" · ")}</span><p>${b.d}</p><p class="learn-book-links">${b.c ? '<span class="learn-book-cited">Cited on this map</span>' : ""}${b.on ? (b.on[0] === "site" ? place : article)(b.on[1], b.on[2]) : ""}${b.get ? out(b.get[0], b.get[1]) : ""}${out(`https://openlibrary.org/search?q=${encodeURIComponent(`${b.t.split(/[:(]/)[0].replace(/[“”]/g, "")} ${surname(b.a)}`)}`, "Find it in a library")}</p></li>`;
  function readingHtml(level, grade) {
    const mine = books.filter(b => b.f.includes(level)), list = li => mine.filter(b => !b.li === !li).map(bookHtml).join("");
    return `<p class="learn-eyebrow">READ MORE · ${grade}</p><h3 tabindex="-1">Additional reading</h3>
      <p>${level === 4 ? "The books this map draws on most, then histories of the whole country." : `Books for ${grade.replace("GRADES", "grades")}: first from Long Island, then from across the country.`} Ask for any of them at your library.</p>
      <h4>From Long Island</h4><ul class="learn-books">${list(1)}</ul><h4>Across the country</h4><ul class="learn-books">${list(0)}</ul>
      <p class="learn-small">More good books: ${out("https://americanindiansinchildrensliterature.blogspot.com/", "American Indians in Children's Literature")} (Debbie Reese and Jean Mendoza) and the ${out("https://ailanet.org/activities/american-indian-youth-literature-award/", "American Indian Youth Literature Awards")}. For adults, ${article("further-learning-indigenous-long-island", "Further learning")} in the Knowledgebase.</p>`;
  }

  // ---- An address for every view and section (Jeremy, 2026-12-17: "make each page and section in learn linkable in the
  // url so people can sahre that specific section"): ?page=learn&view=<view>&for=<learner>&section=<heading>. The address
  // follows every press, each heading has a button that copies its own, and an address opens there once.
  const FOR = ["k-2", "3-5", "6-8", "9-12", "adults"], VIEWS = ["library", "things", "activities", "reading", "part", "lab"];
  const HEADINGS = ".learn-workspace h3,.learn-activity > h4,.learn-steps h4,.learn-way > h4,.learn-more-places > summary,.learn-reading h4";
  const sectionName = text => String(text).toLowerCase().normalize("NFKD").replace(/[̀-ͯ’']/g, "").replace(/&/g, " and ").replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
  const viewOf = el => (el.closest("[data-learn-things]") ? "things" : el.closest("[data-learn-part]") ? "part" : el.closest("[data-learn-activities]") ? "activities" : el.closest("[data-learn-reading]") ? "reading" : el.closest("[data-learn-lab]") ? "lab" : "library");
  const LINK = '<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M10 14a5 5 0 0 0 7 0l3-3a5 5 0 0 0-7-7l-1 1m-2 5a5 5 0 0 0-7 0l-3 3a5 5 0 0 0 7 7l1-1" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>';
  let arrived = "";
  function learnAddress(hub, section, base = root.location.href) {
    const url = new URL(base);
    url.searchParams.set("page", "learn");
    url.searchParams.set("view", hub.querySelector(".learn-workspace").dataset.learnViewing);
    url.searchParams.set("for", FOR[root.NLILearningHub.getLevel()]);
    if (section) url.searchParams.set("section", section); else url.searchParams.delete("section");
    return url;
  }
  function remember(hub, section) {
    if (new URLSearchParams(root.location.search).get("page") !== "learn") return;
    const url = learnAddress(hub, section);
    if (url.href !== root.location.href) root.history.replaceState(root.history.state, "", url);
    arrived = root.location.search;
  }
  function linkable(hub) {
    hub.querySelectorAll(HEADINGS).forEach(h => {
      if (h.closest(".learn-where-answer") || h.querySelector("[data-learn-link]")) return;
      const name = sectionName(h.textContent);
      if (!name) return;
      h.dataset.learnSection = name;
      h.insertAdjacentHTML("beforeend", `<button type="button" class="learn-link-to" data-learn-link="${name}" aria-label="Copy a link to “${esc(h.textContent.trim())}”" title="Copy a link to this part">${LINK}</button>`);
    });
  }
  // A shared address: its learner, then its view, then its section, scrolled to and lit for a moment. The page may draw
  // Learn again as its data arrives: for 20 s, until the reader presses, scrolls or types, the section is found again.
  let until = 0;
  function arrive(hub) {
    const here = new URLSearchParams(root.location.search), again = root.location.search === arrived;
    if (here.get("page") !== "learn" || (again && Date.now() > until)) return;
    const level = FOR.indexOf(here.get("for")), view = here.get("view"), section = sectionName(here.get("section") || "");
    const find = () => section && hub.querySelector(`[data-learn-section="${section}"]`);
    let target = find();
    if (!again) {
      arrived = root.location.search;
      until = Date.now() + 20000;
      // A learner's press draws the activities and the reading list again: find the section after it.
      if (level >= 0 && level !== root.NLILearningHub.getLevel()) { hub.querySelector(`[data-learn-level="${level}"]`)?.click(); target = find(); }
      const shown = target ? viewOf(target) : VIEWS.includes(view) ? view : "";
      if (shown) hub.querySelector(`.learn-view-tabs [data-learn-view="${shown}"]`)?.click();
      if (shown === "lab" && target && !target.getClientRects().length) hub.querySelector('.learn-view-tabs [data-learn-view="library"]')?.click();
      remember(hub, target ? section : "");
    }
    if (!target) return;
    ["pointerdown", "keydown", "wheel", "touchstart"].forEach(type => hub.addEventListener(type, () => { until = 0; }, { once: true, passive: true }));
    target.closest("details")?.setAttribute("open", "");
    root.setTimeout(() => {
      target.scrollIntoView?.({ block: "start" });
      if (!target.hasAttribute("tabindex")) target.setAttribute("tabindex", "-1");
      target.focus({ preventScroll: true });
      target.classList.add("learn-arrived");
    }, 250);
  }

  // ---- Presses and the plan
  // The 3D window, loaded once for the whole page (shared-media-utils.js).
  const loadViewer = () => root.NLI_MEDIA_UTILS.loadObjectViewer();
  function wire(hub, options, redraw) {
    // Otherwise the app page opens a place or an article by the press of an element that names it.
    const open = (type, slug) => {
      // The page opens what it can (the desktop: places, articles, events; the app page: events) and says so.
      if (options.openItem?.({ type, slug })) return true;
      if (type === "page" || type === "calendar" || !document.getElementById("mobile-ar-open")) return false;
      const named = document.createElement("button");
      named.hidden = true;
      named.setAttribute(type === "wiki" ? "data-wiki-slug" : "data-slug", slug);
      hub.appendChild(named).click();
      named.remove();
      return true;
    };
    const save = () => {
      const now = { done: [...hub.querySelectorAll("[data-learn-plan]:checked")].map(box => box.dataset.learnPlan), next: hub.querySelector("[data-learn-next]").value.trim() };
      try { root.localStorage.setItem(KEY, JSON.stringify(now)); } catch {}
      return now;
    };
    hub.addEventListener("change", event => { if (event.target.matches("[data-learn-plan],[data-learn-next]")) save(); });
    hub.addEventListener("click", async event => {
      const link = event.target.closest("[data-learn-link]");
      if (!link) {
        if (!event.target.closest("[data-learn-view],[data-learn-level]")) return;
        linkable(hub); remember(hub);
        // On a phone the row of views scrolls sideways: bring the chosen one to the middle.
        const row = hub.querySelector(".learn-view-tabs"), tab = row?.querySelector('[aria-pressed="true"]');
        if (tab && row.scrollWidth > row.clientWidth) row.scrollTo?.({ left: tab.offsetLeft - (row.clientWidth - tab.offsetWidth) / 2, behavior: "smooth" });
        return;
      }
      event.preventDefault();
      const name = link.dataset.learnLink, href = learnAddress(hub, name, "https://nativelongisland.com/").href;
      remember(hub, name);
      try { await root.navigator.clipboard.writeText(href); link.dataset.learnSaid = "Link copied"; }
      catch {
        link.dataset.learnSaid = "Copy this link";
        if (!link.parentElement.nextElementSibling?.matches(".learn-link-copy")) link.parentElement.insertAdjacentHTML("afterend", `<input class="learn-link-copy" readonly aria-label="Link to this part" value="${esc(href)}">`);
        link.parentElement.nextElementSibling.select();
      }
      root.setTimeout(() => delete link.dataset.learnSaid, 2500);
    });
    linkable(hub);
    arrive(hub);
    hub.addEventListener("submit", event => {
      const form = event.target.closest("[data-learn-where]");
      if (!form || !options.where) return;
      event.preventDefault();
      void lookUp(form, options.where);
    });
    hub.addEventListener("click", async event => {
      const pick = event.target.closest("[data-learn-where-pick]"), form = pick?.closest("[data-learn-where]");
      if (form?.found) {
        const box = form.querySelector("[data-learn-where-answer]");
        box.innerHTML = answerHtml(form.found, Number(pick.dataset.learnWherePick), options.where);
        last = { query: form.elements.where.value.trim(), answer: box.innerHTML };
        return;
      }
      const pressed = event.target.closest("[data-learn-open],[data-turn-object],[data-learn-ar],[data-learn-app],[data-learn-copy]");
      if (!pressed) return;
      if (pressed.hasAttribute("data-learn-open")) {
        if (event.ctrlKey || event.metaKey || event.shiftKey) return;
        if (open(...pressed.dataset.learnOpen.split(":"))) event.preventDefault();
      } else if (pressed.hasAttribute("data-turn-object")) {
        event.stopPropagation();
        if (options.openObject) { options.openObject(pressed.dataset.turnObject); return; }
        pressed.setAttribute("aria-busy", "true");
        try { await (await loadViewer()).open({ set: pressed.dataset.turnObject, openPlace: ({ type, slug }) => open(type, slug) }); }
        catch { const note = hub.querySelector("[data-learn-things] .learn-small"); if (note) { note.textContent = "The 3D objects can’t be opened just now. They need an internet connection."; note.scrollIntoView?.({ block: "nearest" }); } }
        pressed.removeAttribute("aria-busy");
      } else if (pressed.hasAttribute("data-learn-ar")) document.getElementById("mobile-ar-open").click();
      else if (pressed.hasAttribute("data-learn-app")) {
        const chooser = document.querySelector(".app-store-link");
        if (chooser) chooser.click(); else root.open("https://apps.apple.com/us/app/on-this-site/id6809090479", "_blank", "noopener");
      } else {
        const now = save(), note = hub.querySelector("[data-learn-plan-note]");
        const text = ["My plan, from On This Site (nativelongisland.com/?page=learn)", ...plan.map(([key, words]) => `${now.done.includes(key) ? "[x]" : "[ ]"} ${words}`), now.next ? `Next: ${now.next}` : ""].filter(Boolean).join("\n");
        try { await root.navigator.clipboard.writeText(text); note.textContent = "Copied. Paste it into your notes or a message to yourself."; }
        catch { note.textContent = "It couldn’t be copied here. The plan is kept on this device."; }
      }
    });
  }
  root.NLILearningMore = { thingsHtml, readingHtml, books, partHtml, whereHtml, answerHtml, helps, sectionName, wire, sets: () => [...new Set([...things(), ...tries].map(x => x.set))], plants, tries: tries.length };
})(typeof window !== "undefined" ? window : globalThis);
