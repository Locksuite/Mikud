(function () {
  "use strict";

  var PKG = "org.mikud.app";
  var APP_VERSION = "1.1.0";
  var EXPECTED_APK_SHA256 = "75ce050bdcd0dff79cf40a13458776c6e7f5a6e0286a9c830f1afad115a52e98";
  var APK_FETCH_TIMEOUT_MS = 12000;
  var APK_LOCAL_PATH = "./downloads/mikud.apk";
  var APK_FALLBACK_URLS = [
    "https://locksuite.github.io/Mikud/installer/downloads/mikud.apk",
    "https://cdn.jsdelivr.net/gh/Locksuite/Mikud@main/docs/installer/downloads/mikud.apk",
    "https://fastly.jsdelivr.net/gh/Locksuite/Mikud@main/docs/installer/downloads/mikud.apk",
    "https://raw.githubusercontent.com/Locksuite/Mikud/main/docs/installer/downloads/mikud.apk"
  ];
  var ADMIN_COMPONENT = "org.mikud.app/.receiver.MikudAdminReceiver";
  var A11Y_FULL = "org.mikud.app/org.mikud.app.service.MikudAccessibilityService";
  var LOGIN_ACTIVITY = "org.mikud.app/.ui.auth.LoginActivity";
  var REMOTE_TMP_APK = "/data/local/tmp/mikud.apk";
  var POLL_INTERVAL_MS = 3000;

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
    ownerState: "unknown", // unknown | none | ours | other
    ownerValue: "",
    extraUsers: [],
    accounts: [],
    busy: false,
    pollTimer: null,
    pollEnabled: true,
    wasWaitingForAccounts: false,
    autoAdvancing: false,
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
      "btn-open-accounts": "btnOpenAccounts",
      "txt-auto-advance": "autoAdvanceLabel",
      "txt-step3-title": "step3Title",
      "txt-hc-title": "hcTitle",
      "txt-log-title": "logTitle",
      "btn-copy-log": "btnCopyLog",
      "btn-clear-log": "btnClearLog",
      "txt-footer": "footer"
    };
    Object.keys(map).forEach(function (id) { setText(id, map[id]); });

    var toggle = $("lang-toggle");
    if (toggle) {
      toggle.setAttribute("aria-label", t("langToggleAria"));
      toggle.setAttribute("lang", state.lang === "he" ? "en" : "he");
    }

    renderApkInfo();
    renderConnectionState();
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

  function parseUsers(raw) {
    var users = [];
    var lines = String(raw || "").split(/\r?\n/);
    for (var i = 0; i < lines.length; i++) {
      var m = lines[i].match(/UserInfo\{(\d+):([^:]*):([0-9a-fA-Fx]+)\}/);
      if (!m) continue;
      var id = parseInt(m[1], 10);
      var name = m[2] || ("User " + id);
      if (id !== 0) users.push({ id: id, name: name });
    }
    return users;
  }

  function parseAccounts(raw) {
    var out = [];
    var seen = {};
    var lines = String(raw || "").split(/\r?\n/);
    for (var i = 0; i < lines.length; i++) {
      var m = lines[i].match(/Account\s*\{\s*name=([^,}]+),\s*type=([^}\s]+)\s*\}/);
      if (!m) continue;
      var type = m[2].trim();
      var name = m[1].trim();
      var key = type + "::" + name;
      if (seen[key]) continue;
      seen[key] = true;
      var masked = name.indexOf("@") >= 0 ? "[email]" : (name.length > 3 ? name.slice(0, 2) + "***" : "***");
      out.push({ type: type, label: type + " (" + masked + ")" });
    }
    return out;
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
      return;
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

  function updateInstallButton() {
    var btn = $("btn-install");
    if (!btn) return;
    if (state.ownerState === "ours") {
      btn.textContent = t("btnUpdateRepair");
    } else {
      btn.textContent = t("btnInstall");
    }
    var blocked = !state.adb || state.busy || state.ownerState === "other";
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
        highlightOem(state.meta.mfg);
        renderConnectionState();
        log("Device: " + state.meta.mfg + " " + state.meta.model + " Android " + state.meta.rel + " (SDK " + state.meta.sdk + ")");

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
    await shell('settings put secure enabled_accessibility_services "' + merged.replace(/"/g, "") + '"; settings put secure accessibility_enabled 1');
    log("Permissions granted and accessibility enabled.", "ok");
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
    if (state.ownerState === "other") {
      setInstallStatus(t("installBlockedOther"), "err");
      return;
    }
    if (state.ownerState === "none" && (state.accounts.length > 0 || state.extraUsers.length > 0)) {
      setInstallStatus(t("installBlockedAccounts"), "warn");
      return;
    }

    stopPolling();
    state.busy = true;
    updateInstallButton();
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
        setInstallStatus(t("settingOwner"), "");
        log("Running: dpm set-device-owner " + ADMIN_COMPONENT);
        var dpmOut = await shell("dpm set-device-owner " + ADMIN_COMPONENT, 30000);
        if (!/Success/i.test(dpmOut)) {
          var alreadyErr = /already set|already.*owner/i.test(dpmOut) || dpmOut.indexOf(PKG) >= 0;
          if (alreadyErr) {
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
          } else {
            throw new Error(translateDpmError(dpmOut));
          }
        } else {
          state.ownerState = "ours";
          state.ownerValue = PKG;
          doActivated = true;
          log("Device Owner activated!", "ok");
          await sleep(300);
        }
      }

      var permsDone = false;
      var appLaunched = false;
      var attempt = 0;
      while (attempt < 2) {
        try {
          if (!permsDone) {
            setInstallStatus(t("grantingPerms"), "");
            await grantPermissionsAndA11y();
            permsDone = true;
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
      setInstallStatus(isUpdate ? t("updateDone") : t("installDone"), "ok");
      renderPreflight();
    } catch (e) {
      setProgress(null);
      var msg = String(e.message || e);
      setInstallStatus(msg, "err");
      log("ERROR: " + msg, "err");
    } finally {
      state.busy = false;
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
    applyLang();
    wireEvents();
    if (!("usb" in navigator)) {
      $("webusb-warning").classList.remove("hidden");
      $("btn-connect").disabled = true;
    }
    // Preload built-in mikud.apk so connect + install works immediately without manual file selection
    preloadBuiltInApk();
  }

  init();
})();
