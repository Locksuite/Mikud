"use strict";

const assert = require("assert");
const crypto = require("crypto");
const path = require("path");

const Cat = require(path.resolve(__dirname, "../docs/presets/js/mikud-catalog.js"));
const Codec = require(path.resolve(__dirname, "../docs/presets/js/mikud-preset-codec.js"));

async function main() {
  let passed = 0;
  async function test(name, fn) {
    await fn();
    passed++;
    console.log("  PASS: " + name);
  }

  console.log("Testing Mikud Preset Catalog & Codec...");

  await test("canonical JSON + HMAC-SHA256 matches PresetHmacInteropTest.kt vector byte-for-byte", () => {
    const vec = {
      zBool: true,
      aNum: 42,
      unicode: "שלום Ualá Mercado Pago",
      nested: { b: "two", a: ["x", 1, false] },
      slash: "a</b"
    };
    const expectedCanon =
      '{"aNum":42,"nested":{"a":["x",1,false],"b":"two"},"slash":"a<\\/b","unicode":"שלום Ualá Mercado Pago","zBool":true}';
    assert.strictEqual(Codec.canonicalizeJson(vec), expectedCanon);
    assert.strictEqual(
      Codec.signPresetData(vec),
      "d4655cefed6bb5054bb9e4bec5c18373e6585ccc9ca3556d9355e739f1b1a08d"
    );
  });

  await test("pure-JS PBKDF2-HMAC-SHA256 matches Node crypto.pbkdf2Sync at 120,000 iterations", () => {
    const pw = "4829";
    const salt = new Uint8Array([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16]);
    const pureDk = Codec.pbkdf2Sha256Pure(Codec.utf8ToBytes(pw), salt, 120000, 32);
    const nodeDk = crypto.pbkdf2Sync(pw, Buffer.from(salt), 120000, 32, "sha256");
    assert.strictEqual(Buffer.from(pureDk).toString("hex"), nodeDk.toString("hex"));
  });

  await test("validatePin rejects weak/trivial PINs and accepts strong PINs", () => {
    for (const bad of ["12", "123", "1111", "1234", "4321", "0123", "1212", "abcd", "123456"]) {
      assert.strictEqual(Codec.validatePin(bad).ok, false, "Expected reject for " + bad);
    }
    for (const good of ["4829", "73915", "904281"]) {
      assert.strictEqual(Codec.validatePin(good).ok, true, "Expected accept for " + good);
    }
  });

  await test("catalog has exactly 9 selectable profiles (no internet_filtrado), modular bundles, and 9 Argentina catalog_only apps", () => {
    assert.strictEqual(Cat.PROFILES.length, 9);
    assert.ok(!Cat.PROFILES.some(p => p.id === "internet_filtrado"));
    assert.strictEqual(Cat.defaultStoreAppsForMode("kosher").length, 10);
    assert.strictEqual(Cat.defaultStoreAppsForMode("kosher_nivut").length, 19);
    assert.strictEqual(Cat.defaultStoreAppsForMode("kosher_musica").length, 13);
    assert.strictEqual(Cat.defaultStoreAppsForMode("kosher_nivut_musica").length, 22);
    assert.strictEqual(Cat.defaultStoreAppsForMode("completo_sin_wa").length, 28);
    assert.strictEqual(Cat.defaultStoreAppsForMode("completo").length, 29);
    assert.strictEqual(Cat.defaultStoreAppsForMode("personalizado").length, 0);
    assert.strictEqual(Cat.canonicalStoreMode("personalizada"), "personalizado");
    assert.strictEqual(Cat.canonicalStoreMode("trabajo"), "kosher_nivut_musica");
    assert.strictEqual(Cat.canonicalStoreMode("lite"), "completo");

    const ar = Cat.CATALOG.filter(a => a.category === "ARGENTINA");
    assert.strictEqual(ar.length, 9);
    const expectedAr = new Set([
      "com.beatmobile.ak",
      "ar.vaad.catalogo.app",
      "com.didiglobal.passenger",
      "com.mercadopago.wallet",
      "ar.com.bancar.uala",
      "ar.com.personalpay",
      "com.brubank",
      "com.mosync.app_Banco_Galicia",
      "ar.com.santander.rio.mbanking"
    ]);
    for (const a of ar) {
      assert.strictEqual(a.bundle, "catalog_only", "Argentina app must be catalog_only: " + a.packageName);
      assert.ok(expectedAr.has(a.packageName), "Unexpected Argentina app: " + a.packageName);
    }
    for (const mode of ["kosher", "kosher_nivut", "kosher_musica", "kosher_nivut_musica", "completo_sin_wa", "completo"]) {
      const defaults = new Set(Cat.defaultStoreAppsForMode(mode));
      for (const pkg of expectedAr) {
        assert.ok(!defaults.has(pkg), "Argentina app must not be in default " + mode + ": " + pkg);
      }
    }
  });

  await test("utf8ToBase64 encodes Hebrew and accented UTF-8 cleanly", () => {
    const sample = "שלום Ualá — Mercado Pago";
    const b64 = Codec.utf8ToBase64(sample);
    assert.strictEqual(Buffer.from(b64, "base64").toString("utf8"), sample);
  });

  await test("buildPresetFromState -> verifyPresetObject -> parsePresetIntoState round-trip (strict defaults, watermarkSize, no plaintext PIN)", async () => {
    const st = Codec.createDefaultState("kosher_estricto");
    assert.strictEqual(st.hageziAutoUpdate, true);
    assert.strictEqual(st.hageziCategories.nsfw, true);
    assert.strictEqual(st.switches.chromePolicyEnabled, false);
    assert.strictEqual(st.switches.kioskLockTask, false);
    assert.strictEqual(st.switches.mapsBlockMedia, true);
    assert.strictEqual(st.switches.whatsappBlockStatus, true);
    assert.strictEqual(st.switches.whatsappBlockChannels, true);
    assert.strictEqual(st.switches.whatsappBlockMedia, false);
    assert.strictEqual(st.watermarkSize, "medium");

    st.presetName = "Kosher AR Test";
    st.storeApps["com.mercadopago.wallet"] = true;
    st.storeApps["com.beatmobile.ak"] = true;
    st.storeApps["com.waze"] = false;
    st.customApps.push({ packageName: "org.example.custom", label: "Custom App", access: "noweb" });
    st.watermarkEnabled = true;
    st.watermarkStyle = "LABEL";
    st.watermarkOpacity = 65;
    st.watermarkSize = "large";
    st.adminPin = await Codec.hashAdminPin("4829");

    const preset = Codec.buildPresetFromState(st, 1700000000000);
    const jsonStr = JSON.stringify(preset);
    assert.ok(!jsonStr.includes('"4829"'), "Plaintext PIN must never appear in preset JSON!");
    assert.ok(preset.data.adminPin.pinHash.startsWith("pbkdf2:sha256:120000:"));
    assert.strictEqual(preset.data.watermarkSize, "large");
    assert.strictEqual(preset.data.chromePolicyEnabled, false);
    assert.strictEqual(preset.data.kioskLockTask, false);
    assert.deepStrictEqual(preset.data.suspendedPackages, ["com.canva.editor"]);

    const check = Codec.verifyPresetObject(preset);
    assert.strictEqual(check.valid, true, check.reason);
    assert.strictEqual(check.summary.hasAdminPin, true);

    const parsed = Codec.parsePresetIntoState(preset);
    assert.strictEqual(parsed.ok, true);
    assert.strictEqual(parsed.state.presetName, "Kosher AR Test");
    assert.strictEqual(parsed.state.storeApps["com.mercadopago.wallet"], true);
    assert.strictEqual(parsed.state.storeApps["com.beatmobile.ak"], true);
    assert.strictEqual(parsed.state.storeApps["com.waze"], false);
    assert.strictEqual(parsed.state.customApps.length, 1);
    assert.strictEqual(parsed.state.customApps[0].packageName, "org.example.custom");
    assert.strictEqual(parsed.state.watermarkEnabled, true);
    assert.strictEqual(parsed.state.watermarkSize, "large");
    assert.strictEqual(parsed.state.hageziCategories.nsfw, true);
    assert.strictEqual(parsed.state.adminPin.pinHash, st.adminPin.pinHash);

    // Tamper detection
    const tampered = JSON.parse(jsonStr);
    tampered.data.playStoreMode = "completo";
    assert.strictEqual(Codec.verifyPresetObject(tampered).valid, false);
  });

  await test("extractPackageFromInput supports Play Store URLs and bare package IDs", () => {
    assert.strictEqual(
      Codec.extractPackageFromInput("https://play.google.com/store/apps/details?id=com.mercadopago.wallet&hl=es"),
      "com.mercadopago.wallet"
    );
    assert.strictEqual(Codec.extractPackageFromInput("ar.com.bancar.uala"), "ar.com.bancar.uala");
    assert.strictEqual(Codec.extractPackageFromInput("Mercado Pago"), null);
  });

  console.log("\nAll " + passed + " Mikud preset codec tests passed!");
}

main().catch(err => {
  console.error(err);
  process.exit(1);
});
