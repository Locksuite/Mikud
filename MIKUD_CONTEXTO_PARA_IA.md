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
```

**Reglas estrictas del proyecto:**

1. **Nunca commitear claves privadas:** `.jks`, `.keystore`, `keystore_password.txt`, `sos_private_seed.b64`, `local.properties`. Viven **fuera** del repo (en PC Windows: `C:\Users\israe\mikud-keys\`).
2. **100 % offline y sin servidor propio:** no agregar telemetría, analítica, cuentas obligatorias, panel remoto ni SDKs de nube. Las únicas llamadas de red opcionales son las que el usuario habilita explícitamente (listas HaGeZi públicas y comprobación opcional de releases en GitHub si `MIKUD_UPDATE_REPO` está configurado).
3. **Verificación de texto limpio:** antes de cerrar cambios grandes, correr un grep para confirmar cero rastros de marcas/proyectos ajenos y `node --check` sobre `docs/js/*.js` y `docs/installer/js/*.js`.
4. **Releer antes de editar:** si dos sesiones trabajan sobre el mismo disco, releer el archivo actual antes de modificarlo.

---

## A. ESTABLE

### Qué es la app

**Mikud (מיקוד — "Use with direction / שימוש עם כיוון")** es una app gratuita, independiente y 100 % offline de filtrado y bloqueo **Device Owner** para Android (`minSdk = 24`, `targetSdk = 34`, `compileSdk = 36`).

- **Paquete base:** `org.mikud.app`
- **Versión actual en repo:** `versionCode = 2`, `versionName = "1.0.0"`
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
  - Perfil 3 (internet_filtrado): túnel dividido DNS local con listas HaGeZi,
    reglas personalizadas (Trie: BLOCK/ALLOW/FORCE_BLOCK/FORCE_ALLOW) y filtros
    de medios (WhatsApp, Spotify, Google Maps, SHEIN, AliExpress).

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
| Perfil 1 — Sin internet | `sin_internet` | Ninguna app tiene internet (ni Wi-Fi ni datos). Llamadas y SMS siguen andando. Instalación de APK offline según ajuste con PIN. |
| Perfil 2 — Apps seleccionadas | `apps_con_internet` | Bloquea todo excepto la lista explícita del usuario (por defecto Gmail y Waze; permite cuenta Google/Play services). Navegadores y Play Store nunca se incluyen en esa lista. |
| Perfil 3 — Internet filtrado (DNS) | `internet_filtrado` | Internet para apps aprobadas bajo filtro DNS local (HaGeZi + filtros multimedia + bloqueo de navegadores embebidos + Chrome administrado). |
| Gracia (no elegible) | `gracia` | 3 días iniciales para instalar y configurar apps (navegadores siempre bloqueados). Al vencer aplica el perfil elegido o Perfil 1. |

### Mapa de archivos clave (`app/src/main/java/org/mikud/app/`)

| Archivo / paquete | Responsabilidad |
|---|---|
| `MikudApplication.kt` | Entrada del proceso (Direct Boot seguro, init diferido hasta `ACTION_USER_UNLOCKED`, `Configuration.Provider` de WorkManager, `DiagLog`). |
| `mdm/PolicyManager.kt` | Motor central MDM: restricciones DPM/UM, perfiles, `reapplyAllRestrictions()`, suspensión/purga, FRP opcional, Chrome administrado. |
| `mdm/PolicySpec.kt` / `PolicyReconciler.kt` | Registro declarativo de restricciones (incl. `no_add_clone_profile` API 34+, `no_add_private_space` API 35+, `no_assist_content`) y comparación antes de escribir. |
| `mdm/EnrollmentProfiles.kt` | Perfiles 1, 2, 3 y Gracia (función pura sin `Context`). |
| `mdm/InternetAccessPolicy.kt` | Reglas de reparto de internet por app (Perfil 1 / Perfil 2 / Perfil 3). |
| `mdm/AppController.kt` / `AppUnhideGuard.kt` | Ocultar/suspender/desinstalar apps y protección contra auto-desinstalación al des-ocultar. |
| `mdm/PlayStoreCatalog.kt`, `PlayStoreManager.kt`, `PlayStoreOpenModePolicy.kt`, `PlayStoreSurgicalPolicy.kt` | Guardia de Google Play sin imágenes ni overlays, salida inmediata al cambiar/bajar y políticas de acceso. |
| `mdm/ChromePolicy.kt` | Políticas administradas de Chrome (SafeSearch, sin incógnito, DoH off, URLBlocklist/URLAllowlist). |
| `mdm/AssistantBlockPolicy.kt` | Bloqueo Capa 3 de Asistente / Gemini / Circle to Search / Lens / Bixby. |
| `mdm/SpotifyMediaPolicy.kt`, `MapsMediaPolicy.kt`, `ShopAppsNoImagesPolicy.kt` | Filtros DNS independientes para Spotify (portadas/Canvas), Google Maps (fotos/Street View), SHEIN y AliExpress. |
| `mdm/WhatsAppPolicy.kt`, `WhatsAppGroupLinkPolicy.kt`, `WhatsAppMediaPolicy.kt`, `WhatsAppVideoPolicy.kt`, `WhatsAppMediaCleaner.kt`, `VideoViewStubInstaller.kt` | Bloqueo de Estados/Canales, enlaces de grupos, media/video/GIF, limpieza de carpetas multimedia y stub opcional de visor de video (`ui/stub/VideoViewStubActivity.kt`). |
| `mdm/EmbeddedBrowserDetector.kt`, `WebViewPolicy.kt`, `WebViewBlockManager.kt`, `GoogleVerificationPolicy.kt`, `GoogleAccountWebPolicy.kt`, `CaptivePortalPolicy.kt`, `GeminiMessagesPolicy.kt`, `PhotoPickerPolicy.kt` | Detección estructural de navegadores embebidos, microvisor confinado de verificaciones Google, portal cautivo y protecciones Capa 3. |
| `mdm/WatermarkConfig.kt` + `service/WatermarkService.kt` | Marca de agua configurable (3 estilos, 4 esquinas, opacidad 15–100 %, aviso rojo si está suspendido). |
| `mdm/WhitelistCatalog.kt`, `WhitelistManager.kt`, `WhitelistCatalogIo.kt`, `WhitelistBackupStore.kt` | Lista blanca local por dispositivo, import/export y respaldos locales. |
| `mdm/AndroidAutoStubs.kt`, `AndroidAutoStubInstaller.kt` | Soporte opcional de stubs vacíos para Android Auto. |
| `mdm/DeviceRelease.kt` | Liberación ordenada de Device Owner (des-ocultar/des-suspender, limpiar restricciones, parar servicios, `clearDeviceOwnerApp`). |
| `dns/DomainRuleManager.kt`, `DomainRuleTrie.kt`, `DomainRuleEngine.kt`, `DomainSafety.kt`, `DnsActivityBuffer.kt` | Motor de reglas DNS local con normalización `Locale.ROOT`. |
| `service/MikudVpnService.kt`, `util/NetworkForwarder.kt`, `DnsPacketParser.kt`, `IpPacketParser.kt` | VPN local (túnel dividido DNS o túnel completo para Perfil 1/2), CGNAT y reintentos upstream. |
| `service/MikudAccessibilityService.kt`, `service/BlockOverlayManager.kt` | Capa 3, portal cautivo `<img>` en canvas único y pantalla negra solo en actualizaciones automatizadas. |
| `service/WatchdogForegroundService.kt`, `worker/WatchdogWorker.kt`, `receiver/BootReceiver.kt`, `receiver/ReviveReceiver.kt`, `util/BootGate.kt`, `util/AccessibilityEnforcer.kt`, `util/AccessibilityZombieHealer.kt` | Vigilancia, Direct Boot, arranque protegido y autorreparación de accesibilidad zombi. |
| `security/PinManager.kt`, `PinGatePolicy.kt`, `SessionManager.kt` | PIN local **PBKDF2-HMAC-SHA256 (120 000 iteraciones)** con bloqueo resistente a cambio de hora/reinicio. |
| `security/SosRelease.kt` + `util/QrEncoder.kt` + `ui/verification/GoogleQrScanner.kt` | Liberación de emergencia offline **Ed25519** (`MIKUD-SOS-v1`, desafío `MSOS1C:` → respuesta `MSOS1R:`), un solo uso y atada al equipo (`SHA-256(ANDROID_ID)`). Sin contraseña maestra compartida. |
| `update/HageziListManager.kt`, `GitHubReleaseChecker.kt`, `ReleaseVersion.kt` | Actualización opt-in de listas HaGeZi por categoría y comprobación opcional de releases si `MIKUD_UPDATE_REPO` no está vacío. |
| `provisioning/` | Alta por QR, ADB inalámbrico sin PC (Android 11+: TLS 1.3 + SPAKE2 + `A_STLS`), ADB TCP local, root y `RomAutoEnroll`. |
| `diag/*` | Diagnóstico local (sin subida remota): `DiagLog`, `DiagStore`, `DiagSanitizer`, `DiagCollector`, `DiagExits`, `AnrTraceHead`. |
| `ui/*` | Compose Material You (M3) bilingüe HE/EN (`MikudTheme`, `MikudComponents`, `LoginActivity`, `SetupPinActivity`, `DashboardActivity`, `HomeTabContent`, `AppsTabContent`, `FiltersTabContent`, `SystemTabContent`, `ProfilesCard`, `PlayStoreModeGroup`, `WhitelistTabContent`, `EmergencyActivity`, `GoogleVerificationActivity`, `BlockAccessibilityActivity`, `MultimediaProvisioningDialog`). |

### Sitio estático, herramientas y CI/CD

| Ruta | Qué es |
|---|---|
| `docs/index.html` + `docs/js/{main.js,qr.js,lang-early.js}` | Sitio público bilingüe HE/EN (GitHub Pages en `https://locksuite.github.io/Mikud/`): descarga directa de `mikud.apk` (`./installer/downloads/mikud.apk`), guía de 4 métodos, generador QR offline (`provisioning-qr.svg`) y hashes SHA-256 del APK y del certificado. |
| `docs/installer/` | Instalador WebADB 100 % local en Chrome/Edge (`https://locksuite.github.io/Mikud/installer/`, HE/EN): flujo connect-first con precarga automática y fallbacks (`./downloads/mikud.apk` → Pages → jsDelivr → GitHub Raw), botón de descarga directa, detección en vivo de cuentas/usuarios, guías OEM, polling cada 3 s y sección colapsable para APK local/manual. |
| `docs/installer/downloads/mikud.apk` | Copia oficial firmada del release `v1.0.0` (`5,682,121 B`, permitida explícitamente en `.gitignore`) para descarga directa y WebADB same-origin sin CORS. **En cada release futuro, actualizar este archivo junto con `#sha256`, `packageChecksum` y `provisioning-qr.svg`.** |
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
  - SHA-256 del APK oficial `v1.0.0` (`docs/installer/downloads/mikud.apk` y GitHub Release `v1.0.0`, `5,682,121 B`): `480c7fea3a491fa32661b65232b557857c0095b272e9c74a471392f3e93ee8e8`
  - `PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM`: `SAx_6jpJH6MmYbZSMrVXhXwAlbJy6cdKRxOS8-k-6Og`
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

---

## C. BITÁCORA — última sesión conocida

*(Se reemplaza en cada cierre de sesión, no se acumula.)*

**29/12 — Rediseño completo de UI/UX a Google Material You (M3 Expressive).**

- Se rediseñaron todas las pantallas de `app/src/main/java/org/mikud/app/ui/` inspiradas en la Opción 1 (Google Material You), manteniendo 100 % de la lógica, contratos públicos y nombres reales de dominio, sin tocar ningún archivo de backend (`mdm/`, `service/`, `dns/`, `security/`, `provisioning/`, `receiver/`, `update/`, `util/`, `worker/`, `widget/`, `diag/`, `AndroidManifest.xml`).
- Tema claro por defecto (`#F4F8F7` / `#006874`) con modo oscuro a juego (`#0E1415` / `#4FD8EB`) en `MikudTheme.kt` y actualización de `themes.xml`. Se crearon componentes reutilizables M3 en `MikudComponents.kt` (`MikudCard`, `MikudTonalCard`, `MikudSectionHeader`, `MikudIconBadge`, `MikudBrandBadge`, `MikudStatusPill`, `MikudSearchField`, `MikudSwitchRow`, `MikudNavRow`, `MikudSegmentedBar`, `MikudExpandableGroupCard`, `MikudPinDots`, `MikudPinKeypad`).
- Dashboard modularizado en **4 destinos de navegación inferior** (`DashboardActivity.kt` + `HomeTabContent.kt`, `AppsTabContent.kt`, `FiltersTabContent.kt`, `SystemTabContent.kt`) junto con el rediseño de `ProfilesCard.kt`, `PlayStoreModeGroup.kt`, `WhitelistTabContent.kt`, `SetupPinActivity.kt`, `LoginActivity.kt`, `GoogleQrScanner.kt`, `EmergencyActivity.kt`, `BlockAccessibilityActivity.kt` y `MultimediaProvisioningDialog.kt`.
- **Bugs corregidos en el camino:**
  - `DashboardActivity.setContent` ahora envuelve correctamente el árbol en `MikudM3Theme { ... }` para que el cambio claro/oscuro aplique en vivo.
  - `whatsappBlockVideoGif` (`MANAGE_EXTERNAL_STORAGE`) y los launchers SAF de perfiles/respaldos ahora marcan `DashboardActivity.isLaunchingInternalFlow = true` para evitar cierres de sesión inesperados al volver de Settings/selector de archivos.
  - En `MultimediaProvisioningDialog.kt`, la alerta de restauración pendiente de cuentas pasó de texto `mk.ink` sobre `mk.danger` sólido a `mk.dangerSoft` + `mk.dangerText` (contraste legible en ambos temas).
  - Se usaron íconos `Icons.AutoMirrored.Rounded.*` en `Chat` y `OpenInNew` para RTL correcto en hebreo, y se ajustó el contraste del escáner QR en modo claro.
- **Strings:** paridad exacta verificada entre `values/`, `values-he/` y `values-iw/` (`strings_ui.xml`) y nuevas claves mínimas en `values-en/strings_ui.xml` (+ descripción actualizada `ui_profiles_explain` con los 3 perfiles).
- **Verificado localmente:** 124/124 llamadas originales a `policyManager` preservadas (+4 nuevas en Home/Perfiles), `:app:testDebugUnitTest` y `:app:assembleDebug` en verde (`BUILD SUCCESSFUL`). Queda pendiente prueba visual/funcional en equipo físico (`B.9`, además de `B.2`–`B.8`).
