package org.mikud.app.mdm

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import org.mikud.app.provisioning.RomAutoEnroll
import org.mikud.app.util.PrefsHelper

/**
 * Android layer managing optional standalone launcher icons:
 *  - Google Verification (`.GoogleVerifyLauncherAlias`)
 *  - Mikud Store (`.StoreLauncherAlias`)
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
        return LauncherIconsPolicy.shouldEnableGoogleVerifyIcon(
            userVisible = isGoogleVerifyIconUserVisible(ctx),
            purged = isPurged(ctx),
            offlineRom = RomAutoEnroll.isOfflineRomMode()
        )
    }

    fun shouldShowStoreIcon(context: Context): Boolean {
        val ctx = context.applicationContext
        val storeOpen = try {
            PlayStoreManager.isOpen(ctx)
        } catch (_: Throwable) {
            false
        }
        return LauncherIconsPolicy.shouldEnableStoreIcon(
            storeOpen = storeOpen,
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
            Log.w(TAG, "Could not update Google Verification icon visibility: ${e.message}")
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
            Log.w(TAG, "Could not update Store icon visibility: ${e.message}")
            false
        }
    }

    fun syncAll(context: Context) {
        val ctx = context.applicationContext
        try {
            val pm = ctx.packageManager
            applyAliasState(
                pm = pm,
                ctx = ctx,
                aliasName = LauncherIconsPolicy.GOOGLE_VERIFY_ALIAS,
                targetEnabled = shouldShowGoogleVerifyIcon(ctx),
                manifestDefaultEnabled = true
            )
            applyAliasState(
                pm = pm,
                ctx = ctx,
                aliasName = LauncherIconsPolicy.STORE_ALIAS,
                targetEnabled = shouldShowStoreIcon(ctx),
                manifestDefaultEnabled = false
            )
        } catch (e: Throwable) {
            Log.w(TAG, "syncAll failed: ${e.message}")
        }
    }

    fun disableAllOptional(context: Context) {
        val ctx = context.applicationContext
        try {
            val pm = ctx.packageManager
            applyAliasState(
                pm = pm,
                ctx = ctx,
                aliasName = LauncherIconsPolicy.GOOGLE_VERIFY_ALIAS,
                targetEnabled = false,
                manifestDefaultEnabled = true
            )
            applyAliasState(
                pm = pm,
                ctx = ctx,
                aliasName = LauncherIconsPolicy.STORE_ALIAS,
                targetEnabled = false,
                manifestDefaultEnabled = false
            )
        } catch (e: Throwable) {
            Log.w(TAG, "disableAllOptional failed: ${e.message}")
        }
    }

    private fun applyAliasState(
        pm: PackageManager,
        ctx: Context,
        aliasName: String,
        targetEnabled: Boolean,
        manifestDefaultEnabled: Boolean
    ) {
        try {
            val comp = ComponentName(ctx, aliasName)
            val current = pm.getComponentEnabledSetting(comp)
            if (!LauncherIconsPolicy.needsComponentStateChange(current, targetEnabled, manifestDefaultEnabled)) {
                return
            }
            val targetState = if (targetEnabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(comp, targetState, PackageManager.DONT_KILL_APP)
        } catch (e: Throwable) {
            Log.w(TAG, "Could not update state of $aliasName (enabled=$targetEnabled): ${e.message}")
        }
    }
}
