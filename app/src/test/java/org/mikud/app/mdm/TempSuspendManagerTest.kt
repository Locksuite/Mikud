package org.mikud.app.mdm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TempSuspendManagerTest {

    private class FakeClock(
        var wall: Long = 1_750_000_000_000L,
        var elapsed: Long = 10_000L,
        var boot: Int = 5
    ) : TempSuspendManager.Clock {
        override fun nowWallMs(): Long = wall
        override fun elapsedRealtimeMs(): Long = elapsed
        override fun bootCount(): Int = boot

        fun advance(ms: Long) {
            wall += ms
            elapsed += ms
        }
    }

    private class FakeStore : TempSuspendManager.StateStore {
        var flag: Boolean = false
        var state: TempInstallWindowClock.WindowState? = null
        var lastReason: String? = null
        var silentCleared: Boolean = false

        override fun isFlagActive(): Boolean = flag
        override fun read(): TempInstallWindowClock.WindowState? = if (flag) state else null
        override fun write(state: TempInstallWindowClock.WindowState) {
            this.flag = state.active
            this.state = state
            this.lastReason = null
            this.silentCleared = false
        }

        override fun clear(reason: String?) {
            this.flag = false
            this.state = null
            this.lastReason = reason
        }

        override fun clearAllSilent() {
            this.flag = false
            this.state = null
            this.lastReason = null
            this.silentCleared = true
        }
    }

    private fun newFixture(): Triple<FakeClock, FakeStore, TempSuspendManager.Core> {
        val clock = FakeClock()
        val store = FakeStore()
        val events = mutableListOf<String>()
        val core = TempSuspendManager.Core(
            clock = clock,
            store = store,
            onScheduleAlarm = { events.add("schedule:$it") },
            onCancelAlarm = { events.add("cancel") },
            onStartSuspend = { events.add("suspend") },
            onResumeLock = { events.add("resume:$it") }
        )
        return Triple(clock, store, core)
    }

    @Test
    fun `presets and bounds are valid`() {
        assertEquals(listOf(15, 30, 60, 120, 240, 480), TempSuspendManager.DURATION_PRESETS_MIN)
        val (_, _, core) = newFixture()
        assertEquals(0L, core.start(0))
        assertEquals(0L, core.start(-5))
        assertEquals(0L, core.start(TempSuspendManager.MAX_DURATION_MIN + 1))
        assertFalse(core.isActive())
    }

    @Test
    fun `start sets deadline, tracks remaining millis and ceil minutes, and expires on wall clock`() {
        val (clock, store, core) = newFixture()
        val deadline = core.start(30)
        assertEquals(clock.wall + 30L * 60_000L, deadline)
        assertTrue(core.isActive())
        assertEquals(30L * 60_000L, core.remainingMillis())
        assertEquals(30, core.remainingMinutesCeil())

        // Advance 10 min + 1 ms -> 19 min 59.999 s left -> ceil is 20
        clock.advance(10L * 60_000L + 1L)
        assertTrue(core.isActive())
        assertEquals(20, core.remainingMinutesCeil())
        assertFalse(core.checkAndExpire())

        // Reach deadline -> expires and clears
        clock.advance(20L * 60_000L)
        assertTrue(core.checkAndExpire())
        assertFalse(core.isActive())
        assertEquals(0L, core.remainingMillis())
        assertEquals(0, core.remainingMinutesCeil())
        assertFalse(store.flag)
    }

    @Test
    fun `monotonic elapsedRealtime expires even if wall clock is rolled back`() {
        val (clock, _, core) = newFixture()
        core.start(15)
        // User rolls wall clock back 5 hours while elapsedRealtime advances 15 minutes
        clock.wall -= 5L * 60L * 60_000L
        clock.elapsed += 15L * 60_000L
        assertTrue(core.checkAndExpire())
        assertFalse(core.isActive())
    }

    @Test
    fun `reboot preserves state and reschedules alarm until deadline`() {
        val clock = FakeClock()
        val store = FakeStore()
        var rescheduled = 0
        var resumed = 0
        val core = TempSuspendManager.Core(
            clock = clock,
            store = store,
            onScheduleAlarm = { rescheduled++ },
            onResumeLock = { resumed++ }
        )

        core.start(60)
        assertEquals(1, rescheduled)

        // Device reboots after 20 minutes
        clock.wall += 20L * 60_000L
        clock.boot += 1
        clock.elapsed = 30_000L // reset after reboot
        assertFalse(core.checkAndExpire())
        assertTrue(core.isActive())
        assertEquals(2, rescheduled)
        assertEquals(0, resumed)

        // Remaining time elapses
        clock.advance(41L * 60_000L)
        assertTrue(core.checkAndExpire())
        assertEquals(1, resumed)
    }

    @Test
    fun `cancel triggers resume and clearSilent removes all state without resuming`() {
        val clock = FakeClock()
        val store = FakeStore()
        var resumed = 0
        var cancelled = 0
        val core = TempSuspendManager.Core(
            clock = clock,
            store = store,
            onCancelAlarm = { cancelled++ },
            onResumeLock = { resumed++ }
        )

        core.start(30)
        core.cancel(resumeLock = true)
        assertFalse(core.isActive())
        assertEquals(1, resumed)
        assertEquals(1, cancelled)

        core.start(30)
        core.clearSilent()
        assertFalse(core.isActive())
        assertTrue(store.silentCleared)
        assertEquals(1, resumed) // NOT incremented by clearSilent
        assertEquals(2, cancelled)
    }

    @Test
    fun `corrupted state triggers expiry and re-lock`() {
        val clock = FakeClock()
        val store = FakeStore()
        var resumeReason: String? = null
        val core = TempSuspendManager.Core(
            clock = clock,
            store = store,
            onResumeLock = { resumeReason = it }
        )
        store.flag = true
        store.state = null
        assertTrue(core.checkAndExpire())
        assertEquals("invalid state", resumeReason)
        assertFalse(store.flag)
    }
}
