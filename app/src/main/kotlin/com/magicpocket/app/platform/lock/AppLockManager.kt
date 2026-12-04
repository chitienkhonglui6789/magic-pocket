package com.magicpocket.app.platform.lock

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.magicpocket.app.di.AppLockController
import com.magicpocket.data.security.PinHasher
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

class AppLockManager(
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : AppLockController,
    DefaultLifecycleObserver {
    private val _isLocked = MutableStateFlow(false)
    override val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val backgroundedAtMillis = AtomicReference<Long?>(null)
    private var coldStartSynced = false
    private var lifecycleAttached = false

    @Volatile
    private var cachedLockEnabled = false

    @Volatile
    private var cachedLockTimeoutSec = 30

    init {
        scope.launch {
            preferencesRepository.observe().collect { prefs ->
                cachedLockEnabled = prefs.lockEnabled
                cachedLockTimeoutSec = prefs.lockTimeoutSec
            }
        }
    }

    fun attachToProcessLifecycle() {
        if (lifecycleAttached) return
        lifecycleAttached = true
        scope.launch {
            ProcessLifecycleOwner.get().lifecycle.addObserver(this@AppLockManager)
        }
    }

    fun syncOnColdStart(lockEnabled: Boolean) {
        cachedLockEnabled = lockEnabled
        if (coldStartSynced) return
        coldStartSynced = true
        if (lockEnabled) {
            _isLocked.value = true
        }
    }

    override fun onUserUnlocked() {
        backgroundedAtMillis.set(null)
        _isLocked.value = false
    }

    override fun lockNow() {
        _isLocked.value = true
    }

    suspend fun verifyPinAndUnlock(pin: String): Boolean =
        withContext(ioDispatcher) {
            val prefs = preferencesRepository.getSnapshot()
            val hash = prefs.pinHash ?: return@withContext false
            val salt = prefs.pinSalt ?: return@withContext false
            val valid = PinHasher.verifyPin(pin = pin, expectedHashBase64 = hash, saltBase64 = salt)
            if (valid) {
                onUserUnlocked()
            }
            valid
        }

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAtMillis.set(clock.nowMillis())
    }

    override fun onStart(owner: LifecycleOwner) {
        val bgAt = backgroundedAtMillis.getAndSet(null) ?: return
        val elapsedMs = (clock.nowMillis() - bgAt).coerceAtLeast(0L)
        if (cachedLockEnabled && elapsedMs >= cachedLockTimeoutSec.coerceAtLeast(0) * 1_000L) {
            _isLocked.value = true
        }
        scope.launch {
            val prefs = withContext(ioDispatcher) { preferencesRepository.getSnapshot() }
            cachedLockEnabled = prefs.lockEnabled
            cachedLockTimeoutSec = prefs.lockTimeoutSec
            if (!prefs.lockEnabled) {
                _isLocked.value = false
                return@launch
            }
            val timeoutMs = prefs.lockTimeoutSec.coerceAtLeast(0) * 1_000L
            if (elapsedMs >= timeoutMs) {
                _isLocked.value = true
            }
        }
    }
}
