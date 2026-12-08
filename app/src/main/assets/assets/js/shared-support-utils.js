(function () {
  const adoptionTitle = "Adopt This Place - Support the On This Site Project";
  // Same terms as the monthly Adopt a Place posts (research-workflow/adopt-a-place-posts-20261117).
  const adoptionRecognition = "Proceeds help maintain On This Site and its future work. With your permission, your name, your business, or a dedication in memory of a loved one will be credited on this place’s map pin, in On This Site’s social media posts, and in exhibits when its photograph is shown.";
  // Cache revision: monthly Stripe totals and public supporter summaries.
  const DEFAULT_CONFIG = {
    projectName: "On This Site",
    supportEmail: "jeremynative@gmail.com",
    checkoutEndpoint: "",
    playVerificationEndpoint: "",
    publishableKey: "",
    stripeJsUrl: "https://js.stripe.com/v3/",
    publicThankYousUrl: "support/public-thank-yous.json",
    monthlyGoalUrl: "",
    adminActivityUrl: "",
    defaultAmounts: [10, 25, 50, 100],
    defaultAmount: 25,
    // The book: Edition 2, the only one sold (Jeremy, 2026-11-30; the first edition on Blurb is retired).
    bookUrl: "https://www.amazon.com/This-Site-Native-Long-Island/dp/B0CG83BZ2M",
    bookCoverUrl: "https://directus.nativelongisland.com/assets/08dbb74e-8032-4df4-987e-77e95e6ac68f?width=240&format=webp"
  };
  const PLAY_AMOUNTS = [10, 25, 50, 100];
  const PLAY_ONE_TIME_IDS = PLAY_AMOUNTS.map(amount => `support_${amount}`);
  const PLAY_MONTHLY_IDS = PLAY_AMOUNTS.map(amount => `support_monthly_${amount}`);
  const PLAY_INTENT_KEY = "nliPlaySupportIntent";
  const playProductDetails = new Map();
  let activePlayForm = null;

  function config() {
    return {
      ...DEFAULT_CONFIG,
      ...(window.NLI_SUPPORT_CONFIG || {})
    };
  }

  function cleanText(value, limit = 500) {
    return String(value || "").replace(/\s+/g, " ").trim().slice(0, limit);
  }

  function safeStripeCheckoutUrl(value) {
    try {
      const url = new URL(String(value || "").trim());
      return url.protocol === "https:" && url.hostname === "checkout.stripe.com" && !url.username && !url.password
        ? url.href
        : "";
    } catch {
      return "";
    }
  }

  function money(value) {
    const amount = Number(value);
    if (!Number.isFinite(amount) || amount <= 0) return "$0";
    return `$${amount.toLocaleString(undefined, { maximumFractionDigits: 0 })}`;
  }

  function escapeHtml(value) {
    return String(value || "").replace(/[&<>"']/g, char => ({
      "&": "&amp;",
      "<": "&lt;",
      ">": "&gt;",
      '"': "&quot;",
      "'": "&#039;"
    }[char]));
  }

  function amountOptions() {
    const amounts = config().defaultAmounts || DEFAULT_CONFIG.defaultAmounts;
    return amounts.map(Number).filter(amount => Number.isFinite(amount) && amount > 0);
  }

  function androidBridgeToken() {
    return String(window.__NLI_ANDROID_BRIDGE_TOKEN || "");
  }

  function hasNativePlayBilling() {
    return Boolean(
      typeof navigator !== "undefined"
      && /Android/i.test(navigator.userAgent || "")
      && window.AndroidApp?.queryPlayProducts
      && window.AndroidApp?.purchasePlayProduct
      && window.AndroidApp?.completePlayPurchase
      && androidBridgeToken()
      && window.AndroidApp.isGooglePlayInstall?.(androidBridgeToken()) === true
    );
  }

  function playProductId(frequency, amount) {
    const normalized = Math.round(Number(amount));
    if (!PLAY_AMOUNTS.includes(normalized)) return "";
    return frequency === "monthly" ? `support_monthly_${normalized}` : `support_${normalized}`;
  }

  function playProductType(frequency) {
    return frequency === "monthly" ? "subs" : "inapp";
  }

  function playProductIds(type) {
    return type === "subs" ? PLAY_MONTHLY_IDS : PLAY_ONE_TIME_IDS;
  }

  function setSupportStatus(form, message, kind = "") {
    const status = form?.querySelector?.("[data-support-status]");
    if (!status) return;
    status.hidden = !message;
    status.textContent = message || "";
    status.className = `form-status ${kind}`.trim();
  }

  function refreshPlayAmountOptions(form) {
    if (!form) return;
    const frequency = form.querySelector("[data-support-frequency]:checked")?.value === "monthly" ? "monthly" : "once";
    form.querySelectorAll("[data-support-amount]").forEach(input => {
      const productId = playProductId(frequency, input.value);
      const details = playProductDetails.get(productId);
      input.disabled = !details;
      const label = input.closest("label")?.querySelector("span");
      if (label && details?.formattedPrice) label.textContent = frequency === "monthly"
        ? `${details.formattedPrice}/month`
        : details.formattedPrice;
    });
    const selected = form.querySelector("[data-support-amount]:checked:not(:disabled)");
    if (!selected) form.querySelector("[data-support-amount]:not(:disabled)")?.click();
    const button = form.querySelector("[data-support-submit]");
    if (button) button.disabled = !form.querySelector("[data-support-amount]:checked:not(:disabled)");
  }

  function queryNativePlayProducts() {
    if (!hasNativePlayBilling()) return false;
    const token = androidBridgeToken();
    window.AndroidApp.queryPlayProducts(token, "inapp", JSON.stringify(PLAY_ONE_TIME_IDS));
    window.AndroidApp.queryPlayProducts(token, "subs", JSON.stringify(PLAY_MONTHLY_IDS));
    return true;
  }

  function rememberPlayIntent(intent, productId, productType) {
    const record = { intent, productId, productType, savedAt: Date.now() };
    try { localStorage.setItem(PLAY_INTENT_KEY, JSON.stringify(record)); } catch { /* best effort */ }
    return record;
  }

  function recalledPlayIntent() {
    try {
      const record = JSON.parse(localStorage.getItem(PLAY_INTENT_KEY) || "null");
      if (!record || Date.now() - Number(record.savedAt || 0) > 7 * 86400000) return null;
      return record;
    } catch {
      return null;
    }
  }

  function clearPlayIntent() {
    try { localStorage.removeItem(PLAY_INTENT_KEY); } catch { /* best effort */ }
  }

  async function verifyPlayPurchase(event) {
    if (!event?.purchaseToken || Number(event.purchaseState) !== 1) return false;
    const saved = recalledPlayIntent();
    const productId = String(event.products?.[0] || saved?.productId || "");
    const productType = String(event.productType || saved?.productType || "inapp");
    const intent = saved?.intent || {};
    const endpoint = config().playVerificationEndpoint;
    if (!endpoint) throw new Error("Google Play purchase verification is not connected yet.");
    setSupportStatus(activePlayForm, "Verifying your Google Play purchase...", "");
    const response = await fetch(endpoint, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        packageName: String(event.packageName || "com.nativelongisland.onthissite"),
        productId,
        productType,
        purchaseToken: String(event.purchaseToken),
        orderId: String(event.orderId || ""),
        intent
      })
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok || data.verified !== true) throw new Error(data.message || "Google Play could not verify this purchase.");
    const token = androidBridgeToken();
    window.AndroidApp.completePlayPurchase(token, String(event.purchaseToken), productType, productType === "inapp");
    clearPlayIntent();
    if (activePlayForm) {
      await completeEmbeddedCheckout(activePlayForm, { updateUrl: true });
      setSupportStatus(activePlayForm, "Google Play payment approved. Thank you for supporting On This Site.", "success");
    }
    return true;
  }

  async function handlePlayBillingEvent(event) {
    const detail = event?.detail || event || {};
    if (detail.event === "products" && Number(detail.responseCode) === 0) {
      (detail.products || []).forEach(product => playProductDetails.set(product.productId, product));
      refreshPlayAmountOptions(activePlayForm);
      if (activePlayForm && playProductDetails.size) setSupportStatus(activePlayForm, "Google Play is ready.", "success");
      return true;
    }
    if (detail.event === "status" && detail.ready) {
      queryNativePlayProducts();
      return true;
    }
    if (detail.event === "purchase-update") {
      if (Number(detail.purchaseState) === 2) {
        setSupportStatus(activePlayForm, "Payment is pending in Google Play. Support will be recorded after payment completes.", "");
        return true;
      }
      try {
        await verifyPlayPurchase(detail);
      } catch (error) {
        setSupportStatus(activePlayForm, error.message || "Could not verify the Google Play purchase.", "error");
      }
      return true;
    }
    if ((detail.event === "purchase" || detail.event === "products") && Number(detail.responseCode) !== 0) {
      const cancelled = Number(detail.responseCode) === 1;
      setSupportStatus(activePlayForm, cancelled ? "Google Play purchase cancelled." : (detail.message || "Google Play billing is unavailable."), cancelled ? "" : "error");
      const button = activePlayForm?.querySelector?.("[data-support-submit]");
      if (button) button.disabled = false;
      return true;
    }
    return true;
  }

  window.onAndroidPlayBillingEvent = detail => {
    window.dispatchEvent(new CustomEvent("nli-play-billing-event", { detail }));
    return true;
  };
  if (typeof window.addEventListener === "function") {
    window.addEventListener("nli-play-billing-event", handlePlayBillingEvent);
  }

  function preparePlayBillingForm(form) {
    if (!form || !hasNativePlayBilling()) return false;
    activePlayForm = form;
    form.dataset.supportPaymentProvider = "google-play";
    const customAmount = form.querySelector("[data-support-custom-amount]")?.closest(".field");
    if (customAmount) customAmount.hidden = true;
    const meta = form.querySelector(".article-meta");
    if (meta) meta.textContent = "Payments are processed securely by Google Play. Manage recurring support in your Play subscriptions.";
    form.querySelectorAll("[data-support-amount]").forEach(input => { input.disabled = true; });
    const button = form.querySelector("[data-support-submit]");
    if (button) {
      button.disabled = true;
      button.textContent = "Loading Google Play...";
    }
    form.querySelectorAll("[data-support-frequency]").forEach(input => {
      input.addEventListener("change", () => refreshPlayAmountOptions(form));
    });
    queryNativePlayProducts();
    window.AndroidApp.restorePlayPurchases?.(androidBridgeToken());
    return true;
  }

  async function startPlayCheckout(form, options = {}) {
    const intent = intentFromForm(form, options.pageUrl || window.location.href);
    if (window.NLI_MODERATION_UTILS?.checkPublicText) {
      if (intent.publicThankYou) {
        const publicName = intent.publicDisplayName || intent.name;
        const nameCheck = window.NLI_MODERATION_UTILS.checkPublicText(publicName, "Public display name");
        if (!nameCheck.ok) throw new Error(nameCheck.message);
      }
      if (intent.publicCaption) {
        const captionCheck = window.NLI_MODERATION_UTILS.checkPublicText(intent.publicCaption, "Public message");
        if (!captionCheck.ok) throw new Error(captionCheck.message);
      }
    }
    const productId = playProductId(intent.frequency, intent.amount);
    const productType = playProductType(intent.frequency);
    if (!productId || !playProductDetails.has(productId)) {
      throw new Error("Choose an available Google Play support amount.");
    }
    rememberPlayIntent(intent, productId, productType);
    let accountId = "";
    try {
      const identity = new TextEncoder().encode(String(intent.email || intent.name || "anonymous").toLowerCase());
      const digest = await crypto.subtle.digest("SHA-256", identity);
      accountId = Array.from(new Uint8Array(digest)).map(byte => byte.toString(16).padStart(2, "0")).join("").slice(0, 64);
    } catch { /* optional fraud signal */ }
    window.AndroidApp.purchasePlayProduct(androidBridgeToken(), productId, productType, accountId);
    return { native: true, provider: "google-play", productId, productType };
  }

  function selectedAmount(form) {
    const custom = Number(form.querySelector("[data-support-custom-amount]")?.value || 0);
    if (custom > 0) return Math.round(custom * 100) / 100;
    const checked = form.querySelector("[data-support-amount]:checked");
    const amount = Number(checked?.value || config().defaultAmount || DEFAULT_CONFIG.defaultAmount);
    return Number.isFinite(amount) && amount > 0 ? amount : DEFAULT_CONFIG.defaultAmount;
  }

  function intentFromForm(form, pageUrl = window.location.href) {
    const frequency = form.querySelector("[data-support-frequency]:checked")?.value === "monthly" ? "monthly" : "once";
    const amount = selectedAmount(form);
    const name = cleanText(form.querySelector("[data-support-name]")?.value, 180);
    const email = cleanText(form.querySelector("[data-support-email]")?.value, 180);
    if (!name) {
      throw new Error("Enter your name.");
    }
    if (!email || !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
      throw new Error("Enter a valid email address.");
    }
    return {
      project: config().projectName,
      frequency,
      amount,
      name,
      email,
      publicDisplayName: cleanText(form.querySelector("[data-support-public-name]")?.value, 180),
      publicThankYou: Boolean(form.querySelector("[data-support-public-thanks]")?.checked),
      publicCaption: cleanText(form.querySelector("[data-support-public-caption]")?.value, 180),
      note: cleanText(form.querySelector("[data-support-note]")?.value, 1000),
      connection: cleanText(form.querySelector("[data-support-connection]")?.value, 500),
      artworkTitle: cleanText(form.querySelector("[data-support-artwork-title]")?.value, 180),
      researchQuestionId: cleanText(form.querySelector("[data-support-research-question-id]")?.value, 120),
      sourceUrl: pageUrl,
      createdAt: new Date().toISOString()
    };
  }

  function sanitizePublicThankYou(record, options = {}) {
    const displayName = cleanText(record?.displayName || record?.display_name || record?.name, 120);
    if (!displayName) return null;
    const hasApprovedFlag = Object.prototype.hasOwnProperty.call(record || {}, "approved");
    const approved = record?.approved === true || record?.approved === "true" || record?.approved === 1;
    if (hasApprovedFlag && !approved) return null;
    if (options.requireApproved !== false && !approved) return null;
    const message = cleanText(record?.message || `Thank you ${displayName} for supporting On This Site.`, 220);
    return {
      displayName,
      message,
      createdAt: cleanText(record?.createdAt || record?.created_at, 80)
    };
  }

  function sanitizeMonthlyGoal(record = {}, fallbackGoal = 300) {
    const goal = Number(record.goal);
    const raised = Number(record.raised);
    const safeGoal = Number.isFinite(goal) && goal > 0 ? Math.round(goal * 100) / 100 : fallbackGoal;
    const safeRaised = Number.isFinite(raised) && raised >= 0 ? Math.round(raised * 100) / 100 : 0;
    const recent = Array.isArray(record.recent) ? record.recent.slice(0, 6).map(item => ({
      displayName: cleanText(item?.displayName, 120) || "Anonymous supporter",
      amount: Math.max(0, Math.round(Number(item?.amount || 0) * 100) / 100),
      frequency: cleanText(item?.frequency, 40) || "Project support",
      createdAt: cleanText(item?.createdAt, 80)
    })).filter(item => item.amount > 0) : [];
    const donors = Array.isArray(record.donors)
      ? [...new Set(record.donors.map(name => cleanText(name, 120)).filter(Boolean))].slice(0, 20)
      : [];
    return {
      goal: safeGoal,
      raised: safeRaised,
      percent: safeGoal > 0 ? Math.round((safeRaised / safeGoal) * 1000) / 10 : 0,
      currency: "USD",
      monthKey: cleanText(record.monthKey, 20),
      monthLabel: cleanText(record.monthLabel, 80),
      recent,
      donors,
      updatedAt: cleanText(record.updatedAt, 80)
    };
  }

  async function fetchMonthlySupportGoal(options = {}) {
    const fallbackGoal = Number(options.fallbackGoal || 200) || 200;
    // A goal passed in (the CMS's monthly_goal) replaces the worker's own setting.
    const goal = Number(options.goal);
    const withGoal = record => (Number.isFinite(goal) && goal > 0 ? { ...record, goal } : record);
    const url = config().monthlyGoalUrl;
    if (!url || typeof fetch !== "function") return sanitizeMonthlyGoal(withGoal({}), fallbackGoal);
    const response = await fetch(url, { cache: "no-store" });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.message || "Monthly support could not be loaded.");
    return sanitizeMonthlyGoal(withGoal(data), fallbackGoal);
  }

  function publicThankYousHtml(records = [], options = {}) {
    const esc = options.escapeHtml || escapeHtml;
    const publicRecords = records.map(record => sanitizePublicThankYou(record, options)).filter(Boolean);
    if (!publicRecords.length) {
      return "";
    }
    return `
      <div class="support-thank-you-list">
        ${publicRecords.map(record => `
          <article class="support-thank-you">
            <strong>${esc(record.displayName)}</strong>
            <p>${esc(record.message)}</p>
          </article>
        `).join("")}
      </div>
    `;
  }

  function supportReturnNotice(pageUrl = window.location.href) {
    let status = "";
    try {
      status = new URL(pageUrl, window.location.href).searchParams.get("support") || "";
    } catch {
      status = "";
    }
    if (status === "success") {
      return {
        type: "success",
        message: "Thank you for supporting On This Site. Your payment is being confirmed securely."
      };
    }
    if (status === "cancel") {
      return {
        type: "error",
        message: "Payment was not completed. You can try again whenever you are ready."
      };
    }
    return null;
  }

  function supportReturnNoticeHtml(pageUrl = window.location.href, options = {}) {
    const notice = supportReturnNotice(pageUrl);
    if (!notice) return "";
    const esc = options.escapeHtml || escapeHtml;
    return `<p class="form-status ${esc(notice.type)}" data-support-return-status>${esc(notice.message)}</p>`;
  }

  function supportCompletionHtml(options = {}) {
    const esc = options.escapeHtml || escapeHtml;
    return `
      <div class="support-complete" data-support-complete hidden>
        <strong>${esc("Thank you for supporting On This Site.")}</strong>
        <p>${esc("Your payment was approved. The project records will update from Stripe securely.")}</p>
      </div>
    `;
  }

  function adminMoney(value) {
    const amount = Number(value || 0);
    return amount.toLocaleString(undefined, { style: "currency", currency: "USD", maximumFractionDigits: 2 });
  }

  function adminDate(value) {
    if (!value) return "";
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) return cleanText(value, 40);
    return date.toLocaleString(undefined, {
      month: "short",
      day: "numeric",
      year: "numeric",
      hour: "numeric",
      hour12: true,
      minute: "2-digit"
    });
  }

  function supportAdminActivityHtml(data = {}, options = {}) {
    const esc = options.escapeHtml || escapeHtml;
    const rows = Array.isArray(data.records) ? data.records : [];
    const summary = data.summary || {};
    return `
      <section class="section support-admin-dashboard">
        <div class="support-admin-heading">
          <div>
            <p class="article-kicker">Admin</p>
            <h3>Supporter Donations</h3>
          </div>
          <span class="support-admin-freshness">${esc(data.generatedAt ? `Updated ${adminDate(data.generatedAt)}` : "Private support view")}</span>
        </div>
        <div class="support-admin-summary-grid">
          <div class="support-admin-stat"><span>Recent gifts</span><strong>${rows.length}</strong></div>
          <div class="support-admin-stat"><span>Recent total</span><strong>${esc(adminMoney(summary.totalAmount || 0))}</strong></div>
          <div class="support-admin-stat"><span>Public opt-ins</span><strong>${Number(summary.publicCount || 0)}</strong></div>
        </div>
      </section>
      <section class="section support-admin-list-section">
        ${rows.length ? `
          <div class="support-admin-list">
            ${rows.map(row => `
              <article class="support-admin-donation">
                <div class="support-admin-donation-main">
                  <div>
                    <strong>${esc(row.name || "Supporter")}</strong>
                    <span>${esc(row.email || "")}</span>
                  </div>
                  <div class="support-admin-amount">
                    <strong>${esc(adminMoney(row.amount || 0))}</strong>
                    <span>${esc([row.status, row.frequency].filter(Boolean).join(" - "))}</span>
                  </div>
                </div>
                <dl class="support-admin-meta">
                  <div><dt>Date</dt><dd>${esc(adminDate(row.createdAt) || "Not recorded")}</dd></div>
                  <div><dt>Public</dt><dd>${row.publicThankYou ? esc(row.publicName || row.name || "Yes") : "No"}</dd></div>
                  ${row.publicMessage || row.note ? `<div><dt>Caption / note</dt><dd>${esc(row.publicMessage || row.note)}</dd></div>` : ""}
                  ${row.connection ? `<div><dt>Connection</dt><dd>${esc(row.connection)}</dd></div>` : ""}
                </dl>
              </article>
            `).join("")}
          </div>
        ` : `<p class="article-summary">No recent supporter activity found yet.</p>`}
      </section>
    `;
  }

  async function fetchAdminSupportActivity(token) {
    const url = config().adminActivityUrl;
    if (!url) throw new Error("Support admin activity is not connected yet.");
    if (!token) throw new Error("Log in again with the admin account to view supporter activity.");
    const response = await fetch(url, {
      headers: { Authorization: `Bearer ${token}` },
      cache: "no-store"
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.message || "Could not load supporter activity.");
    return data;
  }

  // A checkout step that never answers (a stalled network, Stripe's script
  // blocked) would otherwise leave the payment button waiting forever.
  const CHECKOUT_STEP_TIMEOUT_MS = 20000;

  function withTimeout(promise, message, ms = CHECKOUT_STEP_TIMEOUT_MS) {
    let timer;
    return Promise.race([
      promise,
      new Promise((_resolve, reject) => { timer = setTimeout(() => reject(new Error(message)), ms); })
    ]).finally(() => clearTimeout(timer));
  }

  function hasEmbeddedCheckoutConfig(supportConfig = config()) {
    return /^pk_(test|live)_/.test(String(supportConfig.publishableKey || ""));
  }

  function loadStripeJs(supportConfig = config()) {
    if (window.Stripe) return Promise.resolve(window.Stripe);
    if (window.NLI_STRIPE_JS_PROMISE) return window.NLI_STRIPE_JS_PROMISE;
    window.NLI_STRIPE_JS_PROMISE = new Promise((resolve, reject) => {
      const script = document.createElement("script");
      script.src = supportConfig.stripeJsUrl || DEFAULT_CONFIG.stripeJsUrl;
      script.async = true;
      script.onload = () => window.Stripe ? resolve(window.Stripe) : reject(new Error("Stripe could not load."));
      script.onerror = () => reject(new Error("Stripe could not load."));
      document.head.appendChild(script);
    });
    return window.NLI_STRIPE_JS_PROMISE;
  }

  // The other ways to support, as the monthly goal posts list them (poster/series: the book, a print, adopting a
  // place); the gift form above is the fourth.
  function moreWaysHtml(supportConfig, esc) {
    const book = supportConfig.bookUrl ? `
          <article class="support-way">
            ${supportConfig.bookCoverUrl ? `<img src="${esc(supportConfig.bookCoverUrl)}" alt="On This Site: Native Long Island, Edition 2 (book cover)" loading="lazy" decoding="async" width="88" height="88">` : ""}
            <div>
              <strong>Buy the book</strong>
              <span><em>On This Site: Native Long Island</em>, Edition 2, by Jeremy Dennis. A gift and an introduction to the project.</span>
              <a class="button action secondary" href="${esc(supportConfig.bookUrl)}" target="_blank" rel="noopener">Buy the book</a>
            </div>
          </article>` : "";
    return `
      <section class="section support-more-ways" data-support-more-ways>
        <h3>More ways to support</h3>
        <div class="support-ways">${book}
          <article class="support-way">
            <div>
              <strong>Buy a print</strong>
              <span>Archival prints of the On This Site photographs, mounted or framed, and posters for classrooms. Open a place and choose “Purchase a print of this artwork.”</span>
            </div>
          </article>
          <article class="support-way">
            <div>
              <strong>Adopt a place</strong>
              <span>Support a place on the map for $25 a month. Open a place and choose “Adopt this place.”</span>
            </div>
          </article>
        </div>
      </section>`;
  }

  function supportFormHtml(options = {}) {
    const settings = options.settings || {};
    const supportConfig = config();
    const esc = options.escapeHtml || escapeHtml;
    const amounts = amountOptions();
    const defaultAmount = Number(supportConfig.defaultAmount || amounts[0] || 25);
    const title = settings.title || "Support On This Site";
    const note = settings.support_note || "Thank you to Monument Lab, Running Strong for American Indian Youth, the Indigenous Screen Office, Agog: The Immersive Media Institute, community contributors, and other supporters who help keep On This Site online, reviewed, expanded, and available across the website and mobile app.";
    const hasPlay = options.platform === "mobile" && hasNativePlayBilling();
    const hasStripe = Boolean(supportConfig.checkoutEndpoint);
    const hasEmbedded = hasStripe && hasEmbeddedCheckoutConfig(supportConfig);
    const initialThankYousHtml = publicThankYousHtml(window.NLI_PUBLIC_SUPPORTERS || [], { escapeHtml: esc });
    const prefill = options.prefill || {};
    const adoption = options.adoption || null;
    const printPurchase = options.printPurchase || null;
    const selectedFrequency = prefill.frequency === "monthly" ? "monthly" : "once";
    const selectedAmount = Number(prefill.amount || 0);
    const customAmount = selectedAmount > 0 && !amounts.includes(selectedAmount) ? selectedAmount : "";
    const connection = prefill.connection || (adoption ? `Place adoption: ${adoption.siteTitle || "On This Site place"}` : (printPurchase ? `Print purchase: ${printPurchase.title || "On This Site artwork"}` : ""));
    const artworkTitle = prefill.artworkTitle || printPurchase?.title || "";
    const formTitle = adoption ? `Adopt ${adoption.siteTitle || "This Place"}` : (printPurchase ? "Purchase This Print" : title);
    return `
      <div class="ots-page-intro support-page-intro">
        <p class="summary">${esc(note)}</p>
      </div>
      <section class="section support-form-section" data-support-form data-support-platform="${esc(options.platform || "web")}">
        <h3>${esc(formTitle)}</h3>
        ${adoption ? `<p class="article-summary">Your ${esc(money(adoption.amount || 25))}/month stewardship support helps sustain research and public information connected to this place. ${adoptionRecognition}</p>` : ""}
        ${printPurchase ? `<p class="article-summary">${esc(`${printPurchase.sizeLabel} ${printPurchase.materialLabel} print of ${printPurchase.title}.`)}</p>` : ""}
        <p class="article-meta">${hasPlay ? "Payments are processed securely by Google Play." : (hasStripe ? (hasEmbedded ? "Secure payment opens here on the project site." : "Payments open through secure checkout.") : "Secure checkout is being connected. Payment will open here after the support system is ready.")}</p>
        ${supportReturnNoticeHtml(options.pageUrl || window.location.href, { escapeHtml: esc })}
        ${supportCompletionHtml({ escapeHtml: esc })}
        <div class="support-frequency" role="group" aria-label="Support frequency">
          <label><input type="radio" name="support-frequency-${esc(options.platform || "web")}" data-support-frequency value="once" ${selectedFrequency === "once" ? "checked" : ""}> One-time</label>
          <label><input type="radio" name="support-frequency-${esc(options.platform || "web")}" data-support-frequency value="monthly" ${selectedFrequency === "monthly" ? "checked" : ""}> Monthly</label>
        </div>
        <div class="support-amount-grid" aria-label="Support amount">
          ${amounts.map(amount => `
            <label>
              <input type="radio" name="support-amount-${esc(options.platform || "web")}" data-support-amount value="${amount}" ${amount === (selectedAmount || defaultAmount) ? "checked" : ""}>
              <span>${esc(money(amount))}</span>
            </label>
          `).join("")}
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-custom-amount">Custom amount</label>
          <input id="${esc(options.platform || "web")}-support-custom-amount" data-support-custom-amount type="number" min="1" step="1" inputmode="decimal" placeholder="Optional" value="${esc(customAmount)}">
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-name">Name (private unless you choose to show it)</label>
          <input id="${esc(options.platform || "web")}-support-name" data-support-name autocomplete="name" value="${esc(prefill.name || "")}" required>
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-email">Email (private)</label>
          <input id="${esc(options.platform || "web")}-support-email" data-support-email autocomplete="email" inputmode="email" type="email" value="${esc(prefill.email || "")}" required>
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-public-name">Public name (optional)</label>
          <input id="${esc(options.platform || "web")}-support-public-name" data-support-public-name placeholder="Use a different public name" value="${esc(prefill.publicDisplayName || "")}">
        </div>
        <label class="support-check">
          <input type="checkbox" data-support-public-thanks>
          <span>Show my name in Community Activity. Leave unchecked to appear as Anonymous supporter.</span>
        </label>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-public-caption">Public message (optional)</label>
          <textarea id="${esc(options.platform || "web")}-support-public-caption" data-support-public-caption rows="2" maxlength="180" placeholder="Optional message to appear with your donation"></textarea>
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-connection">Artwork or project connection</label>
          <input id="${esc(options.platform || "web")}-support-connection" data-support-connection placeholder="Optional" value="${esc(connection)}">
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-artwork-title">Artwork collected</label>
          <input id="${esc(options.platform || "web")}-support-artwork-title" data-support-artwork-title placeholder="Optional artwork or edition title" value="${esc(artworkTitle)}">
        </div>
        <div class="field">
          <label for="${esc(options.platform || "web")}-support-note">Private note to the project (optional)</label>
          <textarea id="${esc(options.platform || "web")}-support-note" data-support-note rows="4" placeholder="Not shown publicly">${esc(prefill.note || "")}</textarea>
        </div>
        <div class="actions">
          <button class="button action" type="button" data-support-submit ${hasStripe || hasPlay ? "" : "disabled"}>${hasPlay ? "Continue with Google Play" : "Continue to secure payment"}</button>
          <a class="button action secondary" href="mailto:${esc(supportConfig.supportEmail)}">Ask a question</a>
        </div>
        <p class="form-status" data-support-status hidden></p>
        <div class="support-embedded-checkout" data-support-embedded-checkout hidden></div>
      </section>
      ${adoption || printPurchase ? "" : moreWaysHtml(supportConfig, esc)}
      <section class="section ots-support-strip" ${initialThankYousHtml ? "" : "hidden"}>
        <h3>Community thanks</h3>
        <div data-public-thank-yous>${initialThankYousHtml}</div>
      </section>
    `;
  }

  function supportPageHtml(options = {}) {
    const esc = options.escapeHtml || escapeHtml;
    const identity = options.identity || {};
    const adoption = options.adoption ? {
      siteSlug: options.adoption.siteSlug || "",
      siteTitle: options.adoption.siteTitle || "this place",
      amount: Number(options.adoption.amount || 25)
    } : null;
    const printPurchase = options.printPurchase || null;
    const title = adoption ? adoptionTitle : (printPurchase ? "Purchase a Print" : "Support Project");
    return {
      headHtml: `<p class="article-kicker">On This Site</p><h2>${title}</h2>${adoption ? `<p class="article-meta">Monthly stewardship support for ${esc(adoption.siteTitle)}.</p>` : ""}${printPurchase ? `<p class="article-meta">Secure print purchase supporting On This Site.</p>` : ""}`,
      bodyHtml: supportFormHtml({
        settings: options.settings || {},
        platform: options.platform || "desktop",
        adoption,
        printPurchase,
        prefill: {
          name: identity.name && identity.name !== "Contributor" ? identity.name : "",
          email: identity.email || "",
          publicDisplayName: identity.name && identity.name !== "Contributor" ? identity.name : "",
          frequency: adoption ? "monthly" : "once",
          amount: adoption ? 25 : (printPurchase?.amount || undefined),
          connection: printPurchase ? `Print purchase: ${printPurchase.title} — ${printPurchase.sizeLabel}, ${printPurchase.materialLabel}` : undefined,
          artworkTitle: printPurchase?.title || undefined,
          note: printPurchase?.customization ? `Print customization: ${printPurchase.customization}` : undefined
        },
        escapeHtml: esc
      })
    };
  }

  async function renderPublicThankYous(root = document, options = {}) {
    const container = root.querySelector?.("[data-public-thank-yous]");
    if (!container) return [];
    let records = window.NLI_PUBLIC_SUPPORTERS || [];
    let requireApproved = true;
    const publicUrl = config().publicThankYousUrl;
    if (!records.length && publicUrl && typeof fetch === "function") {
      try {
        const response = await fetch(publicUrl, { cache: "no-store" });
        if (response.ok) {
          const data = await response.json();
          records = Array.isArray(data) ? data : (data.thankYous || data.records || []);
          requireApproved = false;
        }
      } catch {
        records = [];
      }
    }
    const sanitized = records.map(record => sanitizePublicThankYou(record, { requireApproved })).filter(Boolean);
    container.innerHTML = publicThankYousHtml(sanitized, { ...options, requireApproved: false });
    const section = container.closest?.(".ots-support-strip");
    if (section) section.hidden = sanitized.length === 0;
    return sanitized;
  }

  async function completeEmbeddedCheckout(form, options = {}) {
    if (!form) return false;
    const checkout = form.__supportEmbeddedCheckout;
    form.__supportEmbeddedCheckout = null;
    if (checkout?.destroy) {
      try {
        await checkout.destroy();
      } catch (error) {
        console.warn("Could not close embedded checkout after payment.", error);
      }
    }
    const container = form.querySelector("[data-support-embedded-checkout]");
    if (container) {
      container.hidden = true;
      container.innerHTML = "";
    }
    form.querySelectorAll(".support-frequency, .support-amount-grid, .field, .support-check, .actions").forEach(element => {
      element.hidden = true;
    });
    const completion = form.querySelector("[data-support-complete]");
    if (completion) completion.hidden = false;
    const status = form.querySelector("[data-support-status]");
    if (status) {
      status.hidden = false;
      status.textContent = "Payment approved. Thank you for supporting On This Site.";
      status.className = "form-status success";
    }
    if (options.updateUrl !== false) {
      try {
        const url = new URL(window.location.href);
        url.searchParams.set("page", "support");
        url.searchParams.set("support", "success");
        window.history?.replaceState?.(window.history.state, "", url.toString());
      } catch {
        // The in-panel thank-you state is enough if the URL cannot be updated.
      }
    }
    return true;
  }

  async function startCheckout(form, options = {}) {
    if (hasNativePlayBilling() && form?.dataset?.supportPlatform === "mobile") {
      return await startPlayCheckout(form, options);
    }
    const intent = intentFromForm(form, options.pageUrl || window.location.href);
    if (window.NLI_MODERATION_UTILS?.checkPublicText) {
      if (intent.publicThankYou) {
        const publicName = intent.publicDisplayName || intent.name;
        const nameCheck = window.NLI_MODERATION_UTILS.checkPublicText(publicName, "Public display name");
        if (!nameCheck.ok) throw new Error(nameCheck.message);
      }
      if (intent.publicCaption) {
        const captionCheck = window.NLI_MODERATION_UTILS.checkPublicText(intent.publicCaption, "Public message");
        if (!captionCheck.ok) throw new Error(captionCheck.message);
      }
    }
    const supportConfig = config();
    if (supportConfig.checkoutEndpoint) {
      const createSession = async embedded => {
        const controller = typeof AbortController === "function" ? new AbortController() : null;
        const timer = controller ? setTimeout(() => controller.abort(), CHECKOUT_STEP_TIMEOUT_MS) : null;
        let response;
        try {
          response = await fetch(supportConfig.checkoutEndpoint, {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ ...intent, embedded }),
            signal: controller?.signal
          });
        } catch (error) {
          const unreachable = new Error(error?.name === "AbortError"
            ? "Secure checkout is taking too long to answer. Please try again."
            : "Secure checkout couldn't be reached. Check your connection and try again.");
          unreachable.unreachable = true; // retrying the redirect checkout won't help
          throw unreachable;
        } finally {
          if (timer) clearTimeout(timer);
        }
        const data = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(data.message || "Payment checkout could not start.");
        return data;
      };
      if (options.embedded !== false && hasEmbeddedCheckoutConfig(supportConfig)) {
        try {
          const data = await createSession(true);
          if (!data.clientSecret) throw new Error("Embedded checkout is not available for this session.");
          const Stripe = await withTimeout(loadStripeJs(supportConfig), "Stripe took too long to load.");
          const stripe = Stripe(supportConfig.publishableKey);
          if (!stripe?.initEmbeddedCheckout) throw new Error("Embedded checkout is not available in this browser.");
          const container = form.querySelector("[data-support-embedded-checkout]");
          if (!container) throw new Error("Embedded checkout container is missing.");
          if (form.__supportEmbeddedCheckout?.destroy) {
            await form.__supportEmbeddedCheckout.destroy();
          }
          container.hidden = false;
          container.innerHTML = "";
          let checkout;
          const handleComplete = async () => {
            await completeEmbeddedCheckout(form, options);
            if (typeof options.onComplete === "function") options.onComplete(form);
          };
          checkout = await withTimeout(stripe.initEmbeddedCheckout({
            clientSecret: data.clientSecret,
            onComplete: handleComplete
          }), "The secure payment form took too long to load.");
          checkout.mount(container);
          form.__supportEmbeddedCheckout = checkout;
          return { embedded: true, clientSecret: data.clientSecret };
        } catch (error) {
          if (error?.unreachable) throw error;
          if (options.redirectFallback === false) {
            throw new Error("The secure payment form could not load here. Please try again.");
          }
          console.warn("Embedded checkout unavailable; falling back to redirect checkout.", error);
        }
      }
      if (options.redirectFallback === false) {
        throw new Error("The secure payment form could not load here. Please try again.");
      }
      const data = await createSession(false);
      const checkoutUrl = safeStripeCheckoutUrl(data.url);
      if (!checkoutUrl) throw new Error(data.message || "Payment checkout returned an unsafe destination.");
      return { url: checkoutUrl };
    }
    throw new Error("Secure checkout is not connected yet.");
  }

  window.NLI_SUPPORT_UTILS = {
    adoptionTitle,
    adoptionRecognition,
    config,
    amountOptions,
    intentFromForm,
    sanitizePublicThankYou,
    sanitizeMonthlyGoal,
    fetchMonthlySupportGoal,
    publicThankYousHtml,
    supportReturnNotice,
    supportReturnNoticeHtml,
    hasEmbeddedCheckoutConfig,
    supportCompletionHtml,
    renderPublicThankYous,
    completeEmbeddedCheckout,
    fetchAdminSupportActivity,
    supportAdminActivityHtml,
    supportFormHtml,
    supportPageHtml,
    hasNativePlayBilling,
    setSupportStatus,
    preparePlayBillingForm,
    startPlayCheckout,
    startCheckout
  };
})();
