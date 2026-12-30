// Pure logic helpers for Mikud WebADB installer:
// account/user parsing, CVE-2025-48633 detection, Setup-State compatibility kill-switch,
// Dry-Run + atomic Setup-State command builder/parser, and Level 3 safe bypass plan.
// Zero DOM / WebUSB dependencies.
(function (root, factory) {
  "use strict";
  var mod = factory();
  if (typeof module === "object" && module.exports) {
    module.exports = mod;
  }
  if (root) {
    root.MikudBypassLogic = mod;
  }
})(typeof window !== "undefined" ? window : (typeof globalThis !== "undefined" ? globalThis : this), function () {
  "use strict";

  var VALID_PKG_RE = /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$/;
  var VALID_DEX_PATH_RE = /^\/data\/local\/tmp\/[a-zA-Z0-9._-]+$/;
  var VALID_ADMIN_CLASS_RE = /^\.?[a-zA-Z0-9_.]+$/;
  var CVE_2025_48633_PATCH_DATE = "2025-12-01";
  var KEYBOARD_SAFETY_RE = /inputmethod|honeyboard|gboard|swiftkey|ime\b/i;
  var UNBYPASSABLE_TYPE_RE = /work|knox|enterprise|mdm|xiaomi|miui/i;
  var XIAOMI_BRAND_RE = /xiaomi|redmi|poco/i;

  var DEFAULT_SETUP_COMPAT_CONFIG = Object.freeze({
    version: 1,
    setupStateEnabled: true,
    minSdk: 31,
    blockedRules: []
  });

  var PROTECTED_PACKAGES = Object.freeze([
    "com.android.settings",
    "com.android.systemui",
    "android",
    "com.google.android.setupwizard",
    "com.android.phone",
    "com.android.providers.telephony",
    "com.android.shell",
    "com.android.providers.settings",
    "com.android.providers.contacts",
    "com.google.android.webview",
    "com.android.webview",
    "com.samsung.android.kgclient",
    "com.sec.enterprise.knox.cloudmdm.smdms",
    "com.xiaomi.account",
    "com.xiaomi.finddevice",
    "com.miui.securitycenter",
    "com.google.android.inputmethod.latin",
    "com.samsung.android.honeyboard",
    "org.mikud.app"
  ]);

  var KNOWN_OFFENDERS = Object.freeze([
    "com.facebook.katana",
    "com.facebook.orca",
    "com.instagram.android",
    "com.whatsapp",
    "com.microsoft.office.outlook",
    "com.google.android.gm",
    "com.samsung.android.email.provider"
  ]);

  var ACCOUNT_PKG_MAP = Object.freeze({
    "com.google": "com.google.android.gms",
    "com.google.work": "com.google.android.gms",
    "com.google.android.gm.pop3": "com.google.android.gm",
    "com.google.android.gm.exchange": "com.google.android.gm",
    "com.google.android.gm.legacyimap": "com.google.android.gm",
    "com.google.android.apps.tachyon": "com.google.android.apps.tachyon",
    "com.osp.app.signin": "com.samsung.android.mobileservice",
    "com.samsung.android.mobileservice": "com.samsung.android.mobileservice",
    "com.samsung.android.scloud": "com.samsung.android.scloud",
    "com.samsung.android.email": "com.samsung.android.email.provider",
    "com.samsung.android.email.provider": "com.samsung.android.email.provider",
    "com.xiaomi": "com.xiaomi.account",
    "com.xiaomi.account": "com.xiaomi.account",
    "com.miui.cloudservice": "com.miui.cloudservice",
    "com.huawei.hwid": "com.huawei.hwid",
    "com.microsoft.office.outlook": "com.microsoft.office.outlook",
    "com.microsoft.workaccount": "com.azure.authenticator",
    "com.microsoft.skydrive": "com.microsoft.skydrive",
    "com.microsoft.teams": "com.microsoft.teams",
    "com.whatsapp": "com.whatsapp",
    "com.whatsapp.w4b": "com.whatsapp.w4b",
    "com.facebook.auth.login": "com.facebook.katana",
    "com.facebook.messenger": "com.facebook.orca",
    "com.instagram.android": "com.instagram.android",
    "us.zoom.videomeetings": "us.zoom.videomeetings",
    "org.telegram.messenger": "org.telegram.messenger",
    "org.telegram.plus": "org.telegram.plus",
    "org.thunderdog.challegram": "org.thunderdog.challegram",
    "com.viber.voip": "com.viber.voip",
    "com.skype.raider": "com.skype.raider",
    "com.snapchat.android": "com.snapchat.android",
    "com.twitter.android": "com.twitter.android",
    "com.spotify.music": "com.spotify.music",
    "com.duolingo": "com.duolingo"
  });

  function isCve202548633Patched(sdkVersion, securityPatch) {
    var sdk = Number(sdkVersion) || 0;
    if (sdk >= 36) return true;
    if (sdk >= 33) {
      var m = String(securityPatch || "").trim().match(/^(\d{4}-\d{2}-\d{2})/);
      if (m && m[1] >= CVE_2025_48633_PATCH_DATE) return true;
    }
    return false;
  }

  function canUseSetupStateBypass(sdkVersion) {
    return (Number(sdkVersion) || 0) >= 31;
  }

  function evaluateSetupStateCompatibility(opts) {
    opts = opts || {};
    var sdk = Number(opts.sdkVersion) || 0;
    var patchMatch = String(opts.securityPatch || "").trim().match(/^(\d{4}-\d{2}-\d{2})/);
    var patch = patchMatch ? patchMatch[1] : "";
    var mfr = String(opts.manufacturer || "").trim().toLowerCase();

    var cfg = (opts.compatConfig && typeof opts.compatConfig === "object" && !Array.isArray(opts.compatConfig))
      ? opts.compatConfig
      : DEFAULT_SETUP_COMPAT_CONFIG;

    var minSdk = (typeof cfg.minSdk === "number" && Number.isInteger(cfg.minSdk) && cfg.minSdk >= 31) ? cfg.minSdk : 31;
    if (sdk < minSdk) {
      return { allowed: false, reason: "sdk_too_low", ruleId: "" };
    }
    if (cfg.setupStateEnabled === false) {
      return { allowed: false, reason: "disabled_by_kill_switch", ruleId: "global" };
    }

    var rules = Array.isArray(cfg.blockedRules) ? cfg.blockedRules : [];
    for (var i = 0; i < rules.length; i++) {
      var rule = rules[i];
      if (!rule || typeof rule !== "object" || Array.isArray(rule)) continue;

      var hasMfr = rule.manufacturer !== undefined && rule.manufacturer !== null && rule.manufacturer !== "";
      var hasMinSdk = typeof rule.minSdk === "number" && Number.isInteger(rule.minSdk);
      var hasMaxSdk = typeof rule.maxSdk === "number" && Number.isInteger(rule.maxSdk);
      var hasMinPatch = typeof rule.minSecurityPatch === "string" && /^\d{4}-\d{2}-\d{2}$/.test(rule.minSecurityPatch.trim());
      var hasMaxPatch = typeof rule.maxSecurityPatch === "string" && /^\d{4}-\d{2}-\d{2}$/.test(rule.maxSecurityPatch.trim());
      if (!hasMfr && !hasMinSdk && !hasMaxSdk && !hasMinPatch && !hasMaxPatch) continue;

      if (hasMfr) {
        var list = Array.isArray(rule.manufacturer) ? rule.manufacturer : [rule.manufacturer];
        var mfrMatched = false;
        for (var j = 0; j < list.length; j++) {
          var token = String(list[j] || "").trim().toLowerCase();
          if (!token) continue;
          if (token === "*" || mfr.indexOf(token) >= 0) {
            mfrMatched = true;
            break;
          }
        }
        if (!mfrMatched) continue;
      }
      if (hasMinSdk && sdk < rule.minSdk) continue;
      if (hasMaxSdk && sdk > rule.maxSdk) continue;
      if (hasMinPatch && (!patch || patch < rule.minSecurityPatch.trim())) continue;
      if (hasMaxPatch && (!patch || patch > rule.maxSecurityPatch.trim())) continue;

      return {
        allowed: false,
        reason: String(rule.reason || "blocked_by_compat_rule"),
        ruleId: String(rule.id || "")
      };
    }

    return { allowed: true, reason: "allowed", ruleId: "" };
  }

  function parseUsersOutput(rawOutput) {
    var allUsers = [];
    if (!rawOutput || typeof rawOutput !== "string") {
      return { allUsers: allUsers, secondaryUsers: [] };
    }
    var lines = rawOutput.split(/\r?\n/);
    var userRe = /UserInfo\{(\d+):([^:]*):([^}]*)\}/g;
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i];
      var lowerLine = line.toLowerCase();
      var isPreCreated = lowerLine.indexOf("pre-created") >= 0 || lowerLine.indexOf("for_testing") >= 0;
      userRe.lastIndex = 0;
      var match;
      while ((match = userRe.exec(line)) !== null) {
        var id = parseInt(match[1], 10);
        var name = (match[2] || "").trim();
        var flags = (match[3] || "").trim();
        if (isNaN(id)) continue;
        allUsers.push({
          id: id,
          name: name || ("User " + id),
          flags: flags,
          isPrimary: id === 0,
          isPreCreated: isPreCreated,
          isDualMessenger: id === 95 || /dual/i.test(name),
          isSecureFolder: id === 150 || /knox|secure\s*folder/i.test(name),
          isWorkProfile: /work|managed/i.test(name),
          isPrivateSpace: /private/i.test(name)
        });
      }
    }
    var secondaryUsers = allUsers.filter(function (u) {
      return !u.isPrimary && !u.isPreCreated;
    });
    return { allUsers: allUsers, secondaryUsers: secondaryUsers };
  }

  function maskAccountName(name) {
    var s = String(name || "");
    if (s.indexOf("@") >= 0) return "[email]";
    return s.length > 3 ? s.slice(0, 2) + "***" : "***";
  }

  function parseActiveAccounts(rawOutput) {
    var seen = {};
    var out = [];
    if (!rawOutput || typeof rawOutput !== "string") return out;

    function addAccount(name, type) {
      var n = String(name || "").trim();
      var t = String(type || "").trim();
      if (!n || !t) return;
      var key = n + "|" + t;
      if (seen[key]) return;
      seen[key] = true;
      out.push({ name: n, type: t, label: t + " (" + maskAccountName(n) + ")" });
    }

    var accountRegex = /Account\s*\{?\s*name[=:]\s*([^\s,]+)[^}]*?type[=:]\s*([^\s,}]+)/gi;
    var m;
    while ((m = accountRegex.exec(rawOutput)) !== null) {
      addAccount(m[1], m[2]);
    }

    if (out.length === 0) {
      var fallbackRegex = /name=([^\s,]+)[^}]*?type=([^\s}]+)/gi;
      while ((m = fallbackRegex.exec(rawOutput)) !== null) {
        addAccount(m[1], m[2]);
      }
    }
    return out;
  }

  function parseAuthenticatorMapping(dumpsysOutput) {
    var map = {};
    if (!dumpsysOutput || typeof dumpsysOutput !== "string") return map;

    var descRegex = /AuthenticatorDescription\s*\{\s*type=([^,\s]+),\s*packageName=([^,\s]+)/gi;
    var m;
    while ((m = descRegex.exec(dumpsysOutput)) !== null) {
      if (m[1] && m[2]) map[m[1].trim()] = m[2].trim();
    }
    var serviceRegex = /ComponentInfo\{([^\/\}]+)\/[^\}]+\}[\s\S]{1,400}?type=([^\s,]+)/gi;
    while ((m = serviceRegex.exec(dumpsysOutput)) !== null) {
      if (m[1] && m[2] && !map[m[2].trim()]) {
        map[m[2].trim()] = m[1].trim();
      }
    }
    return map;
  }

  function parseQueryServicesPackages(rawOutput) {
    var seen = {};
    var out = [];
    if (!rawOutput || typeof rawOutput !== "string") return out;
    var re = /packageName=([a-zA-Z0-9_.]+)/g;
    var m;
    while ((m = re.exec(rawOutput)) !== null) {
      var pkg = (m[1] || "").trim();
      if (VALID_PKG_RE.test(pkg) && !seen[pkg]) {
        seen[pkg] = true;
        out.push(pkg);
      }
    }
    return out;
  }

  function parsePackageListOutput(rawOutput) {
    var set = {};
    if (!rawOutput || typeof rawOutput !== "string") return set;
    var lines = rawOutput.split(/\r?\n/);
    for (var i = 0; i < lines.length; i++) {
      var trimmed = lines[i].trim();
      if (trimmed.indexOf("package:") === 0) {
        var pkg = trimmed.slice(8).trim();
        if (VALID_PKG_RE.test(pkg)) set[pkg] = true;
      }
    }
    return set;
  }

  function isProtectedPackage(pkg, protectedPackages) {
    var list = Array.isArray(protectedPackages) ? protectedPackages : PROTECTED_PACKAGES;
    if (!pkg || typeof pkg !== "string" || !VALID_PKG_RE.test(pkg)) return true;
    if (KEYBOARD_SAFETY_RE.test(pkg)) return true;
    for (var i = 0; i < list.length; i++) {
      var p = list[i];
      if (pkg === p || pkg.indexOf(p + ".") === 0) return true;
    }
    return false;
  }

  function resolvePackageForAccountType(accountType, authMap, installedSet, accountPkgMap) {
    if (!accountType || typeof accountType !== "string") return null;
    var inst = installedSet || {};
    var instKeys = Object.keys(inst);
    var hasInstalled = instKeys.length > 0;
    var fallbackMap = accountPkgMap || ACCOUNT_PKG_MAP;

    if (authMap && authMap[accountType]) {
      var mapped = authMap[accountType];
      if (!hasInstalled || inst[mapped]) return mapped;
    }
    if (fallbackMap && fallbackMap[accountType]) {
      var fm = fallbackMap[accountType];
      if (!hasInstalled || inst[fm]) return fm;
    }
    if (inst[accountType]) return accountType;
    for (var i = 0; i < instKeys.length; i++) {
      var p = instKeys[i];
      if (accountType === p || accountType.indexOf(p + ".") === 0) return p;
    }
    var stripped = accountType.replace(/\.(account|sync|login|auth|provider|exchange|pop3|legacyimap)$/i, "");
    if (inst[stripped]) return stripped;
    for (var j = 0; j < instKeys.length; j++) {
      if (instKeys[j].indexOf(stripped) === 0) return instKeys[j];
    }
    if (accountType.indexOf(".") >= 0 && VALID_PKG_RE.test(accountType)) {
      if (!hasInstalled || inst[accountType]) return accountType;
    }
    return null;
  }

  function buildBypassPlan(opts) {
    opts = opts || {};
    var activeAccounts = Array.isArray(opts.activeAccounts) ? opts.activeAccounts : [];
    var authMap = opts.authMap || {};
    var queryServicePackages = Array.isArray(opts.queryServicePackages) ? opts.queryServicePackages : [];
    var enabledSet = opts.enabledPackages || {};
    var installedSet = opts.installedPackages || {};
    var protectedList = Array.isArray(opts.protectedPackages) ? opts.protectedPackages : PROTECTED_PACKAGES;
    var pkgMap = opts.accountPkgMap || ACCOUNT_PKG_MAP;
    var offenders = Array.isArray(opts.knownOffenders) ? opts.knownOffenders : KNOWN_OFFENDERS;
    var manufacturer = String(opts.manufacturer || "");

    var candidates = {};
    var activeAccountPkgs = {};
    var unbypassableAccounts = [];
    var unresolvedAccounts = [];
    var hasGoogleAccount = false;
    var hasSamsungAccount = false;
    var hasXiaomiAccount = false;

    for (var i = 0; i < activeAccounts.length; i++) {
      var acc = activeAccounts[i];
      var type = (acc && acc.type) || "";
      var low = type.toLowerCase();
      if (low.indexOf("google") >= 0) hasGoogleAccount = true;
      if (low.indexOf("samsung") >= 0 || low.indexOf("osp") >= 0) hasSamsungAccount = true;
      if (low.indexOf("xiaomi") >= 0 || low.indexOf("miui") >= 0) hasXiaomiAccount = true;

      if (UNBYPASSABLE_TYPE_RE.test(type)) {
        unbypassableAccounts.push(acc);
        continue;
      }

      var pkg = resolvePackageForAccountType(type, authMap, installedSet, pkgMap);
      if (pkg && VALID_PKG_RE.test(pkg)) {
        if (isProtectedPackage(pkg, protectedList)) {
          unbypassableAccounts.push(acc);
        } else {
          activeAccountPkgs[pkg] = true;
          candidates[pkg] = true;
        }
      } else {
        unresolvedAccounts.push(acc);
      }
    }

    if (hasGoogleAccount) {
      [
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.gm",
        "com.android.vending",
        "com.google.android.apps.tachyon"
      ].forEach(function (p) { candidates[p] = true; });
    }
    if (hasSamsungAccount) {
      [
        "com.samsung.android.mobileservice",
        "com.osp.app.signin",
        "com.samsung.android.scloud",
        "com.samsung.android.authfw",
        "com.samsung.android.coreapps"
      ].forEach(function (p) { candidates[p] = true; });
    }
    if (queryServicePackages.length > 0) {
      queryServicePackages.forEach(function (p) {
        if (VALID_PKG_RE.test(p)) candidates[p] = true;
      });
    } else {
      offenders.forEach(function (p) {
        if (VALID_PKG_RE.test(p)) candidates[p] = true;
      });
    }

    var hasEnabled = Object.keys(enabledSet).length > 0;
    var hasInstalled = Object.keys(installedSet).length > 0;

    function isEligible(p) {
      if (!VALID_PKG_RE.test(p)) return false;
      if (isProtectedPackage(p, protectedList)) return false;
      if (hasEnabled) return Boolean(enabledSet[p]);
      if (hasInstalled) return Boolean(installedSet[p]);
      return true;
    }

    return {
      packagesToDisable: Object.keys(candidates).filter(isEligible),
      activeAccountPackages: Object.keys(activeAccountPkgs).filter(isEligible),
      unbypassableAccounts: unbypassableAccounts,
      unresolvedAccounts: unresolvedAccounts,
      hasGoogleAccount: hasGoogleAccount,
      hasSamsungAccount: hasSamsungAccount,
      hasXiaomiAccount: hasXiaomiAccount,
      isXiaomiDevice: XIAOMI_BRAND_RE.test(manufacturer)
    };
  }

  function classifyDpmError(rawOutput) {
    var low = String(rawOutput || "").toLowerCase();
    if (!low.trim()) return "unknown";

    if (
      low.indexOf("already a device owner") >= 0 ||
      low.indexOf("device owner is already set") >= 0 ||
      low.indexOf("is already the device owner") >= 0
    ) {
      return "owner_already_set";
    }
    if (
      low.indexOf("success") >= 0 ||
      low.indexOf("set to package") >= 0 ||
      low.indexOf("device owner set") >= 0
    ) {
      return "success";
    }
    if (
      low.indexOf("already some accounts") >= 0 ||
      low.indexOf("trying to set the device owner") >= 0 ||
      low.indexOf("accounts on the device") >= 0
    ) {
      return "accounts_present";
    }
    if (
      low.indexOf("already several users") >= 0 ||
      low.indexOf("non-system user") >= 0 ||
      low.indexOf("several users on the device") >= 0
    ) {
      return "multiple_users";
    }
    if (
      low.indexOf("unknown admin") >= 0 ||
      low.indexOf("not active admin") >= 0 ||
      low.indexOf("invalid component") >= 0 ||
      low.indexOf("illegalargumentexception") >= 0
    ) {
      return "unknown_admin";
    }
    if (
      low.indexOf("securityexception") >= 0 ||
      low.indexOf("not allowed") >= 0 ||
      low.indexOf("permission denied") >= 0
    ) {
      return "security_restriction";
    }
    if (
      (low.indexOf("can't set package") >= 0 && low.indexOf("as device owner") >= 0) ||
      (low.indexOf("cannot set") >= 0 && low.indexOf("as device owner") >= 0)
    ) {
      return "cant_set_owner";
    }
    return "unknown";
  }

  function buildAtomicSetupBypassCommand(opts) {
    opts = opts || {};
    var cleanDex = String(opts.dexPath || "/data/local/tmp/.mikud_setup_helper.dex").trim();
    var cleanPkg = String(opts.targetPackage || "org.mikud.app").trim();
    var cleanAdmin = String(opts.deviceAdmin || ".receiver.MikudAdminReceiver").trim();
    var uid = (typeof opts.userId === "number" && Number.isInteger(opts.userId) && opts.userId >= 0)
      ? opts.userId
      : (opts.userId === undefined ? 0 : -1);

    if (!VALID_DEX_PATH_RE.test(cleanDex)) {
      throw new Error("Invalid dexPath: " + cleanDex);
    }
    if (!VALID_PKG_RE.test(cleanPkg)) {
      throw new Error("Invalid targetPackage: " + cleanPkg);
    }
    if (!VALID_ADMIN_CLASS_RE.test(cleanAdmin)) {
      throw new Error("Invalid deviceAdmin: " + cleanAdmin);
    }
    if (uid < 0) {
      throw new Error("Invalid userId: " + opts.userId);
    }

    var shortAdmin = cleanAdmin.charAt(0) === "." ? cleanAdmin : ("." + cleanAdmin);
    var fullAdmin = cleanAdmin.charAt(0) === "." ? (cleanPkg + cleanAdmin) : cleanAdmin;
    var compShort = cleanPkg + "/" + shortAdmin;
    var compFull = cleanPkg + "/" + fullAdmin;

    // Single atomic POSIX sh block: zero USB round-trips while user_setup_complete == 0.
    // IMPORTANT: Never emit `;` immediately after `then` or `else` (fatal syntax error in POSIX sh / mksh).
    var dpmBlock = [
      'if [ "$F1_RC" -eq 0 ] && [ "$F1_OK" -eq 1 ]; then',
      " printf 'MK_STAGE=DPM_ATTEMPTED\\n';",
      ' DPM_BIN="dpm";',
      ' DPM_OUT=$(dpm set-device-owner --user "$UID_VAL" "$COMP_SHORT" 2>&1); DPM_RC=$?;',
      ' case "$DPM_OUT" in *"not found"*|*"No such file"*|*"inaccessible"*) DPM_BIN="cmd device_policy"; DPM_OUT=$(cmd device_policy set-device-owner --user "$UID_VAL" "$COMP_SHORT" 2>&1); DPM_RC=$? ;; esac;',
      ' case "$DPM_OUT" in *"Unknown admin"*|*"unknown admin"*|*"Invalid component"*|*"invalid component"*) DPM_OUT=$($DPM_BIN set-device-owner --user "$UID_VAL" "$COMP_FULL" 2>&1); DPM_RC=$? ;; esac;',
      "else",
      " printf 'MK_STAGE=HELPER_FAIL\\n';",
      "fi"
    ].join("");

    return [
      "trap '' HUP",
      "DEX='" + cleanDex + "'",
      'chmod 0444 "$DEX" 2>/dev/null || true',
      "UID_VAL='" + uid + "'",
      "COMP_SHORT='" + compShort + "'",
      "COMP_FULL='" + compFull + "'",
      "ORIG=$(settings --user \"$UID_VAL\" get secure user_setup_complete 2>/dev/null | tr -d '\\r\\n')",
      '[ "$ORIG" = "0" ] || ORIG="1"',
      "printf 'MK_ORIG=%s\\n' \"$ORIG\"",
      'DRY_PUT=$(settings --user "$UID_VAL" put secure user_setup_complete "$ORIG" 2>&1); DRY_PUT_RC=$?',
      "DRY_PUT_FLAT=$(printf '%s' \"$DRY_PUT\" | tr '\\r\\n' '  ')",
      "printf 'MK_DRY_PUT_RC=%s\\nMK_DRY_PUT=%s\\n' \"$DRY_PUT_RC\" \"$DRY_PUT_FLAT\"",
      'case "$DRY_PUT" in *[Ee]xception*|*[Ee]rror*|*[Dd]enied*|*SECURITY*) DRY_PUT_BAD=1 ;; *) DRY_PUT_BAD=0 ;; esac',
      'if [ "$DRY_PUT_RC" -ne 0 ] || [ "$DRY_PUT_BAD" -eq 1 ]; then printf \'MK_STAGE=DRY_PUT_FAIL\\n\'; rm -f "$DEX" 2>/dev/null || true; exit 0; fi',
      'DRY_H=$(CLASSPATH="$DEX" app_process /system/bin org.mikud.SetupHelper "$UID_VAL" 2>&1); DRY_H_RC=$?',
      "DRY_H_FLAT=$(printf '%s' \"$DRY_H\" | tr '\\r\\n' '  ')",
      'case "$DRY_H" in *"MIKUD_SETUP_OK:$UID_VAL"*) DRY_H_OK=1 ;; *) DRY_H_OK=0 ;; esac',
      "printf 'MK_DRY_H_RC=%s\\nMK_DRY_H_OK=%s\\nMK_DRY_H=%s\\n' \"$DRY_H_RC\" \"$DRY_H_OK\" \"$DRY_H_FLAT\"",
      'if [ "$DRY_H_RC" -ne 0 ] || [ "$DRY_H_OK" -ne 1 ]; then printf \'MK_STAGE=DRY_HELPER_FAIL\\n\'; rm -f "$DEX" 2>/dev/null || true; exit 0; fi',
      'PUT0=$(settings --user "$UID_VAL" put secure user_setup_complete 0 2>&1); PUT0_RC=$?',
      "PUT0_FLAT=$(printf '%s' \"$PUT0\" | tr '\\r\\n' '  ')",
      "printf 'MK_PUT0_RC=%s\\nMK_PUT0=%s\\n' \"$PUT0_RC\" \"$PUT0_FLAT\"",
      'case "$PUT0" in *[Ee]xception*|*[Ee]rror*|*[Dd]enied*|*SECURITY*) PUT0_BAD=1 ;; *) PUT0_BAD=0 ;; esac',
      'if [ "$PUT0_RC" -ne 0 ] || [ "$PUT0_BAD" -eq 1 ]; then printf \'MK_STAGE=PUT0_FAIL\\n\'; rm -f "$DEX" 2>/dev/null || true; exit 0; fi',
      'F1=$(CLASSPATH="$DEX" app_process /system/bin org.mikud.SetupHelper "$UID_VAL" 2>&1); F1_RC=$?',
      "F1_FLAT=$(printf '%s' \"$F1\" | tr '\\r\\n' '  ')",
      'case "$F1" in *"MIKUD_SETUP_OK:$UID_VAL"*) F1_OK=1 ;; *) F1_OK=0 ;; esac',
      "printf 'MK_F1_RC=%s\\nMK_F1_OK=%s\\nMK_F1=%s\\n' \"$F1_RC\" \"$F1_OK\" \"$F1_FLAT\"",
      'DPM_RC=1; DPM_OUT=""',
      dpmBlock,
      'PUT1=$(settings --user "$UID_VAL" put secure user_setup_complete "$ORIG" 2>&1); PUT1_RC=$?',
      "PUT1_FLAT=$(printf '%s' \"$PUT1\" | tr '\\r\\n' '  ')",
      'F2=$(CLASSPATH="$DEX" app_process /system/bin org.mikud.SetupHelper "$UID_VAL" 2>&1); F2_RC=$?',
      "F2_FLAT=$(printf '%s' \"$F2\" | tr '\\r\\n' '  ')",
      'case "$F2" in *"MIKUD_SETUP_OK:$UID_VAL"*) F2_OK=1 ;; *) F2_OK=0 ;; esac',
      "printf 'MK_RESTORE_PUT_RC=%s\\nMK_RESTORE_PUT=%s\\n' \"$PUT1_RC\" \"$PUT1_FLAT\"",
      "printf 'MK_F2_RC=%s\\nMK_F2_OK=%s\\nMK_F2=%s\\n' \"$F2_RC\" \"$F2_OK\" \"$F2_FLAT\"",
      "printf 'MK_DPM_RC=%s\\nMK_DPM_BEGIN\\n%s\\nMK_DPM_END\\n' \"$DPM_RC\" \"$DPM_OUT\"",
      'rm -f "$DEX" 2>/dev/null || true'
    ].join("; ");
  }

  function parseAtomicSetupBypassOutput(rawOutput) {
    var raw = String(rawOutput || "").replace(/\r/g, "");
    function getField(name) {
      var re = new RegExp("^" + name + "=(.*)$", "m");
      var m = raw.match(re);
      return m ? m[1].trim() : "";
    }

    var orig = getField("MK_ORIG") || "1";
    var stageRaw = getField("MK_STAGE").toUpperCase();
    var dryPut = getField("MK_DRY_PUT");
    var dryHelper = getField("MK_DRY_H");
    var dryHelperOkField = getField("MK_DRY_H_OK");
    var put0 = getField("MK_PUT0");
    var f1 = getField("MK_F1");
    var f1OkField = getField("MK_F1_OK");
    var f2 = getField("MK_F2");
    var f2OkField = getField("MK_F2_OK");
    var restorePut = getField("MK_RESTORE_PUT");
    var restorePutRcStr = getField("MK_RESTORE_PUT_RC");
    var dpmRcStr = getField("MK_DPM_RC");
    var dpmRc = dpmRcStr !== "" ? parseInt(dpmRcStr, 10) : -1;

    var stage = "unknown";
    if (stageRaw === "DRY_PUT_FAIL") stage = "dry_put_fail";
    else if (stageRaw === "DRY_HELPER_FAIL") stage = "dry_helper_fail";
    else if (stageRaw === "PUT0_FAIL") stage = "put0_fail";
    else if (stageRaw === "HELPER_FAIL") stage = "helper_fail";
    else if (stageRaw === "DPM_ATTEMPTED") stage = "dpm_attempted";

    var dpmOutput = "";
    var dpmMatch = raw.match(/MK_DPM_BEGIN\n([\s\S]*?)\nMK_DPM_END/);
    if (dpmMatch) dpmOutput = dpmMatch[1].trim();

    var dpmCode = stage === "dpm_attempted" ? classifyDpmError(dpmOutput) : "unknown";
    var restorePutHasError = /exception|error|denied|security/i.test(restorePut) ||
      (restorePutRcStr !== "" && parseInt(restorePutRcStr, 10) !== 0);
    var dryHelperOk = dryHelperOkField === "1" || dryHelper.indexOf("MIKUD_SETUP_OK:") >= 0;
    var f1Ok = f1OkField === "1" || f1.indexOf("MIKUD_SETUP_OK:") >= 0;
    var f2Ok = f2OkField === "1" || f2.indexOf("MIKUD_SETUP_OK:") >= 0;

    var touchedSetupState = !(stage === "dry_put_fail" || stage === "dry_helper_fail" || stage === "put0_fail");
    var restoredOk = !touchedSetupState ? true : (f2Ok && !restorePutHasError);

    var isXiaomiSecurityBlock = (stage === "dry_put_fail" || stage === "put0_fail") &&
      /securityexception|permission|write_secure_settings|denied/i.test(raw);

    var ok = stage === "dpm_attempted" && (dpmCode === "success" || dpmCode === "owner_already_set");

    return {
      ok: ok,
      orig: orig,
      stage: stage,
      dryPut: dryPut,
      dryHelper: dryHelper,
      dryHelperOk: dryHelperOk,
      touchedSetupState: touchedSetupState,
      put0: put0,
      f1: f1,
      f1Ok: f1Ok,
      f2: f2,
      f2Ok: f2Ok,
      restorePut: restorePut,
      dpmRc: dpmRc,
      dpmOutput: dpmOutput,
      dpmCode: dpmCode,
      restoredOk: restoredOk,
      isXiaomiSecurityBlock: isXiaomiSecurityBlock,
      rawOutput: raw.trim()
    };
  }

  return {
    VALID_PKG_RE: VALID_PKG_RE,
    VALID_DEX_PATH_RE: VALID_DEX_PATH_RE,
    VALID_ADMIN_CLASS_RE: VALID_ADMIN_CLASS_RE,
    CVE_2025_48633_PATCH_DATE: CVE_2025_48633_PATCH_DATE,
    DEFAULT_SETUP_COMPAT_CONFIG: DEFAULT_SETUP_COMPAT_CONFIG,
    PROTECTED_PACKAGES: PROTECTED_PACKAGES,
    KNOWN_OFFENDERS: KNOWN_OFFENDERS,
    ACCOUNT_PKG_MAP: ACCOUNT_PKG_MAP,
    isCve202548633Patched: isCve202548633Patched,
    canUseSetupStateBypass: canUseSetupStateBypass,
    evaluateSetupStateCompatibility: evaluateSetupStateCompatibility,
    parseUsersOutput: parseUsersOutput,
    parseActiveAccounts: parseActiveAccounts,
    parseAuthenticatorMapping: parseAuthenticatorMapping,
    parseQueryServicesPackages: parseQueryServicesPackages,
    parsePackageListOutput: parsePackageListOutput,
    isProtectedPackage: isProtectedPackage,
    resolvePackageForAccountType: resolvePackageForAccountType,
    buildBypassPlan: buildBypassPlan,
    classifyDpmError: classifyDpmError,
    buildAtomicSetupBypassCommand: buildAtomicSetupBypassCommand,
    parseAtomicSetupBypassOutput: parseAtomicSetupBypassOutput
  };
});
