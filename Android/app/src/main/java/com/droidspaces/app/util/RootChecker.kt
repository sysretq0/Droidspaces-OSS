package com.droidspaces.app.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.droidspaces.app.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class RootStatus {
    Checking,
    Granted,
    Denied
}

object RootChecker {
    /** Runs a command as root, which asks the root manager on first use. */
    suspend fun checkRootAccess(): RootStatus = withContext(Dispatchers.IO) {
        // Before asking su, see whether the root daemon is already serving;
        // a fresh install on a device whose module is already running then
        // needs no root grant at all.
        DaemonBridge.detectIfAvailable(force = true)
        val result = Shell.cmd("id").exec()
        if (result.isSuccess && result.out.any { it.contains("uid=0") }) RootStatus.Granted
        else RootStatus.Denied
    }

    /** libsu keeps the shell it first got for as long as the process lives, so after a no only a new process can ask again. */
    fun restartApp(context: Context) {
        context.startActivity(Intent.makeRestartActivityTask(ComponentName(context, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }
}

