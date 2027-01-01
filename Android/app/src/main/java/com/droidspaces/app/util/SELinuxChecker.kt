package com.droidspaces.app.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SELinuxChecker {
    // Cache string constants to avoid allocations
    private const val STATUS_DISABLED = "Disabled"
    private const val STATUS_UNKNOWN = "Unknown"
    private const val STATUS_ENFORCING = "Enforcing"
    private const val STATUS_PERMISSIVE = "Permissive"

    /**
     * SELinux status through the privileged channel (daemon when on, su otherwise).
     */
    suspend fun getSELinuxStatus(): String = withContext(Dispatchers.IO) {
        val result = Shell.cmd(
            "if [ -e /sys/fs/selinux/enforce ]; then " +
                "if [ -r /sys/fs/selinux/enforce ]; then cat /sys/fs/selinux/enforce; else echo unreadable; fi; " +
                "else echo missing; fi"
        ).exec()
        when (result.out.firstOrNull()?.trim()) {
            "1" -> STATUS_ENFORCING
            "0" -> STATUS_PERMISSIVE
            "unreadable" -> STATUS_ENFORCING
            "missing" -> STATUS_DISABLED
            else -> STATUS_UNKNOWN
        }
    }
}
