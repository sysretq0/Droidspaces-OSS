package com.droidspaces.app.util

/**
 * The small slice of libsu's Shell API the app uses, routed through
 * [DaemonBridge]: the daemon's shell when it is running, su otherwise.
 */
object Shell {
    data class Result(val out: List<String>, val err: List<String>, val isSuccess: Boolean)

    class Command(private val script: String) {
        fun exec(): Result {
            val r = DaemonBridge.execBlocking(script)
            return Result(r.out, r.err, r.isSuccess)
        }
    }

    fun cmd(vararg cmds: String): Command = Command(cmds.joinToString("\n"))
}
