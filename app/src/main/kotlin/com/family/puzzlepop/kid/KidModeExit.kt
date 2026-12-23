package com.family.puzzlepop.kid

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import com.family.puzzlepop.settings.SettingsRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The single way out of kid mode (kid home's grown-up button, the break screen, the done-for-today
 * screen). Change the exit behaviour here only.
 *
 * When pinned, the tablet's own unlock is the grown-up check: [beginPinnedExit] unpins, and if Android then
 * locks the device we wait for the parent to unlock it (see AppNavHost's resume check). Otherwise the caller
 * shows the app's PIN gate.
 */
object KidModeExit {
    /** True while [beginPinnedExit] is watching for the lock; also stops kid mode from re-pinning itself. */
    @Volatile
    var inFlight = false
        private set

    private const val LOCK_WINDOW_MS = 1500L
    private const val POLL_MS = 50L

    fun isKeyguardLocked(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked

    /**
     * Pinned exit: unpin, and watch up to ~1.5 s for the device to lock. Returns [ExitStep.WaitForDeviceUnlock]
     * (the pending flag is set until the unlock) or [ExitStep.AppGate] (the app is now unpinned).
     *
     * The pending flag skips the app gate, so it is only ever set once the device really is locked. The watch
     * runs to its end even if the screen is rotated meanwhile (which cancels the caller): a lock is still
     * noticed, and without one the caller stops here and kid mode simply stays on.
     */
    suspend fun beginPinnedExit(activity: Activity, settings: SettingsRepository): ExitStep {
        val step = withContext(NonCancellable) {
            inFlight = true
            try {
                ScreenPinning.stop(activity)
                var waited = 0L
                var locked = isKeyguardLocked(activity)
                while (!locked && waited < LOCK_WINDOW_MS) {
                    delay(POLL_MS)
                    waited += POLL_MS
                    locked = isKeyguardLocked(activity)
                }
                ExitDecision.next(pinned = true, locked = locked).also {
                    if (it == ExitStep.WaitForDeviceUnlock) settings.setPendingKidExit(true)
                }
            } finally {
                inFlight = false
            }
        }
        currentCoroutineContext().ensureActive()
        return step
    }

    /**
     * True when kid mode shouldn't pin itself (an exit is waiting for the unlock). An exit still being decided is
     * waited for first, so a screen rebuilt by a rotation in the middle of one pins itself again.
     */
    suspend fun pinSuppressed(settings: SettingsRepository): Boolean {
        while (inFlight) delay(POLL_MS)
        return settings.pendingKidExit.first()
    }

    /** Unpins the screen, switches kid mode off, clears any pending exit, then runs [navigate] (to the library). */
    suspend fun leave(activity: Activity?, settings: SettingsRepository, navigate: () -> Unit) {
        activity?.let { ScreenPinning.stop(it) }
        settings.setKidModeActive(false)
        navigate()
        settings.setPendingKidExit(false)
    }
}
