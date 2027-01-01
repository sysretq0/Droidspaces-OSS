package com.droidspaces.app.util

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Picks the privileged transport for the app's commands. When the daemon is
 * running the app talks to it directly through the static client binary
 * (`droidspaces shell`) with its own uid; otherwise it falls back to `su`.
 */
object DaemonBridge {
    @Volatile var enabled: Boolean = false

    const val DAEMON_UNAVAILABLE = 125
    private const val READ_TIMEOUT_MS = 15_000L

    fun launch(cmd: String, daemon: Boolean): Process =
        if (daemon) {
            ProcessBuilder(Constants.DROIDSPACES_BINARY_PATH, "shell", cmd).start()
        } else {
            ProcessBuilder("su", "--mount-master", "-c", cmd).start()
        }

    /** One quick probe for the daemon socket, without touching su. */
    @Synchronized
    fun detectIfAvailable(force: Boolean = false): Boolean {
        if (!force && enabled) return true
        enabled = daemonResponds()
        return enabled
    }

    fun daemonResponds(): Boolean {
        if (!java.io.File(Constants.DROIDSPACES_BINARY_PATH).canExecute()) return false
        return try {
            val p = ProcessBuilder(Constants.DROIDSPACES_BINARY_PATH, "shell", "true").start()
            try {
                p.outputStream.close()
            } catch (_: IOException) {
            }
            val ok = p.waitFor(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            if (!ok) {
                p.destroyForcibly()
                false
            } else {
                p.exitValue() == 0
            }
        } catch (_: Exception) {
            false
        }
    }

    fun execBlocking(cmd: String, timeoutMs: Long = READ_TIMEOUT_MS): RootResult {
        if (enabled) {
            val first = execOnce(cmd, daemon = true, timeoutMs = timeoutMs)
            if (first.code != DAEMON_UNAVAILABLE) return first
        }
        return execOnce(cmd, daemon = false, timeoutMs = timeoutMs)
    }

    private fun execOnce(cmd: String, daemon: Boolean, timeoutMs: Long): RootResult {
        val p = try {
            launch(cmd, daemon)
        } catch (e: IOException) {
            return if (daemon) {
                RootResult(DAEMON_UNAVAILABLE, emptyList(), listOfNotNull(e.message))
            } else {
                RootResult(NO_ROOT, emptyList(), listOfNotNull(e.message))
            }
        }
        try {
            p.outputStream.close()
        } catch (_: IOException) {
        }
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        val tOut = Thread { drain(p.inputStream, out) }.apply { start() }
        val tErr = Thread { drain(p.errorStream, err) }.apply { start() }
        val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) {
            p.destroyForcibly()
            tOut.join(200)
            tErr.join(200)
            return RootResult(TIMED_OUT, toLines(out), toLines(err))
        }
        tOut.join(500)
        tErr.join(500)
        return RootResult(p.exitValue(), toLines(out), toLines(err))
    }

    private fun drain(input: InputStream, sink: ByteArrayOutputStream) {
        val buf = ByteArray(8192)
        try {
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                sink.write(buf, 0, n)
            }
        } catch (_: IOException) {
        }
    }

    private fun toLines(baos: ByteArrayOutputStream): List<String> =
        baos.toString(Charsets.UTF_8.name()).lines().dropLastWhile(String::isEmpty)
}
