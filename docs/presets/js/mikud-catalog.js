/* =========================================================================
   Mikud Catalog & Policy Metadata (UMD: window.MikudCatalog / module.exports)
   Mirrors EnrollmentProfiles.kt, DefaultStoreCatalog.kt, PlayStoreCatalog.kt,
   PolicySpec.kt, WatermarkConfig.kt, and HageziListManager.kt (v1.5.0).
   ========================================================================= */
(function (root, factory) {
  if (typeof module === "object" && module.exports) {
    module.exports = factory();
  } else {
    root.MikudCatalog = factory();
  }
})(typeof self !== "undefined" ? self : this, function () {
  "use strict";

  var DEFAULT_INTERNET_APPS = ["com.google.android.gm", "com.waze"];

  var DEFAULT_HAGEZI_CATEGORIES = {
    nsfw: true,
    gambling: true,
    "doh-vpn-proxy-bypass": true,
    fake: true,
    "pro.mini": true
  };

  var DEFAULT_PER_APP_INTERNET_BLOCKED = [
    "com.rhmsoft.pulsar",
    "com.rhmsoft.pulsar.pro",
    "com.kiloo.subwaysurf",
    "com.camerasideas.instashot"
  ];

  var DEFAULT_SUSPENDED_PACKAGES = ["com.canva.editor"];

  var NEVER_OFFERED = [
    "org.mikud.app",
    "com.android.vending",
    "com.google.android.gms",
    "com.google.android.gsf",
    "com.android.settings",
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
    "com.google.android.permissioncontroller",
    "com.android.providers.downloads",
    "com.google.android.apps.work.clouddpc"
  ];

  var PROFILE_ALIASES = {
    solo_llamadas: "sin_internet",
    base_minima: "sin_internet",
    trabajo: "kosher_nivut_musica",
    lite: "completo",
    kosher_music: "kosher_musica",
    kosher_nivut_music: "kosher_nivut_musica",
    complete_no_wa: "completo_sin_wa"
  };

  var STORE_MODE_ALIASES = {
    trabajo: "kosher_nivut_musica",
    work: "kosher_nivut_musica",
    kosher_music: "kosher_musica",
    kosher_nivut_music: "kosher_nivut_musica",
    complete_no_wa: "completo_sin_wa",
    lite: "completo",
    complete: "completo",
    custom: "personalizado",
    personalizada: "personalizado"
  };

  var ANTI_TAMPER_RESTRICTIONS = {
    no_factory_reset: true,
    no_safe_boot: true,
    no_debugging_features: true,
    no_uninstall_apps: false,
    no_user_switch: true,
    no_config_vpn: true,
    no_config_private_dns: true,
    no_config_tethering: true,
    no_add_clone_profile: true,
    no_add_private_space: true,
    no_set_wallpaper: false,
    no_config_locale: false,
    no_modify_accounts: false,
    no_control_apps: false,
    no_physical_media: false
  };

  /* Mirrors EnrollmentProfiles.COMMON_SWITCHES (strict kosher defaults) */
  var COMMON_SWITCHES = {
    browsersSuspended: true,
    systemWebViewSuspended: false,
    chromePolicyEnabled: false,
    chromeWhitelistOnly: false,
    iabFinderEnabled: true,
    iabFinderSimulation: false,
    playStoreAppBlocked: true,
    playStoreAccessibilityBlocked: true,
    playStoreOpenNoImages: false,
    adBlockingEnabled: true,
    gifsBlocked: true,
    whatsappBlockStatus: true,
    whatsappBlockChannels: true,
    whatsappBlockMedia: false,
    whatsappBlockGroupLinks: false,
    whatsappBlockVideoGif: false,
    whatsappBlockExternalVideoIntents: false,
    mapsBlockMedia: true,
    spotifyBlockMedia: true,
    sheinImagesBlocked: true,
    aliExpressImagesBlocked: true,
    cookidooImagesBlocked: true,
    myHeritageImagesBlocked: true,
    blockPopularRestricted: true,
    googleAccountWebBlocked: true,
    googleAccountBlockStrict: false,
    captivePortalGuard: true,
    captivePortalCoverImages: true,
    contactPhotoPickerBlocked: true,
    geminiMessagesBlocked: true,
    blockAssistant: true,
    hideSuspendedApps: true,
    accessibilityProtection: true,
    accBounceSettings: true,
    accNag: true,
    bootGateEnabled: true,
    bootGateWaitAccessibility: true,
    accSuspendAll: true,
    kioskLockTask: false,
    internetBlocked: false,
    cameraDisabled: false,
    screenCaptureBlocked: false,
    statusBarDisabled: false,
    persistentNotificationsEnabled: false,
    keyguardDisabled: false,
    whitelistEnabled: false,
    whitelistSimulation: false,
    whitelistSharedCdn: true,
    settingsEvasionEnabled: true
  };

  function merge() {
    var out = {};
    for (var i = 0; i < arguments.length; i++) {
      var src = arguments[i];
      if (!src) continue;
      var keys = Object.keys(src);
      for (var j = 0; j < keys.length; j++) {
        out[keys[j]] = src[keys[j]];
      }
    }
    return out;
  }

  var OFFLINE_SWITCHES = merge(COMMON_SWITCHES, { googleAccountBlockStrict: true });
  var FILTERED_SWITCHES = merge(COMMON_SWITCHES, { googleAccountBlockStrict: false });

  /* ── 9 Selectable Profiles (matches EnrollmentProfiles.SELECTABLE) ──── */
  var PROFILES = [
    {
      id: "sin_internet",
      track: "OPEN_INSTALLS",
      labelHe: "ללא אינטרנט",
      labelEn: "No Internet",
      summaryHe: "חוסם אינטרנט בכל המכשיר; שיחות, SMS ואפליקציות אופליין בלבד. התקנת APK פתוחה (אפשר לנעול ב-PIN).",
      summaryEn: "Blocks all internet; calls, SMS and offline apps only. Sideloading APKs is open (optional PIN lock).",
      networkMode: "ninguna",
      storeMode: "cerrada",
      iabMode: "strict",
      googleAccountInternet: false,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: false, no_install_unknown_sources: false }),
      switches: merge(OFFLINE_SWITCHES)
    },
    {
      id: "apps_con_internet",
      track: "OPEN_INSTALLS",
      labelHe: "אפליקציות נבחרות",
      labelEn: "Selected Apps Only",
      summaryHe: "רק האפליקציות שאתם בוחרים (ברירת מחדל: Gmail ו-Waze) מקבלות אינטרנט. שאר המכשיר חסום לרשת.",
      summaryEn: "Only explicitly allowlisted apps (default: Gmail & Waze) get internet access. All other apps stay offline.",
      networkMode: "lista",
      storeMode: "cerrada",
      iabMode: "strict",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: DEFAULT_INTERNET_APPS.slice(),
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: false, no_install_unknown_sources: false }),
      switches: merge(OFFLINE_SWITCHES)
    },
    {
      id: "kosher_estricto",
      track: "LOCKED_STORE",
      recommended: true,
      labelHe: "כשר (מהדרין)",
      labelEn: "Kosher",
      summaryHe: "חבילה בסיסית קלה ונקייה (10 אפליקציות: סידור, לוח עברי, זמנים, מזג אוויר, PDF, Gboard, Musicolet, תהילים, ZArchiver ותרגום).",
      summaryEn: "Lean essential kosher bundle (10 apps: Siddur, HebDate, Zmanim, Weather, PDF, Gboard, Musicolet, Tehillim, ZArchiver & Translate).",
      networkMode: "dns_filtrado",
      storeMode: "kosher",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    },
    {
      id: "kosher_nivut",
      track: "LOCKED_STORE",
      labelHe: "כשר + ניווט",
      labelEn: "Kosher + Navigation",
      summaryHe: "כשר + 9 אפליקציות ניווט ותחבורה (Waze, Uber, Moovit, Pango, Transit, רב-קו, HopOn, Gett, Cello).",
      summaryEn: "Kosher + 9 navigation & transit apps (Waze, Uber, Moovit, Pango, Transit, Rav-Kav, HopOn, Gett, Cello).",
      networkMode: "dns_filtrado",
      storeMode: "kosher_nivut",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    },
    {
      id: "kosher_musica",
      track: "LOCKED_STORE",
      labelHe: "כשר + מוזיקה",
      labelEn: "Kosher + Music",
      summaryHe: "כשר + 3 אפליקציות מוזיקה יהודית מסוננת (Zing, Jusic, 24Six Music).",
      summaryEn: "Kosher + 3 curated Jewish music apps (Zing, Jusic, 24Six Music).",
      networkMode: "dns_filtrado",
      storeMode: "kosher_musica",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    },
    {
      id: "kosher_nivut_musica",
      track: "LOCKED_STORE",
      labelHe: "כשר + ניווט + מוזיקה",
      labelEn: "Kosher + Nav + Music",
      summaryHe: "כשר + שני המודולים יחד (22 אפליקציות, ללא מייל וללא וואטסאפ).",
      summaryEn: "Kosher + both add-on bundles (22 apps, still no email or WhatsApp).",
      networkMode: "dns_filtrado",
      storeMode: "kosher_nivut_musica",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    },
    {
      id: "completo_sin_wa",
      track: "LOCKED_STORE",
      labelHe: "מלא ללא וואטסאפ",
      labelEn: "Complete (no WhatsApp)",
      summaryHe: "כשר + ניווט + מוזיקה + Gmail, Chat, Drive, Keep, Meet ו-Google Find Hub (28 אפליקציות).",
      summaryEn: "Kosher + Nav + Music + Gmail, Chat, Drive, Keep, Meet & Find Hub (28 apps).",
      networkMode: "dns_filtrado",
      storeMode: "completo_sin_wa",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    },
    {
      id: "completo",
      track: "LOCKED_STORE",
      labelHe: "מלא (כולל וואטסאפ)",
      labelEn: "Complete (with WhatsApp)",
      summaryHe: "הכול כולל WhatsApp (סטטוסים וערוצים חסומים כברירת מחדל · 29 אפליקציות).",
      summaryEn: "Everything plus WhatsApp (Status & Channels blocked by default · 29 apps).",
      networkMode: "dns_filtrado",
      storeMode: "completo",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    },
    {
      id: "tienda_personalizada",
      track: "LOCKED_STORE",
      labelHe: "חנות בהתאמה אישית",
      labelEn: "Custom Store",
      summaryHe: "התקנה חיצונית נעולה + אתם בוחרים ידנית בדיוק אילו אפליקציות יופיעו בחנות Mikud.",
      summaryEn: "External installs locked + hand-pick the exact apps offered inside Mikud Store.",
      networkMode: "dns_filtrado",
      storeMode: "personalizado",
      iabMode: "standard",
      googleAccountInternet: true,
      offlineInstallRequiresPin: false,
      internetAllowedApps: [],
      restrictions: merge(ANTI_TAMPER_RESTRICTIONS, { no_install_apps: true, no_install_unknown_sources: true }),
      switches: merge(FILTERED_SWITCHES)
    }
  ];

  var PROFILE_BY_ID = {};
  PROFILES.forEach(function (p) { PROFILE_BY_ID[p.id] = p; });

  function canonicalProfileId(raw) {
    var k = String(raw || "").trim().toLowerCase();
    if (!k) return "kosher_estricto";
    if (PROFILE_ALIASES[k]) return PROFILE_ALIASES[k];
    return PROFILE_BY_ID[k] ? k : "tienda_personalizada";
  }

  function canonicalStoreMode(raw) {
    var k = String(raw || "").trim().toLowerCase();
    if (!k) return "cerrada";
    if (STORE_MODE_ALIASES[k]) return STORE_MODE_ALIASES[k];
    var valid = {
      cerrada: 1, kosher: 1, kosher_nivut: 1, kosher_musica: 1,
      kosher_nivut_musica: 1, completo_sin_wa: 1, completo: 1, personalizado: 1
    };
    return valid[k] ? k : "cerrada";
  }

  /* ── Store Categories (11 total incl. Argentina) ────────────────────── */
  var CATEGORIES = [
    { id: "TRANSPORT", labelHe: "תחבורה", labelEn: "Transport" },
    { id: "BANKING", labelHe: "בנקים", labelEn: "Banking" },
    { id: "HEALTH", labelHe: "בריאות", labelEn: "Health" },
    { id: "GOVERNMENT", labelHe: "ממשל", labelEn: "Gov" },
    { id: "JEWISH", labelHe: "יהדות", labelEn: "Jewish" },
    { id: "UTILITIES", labelHe: "כלים", labelEn: "Utilities" },
    { id: "WORK", labelHe: "עבודה", labelEn: "Work" },
    { id: "MEDIA", labelHe: "מוזיקה ומדיה", labelEn: "Media" },
    { id: "SHOPPING", labelHe: "קניות", labelEn: "Shopping" },
    { id: "MESSAGING", labelHe: "הודעות ומייל", labelEn: "Mail & Chat" },
    { id: "ARGENTINA", labelHe: "ארגנטינה", labelEn: "Argentina" }
  ];

  var BUNDLE_LABELS = {
    kosher: { labelHe: "כשר", labelEn: "Kosher" },
    nivut: { labelHe: "ניווט", labelEn: "Nav" },
    music: { labelHe: "מוזיקה", labelEn: "Music" },
    complete: { labelHe: "מלא", labelEn: "Complete" },
    whatsapp: { labelHe: "וואטסאפ", labelEn: "WhatsApp" },
    catalog_only: { labelHe: "קטלוג", labelEn: "Catalog" }
  };

  function app(pkg, label, bundle, category, summaryEn, summaryHe, access) {
    return {
      packageName: pkg,
      label: label,
      bundle: bundle,
      category: category,
      summaryEn: summaryEn,
      summaryHe: summaryHe,
      access: access || "full"
    };
  }

  /* ── Built-in Catalog (exact 1-to-1 parity with DefaultStoreCatalog.kt) ─ */
  var CATALOG = [
    app("tfilon.tfilon", "Siddur Tfilon", "kosher", "JEWISH", "Complete daily Siddur & prayers", "סידור תפילה מלא ליומיום"),
    app("com.lionscribe.hebdate", "HebDate", "kosher", "JEWISH", "Hebrew calendar, parasha & holidays", "לוח עברי, פרשת שבוע וחגים"),
    app("net.sf.times", "Zmanim", "kosher", "JEWISH", "Accurate Halachic times by location", "זמני היום ההלכתיים לפי מיקום"),
    app("org.breezyweather", "Breezy Weather", "kosher", "UTILITIES", "Clean ad-free weather & forecast", "תחזית מזג אוויר נקייה ללא פרסומות"),
    app("com.gitlab.mudlej.MjPdfReader", "MJ PDF Reader", "kosher", "UTILITIES", "Clean ad-free offline PDF reader", "קורא PDF נקי ללא פרסומות"),
    app("com.google.android.inputmethod.latin", "Gboard", "kosher", "UTILITIES", "Multilingual keyboard (GIFs filtered)", "מקלדת רב-לשונית (ללא GIF)"),
    app("in.krosbits.musicolet", "Musicolet", "kosher", "MEDIA", "Ad-free offline local music player", "נגן מוזיקה מקומי אופליין ללא פרסומות"),
    app("org.chabad.tehillim", "Tehillim", "kosher", "JEWISH", "Daily Tehillim & prayers offline", "ספר תהילים מלא ונוח לקריאה"),
    app("ru.zdevs.zarchiver", "ZArchiver", "kosher", "UTILITIES", "Simple archive & file manager", "ניהול קבצים וארכיונים במכשיר"),
    app("com.google.android.apps.translate", "Google Translate", "kosher", "UTILITIES", "Instant text, voice & camera translation", "תרגום טקסט, קול ומצלמה"),
    app("com.waze", "Waze", "nivut", "TRANSPORT", "Live GPS navigation & traffic alerts", "ניווט GPS חי והתראות תנועה", "noweb"),
    app("com.ubercab", "Uber", "nivut", "TRANSPORT", "Ride-hailing & airport trips", "הזמנת נסיעות ותחבורה"),
    app("com.tranzmate", "Moovit", "nivut", "TRANSPORT", "Public transit routes & live schedules", "מסלולי תחבורה ציבורית בזמן אמת"),
    app("com.unicell.pangoandroid", "Pango", "nivut", "TRANSPORT", "Smart parking & vehicle services", "חניה חכמה ושירותי רכב"),
    app("com.thetransitapp.droid", "Transit", "nivut", "TRANSPORT", "Real-time bus & rail arrivals", "זמני הגעה של אוטובוסים ורכבות"),
    app("com.pcentra.ravkavonlinemobile", "Rav-Kav Online", "nivut", "TRANSPORT", "Load & check your Rav-Kav card", "טעינה ובדיקת כרטיס רב-קו"),
    app("co.hopon.client", "HopOn Rav-Pass", "nivut", "TRANSPORT", "Pay for public transport with your phone", "תשלום בתחבורה ציבורית מהנייד"),
    app("com.gettaxi.android", "Gett", "nivut", "TRANSPORT", "Order licensed taxis in seconds", "הזמנת מוניות במהירות"),
    app("air.com.cellogroup.Cellopark", "Cello", "nivut", "TRANSPORT", "Parking payments across Israel", "תשלום חניה בכל הארץ"),
    app("fm.jewishmusic.application", "Zing", "music", "MEDIA", "Curated Jewish music streaming", "מוזיקה יהודית מסוננת"),
    app("com.lomdaat.apps.music", "Jusic", "music", "MEDIA", "Jewish music & playlists", "מוזיקה יהודית ופלייליסטים"),
    app("app.tfs.music", "24Six Music", "music", "MEDIA", "Kosher Jewish music & podcasts", "מוזיקה ופודקאסטים כשרים"),
    app("com.google.android.gm", "Gmail", "complete", "MESSAGING", "Email by Google", "דוא״ל Gmail"),
    app("com.google.android.apps.dynamite", "Google Chat", "complete", "MESSAGING", "Team messaging & spaces", "צ׳אט צוותי וחדרים"),
    app("com.google.android.apps.docs", "Google Drive", "complete", "WORK", "Cloud file storage & sharing", "אחסון ושיתוף קבצים בענן"),
    app("com.google.android.keep", "Google Keep", "complete", "UTILITIES", "Notes, checklists & voice memos", "פתקים, רשימות ותזכורות"),
    app("com.google.android.apps.tachyon", "Google Meet", "complete", "MESSAGING", "Voice & video meetings", "שיחות ופגישות"),
    app("com.google.android.apps.adm", "Google Find Hub", "complete", "UTILITIES", "Locate, ring or lock a lost phone", "איתור ונעילת מכשיר אבוד"),
    app("com.whatsapp", "WhatsApp", "whatsapp", "MESSAGING", "Chat & calls (Status & Channels filtered)", "צ׳אט ושיחות (סטטוס וערוצים חסומים)"),
    app("com.moblin.israeltrain", "Israel Railways", "catalog_only", "TRANSPORT", "Train schedules & station updates", "לוחות זמנים של רכבת ישראל"),
    app("com.google.android.apps.maps", "Google Maps", "catalog_only", "TRANSPORT", "Maps & places (photos DNS-filtered)", "מפות ומסלולים (תמונות מסוננות)"),
    app("org.sefaria.sefaria", "Sefaria", "catalog_only", "JEWISH", "Open library of Torah & Jewish texts", "ספריית ספרי קודש ומקורות"),
    app("com.google.android.calendar", "Google Calendar", "catalog_only", "UTILITIES", "Schedules, events & reminders", "יומן, אירועים ותזכורות"),
    app("com.google.android.contacts", "Google Contacts", "catalog_only", "UTILITIES", "Sync & back up your contacts", "ניהול וגיבוי אנשי קשר"),
    app("com.google.android.projection.gearhead", "Android Auto", "catalog_only", "UTILITIES", "Use Waze & calls on car display", "חיבור ווייז ושיחות למסך הרכב"),
    app("com.duokan.phone.remotecontroller", "Mi Remote", "catalog_only", "UTILITIES", "Infrared remote for AC & appliances", "שלט אינפרא-אדום למזגן ומכשירים"),
    app("com.google.android.apps.walletnfcrel", "Google Wallet", "catalog_only", "UTILITIES", "Tap-to-pay cards & digital passes", "תשלום ללא מגע וכרטיסים"),
    app("com.google.android.apps.authenticator2", "Google Authenticator", "catalog_only", "UTILITIES", "Two-factor security codes", "קודי אימות דו-שלבי"),
    app("com.azure.authenticator", "Microsoft Authenticator", "catalog_only", "UTILITIES", "Work & cloud 2FA sign-in codes", "קודי אימות ואבטחה לעבודה"),
    app("com.akylas.documentscanner", "OSS Document Scanner", "catalog_only", "UTILITIES", "Open-source offline PDF document scanner", "סורק מסמכים נקי בקוד פתוח"),
    app("de.ph1b.audiobook", "Voice Audiobook Player", "catalog_only", "MEDIA", "Minimal offline audiobook player", "נגן ספרי שמע מקומי נקי"),
    app("com.alert.meserhadash", "Home Front Command", "catalog_only", "GOVERNMENT", "Official emergency alerts (Pikud HaOref)", "התרעות פיקוד העורף הרשמיות"),
    app("org.fossify.voicerecorder", "Fossify Voice Recorder", "catalog_only", "UTILITIES", "Simple ad-free audio recorder", "מקליט קול נקי ללא פרסומות"),
    app("org.fossify.notes", "Fossify Notes", "catalog_only", "UTILITIES", "Clean offline notes & checklists", "פתקים ורשימות אופליין ללא פרסומות"),
    app("com.bnhp.payments.paymentsapp", "bit", "catalog_only", "BANKING", "Instant mobile money transfers", "העברות כספים מהירות"),
    app("com.payboxapp", "PayBox", "catalog_only", "BANKING", "Group payments & digital wallet", "תשלומים קבוצתיים וארנק דיגיטלי"),
    app("com.pepper.ldb", "Pepper", "catalog_only", "BANKING", "Mobile digital banking", "בנקאות דיגיטלית בנייד"),
    app("com.ideomobile.hapoalim", "Bank Hapoalim", "catalog_only", "BANKING", "Manage your Hapoalim account", "ניהול חשבון בנק הפועלים"),
    app("com.leumi.leumiwallet", "Bank Leumi", "catalog_only", "BANKING", "Manage your Leumi account", "ניהול חשבון בנק לאומי"),
    app("com.ideomobile.discount", "Discount Bank", "catalog_only", "BANKING", "Discount mobile banking", "ניהול חשבון בנק דיסקונט"),
    app("com.MizrahiTefahot.nh", "Mizrahi-Tefahot", "catalog_only", "BANKING", "Mizrahi-Tefahot account & services", "בנקאות מזרחי-טפחות"),
    app("com.fibi.nativeapp", "First International", "catalog_only", "BANKING", "FIBI mobile banking", "הבנק הבינלאומי בנייד"),
    app("com.ideomobile.mercantile", "Mercantile", "catalog_only", "BANKING", "Mercantile Bank account access", "ניהול חשבון בנק מרכנתיל"),
    app("il.co.yahav.mobbanking", "Bank Yahav", "catalog_only", "BANKING", "Bank Yahav mobile banking", "בנק יהב בנייד"),
    app("com.ubank.nativeapp", "UBank", "catalog_only", "BANKING", "UBank account & investments", "יו-בנק בנייד"),
    app("com.masad.nativeapp", "Bank Massad", "catalog_only", "BANKING", "Bank Massad mobile app", "בנק מסד בנייד"),
    app("com.ideomobile.leumicard", "Max", "catalog_only", "BANKING", "Max credit cards & spending", "כרטיסי אשראי ופירוט Max"),
    app("com.isracard.hatavot", "Isracard", "catalog_only", "BANKING", "Isracard credit cards & bills", "כרטיסי אשראי ישראכרט"),
    app("com.onoapps.cal4u", "Cal4U", "catalog_only", "BANKING", "Cal credit cards & charges", "ניהול כרטיסי אשראי כאל"),
    app("clalit.android", "Clalit", "catalog_only", "HEALTH", "Appointments, labs & prescriptions", "תורים, בדיקות ומרשמים בכללית"),
    app("com.ideomobile.maccabi", "Maccabi", "catalog_only", "HEALTH", "Maccabi Healthcare services", "שירותי בריאות מכבי"),
    app("org.meuhedet.android", "Meuhedet", "catalog_only", "HEALTH", "Meuhedet clinics & doctor visits", "שירותי קופת חולים מאוחדת"),
    app("leumit.mobile", "Leumit", "catalog_only", "HEALTH", "Leumit Health Services app", "שירותי קופת חולים לאומית"),
    app("com.israelpost.israelpost", "Israel Post", "catalog_only", "GOVERNMENT", "Track packages & book branch visits", "מעקב משלוחים ותורים בדואר"),
    app("com.govil.mygov", "MyGov (gov.il)", "catalog_only", "GOVERNMENT", "Official government services portal", "שירותים ממשלתיים רשמיים"),
    app("com.google.android.apps.docs.editors.docs", "Google Docs", "catalog_only", "WORK", "Create & edit documents", "יצירה ועריכת מסמכים"),
    app("com.google.android.apps.docs.editors.sheets", "Google Sheets", "catalog_only", "WORK", "Spreadsheets & formulas on the go", "גיליונות אלקטרוניים וטבלאות"),
    app("com.google.android.apps.docs.editors.slides", "Google Slides", "catalog_only", "WORK", "View & edit presentations", "צפייה ועריכת מצגות"),
    app("com.microsoft.office.officehubrow", "Microsoft 365", "catalog_only", "WORK", "Word, Excel & PowerPoint in one app", "מסמכי אופיס בקובץ אחד"),
    app("com.adobe.reader", "Adobe Acrobat", "catalog_only", "WORK", "View, annotate & sign PDFs", "צפייה, הערות וחתימה על PDF"),
    app("com.dropbox.android", "Dropbox", "catalog_only", "WORK", "Cloud folders & team files", "תיקיות ענן ושיתוף קבצים"),
    app("com.anydesk.anydeskandroid", "AnyDesk", "catalog_only", "WORK", "Remote desktop support", "שליטה ותמיכה מרחוק"),
    app("com.tuya.smartlife", "Smart Life", "catalog_only", "WORK", "Smart home lights, AC & sensors", "בית חכם, מזגנים וחיישנים"),
    app("com.google.android.apps.chromecast.app", "Google Home", "catalog_only", "WORK", "Manage smart home devices", "ניהול מכשירי בית חכם"),
    app("com.rhmsoft.pulsar", "Pulsar Music Player", "catalog_only", "MEDIA", "Offline local MP3 music player", "נגן מוזיקה מקומי אופליין"),
    app("org.videolan.vlc", "VLC", "catalog_only", "MEDIA", "Local audio & video media player", "נגן מדיה מקומי"),
    app("com.shazam.android", "Shazam", "catalog_only", "MEDIA", "Identify songs playing around you", "זיהוי שירים"),
    app("com.whatsapp.w4b", "WhatsApp Business", "catalog_only", "MESSAGING", "Business messaging & calls", "וואטסאפ לעסקים"),
    app("com.microsoft.office.outlook", "Microsoft Outlook", "catalog_only", "MESSAGING", "Work email & calendar", "דוא״ל ויומן לעבודה"),
    app("com.fsck.k9", "Thunderbird / K-9 Mail", "catalog_only", "MESSAGING", "Open-source private email client", "לקוח דוא״ל בקוד פתוח"),
    app("org.thoughtcrime.securesms", "Signal", "catalog_only", "MESSAGING", "Private encrypted messaging", "הודעות מוצפנות ופרטיות"),
    app("us.zoom.videomeetings", "Zoom", "catalog_only", "MESSAGING", "Video & audio meetings", "פגישות ושיחות עבודה"),
    app("com.microsoft.teams", "Microsoft Teams", "catalog_only", "MESSAGING", "Workplace chat & meetings", "צ׳אט ופגישות ארגוניות"),
    app("com.Slack", "Slack", "catalog_only", "MESSAGING", "Team channels & direct messages", "ערוצי עבודה והודעות"),
    app("com.beatmobile.ak", "Ajdut Kosher", "catalog_only", "ARGENTINA", "Kosher guide & product list in Argentina", "מדריך כשרות ורשימת מוצרים בארגנטינה"),
    app("ar.vaad.catalogo.app", "Iahadut HaTorah", "catalog_only", "ARGENTINA", "Kosher certification catalog & directory", "קטלוג כשרות ומוצרים יהדות התורה"),
    app("com.didiglobal.passenger", "DiDi", "catalog_only", "ARGENTINA", "Ride-hailing without embedded web", "הזמנת נסיעות ללא דפדפן פנימי", "noweb"),
    app("com.mercadopago.wallet", "Mercado Pago", "catalog_only", "ARGENTINA", "Digital wallet, QR payments & transfers", "ארנק דיגיטלי, תשלומי QR והעברות"),
    app("ar.com.bancar.uala", "Ualá", "catalog_only", "ARGENTINA", "Digital account, card & payments", "חשבון דיגיטלי, כרטיס ותשלומים"),
    app("ar.com.personalpay", "Personal Pay", "catalog_only", "ARGENTINA", "Digital wallet & bill payments", "ארנק דיגיטלי ותשלום חשבונות"),
    app("com.brubank", "Brubank", "catalog_only", "ARGENTINA", "Digital bank in Argentina", "בנק דיגיטלי בארגנטינה"),
    app("com.mosync.app_Banco_Galicia", "Banco Galicia", "catalog_only", "ARGENTINA", "Banco Galicia mobile banking", "בנקאות בנייד של Banco Galicia"),
    app("ar.com.santander.rio.mbanking", "Santander", "catalog_only", "ARGENTINA", "Santander Argentina mobile banking", "בנקאות בנייד של Santander ארגנטינה")
  ];

  var CATALOG_BY_PKG = {};
  CATALOG.forEach(function (item) { CATALOG_BY_PKG[item.packageName] = item; });

  /* ── Grouped Policy & Restriction Definitions ───────────────────────── */
  var RESTRICTION_ITEMS = [
    { key: "no_factory_reset", group: "antitamper", labelHe: "חסימת איפוס יצרן", labelEn: "Block factory reset", descHe: "מונע איפוס המכשיר מתוך ההגדרות.", descEn: "Prevents wiping the device from Settings." },
    { key: "no_safe_boot", group: "antitamper", labelHe: "חסימת מצב בטוח", labelEn: "Block Safe Mode", descHe: "מונע אתחול למצב בטוח כדי לעקוף את Mikud.", descEn: "Prevents booting into Safe Mode to bypass Mikud." },
    { key: "no_debugging_features", group: "antitamper", labelHe: "נעילת ניפוי שגיאות USB / ADB", labelEn: "Lock USB Debugging / ADB", descHe: "מונע חיבור מחשב לעקיפה (מופעל 15 שניות אחרי ההתקנה).", descEn: "Blocks ADB tampering (deferred 15 s after install)." },
    { key: "no_config_vpn", group: "antitamper", labelHe: "נעילת הגדרות VPN", labelEn: "Lock VPN settings", descHe: "מונע החלפה או כיבוי של VPN הסינון של Mikud.", descEn: "Prevents disabling or replacing Mikud's filter VPN." },
    { key: "no_config_private_dns", group: "antitamper", labelHe: "נעילת DNS פרטי", labelEn: "Lock Private DNS", descHe: "מונע עקיפת מסנן ה-DNS דרך ההגדרות.", descEn: "Prevents bypassing DNS filtering via Private DNS." },
    { key: "no_config_tethering", group: "antitamper", labelHe: "חסימת נקודה חמה / שיתוף אינטרנט", labelEn: "Block Hotspot & Tethering", descHe: "נקודה חמה עוקפת את מסנן ה-VPN.", descEn: "Tethered traffic bypasses Android's VPN filter." },
    { key: "no_user_switch", group: "antitamper", labelHe: "חסימת משתמשים נוספים", labelEn: "Block extra users", descHe: "מונע יצירת פרופיל משתמש חדש ללא סינון.", descEn: "Blocks creating secondary unfiltered profiles." },
    { key: "no_add_clone_profile", group: "antitamper", labelHe: "חסימת שכפול אפליקציות", labelEn: "Block app cloning", descHe: "מונע פרופיל שיבוט באנדרואיד 14+.", descEn: "Blocks clone profile on Android 14+." },
    { key: "no_add_private_space", group: "antitamper", labelHe: "חסימת מרחב פרטי", labelEn: "Block Private Space", descHe: "מונע יצירת מרחב פרטי באנדרואיד 15+.", descEn: "Blocks Private Space on Android 15+." },

    { key: "no_install_apps", group: "installs", labelHe: "חסימת התקנת אפליקציות חיצוניות", labelEn: "Block external app installs", descHe: "חובה במסלול חנות נעולה; כבוי במסלול פתוח.", descEn: "On for Locked Store track; optional for Open Installs." },
    { key: "no_install_unknown_sources", group: "installs", labelHe: "חסימת מקורות לא ידועים", labelEn: "Block unknown APK sources", descHe: "מונע התקנת קבצי APK ידניים.", descEn: "Prevents installing downloaded APK files." },
    { key: "no_uninstall_apps", group: "installs", labelHe: "חסימת הסרת אפליקציות", labelEn: "Block uninstalling apps", descHe: "Mikud תמיד מוגנת גם כשזה כבוי.", descEn: "Mikud itself is always protected even when off." },
    { key: "no_control_apps", group: "installs", labelHe: "חסימת כפיית עצירה / ניקוי נתונים", labelEn: "Block force-stop & app info", descHe: "מונע ניקוי נתונים והשבתת אפליקציות.", descEn: "Prevents clearing data or disabling apps." },
    { key: "no_modify_accounts", group: "installs", labelHe: "נעילת חשבונות Google", labelEn: "Lock Google accounts", descHe: "מונע הוספה או הסרה של חשבונות (אנדרואיד).", descEn: "Prevents adding or removing accounts." },

    { key: "no_sms", group: "advanced", labelHe: "חסימת SMS", labelEn: "Block SMS", descHe: "חוסם שליחה וקבלה של הודעות SMS.", descEn: "Blocks sending and receiving SMS messages." },
    { key: "no_outgoing_calls", group: "advanced", labelHe: "חסימת שיחות יוצאות", labelEn: "Block outgoing calls", descHe: "שיחות חירום נשארות זמינות.", descEn: "Emergency calls remain available." },
    { key: "no_usb_file_transfer", group: "advanced", labelHe: "חסימת העברת קבצים ב-USB", labelEn: "Block USB file transfer", descHe: "מונע חיבור MTP/PTP למחשב.", descEn: "Prevents copying files over USB." },
    { key: "no_physical_media", group: "advanced", labelHe: "חסימת כרטיס SD / מדיה חיצונית", labelEn: "Block SD card / external media", descHe: "מונע טעינת כרטיסי זיכרון חיצוניים.", descEn: "Prevents mounting external storage media." },
    { key: "no_config_location", group: "advanced", labelHe: "נעילת הגדרות מיקום", labelEn: "Lock location settings", descHe: "מונע שינוי מצב GPS.", descEn: "Prevents toggling GPS location settings." },
    { key: "no_share_location", group: "advanced", labelHe: "חסימת שיתוף מיקום", labelEn: "Block location sharing", descHe: "חוסם שיתוף מיקום מהמכשיר.", descEn: "Disables device location sharing." },
    { key: "no_autofill", group: "advanced", labelHe: "חסימת מילוי אוטומטי", labelEn: "Block autofill", descHe: "מכבה שירותי Autofill.", descEn: "Disables Android autofill services." },
    { key: "no_content_capture", group: "advanced", labelHe: "חסימת לכידת תוכן", labelEn: "Block content capture", descHe: "מונע סריקת תוכן מסך על ידי שירותים.", descEn: "Blocks OS content capture APIs." },
    { key: "no_assist_content", group: "advanced", labelHe: "חסימת תוכן לעוזר קולי (API 35+)", labelEn: "Block assist content (API 35+)", descHe: "מונע שליחת מסכים ל-Assistant.", descEn: "Prevents sharing screen content with Assistant." },
    { key: "no_printing", group: "advanced", labelHe: "חסימת הדפסה", labelEn: "Block printing", descHe: "מכבה שירותי הדפסה.", descEn: "Disables Android printing." },
    { key: "no_data_roaming", group: "advanced", labelHe: "חסימת נדידת נתונים", labelEn: "Block data roaming", descHe: "חוסם אינטרנט בנדידה בחו״ל.", descEn: "Disables mobile data roaming." },
    { key: "no_airplane_mode", group: "advanced", labelHe: "חסימת מצב טיסה", labelEn: "Block airplane mode", descHe: "מונע כיבוי רשתות במצב טיסה.", descEn: "Prevents enabling airplane mode." },
    { key: "no_ambient_display", group: "advanced", labelHe: "חסימת תצוגה תמידית", labelEn: "Block ambient display", descHe: "מכבה Always-On Display.", descEn: "Disables ambient/always-on display." },
    { key: "no_system_error_dialogs", group: "advanced", labelHe: "הסתרת שגיאות מערכת", labelEn: "Hide system error dialogs", descHe: "מונע קפיצת חלונות קריסה.", descEn: "Suppresses crash/ANR dialogs." },
    { key: "no_set_wallpaper", group: "advanced", labelHe: "נעילת טפט", labelEn: "Lock wallpaper", descHe: "מונע שינוי תמונת רקע.", descEn: "Prevents changing the wallpaper." },
    { key: "no_set_user_icon", group: "advanced", labelHe: "נעילת תמונת משתמש", labelEn: "Lock user icon", descHe: "מונע שינוי אוואטר.", descEn: "Prevents changing user avatar." },
    { key: "no_config_locale", group: "advanced", labelHe: "נעילת שפת המערכת", labelEn: "Lock device language", descHe: "מונע שינוי שפה בהגדרות.", descEn: "Prevents changing system locale." },
    { key: "no_config_credentials", group: "advanced", labelHe: "נעילת אישורים/תעודות", labelEn: "Lock certificates", descHe: "מונע התקנת תעודות CA.", descEn: "Prevents configuring user credentials." },
    { key: "no_config_cell_broadcasts", group: "advanced", labelHe: "נעילת התראות חירום", labelEn: "Lock cell broadcasts", descHe: "מונע שינוי הגדרות התרעות.", descEn: "Prevents changing cell broadcast alerts." },
    { key: "no_outgoing_beam", group: "advanced", labelHe: "חסימת שיתוף NFC", labelEn: "Block NFC beam", descHe: "מכבה Android Beam.", descEn: "Disables outgoing NFC beam." },
    { key: "no_unmute_microphone", group: "advanced", labelHe: "השתקת מיקרופון גלובלית", labelEn: "Mute microphone globally", descHe: "משתיק את המיקרופון בכל המכשיר.", descEn: "Mutes the device microphone system-wide." },
    { key: "no_remove_managed_profile", group: "advanced", labelHe: "חסימת הסרת פרופיל מנוהל", labelEn: "Block removing managed profile", descHe: "הגנה על פרופיל עבודה מנוהל.", descEn: "Prevents removing a managed profile." }
  ];

  /* Retired chromePolicyEnabled / chromeWhitelistOnly / kioskLockTask removed from UI (emitted as false). */
  var SWITCH_ITEMS = [
    { key: "browsersSuspended", group: "filters", labelHe: "חסימת כל הדפדפנים", labelEn: "Block all web browsers", descHe: "משבית Chrome, Firefox, Opera, Samsung Internet ועוד.", descEn: "Suspends Chrome, Firefox, Opera, Samsung Internet, etc." },
    { key: "iabFinderEnabled", group: "filters", labelHe: "זיהוי וחסימת דפדפנים פנימיים (WebView)", labelEn: "Block embedded browsers (WebView)", descHe: "מזהה וסוגר חלונות דפדפן בתוך אפליקציות.", descEn: "Detects and closes in-app browser windows." },
    { key: "playStoreAppBlocked", group: "filters", labelHe: "חסימת Google Play", labelEn: "Block Google Play Store", descHe: "משבית ומסתיר את Play — התקנות רק מחנות Mikud.", descEn: "Suspends & hides Play Store — installs only via Mikud Store." },
    { key: "adBlockingEnabled", group: "filters", labelHe: "חסימת פרסומות ב-DNS", labelEn: "DNS ad blocking", descHe: "מסנן דומיינים של פרסומות ומעקב.", descEn: "Blocks ad and tracker domains at DNS level." },
    { key: "gifsBlocked", group: "filters", labelHe: "חסימת GIF וסטיקרים ברשת", labelEn: "Block online GIFs & stickers", descHe: "חוסם Tenor, Giphy ודומיינים דומים.", descEn: "Blocks Tenor, Giphy and GIF search APIs." },
    { key: "blockPopularRestricted", group: "filters", labelHe: "חסימת אפליקציות פופולריות לא-כשרות", labelEn: "Block popular unrestricted apps", descHe: "חוסם רשתות חברתיות וסטרימינג מוכרים.", descEn: "Blocks known social feeds and video platforms." },
    { key: "googleAccountWebBlocked", group: "filters", labelHe: "חסימת אינטרנט במסכי חשבון Google", labelEn: "Block web inside Google Account", descHe: "מונע גלישה מתוך ניהול חשבון Google.", descEn: "Prevents browsing inside Manage Google Account." },
    { key: "googleAccountBlockStrict", group: "filters", labelHe: "חסימה מחמירה של ניהול חשבון Google", labelEn: "Strict Google Account screen block", descHe: "מומלץ במסלול אופליין/רשימה לבנה.", descEn: "Recommended for offline/allowlist profiles." },
    { key: "captivePortalGuard", group: "filters", labelHe: "הגנת פורטל Wi-Fi ציבורי", labelEn: "Captive Portal Wi-Fi guard", descHe: "מונע גלישה חופשית דרך מסך התחברות Wi-Fi.", descEn: "Prevents escaping through public Wi-Fi sign-in." },
    { key: "captivePortalCoverImages", group: "filters", labelHe: "הסתרת תמונות בפורטל Wi-Fi", labelEn: "Hide images in Wi-Fi portal", descHe: "מסתיר תוכן חזותי במסך ההתחברות.", descEn: "Covers visual media on captive portal screens." },
    { key: "contactPhotoPickerBlocked", group: "filters", labelHe: "חסימת בחירת תמונת איש קשר ברשת", labelEn: "Block online contact photo picker", descHe: "חוסם חיפוש תמונות חיצוניות.", descEn: "Blocks web search inside contact photo pickers." },
    { key: "geminiMessagesBlocked", group: "filters", labelHe: "חסימת Gemini ב-Messages", labelEn: "Block Gemini in Messages", descHe: "מסתיר וחוסם צ׳אט AI מובנה.", descEn: "Blocks built-in Gemini AI chat." },
    { key: "blockAssistant", group: "filters", labelHe: "חסימת Google Assistant", labelEn: "Block Google Assistant", descHe: "מונע פתיחת עוזר קולי/חיפוש מסך.", descEn: "Blocks voice assistant and web searches." },
    { key: "whitelistEnabled", group: "filters", labelHe: "מצב רשימה לבנה (Whitelist) גלובלי", labelEn: "Enable global Whitelist mode", descHe: "חוסם את כל הדומיינים שלא אושרו.", descEn: "Default-deny DNS filtering for unapproved domains." },

    { key: "whatsappBlockStatus", group: "appblocks", labelHe: "WhatsApp: חסימת סטטוסים", labelEn: "WhatsApp: Block Status", descHe: "חוסם טאב וצפייה בסטטוסים.", descEn: "Blocks WhatsApp Status updates." },
    { key: "whatsappBlockChannels", group: "appblocks", labelHe: "WhatsApp: חסימת ערוצים", labelEn: "WhatsApp: Block Channels", descHe: "חוסם גישה לערוצי תוכן.", descEn: "Blocks WhatsApp Channels." },
    { key: "whatsappBlockMedia", group: "appblocks", labelHe: "WhatsApp: חסימת הורדת מדיה", labelEn: "WhatsApp: Block media downloads", descHe: "חוסם שרתי תמונות ווידאו ב-WhatsApp.", descEn: "Blocks WhatsApp media CDN domains." },
    { key: "whatsappBlockVideoGif", group: "appblocks", labelHe: "WhatsApp: חסימת וידאו ו-GIF", labelEn: "WhatsApp: Block Video & GIF", descHe: "דורש הרשאת גישה לכל הקבצים באנדרואיד.", descEn: "Requires All Files Access permission on phone." },
    { key: "whatsappBlockExternalVideoIntents", group: "appblocks", labelHe: "WhatsApp: חסימת פתיחת קישורי וידאו חיצוניים", labelEn: "WhatsApp: Block external video links", descHe: "חוסם שיתופי וידאו חיצוניים.", descEn: "Blocks launching external video intents." },
    { key: "whatsappBlockGroupLinks", group: "appblocks", labelHe: "WhatsApp: חסימת קישורי הזמנה לקבוצות", labelEn: "WhatsApp: Block group invite links", descHe: "מונע הצטרפות דרך קישור.", descEn: "Blocks chat.whatsapp.com invite links." },
    { key: "mapsBlockMedia", group: "appblocks", labelHe: "Google Maps: חסימת תמונות", labelEn: "Google Maps: Block photos", descHe: "ניווט עובד כרגיל ללא תמונות ממקומות.", descEn: "Navigation works normally without place photos." },
    { key: "spotifyBlockMedia", group: "appblocks", labelHe: "Spotify: חסימת עטיפות ו-Canvas", labelEn: "Spotify: Block covers & Canvas", descHe: "שמע עובד ללא וידאו/תמונות.", descEn: "Audio plays without Canvas loops or covers." },
    { key: "sheinImagesBlocked", group: "appblocks", labelHe: "SHEIN: ללא תמונות", labelEn: "SHEIN: Block images", descHe: "חוסם CDN תמונות של SHEIN.", descEn: "Blocks SHEIN image CDN domains." },
    { key: "aliExpressImagesBlocked", group: "appblocks", labelHe: "AliExpress: ללא תמונות", labelEn: "AliExpress: Block images", descHe: "חוסם CDN תמונות של AliExpress.", descEn: "Blocks AliExpress image CDN domains." },
    { key: "cookidooImagesBlocked", group: "appblocks", labelHe: "Cookidoo: ללא תמונות", labelEn: "Cookidoo: Block images", descHe: "חוסם תמונות מתכונים.", descEn: "Blocks Cookidoo recipe images." },
    { key: "myHeritageImagesBlocked", group: "appblocks", labelHe: "MyHeritage: ללא תמונות", labelEn: "MyHeritage: Block images", descHe: "חוסם תמונות באתר/באפליקציה.", descEn: "Blocks MyHeritage photo domains." },

    { key: "accessibilityProtection", group: "system", labelHe: "הגנת שירות נגישות", labelEn: "Accessibility protection", descHe: "שומר על שירות הסינון פעיל.", descEn: "Protects Mikud's accessibility guard." },
    { key: "accBounceSettings", group: "system", labelHe: "חסימת כיבוי נגישות בהגדרות", labelEn: "Bounce Accessibility Settings", descHe: "מחזיר לאחור ניסיון לכבות את Mikud.", descEn: "Bounces back attempts to turn off Mikud." },
    { key: "accNag", group: "system", labelHe: "התראה אם הנגישות כבויה", labelEn: "Remind if Accessibility turns off", descHe: "מציג התראה ברורה להפעלה מחדש.", descEn: "Shows a prompt to re-enable Accessibility." },
    { key: "accSuspendAll", group: "system", labelHe: "הקפאת אפליקציות אם הנגישות כובה", labelEn: "Suspend apps if Accessibility off", descHe: "fail-closed להגנה מקסימלית.", descEn: "Fail-closed guard if protection is disabled." },
    { key: "bootGateEnabled", group: "system", labelHe: "שער אתחול מוגן", labelEn: "Protected boot gate", descHe: "ממתין לסינון לפני שימוש מלא לאחר הפעלה.", descEn: "Enforces protection immediately on reboot." },
    { key: "bootGateWaitAccessibility", group: "system", labelHe: "המתנה לנגישות באתחול", labelEn: "Wait for Accessibility on boot", descHe: "מונע פתיחת אפליקציות לפני טעינת ההגנה.", descEn: "Waits for guard service before unlocking apps." },
    { key: "hideSuspendedApps", group: "system", labelHe: "הסתרת אפליקציות חסומות", labelEn: "Hide suspended apps", descHe: "מעלים אייקונים של אפליקציות מוקפאות.", descEn: "Hides icons of blocked apps from launcher." },
    { key: "settingsEvasionEnabled", group: "system", labelHe: "חסימת מעקפי הגדרות", labelEn: "Block Settings evasion paths", descHe: "מונע קישורי עזרה/משוב ואיפוסים.", descEn: "Blocks help/feedback web escapes in Settings." },
    { key: "cameraDisabled", group: "system", labelHe: "כיבוי מצלמה", labelEn: "Disable camera", descHe: "חוסם גישה למצלמה בכל המכשיר.", descEn: "Disables camera hardware system-wide." },
    { key: "screenCaptureBlocked", group: "system", labelHe: "חסימת צילומי מסך", labelEn: "Block screenshots", descHe: "מונע צילום והקלטת מסך.", descEn: "Prevents screenshots and screen recording." },
    { key: "statusBarDisabled", group: "system", labelHe: "השבתת שורת סטטוס", labelEn: "Disable status bar", descHe: "מונע משיכת וילון ההתראות.", descEn: "Blocks pulling down the notification shade." },
    { key: "keyguardDisabled", group: "system", labelHe: "ביטול מסך נעילה", labelEn: "Disable lock screen", descHe: "פתיחה מיידית ללא מסך נעילה.", descEn: "Skips keyguard on wake." }
  ];

  var HAGEZI_CATEGORIES = [
    { id: "nsfw", labelHe: "תוכן למבוגרים (NSFW)", labelEn: "Adult content (NSFW)", descHe: "חסימת אתרי תוכן לא ראוי.", descEn: "Blocks adult and explicit domains." },
    { id: "gambling", labelHe: "הימורים", labelEn: "Gambling", descHe: "חסימת אתרי הימורים.", descEn: "Blocks gambling websites." },
    { id: "doh-vpn-proxy-bypass", labelHe: "עוקפי סינון (DoH / VPN / Proxy)", labelEn: "Filter bypass (DoH / VPN / Proxy)", descHe: "מונע שרתי DNS ו-VPN חיצוניים.", descEn: "Blocks public DoH, VPN & proxy bypasses." },
    { id: "fake", labelHe: "הונאות ופישינג", labelEn: "Scams & Phishing", descHe: "חסימת אתרים מזויפים.", descEn: "Blocks scam and phishing domains." },
    { id: "pro.mini", labelHe: "פרסומות ומעקב (Pro Mini)", labelEn: "Ads & Trackers (Pro Mini)", descHe: "רשימת חסימה מורחבת לפרסומות.", descEn: "Compact multi-source ad & tracker list." }
  ];

  var WATERMARK_STYLES = [
    { id: "CIRCLE", labelHe: "עיגול «מוגן»", labelEn: "Circle Badge" },
    { id: "LABEL", labelHe: "תווית עם שם פרופיל", labelEn: "Text Label" },
    { id: "LOGO", labelHe: "סמל Mikud", labelEn: "Mikud Logo" }
  ];

  var WATERMARK_POSITIONS = [
    { id: "TOP_START", labelHe: "למעלה בהתחלה", labelEn: "Top Start" },
    { id: "TOP_END", labelHe: "למעלה בסוף", labelEn: "Top End" },
    { id: "BOTTOM_START", labelHe: "למטה בהתחלה", labelEn: "Bottom Start" },
    { id: "BOTTOM_END", labelHe: "למטה בסוף", labelEn: "Bottom End" }
  ];

  var WATERMARK_SIZES = [
    { id: "small", labelHe: "קטן (80%)", labelEn: "Small (80%)" },
    { id: "medium", labelHe: "בינוני (100%)", labelEn: "Medium (100%)" },
    { id: "large", labelHe: "גדול (130%)", labelEn: "Large (130%)" }
  ];

  var STORE_MODES = [
    { id: "kosher", labelHe: "כשר (10)", labelEn: "Kosher (10)" },
    { id: "kosher_nivut", labelHe: "כשר + ניווט (19)", labelEn: "Kosher + Nav (19)" },
    { id: "kosher_musica", labelHe: "כשר + מוזיקה (13)", labelEn: "Kosher + Music (13)" },
    { id: "kosher_nivut_musica", labelHe: "כשר + ניווט + מוזיקה (22)", labelEn: "Kosher + Nav + Music (22)" },
    { id: "completo_sin_wa", labelHe: "מלא ללא וואטסאפ (28)", labelEn: "Complete no WA (28)" },
    { id: "completo", labelHe: "מלא + וואטסאפ (29)", labelEn: "Complete + WA (29)" },
    { id: "personalizado", labelHe: "מותאמת אישית", labelEn: "Custom" },
    { id: "cerrada", labelHe: "סגורה", labelEn: "Closed" }
  ];

  function allowedBundlesForMode(mode) {
    var m = canonicalStoreMode(mode);
    if (m === "kosher") return ["kosher"];
    if (m === "kosher_nivut") return ["kosher", "nivut"];
    if (m === "kosher_musica") return ["kosher", "music"];
    if (m === "kosher_nivut_musica") return ["kosher", "nivut", "music"];
    if (m === "completo_sin_wa") return ["kosher", "nivut", "music", "complete"];
    if (m === "completo") return ["kosher", "nivut", "music", "complete", "whatsapp"];
    return [];
  }

  function isAppInModeDefault(item, mode) {
    if (!item || !item.bundle) return false;
    var allowed = allowedBundlesForMode(mode);
    return allowed.indexOf(item.bundle) >= 0;
  }

  function defaultStoreAppsForMode(mode) {
    var allowed = allowedBundlesForMode(mode);
    if (!allowed.length) return [];
    return CATALOG.filter(function (a) { return allowed.indexOf(a.bundle) >= 0; })
      .map(function (a) { return a.packageName; });
  }

  return {
    DEFAULT_INTERNET_APPS: DEFAULT_INTERNET_APPS,
    DEFAULT_HAGEZI_CATEGORIES: DEFAULT_HAGEZI_CATEGORIES,
    DEFAULT_PER_APP_INTERNET_BLOCKED: DEFAULT_PER_APP_INTERNET_BLOCKED,
    DEFAULT_SUSPENDED_PACKAGES: DEFAULT_SUSPENDED_PACKAGES,
    NEVER_OFFERED: NEVER_OFFERED,
    PROFILE_ALIASES: PROFILE_ALIASES,
    STORE_MODE_ALIASES: STORE_MODE_ALIASES,
    PROFILES: PROFILES,
    PROFILE_BY_ID: PROFILE_BY_ID,
    CATEGORIES: CATEGORIES,
    BUNDLE_LABELS: BUNDLE_LABELS,
    CATALOG: CATALOG,
    CATALOG_BY_PKG: CATALOG_BY_PKG,
    RESTRICTION_ITEMS: RESTRICTION_ITEMS,
    SWITCH_ITEMS: SWITCH_ITEMS,
    HAGEZI_CATEGORIES: HAGEZI_CATEGORIES,
    WATERMARK_STYLES: WATERMARK_STYLES,
    WATERMARK_POSITIONS: WATERMARK_POSITIONS,
    WATERMARK_SIZES: WATERMARK_SIZES,
    STORE_MODES: STORE_MODES,
    canonicalProfileId: canonicalProfileId,
    canonicalStoreMode: canonicalStoreMode,
    allowedBundlesForMode: allowedBundlesForMode,
    isAppInModeDefault: isAppInModeDefault,
    defaultStoreAppsForMode: defaultStoreAppsForMode
  };
});
