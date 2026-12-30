(function () {
  "use strict";

  var LANG_KEY = "mikud-lang";
  var THEME_KEY = "mikud-theme";
  var root = document.documentElement;

  var QR_CONFIG = {
    component: "org.mikud.app/.receiver.MikudAdminReceiver",
    defaultUrl: "https://locksuite.github.io/Mikud/installer/downloads/mikud.apk",
    githubReleaseUrl: "https://github.com/Locksuite/Mikud/releases/latest/download/mikud.apk",
    signatureChecksum: "BM89bZZW32eeu9LaHYEwbH6CbWPiIMFIAPj1mcHys9E",
    packageChecksum: "GhdnwX9RcawBoNds5fBNnXl0H6_pvxj9chKebhpo6SA"
  };

  var META = {
    he: {
      dir: "rtl",
      title: "מיקוד – סינון ונעילה חינמית לאנדרואיד",
      desc: "מיקוד: אפליקציה חינמית לסינון ונעילת טלפון אנדרואיד. עובדת אופליין, בלי חשבון ובלי שרת.",
      toggle: "English",
      toggleLabel: "Switch to English",
      copy: "העתקה",
      copied: "הועתק ✓",
      qrErr: "לא ניתן ליצור QR לכתובת זו."
    },
    en: {
      dir: "ltr",
      title: "Mikud – Free Android Filtering & Lock",
      desc: "Mikud: a free app that filters and locks an Android phone. Works offline, with no account and no server.",
      toggle: "עברית",
      toggleLabel: "החלפה לעברית",
      copy: "Copy",
      copied: "Copied ✓",
      qrErr: "Could not encode QR for this URL."
    }
  };

  function readStorage(k) {
    try { return window.localStorage.getItem(k); } catch (e) { return null; }
  }

  function writeStorage(k, v) {
    try { window.localStorage.setItem(k, v); } catch (e) {}
  }

  function detectLang() {
    var saved = readStorage(LANG_KEY);
    if (saved === "he" || saved === "en") return saved;
    return "he";
  }

  function updateThemeIcons() {
    var dark = root.getAttribute("data-theme") === "dark";
    var moon = document.getElementById("icon-moon");
    var sun = document.getElementById("icon-sun");
    if (moon) moon.classList.toggle("hidden", dark);
    if (sun) sun.classList.toggle("hidden", !dark);
  }

  function applyLang(lang) {
    var m = META[lang] || META.he;
    root.setAttribute("lang", lang);
    root.setAttribute("data-lang", lang);
    root.setAttribute("dir", m.dir);
    document.title = m.title;
    var d = document.querySelector('meta[name="description"]');
    if (d) d.setAttribute("content", m.desc);
    var btn = document.getElementById("lang-toggle");
    if (btn) {
      btn.textContent = m.toggle;
      btn.setAttribute("aria-label", m.toggleLabel);
      btn.setAttribute("lang", lang === "he" ? "en" : "he");
    }
    var copies = document.querySelectorAll(".copy-btn");
    for (var i = 0; i < copies.length; i++) {
      copies[i].textContent = m.copy;
    }
    updateThemeIcons();
  }

  function fallbackCopy(text) {
    var ta = document.createElement("textarea");
    ta.value = text;
    ta.setAttribute("readonly", "");
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    try { document.execCommand("copy"); } catch (e) {}
    document.body.removeChild(ta);
  }

  function copyText(text, done) {
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(done, function () { fallbackCopy(text); done(); });
    } else {
      fallbackCopy(text);
      done();
    }
  }

  function addCopyButtons() {
    var boxes = document.querySelectorAll(".codebox");
    for (var i = 0; i < boxes.length; i++) {
      (function (box) {
        if (box.querySelector(".copy-btn")) return;
        var pre = box.querySelector("pre");
        if (!pre) return;
        var b = document.createElement("button");
        b.type = "button";
        b.className = "copy-btn";
        b.addEventListener("click", function () {
          var text = pre.textContent.replace(/\s+$/, "");
          var lang = root.getAttribute("data-lang") === "en" ? "en" : "he";
          var done = function () {
            b.textContent = META[lang].copied;
            setTimeout(function () { b.textContent = META[lang].copy; }, 1800);
          };
          copyText(text, done);
        });
        box.appendChild(b);
      })(boxes[i]);
    }
  }

  function buildQrPayload() {
    var urlInput = document.getElementById("qr-apk-url");
    var usePkgChk = document.getElementById("qr-use-pkg-checksum");
    var profileSel = document.getElementById("qr-profile-select");
    var url = (urlInput && urlInput.value.trim()) ? urlInput.value.trim() : QR_CONFIG.defaultUrl;
    var payload = {
      "android.app.extra.PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME": QR_CONFIG.component,
      "android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_DOWNLOAD_LOCATION": url
    };
    if (usePkgChk && usePkgChk.checked && QR_CONFIG.packageChecksum.indexOf("PLACEHOLDER") < 0) {
      payload["android.app.extra.PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM"] = QR_CONFIG.packageChecksum;
    } else {
      payload["android.app.extra.PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM"] = QR_CONFIG.signatureChecksum;
    }
    payload["android.app.extra.PROVISIONING_LEAVE_ALL_SYSTEM_APPS_ENABLED"] = true;
    if (profileSel && profileSel.value) {
      payload["android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE"] = {
        profile: profileSel.value
      };
    }
    return JSON.stringify(payload, null, 2);
  }

  function initQrGenerator() {
    var container = document.getElementById("qr-live");
    var jsonEl = document.getElementById("qr-json-code");
    var urlInput = document.getElementById("qr-apk-url");
    var usePkgChk = document.getElementById("qr-use-pkg-checksum");
    var profileSel = document.getElementById("qr-profile-select");
    var btnPresetGh = document.getElementById("qr-preset-gh");
    var btnPresetSelf = document.getElementById("qr-preset-self");
    var btnDownloadSvg = document.getElementById("qr-download-svg");
    if (!container || !jsonEl || typeof window.MikudQR === "undefined") return;

    var lastSvg = "";
    function render() {
      var json = buildQrPayload();
      var compact = JSON.stringify(JSON.parse(json));
      jsonEl.textContent = json;
      try {
        lastSvg = window.MikudQR.toSvg(compact, { size: 224, margin: 4, ariaLabel: "Mikud Provisioning QR" });
        container.innerHTML = lastSvg;
      } catch (e) {
        var lang = root.getAttribute("data-lang") === "en" ? "en" : "he";
        container.textContent = META[lang].qrErr;
        lastSvg = "";
      }
    }

    if (urlInput) urlInput.addEventListener("input", render);
    if (usePkgChk) usePkgChk.addEventListener("change", render);
    if (profileSel) profileSel.addEventListener("change", render);
    if (btnPresetGh) {
      btnPresetGh.addEventListener("click", function () {
        if (urlInput) { urlInput.value = QR_CONFIG.githubReleaseUrl; render(); }
      });
    }
    if (btnPresetSelf) {
      btnPresetSelf.addEventListener("click", function () {
        if (urlInput) {
          var selfUrl = new URL("./installer/downloads/mikud.apk", window.location.href).href;
          urlInput.value = selfUrl;
          render();
        }
      });
    }
    if (btnDownloadSvg) {
      btnDownloadSvg.addEventListener("click", function () {
        if (!lastSvg) return;
        var blob = new Blob([lastSvg], { type: "image/svg+xml;charset=utf-8" });
        var a = document.createElement("a");
        a.href = URL.createObjectURL(blob);
        a.download = "mikud-provisioning-qr.svg";
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(function () { URL.revokeObjectURL(a.href); }, 1000);
      });
    }
    render();
  }

  addCopyButtons();
  initQrGenerator();
  applyLang(detectLang());

  var langToggle = document.getElementById("lang-toggle");
  if (langToggle) {
    langToggle.addEventListener("click", function () {
      var next = root.getAttribute("data-lang") === "en" ? "he" : "en";
      writeStorage(LANG_KEY, next);
      applyLang(next);
    });
  }

  var themeBtn = document.getElementById("btn-theme");
  if (themeBtn) {
    themeBtn.addEventListener("click", function () {
      var next = root.getAttribute("data-theme") === "dark" ? "light" : "dark";
      root.setAttribute("data-theme", next);
      writeStorage(THEME_KEY, next);
      updateThemeIcons();
    });
  }

  var mobileBtn = document.getElementById("btn-mobile-menu");
  if (mobileBtn) {
    mobileBtn.addEventListener("click", function () {
      var nav = document.getElementById("nav-links");
      if (nav) nav.classList.toggle("open");
    });
  }
})();
