package org.mikud.app.update

import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import org.mikud.app.BuildConfig
import org.mikud.app.diag.DiagLog
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.receiver.PackageInstallStatusReceiver
import org.mikud.app.util.InstallAccessWindow
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * In-app self-updater for Mikud (`org.mikud.app`).
 *
 * Strictly administrator-initiated from inside the PIN-protected Dashboard (`SystemTabContent`):
 * - Checks GitHub Releases (`releases/latest`) for the configured [BuildConfig.MIKUD_UPDATE_REPO].
 * - Downloads `mikud.apk` and `mikud.apk.sha256` ONLY from trusted HTTPS hosts with manual
 *   redirect validation (`instanceFollowRedirects = false`).
 * - Verifies ZIP magic, SHA-256 checksum (fail-closed when the release provides `.sha256`),
 *   package name, exact signing certificate match, and non-downgrade `versionCode`.
 * - Installs silently via `PackageInstaller` when running as Device Owner (opening
 *   [InstallAccessWindow] first), or triggers Android's confirmation prompt via
 *   [PackageInstallStatusReceiver] (`STATUS_PENDING_USER_ACTION`) when not Device Owner.
 * - Also supports offline updates from a local `.apk` [Uri] with the exact same verification.
 */
object MikudSelfUpdater {

    private const val TAG = "self-update"
    private const val ASSET_APK = "mikud.apk"
    private const val ASSET_SHA256 = "mikud.apk.sha256"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_JSON_BYTES = 256 * 1024
    private const val MAX_SHA_BYTES = 4 * 1024
    private const val MAX_APK_BYTES = 64L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5
    private const val TEMP_REMOTE_APK = "mikud_self_update.apk"
    private const val TEMP_LOCAL_APK = "mikud_local_update.apk"

    private val TRUSTED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
        "locksuite.github.io",
    )

    private val SHA256_HEX_REGEX = Regex("""^[0-9a-fA-F]{64}$""")
    private val SHA256_LEADING_REGEX = Regex("""^([0-9a-fA-F]{64})(?:\s+.*)?$""")

    data class ReleaseInfo(
        val tag: String,
        val apkUrl: String,
        val apkSize: Long,
        val sha256Url: String?,
    )

    sealed class CheckResult {
        data object NotConfigured : CheckResult()
        data class UpToDate(val currentVersion: String, val latestTag: String) : CheckResult()
        data class UpdateAvailable(val currentVersion: String, val release: ReleaseInfo) : CheckResult()
        data class Error(val detail: String) : CheckResult()
    }

    enum class InstallStage { DOWNLOADING, VERIFYING, INSTALLING }

    enum class ErrorKind {
        WRONG_PACKAGE,
        SIGNATURE_MISMATCH,
        DOWNGRADE,
        SHA256_MISMATCH,
        INVALID_APK,
        NETWORK,
        INSTALL_FAILED,
    }

    sealed class InstallResult {
        data object Committed : InstallResult()
        data class Error(val kind: ErrorKind, val detail: String = "") : InstallResult()
    }

    sealed class VerifyOutcome {
        data object Ok : VerifyOutcome()
        data object WrongPackage : VerifyOutcome()
        data object SignatureMismatch : VerifyOutcome()
        data object DowngradeNotAllowed : VerifyOutcome()
    }

    // ── Pure helpers (unit-tested) ──────────────────────────────────────────────────────────

    fun isTrustedDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (uri.userInfo != null) return false
            val host = uri.host?.lowercase() ?: return false
            host in TRUSTED_HOSTS
        } catch (_: Throwable) {
            false
        }
    }

    fun parseSha256Asset(content: String): String? {
        val firstLine = content.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
            ?: return null
        val match = SHA256_LEADING_REGEX.matchEntire(firstLine) ?: return null
        val hex = match.groupValues[1].lowercase()
        return if (SHA256_HEX_REGEX.matches(hex)) hex else null
    }

    fun parseReleaseJson(jsonText: String): ReleaseInfo? {
        return try {
            @Suppress("UNCHECKED_CAST")
            val root = MiniJsonParser(jsonText).parseValue() as? Map<String, Any?> ?: return null
            val tag = (root["tag_name"] as? String)?.trim().orEmpty()
            if (tag.isEmpty() || ReleaseVersion.parse(tag) == null) return null
            val assets = root["assets"] as? List<*> ?: return null
            var apkUrl: String? = null
            var apkSize = 0L
            var shaUrl: String? = null
            for (rawAsset in assets) {
                val asset = rawAsset as? Map<*, *> ?: continue
                val name = (asset["name"] as? String)?.trim().orEmpty()
                val downloadUrl = (asset["browser_download_url"] as? String)?.trim().orEmpty()
                if (name.equals(ASSET_APK, ignoreCase = true)) {
                    if (!isTrustedDownloadUrl(downloadUrl)) return null
                    apkUrl = downloadUrl
                    apkSize = (asset["size"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                } else if (name.equals(ASSET_SHA256, ignoreCase = true)) {
                    if (!isTrustedDownloadUrl(downloadUrl)) return null
                    shaUrl = downloadUrl
                }
            }
            val validApkUrl = apkUrl ?: return null
            ReleaseInfo(tag = tag, apkUrl = validApkUrl, apkSize = apkSize, sha256Url = shaUrl)
        } catch (_: Throwable) {
            null
        }
    }

    /** Tiny strict JSON parser for GitHub Releases API responses (no Android stub dependency). */
    private class MiniJsonParser(private val s: String) {
        private var i = 0

        fun parseValue(): Any? {
            skipWs()
            if (i >= s.length) throw IllegalArgumentException("Unexpected EOF")
            return when (s[i]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> expect("true", true)
                'f' -> expect("false", false)
                'n' -> expect("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected char at $i")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            i++ // '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek('}')) { i++; return map }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                if (!consume(':')) throw IllegalArgumentException("Expected ':'")
                val value = parseValue()
                map[key] = value
                skipWs()
                if (consume('}')) return map
                if (!consume(',')) throw IllegalArgumentException("Expected ',' or '}'")
            }
        }

        private fun parseArray(): List<Any?> {
            i++ // '['
            val list = ArrayList<Any?>()
            skipWs()
            if (peek(']')) { i++; return list }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (consume(']')) return list
                if (!consume(',')) throw IllegalArgumentException("Expected ',' or ']'")
            }
        }

        private fun parseString(): String {
            if (!consume('"')) throw IllegalArgumentException("Expected '\"'")
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    if (i >= s.length) throw IllegalArgumentException("Bad escape")
                    when (val esc = s[i++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 > s.length) throw IllegalArgumentException("Bad unicode")
                            sb.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> throw IllegalArgumentException("Unknown escape: $esc")
                    }
                } else {
                    sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = i
            if (peek('-')) i++
            while (i < s.length && s[i] in '0'..'9') i++
            var isFloat = false
            if (peek('.')) { isFloat = true; i++; while (i < s.length && s[i] in '0'..'9') i++ }
            if (peek('e') || peek('E')) {
                isFloat = true; i++
                if (peek('+') || peek('-')) i++
                while (i < s.length && s[i] in '0'..'9') i++
            }
            val token = s.substring(start, i)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun expect(lit: String, value: Any?): Any? {
            if (!s.startsWith(lit, i)) throw IllegalArgumentException("Expected $lit")
            i += lit.length
            return value
        }

        private fun skipWs() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        private fun peek(c: Char): Boolean = i < s.length && s[i] == c
        private fun consume(c: Char): Boolean = if (peek(c)) { i++; true } else false
    }

    fun verifyApkMetadata(
        installedPackage: String,
        installedVersionCode: Long,
        installedCertSha256s: Set<String>,
        candidatePackage: String?,
        candidateVersionCode: Long,
        candidateCertSha256s: Set<String>,
    ): VerifyOutcome {
        if (candidatePackage.isNullOrBlank() || candidatePackage != installedPackage) {
            return VerifyOutcome.WrongPackage
        }
        val expectedNorm = installedCertSha256s.map { it.lowercase() }.filter { it.isNotBlank() }.toSet()
        val actualNorm = candidateCertSha256s.map { it.lowercase() }.filter { it.isNotBlank() }.toSet()
        if (expectedNorm.isEmpty() || actualNorm != expectedNorm) {
            return VerifyOutcome.SignatureMismatch
        }
        if (candidateVersionCode < installedVersionCode) {
            return VerifyOutcome.DowngradeNotAllowed
        }
        return VerifyOutcome.Ok
    }

    // ── Network & PackageInstaller operations (call on Dispatchers.IO) ──────────────────────

    fun checkForUpdate(context: Context): CheckResult {
        val ctx = context.applicationContext
        val repo = GitHubReleaseChecker.configuredRepo() ?: return CheckResult.NotConfigured
        val currentVersion = installedVersionName(ctx)
        return try {
            val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
            val conn = openHttpsWithRedirects(
                initialUrl = apiUrl,
                allowedHosts = setOf("api.github.com"),
                accept = "application/vnd.github+json",
            )
            val body = try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    return CheckResult.Error("HTTP ${conn.responseCode}")
                }
                readBoundedBytes(conn, MAX_JSON_BYTES)
            } finally {
                try { conn.disconnect() } catch (_: Throwable) {}
            }
            val release = parseReleaseJson(String(body, Charsets.UTF_8))
                ?: return CheckResult.Error("invalid_release")
            GitHubReleaseChecker.recordLastSeenTag(ctx, release.tag)
            if (ReleaseVersion.isNewer(release.tag, currentVersion)) {
                CheckResult.UpdateAvailable(currentVersion = currentVersion, release = release)
            } else {
                CheckResult.UpToDate(currentVersion = currentVersion, latestTag = release.tag)
            }
        } catch (t: Throwable) {
            DiagLog.w(TAG, "Update check failed: ${t.message}")
            CheckResult.Error(t.message ?: t.javaClass.simpleName)
        }
    }

    fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (stage: InstallStage, percent: Int) -> Unit,
    ): InstallResult {
        val ctx = context.applicationContext
        if (!isTrustedDownloadUrl(release.apkUrl)) {
            return InstallResult.Error(ErrorKind.NETWORK, "untrusted_url")
        }
        val expectedSha256: String? = if (!release.sha256Url.isNullOrBlank()) {
            if (!isTrustedDownloadUrl(release.sha256Url)) {
                return InstallResult.Error(ErrorKind.SHA256_MISMATCH, "untrusted_sha_url")
            }
            try {
                onProgress(InstallStage.DOWNLOADING, 0)
                val shaConn = openHttpsWithRedirects(
                    initialUrl = release.sha256Url,
                    allowedHosts = TRUSTED_HOSTS,
                    accept = "text/plain,*/*",
                )
                val shaBytes = try {
                    if (shaConn.responseCode != HttpURLConnection.HTTP_OK) {
                        return InstallResult.Error(ErrorKind.SHA256_MISMATCH, "sha_http_${shaConn.responseCode}")
                    }
                    readBoundedBytes(shaConn, MAX_SHA_BYTES)
                } finally {
                    try { shaConn.disconnect() } catch (_: Throwable) {}
                }
                parseSha256Asset(String(shaBytes, Charsets.UTF_8))
                    ?: return InstallResult.Error(ErrorKind.SHA256_MISMATCH, "sha_parse_failed")
            } catch (t: Throwable) {
                return InstallResult.Error(ErrorKind.SHA256_MISMATCH, t.message ?: "sha_fetch_failed")
            }
        } else {
            null
        }

        val tempApk = File(ctx.cacheDir, TEMP_REMOTE_APK)
        return try {
            val apkConn = openHttpsWithRedirects(
                initialUrl = release.apkUrl,
                allowedHosts = TRUSTED_HOSTS,
                accept = "application/vnd.android.package-archive,application/octet-stream,*/*",
            )
            val downloadedSha = try {
                if (apkConn.responseCode != HttpURLConnection.HTTP_OK) {
                    return InstallResult.Error(ErrorKind.NETWORK, "HTTP ${apkConn.responseCode}")
                }
                val contentLength = apkConn.contentLengthLong.takeIf { it > 0L } ?: release.apkSize
                if (contentLength > MAX_APK_BYTES) {
                    return InstallResult.Error(ErrorKind.INVALID_APK, "too_large")
                }
                val md = MessageDigest.getInstance("SHA-256")
                var total = 0L
                var lastPct = -1
                apkConn.inputStream.use { input ->
                    FileOutputStream(tempApk).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_APK_BYTES) {
                                return InstallResult.Error(ErrorKind.INVALID_APK, "too_large")
                            }
                            md.update(buf, 0, n)
                            out.write(buf, 0, n)
                            if (contentLength > 0L) {
                                val pct = ((total * 95L) / contentLength).toInt().coerceIn(0, 95)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(InstallStage.DOWNLOADING, pct)
                                }
                            }
                        }
                    }
                }
                md.digest().toHexLower()
            } finally {
                try { apkConn.disconnect() } catch (_: Throwable) {}
            }

            onProgress(InstallStage.VERIFYING, 96)
            if (!hasZipMagic(tempApk)) {
                return InstallResult.Error(ErrorKind.INVALID_APK, "not_zip")
            }
            if (expectedSha256 != null && downloadedSha != expectedSha256) {
                DiagLog.w(TAG, "Self-update SHA-256 mismatch (expected=$expectedSha256, got=$downloadedSha)")
                return InstallResult.Error(ErrorKind.SHA256_MISMATCH)
            }
            verifyAndInstallLocalApk(ctx, tempApk, onProgress)
        } catch (t: Throwable) {
            DiagLog.w(TAG, "Self-update download failed: ${t.message}")
            InstallResult.Error(ErrorKind.NETWORK, t.message ?: t.javaClass.simpleName)
        } finally {
            try { tempApk.delete() } catch (_: Throwable) {}
        }
    }

    fun installFromUri(
        context: Context,
        uri: Uri,
        onProgress: (stage: InstallStage, percent: Int) -> Unit,
    ): InstallResult {
        val ctx = context.applicationContext
        val tempApk = File(ctx.cacheDir, TEMP_LOCAL_APK)
        return try {
            onProgress(InstallStage.VERIFYING, 15)
            val inputStream = ctx.contentResolver.openInputStream(uri)
                ?: return InstallResult.Error(ErrorKind.INVALID_APK, "unreadable_uri")
            var total = 0L
            inputStream.use { input ->
                FileOutputStream(tempApk).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_APK_BYTES) {
                            return InstallResult.Error(ErrorKind.INVALID_APK, "too_large")
                        }
                        out.write(buf, 0, n)
                    }
                }
            }
            if (total <= 0L || !hasZipMagic(tempApk)) {
                return InstallResult.Error(ErrorKind.INVALID_APK, "not_zip")
            }
            onProgress(InstallStage.VERIFYING, 65)
            verifyAndInstallLocalApk(ctx, tempApk, onProgress)
        } catch (t: Throwable) {
            DiagLog.w(TAG, "Local APK update failed: ${t.message}")
            InstallResult.Error(ErrorKind.INVALID_APK, t.message ?: t.javaClass.simpleName)
        } finally {
            try { tempApk.delete() } catch (_: Throwable) {}
        }
    }

    private fun verifyAndInstallLocalApk(
        ctx: Context,
        apkFile: File,
        onProgress: (stage: InstallStage, percent: Int) -> Unit,
    ): InstallResult {
        val pm = ctx.packageManager
        val installedInfo = getPackageInfoWithCerts(pm, ctx.packageName)
            ?: return InstallResult.Error(ErrorKind.INSTALL_FAILED, "installed_info_missing")
        val archiveInfo = getArchiveInfoWithCerts(pm, apkFile.absolutePath)
            ?: return InstallResult.Error(ErrorKind.INVALID_APK, "archive_parse_failed")

        val outcome = verifyApkMetadata(
            installedPackage = ctx.packageName,
            installedVersionCode = versionCodeOf(installedInfo),
            installedCertSha256s = certSha256sOf(installedInfo),
            candidatePackage = archiveInfo.packageName,
            candidateVersionCode = versionCodeOf(archiveInfo),
            candidateCertSha256s = certSha256sOf(archiveInfo),
        )
        when (outcome) {
            VerifyOutcome.WrongPackage -> return InstallResult.Error(ErrorKind.WRONG_PACKAGE)
            VerifyOutcome.SignatureMismatch -> return InstallResult.Error(ErrorKind.SIGNATURE_MISMATCH)
            VerifyOutcome.DowngradeNotAllowed -> return InstallResult.Error(ErrorKind.DOWNGRADE)
            VerifyOutcome.Ok -> Unit
        }

        onProgress(InstallStage.INSTALLING, 98)
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val isDo = dpm != null && dpm.isDeviceOwnerApp(ctx.packageName)
        var prepared = false
        var committed = false
        var session: PackageInstaller.Session? = null
        try {
            if (isDo) {
                if (!InstallAccessWindow.prepareTemporaryInstallAccess(ctx)) {
                    return InstallResult.Error(ErrorKind.INSTALL_FAILED, "install_window_failed")
                }
                prepared = true
            }
            val installer = pm.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(ctx.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val sessionId = installer.createSession(params)
            session = installer.openSession(sessionId)
            session.openWrite("base.apk", 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input -> input.copyTo(out, 65536) }
                session.fsync(out)
            }
            val statusIntent = Intent(ctx, PackageInstallStatusReceiver::class.java).apply {
                putExtra(PackageInstallStatusReceiver.EXTRA_LS_PACKAGE, ctx.packageName)
                putExtra(PackageInstallStatusReceiver.EXTRA_SILENT, false)
                putExtra(PackageInstallStatusReceiver.EXTRA_SELF_UPDATE, true)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pending = PendingIntent.getBroadcast(ctx, sessionId, statusIntent, flags)
            session.commit(pending.intentSender)
            committed = true
            onProgress(InstallStage.INSTALLING, 100)
            DiagLog.i(TAG, "Self-update session committed (isDO=$isDo, size=${apkFile.length()})")
            return InstallResult.Committed
        } catch (t: Throwable) {
            DiagLog.e(TAG, "Self-update commit failed: ${t.message}")
            if (prepared && !committed) {
                try { PolicyManager(ctx).restoreInstallRestrictions() } catch (_: Throwable) {}
            }
            return InstallResult.Error(ErrorKind.INSTALL_FAILED, t.message ?: t.javaClass.simpleName)
        } finally {
            if (!committed) {
                try { session?.abandon() } catch (_: Throwable) {}
            }
            try { session?.close() } catch (_: Throwable) {}
        }
    }

    // ── Internal helpers ────────────────────────────────────────────────────────────────────

    private fun openHttpsWithRedirects(
        initialUrl: String,
        allowedHosts: Set<String>,
        accept: String,
    ): HttpURLConnection {
        var current = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            val uri = URI(current)
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.userInfo != null) {
                throw SecurityException("Untrusted URL scheme or userInfo")
            }
            val host = uri.host?.lowercase() ?: throw SecurityException("Missing host")
            if (host !in allowedHosts) {
                throw SecurityException("Untrusted host: $host")
            }
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "Mikud-Android/${BuildConfig.VERSION_NAME}")
            }
            if (conn !is HttpsURLConnection) {
                conn.disconnect()
                throw SecurityException("HTTPS required")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw SecurityException("Redirect missing Location")
                current = uri.resolve(loc).toString()
                continue
            }
            return conn
        }
        throw SecurityException("Too many redirects")
    }

    private fun readBoundedBytes(conn: HttpURLConnection, maxBytes: Int): ByteArray {
        return conn.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) throw IllegalStateException("Response exceeds max size")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    private fun hasZipMagic(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        val magic = ByteArray(4)
        FileInputStream(file).use { input ->
            if (input.read(magic) != 4) return false
        }
        return magic[0] == 0x50.toByte() &&
            magic[1] == 0x4B.toByte() &&
            magic[2] == 0x03.toByte() &&
            magic[3] == 0x04.toByte()
    }

    private fun installedVersionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
    } catch (_: Throwable) {
        BuildConfig.VERSION_NAME
    }

    private fun certFlag(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    private fun getPackageInfoWithCerts(pm: PackageManager, pkg: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(certFlag().toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkg, certFlag())
        }
    } catch (_: Throwable) {
        null
    }

    private fun getArchiveInfoWithCerts(pm: PackageManager, path: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(certFlag().toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, certFlag())
        }
    } catch (_: Throwable) {
        null
    }

    private fun versionCodeOf(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }

    private fun certSha256sOf(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        return sigs.map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).toHexLower()
        }.toSet()
    }

    private fun ByteArray.toHexLower(): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}
