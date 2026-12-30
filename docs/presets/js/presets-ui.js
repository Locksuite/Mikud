/* =========================================================================
   Mikud Preset Studio UI — Bilingual (HE RTL / EN LTR), Material You
   Works 100% locally in the browser; zero backend calls.
   ========================================================================= */
(function () {
  "use strict";

  var Cat = window.MikudCatalog;
  var Codec = window.MikudPresetCodec;
  if (!Cat || !Codec) return;

  var I18N = {
    he: {
      brandSub: "סטודיו פרופילים",
      navHome: "בית",
      navPresets: "סטודיו פרופילים",
      navInstaller: "מתקין WebADB",
      heroTitle: "בניית פרופיל אישי (.mikud)",
      heroSub: "בחרו בסיס, התאימו הגבלות ואפליקציות (כולל קטלוג ארגנטינה), הגדירו PIN מוצפן והורידו קובץ מוכן — או התקינו ישירות לטלפון.",
      importBtn: "ייבוא קובץ .mikud",
      jumpPreviewBtn: "תצוגה מקדימה והורדה",
      summaryTitle: "סיכום חי",
      summarySigned: "חתום מקומית",
      installOnPhoneCta: "התקן בטלפון (WebADB) ←",
      downloadBtn: "הורד קובץ .mikud",
      resetBaseBtn: "איפוס לפרופיל הבסיס",
      privacyNote: "100% בדפדפן: הקובץ וה-PIN נשארים במחשב שלכם ואינם נשלחים לשום שרת.",
      footerCopy: "Mikud — קוד פתוח, אופליין וללא שרתים.",
      step1: "פרופיל ושם",
      step2: "הגבלות וסינון",
      step3: "חנות ואפליקציות",
      step4: "PIN ופרטיות",
      step5: "תצוגה וייצוא",
      presetNameLabel: "שם הקובץ / הפרופיל",
      presetNamePlaceholder: "למשל: כשר ארגנטינה — דוד",
      quickTemplates: "תבניות התחלה מהירות",
      tplKosherWazeTitle: "כשר + Waze ו-Uber",
      tplKosherWazeSub: "חנות כשרה נעולה עם ניווט והסעות ללא דפדפן פנימי.",
      tplKosherArTitle: "כשר + בנקים וכשרות ארגנטינה",
      tplKosherArSub: "כולל Ajdut Kosher, Iahadut HaTorah, Mercado Pago, Ualá, DiDi ועוד.",
      trackLocked: "חנות Mikud נעולה",
      trackOpen: "התקנה פתוחה (APK)",
      recommended: "מומלץ",
      modified: "שונה",
      next: "הבא",
      back: "חזרה",
      searchPolicies: "חיפוש הגבלה או סינון...",
      grpAntitamper: "הגנה מפני עקיפה (Anti-Tamper)",
      grpInstalls: "התקנות ושליטה באפליקציות",
      grpFilters: "סינון דפדפנים ותוכן",
      grpAppblocks: "חסימות ממוקדות בתוך אפליקציות",
      grpSystem: "מערכת, נגישות ומצלמה",
      grpAdvanced: "הגבלות Android מתקדמות",
      grpHagezi: "רשימות חסימה DNS (HaGeZi)",
      grpWatermark: "חותמת מים («מוגן»)",
      iabModeLabel: "מצב חסימת דפדפן פנימי (WebView)",
      iabStandard: "רגיל (מומלץ ל-Waze ובנקים)",
      iabStrict: "מחמיר (מומלץ למסלול אופליין)",
      hageziMaster: "הפעל עדכון אוטומטי של רשימות HaGeZi",
      wmEnable: "הצג חותמת מים צפה במכשיר",
      wmStyle: "סגנון",
      wmPosition: "מיקום",
      wmOpacity: "שקיפות",
      wmSize: "גודל",
      storeModeLabel: "מצב חנות Mikud",
      allCats: "הכל",
      searchApps: "חיפוש אפליקציה לפי שם או חבילה...",
      catalogOnlyBadge: "קטלוג",
      noWebBtn: "ללא web",
      fullWebBtn: "רגיל",
      addCustomTitle: "הוספת אפליקציה חיצונית או קישור Google Play",
      addCustomPkg: "שם חבילה או קישור Google Play",
      addCustomLabel: "שם תצוגה (אופציונלי)",
      addCustomBtn: "הוסף לרשימה",
      customAppsTitle: "אפליקציות מותאמות שהוספתם",
      remove: "הסר",
      homeIconsTitle: "אייקונים במסך הבית",
      storeIconLabel: "הצג אייקון «חנות Mikud»",
      verifyIconLabel: "הצג אייקון «אימות Google»",
      allowlistTitle: "רשימת אפליקציות עם אינטרנט (מסלול פתוח)",
      allowlistSub: "במסלול זה רק האפליקציות שמופיעות כאן יקבלו גישה לאינטרנט.",
      installPinLabel: "דרוש PIN להתקנת קבצי APK אופליין",
      installPinSub: "כשזה פעיל, כל התקנת APK מחוץ לחנות תבקש קוד מנהל.",
      pinTitle: "קוד PIN למנהל (אופציונלי)",
      pinSub: "אם תגדירו PIN כאן, הוא יוצפן במחשב שלכם באמצעות PBKDF2-HMAC-SHA256 (120,000 סיבובים) ולא יישמר כטקסט גלוי בקובץ.",
      pinInput: "קוד PIN חדש (4–16 ספרות)",
      pinConfirm: "אימות קוד PIN",
      pinApplyBtn: "הצפן ושמור PIN בפריסט",
      pinClearBtn: "הסר PIN מהפריסט",
      pinOkBadge: "PIN מוצפן כלול (PBKDF2)",
      pinNoneBadge: "ללא PIN (הטלפון יבקש בהפעלה ראשונה)",
      pinErrLength: "הזינו 4 עד 16 ספרות בלבד.",
      pinErrWeak: "PIN חלש מדי (הימנעו מרצפים כמו 1234 או ספרות זהות כמו 1111).",
      pinErrMismatch: "הקודים אינם תואמים.",
      stealthLabel: "מצב הסתרה (Stealth Mode)",
      stealthSub: "מסתיר את האייקון של Mikud ממסך הבית לאחר ההגדרה (הגישה דרך חייגן או קיצור).",
      previewTitle: "תצוגה מקדימה, השוואה וייצוא",
      previewSub: "בדקו את ההגדרות לפני ההורדה או ההתקנה הישירה דרך WebADB.",
      kpiProfile: "פרופיל בסיס",
      kpiRestrictions: "הגבלות פעילות",
      kpiStoreApps: "אפליקציות בחנות",
      kpiPin: "קוד מנהל",
      yes: "כלול",
      no: "לא כלול",
      diffTitle: "שינויים מול פרופיל הבסיס",
      diffNone: "ללא שינויים — זהה לפרופיל הבסיס.",
      jsonInspector: "הצג קובץ JSON חתום (.mikud)",
      copyJson: "העתק JSON",
      copied: "הועתק ללוח!",
      hmacValid: "חתימת HMAC-SHA256 תקינה",
      importOk: "הפריסט יובא בהצלחה!",
      importFail: "הקובץ אינו תקין או שחתימת ה-HMAC שגויה.",
      resetDone: "הפרופיל אופס לברירת המחדל.",
      sumProfile: "בסיס",
      sumTrack: "מסלול",
      sumStore: "חנות",
      sumNet: "רשת",
      sumRestrictions: "הגבלות פעילות",
      sumModified: "שינויים מהבסיס",
      sumPin: "PIN מנהל",
      phoneProtected: "מוגן על ידי Mikud",
      phoneApps: "אפליקציות מאושרות",
      phoneBlocked: "דפדפנים ו-Play חסומים",
      netNone: "ללא אינטרנט",
      netAllow: "רשימה לבנה בלבד",
      netDns: "סינון DNS"
    },
    en: {
      brandSub: "Preset Studio",
      navHome: "Home",
      navPresets: "Preset Studio",
      navInstaller: "WebADB Installer",
      heroTitle: "Build a Custom Profile (.mikud)",
      heroSub: "Pick a base profile, tailor restrictions & Store apps (incl. Argentina), optionally embed a PBKDF2-hashed admin PIN, and download or install directly to your phone.",
      importBtn: "Import .mikud File",
      jumpPreviewBtn: "Preview & Download",
      summaryTitle: "Live Summary",
      summarySigned: "Locally Signed",
      installOnPhoneCta: "Install on Phone (WebADB) →",
      downloadBtn: "Download .mikud",
      resetBaseBtn: "Reset to Base Profile",
      privacyNote: "100% client-side: your preset and PIN never leave your computer.",
      footerCopy: "Mikud — open-source, offline-first, zero servers.",
      step1: "Profile & Name",
      step2: "Restrictions & Filters",
      step3: "Store & Apps",
      step4: "PIN & Privacy",
      step5: "Preview & Export",
      presetNameLabel: "Preset / File Name",
      presetNamePlaceholder: "e.g. Kosher Argentina — David",
      quickTemplates: "Quick Start Templates",
      tplKosherWazeTitle: "Kosher + Waze & Uber",
      tplKosherWazeSub: "Locked kosher store with navigation & ride-hailing (no embedded web).",
      tplKosherArTitle: "Kosher + Argentina Apps",
      tplKosherArSub: "Adds Ajdut Kosher, Iahadut HaTorah, Mercado Pago, Ualá, DiDi & more.",
      trackLocked: "Locked Mikud Store",
      trackOpen: "Open Installs (APK)",
      recommended: "Recommended",
      modified: "Modified",
      next: "Next",
      back: "Back",
      searchPolicies: "Search restrictions or filters...",
      grpAntitamper: "Anti-Tamper Core Security",
      grpInstalls: "Installs & App Controls",
      grpFilters: "Browsers & Content Filtering",
      grpAppblocks: "Per-App Content Blocks",
      grpSystem: "System, Accessibility & Camera",
      grpAdvanced: "Advanced Android Restrictions",
      grpHagezi: "HaGeZi DNS Blocklists",
      grpWatermark: "Watermark Badge",
      iabModeLabel: "Embedded Browser (WebView) Mode",
      iabStandard: "Standard (recommended for Waze & banking)",
      iabStrict: "Strict (recommended for offline track)",
      hageziMaster: "Enable automatic HaGeZi list updates",
      wmEnable: "Show floating protection watermark",
      wmStyle: "Style",
      wmPosition: "Position",
      wmOpacity: "Opacity",
      wmSize: "Size",
      storeModeLabel: "Mikud Store Mode",
      allCats: "All",
      searchApps: "Search apps by name or package...",
      catalogOnlyBadge: "Catalog",
      noWebBtn: "No WebView",
      fullWebBtn: "Standard",
      addCustomTitle: "Add Custom App or Google Play Link",
      addCustomPkg: "Package ID or Google Play URL",
      addCustomLabel: "Display label (optional)",
      addCustomBtn: "Add App",
      customAppsTitle: "Custom Apps Added",
      remove: "Remove",
      homeIconsTitle: "Home Screen Icons",
      storeIconLabel: "Show Mikud Store icon",
      verifyIconLabel: "Show Google Verify icon",
      allowlistTitle: "Internet Allowlist (Open Installs Track)",
      allowlistSub: "Only the apps listed here can access the internet on this track.",
      installPinLabel: "Require PIN for offline APK installs",
      installPinSub: "When enabled, sideloading APKs asks for the admin PIN.",
      pinTitle: "Admin PIN (Optional)",
      pinSub: "If set, your PIN is hashed locally using PBKDF2-HMAC-SHA256 (120,000 iterations) and is never stored in plain text.",
      pinInput: "New Admin PIN (4–16 digits)",
      pinConfirm: "Confirm PIN",
      pinApplyBtn: "Hash & Include PIN",
      pinClearBtn: "Remove PIN",
      pinOkBadge: "Hashed PIN Included (PBKDF2)",
      pinNoneBadge: "No PIN (phone prompts on first launch)",
      pinErrLength: "Enter 4 to 16 digits only.",
      pinErrWeak: "PIN is too weak (avoid sequences like 1234 or repeated digits like 1111).",
      pinErrMismatch: "PINs do not match.",
      stealthLabel: "Stealth Mode",
      stealthSub: "Hides the Mikud icon from the launcher after setup (still accessible via dialer/shortcut).",
      previewTitle: "Preview, Diff & Export",
      previewSub: "Review your configuration before downloading or launching WebADB Installer.",
      kpiProfile: "Base Profile",
      kpiRestrictions: "Active Restrictions",
      kpiStoreApps: "Store Apps",
      kpiPin: "Admin PIN",
      yes: "Included",
      no: "Not set",
      diffTitle: "Changes vs Base Profile",
      diffNone: "No changes — matches base profile defaults.",
      jsonInspector: "View Signed .mikud JSON",
      copyJson: "Copy JSON",
      copied: "Copied!",
      hmacValid: "HMAC-SHA256 Signature Valid",
      importOk: "Preset imported successfully!",
      importFail: "Invalid preset file or HMAC signature mismatch.",
      resetDone: "Reset to base profile defaults.",
      sumProfile: "Base",
      sumTrack: "Track",
      sumStore: "Store",
      sumNet: "Network",
      sumRestrictions: "Restrictions",
      sumModified: "Changes",
      sumPin: "Admin PIN",
      phoneProtected: "Protected by Mikud",
      phoneApps: "Allowed apps",
      phoneBlocked: "Browsers & Play blocked",
      netNone: "No Internet",
      netAllow: "Allowlist Only",
      netDns: "DNS Filter"
    }
  };

  var lang = document.documentElement.getAttribute("data-lang") === "en" ? "en" : "he";
  var currentStep = 0; // 0..4
  var state = Codec.createDefaultState("kosher_estricto");
  var baseSnapshot = Codec.createDefaultState("kosher_estricto");
  var policyQuery = "";
  var appQuery = "";
  var appCategory = "ALL";
  var openGroups = { antitamper: true, installs: true, filters: true, appblocks: false, system: false, advanced: false, hagezi: false, watermark: false };
  var pinDraft = "";
  var pinConfirm = "";
  var pinError = "";
  var pinBusy = false;
  var jsonOpen = false;
  var toastTimer = null;

  function t(key) {
    return (I18N[lang] && I18N[lang][key]) || I18N.en[key] || key;
  }

  function lbl(obj) {
    return lang === "he" ? obj.labelHe : obj.labelEn;
  }

  function desc(obj) {
    return lang === "he" ? (obj.descHe || obj.summaryHe || "") : (obj.descEn || obj.summaryEn || "");
  }

  function esc(str) {
    return String(str == null ? "" : str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function toast(msg) {
    var el = document.getElementById("ps-toast");
    if (!el) return;
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { el.classList.add("hidden"); }, 2600);
  }

  function updateThemeIcons() {
    var dark = document.documentElement.getAttribute("data-theme") === "dark";
    var moon = document.getElementById("icon-moon");
    var sun = document.getElementById("icon-sun");
    if (moon) moon.classList.toggle("hidden", dark);
    if (sun) sun.classList.toggle("hidden", !dark);
  }

  function applyStaticI18n() {
    document.documentElement.setAttribute("data-lang", lang);
    document.documentElement.setAttribute("lang", lang);
    document.documentElement.setAttribute("dir", lang === "he" ? "rtl" : "ltr");
    var btnLang = document.getElementById("btn-lang");
    if (btnLang) btnLang.textContent = lang === "he" ? "EN" : "עברית";
    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      el.textContent = t(el.getAttribute("data-i18n"));
    });
    updateThemeIcons();
  }

  function activeProfile() {
    return Cat.PROFILE_BY_ID[state.baseProfileId] || Cat.PROFILE_BY_ID.kosher_estricto;
  }

  function isTrackOpen() {
    return activeProfile().track === "OPEN_INSTALLS";
  }

  function computeEnabledStoreList() {
    var mode = state.storeMode || "cerrada";
    if (mode === "cerrada") return [];
    var out = [];
    Cat.CATALOG.forEach(function (item) {
      if (state.storeApps[item.packageName]) {
        out.push({ packageName: item.packageName, label: item.label, access: state.appAccess[item.packageName] || item.access || "full" });
      }
    });
    state.customApps.forEach(function (c) { out.push(c); });
    return out;
  }

  function computeDiff() {
    var diffs = [];
    Cat.RESTRICTION_ITEMS.forEach(function (r) {
      if (Boolean(state.restrictions[r.key]) !== Boolean(baseSnapshot.restrictions[r.key])) {
        diffs.push(lbl(r) + ": " + (state.restrictions[r.key] ? "ON" : "OFF"));
      }
    });
    Cat.SWITCH_ITEMS.forEach(function (s) {
      if (Boolean(state.switches[s.key]) !== Boolean(baseSnapshot.switches[s.key])) {
        diffs.push(lbl(s) + ": " + (state.switches[s.key] ? "ON" : "OFF"));
      }
    });
    if (state.iabFinderMode !== baseSnapshot.iabFinderMode) {
      diffs.push("WebView mode: " + state.iabFinderMode);
    }
    if (state.storeMode !== baseSnapshot.storeMode) {
      diffs.push(t("storeModeLabel") + ": " + state.storeMode);
    }
    if (state.watermarkEnabled) diffs.push(t("grpWatermark") + ": ON (" + state.watermarkStyle + ")");
    if (state.hageziAutoUpdate) diffs.push(t("grpHagezi") + ": ON");
    if (state.stealthModeEnabled) diffs.push(t("stealthLabel") + ": ON");
    if (state.adminPin) diffs.push(t("kpiPin") + ": PBKDF2");
    if (isTrackOpen() && state.offlineInstallRequiresPin !== baseSnapshot.offlineInstallRequiresPin) {
      diffs.push(t("installPinLabel") + ": " + (state.offlineInstallRequiresPin ? "ON" : "OFF"));
    }
    var added = [];
    var removed = [];
    Cat.CATALOG.forEach(function (item) {
      var now = Boolean(state.storeApps[item.packageName]);
      var base = Boolean(baseSnapshot.storeApps[item.packageName]);
      if (now && !base) added.push(item.label);
      if (!now && base) removed.push(item.label);
    });
    state.customApps.forEach(function (c) { added.push(c.label + " (custom)"); });
    if (added.length) diffs.push("+ " + added.slice(0, 8).join(", ") + (added.length > 8 ? " +" + (added.length - 8) : ""));
    if (removed.length) diffs.push("− " + removed.slice(0, 8).join(", ") + (removed.length > 8 ? " +" + (removed.length - 8) : ""));
    return diffs;
  }

  function activeRestrictionCount() {
    return Object.keys(state.restrictions).filter(function (k) { return state.restrictions[k] === true; }).length;
  }

  function netLabel() {
    if (state.networkMode === "ninguna") return t("netNone");
    if (state.networkMode === "lista") return t("netAllow");
    return t("netDns");
  }

  function renderStepper() {
    var el = document.getElementById("ps-stepper");
    if (!el) return;
    var steps = [t("step1"), t("step2"), t("step3"), t("step4"), t("step5")];
    el.innerHTML = steps.map(function (name, idx) {
      var cls = "ps-step-btn" + (idx === currentStep ? " active" : (idx < currentStep ? " done" : ""));
      return '<button type="button" class="' + cls + '" data-step="' + idx + '">' +
        '<span class="ps-step-num">' + (idx < currentStep ? "✓" : (idx + 1)) + '</span>' +
        '<span>' + esc(name) + '</span></button>';
    }).join("");
    el.querySelectorAll("[data-step]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        currentStep = Number(btn.getAttribute("data-step"));
        render();
      });
    });
  }

  function renderSummary() {
    var el = document.getElementById("ps-summary-list");
    if (!el) return;
    var prof = activeProfile();
    var storeList = computeEnabledStoreList();
    var diffCount = computeDiff().length;
    var storeModeObj = Cat.STORE_MODES.find(function (m) { return m.id === state.storeMode; });
    var rows = [
      [t("sumProfile"), lbl(prof)],
      [t("sumTrack"), prof.track === "OPEN_INSTALLS" ? t("trackOpen") : t("trackLocked")],
      [t("sumNet"), netLabel()],
      [t("sumStore"), (storeModeObj ? lbl(storeModeObj) : state.storeMode) + (state.storeMode !== "cerrada" ? " (" + storeList.length + ")" : "")],
      [t("sumRestrictions"), String(activeRestrictionCount())],
      [t("sumModified"), String(diffCount)],
      [t("sumPin"), state.adminPin ? "✓ PBKDF2" : "—"]
    ];
    el.innerHTML = rows.map(function (r) {
      return '<div class="ps-summary-row"><span>' + esc(r[0]) + '</span><strong>' + esc(r[1]) + '</strong></div>';
    }).join("");
  }

  function switchRowHtml(opts) {
    var modBadge = opts.modified ? '<span class="mk-pill mk-pill-warn">' + esc(t("modified")) + '</span>' : "";
    return '<div class="ps-switch-row">' +
      '<div class="ps-switch-meta">' +
      '<div class="ps-switch-title"><span>' + esc(opts.label) + '</span>' + modBadge + '</div>' +
      (opts.desc ? '<div class="ps-switch-desc">' + esc(opts.desc) + '</div>' : '') +
      '</div>' +
      '<label class="mk-switch"><input type="checkbox" ' + opts.attr + (opts.checked ? " checked" : "") + ' /><span class="mk-switch-track"></span></label>' +
      '</div>';
  }

  function renderStepNav(isFirst, isLast) {
    return '<div class="ps-step-nav">' +
      (isFirst ? '<span></span>' : '<button type="button" class="mk-btn mk-btn-outline" id="btn-prev">' + esc(t("back")) + '</button>') +
      (isLast
        ? '<button type="button" class="mk-btn mk-btn-primary" id="btn-nav-install">' + esc(t("installOnPhoneCta")) + '</button>'
        : '<button type="button" class="mk-btn mk-btn-primary" id="btn-next">' + esc(t("next")) + '</button>') +
      '</div>';
  }

  function renderStep1() {
    var prof = activeProfile();
    var track = prof.track;
    var filteredProfiles = Cat.PROFILES.filter(function (p) { return p.track === track; });

    var html = '<div class="ps-step-head"><h2>' + esc(t("step1")) + '</h2><p>' + esc(t("heroSub")) + '</p></div>';
    html += '<div><label class="ps-field-label" for="ps-name">' + esc(t("presetNameLabel")) + '</label>' +
      '<input class="mk-input" id="ps-name" type="text" maxlength="80" value="' + esc(state.presetName) + '" placeholder="' + esc(t("presetNamePlaceholder")) + '" /></div>';

    html += '<div><div class="ps-field-label">' + esc(t("quickTemplates")) + '</div><div class="ps-templates">' +
      '<button type="button" class="ps-template-card" data-tpl="kosher_waze"><strong>' + esc(t("tplKosherWazeTitle")) + '</strong><span>' + esc(t("tplKosherWazeSub")) + '</span></button>' +
      '<button type="button" class="ps-template-card" data-tpl="kosher_ar"><strong>' + esc(t("tplKosherArTitle")) + '</strong><span>' + esc(t("tplKosherArSub")) + '</span></button>' +
      '</div></div>';

    html += '<div class="mk-segmented">' +
      '<button type="button" data-track="LOCKED_STORE" class="' + (track === "LOCKED_STORE" ? "active" : "") + '">' + esc(t("trackLocked")) + '</button>' +
      '<button type="button" data-track="OPEN_INSTALLS" class="' + (track === "OPEN_INSTALLS" ? "active" : "") + '">' + esc(t("trackOpen")) + '</button>' +
      '</div>';

    html += '<div class="ps-profile-grid">' + filteredProfiles.map(function (p) {
      var sel = p.id === state.baseProfileId;
      var count = Cat.defaultStoreAppsForMode(p.storeMode).length;
      return '<button type="button" class="ps-profile-card' + (sel ? " selected" : "") + '" data-profile="' + esc(p.id) + '">' +
        '<div class="ps-profile-card-top"><h3>' + esc(lbl(p)) + '</h3>' +
        (p.recommended ? '<span class="mk-pill mk-pill-acc">' + esc(t("recommended")) + '</span>' : '') + '</div>' +
        '<div class="ps-pills-row">' +
        '<span class="mk-pill ' + (p.networkMode === "ninguna" ? "mk-pill-danger" : (p.networkMode === "lista" ? "mk-pill-warn" : "mk-pill-ok")) + '">' + esc(p.networkMode === "ninguna" ? t("netNone") : (p.networkMode === "lista" ? t("netAllow") : t("netDns"))) + '</span>' +
        (count > 0 ? '<span class="mk-pill mk-pill-muted">' + count + ' apps</span>' : '') +
        '</div>' +
        '<p>' + esc(desc(p)) + '</p></button>';
    }).join("") + '</div>';

    return html + renderStepNav(true, false);
  }

  function renderStep2() {
    var q = policyQuery.trim().toLowerCase();
    function matchItem(item) {
      if (!q) return true;
      return (lbl(item) + " " + desc(item) + " " + item.key).toLowerCase().indexOf(q) >= 0;
    }

    function renderGroup(id, title, bodyHtml, countText) {
      var isOpen = Boolean(openGroups[id]) || q.length > 0;
      return '<div class="ps-group">' +
        '<button type="button" class="ps-group-header" data-grp="' + id + '">' +
        '<strong>' + esc(title) + '</strong>' +
        '<span class="mk-pill mk-pill-muted">' + esc(countText) + ' ' + (isOpen ? "▲" : "▼") + '</span></button>' +
        (isOpen ? '<div class="ps-group-body">' + bodyHtml + '</div>' : '') +
        '</div>';
    }

    var html = '<div class="ps-step-head"><h2>' + esc(t("step2")) + '</h2><p>' + esc(t("searchPolicies")) + '</p></div>';
    html += '<div class="mk-search">' +
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>' +
      '<input class="mk-input" id="ps-policy-search" type="search" value="' + esc(policyQuery) + '" placeholder="' + esc(t("searchPolicies")) + '" /></div>';

    // Restriction groups
    [["antitamper", t("grpAntitamper")], ["installs", t("grpInstalls")], ["advanced", t("grpAdvanced")]].forEach(function (g) {
      var items = Cat.RESTRICTION_ITEMS.filter(function (r) { return r.group === g[0] && matchItem(r); });
      if (!items.length) return;
      var active = items.filter(function (r) { return state.restrictions[r.key]; }).length;
      var body = items.map(function (r) {
        return switchRowHtml({
          label: lbl(r),
          desc: desc(r),
          checked: Boolean(state.restrictions[r.key]),
          modified: Boolean(state.restrictions[r.key]) !== Boolean(baseSnapshot.restrictions[r.key]),
          attr: 'data-restr="' + esc(r.key) + '"'
        });
      }).join("");
      html += renderGroup(g[0], g[1], body, active + "/" + items.length);
    });

    // Switch groups
    [["filters", t("grpFilters")], ["appblocks", t("grpAppblocks")], ["system", t("grpSystem")]].forEach(function (g) {
      var items = Cat.SWITCH_ITEMS.filter(function (s) { return s.group === g[0] && matchItem(s); });
      if (!items.length) return;
      var active = items.filter(function (s) { return state.switches[s.key]; }).length;
      var extra = "";
      if (g[0] === "filters") {
        extra = '<div class="ps-switch-row"><div class="ps-switch-meta"><div class="ps-switch-title">' + esc(t("iabModeLabel")) + '</div></div>' +
          '<select class="mk-select" id="ps-iab-mode" style="width:auto;min-width:190px;">' +
          '<option value="standard"' + (state.iabFinderMode === "standard" ? " selected" : "") + '>' + esc(t("iabStandard")) + '</option>' +
          '<option value="strict"' + (state.iabFinderMode === "strict" ? " selected" : "") + '>' + esc(t("iabStrict")) + '</option>' +
          '</select></div>';
      }
      var body = extra + items.map(function (s) {
        return switchRowHtml({
          label: lbl(s),
          desc: desc(s),
          checked: Boolean(state.switches[s.key]),
          modified: Boolean(state.switches[s.key]) !== Boolean(baseSnapshot.switches[s.key]),
          attr: 'data-sw="' + esc(s.key) + '"'
        });
      }).join("");
      html += renderGroup(g[0], g[1], body, active + "/" + items.length);
    });

    // HaGeZi
    var hgActive = Cat.HAGEZI_CATEGORIES.filter(function (c) { return state.hageziCategories[c.id]; }).length;
    var hgBody = switchRowHtml({
      label: t("hageziMaster"),
      desc: "",
      checked: state.hageziAutoUpdate,
      modified: false,
      attr: 'data-meta="hageziAutoUpdate"'
    }) + Cat.HAGEZI_CATEGORIES.map(function (c) {
      return switchRowHtml({
        label: lbl(c),
        desc: desc(c),
        checked: Boolean(state.hageziCategories[c.id]),
        modified: false,
        attr: 'data-hg="' + esc(c.id) + '"'
      });
    }).join("");
    html += renderGroup("hagezi", t("grpHagezi"), hgBody, hgActive + "/" + Cat.HAGEZI_CATEGORIES.length);

    // Watermark
    var posStyle = "";
    if (state.watermarkPosition.indexOf("TOP") === 0) posStyle += "top:12px;"; else posStyle += "bottom:12px;";
    if (state.watermarkPosition.indexOf("START") >= 0) posStyle += "inset-inline-start:12px;"; else posStyle += "inset-inline-end:12px;";
    var wmBody = switchRowHtml({
      label: t("wmEnable"),
      desc: "",
      checked: state.watermarkEnabled,
      modified: false,
      attr: 'data-meta="watermarkEnabled"'
    }) + '<div class="ps-wm-grid">' +
      '<div><label class="ps-field-label">' + esc(t("wmStyle")) + '</label><select class="mk-select" id="ps-wm-style">' +
      Cat.WATERMARK_STYLES.map(function (w) { return '<option value="' + w.id + '"' + (state.watermarkStyle === w.id ? " selected" : "") + '>' + esc(lbl(w)) + '</option>'; }).join("") +
      '</select></div>' +
      '<div><label class="ps-field-label">' + esc(t("wmPosition")) + '</label><select class="mk-select" id="ps-wm-pos">' +
      Cat.WATERMARK_POSITIONS.map(function (w) { return '<option value="' + w.id + '"' + (state.watermarkPosition === w.id ? " selected" : "") + '>' + esc(lbl(w)) + '</option>'; }).join("") +
      '</select></div>' +
      '<div><label class="ps-field-label">' + esc(t("wmSize")) + '</label><select class="mk-select" id="ps-wm-size">' +
      Cat.WATERMARK_SIZES.map(function (w) { return '<option value="' + w.id + '"' + ((state.watermarkSize || "medium") === w.id ? " selected" : "") + '>' + esc(lbl(w)) + '</option>'; }).join("") +
      '</select></div>' +
      '<div><label class="ps-field-label">' + esc(t("wmOpacity")) + ': ' + state.watermarkOpacity + '%</label>' +
      '<input type="range" id="ps-wm-opacity" min="15" max="100" value="' + state.watermarkOpacity + '" style="width:100%;" /></div>' +
      '</div>' +
      (state.watermarkEnabled ? '<div class="ps-wm-box"><div class="ps-wm-badge" style="' + posStyle + 'opacity:' + (state.watermarkOpacity / 100) + ';">' + esc(state.watermarkStyle === "LABEL" ? "מוגן · " + lbl(activeProfile()) : (state.watermarkStyle === "LOGO" ? "Mikud" : "מוגן")) + '</div></div>' : '');
    html += renderGroup("watermark", t("grpWatermark"), wmBody, state.watermarkEnabled ? "ON" : "OFF");

    return html + renderStepNav(false, false);
  }

  function renderStep3() {
    var html = '<div class="ps-step-head"><h2>' + esc(t("step3")) + '</h2></div>';
    var q = appQuery.trim().toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
    var qCompact = q.replace(/[\s\-_./:]+/g, "");

    function matchesApp(item) {
      var hay = (item.label + " " + item.packageName + " " + item.summaryEn + " " + item.summaryHe + " " + item.category)
        .toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
      if (!q) return true;
      return hay.indexOf(q) >= 0 || hay.replace(/[\s\-_./:]+/g, "").indexOf(qCompact) >= 0;
    }

    if (isTrackOpen()) {
      html += '<div class="mk-tonal">' + switchRowHtml({
        label: t("installPinLabel"),
        desc: t("installPinSub"),
        checked: state.offlineInstallRequiresPin,
        modified: state.offlineInstallRequiresPin !== baseSnapshot.offlineInstallRequiresPin,
        attr: 'data-meta="offlineInstallRequiresPin"'
      }) + '</div>';

      html += '<div><strong>' + esc(t("allowlistTitle")) + '</strong><p style="margin:4px 0 12px;color:var(--muted);font-size:0.88rem;">' + esc(t("allowlistSub")) + '</p>';
      html += '<div class="mk-search" style="margin-bottom:10px;"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>' +
        '<input class="mk-input" id="ps-app-search" type="search" value="' + esc(appQuery) + '" placeholder="' + esc(t("searchApps")) + '" /></div>';
      html += '<div class="ps-chips-scroll">' +
        '<button type="button" class="mk-chip' + (appCategory === "ALL" ? " active" : "") + '" data-cat="ALL">' + esc(t("allCats")) + '</button>' +
        Cat.CATEGORIES.map(function (c) {
          return '<button type="button" class="mk-chip' + (appCategory === c.id ? " active" : "") + '" data-cat="' + c.id + '">' + esc(lbl(c)) + '</button>';
        }).join("") + '</div></div>';

      var allowList = state.internetAllowedApps || [];
      var filteredAllow = Cat.CATALOG.filter(function (item) {
        return (appCategory === "ALL" || item.category === appCategory) && matchesApp(item);
      });
      html += '<div class="ps-apps-grid">' + filteredAllow.map(function (item) {
        var on = allowList.indexOf(item.packageName) >= 0;
        return '<div class="ps-app-card' + (on ? " enabled" : "") + '">' +
          '<div class="ps-app-top"><span class="ps-app-avatar">' + esc(item.label.slice(0, 2).toUpperCase()) + '</span>' +
          '<div class="ps-app-info"><strong>' + esc(item.label) + '</strong><small class="ltr">' + esc(item.packageName) + '</small></div>' +
          '<label class="mk-switch"><input type="checkbox" data-allow-pkg="' + esc(item.packageName) + '"' + (on ? " checked" : "") + ' /><span class="mk-switch-track"></span></label></div>' +
          '<div class="ps-app-foot"><span class="mk-pill mk-pill-muted">' + esc(desc(item)) + '</span></div></div>';
      }).join("") + '</div>';
    } else {
      // Track 2: Locked Store
      html += '<div><div class="ps-field-label">' + esc(t("storeModeLabel")) + '</div><div class="ps-chips-scroll">' +
        Cat.STORE_MODES.map(function (m) {
          return '<button type="button" class="mk-chip' + (state.storeMode === m.id ? " active" : "") + '" data-store-mode="' + m.id + '">' + esc(lbl(m)) + '</button>';
        }).join("") + '</div></div>';

      html += '<div class="mk-search"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>' +
        '<input class="mk-input" id="ps-app-search" type="search" value="' + esc(appQuery) + '" placeholder="' + esc(t("searchApps")) + '" /></div>';

      html += '<div class="ps-chips-scroll">' +
        '<button type="button" class="mk-chip' + (appCategory === "ALL" ? " active" : "") + '" data-cat="ALL">' + esc(t("allCats")) + '</button>' +
        Cat.CATEGORIES.map(function (c) {
          return '<button type="button" class="mk-chip' + (appCategory === c.id ? " active" : "") + '" data-cat="' + c.id + '">' + esc(lbl(c)) + '</button>';
        }).join("") + '</div>';

      var filteredApps = Cat.CATALOG.filter(function (item) {
        return (appCategory === "ALL" || item.category === appCategory) && matchesApp(item);
      });

      html += '<div class="ps-apps-grid">' + filteredApps.map(function (item) {
        var on = Boolean(state.storeApps[item.packageName]);
        var noWeb = (state.appAccess[item.packageName] || item.access) === "noweb";
        return '<div class="ps-app-card' + (on ? " enabled" : "") + '">' +
          '<div class="ps-app-top"><span class="ps-app-avatar">' + esc(item.label.slice(0, 2).toUpperCase()) + '</span>' +
          '<div class="ps-app-info"><strong>' + esc(item.label) + '</strong><small class="ltr">' + esc(item.packageName) + '</small></div>' +
          '<label class="mk-switch"><input type="checkbox" data-app-pkg="' + esc(item.packageName) + '"' + (on ? " checked" : "") + (state.storeMode === "cerrada" ? " disabled" : "") + ' /><span class="mk-switch-track"></span></label></div>' +
          '<div class="ps-app-foot">' +
          '<div class="ps-pills-row">' + (item.bundle === "catalog_only" ? '<span class="mk-pill mk-pill-acc">' + esc(t("catalogOnlyBadge")) + '</span>' : (Cat.BUNDLE_LABELS && Cat.BUNDLE_LABELS[item.bundle] ? '<span class="mk-pill mk-pill-muted">' + esc(lbl(Cat.BUNDLE_LABELS[item.bundle])) + '</span>' : '')) + '</div>' +
          '<button type="button" class="ps-mini-toggle' + (noWeb ? " active" : "") + '" data-noweb-pkg="' + esc(item.packageName) + '">' + esc(noWeb ? t("noWebBtn") : t("fullWebBtn")) + '</button>' +
          '</div></div>';
      }).join("") + '</div>';

      // Custom app / Play URL adder
      html += '<div class="mk-tonal"><strong>' + esc(t("addCustomTitle")) + '</strong>' +
        '<div class="ps-add-custom" style="margin-top:10px;">' +
        '<div><label class="ps-field-label" for="ps-custom-pkg">' + esc(t("addCustomPkg")) + '</label>' +
        '<input class="mk-input ltr" id="ps-custom-pkg" type="text" placeholder="com.example.app or Play Store URL" /></div>' +
        '<div><label class="ps-field-label" for="ps-custom-lbl">' + esc(t("addCustomLabel")) + '</label>' +
        '<input class="mk-input" id="ps-custom-lbl" type="text" /></div>' +
        '<button type="button" class="mk-btn mk-btn-tonal" id="btn-add-custom">' + esc(t("addCustomBtn")) + '</button>' +
        '</div>';

      if (state.customApps.length > 0) {
        html += '<div style="margin-top:12px;"><div class="ps-field-label">' + esc(t("customAppsTitle")) + '</div><div class="ps-pills-row">' +
          state.customApps.map(function (c, i) {
            return '<span class="mk-pill mk-pill-acc">' + esc(c.label) + ' <button type="button" data-rm-custom="' + i + '" style="border:0;background:none;cursor:pointer;font-weight:800;padding:0 3px;">×</button></span>';
          }).join("") + '</div></div>';
      }
      html += '</div>';

      // Home screen icons
      html += '<div class="ps-group"><div class="ps-group-body">' +
        switchRowHtml({ label: t("storeIconLabel"), desc: "", checked: state.storeIconVisible, modified: false, attr: 'data-meta="storeIconVisible"' }) +
        switchRowHtml({ label: t("verifyIconLabel"), desc: "", checked: state.googleVerifyIconVisible, modified: false, attr: 'data-meta="googleVerifyIconVisible"' }) +
        '</div></div>';
    }

    return html + renderStepNav(false, false);
  }

  function renderStep4() {
    var html = '<div class="ps-step-head"><h2>' + esc(t("pinTitle")) + '</h2><p>' + esc(t("pinSub")) + '</p></div>';
    html += '<div>' + (state.adminPin
      ? '<span class="mk-pill mk-pill-ok">✓ ' + esc(t("pinOkBadge")) + '</span>'
      : '<span class="mk-pill mk-pill-muted">' + esc(t("pinNoneBadge")) + '</span>') + '</div>';

    html += '<div class="mk-tonal"><div class="ps-pin-grid">' +
      '<div><label class="ps-field-label" for="ps-pin-1">' + esc(t("pinInput")) + '</label>' +
      '<input class="mk-input ltr" id="ps-pin-1" type="password" inputmode="numeric" maxlength="16" value="' + esc(pinDraft) + '" placeholder="••••" /></div>' +
      '<div><label class="ps-field-label" for="ps-pin-2">' + esc(t("pinConfirm")) + '</label>' +
      '<input class="mk-input ltr" id="ps-pin-2" type="password" inputmode="numeric" maxlength="16" value="' + esc(pinConfirm) + '" placeholder="••••" /></div>' +
      '</div>' +
      (pinError ? '<div class="mk-banner mk-banner-danger" style="margin-top:10px;">' + esc(pinError) + '</div>' : '') +
      '<div class="ps-export-actions" style="margin-top:12px;">' +
      '<button type="button" class="mk-btn mk-btn-primary" id="btn-hash-pin"' + (pinBusy ? " disabled" : "") + '>' + (pinBusy ? "Hashing..." : esc(t("pinApplyBtn"))) + '</button>' +
      (state.adminPin ? '<button type="button" class="mk-btn mk-btn-danger" id="btn-clear-pin">' + esc(t("pinClearBtn")) + '</button>' : '') +
      '</div></div>';

    html += '<div class="ps-group"><div class="ps-group-body">' +
      switchRowHtml({
        label: t("stealthLabel"),
        desc: t("stealthSub"),
        checked: state.stealthModeEnabled,
        modified: false,
        attr: 'data-meta="stealthModeEnabled"'
      }) + '</div></div>';

    return html + renderStepNav(false, false);
  }

  function renderStep5() {
    var preset = Codec.buildPresetFromState(state);
    var jsonStr = JSON.stringify(preset, null, 2);
    var check = Codec.verifyPresetObject(preset);
    var storeList = computeEnabledStoreList();
    var diffs = computeDiff();

    var html = '<div class="ps-step-head"><h2>' + esc(t("previewTitle")) + '</h2><p>' + esc(t("previewSub")) + '</p></div>';
    html += '<div class="ps-pills-row">' +
      '<span class="mk-pill ' + (check.valid ? "mk-pill-ok" : "mk-pill-danger") + '">✓ ' + esc(t("hmacValid")) + '</span>' +
      (state.adminPin ? '<span class="mk-pill mk-pill-acc">🔐 PBKDF2 PIN</span>' : '') +
      '</div>';

    html += '<div class="ps-kpis">' +
      '<div class="ps-kpi"><small>' + esc(t("kpiProfile")) + '</small><strong>' + esc(lbl(activeProfile())) + '</strong></div>' +
      '<div class="ps-kpi"><small>' + esc(t("kpiRestrictions")) + '</small><strong>' + activeRestrictionCount() + '</strong></div>' +
      '<div class="ps-kpi"><small>' + esc(t("kpiStoreApps")) + '</small><strong>' + (isTrackOpen() ? (state.internetAllowedApps || []).length : storeList.length) + '</strong></div>' +
      '<div class="ps-kpi"><small>' + esc(t("kpiPin")) + '</small><strong>' + esc(state.adminPin ? t("yes") : t("no")) + '</strong></div>' +
      '</div>';

    html += '<div class="ps-preview-grid">' +
      '<div style="display:flex;flex-direction:column;gap:14px;">' +
      '<div class="mk-tonal"><strong>' + esc(t("diffTitle")) + '</strong>' +
      (diffs.length ? '<ul class="ps-diff-list" style="margin-top:8px;">' + diffs.map(function (d) { return "<li>" + esc(d) + "</li>"; }).join("") + '</ul>' : '<p style="margin:6px 0 0;color:var(--muted);font-size:0.86rem;">' + esc(t("diffNone")) + '</p>') +
      '</div>' +
      '<div class="ps-export-actions">' +
      '<button type="button" class="mk-btn mk-btn-primary mk-btn-lg" id="btn-export-install">' + esc(t("installOnPhoneCta")) + '</button>' +
      '<button type="button" class="mk-btn mk-btn-tonal" id="btn-export-download">' + esc(t("downloadBtn")) + '</button>' +
      '<button type="button" class="mk-btn mk-btn-outline" id="btn-toggle-json">' + esc(t("jsonInspector")) + '</button>' +
      '</div>' +
      (jsonOpen ? '<div><button type="button" class="mk-btn mk-btn-sm mk-btn-ghost" id="btn-copy-json" style="margin-bottom:6px;">' + esc(t("copyJson")) + '</button><pre class="ps-json-box">' + esc(jsonStr) + '</pre></div>' : '') +
      '</div>' +
      // Material You Mini Phone Mockup
      '<div class="ps-phone" aria-hidden="true">' +
      '<div class="ps-phone-top"><strong>' + esc(t("phoneProtected")) + '</strong><span>' + esc(state.presetName) + '</span></div>' +
      '<div class="ps-phone-body">' +
      '<div class="ps-phone-tile"><span>' + esc(netLabel()) + '</span><span class="mk-pill mk-pill-ok">●</span></div>' +
      '<div class="ps-phone-tile"><span>' + esc(t("phoneBlocked")) + '</span><span class="mk-pill mk-pill-acc">ON</span></div>' +
      '<div class="ps-phone-tile"><span>' + esc(t("phoneApps")) + '</span><strong>' + (isTrackOpen() ? (state.internetAllowedApps || []).length : storeList.length) + '</strong></div>' +
      (state.watermarkEnabled ? '<div class="ps-wm-badge" style="bottom:10px;inset-inline-end:10px;opacity:' + (state.watermarkOpacity / 100) + ';">מוגן</div>' : '') +
      '</div></div></div>';

    return html + renderStepNav(false, true);
  }

  function downloadPreset() {
    var preset = Codec.buildPresetFromState(state);
    var jsonStr = JSON.stringify(preset, null, 2);
    var safeSlug = String(state.presetName || "mikud-preset")
      .toLowerCase()
      .replace(/[^a-z0-9\u0590-\u05ff_-]+/g, "-")
      .replace(/^-+|-+$/g, "") || "mikud-preset";
    var blob = new Blob([jsonStr], { type: "application/json" });
    var url = URL.createObjectURL(blob);
    var a = document.createElement("a");
    a.href = url;
    a.download = safeSlug + ".mikud";
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    toast(t("downloadBtn") + " ✓");
  }

  function handoffToInstaller() {
    var preset = Codec.buildPresetFromState(state);
    var jsonStr = JSON.stringify(preset, null, 2);
    Codec.saveHandoffPreset(jsonStr, { presetName: state.presetName, savedAt: Date.now() });
    window.location.href = "../installer/?from=presets";
  }

  function selectBaseProfile(profileId) {
    state = Codec.createDefaultState(profileId);
    baseSnapshot = Codec.createDefaultState(profileId);
    render();
  }

  function applyTemplate(tpl) {
    if (tpl === "kosher_waze") {
      state = Codec.createDefaultState("kosher_estricto");
      baseSnapshot = Codec.createDefaultState("kosher_estricto");
      state.presetName = lang === "he" ? "כשר + Waze ו-Uber" : "Kosher + Waze & Uber";
      state.storeApps["com.waze"] = true;
      state.appAccess["com.waze"] = "noweb";
      state.storeApps["com.ubercab"] = true;
      state.appAccess["com.ubercab"] = "noweb";
    } else if (tpl === "kosher_ar") {
      state = Codec.createDefaultState("kosher_estricto");
      baseSnapshot = Codec.createDefaultState("kosher_estricto");
      state.presetName = lang === "he" ? "כשר + ארגנטינה" : "Kosher + Argentina";
      Cat.CATALOG.filter(function (a) { return a.category === "ARGENTINA"; }).forEach(function (a) {
        state.storeApps[a.packageName] = true;
      });
    }
    render();
    toast(state.presetName);
  }

  function bindPanelEvents() {
    var panel = document.getElementById("ps-step-panel");
    if (!panel) return;

    var prevBtn = document.getElementById("btn-prev");
    if (prevBtn) prevBtn.addEventListener("click", function () { currentStep = Math.max(0, currentStep - 1); render(); });
    var nextBtn = document.getElementById("btn-next");
    if (nextBtn) nextBtn.addEventListener("click", function () { currentStep = Math.min(4, currentStep + 1); render(); });
    var navInstall = document.getElementById("btn-nav-install");
    if (navInstall) navInstall.addEventListener("click", handoffToInstaller);

    var nameInput = document.getElementById("ps-name");
    if (nameInput) nameInput.addEventListener("input", function () { state.presetName = nameInput.value; });

    panel.querySelectorAll("[data-tpl]").forEach(function (btn) {
      btn.addEventListener("click", function () { applyTemplate(btn.getAttribute("data-tpl")); });
    });

    panel.querySelectorAll("[data-track]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var tr = btn.getAttribute("data-track");
        var first = Cat.PROFILES.find(function (p) { return p.track === tr; });
        if (first) selectBaseProfile(first.id);
      });
    });

    panel.querySelectorAll("[data-profile]").forEach(function (btn) {
      btn.addEventListener("click", function () { selectBaseProfile(btn.getAttribute("data-profile")); });
    });

    var pSearch = document.getElementById("ps-policy-search");
    if (pSearch) pSearch.addEventListener("input", function () {
      policyQuery = pSearch.value;
      var caret = pSearch.selectionStart;
      render();
      var nextEl = document.getElementById("ps-policy-search");
      if (nextEl) { nextEl.focus(); try { nextEl.setSelectionRange(caret, caret); } catch (e) {} }
    });

    panel.querySelectorAll("[data-grp]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var g = btn.getAttribute("data-grp");
        openGroups[g] = !openGroups[g];
        render();
      });
    });

    panel.querySelectorAll("[data-restr]").forEach(function (chk) {
      chk.addEventListener("change", function () {
        state.restrictions[chk.getAttribute("data-restr")] = chk.checked;
        renderSummary();
      });
    });

    panel.querySelectorAll("[data-sw]").forEach(function (chk) {
      chk.addEventListener("change", function () {
        state.switches[chk.getAttribute("data-sw")] = chk.checked;
        renderSummary();
      });
    });

    panel.querySelectorAll("[data-hg]").forEach(function (chk) {
      chk.addEventListener("change", function () {
        state.hageziCategories[chk.getAttribute("data-hg")] = chk.checked;
        renderSummary();
      });
    });

    panel.querySelectorAll("[data-meta]").forEach(function (chk) {
      chk.addEventListener("change", function () {
        var k = chk.getAttribute("data-meta");
        state[k] = chk.checked;
        render();
      });
    });

    var iabSel = document.getElementById("ps-iab-mode");
    if (iabSel) iabSel.addEventListener("change", function () { state.iabFinderMode = iabSel.value; renderSummary(); });
    var wmStyle = document.getElementById("ps-wm-style");
    if (wmStyle) wmStyle.addEventListener("change", function () { state.watermarkStyle = wmStyle.value; render(); });
    var wmPos = document.getElementById("ps-wm-pos");
    if (wmPos) wmPos.addEventListener("change", function () { state.watermarkPosition = wmPos.value; render(); });
    var wmSize = document.getElementById("ps-wm-size");
    if (wmSize) wmSize.addEventListener("change", function () { state.watermarkSize = wmSize.value; render(); });
    var wmOp = document.getElementById("ps-wm-opacity");
    if (wmOp) wmOp.addEventListener("input", function () { state.watermarkOpacity = Number(wmOp.value); render(); });

    // Step 3
    panel.querySelectorAll("[data-store-mode]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var m = btn.getAttribute("data-store-mode");
        state.storeMode = m;
        Cat.CATALOG.forEach(function (a) {
          state.storeApps[a.packageName] = Cat.isAppInModeDefault(a, m);
        });
        render();
      });
    });

    var aSearch = document.getElementById("ps-app-search");
    if (aSearch) aSearch.addEventListener("input", function () {
      appQuery = aSearch.value;
      var caret = aSearch.selectionStart;
      render();
      var nextEl = document.getElementById("ps-app-search");
      if (nextEl) { nextEl.focus(); try { nextEl.setSelectionRange(caret, caret); } catch (e) {} }
    });

    panel.querySelectorAll("[data-cat]").forEach(function (btn) {
      btn.addEventListener("click", function () { appCategory = btn.getAttribute("data-cat"); render(); });
    });

    panel.querySelectorAll("[data-app-pkg]").forEach(function (chk) {
      chk.addEventListener("change", function () {
        var pkg = chk.getAttribute("data-app-pkg");
        state.storeApps[pkg] = chk.checked;
        render();
      });
    });

    panel.querySelectorAll("[data-allow-pkg]").forEach(function (chk) {
      chk.addEventListener("change", function () {
        var pkg = chk.getAttribute("data-allow-pkg");
        var arr = state.internetAllowedApps || [];
        if (chk.checked && arr.indexOf(pkg) < 0) arr.push(pkg);
        if (!chk.checked) arr = arr.filter(function (x) { return x !== pkg; });
        state.internetAllowedApps = arr;
        render();
      });
    });

    panel.querySelectorAll("[data-noweb-pkg]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var pkg = btn.getAttribute("data-noweb-pkg");
        var cur = state.appAccess[pkg] || "full";
        state.appAccess[pkg] = cur === "noweb" ? "full" : "noweb";
        render();
      });
    });

    var addCustomBtn = document.getElementById("btn-add-custom");
    if (addCustomBtn) addCustomBtn.addEventListener("click", function () {
      var raw = (document.getElementById("ps-custom-pkg") || {}).value || "";
      var customLbl = ((document.getElementById("ps-custom-lbl") || {}).value || "").trim();
      var pkg = Codec.extractPackageFromInput(raw);
      if (!pkg || Cat.NEVER_OFFERED.indexOf(pkg) >= 0) {
        toast("Invalid package ID or Google Play URL");
        return;
      }
      if (Cat.CATALOG_BY_PKG[pkg]) {
        state.storeApps[pkg] = true;
      } else if (!state.customApps.some(function (c) { return c.packageName === pkg; })) {
        state.customApps.push({ packageName: pkg, label: customLbl || pkg, access: "full" });
      }
      render();
      toast("+ " + (customLbl || pkg));
    });

    panel.querySelectorAll("[data-rm-custom]").forEach(function (btn) {
      btn.addEventListener("click", function () {
        var idx = Number(btn.getAttribute("data-rm-custom"));
        state.customApps.splice(idx, 1);
        render();
      });
    });

    // Step 4 PIN
    var p1 = document.getElementById("ps-pin-1");
    var p2 = document.getElementById("ps-pin-2");
    if (p1) p1.addEventListener("input", function () { pinDraft = p1.value; pinError = ""; });
    if (p2) p2.addEventListener("input", function () { pinConfirm = p2.value; pinError = ""; });

    var hashBtn = document.getElementById("btn-hash-pin");
    if (hashBtn) hashBtn.addEventListener("click", async function () {
      pinError = "";
      var check = Codec.validatePin(pinDraft);
      if (!check.ok) {
        pinError = check.reason === "length" ? t("pinErrLength") : t("pinErrWeak");
        render();
        return;
      }
      if (pinDraft.trim() !== pinConfirm.trim()) {
        pinError = t("pinErrMismatch");
        render();
        return;
      }
      pinBusy = true;
      render();
      try {
        state.adminPin = await Codec.hashAdminPin(pinDraft.trim());
        pinDraft = "";
        pinConfirm = "";
        toast(t("pinOkBadge"));
      } catch (e) {
        pinError = t("pinErrWeak");
      }
      pinBusy = false;
      render();
    });

    var clrPinBtn = document.getElementById("btn-clear-pin");
    if (clrPinBtn) clrPinBtn.addEventListener("click", function () {
      state.adminPin = null;
      pinDraft = "";
      pinConfirm = "";
      pinError = "";
      render();
    });

    // Step 5 Preview
    var expInstall = document.getElementById("btn-export-install");
    if (expInstall) expInstall.addEventListener("click", handoffToInstaller);
    var expDl = document.getElementById("btn-export-download");
    if (expDl) expDl.addEventListener("click", downloadPreset);
    var toggleJson = document.getElementById("btn-toggle-json");
    if (toggleJson) toggleJson.addEventListener("click", function () { jsonOpen = !jsonOpen; render(); });
    var copyJson = document.getElementById("btn-copy-json");
    if (copyJson) copyJson.addEventListener("click", function () {
      var jsonStr = JSON.stringify(Codec.buildPresetFromState(state), null, 2);
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(jsonStr).then(function () { toast(t("copied")); });
      }
    });
  }

  function render() {
    renderStepper();
    renderSummary();
    var panel = document.getElementById("ps-step-panel");
    if (!panel) return;
    if (currentStep === 0) panel.innerHTML = renderStep1();
    else if (currentStep === 1) panel.innerHTML = renderStep2();
    else if (currentStep === 2) panel.innerHTML = renderStep3();
    else if (currentStep === 3) panel.innerHTML = renderStep4();
    else panel.innerHTML = renderStep5();
    bindPanelEvents();
  }

  // Global toolbar bindings
  document.getElementById("btn-theme").addEventListener("click", function () {
    var next = document.documentElement.getAttribute("data-theme") === "dark" ? "light" : "dark";
    document.documentElement.setAttribute("data-theme", next);
    try { localStorage.setItem("mikud-theme", next); } catch (e) {}
    updateThemeIcons();
  });

  document.getElementById("btn-lang").addEventListener("click", function () {
    lang = lang === "he" ? "en" : "he";
    try { localStorage.setItem("mikud-lang", lang); } catch (e) {}
    applyStaticI18n();
    render();
  });

  var mobileBtn = document.getElementById("btn-mobile-menu");
  if (mobileBtn) mobileBtn.addEventListener("click", function () {
    document.getElementById("nav-links").classList.toggle("open");
  });

  document.getElementById("btn-jump-export").addEventListener("click", function () {
    currentStep = 4;
    render();
    var panel = document.getElementById("ps-step-panel");
    if (panel) panel.scrollIntoView({ behavior: "smooth", block: "start" });
  });

  document.getElementById("btn-side-install").addEventListener("click", handoffToInstaller);
  document.getElementById("btn-side-download").addEventListener("click", downloadPreset);
  document.getElementById("btn-reset-base").addEventListener("click", function () {
    selectBaseProfile(state.baseProfileId);
    toast(t("resetDone"));
  });

  document.getElementById("input-import-file").addEventListener("change", function (ev) {
    var file = ev.target.files && ev.target.files[0];
    if (!file) return;
    var reader = new FileReader();
    reader.onload = function () {
      try {
        var obj = JSON.parse(String(reader.result));
        var parsed = Codec.parsePresetIntoState(obj);
        if (!parsed.ok) {
          toast(t("importFail"));
          return;
        }
        state = parsed.state;
        baseSnapshot = Codec.createDefaultState(state.baseProfileId);
        currentStep = 4;
        render();
        toast(t("importOk"));
      } catch (e) {
        toast(t("importFail"));
      }
    };
    reader.readAsText(file);
    ev.target.value = "";
  });

  applyStaticI18n();
  render();
})();
