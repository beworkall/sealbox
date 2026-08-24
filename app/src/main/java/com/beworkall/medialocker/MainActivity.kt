package com.beworkall.medialocker

import android.os.Bundle
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.beworkall.medialocker.data.SecurityStore
import com.beworkall.medialocker.data.ThemeMode
import com.beworkall.medialocker.security.DisguiseManager
import com.beworkall.medialocker.security.LockGuard
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.ui.LockerRoot
import com.beworkall.medialocker.ui.theme.LockerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val store = SecurityStore(applicationContext)

        // FLAG_SECURE blocks screenshots, screen recording, and the thumbnail the OS
        // would otherwise put in the recents switcher.
        //
        // It is applied immediately and only relaxed if the user has explicitly turned
        // it off — the safe state is the one that holds during the moment before the
        // preference has finished loading.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        lifecycleScope.launch {
            store.blockScreenshots.collect { block ->
                if (block) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        setContent {
            val mode by store.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            LockerTheme(mode = mode) {
                LockerRoot()
            }
        }
    }

    /**
     * The only place the launcher icon is ever swapped.
     *
     * Doing it here means the task teardown that a component swap can cause happens
     * while we are already leaving, instead of ripping the screen away mid-setup.
     */
    override fun onStop() {
        super.onStop()
        val store = SecurityStore(applicationContext)
        lifecycleScope.launch {
            if (!store.setupComplete.first()) return@launch
            val desired = store.disguiseIndex.first()
            DisguiseManager.applyIfNeeded(applicationContext, desired)
        }
    }

    /** Every touch is a sign of life; the idle timer restarts here. */
    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        LockGuard.touch()
        return super.dispatchTouchEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) Session.lock()
    }
}
