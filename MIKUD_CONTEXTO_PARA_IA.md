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
- **Versión actual en repo:** `versionCode = 4`, `versionName = "1.2.0"`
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
  restricciones Android 14/15 (Clone Profile, Private Space, Assist Content),
  políticas administradas de Google Chrome.

CAPA 2 — RED LOCAL (service/MikudVpnService.kt)
  VPN local en el dispositivo (sin servidor externo):
  - Perfil 1 (sin_internet): bloquea todo el tráfico (Wi-Fi y datos).
  - Perfil 2 (apps_con_internet): túnel completo que permite solo apps aprobadas
    (por defecto Gmail y Waze; navegadores y Play Store nunca entran).
  - Perfiles 3–6 (internet_filtrado, kosher_estricto, trabajo, lite): túnel
    dividido DNS local con listas HaGeZi, reglas personalizadas (Trie:
    BLOCK/ALLOW/FORCE_BLOCK/FORCE_ALLOW) y filtros multimedia en caché caliente
    (WhatsApp, Spotify, Google Maps 101 hosts, SHEIN, AliExpress, Cookidoo,
    MyHeritage, InShot/Pulsar/Subway offline).

CAPA 3 — VISUAL (service/MikudAccessibilityService.kt)
  Servicio de Accesibilidad: bloquea navegadores y WebViews embebidos / Custom
  Tabs, Estados/Canales/enlaces de grupos de WhatsApp, Gemini en Google Mensajes,
  Asistente / Gemini / Circle to Search / Lens / Bixby, y ejecuta la guardia
  segura de Google Play (ficha completa sin imágenes ni overlays, salida
  inmediata al cambiar o bajar).
```

### Perfiles de uso (`mdm/EnrollmentProfiles.kt`)

| Perfil | ID | Comportamiento |
|---|---|---|
| Perfil 1 — Sin internet | `sin_internet` | Ninguna app tiene internet (ni Wi-Fi ni datos). Llamadas y SMS siguen andando. Instalación de APK offline según ajuste con PIN. Tienda cerrada. |
| Perfil 2 — Apps seleccionadas | `apps_con_internet` | Bloquea todo excepto la lista explícita del usuario (por defecto Gmail y Waze; permite cuenta Google/Play services). Navegadores y Play Store nunca se incluyen. Tienda cerrada. |
| Perfil 3 — Internet filtrado (DNS) | `internet_filtrado` | Internet filtrado DNS + Maps 101 hosts + Chrome administrado + navegadores bloqueados. Tienda cerrada. |
| Perfil 4 — Kosher + Tienda (Nivel 1) | `kosher_estricto` | Internet filtrado DNS + Tienda Mikud abierta a Nivel 1 (bancos, salud, transporte, correo, Waze y utilidades). |
| Perfil 5 — Trabajo + Tienda (Niveles 1–2) | `trabajo` | Internet filtrado DNS + Tienda Mikud Niveles 1–2 (suma WhatsApp, oficina, reuniones, mapas). |
| Perfil 6 — Lite + Tienda completa (Niveles 1–3) | `lite` | Internet filtrado DNS + Tienda Mikud Niveles 1–3 (suma música y herramientas con filtros DNS multimedia). |
| Gracia (no elegible) | `gracia` | 3 días iniciales para instalar y configurar apps (navegadores siempre bloqueados). Al vencer aplica el perfil elegido o Perfil 1. (`base_minima` está excluido a propósito y migra a `sin_internet`.) |

### Mapa de archivos clave (`app/src/main/java/org/mikud/app/`)

| Archivo / paquete | Responsabilidad |
|---|---|
| `MikudApplication.kt` | Entrada del proceso (Direct Boot seguro, init diferido hasta `ACTION_USER_UNLOCKED`, `Configuration.Provider` de WorkManager, `DiagLog`, `LauncherIconsManager`). |
| `mdm/PolicyManager.kt` | Motor central MDM: restricciones DPM/UM, perfiles, `reapplyAllRestrictions()`, suspensión/purga, FRP opcional, Chrome administrado. |
| `mdm/PolicySpec.kt` / `PolicyReconciler.kt` | Registro declarativo de restricciones (incl. `no_add_clone_profile` API 34+, `no_add_private_space` API 35+, `no_assist_content`) y comparación antes de escribir. |
| `mdm/EnrollmentProfiles.kt` | 6 perfiles elegibles (sin `base_minima`) y Gracia (función pura sin `Context`). |
| `mdm/InternetAccessPolicy.kt` | Reglas de reparto de internet por app. |
| `mdm/AppController.kt` / `AppUnhideGuard.kt` | Ocultar/suspender/desinstalar apps (bloquea `com.samsung.android.themestore` por defecto sin tocar `themecenter`) y protección contra auto-desinstalación al des-ocultar. |
| `mdm/DefaultStoreCatalog.kt`, `PlayStoreCatalog.kt`, `PlayStoreManager.kt`, `PlayStoreOpenModePolicy.kt`, `PlayStoreSurgicalPolicy.kt` | Catálogo curado embebido de 3 niveles (cero backends privados), gestión local de extras y guardia segura de Google Play sin imágenes ni overlays. |
| `mdm/BinaryManifestParser.kt`, `SplitApkBundle.kt`, `util/SplitApkInstaller.kt` | Inspección AXML pura (incluye detección `com.pairip.licensecheck`), validación streaming de `.xapk`/`.apks` (Zip Slip/ABIs/densidad/idioma) e instalación atómica vía `PackageInstaller`. |
| `mdm/LauncherIconsPolicy.kt`, `LauncherIconsManager.kt` | Gestión de íconos opcionales de pantalla de inicio (`.GoogleVerifyLauncherAlias` y `.StoreLauncherAlias`). |
| `store/MiniJson.kt`, `PublicStorePolicy.kt`, `PublicStoreClient.kt`, `PublicStoreInstallManager.kt` | Tienda pública 100 % independiente de servidores/cuentas propias: consulta APKPure (`tapi` + redirect `winudf`), F-Droid, IzzyOnDroid y Aptoide (HTTPS estricto, redirects validados por salto, SHA-256/MD5, anti-downgrade, `ApkSignatureVerifier`, cola FIFO y fallback a Safe Google Play). |
| `mdm/ChromePolicy.kt` | Políticas administradas de Chrome (SafeSearch, sin incógnito, DoH off, URLBlocklist/URLAllowlist). |
| `mdm/AssistantBlockPolicy.kt` | Bloqueo Capa 3 de Asistente / Gemini / Circle to Search / Lens / Bixby. |
| `mdm/SpotifyMediaPolicy.kt`, `MapsMediaPolicy.kt`, `ShopAppsNoImagesPolicy.kt`, `CookidooMediaPolicy.kt`, `MyHeritageMediaPolicy.kt` | Filtros DNS en caché caliente para Spotify, Google Maps (**101 hosts** B.159), SHEIN, AliExpress, Cookidoo y MyHeritage (preservando `cf.mhcache.com`). |
| `mdm/PerAppInternetBlockPolicy.kt` | Modo offline por dominios + kernel para Pulsar, Subway Surfers e **InShot**. |
| `mdm/WhatsAppPolicy.kt`, `WhatsAppGroupLinkPolicy.kt`, `WhatsAppMediaPolicy.kt`, `WhatsAppVideoPolicy.kt`, `WhatsAppMediaCleaner.kt`, `VideoViewStubInstaller.kt` | Bloqueo de Estados/Canales, enlaces de grupos, media/video/GIF, limpieza de carpetas multimedia y stub opcional de visor de video (`ui/stub/VideoViewStubActivity.kt`). |
| `mdm/EmbeddedBrowserDetector.kt`, `WebViewPolicy.kt`, `WebViewBlockManager.kt`, `GoogleVerificationPolicy.kt`, `GoogleAccountWebPolicy.kt`, `CaptivePortalPolicy.kt`, `GeminiMessagesPolicy.kt`, `PhotoPickerPolicy.kt` | Detección estructural de navegadores embebidos, microvisor confinado de verificaciones Google, portal cautivo y protecciones Capa 3. |
| `mdm/WatermarkConfig.kt` + `service/WatermarkService.kt` | Marca de agua configurable (3 estilos, 4 esquinas, opacidad 15–100 %, aviso rojo si está suspendido). |
| `mdm/WhitelistCatalog.kt`, `WhitelistManager.kt`, `WhitelistCatalogIo.kt`, `WhitelistBackupStore.kt` | Lista blanca local por dispositivo, import/export y respaldos locales. |
| `mdm/AndroidAutoStubs.kt`, `AndroidAutoStubInstaller.kt` | Soporte opcional de stubs vacíos para Android Auto. |
| `mdm/DeviceRelease.kt` | Liberación ordenada de Device Owner (des-ocultar/des-suspender, limpiar restricciones, apagar íconos opcionales, parar servicios, `clearDeviceOwnerApp`). |
| `dns/DomainRuleManager.kt`, `DomainRuleTrie.kt`, `DomainRuleEngine.kt`, `DomainSafety.kt`, `DnsActivityBuffer.kt` | Motor de reglas DNS local con normalización `Locale.ROOT`. |
| `service/MikudVpnService.kt`, `util/NetworkForwarder.kt`, `DnsPacketParser.kt`, `IpPacketParser.kt` | VPN local (túnel dividido DNS o túnel completo para Perfil 1/2), caché caliente de medios, CGNAT y reintentos upstream. |
| `service/MikudAccessibilityService.kt`, `service/BlockOverlayManager.kt` | Capa 3, portal cautivo `<img>` en canvas único y pantalla negra solo en actualizaciones automatizadas. |
| `service/WatchdogForegroundService.kt`, `worker/WatchdogWorker.kt`, `receiver/BootReceiver.kt`, `receiver/ReviveReceiver.kt`, `util/BootGate.kt`, `util/AccessibilityEnforcer.kt`, `util/AccessibilityZombieHealer.kt` | Vigilancia, Direct Boot, arranque protegido y autorreparación de accesibilidad zombi. |
| `security/PinManager.kt`, `PinGatePolicy.kt`, `SessionManager.kt` | PIN local **PBKDF2-HMAC-SHA256 (120 000 iteraciones)** con bloqueo resistente a cambio de hora/reinicio. |
| `security/SosRelease.kt` + `util/QrEncoder.kt` + `ui/verification/GoogleQrScanner.kt` | Liberación de emergencia offline **Ed25519** (`MIKUD-SOS-v1`, desafío `MSOS1C:` → respuesta `MSOS1R:`), un solo uso y atada al equipo (`SHA-256(ANDROID_ID)`). Sin contraseña maestra compartida. |
| `update/HageziListManager.kt`, `GitHubReleaseChecker.kt`, `MikudSelfUpdater.kt`, `ReleaseVersion.kt` | Actualización opt-in de listas HaGeZi por categoría, comprobación diaria opcional (OFF por defecto) y auto-actualización desde el panel con PIN (GitHub Releases o APK local offline) con validación HTTPS, SHA-256, firma y anti-downgrade (`MIKUD_UPDATE_REPO` por defecto `"Locksuite/Mikud"`). |
| `provisioning/` | Alta por QR, ADB inalámbrico sin PC (Android 11+: TLS 1.3 + SPAKE2 + `A_STLS`), ADB TCP local, root y `RomAutoEnroll`. |
| `diag/*` | Diagnóstico local (sin subida remota): `DiagLog`, `DiagStore`, `DiagSanitizer`, `DiagCollector`, `DiagExits`, `AnrTraceHead`. |
| `ui/*` | Compose Material You (M3) bilingüe HE/EN: 5 pestañas (`Home`, `Store`, `Apps`, `Filters`, `System`), `MikudStoreActivity` independiente sin PIN, `AppBlocksTabContent` (18 tarjetas B.171 limpias), `StoreAdminTabContent`, `ProfilesCard` agrupado en 2 bloques, toggle Claro/Oscuro en TopAppBar, `LoginActivity` con acceso directo a Tienda. |

### Sitio estático, herramientas y CI/CD

| Ruta | Qué es |
|---|---|
| `docs/index.html` + `docs/js/{main.js,qr.js,lang-early.js}` | Sitio público bilingüe HE/EN (GitHub Pages en `https://locksuite.github.io/Mikud/`): descarga directa de `mikud.apk` (`./installer/downloads/mikud.apk`), guía de 4 métodos, generador QR offline (`provisioning-qr.svg`) y hashes SHA-256 del APK y del certificado. |
| `docs/installer/` | Instalador WebADB 100 % local en Chrome/Edge (`https://locksuite.github.io/Mikud/installer/`, HE/EN): flujo connect-first con precarga automática y fallbacks (`./downloads/mikud.apk` → Pages → jsDelivr → GitHub Raw), botón de descarga directa, detección en vivo de cuentas/usuarios, guías OEM, polling cada 3 s y sección colapsable para APK local/manual. |
| `docs/installer/downloads/mikud.apk` | Copia oficial firmada del release `v1.2.0` (`5,913,457 B`, permitida explícitamente en `.gitignore`) para descarga directa y WebADB same-origin sin CORS. **En cada release futuro, actualizar este archivo junto con `#sha256`, `packageChecksum` y la versión en `docs/` y `installer/`.** |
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
  - SHA-256 del APK oficial `v1.2.0` (`docs/installer/downloads/mikud.apk` y GitHub Release `v1.2.0`, `5,913,457 B`): `e1e0234a0f4a9b96776812234d93e12fdebef501f17ea3a05d401fca86b32c05`
  - `PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM`: `4eAjSg9Km5Z3aBIjTZPhL96-9QHxfqOgXUAfyoazLAU`
  - URL de descarga directa (same-origin Pages / QR por defecto): `https://locksuite.github.io/Mikud/installer/downloads/mikud.apk`
  - URL de releases: `https://github.com/Locksuite/Mikud/releases/latest/download/mikud.apk`
- **GitHub Secrets requeridos para `.github/workflows/release.yml`:**
  - `MIKUD_KEYSTORE_BASE64`, `MIKUD_KEYSTORE_PASSWORD`, `MIKUD_KEY_ALIAS` (`mikud`), `MIKUD_KEY_PASSWORD`
  - Opcionales: `MIKUD_SOS_RELEASE_PUBKEY`, `MIKUD_UPDATE_REPO`

### Compilar y probar

```powershell
# Pruebas unitarias (57 suites)
.\gradlew.bat --no-daemon :app:testDebugUnitTest

# Compilar release firmado (requiere local.properties apuntando a mikud-release.jks)
.\gradlew.bat --no-daemon :app:assembleRelease

# Verificar firma
apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk

# Validar JS del sitio e instalador
node --check docs\js\*.js
node --check docs\installer\js\*.js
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

---

## C. BITÁCORA — última sesión conocida

*(Se reemplaza en cada cierre de sesión, no se acumula.)*

**30/12 — Mikud `v1.2.0`: Tienda con servidores públicos, perfiles faltantes (sin Nivel 3), Maps B.159 (101 hosts), Bloqueo de apps (B.171) y overhaul UI/UX Material You.**

- **Tienda pública 100 % independiente (`store/*`, `ui/store/MikudStoreActivity.kt`, `DefaultStoreCatalog.kt`, `SplitApk*`, `BinaryManifestParser.kt`, `LauncherIcons*`):** consulta exclusivamente mirrors públicos (**APKPure `tapi` + redirect `winudf`, F-Droid, IzzyOnDroid, Aptoide** con `TRUSTED`/ARM/`<3a`/anti-downgrade/SHA-256/MD5/firma), cero servidores/cuentas propias, cola FIFO, soporte Split-APK/XAPK/APKS y fallback a **Safe Google Play Guard**. Catálogo curado embebido de 3 niveles (sin navegadores, redes ni apps regionales) + gestión local de extras y toggle de íconos en inicio.
- **Perfiles faltantes sin Nivel 3 (`EnrollmentProfiles.kt`):** agregados `kosher_estricto` (Tienda Nivel 1), `trabajo` (Niveles 1–2) y `lite` (Niveles 1–3) con `FILTERED_SWITCHES` (Maps 101 hosts + Chrome administrado + navegadores bloqueados). `base_minima` ("el 3") queda excluido, migra a `sin_internet` y `isSelectable("base_minima")` devuelve `false`.
- **Maps mejorado y políticas B.171 limpias:** `MapsMediaPolicy` ampliado a **101 hosts** en caché caliente de `MikudVpnService` (antes de `INFRASTRUCTURE`), nuevos `CookidooMediaPolicy` y `MyHeritageMediaPolicy` (preservando `cf.mhcache.com`), **InShot** offline en `PerAppInternetBlockPolicy`, `com.samsung.android.themestore` (sin `themecenter`) en `DEFAULT_BLOCKED_PACKAGES`, `themestore` + `com.canva.editor` en `PopularRestrictedApps`. Corregido bug `logPackage != "desconocido"` → `"unknown"` en `MikudVpnService.kt`.
- **Sección «Bloqueo de apps» y UI/UX Material You:** nuevas pantallas `AppBlocksTabContent.kt` (18 tarjetas con íconos asíncronos, buscador y chips) y `StoreAdminTabContent.kt`; barra inferior de 5 pestañas (`Home`/`Store`/`Apps`/`Filters`/`System`); toggle Claro/Oscuro en `TopAppBar`; `ProfilesCard` agrupado en **Network Lock** vs **Tienda**; `FiltersTabContent` en `Profiles | Policies | DNS & Whitelist`; acceso directo sin PIN a la Tienda desde `LoginActivity` y `HomeTabContent`.
- **Bilingüe y tests:** 123 claves nuevas en HE/EN con paridad total (`strings.xml`: 575, `strings_ui.xml`: 771, espejo byte-a-byte en `values-he/` y `values-iw/`). `Base64` reemplazado por decodificador puro compatible con `minSdk = 24`. Verificado localmente: **`630/630` tests unitarios OK**, `:app:assembleDebug` en verde y auditoría de marca/privacidad limpia (0 rastros prohibidos). Pendiente validación en equipo físico (`B.2`–`B.11`).
- **Release firmado `v1.2.0` (`versionCode = 4`, `5,913,457 B`):** publicado por GitHub Actions (`Release Build` `#52653077985`, `5m55s`). Certificado SHA-256 verificado idéntico (`04cf3d6d9656df679ebbd2da1d81306c7e826d63e220c14800f8f599c1f2b3d1`). SHA-256: `e1e0234a0f4a9b96776812234d93e12fdebef501f17ea3a05d401fca86b32c05`. `packageChecksum`: `4eAjSg9Km5Z3aBIjTZPhL96-9QHxfqOgXUAfyoazLAU`.
