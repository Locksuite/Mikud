package org.mikud.app.mdm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import org.mikud.app.diag.DiagLog
import org.mikud.app.receiver.PackageReceiver
import org.mikud.app.util.PrefsHelper

/**
 * Timed Mikud suspension with the same anti-tamper dual-clock pattern as
 * [TempInstallWindowManager] / [TempInstallWindowClock]:
 *  - **Wall clock (`deadlineWall`)**: keeps advancing while the device is powered off.
 *  - **Monotonic accumulator (`accumulatedMs` from `elapsedRealtime`)**: keeps advancing
 *    even if the user rolls back the system clock.
 *  - Absorbs forward NTP jumps in the same boot cycle so freshly connected devices do not
 *    prematurely expire.
 *
 * Uses dedicated `temp_suspend_*` preference keys and alarm request code so it never
 * collides with [TempInstallWindowManager].
 */
object TempSuspendManager {

    private const val TAG = "TempSuspendManager"
    private const val ALARM_REQUEST_CODE = 9944

    const val ACTION_EXPIRED = "org.mikud.app.TEMP_SUSPEND_EXPIRED"

    /** Quick-pick duration presets in minutes (15m, 30m, 1h, 2h, 4h, 8h). */
    val DURATION_PRESETS_MIN: List<Int> = listOf(15, 30, 60, 120, 240, 480)
    const val MIN_DURATION_MIN: Int = 1
    const val MAX_DURATION_MIN: Int = 30 * 24 * 60 // 30 days, matches TempInstallWindowClock

    const val KEY_ACTIVE = "temp_suspend_active"
    private const val KEY_STARTED_AT = "temp_suspend_started_at"
    private const val KEY_DURATION_MS = "temp_suspend_duration_ms"
    private const val KEY_DEADLINE_WALL = "temp_suspend_deadline_wall"
    private const val KEY_ACCUM_MS = "temp_suspend_accumulated_ms"
    private const val KEY_LAST_ELAPSED = "temp_suspend_last_elapsed_ms"
    private const val KEY_LAST_BOOT_COUNT = "temp_suspend_last_boot_count"
    private const val KEY_LAST_WALL_SAMPLE = "temp_suspend_last_wall_sample"
    private const val KEY_LAST_EXPIRE_REASON = "temp_suspend_last_expire_reason"

    private const val DISK_SAVE_INTERVAL_MS = 60_000L

    /** Injectable clock for deterministic JVM unit tests. */
    interface Clock {
        fun nowWallMs(): Long
        fun elapsedRealtimeMs(): Long
        fun bootCount(): Int
    }

    /** Injectable persistence boundary for deterministic JVM unit tests. */
    internal interface StateStore {
        fun isFlagActive(): Boolean
        fun read(): TempInstallWindowClock.WindowState?
        fun write(state: TempInstallWindowClock.WindowState)
        fun clear(reason: String?)
        fun clearAllSilent()
    }

    /** Pure controller backing all [TempSuspendManager] operations. */
    internal class Core(
        private val clock: Clock,
        private val store: StateStore,
        private val onScheduleAlarm: (delayMs: Long) -> Unit = {},
        private val onCancelAlarm: () -> Unit = {},
        private val onStartSuspend: () -> Unit = {},
        private val onResumeLock: (reason: String) -> Unit = {}
    ) {
        private val lock = Any()
        @Volatile private var lastDiskSaveRealtime = 0L

        fun start(minutes: Int): Long {
            if (minutes !in MIN_DURATION_MIN..MAX_DURATION_MIN) return 0L
            val durationMs = minutes.toLong() * 60_000L
            val deadlineWall: Long
            synchronized(lock) {
                val nowWall = clock.nowWallMs()
                val elapsed = clock.elapsedRealtimeMs()
                val bootCount = clock.bootCount()
                val state = TempInstallWindowClock.createState(nowWall, elapsed, bootCount, durationMs)
                deadlineWall = state.deadlineWall
                lastDiskSaveRealtime = elapsed
                store.write(state)
                onScheduleAlarm(durationMs)
            }
            onStartSuspend()
            return deadlineWall
        }

        fun isActive(): Boolean {
            if (!store.isFlagActive()) return false
            val expired: Boolean
            synchronized(lock) {
                val state = store.read()
                if (state == null) {
                    expired = true
                } else {
                    val tick = TempInstallWindowClock.evaluate(
                        state,
                        clock.nowWallMs(),
                        clock.elapsedRealtimeMs(),
                        clock.bootCount()
                    )
                    if (!tick.expired && tick.active) return true
                    expired = true
                }
            }
            if (expired) checkAndExpire()
            return false
        }

        fun remainingMillis(): Long {
            if (!store.isFlagActive()) return 0L
            val state = store.read() ?: return 0L
            val tick = TempInstallWindowClock.evaluate(
                state,
                clock.nowWallMs(),
                clock.elapsedRealtimeMs(),
                clock.bootCount()
            )
            return tick.remainingMs
        }

        fun remainingMinutesCeil(): Int {
            val rem = remainingMillis()
            if (rem <= 0L) return 0
            return ((rem + 59_999L) / 60_000L).toInt()
        }

        /**
         * Evaluates the dual clock and expires the timed suspend if its deadline passed.
         * Returns `true` if a timed suspend just expired (or had corrupted state) and needs re-lock.
         */
        fun checkAndExpire(): Boolean {
            if (!store.isFlagActive()) return false
            val closeReason: String?
            synchronized(lock) {
                val state = store.read()
                if (state == null) {
                    store.clear("invalid state")
                    onCancelAlarm()
                    closeReason = "invalid state"
                } else {
                    val elapsed = clock.elapsedRealtimeMs()
                    val tick = TempInstallWindowClock.evaluate(
                        state,
                        clock.nowWallMs(),
                        elapsed,
                        clock.bootCount()
                    )
                    if (tick.expired) {
                        closeReason = tick.expireReason ?: "expired"
                        store.clear(closeReason)
                        onCancelAlarm()
                    } else {
                        closeReason = null
                        if (tick.rebootDetected ||
                            tick.updatedState.deadlineWall != state.deadlineWall ||
                            elapsed - lastDiskSaveRealtime >= DISK_SAVE_INTERVAL_MS
                        ) {
                            store.write(tick.updatedState)
                            lastDiskSaveRealtime = elapsed
                            if (tick.rebootDetected) {
                                onScheduleAlarm(tick.remainingMs.coerceAtLeast(1_000L))
                            }
                        }
                    }
                }
            }
            if (closeReason == null) return false
            onResumeLock(closeReason)
            return true
        }

        fun cancel(resumeLock: Boolean = true) {
            val wasActive: Boolean
            synchronized(lock) {
                wasActive = store.isFlagActive()
                store.clear("cancelled")
                onCancelAlarm()
            }
            if (resumeLock && wasActive) {
                onResumeLock("cancelled")
            }
        }

        fun clearSilent() {
            synchronized(lock) {
                store.clearAllSilent()
                onCancelAlarm()
            }
        }
    }

    private fun prefs(context: Context) = PrefsHelper.getMdmPrefs(context)

    private fun androidClock(context: Context): Clock = object : Clock {
        override fun nowWallMs(): Long = System.currentTimeMillis()
        override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
        override fun bootCount(): Int = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        } catch (_: Exception) {
            -1
        }
    }

    private fun androidStore(context: Context): StateStore = object : StateStore {
        override fun isFlagActive(): Boolean = prefs(context).getBoolean(KEY_ACTIVE, false)

        override fun read(): TempInstallWindowClock.WindowState? {
            val p = prefs(context)
            if (!p.getBoolean(KEY_ACTIVE, false)) return null
            val deadline = p.getLong(KEY_DEADLINE_WALL, 0L)
            val duration = p.getLong(KEY_DURATION_MS, 0L)
            if (deadline <= 0L || duration <= 0L) return null
            return TempInstallWindowClock.WindowState(
                active = true,
                startedAtWall = p.getLong(KEY_STARTED_AT, 0L),
                durationMs = duration,
                deadlineWall = deadline,
                accumulatedMs = p.getLong(KEY_ACCUM_MS, 0L),
                lastElapsedMs = p.getLong(KEY_LAST_ELAPSED, 0L),
                lastBootCount = p.getInt(KEY_LAST_BOOT_COUNT, -1),
                lastWallSample = p.getLong(KEY_LAST_WALL_SAMPLE, 0L)
            )
        }

        override fun write(state: TempInstallWindowClock.WindowState) {
            prefs(context).edit()
                .putBoolean(KEY_ACTIVE, state.active)
                .putLong(KEY_STARTED_AT, state.startedAtWall)
                .putLong(KEY_DURATION_MS, state.durationMs)
                .putLong(KEY_DEADLINE_WALL, state.deadlineWall)
                .putLong(KEY_ACCUM_MS, state.accumulatedMs)
                .putLong(KEY_LAST_ELAPSED, state.lastElapsedMs)
                .putInt(KEY_LAST_BOOT_COUNT, state.lastBootCount)
                .putLong(KEY_LAST_WALL_SAMPLE, state.lastWallSample)
                .remove(KEY_LAST_EXPIRE_REASON)
                .commit()
        }

        override fun clear(reason: String?) {
            val ed = prefs(context).edit()
                .putBoolean(KEY_ACTIVE, false)
                .remove(KEY_STARTED_AT)
                .remove(KEY_DURATION_MS)
                .remove(KEY_DEADLINE_WALL)
                .remove(KEY_ACCUM_MS)
                .remove(KEY_LAST_ELAPSED)
                .remove(KEY_LAST_BOOT_COUNT)
                .remove(KEY_LAST_WALL_SAMPLE)
            if (reason != null) ed.putString(KEY_LAST_EXPIRE_REASON, reason)
            ed.commit()
        }

        override fun clearAllSilent() {
            prefs(context).edit()
                .remove(KEY_ACTIVE)
                .remove(KEY_STARTED_AT)
                .remove(KEY_DURATION_MS)
                .remove(KEY_DEADLINE_WALL)
                .remove(KEY_ACCUM_MS)
                .remove(KEY_LAST_ELAPSED)
                .remove(KEY_LAST_BOOT_COUNT)
                .remove(KEY_LAST_WALL_SAMPLE)
                .remove(KEY_LAST_EXPIRE_REASON)
                .commit()
        }
    }

    private fun coreFor(context: Context): Core {
        val ctx = context.applicationContext
        return Core(
            clock = androidClock(ctx),
            store = androidStore(ctx),
            onScheduleAlarm = { delayMs -> scheduleAlarm(ctx, delayMs) },
            onCancelAlarm = { cancelAlarm(ctx) },
            onStartSuspend = {
                try {
                    PolicyManager(ctx).setMikudSuspended(true)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to suspend Mikud: ${e.message}")
                }
            },
            onResumeLock = { reason ->
                try {
                    PolicyManager(ctx).setMikudSuspended(false)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to re-lock Mikud after timed suspend ($reason): ${e.message}")
                }
                DiagLog.i("temp_suspend", "Timed suspend ended ($reason)")
                Log.i(TAG, "🔒 Timed Mikud suspend ended: $reason")
            }
        )
    }

    /**
     * Starts a timed Mikud suspension for [minutes] (must be within [MIN_DURATION_MIN]..[MAX_DURATION_MIN]).
     * Persists both wall-clock deadline and monotonic elapsedRealtime state, schedules an alarm,
     * suspends Mikud via [PolicyManager.setMikudSuspended], and returns the wall-clock deadline (ms)
     * or `0L` if [minutes] is out of bounds.
     */
    fun start(context: Context, minutes: Int): Long {
        val deadline = coreFor(context).start(minutes)
        if (deadline > 0L) {
            DiagLog.i("temp_suspend", "Timed suspend started for $minutes min")
            Log.i(TAG, "⏸ Timed Mikud suspend started for $minutes min")
        } else {
            Log.w(TAG, "Invalid timed suspend duration rejected: $minutes min")
        }
        return deadline
    }

    fun isActive(context: Context): Boolean = coreFor(context).isActive()

    fun remainingMillis(context: Context): Long = coreFor(context).remainingMillis()

    fun remainingMinutesCeil(context: Context): Int = coreFor(context).remainingMinutesCeil()

    /** Returns `true` if a timed suspend just expired and re-locking was triggered. */
    fun checkAndExpire(context: Context): Boolean = coreFor(context).checkAndExpire()

    /** Cancels an active timed suspend and resumes protection immediately ("Resume now"). */
    fun cancel(context: Context) {
        coreFor(context).cancel(resumeLock = true)
    }

    /** Silently removes all timed suspend prefs and cancels its alarm (for `DeviceRelease` clean uninstall). */
    fun clearSilent(context: Context) {
        coreFor(context).clearSilent()
    }

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, PackageReceiver::class.java).apply {
            action = ACTION_EXPIRED
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
    }

    private fun scheduleAlarm(context: Context, delayMs: Long) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pi = alarmPendingIntent(context)
            val triggerAt = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(5_000L)
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } else if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
                Log.w(TAG, "No exact-alarm permission: timed suspend expiry scheduled inexact")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not schedule timed suspend alarm: ${e.message}")
        }
    }

    private fun cancelAlarm(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(alarmPendingIntent(context))
        } catch (_: Exception) {
        }
    }
}
