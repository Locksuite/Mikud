package org.mikud.app.mdm

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.mikud.app.R
import org.mikud.app.provisioning.RomAutoEnroll
import org.mikud.app.ui.store.MikudStoreActivity
import org.mikud.app.ui.verification.GoogleVerificationActivity
import org.mikud.app.util.PrefsHelper

/**
 * Android layer managing optional home-screen shortcuts for:
 *  - Mikud Store (`MikudStoreActivity`)
 *  - Google Verification (`GoogleVerificationActivity`)
 *
 * Uses `ShortcutManagerCompat.requestPinShortcut` instead of secondary `<activity-alias>` entries
 * so the app always exposes strictly one launcher icon (`.LauncherAlias`).
 */
object LauncherIconsManager {

    private const val TAG = "LauncherIconsManager"
    private const val KEY_LAUNCHER_VERSION = "launcher_packages_version"

    private fun prefs(context: Context) = PrefsHelper.getMdmPrefs(context.applicationContext)

    private fun isPurged(context: Context): Boolean = try {
        prefs(context).getBoolean("mikud_purged", false)
    } catch (_: Throwable) {
        false
    }

    private fun isStoreOpen(context: Context): Boolean = try {
        PlayStoreManager.isOpen(context)
    } catch (_: Throwable) {
        false
    }

    fun isRequestPinShortcutSupported(context: Context): Boolean = try {
        ShortcutManagerCompat.isRequestPinShortcutSupported(context.applicationContext)
    } catch (t: Throwable) {
        Log.w(TAG, "isRequestPinShortcutSupported failed: ${t.message}")
        false
    }

    fun canPinStoreShortcut(context: Context): Boolean {
        val ctx = context.applicationContext
        return LauncherIconsPolicy.canPinStoreShortcut(
            storeOpen = isStoreOpen(ctx),
            purged = isPurged(ctx),
            offlineRom = RomAutoEnroll.isOfflineRomMode(),
            pinSupported = isRequestPinShortcutSupported(ctx)
        )
    }

    fun canPinGoogleVerifyShortcut(context: Context): Boolean {
        val ctx = context.applicationContext
        return LauncherIconsPolicy.canPinGoogleVerifyShortcut(
            purged = isPurged(ctx),
            offlineRom = RomAutoEnroll.isOfflineRomMode(),
            pinSupported = isRequestPinShortcutSupported(ctx)
        )
    }

    fun requestPinStoreShortcut(context: Context): Boolean {
        val ctx = context.applicationContext
        if (!canPinStoreShortcut(ctx)) return false
        return try {
            val intent = Intent(ctx, MikudStoreActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val shortcut = ShortcutInfoCompat.Builder(ctx, LauncherIconsPolicy.SHORTCUT_ID_STORE_PINNED)
                .setShortLabel(ctx.getString(R.string.store_app_label))
                .setLongLabel(ctx.getString(R.string.ui_login_store_and_updates))
                .setIcon(IconCompat.createWithResource(ctx, R.mipmap.ic_store_app))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(ctx, shortcut, null)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not request pinned Store shortcut: ${t.message}")
            false
        }
    }

    fun requestPinGoogleVerifyShortcut(context: Context): Boolean {
        val ctx = context.applicationContext
        if (!canPinGoogleVerifyShortcut(ctx)) return false
        return try {
            val intent = Intent(ctx, GoogleVerificationActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val shortcut = ShortcutInfoCompat.Builder(ctx, LauncherIconsPolicy.SHORTCUT_ID_GOOGLE_VERIFY_PINNED)
                .setShortLabel(ctx.getString(R.string.widget_verify_label))
                .setLongLabel(ctx.getString(R.string.widget_verify_label))
                .setIcon(IconCompat.createWithResource(ctx, R.mipmap.ic_google_verify_app))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.requestPinShortcut(ctx, shortcut, null)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not request pinned Google Verification shortcut: ${t.message}")
            false
        }
    }

    fun isGoogleVerifyIconUserVisible(context: Context): Boolean = try {
        prefs(context).getBoolean(
            LauncherIconsPolicy.PREF_GOOGLE_VERIFY_ICON_VISIBLE,
            LauncherIconsPolicy.DEFAULT_GOOGLE_VERIFY_ICON_VISIBLE
        )
    } catch (_: Throwable) {
        LauncherIconsPolicy.DEFAULT_GOOGLE_VERIFY_ICON_VISIBLE
    }

    fun isStoreIconUserVisible(context: Context): Boolean = try {
        prefs(context).getBoolean(
            LauncherIconsPolicy.PREF_STORE_ICON_VISIBLE,
            LauncherIconsPolicy.DEFAULT_STORE_ICON_VISIBLE
        )
    } catch (_: Throwable) {
        LauncherIconsPolicy.DEFAULT_STORE_ICON_VISIBLE
    }

    fun shouldShowGoogleVerifyIcon(context: Context): Boolean {
        val ctx = context.applicationContext
        return LauncherIconsPolicy.shouldExposeGoogleVerifyShortcut(
            userVisible = isGoogleVerifyIconUserVisible(ctx),
            purged = isPurged(ctx),
            offlineRom = RomAutoEnroll.isOfflineRomMode()
        )
    }

    fun shouldShowStoreIcon(context: Context): Boolean {
        val ctx = context.applicationContext
        return LauncherIconsPolicy.shouldExposeStoreShortcut(
            storeOpen = isStoreOpen(ctx),
            userVisible = isStoreIconUserVisible(ctx),
            purged = isPurged(ctx),
            offlineRom = RomAutoEnroll.isOfflineRomMode()
        )
    }

    fun setGoogleVerifyIconUserVisible(context: Context, visible: Boolean): Boolean {
        val ctx = context.applicationContext
        return try {
            prefs(ctx).edit()
                .putBoolean(LauncherIconsPolicy.PREF_GOOGLE_VERIFY_ICON_VISIBLE, visible)
                .putLong(KEY_LAUNCHER_VERSION, System.currentTimeMillis())
                .commit()
            syncAll(ctx)
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Could not update Google Verification shortcut preference: ${e.message}")
            false
        }
    }

    fun setStoreIconUserVisible(context: Context, visible: Boolean): Boolean {
        val ctx = context.applicationContext
        return try {
            prefs(ctx).edit()
                .putBoolean(LauncherIconsPolicy.PREF_STORE_ICON_VISIBLE, visible)
                .putLong(KEY_LAUNCHER_VERSION, System.currentTimeMillis())
                .commit()
            syncAll(ctx)
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Could not update Store shortcut preference: ${e.message}")
            false
        }
    }

    fun syncAll(context: Context) {
        val ctx = context.applicationContext
        try {
            val purged = isPurged(ctx)
            val offlineRom = RomAutoEnroll.isOfflineRomMode()
            if (purged || offlineRom) {
                disableAllOptional(ctx)
                return
            }
            val existingPinnedIds = existingPinnedShortcutIds(ctx)
            if (existingPinnedIds.isEmpty()) return

            val storeOpen = isStoreOpen(ctx)
            val storeUserVisible = isStoreIconUserVisible(ctx)
            val verifyUserVisible = isGoogleVerifyIconUserVisible(ctx)

            val toDisable = LauncherIconsPolicy.pinnedShortcutsToDisable(
                storeOpen = storeOpen,
                storeUserVisible = storeUserVisible,
                verifyUserVisible = verifyUserVisible,
                purged = purged,
                offlineRom = offlineRom
            ).filter { it in existingPinnedIds }

            val toEnable = LauncherIconsPolicy.pinnedShortcutsToEnable(
                storeOpen = storeOpen,
                storeUserVisible = storeUserVisible,
                verifyUserVisible = verifyUserVisible,
                purged = purged,
                offlineRom = offlineRom
            ).filter { it in existingPinnedIds }

            if (toDisable.isNotEmpty()) {
                ShortcutManagerCompat.disableShortcuts(ctx, toDisable, ctx.getString(R.string.app_name))
            }
            if (toEnable.isNotEmpty()) {
                ShortcutManagerCompat.enableShortcuts(
                    ctx,
                    toEnable.mapNotNull { id -> buildShortcutForId(ctx, id) }
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "syncAll failed: ${e.message}")
        }
    }

    fun disableAllOptional(context: Context) {
        val ctx = context.applicationContext
        try {
            val existingPinnedIds = existingPinnedShortcutIds(ctx)
                .filter { it in LauncherIconsPolicy.PINNED_SHORTCUT_IDS }
            if (existingPinnedIds.isNotEmpty()) {
                ShortcutManagerCompat.disableShortcuts(
                    ctx,
                    existingPinnedIds,
                    ctx.getString(R.string.app_name)
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "disableShortcuts failed: ${e.message}")
        }
        try {
            ShortcutManagerCompat.removeAllDynamicShortcuts(ctx)
        } catch (e: Throwable) {
            Log.w(TAG, "removeAllDynamicShortcuts failed: ${e.message}")
        }
    }

    private fun existingPinnedShortcutIds(ctx: Context): Set<String> = try {
        ShortcutManagerCompat.getShortcuts(ctx, ShortcutManagerCompat.FLAG_MATCH_PINNED)
            .map { it.id }
            .toSet()
    } catch (_: Throwable) {
        emptySet()
    }

    private fun buildShortcutForId(ctx: Context, id: String): ShortcutInfoCompat? = when (id) {
        LauncherIconsPolicy.SHORTCUT_ID_STORE_PINNED -> {
            val intent = Intent(ctx, MikudStoreActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            ShortcutInfoCompat.Builder(ctx, id)
                .setShortLabel(ctx.getString(R.string.store_app_label))
                .setLongLabel(ctx.getString(R.string.ui_login_store_and_updates))
                .setIcon(IconCompat.createWithResource(ctx, R.mipmap.ic_store_app))
                .setIntent(intent)
                .build()
        }
        LauncherIconsPolicy.SHORTCUT_ID_GOOGLE_VERIFY_PINNED -> {
            val intent = Intent(ctx, GoogleVerificationActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            ShortcutInfoCompat.Builder(ctx, id)
                .setShortLabel(ctx.getString(R.string.widget_verify_label))
                .setLongLabel(ctx.getString(R.string.widget_verify_label))
                .setIcon(IconCompat.createWithResource(ctx, R.mipmap.ic_google_verify_app))
                .setIntent(intent)
                .build()
        }
        else -> null
    }
}
