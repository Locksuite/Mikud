package org.mikud.app.mdm

import android.content.Context
import android.os.Environment
import org.mikud.app.MikudApplication
import org.mikud.app.util.PrefsHelper
import java.io.File
import java.util.Locale

/**
 * Selective blocking of **WhatsApp videos and GIFs**, keeping PDFs, photos, voice notes and audio
 * working. This is the lighter counterpart to [WhatsAppMediaPolicy] (which cuts the whole media
 * server, "text & calls only"): here chat media keeps flowing, only video and GIF are targeted.
 *
 * Four layers gated behind [KEY_ENABLED]:
 *  1. DNS: GIF sources `tenor.com` and `giphy.com` are FORCE_BLOCK-ed.
 *  2. Folder cleaning: FileObserver instances in the watchdog foreground service delete files that
 *     land in the "WhatsApp Video" and "WhatsApp Animated Gifs" folders (including `Sent` and
 *     `Private` subdirectories). Never touches Documents, Images, Voice Notes or Audio.
 *  3. Accessibility: best-effort bounce of WhatsApp's in-app video viewer.
 *  4. Optional external intents ([KEY_INTENT_BLOCK]): stub activity claiming video MIME `ACTION_VIEW`.
 */
object WhatsAppVideoPolicy {

    const val KEY_ENABLED = "whatsapp_block_video_gif"
    const val KEY_INTENT_BLOCK = "whatsapp_block_external_video_intents"

    /** GIF sources used by WhatsApp's GIF search. Blocked by DNS when the switch is on. */
    val BLOCK_DOMAINS: List<String> = listOf(
        "tenor.com",
        "giphy.com"
    )

    /** WhatsApp packages whose media folders are watched. */
    private val PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** Video and GIF file extensions deleted from the watched folders. */
    val VIDEO_GIF_EXTENSIONS = setOf("mp4", "3gp", "mkv", "mov", "avi", "webm", "gif")

    /**
     * Pure name test used by [WhatsAppMediaCleaner] to decide what to delete. True ONLY for the
     * video/GIF extensions in [VIDEO_GIF_EXTENSIONS]. Everything else is preserved.
     */
    fun isVideoOrGifFileName(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT) in VIDEO_GIF_EXTENSIONS

    fun isEnabled(context: Context): Boolean = try {
        MikudApplication.isStorageUnlocked(context) &&
            PrefsHelper.getMdmPrefs(context).getBoolean(KEY_ENABLED, false)
    } catch (_: Throwable) {
        false
    }

    fun setEnabled(context: Context, value: Boolean) {
        try {
            PrefsHelper.getMdmPrefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
        } catch (_: Throwable) {}
    }

    fun isIntentBlockEnabled(context: Context): Boolean = try {
        MikudApplication.isStorageUnlocked(context) &&
            PrefsHelper.getMdmPrefs(context).getBoolean(KEY_INTENT_BLOCK, false)
    } catch (_: Throwable) {
        false
    }

    fun setIntentBlockEnabled(context: Context, value: Boolean) {
        try {
            PrefsHelper.getMdmPrefs(context).edit().putBoolean(KEY_INTENT_BLOCK, value).apply()
        } catch (_: Throwable) {}
    }

    /**
     * Returns all existing "WhatsApp Video" and "WhatsApp Animated Gifs" directories (including
     * `Sent` and `Private` subdirectories) across both modern (`Android/media/<pkg>/...`) and
     * legacy (`/sdcard/WhatsApp/...`) storage layouts.
     */
    fun mediaFolders(): List<File> {
        val ext = try { Environment.getExternalStorageDirectory() } catch (_: Throwable) { null } ?: return emptyList()
        val roots = ArrayList<File>(8)
        for (pkg in PACKAGES) {
            val label = if (pkg == "com.whatsapp.w4b") "WhatsApp Business" else "WhatsApp"
            val videoLabel = if (pkg == "com.whatsapp.w4b") "WhatsApp Business Video" else "WhatsApp Video"
            val gifLabel = if (pkg == "com.whatsapp.w4b") "WhatsApp Business Animated Gifs" else "WhatsApp Animated Gifs"

            val modernBase = File(ext, "Android/media/$pkg/$label/Media")
            roots.add(File(modernBase, videoLabel))
            roots.add(File(modernBase, gifLabel))

            val legacyBase = File(ext, "$label/Media")
            roots.add(File(legacyBase, videoLabel))
            roots.add(File(legacyBase, gifLabel))
        }
        val out = LinkedHashSet<File>()
        for (dir in roots) {
            if (dir.isDirectory) {
                out.add(dir)
                val sent = File(dir, "Sent")
                if (sent.isDirectory) out.add(sent)
                val priv = File(dir, "Private")
                if (priv.isDirectory) out.add(priv)
            }
        }
        return out.toList()
    }
}
