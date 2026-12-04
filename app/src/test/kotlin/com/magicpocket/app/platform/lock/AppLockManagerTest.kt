package com.magicpocket.app.platform.lock

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.data.security.PinHasher
import com.magicpocket.domain.model.AppPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLockManagerTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle
            get() = registry
    }

    @Test
    fun `syncOnColdStart locks once when lockEnabled is true and stays idempotent`() {
        val clock = AppTestClock()
        val prefs = FakeAppPreferencesRepository(AppPreferences(lockEnabled = true))
        val manager = AppLockManager(prefs, clock, mainDispatcherRule.dispatcher, mainDispatcherRule.dispatcher)

        assertFalse(manager.isLocked.value)
        manager.syncOnColdStart(true)
        assertTrue(manager.isLocked.value)

        manager.onUserUnlocked()
        assertFalse(manager.isLocked.value)

        // Repeated cold start sync must not re-lock after unlock
        manager.syncOnColdStart(true)
        assertFalse(manager.isLocked.value)
    }

    @Test
    fun `background timeout boundary locks at elapsedMs == timeoutMs and stays unlocked below`() =
        runTest {
            val clock = AppTestClock()
            val prefs = FakeAppPreferencesRepository(AppPreferences(lockEnabled = true, lockTimeoutSec = 30))
            val io = StandardTestDispatcher(testScheduler)
            val main = mainDispatcherRule.dispatcher
            val manager = AppLockManager(prefs, clock, io, main)
            val owner = FakeLifecycleOwner()

            manager.syncOnColdStart(true)
            manager.onUserUnlocked()
            assertFalse(manager.isLocked.value)

            // Background and return after 29_999ms (< 30_000ms) -> stays unlocked
            manager.onStop(owner)
            clock.setNowMillis(clock.nowMillis() + 29_999L)
            manager.onStart(owner)
            advanceUntilIdle()
            assertFalse(manager.isLocked.value)

            // Background and return after exact 30_000ms (== timeoutMs) -> locks
            manager.onStop(owner)
            clock.setNowMillis(clock.nowMillis() + 30_000L)
            manager.onStart(owner)
            advanceUntilIdle()
            assertTrue(manager.isLocked.value)

            // If lockEnabled becomes false while backgrounded, onStart unlocks
            prefs.update { it.copy(lockEnabled = false) }
            manager.onStop(owner)
            clock.setNowMillis(clock.nowMillis() + 60_000L)
            manager.onStart(owner)
            advanceUntilIdle()
            assertFalse(manager.isLocked.value)
        }

    @Test
    fun `verifyPinAndUnlock validates PBKDF2 hash on IO dispatcher and unlocks only on match`() =
        runTest {
            val hashed = PinHasher.hashPin("2580")
            val prefs =
                FakeAppPreferencesRepository(
                    AppPreferences(
                        lockEnabled = true,
                        pinHash = hashed.hashBase64,
                        pinSalt = hashed.saltBase64,
                    ),
                )
            val clock = AppTestClock()
            val manager =
                AppLockManager(
                    prefs,
                    clock,
                    mainDispatcherRule.dispatcher,
                    mainDispatcherRule.dispatcher,
                )

            manager.syncOnColdStart(true)
            assertTrue(manager.isLocked.value)

            assertFalse(manager.verifyPinAndUnlock("0000"))
            runCurrent()
            assertTrue(manager.isLocked.value)

            assertTrue(manager.verifyPinAndUnlock("2580"))
            runCurrent()
            assertFalse(manager.isLocked.value)

            // Missing PIN fails closed
            prefs.update { it.copy(pinHash = null, pinSalt = null) }
            manager.lockNow()
            assertFalse(manager.verifyPinAndUnlock("2580"))
            assertTrue(manager.isLocked.value)
        }

    @Test
    fun `onStart locks synchronously before async dispatcher flush when cached timeout exceeded`() =
        runTest {
            val clock = AppTestClock()
            val prefs = FakeAppPreferencesRepository(AppPreferences(lockEnabled = true, lockTimeoutSec = 30))
            val io = StandardTestDispatcher(testScheduler)
            val main = mainDispatcherRule.dispatcher
            val manager = AppLockManager(prefs, clock, io, main)
            val owner = FakeLifecycleOwner()

            manager.syncOnColdStart(true)
            advanceUntilIdle()
            manager.onUserUnlocked()
            assertFalse(manager.isLocked.value)

            manager.onStop(owner)
            clock.setNowMillis(clock.nowMillis() + 30_000L)
            manager.onStart(owner)

            // Must already be locked synchronously on the very first resume tick before IO runs
            assertTrue(manager.isLocked.value)
        }
}
