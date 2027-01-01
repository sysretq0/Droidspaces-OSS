package com.droidspaces.app

import android.app.Application
import android.system.Os
import com.droidspaces.app.util.DaemonBridge
import com.droidspaces.app.util.PreferencesManager
import com.droidspaces.app.util.SystemInfoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DroidspacesApplication : Application() {
    // Use SupervisorJob to prevent child coroutine failures from cancelling the scope.
    // Private: only this class schedules onto it (avoids an app-wide unscoped launcher).
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()

        // Privileged transport: talk to the daemon directly when it is on,
        // otherwise fall back to su. A probe covers a running daemon whose
        // preference flag has not been synced yet.
        DaemonBridge.enabled = PreferencesManager.getInstance(this).isDaemonModeEnabled
        applicationScope.launch(Dispatchers.IO) {
            if (DaemonBridge.daemonResponds()) DaemonBridge.enabled = true
        }

        // Set TMPDIR for native operations (if any)
        Os.setenv("TMPDIR", cacheDir.absolutePath, true)

        // Pre-load system info in parallel on boot (non-blocking)
        applicationScope.launch {
            SystemInfoManager.initialize(this@DroidspacesApplication)
        }
    }
}

