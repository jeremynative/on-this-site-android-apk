/* Reading support for guided stops. No requests, dependencies or map movement. */
(function (root) {
  "use strict";
  const esc = value => String(value ?? "").replace(/[&<>"']/g, c => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const grades = ["Grades K–2", "Grades 3–5", "Grades 6–8", "Grades 9–12", "Adults"], ADULTS = 4;
  // Each route has a concrete concept, an accessible explanation, and a progression
  // from observation to evidence-based interpretation. Historical claims stay in
  // the published stop text and the linked article with its references.
  const lessons = {
    "native-resistance-and-activism": ["People working for change", "Activism is organized work to change an unfair situation or protect a community's rights. Native people have used meetings, demonstrations, legal claims, art, and many other approaches. At this stop, identify what people wanted to change and how they made their voices heard.", "When something is unfair, people can work together to ask for change. Read with a grown-up about what this community wanted to protect.", "Find the people asking for change. What did they want others to understand?", "Name the problem, the people speaking up, and one action they took. Use a detail from the story.", "Explain how the action addressed a particular decision or institution. What evidence shows the community's goals?", "Evaluate the relationship between the community's demands, the strategy used, and the response. Distinguish an immediate outcome from a longer struggle.", "Who was asking, who had the power to answer, and what came of it? Is the question still open today? Look for what the community itself says about it now."],
    "sovereignty-tribal-governance": ["Who makes decisions?", "Native nations have their own communities, leaders, and responsibilities. Sovereignty means their right to govern themselves. At this stop, look for a decision about land or community life and the people making it.", "A community needs people who listen, make decisions, and care for its home. Native nations have leaders and governments today as well as in the past.", "Find a person or community named here. Tell a grown-up what they were protecting.", "Name the people making the agreement or decision. What did they want to keep or change? Use one detail from the stop.", "Identify each government or group involved. Which part of the account shows consent, negotiation, or disagreement? Explain your choice.", "Use a specific term or action in the record to explain how authority was asserted. Compare legal recognition with the continuing life of the Native nation.", "Where does this account treat the Nation as a government, and where did others refuse to? Then find out how that Nation governs itself today."],
    "making-a-living-economic-development": ["Knowledge, work, and community", "An economy includes how people make, share, trade, and earn what they need. Native work on Long Island draws on skills with land, water, materials, and art. Ask who did the work, who benefited, and who could make choices about it.", "People use many skills to help their families and neighbors. Look for something people made, grew, shared, or cared for at this place.", "Draw or name one kind of work in the story. What skill would it take?", "Describe one job or skill and how it helped a family or community. Point to the detail that helped you.", "Find who controlled the work or its earnings. How did workers use their knowledge, and what limited their choices?", "Compare skilled labor with control over land, markets, or revenue. Build a claim about economic self-determination using evidence from this stop.", "Who did the work, who kept the earnings, and who set the terms? Then find a Native-owned business or a Native artist at work on Long Island now."],
    "coastal-knowledge": ["Read the water as well as the land", "Long Island's coast includes ocean beaches, sheltered bays, creeks, and marshes. These are different environments. Native coastal knowledge includes travel, seasons, food, skilled work, and responsibilities toward places and living things.", "Water connects places. People learn about tides, animals, and seasons by paying close attention and learning from others.", "Find the water on the map. Is it a creek, bay, or ocean? Ask someone to help you name it.", "Find one way water shaped life at this stop. Describe what people needed to know.", "Connect a water feature with a practice or right in the account. What evidence explains that connection?", "Explain how coastal expertise and authority appear together here. Compare a community practice with how a legal or historical source describes it.", "What did people need to know to live from this water? Who may fish, gather or launch a boat here today, and who decided that?"],
    "place-names-language": ["A name can carry a history", "An Indigenous place name may connect people with water, plants, landforms, or community memory. Older written spellings often came from outsiders trying to record spoken words. Read the explanation and its source before deciding what a name means.", "Places have names and stories. A name you do not know is a chance to listen and learn. Different people may write a name in different ways.", "Say or point to the place name with a grown-up. What question would you like to ask about it?", "Find the explanation given for this name. Does it refer to people, water, plants, or another feature? Say where you found the explanation.", "Compare the recorded spelling and explanation with another example in the article. What is known, and what remains uncertain?", "Examine who recorded or interpreted the name. Explain how language, transcription, and changes to the landscape affect the interpretation.", "Say the name you usually use for this place, then the Native one. Who wrote the Native name down, and how sure is its meaning? Use it this week, and tell someone what you know about it."],
    "burial-sacred-sites": ["Learning with care", "Burial grounds hold ancestors and continuing family and community relationships. Sacred places have religious or cultural importance to the people connected to them. Learning can happen through the public account without entering a place or seeking private knowledge.", "Some places help families remember people they love. We can learn about caring for these places by reading and listening together.", "With a grown-up, name one way to show care and respect. You do not need to visit.", "Who is connected to this place? Describe one way its history helps you understand why it needs care.", "Identify a threat or protection described in the account. Whose voices help explain what is at stake?", "Compare community responsibilities with the treatment of the place in a public record or policy. Explain what responsible public interpretation should protect.", "Read without looking for the exact spot. What does the community ask of neighbors and visitors? What could you do the next time someone plans to build near a place like this?"],
    "colonial-law-land-loss": ["Read the agreement closely", "Colonization brought European settlement and expanding control over Native homelands. A deed records a claimed land transfer; a lease allows use for a time; reserved rights keep specified uses. Those differences matter when reading what people agreed to and what happened afterward.", "An agreement is a promise people make together. In these stories, people tried to protect their homes and the ways they used the land.", "Find something people wanted to keep, such as a home or a place to fish. Tell someone why it mattered.", "List what the agreement allowed and what it kept for Native people. Use the words or details in this stop.", "Separate the terms of the agreement from later events. Did people describe or carry out those terms differently?", "Analyze the document's author, terms, and power relationships. Compare the recorded transaction with evidence of continued Native rights or later dispossession.", "Read the terms as if your own home stood on this land. What was promised, who decided what it meant, and was it kept? What does the Nation say about that land now?"],
    "plants-animals-ecology": ["A place is a web of relationships", "Ecology studies relationships among living things and their surroundings. Water, soil, plants, animals, and people shape one another's lives. At this stop, connect a habitat or species with the Native history described in the account.", "Plants, animals, water, and people share places. Look closely at the picture or map to notice what lives or grows here.", "Draw one living thing or water feature you notice. What might it need to thrive?", "Name a plant, animal, or habitat in the story. Describe one connection between it and community life.", "Explain how a change to water or habitat could affect both other species and people. Use a detail from the stop.", "Connect the ecological evidence with community knowledge or stewardship. Explain what a restoration project or place name helps reveal, and what it cannot tell you alone.", "Find a plant or an animal in this story that you have seen yourself. What did people know about it, and what care does it need from those who live here now?"],
    "contemporary-native-long-island": ["Native Long Island is here today", "Native communities continue to govern, create art, gather, teach, and care for their homelands. Contemporary means happening in the present or recent times. This path follows people shaping community life now, with relationships that reach across generations.", "Native people live on Long Island today. Families, artists, teachers, and leaders share knowledge and make new things together.", "Find something people do together at this place. What would you like to learn about it?", "Describe who leads or uses this place and one thing they do. How does it help people connect?", "Connect a present-day activity with an older relationship or responsibility described in the account.", "Explain how this place challenges an account that treats Native people only as part of the past. Support your explanation with a specific community-led action.", "Who runs this place or program, and what do they invite the public to do? Choose one thing you could come to, buy or support."],
    "default": ["People, place, and evidence", "A map point marks a place connected to a larger story. Start by identifying the people, the setting, and what happened. Then read the account's evidence before deciding what it helps explain.", "Every place has stories. Read this one with a grown-up and look for the people who are part of it.", "Name one person or place in the story. Tell someone one thing you notice or wonder.", "Describe who is involved, where the story happens, and one important action. Use a detail from the account.", "Identify the people, date, and source behind an important event. What perspective does that source give you?", "Build a claim about this place using a specific piece of evidence. Identify whose perspective is represented and what further evidence would help.", "Who are the people in this story, and where are they today? Write down one thing you learned, where you read it, and one thing you will do with it."]
  };
  const glossary = {
    "sachem": "A leader in a number of Algonquian-speaking Native communities. Responsibilities and ways of choosing leaders varied among nations; the word does not mean that every Native nation had the same government.",
    "sovereignty": "A nation's inherent right to govern itself: to make decisions about its people, land, and community life.",
    "self-determination": "The ability of a people to shape their own future and make decisions about their community.",
    "jurisdiction": "The authority of a government to make and apply rules in a particular place or over particular matters.",
    "consent": "Permission or agreement. When reading a historical agreement, ask who gave consent and exactly what they agreed to.",
    "right-of-way": "Permission to travel across land for a particular purpose. Permission to cross is different from ownership of the land.",
    "reserved rights": "Rights explicitly kept in an agreement, such as continuing to fish, plant, hunt, or live in a place.",
    "deed": "A written document recording a transfer of an interest in land. Read its terms and other evidence to understand what was transferred or retained.",
    "lease": "An agreement allowing someone to use land or property for a stated period and under stated conditions.",
    "land grant": "A document or act assigning rights to land. The terms and the authority claimed by the person making it matter.",
    "dispossession": "The loss or taking away of land, homes, or control over them.",
    "diplomacy": "The work of negotiating relationships and agreements between peoples or governments.",
    "federal acknowledgment": "Formal recognition by the United States of a government-to-government relationship with a Native nation. It is not the beginning of that people's history.",
    "state recognition": "Recognition of a Native nation by a state government. It is a different legal relationship from federal acknowledgment.",
    "constitution": "A set of basic principles and rules describing how a government works.",
    "trustee": "A person responsible for managing something on behalf of others. The duties depend on the particular system or agreement.",
    "kinship": "Relationships through family and community that can carry responsibilities, belonging, and shared knowledge.",
    "homeland": "A place to which a people have enduring connections through community life, history, and responsibilities.",
    "reservation": "Land retained or set apart as a homeland for a Native community. Its history and legal arrangements differ from place to place.",
    "Unkechaug": "A Native nation whose continuing homeland includes Poospatuck in Mastic, on Long Island's south shore.",
    "Poospatuck": "The Unkechaug homeland and reservation in Mastic, Suffolk County. You may also see the spelling Poosepatuck in historical sources.",
    "Mastic": "A community on Long Island's south shore in the Town of Brookhaven, Suffolk County. It is the setting of the Unkechaug stop on this path.",
    "Shinnecock": "A Native nation with a continuing homeland in the Southampton area of eastern Long Island. The name also appears on nearby bays, hills, and other places.",
    "Montaukett": "A Native people of eastern Long Island whose families, leadership, and community life continue today.",
    "Matinecock": "A Native people connected to Long Island's North Shore, with continuing families, community life, and organizing.",
    "Corchaug": "A Native community associated with Long Island's North Fork. The Fort Corchaug account connects this homeland with shell-working and trade.",
    "Hempstead Plains": "A broad central Long Island landscape historically known for grasslands. A place name may refer to a much larger area than one modern map point.",
    "North Fork": "The northern of the two long branches at Long Island's eastern end; the South Fork is the other.",
    "Long Island Sound": "The body of water between Long Island's north shore and the Connecticut coast.",
    "peninsula": "Land surrounded by water on most sides but connected to a larger area of land.",
    "headwaters": "The streams, ponds, or other waters near the beginning of a river system.",
    "estuary": "A partly enclosed coastal body of water where river or stream water mixes with seawater.",
    "wetland": "Land where water covers the ground or stays near its surface long enough to shape its soil, plants, and animal life.",
    "marsh": "A wetland with soft-stemmed plants such as grasses, rather than mostly trees.",
    "habitat": "The surroundings where a living thing gets the food, water, shelter, and other conditions it needs.",
    "stewardship": "Taking responsibility for the care of a place and its living relationships over time.",
    "aquaculture": "Growing or raising aquatic life, such as oysters or kelp, in water.",
    "restoration": "Work to help a damaged habitat or system recover its health and functions.",
    "wampum": "Beads made from particular shells. Native people have used them in relationships, diplomacy, ceremony, and exchange; they are more than simply money.",
    "quahog": "A hard-shell clam. Its purple shell material is used to make purple wampum beads.",
    "whelk": "A sea snail whose shell can provide material for white wampum beads.",
    "foodways": "The knowledge and practices involved in growing, gathering, preparing, sharing, and eating food.",
    "maritime": "Connected with the sea, seafaring, or work on the water.",
    "shell midden": "A deposit of shells and other traces left by human activity. Its layers and relationships can hold historical evidence; leave it undisturbed.",
    "archaeology": "The study of past human life through places, objects, and other material traces, considered in their context.",
    "colonial": "Connected with a period or system in which settlers and an outside government expanded control over another people's homeland.",
    "testimony": "An account someone gives about what they know or experienced, often in a legal proceeding.",
    "primary source": "Evidence made by people connected to the time or event being studied, such as a letter, agreement, photograph, or firsthand account.",
    "sacred": "Having religious or deep spiritual importance to the people connected to it. Some knowledge about sacred places is not public.",
    "contemporary": "Of the present or recent times. Native history includes people and communities living today.",
    "activism": "Organized efforts to bring about change or protect rights, through actions such as meetings, demonstrations, legal work, and public education.",
    "powwow": "A Native gathering that can include dancing, music, visiting, and community celebration. Each event has its own hosts, traditions, and visitor guidance."
  };
  const aliases = { sachems:"sachem", deeds:"deed", leases:"lease", trustees:"trustee", homelands:"homeland", reservations:"reservation", wetlands:"wetland", marshes:"marsh", habitats:"habitat", "shell middens":"shell midden", "right of way":"right-of-way" };
  const termKeys = [...Object.keys(glossary), ...Object.keys(aliases)].sort((a,b) => b.length-a.length);
  const termPattern = new RegExp(`\\b(${termKeys.map(x=>x.replace(/[.*+?^${}()|[\]\\]/g,"\\$&")).join("|")})\\b`, "gi");
  // A word is marked the first time it comes up, not every time ("Shinnecock" four times in one paragraph).
  function definedText(value, marked = new Set()) {
    let last = 0, html = "";
    for (const match of String(value || "").matchAll(termPattern)) {
      const key = Object.keys(glossary).find(k=>k.toLowerCase() === match[0].toLowerCase()) || aliases[match[0].toLowerCase()];
      if (marked.has(key)) continue;
      marked.add(key);
      html += esc(String(value).slice(last, match.index));
      html += `<button type="button" class="learn-term" data-learn-term="${esc(key)}" aria-label="${esc(match[0])}: show definition" aria-expanded="false">${esc(match[0])}</button>`;
      last = match.index + match[0].length;
    }
    return html + esc(String(value || "").slice(last));
  }
  const checks = [
    "Tell your adult who or what this place is connected to. Point to a detail in the story or picture. Share your drawing or answer before continuing.",
    "Name the community or people and explain your answer using one detail from this stop. Say or write where you found it.",
    "Support your explanation with a specific detail. Identify whether it comes from the account, a photograph, or a source, and name one question it leaves open.",
    "State a claim, identify its supporting evidence and source, and explain a limitation. Distinguish what the evidence says from your interpretation.",
    "Say what you learned in two sentences, and where you read it. Keep apart what the source says and what you think. Then name one person you could tell, or one thing you could do."
  ];
  const outputs = ["A drawing and a spoken explanation", "Two or three sentences with one supporting detail", "A short explanation with evidence and an unanswered question", "A claim supported by evidence, a source, and a limitation", "A few sentences of your own, their source, and one next step"];
  function lessonPlan(path) {
    const level = root.NLILearningHub.getLevel();
    const question = (path.keyQuestions || path.key_questions || [])[0] || `What can these places teach us about ${path.title}?`;
    return `<section class="learn-lesson-plan"><p class="learn-stop-band-label">LESSON PLAN · ${level===ADULTS ? "ADULTS" : `LEARNER ${grades[level].toUpperCase()}`}</p><h3>Your question for this lesson</h3><p>${esc(question)}</p><p><strong>Who this is for:</strong> ${level===ADULTS ? "You, on your own, or with a reading group, a library, a congregation or coworkers." : `${level<2 ? "A teacher or adult leads the reading and conversation with learners." : "Students can work independently, with a partner, or in a teacher-led class."} The grade band describes the learners, not the educator.`}</p><p><strong>You will make:</strong> ${esc(outputs[level])} at each stop, then a comparison across two places.</p><p><strong>Have ready:</strong> paper and pencil, or somewhere to record your answers. No visit or account is needed.</p><ol><li><strong>Begin · 2 minutes:</strong> read the question above and share an initial idea.</li><li><strong>Explore · about 5–8 minutes per stop:</strong> read the short account, respond to the place-specific question, and check your evidence. You can pause between stops.</li><li><strong>Finish · 5 minutes:</strong> choose two stops and explain how they answer the lesson question together.</li></ol><p><strong>Teacher / adult:</strong> model the first response. Ask “Which detail helped you?” Check for a named Native community and evidence from the place, rather than a general statement about all Native people. Accept a spoken or drawn response from younger learners. Preview the full source articles before assigning independent reading.</p><p class="learn-plan-sources">Teaching approach: <a href="https://www.nysed.gov/common/nysed/files/programs/curriculum-instruction/ss-framework-k-8a2.pdf" target="_blank" rel="noopener">NYSED inquiry and evidence practices</a> · <a href="https://americanindian.si.edu/nk360/manhattan/pdf/manhattan-lesson-at-a-glance-teacher-instructions.pdf" target="_blank" rel="noopener">Smithsonian NK360° lesson model</a>. These inform the design; this is not an endorsed or certified curriculum.</p></section>`;
  }
  function mobileOverview(path, completed) {
    const next = path.stops.findIndex(s => !completed.has(String(s.id)));
    const index = next < 0 ? 0 : next;
    return `<button class="action learn-lesson-start" type="button" data-learning-lesson="${esc(path.slug)}" data-lesson-index="${index}">${next<0 ? "Revisit lesson" : completed.size ? `Continue at stop ${index+1}` : "Start lesson · Stop 1"}</button>${lessonPlan(path)}<section class="mobile-learning-path-stops"><h3>Your stops, in order</h3><ol>${path.stops.map((stop,i)=>`<li><button type="button" data-learning-lesson="${esc(path.slug)}" data-lesson-index="${i}">${esc(stop.title)}${completed.has(String(stop.id)) ? " · Complete" : ""}</button></li>`).join("")}</ol></section>${next<0 ? `<section class="learn-lesson-plan"><h3>You have reached the end</h3><p>Use two stops to answer the lesson question above. Name both places, share one detail from each, and explain their connection. Share one question you still have.</p><p>Progress records the stops you marked complete; it is not an assessment score.</p></section>` : ""}`;
  }
  function mobileLesson(path, index) {
    const stop = path.stops[index];
    const last = index === path.stops.length-1;
    return `<div class="learn-lesson-screen"><p class="learn-lesson-direction">Read → Respond → Check → ${last ? "Finish" : "Next stop"}. Your work stays with you: say your answer aloud or record it on paper.</p>${mobileStopHtml(path, stop)}${stop.sensitiveNote ? `<p>${esc(stop.sensitiveNote)}</p>` : ""}<p><strong>Source for this stop:</strong> the linked place article contains the history and references behind this account.</p>${stop.site?.slug ? `<button class="action secondary" type="button" data-slug="${esc(stop.site.slug)}">Open full place article & sources</button>` : ""}<nav class="learn-lesson-nav" aria-label="Lesson navigation">${index>0?`<button class="action secondary" type="button" data-learning-lesson="${esc(path.slug)}" data-lesson-index="${index-1}">Previous stop</button>`:""}<button class="action secondary" type="button" data-mobile-learning-path-open="${esc(path.slug)}">Lesson plan</button><button class="action" type="button" data-learning-lesson="${esc(path.slug)}" data-lesson-index="${index}" data-lesson-complete>${last ? "Complete & finish lesson" : "Complete & next stop"}</button></nav></div>`;
  }
  function readingExcerpt(text) {
    const sentences = String(text).replace(/\s+/g, " ").trim().match(/[^.!?]+[.!?]+(?:[”’"])?|[^.!?]+$/g) || [];
    let result = "";
    for (const sentence of sentences) {
      if (result && (result + sentence).length > 1200) break;
      result += sentence;
    }
    return result.trim();
  }
  function stopHtml(info) {
    const lesson = lessons[info.pathSlug] || lessons.default;
    const selected = root.NLILearningHub.getLevel();
    const unkechaug = info.siteSlug === "unkechaug-indian-reservation";
    const context = unkechaug ? "The Unkechaug Nation is a living Native community. Poospatuck, in Mastic on Long Island's south shore, is its continuing homeland. " : "";
    // On the website's lesson the learner is chosen where it matters, above the task, so a stop opens on its reading.
    const read = new Set(), tools = `<div class="learn-stop-tools"><label>Who is learning? <select data-learn-stop-level aria-label="Who is learning">${grades.map((g,i)=>`<option value="${i}"${i===selected?' selected':''}>${g}${i===0?' · Read together':''}</option>`).join("")}</select></label><span>K–5: work with a teacher or adult. Everyone else: at your own pace, alone or together. Tap underlined words for help.</span></div>`;
    return `<div class="learn-stop-guide">${info.learnerWithTask ? "" : tools}
      <section class="learn-stop-evidence"><h4>1. Read the evidence</h4>${info.reading && info.reading !== info.why ? `<p>${definedText(readingExcerpt(info.reading), read)}</p>` : ""}${info.why?`<p>${definedText(info.why, read)}</p>`:`<p>Read the linked account of ${esc(info.siteTitle || "this place")}. Look for the people involved, the setting, and the sources behind the story.</p>`}</section>
      <section class="learn-stop-context"><h4>${esc(lesson[0])}</h4><p data-learn-foundation="young"${selected===0?'':' hidden'}>${definedText(lesson[2])}</p><p data-learn-foundation="older"${selected===0?' hidden':''}>${definedText(lesson[1])}</p>${context?`<h4>Place and people</h4><p>${definedText(context)}</p>`:""}</section>
      ${info.learnerWithTask ? tools : ""}<section class="learn-stop-task"><h4>2. Make your response</h4>${grades.map((g,i)=>`<div data-learn-stop-band="${i}"${i===selected?'':' hidden'}><p class="learn-stop-band-label">${g}${i===0?' · Read and talk with a grown-up':''}</p><p>${definedText(lesson[i+3])}</p>${i===1?'<p class="learn-sentence-start">Start with: “At this place, ___ mattered because ___.”</p>':i===2?'<p class="learn-sentence-start">Start with: “The detail ___ suggests ___ because ___.”</p>':i===3?'<p class="learn-sentence-start">Start with: “The source supports ___, while leaving ___ unresolved.”</p>':i===ADULTS?'<p class="learn-sentence-start">Start with: “I had not known ___. Next I will ___.”</p>':""}</div>`).join("")}
      ${info.question?`<section class="learn-deeper"><h4>Discuss this place</h4><p>${definedText(info.question)}</p>${info.activity?`<p>${definedText(info.activity)}</p>`:""}</section>`:""}</section>
      <section class="learn-stop-check"><h4>3. Check before moving on</h4>${grades.map((g,i)=>`<p data-learn-check-band="${i}"${i===selected?'':' hidden'}>${esc(checks[i])}</p>`).join("")}</section>
      <details class="learn-guide-sources"><summary>Sources & reading help</summary><p>For this stop's dates, people, and events, read the linked place article and its Historic Moments and References. Definitions are reading aids; an agreement's exact words and context still matter.</p><ul><li><a href="https://americanindian.si.edu/nk360/about/essential-understandings" target="_blank" rel="noopener noreferrer">Smithsonian: Native nations, cultures, and governments</a></li><li><a href="https://americanindian.si.edu/nk360/thanksgiving/sq2ss3.html" target="_blank" rel="noopener noreferrer">Smithsonian: one example of sachem leadership, in Wampanoag society</a></li><li><a href="https://americanindian.si.edu/nk360/manhattan/journey-of-trade/journey-of-trade.cshtml" target="_blank" rel="noopener noreferrer">Smithsonian: wampum and trade in Native New York</a></li><li><a href="https://oceanservice.noaa.gov/facts/aquaculture.html" target="_blank" rel="noopener noreferrer">NOAA: aquaculture</a> · <a href="https://marineprotectedareas.noaa.gov/resources/glossary/" target="_blank" rel="noopener noreferrer">Coastal glossary</a></li><li><a href="https://www.nps.gov/subjects/archeology/glossary.htm" target="_blank" rel="noopener noreferrer">National Park Service: archaeology glossary</a></li>${unkechaug?'<li><a href="https://history.pmlib.org/node/42" target="_blank" rel="noopener noreferrer">Patchogue-Medford Library: Unkechaug history and sources</a></li>':""}</ul></details></div>`;
  }
  let active = null, bubble = null, pinned = false, leaveTimer = 0, dismissed = null;
  function hide() {
    root.clearTimeout(leaveTimer);
    if (active) { active.setAttribute("aria-expanded", "false"); active.removeAttribute("aria-describedby"); }
    active = null; pinned = false; bubble?.remove(); bubble = null;
  }
  function show(button, pin = false) {
    root.clearTimeout(leaveTimer);
    const definition = glossary[button.dataset.learnTerm];
    if (!definition) return;
    if (active !== button) hide();
    active = button; pinned = pin;
    if (!bubble) {
      bubble = root.document.createElement("div"); bubble.id = "learn-term-definition"; bubble.className = "learn-term-definition"; bubble.setAttribute("role", "tooltip");
      bubble.textContent = definition; root.document.body.appendChild(bubble);
    }
    button.setAttribute("aria-expanded", "true"); button.setAttribute("aria-describedby", bubble.id);
    const rect = button.getBoundingClientRect(), viewport = root.visualViewport;
    const width = viewport?.width || root.innerWidth, height = viewport?.height || root.innerHeight;
    const left = viewport?.offsetLeft || 0, top = viewport?.offsetTop || 0;
    bubble.style.maxWidth = `${Math.min(330, width - 24)}px`;
    const box = bubble.getBoundingClientRect();
    bubble.style.left = `${Math.max(left+12, Math.min(rect.left, left+width-box.width-12))}px`;
    bubble.style.top = `${Math.max(top+12, rect.bottom+box.height+12 <= top+height ? rect.bottom+6 : rect.top-box.height-6)}px`;
  }
  root.document.addEventListener("pointerover", event => {
    if (event.pointerType === "touch") return;
    if (bubble?.contains(event.target) || active?.contains(event.target)) root.clearTimeout(leaveTimer);
    const term = event.target.closest?.("[data-learn-term]");
    if (term && term !== active && term !== dismissed) show(term);
  });
  root.document.addEventListener("pointerout", event => {
    if (dismissed?.contains(event.target) && !dismissed.contains(event.relatedTarget)) dismissed = null;
    if (!active || pinned || event.pointerType === "touch") return;
    if ((active.contains(event.target) || bubble?.contains(event.target)) && !active.contains(event.relatedTarget) && !bubble?.contains(event.relatedTarget)) leaveTimer = root.setTimeout(hide, 150);
  });
  root.document.addEventListener("focusin", event => { const term = event.target.closest?.("[data-learn-term]"); if (term && term !== dismissed) show(term); else if (!term) { dismissed = null; hide(); } });
  root.document.addEventListener("click", event => {
    const term = event.target.closest?.("[data-learn-term]");
    if (term) { event.preventDefault(); if (active === term && pinned) { dismissed = term; hide(); } else { dismissed = null; show(term, true); } }
    else if (!bubble?.contains(event.target)) hide();
  });
  root.document.addEventListener("keydown", event => { if (event.key === "Escape" && active) { event.preventDefault(); event.stopPropagation(); dismissed = active; hide(); } }, true);
  root.document.addEventListener("scroll", () => { if (active) hide(); }, true);
  root.addEventListener("resize", hide);
  root.document.addEventListener("change", event => {
    if (!event.target.matches?.("[data-learn-stop-level]")) return;
    const selected = Number(event.target.value); if (!Number.isInteger(selected) || selected < 0 || selected >= grades.length) return;
    root.NLILearningHub.setLevel(selected); hide();
    root.document.querySelectorAll(".learn-stop-guide").forEach(guide => {
      guide.querySelector("select").value = String(selected);
      guide.querySelectorAll("[data-learn-check-band]").forEach(block => { block.hidden = Number(block.dataset.learnCheckBand) !== selected; });
      guide.querySelectorAll("[data-learn-stop-band]").forEach(block => { block.hidden = Number(block.dataset.learnStopBand) !== selected; });
      guide.querySelector('[data-learn-foundation="young"]').hidden = selected !== 0;
      guide.querySelector('[data-learn-foundation="older"]').hidden = selected === 0;
    });
  });
  function mobileStopHtml(path, stop) {
    return stopHtml({pathSlug:path.slug, siteSlug:stop.site?.slug, siteTitle:stop.title, why:stop.why, reading:stop.reading, question:stop.question, activity:stop.activity});
  }
  function mobileHeader(path, site) {
    const stop = path?.stops.find(item => item.site?.slug === site.slug);
    if (!stop) return "";
    const index = path.stops.indexOf(stop);
    return `<section class="section mobile-learning-current-stop"><p>Source article for lesson stop ${index+1} of ${path.stops.length}: ${esc(path.title)}</p><button type="button" class="action" data-learning-lesson="${esc(path.slug)}" data-lesson-index="${index}">Return to lesson · Read, respond & continue</button></section>`;
  }
  root.NLILearningGuide = { stopHtml, definedText, mobileStopHtml, mobileHeader, lessonPlan, mobileOverview, mobileLesson };
})(typeof window !== "undefined" ? window : globalThis);
