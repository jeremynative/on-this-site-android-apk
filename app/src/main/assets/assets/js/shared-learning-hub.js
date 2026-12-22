/* Shared, dependency-free Learn browser. Path facts and progress come from the host. */
(function (root) {
  "use strict";
  const esc = value => String(value ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const levels = [
    { label: "K–2", name: "Notice & wonder", task: "Choose a place with a grown-up. Look at its picture or map. Draw one thing you notice and tell someone one question you have.", question: "You see a name on the map that is new to you. What could you do first?", answers: ["Guess what it means", "Open the place and read or listen together", "Decide nobody lives there"], correct: 1, feedback: "Start with the place’s story. A grown-up can help you read it and find out more about the people connected to it." },
    { label: "3–5", name: "Explore & describe", task: "Choose two places on one path. Find something they share and something that makes each place different. Use a detail from each story.", question: "A map shows an old place name. What is the best way to learn its meaning?", answers: ["Check the linked story and its sources", "Use only how the word sounds", "Assume the map tells the whole story"], correct: 0, feedback: "Names invite questions. Read the linked story and check where the explanation comes from before drawing a conclusion." },
    { label: "6–8", name: "Compare & question", task: "Read two stops on a path. Compare their dates, sources, and perspectives. What do they help you understand together? What question remains?", question: "Two accounts describe the same place differently. What should you compare first?", answers: ["Which account is shortest", "Which one agrees with your first guess", "Who made each account, when, and why"], correct: 2, feedback: "Authorship, date, and purpose help you evaluate an account. Compare the evidence and notice whose perspectives are present or missing." },
    { label: "9–12", name: "Investigate & connect", task: "Build a claim using evidence from two path stops. Explain how the sources support it, identify a limitation, and connect the history to a question about the landscape today.", question: "A deed records a land transaction. Which approach makes the strongest investigation?", answers: ["Treat the deed as the only account needed", "Compare its terms with other records and Native perspectives", "Assume the document explains everyone’s intentions"], correct: 1, feedback: "Read the deed’s terms closely, then compare sources and perspectives. Distinguish what the evidence supports from what still needs investigation." },
    { label: "Adults", name: "Learn, then take part", task: "Read one stop about the past and one about a community living today. What connects them? Then choose one thing to do this month: go somewhere, buy something, give, or speak up.", question: "You want to be a better neighbor to a Native community near you. What is a good first step?", answers: ["Start a project for them", "Ask someone Native to explain the history", "Read what they already say and ask for"], correct: 2, feedback: "Nations and Native-led groups publish what they are working on and what would help. Start there, offer what you can, and take no for an answer." }
  ];
  const ADULTS = 4;
  const who = index => index === ADULTS ? "ADULTS" : `GRADES ${levels[index].label}`;
  // Selected connections, researched against NYSED's K–8 (2016) and 9–12 (2017) framework.
  const curriculum = [
    { theme:"Families, communities & belonging", focus:"K–2 builds understanding of identity, cultural differences, communities, maps, and change over time. These are foundations for learning about Native neighbors.", connection:"Read a present-day Native community story together. Locate its place on the map, notice something in a photograph, and ask a question. Begin with people and communities living on Long Island today.", refs:"K–2 grade introductions; K.2", document:"k8" },
    { theme:"Native New York & relationships with land", focus:"Grade 4 explicitly studies Haudenosaunee and Algonquian-speaking peoples: environment, governance, culture, and colonial contact. Grade 5 compares Indigenous peoples and environments across the Americas.", connection:"Use the Coast, Ecology, and Governance paths to connect these themes to Long Island. Compare two places and explain how water, work, and community life connect, using a detail from each story.", refs:"3.1; 4.2, 4.3; 5.1, 5.3", document:"k8" },
    { theme:"Contact, land & historical evidence", focus:"Grade 7 examines diverse Native societies, geography, and colonial relationships, including land loss. Grade 8 examines expansion and its consequences for Native peoples.", connection:"Compare a biography, a dated historic moment, and a land record on the Law or Governance paths. Ask who created each source, whose perspective it records, and how Native leaders responded.", refs:"6.1; 7.1, 7.2b; 8.3a", document:"k8" },
    { theme:"Sovereignty, policy & civic action", focus:"Grade 11 examines colonial contact, federal reservation and assimilation policies, and Native activism, identity, land claims, and sovereignty. High-school practices emphasize evidence and civic participation.", connection:"Build an argument from cited deeds, biographies, and historic moments. Connect land agreements to contemporary Native government and preservation through the Governance, Law, and Activism paths; weigh evidence and identify unanswered questions.", refs:"9.8, 9.10; 10.4; 11.1a, 11.4c, 11.10b; 9–12 Social Studies Practices", document:"high" }
  ];
  const curriculumSources = {
    k8:"https://www.nysed.gov/sites/default/files/programs/standards-instruction/ss-framework-k-8a2.pdf",
    high:"https://www.nysed.gov/sites/default/files/programs/standards-instruction/framework-9-12-with-2017-updates.pdf"
  };
  // Grade sequence complements the selected Native-history key ideas above.
  const gradeConnections = [
    { themes:["contemporary", "ecology"], grades:[["Kindergarten", "Self, others, and cultural identity."], ["Grade 1", "Families today and long ago."], ["Grade 2", "Local and other U.S. communities."]], note:"Build these foundations through photographs, maps, and reading together about Native communities today." },
    { themes:["coast", "ecology", "sovereignty"], grades:[["Grade 3", "Compare communities around the world using maps and cultural evidence."], ["Grade 4", "Study New York’s Native peoples, land, governance, and colonial encounters."], ["Grade 5", "Compare Indigenous societies and European colonization across the Americas."]], note:"Long Island provides a local example to connect with the wider communities studied in class." },
    { themes:["law", "sovereignty"], grades:[["Grade 6", "Eastern Hemisphere geography and history; practice comparison and source reading."], ["Grade 7", "Native North America, colonial relationships, and land loss."], ["Grade 8", "U.S. expansion and its effects on Native peoples."]], note:"For grade 6, use Long Island as a comparison activity alongside the Eastern Hemisphere course." },
    { themes:["law", "sovereignty", "activism-protest"], grades:[["Grade 9", "Indigenous American civilizations and encounters across the Atlantic."], ["Grade 10", "Global imperialism, resistance, and changing borders."], ["Grade 11", "U.S. policy, Native sovereignty, land claims, and activism."], ["Grade 12", "Participation in government and economic decision-making."]], note:"For grades 10 and 12, local land and stewardship questions extend broader global-history and civic themes." }
  ];
  // Classroom activities per grade band; each uses the map and, where named, one guided path.
  const activities = [
    [
      { title:"Neighbors today", minutes:20, path:"contemporary-native-long-island", steps:["Open the path together and choose one stop.", "Look at its photograph. Each child names one thing they see.", "A grown-up reads the start of the story aloud.", "Draw the place and say one thing people do there today."], share:"Put the drawings together as a class map of Native Long Island today." },
      { title:"Whose land is our school on?", minutes:15, steps:["A grown-up types the school’s address into the map’s search box.", "Find the shaded homeland around it and read its name together.", "Open one story from that homeland. Who lived here long ago? Who lives on Long Island now?"], share:"Make a class sign with the homeland’s name and one question to keep exploring." }
    ],
    [
      { title:"Place-name detectives", minutes:30, path:"place-names-language", steps:["Open the path and choose two stops.", "For each name, write what its story says the name means or describes, and where that explanation comes from.", "Find each place on today’s map. Is the Native name still used? What is the place called now?", "Notice when a story says a meaning is uncertain, and talk about why."], share:"Make a card for each name: the name, its meaning, the source and today’s name.", note:"The path is written for grades 6 and up, so read the stories together." },
      { title:"Water and work", minutes:30, path:"coastal-knowledge", steps:["Open the path and choose two stops.", "List how people used the water at each place: food, travel, trade or work.", "Write two sentences comparing the places, with one detail from each story."], share:"Add your sentences to a class chart of Long Island’s coast." }
    ],
    [
      { title:"Read a deed", minutes:40, path:"colonial-law-land-loss", steps:["Open the path and choose one deed or agreement.", "Record who wrote it, who signed or witnessed it, and what it says was sold, kept or promised.", "Ask what is missing. Who is not named, and whose words were never written down?", "Find another stop that shows how Native people responded or held on to their rights."], share:"A two-column chart: what the document says, and what it leaves out.", note:"The path is suggested for grade 8 and up; preview it with younger students." },
      { title:"Two kinds of borders", minutes:30, steps:["Search your town on the map and look at the shaded homeland around it.", "Compare it with a town or county map. Which edges are straight, and which are soft or overlapping?", "Read “How to read this map” on the About page.", "Discuss: why might a homeland have soft edges? What did straight property lines let colonists do?"], share:"A paragraph explaining one difference between a homeland and a property line." }
    ],
    [
      { title:"Sources and silences", minutes:50, path:"sovereignty-tribal-governance", steps:["Open the path, choose a stop and open its references.", "Note each source’s author, date and purpose.", "Find a second kind of evidence for the same history in another stop or the timeline: a deed, newspaper, census, photograph or community account.", "Write a claim both sources support, one limit of the evidence and one question that remains."], share:"A short evidence brief, or a gallery walk of the class’s claims." },
      { title:"Protecting places", minutes:45, path:"burial-sacred-sites", steps:["Open the path. Notice which details the stops share and which they hold back.", "Read what two places say about visiting them.", "Discuss: who should decide what a public map shows about burial grounds and sacred places? Connect your answer to Indigenous data sovereignty, the right of Native nations to govern information about their people, lands and knowledge."], share:"Draft guidelines for a school or town map that includes Native places." }
    ],
    [
      { title:"Your address, then and now", minutes:20, where:true, steps:["Look up your address, or your school, library or workplace, and open the homeland around it.", "On its page or the timeline, find the earliest deed or agreement near you. Who signed it, what was promised, and was it kept?", "Look up the same Nation today: its government, its news and what it is asking for."], share:"Tell one person who lives near you what you found, and where you read it." },
      { title:"A reading circle", minutes:60, path:"contemporary-native-long-island", steps:["Choose a path with friends, a library, a congregation or coworkers. Everyone reads two stops before you meet.", "Begin with the question at each stop. Keep apart what the sources say, what you think, and what nobody knows yet.", "Make sure every evening has people living today in it, not only the past.", "End by choosing a public event to go to together or a Native-led group to give to."], share:"Write down what you will do, who will do it and by when." }
    ]
  ];
  // Most visitors are adults, and the lessons had opened on grades 3-5 for everyone (2026-12-16).
  let level = ADULTS;
  try { const saved = Number(root.localStorage.getItem("nli-learn-grade")); if (root.localStorage.getItem("nli-learn-grade") !== null && Number.isInteger(saved) && saved >= 0 && saved < levels.length) level = saved; } catch {}
  let query = "", mode = "all";
  const pathPhotoSites = {
    "sovereignty-tribal-governance": "shinnecock-indian-reservation",
    "making-a-living-economic-development": "fort-corchaug",
    "coastal-knowledge": "whales-fin",
    "place-names-language": "appaquogue",
    "burial-sacred-sites": "indian-field-cemetery",
    "colonial-law-land-loss": "manor-of-st-george",
    "plants-animals-ecology": "fresh-pond-site",
    "contemporary-native-long-island": "mas-house",
    "native-resistance-and-activism": "indian-fields"
  };
  // The paths' themes in words a visitor would use.
  const themeNames = { sovereignty: "Nations & government", "economic-development": "Work & making a living", coast: "Coast & water", language: "Names & language", "protected-knowledge": "Sacred places", law: "Law & land", ecology: "Plants & animals", contemporary: "Native life today", "activism-protest": "Speaking up" };
  const themeName = theme => themeNames[String(theme || "").toLowerCase()] || String(theme || "Guided exploration").replace(/-/g, " ");
  // Existing archive photographs only; keep a visible connection to the source site.
  function cover(path, imageForSite, assetUrl) {
    const explicit = path.cover_image && assetUrl?.(path.cover_image);
    if (explicit) return { src: explicit, title: path.title };
    const selected = pathPhotoSites[path.slug] && (path.stops || []).find(stop => stop.site?.slug === pathPhotoSites[path.slug]);
    if (selected) return { src: `assets/images/learn/${selected.site.slug}.jpg`, title: selected.site.title };
    for (const stop of path.stops || []) {
      if (!stop.site) continue;
      const src = imageForSite(stop.site);
      if (src) return { src, title: stop.site.title || path.title };
    }
    return null;
  }
  function photo(image, kind = "card") {
    if (!image?.src || /^(?:javascript|data):/i.test(image.src)) return "";
    return `<figure class="learn-photo learn-photo-${kind}"><img src="${esc(image.src)}" alt="${esc(image.title)}" loading="lazy" decoding="async" width="640" height="360"><figcaption>${esc(image.title)}</figcaption></figure>`;
  }
  const views = [["library", "Paths"], ["things", "3D & AR"], ["activities", "Activities"], ["reading", "Reading"], ["part", "Take part"], ["lab", "Practice"]];
  function shell(paths, close) {
    return `<div class="learning-hub" aria-label="Learn about Native Long Island">
      <div class="learn-hero"><div><p class="learn-eyebrow">ON THIS SITE · LEARN</p><h2>Long Island is your classroom.</h2><p>For adults, families, students and teachers. Follow a path across the map, turn museum objects in 3D, and find ways to take part.</p></div><button type="button" class="learn-hero-model" data-turn-object="model:wigwam"><img src="assets/models/wigwam.webp" alt="" width="180" height="180" decoding="async"><span>Step inside a wigwam</span></button>${close ? '<button type="button" class="learn-close" data-learn-close aria-label="Close Learn">×</button>' : ""}</div>
      <section class="learn-levels" aria-label="Choose who is learning"><div class="learn-section-heading"><h3>Who is learning?</h3><p>It sets the questions and activities. Everything stays open to everyone.</p><button type="button" data-learn-filter="all">Show all paths</button></div><div class="learn-grade-grid">${[ADULTS, 0, 1, 2, 3].map(i => `<button type="button" data-learn-level="${i}" aria-pressed="${level === i}"><strong>${i === ADULTS ? "Adults & lifelong learners" : `Grades ${levels[i].label}`}</strong><span>${levels[i].name}</span></button>`).join("")}</div></section>
      <div class="learn-view-tabs" aria-label="Learning view">${views.map(([view, name]) => `<button type="button" data-learn-view="${view}" aria-pressed="${view === "library"}">${name}</button>`).join("")}${close ? '<button type="button" class="learn-tabs-close" data-learn-close aria-label="Close Learn">×</button>' : ""}</div>
      <div class="learn-workspace" data-learn-viewing="library"><section class="learn-curriculum" data-learn-curriculum></section><aside class="learn-lab" aria-label="Practice and guide"><div data-learn-lab></div><details class="learn-teacher"><summary>For teachers & families</summary><p>Use the map in class or at home. No visit or account is needed to explore.</p><ol><li>Introduce the activity and choose a path.</li><li>Open a stop together. Read its story and follow its references.</li><li>Discuss, sketch, or write using the grade-band prompt.</li></ol><p>K–5 learners work with an adult; grades 6–12 can learn independently or with a class. Each path keeps its own suggested grades: read it yourself before sharing it with younger learners.</p><p>Path progress is saved on this device. On a shared device, it may reflect another learner’s work.</p></details></aside>
      <section class="learn-library" aria-label="Guided learning paths"><div class="learn-section-heading"><div><p class="learn-eyebrow">FOLLOW YOUR CURIOSITY</p><h3 tabindex="-1" data-learn-library-heading>Find your next path</h3></div></div><div class="learn-library-tools"><label class="learn-search">Search paths<input type="search" data-learn-search placeholder="Try coast, language, or leadership" value="${esc(query)}"></label><div class="learn-filter" aria-label="Path filter"><button type="button" data-learn-filter="all" aria-pressed="${mode === "all"}">Show all paths</button><button type="button" data-learn-filter="progress" aria-pressed="${mode === "progress"}">My progress</button></div></div><p class="learn-results" data-learn-results role="status"></p><div class="learn-path-grid" data-learn-cards></div></section><section class="learn-things" aria-label="Turn objects in 3D" data-learn-things></section><section class="learn-activities" aria-label="Activities" data-learn-activities></section><section class="learn-reading" aria-label="Additional reading" data-learn-reading></section><section class="learn-part" aria-label="Ways to take part" data-learn-part></section></div>
    </div>`;
  }
  // The 3D and AR part and the ways to take part (shared-learning-more.js), with their styles, come the first time Learn
  // opens. The build versions both addresses inside the inert template.
  let more = null;
  // The view being read: the page draws Learn again when the rest of its data arrives, and the reader stays where they were.
  let viewing = "library";
  function loadMore() {
    const document = root.document, named = document.getElementById("nli-learn-more-runtime")?.content;
    if (root.NLILearningMore) return Promise.resolve(root.NLILearningMore);
    if (!named) return Promise.reject(new Error("no address"));
    return more ||= Promise.all(["link", "script"].map(tag => new Promise((done, failed) => {
      const made = document.createElement(tag), name = tag === "link" ? "href" : "src";
      if (tag === "link") made.rel = "stylesheet";
      made.onload = done; made.onerror = failed;
      made[name] = named.querySelector(tag).getAttribute(name);
      document.head.appendChild(made);
    }))).then(() => root.NLILearningMore).catch(error => { more = null; throw error; });
  }
  function card(path, index, action) {
    const completed = Math.min(path.stops.length, Math.max(0, path.completed || 0));
    return `<article class="learn-path-card">${photo(path.image)}<div class="learn-card-band"><span aria-hidden="true">${String(index + 1).padStart(2, "0")}</span><span>${esc(themeName(path.theme))}</span></div><div class="learn-card-copy"><h4>${esc(path.title)}</h4><p>${esc(path.summary)}</p><div class="learn-card-meta"><span>${path.stops.length} stops</span><span>${path.stops.length*5+7}–${path.stops.length*8+7} min lesson · pause anytime</span>${path.grades ? `<span>${esc(path.grades)}</span>` : ""}</div>${completed ? `<div class="learn-path-progress"><span>${completed} of ${path.stops.length} stops complete</span><progress value="${completed}" max="${path.stops.length}" aria-label="${esc(path.title)} progress"></progress></div>` : ""}<details class="learn-preview"><summary>Inside this path</summary>${path.question ? `<p><strong>Think about:</strong> ${esc(path.question)}</p>` : ""}<ol>${path.stops.slice(0, 3).map(s => `<li>${esc(s)}</li>`).join("")}</ol>${path.stops.length > 3 ? `<p>Plus ${path.stops.length - 3} more stops.</p>` : ""}</details><button type="button" class="learn-start" ${action}="${esc(path.slug)}">${completed ? completed === path.stops.length ? "Revisit path" : "Continue lesson" : "Open lesson plan"}<span aria-hidden="true">↗</span></button></div></article>`;
  }
  function mount(target, options) {
    const paths = options.paths || [];
    target.innerHTML = shell(paths, options.close);
    const hub = target.querySelector(".learning-hub");
    hub.addEventListener("error", event => {
      if (event.target.matches?.(".learn-photo img")) event.target.closest("figure").hidden = true;
    }, true);
    function related(path) { return level === ADULTS || gradeConnections[level].themes.includes(String(path.theme || '').toLowerCase()); }
    function show(view) {
      viewing = view;
      hub.querySelector(".learn-workspace").dataset.learnViewing = view;
      hub.querySelectorAll(".learn-view-tabs [data-learn-view]").forEach(b => b.setAttribute("aria-pressed", String(b.dataset.learnView === view)));
    }
    function library() {
      hub.querySelectorAll("[data-learn-level]").forEach(b => b.setAttribute("aria-pressed", String(Number(b.dataset.learnLevel) === level)));
      hub.querySelectorAll("[data-learn-filter]").forEach(b => b.setAttribute("aria-pressed", String(b.dataset.learnFilter === mode && (mode !== "all" || !query))));

      const matching = paths.filter(p => (mode !== "progress" || p.completed > 0) && (mode !== "curriculum" || related(p)) && `${p.title} ${p.summary} ${p.theme}`.toLowerCase().includes(query.toLowerCase().trim()));
      hub.querySelector("[data-learn-results]").textContent = `${matching.length} ${matching.length === 1 ? "path" : "paths"}${mode === "progress" ? " with saved progress" : mode === "curriculum" && level !== ADULTS ? ` connected to the grades ${levels[level].label} themes` : " to explore"}`;
      hub.querySelector("[data-learn-cards]").innerHTML = matching.length ? matching.map(p => card(p, paths.indexOf(p), options.action)).join("") : `<div class="learn-empty"><h4>${mode === "progress" ? "Your next discovery starts here" : "No matching paths yet"}</h4><p>${mode === "progress" ? "Complete a stop on a path to see your progress here." : "Try a different word, or browse all paths."}</p><button type="button" data-learn-reset>Browse all paths</button></div>`;
    }
    function lab() {
      const v = levels[level];
      const c = curriculum[level], curriculumBox = hub.querySelector('[data-learn-curriculum]');
      const expanded = curriculumBox.querySelector('details')?.open;
      curriculumBox.setAttribute("aria-label", c ? "New York curriculum connections" : "Where to begin");
      curriculumBox.innerHTML = !c ? `<p class="learn-eyebrow">FOR ADULTS</p><h3>Where to begin</h3><ol class="learn-begin"><li>Look up your address under Ways to take part. Whose homeland is it?</li><li>Read about a community living here today.</li><li>Follow a path through the history.</li><li>Choose one way to take part.</li></ol><button type="button" data-learn-view="part">Ways to take part</button><details ${expanded ? 'open' : ''}><summary>Learning with others</summary><p>A path works well for a library, a book group, a congregation or a workplace. Read two stops before you meet, begin with their questions, and end by choosing something to do together. The reading circle under Activities has a plan for one evening.</p></details>` : `<p class="learn-eyebrow">NEW YORK CURRICULUM · GRADES ${v.label}</p><h3>${c.theme}</h3><p>${c.focus}</p><details ${expanded ? 'open' : ''}><summary>Classroom connections & sources</summary><h4>Grade by grade</h4><dl class="learn-grade-notes">${gradeConnections[level].grades.map(([grade, text]) => `<div><dt>${grade}</dt><dd>${text}</dd></div>`).join("")}</dl><p>${gradeConnections[level].note}</p><a href="https://www.nysed.gov/sites/default/files/programs/standards-instruction/ss-framework-k-12-intro.pdf" target="_blank" rel="noopener">NYSED grade sequence (PDF, p. 12)</a><h4>In the state framework</h4><a href="${curriculumSources[c.document]}" target="_blank" rel="noopener">NYSED framework (PDF): ${c.refs}</a><h4>Build on it with On This Site</h4><p>${c.connection}</p>${paths.some(related) ? `<button type="button" data-learn-related>Find related paths</button><p class="learn-curriculum-note">Choose a path to preview its reading and suggested grades. Younger learners can explore selected photos and stories with an adult.</p>` : ""}<p class="learn-curriculum-note">New York requires social studies throughout K–12; districts choose their curriculum and resources. These selected connections support that teaching. On This Site is an independent learning resource.</p><a href="https://www.nysed.gov/standards-instruction/social-studies-faq" target="_blank" rel="noopener">NYSED: requirements & local curriculum</a></details>`;
      hub.querySelector("[data-learn-lab]").innerHTML = `<section class="learn-mission"><p class="learn-eyebrow">YOUR ACTIVITY · ${who(level)}</p><h3>${v.name}</h3><p>${v.task}</p><span class="learn-mission-note">Choose a path, then try this at a stop.</span></section><section class="learn-challenge"><p class="learn-eyebrow">MAP LAB · TRY IT NOW</p><h3>Think like a researcher</h3><p>${v.question}</p><div class="learn-answer-options">${v.answers.map((answer, i) => `<button type="button" data-learn-answer="${i}" aria-pressed="false">${esc(answer)}</button>`).join("")}</div><div class="learn-answer-feedback" data-learn-feedback role="status"></div></section>`;
      const pathTitle = slug => paths.find(p => p.slug === slug)?.title;
      hub.querySelector("[data-learn-activities]").innerHTML = `<p class="learn-eyebrow">${level === ADULTS ? "" : "CLASSROOM "}ACTIVITIES · ${who(level)}</p><h3>${level === ADULTS ? "On your own or together" : "Try these in class"}</h3><p>Each activity uses the map, most with one guided path. Choose another learner above for other activities.</p><div class="learn-activity-grid">${activities[level].map(a => `<article class="learn-activity"><h4>${a.title}</h4><p class="learn-activity-meta">About ${a.minutes} minutes${pathTitle(a.path) ? ` · ${esc(pathTitle(a.path))}` : ""}</p>${a.where ? "<div data-learn-where-slot></div>" : ""}<ol>${a.steps.map(s => `<li>${s}</li>`).join("")}</ol><p><strong>Share:</strong> ${a.share}</p>${a.note ? `<p class="learn-activity-note">${a.note}</p>` : ""}${pathTitle(a.path) ? `<button type="button" class="learn-start" ${options.action}="${esc(a.path)}">Open the path<span aria-hidden="true">↗</span></button>` : ""}</article>`).join("")}</div>`;
    }
    // The 3D view, the reading list, and the box that looks up whose homeland an address is on (in an activity and in Take part).
    const things = () => {
      if (!root.NLILearningMore) return;
      hub.querySelector("[data-learn-things]").innerHTML = root.NLILearningMore.thingsHtml(level, who(level));
      hub.querySelector("[data-learn-reading]").innerHTML = root.NLILearningMore.readingHtml(level, who(level));
      if (options.where) hub.querySelectorAll("[data-learn-where-slot]").forEach(slot => { slot.innerHTML = root.NLILearningMore.whereHtml(); });
    };
    library(); lab();
    if (viewing !== "library") show(viewing);
    loadMore().then(part => {
      things();
      hub.querySelector("[data-learn-part]").innerHTML = part.partHtml(Boolean(options.where));
      part.wire(hub, options);
    }).catch(() => hub.querySelectorAll("[data-learn-things],[data-learn-reading],[data-learn-part]").forEach(box => { box.innerHTML = "<p>This part needs an internet connection. The paths and activities work without one.</p>"; }));
    hub.addEventListener("input", event => { if (event.target.matches("[data-learn-search]")) { query = event.target.value; library(); } });
    hub.addEventListener("click", event => {
      const button = event.target.closest("button");
      if (!button) return;
      if (button.hasAttribute("data-learn-close")) { options.close?.(); return; }
      if (button.hasAttribute("data-learn-view")) {
        show(button.dataset.learnView);
        if (!button.closest(".learn-view-tabs")) hub.querySelector(".learn-view-tabs").scrollIntoView?.({ block: "start" });
      }
      if (button.hasAttribute("data-learn-level")) {
        level = Number(button.dataset.learnLevel);
        try { root.localStorage.setItem("nli-learn-grade", String(level)); } catch {}
        hub.querySelectorAll("[data-learn-level]").forEach(b => b.setAttribute("aria-pressed", String(b === button)));
        lab(); things();
        mode = level === ADULTS ? "all" : "curriculum";
        query = "";
        hub.querySelector("[data-learn-search]").value = "";
        // Someone looking at activities or at the objects stays there, with those for the learner just chosen.
        if (hub.querySelector(".learn-workspace").dataset.learnViewing === "lab") show("library");
        library();
      }
      if (button.hasAttribute("data-learn-filter") || button.hasAttribute("data-learn-reset") || button.hasAttribute('data-learn-related')) {
        const connected = button.hasAttribute('data-learn-related');
        mode = connected ? 'curriculum' : button.dataset.learnFilter || "all";
        if (mode === "all" || connected) { query = ""; hub.querySelector("[data-learn-search]").value = ""; }
        if (connected || mode === "all") {
          show("library");
        }
        hub.querySelectorAll("[data-learn-filter]").forEach(b => b.setAttribute("aria-pressed", String(b.dataset.learnFilter === mode)));
        library();
        if (connected) {
          const heading = hub.querySelector("[data-learn-library-heading]");
          heading.focus({ preventScroll:true }); heading.scrollIntoView?.({ block:"start", behavior:"auto" });
        }
        else if (button.hasAttribute("data-learn-reset")) hub.querySelector("[data-learn-search]").focus();
      }
      if (button.hasAttribute("data-learn-answer")) {
        const correct = Number(button.dataset.learnAnswer) === levels[level].correct;
        hub.querySelectorAll("[data-learn-answer]").forEach(b => b.setAttribute("aria-pressed", String(b === button)));
        hub.querySelector("[data-learn-feedback]").textContent = correct ? `Map skill practiced. ${levels[level].feedback}` : "Take another look. Which choice helps you learn from evidence instead of making an assumption? Try again.";
      }
    });
    hub.addEventListener("keydown", event => { if (event.key === "Escape" && options.close) { event.preventDefault(); event.stopPropagation(); options.close(); } });
    return hub;
  }
  function mergePathRows(rows, stops, sites) {
    const paths = [...rows], pathStops = [...stops];
    const slugs = new Set(rows.map(p => p.slug));
    const bySlug = new Map(sites.map(s => [s.slug, s]));
    for (const seed of root.NLI_GUIDED_LEARNING_PATH_SEEDS || []) {
      if (slugs.has(seed.slug)) continue;
      const id = `seed:${seed.slug}`;
      const resolved = seed.stops.map((stop, index) => {
        const site = bySlug.get(stop[0]);
        return site ? { id:`${id}:${site.slug}`, learning_path_id:id, site_id:site.id,
          stop_number:index + 1, sort_order:index + 1, stop_title_override:site.title,
          why_this_stop_matters:stop[1], path_question:stop[2], sensitive_note:stop[3] || "",
          show_exact_location:seed.sensitivity_level !== "sensitive", is_required:true } : null;
      }).filter(Boolean);
      if (resolved.length) { paths.push({ ...seed, id }); pathStops.push(...resolved); }
    }
    return [paths, pathStops];
  }
  root.NLILearningHub = { cover, mount, mergePathRows, getLevel: () => level, setLevel: value => { level = value; try { root.localStorage.setItem("nli-learn-grade", String(level)); } catch {} } };
})(typeof window !== "undefined" ? window : globalThis);
