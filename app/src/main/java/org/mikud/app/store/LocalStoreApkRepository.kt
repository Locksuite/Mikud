package org.mikud.app.store

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.mikud.app.mdm.BinaryManifestParser
import org.mikud.app.mdm.PlayStoreCatalog
import org.mikud.app.mdm.PolicyManager
import org.mikud.app.mdm.SplitApkBundle
import org.mikud.app.util.SplitApkInstaller
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Local repository for admin-uploaded Store APKs/XAPKs and allow-only package entries.
 *
 * Two modes:
 *  - [Mode.ALLOW_ONLY]: 0 APK bytes stored on disk; records package name, label, optional
 *    certificate SHA-256, version metadata, and an optional small cached icon so the user
 *    can later install that exact verified package from a picked APK/XAPK file.
 *  - [Mode.HOSTED_FILE]: copies the validated APK/XAPK into `filesDir/mikud_store_apks/<pkg>/`
 *    for direct offline installation from `MikudStoreActivity`.
 *
 * Metadata is persisted in `filesDir/mikud_store_apks/index.json` with atomic write-and-rename.
 */
object LocalStoreApkRepository {

    private const val TAG = "LocalStoreApkRepo"
    private const val ROOT_DIR_NAME = "mikud_store_apks"
    private const val VERIFY_CACHE_DIR = "mikud_store_verify"
    private const val INDEX_FILE_NAME = "index.json"
    private const val ICON_FILE_NAME = "icon.png"
    private const val HOSTED_APK_NAME = "package.apk"
    private const val HOSTED_XAPK_NAME = "package.xapk"
    private const val ICON_MAX_PX = 144

    private val SHA256_RE = Regex("^[0-9a-f]{64}$")
    private val fileLock = Any()

    enum class Mode(val id: String) {
        ALLOW_ONLY("allow_only"),
        HOSTED_FILE("hosted_file");

        companion object {
            fun fromId(raw: String?): Mode? =
                entries.firstOrNull { it.id == raw?.trim()?.lowercase(Locale.ROOT) }
        }
    }

    data class LocalApkEntry(
        val packageName: String,
        val label: String,
        val mode: Mode,
        val versionName: String = "",
        val versionCode: Long = 0L,
        val certSha256: String = "",
        val fileName: String = "",
        val fileSize: Long = 0L,
        val isBundle: Boolean = false,
        val addedAt: Long = 0L
    )

    sealed class AddResult {
        data class Success(val entry: LocalApkEntry) : AddResult()
        data class Error(val message: String) : AddResult()
    }

    sealed class VerifyResult {
        data class Ready(
            val entry: LocalApkEntry,
            val preparedFile: File,
            val isBundle: Boolean
        ) : VerifyResult()

        data class Error(val message: String) : VerifyResult()
    }

    private data class InspectedArchive(
        val packageName: String,
        val label: String,
        val versionName: String,
        val versionCode: Long,
        val certSha256: String,
        val isBundle: Boolean,
        val iconBytes: ByteArray?
    )

    private fun rootDir(context: Context): File =
        File(context.applicationContext.filesDir, ROOT_DIR_NAME)

    private fun verifyRootDir(context: Context): File =
        File(context.applicationContext.cacheDir, VERIFY_CACHE_DIR)

    private fun indexFile(context: Context): File =
        File(rootDir(context), INDEX_FILE_NAME)

    private fun isSafePackageName(pkg: String?): Boolean {
        val clean = pkg?.trim() ?: return false
        if (!PlayStoreCatalog.isValidPackageName(clean)) return false
        if (clean.contains('/') || clean.contains('\\') || clean.contains("..")) return false
        return true
    }

    private fun packageDir(context: Context, pkg: String): File? {
        if (!isSafePackageName(pkg)) return null
        val root = rootDir(context)
        val dir = File(root, pkg.trim())
        return try {
            val rootCanon = root.canonicalPath
            val dirCanon = dir.canonicalPath
            if (dirCanon.startsWith(rootCanon + File.separator)) dir else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveChildFile(dir: File, fileName: String): File? {
        val clean = fileName.trim()
        if (clean.isEmpty() || clean.contains('/') || clean.contains('\\') || clean.contains("..")) {
            return null
        }
        val child = File(dir, clean)
        return try {
            val dirCanon = dir.canonicalPath
            val childCanon = child.canonicalPath
            if (childCanon.startsWith(dirCanon + File.separator)) child else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun normalizeSha256(raw: String?): String {
        val clean = raw?.trim()?.replace(":", "")?.replace(" ", "")?.lowercase(Locale.ROOT).orEmpty()
        return if (SHA256_RE.matches(clean)) clean else ""
    }

    // ─────────────────────────────────────────────────────────────────────────
    // READ API
    // ─────────────────────────────────────────────────────────────────────────

    fun list(context: Context): List<LocalApkEntry> = synchronized(fileLock) {
        readIndexLocked(context)
            .sortedWith(compareBy({ it.label.lowercase(Locale.ROOT) }, { it.packageName }))
    }

    fun get(context: Context, pkg: String): LocalApkEntry? {
        val clean = pkg.trim()
        if (!isSafePackageName(clean)) return null
        return synchronized(fileLock) {
            readIndexLocked(context).firstOrNull { it.packageName == clean }
        }
    }

    fun getHostedFile(context: Context, pkg: String): File? {
        val entry = get(context, pkg) ?: return null
        if (entry.mode != Mode.HOSTED_FILE || entry.fileName.isBlank()) return null
        val dir = packageDir(context, entry.packageName) ?: return null
        val file = resolveChildFile(dir, entry.fileName) ?: return null
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun getLocalIconFile(context: Context, pkg: String): File? {
        val clean = pkg.trim()
        val dir = packageDir(context, clean) ?: return null
        val file = resolveChildFile(dir, ICON_FILE_NAME) ?: return null
        return file.takeIf { it.isFile && it.length() in 64L..PublicStorePolicy.MAX_ICON_BYTES.toLong() }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // WRITE API
    // ─────────────────────────────────────────────────────────────────────────

    fun addAllowOnly(
        context: Context,
        pkg: String,
        label: String,
        certSha256: String? = null,
        iconBytes: ByteArray? = null,
        versionName: String = "",
        versionCode: Long = 0L
    ): AddResult {
        val ctx = context.applicationContext
        val cleanPkg = pkg.trim()
        if (!isSafePackageName(cleanPkg)) {
            return AddResult.Error("Invalid package name")
        }
        if (cleanPkg in PlayStoreCatalog.NEVER_OFFERED || cleanPkg in PolicyManager.KNOWN_BROWSER_PACKAGES) {
            return AddResult.Error("Package is forbidden by policy")
        }
        val cleanCert = if (!certSha256.isNullOrBlank()) {
            normalizeSha256(certSha256).also {
                if (it.isEmpty()) return AddResult.Error("Invalid SHA-256 certificate fingerprint")
            }
        } else {
            ""
        }
        val cleanLabel = PlayStoreCatalog.cleanLabel(label, cleanPkg)
        val dir = packageDir(ctx, cleanPkg) ?: return AddResult.Error("Invalid storage path")

        return synchronized(fileLock) {
            // Remove any previous hosted APK bytes when switching to allow-only
            if (dir.exists()) {
                resolveChildFile(dir, HOSTED_APK_NAME)?.delete()
                resolveChildFile(dir, HOSTED_XAPK_NAME)?.delete()
            }
            if (iconBytes != null && iconBytes.isNotEmpty()) {
                saveIconBytes(dir, iconBytes)
            }
            val entry = LocalApkEntry(
                packageName = cleanPkg,
                label = cleanLabel,
                mode = Mode.ALLOW_ONLY,
                versionName = versionName.trim(),
                versionCode = versionCode.coerceAtLeast(0L),
                certSha256 = cleanCert,
                fileName = "",
                fileSize = 0L,
                isBundle = false,
                addedAt = System.currentTimeMillis()
            )
            val updated = readIndexLocked(ctx).filterNot { it.packageName == cleanPkg } + entry
            if (!writeIndexLocked(ctx, updated)) {
                return@synchronized AddResult.Error("Could not persist local store index")
            }
            StoreIconLoader.evictMemory(cleanPkg)
            AddResult.Success(entry)
        }
    }

    fun addHostedFile(
        context: Context,
        uri: Uri,
        labelOverride: String? = null
    ): AddResult {
        val ctx = context.applicationContext
        val tmpDir = File(verifyRootDir(ctx), "upload_${System.nanoTime()}")
        if (!tmpDir.mkdirs() && !tmpDir.isDirectory) {
            return AddResult.Error("Could not create temporary staging directory")
        }
        val stagedFile = File(tmpDir, "upload.bin")
        return try {
            val size = copyUriToFile(ctx, uri, stagedFile)
            val inspected = inspectArchive(ctx, stagedFile, tmpDir)
                ?: return AddResult.Error("File is not a valid APK or split XAPK/APKS package")

            val pkg = inspected.packageName
            if (!isSafePackageName(pkg)) {
                return AddResult.Error("Archive contains an invalid package name")
            }
            if (pkg in PlayStoreCatalog.NEVER_OFFERED || pkg in PolicyManager.KNOWN_BROWSER_PACKAGES) {
                return AddResult.Error("Package is forbidden by policy")
            }

            val destDir = packageDir(ctx, pkg) ?: return AddResult.Error("Invalid storage path")
            val targetName = if (inspected.isBundle) HOSTED_XAPK_NAME else HOSTED_APK_NAME
            val cleanLabel = PlayStoreCatalog.cleanLabel(labelOverride?.takeIf { it.isNotBlank() } ?: inspected.label, pkg)

            synchronized(fileLock) {
                if (!destDir.exists() && !destDir.mkdirs()) {
                    return@synchronized AddResult.Error("Could not create package directory")
                }
                val targetFile = resolveChildFile(destDir, targetName)
                    ?: return@synchronized AddResult.Error("Invalid target file path")
                val tmpTarget = resolveChildFile(destDir, "$targetName.tmp")
                    ?: return@synchronized AddResult.Error("Invalid target temp path")

                copyFile(stagedFile, tmpTarget)
                if (targetFile.exists()) targetFile.delete()
                if (!tmpTarget.renameTo(targetFile)) {
                    tmpTarget.delete()
                    return@synchronized AddResult.Error("Could not save APK file")
                }
                // Remove old alternate format if replaced
                val otherName = if (inspected.isBundle) HOSTED_APK_NAME else HOSTED_XAPK_NAME
                resolveChildFile(destDir, otherName)?.delete()

                if (inspected.iconBytes != null) {
                    saveIconBytes(destDir, inspected.iconBytes)
                }

                val entry = LocalApkEntry(
                    packageName = pkg,
                    label = cleanLabel,
                    mode = Mode.HOSTED_FILE,
                    versionName = inspected.versionName,
                    versionCode = inspected.versionCode,
                    certSha256 = inspected.certSha256,
                    fileName = targetName,
                    fileSize = size,
                    isBundle = inspected.isBundle,
                    addedAt = System.currentTimeMillis()
                )
                val updated = readIndexLocked(ctx).filterNot { it.packageName == pkg } + entry
                if (!writeIndexLocked(ctx, updated)) {
                    targetFile.delete()
                    return@synchronized AddResult.Error("Could not persist local store index")
                }
                StoreIconLoader.evictMemory(pkg)
                AddResult.Success(entry)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "addHostedFile failed: ${t.message}")
            AddResult.Error(t.message ?: "Failed to import APK file")
        } finally {
            try { tmpDir.deleteRecursively() } catch (_: Throwable) {}
        }
    }

    fun remove(context: Context, pkg: String): Boolean {
        val ctx = context.applicationContext
        val cleanPkg = pkg.trim()
        if (!isSafePackageName(cleanPkg)) return false
        return synchronized(fileLock) {
            val current = readIndexLocked(ctx)
            val next = current.filterNot { it.packageName == cleanPkg }
            packageDir(ctx, cleanPkg)?.let { dir ->
                if (dir.exists()) {
                    try { dir.deleteRecursively() } catch (_: Throwable) {}
                }
            }
            StoreIconLoader.evictMemory(cleanPkg)
            if (next.size == current.size) {
                false
            } else {
                writeIndexLocked(ctx, next)
            }
        }
    }

    /**
     * Copies a user-picked APK/XAPK [uri] into a temporary cache file and verifies it matches
     * the registered [pkg] entry (package name, forbidden policy, and optional pinned cert SHA-256).
     */
    fun verifyAndPrepareFile(context: Context, pkg: String, uri: Uri): VerifyResult {
        val ctx = context.applicationContext
        val cleanPkg = pkg.trim()
        val entry = get(ctx, cleanPkg) ?: return VerifyResult.Error("Package is not registered in local store")
        if (cleanPkg in PlayStoreCatalog.NEVER_OFFERED || cleanPkg in PolicyManager.KNOWN_BROWSER_PACKAGES) {
            return VerifyResult.Error("Package is forbidden by policy")
        }

        val stageDir = File(verifyRootDir(ctx), cleanPkg)
        try {
            if (stageDir.exists()) stageDir.deleteRecursively()
            stageDir.mkdirs()
            val tmpFile = File(stageDir, "candidate.bin")
            copyUriToFile(ctx, uri, tmpFile)

            val inspected = inspectArchive(ctx, tmpFile, stageDir) ?: run {
                stageDir.deleteRecursively()
                return VerifyResult.Error("File is not a valid APK or split XAPK/APKS package")
            }
            if (inspected.packageName != cleanPkg) {
                stageDir.deleteRecursively()
                return VerifyResult.Error("Package mismatch (expected $cleanPkg, got ${inspected.packageName})")
            }
            if (entry.certSha256.isNotEmpty()) {
                if (inspected.certSha256.isEmpty() || !entry.certSha256.equals(inspected.certSha256, ignoreCase = true)) {
                    stageDir.deleteRecursively()
                    return VerifyResult.Error("Certificate SHA-256 does not match the registered APK")
                }
            }
            val finalName = if (inspected.isBundle) HOSTED_XAPK_NAME else HOSTED_APK_NAME
            val prepared = File(stageDir, finalName)
            if (prepared.exists()) prepared.delete()
            if (!tmpFile.renameTo(prepared)) {
                copyFile(tmpFile, prepared)
                tmpFile.delete()
            }
            return VerifyResult.Ready(entry, prepared, inspected.isBundle)
        } catch (t: Throwable) {
            try { stageDir.deleteRecursively() } catch (_: Throwable) {}
            return VerifyResult.Error(t.message ?: "Verification failed")
        }
    }

    /** Deletes all hosted APK files, cached icons, index metadata, and verification staging files. */
    fun clearAll(context: Context) {
        val ctx = context.applicationContext
        synchronized(fileLock) {
            try {
                readIndexLocked(ctx).forEach { StoreIconLoader.evictMemory(it.packageName) }
            } catch (_: Throwable) {}
            try { rootDir(ctx).deleteRecursively() } catch (_: Throwable) {}
            try { verifyRootDir(ctx).deleteRecursively() } catch (_: Throwable) {}
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // INTERNALS
    // ─────────────────────────────────────────────────────────────────────────

    private fun inspectArchive(context: Context, file: File, workDir: File): InspectedArchive? {
        return when (val prep = SplitApkInstaller.prepareForInstall(context, file, null)) {
            is SplitApkInstaller.PrepareResult.Error -> null
            SplitApkInstaller.PrepareResult.SingleApk -> {
                inspectSingleApk(context, file, isBundle = false)
            }
            is SplitApkInstaller.PrepareResult.ReadySplits -> {
                val baseTmp = File(workDir, "inspect_base_${System.nanoTime()}.apk")
                try {
                    SplitApkInstaller.extractEntryToTempFile(file, prep.base.entryName, baseTmp)
                    inspectSingleApk(context, baseTmp, isBundle = true)
                } finally {
                    try { baseTmp.delete() } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun inspectSingleApk(context: Context, apkFile: File, isBundle: Boolean): InspectedArchive? {
        val manifestBytes = readManifestBytes(apkFile) ?: return null
        val manifest = BinaryManifestParser.parse(manifestBytes) ?: return null
        val pkg = manifest.packageName?.trim() ?: return null
        if (!isSafePackageName(pkg)) return null

        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info: PackageInfo? = try {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } catch (_: Throwable) {
            null
        }
        val appInfo = info?.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }
        val label = try {
            if (appInfo != null) pm.getApplicationLabel(appInfo).toString().trim() else ""
        } catch (_: Throwable) {
            ""
        }.ifEmpty { PlayStoreCatalog.fallbackLabel(pkg) }

        val versionName = info?.versionName?.trim().takeUnless { it.isNullOrEmpty() }
            ?: manifest.versionName.orEmpty()
        val versionCode = when {
            info != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> info.longVersionCode
            info != null -> @Suppress("DEPRECATION") info.versionCode.toLong()
            else -> manifest.versionCode
        }.coerceAtLeast(0L)

        val certSha = info?.let { extractFirstCertSha256(it) }.orEmpty()
        val iconBytes = try {
            if (appInfo != null) {
                val drawable = pm.getApplicationIcon(appInfo)
                drawableToPngBytes(drawable, ICON_MAX_PX)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }

        return InspectedArchive(
            packageName = pkg,
            label = label,
            versionName = versionName,
            versionCode = versionCode,
            certSha256 = certSha,
            isBundle = isBundle,
            iconBytes = iconBytes
        )
    }

    private fun extractFirstCertSha256(info: PackageInfo): String {
        return try {
            val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val si = info.signingInfo ?: return ""
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            } else {
                @Suppress("DEPRECATION")
                info.signatures
            }
            val first = sigs?.firstOrNull() ?: return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(first.toByteArray())
            digest.joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            ""
        }
    }

    private fun readManifestBytes(apkFile: File): ByteArray? = try {
        ZipFile(apkFile).use { zip ->
            val entry = zip.getEntry("AndroidManifest.xml") ?: return null
            zip.getInputStream(entry).use { input ->
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > SplitApkBundle.MAX_MANIFEST_BYTES) return null
                    baos.write(buf, 0, n)
                }
                baos.toByteArray()
            }
        }
    } catch (_: Throwable) {
        null
    }

    private fun copyUriToFile(context: Context, uri: Uri, dest: File): Long {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open selected file")
        var total = 0L
        input.use { src ->
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = src.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > PublicStorePolicy.MAX_DOWNLOAD_BYTES) {
                        throw IOException("File exceeds maximum allowed size (512 MB)")
                    }
                    out.write(buf, 0, n)
                }
            }
        }
        if (total < 100L) {
            throw IOException("Selected file is empty or too small")
        }
        return total
    }

    private fun copyFile(src: File, dest: File) {
        src.inputStream().use { input ->
            FileOutputStream(dest).use { out ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        }
    }

    private fun drawableToPngBytes(drawable: Drawable, maxPx: Int): ByteArray? = try {
        val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            val orig = drawable.bitmap
            if (orig.width > maxPx || orig.height > maxPx) {
                val scale = maxPx.toFloat() / maxOf(orig.width, orig.height).toFloat()
                Bitmap.createScaledBitmap(
                    orig,
                    (orig.width * scale).toInt().coerceAtLeast(1),
                    (orig.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                orig
            }
        } else {
            val w = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
            val h = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(maxPx) ?: maxPx
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                val canvas = Canvas(canvasBmp)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
            }
        }
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        baos.toByteArray().takeIf { it.size in 64..PublicStorePolicy.MAX_ICON_BYTES }
    } catch (_: Throwable) {
        null
    }

    private fun saveIconBytes(dir: File, rawBytes: ByteArray) {
        if (rawBytes.size > PublicStorePolicy.MAX_ICON_BYTES) return
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return

            if (!dir.exists() && !dir.mkdirs()) return
            val target = resolveChildFile(dir, ICON_FILE_NAME) ?: return
            val tmp = resolveChildFile(dir, "$ICON_FILE_NAME.tmp") ?: return

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= ICON_MAX_PX && bounds.outHeight / (sample * 2) >= ICON_MAX_PX) {
                sample *= 2
            }
            val bmp = BitmapFactory.decodeByteArray(
                rawBytes, 0, rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return
            FileOutputStream(tmp).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
            if (tmp.length() in 64L..PublicStorePolicy.MAX_ICON_BYTES.toLong()) {
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) tmp.delete()
            } else {
                tmp.delete()
            }
        } catch (_: Throwable) {}
    }

    private fun readIndexLocked(context: Context): List<LocalApkEntry> {
        val file = indexFile(context)
        if (!file.isFile) return emptyList()
        return try {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            val out = ArrayList<LocalApkEntry>(arr.length())
            val seen = HashSet<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pkg = o.optString("packageName", "").trim()
                if (!isSafePackageName(pkg) || !seen.add(pkg)) continue
                val mode = Mode.fromId(o.optString("mode", "")) ?: continue
                out.add(
                    LocalApkEntry(
                        packageName = pkg,
                        label = PlayStoreCatalog.cleanLabel(o.optString("label", ""), pkg),
                        mode = mode,
                        versionName = o.optString("versionName", "").trim(),
                        versionCode = o.optLong("versionCode", 0L).coerceAtLeast(0L),
                        certSha256 = normalizeSha256(o.optString("certSha256", "")),
                        fileName = o.optString("fileName", "").trim(),
                        fileSize = o.optLong("fileSize", 0L).coerceAtLeast(0L),
                        isBundle = o.optBoolean("isBundle", false),
                        addedAt = o.optLong("addedAt", 0L).coerceAtLeast(0L)
                    )
                )
            }
            out
        } catch (t: Throwable) {
            Log.w(TAG, "Could not read local store index: ${t.message}")
            emptyList()
        }
    }

    private fun writeIndexLocked(context: Context, entries: List<LocalApkEntry>): Boolean {
        val dir = rootDir(context)
        if (!dir.exists() && !dir.mkdirs()) return false
        val target = indexFile(context)
        val tmp = File(dir, "$INDEX_FILE_NAME.tmp")
        return try {
            val arr = JSONArray()
            for (e in entries) {
                val o = JSONObject()
                o.put("packageName", e.packageName)
                o.put("label", e.label)
                o.put("mode", e.mode.id)
                o.put("versionName", e.versionName)
                o.put("versionCode", e.versionCode)
                if (e.certSha256.isNotEmpty()) o.put("certSha256", e.certSha256)
                if (e.fileName.isNotEmpty()) o.put("fileName", e.fileName)
                o.put("fileSize", e.fileSize)
                o.put("isBundle", e.isBundle)
                o.put("addedAt", e.addedAt)
                arr.put(o)
            }
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                false
            } else {
                true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not write local store index: ${t.message}")
            try { tmp.delete() } catch (_: Throwable) {}
            false
        }
    }
}
