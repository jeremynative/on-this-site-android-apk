// Shared HTML cleaning for the desktop map, phone app and article pages.
// (2026-11-04: SiteGround's cache kept an empty copy of this file's previous
// versioned URL; any content change gives it a new hashed URL.)
(function () {
  const DESKTOP_ALLOWED_TAGS = new Set([
    "A", "ABBR", "B", "BLOCKQUOTE", "BR", "CAPTION", "CITE", "DETAILS", "DIV", "EM",
    "FIGCAPTION", "FIGURE", "H1", "H2", "H3", "H4", "HR", "I", "IFRAME", "IMG", "LI",
    "OL", "P", "SPAN", "STRONG", "SUMMARY", "SUP", "TABLE", "TBODY", "TD", "TH", "THEAD", "TR", "U", "UL"
  ]);
  const DESKTOP_ALLOWED_ATTRS = new Set(["allow", "allowfullscreen", "class", "data-src", "frameborder", "height", "href", "referrerpolicy", "src", "title", "width", "alt"]);
  // The players a page may hold: YouTube's, and SoundCloud's for a recording without a picture (Daniel Collins at Parrish
  // Pond; until 2026-12-19 it was taken out of the page, and only the words about it were left).
  const isPlayerAddress = src => /^https:\/\/(?:www\.youtube\.com\/embed|w\.soundcloud\.com\/player|player\.pbs\.org\/viralplayer)\//i.test(src);
  // YouTube's player keeps a mute of its own and may start silent whatever the phone's volume is (Jeremy's S25, 2026-12-20:
  // the film ran, the volume keys worked, no sound was ever opened). The recordings are there to be heard: the page tells a
  // player to sound as it loads, and once more if its first playing starts muted. Muted by the visitor after that, it stays so.
  const YOUTUBE = "https://www.youtube.com";
  const soundingPlayer = src => (src.startsWith(`${YOUTUBE}/embed`) && !/[?&]enablejsapi=/.test(src) ? `${src}${src.includes("?") ? "&" : "?"}enablejsapi=1` : src);
  // SoundCloud's player gives its picture the room its title needs: on a phone held sideways a recording's title read
  // "T.." (Jeremy's S25, 2026-12-20: "can't even see any title info"). On a phone it may also cover the player with a
  // button to open SoundCloud's app (its "teaser"). Its plain form, without the picture or the teaser, names the maker and
  // as much of the title as the row holds; the caption under it names the recording in full.
  const SOUNDCLOUD = /^https:\/\/w\.soundcloud\.com\/player\//i;
  const withParam = (src, name, value) => (new RegExp(`[?&]${name}=`).test(src) ? src.replace(new RegExp(`([?&]${name}=)[^&#]*`), `$1${value}`) : `${src}${src.includes("?") ? "&" : "?"}${name}=${value}`);
  const plainRecording = src => (SOUNDCLOUD.test(src) ? [["visual", "false"], ["show_artwork", "false"], ["show_teaser", "false"]].reduce((address, [name, value]) => withParam(address, name, value), src) : src);
  const playerAddress = src => plainRecording(soundingPlayer(src));
  function keepPlayersSounding(win) {
    const heard = new WeakSet(), muted = new WeakMap(), playing = new WeakMap();
    const tell = (player, message) => player?.postMessage(JSON.stringify({ id: 1, channel: "widget", ...message }), YOUTUBE);
    const sound = player => tell(player, { event: "command", func: "unMute", args: [] });
    win.document.addEventListener("load", event => {
      const frame = event.target;
      if (frame.tagName !== "IFRAME" || !frame.src.startsWith(`${YOUTUBE}/embed`)) return;
      heard.delete(frame.contentWindow);
      tell(frame.contentWindow, { event: "listening" });
      sound(frame.contentWindow);
    }, true);
    win.addEventListener("message", event => {
      if (event.origin !== YOUTUBE || typeof event.data !== "string") return;
      let info = null;
      try { info = JSON.parse(event.data).info; } catch { return; }
      // A recording listened to for 45 seconds earns beads (settleBeads in the pages' scripts).
      if (info?.playerState === 1 && !playing.has(event.source)) {
        playing.set(event.source, win.setTimeout(() => win.dispatchEvent(new win.CustomEvent("nli:heard")), 45000));
      } else if (info?.playerState === 0 || info?.playerState === 2) {   // ended, or paused
        win.clearTimeout(playing.get(event.source));
        playing.delete(event.source);
      }
      if (heard.has(event.source)) return;
      if (typeof info?.muted === "boolean") muted.set(event.source, info.muted);
      if (info?.playerState !== 1) return;
      heard.add(event.source);
      if (muted.get(event.source)) sound(event.source);
    });
  }
  if (typeof window !== "undefined" && window.document?.addEventListener && window.addEventListener) keepPlayersSounding(window);
  // PBS's player takes the smallest copy of a film wider than itself, and its two smallest run at 10 and 15 frames a second
  // (The First Twenty: Ma's House, 416x234 and 480x270): in a phone's page and the desktop's 440-pixel panel the film ran at
  // 10 (Jeremy's S25, 2026-12-20: "The framerate is really bad"). Its frame is laid out at least 496 pixels wide, where it
  // takes the 640x360 copy at 30, and drawn smaller to fit (shared-reading.css, class wide-player).
  const widenPlayers = root => root.querySelectorAll('iframe[src^="https://player.pbs.org/" i]').forEach(frame => {
    if (frame.parentElement?.classList.contains("wide-player")) return;
    const box = frame.ownerDocument.createElement("span");
    box.className = "wide-player";
    frame.replaceWith(box);
    box.append(frame);
  });
  const TIMELINE_SECTION_TITLE_PATTERN = /history|colonial|land loss|excavation|preservation|disruption|vandalism/i;
  const BLOCKED_REMOTE_IMAGE_HOSTS = new Set([
    "cdn.newsday.com",
    "www.easthamptonstar.com"
  ]);
  const BLOCKED_REMOTE_IMAGE_TAG_PATTERN = /<img\b(?=[^>]*https?:\/\/(?:cdn\.newsday\.com|www\.easthamptonstar\.com)\b)[^>]*>/gi;
  const INTERNAL_LINK_MATCHER_CACHE = new WeakMap();
  // "hill": the titles taken off a person's name (Sachem, Sagamore, Chief …) also came off the place Sagamore Hill,
  // so the "Hill" of Manitou Hill, Fort Hill, Boerum Hill and a second "Sugar Loaf Hill" linked to Sagamore Hill.
  // "connecticut": the place Connecticut (Carmans River) gave the bare word as a link name, and 27 of its 38 links
  // in the project's pages were the state ("colony of Connecticut", "Stamford, Connecticut", the 29th Connecticut
  // Volunteers) or the New England river.
  // "Thunder Bird" and "Thunderbird" would come off "Chief Thunder Bird" (Henry Bess); they also name his wife,
  // Princess Thunder Bird, the Thunder Bird Trading Post and the thunderbird motif.
  // "support", "news", "store" and the other names of the site's own pages, and "fall" (a verb as often as a season),
  // are everyday words in an article: linking them put links where no reader expects one (2026-12-19).
  const INTERNAL_LINK_IGNORED_LABELS = new Set(["home", "about", "blog", "map", "maps", "page", "hill", "connecticut", "thunder bird", "thunderbird",
    "support", "news", "store", "shop", "cart", "checkout", "listen", "fall",
    // The home page's own title, inside the line that asks to be credited by it (About).
    "on this site - native long island"]);
  // One-word link names that are also the first word of other names: not linked when the next word is capitalised
  // (Oyster Bay, Cold Spring Harbor, Turtle Island, Deer Park, Gull Island, Adam Keawe, Manhattan Project, Poospatuck Creek).
  // "a deer", "the oyster", "Adam," and "In Manhattan," link as before (Jeremy, 2026-12-14: "Fix the eight listed").
  const INTERNAL_LINK_NOT_BEFORE_A_NAME = new Set(["oyster", "spring", "turtle", "deer", "gull", "eagle", "adam", "manhattan", "poospatuck", "poosepatuck"]);
  const INTERNAL_LINK_CURATED_ALIASES = Object.freeze({
    "lois-princess-nowedonah-hunter": ["Lois Hunter", "Lois Marie Hunter", "Princess Nowedonah"],
    "william-wallace-tooker": ["William Tooker", "Tooker"],
    "john-a-strong": ["John Strong"],
    "rev-paul-cuffee": ["Paul Cuffee", "Reverend Paul Cuffee"],
    "elizabeth-thunder-bird-haile-shinnecock": ["Elizabeth Haile", "Chee Chee"],
    "mary-rebecca-bunn-aunt-becky": ["Mary Rebecca Bunn", "Aunt Becky"],
    "stephen-talkhouse-pharoah": ["Stephen Talkhouse", "Talkhouse"],
    "chief-mahue-mayhew-of-unkechaug": ["Mahue", "Mahew", "Mayhew", "John Mahue"],
    // The spellings Brookhaven's records, Tooker and the Park Service study use for him.
    "tobacus-sachem-of-the-unkechaug": ["Tobacus", "Tobaccus", "Tobakus", "Tobackus", "Tobakes", "Tobaccas", "Tobackas", "Tobagus", "Tobaguss", "Sachem Tobacus", "Sachem Tobagus"],
    "papasaquin-montaukett-whaler": ["Papasaquin", "Papasoquon", "Papasequin"],
    // Strong's spellings of him; "Arthur" and "Artur" are left out (they also name English settlers).
    "artor-shinnecock-whaler": ["Artor", "Artow", "Arthor"],
    // Strong's and the Southampton clerks' spellings of him; Poaguamo is left out (a different man).
    "pongumo-shinnecock-sachem": ["Pongumo", "Pungamo", "Ponguamo", "Pongamo", "Pomguamo", "Pomgomo", "Pungumo", "Pomguama"],
    "wyancombone-montaukett-sachem": ["Wyancombone", "Wiancombone"],
    // His name and title as Strong, Stone and Laudin write them; Thunder Bird alone is left out (his wife
    // Princess Thunder Bird, the thunderbird motif, the trading post).
    "henry-bess-chief-thunder-bird": ["Henry Bess", "Henry Francis Bess", "Chief Thunder Bird", "Chief Thunderbird"],
    "richard-ward-unkechaug-sachem": ["Richard Ward"],
    "jacob-fowler-montaukett": ["Jacob Fowler"],
    // The town in the Oneida country and then in Wisconsin. "Brotherton" is left out (New Jersey had one too).
    "brothertown": ["Brothertown"],
    "cockenoe": ["Cockenow", "Cheekanoo", "Chekkonnow", "Cheknow", "Chegonoe"],
    "myth-of-the-thirteen-tribes": ["thirteen tribes myth", "13 tribes myth"],
    "language": ["Algonquian Language", "Algonquian place names", "Indigenous Languages of Long Island", "Algonquian Language and Place Names"],
    "indigenous-whaling-and-maritime-labor": ["Indigenous whaling", "Shinnecock whaling"],
    // Site 230's title became "Manhattan — Lenape Island and Native New York" (2026-12-14) and the bare name went with
    // it (titles are not split at a dash); Jeremy: "Yes, add it". "Manhattan Project" stays unlinked (not before a name).
    "manhattan": ["Manhattan"],
    "shinnecock-ancestral-land": ["Shinnecock"],
    "unkechaug-ancestral-land": ["Unkechaug"],
    // "Poospatuck Reservation (Unkechaug Nation)" since 2026-12-15; its title until then, and the names records use.
    "unkechaug-indian-reservation": ["Unkechaug Indian Reservation", "Unkechaug Reservation", "Poospatuck Reservation", "Poospatuck Indian Reservation", "Poosepatuck Reservation", "Poospatuck", "Poosepatuck"],
    "montaukett-ancestral-land": ["Montaukett"],
    "corchaug-ancestral-land": ["Corchaug"],
    "manhansett-ancestral-land": ["Manhansett"],
    "secatogue-ancestral-land": ["Secatogue"],
    // Recorded spellings that each place's own page lists ("Recorded forms include …"), so a mention in another
    // article links and its hover flies the map there. Left out: personal names (Momoweta, Warishone,
    // Nasseconset), forms the text treats as a different place (Conorasset, Schout, Nashaway), the Tiana myth,
    // artwork titles, and modern town names.
    "acombamack": ["Owenamchock", "Owenamchog"],
    "hashamomuk": ["Arshamomaque", "Hashamomuck"],
    "ashawagh": ["Ashawagk", "Ashwagh", "Ashawog"],
    "aspatuck-creek": ["Aspatuck"],
    "assups-neck": ["Assops", "Assups"],
    "awixa-creek": ["Awixa", "Aweeksa", "Cagoqunk", "Cagoqimk"],
    "canarsie": ["Canaresse"],
    "cantiague": ["Cantiagge"],
    "gowanus": ["Gowanes", "Gouwanes"],
    "kitchaminchok": ["Kitchaminchoke"],
    "manitou-hill": ["Mannatto", "Manetto"],
    "merrick-ancestral-land": ["Merriack", "Merioke", "Meracock", "Moroke", "Mericoke", "Mericock", "Merricock", "Marrocock", "Mercock", "Merikoke", "Meroke"],
    "nayack": ["Naieck", "Najack"],
    "nominick-hills": ["Nominick"],
    "noyack": ["Noyac"],
    "cachinncak-orawac-brook": ["Orawac"],
    "paumanack-eastern-long-island": ["Pommanocc"],
    "sumpawams-creek-babylon": ["Sampowams"],
    "setauket-ancestral-land": ["Setalcott", "Setaulcott"],
    "sunwicks-creek-astoria": ["Sunwicks"],
    "tatamuckatakis-great-neck-creek": ["Tantamuntatauket"],
    "unkawa-neck": ["Unkawa"],
    "warratta-neck": ["Waracto", "Warratta"],
    "warrasketuck-creek": ["Warrasketuck"],
    "speonk-neck-river-village": ["Waspeunk"],
    "weesuck": ["Achabachawesuck"],
    // Namke in Tobaccus's 1666 deed; Nanmicuke in the 1668/9 beach record; Nanmicake in Tooker's 1911 Matthabanks entry.
    "manowtassquot": ["Nanmicake", "Nanmicuke", "Namke", "Namkee", "Namcuke", "Namkey"],
    // The map's animals: plurals and common names in other articles link to each animal's page.
    "white-tailed-deer": ["white-tailed deer"],
    "eastern-box-turtle": ["box turtle", "box turtles"],
    "wild-turkey": ["turkeys", "wild turkey", "wild turkeys"],
    "american-black-duck": ["ducks", "black duck", "black ducks"],
    "american-eel": ["eels", "American eel"],
    "raccoon": ["raccoons"],
    "snakes": ["snakes"],
    "eastern-cottontail": ["rabbits", "cottontail", "cottontails"],
    "geese": ["Canada goose", "Canada geese"],
    "eastern-oyster": ["oysters", "chunkoo"],
    "quahog": ["quahogs", "quahaug", "hard clam", "hard clams"],
    "osprey": ["ospreys", "fish hawk", "fish hawks"],
    "eagle": ["eagles", "bald eagle", "bald eagles"],
    "crow": ["crows"],
    "gull": ["gulls", "herring gull", "herring gulls"],
    "dove": ["doves", "pigeons", "wild pigeons"],
    "quail": ["quails", "bobwhite"],
    "partridge": ["partridges"],
    "whip-poor-will": ["whippoorwill", "whippoorwills", "whip-poor-wills"]
  });

  // One cache per text transform; keys follow the actual text so edits are fresh.
  // Bound both entry count and input length to avoid retaining article bodies.
  function cachedDisplayText(cache, value, transform) {
    const key = String(value || "");
    if (cache.has(key)) return cache.get(key);
    const text = transform(value);
    if (key.length <= 4096) {
      if (cache.size >= 1500) cache.delete(cache.keys().next().value);
      cache.set(key, text);
    }
    return text;
  }

  function publicFacingWorkflowTextCleanup(value) {
    return String(value || "")
      .replace(/,\s*a public-safe way to explain ([^.]+?) without mapping private or sacred-use details/gi, ", a careful account of $1 while keeping sensitive place details private")
      .replace(/\ba public-safe way to explain\b/gi, "a careful account of")
      .replace(/\bpublic-safe way to explain\b/gi, "careful account of")
      .replace(/\bpublic-safe overview\b/gi, "public overview")
      .replace(/\bpublic safety note\b/gi, "Learning With Care")
      .replace(/\bpublic-safe note\b/gi, "note")
      .replace(/\bpublic-safe interpretation\b/gi, "careful interpretation")
      .replace(/\bpublic-safe context\b/gi, "public context")
      .replace(/\bpublic-safe approximate\b/gi, "approximate")
      .replace(/\bpublic-safe shell-deposit\b/gi, "carefully framed shell-deposit")
      .replace(/\bpublic-safety handling\b/gi, "careful handling")
      .replace(/\bpublic-safe\b/gi, "carefully framed")
      .replace(/\bsource-supported biography\b/gi, "sourced biography")
      .replace(/\bsource-supported place-name moment\b/gi, "sourced place-name moment")
      .replace(/\bsource-supported case\b/gi, "sourced case")
      .replace(/\bsource-supported\b/gi, "source-based")
      .replace(/\bTimi\?oara\b/g, "Timisoara")
      .replace(/\bThe entry preserves\b/g, "The name preserves")
      .replace(/\bwith inline footnotes for specific facts\b/gi, "with references for specific facts")
      .replace(/\bon this site knowledgebase\b/gi, "this knowledgebase")
      .replace(/\bthe entry avoids\b/gi, "the account avoids")
      .replace(/\bsource trails\b/gi, "source materials")
      .replace(/\bsource trail\b/gi, "source material")
      .replace(/\bwithout mapping private or sacred-use details\b/gi, "while keeping sensitive place details private");
  }

  function isBlockedRemoteImageUrl(value) {
    const raw = String(value || "").trim();
    if (!raw || raw.startsWith("/") || raw.startsWith("#")) return false;
    try {
      const url = new URL(raw, window.location.href);
      return BLOCKED_REMOTE_IMAGE_HOSTS.has(url.hostname.toLowerCase());
    } catch {
      return false;
    }
  }

  function safeExternalUrl(value) {
    const raw = String(value || "").trim();
    if (!raw) return "";
    try {
      const url = new URL(raw, window.location.href);
      if (url.protocol !== "http:" && url.protocol !== "https:") return "";
      if (url.username || url.password) return "";
      return url.href;
    } catch {
      return "";
    }
  }

  function baseClean(value, options = {}) {
    const convertImportedFootnotes = options.convertImportedFootnotes || (text => String(text || ""));
    const source = options.convertFootnotes === false ? String(value || "") : convertImportedFootnotes(value);
    let html = publicFacingWorkflowTextCleanup(source)
      .replace(/This map feature is imported from WP Go Maps but is not paired to a complete Directus listing yet\.?/gi, "")
      .replace(/This map feature is imported from WP Go Maps but is not paired to a Directus listing yet\.?/gi, "")
      .replace(/This map feature is imported from WP Go Maps but is not paired to (?:a complete )?[^.]*listing yet\.?/gi, "")
      .replace(/<script[\s\S]*?<\/script>/gi, "")
      .replace(/<style[\s\S]*?<\/style>/gi, "")
      .replace(/<noscript[\s\S]*?<\/noscript>/gi, "")
      .replace(BLOCKED_REMOTE_IMAGE_TAG_PATTERN, "")
      .replace(/&nbsp;/gi, " ")
      .replace(/\sdata-src=/gi, " src=");
    if (options.mode === "desktop") {
      html = html
        .replace(/<form[\s\S]*?<\/form>/gi, "")
        .replace(/<svg[\s\S]*?<\/svg>/gi, "")
        .replace(/\s+src=["']data:image\/gif[^"']*["']/gi, "")
        .replace(/\[(?!\d+\.)[^\]]+\]/g, "")
        .replace(/&#8211;/g, "-")
        .replace(/&#8216;|&#8217;|&rsquo;/g, "'")
        .replace(/&#8220;|&#8221;|&quot;/g, "\"")
        .replace(/&#038;|&amp;/g, "&")
        .replace(/&hellip;/g, "...")
        .replace(/\sdata-srcset=/gi, " srcset=");
    } else {
      html = html.replace(/\[[^\]]+\]/g, "");
    }
    return html;
  }

  function cleanHtml(value, options = {}) {
    const template = document.createElement("template");
    template.innerHTML = baseClean(value, options);
    // Imported centered labels are block headings, not inline bold prose.
    template.content.querySelectorAll("center").forEach(element => {
      const block = document.createElement(element.textContent.length < 160 && !element.querySelector("img, iframe") ? "h4" : "div");
      block.append(...element.childNodes);
      element.replaceWith(block);
    });
    if (options.mode === "desktop") cleanDesktopTemplate(template, options);
    else cleanMobileTemplate(template, options);
    structureArticleContent(template.content);
    return template.innerHTML;
  }

  function structureArticleContent(root) {
    root.querySelectorAll("table:not([class])").forEach(table => {
      let frame = table.parentElement;
      if (!frame?.classList.contains("article-table-scroll")) {
        frame = document.createElement("div");
        frame.className = "article-table-scroll";
        table.replaceWith(frame);
        frame.append(table);
      }
      frame.tabIndex = 0;
      frame.setAttribute("role", "region");
      frame.setAttribute("aria-label", "Article table; scroll horizontally for more columns");
    });
    // Isolate legacy inline photographs before paragraph reflow. An image in a
    // long paragraph otherwise prevents reflow and leaves nearby prose beside it.
    for (let img; (img = [...root.querySelectorAll("img")].find(node => !node.closest("figure")));) {
      let media = img;
      while (media.parentElement && /^(A|SPAN)$/.test(media.parentElement.tagName) &&
        !media.parentElement.textContent.trim() && media.parentElement.querySelectorAll("img").length === 1) media = media.parentElement;
      const figure = document.createElement("figure");
      const paragraph = media.closest("p");
      if (paragraph) {
        const before = document.createRange(), after = document.createRange();
        before.selectNodeContents(paragraph); before.setEndBefore(media);
        after.selectNodeContents(paragraph); after.setStartAfter(media);
        const lead = paragraph.cloneNode(false), tail = paragraph.cloneNode(false);
        lead.append(before.cloneContents()); tail.append(after.cloneContents());
        figure.append(media);
        const meaningful = node => node.textContent.trim() || node.querySelector("img,iframe,br");
        paragraph.replaceWith(...[lead, figure, tail].filter(node => node === figure || meaningful(node)));
      } else {
        media.replaceWith(figure);
        figure.append(media);
      }
    }
    // Older imports put both the image and its credit inside figcaption.
    root.querySelectorAll("figure figcaption").forEach(caption => {
      const figure = caption.closest("figure");
      caption.querySelectorAll("img").forEach(img => {
        let media = img;
        while (media.parentElement !== caption && !media.parentElement.textContent.trim()) media = media.parentElement;
        figure.insertBefore(media, caption);
      });
    });
    const blocks = /^(?:P|DIV|FIGURE|FIGCAPTION|H[1-6]|BLOCKQUOTE|UL|OL|LI|TABLE|HR|DETAILS|IFRAME)$/;
    // Preserve blank-line paragraph boundaries and separate loose dated entries.
    [root, ...root.querySelectorAll("blockquote, div:not([class])")].forEach(container => {
      let run = [];
      const flush = () => {
        if (!run.length) return;
        if (run.some(node => node.nodeType === 1 || node.textContent.trim())) {
          const paragraph = document.createElement("p");
          container.insertBefore(paragraph, run[0]);
          paragraph.append(...run);
        }
        run = [];
      };
      for (const node of [...container.childNodes]) {
        if (node.nodeType === 1 && blocks.test(node.tagName)) { flush(); continue; }
        if (node.nodeType === 1 && /^(STRONG|B|EM)$/.test(node.tagName) &&
          /^(?:\d{3,4}(?:\s*[-–]\s*\d{2,4})?$|\d+[.)]\s|(?:January|February|March|April|May|June|July|August|September|October|November|December)\s+\d)/.test(node.textContent.trim())) flush();
        if (node.nodeType === 3 && /\n\s*\n/.test(node.textContent)) {
          const parts = node.textContent.split(/\n\s*\n/);
          parts.forEach((part, index) => {
            const text = document.createTextNode(part);
            container.insertBefore(text, node);
            run.push(text);
            if (index < parts.length - 1) flush();
          });
          node.remove();
        } else run.push(node);
      }
      flush();
    });
    // A standalone bold label is a section heading, including legacy date labels.
    // Inline emphasis and complete bold sentences retain their paragraph role.
    root.querySelectorAll("p").forEach(paragraph => {
      const text = paragraph.textContent.trim(), label = paragraph.firstElementChild;
      if (!text || text.length >= 160 || paragraph.children.length !== 1 ||
        !label || !/^(STRONG|B)$/.test(label.tagName) || label.textContent.trim() !== text || /[.!?]$/.test(text)) return;
      const heading = document.createElement("h4");
      heading.append(...label.childNodes);
      paragraph.replaceWith(heading);
    });
    root.querySelectorAll("p, figcaption, h1, h2, h3, h4").forEach(block => {
      if (!block.textContent.trim() && !block.querySelector("img, iframe, br, a[href]")) block.remove();
    });
    // Reflow only unusually long prose, keeping every character and inline link.
    // Ranges preserve emphasis/footnotes; short author-written paragraphs stay intact.
    if (typeof Intl.Segmenter !== "function") return;
    const segmenter = new Intl.Segmenter("en", { granularity: "sentence" });
    root.querySelectorAll("p").forEach(paragraph => {
      const text = paragraph.textContent;
      if (text.length < 1100 || paragraph.querySelector("img, iframe, br, table, ul, ol")) return;
      const cuts = [0];
      for (const part of segmenter.segment(text)) {
        const end = part.index + part.segment.length;
        const prefix = text.slice(0, end);
        if (end - cuts.at(-1) >= 500 && text.length - end >= 180 &&
          !/\b(?:Mr|Mrs|Ms|Dr|Prof|St|Sgt|Det|Rev|Inc|[A-Z])\.\s*$/.test(part.segment) &&
          (prefix.match(/\(/g) || []).length === (prefix.match(/\)/g) || []).length &&
          !/^\s*\(/.test(text.slice(end))) cuts.push(end);
      }
      if (cuts.length === 1) return;
      cuts.push(text.length);
      const nodes = [];
      const walker = document.createTreeWalker(paragraph, NodeFilter.SHOW_TEXT);
      let length = 0;
      while (walker.nextNode()) { nodes.push({ node: walker.currentNode, start: length }); length += walker.currentNode.length; }
      const boundary = offset => {
        const item = nodes.find(item => offset <= item.start + item.node.length) || nodes.at(-1);
        return [item.node, offset - item.start];
      };
      const fragment = document.createDocumentFragment();
      for (let index = 1; index < cuts.length; index++) {
        const range = document.createRange();
        range.setStart(...boundary(cuts[index - 1]));
        range.setEnd(...boundary(cuts[index]));
        const part = paragraph.cloneNode(false);
        part.append(range.cloneContents());
        fragment.append(part);
      }
      paragraph.replaceWith(fragment);
    });
  }

  function cleanDesktopTemplate(template, options) {
    const allowedTags = options.allowedTags || DESKTOP_ALLOWED_TAGS;
    const allowedAttrs = options.allowedAttrs || DESKTOP_ALLOWED_ATTRS;
    const rewriteMediaUrl = options.rewriteMediaUrl || (value => value);
    const internalHref = options.internalHref || (() => "");
    const isMediaUrl = options.isMediaUrl || (() => false);
    const walker = document.createTreeWalker(template.content, NodeFilter.SHOW_ELEMENT);
    const unwrap = [];
    while (walker.nextNode()) {
      const element = walker.currentNode;
      if (!allowedTags.has(element.tagName)) {
        unwrap.push(element);
        continue;
      }
      for (const attr of [...element.attributes]) {
        if (!allowedAttrs.has(attr.name.toLowerCase())) element.removeAttribute(attr.name);
      }
      if (element.tagName === "IMG") {
        const src = element.getAttribute("src") || "";
        if (!src || src.startsWith("data:image/gif") || isBlockedRemoteImageUrl(src)) {
          element.remove();
          continue;
        }
        // The page may name a smaller copy of the picture for its panel; the viewer opens the file (data-full-src).
        const smaller = options.smallerImage?.(src);
        element.setAttribute("src", smaller ? smaller.url : rewriteMediaUrl(src));
        if (smaller) {
          element.setAttribute("data-full-src", rewriteMediaUrl(src));
          element.setAttribute("data-copy-width", String(smaller.width));
        }
        element.setAttribute("loading", "lazy");
        element.setAttribute("decoding", "async");
      }
      if (element.tagName === "IFRAME") {
        const src = element.getAttribute("src") || element.getAttribute("data-src") || "";
        if (!isPlayerAddress(src)) {
          element.remove();
          continue;
        }
        element.setAttribute("src", playerAddress(src));
        element.removeAttribute("data-src");
        element.setAttribute("loading", "lazy");
      }
      if (element.tagName === "A") {
        const rawHref = element.getAttribute("href");
        const href = /^#nli-ref-\d+-\d+$/.test(rawHref || "") ? rawHref : internalHref(rawHref);
        if (href) {
          element.setAttribute("href", href);
          element.removeAttribute("target");
          element.removeAttribute("rel");
        } else if (isMediaUrl(rawHref)) {
          const mediaHref = safeExternalUrl(rewriteMediaUrl(rawHref));
          if (mediaHref) element.setAttribute("href", mediaHref);
          else element.removeAttribute("href");
        } else {
          const externalHref = safeExternalUrl(rawHref);
          if (externalHref) element.setAttribute("href", externalHref);
          else element.removeAttribute("href");
          element.target = "_blank";
          element.rel = "noopener noreferrer";
        }
      }
    }
    for (const element of unwrap) element.replaceWith(...element.childNodes);
    widenPlayers(template.content);
  }

  function cleanMobileTemplate(template, options) {
    const allowedTags = options.allowedTags || DESKTOP_ALLOWED_TAGS;
    const allowedAttrs = options.allowedAttrs || DESKTOP_ALLOWED_ATTRS;
    const rewriteMediaUrl = options.rewriteMediaUrl || (value => value);
    const internalHref = options.internalHref || (() => "");
    const cleanImageUrl = options.cleanImageUrl || (value => String(value || ""));
    const walker = document.createTreeWalker(template.content, NodeFilter.SHOW_ELEMENT);
    const unwrap = [];
    while (walker.nextNode()) {
      const element = walker.currentNode;
      if (!allowedTags.has(element.tagName)) {
        unwrap.push(element);
        continue;
      }
      for (const attr of [...element.attributes]) {
        if (!allowedAttrs.has(attr.name.toLowerCase())) element.removeAttribute(attr.name);
      }
    }
    for (const element of unwrap) element.replaceWith(...element.childNodes);
    template.content.querySelectorAll("img").forEach(img => {
      const src = cleanImageUrl(img.getAttribute("src") || "");
      if (!src || isBlockedRemoteImageUrl(src)) img.remove();
      else {
        img.src = rewriteMediaUrl(src);
        img.loading = "lazy";
        img.decoding = "async";
      }
    });
    template.content.querySelectorAll("a").forEach(link => {
      const rawHref = link.getAttribute("href");
      const internal = /^#nli-ref-\d+-\d+$/.test(rawHref || "") ? rawHref : internalHref(rawHref);
      if (internal) {
        link.setAttribute("href", internal);
        link.removeAttribute("target");
        link.removeAttribute("rel");
        link.dataset.internalLink = "true";
      } else {
        const externalHref = safeExternalUrl(rawHref);
        if (externalHref) link.setAttribute("href", externalHref);
        else link.removeAttribute("href");
        link.target = "_blank";
        link.rel = "noopener noreferrer";
      }
    });
    template.content.querySelectorAll("iframe").forEach(frame => {
      const src = frame.getAttribute("src") || "";
      if (!isPlayerAddress(src)) frame.remove();
      else {
        if (playerAddress(src) !== src) frame.setAttribute("src", playerAddress(src));
        frame.loading = "lazy";
      }
    });
    widenPlayers(template.content);
  }

  function normalizeImportedText(value) {
    return String(value || "")
      .replace(/\\+(?=(?:&(?:quot|#0?39|apos|amp|nbsp|rsquo|lsquo|ldquo|rdquo);)|["'])/gi, "")
      .replace(/\\{2,}/g, "\\")
      .replace(/Ã‚Â /g, " ")
      .replace(/Ã‚/g, "")
      .replace(/Ã¢â‚¬â„¢|&#8217;|&rsquo;/g, "'")
      .replace(/Ã¢â‚¬Ëœ|&#8216;|&lsquo;/g, "'")
      .replace(/Ã¢â‚¬Å“|&#8220;|&ldquo;/g, "\"")
      .replace(/Ã¢â‚¬Â|&#8221;|&rdquo;/g, "\"")
      .replace(/Ã¢â‚¬â€œ|&#8211;/g, "-")
      .replace(/Ã¢â‚¬â€|&#8212;/g, "-")
      .replace(/&quot;/g, "\"")
      .replace(/&#0?39;|&apos;/g, "'")
      .replace(/&nbsp;/gi, " ")
      .replace(/&amp;/g, "&")
      .replace(/\s+([,.;:!?])/g, "$1")
      .replace(/\.{2,}/g, ".")
      .replace(/\s+/g, " ");
  }

  function convertImportedFootnotes(value, options = {}) {
    const escapeHtml = options.escapeHtml || (text => String(text || ""));
    const normalize = options.normalizeImportedText || normalizeImportedText;
    const source = String(value || "").split(/(\r?\n[ \t]*\r?\n)/)
      .map(part => /^\r?\n[ \t]*\r?\n$/.test(part) ? "\n\n" : normalize(part)).join("");
    return source.replace(/\[(\d+)\.\s*([^\]]{8,300})\]/g, (_, number, note) => {
      const cleanNote = escapeHtml(normalize(note).trim());
      return `<sup class="footnote-ref" title="${cleanNote}">${number}</sup>`;
    });
  }

  function stripHtml(value, options = {}) {
    const convert = options.convertImportedFootnotes || (text => String(text || ""));
    const prepared = convert(value)
      .replace(/This map feature is imported from WP Go Maps but is not paired to (?:a complete )?[^.]*listing yet\.?/gi, "")
      .replace(/<script[\s\S]*?<\/script>/gi, "")
      .replace(/<style[\s\S]*?<\/style>/gi, "")
      .replace(/<noscript[\s\S]*?<\/noscript>/gi, "")
      .replace(BLOCKED_REMOTE_IMAGE_TAG_PATTERN, "")
      .replace(/\[(caption|gallery|vc_|et_|wpsm|perfectpullquote)[^\]]*\]/gi, "")
      .replace(/\[\/(caption|gallery|vc_|et_|wpsm|perfectpullquote)\]/gi, "")
      .replace(/&nbsp;/gi, " ");
    // Plain map labels need whitespace cleanup, not an HTML document. Keep
    // the parser for markup and entities so its decoding behavior is unchanged.
    if (!/[<&]/.test(prepared)) return prepared.replace(/\s+/g, " ").trim();
    // A template parses without loading anything: markup in a plain detached
    // element still fetches every image it names (megabytes of article photos
    // when whole archives are reduced to text).
    const template = document.createElement("template");
    template.innerHTML = prepared;
    return template.content.textContent.replace(/\s+/g, " ").trim();
  }

  function publicCleanText(value, options = {}) {
    const normalize = options.normalizeImportedText || normalizeImportedText;
    const strip = options.stripHtml || stripHtml;
    const cleaned = normalize(value)
      .replace(/<script[\s\S]*?<\/script>/gi, " ")
      .replace(/<style[\s\S]*?<\/style>/gi, " ")
      .replace(/<noscript[\s\S]*?<\/noscript>/gi, " ")
      .replace(/<sup[\s\S]*?<\/sup>/gi, " ")
      .replace(/\[(?:caption|gallery|embed|video|audio|playlist|wpvideo|vc_[^\]]*|et_[^\]]*|wpsm[^\]]*)[^\]]*\]/gi, " ")
      .replace(/\[\/(?:caption|gallery|embed|video|audio|playlist|wpvideo|vc_[^\]]*|et_[^\]]*|wpsm[^\]]*)\]/gi, " ")
      .replace(/\[(\d+)\.\s*([^\]]{8,300})\]/g, " ");
    return publicFacingWorkflowTextCleanup(strip(cleaned))
      .replace(/This map feature is imported from WP Go Maps but is not paired to a complete Directus listing yet\.?/gi, "")
      .replace(/This map feature is imported from WP Go Maps but is not paired to a Directus listing yet\.?/gi, "")
      .replace(/\s+/g, " ")
      .trim();
  }

  function normalizedRepeatText(value) {
    if (value?.nodeType) {
      return String(value.textContent || "")
        .normalize("NFKD")
        .toLowerCase()
        .replace(/[\u2018\u2019]/g, "'")
        .replace(/[^a-z0-9]+/g, " ")
        .replace(/\s+/g, " ")
        .trim();
    }
    const template = document.createElement("template");
    template.innerHTML = String(value || "");
    return String(template.content?.textContent || template.textContent || "")
      .normalize("NFKD")
      .toLowerCase()
      .replace(/[\u2018\u2019]/g, "'")
      .replace(/[^a-z0-9]+/g, " ")
      .replace(/\s+/g, " ")
      .trim();
  }

  function repeatedTextMatch(left, right, options = {}) {
    const minimumLength = Math.max(20, Number(options.minimumLength || 36));
    const leftText = normalizedRepeatText(left);
    const rightText = normalizedRepeatText(right);
    if (!leftText || !rightText || Math.min(leftText.length, rightText.length) < minimumLength) return false;
    if (leftText === rightText) return true;
    const shorter = leftText.length <= rightText.length ? leftText : rightText;
    const longer = leftText.length > rightText.length ? leftText : rightText;
    return shorter.length >= 90
      && shorter.length / longer.length >= 0.94
      && longer.includes(shorter);
  }

  function safeRepeatedContentBlock(element) {
    if (!element?.matches?.("p, div, section, article, blockquote, li")) return false;
    return !element.querySelector("img, picture, video, audio, iframe, form, table, button, input, textarea, select, canvas, svg");
  }

  // A section whose text opens with its own title as a heading ("Long Indigenous presence" under
  // "Long Indigenous Presence") shows it once, as the section title. Desktop, phone web and the apps.
  function withoutLeadingTitleHeading(title, html) {
    const key = value => String(value || "").replace(/<[^>]+>/g, " ").replace(/&[a-z#0-9]+;/gi, " ")
      .toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
    const source = String(html || "");
    const match = source.match(/^\s*<h([1-6])\b[^>]*>([\s\S]*?)<\/h\1>\s*/i);
    return match && key(match[2]) && key(match[2]) === key(title) ? source.slice(match[0].length) : html;
  }

  // A place whose own text opens with the header's picture shows it once: the picture stays in the header, and the
  // text's caption, with its source links, goes under it. sections: [title, html, ...].
  function takeHeaderFigure(sections, headerUrl, rewriteUrl = url => url) {
    const pictureKey = url => String(url || "").match(/[0-9a-f]{8}-[0-9a-f-]{27}/i)?.[0] || String(url || "").replace(/[?#].*$/, "");
    const at = sections.findIndex(([, html]) => /<img\b/i.test(String(html || "")));
    const kept = { sections, captionHtml: "" };
    if (at < 0) return kept;
    const template = document.createElement("template");
    template.innerHTML = sections[at][1];
    const image = template.content.querySelector("img");
    const figure = image?.closest("figure");
    const caption = figure?.querySelector("figcaption");
    if (!caption || figure.querySelectorAll("img, video, iframe").length > 1) return kept;
    const own = image.getAttribute("data-full-src") || image.getAttribute("data-src") || image.getAttribute("src");
    if (!headerUrl || ![own, rewriteUrl(own)].some(url => pictureKey(url) === pictureKey(headerUrl))) return kept;
    figure.remove();
    if (!template.content.textContent.trim()) return kept;
    return {
      sections: sections.map((entry, index) => index === at ? [entry[0], template.innerHTML, ...entry.slice(2)] : entry),
      captionHtml: caption.innerHTML.trim()
    };
  }

  // A short text for a card, ended at a whole word.
  function wholeWords(text, limit) {
    const value = String(text || "").trim();
    if (value.length <= limit) return value;
    return `${value.slice(0, limit + 1).replace(/\s+\S*$/, "").replace(/[\s,;:.–—-]+$/, "")}…`;
  }

  // The article's own text: the class that lets its headings be drawn as the page's section headings
  // (shared-reading.css). Some articles start their headings one level lower.
  function articleTextClass(html) {
    return `section article-text${/<h[12]\b/i.test(String(html || "")) ? "" : " starts-at-h3"}`;
  }

  // A long article in parts: each section heading and what follows it goes into one .reading-part, which the page draws as
  // a card of its own (Jeremy, 2026-12-19: plain text under plain headings was "hard to look at since its wall of text").
  // The words, their order and their addresses stay as they were.
  function readingParts(html) {
    const source = String(html || "");
    if (!source.trim() || typeof document === "undefined") return source;
    const template = document.createElement("template");
    template.innerHTML = source;
    const root = template.content;
    const levels = root.querySelector("h1, h2") ? "h1, h2" : "h3";
    // The old website wrapped whole articles in a <div> that says nothing: its headings count as the article's own.
    for (let wrapped; (wrapped = [...root.children].find(child => child.matches("div:not([class], [id], [style])") && [...child.children].some(inner => inner.matches(levels))));) wrapped.replaceWith(...wrapped.childNodes);
    let part = null;
    [...root.childNodes].forEach(node => {
      const own = node.nodeType === 1 && node.matches("section, details.article-references");
      if (!part && node.nodeType === 3 && !node.data.trim()) return;
      // The header picture's own caption, with which some articles open, stays under that picture.
      if (!part && node.nodeType === 1 && node.matches("figure.content-caption") && !node.querySelector("img, video, iframe")) return;
      if (!part || own || node.nodeType === 1 && node.matches(levels)) {
        part = document.createElement("div");
        part.className = `reading-part${node.nodeType === 1 && node.matches(levels) && /^why\b.*\bmatters?$/i.test(node.textContent.trim()) ? " is-why" : ""}`;
        node.before(part);
      }
      part.append(node);
      if (own) part = null;
    });
    return template.innerHTML;
  }

  // A "Did you know?" card's answer in its open page: the fold-open question (<details class="public-faq-item">)
  // whose <summary> reads as the card's question, or as its answer_question where the article words it differently
  // (FAQ025); or, for a page with no such question, the heading named by answer_heading (FAQ026, the Whaling place).
  // Compared without case or punctuation; the page's question list if none matches. Desktop and the app pages open
  // it there (Jeremy, 2026-12-14: "Read answer" opened the top of the languages article).
  function faqAnswerItem(root, faq) {
    if (!root?.querySelectorAll || !faq) return null;
    const key = value => String(value || "").toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
    if (faq.answer_heading) {
      const heading = key(faq.answer_heading);
      const found = [...root.querySelectorAll("h2, h3, h4")].find(element => key(element.textContent) === heading);
      if (found) return found;
    }
    const wanted = key(faq.answer_question || faq.question);
    return [...root.querySelectorAll("details.public-faq-item")]
      .find(item => key(item.querySelector("summary")?.textContent) === wanted)
      || root.querySelector(".public-faq-section");
  }

  // A card's picture ("Did you know?", On This Date, a place to begin with) stands where the card opens its page: in the
  // answer or the dated moment itself. One that isn't in that part is put there, with its caption and credit (Jeremy,
  // 2026-12-16: "when you read answer the image isn't even in the article").
  // mediaMap: the site's own copies of WordPress pictures go by another name (the build's hash of their address).
  function cardPictureIn(root, card, mediaMap = {}) {
    const files = (card?.files || []).map(file => file.toLowerCase());
    for (const [address, copy] of files.length ? Object.entries(mediaMap) : []) {
      if (files.some(file => address.toLowerCase().includes(file))) files.push(copy.split("/").pop().toLowerCase());
    }
    return [...root?.querySelectorAll?.("img") || []].find(image => {
      const source = `${image.getAttribute("data-full-src") || ""} ${image.getAttribute("src") || ""}`.toLowerCase();
      return source.includes(String(card?.image || "\n")) || files.some(file => source.includes(file));
    }) || null;
  }

  function showCardPicture(target, card, mediaMap) {
    if (!target || !card?.image) return null;
    // A heading's part runs to the next heading.
    const isHeading = /^H\d$/.test(target.tagName);
    const part = [];
    for (let next = isHeading && target.nextElementSibling; next && !/^H\d$/.test(next.tagName); next = next.nextElementSibling) part.push(next);
    for (const element of isHeading ? part : [target]) {
      const shown = cardPictureIn({ querySelectorAll: () => [...(element.matches("img") ? [element] : []), ...element.querySelectorAll("img")] }, card, mediaMap);
      if (shown) return shown;
    }
    const figure = document.createElement("figure");
    figure.className = "content-caption card-picture";
    const image = document.createElement("img");
    Object.assign(image, { className: "card-picture-image", alt: card.alt || "", width: card.width, height: card.height, decoding: "async", src: card.image });
    const caption = document.createElement("figcaption");
    caption.textContent = card.caption || "";
    figure.append(image, caption);
    const body = target.querySelector(".historic-moment-body, .timeline-body");
    if (isHeading) target.after(figure);
    else if (target.tagName === "DETAILS") target.querySelector("summary").after(figure);
    // A moment's title is the first line of its text.
    else if (body?.firstElementChild?.matches("p:has(> strong:only-child)")) body.firstElementChild.after(figure);
    else (body || target).prepend(figure);
    return image;
  }

  // The picture of a place to begin with was pressed: its page goes to that picture, looked for again as the place's
  // moments arrive, until the visitor scrolls.
  function goToCardPicture(root, card, mediaMap, stillOpen) {
    let touched = false;
    ["wheel", "touchstart"].forEach(type => root.addEventListener(type, () => { touched = true; }, { once: true, passive: true }));
    [0, 500, 1300, 2600].forEach(delay => setTimeout(() => {
      if (!touched && stillOpen()) cardPictureIn(root, card, mediaMap)?.scrollIntoView({ block: "center" });
    }, delay));
  }

  // Content editors often keep a short summary and repeat it as the first rich-text
  // block. Render the summary once, and remove only an identical leading block or
  // an immediately adjacent duplicate. Repeated references later in an article are
  // intentionally preserved because they may carry legitimate historical context.
  function removeRepeatedContent(value, options = {}) {
    const html = String(value || "");
    if (!html) return "";
    const template = document.createElement("template");
    template.innerHTML = html;
    const root = template.content;
    const leadTexts = (Array.isArray(options.leadTexts) ? options.leadTexts : [options.leadText])
      .map(normalizedRepeatText)
      .filter(Boolean);

    const firstElement = [...root.children].find(element => normalizedRepeatText(element).length > 0);
    if (firstElement && safeRepeatedContentBlock(firstElement)) {
      const firstText = normalizedRepeatText(firstElement);
      if (leadTexts.some(lead => repeatedTextMatch(firstText, lead, options))) firstElement.remove();
    }

    if (options.removeAdjacent !== false) {
      const removeAdjacentRepeats = parent => {
        let previous = null;
        for (const child of [...parent.children]) {
          removeAdjacentRepeats(child);
          if (!safeRepeatedContentBlock(child)) {
            previous = null;
            continue;
          }
          const text = normalizedRepeatText(child);
          if (!text) continue;
          if (previous && repeatedTextMatch(previous, text, options)) {
            child.remove();
            continue;
          }
          previous = text;
        }
      };
      removeAdjacentRepeats(root);
    }
    return template.innerHTML.trim();
  }

  function sourceReferences(item = {}) {
    const sources = Array.isArray(item?.source_list)
      ? item.source_list.filter(source => source?.title || source?.citation || source?.url)
      : [];
    const biographyCitation = publicCleanText(item?.biography_source_citation || "");
    if (!sources.length && biographyCitation) {
      return [{ title: "Sources", citation: biographyCitation, url: item?.source_url || "" }];
    }
    if (!sources.length && item?.source_url) return [{ title: "Source", url: item.source_url }];
    return sources;
  }

  // What a place or article uses from a source: the source's own citation, and the pages used here. Our note on the pairing
  // names the pages among words meant for ourselves ("exact page review needed"), so only the numbers are taken from it, and
  // none that belong to another book it names. An article in a journal we list as a whole keeps its own author and title.
  const VOLUME = String.raw`(?:\bvol(?:ume|\.)\s*[ivxlc\d]+,?\s*(?:no\.\s*\d+,?\s*)?(?:\([^)]{3,24}\),?\s*)?)?`;
  const PAGES = new RegExp(VOLUME + String.raw`(?:\b(?:PDF|printed)\s+)?\bpp?\.\s*\d+(?:\s*[-–]\s*\d+)?(?:(?:,\s*and|,|\s+and)\s+(?!1[5-9]\d\d\b|20\d\d\b)\d+(?:\s*[-–]\s*\d+)?)*`, "gi");
  const PAGES_START = new RegExp(String.raw`[,;:]?\s+` + VOLUME + String.raw`(?:PDF |printed )?pp?\.\s*(?=\d)`, "i");
  function sourceCitation(source = {}, note = "", citation = "") {
    const own = /Tooker/.test(`${source.author || ""} ${source.title || ""}`) ? note : note.split(/\bTooker\b/)[0];
    const pages = [...new Set((own.match(PAGES) || []).map(page => page.replace(/\s*[-–]\s*/g, "–").replace(/\.(?=\d)/g, ". ").trim()))];
    if (!pages.length || !citation) return citation;
    const journal = String(source.title || ""), before = own.slice(0, own.search(PAGES)).replace(/[\s,;:]+$/, "");
    if (/\b(?:Journal|Forum|Bulletin)\b/.test(journal) && before.endsWith(journal) && before.length > journal.length + 12 && !/\b(?:supports?|source|cited|entry|discuss\w*)\b/i.test(before)) return `${before}, ${pages.join("; ")}.`;
    const work = citation.split(PAGES_START)[0].replace(/[\s.,;:]+$/, "");
    return work.length > 12 ? `${work}, ${pages.join("; ")}.` : citation;
  }

  function sourceReferenceHtml(source = {}, options = {}) {
    const escape = options.escapeHtml || (value => String(value ?? ""));
    const cleanText = options.cleanText || (value => publicCleanText(value));
    const title = source?.title || source?.citation || "Reference";
    const kind = String(source?.source_type || "").replace(/_/g, " ").replace(/\bplacename\b/, "place-name").replace(/^[a-z]/, letter => letter.toUpperCase());
    const type = [kind, source?.year].filter(Boolean).join(" - ");
    const context = cleanText(source?.citation_context || "");
    const citation = cleanText(source?.citation || "");
    const body = sourceCitation(source, context, citation);
    const sourceUrl = safeExternalUrl(source?.url);
    const titleHtml = sourceUrl
      ? `<a href="${escape(sourceUrl)}" target="_blank" rel="noopener noreferrer">${escape(title)}</a>`
      : escape(title);
    return `
        <article class="source-reference-card" tabindex="-1" data-source-names="${escape([source?.author, source?.year, title].map(value => String(value ?? "")).join("|"))}" data-source-for="${escape(context)}">
          <strong>${titleHtml}</strong>
          ${type ? `<span>${escape(type)}</span>` : ""}
          ${body ? `<p>${escape(body)}</p>` : ""}
        </article>
      `;
  }

  function sourceReferenceTextHtml(value, options = {}) {
    const escape = options.escapeHtml || (text => String(text ?? ""));
    const text = String(value || "");
    const urlPattern = /(https?:\/\/[^\s<>"']+)/gi;
    let cursor = 0;
    let html = "";
    for (const match of text.matchAll(urlPattern)) {
      html += escape(text.slice(cursor, match.index)).replace(/\r?\n/g, "<br>");
      // The sentence's own full stop, comma or closing bracket is not part of the address.
      let url = match[0].replace(/[.,;:!?”’]+$/, "");
      if (url.endsWith(")") && !url.includes("(")) url = url.slice(0, -1);
      html += `<a class="timeline-source-link" href="${escape(url)}" target="_blank" rel="noreferrer"${options.shortLinks ? ` title="${escape(url)}"` : ""}>${escape(options.shortLinks ? url.replace(/^https?:\/\/(?:www\.)?([^/?#]+).*$/i, "$1") : url)}</a>`;
      cursor = Number(match.index) + url.length;
    }
    html += escape(text.slice(cursor)).replace(/\r?\n/g, "<br>");
    return html;
  }

  function sourcesEvidenceHtml(item = {}, options = {}) {
    item = window.NLI_LAND_HISTORY?.withSources(item, window.NLI_LAND_HISTORY_DATA) || item;
    const escape = options.escapeHtml || (value => String(value ?? ""));
    const sources = Array.isArray(options.sources) ? options.sources : sourceReferences(item);
    const limit = Math.max(1, Number(options.limit || 12));
    const metaClass = options.metaClass || "article-meta";
    const editedLabel = options.editedLabel || "";
    const renderSource = typeof options.sourceReferenceHtml === "function"
      ? options.sourceReferenceHtml
      : source => sourceReferenceHtml(source, options);
    const notes = articleFootnotes(item);
    // Reference lists written into the article's own text, moved here so the page ends with its references.
    const contentReferences = (Array.isArray(options.contentReferences) ? options.contentReferences : [])
      .filter(part => String(part?.html || "").trim())
      .map(part => `${/^(?:references?|sources?)$/i.test(part.title || "") ? "" : `<h4>${escape(part.title)}</h4>`}<div class="section-content content-references">${part.html}</div>`)
      .join("");
    return `
        <section class="section sources-section">
          ${contentReferences && !notes.length && !sources.length ? `<h3>References</h3>${contentReferences}` : ""}
          ${notes.length ? `<h3>References</h3>${contentReferences}<ol class="article-footnotes">${notes.map(note => `
            <li id="${escape(note.id)}" tabindex="-1" value="${note.number}">
              <span>${escape(note.citation)}</span>
              ${note.url ? `<a href="${escape(note.url)}" target="_blank" rel="noopener noreferrer">Read source</a>` : ""}
              <a class="article-footnote-return" href="#${escape(note.id.replace('nli-ref-', 'nli-cite-'))}" aria-label="Return to passage ${note.number}">↩ Return to passage</a>
            </li>`).join("")}</ol>` : ""}
          ${sources.length && !notes.length ? `
            <h3>References</h3>${contentReferences}
            <div class="source-reference-list">
              ${sources.slice(0, limit).map(renderSource).join("")}
            </div>
          ` : ""}
          <p class="${escape(metaClass)}">Last edited: ${escape(editedLabel)}. Sources and entries are periodically reviewed.</p>
        </section>
      `;
  }

  // Every information section says where it comes from, or points to the page's References (Jeremy, 2026-12-19: "make sure
  // ... information sections have citations and references for where the information was found or at least a link to
  // footnote in the section"). A section's own notes are written out under it. A section without one names a reference only
  // where that is certain: the text names its author, or the record says the reference is for the place's name. Otherwise
  // it points to the page's list. Run again when the references arrive later, or the page is drawn again.
  const NO_SOURCE_LINE = /^(?:visit respectfully|why\b.*\bmatters?|references?|sources?|photographs?|gallery|images?|videos?|oral history|questions visitors ask|adopt|support|comments?|related|sites connected)/i;
  // An author is named where the words say so ("Tooker recorded", "by Gaynell Stone", "Strong (1997)"): "Stone tools" names nobody.
  const BODY_AUTHOR = /\b(?:Society|Librar(?:y|ies)|Department|Museum|Town|County|State|Office|Committee|Nation|University|College|Press|Service|Commission|Bureau|Survey|Association|Foundation|Center|Council|Agency|Institut\w+|Star|Times|News\w*|Eagle|Magazine|Archives?|Congress|Court|Government|Fisheries|Project|Company|Inc|Wikipedia|Contributors|Staff|Islands?|Indians?|Tribal|Tribe|Preservation|Records?|Historical|Reservation|Church|Village|History|Papers|House|Family|Trustees)\b/i;
  const AUTHOR_DOES = "(?:['’]s?\\b|,? \\(?\\d{4}|,? (?:also |later |first |further |even )?(?:writes?|wrote|records?|recorded|says?|said|notes?|noted|reports?|reported|lists?|listed|explains?|explained|interprets?|interpreted|rejects?|rejected|identif\\w+|suggests?|suggested|gives?|gave|calls?|called|describes?|described|translates?|translated|connects?|connected|places|placed|states?|stated|argues?|argued|believe[ds]?|thought|links?|linked|derives?|derived|treats?|quotes?|quoted|points|relates?|discusses|discussed|locates?|located|compares?|compared|adds?|added|cites?|cited|offers?|offered|found|finds))";
  function namesAuthor(text, family, given) {
    const name = family.replace(/[^\p{L}'’-]/gu, "");
    if (name.length < 4) return false;
    const before = given ? `(?:\\b${given} (?:[A-Z]\\w*\\.? ){0,2}|\\b(?:[Bb]y|[Aa]ccording to|[Tt]o|[Ii]n|[Ff]rom|[Aa]s|[Ss]ee) )` : "\\b(?:[Bb]y|[Aa]ccording to|[Ss]ee) ";
    return new RegExp(`${before}${name}\\b(?! (?:tools?|[A-Z]))`, "u").test(text) || new RegExp(`\\b${name}${AUTHOR_DOES}`, "u").test(text);
  }
  function citeSections(root, options = {}) {
    if (!root?.querySelector) return 0;
    foldMoments(root);
    listMomentSources(root, options);
    root.querySelectorAll(".section-sources").forEach(line => line.remove());
    const list = root.querySelector(".sources-section");
    const cards = [...(list?.querySelectorAll(".source-reference-card") || [])];
    const numbered = list?.querySelector(".article-footnotes li");
    if (!cards.length && !numbered && !list?.querySelector(".content-references")) return 0;
    const escape = options.escapeHtml || (value => String(value ?? "").replace(/[&<>"]/g, sign => `&#${sign.charCodeAt(0)};`));
    const known = cards.map((card, index) => {
      card.id = `nli-source-${index + 1}`;
      const [author, year, title] = (card.dataset.sourceNames || "").split("|");
      const first = BODY_AUTHOR.test(author || "") ? "" : (author || "").replace(/\(?\b(?:Jr|Sr|eds?|editors?|comp|trans)\b\.?\)?/g, "").split(/;|\band\b|&/)[0].trim();
      const [last, rest] = first.includes(",") ? first.split(",") : [first.split(/\s+/).pop(), first];
      const family = last.trim(), given = (rest || "").trim().split(/\s+/)[0].replace(/[^\p{L}'’-]/gu, "");
      return { index: index + 1, title, year, label: [family.length > 2 ? family : title, year].filter(Boolean).join(", "), family, given: given.length > 2 && given !== family ? given : "", forName: /\b(?:name|names|forms?|meaning|derivation|translat|interpret|spelling)/i.test(card.dataset.sourceFor || "") };
    });
    const link = (one, words = one.label) => `<a href="#nli-source-${one.index}" title="${escape(one.title)}">${escape(words)}</a>`;
    let written = 0;
    for (const section of root.querySelectorAll(".section[data-content-section-field], .reading-part:not(.is-why)")) {
      const heading = section.querySelector("h3, h2")?.textContent.trim() || "", body = section.matches(".reading-part") ? section : section.querySelector(".section-content");
      const text = (body?.textContent || "").replace(/\s+/g, " ").trim();
      if (!body || NO_SOURCE_LINE.test(heading) || text.length < 60 || section.querySelector("sup.article-footnote")) continue;
      // Some sections link whole citations in their own text.
      if ([...body.querySelectorAll("a[href^='http']")].some(link => link.textContent.trim().length > 60)) continue;
      const button = section.querySelector(":scope > [data-timeline-source-info]"), own = button?.dataset.sourceReference || "";
      let html = "";
      section.classList.toggle("is-cited", Boolean(own) && own.length <= 300);
      if (own.length > 300) continue;
      if (own) html = `Source: ${sourceReferenceTextHtml(own, { escapeHtml: escape })}`;
      else {
        const naming = section.dataset.contentSectionField === "translation_content";
        // Two references by one author: the one whose year the words give, or neither.
        const told = known.filter(one => namesAuthor(text, one.family, one.given));
        const named = known.filter(one => (naming && one.forName) || (told.includes(one) && (told.filter(other => other.family === one.family).length === 1 || (one.year && text.includes(one.year)))));
        html = named.length ? `Source${named.length > 1 ? "s" : ""}: ${named.slice(0, 4).map(one => link(one)).join("; ")}`
          : `Sources: ${known.length ? link(known[0], "see this page’s references") : `<a href="#nli-sources">see this page’s references</a>`}`;
      }
      const line = document.createElement("p");
      line.className = "section-sources";
      line.innerHTML = html;
      if (body === section) section.append(line);
      else body.after(line);
      written++;
    }
    if (list) list.id = "nli-sources";
    return written;
  }

  // A long list of Historic Moments stands by period, with a row of periods to jump to (Jeremy, 2026-12-21: "fix all";
  // Montaukett's 169 moments were one list 220 screens long). A long period opens on a few key moments, chosen by reading
  // them (what Native people did and said first), and "Show all" opens the rest in their order. The folded ones are still
  // found by the browser's own search. Short pages and biographies' paths stay as they are.
  const MOMENT_PERIODS = [[1600, "Before 1600"], [1700, "1600s"], [1800, "1700s"], [1900, "1800s"], [1950, "1900–1949"], [2000, "1950–1999"], [2101, "2000s"], [Infinity, "Undated"]];
  const LONG_LIST = 12, LONG_PERIOD = 6;
  const KEY_MOMENTS = new Set([
    52, 1483, 55, 2139, 2228, 61, 2601, 63, 2721, 2606, 1463, 1554, 65, 2464, 2718, 66, 2730, 1585, 2495, 74, 77, 80,
    1487, 2028, 110, 2244, 2245, 2248, 2212, 2205, 2216, 2257, 2259, 2729, 2165, 909, 2025, 2027, 2430, 132, 133, 1519, 134, 136, 171, 1459, 2206,
    2150, 2151, 2426, 272, 2334, 2233, 2073, 1938, 2344, 2126, 2089, 2726, 2727, 2268, 1461, 2283, 2364, 2144, 2004, 1927, 2012,
    2363, 149, 1959, 2200, 2644, 2770, 1966, 1971, 1973, 2829, 2516, 2715, 1475, 334, 2132, 1466, 2528, 1560, 152, 154, 2846, 2817,
    2049, 2067, 2106, 1923, 2231, 2322, 2241, 2024, 1262, 1265, 2069, 2077, 491, 2060, 2068, 2479, 507, 2066, 2475, 2053, 2596, 2465,
    1907, 2637, 1908, 2059, 2781, 2070, 2111, 2074, 2685, 2303, 2082, 2076, 2239, 2305, 301, 2739, 2431, 305, 315, 314, 2421, 2270,
    1470, 2758, 2454, 2760, 2763, 2766, 2768
  ]);
  const openPeriods = new Set();
  function setPeriod(period, open) {
    period.querySelectorAll(":scope > [data-moment-more]").forEach(moment => open ? moment.removeAttribute("hidden") : moment.setAttribute("hidden", "until-found"));
    const button = period.querySelector(":scope > .moment-period-toggle");
    if (button) {
      button.setAttribute("aria-expanded", String(open));
      button.textContent = open ? "Show fewer" : `Show all ${period.dataset.count} moments`;
    }
    openPeriods[open ? "add" : "delete"](period.dataset.period);
  }
  function revealMoment(moment) {
    const period = moment?.hasAttribute?.("hidden") && moment.closest(".moment-period");
    if (period) setPeriod(period, true);
    return moment;
  }
  function foldMoments(root) {
    for (const list of root.querySelectorAll(".section-history-moments > :is(.historic-moments, .timeline):not(.is-long)")) {
      const moments = [...list.children].filter(moment => moment.hasAttribute("data-moment-year"));
      if (moments.length <= LONG_LIST) continue;
      const groups = new Map();
      for (const moment of moments) {
        const year = moment.dataset.momentYear === "" ? 9999 : Number(moment.dataset.momentYear);
        const label = MOMENT_PERIODS.find(([before]) => year < before)[1];
        if (!groups.has(label)) groups.set(label, []);
        groups.get(label).push(moment);
      }
      const jumps = document.createElement("nav");
      jumps.className = "moment-periods";
      jumps.setAttribute("aria-label", "Jump to a period");
      list.classList.add("is-long");
      for (const [label, group] of groups) {
        const period = document.createElement("div"), heading = document.createElement("h4"), jump = document.createElement("button");
        period.className = "moment-period";
        period.dataset.period = `${moments[0].dataset.eventId}:${label}`;
        period.dataset.count = group.length;
        heading.textContent = label;
        jump.type = "button";
        jump.dataset.momentPeriod = period.dataset.period;
        jump.innerHTML = `${label} <span>${group.length}</span>`;
        jump.setAttribute("aria-label", `${label}, ${group.length} ${group.length === 1 ? "moment" : "moments"}`);
        jumps.append(jump);
        period.append(heading, ...group);
        list.append(period);
        if (group.length <= LONG_PERIOD) continue;
        const key = group.filter(moment => KEY_MOMENTS.has(Number(moment.dataset.eventId)));
        const shown = new Set(key.length ? key : group.slice(0, 3));
        group.forEach(moment => { if (!shown.has(moment)) moment.dataset.momentMore = ""; });
        const more = document.createElement("button");
        more.type = "button";
        more.className = "moment-period-toggle";
        period.append(more);
        setPeriod(period, openPeriods.has(period.dataset.period));
      }
      list.before(jumps);
    }
  }

  // Who wrote a source, when it is a Native person or Nation (each Nation as the writer's own page here gives it). A new
  // name goes in only when a page of ours, or the writer, says which Nation. The work's first words are its author.
  const NATIVE_WRITERS = [
    ["Shinnecock", /^(?:Princess Nowedonah|Lois (?:Marie|M\.|“?Princess)[^,]*(?:Hunter|Nowedonah)|David (?:Bunn )?Martine|Elizabeth (?:Thunder ?Bird )?Haile|Princess Chee Chee|Wickham Cuffee|Alice (?:Osceola )?(?:Bunn )?Martinez|Kelly Dennis|Beverly Jensen|Josephine Smith|Shane Weeks|Harriett (?:Crippen )?Gumbs|Shinnecock (?:Indian )?(?:Nation|Powwow|Pow Wow|Environmental|Portrait Project))/],
    ["Unkechaug", /^(?:(?:Chief )?Harry (?:B\. )?Wallace|Donald Treadwell|Unkechaug (?:Indian )?Nation)/],
    ["Montaukett", /^(?:Sandi Brewster-Walker|Olivia Ward Bush|Montaukett Indian Nation)/],
    ["Matinecock", /^Matinecock Tribal Nation/],
    ["Mohegan", /^(?:Sams?on Occ[ou]m|(?:Joanna Brooks, ed\.,? )?The Collected Writings of Samson Occom)/],
    ["Narragansett, of Brothertown", /^Thomas Commuck/]
  ];
  const nativeWriter = work => (NATIVE_WRITERS.find(([, name]) => name.test(work)) || [""])[0];

  // Every work the page's Historic Moments rest on, in its References: each once, with the moments it is cited for (the
  // moments' own "Source" buttons keep theirs), Native writers and Nations first. Drawn again whenever the moments are.
  function listMomentSources(root, options = {}) {
    const section = root.querySelector(".sources-section");
    if (!section) return 0;
    section.querySelector(".moment-sources")?.remove();
    const escape = options.escapeHtml || (value => String(value ?? "").replace(/[&<>"]/g, sign => `&#${sign.charCodeAt(0)};`));
    const works = new Map();
    for (const button of root.querySelectorAll(".section-history-moments [data-event-id] > .timeline-source-info[data-source-reference]")) {
      const moment = button.parentElement, date = moment.querySelector(".historic-moment-date, .timeline-year")?.textContent.trim() || "moment";
      for (const piece of button.dataset.sourceReference.split(/\n\n(?=\d+\. )/)) {
        const text = piece.replace(/^\d+\. (?=\D)/, "").trim();
        if (!text || /^(?:Source details are being|Connected source:)/.test(text)) continue;
        const work = text.split(/,? pp?\. ?(?=[\divxl])|\n|\s\(?(?=https?:)/)[0].replace(/[\s,.;]+$/, "");
        const key = work.toLowerCase().replace(/[^\p{L}\d]+/gu, " ").trim();
        if (!works.has(key)) works.set(key, { work, uses: [] });
        works.get(key).uses.push({ id: moment.dataset.eventId, date, text, rest: text.slice(work.length).replace(/^[\s,.;]+/, "") });
      }
    }
    if (!works.size) return 0;
    const to = use => `<a href="#nli-moment-${escape(use.id)}">${escape(use.date)}</a>`;
    const block = document.createElement("div");
    block.className = "moment-sources";
    const list = some => `<ul>${some.sort((a, b) => a.work.replace(/^\W+/, "").localeCompare(b.work.replace(/^\W+/, "")))
      .map(({ work, uses, nation }) => {
        const who = nation ? `<span class="moment-source-nation">${escape(nation)}</span> ` : "";
        return uses.length === 1
          ? `<li class="moment-source">${who}${sourceReferenceTextHtml(uses[0].text, { escapeHtml: escape, shortLinks: true })} <span>For ${to(uses[0])}</span></li>`
          : `<li class="moment-source">${who}${escape(work)}<ul>${uses.map(use => `<li>${to(use)}${use.rest ? `: ${sourceReferenceTextHtml(use.rest, { escapeHtml: escape, shortLinks: true })}` : ""}</li>`).join("")}</ul></li>`;
      }).join("")}</ul>`;
    const all = [...works.values()].map(work => ({ ...work, nation: nativeWriter(work.work) }));
    const own = all.filter(work => work.nation), others = all.filter(work => !work.nation);
    block.innerHTML = `<h4>Sources of the Historic Moments</h4>${own.length ? `<h5>By Native writers and Nations</h5>${list(own)}` : ""}${own.length && others.length ? "<h5>Other sources</h5>" : ""}${others.length ? list(others) : ""}`;
    const folded = section.querySelector("details.article-references");
    if (folded) folded.append(block);
    else {
      const last = section.lastElementChild;
      if (last?.matches("p")) last.before(block); else section.append(block);
      if (!section.querySelector("h3")) block.insertAdjacentHTML("beforebegin", "<h3>References</h3>");
    }
    return works.size;
  }

  // Presses are heard here, not on the buttons: the website's Back puts a page's saved text back without its listeners.
  if (typeof document !== "undefined" && document.addEventListener) {
    document.addEventListener("beforematch", event => revealMoment(event.target?.closest?.("[data-moment-more]")));
    document.addEventListener("click", event => {
      const pressed = event.target?.closest?.('.moment-period-toggle, [data-moment-period], a[href^="#nli-moment-"]');
      if (!pressed) return;
      event.preventDefault();
      event.stopImmediatePropagation();
      if (pressed.matches(".moment-period-toggle")) {
        const period = pressed.closest(".moment-period"), open = pressed.getAttribute("aria-expanded") !== "true";
        setPeriod(period, open);
        if (!open) period.scrollIntoView({ block: "start" });
      } else if (pressed.dataset.momentPeriod) {
        const section = pressed.closest(".section-history-moments");
        [...section.querySelectorAll(".moment-period")].find(period => period.dataset.period === pressed.dataset.momentPeriod)?.scrollIntoView({ block: "start" });
      } else {
        const page = pressed.closest(".sources-section")?.parentElement?.closest(".reading-page") || document;
        const moment = revealMoment(page.querySelector(`.section-history-moments [data-event-id="${CSS.escape(pressed.getAttribute("href").slice(12))}"]`));
        moment?.scrollIntoView({ block: "start" });
      }
    }, true);
  }

  function articleFootnotes(item = {}) {
    if (typeof document === "undefined") return [];
    const template = document.createElement("template");
    template.innerHTML = Object.entries(item).filter(([key, value]) =>
      (key.endsWith("_content") || key === "content") && typeof value === "string"
    ).map(([, value]) => value).join("\n");
    const notes = new Map();
    template.content.querySelectorAll("sup.article-footnote a").forEach(link => {
      const id = (link.getAttribute("href") || "").slice(1);
      const match = id.match(/^nli-ref-\d+-(\d+)$/);
      const citation = publicCleanText(link.getAttribute("title") || "");
      if (!match || !citation || notes.has(id)) return;
      notes.set(id, { id, number: Number(match[1]), citation, url: safeExternalUrl(link.getAttribute("data-source-url")) });
    });
    return [...notes.values()].sort((a, b) => a.number - b.number);
  }

  // Keep citations inside the open reader without changing the map's route.
  const articleFootnoteOrigins = new WeakMap();
  if (typeof document !== "undefined" && document.addEventListener) {
    document.addEventListener("click", event => {
      const link = event.target?.closest?.('a[href^="#nli-ref-"], a[href^="#nli-cite-"], a[href^="#nli-source"]');
      if (link?.getAttribute("href").startsWith("#nli-source")) {
        const entry = document.querySelector(link.getAttribute("href"));
        if (!entry) return;
        event.preventDefault();
        event.stopImmediatePropagation();
        // The list is folded on most pages.
        for (let parent = entry; parent; parent = parent.parentElement) if (parent.tagName === "DETAILS") parent.open = true;
        if (entry.matches(".sources-section")) entry.querySelectorAll("details").forEach(fold => { fold.open = true; });
        entry.scrollIntoView({ block: entry.matches(".sources-section") ? "start" : "center", behavior: "auto" });
        entry.focus({ preventScroll: true });
        return;
      }
      const match = link?.getAttribute("href")?.match(/^#nli-(ref|cite)-(\d+-\d+)$/);
      if (!match) return;
      const reference = document.getElementById(`nli-ref-${match[2]}`);
      const origin = reference && articleFootnoteOrigins.get(reference);
      const target = match[1] === "ref" ? reference
        : origin?.isConnected ? origin : document.querySelector(`sup.article-footnote a[href="#nli-ref-${match[2]}"]`);
      if (!target) return;
      if (match[1] === "ref") articleFootnoteOrigins.set(reference, link);
      event.preventDefault();
      event.stopImmediatePropagation();
      for (let parent = target.parentElement; parent; parent = parent.parentElement) {
        if (parent.tagName === "DETAILS") parent.open = true;
      }
      target.scrollIntoView({ block: "center", behavior: "auto" });
      target.focus({ preventScroll: true });
    }, true);
  }

  function shouldRenderSectionTimeline(title = "") {
    return TIMELINE_SECTION_TITLE_PATTERN.test(String(title || ""));
  }

  // Building the link terms normalizes each title and label about six times (variants, the allowed check, the bucket
  // key): 33 of a 72 ms task after the map was ready (2026-11-30, qa/tools/after-ready-tasks.mjs --self). The answers
  // are kept by text; callers pass only titles, labels and terms, and the cap keeps it bounded regardless.
  const NORMALIZED_INTERNAL_LINK_LABELS = new Map();
  function normalizedInternalLinkLabel(value) {
    const text = String(value || "");
    const known = NORMALIZED_INTERNAL_LINK_LABELS.get(text);
    if (known !== undefined) return known;
    const normalized = text
      .replace(/^Private:\s*/i, "")
      .replace(/&nbsp;|\u00a0/gi, " ")
      .replace(/\s+/g, " ")
      .trim();
    if (NORMALIZED_INTERNAL_LINK_LABELS.size >= 20000) NORMALIZED_INTERNAL_LINK_LABELS.clear();
    NORMALIZED_INTERNAL_LINK_LABELS.set(text, normalized);
    return normalized;
  }

  function internalLinkLabelAllowed(value) {
    const label = normalizedInternalLinkLabel(value);
    return label.length >= 4
      && !INTERNAL_LINK_IGNORED_LABELS.has(label.toLowerCase())
      && !/^[0-9\s.,–—-]+$/.test(label);
  }

  function internalLinkLabelVariants(value) {
    const variants = new Set();
    const add = candidate => {
      const label = normalizedInternalLinkLabel(candidate);
      if (internalLinkLabelAllowed(label)) variants.add(label);
    };
    const label = normalizedInternalLinkLabel(value);
    add(label);
    add(label.replace(/[“”]/g, '"').replace(/[‘’]/g, "'"));
    if (/["']/.test(label)) {
      add(label
        .replace(/"([^"\r\n]+)"/g, "“$1”")
        .replace(/([A-Za-z])'([A-Za-z])/g, "$1’$2"));
    }
    return [...variants];
  }

  function plainInternalLinkText(value) {
    return String(value || "")
      .replace(/<script\b[\s\S]*?<\/script>/gi, " ")
      .replace(/<style\b[\s\S]*?<\/style>/gi, " ")
      .replace(/<[^>]+>/g, " ")
      .replace(/&quot;/gi, '"')
      .replace(/&#0?39;|&apos;/gi, "'")
      .replace(/&amp;/gi, "&")
      .replace(/&nbsp;/gi, " ")
      .replace(/\s+/g, " ")
      .trim();
  }

  function biographyLeadAlias(item = {}) {
    const summary = plainInternalLinkText(item.summary);
    const lead = summary.match(/^(.{2,90}?)(?=,\s+(?:also|a|an|the)\b|\s+(?:was|is|were|are)\b)/i)?.[1] || "";
    const words = normalizedInternalLinkLabel(lead).split(/\s+/).filter(Boolean);
    if (words.length < 2 || words.length > 8 || /[.!?;:]/.test(lead)) return "";
    return lead;
  }

  function internalLinkAliases(item = {}, options = {}) {
    const aliases = new Set();
    const title = normalizedInternalLinkLabel(item.title);
    const add = value => internalLinkLabelVariants(value).forEach(label => aliases.add(label));
    const addDerived = value => {
      const label = normalizedInternalLinkLabel(value);
      if (!label) return;
      add(label);
      add(label.replace(/^(?:Chief|Sachem|Sagamore|Rev\.?|Reverend|Princess)\s+/i, ""));
      add(label.replace(/\s+of\s+(?:the\s+)?(?:Unkechaug|Montaukett|Setauket|Secatogue|Manhassets?|Shinnecock|Rockaway|Canarsie|Nissequogue)\s*$/i, ""));
      const withoutParenthetical = normalizedInternalLinkLabel(label.replace(/\s*\([^)]{2,100}\)\s*/g, " "));
      if (withoutParenthetical && withoutParenthetical !== label) {
        add(withoutParenthetical);
        add(withoutParenthetical.replace(/^(?:Chief|Sachem|Sagamore|Rev\.?|Reverend|Princess)\s+/i, ""));
        add(withoutParenthetical.replace(/\s+of\s+(?:the\s+)?(?:Unkechaug|Montaukett|Setauket|Secatogue|Manhassets?|Shinnecock|Rockaway|Canarsie|Nissequogue)\s*$/i, ""));
      }
    };

    add(title);
    addDerived(title.replace(/\s*[“"][^”"\r\n]{2,80}[”"]\s*/g, " "));
    addDerived(title.replace(/\s*\([^)]{2,100}\)\s*/g, " "));
    for (const match of title.matchAll(/\(([^)]{2,80})\)/g)) {
      const parenthetical = match[1].trim();
      const communityQualifier = /^(?:Shinnecock|Unkechaug|Montaukett|Setauket|Secatogue|Manhansett|Matinecock|Rockaway|Canarsie|Nissequogue)$/i.test(parenthetical);
      const isAlternateName = /\s+\/\s+/.test(title) || (options.biography && !communityQualifier);
      if (isAlternateName && !/,/.test(parenthetical) && parenthetical.split(/\s+/).length <= 7) addDerived(parenthetical);
    }
    title.split(/\s+\/\s+|:\s+/).forEach(addDerived);

    if (options.biography) addDerived(biographyLeadAlias(item));
    (INTERNAL_LINK_CURATED_ALIASES[item.slug] || []).forEach(addDerived);
    return [...aliases].filter(label => label.toLowerCase() !== title.toLowerCase());
  }

  function buildInternalLinkTerms(options = {}) {
    const biographySlugs = new Set(options.biographySlugs || []);
    const buckets = new Map();
    const add = (label, href, priority, exact = false) => {
      const normalized = normalizedInternalLinkLabel(label);
      if (!internalLinkLabelAllowed(normalized) || !href) return;
      const key = normalized.toLowerCase();
      if (!buckets.has(key)) buckets.set(key, new Map());
      const candidates = buckets.get(key);
      const current = candidates.get(href);
      const candidate = { label: normalized, href, priority, exact };
      if (!current || Number(exact) > Number(current.exact) || priority < current.priority) candidates.set(href, candidate);
    };
    const addRecord = (item, href, priority, recordOptions = {}) => {
      if (!item?.title || !item?.slug) return;
      internalLinkLabelVariants(item.title).forEach(label => add(label, href, priority, true));
      internalLinkAliases(item, recordOptions).forEach(label => add(label, href, priority, false));
    };
    (options.sites || []).forEach(item => addRecord(item, `#listing/${item.slug}`, 1));
    (options.wikiArticles || []).forEach(item => addRecord(item, `#wiki/${item.slug}`, 2, {
      biography: biographySlugs.has(item.slug)
    }));
    (options.siteContent || []).forEach(item => addRecord(item, `#page/${item.slug}`, 3));
    (options.blogPosts || []).forEach(item => addRecord(item, `#blog/${item.slug}`, 4));

    const terms = [];
    for (const candidates of buckets.values()) {
      const values = [...candidates.values()];
      const exact = values.filter(candidate => candidate.exact);
      if (exact.length) {
        terms.push(exact.sort((a, b) => a.priority - b.priority)[0]);
      } else if (values.length === 1) {
        terms.push(values[0]);
      }
    }
    return terms.sort((a, b) => b.label.length - a.label.length || a.priority - b.priority || a.label.localeCompare(b.label));
  }

  function indexOfInternalLinkTerm(value, term, fromIndex = 0) {
    const text = String(value || "").toLowerCase();
    const needle = String(term || "").toLowerCase();
    let index = text.indexOf(needle, Math.max(0, Number(fromIndex) || 0));
    while (index >= 0) {
      const before = index ? text[index - 1] : "";
      const after = text[index + needle.length] || "";
      if (!/[a-z0-9]/i.test(before) && !/[a-z0-9]/i.test(after)) return index;
      index = text.indexOf(needle, index + 1);
    }
    return -1;
  }

  function escapeInternalLinkPattern(value) {
    return String(value || "").replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  }

  function compileInternalLinkMatcher(terms = []) {
    if (!Array.isArray(terms) || !terms.length) return { regex: null, termsByInitial: new Map() };
    const cached = INTERNAL_LINK_MATCHER_CACHE.get(terms);
    if (cached) return cached;
    const unique = new Map();
    terms.forEach(term => {
      const label = normalizedInternalLinkLabel(term?.label);
      if (!label || !term?.href) return;
      const key = label.toLowerCase();
      if (!unique.has(key)) unique.set(key, { ...term, label, normalizedLabel: key });
    });
    const sorted = [...unique.values()].sort((a, b) => b.label.length - a.label.length || a.label.localeCompare(b.label));
    const termsByInitial = new Map();
    sorted.forEach(term => {
      const initial = term.normalizedLabel[0] || "";
      if (!termsByInitial.has(initial)) termsByInitial.set(initial, []);
      termsByInitial.get(initial).push(term);
    });
    const source = sorted.map(term => escapeInternalLinkPattern(term.label)).join("|");
    const matcher = {
      regex: source ? new RegExp(`(?<![A-Za-z0-9])(?:${source})(?![A-Za-z0-9])`, "gi") : null,
      termsByInitial
    };
    INTERNAL_LINK_MATCHER_CACHE.set(terms, matcher);
    return matcher;
  }

  function internalLinkTermAt(value, index, term) {
    const text = String(value || "");
    const before = index ? text[index - 1] : "";
    const after = text[index + term.label.length] || "";
    if (INTERNAL_LINK_NOT_BEFORE_A_NAME.has(term.normalizedLabel) && after === " " && /[A-Z]/.test(text[index + term.label.length + 1] || "")) return false;
    return !/[a-z0-9]/i.test(before)
      && !/[a-z0-9]/i.test(after)
      && text.slice(index, index + term.label.length).toLowerCase() === term.normalizedLabel;
  }

  function nextInternalLinkMatch(value, matcher, options = {}) {
    const text = String(value || "");
    const regex = matcher?.regex;
    if (!regex) return null;
    const used = options.used || new Set();
    const excludeHref = options.excludeHref || "";
    regex.lastIndex = Math.max(0, Number(options.fromIndex) || 0);
    let match;
    while ((match = regex.exec(text))) {
      const candidates = matcher.termsByInitial.get((match[0][0] || "").toLowerCase()) || [];
      const term = candidates.find(candidate => (
        candidate.href !== excludeHref
        && !used.has(candidate.href)
        && internalLinkTermAt(text, match.index, candidate)
      ));
      if (term) return { index: match.index, term };
      // A longer match may already be used while a shorter or overlapping project
      // term is still eligible. Resume one character later to preserve the original
      // first-reference behavior without rescanning the full catalog.
      regex.lastIndex = match.index + 1;
    }
    return null;
  }

  // The terms whose label occurs in a text (both in lower case), in the terms' order: what
  // terms.filter(term => label && text.includes(label)) gives. A page asks this once for every section and moment,
  // of every name the project links, so the labels are lowered once for a terms array, and a label is searched for
  // only when its first and its last three characters are both somewhere in the text. That is noted for the text
  // in one pass (a table of every three characters in a row, by a 16-bit number; two triples may share a number,
  // which only means a search that finds nothing).
  const INTERNAL_LINK_LABELS = new WeakMap();
  const INTERNAL_LINK_TRIPLES = new Uint8Array(65536);
  const internalLinkTriple = (text, at) => (text.charCodeAt(at) * 961 + text.charCodeAt(at + 1) * 31 + text.charCodeAt(at + 2)) & 65535;
  function internalLinkTermsIn(terms, text) {
    let kept = INTERNAL_LINK_LABELS.get(terms);
    if (!kept || kept.labels.length !== terms.length) {
      const labels = terms.map(term => String(term?.label || "").toLowerCase());
      kept = {
        labels,
        first: labels.map(label => (label.length > 2 ? internalLinkTriple(label, 0) : -1)),
        last: labels.map(label => (label.length > 2 ? internalLinkTriple(label, label.length - 3) : -1))
      };
      INTERNAL_LINK_LABELS.set(terms, kept);
    }
    const seen = INTERNAL_LINK_TRIPLES.fill(0);
    for (let at = text.length - 3; at >= 0; at -= 1) seen[internalLinkTriple(text, at)] = 1;
    return terms.filter((term, index) => {
      const label = kept.labels[index];
      if (!label || (kept.first[index] >= 0 && !(seen[kept.first[index]] && seen[kept.last[index]]))) return false;
      return text.includes(label);
    });
  }

  function linkInternalTextNodes(root, options = {}) {
    const terms = Array.isArray(options.terms) ? options.terms : [];
    const ownerDocument = root?.ownerDocument || (root?.nodeType === 9 ? root : document);
    if (!root || !ownerDocument?.createTreeWalker || !terms.length) return 0;
    const used = options.used || new Set();
    const excludeHref = options.excludeHref || "";
    const skipSelector = [
      "a", "button", "h1", "h2", "h3", "h4", "code", "pre", ".timeline-year",
      options.skipSelector || ""
    ].filter(Boolean).join(", ");
    if (options.seedExistingLinks) {
      root.querySelectorAll?.('a[href^="#listing/"], a[href^="#wiki/"], a[href^="#page/"], a[href^="#blog/"]')
        .forEach(link => {
          const href = link.getAttribute("href") || "";
          if (href && href !== excludeHref) used.add(href);
        });
    }
    const rootText = String(root.textContent || "").toLowerCase();
    // Compiling and running one regular expression containing every site and
    // knowledgebase title made text-only biographies take several seconds to
    // open. Narrow the matcher to labels that actually occur in this article;
    // boundary and first-reference rules are still enforced below.
    const relevantTerms = internalLinkTermsIn(terms, rootText);
    if (!relevantTerms.length) return 0;
    const walker = ownerDocument.createTreeWalker(root, NodeFilter.SHOW_TEXT, {
      acceptNode(node) {
        if (!node.nodeValue.trim()) return NodeFilter.FILTER_REJECT;
        if (node.parentElement?.closest(skipSelector)) return NodeFilter.FILTER_REJECT;
        return NodeFilter.FILTER_ACCEPT;
      }
    });
    const textNodes = [];
    while (walker.nextNode()) textNodes.push(walker.currentNode);
    const matcher = compileInternalLinkMatcher(relevantTerms);
    let linkedCount = 0;
    for (const node of textNodes) {
      const text = node.nodeValue;
      const fragment = ownerDocument.createDocumentFragment();
      let cursor = 0;
      let linked = false;
      while (cursor < text.length) {
        const best = nextInternalLinkMatch(text, matcher, { fromIndex: cursor, used, excludeHref });
        if (!best) break;
        if (best.index > cursor) fragment.appendChild(ownerDocument.createTextNode(text.slice(cursor, best.index)));
        const link = ownerDocument.createElement("a");
        link.href = best.term.href;
        link.textContent = text.slice(best.index, best.index + best.term.label.length);
        fragment.appendChild(link);
        used.add(best.term.href);
        cursor = best.index + best.term.label.length;
        linked = true;
        linkedCount += 1;
      }
      if (!linked) continue;
      if (cursor < text.length) fragment.appendChild(ownerDocument.createTextNode(text.slice(cursor)));
      node.replaceWith(fragment);
    }
    return linkedCount;
  }

  function autoLinkHtml(html, options = {}) {
    const template = document.createElement("template");
    template.innerHTML = html || "";
    linkInternalTextNodes(template.content, options);
    return template.innerHTML;
  }

  function linkInternalReferences(root, options = {}) {
    return linkInternalTextNodes(root, { ...options, seedExistingLinks: true });
  }

  function cleanupBiographyArticleHtml(html, options = {}) {
    if (!options.enabled || !html) return html;
    const ownerDocument = options.document || window.document;
    if (!ownerDocument?.createElement) return html;
    const cleanText = typeof options.cleanText === "function"
      ? options.cleanText
      : value => String(value || "").replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim();
    const elementNode = ownerDocument.defaultView?.Node?.ELEMENT_NODE || 1;
    const template = ownerDocument.createElement("template");
    template.innerHTML = String(html || "");
    [...template.content.querySelectorAll("h2, h3")].forEach(heading => {
      const label = cleanText(heading.textContent || "");
      const isIntroHeading = /^introduction$/i.test(label);
      const isDuplicateSection = /^(places connected|connected places|places|why this matters)$/i.test(label);
      if (!isIntroHeading && !isDuplicateSection) return;
      const level = Number(heading.tagName.replace(/^H/i, "")) || 2;
      let node = heading.nextSibling;
      heading.remove();
      if (isIntroHeading) return;
      while (node) {
        const next = node.nextSibling;
        const isBoundary = node.nodeType === elementNode
          && /^H[1-6]$/i.test(node.tagName || "")
          && (Number(node.tagName.replace(/^H/i, "")) || 2) <= level;
        if (isBoundary) break;
        node.remove();
        node = next;
      }
    });
    return template.innerHTML.trim();
  }

  function firstCompleteSentences(text, maxSentences = 2, maxLength = 260, cleanText = publicCleanText) {
    const cleaned = cleanText(text || "")
      .replace(/\s+/g, " ")
      .replace(/\b[A-Z]{1,2}\d{2,}\b/g, "")
      .replace(/\s+/g, " ")
      .trim();
    if (!cleaned) return "";
    // A sentence may end inside quotation marks (…"a lawful kingdom." Suscaneman…) and may hold a decimal (2.5 acres):
    // the text before either was once dropped, and a notice began with the closing mark.
    const sentenceEnd = /[.!?]["”’')\]]*(?=\s|$)/g;
    let end = 0;
    for (let count = 0; count < maxSentences && sentenceEnd.exec(cleaned); count += 1) end = sentenceEnd.lastIndex;
    const chosen = cleaned.slice(0, end).trim();
    if (chosen && chosen.length <= maxLength) return chosen;
    if (chosen) return chosen.slice(0, maxLength).replace(/\s+\S*$/, "").trim() + ".";
    if (cleaned.length <= maxLength) return `${cleaned}.`;
    return cleaned.slice(0, maxLength).replace(/\s+\S*$/, "").trim() + ".";
  }

  function isInternalKnowledgebaseProcessNote(value = "", stripText = stripHtml) {
    return /source-supported biography|on this site knowledgebase|inline footnotes|public-safe context/i.test(stripText(value || ""));
  }

  function publicWikiSummary(article = {}, options = {}) {
    const stripText = typeof options.stripText === "function" ? options.stripText : stripHtml;
    const cleanText = typeof options.cleanText === "function" ? options.cleanText : publicCleanText;
    const summary = article.summary || "";
    if (!isInternalKnowledgebaseProcessNote(summary, stripText)) return summary;
    const fallback = firstCompleteSentences(article.content || article.why_this_matters || "", 2, 300, cleanText);
    return fallback && !isInternalKnowledgebaseProcessNote(fallback, stripText) ? fallback : "";
  }

  // The AR story's words: a place's overview as plain sentences to read aloud or show in
  // the video, with no references, citation marks or links. Built from the live page each
  // time, so it follows edits to the article. About a minute spoken (`maxWords`).
  const STORY_ABBREVIATION = /\b(?:Mr|Mrs|Ms|Dr|Rev|St|Mt|Ft|Jr|Sr|Capt|Gen|Col|Lt|Gov|No|vs|ca|c|p|pp|vol|Co|Inc|U\.S|N\.Y|[A-Z])\.$/;

  function storySentences(text) {
    const parts = String(text || "").match(/[^.!?]+(?:[.!?]+["”’)]*|$)/g) || [];
    const sentences = [];
    parts.forEach(part => {
      const value = part.trim();
      if (!value) return;
      const last = sentences[sentences.length - 1];
      if (last && (STORY_ABBREVIATION.test(last) || !/^["“‘(]?[A-Z0-9]/.test(value))) sentences[sentences.length - 1] = `${last} ${value}`;
      else sentences.push(value);
    });
    return sentences;
  }

  function storyNarrative(page = {}, options = {}) {
    const clean = typeof options.cleanText === "function" ? options.cleanText : publicCleanText;
    const maxWords = Number(options.maxWords) || 130;
    // The page's own paragraphs: its headings, lists, tables, figures, quotations, questions and
    // everything from a References heading on are left out. Sections are read: many places keep
    // all their text in <section data-source-section> blocks (the Shinnecock Indian Reservation).
    const opening = html => {
      let text = String(html || "");
      const end = text.search(/<h[1-6][^>]*>\s*(?:references|sources|notes|footnotes|citations|bibliography|further reading|questions)\b/i);
      if (end >= 0) text = text.slice(0, end);
      return text
        .replace(/<(details|ul|ol|table|figure|blockquote|aside)\b[\s\S]*?<\/\1>/gi, " ")
        .replace(/<h[1-6][^>]*>[\s\S]*?<\/h[1-6]>/gi, " ")
        // A bold title run into the text after a sentence ("crafts. <strong>Westward Exodus</strong> The ...").
        .replace(/(^|[.!?]["”’)]?\s*(?:<sup[\s\S]*?<\/sup>\s*)*)<(strong|b)>([^<.!?]{1,60})<\/\2>\s*(?=[A-Z<])/g, "$1 ")
        // A short line with no closing stop is a title set as a paragraph ("Westward Exodus").
        .replace(/<p\b[^>]*>([\s\S]*?)<\/p>/gi, (match, inner) => {
          const words = inner.replace(/<[^>]+>/g, " ").trim();
          return words && !/[.!?]["”’)]*$/.test(words) && words.split(/\s+/).length < 12 ? " " : `${match} `;
        });
    };
    // A sentence that mostly repeats what is already chosen (the summary often says it first).
    const significant = sentence => (sentence.toLowerCase().match(/[a-z]{4,}|\d{3,}/g) || []);
    const repeats = (sentence, known) => {
      const terms = significant(sentence);
      return terms.length >= 4 && terms.filter(term => known.has(term)).length / terms.length >= 0.7;
    };
    const known = new Set();
    // Timeline lines open on a bare year ("1916 The Belcher Hyde map ..."); read aloud as "In 1916, the ...".
    const spoken = sentence => sentence.replace(/^(\d{4})s?\s*[:.–-]?\s+(?=[A-Z])(\S+)/, (match, year, word) => {
      if (sentence.slice(match.length).includes(year)) return word;
      return `In ${year}, ${/^(?:A|An|The|This|These|That|Its|His|Her|Their|Our)$/.test(word) ? word.toLowerCase() : word}`;
    });
    const uncited = text => String(text || "")
      .replace(/\[\s*\d+(?:\s*[,–-]\s*\d+)*\s*\]/g, "")
      .replace(/\(\s*(?:see\s+)?[A-Z][A-Za-z.'’-]+(?:\s+(?:and|&)\s+[A-Z][A-Za-z.'’-]+|\s+et al\.)?,?\s+\d{4}[a-z]?(?:\s*[,:]\s*(?:pp?\.\s*)?[\d–-]+)?\s*\)/g, "")
      .replace(/\(\s*(?:pp?\.|page|pages)\s*[\d–-]+\s*\)/gi, "")
      .replace(/\bhttps?:\/\/\S+|\bwww\.\S+/gi, "")
      .replace(/\s+([,.;:!?])/g, "$1")
      // A comma left before a stop where a citation came out ("Southampton Town,.").
      .replace(/[,;:]+([.!?])/g, "$1")
      .replace(/\s+/g, " ")
      .trim();
    const unwanted = sentence => /^(?:sources?|references?|citations?|see also|further reading|footnotes?|notes?)\s*[:.]/i.test(sentence)
      // Pointers to other pages or parts of this one ("See the Rev. Paul Cuffee biography for ...",
      // "Explore all resources ...", "These sections preserve ...") aren't spoken.
      || /^(?:see|explore)\s/i.test(sentence)
      || /\b(?:this|these) sections?\b|\bOn This Site[’']s page\b/i.test(sentence)
      // A citation left in the text ("PDF p. 14.", "Tooker, pp. 113–114 ...") isn't spoken either.
      || /\b(?:PDF\s+)?pp?\.\s*\d/i.test(sentence)
      || /\b(?:footnote|this (?:page|entry|article|record|draft|listing))\b/i.test(sentence)
      || /\bhistoric moments\b|\b(?:appears?|listed|shown|described|see)\b[^.]*\b(?:below|above)[.!?]?$/i.test(sentence);
    const seen = new Set();
    const chosen = [];
    let words = 0;
    // The opening (or, where it has nothing to read, the summary), then the history.
    const readable = source => storySentences(uncited(clean(opening(source)))).map(spoken);
    const intro = readable(page.introduction_content);
    const sentencesBySource = [intro.length ? intro : readable(page.summary), readable(page.history_content)];
    for (const sentences of sentencesBySource) {
      for (const sentence of sentences) {
        const key = sentence.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
        if (!key || seen.has(key) || unwanted(sentence) || repeats(sentence, known)) continue;
        const count = sentence.split(/\s+/).length;
        if (chosen.length && words + count > maxWords) return chosen.join(" ");
        seen.add(key);
        significant(sentence).forEach(term => known.add(term));
        chosen.push(sentence);
        words += count;
      }
    }
    return chosen.join(" ");
  }

  window.NLI_HTML_UTILS = {
    storyNarrative,
    storySentences,
    cachedDisplayText,
    normalizeImportedText,
    convertImportedFootnotes,
    stripHtml,
    publicCleanText,
    publicFacingWorkflowTextCleanup,
    safeExternalUrl,
    sourceReferences,
    sourceReferenceHtml,
    sourceReferenceTextHtml,
    sourcesEvidenceHtml,
    citeSections,
    revealMoment,
    articleFootnotes,
    shouldRenderSectionTimeline,
    internalLinkAliases,
    buildInternalLinkTerms,
    internalLinkTermsIn,
    indexOfInternalLinkTerm,
    compileInternalLinkMatcher,
    nextInternalLinkMatch,
    autoLinkHtml,
    linkInternalReferences,
    cleanupBiographyArticleHtml,
    firstCompleteSentences,
    isInternalKnowledgebaseProcessNote,
    publicWikiSummary,
    normalizedRepeatText,
    repeatedTextMatch,
    withoutLeadingTitleHeading,
    readingParts,
    articleTextClass,
    takeHeaderFigure,
    wholeWords,
    faqAnswerItem,
    cardPictureIn,
    showCardPicture,
    goToCardPicture,
    removeRepeatedContent,
    cleanHtml
  };
}());
