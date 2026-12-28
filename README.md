# Mikud — מיקוד (`org.mikud.app`)

**Use with direction · שימוש עם כיוון**

Mikud is a free, standalone, offline-first Android **Device Owner** filtering and lock application. It runs completely on the device with **no account, no cloud server, and no telemetry**.

---

## Key Features

- **Three protection layers:**
  1. **System layer (Device Owner):** anti-uninstall, factory reset protection, Safe Mode blocking, app hiding/suspension, Android 14/15 clone-profile & private-space restrictions (`no_add_clone_profile`, `no_add_private_space`, `no_assist_content`).
  2. **Network layer (local DNS VPN):** split-tunnel or full-tunnel filtering directly on-device using HaGeZi category blocklists and per-app media/link rules. No traffic is sent to any filtering server.
  3. **Visual layer (Accessibility Service):** blocks browsers, embedded WebViews, Google Assistant/Gemini/Circle to Search/Lens/Bixby, and guards Google Play Store listings without obstructive overlays.
- **Three built-in profiles (+ 3-day grace period):**
  - **Profile 1 (`No internet`):** blocks Wi-Fi and mobile data for all apps; calls/SMS keep working.
  - **Profile 2 (`Selected apps online`):** full tunnel blocking everything except explicitly approved apps (browsers and Play Store are never allowed in this list; Play updates use a temporary guarded session).
  - **Profile 3 (`Filtered internet / DNS`):** connectivity for approved apps under full local DNS filtering.
- **Media & content controls:**
  - Safe Google Play Store Guard (no images, no videos, zero overlays).
  - Managed Google Chrome policies (SafeSearch, no incognito, DoH off, allow/block lists).
  - Independent DNS filters for **WhatsApp** (media/video/GIF + automatic folder cleaner + group invite links), **Spotify** (covers/video/Canvas while keeping audio), **Google Maps** (photos & Street View), **SHEIN**, and **AliExpress**.
  - Customizable on-screen watermark (3 styles, 4 corners, adjustable opacity, warning badge if protection is suspended).
- **Strong local security & offline SOS:**
  - Admin PIN hashed with **PBKDF2-HMAC-SHA256 (120,000 iterations)** and clock/reboot-resistant lockout.
  - Dialer codes: `*#*#64583#*#*` (open Mikud) and `*#*#76700#*#*` (emergency SOS release).
  - Offline **Ed25519** challenge-response release (`MIKUD-SOS-v1`, `MSOS1C:` → `MSOS1R:`) via `support/sos-signer.html` — single-use and device-bound, with zero shared master passwords.
- **Bilingual UI:** Hebrew (RTL default) and English (LTR).

---

## Installation Methods

All methods are documented in bilingual Hebrew/English on the static site in [`docs/index.html`](docs/index.html):

1. **QR Code Provisioning** (factory-reset device, 6 taps on the Welcome screen) — interactive offline QR generator inside `docs/index.html`.
2. **Browser WebADB Installer** ([`docs/installer/`](docs/installer/)) — 100% local in desktop Chrome/Edge, with live account/user detection, OEM guides (Xiaomi/Samsung/Pixel), 1-click Account Settings, and 3-second auto-polling.
3. **Windows Desktop Installer** ([`installer/Mikud-Installer.cmd`](installer/Mikud-Installer.cmd)) or standard ADB:
   ```bash
   adb install -r -g mikud.apk
   adb shell dpm set-device-owner org.mikud.app/.receiver.MikudAdminReceiver
   ```
4. **Wireless Debugging (Android 11+)** — self-provisioning over Wi-Fi without a computer.

---

## Building from Source

Requires **JDK 17** and the Android SDK (`compileSdk = 36`, `minSdk = 24`, `targetSdk = 34`).

```bash
# Run unit tests
./gradlew --no-daemon :app:testDebugUnitTest

# Build unsigned/signed release APK (R8 enabled)
./gradlew --no-daemon :app:assembleRelease
```

### Release Signing (Local)

Never commit keystores, passwords, or private seeds. Create a git-ignored `local.properties` with:

```properties
RELEASE_STORE_FILE=/path/to/mikud-release.jks
RELEASE_STORE_PASSWORD=...
RELEASE_KEY_ALIAS=...
RELEASE_KEY_PASSWORD=...
SOS_RELEASE_PUBKEY=<base64 32-byte Ed25519 public key>
# Optional: leave blank for zero background update checks
MIKUD_UPDATE_REPO=
```

### Automated GitHub Releases

Configure these repository secrets and push a `v*` tag to trigger `.github/workflows/release.yml`:

- `MIKUD_KEYSTORE_BASE64`
- `MIKUD_KEYSTORE_PASSWORD`
- `MIKUD_KEY_ALIAS`
- `MIKUD_KEY_PASSWORD`
- `MIKUD_SOS_RELEASE_PUBKEY` *(optional)*
- `MIKUD_UPDATE_REPO` *(optional)*

---

## Offline SOS Recovery Tool

Open [`support/sos-signer.html`](support/sos-signer.html) offline (double-click in any browser) to generate an Ed25519 key pair or sign a device challenge (`MSOS1C:` → `MSOS1R:`). Keep the private seed strictly offline and never commit it to git.

---

## תקציר בעברית

**מיקוד (`org.mikud.app`)** היא אפליקציית סינון ונעילה חינמית לאנדרואיד הפועלת כ-Device Owner באופן מקומי לגמרי — ללא חשבון, ללא שרת וללא איסוף מידע. כוללת שלושה פרופילים (+ 3 ימי חסד), משמר בטוח ל-Google Play ללא תמונות וללא מסכים מפריעים, מדיניות Chrome מנוהל, סינון HaGeZi, סינון מדיה ל-WhatsApp / Spotify / Maps / SHEIN / AliExpress, סימן מים מותאם, הגנת PIN ב-PBKDF2 ושחרור חירום SOS חתום Ed25519 אופליין.

הוראות התקנה מלאות, מחולל QR אופליין ומתקין WebADB זמינים בתיקיית `docs/`.

---

© The Mikud Authors. All rights reserved.
