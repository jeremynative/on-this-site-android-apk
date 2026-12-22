(function () {
  const DATE_LABEL_MONTHS = {
    january: "01",
    february: "02",
    march: "03",
    april: "04",
    may: "05",
    june: "06",
    july: "07",
    august: "08",
    september: "09",
    october: "10",
    november: "11",
    december: "12"
  };

  function eventTypeLabel(value) {
    return String(value || "event")
      .replace(/_/g, " ")
      .replace(/\b\w/g, letter => letter.toUpperCase());
  }

  function eventDateRange(event = {}, options = {}) {
    if (event.is_permanent || event.on_view_status === "permanent") return "Permanent collection";
    const startValue = event.start_datetime || event.start_date;
    const endValue = event.end_datetime || event.end_date;
    const start = startValue ? new Date(startValue) : null;
    const end = endValue ? new Date(endValue) : null;
    const dateOptions = options.dateOptions || { month: "short", day: "numeric", year: "numeric" };
    if (start && end) return `${start.toLocaleDateString(undefined, dateOptions)} - ${end.toLocaleDateString(undefined, dateOptions)}`;
    if (start) return start.toLocaleDateString(undefined, dateOptions);
    if (event.collection_date) return `Collected ${new Date(event.collection_date).toLocaleDateString(undefined, dateOptions)}`;
    return eventTypeLabel(event.event_type || event.status);
  }

  function isCalendarEventActive(event = {}, deps = {}) {
    const normalizeText = deps.normalizeText || (value => String(value || "").toLowerCase().trim());
    const localDateKey = deps.localDateKey || (() => new Date().toISOString().slice(0, 10));
    const publishStatus = normalizeText(event.status);
    if (publishStatus && !/published|current|active|on view|permanent/.test(publishStatus)) return false;
    const viewStatus = normalizeText(event.on_view_status || event.status);
    if (viewStatus && !/published|current|active|on view|permanent/.test(viewStatus)) return false;
    const today = localDateKey();
    const start = String(event.start_datetime || event.start_date || "").slice(0, 10);
    const end = String(event.end_datetime || event.end_date || "").slice(0, 10);
    if (end) return (!start || start <= today) && end >= today;
    if (start) return start === today;
    return Boolean(event.is_permanent || viewStatus.includes("permanent"));
  }

  function isCalendarEventCurrentOrUpcoming(event = {}, deps = {}) {
    const normalizeText = deps.normalizeText || (value => String(value || "").toLowerCase().trim());
    const localDateKey = deps.localDateKey || (() => new Date().toISOString().slice(0, 10));
    const publishStatus = normalizeText(event.status);
    if (publishStatus && !/published|current|active|on view|permanent|planned/.test(publishStatus)) return false;
    const viewStatus = normalizeText(event.on_view_status);
    if (/closed|archived|draft/.test(viewStatus)) return false;
    const today = localDateKey();
    const start = String(event.start_datetime || event.start_date || "").slice(0, 10);
    const end = String(event.end_datetime || event.end_date || "").slice(0, 10);
    if (end) return end >= today;
    return Boolean(start && start >= today);
  }

  function normalizeCalendarEvents(events, deps = {}) {
    const siteCenter = deps.siteCenter || (() => null);
    return (events || [])
      .filter(event => !event.status || event.status === "published")
      .map(event => {
        const geometry = event.geojson || null;
        return {
          ...event,
          slug: event.slug || String(event.id),
          center: siteCenter(geometry)
        };
      })
      .filter(event => event.title && event.center);
  }

  function calendarDate(value = new Date()) {
    const raw = value && typeof value === "object" && !(value instanceof Date)
      ? (value.start_datetime || value.start_date || value.end_datetime || value.end_date || value.collection_date)
      : value;
    if (raw instanceof Date) return raw;
    if (!raw) return null;
    const parsed = new Date(raw);
    return Number.isNaN(parsed.getTime()) ? null : parsed;
  }

  function calendarDayNumber(value = new Date()) {
    const day = Number(calendarDate(value)?.getDate?.());
    return Number.isFinite(day) && day >= 1 && day <= 31 ? String(day) : "";
  }

  function calendarMonthDay(value = new Date()) {
    if (value && typeof value === "object" && !(value instanceof Date)) {
      const start = calendarMonthDay(value.start_datetime || value.start_date || "");
      const end = calendarMonthDay(value.end_datetime || value.end_date || "");
      if (start && end && start !== end) return `${start}–${end}`;
    }
    const date = calendarDate(value);
    const month = Number(date?.getMonth?.()) + 1;
    const day = Number(date?.getDate?.());
    return Number.isFinite(month) && month >= 1 && month <= 12 && Number.isFinite(day) && day >= 1 && day <= 31
      ? `${month}/${day}`
      : "";
  }

  function calendarBadgeMarkup(value = new Date(), extraClass = "") {
    const className = ["calendar-date-badge", "on-this-day-badge", calendarMonthDay(value).includes("–") ? "calendar-date-range" : "", extraClass].filter(Boolean).join(" ");
    return `<span class="${className}" aria-hidden="true"><span class="calendar-date-badge-date on-this-day-badge-date">${calendarMonthDay(value)}</span></span>`;
  }

  function onThisDayCalendarMarkup(date = new Date()) {
    return calendarBadgeMarkup(date);
  }

  function dateLabelMonthDay(dateLabel) {
    const text = String(dateLabel || "").trim();
    const match = text.match(/\b(January|February|March|April|May|June|July|August|September|October|November|December)\s+(\d{1,2})(?:st|nd|rd|th)?\b/i);
    if (!match) return "";
    const month = DATE_LABEL_MONTHS[match[1].toLowerCase()];
    const dayNumber = Number(match[2]);
    const day = Number.isFinite(dayNumber) ? String(dayNumber).padStart(2, "0") : "";
    return month && day ? `${month}-${day}` : "";
  }

  function timelineEventMatchesToday(event, today = new Date().toISOString().slice(0, 10)) {
    const todayMonthDay = String(today || "").slice(5, 10);
    // Tooker's 1911 book has one moment per place (about 350), all dated to its publication, September 15, 1911.
    // They are held from browsing, and would otherwise fill that day's notice and highlight every place at once.
    if (/ in Indian Place-Names$/i.test(String(event?.title || "")) && /\b1911$/.test(String(event?.date_label || "").trim())) return false;
    return Boolean(todayMonthDay && dateLabelMonthDay(event?.date_label) === todayMonthDay);
  }

  function roundedRectPath(context, x, y, width, height, radius) {
    const safeRadius = Math.max(0, Math.min(radius, width / 2, height / 2));
    context.beginPath();
    context.moveTo(x + safeRadius, y);
    context.lineTo(x + width - safeRadius, y);
    context.quadraticCurveTo(x + width, y, x + width, y + safeRadius);
    context.lineTo(x + width, y + height - safeRadius);
    context.quadraticCurveTo(x + width, y + height, x + width - safeRadius, y + height);
    context.lineTo(x + safeRadius, y + height);
    context.quadraticCurveTo(x, y + height, x, y + height - safeRadius);
    context.lineTo(x, y + safeRadius);
    context.quadraticCurveTo(x, y, x + safeRadius, y);
    context.closePath();
  }

  function addCalendarMapImage(map, id = "calendar-date", value = new Date()) {
    if (!map?.addImage || map.hasImage?.(id) || typeof document === "undefined") return false;
    const pixelRatio = 2;
    const label = calendarMonthDay(value);
    const width = label.includes("–") ? 78 : 38;
    const size = 38;
    const canvas = document.createElement("canvas");
    canvas.width = width * pixelRatio;
    canvas.height = size * pixelRatio;
    const context = canvas.getContext("2d");
    if (!context) return false;
    context.scale(pixelRatio, pixelRatio);

    context.shadowColor = "rgba(23, 38, 29, 0.28)";
    context.shadowBlur = 4;
    context.shadowOffsetY = 2;
    context.fillStyle = "#fbf7e9";
    context.strokeStyle = "#315c48";
    context.lineWidth = 2;
    roundedRectPath(context, 4, 5, width - 8, 29, 5);
    context.fill();
    context.shadowColor = "transparent";
    context.stroke();

    context.save();
    roundedRectPath(context, 4, 5, width - 8, 29, 5);
    context.clip();
    context.fillStyle = "#315c48";
    context.fillRect(4, 5, width - 8, 8);
    context.restore();

    context.strokeStyle = "#315c48";
    context.lineWidth = 2;
    context.lineCap = "round";
    [12, width - 12].forEach(x => {
      context.beginPath();
      context.moveTo(x, 3);
      context.lineTo(x, 8);
      context.stroke();
    });

    context.fillStyle = "#315c48";
    context.font = "700 9px Arial, sans-serif";
    context.textAlign = "center";
    context.textBaseline = "middle";
    context.fillText(label, width / 2, 24, width - 15);
    map.addImage(id, context.getImageData(0, 0, canvas.width, canvas.height), { pixelRatio });
    return true;
  }

  function addOnThisDayMapImage(map, id = "on-this-day-calendar", date = new Date()) {
    return addCalendarMapImage(map, id, date);
  }

  // One DOM overlay works with both vector maps and the Leaflet fallback.
  // Whose work an event's cover picture is: the "Image credit: …" paragraph of the event's own text in the CMS, so the
  // apps' event pages show it too. Cards and hover cards put it under the picture.
  const COVER_CREDIT = /<p\b[^>]*>\s*Image credit:\s*([\s\S]*?)<\/p>\s*/i;
  function coverCredit(event) {
    return String(event?.body || "").match(COVER_CREDIT)?.[1].replace(/<[^>]*>/g, "").replace(/&amp;/g, "&").replace(/\s+/g, " ").replace(/\.\s*$/, "").trim() || "";
  }
  function bodyWithoutCoverCredit(event) {
    return String(event?.body || "").replace(COVER_CREDIT, "");
  }

  function createMapCallouts(options) {
    const map = options.map, host = map.getContainer();
    const root = document.createElement("div");
    root.className = "event-map-callouts";
    root.setAttribute("role", "group");
    root.setAttribute("aria-label", "Events on the map");
    const style = document.createElement("style");
    style.textContent = `.event-map-callouts{position:absolute;inset:0;pointer-events:none;z-index:450;overflow:hidden}.event-map-callouts svg{position:absolute;inset:0;width:100%;height:100%;pointer-events:none;z-index:0}.event-map-card{z-index:1;position:absolute;box-sizing:border-box;width:250px;background:rgba(255,255,250,.97);border:1px solid #adc5bc;border-radius:12px;box-shadow:0 3px 12px #173b3924;color:#203d33;padding:13px;pointer-events:auto;font:13px/1.35 system-ui,sans-serif}.event-map-card .event-map-image{display:block;width:auto;height:auto;max-width:100%;max-height:280px;object-fit:contain;border-radius:7px;margin:0 auto 9px}.event-map-card:has(.event-map-image) .event-map-close{background:#fffdf5;box-shadow:0 1px 4px #173b3924}.event-map-card .event-map-credit{margin:-4px 0 8px;font-size:10.5px;line-height:1.3;color:#567267;overflow-wrap:anywhere}.event-map-card button{font:inherit;cursor:pointer}.event-map-card .event-map-category{display:block;font-size:10px;font-weight:700;text-transform:uppercase;letter-spacing:.07em;padding-right:30px;color:#567267}.event-map-card .event-map-title{display:block;border:0;background:none;color:inherit;font-size:15px;font-weight:700;line-height:1.2;text-align:left;padding:5px 22px 0 0;width:100%}.event-map-card .event-map-venue{margin:6px 0 0;font-size:12px;font-weight:600;line-height:1.35;overflow-wrap:anywhere;color:#456256}.event-map-card .event-map-description{margin:7px 0;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}.event-map-card .event-map-dates{font-size:11px;font-weight:650;display:block}.event-map-card .event-map-reception{font-size:11px;margin:5px 0 0;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden}.event-map-card .event-map-close{position:absolute;right:3px;top:3px;width:36px;height:36px;border:0;border-radius:50%;background:transparent;color:#38564b;font-size:23px;font-weight:400;padding:0}.event-map-card button:focus-visible,.event-map-more:focus-visible{outline:2px solid #235f52;outline-offset:2px}.event-map-compact .event-map-card{width:210px;padding:10px}.event-map-compact .event-map-card .event-map-image{max-height:120px;margin-bottom:7px}.event-map-compact .event-map-card .event-map-title{font-size:13.5px}.event-map-compact .event-map-card .event-map-venue{margin:4px 0}.event-map-compact .event-map-card .event-map-description,.event-map-compact .event-map-card .event-map-reception{display:none}.event-map-compact .event-map-card.event-map-low{width:304px;padding:9px}.event-map-card.event-map-low .event-map-category{display:none}.event-map-compact .event-map-card.event-map-low .event-map-title{padding:0 30px 0 0}.event-map-compact .event-map-card.event-map-low .event-map-venue{padding-right:26px}.event-map-card.event-map-low:has(.event-map-image){display:grid;grid-template-columns:80px 1fr;column-gap:10px;align-content:center}.event-map-card.event-map-low[hidden]{display:none}.event-map-card.event-map-low>*{grid-column:2}.event-map-compact .event-map-card.event-map-low .event-map-image{grid-column:1;grid-row:1/span 4;max-height:84px;margin:0 auto;align-self:center}.event-map-card.event-map-low .event-map-credit{order:9;margin:3px 0 0}.event-map-compact .event-map-card.event-map-low .event-map-close{grid-column:auto;width:32px;height:32px;background:none;box-shadow:none}.event-map-more{position:absolute;right:12px;bottom:12px;pointer-events:auto;border:1px solid #adc5bc;border-radius:20px;background:#fffdf5;color:#315c48;padding:9px 13px;min-height:40px;box-shadow:0 2px 8px #173b3920;font:600 12px system-ui;cursor:pointer}@media(max-width:600px){.event-map-card{width:205px;padding:10px}.event-map-card .event-map-title{font-size:13px}.event-map-card .event-map-description{font-size:12px;-webkit-line-clamp:2}.event-map-card .event-map-close{width:40px;height:40px}.event-map-card .event-map-category{font-size:9px}}`;
    root.append(style);
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("aria-hidden", "true"); root.append(svg); host.append(root);
    const more = document.createElement("button"); more.className="event-map-more";more.type="button";root.append(more);
    let zoomSettleTimer = 0, renderedZoom, blockerEls = null, blockerVersion = -1, blockerAt = 0;
    // A card with no room is searched for again at most this often while only the camera moves (Jeremy's choice,
    // 2026-11-26): the search and the panel reads ran on every frame, 5-9 ms each on a slower laptop. Such a card can
    // come back up to this much later.
    const RETRY_MS = 150;
    // At a wide view the search has far more room to look through, so a card with no place, or one that loses its place
    // under a panel, waits until the map has rested this long; nothing is searched during a drag.
    const REST_MS = 120;
    let searchAt = -Infinity, searchKey = "", retryTimer = 0, movedAt = -Infinity;
    const watchedBlockers = new WeakSet();
    let wasWide = false, dismissed = new Set(), cards = [], frame = 0, page = 0, signature = "", layoutVersion = 0, sizeVersion = 0, placedKey = "", moreSize = null;
    const anchors = new Map(), grounds = new Map();
    let indexedGeometry=null, indexedLand=null;
    try { dismissed = new Set(JSON.parse(sessionStorage.getItem("nli-event-card-dismissals") || "[]")); } catch (_) {}
    const key = e => `${e.slug || e.id}:${e.start_datetime || e.start_date || ""}:${e.end_datetime || e.end_date || ""}`;
    const text = html => { const doc = new DOMParser().parseFromString(String(html || ""),"text/html"); return doc.body.textContent.replace(/\s+/g," ").trim(); };
    const project = point => options.project(point);
    const overlap = (a,b) => a.x < b.x+b.w+8 && a.x+a.w+8 > b.x && a.y < b.y+b.h+8 && a.y+a.h+8 > b.y;
    function content(e, card) {
      const add = (tag, cls, value) => { const el=document.createElement(tag);el.className=cls;el.textContent=value;card.append(el);return el; };
      const imageUrl=options.imageUrl?.(e);
      if(imageUrl && /^https?:\/\//i.test(imageUrl)) {
        const image=add("img","event-map-image","");image.src=imageUrl;image.alt=e.title;image.loading="eager";image.decoding="async";
        image.addEventListener("load",()=>sizeChanged(),{once:true});
        const maker=coverCredit(e);const credit=maker?add("p","event-map-credit",maker):null;
        image.addEventListener("error",()=>{image.remove();if(credit)credit.remove();sizeChanged();},{once:true});
      }
      add("span","event-map-category",eventTypeLabel(e.event_type));
      const title=add("button","event-map-title",e.title);title.type="button";title.addEventListener("click",()=>options.open(e));
      const venue=text(e.venue || e.siteTitle || e.address_label);
      if(venue)add("p","event-map-venue",venue);
      add("p","event-map-description",text(e.summary || e.activity_pin_preview || "").slice(0,240));
      // Date-only and offset-free Directus values are local wall dates, never UTC dates shifted west.
      const dateLabel = value => {const parts=String(value||"").match(/^(\d{4})-(\d{2})-(\d{2})/);return parts?new Date(+parts[1],+parts[2]-1,+parts[3]).toLocaleDateString(undefined,{month:"short",day:"numeric",year:"numeric"}):"";};
      const start=e.start_datetime||e.start_date,end=e.end_datetime||e.end_date;
      let dates=dateLabel(start);if(end&&String(end).slice(0,10)!==String(start).slice(0,10))dates+=` – ${dateLabel(end)}`;
      if(!e.all_day&&start){const t=String(start).match(/T(\d{2}):(\d{2})/);if(t&&t[0]!=="T00:00")dates+=` · ${(+t[1]%12)||12}:${t[2]} ${+t[1]<12?"AM":"PM"}${e.timezone==="America/New_York"?" ET":""}`;}
      add("span","event-map-dates",dates || eventDateRange(e));
      const reception=e.opening_reception_label || text(e.body).match(/(?:meet.the.artist )?opening reception[^.!?]*(?:[.!?]|$)/i)?.[0]?.split(/,?\s+an artist talk/i)[0];
      if(reception)add("p","event-map-reception",reception);
      const close=add("button","event-map-close","×");close.type="button";close.setAttribute("aria-label",`Dismiss ${e.title}`);
      close.addEventListener("click",()=>{dismissed.add(key(e));try{sessionStorage.setItem("nli-event-card-dismissals",JSON.stringify([...dismissed]));}catch(_){}signature="";refresh();more.focus();});
      for(const name of ["pointerdown","click","dblclick","wheel"])card.addEventListener(name,event=>event.stopPropagation());
    }
    // A card's signature joins its fields, including the whole body; it was rebuilt on every frame of a pan. The joined
    // string is kept per event and rebuilt only when one of its fields is a different value.
    const signatures=new WeakMap();
    const SIGNATURE_FIELDS=["title","venue","siteTitle","address_label","summary","body","cover_image"];
    function cardSignature(e){
      const kept=signatures.get(e);const k=key(e);
      if(kept&&kept.k===k&&SIGNATURE_FIELDS.every((f,i)=>kept.v[i]===e[f]))return kept.s;
      const v=SIGNATURE_FIELDS.map(f=>e[f]);const sig=k+v.map(String).join("");
      signatures.set(e,{k,v,s:sig});return sig;
    }
    function render() {
      frame=0;if(!host.isConnected)return;
      const bounds=host.getBoundingClientRect(), w=bounds.width,h=bounds.height;
      const all=(options.items()||[]).filter(e=>Array.isArray(e.center)&&isCalendarEventCurrentOrUpcoming(e));
      const visible=all.filter(e=>{const p=project(e.center);return p&&p.x>=0&&p.y>=0&&p.x<=w&&p.y<=h&&!dismissed.has(key(e));});
      // A wide view (options.wideView: zoomed out, no map tour running) has room off the island for every event, but an
      // inland venue has no all-water line from there: its line may cross the island then (Jeremy, 2026-12-15: "so much
      // room on the left to place event windows but they dont show up until you zoom in much more"), but only to the
      // side the place is on (wayOff below). The card itself
      // never sits on Long Island, and close in both stay on the water, as he asked on 2026-09-15. A large screen takes
      // up to six: the fourth event was never tried (the desktop hides the paging button). The cards are compact there
      // (a smaller picture, no description), so they fit nearer their places.
      const wide=options.wideView?.()===true;
      if(wide!==wasWide){wasWide=wide;root.classList.toggle("event-map-compact",wide);sizeVersion++;placedKey="";}
      const limit=w<600?1:w<1000?2:wide&&w>=1400?6:3, count=visible.length;
      page=count?page%Math.ceil(count/limit):0;
      const selected=visible.slice(page*limit,(page+1)*limit);
      const next=selected.map(cardSignature).join("|")+`:${w<600}`;
      if(next!==signature){cards.forEach(c=>{c.el.remove();c.line.remove();});cards=[];signature=next;for(const e of selected){const el=document.createElement("article");el.className="event-map-card";root.append(el);content(e,el);const line=document.createElementNS(svg.namespaceURI,"line");line.setAttribute("class","event-map-connector");line.setAttribute("stroke","#fff");line.setAttribute("stroke-width","1");line.setAttribute("vector-effect","non-scaling-stroke");svg.append(line);cards.push({e,el,line});}}
      // Layer redraws call refresh() often; skip placement when neither the camera,
      // the selected cards, nor the surrounding panels have changed since last time.
      const camera=cards.map(c=>{const p=project(anchors.get(key(c.e))||c.e.center);return p?`${Math.round(p.x*10)},${Math.round(p.y*10)}`:"-";}).join(";");
      const nextPlacedKey=`${signature}|${count}/${all.length}|${w}x${h}|${camera}|${layoutVersion}|${options.landGeometry?.()===indexedGeometry}`;
      // Unplaced (hidden) cards keep retrying, since land/water inputs can change underneath them.
      if(nextPlacedKey===placedKey&&cards.every(c=>c.el.isConnected&&!c.el.hidden))return;
      // Cards that found no room are searched for again only every RETRY_MS while nothing but the camera changes. When
      // every card is waiting, nothing is read or written now; a timer runs the search once the time is up, so a card
      // still comes back after the map stops.
      const nextSearchKey=`${signature}|${count}/${all.length}|${w}x${h}|${layoutVersion}|${sizeVersion}|${options.landGeometry?.()===indexedGeometry}`;
      const sinceSearch=performance.now()-searchAt, resting=wide?REST_MS-(performance.now()-movedAt):0, waiting=resting>0||(nextSearchKey===searchKey&&sinceSearch<RETRY_MS);
      const retryLater=()=>{if(!retryTimer)retryTimer=setTimeout(()=>{retryTimer=0;placedKey="";refresh();},Math.max(0,RETRY_MS-sinceSearch,resting)+1);};
      if(waiting&&cards.length&&cards.every(c=>c.el.isConnected&&c.el.hidden&&c.size&&c.size.version===sizeVersion)){retryLater();return;}
      if(!waiting){searchAt=performance.now();searchKey=nextSearchKey;}
      placedKey=nextPlacedKey;
      // Panels can be created without a watched attribute change, so re-query every few seconds.
      // The desktop's header is a see-through band; the map shows between its title box and its menu, so the cards keep
      // off those two and the round buttons under them, not the band (it cost the Sound's cards the room they needed).
      if(!blockerEls||blockerVersion!==layoutVersion||performance.now()-blockerAt>4000||!blockerEls.every(el=>el.isConnected)){blockerAt=performance.now();blockerEls=[...document.querySelectorAll("#article,#detail,#timeline-dock,.daily-card-stack,.sheet,.activity-panel,.notification-panel,.article-contents,.topbar,.activity-restore,.notification-restore,.mobile-activity-button,.mobile-notification-button,.mobile-location-button,.maplibregl-ctrl,.mapboxgl-ctrl,.leaflet-control,.daily-card-restore-dock,.monthly-support-goal,.research-question-restore,.research-question-prompt,.android-beta-prompt,.land-history-toggle")].filter(el=>!root.contains(el)).flatMap(el=>el.matches(".topbar")&&getComputedStyle(el).pointerEvents==="none"?[...el.querySelectorAll(".brand,.tools")]:[el]);blockerEls.forEach(el=>{if(!watchedBlockers.has(el)){watchedBlockers.add(el);observer.observe(el);}});blockerVersion=layoutVersion;}
      // A card's size changes only with its content, an image, a font or the map's size (each bumps sizeVersion), so it
      // is kept; a card that stays hidden is no longer shown and hidden again (two layouts) on every frame. Panels
      // opening or closing (layoutVersion) move the obstacles, not the cards; a card measured while the cards were
      // hidden (zero) is measured again then, as before. Cards due for measuring are shown here, before the panels are
      // read, and measured right after them: the one layout the panels' boxes need covers the cards (they sit in this
      // absolute, clipped layer and can't move a panel), where reading them later made the browser lay out again.
      const unmeasured=cards.filter(c=>!c.size||c.size.version!==sizeVersion||(!(c.size.w&&c.size.h)&&c.size.layout!==layoutVersion));
      for(const c of unmeasured){c.el.hidden=false;if(c.isLow){c.isLow=false;c.el.classList.remove("event-map-low");}}
      // The Events button's text depends only on the events, so it is set here too, and a button due for measuring is
      // shown and measured in the same layout (whether it shows is decided below, as before).
      const hidden=all.some(e=>dismissed.has(key(e)));
      const moreText=count>limit?`More events · ${page+1}/${Math.ceil(count/limit)}`:hidden?"Restore event cards":"Events";
      if(more.textContent!==moreText)more.textContent=moreText;
      const moreDue=!moreSize||moreSize.text!==moreText||moreSize.version!==sizeVersion;
      if(moreDue)more.hidden=false;
      const blockers=blockerEls.filter(el=>el.getClientRects().length&&getComputedStyle(el).visibility!=="hidden").map(el=>{const r=el.getBoundingClientRect();return{x:r.left-bounds.left,y:r.top-bounds.top,w:r.width,h:r.height};});
      for(const c of unmeasured)c.size={w:c.el.offsetWidth,h:c.el.offsetHeight,version:sizeVersion,layout:layoutVersion};
      if(moreDue)moreSize={text:moreText,version:sizeVersion,w:more.offsetWidth,h:more.offsetHeight};
      const geometry=options.landGeometry?.();
      if(geometry!==indexedGeometry){indexedGeometry=geometry;indexedLand=geometry&&window.NLI_GEOMETRY_UTILS?.createPointInGeometryTester?.(geometry);}
      const isLand=indexedLand||options.isLand;
      // Panels plus the cards placed so far, kept as one list (it was copied for every sample point).
      // What a point of the screen is, kept by its two numbers for this search (a spot is tried up to four times). Kept
      // by the numbers written out as text, the key cost more than most of the questions it saved.
      const placed=[], waterCache=new Map(), obstacles=blockers.slice();
      const water=(x,y)=>{let column=waterCache.get(x);if(!column)waterCache.set(x,column=new Map());let known=column.get(y);if(known===undefined){known=isLand?.(options.unproject([x,y]))===false;column.set(y,known);}return known;};
      // A line over the island also keeps off the other events' icons.
      const venues=wide?visible.map(e=>project(e.center)).filter(Boolean):[];
      // A card's low form, measured when first needed and kept like its size.
      function lowSize(c){
        if(c.low?.version===sizeVersion)return c.low;
        const shown=!c.el.hidden,low=c.el.classList.contains("event-map-low");
        c.el.classList.add("event-map-low");c.el.hidden=false;
        c.low={w:c.el.offsetWidth,h:c.el.offsetHeight,version:sizeVersion};
        c.el.classList.toggle("event-map-low",low);c.el.hidden=!shown;
        return c.low;
      }
      // How much of the island a card's line may cross, in pixels (Jeremy, 2026-12-15: "the event popups shouldn't cross
      // over the island just be on the outer edges"): the place's shortest way over land to water wide enough for its
      // card, and little more, so a north shore event's card is in the Sound and a south shore one's in the ocean. With no
      // room there the card stays away. Looked for in 36 directions on the ground itself, the view's edge or not; kept
      // until the zoom, the shoreline or the card's size changes.
      function wayOff(c,p,size){
        const zoom=map.getZoom?.(),kept=size.wayOff;
        if(kept&&kept.zoom===zoom&&kept.land===isLand)return kept.most;
        const [lng,lat]=c.e.center,d=.01,ex=project([lng+d,lat]),ny=project([lng,lat+d]);
        const perLng=Math.hypot(ex.x-p.x,ex.y-p.y)/d,perLat=Math.hypot(ny.x-p.x,ny.y-p.y)/d,needed=Math.hypot(size.w,size.h);
        let shortest=Infinity;
        for(let a=0;a<36;a++){
          const dx=Math.cos(a*Math.PI/18)*8/perLng,dy=Math.sin(a*Math.PI/18)*8/perLat;
          for(let i=1,over=0,open=0;i<=250&&over<shortest;i++){
            if(isLand?.([lng+dx*i,lat+dy*i])===false){open+=8;if(open>=needed){shortest=over;break;}}
            else{over+=8;open=0;}
          }
        }
        const most=shortest===Infinity?0:shortest+Math.min(45,Math.max(24,shortest/2));
        size.wayOff={zoom,land:isLand,most};
        return most;
      }
      // Connect to an edge midpoint, with the short portion beneath the venue icon omitted.
      function connection(r,p,overLand){
        const ends=[{x:r.x+r.w/2,y:r.y},{x:r.x+r.w/2,y:r.y+r.h},{x:r.x,y:r.y+r.h/2},{x:r.x+r.w,y:r.y+r.h/2}];
        ends.sort((a,b)=>Math.hypot(a.x-p.x,a.y-p.y)-Math.hypot(b.x-p.x,b.y-p.y));
        for(const end of ends){
          const length=Math.hypot(end.x-p.x,end.y-p.y);if(length<20||(overLand&&length>w*.5))continue;
          const start={x:p.x+(end.x-p.x)*14/length,y:p.y+(end.y-p.y)*14/length};
          let clear=true,land=0;const steps=Math.ceil((length-14)/8);
          for(let i=0;i<=steps;i++){const t=i/steps,x=start.x+(end.x-start.x)*t,y=start.y+(end.y-start.y)*t;
            if((x>r.x+.1&&x<r.x+r.w-.1&&y>r.y+.1&&y<r.y+r.h-.1)||(!water(x,y)&&(land+=(length-14)/steps)>overLand)||obstacles.some(b=>x>b.x&&x<b.x+b.w&&y>b.y&&y<b.y+b.h)||(overLand&&venues.some(q=>Math.abs(q.x-x)<15&&Math.abs(q.y-y)<15&&Math.hypot(q.x-p.x,q.y-p.y)>24))){clear=false;break;}
          }
          if(clear)return {start,end};
        }
        return null;
      }
      // The venues of the events in view, and mapped places off the island (Manhattan, Staten Island): a card goes over
      // them only when nothing else fits. Worked out once per search.
      let keepClear=null;
      const clearOf=()=>{
        if(keepClear)return keepClear;
        keepClear=[];
        for(const q of venues)keepClear.push({x:q.x-18,y:q.y-18,w:36,h:36});
        for(const [west,south,east,north] of options.offIslandPlaces?.()||[]){
          const q=[[west,south],[east,south],[west,north],[east,north]].map(project).filter(Boolean);if(q.length<4)continue;
          const x=Math.min(...q.map(v=>v.x)),y=Math.min(...q.map(v=>v.y)),x2=Math.max(...q.map(v=>v.x)),y2=Math.max(...q.map(v=>v.y));
          if(x2>0&&y2>0&&x<w&&y<h)keepClear.push({x:x-6,y:y-6,w:x2-x+12,h:y2-y+12});
        }
        return keepClear;
      };
      // most: how much land the line may cross, asked for only once the box itself has passed the first tests.
      function placement(r,p,most){
        if(r.x<0||r.y<0||r.x+r.w>w||r.y+r.h>h||obstacles.some(b=>overlap(r,b)))return null;
        // Most boxes over the island are refused by one of these nine points, before the line and the full grid.
        for(const fx of [.5,0,1])for(const fy of [.5,0,1])if(!water(r.x+r.w*fx,r.y+r.h*fy))return null;
        const link=connection(r,p,most?most():0);if(!link)return null;
        // Include the entire card perimeter and interior; never accept a land fallback. Closer points at a wide view,
        // where a whole neck of land fits between points 16 pixels apart.
        const apart=wide?7:16,nx=Math.ceil(r.w/apart),ny=Math.ceil(r.h/apart);
        for(let ix=0;ix<=nx;ix++)for(let iy=0;iy<=ny;iy++)if(!water(r.x+r.w*ix/nx,r.y+r.h*iy/ny))return null;
        return {...r,link};
      }
      // A placed card and its line ride with the ground in a flat pan, so what is under them can't change: while the zoom
      // and the card's place beside its venue are the same, only the panels and the other cards are tested. (Every point
      // was tested against the coastline again on every frame of a drag.)
      function ridden(c,r,p){
        const g=grounds.get(key(c.e));
        if(!g||g.land!==isLand||g.zoom!==map.getZoom?.()||g.w!==r.w||g.h!==r.h||Math.abs(r.x-p.x-g.dx)>.5||Math.abs(r.y-p.y-g.dy)>.5)return null;
        if(r.x<0||r.y<0||r.x+r.w>w||r.y+r.h>h||obstacles.some(b=>overlap(r,b)))return null;
        const at=v=>({x:p.x+v.x,y:p.y+v.y}),start=at(g.link.start),end=at(g.link.end);
        const steps=Math.ceil(Math.hypot(end.x-start.x,end.y-start.y)/8)||1;
        for(let i=0;i<=steps;i++){const x=start.x+(end.x-start.x)*i/steps,y=start.y+(end.y-start.y)*i/steps;if(obstacles.some(b=>x>b.x&&x<b.x+b.w&&y>b.y&&y<b.y+b.h))return null;}
        return {...r,link:{start,end}};
      }
      for(const c of cards){
        const p=project(c.e.center);
        // The full card is tried again at each new zoom.
        if(!wide||c.low?.version!==sizeVersion||(resting<=0&&c.lowZoom!==map.getZoom?.()))c.isLow=false;
        let size=c.isLow?c.low:c.size;
        const anchor=anchors.get(key(c.e)), projected=anchor&&project(anchor);
        const kept=projected&&{x:projected.x,y:projected.y,w:size.w,h:size.h};
        c.pos=kept?(wide&&ridden(c,kept,p))||placement(kept,p)||(wide?placement(kept,p,()=>wayOff(c,p,size)):null):null;
        if(!c.pos&&(resting>0||(waiting&&c.el.hidden)))retryLater();
        else if(!c.pos){
          const spots=form=>{
            // A card measured at no size (its layer hidden) has nowhere to go: zoomed out its step across was a quarter of
            // its width, zero, and the search never ended (a learning path that hid the cards froze the page, 2026-12-17).
            if(!(form?.w>0&&form?.h>0))return [];
            const list=[], stepX=wide?form.w/4:Math.max(40,form.w/2), stepY=wide?36:Math.max(40,form.h/2);
            for(let y=14;y+form.h<h-52;y+=stepY)for(let x=12;x+form.w<w-10;x+=stepX){
              list.push({x,y,w:form.w,h:form.h,score:Math.hypot(x+form.w/2-p.x,y+form.h/2-p.y)});
            }
            return list.sort((a,b)=>a.score-b.score);
          };
          const search=(list,most)=>{for(const candidate of list){c.pos=placement(candidate,p,most);if(c.pos)return true;}return false;};
          if(wide){
            // The strip of water beside the place is often too low for the card: then its low form (the picture beside the
            // words), and only after that a spot over another event's icon or a mapped place off the island.
            const near=(list,form)=>search(list)||search(list,()=>wayOff(c,p,form));
            // Each form's spots, the clear ones and the rest; a spot already refused is not tried again.
            const split=form=>{const clear=[],over=[];for(const r of spots(form))(clearOf().some(b=>r.x<b.x+b.w&&r.x+r.w>b.x&&r.y<b.y+b.h&&r.y+r.h>b.y)?over:clear).push(r);return{clear,over};};
            const full=split(c.size);
            size=c.size;
            if(!near(full.clear,size)){
              const lowForm=lowSize(c),low=split(lowForm);
              size=lowForm;
              if(!near(low.clear,size)){size=c.size;if(!near(full.over,size)){size=lowForm;near(low.over,size);}}
            }
            c.isLow=size!==c.size;c.lowZoom=map.getZoom?.();
          } else search(spots(c.size));
          if(c.pos)anchors.set(key(c.e),options.unproject([c.pos.x,c.pos.y]));
        }
        const cw=size.w,ch=size.h;
        if(c.el.classList.contains("event-map-low")!==c.isLow)c.el.classList.toggle("event-map-low",c.isLow);
        if(wide&&c.pos)grounds.set(key(c.e),{dx:c.pos.x-p.x,dy:c.pos.y-p.y,w:cw,h:ch,zoom:map.getZoom?.(),land:isLand,link:{start:{x:c.pos.link.start.x-p.x,y:c.pos.link.start.y-p.y},end:{x:c.pos.link.end.x-p.x,y:c.pos.link.end.y-p.y}}});
        // Written only when they change: a write marks the layout dirty, and the read below then forced a layout.
        if(c.el.hidden!==!c.pos)c.el.hidden=!c.pos;const display=c.pos?"":"none";if(c.line.style.display!==display)c.line.style.display=display;if(!c.pos)continue;
        placed.push(c.pos);obstacles.push(c.pos);const r=c.pos;c.el.style.left="0";c.el.style.top="0";c.el.style.transform=`translate(${r.x}px,${r.y}px)`;
        c.line.setAttribute("x1",r.link.start.x);c.line.setAttribute("y1",r.link.start.y);c.line.setAttribute("x2",r.link.end.x);c.line.setAttribute("y2",r.link.end.y);
      }
      const moreHidden=!all.length || (!hidden&&count<=limit&&cards.every(c=>c.pos));
      if(more.hidden!==moreHidden)more.hidden=moreHidden;
      // Keep the Events button clear of the timeline dock and corner controls; hide it rather than float it mid-map.
      if(!more.hidden){let bottom=12;
        // The button's size changes only with its text, a font or the map's size (sizeVersion). Reading it on every frame
        // of a pan forced a whole layout each time (most of this function's cost at 4x CPU). The desktop map hides the
        // button (no Events button there), so it measures 0 x 0: that is kept too, or it was read again on every render.
        if(!moreSize||moreSize.text!==moreText||moreSize.version!==sizeVersion)moreSize={text:moreText,version:sizeVersion,w:more.offsetWidth,h:more.offsetHeight};
        const mw=moreSize.w||64,mh=moreSize.h||40;
        for(let i=0;i<4;i++){const r={x:w-12-mw,y:h-bottom-mh,w:mw,h:mh},hit=blockers.filter(b=>overlap(r,b));if(!hit.length)break;bottom=Math.ceil(h-Math.min(...hit.map(b=>b.y))+8);}
        const moreBottom=`${bottom}px`,moreVisibility=bottom>h*0.5?"hidden":"";
        if(more.style.bottom!==moreBottom)more.style.bottom=moreBottom;if(more.style.visibility!==moreVisibility)more.style.visibility=moreVisibility;}
    }
    function refresh(){if(!frame&&!zoomSettleTimer)frame=requestAnimationFrame(render);}
    // Card placement samples land/water around every card, which is too heavy to
    // repeat on each frame of a zoom. Pans keep the full placement; while the zoom
    // level is changing, cards simply ride their geographic anchors (connectors
    // hidden) and the full placement runs once the zoom settles.
    renderedZoom=map.getZoom?.();
    function followAnchors(){
      for(const c of cards){
        if(c.el.hidden)continue;
        const p=project(anchors.get(key(c.e))||c.e.center);
        if(!p)continue;
        c.el.style.transform=`translate(${p.x}px,${p.y}px)`;c.line.style.display="none";
        // A card moved here is placed again once the zoom settles. The placement key doesn't record this ride, so a
        // zoom change too small to move the rounded camera key (3D re-fitting its camera to the ground after a jump)
        // skipped placement and left the card where it rode, often off screen with its line hidden.
        placedKey="";
      }
    }
    function onMove(){
      movedAt=performance.now();
      const zoom=map.getZoom?.();
      if(zoom===renderedZoom&&!zoomSettleTimer){refresh();return;}
      followAnchors();clearTimeout(zoomSettleTimer);
      zoomSettleTimer=setTimeout(()=>{zoomSettleTimer=0;renderedZoom=map.getZoom?.();refresh();},160);
    }
    more.addEventListener("click",()=>{if(more.textContent==="Restore event cards"){dismissed.clear();try{sessionStorage.removeItem("nli-event-card-dismissals");}catch(_){}}else if(more.textContent==="Events"&&cards[0]){options.open(cards[0].e);return;}else page++;signature="";refresh();});
    more.addEventListener("pointerdown",e=>e.stopPropagation());
    map.on("move",onMove);map.on("moveend",onMove);map.on("resize",refresh);
    const layoutChanged=()=>{layoutVersion++;refresh();};
    // Card and button sizes: images, fonts and the map's own size (the narrow-screen card width).
    const sizeChanged=()=>{sizeVersion++;layoutChanged();};
    // The same observer watches the map and the panels (obstacles); only the map's size can change a card's.
    const observer=new ResizeObserver(entries=>entries.some(entry=>entry.target===host)?sizeChanged():layoutChanged());observer.observe(host);
    document.fonts?.addEventListener?.("loadingdone",sizeChanged);
    // Some code rewrites panel classes to the same value on every map frame; only real changes matter.
    const mutations=new MutationObserver(records=>{if(records.some(r=>r.target.getAttribute(r.attributeName)!==r.oldValue))layoutChanged();});for(const el of document.querySelectorAll("#article,#detail,#timeline-dock,.daily-card-stack,.sheet,.activity-panel,.notification-panel"))mutations.observe(el,{attributes:true,attributeOldValue:true,attributeFilter:["class","style","hidden"]});
    const expiryTimer=setInterval(layoutChanged,60000);
    refresh();return {refresh,destroy(){document.fonts?.removeEventListener?.("loadingdone",sizeChanged);clearInterval(expiryTimer);clearTimeout(retryTimer);cancelAnimationFrame(frame);observer.disconnect();mutations.disconnect();clearTimeout(zoomSettleTimer);map.off("moveend",onMove);map.off("move",onMove);map.off("resize",refresh);root.remove();}};
  }

  window.NLI_CALENDAR_UTILS = {
    createMapCallouts,
    coverCredit,
    bodyWithoutCoverCredit,
    addCalendarMapImage,
    addOnThisDayMapImage,
    calendarBadgeMarkup,
    calendarDayNumber,
    calendarMonthDay,
    dateLabelMonthDay,
    eventTypeLabel,
    eventDateRange,
    exhibitDateLabel: eventDateRange,
    isCalendarEventActive,
    isCalendarEventCurrentOrUpcoming,
    isExhibitActive: isCalendarEventActive,
    isExhibitCurrentOrUpcoming: isCalendarEventCurrentOrUpcoming,
    normalizeCalendarEvents,
    onThisDayCalendarMarkup,
    timelineEventMatchesToday
  };
}());
