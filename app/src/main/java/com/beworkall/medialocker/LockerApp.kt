package com.beworkall.medialocker

import android.app.Application
import com.beworkall.medialocker.security.CrashLog
import com.beworkall.medialocker.security.LockGuard
import com.beworkall.medialocker.security.Session

class LockerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Session.init(this)
        CrashLog.install(this)
        LockGuard.install()
        // Anything left staged by a hard kill is shredded before the UI exists.
        Session.clearStagedFiles()
    }
}
