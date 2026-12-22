(function () {
  function cleanText(options, value) {
    const cleaner = typeof options.cleanText === "function" ? options.cleanText : text => String(text || "").trim();
    return cleaner(value || "");
  }

  function hasValue(value) {
    return value !== null && value !== undefined && String(value).trim() !== "";
  }

  function finiteYear(value) {
    if (!hasValue(value)) return NaN;
    const year = Number(value);
    return Number.isFinite(year) ? year : NaN;
  }

  function footnoteSources(event = {}, options = {}) {
    const description = String(event.description || "");
    const notes = [
      ...[...description.matchAll(/<sup[^>]*title=["']([^"']+)["'][^>]*>/gi)].map(match => cleanText(options, match[1])),
      ...[...description.matchAll(/\[(\d+)(?:[.)])?\s+([^\]]{8,500})\]/gi)].map(match => cleanText(options, match[2]))
    ].filter(Boolean);
    return [...new Set(notes)].slice(0, 6).join("; ");
  }

  function displayDescription(event = {}) {
    return String(event.description || "")
      .replace(/<sup[^>]*title=["'][^"']+["'][^>]*>[\s\S]*?<\/sup>/gi, "")
      .replace(/\[(\d+)(?:[.)])?\s+([^\]]{8,500})\]/gi, "");
  }

  // Private working scans (Google Drive/Docs) are never shown; the printed citation stands alone.
  const publicSourceUrl = value => /^https?:\/\/\S+$/i.test(value) && !/^https?:\/\/(?:drive|docs)\.google\.com\//i.test(value);
  function sourceUrl(event = {}) {
    const relatedUrl = (Array.isArray(event.related_sources) ? event.related_sources : [])
      .filter(relation => {   // only the address of a work the moment's own citation names
        const cited = String(event.citation || ""), title = String(relation?.source?.title || "").trim();
        const surname = String(relation?.source?.author || "").replace(/[,;].*$/, "").trim().split(/\s+/).pop();
        return !cited || (title && cited.includes(title)) || (surname.length > 3 && cited.includes(surname));
      })
      .map(relation => String(relation?.source?.url || "").trim())
      .find(publicSourceUrl);
    const value = String(relatedUrl || event.research_source_url || event.source_url || "").trim();
    return publicSourceUrl(value) ? value : "";
  }

  function sourceReferences(event = {}, options = {}) {
    const references = [];
    const push = value => {
      const text = cleanText(options, value || "");
      const key = text.toLowerCase().replace(/[^a-z0-9]+/g, " ").trim();
      if (!key || references.some(item => item.key === key)) return;
      references.push({ key, text });
    };
    push(event.citation || "");
    // The moment's own citation is the reviewed one. The rows that tie it to our source list hold older wording and notes to
    // ourselves, so they stand in only for a moment without a citation.
    const related = references.length ? [] : (Array.isArray(event.related_sources) ? event.related_sources : [])
      .filter(Boolean)
      .sort((left, right) => Number(left?.sort || 999999) - Number(right?.sort || 999999) || Number(left?.id || 0) - Number(right?.id || 0));
    related.forEach(relation => {
      const source = relation?.source && typeof relation.source === "object" ? relation.source : {};
      const citation = cleanText(options, relation?.citation_context || source.citation || "") || cleanText(options, [
        source.author,
        source.title,
        source.year ? `(${source.year})` : ""
      ].filter(Boolean).join(", "));
      const url = String(source.url || "").trim();
      push(publicSourceUrl(url) && !citation.includes(url) ? `${citation || source.title || "Source"}\n${url}` : citation);
    });
    footnoteSources(event, options).split(/;\s+/).filter(Boolean).forEach(push);
    return references.map(item => item.text);
  }

  function sourceText(event = {}, options = {}) {
    const citation = cleanText(options, event.citation || "");
    const excerpt = cleanText(options, event.source_excerpt || "");
    const footnotes = footnoteSources(event, options);
    const section = cleanText(options, event.source_section || "");
    const source = cleanText(options, event.source_title || "");
    const references = sourceReferences(event, options);
    const reference = references.length > 1
      ? references.map((item, index) => `${index + 1}. ${item}`).join("\n\n")
      : references[0] || citation ||
      (excerpt ? (excerpt.length > 240 ? `${excerpt.slice(0, 237).trim()}...` : excerpt) : "") ||
      footnotes ||
      (source && section ? `${source} - ${section}` : "") ||
      (source ? `Connected source: ${source}` : "") ||
      options.fallback ||
      "Source details are being restored for this historic moment.";
    const url = sourceUrl(event);
    return url && !reference.includes(url) ? `${reference}\n${url}` : reference;
  }

  function normalizedMediaSource(value = "") {
    const decoded = String(value || "")
      .replace(/&amp;/gi, "&")
      .trim();
    if (!decoded) return "";
    try {
      const parsed = new URL(decoded, "https://nativelongisland.com/");
      return `${parsed.origin}${parsed.pathname}`.toLowerCase();
    } catch (_) {
      return decoded.replace(/[?#].*$/, "").toLowerCase();
    }
  }

  function mediaSources(value = "") {
    return [...String(value || "").matchAll(/<(?:img|source)\b[^>]*\b(?:src|srcset)=["']([^"']+)/gi)]
      .flatMap(match => String(match[1] || "").split(","))
      .map(candidate => normalizedMediaSource(candidate.trim().split(/\s+/)[0]))
      .filter(Boolean);
  }

  function stripDuplicateOverviewMedia(overviewContent = "", events = []) {
    const rawOverview = String(overviewContent || "");
    if (!rawOverview.trim()) return "";
    const eventSources = new Set(mediaSources((events || []).map(event => event.description || "").join(" ")));
    if (!eventSources.size) return rawOverview;
    const allMediaAlreadyInEvents = block => {
      const sources = mediaSources(block);
      return sources.length > 0 && sources.every(source => eventSources.has(source));
    };
    return rawOverview
      .replace(/<figure\b[\s\S]*?<\/figure>/gi, block => allMediaAlreadyInEvents(block) ? "" : block)
      .replace(/<picture\b[\s\S]*?<\/picture>/gi, block => allMediaAlreadyInEvents(block) ? "" : block)
      .replace(/<a\b[^>]*>\s*<img\b[^>]*>\s*<\/a>/gi, block => allMediaAlreadyInEvents(block) ? "" : block)
      .replace(/<img\b[^>]*>/gi, block => allMediaAlreadyInEvents(block) ? "" : block)
      .replace(/<p\b[^>]*>\s*<\/p>/gi, "")
      .trim();
  }

  function overviewIsRedundant(overviewContent = "", events = [], options = {}) {
    const rawOverview = String(overviewContent || "");
    if (!rawOverview.trim() || /<(?:img|figure|picture|video|audio|iframe)\b/i.test(rawOverview)) return false;
    const normalize = value => cleanText(options, value)
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, " ")
      .split(/\s+/)
      .filter(token => token.length >= 3 && !/^(?:the|and|for|that|with|from|this|was|were|are|has|had|its|into|their|then|than|but|not|also|who|when|where|which|while|about|over|under|after|before|during|through|between|upon|have|been|being|they|them|his|her|our|out|all|one|two|may|can)$/.test(token));
    const overviewTokens = [...new Set(normalize(rawOverview))];
    if (overviewTokens.length < Number(options.minimumTokens || 12)) return false;
    const eventTokenSet = new Set(normalize((events || []).map(event => [
      event.title,
      event.description,
      event.summary,
      event.source_excerpt
    ].filter(Boolean).join(" ")).join(" ")));
    if (!eventTokenSet.size) return false;
    const covered = overviewTokens.filter(token => eventTokenSet.has(token)).length;
    return covered / overviewTokens.length >= Number(options.threshold || 0.88);
  }

  // A place's history text has no date of its own, so it stands above the dated moments as a section by itself (Jeremy,
  // 2026-12-16, on a list under "Historic Moments": "for no reason"). Its heading is the page's own, or "History", or
  // "Photographs" when it holds only pictures. What the moments already tell or show is left out; null when nothing is left.
  function undatedHistory(title, content, events = [], options = {}) {
    const html = stripDuplicateOverviewMedia(content, events);
    if (!html || overviewIsRedundant(html, events, options)) return null;
    const headings = /<h([2-6])\b[^>]*>[\s\S]*?<\/h\1>/gi;
    const words = cleanText(options, html.replace(/<figure\b[\s\S]*?<\/figure>/gi, " ").replace(headings, " ")).trim();
    if (!words && !/<(?:img|picture|video|audio|iframe)\b/i.test(html)) return null;
    const own = String(title || "").trim();
    if (own && !/^(?:history|historic moments|photographs)$/i.test(own)) return [own, html];
    return words ? ["History", html] : ["Photographs", html.replace(headings, "")];
  }

  function periodLabel(period) {
    return String(period || "")
      .replace(/_/g, " ")
      .replace(/\b\w/g, letter => letter.toUpperCase());
  }

  function rangeLabel(event = {}, options = {}) {
    if (event.period) return event.date_label || periodLabel(event.period);
    if (event.date_label) return event.date_label;
    const start = finiteYear(event.start_year);
    const end = finiteYear(event.end_year);
    if (Number.isFinite(start) && Number.isFinite(end) && start !== end) return `${event.start_year}-${event.end_year}`;
    if (Number.isFinite(start)) return String(event.start_year);
    return options.fallback || "Historic moment";
  }

  function genericDateLabel(value) {
    const text = String(value || "").trim().toLowerCase();
    return !text || /^(place|mapped place|historic moment)$/i.test(text);
  }

  function broadEraDateLabel(value) {
    return /^(pre.?contact|contact period|historic|contemporary|modern|current|present)$/i.test(String(value || "").trim());
  }

  function extractedDateLabel(record = {}, options = {}) {
    const clean = value => cleanText(options, value);
    const start = finiteYear(record.start_year);
    const end = finiteYear(record.end_year);
    if (Number.isFinite(start) && Number.isFinite(end) && start !== end) return `${record.start_year}-${record.end_year}`;
    if (Number.isFinite(start)) return String(record.start_year);

    const explicit = clean(record.date_label || record.dateLabel || "");
    if (explicit && !genericDateLabel(explicit) && !(options.ignoreBroadEraLabels && broadEraDateLabel(explicit))) return explicit;

    const text = clean([
      record.title,
      record.label,
      record.description,
      record.summary,
      record.reason,
      record.source_excerpt
    ].filter(Boolean).join(" "));
    if (!text) return "";

    const range = text.match(/\b(?:c\.?|ca\.?|circa|about|around)?\s*(-?\d{3,4})\s*(?:-|–|—|to)\s*(-?\d{3,4})\b/i);
    if (range) return `${range[1]}-${range[2]}`;
    const year = text.match(/\b(?:c\.?|ca\.?|circa|about|around)?\s*(-?\d{3,4})(?:s)?\b/i);
    if (year) return year[1];
    const century = text.match(/\b(?:early|mid|late)?\s*(\d{1,2}(?:st|nd|rd|th)\s+century)\b/i);
    if (century) return century[0].replace(/\s+/g, " ").trim();
    if (/pre.?contact/i.test(text)) return "Precontact";
    if (/contact period|early contact/i.test(text)) return "Contact period";
    return "";
  }

  function usefulDateLabel(label, record = {}, options = {}) {
    const clean = cleanText(options, label || "");
    if (clean && !genericDateLabel(clean)) return clean;
    return extractedDateLabel(record, options) || clean;
  }

  function dateValue(value, options = {}) {
    if (!hasValue(value)) return NaN;
    const text = String(value).trim();
    if (!text) return NaN;
    const lower = text.toLowerCase();
    const keywordYears = options.keywordYears || [
      { pattern: /today|present|current|contemporary|modern/, value: 2024 },
      { pattern: /precontact|ancient|prehistoric|archaic|woodland/, value: 1200 },
      { pattern: /contact period/, value: 1625 }
    ];
    for (const item of keywordYears) {
      if (item?.pattern?.test(lower)) return item.value;
    }

    const cleaned = text.replace(/\b(circa|ca\.?|c\.|about|around)\b/gi, "").trim();
    const rangeMatch = options.parseRanges === false
      ? null
      : cleaned.toLowerCase().match(/(?:^|[^\d-])(-?\d{3,4})\s*(?:-|\u2013|to)\s*(-?\d{2,4})(?:s|\b)/);
    if (rangeMatch) {
      const year = Number(rangeMatch[1]);
      if (Number.isFinite(year) && year > -10000 && year < 2100) return year;
    }

    const parsed = Date.parse(cleaned);
    if (Number.isFinite(parsed)) {
      const date = new Date(parsed);
      const year = date.getFullYear();
      if (Number.isFinite(year) && year > 1000 && year < 2100) {
        return year + (date.getMonth() / 12) + ((date.getDate() || 1) / 366);
      }
    }

    const yearPattern = options.yearPattern || /(?:^|[^\d-])(-?\d{3,4})(?:s|\b)/;
    const yearMatch = lower.match(yearPattern);
    if (yearMatch) {
      const year = Number(yearMatch[1]);
      if (Number.isFinite(year) && year > -10000 && year < 2100) return year;
    }
    return NaN;
  }

  function sortValue(event = {}, options = {}) {
    const candidates = options.candidates || ["sort_key", "start_year", "date_label", "title", "description"];
    const numericFields = new Set(options.numericFields || ["sort_key", "start_year"]);
    const fallback = Number(options.fallback);
    const safeFallback = Number.isFinite(fallback) ? fallback : 999999;
    for (const field of candidates) {
      const value = typeof field === "function" ? field(event) : event[field];
      if (typeof field === "string" && numericFields.has(field)) {
        const numeric = finiteYear(value);
        if (Number.isFinite(numeric)) return numeric;
      }
      const parsed = dateValue(value, options);
      if (Number.isFinite(parsed)) return parsed;
    }
    return safeFallback;
  }

  function chronologicalSortValue(record = {}, options = {}) {
    const fallback = Number(options.fallback);
    const safeFallback = Number.isFinite(fallback) ? fallback : NaN;
    const start = finiteYear(record.start_year);
    // Editorial YYYYMMDD keys preserve ordering for approximate dates and
    // old-style/new-style dates that Date.parse cannot interpret reliably.
    const calendarKey = String(record.sort_key || "").match(/^(1\d{3}|20\d{2})(\d{2})(\d{2})$/);
    if (calendarKey) {
      const [, year, month, day] = calendarKey.map(Number);
      if ((!Number.isFinite(start) || year === start) && month <= 12 && day <= 31) {
        return year + Math.max(0, month - 1) / 12 + day / 366;
      }
    }
    const rawLabel = cleanText(options, record.dateLabel || record.date_label || "");
    const explicitLabel = rawLabel && !genericDateLabel(rawLabel) && !broadEraDateLabel(rawLabel)
      ? rawLabel
      : "";
    const labelValue = dateValue(explicitLabel, options);
    if (Number.isFinite(start)) {
      if (Number.isFinite(labelValue)) {
        const labelYear = labelValue < 0 ? Math.ceil(labelValue) : Math.floor(labelValue);
        if (labelYear === start) return labelValue;
      }
      return start;
    }
    if (Number.isFinite(labelValue)) return labelValue;

    const extracted = extractedDateLabel(record, { ...options, ignoreBroadEraLabels: true });
    const extractedValue = dateValue(extracted, options);
    if (Number.isFinite(extractedValue)) return extractedValue;

    return sortValue(record, {
      ...options,
      fallback: safeFallback,
      candidates: ["start_year", "date_label", "dateLabel", "title", "label", "description", "summary", "reason", "source_excerpt", "sort_key"]
    });
  }

  function safeSortNumber(value, fallback = 999999) {
    const numeric = Number(value);
    return Number.isFinite(numeric) ? numeric : fallback;
  }

  const ERAS = [
    { key: "precontact", label: "Precontact", min: -10000, max: 1600 },
    { key: "contact", label: "Contact Period", min: 1600, max: 1700 },
    { key: "historic", label: "Historic", min: 1700, max: 1950 },
    { key: "contemporary", label: "Contemporary", min: 1950, max: 2030 }
  ];

  const CENTURY_WORDS = ["first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth",
    "eleventh", "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth",
    "twentieth", "twenty-first"];

  /** An ordinal century in words or digits ("Seventeenth century", "17th-century"): its middle year, or NaN. */
  function centuryYear(text) {
    const digits = /\b(\d{1,2})(?:st|nd|rd|th)[\s-]+century\b/.exec(text);
    const words = new RegExp(`\\b(${CENTURY_WORDS.join("|")})[\\s-]+century\\b`).exec(text);
    const century = digits ? Number(digits[1]) : words ? CENTURY_WORDS.indexOf(words[1]) + 1 : NaN;
    if (!Number.isFinite(century) || century < 1) return NaN;
    const year = (century - 1) * 100 + 50;
    return /\b(bce|bc)\b/.test(text) ? -year : year;
  }

  // A period tag naming one of the four periods, and the year that stands for it.
  const PERIOD_TAGS = [
    { pattern: /^pre.?contact( period)?$/, era: "precontact", year: -1000 },
    { pattern: /^(early )?contact( period)?$/, era: "contact", year: 1625 },
    { pattern: /^historic( period)?$/, era: "historic", year: 1850 },
    { pattern: /^contemporary( period)?$/, era: "contemporary", year: 2024 }
  ];

  /**
   * The year that places a moment in a period. Its own dates decide first: a
   * start year, then its sort key (a year, or a full date written YYYYMMDD; 0
   * and end-of-list keys like 999905 mean none), then a century or date in its
   * date label. A period tag naming a period wins over a sort key outside it.
   * Words like "present" or "archaeological" only decide when there is no date,
   * and only as whole words in its period or date label (a title's
   * "representative" is not the present day); the whole text is read only as a
   * last resort.
   */
  function eraYearValue(event = {}, options = {}) {
    const clamp = year => Math.max(-10000, Math.min(2030, year));
    const start = finiteYear(event.start_year);
    if (Number.isFinite(start)) return clamp(start);
    const label = [event.period, event.date_label].filter(Boolean).join(" ").toLowerCase();
    const key = finiteYear(event.sort_key);
    let dated = NaN;
    if (Number.isFinite(key) && key !== 0 && key < 100000) dated = key;
    else if (Number.isFinite(key) && key >= 10000000 && key < 30000000) dated = Math.trunc(key / 10000);
    if (!Number.isFinite(dated)) dated = centuryYear(label);
    if (!Number.isFinite(dated)) dated = sortValue(event, { fallback: NaN, candidates: ["date_label"] });
    const tag = PERIOD_TAGS.find(item => item.pattern.test(String(event.period || "").toLowerCase().replace(/[_-]+/g, " ").trim()));
    if (tag) {
      const era = ERAS.find(item => item.key === tag.era);
      return Number.isFinite(dated) && dated >= era.min && dated < era.max ? clamp(dated) : tag.year;
    }
    if (Number.isFinite(dated)) return clamp(dated);
    if (/\b(today|present|current|contemporary|modern)\b/.test(label)) return 2024;
    if (/\bpre.?contact\b|\b(ancient|prehistoric|archaic|orient|woodland)\b|\bpaleo|archaeolog/.test(label)) return -1000;
    if (/\bcontact\b/.test(label)) return 1625;
    if (/\bhistoric\b/.test(label)) return 1850;
    return textEraYearValue(event);
  }

  function textEraYearValue(event = {}) {
    const text = [
      event.period,
      event.date_label,
      event.title,
      event.description
    ].filter(Boolean).join(" ").toLowerCase();
    if (/today|present|current|contemporary|modern|21st century/.test(text)) return 2024;
    if (/pre.?contact|ancient|prehistoric|paleo|archaic|orient|woodland|archaeolog/.test(text)) return -1000;
    if (/contact period|early contact/.test(text)) return 1625;
    const exact = sortValue(event, {
      fallback: NaN,
      candidates: ["sort_key", "start_year", "date_label", "period", "title", "description"],
      keywordYears: [
        { pattern: /today|present|current|contemporary|modern/, value: 2024 },
        { pattern: /pre.?contact|ancient|prehistoric|paleo|archaic|orient|woodland|archaeolog/, value: -1000 },
        { pattern: /contact period|early contact/, value: 1625 }
      ]
    });
    if (Number.isFinite(exact)) return Math.max(-10000, Math.min(2030, exact));
    if (/colonial|deed|patent|treaty|17th century|18th century/.test(text)) return 1700;
    if (/19th century|20th century|historic|reservation/.test(text)) return 1850;
    return 2000;
  }

  function eraForEvent(event = {}, options = {}) {
    const year = eraYearValue(event, options);
    if (year < 1600) return ERAS[0];
    if (year < 1700) return ERAS[1];
    if (year < 1950) return ERAS[2];
    return ERAS[3];
  }

  function eventMatchesSource(event = {}, sourceType = "", sourceId = "", sourceSlug = "") {
    if (!event) return false;
    const numericSourceId = Number(sourceId);
    const relatedIdMatches = value => {
      if (!Number.isFinite(numericSourceId)) return false;
      return Number(relatedRecordId(value)) === numericSourceId;
    };
    if (sourceType === "site" && relatedIdMatches(event.site)) return true;
    if (sourceType === "wiki" && relatedIdMatches(event.wiki_article)) return true;
    if (sourceType === "calendar_event" && relatedIdMatches(event.calendar_event)) return true;
    if (event.source_type !== sourceType) return false;
    if (sourceSlug && event.source_slug === sourceSlug) return true;
    return Number.isFinite(numericSourceId) && Number(event.source_id) === numericSourceId;
  }

  function relatedRecordId(value) {
    if (value && typeof value === "object") return value.id ?? value.value ?? "";
    return value;
  }

  function recordFromIndex(index, value) {
    if (!index || !hasValue(value) || typeof index.get !== "function") return null;
    const candidates = [value, String(value)];
    const numeric = Number(value);
    if (Number.isFinite(numeric)) candidates.push(numeric);
    for (const candidate of candidates) {
      const record = index.get(candidate);
      if (record) return record;
    }
    return null;
  }

  function contentTarget(event = {}, options = {}) {
    const relatedSite = recordFromIndex(options.siteById, relatedRecordId(event.site));
    if (relatedSite) return { type: "site", record: relatedSite };

    const relatedWiki = recordFromIndex(options.wikiById, relatedRecordId(event.wiki_article));
    if (relatedWiki) return { type: "wiki", record: relatedWiki };

    if (event.source_type === "site") {
      const site = recordFromIndex(options.siteBySlug, event.source_slug)
        || recordFromIndex(options.siteById, event.source_id);
      if (site) return { type: "site", record: site };
    }
    if (event.source_type === "wiki") {
      const wiki = recordFromIndex(options.wikiBySlug, event.source_slug)
        || recordFromIndex(options.wikiById, event.source_id);
      if (wiki) return { type: "wiki", record: wiki };
    }
    if (event.source_type === "calendar_event") {
      const calendarEvent = recordFromIndex(options.calendarBySlug, event.source_slug)
        || recordFromIndex(options.calendarById, event.source_id);
      if (calendarEvent) return { type: "calendar_event", record: calendarEvent };
    }
    return null;
  }

  /**
   * A moment's place in time for ordering lists: its own dates (start year, a
   * YYYYMMDD key or a dated label) first, the raw sort key only when it has none.
   * A raw key such as 16370716 or 164301 is not a year, so it never orders a list.
   */
  function momentOrderValue(event = {}, options = {}) {
    const chronological = chronologicalSortValue(event, { ...options, fallback: NaN });
    return Number.isFinite(chronological) ? chronological : sortValue(event, options);
  }

  // The year a page's list of moments groups this one under, or "".
  function momentYear(event = {}) {
    const year = Math.floor(momentOrderValue(event));
    return Number.isFinite(year) && year < 2101 ? year : "";
  }

  // Moments left off their own place's page too: second copies of a moment beside it, and notes that tell no event
  // (2026-12-16, research-workflow/out-of-place-sections-20261216). Nothing is deleted: take an id out and it shows again.
  const PAGE_HOLDS = new Map([
    [31, "Same moment as #2104 (the end of the Cove Realty case)"],
    [36, "Tells no event"],
    [100, "Tells no event"],
    [111, "Tells no event"],
    [140, "Tells no event"],
    [167, "Same moment as #166 (the museum display at Southold)"],
    [181, "Tells no event"],
    [343, "Same moment as #344 (Occabonack meadow)"],
    [445, "Same moment as #446, with the wrong town"],
    [461, "Same moment as #158 (Matthew Howell's will)"],
    [468, "Same moment as #141 (the survey of Marigies and Mamanock)"],
    [756, "Same moment as #1264 (Sichteyhacky in the treaty of 1645)"],
    [809, "Same moment as #430 (Essachias and Wehahamis)"],
    [834, "Told in #833"],
    [835, "Told in #833"],
    [836, "Told in #833"],
    [856, "Tells no event"],
    [878, "Same moment as #132 (the church crosses the bay)"],
    [881, "Same moment as #908 (the Southold museum's building)"],
    [884, "Same moment as #132 (the church crosses the bay)"],
    [885, "Same moment as #880 (the Bethel-Christian Avenue-Laurel Hill district)"],
    [886, "Same moment as #908 (the Southold museum's building)"],
    [887, "Same moment as #104 (Canoe Place Chapel)"],
    [1388, "Tells no event"],
    [1438, "Told in #30 and #2103 (Cove Realty)"],
    [1446, "Same moment as #870 (Parrish Pond)"],
    [1448, "Tells no event"],
    [2034, "Same moment as #2117 (East Hampton's order of April 26, 1653)"],
    [2057, "Same moment as #2117 (East Hampton's order of April 26, 1653)"],
    [309, "Same moment as #310 (Canoe Place Chapel is moved, May 20, 2015)"],
    [311, "Same moment as #310 (Canoe Place Chapel is moved, May 20, 2015)"],
    [640, "Told in #639 (Paucamp's testimony)"],
    [902, "Told in #8 (the oyster project begins)"],
    [907, "Same moment as #871 (the Garvies Point excavations)"]
  ]);

  function eventsForSource(events = [], sourceType = "", sourceId = "", sourceSlug = "", options = {}) {
    const valueForSort = typeof options.sortValue === "function" ? options.sortValue : event => momentOrderValue(event, options.sortOptions || {});
    return [...(events || [])]
      .filter(event => eventMatchesSource(event, sourceType, sourceId, sourceSlug) && !PAGE_HOLDS.has(Number(event.id)))
      .sort((a, b) =>
        valueForSort(a) - valueForSort(b) ||
        String(a.date_label || "").localeCompare(String(b.date_label || "")) ||
        String(a.title || "").localeCompare(String(b.title || ""))
      );
  }

  // eventsForSource for many sources of one type, in one pass over the moments: for each source ({ id, slug }), the
  // moments eventMatchesSource gives it, in the list's order, then sorted the same way. (Asked one source at a time,
  // every place's "Sites connected to this place" scanned all the moments once per place: about 95 ms at mid.)
  function eventsForSources(events = [], sourceType = "", sources = [], options = {}) {
    const valueForSort = typeof options.sortValue === "function" ? options.sortValue : event => momentOrderValue(event, options.sortOptions || {});
    const relationField = { site: "site", wiki: "wiki_article", calendar_event: "calendar_event" }[sourceType] || "";
    const list = events || [];
    const byRelated = new Map();
    const bySlug = new Map();
    const byId = new Map();
    const add = (index, key, position) => {
      const positions = index.get(key);
      if (positions) positions.push(position);
      else index.set(key, [position]);
    };
    for (let position = 0; position < list.length; position++) {
      const event = list[position];
      if (!event || PAGE_HOLDS.has(Number(event.id))) continue;
      if (relationField) {
        const related = Number(relatedRecordId(event[relationField]));
        if (Number.isFinite(related)) add(byRelated, related, position);
      }
      if (event.source_type !== sourceType) continue;
      add(bySlug, event.source_slug, position);
      const id = Number(event.source_id);
      if (Number.isFinite(id)) add(byId, id, position);
    }
    return (sources || []).map(source => {
      // As eventsForSource's default: a missing id is "" (so 0).
      const numericSourceId = Number(source?.id === undefined ? "" : source.id);
      const slug = source?.slug;
      const matched = new Set();
      const take = positions => { if (positions) for (const position of positions) matched.add(position); };
      if (Number.isFinite(numericSourceId)) {
        if (relationField) take(byRelated.get(numericSourceId));
        take(byId.get(numericSourceId));
      }
      if (slug) take(bySlug.get(slug));
      return [...matched]
        .sort((a, b) => a - b)
        .map(position => list[position])
        .sort((a, b) =>
          valueForSort(a) - valueForSort(b) ||
          String(a.date_label || "").localeCompare(String(b.date_label || "")) ||
          String(a.title || "").localeCompare(String(b.title || ""))
        );
    });
  }

  function locationLabel(event = {}, options = {}) {
    const clean = value => cleanText(options, value);
    const explicit = clean(event.location_label || event.location || event.place_label || "");
    if (explicit) return explicit;
    if (event.source_type === "site" && event.source_title) return clean(event.source_title);
    const hasMappedLocation = typeof options.hasMappedLocation === "function"
      ? options.hasMappedLocation(event)
      : Boolean(event.latitude && event.longitude);
    return hasMappedLocation ? (options.mappedLabel || "Mapped location") : "";
  }

  // Editorial review, 2026-09-23: source notes remain in articles, not the overview.
  const BROWSE_HOLDS = new Map([
    [11, "Anecdotal burial location; no substantiated dated event"],
    [81, "Publication date conflated with a burial disturbance ten years earlier"],
    [111, "Living-community overview, not a discrete dated moment"],
    [144, "Legend assigned an unsupported precise year"],
    [145, "Voyage date conflicts with the other documented Block events"],
    [165, "Museum history conflates early excavations and later advocacy"],
    [186, "Later publication description of a burial place, not a dated action"],
    [266, "Broad whaling overview extends beyond its assigned date range"],
    [295, "Undated interpretive overview; retain in the article"],
    [298, "Missionary overview conflates multiple decades under 1740"],
    [6, "Local fencing permission without a documented Native-history connection"],
    [131, "Publication reference rather than a dated historical action"],
    [140, "Unresolved research note; clearer chapel events are available"],
    [181, "1896 date is not supported by the description of a 1911 source"],
    [445, "Citation and Native-history connection require review"],
    [447, "Patent citation explicitly awaits review"],
    [620, "Undated archaeological overview rather than a discrete moment"],
    [629, "Unresolved person and deed context"],
    [833, "Unresolved deed-or-lease description; duplicate wording"],
    [834, "Unresolved deed-or-lease description; duplicate wording"],
    [835, "Unresolved deed-or-lease description; duplicate wording"],
    [836, "Unresolved deed-or-lease description; duplicate wording"],
    [1648, "Gallery opening does not establish Native participation in this event"],
    [1705, "Library founding is not itself a Native-history event"],
    [1706, "Library building opening is not itself a Native-history event"],
    [1710, "Museum relocation is not itself a Native-history event"],
    // Historic Moments audit, 2026-11-07: a moment kept for a second place (same text, or
    // the same title and date in vaguer words) shows once on the timeline, as its first copy.
    [109, "Same moment as #38 (Paul Cuffee's ordination), kept for the Unkechaug reservation"],
    [72, "Same moment as #51 (the museum committee's fundraising), kept for the reservation"],
    [150, "Same moment as #57 (Samson Occom at Montauk), kept for Montaukett land"],
    [108, "Same moment as #59 (Azariah Horton's mission), kept for the Unkechaug reservation"],
    [1643, "Same moment as #1577 (Bunn's decoys at the Sportsmen's Show), kept for Duck Decoys"],
    [1647, "Same moment as #1644 (the Elders' waterfowl knowledge), kept for the black duck"],
    [1857, "Same moment as #1854 (Dongan's patent to Nicoll), kept for Sexton Island"],
    [1272, "Same moment as #394 (Kieft's Canarsie grant), in vaguer words"],
    [1273, "Same moment as #413 (the Conomsset petition), in vaguer words"],
    [1258, "Same moment as #598 (the Nissequogue boundary dispute), in vaguer words"],
    [1261, "Same moment as #787 (Tobacus in the Brookhaven deed), in vaguer words"],
    [876, "Same moment as #858 (Shinnecock federal recognition)"],
    [885, "Same moment as #880 (the Bethel-Christian Avenue-Laurel Hill district)"],
    [1254, "Same moment as #915 (the Yennecott purchase), in vaguer words"],
    [1255, "Same moment as #916 (Paucamp in a North Fork deed), in vaguer words"],
    [1262, "Same moment as #920 (Jefferson's Unkechaug vocabulary), in vaguer words"],
    [191, "Same moment as #47 (St. Matthew's Chapel moves), kept for Freetown"],
    [774, "Same purchase as #729 (three meadow necks, 1658), told for another neck"],
    // 2026-12-13: #1477 told the December 8, 1690 Rattlesnake Neck deed under December 3; it now carries #831's words.
    [1477, "Same moment as #831"],
    // 2026-12-07 (Jeremy): being in a photograph is not a historic moment. The pictures stay on the people's pages.
    [1400, "A photograph of a person at an event, not itself a historic moment"],
    [1429, "A photograph of a person at an event, not itself a historic moment"],
    [1426, "A photograph of a person, not itself a historic moment"],
    [1564, "A photograph of a person, not itself a historic moment"]
  ]);

  // On This Date (Jeremy, 2026-12-15: "dont feature if no media, and always make sure someone with 0 knowledge could
  // understand"). The day's stories are written by hand in on-this-date/cards.json, each with its own picture and a few
  // plain sentences that need no other page to make sense. build-on-this-date.js makes one small file per month from
  // them. The desktop welcome and notice, the phone and app notice and the places' calendar marks all read them here. A
  // day without a story shows no On This Date. A new dated moment leads a day only once its card is written.
  const onThisDateFiles = new Map();
  const onThisDateRequests = new Map();

  // One of those files ("12", or "places"), asked for once. A file that couldn't be read is asked for again next time.
  function loadOnThisDateFile(name) {
    if (!onThisDateRequests.has(name)) {
      onThisDateRequests.set(name, fetch(`assets/data/on-this-date/${name}.json`, { cache: "no-cache" })
        .then(response => response.ok ? response.json() : Promise.reject(new Error(`On This Date returned ${response.status}`)))
        .then(content => { onThisDateFiles.set(name, content); })
        .catch(() => { onThisDateRequests.delete(name); }));
    }
    return onThisDateRequests.get(name);
  }

  function onThisDateCards(dateKey) {
    const day = String(dateKey || "").slice(5);
    return onThisDateFiles.get(day.slice(0, 2))?.[day] || [];
  }

  // The day's one story, or null; a day with several takes them in turn, a year each.
  function onThisDateCard(dateKey) {
    const cards = onThisDateCards(dateKey);
    return cards.length ? cards[Number(String(dateKey).slice(0, 4)) % cards.length] : null;
  }

  // The card written for a dated moment, among the months read so far: its picture stands at the moment when the moment is
  // opened from the notice, the welcome, a calendar mark, the phone's notification or a link.
  function cardForMoment(eventId) {
    for (const [name, days] of onThisDateFiles) {
      const card = name !== "places" && Object.values(days).flat().find(item => String(item.id) === String(eventId));
      if (card) return card;
    }
    return null;
  }

  function loadOnThisDate(dateKey) {
    return loadOnThisDateFile(String(dateKey || "").slice(5, 7)).then(() => onThisDateCard(dateKey));
  }

  // Ten places to begin with, in the same form (a picture, a title, a few plain sentences), for days without a story.
  function placesToBegin() {
    return onThisDateFiles.get("places") || [];
  }

  function loadPlacesToBegin() {
    return loadOnThisDateFile("places").then(placesToBegin);
  }

  function browseExclusionReason(event = {}) {
    // One moment per place for Tooker's 1911 book (published September 15, 1911): kept on the place, not browsed.
    if (/^(?:September 15, )?1911$/.test(String(event.date_label || "").trim()) && / in Indian Place-Names$/i.test(String(event.title || ""))) {
      return "Repeated book-entry publication; retain the source in the place article";
    }
    return BROWSE_HOLDS.get(Number(event.id)) || PAGE_HOLDS.get(Number(event.id)) || "";
  }

  function completeSentences(text) {
    // Protect names, titles, dates, initials and decimals before finding sentence boundaries.
    const protectedText = String(text || "")
      .replace(/\b(?:Mr|Mrs|Ms|Dr|Rev|Col|Capt|Gen|St|Sr|Jr|Prof|Aug|Sept|Oct|Nov|Dec|Jan|Feb|Mar|Apr|Jun|Jul|vol|pp|p|ca|c)\./gi, value => value.replace(/\./g, "\uE000"))
      .replace(/\b(?:[A-Z]\.)+/g, value => value.replace(/\./g, "\uE000"))
      .replace(/(\d)\.(?=\d)/g, "$1\uE000");
    return (protectedText.match(/[^.!?]+(?:[.!?]+["”’']*(?:\s+|$)|$)/g) || [protectedText])
      .map(sentence => sentence.replace(/\uE000/g, ".").trim()).filter(Boolean);
  }

  function teaser(event = {}, options = {}) {
    const limit = Number(options.limit || 180);
    const text = cleanText(options, event.description || event.summary || "")
      .replace(/\s+/g, " ")
      .trim();
    if (text) {
      const cleaned = options.removeLeadingDate
        ? text.replace(/^\s*(in\s+)?(\d{3,4}s?|\d{3,4}(?:-\d{2,4})?|precontact|contact period|historic|contemporary)\s*[,:\-\u2013]?\s*/i, "").trim()
        : text;
      const sentences = completeSentences(cleaned);
      if (options.completeThought) {
        let result = sentences[0] || cleaned;
        for (const sentence of sentences.slice(1)) {
          if (result.length + sentence.length + 1 > limit) break;
          result += ` ${sentence}`;
        }
        return result;
      }
      const firstSentence = options.preferFirstSentence ? sentences[0] || cleaned : cleaned;
      return firstSentence.length > limit ? `${firstSentence.slice(0, Math.max(0, limit - 3)).trim()}...` : firstSentence;
    }
    const source = cleanText(options, event.source_title || "");
    if (source && options.sourceFallback !== false) return `Connected to ${source}.`;
    return options.fallback || "";
  }

  // A notice's lines for a moment: whole sentences of its own text. A picture's caption and the footnote marks are
  // left out, and there is no "Connected to …" stand-in: with no text yet, the notice shows its date and title alone.
  function storySummary(event = {}, options = {}) {
    const limit = Number(options.limit || 220);
    const text = cleanText(options, String(event.description || event.summary || "")
      .replace(/<figure\b[\s\S]*?<\/figure>/gi, " ")
      .replace(/<sup\b[^>]*>[\s\S]*?<\/sup>/gi, ""))
      .replace(/\s+/g, " ")
      .trim();
    if (!text) return "";
    const sentences = completeSentences(text);
    let result = sentences[0] || text;
    for (const sentence of sentences.slice(1)) {
      if (result.length + sentence.length + 1 > limit) break;
      result += ` ${sentence}`;
    }
    return result;
  }

  function waitForMediaElement(element, options = {}) {
    const selector = String(options.mediaSelector || "img");
    const timeoutMs = Math.max(250, Number(options.timeoutMs) || 3500);
    const media = [
      ...(element?.matches?.(selector) ? [element] : []),
      ...Array.from(element?.querySelectorAll?.(selector) || [])
    ];
    if (!media.length) return Promise.resolve();
    const waitForImage = image => new Promise(resolve => {
      let settled = false;
      let timer = null;
      const cleanup = () => {
        image.removeEventListener?.("load", onLoad);
        image.removeEventListener?.("error", onError);
        if (timer) clearTimeout(timer);
      };
      const finish = () => {
        if (settled) return;
        settled = true;
        cleanup();
        resolve();
      };
      const decodeThenFinish = () => {
        const decoded = typeof image.decode === "function" ? image.decode() : null;
        if (decoded?.then) decoded.then(finish).catch(finish);
        else finish();
      };
      const onLoad = () => decodeThenFinish();
      const onError = () => {
        const failedSource = String(image.currentSrc || image.src || "");
        setTimeout(() => {
          const replacementSource = String(image.currentSrc || image.src || "");
          if (replacementSource && replacementSource !== failedSource && !image.complete) return;
          if (replacementSource && replacementSource !== failedSource && Number(image.naturalWidth || 0) > 0) {
            decodeThenFinish();
            return;
          }
          finish();
        }, 0);
      };
      try {
        image.loading = "eager";
      } catch (_) {}
      image.addEventListener?.("load", onLoad);
      image.addEventListener?.("error", onError);
      timer = setTimeout(finish, timeoutMs);
      if (image.complete) {
        if (Number(image.naturalWidth || 0) > 0) decodeThenFinish();
        else onError();
      }
    });
    return Promise.all(media.map(waitForImage)).then(() => undefined);
  }

  function progressivelyAppendMediaItems(options = {}) {
    const container = options.container;
    const items = Array.isArray(options.items) ? options.items : [];
    const createItem = typeof options.createItem === "function" ? options.createItem : () => null;
    const waitForMedia = typeof options.waitForMedia === "function"
      ? options.waitForMedia
      : element => waitForMediaElement(element, options);
    const schedule = typeof options.schedule === "function"
      ? options.schedule
      : callback => {
          if (typeof requestAnimationFrame === "function") return requestAnimationFrame(callback);
          return setTimeout(callback, 16);
        };
    let cancelled = false;
    let resolveFinished;
    const finished = new Promise(resolve => { resolveFinished = resolve; });
    const controller = {
      cancel() {
        if (cancelled) return;
        cancelled = true;
        resolveFinished?.({ cancelled: true, rendered: controller.rendered, total: items.length });
        resolveFinished = null;
      },
      finished,
      rendered: 0,
      total: items.length
    };

    const finish = result => {
      if (!resolveFinished) return;
      resolveFinished(result);
      resolveFinished = null;
    };
    const run = async () => {
      if (!container || !items.length) {
        options.onComplete?.({ rendered: 0, total: items.length });
        finish({ cancelled: false, rendered: 0, total: items.length });
        return;
      }
      const prefetch = Math.max(1, Math.min(4, Math.floor(Number(options.prefetch)) || 1));
      const pending = new Map();
      const prepare = index => {
        if (cancelled || index >= items.length || pending.has(index)) return;
        const item = items[index];
        const element = createItem(item, index);
        if (!element) { pending.set(index, null); return; }
        element.hidden = true;
        const beforeNode = typeof options.beforeNode === "function" ? options.beforeNode() : options.beforeNode;
        container.insertBefore(element, beforeNode?.parentNode === container ? beforeNode : null);
        let ready;
        try { ready = Promise.resolve(waitForMedia(element, item, index)).catch(() => {}); }
        catch (_) { ready = Promise.resolve(); }
        pending.set(index, {element, item, ready});
      };
      for (let index = 0; index < prefetch; index += 1) prepare(index);
      for (let index = 0; index < items.length; index += 1) {
        if (cancelled) return;
        const next = pending.get(index);
        if (next) await next.ready;
        if (cancelled) return;
        pending.delete(index);
        if (next) {
          next.element.hidden = false;
          controller.rendered += 1;
          options.onItemReady?.(next.element, next.item, index, controller.rendered);
        }
        prepare(index + prefetch);
        if (index < items.length - 1) {
          await new Promise(resolve => schedule(resolve));
        }
      }
      if (cancelled) return;
      const result = { cancelled: false, rendered: controller.rendered, total: items.length };
      options.onComplete?.(result);
      finish(result);
    };
    run();
    return controller;
  }

  function buildBiographyTimelineData(options = {}) {
    const article = options.article || {};
    const path = options.path || null;
    const events = Array.isArray(options.events) ? options.events : [];
    const pathPlaces = Array.isArray(path?.places) ? path.places : [];
    if (!pathPlaces.length && !events.length) return null;

    const matchesEvent = typeof options.matchesEvent === "function" ? options.matchesEvent : () => false;
    const coordinatesForEvent = typeof options.coordinatesForEvent === "function" ? options.coordinatesForEvent : () => null;
    const sortForEvent = typeof options.sortValue === "function" ? options.sortValue : event => momentOrderValue(event);
    const dateLabelForEvent = typeof options.dateLabel === "function" ? options.dateLabel : event => rangeLabel(event);
    const titleForEvent = typeof options.title === "function" ? options.title : event => cleanText(options, event.title || event.source_title || "Historic moment");
    const locationForEvent = typeof options.location === "function" ? options.location : event => locationLabel(event, options);
    const descriptionHtmlForEvent = typeof options.descriptionHtml === "function" ? options.descriptionHtml : event => displayDescription(event);
    const sourceNoteForEvent = typeof options.sourceNote === "function" ? options.sourceNote : event => sourceText(event, options);
    const reasonTextForEvent = typeof options.reasonText === "function" ? options.reasonText : event => cleanText(options, displayDescription(event));
    const escape = typeof options.escapeHtml === "function" ? options.escapeHtml : value => String(value || "");
    const usedPathIndexes = new Set();

    const entries = events.map((event, eventIndex) => {
      const matchIndex = pathPlaces.findIndex((place, index) => !usedPathIndexes.has(index) && matchesEvent(place, event));
      const matchedPlace = matchIndex >= 0 ? pathPlaces[matchIndex] : null;
      if (matchIndex >= 0) usedPathIndexes.add(matchIndex);
      const locationText = locationForEvent(event) || matchedPlace?.place || "";
      const entryTitle = matchedPlace?.eventTitle || titleForEvent(event);
      const reason = reasonTextForEvent(event) || matchedPlace?.reason || "";
      const rawDateLabel = dateLabelForEvent(event);
      const chronologicalSort = chronologicalSortValue(event, options);
      const fallbackSort = sortForEvent(event);
      // The description HTML is made when first read and then kept. The map's walking people build every biography's
      // timeline for its places and dates and never read it; making it (auto-linked) for every moment was most of that
      // build. A timeline panel reads it as it renders, so it gets the same HTML at the same moment as before.
      let descriptionHtml;
      return {
        type: "moment",
        event,
        originalOrder: eventIndex,
        sort: Number.isFinite(chronologicalSort) ? chronologicalSort : fallbackSort,
        dateLabel: usefulDateLabel(rawDateLabel, event, options),
        title: entryTitle,
        location: locationText,
        get descriptionHtml() {
          if (descriptionHtml === undefined) descriptionHtml = descriptionHtmlForEvent(event);
          return descriptionHtml;
        },
        set descriptionHtml(value) {
          descriptionHtml = value;
        },
        sourceNote: sourceNoteForEvent(event),
        coordinates: coordinatesForEvent(event) || matchedPlace?.coordinates || null,
        label: entryTitle,
        place: locationText,
        // What the person does there, in the stop's own words, when the stop says it.
        task: matchedPlace?.task,
        reason
      };
    });

    pathPlaces.forEach((place, index) => {
      if (usedPathIndexes.has(index)) return;
      const dateLabel = usefulDateLabel(place.dateLabel || place.date_label || "", place, options);
      const chronologicalSort = chronologicalSortValue({ ...place, dateLabel }, options);
      entries.push({
        type: "place",
        originalOrder: events.length + index,
        sort: Number.isFinite(chronologicalSort) ? chronologicalSort : 900000 + index,
        dateLabel,
        title: place.label,
        location: place.place,
        descriptionHtml: `<p>${escape(place.reason || "")}</p>`,
        sourceNote: `See the footnoted biography text and References for ${article?.title || "this biography"}; this place entry is a broad map aid.`,
        coordinates: place.coordinates,
        label: place.label,
        place: place.place,
        task: place.task,
        reason: place.reason
      });
    });

    if (!entries.length) return null;
    entries.sort((a, b) =>
      safeSortNumber(a.sort) - safeSortNumber(b.sort) ||
      String(a.dateLabel || "").localeCompare(String(b.dateLabel || "")) ||
      safeSortNumber(a.originalOrder) - safeSortNumber(b.originalOrder) ||
      String(a.title || "").localeCompare(String(b.title || ""))
    );

    const mappedPlaces = [];
    entries.forEach(entry => {
      if (!Array.isArray(entry.coordinates) || !entry.coordinates.every(Number.isFinite)) return;
      entry.mapOrder = mappedPlaces.length + 1;
      entry.pathIndex = mappedPlaces.length;
      mappedPlaces.push({
        label: entry.title || entry.label || `Place ${entry.mapOrder}`,
        title: entry.title || entry.label || `Place ${entry.mapOrder}`,
        dateLabel: entry.dateLabel || "",
        place: entry.location || entry.place || "",
        coordinates: entry.coordinates,
        ...(entry.task ? { task: entry.task } : {}),
        reason: entry.reason || cleanText(options, entry.descriptionHtml || ""),
        order: entry.mapOrder,
        eventId: entry.event?.id || "",
        event_id: entry.event?.id || ""
      });
    });

    return {
      title: path?.title || `${article?.title || "Biography"} timeline and places`,
      note: path?.note || "Numbered entries use broad locations where source material supports a mappable place.",
      entries,
      places: mappedPlaces
    };
  }

  const biographyRouteSignatures = new WeakMap();
  function biographyRouteSignature(places = []) {
    if (biographyRouteSignatures.has(places)) return biographyRouteSignatures.get(places);
    const signature = places.map(place => {
      const coordinates = Array.isArray(place) ? place : place?.coordinates;
      return `${coordinates?.join(",") || ""}:${place?.skipToNext ? 1 : 0}${place?.skipFromPrevious ? 1 : 0}${place?.passThrough ? 1 : 0}`;
    }).join("|");
    biographyRouteSignatures.set(places, signature);
    return signature;
  }

  // Reconcile an enriched route at the current map position, rather than
  // keeping obsolete shortcuts or scaling elapsed time into a distant segment.
  function nearestBiographyRouteElapsed(timeline = [], coordinates, preferredElapsed = 0) {
    if (!coordinates?.every(Number.isFinite)) return 0;
    let cursor = 0, bestDistance = Infinity, bestTimeDistance = Infinity, result = 0;
    for (const item of timeline) {
      const start = item.start || item.point, end = item.end || start;
      const duration = Number(item.duration) || 0;
      if (start && end && item.type !== "reset" && item.type !== "fade-out" && item.type !== "fade-in") {
        const dx = end[0] - start[0], dy = end[1] - start[1], length = dx * dx + dy * dy;
        const t = length ? Math.max(0, Math.min(1, ((coordinates[0] - start[0]) * dx + (coordinates[1] - start[1]) * dy) / length))
          : Math.max(0, Math.min(1, (preferredElapsed - cursor) / (duration || 1)));
        const distance = (start[0] + dx * t - coordinates[0]) ** 2 + (start[1] + dy * t - coordinates[1]) ** 2;
        const elapsed = cursor + duration * t, timeDistance = Math.abs(elapsed - preferredElapsed);
        if (distance < bestDistance - 1e-12 || (Math.abs(distance - bestDistance) <= 1e-12 && timeDistance < bestTimeDistance)) {
          bestDistance = distance; bestTimeDistance = timeDistance; result = elapsed;
        }
      }
      cursor += duration;
    }
    return result;
  }

  // One illustrative map pace for every person, independent of route length,
  // point density and latitude. Short segments must not each add a time floor.
  function biographyTravelDuration(start, end) {
    if (![start, end].every(p => Array.isArray(p) && p.length >= 2 && p.slice(0, 2).every(Number.isFinite))) return 0;
    const radians = Math.PI / 180;
    const lat1 = start[1] * radians, lat2 = end[1] * radians;
    const a = Math.sin((lat2 - lat1) / 2) ** 2
      + Math.cos(lat1) * Math.cos(lat2) * Math.sin((end[0] - start[0]) * radians / 2) ** 2;
    const metres = 6371000 * 2 * Math.asin(Math.sqrt(Math.min(1, Math.max(0, a))));
    return metres / 6 * 1000;
  }

  // What the map shows of a person, given where their route has them. A route can be redrawn while its person is out
  // walking (the archive's moments arrive some 20 seconds after the page and add stops). When the new route does not
  // pass where they stand, they fade out there and fade in on it. Until 2026-12-15 the icon was slid there in one
  // second: people were seen rushing over the map, up to kilometres, soon after it opened.
  // controller: the person's motion controller (its signature names the route; coordinates is what was last shown).
  const BIOGRAPHY_REJOIN_FADE_MS = 1000;
  const BIOGRAPHY_REJOIN_HIDDEN_MS = 1200;
  // A step this long at most, so a late frame never skips the moment in which the person is out of sight.
  const BIOGRAPHY_REJOIN_MAX_STEP_MS = 1000;
  // Two seconds' walk is not a jump: the next step of an ordinary walk covers it.
  const BIOGRAPHY_REJOIN_MIN_WALK_MS = 2000;
  function biographyShownMotion(controller, motion, now = performance.now()) {
    if (controller.shownSignature !== controller.signature) {
      const known = controller.shownSignature !== undefined;
      controller.shownSignature = controller.signature;
      if (known && biographyTravelDuration(controller.coordinates, motion.coordinates) > BIOGRAPHY_REJOIN_MIN_WALK_MS) {
        if (controller.leaving) {
          // Changed again before they were back: still fading out, go on with that; else stay out of sight.
          controller.leavingMs = Math.min(controller.leavingMs, BIOGRAPHY_REJOIN_FADE_MS);
        } else {
          controller.leaving = controller.coordinates;
          controller.leavingMs = 0;
        }
        controller.leavingAt = now;
      }
    }
    if (controller.leaving) {
      controller.leavingMs += Math.max(0, Math.min(now - controller.leavingAt, BIOGRAPHY_REJOIN_MAX_STEP_MS));
      controller.leavingAt = now;
      const back = controller.leavingMs - BIOGRAPHY_REJOIN_FADE_MS - BIOGRAPHY_REJOIN_HIDDEN_MS;
      if (controller.leavingMs < BIOGRAPHY_REJOIN_FADE_MS) {
        controller.coordinates = controller.leaving;
        return { ...motion, coordinates: controller.leaving, opacity: 1 - controller.leavingMs / BIOGRAPHY_REJOIN_FADE_MS, phase: "fade-out" };
      }
      if (back < BIOGRAPHY_REJOIN_FADE_MS) {
        controller.coordinates = motion.coordinates;
        return back < 0 ? { ...motion, opacity: 0, phase: "reset" } : { ...motion, opacity: back / BIOGRAPHY_REJOIN_FADE_MS, phase: "fade-in" };
      }
      controller.leaving = null;
    }
    controller.coordinates = motion.coordinates;
    return motion;
  }

  // People whose records name one shared place stroll there. Around the place's own point they stood in a heap, their
  // names over each other and over the place's name (Poospatuck, 2026-12-15), so each has a spot of their own to stroll
  // around: on the same land, kept apart from the others and from the pin at street zoom. The spots are only for the
  // drawing; no source places the person there, and the place in their biography stays the shared one.
  const BIOGRAPHY_STROLL_SPOTS = {
    "donald-treadwell-lone-otter": { at: [-72.82904, 40.79073], radius: 0.0003 },
    "richard-ward-unkechaug-sachem": { at: [-72.83204, 40.78973], radius: 0.0003 },
    "chief-harry-wallace-of-the-unkechaug": { at: [-72.83679, 40.78973], radius: 0.0003 },
    "mary-rebecca-bunn-aunt-becky": { at: [-72.43413, 40.87215], radius: 0.0006 },
    "eliza-fowler-beaman": { at: [-72.42813, 40.87435], radius: 0.0006 },
    "mocomanto-shinnecock-sachem-1640": { at: [-72.393, 40.8844], radius: 0.0006 },
    "sunksquaws-and-indigenous-womens-leadership": { at: [-72.38775, 40.887], radius: 0.0006 }
  };
  // The spot a person strolls around and how far (degrees); origin: the place their biography names.
  function biographyStroll(slug, origin, radius) {
    return BIOGRAPHY_STROLL_SPOTS[slug] || { at: origin, radius };
  }

  // Pick once per person per page load. Rebuilds and layer toggles keep the
  // same phase; new visits get a fresh spread along visible moving segments.
  const biographyStartFractions = new Map();
  // Where each person stood when the page opened, so later people start away from them.
  const biographyStartPoints = new Map();
  const BIOGRAPHY_START_TRIES = 16;
  const BIOGRAPHY_START_SPACING_KM = 6;
  // The Long Island view (as LONG_ISLAND_VIEW_BOUNDS): a start inside it is seen on arrival.
  const BIOGRAPHY_START_VIEW = [[-74.35, 40.32], [-71.48, 41.36]];

  function biographyMovePointAt(timeline, fraction, duration) {
    let remaining = fraction * duration;
    for (const item of timeline) {
      if (item.type !== "move") continue;
      const span = Math.max(0, Number(item.duration) || 0);
      if (remaining < span) {
        const start = item.start, end = item.end;
        if (![start, end].every(p => Array.isArray(p) && Number.isFinite(p[0]) && Number.isFinite(p[1]))) return null;
        const t = remaining / span;
        return [start[0] + (end[0] - start[0]) * t, start[1] + (end[1] - start[1]) * t];
      }
      remaining -= span;
    }
    return null;
  }

  function biographyStartGapKm(point) {
    const across = 111.32 * Math.cos(point[1] * Math.PI / 180);
    let nearest = Infinity;
    for (const other of biographyStartPoints.values()) {
      nearest = Math.min(nearest, Math.hypot((other[0] - point[0]) * across, (other[1] - point[1]) * 110.57));
    }
    return nearest;
  }

  // A random point on the person's own moving route, tried a few times so it lands away from the people already
  // placed (and inside the Long Island view when the route passes through it). Routes without coordinates keep a
  // single plain draw.
  function biographyStartFraction(slug, timeline, duration) {
    const score = point => {
      const [[west, south], [east, north]] = BIOGRAPHY_START_VIEW;
      const inside = point[0] >= west && point[0] <= east && point[1] >= south && point[1] <= north;
      return Math.min(biographyStartGapKm(point), BIOGRAPHY_START_SPACING_KM) + (inside ? BIOGRAPHY_START_SPACING_KM : 0);
    };
    let best = Math.random(), bestPoint = biographyMovePointAt(timeline, best, duration);
    if (!bestPoint) return best;
    let bestScore = score(bestPoint);
    for (let tries = 1; tries < BIOGRAPHY_START_TRIES && bestScore < BIOGRAPHY_START_SPACING_KM * 2; tries += 1) {
      const fraction = Math.random(), point = biographyMovePointAt(timeline, fraction, duration);
      const value = point ? score(point) : -1;
      if (value > bestScore) { best = fraction; bestPoint = point; bestScore = value; }
    }
    biographyStartPoints.set(slug, bestPoint);
    return best;
  }

  function biographyInitialElapsed(slug, timeline = []) {
    const duration = timeline.reduce((sum, item) => sum + (item.type === "move" ? Math.max(0, Number(item.duration) || 0) : 0), 0);
    if (!biographyStartFractions.has(slug)) {
      biographyStartFractions.set(slug, duration ? biographyStartFraction(slug, timeline, duration) : Math.random());
    }
    if (!duration) return 0;
    let remaining = biographyStartFractions.get(slug) * duration, cursor = 0;
    for (const item of timeline) {
      const span = Math.max(0, Number(item.duration) || 0);
      if (item.type === "move") {
        if (remaining < span) return cursor + remaining;
        remaining -= span;
      }
      cursor += span;
    }
    return 0;
  }

  window.NLI_TIMELINE_UTILS = {
    biographyTravelDuration,
    biographyInitialElapsed,
    biographyRouteSignature,
    nearestBiographyRouteElapsed,
    biographyShownMotion,
    biographyStroll,
    footnoteSources,
    displayDescription,
    sourceUrl,
    sourceReferences,
    sourceText,
    stripDuplicateOverviewMedia,
    overviewIsRedundant,
    undatedHistory,
    periodLabel,
    rangeLabel,
    dateValue,
    sortValue,
    chronologicalSortValue,
    eras: ERAS,
    eraYearValue,
    eraForEvent,
    eventMatchesSource,
    contentTarget,
    eventsForSource,
    eventsForSources,
    locationLabel,
    teaser,
    completeSentences,
    browseExclusionReason,
    onThisDateCards,
    onThisDateCard,
    cardForMoment,
    loadOnThisDate,
    placesToBegin,
    loadPlacesToBegin,
    storySummary,
    momentOrderValue,
    momentYear,
    waitForMediaElement,
    progressivelyAppendMediaItems,
    buildBiographyTimelineData
  };
}());
