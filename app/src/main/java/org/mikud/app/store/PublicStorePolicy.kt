package org.mikud.app.store

import org.mikud.app.mdm.DefaultStoreCatalog
import org.mikud.app.mdm.PlayStoreCatalog
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin rules and mirror parsers for Mikud's public-server App Store.
 *
 * Strictly uses ONLY independent public third-party mirrors:
 *   1. APKPure (`tapi.pureapk.com` + `d.apkpure.com` -> `*.winudf.com`)
 *   2. F-Droid (`f-droid.org`)
 *   3. IzzyOnDroid (`apt.izzysoft.de`)
 *   4. Aptoide (`ws75.aptoide.com`)
 *
 * Zero private/owner servers, zero Google-account token dispensers, zero direct Play downloads.
 */
object PublicStorePolicy {

    const val PREF_META_CACHE_PREFIX = "mikud_store_meta_"
    const val META_CACHE_TTL_MS = 6L * 60L * 60L * 1000L
    const val MAX_DOWNLOAD_BYTES = 512L * 1024L * 1024L
    const val MAX_ICON_BYTES = 512 * 1024
    const val MAX_VALID_VERSION_CODE = 2_140_000_000L
    const val APTOIDE_MAX_AGE_MS = 3L * 365L * 24L * 60L * 60L * 1000L

    const val ANDROID_BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
    const val APKPURE_APP_UA =
        "Dalvik/2.1.0 (Linux; U; Android 13; Pixel 7 Build/TQ3A.230901.001); APKPure/3.20.22 (Aegon)"

    enum class MirrorSource(val id: String, val displayName: String) {
        APKPURE("apkpure", "APKPure"),
        FDROID("fdroid", "F-Droid"),
        IZZYONDROID("izzyondroid", "IzzyOnDroid"),
        APTOIDE("aptoide", "Aptoide");

        companion object {
            fun fromId(raw: String?): MirrorSource? =
                entries.firstOrNull { it.id == raw }
        }
    }

    enum class StoreErrorKind {
        NONE,
        NO_INTERNET,
        POLICY_BLOCKED,
        NOT_FOUND,
        DOWNGRADE,
        PAIRIP,
        SIGNATURE_MISMATCH,
        INSTALL_FAILED
    }

    data class SplitDownload(
        val name: String,
        val url: String,
        val md5Hex: String = ""
    )

    data class RemoteAppRelease(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val downloadUrl: String,
        val extraSplits: List<SplitDownload> = emptyList(),
        val fileSize: Long = 0L,
        val sha256Hex: String = "",
        val md5Hex: String = "",
        val source: MirrorSource,
        val via: String = "",
        val isBundle: Boolean = false,
        val label: String = "",
        val iconUrl: String = "",
        val developer: String = "",
        val descriptionShort: String = "",
        val reviewStars: Double = 0.0
    )

    val APKPURE_HOSTS: Set<String> = setOf(
        "tapi.pureapk.com",
        "d.apkpure.com",
        "d.apkpure.net",
        "d.cdnpure.com",
        "download.apkpure.com",
        ".winudf.com",
        ".apkpure.com",
        ".apkpure.net",
        ".pureapk.com",
        ".cdnpure.com"
    )

    val FDROID_HOSTS: Set<String> = setOf(
        "f-droid.org",
        ".f-droid.org",
        "apt.izzysoft.de",
        ".izzysoft.de"
    )

    val APTOIDE_HOSTS: Set<String> = setOf(
        "ws75.aptoide.com",
        "pool.apk.aptoide.com",
        ".aptoide.com"
    )

    val ALL_ALLOWED_DOWNLOAD_HOSTS: Set<String> = APKPURE_HOSTS + FDROID_HOSTS + APTOIDE_HOSTS

    val ALLOWED_ICON_HOSTS: Set<String> = setOf(
        ".winudf.com",
        ".apkpure.com",
        ".apkpure.net",
        ".cdnpure.com",
        ".aptoide.com",
        "f-droid.org",
        ".f-droid.org",
        "apt.izzysoft.de",
        ".izzysoft.de",
        ".googleusercontent.com",
        ".ggpht.com",
        ".gstatic.com"
    )

    private val SHA256_RE = Regex("^[0-9a-f]{64}$")
    private val MD5_RE = Regex("^[0-9a-f]{32}$")
    private val BOGUS_VN_RE = Regex("^(?:(?:899|999)\\.999|99999+)|\\.99999+")
    private val ARM_ABIS = setOf("arm64-v8a", "armeabi-v7a", "armeabi")

    /**
     * System apps safe to offer updates for in Mikud Store (never Play Store, GMS, GSF, Settings, WebView).
     */
    val UPDATABLE_SYSTEM_ALLOWLIST: Set<String> = setOf(
        "com.google.android.apps.maps",
        "com.google.android.gm",
        "com.google.android.calendar",
        "com.google.android.contacts",
        "com.google.android.keep",
        "com.google.android.apps.docs",
        "com.google.android.apps.docs.editors.docs",
        "com.google.android.apps.docs.editors.sheets",
        "com.google.android.apps.docs.editors.slides",
        "com.google.android.apps.tachyon",
        "com.google.android.apps.dynamite",
        "com.google.android.apps.translate",
        "com.google.android.apps.adm",
        "com.google.android.apps.chromecast.app",
        "com.google.android.projection.gearhead",
        "com.google.android.inputmethod.latin",
        "com.google.android.deskclock",
        "com.google.android.calculator",
        "com.google.android.apps.nbu.files",
        "com.google.android.apps.messaging",
        "com.google.android.dialer"
    )

    fun isHostAllowed(host: String?, allowlist: Set<String>): Boolean {
        val h = host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (h.isEmpty()) return false
        return allowlist.any { p ->
            if (p.startsWith(".")) h.endsWith(p) || h == p.substring(1) else h == p
        }
    }

    fun validateHttpsUrl(rawUrl: String?, allowlist: Set<String> = ALL_ALLOWED_DOWNLOAD_HOSTS): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val trimmed = rawUrl.trim()
        if (trimmed.length > 2048 || trimmed.any { it <= ' ' }) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            if (scheme != "https") return false
            if (uri.rawUserInfo != null || uri.userInfo != null) return false
            if (uri.port != -1 && uri.port != 443) return false
            val host = uri.host ?: return false
            if (host.contains('@')) return false
            isHostAllowed(host, allowlist)
        } catch (_: Throwable) {
            false
        }
    }

    fun validateIconUrl(rawUrl: String?): Boolean = validateHttpsUrl(rawUrl, ALLOWED_ICON_HOSTS)

    fun isBogusVersion(versionCode: Long, versionName: String? = ""): Boolean {
        if (versionCode <= 0L || versionCode >= MAX_VALID_VERSION_CODE) return true
        if (versionCode == 999_999_999L || versionCode == 99_999_999L || versionCode == Int.MAX_VALUE.toLong()) {
            return true
        }
        val vn = versionName?.trim().orEmpty()
        if (vn == "0" || vn.equals("v0", ignoreCase = true)) return true
        if (vn.isNotEmpty() && BOGUS_VN_RE.containsMatchIn(vn)) return true
        return false
    }

    fun isHtmlLikeBytes(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val take = minOf(length, bytes.size, 256)
        if (take <= 0) return false
        val head = String(bytes, 0, take, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
        return head.startsWith("<!doctype") || head.startsWith("<html") || head.startsWith("<?xml")
    }

    fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    fun buildApkPureTapiUrl(pkg: String): String =
        "https://tapi.pureapk.com/v3/get_app_his_version?package_name=${urlEncode(pkg)}&hl=en"

    fun buildApkPureRedirectUrls(pkg: String): List<String> {
        val enc = urlEncode(pkg)
        return listOf(
            "https://d.apkpure.com/b/XAPK/$enc?version=latest",
            "https://d.apkpure.com/b/APK/$enc?version=latest",
            "https://d.apkpure.net/b/XAPK/$enc?version=latest",
            "https://d.apkpure.net/b/APK/$enc?version=latest",
            "https://d.cdnpure.com/b/XAPK/$enc?version=latest",
            "https://d.cdnpure.com/b/APK/$enc?version=latest"
        )
    }

    fun buildFdroidApiUrl(pkg: String): String =
        "https://f-droid.org/api/v1/packages/${urlEncode(pkg)}"

    fun buildIzzyApiUrl(pkg: String): String =
        "https://apt.izzysoft.de/fdroid/api/v1/packages/${urlEncode(pkg)}"

    fun buildFdroidIconUrls(pkg: String): List<String> {
        val enc = urlEncode(pkg)
        return listOf(
            "https://f-droid.org/repo/$enc/en-US/icon.png",
            "https://apt.izzysoft.de/fdroid/repo/$enc/en-US/icon.png"
        )
    }

    fun buildAptoideGetMetaUrl(pkg: String): String =
        "https://ws75.aptoide.com/api/7/app/getMeta?package_name=${urlEncode(pkg)}"

    fun buildAptoideVersionsUrl(pkg: String): String =
        "https://ws75.aptoide.com/api/7/listAppVersions/package_name=${urlEncode(pkg)}/limit=10"

    /** Lightweight result row for online app-name search (Aptoide v7). */
    data class SearchResult(
        val packageName: String,
        val label: String,
        val versionName: String = "",
        val versionCode: Long = 0L,
        val iconUrl: String = "",
        val fileSize: Long = 0L,
        val developer: String = "",
        val reviewStars: Double = 0.0,
        val isTrusted: Boolean = false
    )

    fun buildAptoideSearchUrl(query: String, limit: Int = 20): String {
        val safeLimit = limit.coerceIn(1, 50)
        return "https://ws75.aptoide.com/api/7/apps/search?query=${urlEncode(query.trim())}&limit=$safeLimit&mature=false"
    }

    /**
     * Parses Aptoide v7 `/api/7/apps/search` JSON into kosher-filtered [SearchResult] entries.
     * Drops invalid package names, `NEVER_OFFERED`, known browsers, and non-allowlisted icon URLs.
     */
    fun parseAptoideSearchJson(json: String?, limit: Int = 20): List<SearchResult> {
        val safeLimit = limit.coerceIn(1, 50)
        val root = MiniJson.parseObject(json) ?: return emptyList()
        val info = MiniJson.obj(root, "info")
        if (info != null && MiniJson.str(info, "status") != "OK") return emptyList()
        val rawList = MiniJson.obj(root, "datalist")?.let { MiniJson.arr(it, "list") }
            ?: MiniJson.arr(root, "list")
            ?: return emptyList()

        val out = ArrayList<SearchResult>(minOf(rawList.size, safeLimit))
        val seen = HashSet<String>()
        for (raw in rawList) {
            if (out.size >= safeLimit) break
            @Suppress("UNCHECKED_CAST")
            val item = raw as? Map<String, Any?> ?: continue
            val pkg = MiniJson.str(item, "package")?.trim().orEmpty()
            if (!PlayStoreCatalog.isValidPackageName(pkg)) continue
            if (pkg in PlayStoreCatalog.NEVER_OFFERED) continue
            if (pkg in org.mikud.app.mdm.PolicyManager.KNOWN_BROWSER_PACKAGES) continue
            if (!seen.add(pkg)) continue

            val label = PlayStoreCatalog.cleanLabel(MiniJson.str(item, "name"), pkg)
            val file = MiniJson.obj(item, "file")
            val vc = file?.let { MiniJson.long(it, "vercode") }?.coerceAtLeast(0L) ?: 0L
            val vn = file?.let { MiniJson.str(it, "vername")?.trim() }.orEmpty()
            val fileSize = file?.let { MiniJson.long(it, "filesize") }?.coerceAtLeast(0L) ?: 0L
            val malwareRank = file?.let { MiniJson.obj(it, "malware") }
                ?.let { MiniJson.str(it, "rank")?.trim()?.uppercase(Locale.ROOT) }
                .orEmpty()
            val isTrusted = malwareRank == "TRUSTED"

            val iconUrl = MiniJson.str(item, "icon")?.trim()?.takeIf { validateIconUrl(it) }.orEmpty()
            val dev = MiniJson.obj(item, "developer")?.let { MiniJson.str(it, "name")?.trim() }
                ?.takeIf { it.isNotEmpty() }
                ?: MiniJson.obj(item, "store")?.let { MiniJson.str(it, "name")?.trim() }.orEmpty()
            val stars = MiniJson.obj(item, "stats")
                ?.let { MiniJson.obj(it, "rating") }
                ?.let { extractDouble(it, "avg") }
                ?.coerceIn(0.0, 5.0)
                ?: 0.0

            out.add(
                SearchResult(
                    packageName = pkg,
                    label = label,
                    versionName = vn,
                    versionCode = vc,
                    iconUrl = iconUrl,
                    fileSize = fileSize,
                    developer = dev,
                    reviewStars = stars,
                    isTrusted = isTrusted
                )
            )
        }
        return out
    }

    fun buildApkPureTapiHeadersJson(supportedAbis: List<String>, deviceSdk: Int): String {
        val sdk = if (deviceSdk > 0) deviceSdk.coerceAtMost(35) else 33
        val abisJson = supportedAbis.ifEmpty { listOf("arm64-v8a", "armeabi-v7a") }
            .joinToString(",") { "\"${it.replace("\"", "")}\"" }
        return """{"device_info":{"abis":[$abisJson],"os_ver":"$sdk","os_ver_name":"$sdk","brand":"Google","manufacturer":"Google","model":"Pixel 7","language":"en-US","country":"US","country_code":"US"},"app_info":{"version_code":3202227,"version_name":"3.20.22"}}"""
    }

    private fun extractApkPureIconUrl(item: Map<String, Any?>): String {
        val iconObj = MiniJson.obj(item, "icon")
        val thumb = iconObj?.let { MiniJson.obj(it, "thumbnail") }?.let { MiniJson.str(it, "url")?.trim() }
        if (validateIconUrl(thumb)) return thumb!!
        val orig = iconObj?.let { MiniJson.obj(it, "original") }?.let { MiniJson.str(it, "url")?.trim() }
        if (validateIconUrl(orig)) return orig!!
        val legacy = MiniJson.str(item, "icon_url")?.trim()
        if (validateIconUrl(legacy)) return legacy!!
        return ""
    }

    private fun extractDouble(map: Map<String, Any?>, key: String): Double {
        val v = map[key] ?: return 0.0
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.trim().toDoubleOrNull() ?: 0.0
            else -> 0.0
        }.let { if (it.isFinite() && it >= 0.0) it else 0.0 }
    }

    /** Lightweight helper to pull an icon URL from an APKPure `tapi` JSON response. */
    fun parseApkPureTapiIconUrl(json: String?): String? {
        val root = MiniJson.parseObject(json) ?: return null
        val list = MiniJson.arr(root, "version_list") ?: return null
        for (raw in list) {
            @Suppress("UNCHECKED_CAST")
            val item = raw as? Map<String, Any?> ?: continue
            val icon = extractApkPureIconUrl(item)
            if (icon.isNotEmpty()) return icon
        }
        return null
    }

    /** Lightweight helper to pull an icon URL from an Aptoide `getMeta` JSON response. */
    fun parseAptoideIconUrl(json: String?): String? {
        val root = MiniJson.parseObject(json) ?: return null
        val data = MiniJson.obj(root, "data") ?: return null
        val icon = MiniJson.str(data, "icon")?.trim() ?: return null
        return icon.takeIf { validateIconUrl(it) }
    }

    /**
     * Parses APKPure `tapi.pureapk.com/v3/get_app_his_version` response.
     */
    fun parseApkPureTapiJson(
        json: String?,
        expectedPkg: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        maxSdk: Int = 0
    ): RemoteAppRelease? {
        val root = MiniJson.parseObject(json) ?: return null
        val list = MiniJson.arr(root, "version_list") ?: return null
        if (list.isEmpty()) return null

        val targetAbis = supportedAbis.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
        var best: RemoteAppRelease? = null
        var bestMinSdk = Int.MAX_VALUE
        var bestAbiCount = -1

        for (rawItem in list) {
            @Suppress("UNCHECKED_CAST")
            val item = rawItem as? Map<String, Any?> ?: continue
            if (MiniJson.bool(item, "is_beta") == true || MiniJson.bool(item, "is_o_b_b") == true) continue
            val asset = MiniJson.obj(item, "asset") ?: continue
            val url = MiniJson.str(asset, "url")?.trim() ?: continue
            if (!validateHttpsUrl(url, APKPURE_HOSTS)) continue

            val vc = MiniJson.long(item, "version_code") ?: continue
            val vn = MiniJson.str(item, "version_name")?.trim().orEmpty()
            if (isBogusVersion(vc, vn)) continue

            val minSdk = (MiniJson.long(item, "sdk_version") ?: 0L).toInt()
            if (maxSdk > 0 && minSdk > maxSdk) continue

            val nativeAbis = MiniJson.arr(item, "native_code")
                ?.mapNotNull { (it as? String)?.trim()?.lowercase(Locale.ROOT)?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            if (nativeAbis.isNotEmpty() && targetAbis.isNotEmpty()) {
                val compatible = nativeAbis.any { abi ->
                    abi in targetAbis || (abi == "armeabi" && "armeabi-v7a" in targetAbis)
                }
                if (!compatible) continue
            }

            val rawSha = MiniJson.str(asset, "file_sha256")?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val sha = if (SHA256_RE.matches(rawSha)) rawSha else ""
            val title = MiniJson.str(item, "title")?.trim()
                ?.ifEmpty { MiniJson.str(item, "label")?.trim().orEmpty() }
                .orEmpty()
            val size = MiniJson.long(asset, "size")?.coerceAtLeast(0L) ?: 0L
            val assetType = MiniJson.str(asset, "type")?.uppercase(Locale.ROOT).orEmpty()
            val isBundle = assetType.contains("XAPK") || assetType.contains("APKS") ||
                url.lowercase(Locale.ROOT).contains(".xapk") || url.lowercase(Locale.ROOT).contains("/xapk/")

            val iconUrl = extractApkPureIconUrl(item)
            val developer = MiniJson.str(item, "developer")?.trim().orEmpty()
            val descShort = MiniJson.str(item, "description_short")?.trim().orEmpty()
            val stars = extractDouble(item, "review_stars").coerceIn(0.0, 5.0)

            val candidate = RemoteAppRelease(
                packageName = expectedPkg,
                versionCode = vc,
                versionName = vn,
                downloadUrl = url,
                fileSize = size,
                sha256Hex = sha,
                source = MirrorSource.APKPURE,
                via = "tapi",
                isBundle = isBundle,
                label = title,
                iconUrl = iconUrl,
                developer = developer,
                descriptionShort = descShort,
                reviewStars = stars
            )
            val better = best == null ||
                candidate.versionCode > best.versionCode ||
                (candidate.versionCode == best.versionCode && minSdk < bestMinSdk) ||
                (candidate.versionCode == best.versionCode && minSdk == bestMinSdk && nativeAbis.size > bestAbiCount)
            if (better) {
                best = candidate
                bestMinSdk = minSdk
                bestAbiCount = nativeAbis.size
            }
        }
        return best
    }

    /**
     * Parses a resolved APKPure redirect (`*.winudf.com`) and optional `Content-Disposition`.
     */
    fun parseApkPureRedirectUrl(
        finalUrl: String?,
        expectedPkg: String,
        contentDisposition: String? = null,
        contentLength: Long = 0L
    ): RemoteAppRelease? {
        if (!validateHttpsUrl(finalUrl, APKPURE_HOSTS)) return null
        val url = finalUrl!!.trim()
        var versionCode = 0L
        var versionName = ""
        try {
            val uri = URI(url)
            val seg = uri.path?.split("/")?.lastOrNull { it.isNotEmpty() }.orEmpty()
            if (seg.isNotEmpty()) {
                val decoded = decodeBase64UrlToUtf8(seg)
                val prefix = "${expectedPkg}_"
                if (decoded != null && decoded.startsWith(prefix)) {
                    val rest = decoded.removePrefix(prefix)
                    val vcStr = rest.substringBefore('_')
                    val vc = vcStr.toLongOrNull() ?: 0L
                    if (!isBogusVersion(vc, "")) versionCode = vc
                }
            }
        } catch (_: Throwable) { }

        if (!contentDisposition.isNullOrBlank()) {
            val m = Regex("""filename\*?=(?:UTF-8''|")?([^";\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            if (m != null) {
                val fn = try {
                    URLDecoder.decode(m.groupValues[1], "UTF-8").replace("\"", "").replace("'", "")
                } catch (_: Throwable) {
                    m.groupValues[1].replace("\"", "").replace("'", "")
                }
                val parts = fn.split('_')
                if (parts.size >= 2 && parts[1].firstOrNull()?.isDigit() == true) {
                    versionName = parts[1].trim()
                }
            }
        }

        val lowerUrl = url.lowercase(Locale.ROOT)
        val lowerCd = contentDisposition?.lowercase(Locale.ROOT).orEmpty()
        val isBundle = lowerCd.contains(".xapk") || lowerCd.contains(".apks") ||
            lowerUrl.contains("/xapk/") || lowerUrl.contains(".xapk")

        return RemoteAppRelease(
            packageName = expectedPkg,
            versionCode = versionCode,
            versionName = versionName,
            downloadUrl = url,
            fileSize = contentLength.coerceAtLeast(0L),
            source = MirrorSource.APKPURE,
            via = "redirect",
            isBundle = isBundle
        )
    }

    /**
     * Parses F-Droid / IzzyOnDroid API v1 JSON (`/api/v1/packages/<pkg>`).
     */
    fun parseFdroidApiV1Json(
        json: String?,
        repoBaseUrl: String,
        source: MirrorSource,
        expectedPkg: String
    ): RemoteAppRelease? {
        val root = MiniJson.parseObject(json) ?: return null
        val packages = MiniJson.arr(root, "packages") ?: return null
        if (packages.isEmpty()) return null
        val suggested = MiniJson.long(root, "suggestedVersionCode") ?: 0L

        var bestMap: Map<String, Any?>? = null
        var bestVc = -1L
        for (raw in packages) {
            @Suppress("UNCHECKED_CAST")
            val m = raw as? Map<String, Any?> ?: continue
            val vc = MiniJson.long(m, "versionCode") ?: continue
            if (vc <= 0L) continue
            if (suggested > 0L && vc == suggested) {
                bestMap = m
                bestVc = vc
                break
            }
            if (vc > bestVc) {
                bestMap = m
                bestVc = vc
            }
        }
        val chosen = bestMap ?: return null
        if (isBogusVersion(bestVc, MiniJson.str(chosen, "versionName"))) return null
        val base = repoBaseUrl.trimEnd('/')
        val url = "$base/repo/${urlEncode(expectedPkg)}_$bestVc.apk"
        if (!validateHttpsUrl(url, FDROID_HOSTS)) return null
        return RemoteAppRelease(
            packageName = expectedPkg,
            versionCode = bestVc,
            versionName = MiniJson.str(chosen, "versionName")?.trim().orEmpty(),
            downloadUrl = url,
            source = source,
            via = "api_v1",
            isBundle = false
        )
    }

    /**
     * Strictly parses Aptoide `getMeta` JSON (requires `TRUSTED` malware rank, ARM compatibility,
     * age < 3 years, non-bogus version, and HTTPS allowlisted URLs).
     */
    fun parseAptoideGetMetaJson(
        json: String?,
        expectedPkg: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        nowMs: Long = System.currentTimeMillis()
    ): RemoteAppRelease? {
        val root = MiniJson.parseObject(json) ?: return null
        val info = MiniJson.obj(root, "info") ?: return null
        if (MiniJson.str(info, "status") != "OK") return null
        val data = MiniJson.obj(root, "data") ?: return null
        return parseAptoideDataObject(data, expectedPkg, supportedAbis, nowMs)
    }

    /**
     * Strictly parses Aptoide `listAppVersions` fallback JSON and picks the newest safe version.
     */
    fun parseAptoideVersionsJson(
        json: String?,
        expectedPkg: String,
        supportedAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
        nowMs: Long = System.currentTimeMillis()
    ): RemoteAppRelease? {
        val root = MiniJson.parseObject(json) ?: return null
        val list = MiniJson.arr(root, "list") ?: return null
        var best: RemoteAppRelease? = null
        for (raw in list) {
            @Suppress("UNCHECKED_CAST")
            val data = raw as? Map<String, Any?> ?: continue
            val cand = parseAptoideDataObject(data, expectedPkg, supportedAbis, nowMs) ?: continue
            if (best == null || cand.versionCode > best.versionCode) {
                best = cand
            }
        }
        return best
    }

    private fun parseAptoideDataObject(
        data: Map<String, Any?>,
        expectedPkg: String,
        supportedAbis: List<String>,
        nowMs: Long
    ): RemoteAppRelease? {
        if (MiniJson.str(data, "package") != expectedPkg) return null
        val file = MiniJson.obj(data, "file") ?: return null
        val malware = MiniJson.obj(file, "malware") ?: return null
        val rank = MiniJson.str(malware, "rank")?.trim()?.uppercase(Locale.ROOT).orEmpty()
        if (rank != "TRUSTED") return null

        val vc = MiniJson.long(file, "vercode") ?: return null
        val vn = MiniJson.str(file, "vername")?.trim().orEmpty()
        if (isBogusVersion(vc, vn)) return null

        val hw = MiniJson.obj(file, "hardware")
        val cpus = if (hw != null) {
            MiniJson.arr(hw, "cpus")
                ?.mapNotNull { (it as? String)?.trim()?.lowercase(Locale.ROOT)?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
        } else {
            emptyList()
        }
        if (cpus.isNotEmpty()) {
            val wanted = supportedAbis.map { it.lowercase(Locale.ROOT) }.toSet().ifEmpty { ARM_ABIS }
            val hasArm = cpus.any { it in ARM_ABIS }
            val compatible = hasArm && cpus.any { abi ->
                abi in wanted || (abi == "armeabi" && "armeabi-v7a" in wanted)
            }
            if (!compatible) return null
        }

        val addedRaw = MiniJson.str(file, "added")?.trim()
        if (!addedRaw.isNullOrEmpty()) {
            val addedMs = parseAptoideTimestampMs(addedRaw)
            if (addedMs != null && nowMs - addedMs > APTOIDE_MAX_AGE_MS) return null
        }

        val downloadUrl = MiniJson.str(file, "path")?.trim() ?: return null
        if (!validateHttpsUrl(downloadUrl, APTOIDE_HOSTS)) return null

        val rawMd5 = MiniJson.str(file, "md5sum")?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val md5 = if (MD5_RE.matches(rawMd5)) rawMd5 else ""
        val size = MiniJson.long(file, "filesize")?.coerceAtLeast(0L) ?: 0L
        val title = MiniJson.str(data, "name")?.trim().orEmpty()
        val iconUrl = MiniJson.str(data, "icon")?.trim()?.takeIf { validateIconUrl(it) }.orEmpty()
        val devObj = MiniJson.obj(data, "developer")
        val developer = devObj?.let { MiniJson.str(it, "name")?.trim() }.orEmpty()

        val splits = ArrayList<SplitDownload>()
        val aab = MiniJson.obj(data, "aab")
        if (aab != null) {
            val rawSplits = MiniJson.arr(aab, "splits").orEmpty()
            for ((idx, rawSp) in rawSplits.withIndex()) {
                @Suppress("UNCHECKED_CAST")
                val sp = rawSp as? Map<String, Any?> ?: continue
                val spUrl = MiniJson.str(sp, "path")?.trim() ?: continue
                if (!validateHttpsUrl(spUrl, APTOIDE_HOSTS)) return null
                val spName = MiniJson.str(sp, "name")?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: "split_${idx + 1}"
                val spMd5Raw = MiniJson.str(sp, "md5sum")?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val spMd5 = if (MD5_RE.matches(spMd5Raw)) spMd5Raw else ""
                splits.add(SplitDownload(name = spName, url = spUrl, md5Hex = spMd5))
            }
        }

        return RemoteAppRelease(
            packageName = expectedPkg,
            versionCode = vc,
            versionName = vn,
            downloadUrl = downloadUrl,
            extraSplits = splits,
            fileSize = size,
            md5Hex = md5,
            source = MirrorSource.APTOIDE,
            via = "meta",
            isBundle = splits.isNotEmpty(),
            label = title,
            iconUrl = iconUrl,
            developer = developer
        )
    }

    private fun parseAptoideTimestampMs(raw: String): Long? = try {
        val norm = raw.replace('T', ' ').substringBefore('Z').substringBefore('+').trim()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        fmt.parse(norm)?.time
    } catch (_: Throwable) {
        null
    }

    // ── Unified Store Row Model (pure, JVM-testable) ─────────────────────────

    enum class StoreRowStatus {
        UPDATE_AVAILABLE,
        AVAILABLE,
        INSTALLED,
        QUEUED,
        INSTALLING,
        FAILED
    }

    data class InstalledAppInput(
        val packageName: String,
        val label: String,
        val versionCode: Long,
        val versionName: String,
        val isSystemApp: Boolean
    )

    data class ActiveTaskState(
        val status: StoreRowStatus,
        val progressPercent: Int = 0,
        val message: String = "",
        val errorKind: StoreErrorKind = StoreErrorKind.NONE
    )

    data class StoreRowModel(
        val packageName: String,
        val label: String,
        val tier: Int,
        val category: DefaultStoreCatalog.Category,
        val access: String,
        val isInstalled: Boolean,
        val installedVersionCode: Long,
        val installedVersionName: String,
        val remote: RemoteAppRelease?,
        val status: StoreRowStatus,
        val progressPercent: Int = 0,
        val statusMessage: String = "",
        val errorKind: StoreErrorKind = StoreErrorKind.NONE,
        val iconUrl: String = "",
        val developer: String = "",
        val description: String = "",
        val reviewStars: Double = 0.0,
        val fileSize: Long = 0L
    )

    fun buildStoreRows(
        storeOpen: Boolean,
        offeredApps: List<PlayStoreCatalog.StoreApp>,
        installedApps: List<InstalledAppInput>,
        remoteByPkg: Map<String, RemoteAppRelease>,
        blockedPackages: Set<String>,
        taskByPkg: Map<String, ActiveTaskState>,
        isHebrew: Boolean = false
    ): List<StoreRowModel> {
        val installedMap = installedApps.associateBy { it.packageName }
        val offeredMap = if (storeOpen) offeredApps.associateBy { it.packageName } else emptyMap()
        val pkgSet = LinkedHashSet<String>()

        if (storeOpen) {
            for (app in offeredApps) {
                if (app.packageName !in PlayStoreCatalog.NEVER_OFFERED && app.packageName !in blockedPackages) {
                    pkgSet.add(app.packageName)
                }
            }
        }
        for (inst in installedApps) {
            val pkg = inst.packageName
            if (pkg in PlayStoreCatalog.NEVER_OFFERED || pkg in blockedPackages) continue
            if (!inst.isSystemApp || pkg in UPDATABLE_SYSTEM_ALLOWLIST || pkg in offeredMap) {
                pkgSet.add(pkg)
            }
        }

        val rows = ArrayList<StoreRowModel>(pkgSet.size)
        for (pkg in pkgSet) {
            val inst = installedMap[pkg]
            val off = offeredMap[pkg]
            val remote = remoteByPkg[pkg]
            val task = taskByPkg[pkg]

            val hasUpdate = inst != null && remote != null && remote.versionCode > inst.versionCode
            val baseStatus = when {
                task != null -> task.status
                hasUpdate -> StoreRowStatus.UPDATE_AVAILABLE
                inst != null -> StoreRowStatus.INSTALLED
                else -> StoreRowStatus.AVAILABLE
            }
            val label = inst?.label?.takeIf { it.isNotBlank() }
                ?: off?.label?.takeIf { it.isNotBlank() }
                ?: remote?.label?.takeIf { it.isNotBlank() }
                ?: PlayStoreCatalog.fallbackLabel(pkg)

            val iconUrl = remote?.iconUrl?.takeIf { it.isNotBlank() }
                ?: off?.iconUrl?.takeIf { !it.isNullOrBlank() }
                ?: ""

            val catalogSummary = DefaultStoreCatalog.summaryFor(pkg, isHebrew)
            val description = catalogSummary.ifBlank { remote?.descriptionShort.orEmpty() }

            rows.add(
                StoreRowModel(
                    packageName = pkg,
                    label = label,
                    tier = off?.tier ?: DefaultStoreCatalog.META_BY_PKG[pkg]?.app?.tier ?: 0,
                    category = DefaultStoreCatalog.categoryOf(pkg),
                    access = off?.access ?: PlayStoreCatalog.ACCESS_FULL,
                    isInstalled = inst != null,
                    installedVersionCode = inst?.versionCode ?: 0L,
                    installedVersionName = inst?.versionName.orEmpty(),
                    remote = remote,
                    status = baseStatus,
                    progressPercent = task?.progressPercent ?: 0,
                    statusMessage = task?.message.orEmpty(),
                    errorKind = task?.errorKind ?: StoreErrorKind.NONE,
                    iconUrl = iconUrl,
                    developer = remote?.developer.orEmpty(),
                    description = description,
                    reviewStars = remote?.reviewStars ?: 0.0,
                    fileSize = remote?.fileSize ?: 0L
                )
            )
        }

        return rows.sortedWith(
            compareBy<StoreRowModel>(
                {
                    when (it.status) {
                        StoreRowStatus.INSTALLING -> 0
                        StoreRowStatus.QUEUED -> 1
                        StoreRowStatus.FAILED -> 2
                        StoreRowStatus.UPDATE_AVAILABLE -> 3
                        StoreRowStatus.AVAILABLE -> 4
                        StoreRowStatus.INSTALLED -> 5
                    }
                },
                { it.label.lowercase(Locale.ROOT) },
                { it.packageName }
            )
        )
    }

    private fun decodeBase64UrlToUtf8(input: String): String? {
        val clean = input.trim().trimEnd('=')
        if (clean.isEmpty()) return null
        val out = ByteArray((clean.length * 3) / 4)
        var outLen = 0
        var buf = 0
        var bits = 0
        for (ch in clean) {
            val v = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '-', '+' -> 62
                '_', '/' -> 63
                else -> return null
            }
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                if (outLen < out.size) {
                    out[outLen++] = ((buf shr bits) and 0xFF).toByte()
                }
            }
        }
        return String(out, 0, outLen, Charsets.UTF_8)
    }
}
