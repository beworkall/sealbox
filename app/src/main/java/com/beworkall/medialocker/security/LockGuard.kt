package com.beworkall.medialocker.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Two independent reasons to slam the vault shut: the app left the foreground, or
 * nobody touched it for a while.
 *
 * The exception that matters: when *we* send the user to another app on purpose —
 * the system file picker, a share sheet, a save dialog — leaving the foreground is
 * the expected result of a button they just pressed, not a threat. Locking there
 * makes the app unusable, because picking a file would always dump you back at the
 * lock screen and throw the selection away.
 *
 * So an intentional hand-off opens a short grace window. It only ever opens from a
 * code path the user triggered, it is narrow, and it closes the instant we return to
 * the foreground. A phone taken mid-pick is still behind the device's own lock screen.
 */
object LockGuard : DefaultLifecycleObserver {

    /** Long enough to browse for a file, short enough to be worthless to a thief. */
    private const val DEFAULT_GRACE_MILLIS = 3 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var lastTouch = System.currentTimeMillis()
    @Volatile private var foreground = false
    @Volatile private var graceUntil = 0L

    fun install() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch { idleWatch() }
    }

    fun touch() {
        lastTouch = System.currentTimeMillis()
    }

    /**
     * Call immediately before starting any activity that takes the user out of the
     * app: document picker, create-document, share chooser, open-with.
     */
    fun beginExternalTask(windowMillis: Long = DEFAULT_GRACE_MILLIS) {
        graceUntil = System.currentTimeMillis() + windowMillis
    }

    fun endExternalTask() {
        graceUntil = 0L
    }

    private fun inGrace(): Boolean = System.currentTimeMillis() < graceUntil

    override fun onStart(owner: LifecycleOwner) {
        foreground = true
        endExternalTask()
        touch()
    }

    override fun onStop(owner: LifecycleOwner) {
        foreground = false
        if (!Session.isUnlocked()) return

        scope.launch {
            if (inGrace()) {
                val allowed = runCatching {
                    Session.store().allowPickerGrace.first()
                }.getOrDefault(true)
                if (allowed) return@launch
            }
            val lockOnBackground = runCatching {
                Session.store().lockOnBackground.first()
            }.getOrDefault(true)
            if (lockOnBackground) Session.lock()
        }
    }

    private suspend fun idleWatch() {
        while (true) {
            delay(1_000)
            if (!Session.isUnlocked() || !foreground) continue
            val timeout = runCatching {
                Session.store().idleTimeoutSeconds.first()
            }.getOrDefault(40)
            if (timeout <= 0) continue
            val idleFor = System.currentTimeMillis() - lastTouch
            if (idleFor >= timeout * 1000L) Session.lock()
        }
    }
}
