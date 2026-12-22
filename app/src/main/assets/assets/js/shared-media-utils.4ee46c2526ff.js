(function () {
  const DEFAULT_UPLOAD_MAX_BYTES = 5 * 1024 * 1024;
  const BLOCKED_REMOTE_IMAGE_HOSTS = new Set([
    "cdn.newsday.com",
    "www.easthamptonstar.com"
  ]);

  function absoluteMediaUrl(url, baseHref) {
    const raw = String(url || "").replace(/&amp;/g, "&");
    try {
      return new URL(raw, baseHref || window.location.href).href;
    } catch {
      return raw;
    }
  }

  function rewriteMediaUrl(url, options = {}) {
    const raw = String(url || "").replace(/&amp;/g, "&");
    const mediaMap = options.mediaMap || {};
    const rewritten = mediaMap[raw] || mediaMap[raw.split("?")[0]] || raw;
    return absoluteMediaUrl(rewritten, options.baseHref);
  }

  function isBlockedRemoteImageUrl(value, baseHref) {
    const raw = String(value || "").trim();
    if (!raw || raw.startsWith("/") || raw.startsWith("#")) return false;
    try {
      const url = new URL(raw, baseHref || window.location.href);
      return BLOCKED_REMOTE_IMAGE_HOSTS.has(url.hostname.toLowerCase());
    } catch {
      return false;
    }
  }

  // Where the subject sits in a picture, as "X% Y%" (an archival portrait's face). It comes
  // from data-focus on the image in the CMS article, and crops keep that point in view.
  const IMAGE_FOCUS_PATTERN = /^(?:100|[1-9]?\d)(?:\.\d+)?% (?:100|[1-9]?\d)(?:\.\d+)?%$/;
  function imageFocusValue(value) {
    const focus = String(value || "").trim().replace(/\s+/g, " ");
    return IMAGE_FOCUS_PATTERN.test(focus) ? focus : "";
  }

  // The focus of the first image in an article (the picture it opens with).
  function firstImageFocus(html) {
    const tag = String(html || "").match(/<img\b[^>]*>/i)?.[0] || "";
    return imageFocusValue(tag.match(/\bdata-focus="([^"]*)"/i)?.[1]);
  }

  function cleanImageUrl(value) {
    const raw = String(value || "").trim();
    if (!raw || raw === "null" || raw === "undefined" || raw === "#") return "";
    if (/^(?:about:blank|data:image\/gif)/i.test(raw)) return "";
    if (isBlockedRemoteImageUrl(raw)) return "";
    if (!/\.(?:jpe?g|png|gif|webp|svg)(?:[?#].*)?$/i.test(raw) && !/\/assets\/[a-f0-9-]{20,}/i.test(raw)) return "";
    return raw;
  }

  function listingImage(site, deps = {}) {
    const file = deps.directusAssetUrl?.(site?.listing_image_file) || "";
    if (file) return file;
    const raw = cleanImageUrl(site?.listing_image_thumb_url)
      || cleanImageUrl(site?.listing_image_url)
      || cleanImageUrl(site?.content_image_url);
    return raw ? deps.rewriteMediaUrl?.(raw) || raw : "";
  }

  function siteHasHeaderImage(site, deps = {}) {
    return Boolean(
      deps.directusAssetUrl?.(site?.listing_image_file) ||
      cleanImageUrl(site?.listing_image_url) ||
      cleanImageUrl(site?.listing_image_thumb_url)
    );
  }

  const KNOWN_LISTING_IMAGE_CREDITS = Object.freeze({
    "preservation-long-island": "Painting by Shinnecock artist David Bunn Martine, on view at Preservation Long Island as part of Indigenous History & Art at Good Little Water Place (2020).",
    "david-pharaoh-family-lippincotts-1878": "David Pharaoh with his mother, his wife Maria and their son Wyandank. Engraving after a family photograph, Lippincott’s Magazine, November 1878, p. 536."
  });

  function cleanImageCredit(value) {
    const text = String(value || "")
      .replace(/<[^>]*>/g, " ")
      .replace(/&amp;/gi, "&")
      .replace(/&quot;/gi, '"')
      .replace(/&#(?:39|x27);/gi, "'")
      .replace(/\s+/g, " ")
      .trim();
    if (!text || text.length > 320) return "";
    return /\b(?:painting|artwork|illustration|photograph|photo|image)\s+(?:by|courtesy of|from)\b|\bcourtesy of\b/i.test(text)
      ? text
      : "";
  }

  function isProjectAdminImageCreditName(value) {
    const key = String(value || "").replace(/\s+/g, " ").trim().toLowerCase();
    return ["jeremy dennis", "jeremynative", "on this site", "native long island", "on this site - native long island"].includes(key);
  }

  // Who made a picture, from its caption or description: the part that names the artist, photographer, collection or
  // book, without the rest. Empty when nobody is named or it is Jeremy Dennis's own work. Anyone else's picture on a
  // mouseover card, the map tour or an event card carries it (Jeremy, 2026-12-15: "any time david or another person
  // beside myselfs artwork is shown must have a credit").
  const CREDIT_START = /\b(?:painting|drawing|artwork|illustration|map|mural|sculpture|engraving|etching|photograph|photo|image|scan)s?\b\s*(?:and text\s*)?(?:(?:by|courtesy|from|reproduced from|source)\b|[:©])|\bcourtesy\b|\bshared by the\b|\bpublished by\b|\breproduced in\b|\bsource:|\bcredit:|©/gi;
  const CREDIT_ABBREVIATION = /(?:^|[\s(.])(?:[A-Z]|Co|Sr|Jr|Dr|St|Mr|Mrs|Ms|Rev|Capt|Col|vol|pp?|[Nn]o|ca|c|Inc|Bros|Ave|al)$/;
  const CREDIT_HOLDER = /\b(?:Library|Museum|Archives?|Collection|Historical Society)\b|\bpp?\. ?\d/;

  function creditSentences(text) {
    const sentences = [];
    let from = 0;
    for (const match of text.matchAll(/[.!?](?=\)?(?:\s+["“(]?[A-Z0-9]|\s*$))/g)) {
      if (match[0] === "." && CREDIT_ABBREVIATION.test(text.slice(0, match.index))) continue;
      sentences.push(text.slice(from, match.index).replace(/^[)\s]+/, ""));
      from = match.index + 1;
    }
    return [...sentences, text.slice(from).replace(/^[)\s]+/, "")].filter(Boolean);
  }

  function pictureCredit(value) {
    const text = String(value || "")
      .replace(/<[^>]*>/g, " ")
      .replace(/&(?:nbsp|#160);/gi, " ").replace(/&amp;/gi, "&").replace(/&quot;/gi, '"').replace(/&#(?:0?39|x27);/gi, "'")
      .replace(/\bCredit:? ?(?=[A-Z])/g, "Credit: ")
      .replace(/https?:\/\/\S+/gi, " ").replace(/(\.(?:com|org|gov|edu|uk))\/\S*/gi, "$1")
      .replace(/\s+/g, " ").replace(/ ([;.,])/g, "$1").trim();
    if (!text) return "";
    let credit = "";
    for (const match of text.matchAll(CREDIT_START)) {
      const part = creditSentences(text.slice(match.index))[0] || "";
      if (/\bJeremy Dennis\b/i.test(part)) return "";
      if (/\bOn This Site\b|\bproject archive\b/i.test(part) || /^image source;/i.test(part)) continue;
      credit = part;
      break;
    }
    if (!credit) {
      // Wikimedia Commons captions: "<what>. <author>, <date>. Image source; CC BY-SA 4.0."
      const commons = text.match(/(?:^|[.!?]\s+)([^.!?]+)\.\s*Image source;\s*(CC[A-Z0-9 .-]*\d)/i);
      // "Bare Island Point, from William A Ritchie's A Typology …": the book, film or program it was taken from; else
      // the library, museum or book page named after what the picture shows.
      credit = commons ? `Photo by ${commons[1]}, ${commons[2]}`
        : creditSentences(text.match(/(?:^|[\s(])(from (?:the )?[A-Z].*)$/i)?.[1] || "").find(part => /^from (?:the )?[A-Z]/.test(part.replace(/^F/, "f"))) || "";
      if (!credit || !/\d{4}|[’']s\b|\bProgram\b/.test(credit)) credit = creditSentences(text).slice(1).find(part => CREDIT_HOLDER.test(part)) || "";
    }
    credit = credit.replace(/,\s*on view\b.*$/i, "").replace(/[,;\s]+$/, "").replace(/^PHOTO BY\b/, "Photo by");
    if (!credit.includes("(")) credit = credit.replace(/\)/g, "");
    if (credit.length > 150) credit = `${credit.slice(0, 149).replace(/\s+\S*$/, "")}…`;
    return credit ? credit[0].toUpperCase() + credit.slice(1) : "";
  }

  // The credit of the picture a page's text opens with (a biography's portrait).
  function leadFigureCredit(html) {
    const figure = String(html || "").match(/^\s*<figure\b[\s\S]*?<\/figure>/i)?.[0] || "";
    return pictureCredit(figure.match(/<figcaption\b[\s\S]*?<\/figcaption>/i)?.[0]) || pictureCredit(figure.match(/\balt="([^"]*)"/i)?.[1]);
  }

  // A place's lead picture: the maker named in its description (listing_image_alt).
  function listingPictureCredit(site) {
    return pictureCredit(listingImageCredit(site)) || pictureCredit(site?.listing_image_alt);
  }

  function listingImageCredit(site) {
    const explicit = cleanImageCredit(site?.listing_image_credit || site?.listing_image_caption);
    if (explicit) return explicit;
    const slug = String(site?.slug || "").trim().toLowerCase();
    const imageUrl = String(site?.listing_image_url || "");
    if (KNOWN_LISTING_IMAGE_CREDITS[slug]) return KNOWN_LISTING_IMAGE_CREDITS[slug];
    if (/E2013\.62_David_Martine-3(?:[-.])/i.test(imageUrl)) {
      return KNOWN_LISTING_IMAGE_CREDITS["preservation-long-island"];
    }
    // Who is in this picture belongs beside it, not only who made it.
    if (imageUrl.includes("david-pharaoh-family-lippincotts-1878")) return KNOWN_LISTING_IMAGE_CREDITS["david-pharaoh-family-lippincotts-1878"];
    // The description's credit alone, not the words describing the picture.
    const named = pictureCredit(site?.listing_image_alt);
    return named ? `${named}${/[.…]$/.test(named) ? "" : "."}` : cleanImageCredit(site?.listing_image_alt);
  }

  function listingHeroImage(site, deps = {}) {
    const file = deps.directusAssetUrl?.(site?.listing_image_file) || "";
    if (file) return file;
    const raw = cleanImageUrl(site?.listing_image_url)
      || cleanImageUrl(site?.listing_image_thumb_url)
      || cleanImageUrl(site?.content_image_url);
    return raw ? deps.rewriteMediaUrl?.(raw) || raw : "";
  }

  // The width a header URL says it is: WordPress renditions carry it in the name
  // (-768x512.jpg), the CMS's resized copies in the query (?width=800). 0 when unknown.
  function knownImageWidth(url) {
    const raw = String(url || "");
    const named = raw.match(/-(\d+)x\d+\.(?:jpe?g|png|webp)(?:[?#].*)?$/i);
    if (named) return Number(named[1]);
    const resized = raw.match(/[?&]width=(\d+)/i);
    return resized ? Number(resized[1]) : 0;
  }

  function listingHeroThumbnail(site) {
    const raw = cleanImageUrl(site?.listing_image_thumb_url);
    if (!raw) return "";
    const dimensions = raw.match(/-(\d+)x(\d+)\.(?:jpe?g|png|webp)(?:[?#].*)?$/i);
    if (!dimensions && knownImageWidth(raw) && knownImageWidth(raw) < 760) return "";
    return !dimensions || (Number(dimensions[1]) >= 760 && Number(dimensions[2]) >= 210) ? raw : "";
  }

  // The desktop header's copies for a srcset, smallest first: about 800 px wide for an
  // ordinary panel, the full header for a widened panel or a sharp screen. A copy is
  // labelled with the width its URL gives; a full header of unknown width counts as 1600.
  // A header uploaded to the CMS gets its 800 px copy from the CMS's own resizing.
  function listingHeroCandidates(site, deps = {}) {
    const file = deps.directusAssetUrl?.(site?.listing_image_file) || "";
    const candidates = file
      ? [[`${file.split("?")[0]}?width=800&quality=80&format=webp`, 800], [file, 1600]]
      : [[listingHeroThumbnail(site), 768], [cleanImageUrl(site?.listing_image_url), 1600]]
        .map(([raw, fallback]) => [raw, knownImageWidth(raw) || fallback]);
    const urls = new Set();
    const widths = new Set();
    return candidates
      .filter(([raw, width]) => raw && !urls.has(raw) && !widths.has(width) && urls.add(raw) && widths.add(width))
      .map(([raw, width]) => ({ url: file ? raw : deps.rewriteMediaUrl?.(raw) || raw, width }));
  }

  function listingImageFallback(site, deps = {}) {
    if (deps.directusAssetUrl?.(site?.listing_image_file)) return "";
    const raw = cleanImageUrl(site?.listing_image_url)
      || cleanImageUrl(site?.listing_image_thumb_url)
      || cleanImageUrl(site?.content_image_url);
    return raw ? deps.absoluteMediaUrl?.(raw) || absoluteMediaUrl(raw, deps.baseHref) : "";
  }

  function listingRewrittenImageFallback(site, deps = {}) {
    if (deps.directusAssetUrl?.(site?.listing_image_file)) return "";
    const raw = cleanImageUrl(site?.listing_image_url)
      || cleanImageUrl(site?.listing_image_thumb_url)
      || cleanImageUrl(site?.content_image_url);
    const rewritten = raw ? deps.rewriteMediaUrl?.(raw) || rewriteMediaUrl(raw, deps) : "";
    return raw && rewritten !== raw ? raw : "";
  }

  // A small square crop of the header photo for a map marker. Directus resizes
  // its own files on request, and WordPress keeps a 150x150 crop beside every
  // upload, so a marker downloads a few KB instead of the 768 px listing image.
  // 160 px stays sharp at the largest (76 px) desktop photo on 2x screens.
  function siteMapThumbnailUrl(site, deps = {}) {
    const resized = url => `${url.split("?")[0]}?width=160&height=160&fit=cover&quality=72&format=webp`;
    const file = deps.directusAssetUrl?.(site?.listing_image_file) || "";
    if (file) return resized(file);
    const raw = cleanImageUrl(site?.listing_image_url) || cleanImageUrl(site?.listing_image_thumb_url);
    if (!raw) return "";
    if (/^https?:\/\/directus\.[^/]+\/assets\/[a-f0-9-]{20,}/i.test(raw)) return resized(raw);
    if (/\/wp-content\/uploads\//i.test(raw)) {
      return raw.split("?")[0].replace(/(?:-scaled)?(?:-\d+x\d+)?(\.(?:jpe?g|png|webp))$/i, "-150x150$1");
    }
    return cleanImageUrl(site?.listing_image_thumb_url) || raw;
  }

  function listingThumbFallback(site, deps = {}) {
    if (deps.directusAssetUrl?.(site?.listing_image_file)) return "";
    const raw = cleanImageUrl(site?.listing_image_thumb_url) || cleanImageUrl(site?.listing_image_url);
    return raw ? deps.absoluteMediaUrl?.(raw) || absoluteMediaUrl(raw, deps.baseHref) : "";
  }

  function htmlAttributeJsString(value = "") {
    return JSON.stringify(String(value || ""))
      .replace(/&/g, "&amp;")
      .replace(/"/g, "&quot;")
      .replace(/</g, "&lt;");
  }

  function imageErrorAction(fallback = "", options = {}) {
    const removeAction = options.removeAction || "this.remove();";
    const fallbackAction = options.fallbackAction || `this.onerror=null;this.src=${htmlAttributeJsString(fallback)};`;
    return fallback ? fallbackAction : removeAction;
  }

  function dataFallbackImageErrorAction(options = {}) {
    const dataKey = options.dataKey || "fallbackSrc";
    const removeAction = options.removeAction || "this.remove();";
    return `const fallback=this.dataset.${dataKey};if(fallback&&this.src!==fallback){this.dataset.${dataKey}='';this.onerror=null;this.src=fallback;}else{${removeAction}}`;
  }

  function siteMapIconUrl(site, deps = {}) {
    const overrides = {
      "whales-fin": "3caadb30-8343-405d-9ab6-7a6f84d6f3d7"
    };
    if (overrides[site?.slug]) return deps.directusAssetUrl?.(overrides[site.slug]) || "";
    return deps.directusAssetUrl?.(site?.map_icon) || "";
  }

  function optimizedMapIconUrl(url, options = {}) {
    const value = String(url || "").trim();
    // Marker originals are already map-sized. Directus image transformations,
    // especially WebP conversion, can add dark edge pixels to transparent art
    // when Mapbox or Leaflet resamples it into a marker texture atlas.
    return value;
  }

  function eventMapIconUrl(event, deps = {}) {
    return deps.directusAssetUrl?.(event?.map_icon) || "";
  }

  function safeImageBasename(name, fallback = "upload-image") {
    const base = String(name || fallback)
      .replace(/\.[a-z0-9]+$/i, "")
      .replace(/[^a-z0-9_-]+/gi, "-")
      .replace(/^-+|-+$/g, "")
      .slice(0, 42);
    return base || fallback;
  }

  function fileExtensionForType(type) {
    if (/jpe?g/i.test(type || "")) return "jpg";
    if (/webp/i.test(type || "")) return "webp";
    return "png";
  }

  async function canvasToImageFile(canvas, options = {}) {
    const type = options.type || "image/png";
    const quality = Number(options.quality || 0.9);
    const basename = options.basename || "screenshot";
    const blob = await new Promise(resolve => canvas.toBlob(resolve, type, quality));
    if (!blob) throw new Error(options.errorMessage || "Could not prepare image.");
    return new File([blob], `${basename}.${fileExtensionForType(type)}`, { type });
  }

  async function imageElementFromFile(file) {
    const url = URL.createObjectURL(file);
    try {
      const image = new Image();
      image.decoding = "async";
      const loaded = new Promise((resolve, reject) => {
        image.onload = () => resolve(image);
        image.onerror = reject;
      });
      image.src = url;
      return await loaded;
    } finally {
      window.setTimeout(() => URL.revokeObjectURL(url), 1500);
    }
  }

  async function compressImageFile(file, options = {}) {
    if (!file) return null;
    if (file.type && !/^image\//i.test(file.type || "")) {
      throw new Error(options.typeErrorMessage || "Use an image file.");
    }
    const basename = options.basename || "upload-image";
    const maxBytes = Number(options.maxBytes || 3 * 1024 * 1024);
    const maxEdge = Number(options.maxEdge || 1280);
    const qualities = Array.isArray(options.qualities) && options.qualities.length
      ? options.qualities
      : [0.78, 0.68, 0.58, 0.48];
    const finalQuality = Number(options.finalQuality || 0.42);
    const compressedName = `${safeImageBasename(file.name, basename)}-${Date.now()}.jpg`;
    const image = await imageElementFromFile(file);
    const scale = Math.min(1, maxEdge / Math.max(image.naturalWidth || image.width, image.naturalHeight || image.height));
    const width = Math.max(1, Math.round((image.naturalWidth || image.width) * scale));
    const height = Math.max(1, Math.round((image.naturalHeight || image.height) * scale));
    const canvas = document.createElement("canvas");
    canvas.width = width;
    canvas.height = height;
    canvas.getContext("2d").drawImage(image, 0, 0, width, height);
    const toBlob = quality => new Promise(resolve => canvas.toBlob(resolve, "image/jpeg", quality));
    for (const quality of qualities) {
      const blob = await toBlob(quality);
      if (blob && blob.size <= maxBytes) {
        return new File([blob], compressedName, { type: "image/jpeg", lastModified: Date.now() });
      }
    }
    const blob = await toBlob(finalQuality);
    if (!blob) throw new Error(options.processErrorMessage || "Could not process that image.");
    if (blob.size > maxBytes) {
      throw new Error(options.tooLargeMessage || "That image is still too large after compression. Try a closer crop.");
    }
    return new File([blob], compressedName, { type: "image/jpeg", lastModified: Date.now() });
  }

  async function compressNamedImageFile(file, basename = "upload-image", options = {}) {
    return compressImageFile(file, {
      ...options,
      basename,
      processErrorMessage: options.processErrorMessage || "Could not process that image."
    });
  }

  function isJpegFile(file) {
    return /jpe?g$/i.test(file?.type || "") || /\.jpe?g$/i.test(file?.name || "");
  }

  function isImageFileLike(file, options = {}) {
    if (!file) return false;
    const type = String(file.type || "");
    if (/^image\//i.test(type)) return true;
    const extensions = options.extensions || "jpe?g|png|webp|gif|heic|heif";
    return new RegExp(`\\.(${extensions})$`, "i").test(String(file.name || ""));
  }

  function validateJpegUploadImage(file, options = {}) {
    if (!file) return "";
    const maxBytes = Number(options.maxBytes || DEFAULT_UPLOAD_MAX_BYTES);
    if (!isJpegFile(file)) return options.typeMessage || "Use a JPG or JPEG image.";
    if (file.size > maxBytes) return options.sizeMessage || "Image must be 5 MB or smaller.";
    return "";
  }

  function formatImageSize(bytes) {
    const size = Number(bytes || 0);
    if (!size) return "0 KB";
    if (size >= 1024 * 1024) return `${(size / (1024 * 1024)).toFixed(size >= 10 * 1024 * 1024 ? 0 : 1)} MB`;
    return `${Math.max(1, Math.round(size / 1024))} KB`;
  }

  function setFilePreview(scope, image, file, options = {}) {
    if (!image) return "";
    const key = options.key || "_imagePreviewUrl";
    if (scope?.[key]) {
      URL.revokeObjectURL(scope[key]);
      scope[key] = "";
    }
    if (!file) {
      image.hidden = true;
      image.removeAttribute("src");
      return "";
    }
    const url = URL.createObjectURL(file);
    if (scope) scope[key] = url;
    image.src = url;
    image.hidden = false;
    return url;
  }

  async function prepareJpegUploadImage(file, options = {}) {
    if (!file) return null;
    const maxBytes = Number(options.maxBytes || DEFAULT_UPLOAD_MAX_BYTES);
    const basename = options.basename || "upload-image";
    const shouldCompress = file.size > maxBytes || !isJpegFile(file);
    const prepared = shouldCompress
      ? await compressNamedImageFile(file, basename, {
        ...options,
        maxBytes,
        processErrorMessage: options.processErrorMessage || "Could not process that image."
      })
      : file;
    const imageError = validateJpegUploadImage(prepared, options);
    if (imageError) throw new Error(imageError);
    return prepared;
  }

  // ---- "Turn in 3D", on the desktop and the app page alike.
  // Photographs whose objects can be turned in the 3D window (assets/js/object-viewer.js), each with its number in the
  // headset map's drawer (scripts/quest/build-objects.py; verify-object-viewer.js holds the two together and the count).
  const OBJECT_PHOTOGRAPHS = {
    "2016/06/068271.000-Arrow-Points-Montauk-Area-NMAI-Smithsonian.jpg": "17",
    "2016/11/057011.000-Shelter-Island-NMAI-Smithsonian-Arrow-and-Drill-Point.jpg": "12",
    "2016/11/057011.001-Shelter-Island-NMAI-Smithsoanian-Arrow-and-Drill-Points.jpg": "13",
    "2016/11/057011.002-Arrow-and-Drill-Point-Shelter-Island-NMAI-Smithsoanian.jpg": "14",
    "2021/08/Arch_LongIsland_NY-Winippague-Site-Arrowheads.jpg": "0",
    "2017/03/Bassford-Hawkins-arrowhead-from-number-57-ny-bulletin-pp.-3.jpg": "1",
    "2017/03/Killis-Pond-Celt-NMAI.jpg": "2",
    "2017/02/montauk-scrub-brush.jpg": "3",
    "2016/11/sylvester-manor-thunderbird-1.jpg": "6",
    "2016/11/sylvester-manor-thunderbird-2.jpg": "7",
    "2016/03/20161026_123417.jpg": "8",
    "2016/03/20161026_130443.jpg": "10",
    "2017/01/MG_2957.jpg": "15"
  };
  const OBJECT_COUNT = 46;

  // Articles with a model of what they are about (assets/js/object-models.js): the model, the words of its card, and
  // where the card stands, after the first paragraph that has `by` in it or else at the top of the article. The looks
  // named are the model's own (verify-object-viewer.js).
  const ARTICLE_MODELS = {
    "ecology-and-flexible-sedentism": { model: "wigwam", title: "Step inside a wigwam in 3D", text: "The fire, the bed, the food and the words for them" },
    "wickham-cuffee": { model: "wigwam", title: "Step inside a wigwam in 3D", text: "The fire, the bed, the food and the words for them", by: "last wigwam used as a residence" },
    "shell-midden": { model: "shell-midden", title: "See a shell midden in 3D", text: "Quahogs, oysters, scallops and whelks, close up" },
    "projectile-points": { model: "point-fluted", title: "Turn six kinds of points in 3D", text: "From the end of the Ice Age to the 1600s" },
    "native-plants": { model: "cattail", title: "See 17 native plants in 3D", text: "In flower, in fruit, in fall color and in winter" },
    "shadbush-serviceberry": { model: "shadbush", title: "See shadbush in 3D", text: "In flower and in fruit" },
    "wild-strawberries": { model: "wild-strawberry", title: "See wild strawberry in 3D", text: "In flower and in fruit" },
    "beach-plum": { model: "beach-plum", title: "See beach plum in 3D", text: "In flower and in fruit" },
    "blueberries": { model: "blueberry", title: "See a blueberry bush in 3D", text: "In flower, in fruit and in fall color" },
    "huckleberries": { model: "huckleberry", title: "See a huckleberry bush in 3D", text: "In fruit and in fall color" },
    "bramble-berries": { model: "wild-blackberry", title: "See wild blackberry in 3D", text: "In flower and in fruit" },
    "elderberry": { model: "elderberry", title: "See elderberry in 3D", text: "In flower and in fruit" },
    "chokecherry": { model: "chokecherry", title: "See chokecherry in 3D", text: "In flower and in fruit" },
    "wild-grapes": { model: "wild-grape", title: "See a wild grape vine in 3D", text: "In fruit and in fall color" },
    "cranberries": { model: "cranberry", title: "See cranberries in 3D", text: "In fruit" },
    "milkweeds": { model: "milkweed", title: "See milkweed in 3D", text: "In flower, with seed pods and in winter" },
    "cattails": { model: "cattail", title: "See cattails in 3D", text: "In leaf, with seed heads and in winter" },
    "eastern-white-pine": { model: "eastern-white-pine", title: "See a young white pine in 3D", text: "Evergreen" },
    "sassafras": { model: "sassafras", title: "See a young sassafras in 3D", text: "In leaf and in fall color" },
    "aromatic-plants": { model: "spicebush", title: "See spicebush in 3D", text: "In flower and in fruit" },
    "mints": { model: "wild-mint", title: "See wild mint in 3D", text: "In leaf and in flower" },
    "pokeweed": { model: "pokeweed", title: "See pokeweed in 3D", text: "In fruit" }
  };

  const escapeText = value => String(value ?? "").replace(/[&<>"']/g, ch => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[ch]);
  // The same picture by any of its addresses: the library's, its smaller copies', and the one the build keeps.
  const pictureKey = src => String(src || "").replace(/^https?:\/\//i, "").replace(/[?#].*$/, "").replace(/-(?:\d+x\d+|scaled)(?=\.\w+$)/i, "").toLowerCase();

  // `rewrite` is the page's own media rewrite (the build's kept copies).
  function objectPhotographSet(addresses, options = {}) {
    const rewrite = options.rewrite || (src => src);
    const wanted = new Set([].concat(addresses).filter(Boolean).map(pictureKey));
    const found = Object.entries(OBJECT_PHOTOGRAPHS).find(([file]) => {
      const address = `https://nativelongisland.com/wp-content/uploads/${file}`;
      return wanted.has(pictureKey(address)) || wanted.has(pictureKey(rewrite(address)));
    });
    return found ? found[1] : "";
  }

  function turnObjectButtonHtml(set, label = "Turn in 3D") {
    return `<button type="button" class="turn-object-button" data-turn-object="${escapeText(set)}"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 2.8 20 7.4v9.2l-8 4.6-8-4.6V7.4z M4 7.4l8 4.6 8-4.6 M12 12v9.2"/></svg>${escapeText(label)}</button>`;
  }

  const allObjectsButtonHtml = () => turnObjectButtonHtml("", `Turn ${OBJECT_COUNT} objects in 3D`);

  // A "Turn in 3D" button after each picture whose objects can be turned, outside the picture's link.
  function withObjectButtons(html, options = {}) {
    const text = String(html || "");
    if (!/<img\b/i.test(text)) return text;
    return text.replace(/(?:<a\b[^>]*>\s*)?<img\b[^>]*>(?:\s*<\/a>)?/gi, picture => {
      const address = name => (picture.match(new RegExp(`<img\\b[^>]*\\s${name}="([^"]*)"`, "i")) || [])[1];
      const set = objectPhotographSet([address("data-full-src"), address("src")], options);
      return set ? picture + turnObjectButtonHtml(set) : picture;
    });
  }

  function withModelCard(slug, html) {
    const text = String(html || ""), named = Object.prototype.hasOwnProperty.call(ARTICLE_MODELS, slug) ? ARTICLE_MODELS[slug] : null;
    if (!named) return text;
    const card = `<button type="button" class="model-card" data-turn-object="model:${named.model}"><img src="assets/models/${named.model}.webp" alt="" width="72" height="72" decoding="async"><span><b>${escapeText(named.title)}</b><span>${escapeText(named.text)}</span></span></button>`;
    const by = named.by ? text.indexOf(named.by) : -1, end = by < 0 ? -1 : text.indexOf("</p>", by);
    return end < 0 ? card + text : text.slice(0, end + 4) + card + text.slice(end + 4);
  }

  // A script the page names only in an inert template, so that the build can version its address: loaded when first wanted.
  // A style sheet the template names beside the script is fetched with it, not after it: the script's own ready() then
  // finds it in the page (Hear Our Stories asked for its styles only once its script had come, a round trip later).
  const namedScripts = new Map();
  function loadNamedScript(id, name) {
    if (!namedScripts.has(id)) namedScripts.set(id, new Promise((done, failed) => {
      const named = document.getElementById(id)?.content, sheet = named?.querySelector("link[rel=stylesheet]");
      const script = document.createElement("script"), address = named?.querySelector("script")?.getAttribute("src");
      const fail = () => { namedScripts.delete(id); script.remove(); failed(new Error(`${name} could not be loaded.`)); };
      if (!address) return window.setTimeout(fail, 0);
      const styled = !sheet || document.querySelector(`link[href="${sheet.getAttribute("href")}"]`) ? Promise.resolve() : new Promise(shown => {
        const link = document.importNode(sheet, true);
        link.addEventListener("load", shown, { once: true });
        link.addEventListener("error", shown, { once: true });
        document.head.append(link);
      });
      script.addEventListener("load", () => (window[name] ? styled.then(() => done(window[name])) : fail()), { once: true });
      script.addEventListener("error", fail, { once: true });
      script.src = address;
      document.head.appendChild(script);
    }));
    return namedScripts.get(id);
  }

  // The 3D window with its styles, loaded on the first press from the inert template nli-object-viewer-runtime (the
  // build versions its addresses). It needs a connection: the Android app's saved copy doesn't carry it.
  let objectViewer = null;
  function loadObjectViewer() {
    return objectViewer ||= (async () => {
      if (window.NLI_OBJECT_VIEWER) return window.NLI_OBJECT_VIEWER;
      const named = document.getElementById("nli-object-viewer-runtime")?.content;
      if (!named) throw new Error("This page has no 3D window.");
      const add = (tag, address) => new Promise((done, failed) => {
        const made = document.createElement(tag);
        if (tag === "link") made.rel = "stylesheet";
        made.addEventListener("load", done, { once: true });
        made.addEventListener("error", tag === "link" ? done : failed, { once: true });
        if (tag === "link") made.href = address;
        else { made.async = false; made.src = address; }
        document.head.appendChild(made);
      });
      await Promise.all([add("link", named.querySelector("link").getAttribute("href")), ...[...named.querySelectorAll("script")].map(script => add("script", script.getAttribute("src")))]);
      if (!window.NLI_OBJECT_VIEWER) throw new Error("The 3D window did not load.");
      return window.NLI_OBJECT_VIEWER;
    })().catch(error => { objectViewer = null; throw error; });
  }

  // A head start for that window (the website, the app page and Learn): once a mouse pointer has rested on one of its
  // buttons its code is fetched (a pointer passing over fetches nothing); if it stays, or as a press begins, what the
  // button opens is fetched too, before the click comes; a finger's touch, which may be a scroll, fetches the code alone.
  // Nothing is shown before the press, and a press finds the same downloads under way. Timed by
  // qa/tools/object-viewer-open.mjs.
  const TURN_REST_MS = 150, TURN_LONG_REST_MS = 500;
  let turnRestingOn = null, turnRest = 0;
  function warmObjectViewer(button, data) {
    if (window.navigator?.onLine === false || !document.getElementById("nli-object-viewer-runtime")) return;
    loadObjectViewer().then(viewer => viewer.warm?.({ set: button.dataset.turnObject || "", data })).catch(() => {});
  }
  const turnButton = event => event.target?.closest?.("[data-turn-object]") || null;
  // (Checks read this file without a page.)
  const page = typeof document === "undefined" ? null : document;
  page?.addEventListener?.("pointerover", event => {
    const button = event.pointerType === "mouse" ? turnButton(event) : null;
    if (button === turnRestingOn) return;
    window.clearTimeout(turnRest);
    turnRestingOn = button;
    const resting = () => turnRestingOn === button && button.isConnected;
    if (button) turnRest = window.setTimeout(() => {
      if (!resting()) return;
      warmObjectViewer(button, false);
      turnRest = window.setTimeout(() => { if (resting()) warmObjectViewer(button, true); }, TURN_LONG_REST_MS - TURN_REST_MS);
    }, TURN_REST_MS);
  }, { passive: true });
  page?.addEventListener?.("pointerdown", event => {
    const button = event.button === 0 ? turnButton(event) : null;
    if (button) warmObjectViewer(button, event.pointerType === "mouse");
  }, { passive: true });

  // A connected place's picture and credit on its card: its photograph in a small copy, or its own drawn icon. A plain dot
  // says nothing, so such a place's card is words only.
  function placeCardPicture(photo, icon) {
    const own = String(photo || ""), url = own || (/dot/i.test(icon || "") ? "" : String(icon || ""));
    if (!url) return "";
    const src = own && /\/assets\/[0-9a-f-]{36}$/i.test(own) ? `${own}?width=400&quality=82&format=webp` : url;
    const escaped = src.replace(/&/g, "&amp;").replace(/"/g, "&quot;").replace(/</g, "&lt;");
    return `<span class="related-site-thumb${own ? "" : " is-icon"}"><img src="${escaped}" alt="" loading="lazy" decoding="async" onerror="this.parentElement.remove()"></span>`;
  }

  window.NLI_MEDIA_UTILS = {
    placeCardPicture,
    OBJECT_PHOTOGRAPHS,
    OBJECT_COUNT,
    ARTICLE_MODELS,
    objectPhotographSet,
    turnObjectButtonHtml,
    allObjectsButtonHtml,
    withObjectButtons,
    withModelCard,
    loadObjectViewer,
    loadNamedScript,
    imageFocusValue,
    firstImageFocus,
    absoluteMediaUrl,
    rewriteMediaUrl,
    isBlockedRemoteImageUrl,
    cleanImageUrl,
    listingImage,
    siteHasHeaderImage,
    cleanImageCredit,
    isProjectAdminImageCreditName,
    listingImageCredit,
    pictureCredit,
    leadFigureCredit,
    listingPictureCredit,
    listingHoverImage: listingImage,
    listingHeroImage,
    listingHeroThumbnail,
    listingHeroCandidates,
    knownImageWidth,
    listingImageFallback,
    listingRewrittenImageFallback,
    listingThumbFallback,
    siteMapThumbnailUrl,
    htmlAttributeJsString,
    imageErrorAction,
    dataFallbackImageErrorAction,
    siteMapIconUrl,
    optimizedMapIconUrl,
    eventMapIconUrl,
    safeImageBasename,
    fileExtensionForType,
    canvasToImageFile,
    imageElementFromFile,
    compressImageFile,
    compressNamedImageFile,
    isJpegFile,
    isImageFileLike,
    validateJpegUploadImage,
    formatImageSize,
    setFilePreview,
    prepareJpegUploadImage
  };
}());
