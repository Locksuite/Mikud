package org.mikud.app.store

import android.content.Context
import android.os.Build
import android.util.Log
import org.mikud.app.store.PublicStorePolicy.MirrorSource
import org.mikud.app.store.PublicStorePolicy.RemoteAppRelease
import org.mikud.app.util.PrefsHelper
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/**
 * HTTPS client querying independent public third-party APK mirrors in priority order:
 *   1. APKPure (`tapi.pureapk.com` -> fallback `d.apkpure.*` redirect to `*.winudf.com`)
 *   2. F-Droid (`f-droid.org`)
 *   3. IzzyOnDroid (`apt.izzysoft.de`)
 *   4. Aptoide (`ws75.aptoide.com` with strict TRUSTED/ARM/age checks)
 *
 * Also fetches verified public app icon URLs & icon bytes for the Storefront UI.
 *
 * Security invariants:
 *  - `instanceFollowRedirects = false`; every redirect hop is re-validated against the allowlist.
 *  - Only HTTPS on port 443 without userinfo is allowed.
 *  - HTML responses are rejected; APK downloads capped at 512 MB; icons capped at 512 KB.
 *  - SHA-256 (APKPure) or MD5 (Aptoide) digests are verified whenever supplied by the mirror.
 */
object PublicStoreClient {

    private const val TAG = "PublicStoreClient"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val ICON_CONNECT_TIMEOUT_MS = 6_000
    private const val ICON_READ_TIMEOUT_MS = 8_000
    private const val DOWNLOAD_READ_TIMEOUT_MS = 60_000
    private const val MAX_JSON_BYTES = 4 * 1024 * 1024
    private const val MAX_REDIRECTS = 5

    private fun prefs(context: Context) = PrefsHelper.getMdmPrefs(context.applicationContext)

    fun readCachedRelease(context: Context, packageName: String): RemoteAppRelease? {
        val raw = prefs(context).getString(PublicStorePolicy.PREF_META_CACHE_PREFIX + packageName, null)
            ?: return null
        val obj = MiniJson.parseObject(raw) ?: return null
        val savedAt = MiniJson.long(obj, "savedAt") ?: return null
        if (System.currentTimeMillis() - savedAt !in 0..PublicStorePolicy.META_CACHE_TTL_MS) return null
        val source = MirrorSource.fromId(MiniJson.str(obj, "source")) ?: return null
        val url = MiniJson.str(obj, "downloadUrl") ?: return null
        if (!PublicStorePolicy.validateHttpsUrl(url)) return null
        val vc = MiniJson.long(obj, "versionCode") ?: 0L
        val starsRaw = obj["reviewStars"]
        val stars = when (starsRaw) {
            is Number -> starsRaw.toDouble()
            is String -> starsRaw.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }.let { if (it.isFinite() && it >= 0.0) it.coerceAtMost(5.0) else 0.0 }
        return RemoteAppRelease(
            packageName = packageName,
            versionCode = vc,
            versionName = MiniJson.str(obj, "versionName").orEmpty(),
            downloadUrl = url,
            fileSize = MiniJson.long(obj, "fileSize") ?: 0L,
            sha256Hex = MiniJson.str(obj, "sha256").orEmpty(),
            md5Hex = MiniJson.str(obj, "md5").orEmpty(),
            source = source,
            via = MiniJson.str(obj, "via").orEmpty(),
            isBundle = MiniJson.bool(obj, "isBundle") == true,
            label = MiniJson.str(obj, "label").orEmpty(),
            iconUrl = MiniJson.str(obj, "iconUrl").orEmpty().takeIf { PublicStorePolicy.validateIconUrl(it) }.orEmpty(),
            developer = MiniJson.str(obj, "developer").orEmpty(),
            descriptionShort = MiniJson.str(obj, "descriptionShort").orEmpty(),
            reviewStars = stars
        )
    }

    private fun saveCachedRelease(context: Context, release: RemoteAppRelease) {
        if (release.extraSplits.isNotEmpty()) return // Avoid caching ephemeral multi-split URLs long-term
        fun esc(s: String): String = s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", " ")
            .replace("\r", " ")
        val json = """{"savedAt":${System.currentTimeMillis()},"source":"${release.source.id}","via":"${esc(release.via)}","versionCode":${release.versionCode},"versionName":"${esc(release.versionName)}","downloadUrl":"${esc(release.downloadUrl)}","fileSize":${release.fileSize},"sha256":"${esc(release.sha256Hex)}","md5":"${esc(release.md5Hex)}","isBundle":${release.isBundle},"label":"${esc(release.label)}","iconUrl":"${esc(release.iconUrl)}","developer":"${esc(release.developer)}","descriptionShort":"${esc(release.descriptionShort.take(180))}","reviewStars":${release.reviewStars}}"""
        prefs(context).edit()
            .putString(PublicStorePolicy.PREF_META_CACHE_PREFIX + release.packageName, json)
            .apply()
    }

    /**
     * Resolves the latest safe release for [packageName] from public mirrors.
     */
    fun probeLatest(
        context: Context,
        packageName: String,
        forceRefresh: Boolean = false
    ): RemoteAppRelease? {
        if (!forceRefresh) {
            readCachedRelease(context, packageName)?.let { return it }
        }
        val abis = try {
            Build.SUPPORTED_ABIS?.toList().orEmpty()
        } catch (_: Throwable) {
            listOf("arm64-v8a", "armeabi-v7a")
        }
        val sdk = Build.VERSION.SDK_INT

        // 1. APKPure (tapi JSON first, then redirect fallback)
        probeApkPure(packageName, abis, sdk)?.let {
            saveCachedRelease(context, it)
            return it
        }
        // 2. F-Droid
        probeFdroidRepo(packageName, "https://f-droid.org", MirrorSource.FDROID)?.let {
            saveCachedRelease(context, it)
            return it
        }
        // 3. IzzyOnDroid
        probeFdroidRepo(packageName, "https://apt.izzysoft.de/fdroid", MirrorSource.IZZYONDROID)?.let {
            saveCachedRelease(context, it)
            return it
        }
        // 4. Aptoide (strict TRUSTED + ARM + < 3 yr)
        probeAptoide(packageName, abis)?.let {
            saveCachedRelease(context, it)
            return it
        }
        return null
    }

    /**
     * Fast public-mirror lookup returning an allowlisted HTTPS icon URL for [packageName].
     * Uses cached metadata first, then Aptoide getMeta (~50 ms), then APKPure tapi, then F-Droid/IzzyOnDroid.
     */
    fun fetchIconUrlFromPublicMirrors(context: Context, packageName: String): String? {
        readCachedRelease(context, packageName)?.iconUrl?.takeIf { it.isNotBlank() }?.let { return it }

        // 1. Aptoide getMeta (fast, broad coverage including Israeli banking/transit apps)
        try {
            val body = fetchText(
                PublicStorePolicy.buildAptoideGetMetaUrl(packageName),
                PublicStorePolicy.APTOIDE_HOSTS,
                mapOf("User-Agent" to PublicStorePolicy.ANDROID_BROWSER_UA, "Accept" to "application/json"),
                connectTimeoutMs = ICON_CONNECT_TIMEOUT_MS,
                readTimeoutMs = ICON_READ_TIMEOUT_MS
            )
            PublicStorePolicy.parseAptoideIconUrl(body)?.let { return it }
        } catch (_: Throwable) { }

        // 2. APKPure tapi JSON (also caches release metadata if valid)
        try {
            val abis = try { Build.SUPPORTED_ABIS?.toList().orEmpty() } catch (_: Throwable) { listOf("arm64-v8a", "armeabi-v7a") }
            val sdk = Build.VERSION.SDK_INT
            val url = PublicStorePolicy.buildApkPureTapiUrl(packageName)
            val headers = mapOf(
                "User-Agent" to PublicStorePolicy.APKPURE_APP_UA,
                "user-agent-webview" to PublicStorePolicy.ANDROID_BROWSER_UA,
                "Accept" to "application/json",
                "ual-access-businessid" to "projecta",
                "ual-access-projecta" to PublicStorePolicy.buildApkPureTapiHeadersJson(abis, sdk)
            )
            val body = fetchText(
                url,
                PublicStorePolicy.APKPURE_HOSTS,
                headers,
                connectTimeoutMs = ICON_CONNECT_TIMEOUT_MS,
                readTimeoutMs = ICON_READ_TIMEOUT_MS
            )
            PublicStorePolicy.parseApkPureTapiJson(body, packageName, abis, sdk)?.let {
                saveCachedRelease(context, it)
                if (it.iconUrl.isNotBlank()) return it.iconUrl
            }
            PublicStorePolicy.parseApkPureTapiIconUrl(body)?.let { return it }
        } catch (_: Throwable) { }

        // 3. F-Droid / IzzyOnDroid static icon paths
        for (iconUrl in PublicStorePolicy.buildFdroidIconUrls(packageName)) {
            if (PublicStorePolicy.validateIconUrl(iconUrl)) {
                val probe = downloadIconBytes(iconUrl)
                if (probe != null && probe.isNotEmpty()) return iconUrl
            }
        }
        return null
    }

    /**
     * Searches Aptoide v7 for Android apps by display name or package keyword.
     * Results are filtered by [PublicStorePolicy.parseAptoideSearchJson] (no browsers, no
     * `NEVER_OFFERED` packages, and only allowlisted HTTPS icon URLs).
     */
    fun searchAppsByName(query: String, limit: Int = 20): List<PublicStorePolicy.SearchResult> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return try {
            val body = fetchText(
                PublicStorePolicy.buildAptoideSearchUrl(clean, limit),
                PublicStorePolicy.APTOIDE_HOSTS,
                mapOf("User-Agent" to PublicStorePolicy.ANDROID_BROWSER_UA, "Accept" to "application/json"),
                connectTimeoutMs = ICON_CONNECT_TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS
            )
            PublicStorePolicy.parseAptoideSearchJson(body, limit)
        } catch (t: Throwable) {
            Log.d(TAG, "Aptoide search failed for '$clean': ${t.message}")
            emptyList()
        }
    }

    /**
     * Downloads icon bytes from an allowlisted HTTPS mirror host (strict size cap, no HTML).
     */
    fun downloadIconBytes(url: String): ByteArray? {
        if (!PublicStorePolicy.validateIconUrl(url)) return null
        return try {
            val (conn, _) = followRedirects(
                url,
                "GET",
                PublicStorePolicy.ALLOWED_ICON_HOSTS,
                mapOf("User-Agent" to PublicStorePolicy.ANDROID_BROWSER_UA, "Accept" to "image/*"),
                connectTimeoutMs = ICON_CONNECT_TIMEOUT_MS,
                readTimeoutMs = ICON_READ_TIMEOUT_MS
            )
            try {
                if (conn.responseCode !in 200..299) return null
                val ct = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
                if (ct.contains("text/html")) return null
                if (conn.contentLengthLong > PublicStorePolicy.MAX_ICON_BYTES) return null
                conn.inputStream.use { input ->
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > PublicStorePolicy.MAX_ICON_BYTES) return null
                        baos.write(buf, 0, n)
                    }
                    val bytes = baos.toByteArray()
                    if (bytes.size < 64 || PublicStorePolicy.isHtmlLikeBytes(bytes, bytes.size)) null else bytes
                }
            } finally {
                try { conn.disconnect() } catch (_: Throwable) { }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun probeApkPure(
        pkg: String,
        abis: List<String>,
        sdk: Int
    ): RemoteAppRelease? {
        // 1a. APKPure tapi mobile JSON
        try {
            val url = PublicStorePolicy.buildApkPureTapiUrl(pkg)
            val headers = mapOf(
                "User-Agent" to PublicStorePolicy.APKPURE_APP_UA,
                "user-agent-webview" to PublicStorePolicy.ANDROID_BROWSER_UA,
                "Accept" to "application/json",
                "ual-access-businessid" to "projecta",
                "ual-access-projecta" to PublicStorePolicy.buildApkPureTapiHeadersJson(abis, sdk)
            )
            val body = fetchText(url, PublicStorePolicy.APKPURE_HOSTS, headers)
            PublicStorePolicy.parseApkPureTapiJson(body, pkg, abis, sdk)?.let { return it }
        } catch (e: Throwable) {
            Log.d(TAG, "APKPure tapi failed for $pkg: ${e.message}")
        }

        // 1b. APKPure redirector fallback (HEAD without downloading body)
        val headers = mapOf("User-Agent" to PublicStorePolicy.ANDROID_BROWSER_UA, "Accept" to "*/*")
        for (startUrl in PublicStorePolicy.buildApkPureRedirectUrls(pkg)) {
            try {
                val res = followRedirects(startUrl, "HEAD", PublicStorePolicy.APKPURE_HOSTS, headers)
                val conn = res.first
                val finalUrl = res.second
                try {
                    val ct = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
                    if (conn.responseCode in 200..299 && !ct.contains("text/html")) {
                        val cd = conn.getHeaderField("Content-Disposition")
                        val cl = conn.contentLengthLong.coerceAtLeast(0L)
                        PublicStorePolicy.parseApkPureRedirectUrl(finalUrl, pkg, cd, cl)?.let { return it }
                    }
                } finally {
                    try { conn.disconnect() } catch (_: Throwable) {}
                }
            } catch (e: Throwable) {
                Log.d(TAG, "APKPure redirect failed for $pkg ($startUrl): ${e.message}")
            }
        }
        return null
    }

    private fun probeFdroidRepo(pkg: String, baseUrl: String, source: MirrorSource): RemoteAppRelease? {
        return try {
            val apiUrl = if (source == MirrorSource.FDROID) {
                PublicStorePolicy.buildFdroidApiUrl(pkg)
            } else {
                PublicStorePolicy.buildIzzyApiUrl(pkg)
            }
            val body = fetchText(
                apiUrl,
                PublicStorePolicy.FDROID_HOSTS,
                mapOf("User-Agent" to PublicStorePolicy.ANDROID_BROWSER_UA, "Accept" to "application/json")
            )
            PublicStorePolicy.parseFdroidApiV1Json(body, baseUrl, source, pkg)
        } catch (e: Throwable) {
            Log.d(TAG, "${source.displayName} failed for $pkg: ${e.message}")
            null
        }
    }

    private fun probeAptoide(pkg: String, abis: List<String>): RemoteAppRelease? {
        val headers = mapOf("User-Agent" to PublicStorePolicy.ANDROID_BROWSER_UA, "Accept" to "application/json")
        try {
            val body = fetchText(PublicStorePolicy.buildAptoideGetMetaUrl(pkg), PublicStorePolicy.APTOIDE_HOSTS, headers)
            PublicStorePolicy.parseAptoideGetMetaJson(body, pkg, abis)?.let { return it }
        } catch (e: Throwable) {
            Log.d(TAG, "Aptoide getMeta failed for $pkg: ${e.message}")
        }
        return try {
            val body = fetchText(PublicStorePolicy.buildAptoideVersionsUrl(pkg), PublicStorePolicy.APTOIDE_HOSTS, headers)
            PublicStorePolicy.parseAptoideVersionsJson(body, pkg, abis)
        } catch (e: Throwable) {
            Log.d(TAG, "Aptoide listAppVersions failed for $pkg: ${e.message}")
            null
        }
    }

    /**
     * Downloads a single APK/XAPK (or base + split APKs for Aptoide) into [destDir].
     */
    fun downloadRelease(
        release: RemoteAppRelease,
        destDir: File,
        onProgress: (percent: Int) -> Unit,
        isCancelled: () -> Boolean
    ): List<Pair<String, File>> {
        if (!destDir.exists()) destDir.mkdirs()
        val allowlist = when (release.source) {
            MirrorSource.APKPURE -> PublicStorePolicy.APKPURE_HOSTS
            MirrorSource.FDROID, MirrorSource.IZZYONDROID -> PublicStorePolicy.FDROID_HOSTS
            MirrorSource.APTOIDE -> PublicStorePolicy.APTOIDE_HOSTS
        }
        val ua = if (release.source == MirrorSource.APKPURE && release.via == "tapi") {
            PublicStorePolicy.APKPURE_APP_UA
        } else {
            PublicStorePolicy.ANDROID_BROWSER_UA
        }
        val headers = mapOf("User-Agent" to ua, "Accept" to "*/*")

        if (release.extraSplits.isEmpty()) {
            val ext = if (release.isBundle) "xapk" else "apk"
            val target = File(destDir, "download.$ext")
            downloadFile(
                url = release.downloadUrl,
                allowlist = allowlist,
                headers = headers,
                destFile = target,
                expectedSha256 = release.sha256Hex,
                expectedMd5 = release.md5Hex,
                expectedSize = release.fileSize,
                onProgress = onProgress,
                isCancelled = isCancelled
            )
            return listOf(target.name to target)
        }

        val totalFiles = 1 + release.extraSplits.size
        val out = ArrayList<Pair<String, File>>(totalFiles)
        val baseFile = File(destDir, "base.apk")
        downloadFile(
            url = release.downloadUrl,
            allowlist = allowlist,
            headers = headers,
            destFile = baseFile,
            expectedSha256 = release.sha256Hex,
            expectedMd5 = release.md5Hex,
            expectedSize = release.fileSize,
            onProgress = { pct -> onProgress((pct / totalFiles).coerceIn(0, 99)) },
            isCancelled = isCancelled
        )
        out.add("base.apk" to baseFile)

        release.extraSplits.forEachIndexed { idx, sp ->
            if (isCancelled()) throw IOException("Cancelled")
            val safeName = sp.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .removeSuffix(".apk")
                .ifEmpty { "split_${idx + 1}" } + ".apk"
            val spFile = File(destDir, safeName)
            downloadFile(
                url = sp.url,
                allowlist = allowlist,
                headers = headers,
                destFile = spFile,
                expectedSha256 = "",
                expectedMd5 = sp.md5Hex,
                expectedSize = 0L,
                onProgress = { pct ->
                    val basePct = ((idx + 1) * 100) / totalFiles
                    val slice = pct / totalFiles
                    onProgress((basePct + slice).coerceIn(0, 99))
                },
                isCancelled = isCancelled
            )
            out.add(safeName to spFile)
        }
        onProgress(100)
        return out
    }

    private fun downloadFile(
        url: String,
        allowlist: Set<String>,
        headers: Map<String, String>,
        destFile: File,
        expectedSha256: String,
        expectedMd5: String,
        expectedSize: Long,
        onProgress: (percent: Int) -> Unit,
        isCancelled: () -> Boolean
    ) {
        val (conn, _) = followRedirects(url, "GET", allowlist, headers, CONNECT_TIMEOUT_MS, DOWNLOAD_READ_TIMEOUT_MS)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("HTTP $code")
            }
            val ct = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (ct.contains("text/html")) {
                throw IOException("Server returned HTML instead of an APK package")
            }
            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: expectedSize
            if (contentLength > PublicStorePolicy.MAX_DOWNLOAD_BYTES) {
                throw IOException("File exceeds maximum allowed size (512 MB)")
            }
            val shaDigest = if (expectedSha256.isNotEmpty()) MessageDigest.getInstance("SHA-256") else null
            val md5Digest = if (expectedMd5.isNotEmpty()) MessageDigest.getInstance("MD5") else null
            val buf = ByteArray(64 * 1024)
            var total = 0L
            var firstChunkChecked = false
            var lastPct = -1

            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    while (true) {
                        if (isCancelled()) throw IOException("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        if (n == 0) continue
                        if (!firstChunkChecked) {
                            firstChunkChecked = true
                            if (PublicStorePolicy.isHtmlLikeBytes(buf, n)) {
                                throw IOException("Downloaded file is HTML/XML, not an APK")
                            }
                        }
                        total += n
                        if (total > PublicStorePolicy.MAX_DOWNLOAD_BYTES) {
                            throw IOException("Download exceeded 512 MB limit")
                        }
                        shaDigest?.update(buf, 0, n)
                        md5Digest?.update(buf, 0, n)
                        output.write(buf, 0, n)
                        if (contentLength > 0L) {
                            val pct = ((total * 100L) / contentLength).toInt().coerceIn(0, 99)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
            if (total < 100L) {
                destFile.delete()
                throw IOException("Downloaded file is empty or too small")
            }
            if (shaDigest != null) {
                val actual = shaDigest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    destFile.delete()
                    throw IOException("SHA-256 verification failed")
                }
            }
            if (md5Digest != null) {
                val actual = md5Digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedMd5, ignoreCase = true)) {
                    destFile.delete()
                    throw IOException("MD5 verification failed")
                }
            }
            onProgress(100)
        } catch (t: Throwable) {
            try { destFile.delete() } catch (_: Throwable) {}
            throw t
        } finally {
            try { conn.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun fetchText(
        url: String,
        allowlist: Set<String>,
        headers: Map<String, String>,
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = READ_TIMEOUT_MS
    ): String? {
        val (conn, _) = followRedirects(url, "GET", allowlist, headers, connectTimeoutMs, readTimeoutMs)
        return try {
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { input ->
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_JSON_BYTES) return null
                    baos.write(buf, 0, n)
                }
                baos.toString("UTF-8")
            }
        } finally {
            try { conn.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun followRedirects(
        startUrl: String,
        method: String,
        allowlist: Set<String>,
        headers: Map<String, String>,
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = READ_TIMEOUT_MS
    ): Pair<HttpsURLConnection, String> {
        var currentUrl = startUrl.trim()
        if (!PublicStorePolicy.validateHttpsUrl(currentUrl, allowlist)) {
            throw IOException("Blocked non-allowlisted URL")
        }
        for (hop in 0..MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection)
                ?: throw IOException("Expected HTTPS connection")
            conn.instanceFollowRedirects = false
            conn.requestMethod = method
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.useCaches = false
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                try { conn.disconnect() } catch (_: Throwable) {}
                if (loc.isNullOrBlank() || hop == MAX_REDIRECTS) {
                    throw IOException("Redirect limit exceeded (HTTP $code)")
                }
                val resolved = try {
                    URI(currentUrl).resolve(loc).toString()
                } catch (_: Throwable) {
                    throw IOException("Invalid redirect Location")
                }
                if (!PublicStorePolicy.validateHttpsUrl(resolved, allowlist)) {
                    throw IOException("Blocked redirect to non-allowlisted host")
                }
                currentUrl = resolved
                continue
            }
            return conn to currentUrl
        }
        throw IOException("Too many redirects")
    }
}
