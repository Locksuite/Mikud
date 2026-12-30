/* =========================================================================
   Mikud Preset Codec & Crypto (UMD: window.MikudPresetCodec / module.exports)
   Exact parity with PolicyManager.kt (canonicalJson + HMAC-SHA256)
   and PinManager.kt (PBKDF2-HMAC-SHA256 120,000 iterations + isTrivialPin).
   Zero external dependencies — works on HTTPS, file://, and Node.js.
   ========================================================================= */
(function (root, factory) {
  if (typeof module === "object" && module.exports) {
    var cat = require("./mikud-catalog.js");
    module.exports = factory(cat);
  } else {
    root.MikudPresetCodec = factory(root.MikudCatalog);
  }
})(typeof self !== "undefined" ? self : this, function (Catalog) {
  "use strict";

  var PRESET_HMAC_KEY = "Mikud_Preset_Integrity_Key_2026_v1";
  var PBKDF2_ITERATIONS = 120000;
  var PBKDF2_KEY_LEN = 32;
  var SALT_LEN = 16;
  var HANDOFF_KEY = "mikud_pending_install_preset";

  var PACKAGE_REGEX = /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/;

  /* ── UTF-8 & Base64 Helpers ──────────────────────────────────────────── */
  function utf8ToBytes(str) {
    var s = String(str);
    if (typeof TextEncoder !== "undefined") {
      return new TextEncoder().encode(s);
    }
    var out = [];
    for (var i = 0; i < s.length; i++) {
      var c = s.charCodeAt(i);
      if (c < 0x80) {
        out.push(c);
      } else if (c < 0x800) {
        out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
      } else if (c >= 0xd800 && c <= 0xdbff && i + 1 < s.length) {
        var c2 = s.charCodeAt(++i);
        var cp = 0x10000 + (((c & 0x3ff) << 10) | (c2 & 0x3ff));
        out.push(
          0xf0 | (cp >> 18),
          0x80 | ((cp >> 12) & 0x3f),
          0x80 | ((cp >> 6) & 0x3f),
          0x80 | (cp & 0x3f)
        );
      } else {
        out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
      }
    }
    return new Uint8Array(out);
  }

  function bytesToHex(bytes) {
    var hex = "";
    for (var i = 0; i < bytes.length; i++) {
      var b = bytes[i] & 0xff;
      hex += (b < 16 ? "0" : "") + b.toString(16);
    }
    return hex;
  }

  var B64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

  function bytesToBase64(bytes) {
    var out = "";
    var i = 0;
    while (i < bytes.length) {
      var b0 = bytes[i++];
      var has1 = i < bytes.length;
      var b1 = has1 ? bytes[i++] : 0;
      var has2 = i < bytes.length;
      var b2 = has2 ? bytes[i++] : 0;
      out += B64_CHARS[b0 >> 2];
      out += B64_CHARS[((b0 & 3) << 4) | (b1 >> 4)];
      out += has1 ? B64_CHARS[((b1 & 15) << 2) | (b2 >> 6)] : "=";
      out += has2 ? B64_CHARS[b2 & 63] : "=";
    }
    return out;
  }

  function base64ToBytes(b64) {
    var clean = String(b64 || "").replace(/[\r\n\s]+/g, "");
    if (!clean || clean.length % 4 !== 0 || !/^[A-Za-z0-9+/]*={0,2}$/.test(clean)) {
      return null;
    }
    var out = [];
    for (var i = 0; i < clean.length; i += 4) {
      var c0 = B64_CHARS.indexOf(clean[i]);
      var c1 = B64_CHARS.indexOf(clean[i + 1]);
      var c2 = clean[i + 2] === "=" ? -1 : B64_CHARS.indexOf(clean[i + 2]);
      var c3 = clean[i + 3] === "=" ? -1 : B64_CHARS.indexOf(clean[i + 3]);
      if (c0 < 0 || c1 < 0) return null;
      out.push((c0 << 2) | (c1 >> 4));
      if (c2 >= 0) out.push(((c1 & 15) << 4) | (c2 >> 2));
      if (c3 >= 0) out.push(((c2 & 3) << 6) | c3);
    }
    return new Uint8Array(out);
  }

  function utf8ToBase64(str) {
    return bytesToBase64(utf8ToBytes(str));
  }

  function randomBytes(len) {
    var out = new Uint8Array(len);
    if (typeof crypto !== "undefined" && typeof crypto.getRandomValues === "function") {
      crypto.getRandomValues(out);
      return out;
    }
    if (typeof require === "function") {
      var nodeCrypto = require("crypto");
      var buf = nodeCrypto.randomBytes(len);
      out.set(buf);
      return out;
    }
    for (var i = 0; i < len; i++) {
      out[i] = Math.floor(Math.random() * 256);
    }
    return out;
  }

  /* ── Pure-JS SHA-256 (FIPS 180-4) ────────────────────────────────────── */
  var SHA256_K = new Uint32Array([
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2
  ]);

  function sha256Bytes(msg) {
    var bytes = msg instanceof Uint8Array ? msg : utf8ToBytes(msg);
    var len = bytes.length;
    var bitLenHi = Math.floor((len * 8) / 0x100000000);
    var bitLenLo = (len * 8) >>> 0;
    var totalLen = Math.ceil((len + 9) / 64) * 64;
    var padded = new Uint8Array(totalLen);
    padded.set(bytes);
    padded[len] = 0x80;
    var view = new DataView(padded.buffer);
    view.setUint32(totalLen - 8, bitLenHi, false);
    view.setUint32(totalLen - 4, bitLenLo, false);

    var h0 = 0x6a09e667, h1 = 0xbb67ae85, h2 = 0x3c6ef372, h3 = 0xa54ff53a;
    var h4 = 0x510e527f, h5 = 0x9b05688c, h6 = 0x1f83d9ab, h7 = 0x5be0cd19;
    var w = new Uint32Array(64);

    for (var offset = 0; offset < totalLen; offset += 64) {
      for (var i = 0; i < 16; i++) {
        w[i] = view.getUint32(offset + i * 4, false);
      }
      for (var i2 = 16; i2 < 64; i2++) {
        var x = w[i2 - 15];
        var s0 = ((x >>> 7) | (x << 25)) ^ ((x >>> 18) | (x << 14)) ^ (x >>> 3);
        var y = w[i2 - 2];
        var s1 = ((y >>> 17) | (y << 15)) ^ ((y >>> 19) | (y << 13)) ^ (y >>> 10);
        w[i2] = (w[i2 - 16] + s0 + w[i2 - 7] + s1) >>> 0;
      }

      var a = h0, b = h1, c = h2, d = h3, e = h4, f = h5, g = h6, h = h7;
      for (var j = 0; j < 64; j++) {
        var S1 = ((e >>> 6) | (e << 26)) ^ ((e >>> 11) | (e << 21)) ^ ((e >>> 25) | (e << 7));
        var ch = (e & f) ^ ((~e) & g);
        var temp1 = (h + S1 + ch + SHA256_K[j] + w[j]) >>> 0;
        var S0 = ((a >>> 2) | (a << 30)) ^ ((a >>> 13) | (a << 19)) ^ ((a >>> 22) | (a << 10));
        var maj = (a & b) ^ (a & c) ^ (b & c);
        var temp2 = (S0 + maj) >>> 0;
        h = g; g = f; f = e;
        e = (d + temp1) >>> 0;
        d = c; c = b; b = a;
        a = (temp1 + temp2) >>> 0;
      }
      h0 = (h0 + a) >>> 0; h1 = (h1 + b) >>> 0; h2 = (h2 + c) >>> 0; h3 = (h3 + d) >>> 0;
      h4 = (h4 + e) >>> 0; h5 = (h5 + f) >>> 0; h6 = (h6 + g) >>> 0; h7 = (h7 + h) >>> 0;
    }

    var out = new Uint8Array(32);
    var dv = new DataView(out.buffer);
    dv.setUint32(0, h0, false); dv.setUint32(4, h1, false);
    dv.setUint32(8, h2, false); dv.setUint32(12, h3, false);
    dv.setUint32(16, h4, false); dv.setUint32(20, h5, false);
    dv.setUint32(24, h6, false); dv.setUint32(28, h7, false);
    return out;
  }

  function sha256Hex(msg) {
    return bytesToHex(sha256Bytes(msg));
  }

  function hmacSha256Bytes(keyInput, msgInput) {
    var keyBytes = keyInput instanceof Uint8Array ? keyInput : utf8ToBytes(keyInput);
    var msgBytes = msgInput instanceof Uint8Array ? msgInput : utf8ToBytes(msgInput);
    if (keyBytes.length > 64) {
      keyBytes = sha256Bytes(keyBytes);
    }
    var ipad = new Uint8Array(64 + msgBytes.length);
    var opad = new Uint8Array(64 + 32);
    for (var i = 0; i < 64; i++) {
      var k = i < keyBytes.length ? keyBytes[i] : 0;
      ipad[i] = k ^ 0x36;
      opad[i] = k ^ 0x5c;
    }
    ipad.set(msgBytes, 64);
    var inner = sha256Bytes(ipad);
    opad.set(inner, 64);
    return sha256Bytes(opad);
  }

  function hmacSha256Hex(keyInput, msgInput) {
    return bytesToHex(hmacSha256Bytes(keyInput, msgInput));
  }

  function pbkdf2Sha256Pure(passwordBytes, saltBytes, iterations, keyLen) {
    var blocks = Math.ceil(keyLen / 32);
    var out = new Uint8Array(blocks * 32);
    for (var b = 1; b <= blocks; b++) {
      var saltBlock = new Uint8Array(saltBytes.length + 4);
      saltBlock.set(saltBytes);
      saltBlock[saltBytes.length] = (b >>> 24) & 0xff;
      saltBlock[saltBytes.length + 1] = (b >>> 16) & 0xff;
      saltBlock[saltBytes.length + 2] = (b >>> 8) & 0xff;
      saltBlock[saltBytes.length + 3] = b & 0xff;
      var u = hmacSha256Bytes(passwordBytes, saltBlock);
      var t = new Uint8Array(u);
      for (var iter = 1; iter < iterations; iter++) {
        u = hmacSha256Bytes(passwordBytes, u);
        for (var j = 0; j < 32; j++) {
          t[j] ^= u[j];
        }
      }
      out.set(t, (b - 1) * 32);
    }
    return out.subarray(0, keyLen);
  }

  /* ── Canonical JSON (matches PolicyManager.canonicalizeJson) ─────────── */
  function quoteJsonString(s) {
    // Match Android org.json.JSONObject.quote: escape "</" as "<\/"
    return JSON.stringify(String(s)).replace(/<\//g, "<\\/");
  }

  function canonicalizeJson(value) {
    if (value === null || value === undefined) return "null";
    if (Array.isArray(value)) {
      return "[" + value.map(canonicalizeJson).join(",") + "]";
    }
    var t = typeof value;
    if (t === "object") {
      var keys = Object.keys(value).filter(function (k) {
        return value[k] !== undefined;
      }).sort();
      return "{" + keys.map(function (k) {
        return quoteJsonString(k) + ":" + canonicalizeJson(value[k]);
      }).join(",") + "}";
    }
    if (t === "string") return quoteJsonString(value);
    if (t === "number") return Number.isFinite(value) ? String(value) : "0";
    if (t === "boolean") return value ? "true" : "false";
    return quoteJsonString(String(value));
  }

  function signPresetData(dataObj) {
    return hmacSha256Hex(PRESET_HMAC_KEY, canonicalizeJson(dataObj));
  }

  function constantTimeHexEq(a, b) {
    var s1 = String(a || "").toLowerCase();
    var s2 = String(b || "").toLowerCase();
    if (s1.length !== s2.length || s1.length === 0) return false;
    var diff = 0;
    for (var i = 0; i < s1.length; i++) {
      diff |= s1.charCodeAt(i) ^ s2.charCodeAt(i);
    }
    return diff === 0;
  }

  function isValidPrehashedPin(hashValue, saltB64) {
    var hash = String(hashValue || "").trim();
    var salt = base64ToBytes(saltB64);
    if (!hash || !salt) return false;
    if (hash.indexOf("pbkdf2:sha256:") === 0) {
      var parts = hash.split(":");
      if (parts.length !== 4) return false;
      var iters = Number(parts[2]);
      if (!Number.isInteger(iters) || iters < 100000 || iters > 500000) return false;
      var dk = base64ToBytes(parts[3]);
      return salt.length >= 16 && dk !== null && dk.length === 32;
    }
    var leg = base64ToBytes(hash);
    return salt.length >= 8 && leg !== null && leg.length === 32;
  }

  function verifyPresetObject(rootObj) {
    if (!rootObj || typeof rootObj !== "object" || Array.isArray(rootObj)) {
      return { valid: false, reason: "invalid_json" };
    }
    if (!rootObj.data || typeof rootObj.data !== "object" || Array.isArray(rootObj.data)) {
      return { valid: false, reason: "missing_data" };
    }
    if (!rootObj.data.restrictions || typeof rootObj.data.restrictions !== "object") {
      return { valid: false, reason: "missing_restrictions" };
    }
    var sig = String(rootObj.signature || "").trim();
    if (!/^[a-fA-F0-9]{64}$/.test(sig)) {
      return { valid: false, reason: "missing_signature" };
    }
    var expected = signPresetData(rootObj.data);
    var ok = constantTimeHexEq(expected, sig);
    if (!ok && !Object.prototype.hasOwnProperty.call(rootObj.data, "perAppInternetBlocked")) {
      var restored = {};
      Object.keys(rootObj.data).forEach(function (k) { restored[k] = rootObj.data[k]; });
      restored.perAppInternetBlocked = [];
      ok = constantTimeHexEq(signPresetData(restored), sig);
    }
    if (!ok) {
      return { valid: false, reason: "signature_mismatch" };
    }
    var d = rootObj.data;
    if (d.adminPin) {
      if (!isValidPrehashedPin(d.adminPin.pinHash, d.adminPin.pinSalt)) {
        return { valid: false, reason: "invalid_pin_hash" };
      }
    }
    var activeRestrictions = 0;
    Object.keys(d.restrictions).forEach(function (k) {
      if (d.restrictions[k] === true) activeRestrictions++;
    });
    var extras = Array.isArray(d.playStoreExtras) ? d.playStoreExtras : [];
    var storeMode = d.playStoreMode || "cerrada";
    var storeCount = computeStoreCount(storeMode, extras);

    return {
      valid: true,
      reason: "ok",
      summary: {
        presetName: String(rootObj.presetName || "Custom Preset").trim(),
        masterProfileId: d.masterProfileId || "",
        storeMode: storeMode,
        networkMode: d.networkMode || "dns_filtrado",
        storeCount: storeCount,
        extrasCount: extras.length,
        activeRestrictions: activeRestrictions,
        hasAdminPin: Boolean(d.adminPin && d.adminPin.pinHash && d.adminPin.pinSalt),
        stealthModeEnabled: Boolean(d.stealthModeEnabled),
        createdAt: rootObj.createdAt || null
      }
    };
  }

  /* ── PIN Validation (mirrors PinManager.isTrivialPin) ────────────────── */
  function validatePin(pin) {
    var p = String(pin || "").trim();
    if (!/^\d{4,16}$/.test(p)) {
      return { ok: false, reason: "length" };
    }
    var allSame = true;
    for (var i = 1; i < p.length; i++) {
      if (p[i] !== p[0]) { allSame = false; break; }
    }
    if (allSame) return { ok: false, reason: "repeated" };

    var asc = true;
    var desc = true;
    for (var j = 1; j < p.length; j++) {
      var prev = p.charCodeAt(j - 1);
      var curr = p.charCodeAt(j);
      if (curr !== prev + 1) asc = false;
      if (curr !== prev - 1) desc = false;
    }
    if (asc || desc) return { ok: false, reason: "sequential" };

    var common = {
      "0000": 1, "1111": 1, "1234": 1, "4321": 1, "1212": 1,
      "2580": 1, "0852": 1, "1122": 1, "1357": 1, "2468": 1,
      "12345": 1, "54321": 1, "123456": 1, "654321": 1, "0123": 1
    };
    if (common[p]) return { ok: false, reason: "common" };
    return { ok: true, reason: "ok" };
  }

  async function hashAdminPin(pin, saltOverrideBytes) {
    var p = String(pin || "").trim();
    var check = validatePin(p);
    if (!check.ok) throw new Error("INVALID_PIN:" + check.reason);
    var salt = saltOverrideBytes instanceof Uint8Array ? saltOverrideBytes : randomBytes(SALT_LEN);
    var pwBytes = utf8ToBytes(p);
    var dk;
    if (typeof crypto !== "undefined" && crypto.subtle && typeof crypto.subtle.importKey === "function") {
      try {
        var key = await crypto.subtle.importKey("raw", pwBytes, "PBKDF2", false, ["deriveBits"]);
        var bits = await crypto.subtle.deriveBits(
          { name: "PBKDF2", salt: salt, iterations: PBKDF2_ITERATIONS, hash: "SHA-256" },
          key,
          PBKDF2_KEY_LEN * 8
        );
        dk = new Uint8Array(bits);
      } catch (e) {
        dk = pbkdf2Sha256Pure(pwBytes, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_LEN);
      }
    } else {
      dk = pbkdf2Sha256Pure(pwBytes, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_LEN);
    }
    return {
      pinHash: "pbkdf2:sha256:" + PBKDF2_ITERATIONS + ":" + bytesToBase64(dk),
      pinSalt: bytesToBase64(salt)
    };
  }

  /* ── Package & Play URL Extraction ───────────────────────────────────── */
  function extractPackageFromInput(raw) {
    var trimmed = String(raw || "").trim();
    if (!trimmed) return null;
    if (/^https?:\/\//i.test(trimmed) || trimmed.toLowerCase().indexOf("play.google.com") >= 0) {
      var m = trimmed.match(/[?&]id=([a-zA-Z0-9._]+)/);
      if (m && m[1] && PACKAGE_REGEX.test(m[1])) return m[1];
      return null;
    }
    return PACKAGE_REGEX.test(trimmed) ? trimmed : null;
  }

  function computeStoreCount(storeMode, extras) {
    var mode = Catalog ? Catalog.canonicalStoreMode(storeMode) : (storeMode || "cerrada");
    if (!Catalog || mode === "cerrada") return 0;
    var set = {};
    if (mode !== "personalizado") {
      Catalog.defaultStoreAppsForMode(mode).forEach(function (pkg) { set[pkg] = true; });
    }
    (extras || []).forEach(function (ex) {
      if (!ex || !ex.packageName) return;
      if (ex.status === "blocked") delete set[ex.packageName];
      else set[ex.packageName] = true;
    });
    return Object.keys(set).length;
  }

  /* ── State <-> Wire Preset JSON Conversion ───────────────────────────── */
  function createDefaultState(profileId) {
    var canonId = Catalog.canonicalProfileId(profileId);
    var prof = Catalog.PROFILE_BY_ID[canonId] || Catalog.PROFILE_BY_ID.kosher_estricto;
    var storeApps = {};
    var appAccess = {};
    Catalog.CATALOG.forEach(function (item) {
      storeApps[item.packageName] = Catalog.isAppInModeDefault(item, prof.storeMode);
      appAccess[item.packageName] = item.access || "full";
    });
    return {
      presetName: prof.labelEn + " Preset",
      baseProfileId: prof.id,
      networkMode: prof.networkMode,
      googleAccountInternet: prof.googleAccountInternet,
      storeMode: prof.storeMode,
      iabFinderMode: prof.iabMode,
      offlineInstallRequiresPin: prof.offlineInstallRequiresPin,
      restrictions: Object.assign({}, prof.restrictions),
      switches: Object.assign({}, prof.switches),
      storeApps: storeApps,
      appAccess: appAccess,
      customApps: [], // [{ packageName, label, access }]
      internetAllowedApps: prof.internetAllowedApps.slice(),
      hageziAutoUpdate: true,
      hageziCategories: Object.assign({}, Catalog.DEFAULT_HAGEZI_CATEGORIES),
      perAppInternetBlocked: Catalog.DEFAULT_PER_APP_INTERNET_BLOCKED.slice(),
      suspendedPackages: Catalog.DEFAULT_SUSPENDED_PACKAGES.slice(),
      watermarkEnabled: false,
      watermarkStyle: "CIRCLE",
      watermarkOpacity: 70,
      watermarkPosition: "BOTTOM_END",
      watermarkSize: "medium",
      storeIconVisible: true,
      googleVerifyIconVisible: true,
      stealthModeEnabled: false,
      adminPin: null, // optional { pinHash, pinSalt }
      adminPinPlainTemp: "" // only held in memory while editing, NEVER written to JSON
    };
  }

  function buildPlayStoreExtras(state) {
    var extras = [];
    var mode = Catalog.canonicalStoreMode(state.storeMode || "cerrada");
    var seen = {};

    if (mode === "cerrada") return extras;

    Catalog.CATALOG.forEach(function (item) {
      var pkg = item.packageName;
      var enabled = Boolean(state.storeApps && state.storeApps[pkg]);
      var access = (state.appAccess && state.appAccess[pkg]) || item.access || "full";
      var defaultEnabled = Catalog.isAppInModeDefault(item, mode);
      var defaultAccess = item.access || "full";

      if (mode === "personalizado") {
        if (enabled) {
          extras.push({ packageName: pkg, label: item.label, access: access, status: "enabled", bundle: item.bundle });
          seen[pkg] = true;
        }
      } else if (enabled !== defaultEnabled || (enabled && access !== defaultAccess)) {
        extras.push({
          packageName: pkg,
          label: item.label,
          access: access,
          status: enabled ? "enabled" : "blocked",
          bundle: item.bundle
        });
        seen[pkg] = true;
      }
    });

    (state.customApps || []).forEach(function (c) {
      if (!c || !c.packageName || seen[c.packageName]) return;
      if (!PACKAGE_REGEX.test(c.packageName)) return;
      if (Catalog.NEVER_OFFERED.indexOf(c.packageName) >= 0) return;
      extras.push({
        packageName: c.packageName,
        label: String(c.label || c.packageName).slice(0, 60),
        access: c.access === "noweb" ? "noweb" : "full",
        status: "enabled",
        bundle: "catalog_only"
      });
      seen[c.packageName] = true;
    });

    return extras;
  }

  function buildPresetFromState(state, createdAtMs) {
    var name = String(state.presetName || "").trim() || "Custom Mikud Preset";
    var storeMode = Catalog.canonicalStoreMode(state.storeMode || "cerrada");
    var baseId = Catalog.canonicalProfileId(state.baseProfileId || "tienda_personalizada");
    var wmSize = (state.watermarkSize === "small" || state.watermarkSize === "large") ? state.watermarkSize : "medium";
    var data = {
      restrictions: Object.assign({}, state.restrictions),
      networkMode: state.networkMode || "dns_filtrado",
      googleAccountInternet: Boolean(state.googleAccountInternet),
      internetAllowedApps: (state.internetAllowedApps || []).slice().sort(),
      offlineInstallRequiresPin: Boolean(state.offlineInstallRequiresPin),
      masterProfileId: baseId,
      playStoreMode: storeMode,
      playStoreExtras: buildPlayStoreExtras(Object.assign({}, state, { storeMode: storeMode })),
      iabFinderMode: state.iabFinderMode || "standard",
      storeIconVisible: state.storeIconVisible !== false,
      googleVerifyIconVisible: state.googleVerifyIconVisible !== false,
      stealthModeEnabled: Boolean(state.stealthModeEnabled),
      hageziAutoUpdate: Boolean(state.hageziAutoUpdate),
      hageziCategories: Object.assign({}, state.hageziCategories),
      watermarkEnabled: Boolean(state.watermarkEnabled),
      watermarkStyle: state.watermarkStyle || "CIRCLE",
      watermarkOpacity: Math.max(15, Math.min(100, Number(state.watermarkOpacity) || 70)),
      watermarkPosition: state.watermarkPosition || "BOTTOM_END",
      watermarkSize: wmSize,
      perAppInternetBlocked: Array.isArray(state.perAppInternetBlocked)
        ? state.perAppInternetBlocked.slice()
        : Catalog.DEFAULT_PER_APP_INTERNET_BLOCKED.slice(),
      suspendedPackages: Array.isArray(state.suspendedPackages)
        ? state.suspendedPackages.slice()
        : Catalog.DEFAULT_SUSPENDED_PACKAGES.slice()
    };

    var sw = state.switches || {};
    Object.keys(sw).forEach(function (k) {
      data[k] = Boolean(sw[k]);
    });
    // Retired legacy flags kept strictly false in generated presets
    data.chromePolicyEnabled = false;
    data.chromeWhitelistOnly = false;
    data.kioskLockTask = false;

    if (state.adminPin && isValidPrehashedPin(state.adminPin.pinHash, state.adminPin.pinSalt)) {
      data.adminPin = {
        pinHash: state.adminPin.pinHash,
        pinSalt: state.adminPin.pinSalt
      };
    }

    return {
      presetName: name,
      createdAt: typeof createdAtMs === "number" ? createdAtMs : Date.now(),
      version: 1,
      data: data,
      signature: signPresetData(data)
    };
  }

  function parsePresetIntoState(rootObj) {
    var check = verifyPresetObject(rootObj);
    if (!check.valid) return { ok: false, reason: check.reason };
    var d = rootObj.data;
    var baseId = Catalog.canonicalProfileId(d.masterProfileId);
    var state = createDefaultState(baseId);
    state.presetName = String(rootObj.presetName || state.presetName).trim();
    if (d.networkMode) state.networkMode = d.networkMode;
    if (typeof d.googleAccountInternet === "boolean") state.googleAccountInternet = d.googleAccountInternet;
    if (d.playStoreMode) state.storeMode = Catalog.canonicalStoreMode(d.playStoreMode);
    if (d.iabFinderMode) state.iabFinderMode = d.iabFinderMode;
    if (typeof d.offlineInstallRequiresPin === "boolean") state.offlineInstallRequiresPin = d.offlineInstallRequiresPin;
    if (Array.isArray(d.internetAllowedApps)) state.internetAllowedApps = d.internetAllowedApps.slice();
    if (typeof d.storeIconVisible === "boolean") state.storeIconVisible = d.storeIconVisible;
    if (typeof d.googleVerifyIconVisible === "boolean") state.googleVerifyIconVisible = d.googleVerifyIconVisible;
    if (typeof d.stealthModeEnabled === "boolean") state.stealthModeEnabled = d.stealthModeEnabled;
    if (typeof d.hageziAutoUpdate === "boolean") state.hageziAutoUpdate = d.hageziAutoUpdate;
    if (d.hageziCategories && typeof d.hageziCategories === "object") {
      state.hageziCategories = Object.assign({}, state.hageziCategories, d.hageziCategories);
    }
    if (Array.isArray(d.perAppInternetBlocked)) state.perAppInternetBlocked = d.perAppInternetBlocked.slice();
    if (Array.isArray(d.suspendedPackages)) state.suspendedPackages = d.suspendedPackages.slice();
    if (typeof d.watermarkEnabled === "boolean") state.watermarkEnabled = d.watermarkEnabled;
    if (d.watermarkStyle) state.watermarkStyle = d.watermarkStyle;
    if (typeof d.watermarkOpacity === "number") state.watermarkOpacity = d.watermarkOpacity;
    if (d.watermarkPosition) state.watermarkPosition = d.watermarkPosition;
    if (d.watermarkSize === "small" || d.watermarkSize === "medium" || d.watermarkSize === "large") {
      state.watermarkSize = d.watermarkSize;
    }

    if (d.restrictions && typeof d.restrictions === "object") {
      Object.keys(d.restrictions).forEach(function (k) {
        var norm = k === "no_apps_control" ? "no_control_apps" : k;
        state.restrictions[norm] = Boolean(d.restrictions[k]);
      });
    }

    Object.keys(state.switches).forEach(function (k) {
      if (typeof d[k] === "boolean") state.switches[k] = d[k];
    });
    state.switches.chromePolicyEnabled = false;
    state.switches.chromeWhitelistOnly = false;
    state.switches.kioskLockTask = false;

    // Rebuild storeApps & customApps from bundle-based storeMode + playStoreExtras
    Catalog.CATALOG.forEach(function (item) {
      state.storeApps[item.packageName] = Catalog.isAppInModeDefault(item, state.storeMode);
      state.appAccess[item.packageName] = item.access || "full";
    });
    state.customApps = [];
    if (Array.isArray(d.playStoreExtras)) {
      d.playStoreExtras.forEach(function (ex) {
        if (!ex || !ex.packageName) return;
        var pkg = String(ex.packageName).trim();
        var access = ex.access === "noweb" ? "noweb" : "full";
        var enabled = ex.status !== "blocked";
        if (Catalog.CATALOG_BY_PKG[pkg]) {
          state.storeApps[pkg] = enabled;
          state.appAccess[pkg] = access;
        } else if (enabled) {
          state.customApps.push({ packageName: pkg, label: String(ex.label || pkg), access: access });
        }
      });
    }

    if (d.adminPin && isValidPrehashedPin(d.adminPin.pinHash, d.adminPin.pinSalt)) {
      state.adminPin = { pinHash: d.adminPin.pinHash, pinSalt: d.adminPin.pinSalt };
    } else {
      state.adminPin = null;
    }

    return { ok: true, state: state, summary: check.summary };
  }

  /* ── LocalStorage Handoff (Preset Studio -> WebADB Installer) ────────── */
  function saveHandoffPreset(presetObjOrJson, meta) {
    try {
      var jsonStr = typeof presetObjOrJson === "string"
        ? presetObjOrJson
        : JSON.stringify(presetObjOrJson, null, 2);
      localStorage.setItem(HANDOFF_KEY, JSON.stringify({
        json: jsonStr,
        meta: meta || {},
        savedAt: Date.now()
      }));
      return true;
    } catch (e) {
      return false;
    }
  }

  function loadHandoffPreset() {
    try {
      var raw = localStorage.getItem(HANDOFF_KEY);
      if (!raw) return null;
      var parsed = JSON.parse(raw);
      if (!parsed || typeof parsed.json !== "string") return null;
      var obj = JSON.parse(parsed.json);
      var check = verifyPresetObject(obj);
      if (!check.valid) return null;
      return { json: parsed.json, obj: obj, summary: check.summary, savedAt: parsed.savedAt || 0 };
    } catch (e) {
      return null;
    }
  }

  function clearHandoffPreset() {
    try { localStorage.removeItem(HANDOFF_KEY); } catch (e) {}
  }

  return {
    PRESET_HMAC_KEY: PRESET_HMAC_KEY,
    PBKDF2_ITERATIONS: PBKDF2_ITERATIONS,
    HANDOFF_KEY: HANDOFF_KEY,
    utf8ToBytes: utf8ToBytes,
    utf8ToBase64: utf8ToBase64,
    bytesToHex: bytesToHex,
    bytesToBase64: bytesToBase64,
    base64ToBytes: base64ToBytes,
    sha256Hex: sha256Hex,
    hmacSha256Hex: hmacSha256Hex,
    pbkdf2Sha256Pure: pbkdf2Sha256Pure,
    canonicalizeJson: canonicalizeJson,
    signPresetData: signPresetData,
    verifyPresetObject: verifyPresetObject,
    isValidPrehashedPin: isValidPrehashedPin,
    validatePin: validatePin,
    hashAdminPin: hashAdminPin,
    extractPackageFromInput: extractPackageFromInput,
    computeStoreCount: computeStoreCount,
    createDefaultState: createDefaultState,
    buildPresetFromState: buildPresetFromState,
    parsePresetIntoState: parsePresetIntoState,
    saveHandoffPreset: saveHandoffPreset,
    loadHandoffPreset: loadHandoffPreset,
    clearHandoffPreset: clearHandoffPreset
  };
});
