"use strict";

const assert = require("assert");
const { spawnSync } = require("child_process");
const crypto = require("crypto");
const fs = require("fs");
const path = require("path");

function findPosixSh() {
  const candidates = ["sh", "/bin/sh", "/usr/bin/sh"];
  for (const cand of candidates) {
    const res = spawnSync(cand, ["-c", "echo ok"], { encoding: "utf8" });
    if (!res.error && res.status === 0 && (res.stdout || "").trim() === "ok") {
      return cand;
    }
  }
  return null;
}

function main() {
  const logic = require(path.resolve(__dirname, "../docs/installer/js/bypass-logic.js"));
  const dexMod = require(path.resolve(__dirname, "../docs/installer/js/setup-helper-dex.js"));
  const dexFilePath = path.resolve(__dirname, "../docs/installer/assets/setup-helper.dex");
  const compatPath = path.resolve(__dirname, "../docs/installer/setup-compat.json");
  const indexPath = path.resolve(__dirname, "../docs/installer/index.html");

  let passed = 0;
  function test(name, fn) {
    fn();
    passed++;
    console.log("  PASS: " + name);
  }

  console.log("Testing Mikud installer bypass-logic.js...");

  test("parseUsersOutput ignores pre-created and detects Dual/Secure/Work/Private", () => {
    const raw = [
      "Users:",
      "  UserInfo{0:Owner:4c13} running",
      "  UserInfo{10:Work profile:1030} running",
      "  UserInfo{95:DUAL_APP:20001010} running",
      "  UserInfo{150:Secure Folder:10001030} running",
      "  UserInfo{11:Private space:1010} running",
      "  UserInfo{12:Test:400} pre-created"
    ].join("\n");
    const res = logic.parseUsersOutput(raw);
    assert.strictEqual(res.secondaryUsers.length, 4);
    const byId = Object.fromEntries(res.secondaryUsers.map(u => [u.id, u]));
    assert.strictEqual(byId[95].isDualMessenger, true);
    assert.strictEqual(byId[150].isSecureFolder, true);
    assert.strictEqual(byId[10].isWorkProfile, true);
    assert.strictEqual(byId[11].isPrivateSpace, true);
    assert.strictEqual(byId[12], undefined);
  });

  test("parseActiveAccounts parses standard & fallback and masks emails", () => {
    const accounts = logic.parseActiveAccounts(
      "Account {name=user@example.com, type=com.google}\nAccount {name=whatsapp, type=com.whatsapp}"
    );
    assert.strictEqual(accounts.length, 2);
    assert.ok(accounts[0].label.includes("[email]"));
    assert.ok(!accounts[0].label.includes("user@example.com"));
  });

  test("isCve202548633Patched and evaluateSetupStateCompatibility", () => {
    assert.strictEqual(logic.isCve202548633Patched(32, "2026-01-01"), false);
    assert.strictEqual(logic.isCve202548633Patched(33, "2025-11-05"), false);
    assert.strictEqual(logic.isCve202548633Patched(33, "2025-12-01"), true);
    assert.strictEqual(logic.isCve202548633Patched(35, "2026-02-01"), true);
    assert.strictEqual(logic.isCve202548633Patched(36, ""), true);

    assert.deepStrictEqual(
      logic.evaluateSetupStateCompatibility({ sdkVersion: 30, securityPatch: "", manufacturer: "Google" }),
      { allowed: false, reason: "sdk_too_low", ruleId: "" }
    );
    assert.deepStrictEqual(
      logic.evaluateSetupStateCompatibility({ sdkVersion: 36, securityPatch: "2026-01-01", manufacturer: "Google" }),
      { allowed: true, reason: "allowed", ruleId: "" }
    );
    assert.strictEqual(
      logic.evaluateSetupStateCompatibility({
        sdkVersion: 36,
        securityPatch: "2026-01-01",
        manufacturer: "Google",
        compatConfig: { setupStateEnabled: false, minSdk: 31, blockedRules: [] }
      }).allowed,
      false
    );
    const cfg = {
      setupStateEnabled: true,
      minSdk: 31,
      blockedRules: [
        { id: "empty" },
        { id: "sams-2027", manufacturer: "samsung", minSdk: 36, minSecurityPatch: "2027-03-01", reason: "knox_block" }
      ]
    };
    assert.strictEqual(
      logic.evaluateSetupStateCompatibility({ sdkVersion: 36, securityPatch: "2027-03-05", manufacturer: "Samsung", compatConfig: cfg }).ruleId,
      "sams-2027"
    );
    assert.strictEqual(
      logic.evaluateSetupStateCompatibility({ sdkVersion: 36, securityPatch: "2026-12-01", manufacturer: "Samsung", compatConfig: cfg }).allowed,
      true
    );
  });

  test("buildBypassPlan protects org.mikud.app, Xiaomi, keyboards, and system packages", () => {
    const plan = logic.buildBypassPlan({
      activeAccounts: [
        { name: "u@example.com", type: "com.google" },
        { name: "mi", type: "com.xiaomi" }
      ],
      authMap: { "com.google": "com.google.android.gms" },
      queryServicePackages: [
        "com.google.android.gms",
        "com.xiaomi.account",
        "com.google.android.inputmethod.latin",
        "org.mikud.app"
      ],
      enabledPackages: {
        "com.google.android.gms": true,
        "com.google.android.gsf": true,
        "com.xiaomi.account": true,
        "com.google.android.inputmethod.latin": true,
        "org.mikud.app": true
      },
      installedPackages: {
        "com.google.android.gms": true,
        "com.google.android.gsf": true,
        "com.xiaomi.account": true,
        "com.google.android.inputmethod.latin": true,
        "org.mikud.app": true
      },
      manufacturer: "Xiaomi"
    });
    assert.strictEqual(plan.isXiaomiDevice, true);
    assert.strictEqual(plan.hasXiaomiAccount, true);
    assert.ok(plan.packagesToDisable.includes("com.google.android.gms"));
    assert.ok(!plan.packagesToDisable.includes("com.xiaomi.account"));
    assert.ok(!plan.packagesToDisable.includes("com.google.android.inputmethod.latin"));
    assert.ok(!plan.packagesToDisable.includes("org.mikud.app"));
  });

  test("classifyDpmError classifies all DPM responses", () => {
    assert.strictEqual(logic.classifyDpmError("Success: Device owner set to package org.mikud.app"), "success");
    assert.strictEqual(logic.classifyDpmError("already some accounts on the device"), "accounts_present");
    assert.strictEqual(logic.classifyDpmError("already several users on the device"), "multiple_users");
    assert.strictEqual(logic.classifyDpmError("device owner is already set"), "owner_already_set");
    assert.strictEqual(logic.classifyDpmError("Can't set package ComponentInfo{org.mikud.app/.receiver.MikudAdminReceiver} as device owner."), "cant_set_owner");
  });

  const shBin = findPosixSh();
  if (!shBin) throw new Error("No POSIX sh found");

  function runAtomic(stubs) {
    const cmd = logic.buildAtomicSetupBypassCommand({
      dexPath: "/data/local/tmp/.mikud_setup_helper.dex",
      targetPackage: "org.mikud.app",
      deviceAdmin: ".receiver.MikudAdminReceiver",
      userId: 0
    });
    assert.ok(!/\b(then|else|do)\s*;/.test(cmd), "Invalid POSIX token in command");
    const syntax = spawnSync(shBin, ["-n"], { input: cmd, encoding: "utf8" });
    assert.strictEqual(syntax.status, 0, "sh -n failed: " + (syntax.stderr || syntax.stdout));
    const res = spawnSync(shBin, ["-c", stubs + "\n" + cmd + "\n"], { encoding: "utf8" });
    assert.strictEqual(res.status, 0, "sh exited " + res.status + ": " + res.stderr);
    return logic.parseAtomicSetupBypassOutput((res.stdout || "") + "\n" + (res.stderr || ""));
  }

  test("atomic command runs Dry-Run before put 0 and succeeds end-to-end", () => {
    const p = runAtomic(`
      chmod() { return 0; }
      rm() { return 0; }
      settings() { if [ "$3" = "get" ]; then echo "1"; return 0; fi; return 0; }
      app_process() { echo "MIKUD_SETUP_OK:$3"; return 0; }
      dpm() { echo "Success: Device owner set to package org.mikud.app"; return 0; }
    `);
    assert.strictEqual(p.ok, true);
    assert.strictEqual(p.stage, "dpm_attempted");
    assert.strictEqual(p.dryHelperOk, true);
    assert.strictEqual(p.f1Ok, true);
    assert.strictEqual(p.f2Ok, true);
    assert.strictEqual(p.restoredOk, true);
    assert.ok(p.rawOutput.indexOf("MK_DRY_H_OK=1") < p.rawOutput.indexOf("MK_PUT0_RC=0"));
  });

  test("atomic command handles multiline ART warnings", () => {
    const p = runAtomic(`
      chmod() { return 0; }
      rm() { return 0; }
      settings() { if [ "$3" = "get" ]; then echo "1"; return 0; fi; return 0; }
      app_process() { echo "WARNING: linker" >&2; echo "MIKUD_SETUP_OK:$3"; return 0; }
      dpm() { echo "Success: Device owner set to package org.mikud.app"; return 0; }
    `);
    assert.strictEqual(p.ok, true);
    assert.strictEqual(p.restoredOk, true);
  });

  test("atomic command aborts on DRY_PUT_FAIL (Xiaomi) without calling put 0 or app_process", () => {
    const p = runAtomic(`
      chmod() { return 0; }
      rm() { return 0; }
      settings() {
        if [ "$3" = "get" ]; then echo "1"; return 0; fi
        if [ "$5" = "0" ]; then echo "FORBIDDEN_PUT0" >&2; return 99; fi
        echo "java.lang.SecurityException: Permission denial" >&2
        return 255
      }
      app_process() { echo "FORBIDDEN_HELPER" >&2; return 99; }
      dpm() { echo "FORBIDDEN_DPM" >&2; return 99; }
    `);
    assert.strictEqual(p.ok, false);
    assert.strictEqual(p.stage, "dry_put_fail");
    assert.strictEqual(p.isXiaomiSecurityBlock, true);
    assert.strictEqual(p.touchedSetupState, false);
    assert.strictEqual(p.restoredOk, true);
    assert.ok(!p.rawOutput.includes("FORBIDDEN_"));
  });

  test("atomic command aborts on DRY_HELPER_FAIL without calling put 0 or dpm", () => {
    const p = runAtomic(`
      chmod() { return 0; }
      rm() { return 0; }
      settings() {
        if [ "$3" = "get" ]; then echo "1"; return 0; fi
        if [ "$5" = "0" ]; then echo "FORBIDDEN_PUT0" >&2; return 99; fi
        return 0
      }
      app_process() { echo "MIKUD_SETUP_ERR:java.lang.SecurityException:blocked" >&2; return 1; }
      dpm() { echo "FORBIDDEN_DPM" >&2; return 99; }
    `);
    assert.strictEqual(p.ok, false);
    assert.strictEqual(p.stage, "dry_helper_fail");
    assert.strictEqual(p.touchedSetupState, false);
    assert.strictEqual(p.restoredOk, true);
    assert.ok(!p.rawOutput.includes("FORBIDDEN_"));
  });

  test("atomic command restores state on transient live F1 failure after Dry-Run passes", () => {
    const p = runAtomic(`
      CNT="/tmp/mk_helper_cnt_$$"
      echo 0 > "$CNT"
      trap 'command rm -f "$CNT"' EXIT
      chmod() { return 0; }
      rm() { return 0; }
      settings() { if [ "$3" = "get" ]; then echo "1"; return 0; fi; return 0; }
      app_process() {
        C=$(cat "$CNT"); C=$((C + 1)); echo "$C" > "$CNT"
        if [ "$C" -eq 2 ]; then echo "MIKUD_SETUP_ERR:boom" >&2; return 1; fi
        echo "MIKUD_SETUP_OK:$3"; return 0
      }
      dpm() { echo "SHOULD_NOT_RUN"; return 0; }
    `);
    assert.strictEqual(p.ok, false);
    assert.strictEqual(p.stage, "helper_fail");
    assert.strictEqual(p.dryHelperOk, true);
    assert.strictEqual(p.f1Ok, false);
    assert.strictEqual(p.f2Ok, true);
    assert.strictEqual(p.restoredOk, true);
    assert.ok(!p.dpmOutput.includes("SHOULD_NOT_RUN"));
  });

  test("atomic command falls back to cmd device_policy and retries full component", () => {
    const p = runAtomic(`
      chmod() { return 0; }
      rm() { return 0; }
      settings() { if [ "$3" = "get" ]; then echo "1"; return 0; fi; return 0; }
      app_process() { echo "MIKUD_SETUP_OK:$3"; return 0; }
      dpm() { echo "dpm: not found" >&2; return 127; }
      cmd() {
        if [ "$1" != "device_policy" ] || [ "$2" != "set-device-owner" ]; then
          return 1
        fi
        case "$5" in
          */.receiver.MikudAdminReceiver) echo "Unknown admin: $5"; return 1 ;;
          */org.mikud.app.receiver.MikudAdminReceiver) echo "Success: Device owner set to package org.mikud.app"; return 0 ;;
        esac
        return 1
      }
    `);
    assert.strictEqual(p.ok, true);
    assert.strictEqual(p.dpmCode, "success");
    assert.strictEqual(p.restoredOk, true);
  });

  test("setup-compat.json, index.html ?v=1.5.0 tags, and SetupHelper DEX integrity", () => {
    const compat = JSON.parse(fs.readFileSync(compatPath, "utf8"));
    assert.strictEqual(compat.setupStateEnabled, true);
    assert.strictEqual(Number.isInteger(compat.minSdk) && compat.minSdk >= 31, true);
    assert.ok(Array.isArray(compat.blockedRules));

    const html = fs.readFileSync(indexPath, "utf8");
    for (const ref of [
      "../css/mikud-theme.css?v=1.5.0",
      "../presets/js/mikud-catalog.js?v=1.5.0",
      "../presets/js/mikud-preset-codec.js?v=1.5.0",
      "css/style.css?v=1.5.0",
      "js/webadb.js?v=1.5.0",
      "js/i18n.js?v=1.5.0",
      "js/bypass-logic.js?v=1.5.0",
      "js/setup-helper-dex.js?v=1.5.0",
      "js/adb-flow.js?v=1.5.0"
    ]) {
      assert.ok(html.includes(ref), "index.html missing " + ref);
    }

    const diskBytes = fs.readFileSync(dexFilePath);
    const jsBytes = Buffer.from(dexMod.getBytes());
    assert.strictEqual(diskBytes.subarray(0, 4).toString("ascii"), "dex\n");
    assert.strictEqual(jsBytes.length, diskBytes.length);
    assert.strictEqual(dexMod.SIZE, diskBytes.length);
    const sha = crypto.createHash("sha256").update(diskBytes).digest("hex");
    assert.strictEqual(dexMod.SHA256, sha);
    assert.ok(diskBytes.equals(jsBytes));
  });

  test("brand hygiene: zero foreign brand strings in SetupHelper, bypass modules, Preset Studio JS, and theme CSS", () => {
    const forbidden = String.fromCharCode(108, 111, 99, 107, 115, 117, 105, 116, 101);
    const files = [
      path.resolve(__dirname, "../tools/setup-helper/src/org/mikud/SetupHelper.java"),
      dexFilePath,
      path.resolve(__dirname, "../docs/installer/js/bypass-logic.js"),
      path.resolve(__dirname, "../docs/installer/js/setup-helper-dex.js"),
      path.resolve(__dirname, "../docs/installer/js/i18n.js"),
      path.resolve(__dirname, "../docs/css/mikud-theme.css"),
      path.resolve(__dirname, "../docs/presets/js/mikud-catalog.js"),
      path.resolve(__dirname, "../docs/presets/js/mikud-preset-codec.js"),
      path.resolve(__dirname, "../docs/presets/js/presets-ui.js")
    ];
    for (const f of files) {
      const content = fs.readFileSync(f).toString("latin1").toLowerCase();
      assert.ok(!content.includes(forbidden), "Unexpected brand reference found in " + f);
    }
  });

  console.log("\nAll " + passed + " Mikud installer bypass tests passed!");
}

main();
