(function () {
  "use strict";

  var PKG = "org.mikud.app";
  var APP_VERSION = "1.5.0";
  var EXPECTED_APK_SHA256 = "1a1767c17f5171ac01a0d76ce5f04d9d79741fafe9bf18fd72129e6e1a68e920";
  var APK_FETCH_TIMEOUT_MS = 12000;
  var APK_LOCAL_PATH = "./downloads/mikud.apk";
  var APK_FALLBACK_URLS = [
    "https://locksuite.github.io/Mikud/installer/downloads/mikud.apk",
    "https://cdn.jsdelivr.net/gh/Locksuite/Mikud@main/docs/installer/downloads/mikud.apk",
    "https://fastly.jsdelivr.net/gh/Locksuite/Mikud@main/docs/installer/downloads/mikud.apk",
    "https://raw.githubusercontent.com/Locksuite/Mikud/main/docs/installer/downloads/mikud.apk"
  ];
  var ADMIN_COMPONENT = "org.mikud.app/.receiver.MikudAdminReceiver";
  var PRESET_RECEIVER = "org.mikud.app/.receiver.PresetProvisioningReceiver";
  var PRESET_ACTION = "org.mikud.app.action.APPLY_INSTALL_PRESET";
  var PRESET_REMOTE_DIR = "/storage/emulated/0/Android/data/org.mikud.app/files";
  var PRESET_REMOTE_PATH = PRESET_REMOTE_DIR + "/mikud_install_preset.json";
  var A11Y_FULL = "org.mikud.app/org.mikud.app.service.MikudAccessibilityService";
  var LOGIN_ACTIVITY = "org.mikud.app/.ui.auth.LoginActivity";
  var REMOTE_TMP_APK = "/data/local/tmp/mikud.apk";
  var SETUP_HELPER_PATH = "/data/local/tmp/.mikud_setup_helper.dex";
  var ON_DEVICE_SNAPSHOT_PATH = "/data/local/tmp/.mikud_authgate";
  var SETUP_COMPAT_URL = "./setup-compat.json";
  var SETUP_COMPAT_TIMEOUT_MS = 2500;
  var LS_DISABLED_KEY = "mikud_disabled_packages";
  var LS_SETUP_TOUCHED_KEY = "mikud_setup_state_touched";
  var POLL_INTERVAL_MS = 3000;
  var BypassLogic = window.MikudBypassLogic;
  var SetupHelperDex = window.MikudSetupHelperDex;
  var PresetCodec = window.MikudPresetCodec || null;

  var state = {
    lang: window.MikudI18n.detectLang(),
    adb: null,
    transport: null,
    deviceSerial: "",
    lastDeviceSerial: "",
    lastVendorId: null,
    lastProductId: null,
    apkBlob: null,
    apkName: "",
    apkSha256: "",
    apkSource: "", // "" | "builtin" | "custom"
    apkLoadState: "idle", // "idle" | "loading" | "ready" | "error"
    apkFetchPromise: null,
    apkProgressListener: null,
    apkSelectionSeq: 0,
    meta: null,
    setupCompatConfig: null,
    setupStateTouched: false,
    disabledPackages: [],
    ownerState: "unknown", // unknown | none | ours | other
    ownerValue: "",
    extraUsers: [],
    accounts: [],
    busy: false,
    pollTimer: null,
    pollEnabled: true,
    wasWaitingForAccounts: false,
    autoAdvancing: false,
    installMode: "standard", // "standard" | "preset"
    loadedPreset: null, // { json, obj, summary }
    presetFromHandoff: false,
    lastPresetResult: null, // { ok, presetName, pinStatus, error }
    logEntries: [],
    adbQueue: Promise.resolve()
  };

  var $ = function (id) { return document.getElementById(id); };

  function t(key, vars) {
    return window.MikudI18n.t(state.lang, key, vars);
  }

  function maskText(s) {
    var out = String(s == null ? "" : s);
    out = out.replace(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, "[email]");
    if (state.deviceSerial && state.deviceSerial.length > 4) {
      var tail = state.deviceSerial.slice(-4);
      out = out.split(state.deviceSerial).join("***" + tail);
    }
    return out;
  }

  function log(msg, level) {
    var ts = new Date().toISOString().slice(11, 19);
    var safe = maskText(msg);
    state.logEntries.push("[" + ts + "] " + safe);
    var box = $("log-box");
    var span = document.createElement("div");
    if (level === "err") span.className = "log-err";
    else if (level === "ok") span.className = "log-ok";
    else if (level === "warn") span.className = "log-warn";
    span.textContent = "[" + ts + "] " + safe;
    box.appendChild(span);
    box.scrollTop = box.scrollHeight;
  }

  function setText(id, key, vars) {
    var el = $(id);
    if (el) el.textContent = t(key, vars);
  }

  function applyLang() {
    var root = document.documentElement;
    root.setAttribute("lang", state.lang);
    root.setAttribute("dir", t("dir"));
    document.title = t("pageTitle");

    var map = {
      "txt-brand": "brand",
      "txt-nav-back": "navBack",
      "lang-toggle": "langToggle",
      "txt-hero-title": "heroTitle",
      "txt-hero-lead": "heroLead",
      "txt-privacy-pill": "privacyPill",
      "btn-download-apk": "btnDownloadApk",
      "txt-webusb-title": "webusbWarnTitle",
      "txt-webusb-body": "webusbWarnBody",
      "txt-step1-title": "step1Title",
      "txt-apk-adv-summary": "apkAdvSummary",
      "txt-apk-adv-desc": "apkAdvDesc",
      "btn-fallback-dl-local": "btnFallbackDlLocal",
      "btn-fallback-dl-gh": "btnFallbackDlGh",
      "txt-apk-drop-title": "apkDropTitle",
      "txt-apk-drop-sub": "apkDropSub",
      "btn-load-url": "apkLoadUrl",
      "txt-apk-default-hint": "apkDefaultHint",
      "txt-adb-close-hint": "adbCloseHint",
      "btn-connect": "btnConnect",
      "btn-disconnect": "btnDisconnect",
      "btn-rescan": "btnRescan",
      "txt-step2-title": "step2Title",
      "txt-oem-xiaomi-title": "oemXiaomiTitle",
      "txt-oem-xiaomi-body": "oemXiaomiBody",
      "txt-oem-samsung-title": "oemSamsungTitle",
      "txt-oem-samsung-body": "oemSamsungBody",
      "txt-oem-generic-title": "oemGenericTitle",
      "txt-oem-generic-body": "oemGenericBody",
      "txt-aapm-title": "aapmTitle",
      "txt-aapm-body": "aapmBody",
      "txt-bypass-data-note": "bypassDataNote",
      "btn-open-accounts": "btnOpenAccounts",
      "txt-auto-advance": "autoAdvanceLabel",
      "txt-step3-title": "step3Title",
      "txt-hc-title": "hcTitle",
      "txt-log-title": "logTitle",
      "btn-emergency-rescue": "btnEmergencyRescue",
      "btn-log-rescue": "btnLogRescue",
      "btn-copy-log": "btnCopyLog",
      "btn-clear-log": "btnClearLog",
      "txt-nav-presets": "navPresets",
      "txt-nav-installer": "navInstaller",
      "txt-mode-title": "modeTitle",
      "txt-mode-std-title": "modeStdTitle",
      "txt-mode-std-desc": "modeStdDesc",
      "txt-mode-preset-title": "modePresetTitle",
      "txt-mode-preset-desc": "modePresetDesc",
      "txt-preset-handoff-title": "presetHandoffTitle",
      "txt-preset-drop-title": "presetDropTitle",
      "txt-preset-drop-sub": "presetDropSub",
      "btn-preset-clear": "presetClear",
      "txt-link-build-preset": "linkBuildPreset",
      "txt-usb-guide-summary": "usbGuideSummary",
      "txt-usb-tip-1": "usbTip1",
      "txt-usb-tip-2": "usbTip2",
      "txt-usb-tip-3": "usbTip3",
      "txt-footer": "footer"
    };
    root.setAttribute("data-lang", state.lang);
    Object.keys(map).forEach(function (id) { setText(id, map[id]); });

    var dark = root.getAttribute("data-theme") === "dark";
    if ($("icon-moon")) $("icon-moon").classList.toggle("hidden", dark);
    if ($("icon-sun")) $("icon-sun").classList.toggle("hidden", !dark);

    var toggle = $("lang-toggle");
    if (toggle) {
      toggle.setAttribute("aria-label", t("langToggleAria"));
      toggle.setAttribute("lang", state.lang === "he" ? "en" : "he");
    }

    renderApkInfo();
    renderPresetPanel();
    renderConnectionState();
    renderRescueBanner();
    renderPreflight();
    updateInstallButton();
  }

  function renderApkInfo() {
    var pill = $("apk-ready-pill");
    var box = $("apk-info");
    if (pill) {
      if (state.apkLoadState === "ready" && state.apkBlob) {
        var mbReady = (state.apkBlob.size / (1024 * 1024)).toFixed(2);
        pill.className = "pill ok";
        pill.textContent = state.apkSource === "custom"
          ? t("apkPillReadyCustom", { name: state.apkName, mb: mbReady })
          : t("apkPillReady", { mb: mbReady });
      } else if (state.apkLoadState === "error") {
        pill.className = "pill warn";
        pill.textContent = t("apkPillFallback");
      } else {
        pill.className = "pill loading";
        pill.textContent = t("apkPillLoading");
      }
    }
    if (!box) return;
    if (!state.apkBlob) {
      box.classList.add("hidden");
      return;
    }
    var mb = (state.apkBlob.size / (1024 * 1024)).toFixed(2);
    var lines = [t("apkLoaded", { name: state.apkName, mb: mb })];
    if (state.apkSha256) {
      lines.push(t("apkShaLabel") + ": " + state.apkSha256);
      if (state.apkSha256.toLowerCase() === EXPECTED_APK_SHA256) {
        lines.push("✓ " + t("apkVerifiedBadge"));
      }
    }
    box.textContent = lines.join("\n");
    box.classList.remove("hidden");
  }

  function setApkError(msg) {
    var el = $("apk-error");
    if (!el) return;
    if (!msg) {
      el.classList.add("hidden");
      el.textContent = "";
    } else {
      el.textContent = msg;
      el.classList.remove("hidden");
    }
  }

  async function computeSha256Hex(blob) {
    if (!window.crypto || !window.crypto.subtle) return "";
    var buf = await blob.arrayBuffer();
    var digest = await window.crypto.subtle.digest("SHA-256", buf);
    var arr = new Uint8Array(digest);
    var hex = "";
    for (var i = 0; i < arr.length; i++) {
      hex += arr[i].toString(16).padStart(2, "0");
    }
    return hex;
  }

  async function isValidApkBlob(blob) {
    if (!blob || blob.size < 1000000) return false;
    var header = new Uint8Array(await blob.slice(0, 4).arrayBuffer());
    return header.length === 4 &&
      header[0] === 0x50 &&
      header[1] === 0x4b &&
      header[2] === 0x03 &&
      header[3] === 0x04;
  }

  async function fetchWithTimeout(url, options, timeoutMs) {
    var controller = new AbortController();
    var timer = setTimeout(function () { controller.abort(); }, timeoutMs || APK_FETCH_TIMEOUT_MS);
    try {
      var opts = Object.assign({}, options || {}, { signal: controller.signal });
      return await fetch(url, opts);
    } finally {
      clearTimeout(timer);
    }
  }

  async function downloadStreamWithProgress(resp, onProgress) {
    if (!resp.body || !resp.body.getReader) {
      var directBlob = await resp.blob();
      if (onProgress) onProgress(directBlob.size, directBlob.size);
      return directBlob;
    }
    var reader = resp.body.getReader();
    var lenHeader = resp.headers.get("Content-Length");
    var total = lenHeader ? parseInt(lenHeader, 10) : 0;
    var received = 0;
    var chunks = [];
    while (true) {
      var part = await reader.read();
      if (part.done) break;
      chunks.push(part.value);
      received += part.value.length;
      if (onProgress) onProgress(received, total);
    }
    return new Blob(chunks, { type: "application/vnd.android.package-archive" });
  }

  async function setApkBlob(blob, name, source) {
    setApkError("");
    try {
      if (!(await isValidApkBlob(blob))) {
        throw new Error("Invalid APK file (too small or missing ZIP/APK header)");
      }
      var hash = await computeSha256Hex(blob);
      state.apkBlob = blob;
      state.apkName = name || "mikud.apk";
      state.apkSha256 = hash;
      state.apkSource = source || "custom";
      state.apkLoadState = "ready";
      renderApkInfo();
      updateInstallButton();
      log("APK ready: " + state.apkName + " (" + (blob.size / 1048576).toFixed(2) + " MB)" +
        (hash ? " SHA-256=" + hash : ""), "ok");
      return true;
    } catch (e) {
      setApkError(String(e.message || e));
      log("APK validation failed: " + (e.message || e), "warn");
      return false;
    }
  }

  function buildApkSources() {
    var sources = [];
    var seen = {};
    function add(url, label) {
      if (!url) return;
      var norm = url.split("?")[0];
      if (seen[norm]) return;
      seen[norm] = true;
      sources.push({ url: url, label: label });
    }

    if (window.location.protocol !== "file:") {
      try {
        var resolvedLocal = new URL(APK_LOCAL_PATH, window.location.href).href;
        add(resolvedLocal, "Same-origin (v" + APP_VERSION + ")");
      } catch (e) {
        add(APK_LOCAL_PATH, "Same-origin (v" + APP_VERSION + ")");
      }
    }

    for (var i = 0; i < APK_FALLBACK_URLS.length; i++) {
      add(APK_FALLBACK_URLS[i], "Mirror " + (i + 1));
    }
    return sources;
  }

  async function fetchApkBlobWithFallbacks(silentOnFail) {
    var startSeq = state.apkSelectionSeq;
    state.apkLoadState = "loading";
    renderApkInfo();

    var sources = buildApkSources();
    for (var i = 0; i < sources.length; i++) {
      if (state.apkSelectionSeq !== startSeq && state.apkBlob) {
        return state.apkBlob;
      }
      var src = sources[i];
      try {
        log("Fetching built-in APK from " + src.label + "...");
        var res = await fetchWithTimeout(src.url, { cache: "no-store" }, APK_FETCH_TIMEOUT_MS);
        if (!res.ok) {
          log("APK fetch HTTP " + res.status + " from " + src.label, "warn");
          continue;
        }
        var ctype = (res.headers.get("Content-Type") || "").toLowerCase();
        if (ctype.indexOf("text/html") >= 0) {
          log("Rejected HTML response from " + src.label, "warn");
          continue;
        }
        var blob = await downloadStreamWithProgress(res, function (received, total) {
          if (state.apkProgressListener) state.apkProgressListener(received, total);
        });
        if (!(await isValidApkBlob(blob))) {
          log("Rejected invalid/incomplete APK from " + src.label, "warn");
          continue;
        }
        if (state.apkSelectionSeq !== startSeq && state.apkBlob) {
          return state.apkBlob;
        }
        var ok = await setApkBlob(blob, "mikud.apk", "builtin");
        if (ok) return state.apkBlob;
      } catch (e) {
        log("APK fetch failed from " + src.label + ": " + (e.message || e), "warn");
      }
    }

    if (state.apkSelectionSeq !== startSeq && state.apkBlob) {
      return state.apkBlob;
    }

    state.apkLoadState = "error";
    renderApkInfo();
    var adv = $("apk-advanced-details");
    if (adv) adv.open = true;
    setApkError(t("apkAutoFail"));
    if (!silentOnFail) throw new Error(t("apkAutoFail"));
    return null;
  }

  function preloadBuiltInApk() {
    if (state.apkBlob) return Promise.resolve(state.apkBlob);
    if (state.apkFetchPromise) return state.apkFetchPromise;
    var p = fetchApkBlobWithFallbacks(true).finally(function () {
      if (state.apkFetchPromise === p) state.apkFetchPromise = null;
    });
    state.apkFetchPromise = p;
    return p;
  }

  async function ensureApkReady(onProgress) {
    if (state.apkBlob) return state.apkBlob;
    state.apkProgressListener = typeof onProgress === "function" ? onProgress : null;
    try {
      if (state.apkFetchPromise) {
        await state.apkFetchPromise;
      }
      if (!state.apkBlob) {
        var p = fetchApkBlobWithFallbacks(false).finally(function () {
          if (state.apkFetchPromise === p) state.apkFetchPromise = null;
        });
        state.apkFetchPromise = p;
        await p;
      }
      if (!state.apkBlob) throw new Error(t("apkAutoFail"));
      return state.apkBlob;
    } finally {
      state.apkProgressListener = null;
    }
  }

  async function loadApkFromUrl(url) {
    setApkError("");
    if (!url) return;
    log("Fetching APK from " + url);
    try {
      var res = await fetchWithTimeout(url, { cache: "no-store" }, APK_FETCH_TIMEOUT_MS);
      if (!res.ok) throw new Error("HTTP " + res.status);
      var ctype = (res.headers.get("Content-Type") || "").toLowerCase();
      if (ctype.indexOf("text/html") >= 0) throw new Error("HTML response received");
      var blob = await downloadStreamWithProgress(res, null);
      if (!(await isValidApkBlob(blob))) throw new Error("invalid or incomplete APK");
      state.apkSelectionSeq++;
      var parts = url.split("?")[0].split("/");
      await setApkBlob(blob, parts[parts.length - 1] || "mikud.apk", "custom");
    } catch (e) {
      setApkError(t("apkLoadFail", { url: url, err: String(e.message || e) }));
      log("APK fetch failed: " + (e.message || e), "warn");
    }
  }

  function renderConnectionState() {
    var badge = $("conn-badge");
    var btnConn = $("btn-connect");
    var btnDisc = $("btn-disconnect");
    var btnRescan = $("btn-rescan");
    var metaBox = $("device-meta");

    if (state.adb) {
      badge.textContent = t("statusConnected");
      badge.className = "status-badge ok";
      btnConn.classList.add("hidden");
      btnDisc.classList.remove("hidden");
      btnRescan.classList.remove("hidden");
      if (state.meta) {
        metaBox.textContent = t("deviceInfo", state.meta);
        metaBox.classList.remove("hidden");
      }
    } else {
      badge.textContent = t("statusDisconnected");
      badge.className = "status-badge";
      btnConn.classList.remove("hidden");
      btnDisc.classList.add("hidden");
      btnRescan.classList.add("hidden");
      metaBox.classList.add("hidden");
      highlightOem("");
    }
  }

  function highlightOem(mfg) {
    var m = (mfg || "").toLowerCase();
    $("oem-xiaomi").classList.toggle("active", /xiaomi|redmi|poco/.test(m));
    $("oem-samsung").classList.toggle("active", /samsung/.test(m));
    $("oem-generic").classList.toggle("active", !!m && !/xiaomi|redmi|poco|samsung/.test(m));
  }

  function enqueueAdb(fn) {
    var p = state.adbQueue.then(fn, fn);
    state.adbQueue = p.catch(function () {});
    return p;
  }

  async function readAllStreamText(stream) {
    var decoder = new TextDecoder("utf-8", { fatal: false });
    var out = "";
    try {
      while (true) {
        var res = await stream.receive();
        if (!res) break;
        if (res.cmd === "WRTE") {
          if (res.data) out += decoder.decode(res.data, { stream: true });
          await stream.send("OKAY");
        } else if (res.cmd === "CLSE") {
          break;
        }
      }
      out += decoder.decode();
    } catch (e) {
      // Stream ended
    }
    try { await stream.close(); } catch (e) {}
    return out;
  }

  function sleep(ms) {
    return new Promise(function (resolve) { setTimeout(resolve, ms); });
  }

  function isUsbTransferError(err) {
    var msg = String((err && err.message) || err || "");
    return /transferOut|transferIn|NetworkError|disconnected|NotFoundError|InvalidStateError|Not connected|closed/i.test(msg);
  }

  function withTimeout(promise, timeoutMs, label) {
    var timer = null;
    var timeoutPromise = new Promise(function (_, reject) {
      timer = setTimeout(function () {
        reject(new Error("Timeout (" + label + ")"));
      }, timeoutMs);
    });
    return Promise.race([promise, timeoutPromise]).finally(function () {
      if (timer) clearTimeout(timer);
    });
  }

  function shell(cmd, timeoutMs) {
    if (!state.adb) return Promise.reject(new Error("Not connected"));
    return enqueueAdb(async function () {
      if (!state.adb) throw new Error("Not connected");
      var run = async function () {
        var stream = await state.adb.shell(cmd);
        return await readAllStreamText(stream);
      };
      return await withTimeout(run(), timeoutMs || 20000, "shell");
    });
  }

  async function loadSetupCompatConfig() {
    if (typeof fetch !== "function") return null;
    if (window.location && window.location.protocol === "file:") return null;
    var url = SETUP_COMPAT_URL + "?t=" + Date.now();
    try {
      var res = await fetchWithTimeout(url, { cache: "no-store" }, SETUP_COMPAT_TIMEOUT_MS);
      if (!res || !res.ok) return null;
      var data = await res.json();
      if (!data || typeof data !== "object" || Array.isArray(data)) return null;
      return data;
    } catch (e) {
      return null;
    }
  }

  function markSetupStateTouched(touched) {
    state.setupStateTouched = Boolean(touched);
    try {
      if (state.setupStateTouched) window.localStorage.setItem(LS_SETUP_TOUCHED_KEY, "1");
      else window.localStorage.removeItem(LS_SETUP_TOUCHED_KEY);
    } catch (e) {}
    renderRescueBanner();
  }

  function saveDisabledPackages() {
    try {
      if (state.disabledPackages.length > 0) {
        window.localStorage.setItem(LS_DISABLED_KEY, JSON.stringify(state.disabledPackages));
      } else {
        window.localStorage.removeItem(LS_DISABLED_KEY);
      }
    } catch (e) {}
    renderRescueBanner();
  }

  function restoreLocalRecoveryState() {
    try {
      state.setupStateTouched = window.localStorage.getItem(LS_SETUP_TOUCHED_KEY) === "1";
      var raw = window.localStorage.getItem(LS_DISABLED_KEY);
      if (raw) {
        var parsed = JSON.parse(raw);
        if (Array.isArray(parsed)) {
          state.disabledPackages = parsed.filter(function (p) {
            return typeof p === "string" && BypassLogic.VALID_PKG_RE.test(p);
          });
        }
      }
    } catch (e) {}
  }

  function renderRescueBanner() {
    var banner = $("rescue-banner");
    var titleEl = $("rescue-title");
    var descEl = $("rescue-desc");
    var logBtn = $("btn-log-rescue");
    if (logBtn) logBtn.disabled = !state.adb || state.busy;
    if (!banner) return;

    var count = state.disabledPackages.length;
    var touched = Boolean(state.setupStateTouched);
    if (count === 0 && !touched) {
      banner.classList.add("hidden");
      return;
    }
    if (count > 0 && touched) {
      if (titleEl) titleEl.textContent = t("rescueTitleBoth", { count: count });
      if (descEl) descEl.textContent = t("rescueDescBoth");
    } else if (touched) {
      if (titleEl) titleEl.textContent = t("rescueTitleSetup");
      if (descEl) descEl.textContent = t("rescueDescSetup");
    } else {
      if (titleEl) titleEl.textContent = t("rescueTitlePkgs", { count: count });
      if (descEl) descEl.textContent = t("rescueDescPkgs");
    }
    banner.classList.remove("hidden");
  }

  function getBypassCapability() {
    var sdk = state.meta ? (parseInt(state.meta.sdk, 10) || 0) : 0;
    var patch = state.meta ? (state.meta.patch || "") : "";
    var mfr = state.meta ? (state.meta.mfg || "") : "";
    var isCvePatched = BypassLogic.isCve202548633Patched(sdk, patch);
    var compat = BypassLogic.evaluateSetupStateCompatibility({
      sdkVersion: sdk,
      securityPatch: patch,
      manufacturer: mfr,
      compatConfig: state.setupCompatConfig
    });
    var canLevel3 = sdk > 0 && !isCvePatched && sdk <= 33;
    return {
      sdk: sdk,
      patch: patch,
      mfr: mfr,
      isCvePatched: isCvePatched,
      setupCompat: compat,
      canLevel3: canLevel3,
      canFastBypass: compat.allowed || canLevel3
    };
  }

  async function pushApk(blob, remotePath, onProgress) {
    if (!state.adb) throw new Error("Not connected");
    return enqueueAdb(async function () {
      var stream = await state.adb.sync();
      try {
        await stream.push(blob, remotePath, 0o100644, onProgress);
      } finally {
        try { await stream.quit(); } catch (e) {}
        try { await stream.close(); } catch (e) {}
      }
    });
  }

  async function pushBytes(uint8, remotePath, mode) {
    if (!state.adb) throw new Error("Not connected");
    var blob = new Blob([uint8], { type: "application/octet-stream" });
    return enqueueAdb(async function () {
      var stream = await state.adb.sync();
      try {
        await stream.push(blob, remotePath, mode || 0o100644);
      } finally {
        try { await stream.quit(); } catch (e) {}
        try { await stream.close(); } catch (e) {}
      }
    });
  }

  async function readDeviceSnapshot() {
    try {
      var out = await shell("cat " + ON_DEVICE_SNAPSHOT_PATH + " 2>/dev/null || true", 8000);
      return String(out || "").split(/\r?\n/).map(function (s) { return s.trim(); }).filter(function (p) {
        return BypassLogic.VALID_PKG_RE.test(p);
      });
    } catch (e) {
      return [];
    }
  }

  async function writeDeviceSnapshot(pkgs) {
    var safe = (pkgs || []).filter(function (p) { return typeof p === "string" && BypassLogic.VALID_PKG_RE.test(p); });
    if (safe.length === 0) {
      await removeDeviceSnapshot();
      return;
    }
    var args = safe.map(function (p) { return "'" + p + "'"; }).join(" ");
    try {
      await shell("printf '%s\\n' " + args + " > '" + ON_DEVICE_SNAPSHOT_PATH + "'", 8000);
    } catch (e) {}
  }

  async function removeDeviceSnapshot() {
    try {
      await shell("rm -f '" + ON_DEVICE_SNAPSHOT_PATH + "' 2>/dev/null || true", 8000);
    } catch (e) {}
  }

  async function restoreDisabledPackages(silent) {
    if (!state.adb) return { restored: [], failed: state.disabledPackages.slice() };
    restoreLocalRecoveryState();
    var onDevice = await readDeviceSnapshot();
    var seen = {};
    var all = [];
    state.disabledPackages.concat(onDevice).forEach(function (p) {
      if (p && BypassLogic.VALID_PKG_RE.test(p) && !seen[p]) {
        seen[p] = true;
        all.push(p);
      }
    });
    if (all.length === 0) {
      await removeDeviceSnapshot();
      state.disabledPackages = [];
      saveDisabledPackages();
      return { restored: [], failed: [] };
    }
    if (!silent) log(t("restoringServices") + " (" + all.length + ")");
    for (var i = 0; i < all.length; i++) {
      try {
        await shell("pm enable --user 0 " + all[i] + " 2>/dev/null || true", 12000);
      } catch (e) {}
    }
    var disabledNow = {};
    try {
      var dOut = await shell("pm list packages --user 0 -d", 12000);
      disabledNow = BypassLogic.parsePackageListOutput(dOut);
    } catch (e) {}
    var restored = [];
    var failed = [];
    for (var j = 0; j < all.length; j++) {
      if (disabledNow[all[j]]) failed.push(all[j]);
      else restored.push(all[j]);
    }
    state.disabledPackages = failed;
    saveDisabledPackages();
    if (failed.length === 0) {
      await removeDeviceSnapshot();
    } else {
      await writeDeviceSnapshot(failed);
    }
    if (!silent) log("Restored " + restored.length + "/" + all.length + " services.", failed.length ? "warn" : "ok");
    return { restored: restored, failed: failed };
  }

  function parseUsers(raw) {
    return BypassLogic.parseUsersOutput(raw).secondaryUsers;
  }

  function parseAccounts(raw) {
    return BypassLogic.parseActiveAccounts(raw);
  }

  var KNOWN_SYSTEM_ADMINS = [
    "android",
    "com.google.android.gms",
    "com.samsung.android.kgclient",
    "com.sec.enterprise.knox.cloudmdm.smdms",
    "com.samsung.android.knox.containercore",
    "com.sec.knox.kccagent",
    "com.google.android.apps.work.oobconfig"
  ];

  function parseDpmListOwners(raw) {
    var lines = String(raw || "").split(/\r?\n/);
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i].trim();
      if (!/\bDevice\s*Owner\b/i.test(line)) continue;
      var m = line.match(/admin=([^\s,]+)/i) ||
        line.match(/ComponentInfo\{([^}]+)\}/i) ||
        line.match(/package(?:Name)?=([^\s,]+)/i);
      if (!m || !m[1]) continue;
      var pkg = m[1].trim().split("/")[0].trim();
      if (!pkg || pkg.toLowerCase() === "null" || pkg.toLowerCase() === "none") continue;
      if (pkg === PKG) return { state: "ours", value: PKG };
      return { state: "other", value: pkg };
    }
    return { state: "none", value: "" };
  }

  function parseDevicePolicyDump(raw) {
    var text = String(raw || "");
    var sectionRe = /(?:^|\r?\n)\s*Device Owner(?:\s*\([^)]*\))?:\s*([^\r\n]*)([\s\S]*?)(?=(?:\r?\n\s{0,2}[A-Z][A-Za-z0-9_\s]+(?:\([^)]*\))?:)|$)/i;
    var match = text.match(sectionRe);
    if (!match) return { state: "none", value: "" };
    var headerValue = (match[1] || "").trim();
    var lowerHeader = headerValue.toLowerCase();
    if (lowerHeader === "null" || lowerHeader === "none" || headerValue === "-1") {
      return { state: "none", value: "" };
    }
    var section = (headerValue + "\n" + (match[2] || "")).trim();
    if (!section) return { state: "none", value: "" };
    var m = section.match(/admin=ComponentInfo\{([^}]+)\}/i) ||
      section.match(/ComponentInfo\{([^}]+)\}/i) ||
      section.match(/package(?:Name)?=([^\s\r\n,]+)/i);
    if (!m || !m[1]) return { state: "none", value: "" };
    var pkg = m[1].trim().split("/")[0].trim();
    if (!pkg || pkg.toLowerCase() === "null" || pkg.toLowerCase() === "none") {
      return { state: "none", value: "" };
    }
    if (KNOWN_SYSTEM_ADMINS.indexOf(pkg) >= 0) return { state: "none", value: "" };
    if (pkg === PKG) return { state: "ours", value: PKG };
    return { state: "other", value: pkg };
  }

  function parseOwners(raw) {
    var text = String(raw || "");
    var splitIdx = text.indexOf("__DPM_SPLIT__");
    if (splitIdx >= 0) {
      var listPart = text.slice(0, splitIdx);
      var dumpPart = text.slice(splitIdx + "__DPM_SPLIT__".length);
      var fromList = parseDpmListOwners(listPart);
      if (fromList.state !== "none") return fromList;
      return parseDevicePolicyDump(dumpPart);
    }
    var direct = parseDpmListOwners(text);
    if (direct.state !== "none") return direct;
    return parseDevicePolicyDump(text);
  }

  async function queryDeviceOwner() {
    var raw = await shell("dpm list-owners 2>/dev/null; echo __DPM_SPLIT__; dumpsys device_policy 2>/dev/null", 20000);
    return parseOwners(raw);
  }

  function renderPreflight() {
    var ownerEl = $("chk-owner");
    var usersEl = $("chk-users");
    var acctEl = $("chk-accounts");
    var btnOpenAcct = $("btn-open-accounts");
    var btnTogglePoll = $("btn-toggle-poll");
    var pollStatus = $("poll-status");
    var autoRow = $("auto-advance-row");
    var aapmBox = $("aapm-warning");
    var bypassBox = $("bypass-box");
    var bypassTitle = $("bypass-box-title");
    var bypassBody = $("bypass-box-body");
    var logRescueBtn = $("btn-log-rescue");

    if (logRescueBtn) logRescueBtn.disabled = !state.adb || state.busy;

    if (!state.adb) {
      ownerEl.className = "check-item";
      ownerEl.textContent = "—";
      usersEl.className = "check-item";
      usersEl.textContent = "—";
      acctEl.className = "check-item";
      acctEl.textContent = "—";
      btnOpenAcct.classList.add("hidden");
      btnTogglePoll.classList.add("hidden");
      pollStatus.classList.add("hidden");
      autoRow.classList.add("hidden");
      if (aapmBox) aapmBox.classList.add("hidden");
      if (bypassBox) bypassBox.classList.add("hidden");
      return;
    }

    var cap = getBypassCapability();
    if (aapmBox) {
      aapmBox.classList.toggle("hidden", cap.sdk < 36);
    }

    if (state.ownerState === "none") {
      ownerEl.className = "check-item ok";
      ownerEl.textContent = "✓ " + t("ownerNone");
    } else if (state.ownerState === "ours") {
      ownerEl.className = "check-item ok";
      ownerEl.textContent = "✓ " + t("ownerOurs");
    } else if (state.ownerState === "other") {
      ownerEl.className = "check-item err";
      ownerEl.textContent = "✗ " + t("ownerOther", { owner: state.ownerValue });
    } else {
      ownerEl.className = "check-item";
      ownerEl.textContent = t("ownerChecking");
    }

    usersEl.innerHTML = "";
    if (state.extraUsers.length === 0) {
      usersEl.className = "check-item ok";
      usersEl.textContent = "✓ " + t("usersOk");
    } else {
      usersEl.className = "check-item warn";
      var label = state.extraUsers.map(function (u) {
        return u.name + " (id " + u.id + ")";
      }).join(", ");
      var txt = document.createElement("div");
      txt.textContent = "⚠ " + t("usersWarn", { list: label });
      usersEl.appendChild(txt);

      if (state.ownerState !== "ours") {
        var actions = document.createElement("div");
        actions.className = "user-actions";
        state.extraUsers.forEach(function (u) {
          var b = document.createElement("button");
          b.type = "button";
          b.className = "btn danger small";
          b.textContent = t("btnRemoveUser", { id: u.id });
          b.addEventListener("click", function () { removeExtraUser(u.id); });
          actions.appendChild(b);
        });
        usersEl.appendChild(actions);
      }
    }

    if (state.accounts.length === 0) {
      acctEl.className = "check-item ok";
      acctEl.textContent = "✓ " + t("accountsOk");
    } else {
      acctEl.className = "check-item warn";
      var listText = state.accounts.map(function (a) { return a.label; }).join(", ");
      acctEl.textContent = "⚠ " + t("accountsWarn", { count: state.accounts.length, list: listText });
    }

    var showBypassBox = state.ownerState === "none" && state.extraUsers.length === 0 && state.accounts.length > 0;
    if (bypassBox) {
      if (!showBypassBox) {
        bypassBox.classList.add("hidden");
      } else {
        if (cap.setupCompat.allowed) {
          bypassBox.className = "alert ok";
          if (bypassTitle) bypassTitle.textContent = t("bypassSetupTitle");
          if (bypassBody) bypassBody.textContent = t("bypassSetupBody");
        } else if (cap.canLevel3) {
          bypassBox.className = "alert";
          if (bypassTitle) bypassTitle.textContent = t("bypassLegacyTitle");
          if (bypassBody) bypassBody.textContent = t("bypassLegacyBody");
        } else {
          bypassBox.className = "alert warn";
          if (bypassTitle) bypassTitle.textContent = t("bypassBlockedTitle");
          if (bypassBody) bypassBody.textContent = t("bypassBlockedBody", { reason: cap.setupCompat.reason });
        }
        bypassBox.classList.remove("hidden");
      }
    }

    var needsWait = state.ownerState === "none" && (state.accounts.length > 0 || state.extraUsers.length > 0);
    btnOpenAcct.classList.toggle("hidden", state.ownerState !== "none");
    btnTogglePoll.classList.toggle("hidden", !needsWait);
    pollStatus.classList.toggle("hidden", !needsWait);
    autoRow.classList.toggle("hidden", !needsWait);
    if (needsWait) {
      btnTogglePoll.textContent = state.pollEnabled ? t("btnPausePoll") : t("btnResumePoll");
      pollStatus.textContent = state.pollEnabled ? t("pollingOn") : t("pollingOff");
    }
  }

  function renderPresetPanel() {
    var btnStd = $("mode-btn-standard");
    var btnPre = $("mode-btn-preset");
    var panel = $("preset-panel");
    var handoffBanner = $("preset-handoff-banner");
    var sumCard = $("preset-summary-card");
    var sumName = $("preset-sum-name");
    var sumPills = $("preset-sum-pills");
    var dropzone = $("preset-dropzone");
    if (!btnStd || !btnPre || !panel) return;

    var isPreset = state.installMode === "preset";
    btnStd.classList.toggle("active", !isPreset);
    btnPre.classList.toggle("active", isPreset);
    panel.classList.toggle("hidden", !isPreset);

    if (handoffBanner) {
      handoffBanner.classList.toggle("hidden", !(isPreset && state.loadedPreset && state.presetFromHandoff));
    }
    if (state.loadedPreset && state.loadedPreset.summary) {
      var s = state.loadedPreset.summary;
      if (sumCard) sumCard.classList.remove("hidden");
      if (dropzone) dropzone.classList.add("hidden");
      if (sumName) sumName.textContent = s.presetName;
      if (sumPills) {
        sumPills.innerHTML = "";
        var badges = [
          "HMAC ✓",
          s.masterProfileId || s.networkMode,
          s.storeMode + " (" + s.storeCount + ")",
          s.activeRestrictions + " locks",
          s.hasAdminPin ? "PIN: PBKDF2" : "PIN: ask on phone"
        ];
        badges.forEach(function (label) {
          var sp = document.createElement("span");
          sp.className = "mk-pill mk-pill-acc";
          sp.textContent = label;
          sumPills.appendChild(sp);
        });
      }
    } else {
      if (sumCard) sumCard.classList.add("hidden");
      if (dropzone) dropzone.classList.remove("hidden");
    }
  }

  function loadPresetFromText(jsonText, fromHandoff) {
    var errEl = $("preset-error");
    if (errEl) { errEl.classList.add("hidden"); errEl.textContent = ""; }
    if (!PresetCodec) {
      if (errEl) { errEl.textContent = t("presetInvalid", { reason: "codec_missing" }); errEl.classList.remove("hidden"); }
      return false;
    }
    try {
      var obj = JSON.parse(String(jsonText));
      var check = PresetCodec.verifyPresetObject(obj);
      if (!check.valid) {
        state.loadedPreset = null;
        if (errEl) { errEl.textContent = t("presetInvalid", { reason: check.reason }); errEl.classList.remove("hidden"); }
        renderPresetPanel();
        updateInstallButton();
        return false;
      }
      state.loadedPreset = { json: JSON.stringify(obj), obj: obj, summary: check.summary };
      state.presetFromHandoff = Boolean(fromHandoff);
      state.installMode = "preset";
      renderPresetPanel();
      updateInstallButton();
      log("Loaded verified preset: " + check.summary.presetName + " (PIN=" + (check.summary.hasAdminPin ? "PBKDF2" : "none") + ")", "ok");
      return true;
    } catch (e) {
      state.loadedPreset = null;
      if (errEl) { errEl.textContent = t("presetInvalid", { reason: "bad_json" }); errEl.classList.remove("hidden"); }
      renderPresetPanel();
      updateInstallButton();
      return false;
    }
  }

  async function applyLoadedPresetOnDevice(preset) {
    if (!preset || !preset.json || !PresetCodec) return null;
    setInstallStatus(t("applyingPreset"), "");
    log("Applying custom preset via PresetProvisioningReceiver...");
    var b64 = PresetCodec.utf8ToBase64(preset.json);
    var out = "";
    if (b64.length <= 58000) {
      var cmd = "am broadcast -n " + PRESET_RECEIVER + " -a " + PRESET_ACTION +
        " -f 32 --es preset_b64 '" + b64 + "'";
      out = await shell(cmd, 45000);
    } else {
      var utf8Bytes = PresetCodec.utf8ToBytes(preset.json);
      var shaHex = PresetCodec.sha256Hex(utf8Bytes);
      await shell("mkdir -p '" + PRESET_REMOTE_DIR + "'", 10000);
      await pushBytes(utf8Bytes, PRESET_REMOTE_PATH, 0o100644);
      var fileCmd = "am broadcast -n " + PRESET_RECEIVER + " -a " + PRESET_ACTION +
        " -f 32 --es preset_path '" + PRESET_REMOTE_PATH + "' --es preset_sha256 '" + shaHex + "'";
      out = await shell(fileCmd, 45000);
    }
    var mRes = String(out || "").match(/result=(-?\d+)/);
    var mData = String(out || "").match(/data="([^"]*)"/);
    var resCode = mRes ? Number(mRes[1]) : 0;
    var resData = mData ? mData[1] : "";
    if (resCode === 1 && resData.indexOf("OK:") === 0) {
      var nameMatch = resData.match(/preset=([^|]+)/);
      var pinMatch = resData.match(/pin=([^|\s]+)/);
      var parsed = {
        ok: true,
        presetName: nameMatch ? nameMatch[1] : (preset.summary ? preset.summary.presetName : "Custom"),
        pinStatus: pinMatch ? pinMatch[1] : "NONE",
        error: ""
      };
      log("Preset applied on device: " + resData, "ok");
      return parsed;
    }
    var errMsg = resData || String(out || "").trim().slice(0, 140) || "no_response";
    log("Preset apply failed: " + errMsg, "warn");
    return { ok: false, presetName: "", pinStatus: "NONE", error: errMsg };
  }

  function updateInstallButton() {
    var btn = $("btn-install");
    var logRescueBtn = $("btn-log-rescue");
    if (logRescueBtn) logRescueBtn.disabled = !state.adb || state.busy;
    if (!btn) return;
    var cap = getBypassCapability();
    var keepAccountsReady = state.ownerState === "none" &&
      state.extraUsers.length === 0 &&
      state.accounts.length > 0 &&
      cap.canFastBypass;

    if (state.ownerState === "ours") {
      btn.textContent = t("btnUpdateRepair");
    } else if (keepAccountsReady) {
      btn.textContent = t("btnInstallKeepAccounts");
    } else {
      btn.textContent = t("btnInstall");
    }
    var missingPreset = state.installMode === "preset" && !state.loadedPreset;
    var blocked = !state.adb || state.busy || missingPreset || state.ownerState === "other" ||
      (state.ownerState === "none" && state.extraUsers.length > 0) ||
      (state.ownerState === "none" && state.accounts.length > 0 && !cap.canFastBypass);
    btn.disabled = blocked;
  }

  function stopPolling() {
    if (state.pollTimer) {
      clearInterval(state.pollTimer);
      state.pollTimer = null;
    }
  }

  function startPollingIfNeeded() {
    stopPolling();
    if (!state.adb || !state.pollEnabled || state.ownerState !== "none") return;
    if (state.accounts.length === 0 && state.extraUsers.length === 0) return;
    state.wasWaitingForAccounts = true;
    state.pollTimer = setInterval(function () {
      if (!state.adb || state.busy || !state.pollEnabled || state.autoAdvancing) return;
      runPreflight(true);
    }, POLL_INTERVAL_MS);
  }

  async function removeExtraUser(id) {
    if (!window.confirm(t("confirmRemoveUser", { id: id }))) return;
    try {
      log("Running: pm remove-user " + id);
      var out = await shell("pm remove-user " + id);
      if (/success/i.test(out)) {
        log(t("userRemoved", { id: id }), "ok");
      } else {
        log(t("userRemoveFail", { id: id, err: out.trim() }), "err");
      }
      await runPreflight(false);
    } catch (e) {
      log(t("userRemoveFail", { id: id, err: e.message || e }), "err");
    }
  }

  async function runPreflight(fromPoll) {
    if (!state.adb || state.busy) return;
    try {
      if (!fromPoll) {
        var props = await shell(
          "echo MFG=$(getprop ro.product.manufacturer); " +
          "echo MOD=$(getprop ro.product.model); " +
          "echo REL=$(getprop ro.build.version.release); " +
          "echo SDK=$(getprop ro.build.version.sdk); " +
          "echo PATCH=$(getprop ro.build.version.security_patch)"
        );
        var kv = {};
        props.split(/\r?\n/).forEach(function (line) {
          var idx = line.indexOf("=");
          if (idx > 0) kv[line.slice(0, idx).trim()] = line.slice(idx + 1).trim();
        });
        state.meta = {
          mfg: kv.MFG || "Android",
          model: kv.MOD || "",
          rel: kv.REL || "?",
          sdk: kv.SDK || "?",
          patch: kv.PATCH || "unknown"
        };
        state.setupCompatConfig = await loadSetupCompatConfig();
        highlightOem(state.meta.mfg);
        renderConnectionState();
        log("Device: " + state.meta.mfg + " " + state.meta.model + " Android " + state.meta.rel + " (SDK " + state.meta.sdk + ", patch " + state.meta.patch + ")");

        var cap = getBypassCapability();
        if (cap.setupCompat.allowed) {
          log("Fast Mode (Dry-Run + Setup-State) available" + (cap.isCvePatched ? " [CVE-2025-48633 patched]" : "") + ".");
        } else if (cap.canLevel3) {
          log("Legacy temporary pause (Level 3) available on this build.");
        } else {
          log("Fast Mode disabled (" + cap.setupCompat.reason + ")" + (cap.isCvePatched ? " [CVE-2025-48633 patched]" : "") + ".", "warn");
        }

        // Check stuck user_setup_complete=0 or on-device recovery snapshot
        try {
          var scOut = await shell("settings --user 0 get secure user_setup_complete 2>/dev/null || true", 8000);
          if (String(scOut || "").trim() === "0") {
            markSetupStateTouched(true);
            log("WARNING: user_setup_complete is currently 0. Use Emergency Rescue Now to restore it to 1.", "warn");
          }
        } catch (e) {}

        var snapPkgs = await readDeviceSnapshot();
        if (snapPkgs.length > 0) {
          var merged = {};
          state.disabledPackages.concat(snapPkgs).forEach(function (p) { merged[p] = true; });
          state.disabledPackages = Object.keys(merged);
          saveDisabledPackages();
          log("Detected " + snapPkgs.length + " package(s) in recovery snapshot.", "warn");
        }

        var owner = await queryDeviceOwner();
        state.ownerState = owner.state;
        state.ownerValue = owner.value;
        log("Owners: " + owner.state + (owner.value ? " (" + owner.value + ")" : ""));
      }

      var usersRaw = await shell("pm list users");
      state.extraUsers = parseUsers(usersRaw);

      var acctRaw = await shell("dumpsys account");
      state.accounts = parseAccounts(acctRaw);

      if (!fromPoll) {
        log("Extra users: " + state.extraUsers.length + " | Active accounts: " + state.accounts.length);
      }

      renderRescueBanner();
      renderPreflight();
      updateInstallButton();

      var clearNow = state.ownerState === "none" && state.extraUsers.length === 0 && state.accounts.length === 0;
      if (clearNow) {
        stopPolling();
        if (state.wasWaitingForAccounts && $("chk-auto-advance").checked && !state.autoAdvancing) {
          state.wasWaitingForAccounts = false;
          state.autoAdvancing = true;
          log(t("pollReadyAuto"), "ok");
          setInstallStatus(t("pollReadyAuto"), "ok");
          setTimeout(function () {
            state.autoAdvancing = false;
            runInstallFlow();
          }, 500);
        }
      } else {
        startPollingIfNeeded();
      }
    } catch (e) {
      log("Pre-flight error: " + (e.message || e), "err");
    }
  }

  function setInstallStatus(msg, kind) {
    var el = $("install-status");
    if (!msg) {
      el.classList.add("hidden");
      return;
    }
    el.textContent = msg;
    el.className = "alert" + (kind ? " " + kind : "");
    el.classList.remove("hidden");
  }

  function setProgress(pct) {
    var wrap = $("progress-wrap");
    var bar = $("progress-bar");
    if (pct === null) {
      wrap.classList.add("hidden");
      bar.style.width = "0%";
      return;
    }
    wrap.classList.remove("hidden");
    bar.style.width = Math.max(0, Math.min(100, pct)) + "%";
  }

  function translateDpmError(raw) {
    var s = String(raw || "");
    if (/already some accounts/i.test(s)) return t("errAlreadyAccounts");
    if (/already several users/i.test(s)) return t("errSeveralUsers");
    if (/already set|already.*owner/i.test(s)) return t("errAlreadySet");
    if (/SecurityException/i.test(s)) return t("errSecExc");
    if (/Unknown admin|ComponentInfo/i.test(s)) return t("errUnknownAdmin");
    return t("errGenericDpm", { msg: s.trim() });
  }

  function mergeAccessibilityServices(currentRaw) {
    var cur = String(currentRaw || "").trim();
    if (!cur || cur === "null") return A11Y_FULL;
    var parts = cur.split(":").map(function (p) { return p.trim(); }).filter(Boolean);
    var normTarget = A11Y_FULL.toLowerCase();
    var exists = parts.some(function (p) {
      var np = p.replace(/^org\.mikud\.app\/\./i, "org.mikud.app/org.mikud.app.").toLowerCase();
      return np === normTarget;
    });
    if (!exists) parts.push(A11Y_FULL);
    return parts.join(":");
  }

  function hasAdbInterface(dev) {
    if (!dev || !dev.configurations) return false;
    for (var i = 0; i < dev.configurations.length; i++) {
      var intfs = dev.configurations[i].interfaces || [];
      for (var j = 0; j < intfs.length; j++) {
        var alts = intfs[j].alternates || [];
        for (var k = 0; k < alts.length; k++) {
          var a = alts[k];
          if (a.interfaceClass === 255 && a.interfaceSubclass === 66 && a.interfaceProtocol === 1) {
            return true;
          }
        }
      }
    }
    return false;
  }

  async function findReconnectDevice() {
    if (!navigator.usb || typeof navigator.usb.getDevices !== "function") return null;
    var devs = await navigator.usb.getDevices();
    if (!devs || devs.length === 0) return null;
    if (state.lastDeviceSerial) {
      var bySerial = devs.find(function (d) { return d.serialNumber && d.serialNumber === state.lastDeviceSerial; });
      if (bySerial) return bySerial;
    }
    if (state.lastVendorId !== null && state.lastProductId !== null) {
      var byVidPid = devs.find(function (d) {
        return d.vendorId === state.lastVendorId && d.productId === state.lastProductId;
      });
      if (byVidPid) return byVidPid;
    }
    return devs.find(hasAdbInterface) || null;
  }

  async function tryAutoReconnectUsb(maxWaitMs) {
    var deadline = Date.now() + (maxWaitMs || 8000);
    if (state.transport) {
      try { await state.transport.close(); } catch (e) {}
    }
    state.adb = null;
    state.transport = null;

    while (Date.now() < deadline) {
      try {
        var dev = await findReconnectDevice();
        if (dev) {
          var transport = await window.Adb.openExisting(dev);
          try {
            var adb = await withTimeout(transport.connectAdb("host::"), 6000, "reconnect");
            state.transport = transport;
            state.adb = adb;
            state.deviceSerial = dev.serialNumber || state.lastDeviceSerial || "";
            renderConnectionState();
            log("Reconnected via WebUSB ADB.", "ok");
            return true;
          } catch (connErr) {
            try { await transport.close(); } catch (e2) {}
            log("Reconnect attempt failed: " + (connErr.message || connErr), "warn");
          }
        }
      } catch (e) {
        log("USB scan retry: " + (e.message || e), "warn");
      }
      await sleep(800);
    }
    return false;
  }

  async function grantPermissionsAndA11y() {
    var sdk = state.meta ? parseInt(state.meta.sdk, 10) || 0 : 0;
    var cmds = [
      "appops set " + PKG + " SYSTEM_ALERT_WINDOW allow",
      "pm grant " + PKG + " android.permission.WRITE_SECURE_SETTINGS",
      "appops set " + PKG + " MANAGE_EXTERNAL_STORAGE allow",
      "appops set " + PKG + " GET_USAGE_STATS allow",
      "appops set " + PKG + " PACKAGE_USAGE_STATS allow",
      "appops set " + PKG + " ACTIVATE_VPN allow",
      "appops set " + PKG + " REQUEST_INSTALL_PACKAGES allow",
      "dumpsys deviceidle whitelist +" + PKG,
      "cmd deviceidle whitelist +" + PKG
    ];
    if (sdk >= 33) {
      cmds.unshift("appops set " + PKG + " ACCESS_RESTRICTED_SETTINGS allow");
      cmds.push("pm grant " + PKG + " android.permission.POST_NOTIFICATIONS");
    }

    var batchCmd = cmds.map(function (c) {
      return "(" + c + ") >/dev/null 2>&1 || true";
    }).join("; ") + "; echo __PERMS_DONE";
    await shell(batchCmd, 25000);
    await sleep(120);

    var currentA11y = await shell("settings get secure enabled_accessibility_services");
    var merged = mergeAccessibilityServices(currentA11y);
    // Double-quote merged value so ':' and '/' are passed cleanly without shell splitting
    var a11yOut = await shell('settings put secure enabled_accessibility_services "' + merged.replace(/"/g, "") + '" 2>&1; settings put secure accessibility_enabled 1 2>&1');
    if (sdk >= 36 && /securityexception|exception|error|denied/i.test(a11yOut || "")) {
      log(t("aapmA11yWarn"), "warn");
    } else {
      log("Permissions granted and accessibility enabled.", "ok");
    }
  }

  async function runSetupStateBypass() {
    var dexBytes = SetupHelperDex.getBytes();
    var parsed = null;
    var pushed = false;
    try {
      try {
        await shell("rm -f '" + SETUP_HELPER_PATH + "' 2>/dev/null || true", 6000);
      } catch (e) {}
      await pushBytes(dexBytes, SETUP_HELPER_PATH, 0o100644);
      pushed = true;
      var cmd = BypassLogic.buildAtomicSetupBypassCommand({
        dexPath: SETUP_HELPER_PATH,
        targetPackage: PKG,
        deviceAdmin: ".receiver.MikudAdminReceiver",
        userId: 0
      });
      markSetupStateTouched(true);
      var out = await shell(cmd, 35000);
      parsed = BypassLogic.parseAtomicSetupBypassOutput(out);
      if (parsed.restoredOk) {
        markSetupStateTouched(false);
      }
      if (!parsed.ok) {
        var parts = [
          "stage=" + parsed.stage,
          "dpmCode=" + parsed.dpmCode,
          parsed.dryPut ? ("dryPut=" + parsed.dryPut) : "",
          parsed.dryHelper ? ("dryH=" + parsed.dryHelper) : "",
          parsed.put0 ? ("put0=" + parsed.put0) : "",
          parsed.f1 ? ("f1=" + parsed.f1) : "",
          parsed.dpmOutput ? ("dpm=" + parsed.dpmOutput) : "",
          (parsed.stage === "unknown" && parsed.rawOutput) ? ("raw=" + parsed.rawOutput.slice(0, 500)) : ""
        ].filter(Boolean);
        log("Setup-State diag: " + parts.join(" | "), "warn");
      }
      return parsed;
    } finally {
      var needsRecovery = (!parsed || !parsed.restoredOk) && state.adb;
      if (needsRecovery) {
        try {
          var origVal = (parsed && parsed.orig === "0") ? "0" : "1";
          await shell(
            "chmod 0444 '" + SETUP_HELPER_PATH + "' 2>/dev/null || true; " +
            "settings --user 0 put secure user_setup_complete " + origVal + "; " +
            "if [ -f '" + SETUP_HELPER_PATH + "' ]; then CLASSPATH='" + SETUP_HELPER_PATH + "' app_process /system/bin org.mikud.SetupHelper 0; fi; " +
            "rm -f '" + SETUP_HELPER_PATH + "' 2>/dev/null || true",
            15000
          );
          markSetupStateTouched(false);
        } catch (recErr) {
          log("Emergency Setup-State restore warning: " + (recErr.message || recErr), "warn");
        }
      } else if (pushed && state.adb) {
        try {
          await shell("rm -f '" + SETUP_HELPER_PATH + "' 2>/dev/null || true", 6000);
        } catch (e2) {}
      }
    }
  }

  async function disableAuthenticatorsForInstall() {
    var rawDump = await shell("dumpsys account", 20000);
    var activeAccounts = BypassLogic.parseActiveAccounts(rawDump);
    var authMap = BypassLogic.parseAuthenticatorMapping(rawDump);
    var instRaw = await shell("pm list packages", 15000);
    var enRaw = await shell("pm list packages --user 0 -e", 15000);
    var qsRaw = await shell("cmd package query-services -a android.accounts.AccountAuthenticator 2>/dev/null || true", 15000);

    var plan = BypassLogic.buildBypassPlan({
      activeAccounts: activeAccounts,
      authMap: authMap,
      queryServicePackages: BypassLogic.parseQueryServicesPackages(qsRaw),
      enabledPackages: BypassLogic.parsePackageListOutput(enRaw),
      installedPackages: BypassLogic.parsePackageListOutput(instRaw),
      manufacturer: state.meta ? state.meta.mfg : ""
    });

    var disabled = [];
    var skipped = [];
    for (var i = 0; i < plan.packagesToDisable.length; i++) {
      var pkg = plan.packagesToDisable[i];
      try {
        var res = await shell("pm disable-user --user 0 " + pkg + " 2>&1", 12000);
        var low = String(res || "").toLowerCase();
        var failed = low.indexOf("securityexception") >= 0 || low.indexOf("exception") >= 0 || low.indexOf("error:") === 0 || low.indexOf("\nerror:") >= 0;
        var ok = !failed && (low.indexOf("disabled") >= 0 || low.indexOf("new state") >= 0);
        if (ok) {
          disabled.push(pkg);
          if (state.disabledPackages.indexOf(pkg) < 0) state.disabledPackages.push(pkg);
          saveDisabledPackages();
          await writeDeviceSnapshot(state.disabledPackages);
          log("Temporarily paused: " + pkg);
        } else {
          skipped.push(pkg);
          log("OEM skipped pause for " + pkg + ": " + String(res || "").trim(), "warn");
        }
      } catch (e) {
        skipped.push(pkg);
      }
      await sleep(120);
    }
    return { disabled: disabled, skipped: skipped };
  }

  async function runEmergencyRescue() {
    if (!state.adb) {
      setInstallStatus(t("rescueNeedConn"), "warn");
      return;
    }
    if (state.busy) return;
    state.busy = true;
    renderRescueBanner();
    updateInstallButton();
    try {
      await restoreDisabledPackages(false);
      var sdk = state.meta ? (parseInt(state.meta.sdk, 10) || 0) : 0;
      var scOut = await shell("settings --user 0 get secure user_setup_complete 2>/dev/null || true", 8000);
      if (String(scOut || "").trim() === "0" || state.setupStateTouched) {
        if (sdk >= 31) {
          try {
            var chk = await shell("test -f '" + SETUP_HELPER_PATH + "' && echo OK || echo MISS", 6000);
            if (String(chk || "").indexOf("OK") < 0) {
              await pushBytes(SetupHelperDex.getBytes(), SETUP_HELPER_PATH, 0o100644);
            }
          } catch (e) {}
        }
        await shell(
          "chmod 0444 '" + SETUP_HELPER_PATH + "' 2>/dev/null || true; " +
          "settings --user 0 put secure user_setup_complete 1; " +
          "if [ -f '" + SETUP_HELPER_PATH + "' ]; then CLASSPATH='" + SETUP_HELPER_PATH + "' app_process /system/bin org.mikud.SetupHelper 0; fi; " +
          "rm -f '" + SETUP_HELPER_PATH + "' 2>/dev/null || true",
          15000
        );
        markSetupStateTouched(false);
      } else {
        await shell("rm -f '" + SETUP_HELPER_PATH + "' 2>/dev/null || true", 6000);
        markSetupStateTouched(false);
      }
      setInstallStatus(t("rescueDone"), "ok");
      log(t("rescueDone"), "ok");
    } catch (e) {
      log("Emergency rescue error: " + (e.message || e), "err");
      setInstallStatus(String(e.message || e), "err");
    } finally {
      state.busy = false;
      renderRescueBanner();
      updateInstallButton();
    }
  }

  async function runHealthCheck() {
    var pkgOut = await shell("pm list packages " + PKG);
    var hasPkg = pkgOut.indexOf("package:" + PKG) >= 0;

    var hasOwner = (await queryDeviceOwner()).state === "ours";

    var dumpsysPkg = await shell("dumpsys package " + PKG);
    var hasWss = /android\.permission\.WRITE_SECURE_SETTINGS:\s*granted=true/i.test(dumpsysPkg);

    var opSaw = await shell("appops get " + PKG + " SYSTEM_ALERT_WINDOW");
    var hasOverlay = /allow/i.test(opSaw);

    var a11yOut = await shell("dumpsys accessibility");
    var hasA11yBound = /Service\[.*org\.mikud\.app/i.test(a11yOut) ||
      /org\.mikud\.app.*MikudAccessibilityService/i.test(a11yOut);

    var items = [
      { label: t("hcPkg"), ok: hasPkg, state: hasPkg ? "ok" : "err" },
      { label: t("hcOwner"), ok: hasOwner, state: hasOwner ? "ok" : "err" },
      { label: t("hcWss"), ok: hasWss, state: hasWss ? "ok" : "warn" },
      { label: t("hcOverlay"), ok: hasOverlay, state: hasOverlay ? "ok" : "warn" },
      { label: t("hcA11y"), ok: hasA11yBound, state: hasA11yBound ? "ok" : "warn" }
    ];
    if (state.lastPresetResult) {
      var pr = state.lastPresetResult;
      items.push({
        label: t("hcPreset") + (pr.presetName ? " (" + pr.presetName + ")" : ""),
        ok: Boolean(pr.ok),
        state: pr.ok ? "ok" : "warn"
      });
      if (state.loadedPreset && state.loadedPreset.summary && state.loadedPreset.summary.hasAdminPin) {
        var pinOk = pr.pinStatus === "SEEDED" || pr.pinStatus === "ALREADY_SET";
        items.push({
          label: t("hcPin") + " (" + pr.pinStatus + ")",
          ok: pinOk,
          state: pinOk ? "ok" : "warn"
        });
      }
    }

    var grid = $("hc-grid");
    grid.innerHTML = "";
    items.forEach(function (it) {
      var div = document.createElement("div");
      div.className = "hc-item " + it.state;
      var l = document.createElement("span");
      l.textContent = it.label;
      var v = document.createElement("span");
      v.className = "val";
      v.textContent = it.state === "ok" ? "✓ " + t("hcPass") : (it.state === "warn" ? "⚠ " + t("hcWarn") : "✗ " + t("hcFail"));
      div.appendChild(l);
      div.appendChild(v);
      grid.appendChild(div);
    });
    $("hc-section").classList.remove("hidden");
    log("Health check: pkg=" + hasPkg + " owner=" + hasOwner + " wss=" + hasWss + " overlay=" + hasOverlay + " a11y=" + hasA11yBound, hasPkg && hasOwner ? "ok" : "warn");
  }

  async function runInstallFlow() {
    if (!state.adb || state.busy) return;
    if (state.installMode === "preset" && !state.loadedPreset) {
      setInstallStatus(t("presetNeedFile"), "warn");
      return;
    }
    if (state.ownerState === "other") {
      setInstallStatus(t("installBlockedOther"), "err");
      return;
    }
    var cap = getBypassCapability();
    if (state.ownerState === "none" && state.extraUsers.length > 0) {
      setInstallStatus(t("errSeveralUsers"), "warn");
      return;
    }
    if (state.ownerState === "none" && state.accounts.length > 0 && !cap.canFastBypass) {
      setInstallStatus(t("installBlockedAccounts"), "warn");
      return;
    }

    stopPolling();
    state.busy = true;
    updateInstallButton();
    renderRescueBanner();
    var isUpdate = state.ownerState === "ours";
    var doActivated = isUpdate;

    try {
      if (!state.apkBlob) {
        setProgress(0);
        setInstallStatus(t("apkLoading"), "");
        await ensureApkReady(function (received, total) {
          if (total > 0) {
            var dlPct = Math.round((received / total) * 100);
            setProgress(dlPct);
            setInstallStatus(t("downloadingApk", { pct: dlPct }), "");
          } else {
            var dlMb = (received / 1048576).toFixed(2);
            setInstallStatus(t("downloadingApkBytes", { mb: dlMb }), "");
          }
        });
      }

      setInstallStatus(t("installBusy"), "");
      setProgress(0);
      log("Pushing APK to " + REMOTE_TMP_APK + "...");
      await pushApk(state.apkBlob, REMOTE_TMP_APK, function (sent, total) {
        var pct = total > 0 ? Math.round((sent / total) * 100) : 0;
        setProgress(pct);
        setInstallStatus(t("pushingApk", { pct: pct }), "");
      });

      setProgress(100);
      setInstallStatus(t("installingApk"), "");
      log("Running: pm install -r -g " + REMOTE_TMP_APK);
      var instOut = await shell("pm install -r -g " + REMOTE_TMP_APK + "; rc=$?; rm -f " + REMOTE_TMP_APK + "; echo __RC=$rc", 60000);
      if (!/Success/i.test(instOut) || !/__RC=0/.test(instOut)) {
        throw new Error(t("errInstall", { msg: instOut.replace(/__RC=\d+/g, "").trim() }));
      }
      log("APK installed successfully.", "ok");

      if (!isUpdate) {
        // Level 1: Direct activation
        setInstallStatus(t("settingOwner"), "");
        log("Running: dpm set-device-owner " + ADMIN_COMPONENT);
        var dpmOut = await shell("dpm set-device-owner " + ADMIN_COMPONENT, 30000);
        var dpmCode = BypassLogic.classifyDpmError(dpmOut);

        if (dpmCode === "success") {
          state.ownerState = "ours";
          state.ownerValue = PKG;
          doActivated = true;
          log("Device Owner activated (Level 1 — direct)!", "ok");
          await sleep(300);
        } else if (dpmCode === "owner_already_set" || dpmOut.indexOf(PKG) >= 0) {
          var verifyOwner = await queryDeviceOwner();
          if (verifyOwner.state === "ours") {
            state.ownerState = "ours";
            state.ownerValue = PKG;
            doActivated = true;
            isUpdate = true;
            log("Mikud is already Device Owner — continuing with permissions and health check.", "ok");
          } else {
            throw new Error(translateDpmError(dpmOut));
          }
        } else if (dpmCode === "accounts_present" || dpmCode === "cant_set_owner") {
          var setupFail = null;

          // Level 2: Non-mutating Dry-Run + atomic Setup-State bypass (Android 12-17)
          if (cap.setupCompat.allowed) {
            if (state.disabledPackages.length > 0) {
              await restoreDisabledPackages(true);
            }
            setInstallStatus(t("tryingSetupState"), "");
            log(t("tryingSetupState"));
            try {
              var setupRes = await runSetupStateBypass();
              if (setupRes.ok) {
                var isForeign = setupRes.dpmCode === "owner_already_set" &&
                  String(setupRes.dpmOutput || "").toLowerCase().indexOf(PKG) < 0;
                if (isForeign) {
                  throw new Error(t("errAlreadySet"));
                }
                state.ownerState = "ours";
                state.ownerValue = PKG;
                doActivated = true;
                dpmCode = setupRes.dpmCode;
                log(t("setupStateSuccess"), "ok");
                await sleep(300);
              } else {
                setupFail = setupRes;
                if (!setupRes.restoredOk) {
                  log(t("setupStateRestoreWarn"), "warn");
                }
                if (setupRes.dpmCode === "multiple_users" || setupRes.dpmCode === "owner_already_set" || setupRes.dpmCode === "security_restriction") {
                  throw new Error(translateDpmError(setupRes.dpmOutput));
                }
              }
            } catch (setupErr) {
              if (String(setupErr.message || "").indexOf(t("errAlreadySet")) >= 0 ||
                String(setupErr.message || "").indexOf(t("errSeveralUsers")) >= 0) {
                throw setupErr;
              }
              setupFail = { stage: "exception", dpmOutput: setupErr.message || String(setupErr), isXiaomiSecurityBlock: false, rawOutput: setupErr.message || String(setupErr) };
              log("Setup-State error: " + setupFail.dpmOutput, "warn");
            }
          }

          // Level 3: Safe temporary authenticator pause (Android <= 13 unpatched only)
          if (!doActivated && cap.canLevel3 && dpmCode === "accounts_present") {
            setInstallStatus(t("tryingLevel3"), "");
            log(t("tryingLevel3"));
            var dis = await disableAuthenticatorsForInstall();
            try {
              if (dis.disabled.length > 0) {
                await sleep(1200);
                var l3Out = await shell("dpm set-device-owner " + ADMIN_COMPONENT, 30000);
                var l3Code = BypassLogic.classifyDpmError(l3Out);
                if (l3Code === "success" || (l3Code === "owner_already_set" && l3Out.indexOf(PKG) >= 0)) {
                  state.ownerState = "ours";
                  state.ownerValue = PKG;
                  doActivated = true;
                  log("Device Owner activated (Level 3 — temporary pause)!", "ok");
                } else {
                  dpmOut = l3Out;
                  dpmCode = l3Code;
                }
              }
            } finally {
              await restoreDisabledPackages(false);
            }
          }

          if (!doActivated) {
            var detail = (setupFail && (setupFail.dpmOutput || setupFail.dryHelper || setupFail.dryPut || setupFail.f1 || setupFail.put0 || setupFail.rawOutput)) || dpmOut;
            startPollingIfNeeded();
            if (setupFail && setupFail.isXiaomiSecurityBlock) {
              throw new Error(t("errXiaomiSecurity"));
            }
            if (cap.isCvePatched) {
              throw new Error(t("errCvePatchedFallback", { detail: String(detail || "blocked").slice(0, 180) }));
            }
            if (setupFail) {
              throw new Error(t("errSetupBlockedFallback", { detail: String(detail || "blocked").slice(0, 180) }));
            }
            throw new Error(translateDpmError(dpmOut));
          }
        } else {
          throw new Error(translateDpmError(dpmOut));
        }
      }

      if (state.disabledPackages.length > 0) {
        await restoreDisabledPackages(false);
      }

      state.lastPresetResult = null;
      var permsDone = false;
      var presetDone = false;
      var appLaunched = false;
      var attempt = 0;
      while (attempt < 2) {
        try {
          if (!permsDone) {
            setInstallStatus(t("grantingPerms"), "");
            await grantPermissionsAndA11y();
            permsDone = true;
          }
          if (!presetDone && state.installMode === "preset" && state.loadedPreset) {
            state.lastPresetResult = await applyLoadedPresetOnDevice(state.loadedPreset);
            presetDone = true;
            if (state.lastPresetResult && state.lastPresetResult.ok && PresetCodec) {
              PresetCodec.clearHandoffPreset();
              state.presetFromHandoff = false;
            }
          }
          if (!appLaunched) {
            setInstallStatus(t("launchingApp"), "");
            await shell("am start -n " + LOGIN_ACTIVITY);
            log("Launched LoginActivity.", "ok");
            appLaunched = true;
          }
          await sleep(1200);
          await runHealthCheck();
          break;
        } catch (stepErr) {
          if (!isUsbTransferError(stepErr) || attempt >= 1) {
            if (doActivated && isUsbTransferError(stepErr)) {
              setProgress(null);
              setInstallStatus(t("usbDroppedAfterDo"), "warn");
              log("WARNING: Device Owner IS active, but USB dropped before post-install steps completed.", "warn");
              renderConnectionState();
              renderPreflight();
              return;
            }
            throw stepErr;
          }
          attempt++;
          log("USB transfer error after Device Owner (" + (stepErr.message || stepErr) + "); attempting auto-reconnect...", "warn");
          setInstallStatus(t("reconnectingUsb"), "warn");
          var reconnected = await tryAutoReconnectUsb(8000);
          if (!reconnected) {
            setProgress(null);
            setInstallStatus(t("usbDroppedAfterDo"), "warn");
            log("WARNING: Could not auto-reconnect USB. Device Owner IS active; reconnect and click Update/Repair.", "warn");
            renderConnectionState();
            renderPreflight();
            return;
          }
        }
      }

      setProgress(null);
      if (state.lastPresetResult) {
        if (state.lastPresetResult.ok) {
          setInstallStatus(t("presetAppliedOk", { name: state.lastPresetResult.presetName, pin: state.lastPresetResult.pinStatus }), "ok");
        } else {
          setInstallStatus(t("presetApplyFail", { msg: state.lastPresetResult.error }), "warn");
        }
      } else {
        setInstallStatus(isUpdate ? t("updateDone") : t("installDone"), "ok");
      }
      renderPresetPanel();
      renderPreflight();
    } catch (e) {
      setProgress(null);
      var msg = String(e.message || e);
      setInstallStatus(msg, "err");
      log("ERROR: " + msg, "err");
    } finally {
      if (state.adb && state.disabledPackages.length > 0) {
        try { await restoreDisabledPackages(false); } catch (e3) {}
      }
      state.busy = false;
      renderRescueBanner();
      updateInstallButton();
    }
  }

  async function connectDevice() {
    $("conn-error").classList.add("hidden");
    try {
      $("conn-badge").textContent = t("statusAuthorizing");
      $("conn-badge").className = "status-badge warn";
      log("Opening WebUSB picker...");
      var transport = await window.Adb.open("WebUSB");
      state.transport = transport;
      var usbDev = transport.device || null;
      state.deviceSerial = (usbDev && usbDev.serialNumber) || "";
      state.lastDeviceSerial = state.deviceSerial;
      state.lastVendorId = (usbDev && usbDev.vendorId != null) ? usbDev.vendorId : null;
      state.lastProductId = (usbDev && usbDev.productId != null) ? usbDev.productId : null;
      var adb = await transport.connectAdb("host::", function () {
        $("conn-badge").textContent = t("statusAuthorizing");
      });
      state.adb = adb;
      log("Connected via WebUSB ADB.", "ok");
      renderConnectionState();
      await runPreflight(false);
    } catch (e) {
      state.adb = null;
      state.transport = null;
      renderConnectionState();
      var el = $("conn-error");
      el.textContent = String(e.message || e);
      el.classList.remove("hidden");
      log("Connection error: " + (e.message || e), "err");
    }
  }

  async function disconnectDevice() {
    stopPolling();
    try {
      if (state.transport) await state.transport.close();
    } catch (e) {}
    state.adb = null;
    state.transport = null;
    state.meta = null;
    state.ownerState = "unknown";
    state.ownerValue = "";
    state.extraUsers = [];
    state.accounts = [];
    state.wasWaitingForAccounts = false;
    state.deviceSerial = "";
    renderConnectionState();
    renderRescueBanner();
    renderPreflight();
    updateInstallButton();
    log("Disconnected.");
  }

  function wireEvents() {
    $("lang-toggle").addEventListener("click", function () {
      state.lang = state.lang === "he" ? "en" : "he";
      window.MikudI18n.saveLang(state.lang);
      applyLang();
    });

    var themeBtn = $("btn-theme");
    if (themeBtn) {
      themeBtn.addEventListener("click", function () {
        var html = document.documentElement;
        var next = html.getAttribute("data-theme") === "dark" ? "light" : "dark";
        html.setAttribute("data-theme", next);
        try { localStorage.setItem("mikud-theme", next); } catch (e) {}
        if ($("icon-moon")) $("icon-moon").classList.toggle("hidden", next === "dark");
        if ($("icon-sun")) $("icon-sun").classList.toggle("hidden", next !== "dark");
      });
    }

    var mobileBtn = $("btn-mobile-menu");
    if (mobileBtn) {
      mobileBtn.addEventListener("click", function () {
        var nav = $("nav-links");
        if (nav) nav.classList.toggle("open");
      });
    }

    var modeStd = $("mode-btn-standard");
    var modePre = $("mode-btn-preset");
    if (modeStd) {
      modeStd.addEventListener("click", function () {
        state.installMode = "standard";
        renderPresetPanel();
        updateInstallButton();
      });
    }
    if (modePre) {
      modePre.addEventListener("click", function () {
        state.installMode = "preset";
        renderPresetPanel();
        updateInstallButton();
      });
    }

    var pDrop = $("preset-dropzone");
    var pInput = $("preset-file-input");
    function readPresetFile(file) {
      if (!file) return;
      var reader = new FileReader();
      reader.onload = function () { loadPresetFromText(String(reader.result), false); };
      reader.readAsText(file);
    }
    if (pDrop && pInput) {
      pDrop.addEventListener("click", function () { pInput.click(); });
      pDrop.addEventListener("keydown", function (e) {
        if (e.key === "Enter" || e.key === " ") { e.preventDefault(); pInput.click(); }
      });
      pInput.addEventListener("change", function () {
        if (pInput.files && pInput.files[0]) readPresetFile(pInput.files[0]);
        pInput.value = "";
      });
      pDrop.addEventListener("dragover", function (e) { e.preventDefault(); pDrop.classList.add("dragover"); });
      pDrop.addEventListener("dragleave", function () { pDrop.classList.remove("dragover"); });
      pDrop.addEventListener("drop", function (e) {
        e.preventDefault();
        pDrop.classList.remove("dragover");
        if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0]) {
          readPresetFile(e.dataTransfer.files[0]);
        }
      });
    }
    var pClear = $("btn-preset-clear");
    if (pClear) {
      pClear.addEventListener("click", function () {
        state.loadedPreset = null;
        state.presetFromHandoff = false;
        if (PresetCodec) PresetCodec.clearHandoffPreset();
        var errEl = $("preset-error");
        if (errEl) { errEl.classList.add("hidden"); errEl.textContent = ""; }
        renderPresetPanel();
        updateInstallButton();
      });
    }

    var drop = $("apk-dropzone");
    var fileInput = $("apk-file-input");
    drop.addEventListener("click", function () { fileInput.click(); });
    drop.addEventListener("keydown", function (e) {
      if (e.key === "Enter" || e.key === " ") { e.preventDefault(); fileInput.click(); }
    });
    fileInput.addEventListener("change", function () {
      if (fileInput.files && fileInput.files[0]) {
        state.apkSelectionSeq++;
        setApkBlob(fileInput.files[0], fileInput.files[0].name, "custom");
      }
    });
    drop.addEventListener("dragover", function (e) { e.preventDefault(); drop.classList.add("dragover"); });
    drop.addEventListener("dragleave", function () { drop.classList.remove("dragover"); });
    drop.addEventListener("drop", function (e) {
      e.preventDefault();
      drop.classList.remove("dragover");
      if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0]) {
        var f = e.dataTransfer.files[0];
        state.apkSelectionSeq++;
        setApkBlob(f, f.name, "custom");
      }
    });

    $("btn-load-url").addEventListener("click", function () {
      loadApkFromUrl($("apk-url-input").value.trim());
    });
    $("btn-connect").addEventListener("click", connectDevice);
    $("btn-disconnect").addEventListener("click", disconnectDevice);
    $("btn-rescan").addEventListener("click", function () { runPreflight(false); });
    $("btn-emergency-rescue").addEventListener("click", runEmergencyRescue);
    $("btn-log-rescue").addEventListener("click", runEmergencyRescue);
    $("btn-open-accounts").addEventListener("click", async function () {
      if (!state.adb) return;
      try {
        await shell("am start -a android.settings.SYNC_SETTINGS");
        log("Opened Account Settings on device.", "ok");
        state.pollEnabled = true;
        startPollingIfNeeded();
        renderPreflight();
      } catch (e) {
        log("Failed to open Account Settings: " + (e.message || e), "err");
      }
    });
    $("btn-toggle-poll").addEventListener("click", function () {
      state.pollEnabled = !state.pollEnabled;
      if (state.pollEnabled) startPollingIfNeeded();
      else stopPolling();
      renderPreflight();
    });
    $("btn-install").addEventListener("click", runInstallFlow);

    $("btn-copy-log").addEventListener("click", async function () {
      var text = state.logEntries.join("\n");
      try {
        await navigator.clipboard.writeText(text);
      } catch (e) {
        var ta = document.createElement("textarea");
        ta.value = text;
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        try { document.execCommand("copy"); } catch (err) {}
        document.body.removeChild(ta);
      }
      log(t("logCopied"), "ok");
    });
    $("btn-clear-log").addEventListener("click", function () {
      state.logEntries = [];
      $("log-box").innerHTML = "";
    });

    if (navigator.usb) {
      navigator.usb.addEventListener("disconnect", function (ev) {
        if (state.transport && state.transport.device === ev.device) {
          if (state.busy) {
            state.adb = null;
            state.transport = null;
            log("USB disconnect event detected.", "warn");
          } else {
            disconnectDevice();
          }
        }
      });
    }
  }

  function init() {
    restoreLocalRecoveryState();
    applyLang();
    wireEvents();
    if (PresetCodec && typeof PresetCodec.loadHandoffPreset === "function") {
      var handoff = PresetCodec.loadHandoffPreset();
      if (handoff && handoff.json) {
        loadPresetFromText(handoff.json, true);
      }
    }
    if (!("usb" in navigator)) {
      $("webusb-warning").classList.remove("hidden");
      $("btn-connect").disabled = true;
    }
    // Preload built-in mikud.apk so connect + install works immediately without manual file selection
    preloadBuiltInApk();
  }

  init();
})();
