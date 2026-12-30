# Mikud (מיקוד) — Contexto para IA (archivo único)

Leé este archivo primero, completo, antes de tocar código. Es el único documento pensado para que una sesión de IA nueva (Claude, Antigravity, o cualquier otra) entienda el proyecto Mikud sin releer todo el código fuente.

Está **100 % separado** en su propia carpeta local (`E:\Documentos\Mikud`) y en su propio repositorio (`https://github.com/Locksuite/Mikud`).

Tiene tres partes que se tratan distinto:

- **A. Estable** — cambia poco. Se corrige si algo deja de ser cierto, no se reescribe entera.
- **B. Pendientes** — lista viva de pruebas en equipo real, deuda técnica y decisiones abiertas. Se tacha lo resuelto (**con fecha y confirmación real en equipo**, no solo "compila"), se agrega lo nuevo.
- **C. Bitácora** — qué pasó en la última sesión. Se **reemplaza** en cada cierre de sesión, no se acumula.

**Plantilla para empezar una sesión nueva (copiar y pegar):**

```
Leé primero MIKUD_CONTEXTO_PARA_IA.md completo. ahora te digo q hacer
Si toca alguno de los puntos B.1 a B.8, revisá primero el código y los archivos
de detalle que se mencionan ahí antes de tocar código.

Antes de cerrar: 1) actualizá MIKUD_CONTEXTO_PARA_IA.md — en la sección B
tachá lo que resolviste y confirmaste en equipo real, agregá lo nuevo que
encontraste; en la sección C reemplazá el resumen por el de esta sesión.
2) Si dejaste algo funcionando, hacé un commit con un mensaje que diga qué
cambiaste y por qué.
3) SIEMPRE pusheá todo a GitHub (`origin main`). Si hubo cambios en la app,
subí `versionCode`/`versionName`, tagueá y publicá el release firmado vía
GitHub Actions (`release.yml`), y actualizá `docs/installer/downloads/mikud.apk`
+ hashes/versión (`docs/index.html`, `docs/js/main.js`,
`docs/installer/js/adb-flow.js`, `docs/installer/js/i18n.js`,
`installer/Mikud-Installer.cmd`) para que la página de instalación quede
siempre lista para instalar.
```

**Reglas estrictas del proyecto:**

1. **Nunca commitear claves privadas:** `.jks`, `.keystore`, `keystore_password.txt`, `sos_private_seed.b64`, `local.properties`. Viven **fuera** del repo (en PC Windows: `C:\Users\israe\mikud-keys\`).
2. **100 % offline y sin servidor propio:** no agregar telemetría, analítica, cuentas obligatorias, panel remoto ni SDKs de nube. Las únicas llamadas de red opcionales son las que el usuario habilita explícitamente (listas HaGeZi públicas, comprobación opcional de releases y descarga manual del APK oficial desde el panel protegido por PIN).
3. **Verificación de texto limpio:** antes de cerrar cambios grandes, correr un grep para confirmar cero rastros de marcas/proyectos ajenos y `node --check` sobre `docs/js/*.js` y `docs/installer/js/*.js`.
4. **Releer antes de editar:** si dos sesiones trabajan sobre el mismo disco, releer el archivo actual antes de modificarlo.
5. **Siempre pushear y dejar la página de instalación lista:** al terminar cada sesión con trabajo funcional, pushear todo a `origin main`; cuando cambie código Android de la app, bumpear `versionCode`/`versionName`, pushear tag `vX.Y.Z` para que `.github/workflows/release.yml` genere el APK firmado, verificar que el certificado SHA-256 coincida con `04cf3d6d9656df679ebbd2da1d81306c7e826d63e220c14800f8f599c1f2b3d1`, copiar el `mikud.apk` oficial a `docs/installer/downloads/mikud.apk`, actualizar versión/SHA-256/`packageChecksum` en `docs/` y `installer/Mikud-Installer.cmd`, pushear y confirmar que `pages-build-deployment` quede en verde (`https://locksuite.github.io/Mikud/installer/`).

---

## A. ESTABLE

### Qué es la app

**Mikud (מיקוד — "Use with direction / שימוש עם כיוון")** es una app gratuita, independiente y 100 % offline de filtrado y bloqueo **Device Owner** para Android (`minSdk = 24`, `targetSdk = 34`, `compileSdk = 36`).

- **Paquete base:** `org.mikud.app`
- **Versión actual en repo:** `versionCode = 7`, `versionName = "1.5.0"`
- **Idiomas:** Hebreo (RTL por defecto) e Inglés (LTR)
- **Códigos del marcador:**
  - `*#*#64583#*#*` — abrir Mikud (incluso si está oculta)
  - `*#*#76700#*#*` — pantalla de liberación de emergencia SOS offline
- **Componente Device Admin:** `org.mikud.app/.receiver.MikudAdminReceiver`

### Las tres capas de protección (independientes entre sí)

```
CAPA 1 — SISTEMA OPERATIVO (mdm/PolicyManager.kt)
  DevicePolicyManager / UserManager: anti-desinstalación, bloqueo de reset de
  fábrica y Safe Boot, ocultar/suspender apps, FRP opcional (desde BuildConfig),
  restricciones Android 14/15 (Clone Profile, Private Space, Assist Content).
  Kiosco / launcher kosher y políticas de navegador/Chrome retirados de la UI
  (navegadores siguen suspendidos por defecto).

CAPA 2 — RED LOCAL (service/MikudVpnService.kt)
  VPN local en el dispositivo (sin servidor externo), organizada en 2 carriles:
  - Carril 1 — Abierto a instalaciones (Track.OPEN_INSTALLS):
    · sin_internet: bloquea todo el tráfico (Wi-Fi y datos).
    · apps_con_internet: túnel completo que permite solo apps aprobadas
      (elegibles desde Store → Apps permitidas con internet; WebViews siguen
      siendo kosher por defecto; DNS/Lista blanca ocultos en este carril).
  - Carril 2 — Bloqueado a instalaciones + Internet filtrado (Track.LOCKED_STORE):
    · Perfiles modulares de tienda (kosher_estricto, kosher_nivut, kosher_musica,
      kosher_nivut_musica, completo_sin_wa, completo, tienda_personalizada e
      internet_filtrado): túnel dividido DNS local con listas HaGeZi ON por
      defecto (5 categorías incl. NSFW), reglas personalizadas import/export .txt
      (Trie + coincidencia exacta para google.com / www.google.com para mapas de
      Transit/Find Hub manteniendo subdominios/portales bloqueados) y filtros
      específicos activos por defecto (excepto WhatsApp: solo Estados y Canales).

CAPA 3 — VISUAL (service/MikudAccessibilityService.kt)
  Servicio de Accesibilidad: bloquea navegadores y WebViews embebidos / Custom
  Tabs (con ayuda `?` explicando modo estándar vs estricto por app), bloqueo de
  Google Play por accesibilidad (mantiene actualizaciones/PairIP vivas) y
  bloqueo total (suspende y oculta), WhatsApp destacado (6 switches), Gemini en
  Google Mensajes y Asistente / Gemini / Circle to Search / Lens / Bixby.
```

### Perfiles de uso — 2 carriles (`mdm/EnrollmentProfiles.kt`)

| Carril / Perfil | ID | Comportamiento |
|---|---|---|
| **Carril 1 — Abierto a instalaciones** (`Track.OPEN_INSTALLS`, `פתוח להתקנות`) | | Instalación de APKs offline abierta por defecto (switch opcional de bloqueo con PIN). Tienda cerrada. |
| · Sin internet | `sin_internet` | Ninguna app tiene internet (ni Wi-Fi ni datos). Llamadas y SMS siguen andando. |
| · Apps seleccionadas | `apps_con_internet` | Bloquea todo excepto la lista explícita del usuario (gestionada desde Store → Apps permitidas con internet; DNS/Lista blanca ocultos). Navegadores y Play Store nunca se incluyen. |
| **Carril 2 — Bloqueado a instalaciones + Internet filtrado** (`Track.LOCKED_STORE`, `חסום להתקנות`) | | Instalaciones APK externas **siempre bloqueadas**. DNS filtrado + HaGeZi ON (5 categorías) + todos los bloqueos específicos ON por defecto (**WhatsApp: solo Estados y Canales**) + navegadores suspendidos. |
| · Kosher | `kosher_estricto` | 10 apps esenciales (Siddur Tfilon, HebDate, Zmanim, Breezy Weather, MJ PDF Reader, Gboard, Musicolet, Tehillim, ZArchiver, Google Translate). |
| · Kosher + Nivut | `kosher_nivut` | Suma 9 apps de navegación/movilidad (Waze, Uber, Moovit, Pango, Transit, Rav-Kav Online, HopOn, Gett, Cello). |
| · Kosher + Música | `kosher_musica` | Suma 3 apps de música (Zing, Jusic, 24Six Music `app.tfs.music`). |
| · Kosher + Nivut + Música | `kosher_nivut_musica` | Kosher + ambos módulos (alias retrocompat `trabajo`). |
| · Completo sin WhatsApp | `completo_sin_wa` | Hereda Kosher + Nivut + Música + Gmail, Chat, Drive, Keep, Meet y Google Find Hub. |
| · Completo con WhatsApp | `completo` | Hereda Completo sin WhatsApp + WhatsApp (Estados y Canales bloqueados por defecto; alias retrocompat `lite`). |
| · Tienda personalizada | `tienda_personalizada` | Elegida app por app o por categoría completa, búsqueda online por nombre con íconos (Aptoide v7), paquete manual o carga de APK local (`ALLOW_ONLY` / `HOSTED_FILE`). |
| · Tienda cerrada (legado, oculto en selector desde v1.5.0) | `internet_filtrado` | Internet filtrado DNS + navegadores suspendidos. Tienda cerrada. |
| Gracia (no elegible) | `gracia` | 3 días iniciales para instalar y configurar apps (navegadores siempre bloqueados). Al vencer aplica el perfil elegido o `sin_internet`. |

### Mapa de archivos clave (`app/src/main/java/org/mikud/app/`)

| Archivo / paquete | Responsabilidad |
|---|---|
| `MikudApplication.kt` | Entrada del proceso (Direct Boot seguro, init diferido hasta `ACTION_USER_UNLOCKED`, `Configuration.Provider` de WorkManager, `DiagLog`, `StealthModeManager.syncComponentState`, `TempSuspendManager.checkAndExpire`). |
| `mdm/PolicyManager.kt` | Motor central MDM: restricciones DPM/UM, perfiles, `reapplyAllRestrictions()`, suspensión/purga ordenada (des-ocultar ANTES de des-suspender, Chrome/content protection/`private_dns_mode=opportunistic`/uninstall blocks/VideoViewStub/PlayStoreSurgical/prefs no-MDM), kiosco forzado OFF, `watermarkSize` en presets. |
| `mdm/PolicySpec.kt` / `PolicyReconciler.kt` | Registro declarativo de restricciones (incl. `no_add_clone_profile` API 34+, `no_add_private_space` API 35+, `no_assist_content`) y comparación antes de escribir. |
| `mdm/EnrollmentProfiles.kt` | 2 carriles (`OPEN_INSTALLS` vs `LOCKED_STORE`), perfiles modulares Track 2, defaults estrictos (HaGeZi ON, bloqueos específicos ON excepto WhatsApp Estados+Canales, `chromePolicyEnabled = false`, `kioskLockTask = false`) y Gracia. |
| `mdm/InternetAccessPolicy.kt` | Reglas de reparto de internet por app. |
| `mdm/AppController.kt` / `AppUnhideGuard.kt` | Ocultar/suspender/desinstalar apps y protección contra auto-desinstalación al des-ocultar. |
| `mdm/DefaultStoreCatalog.kt`, `PlayStoreCatalog.kt`, `PlayStoreManager.kt` | `ProfileBundle` (`KOSHER`/`NIVUT`/`MUSIC`/`COMPLETE`/`WHATSAPP`/`CATALOG_ONLY`), sin auto-inyección de Android Auto, toggle de categorías enteras (`setCategoryEnabled`), integración de APKs locales. |
| `mdm/BinaryManifestParser.kt`, `SplitApkBundle.kt`, `util/SplitApkInstaller.kt` | Inspección AXML pura, validación streaming de `.xapk`/`.apks` e instalación atómica vía `PackageInstaller`. |
| `mdm/LauncherIconsPolicy.kt`, `LauncherIconsManager.kt`, `StealthModeManager.kt` | Un único alias `.LauncherAlias` + `@xml/shortcuts` + accesos directos fijables (`ShortcutManagerCompat.requestPinShortcut`). `StealthModeManager` difiere la desactivación de `.LauncherAlias` hasta `DashboardActivity.onStop()` (con `taskAffinity="org.mikud.app.dashboard"`) para no cerrar la app. |
| `store/MiniJson.kt`, `PublicStorePolicy.kt`, `PublicStoreClient.kt`, `LocalStoreApkRepository.kt`, `PublicStoreInstallManager.kt`, `StoreIconLoader.kt` | Tienda pública offline-friendly: búsqueda por nombre con íconos (Aptoide v7 `ws75.aptoide.com`), APKPure/F-Droid/IzzyOnDroid/Aptoide, y repositorio local de APKs (`ALLOW_ONLY` 0 B + verificación al instalar, `HOSTED_FILE` en `filesDir/mikud_store_apks/` para instalación offline). |
| `mdm/ChromePolicy.kt` | Conservado internamente solo para limpieza de restricciones heredadas (`clearChromeManagedRestrictions`); retirado de la UI. |
| `mdm/AssistantBlockPolicy.kt` | Bloqueo Capa 3 de Asistente / Gemini / Circle to Search / Lens / Bixby. |
| `mdm/SpotifyMediaPolicy.kt`, `MapsMediaPolicy.kt`, `ShopAppsNoImagesPolicy.kt`, `CookidooMediaPolicy.kt`, `MyHeritageMediaPolicy.kt` | Filtros DNS en caché caliente para Spotify, Google Maps (**101 hosts** B.159), SHEIN, AliExpress, Cookidoo y MyHeritage (preservando `cf.mhcache.com`). |
| `mdm/PerAppInternetBlockPolicy.kt` | Modo offline por dominios + kernel para Pulsar, Subway Surfers e **InShot**. |
| `mdm/WhatsAppPolicy.kt`, `WhatsAppGroupLinkPolicy.kt`, `WhatsAppMediaPolicy.kt`, `WhatsAppVideoPolicy.kt`, `WhatsAppMediaCleaner.kt`, `VideoViewStubInstaller.kt` | Bloqueo de Estados/Canales, enlaces de grupos, media/video/GIF, limpieza de carpetas multimedia y stub opcional de visor de video. |
| `mdm/EmbeddedBrowserDetector.kt`, `WebViewPolicy.kt`, `WebViewBlockManager.kt`, `GoogleVerificationPolicy.kt`, `GoogleAccountWebPolicy.kt`, `CaptivePortalPolicy.kt`, `GeminiMessagesPolicy.kt`, `PhotoPickerPolicy.kt` | Detección estructural de navegadores embebidos, bloqueo exacto de portales `*.google.com` permitiendo **solo exacto** `google.com` / `www.google.com` (mapas de Transit/Find Hub) y manteniendo `/search`/`/images` bloqueados en `EmbeddedBrowserDetector`. |
| `mdm/WatermarkConfig.kt` + `service/WatermarkService.kt` | Marca de agua configurable (3 estilos, 4 esquinas, 3 tamaños `SMALL`/`MEDIUM`/`LARGE`, opacidad 15–100 %), puerta de elegibilidad kosher y aviso rojo `"ללא הגנה"` que se mantiene visible durante suspensión. |
| `mdm/TempSuspendManager.kt` | Suspensión temporal de Mikud con doble reloj (presets 15–480 min o custom, expiración automática, `checkAndExpire` en `PackageReceiver`, `WatchdogForegroundService`, `WatchdogWorker`, `BootReceiver` y `MikudApplication`). |
| `mdm/WhitelistCatalog.kt`, `WhitelistManager.kt`, `WhitelistCatalogIo.kt`, `WhitelistBackupStore.kt` | Lista blanca local por dispositivo (con `exactAllow` separado de suffix `allow`). |
| `mdm/DeviceRelease.kt` | Liberación limpia de Device Owner: des-ocultar ANTES de des-suspender, `clearAllRestrictions`, `StealthModeManager.resetForRelease`, `WorkManager.cancelAllWork()`, detener `AdbPairingNotificationService`, `MikudAccessibilityService.disableSelfIfRunning()`, limpiar `LocalStoreApkRepository` y cachés, `clearDeviceOwnerApp`. |
| `dns/DomainRuleManager.kt`, `DomainRuleTrie.kt`, `DomainRuleEngine.kt`, `DomainSafety.kt`, `DomainRuleIo.kt`, `DnsActivityBuffer.kt` | Motor de reglas DNS local con reglas exactas separadas del Trie, normalización `Locale.ROOT` e import/export `.txt` (merge/replace). |
| `service/MikudVpnService.kt`, `util/NetworkForwarder.kt`, `DnsPacketParser.kt`, `IpPacketParser.kt` | VPN local (túnel dividido DNS o túnel completo para Perfil 1/2), caché caliente de medios y soporte exact-host para `google.com`/`www.google.com`. |
| `service/MikudAccessibilityService.kt`, `service/BlockOverlayManager.kt`, `service/MikudTileService.kt` | Capa 3, `disableSelfIfRunning()`, y tile de Ajustes Rápidos activo incluso en modo oculto (`onStartListening`). |
| `service/WatchdogForegroundService.kt`, `worker/WatchdogWorker.kt`, `receiver/BootReceiver.kt`, `receiver/ReviveReceiver.kt`, `util/BootGate.kt`, `util/AccessibilityEnforcer.kt`, `util/AccessibilityZombieHealer.kt` | Vigilancia, Direct Boot, `TempSuspendManager.checkAndExpire`, `HageziListManager.scheduleIfEnabled`, arranque protegido y autorreparación de accesibilidad zombi. |
| `security/PinManager.kt`, `PinGatePolicy.kt`, `SessionManager.kt` | PIN local **PBKDF2-HMAC-SHA256 (120 000 iteraciones)** con bloqueo resistente a cambio de hora/reinicio. |
| `security/SosRelease.kt` + `util/QrEncoder.kt` + `ui/verification/GoogleQrScanner.kt` | Liberación de emergencia offline **Ed25519** (`MIKUD-SOS-v1`). |
| `update/HageziListManager.kt`, `GitHubReleaseChecker.kt`, `MikudSelfUpdater.kt`, `ReleaseVersion.kt` | Listas HaGeZi **ON por defecto** (master + 5 categorías), comprobación diaria opcional (OFF por defecto) y auto-actualización desde el panel con PIN. |
| `provisioning/` + `app/src/main/assets/setup-helper.dex` | Alta por QR, ADB inalámbrico sin PC (portado de LockSuite `B.172`: `BcTlsCrypto` TLS 1.3 sin JCA, cola global mDNS + `isLocalPortListening`, `ShellSession`, `SetupStateBypassScript` + cascada 3 niveles con `setup-helper.dex` embebido, `PendingIntent.getForegroundService`, `Intent` explícito a `LoginActivity`), ADB TCP local, root y `RomAutoEnroll`. |
| `diag/*` | Diagnóstico local (sin subida remota). |
| `AndroidManifest.xml`, `res/xml/shortcuts.xml`, `res/mipmap-*`, `res/drawable/ic_*` | **1 único** `<activity-alias>` (`.LauncherAlias` después de `LoginActivity` + `@xml/shortcuts`), `DashboardActivity` con `taskAffinity="org.mikud.app.dashboard"`, nuevo ícono plano de retícula de enfoque + candado sin `<aapt:attr>` y 10 PNGs regenerados en 5 densidades. |
| `ui/*` | Compose M3 bilingüe HE/EN con globos de ayuda `?` (`MikudHelpIconButton`, **no** usados en Mediniut): `StoreAdminTabContent` (VPN apps, búsqueda online, APKs locales, categorías enteras, shortcuts), `ProfilesCard` modular, `AppBlocksTabContent` (Play Store y WhatsApp destacados + sin tarjeta browsers), `FiltersTabContent` (2 pestañas, HaGeZi colapsado abajo, DNS oculto abajo solo en carril DNS + import/export `.txt`), `SystemTabContent` (suspensión temporal, marca de agua con gate+tamaño, modo oculto con ayuda). |

### Sitio estático, herramientas y CI/CD

| Ruta | Qué es |
|---|---|
| `docs/index.html` + `docs/css/mikud-theme.css` + `docs/js/{theme-early.js,main.js,qr.js}` | Sitio público Material You Light (defecto) / Dark, bilingüe HE (RTL) / EN (LTR) en `https://locksuite.github.io/Mikud/`: descarga directa de `mikud.apk`, guía de 4 métodos, perfiles modulares, generador QR offline y hashes SHA-256. |
| `docs/presets/` | **Preset Studio** 100 % client-side (`mikud-catalog.js`, `mikud-preset-codec.js`, `presets-ui.js`): wizard de 5 pasos sincronizado 1-a-1 con `DefaultStoreCatalog.kt` (93 apps incl. 9 de Argentina `catalog_only`) y los 9 perfiles seleccionables; `watermarkSize`, HaGeZi ON, PIN **PBKDF2-HMAC-SHA256 (120 000 iteraciones)**, firma **HMAC-SHA256** idéntica a `PolicyManager.kt`, descarga/import `.mikud` y handoff directo al instalador WebADB. |
| `docs/installer/` | Instalador WebADB `v=1.5.0` 100 % local en Chrome/Edge (`https://locksuite.github.io/Mikud/installer/`, HE/EN): instalación estándar o con **preset `.mikud` personalizado** (validación HMAC local, handoff desde Preset Studio y provisión on-device vía `PresetProvisioningReceiver`), bypass atómico **Setup-State** con **Dry-Run** (`org.mikud.SetupHelper`), kill-switch `setup-compat.json`, fallback Nivel 3, aviso AAPM Android 16/17 y rescate 1-clic. |
| `docs/installer/downloads/mikud.apk` | Copia oficial firmada del release (permitida explícitamente en `.gitignore`) para descarga directa y WebADB same-origin sin CORS. **En cada release futuro, actualizar este archivo junto con `#sha256`, `packageChecksum` y la versión en `docs/` y `installer/`.** |
| `tools/build_setup_helper.py` + `tools/setup-helper/src/org/mikud/SetupHelper.java` | Compila/verifica `org.mikud.SetupHelper` (`2,968 B`, `sha256=8511f5ec7517ebb969e9bb4945b134a24baa1aad504fddce4747fcb7de0baac0`) sincronizando 3 artefactos: `docs/installer/assets/setup-helper.dex`, `docs/installer/js/setup-helper-dex.js` y `app/src/main/assets/setup-helper.dex`. |
| `tools/test_installer_bypass.js` | Suite de pruebas unitarias + POSIX `sh` simulado + integridad de `setup-compat.json`/DEX/etiquetas `?v=1.5.0` + higiene de marca (`13/13 PASS`). |
| `tools/test_preset_codec.js` | Suite Node del Preset Studio: vector HMAC-SHA256 interop con Kotlin, paridad PBKDF2 120k iteraciones, 9 perfiles modulares, 9 apps Argentina `catalog_only`, `watermarkSize` y round-trip sin PIN en texto plano (`7/7 PASS`). |
| `installer/Mikud-Installer.cmd` | Instalador de escritorio Windows (HE/EN) con concesión de permisos (incluido `MANAGE_EXTERNAL_STORAGE`). |
| `support/sos-signer.html` | Herramienta offline de archivo único (TweetNaCl 1.0.3 embebido, sin clave privada) para generar par Ed25519 y firmar desafíos `MSOS1C:` → `MSOS1R:`. |
| `.github/workflows/release.yml` | Al pushear tag `v*`: corre `:app:testDebugUnitTest`, arma APK release firmado con GitHub Secrets, verifica con `apksigner`, calcula SHA-256 + `packageChecksum` y publica el GitHub Release con `mikud.apk` y `mikud.apk.sha256`. |

### Claves y firma (FUERA del repo)

- **Ubicación local en PC Windows:** `C:\Users\israe\mikud-keys\` (ACL restringido al usuario local; **respaldar offline**).
  - `mikud-release.jks` (PKCS12, RSA 2048, alias `mikud`, `CN=Mikud, O=Mikud`)
  - `keystore_password.txt`
  - `sos_private_seed.b64` (semilla privada Ed25519 de 32 bytes en base64 — **solo offline**)
  - `sos_public_key.b64` (clave pública correspondiente)
- **Valores públicos estampados en el repo:**
  - `SOS_RELEASE_PUBKEY` (`defaultSosPubKey` en `app/build.gradle.kts`): `sW3zSj6z5J+Zjj45rlWiX0uA5MRfSwrkd67t/Dcok20=`
  - `PROVISIONING_DEVICE_ADMIN_SIGNATURE_CHECKSUM`: `BM89bZZW32eeu9LaHYEwbH6CbWPiIMFIAPj1mcHys9E`
  - SHA-256 del certificado DER: `04cf3d6d9656df679ebbd2da1d81306c7e826d63e220c14800f8f599c1f2b3d1`
  - SHA-256 del APK oficial `v1.5.0` (`docs/installer/downloads/mikud.apk` y GitHub Release `v1.5.0`): `1a1767c17f5171ac01a0d76ce5f04d9d79741fafe9bf18fd72129e6e1a68e920` (`6,373,035 B`)
  - `PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM`: `GhdnwX9RcawBoNds5fBNnXl0H6_pvxj9chKebhpo6SA`
  - URL de descarga directa (same-origin Pages / QR por defecto): `https://locksuite.github.io/Mikud/installer/downloads/mikud.apk`
  - URL de releases: `https://github.com/Locksuite/Mikud/releases/latest/download/mikud.apk`
- **GitHub Secrets requeridos para `.github/workflows/release.yml`:**
  - `MIKUD_KEYSTORE_BASE64`, `MIKUD_KEYSTORE_PASSWORD`, `MIKUD_KEY_ALIAS` (`mikud`), `MIKUD_KEY_PASSWORD`
  - Opcionales: `MIKUD_SOS_RELEASE_PUBKEY`, `MIKUD_UPDATE_REPO`

### Compilar y probar

```powershell
# Pruebas unitarias (72 suites, 677 tests)
.\gradlew.bat --no-daemon :app:testDebugUnitTest

# Compilar release firmado (requiere local.properties apuntando a mikud-release.jks)
.\gradlew.bat --no-daemon :app:assembleRelease

# Verificar firma
apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk

# Validar JS del sitio e instalador
node --check docs\js\*.js
node --check docs\installer\js\*.js
node --check docs\presets\js\*.js
```

### Los 4 métodos de instalación

1. **QR en bienvenida** (equipo recién restablecido, 6 toques en pantalla inicial) usando `docs/index.html` / `docs/assets/provisioning-qr.svg`.
2. **Instalador WebADB** desde Chrome/Edge en `docs/installer/`.
3. **Windows (`installer/Mikud-Installer.cmd`) o ADB manual:**
   ```powershell
   adb install -r -g mikud.apk
   adb shell dpm set-device-owner org.mikud.app/.receiver.MikudAdminReceiver
   ```
4. **Depuración inalámbrica sin PC** (Android 11+ por Wi-Fi, dentro de Mikud).

---

## B. PENDIENTES (pruebas en equipo real, deuda técnica y decisiones abiertas)

*(Tachar / marcar **[RESUELTO fecha]** únicamente cuando esté confirmado arreglado Y probado en equipo real.)*

**~~B.1 — Claves propias, firma release y publicación `v1.0.0`.~~** **[RESUELTO 28/12/2026 en PC/GitHub]** Keystore y par Ed25519 generados en `C:\Users\israe\mikud-keys\`, valores públicos estampados, 5 GitHub Secrets cargados, GitHub Pages activo (`https://locksuite.github.io/Mikud/`), GitHub Release `v1.0.0` publicado (`mikud.apk` + `mikud.apk.sha256`) y copia oficial `v1.0.0` integrada en `docs/installer/downloads/mikud.apk` con instalador WebADB connect-first.

**B.2 — Probar Perfiles 1, 2, 3 y período de gracia de 3 días en equipo real.** Confirmar en dispositivo físico: Perfil 1 (`sin_internet`) corta Wi-Fi y datos dejando llamadas/SMS; Perfil 2 (`apps_con_internet`) deja salir únicamente apps de la lista (Gmail/Waze + agregadas) sin filtrar navegadores ni Play Store; Perfil 3 (`internet_filtrado`) aplica DNS/HaGeZi/filtros media; Gracia de 3 días vence con doble reloj (incluso atrasando la hora o reiniciando).

**B.3 — Probar Guardia de Google Play sin overlays y políticas Capa 3.** Confirmar en equipo físico con Play Store moderna (Compose v53+): ficha completa visible sin imágenes ni cortinas, descarga OK, salida inmediata al bajar o cambiar de sección, bloqueo de Asistente/Gemini/Circle to Search/Lens/Bixby, y políticas administradas de Chrome (SafeSearch, sin incógnito, DoH off).

**B.4 — Probar filtros multimedia de WhatsApp, Spotify, Google Maps, SHEIN y AliExpress.** Confirmar cada switch independiente, limpieza de carpetas (`WhatsAppMediaCleaner` con permiso `MANAGE_EXTERNAL_STORAGE`), `VideoViewStub`, enlaces de grupos de WhatsApp, portadas/Canvas de Spotify, fotos/Street View en Maps y media en SHEIN/AliExpress.

**B.5 — Probar Marca de agua configurable y restricciones Android 14/15.** Verificar los 3 estilos (`CIRCLE`/`LABEL`/`LOGO`), 4 esquinas, opacidad `15..100 %`, aviso rojo al suspender, y bloqueo de `no_add_clone_profile` (API 34+) y `no_add_private_space` (API 35+).

**B.6 — Probar liberación SOS offline de punta a punta.** Marcar `*#*#76700#*#*` en equipo físico, generar desafío `MSOS1C:`, firmarlo offline en `support/sos-signer.html` con `C:\Users\israe\mikud-keys\sos_private_seed.b64`, escanear el QR `MSOS1R:` y confirmar que libera el Device Owner una sola vez (y rechaza reusar el mismo `MSOS1R:` o usarlo en otro equipo).

**B.7 — Probar los 4 métodos de instalación en equipos reales.** Validar QR de fábrica, WebADB (`docs/installer/` en Chrome/Edge, incluidos Android 14/15 y aviso Android 16+ si hay cuentas), `installer/Mikud-Installer.cmd` y Depuración inalámbrica Android 11+ (pairing TLS 1.3 + SPAKE2 + concesión de permisos).
  - *Hallazgo real (29/12/2026, `alps QEMAY-QM01` Android 13 / SDK 33):* (1) WebADB precargó `mikud.apk` (`5.42 MB`), instaló y activó `Device Owner` correctamente, pero cayó con `transferOut` durante la ráfaga de 10 comandos de permisos por falta de cola de envío y un `seq =` faltante en `webadb.js` — corregido en `webadb.js` (`_sendQueue`, `seq = seq.then`, slice de `ArrayBufferView`) + batching de permisos en un solo `shell()` + auto-reconexión post-DO. (2) Al reconectar, `parseOwners` exigía espacio (`Device Owner`), mientras Android 12–17 imprime `DeviceOwner` sin espacio en `dpm list-owners`, por lo que ofrecía instalar de nuevo y devolvía "otro Device Owner" — corregido con `queryDeviceOwner()` (`parseDpmListOwners` + fallback `parseDevicePolicyDump` para Android 7–11) y verificación automática si `dpm set-device-owner` responde `already set`. Pendiente reconfirmar el flujo completo end-to-end y los otros 3 métodos.

**B.8 — Detalles menores / housekeeping.**
- `app/src/test/java/org/mikud/app/mdm/PlayStoreSurgicalPolicyTest.kt:727` contiene un nombre de operadora regional dentro de un fixture de prueba; reemplazar por un nombre neutro si se busca cero coincidencias geográficas en los tests.
- `app/src/main/java/org/mikud/app/provisioning/QrProvisioningActivities.kt:20` conserva en comentario la URL vieja `github.com/mikud/mikud/...`; actualizar al repo final `github.com/Locksuite/Mikud` cuando se toque ese archivo.
- Confirmar respaldo offline fuera de la PC de `C:\Users\israe\mikud-keys\` (si se pierde el keystore, no se pueden actualizar equipos ya instalados; si se pierde `sos_private_seed.b64`, no se pueden firmar desafíos SOS).

**B.9 — Validar rediseño UI/UX Material You en equipo real.** Confirmar en dispositivo físico (incluyendo pantallas compactas de ~320 dp): toggle Light/Dark (`MikudMode`, por defecto Light), layouts HE (RTL) y EN (LTR), navegación inferior de 4 destinos (`Inicio`, `Apps`, `Filtros`, `Sistema`), tarjetas de políticas colapsables con búsqueda y auto-expansión, `LoginActivity` / `SetupPinActivity`, `EmergencyActivity` (SOS), `BlockAccessibilityActivity`, `MultimediaProvisioningDialog` (contraste de alerta `pendingRestore`), y que todos los flujos SAF / `MANAGE_EXTERNAL_STORAGE` mantengan la sesión abierta sin regresiones.

**B.10 — Probar auto-actualización interna (`MikudSelfUpdater`) en equipo real.** Tras actualizar una sola vez de `v1.0.0` → `v1.1.0` vía WebADB (**Actualizar / reparar permisos**), confirmar desde la pestaña **Sistema → Actualizaciones de Mikud** (con PIN): **Buscar actualización**, **Descargar e instalar** (verificando HTTPS/SHA-256/firma y actualización silenciosa como Device Owner conservando PIN y políticas) e **Instalar APK local** offline.

**B.11 — Probar Tienda pública, 6 perfiles (sin `base_minima`), Maps 101 hosts y Bloqueo de apps en equipo real.** Confirmar en dispositivo físico: (1) `MikudStoreActivity` (sin PIN desde Login/Home o ícono opcional de inicio) resolviendo y descargando APKs/XAPKs desde **APKPure, F-Droid, IzzyOnDroid y Aptoide** con verificación de firma y fallback a Safe Google Play (`PairIP` / firma distinta); (2) perfiles `kosher_estricto` (Nivel 1), `trabajo` (Niveles 1–2) y `lite` (Niveles 1–3) activando su modo de tienda y DNS filtrado (y que `base_minima` siga rechazado/migrado a `sin_internet`); (3) bloqueo de Google Maps B.159 (101 hosts, preservando tiles/GPS/rutas tras limpiar caché); (4) pantalla **Bloqueo de apps** (18 tarjetas, incluidos Cookidoo, MyHeritage, InShot offline, Galaxy Themes sin tocar `themecenter` y Canva); (5) barra de 5 pestañas (`Home`/`Store`/`Apps`/`Filters`/`System`) y toggle Claro/Oscuro en ~320 dp HE (RTL) y EN (LTR).

**B.12 — Probar `v1.3.0` en equipo real (incluyendo `alps QEMAY-QM01` Android 13 / SDK 33).** Confirmar en dispositivo físico: (1) **visibilidad del ícono en `QEMAY-QM01` Android 13** (ícono principal + íconos opcionales de Tienda y Verificación Google) tras el fix de orden `.LauncherAlias` después de `LoginActivity` y migración a `@mipmap/` PNG + adaptive icons planos sin `<aapt:attr>`; (2) **Tienda Mikud renovada** cargando íconos reales desde mirrors públicos (`StoreIconLoader`), carrusel destacado, chips de categoría, banner de actualizaciones, diálogo de detalle y descargas sin ninguna opción de Google Play directo; (3) **2 carriles separados** (`Track.OPEN_INSTALLS` con selector de apps desde el catálogo categorizado e instalación offline abierta/opcional con PIN vs `Track.LOCKED_STORE` con instalaciones APK siempre bloqueadas y perfiles de tienda **Kosher** sin mensajería / **Trabajo** resto sin mensajería / **Completo (`lite`)** solo WhatsApp+correo+mensajería / **Tienda personalizada**); (4) **guardado y restauración completa de presets** (local y `.mikud`) verificando `playStoreMode`, `playStoreExtras`, `networkMode`, `googleAccountInternet`, `internetAllowedApps`, `offlineInstallRequiresPin`, `masterProfileId` y visibilidad de íconos.

**B.13 — Probar instalador WebADB `v=1.4.0` (bypass atómico Setup-State + Dry-Run + rescate 1-clic) en equipo real.** Confirmar en dispositivo físico antes de tachar: (1) **Android 12–17** (incluyendo Android 14/15 con parche ≥ `2025-12-01` y Android 16/17) con cuentas activas: verificar que el **Dry-Run** (`DRY_PUT` + `DRY_H` vía `org.mikud.SetupHelper`) pase, ejecute `dpm set-device-owner` sin deshabilitar apps ni reiniciar y deje intactos Home, notificaciones y pantalla de bloqueo; (2) **Xiaomi/HyperOS** sin *"Depuración USB (Ajustes de seguridad)"*: confirmar que aborte limpiamente en `DRY_PUT_FAIL` sin tocar `user_setup_complete`; (3) **Samsung One UI / Knox** y **Android 16+ con AAPM**: confirmar mensajes y aviso claros sin bloquear el flujo; (4) **botón de rescate 1-clic** (`#btn-emergency-rescue` / `#btn-log-rescue`): confirmar que restaure `user_setup_complete=1` y paquetes deshabilitados tras desconexión simulada; (5) paridad visual y de texto en **HE (RTL)** y **EN (LTR)**.

**B.14 — Probar `v1.4.0` en equipo real (perfiles modulares, ícono único, stealth, tienda online/local, DNS oculto, suspensión temporal, marca de agua, limpieza y provisión sin PC B.172).** Confirmar en dispositivo físico antes de tachar: (1) **Perfiles modulares Track 2** (Kosher 10 apps, Kosher+Nivut/Música, Completo ± WhatsApp heredando Nivut+Música) y defaults estrictos (todos los bloqueos específicos ON excepto WhatsApp Estados+Canales, HaGeZi 5 categorías ON, navegadores suspendidos, sin kiosco ni Chrome en UI); (2) **Tienda**: búsqueda online por nombre con íconos (Aptoide v7), agregar/quitar categoría entera, carga de APK local (`ALLOW_ONLY` 0 B y `HOSTED_FILE` offline) y tarjeta VPN de apps permitidas en Track 1; (3) **Ícono único + nuevo diseño** (retícula de enfoque + candado), sin íconos duplicados de Mikud, accesos directos fijables (`ShortcutManagerCompat`) y `@xml/shortcuts`; (4) **Modo oculto** sin cerrar la app al activarlo (desactiva `.LauncherAlias` en `onStop()`), globo `?` de ayuda y tile de Ajustes Rápidos operativo en stealth; (5) **Bloqueo de apps**: tarjeta destacada de Play Store (accesibilidad vs total + ventana temporal inline) y WhatsApp (6 switches), sin tarjeta `browsers`, sin duplicados en Mediniut y **sin globos `?` en Mediniut**; (6) **DNS oculto** (abajo solo en carril DNS, secciones Permitidos/Bloqueados/Recientes, import/export `.txt`, `google.com`/`www.google.com` exacto para mapas Transit/Find Hub con portales bloqueados) y HaGeZi colapsado abajo; (7) **Suspensión temporal** (presets/custom, countdown, expiración automática en Watchdog/Worker/Boot/PackageReceiver, aviso rojo `"ללא הגנה"` visible durante suspensión); (8) **Marca de agua**: 3 tamaños y puerta de elegibilidad kosher; (9) **Desinstalación/liberación limpia** (sin apps ocultas/suspendidas/uninstall-blocked, `private_dns_mode=opportunistic`, `disableSelfIfRunning()`, sin residuos locales); (10) **Provisión sin PC B.172** (`BcTlsCrypto` TLS 1.3 sin JCA, cola mDNS, `PORT CODE`, cascada de 3 niveles con `assets/setup-helper.dex` embebido).

**B.15 — Probar `v1.5.0` en equipo real (sin PIN extra en panel, onboarding post-PIN, catálogo Argentina, buscador mejorado, Qin F21, sin `internet_filtrado` y presets `.mikud` vía WebADB).** Confirmar en dispositivo físico antes de tachar: (1) **Cambio de perfil y lista de apps** dentro del panel ya desbloqueado **sin volver a pedir PIN** (`PinGatePolicy`); (2) **Instalación limpia sin preset**: tras `SetupPinActivity` aparece `InitialProfileSetupActivity` (con los 4 bloques modulares Track 2, Track 1, gracia opcional y saltar) en vez de auto-iniciar gracia silenciosa; (3) **`internet_filtrado`** ya no aparece en el selector de perfiles ni en onboarding (9 perfiles seleccionables en total); (4) **Categoría Argentina** (`ProfileBundle.CATALOG_ONLY`): 9 apps (`Ajdut Kosher`, `Iahadut HaTorah`, `DiDi` sin web, `Mercado Pago`, `Ualá`, `Personal Pay`, `Brubank`, `Banco Galicia`, `Santander`) visibles solo en catálogo/personalizado y **ausentes** por defecto en Kosher/Nivut/Música/Completo; (5) **Buscador de Agregar Apps** (`AppSearchMatcher` sin acentos/espacios, resultados instantáneos del catálogo local offline, detección de URL Google Play y búsqueda Aptoide v7 con debounce); (6) **Pantallas pequeñas (Qin F21 `320×426 dp`)**: `MikudResponsiveDialog` con `imePadding()` y botones apilados sin recortes ni regresión en teléfonos normales; (7) **Preset Studio (`docs/presets/`) + WebADB (`docs/installer/`)**: armar `.mikud` con apps Argentina + PIN PBKDF2, handoff e instalación con `PresetProvisioningReceiver` verificando que se aplique perfil, restricciones, modo oculto (`StealthModeManager`), PIN prehasheado y diferido de `DISALLOW_DEBUGGING_FEATURES` (15 s).

---

## C. BITÁCORA — última sesión conocida

*(Se reemplaza en cada cierre de sesión, no se acumula.)*

**30/12 — Mikud `v1.5.0` (`versionCode = 7`): integración limpia sobre `v1.4.0`, sitio web Material You + Preset Studio + instalación WebADB con preset `.mikud`/PIN, onboarding post-PIN, catálogo Argentina, buscador mejorado, UI Qin F21 y baja de `internet_filtrado`.**

- **Integración limpia sobre `origin/main` (`v1.4.0`):** Rebase/reconciliación conservando el **100 %** de `v1.4.0` (perfiles modulares Track 2, ícono único `.LauncherAlias` + `@xml/shortcuts`, `StealthModeManager`, `TempSuspendManager`, `WatermarkConfig.Size` + gate kosher, `LocalStoreApkRepository`, limpieza total y port B.172 sin PC).
- **Android (`org.mikud.app v1.5.0`, `versionCode = 7`):**
  - `PinGatePolicy.kt`: eliminado el pedido redundante de PIN al cambiar perfiles o lista blanca dentro del panel (mantiene `INSTALL_OFFLINE_APK`).
  - `GracePeriodManager.kt`, `MultimediaDeviceOwnerActivator.kt`, `SetupPinActivity.kt`, `InitialProfileSetupActivity.kt`: eliminado el auto-inicio silencioso de gracia de 3 días; ahora tras configurar el PIN se muestra `InitialProfileSetupActivity` con los 4 bloques modulares Track 2, Track 1, gracia opcional y saltar.
  - `EnrollmentProfiles.kt`, `ProfilesCard.kt`: `internet_filtrado` marcado `selectable = false` y retirado del selector (se conserva en `ALL`/`LEGACY_IDS` para migración). Quedan **9 perfiles seleccionables**.
  - `DefaultStoreCatalog.kt`, `StoreIconLoader.kt`, `MikudStoreActivity.kt`: nueva categoría `Category.ARGENTINA` (`ProfileBundle.CATALOG_ONLY`) con **9 apps verificadas** (`Ajdut Kosher`, `Iahadut HaTorah`, `DiDi` `ACCESS_NO_WEB`, `Mercado Pago`, `Ualá`, `Personal Pay`, `Brubank`, `Banco Galicia`, `Santander`). Excluidas de todos los perfiles por defecto.
  - `AppSearchMatcher.kt`, `StoreAdminTabContent.kt`, `AppsTabContent.kt`, `WhitelistTabContent.kt`, `ProfilesCard.kt`, `MikudStoreActivity.kt`: búsqueda normalizada (diacríticos/separadores), resultados instantáneos del catálogo local + detección de URL Google Play + búsqueda Aptoide v7 con debounce en `AddStoreAppDialog`.
  - `MikudTheme.kt` (`isVeryCompactScreen`), `MikudComponents.kt` (`MikudResponsiveDialog` + `MikudSegmentedBar` compacto), `DashboardActivity.kt` (`EXTRA_INITIAL_DEST` + nav bar compacta): optimización para pantallas tipo Qin F21 (`320×426 dp`) sin afectar teléfonos normales.
  - `PresetProvisioningReceiver.kt` (`WRITE_SECURE_SETTINGS`, usando `StealthModeManager`), `PolicyManager.kt` (`deferDebuggingRestriction` de 15 s) y `PinManager.kt` (`isValidPrehashedPin` + `seedPrehashedAdminPinIfAbsent` para PBKDF2-HMAC-SHA256).
- **Sitio web y Preset Studio (`docs/`):**
  - Rediseño completo Material You Light (defecto) / Dark + HE (RTL) / EN (LTR) en `docs/index.html`, `docs/css/mikud-theme.css`, `docs/presets/` y `docs/installer/`.
  - `docs/presets/` generado 1-a-1 desde `DefaultStoreCatalog.kt` (**93 apps**, 9 perfiles modulares, `watermarkSize`, HaGeZi ON, Chrome/kiosco retirados de UI, PIN PBKDF2 120k iteraciones, firma HMAC-SHA256 y handoff a WebADB).
  - `docs/installer/` (`?v=1.5.0`): modo Estándar vs Preset `.mikud` personalizado con verificación HMAC local y provisión vía `PresetProvisioningReceiver`, manteniendo intacto el bypass Setup-State/Dry-Run/Nivel 3/AAPM/rescate.
- **Release oficial y sincronización (Regla 5):**
  - Commit base `c4b8e58` + tag `v1.5.0` → GitHub Actions `release.yml` (`52845123097`) **verde**.
  - APK oficial firmado descargado y verificado con `apksigner` (cert SHA-256 `04cf3d6d9656df679ebbd2da1d81306c7e826d63e220c14800f8f599c1f2b3d1`), copiado a `docs/installer/downloads/mikud.apk` (`6,373,035 B`, SHA-256 `1a1767c17f5171ac01a0d76ce5f04d9d79741fafe9bf18fd72129e6e1a68e920`, `packageChecksum` `GhdnwX9RcawBoNds5fBNnXl0H6_pvxj9chKebhpo6SA`) y sincronizado en `docs/index.html`, `docs/js/main.js`, `docs/installer/js/adb-flow.js`, `docs/installer/js/i18n.js` e `installer/Mikud-Installer.cmd`.
- **Verificación en contenedor (verde):**
  - `./gradlew --no-daemon --offline :app:testDebugUnitTest`: **72 suites, 677 tests, 0 fallos**.
  - `python3 tools/build_setup_helper.py --check`: `CHECK OK: 2968 bytes, 3 artifacts in sync`.
  - `node --check` + `node tools/test_installer_bypass.js` (**13/13 PASS**) + `node tools/test_preset_codec.js` (**7/7 PASS**).
  - Paridad HE/EN: `values/`, `values-he/`, `values-iw/` byte-idénticos (`sha256=04ab1793...`), `759` claves en HE y `759` en EN.
  - Playwright: **12/12** checks visuales/responsive (`overflow=0px`, desktop/mobile, Light/HE-RTL & Dark/EN-LTR) + E2E Preset Studio → Argentina apps → PIN PBKDF2 → WebADB handoff verde.
  - Higiene de marca limpia (solo URLs permitidas `Locksuite/Mikud` / `locksuite.github.io`).
- **No se tachó ningún punto previo de la sección B.** Pendiente validación en equipo físico (`B.2`–`B.15`).
