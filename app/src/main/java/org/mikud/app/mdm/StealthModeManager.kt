package org.mikud.app.mdm

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import org.mikud.app.util.PrefsHelper

/**
 * Manages Mikud stealth mode (hiding the single `.LauncherAlias` entry) with deferred component
 * state synchronization so toggling stealth mode ON from `DashboardActivity` does NOT immediately
 * kill/finish the visible dashboard.
 */
object StealthModeManager {

    private const val TAG = "StealthModeManager"
    const val LAUNCHER_ALIAS_COMPONENT = "org.mikud.app.LauncherAlias"
    const val PREF_STEALTH_ENABLED = "stealth_mode_enabled"

    private val lock = Any()

    @Volatile
    private var isDashboardForeground: Boolean = false

    @Volatile
    private var isLaunchingInternalFlow: Boolean = false

    private fun prefs(context: Context) = PrefsHelper.getMdmPrefs(context.applicationContext)

    private fun isPurged(context: Context): Boolean = try {
        prefs(context).getBoolean("mikud_purged", false)
    } catch (_: Throwable) {
        false
    }

    /**
     * Returns the desired stealth mode state. Falls back to inspecting `.LauncherAlias`'s current
     * PackageManager state if the preference has not been written yet (migration from older builds).
     */
    fun isStealthEnabled(context: Context): Boolean {
        val ctx = context.applicationContext
        return try {
            val mdmPrefs = prefs(ctx)
            if (mdmPrefs.contains(PREF_STEALTH_ENABLED)) {
                mdmPrefs.getBoolean(PREF_STEALTH_ENABLED, false)
            } else {
                val aliasComponent = ComponentName(ctx, LAUNCHER_ALIAS_COMPONENT)
                ctx.packageManager.getComponentEnabledSetting(aliasComponent) ==
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
        } catch (t: Throwable) {
            Log.w(TAG, "isStealthEnabled failed: ${t.message}")
            false
        }
    }

    /**
     * Marks whether `DashboardActivity` is currently in the foreground. When leaving the foreground
     * outside an internal flow, any deferred disable of `.LauncherAlias` is applied safely.
     */
    fun setDashboardForeground(context: Context, foreground: Boolean) {
        synchronized(lock) {
            isDashboardForeground = foreground
            if (foreground) {
                isLaunchingInternalFlow = false
            }
        }
        if (!foreground && !isLaunchingInternalFlow) {
            syncComponentState(context.applicationContext, isDashboardForeground = false)
        }
    }

    /**
     * Marks that the dashboard is temporarily launching an internal sub-screen or system picker so
     * leaving `onStop()` does not disable `.LauncherAlias` mid-flow.
     */
    fun setLaunchingInternalFlow(launching: Boolean) {
        synchronized(lock) {
            isLaunchingInternalFlow = launching
        }
    }

    fun isLaunchingInternalFlow(): Boolean = isLaunchingInternalFlow

    /**
     * Persists the stealth preference immediately. Re-enabling `.LauncherAlias` (`enabled == false`)
     * applies right away when [applyNowIfSafe] is true; disabling it (`enabled == true`) is deferred
     * whenever the dashboard is in the foreground or launching an internal flow.
     */
    fun setStealthEnabled(
        context: Context,
        enabled: Boolean,
        applyNowIfSafe: Boolean = true
    ): Boolean {
        val ctx = context.applicationContext
        return try {
            val saved = prefs(ctx).edit()
                .putBoolean(PREF_STEALTH_ENABLED, enabled)
                .commit()
            if (applyNowIfSafe) {
                syncComponentState(ctx, isDashboardForeground = isDashboardForeground)
            }
            saved
        } catch (t: Throwable) {
            Log.w(TAG, "setStealthEnabled($enabled) failed: ${t.message}")
            false
        }
    }

    /**
     * Idempotently applies `.LauncherAlias`'s enabled state to match [isStealthEnabled].
     * When stealth is ON and [isDashboardForeground] (or [isLaunchingInternalFlow]) is true,
     * disabling is deferred so the visible dashboard is never torn down.
     */
    fun syncComponentState(
        context: Context,
        isDashboardForeground: Boolean = this.isDashboardForeground
    ) {
        val ctx = context.applicationContext
        synchronized(lock) {
            try {
                val purged = isPurged(ctx)
                val wantStealth = !purged && isStealthEnabled(ctx)
                if (wantStealth && (isDashboardForeground || isLaunchingInternalFlow)) {
                    return
                }
                val pm = ctx.packageManager
                val aliasComponent = ComponentName(ctx, LAUNCHER_ALIAS_COMPONENT)
                val current = pm.getComponentEnabledSetting(aliasComponent)
                val currentlyDisabled = current == PackageManager.COMPONENT_ENABLED_STATE_DISABLED

                if (wantStealth && !currentlyDisabled) {
                    pm.setComponentEnabledSetting(
                        aliasComponent,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                } else if (!wantStealth && currentlyDisabled) {
                    pm.setComponentEnabledSetting(
                        aliasComponent,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            } catch (t: Throwable) {
                Log.w(TAG, "syncComponentState failed: ${t.message}")
            }
        }
    }

    /**
     * Clears stealth mode and unconditionally re-enables `.LauncherAlias` (used during device
     * release / uninstall).
     */
    fun resetForRelease(context: Context) {
        val ctx = context.applicationContext
        synchronized(lock) {
            isLaunchingInternalFlow = false
            try {
                prefs(ctx).edit().putBoolean(PREF_STEALTH_ENABLED, false).commit()
            } catch (t: Throwable) {
                Log.w(TAG, "Could not clear stealth pref on release: ${t.message}")
            }
            try {
                val aliasComponent = ComponentName(ctx, LAUNCHER_ALIAS_COMPONENT)
                ctx.packageManager.setComponentEnabledSetting(
                    aliasComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Could not re-enable launcher alias on release: ${t.message}")
            }
        }
    }
}
