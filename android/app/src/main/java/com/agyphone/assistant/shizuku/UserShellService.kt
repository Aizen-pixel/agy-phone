package com.agyphone.assistant.shizuku

import androidx.annotation.Keep
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

@Keep
class UserShellService : IUserShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String?, timeoutMs: Long): String {
        val cmd = command.orEmpty().trim()
        if (cmd.isEmpty()) {
            return JSONObject().apply {
                put("exitCode", -1)
                put("stdout", "")
                put("stderr", "Empty command")
                put("timedOut", false)
            }.toString()
        }

        val clampedTimeout = timeoutMs.coerceIn(500L, 60_000L)
        return try {
            val process = ProcessBuilder("sh", "-c", cmd).start()
            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            val outThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        val buf = CharArray(4096)
                        var n: Int
                        while (reader.read(buf).also { n = it } != -1) {
                            if (stdoutBuilder.length < MAX_OUTPUT_CHARS) {
                                val remaining = MAX_OUTPUT_CHARS - stdoutBuilder.length
                                stdoutBuilder.append(buf, 0, minOf(n, remaining))
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            val errThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                        val buf = CharArray(4096)
                        var n: Int
                        while (reader.read(buf).also { n = it } != -1) {
                            if (stderrBuilder.length < MAX_OUTPUT_CHARS) {
                                val remaining = MAX_OUTPUT_CHARS - stderrBuilder.length
                                stderrBuilder.append(buf, 0, minOf(n, remaining))
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            outThread.start()
            errThread.start()

            val finished = process.waitFor(clampedTimeout, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
            }
            outThread.join(1000L)
            errThread.join(1000L)

            val exitCode = if (finished) process.exitValue() else -124
            JSONObject().apply {
                put("exitCode", exitCode)
                put("stdout", stdoutBuilder.toString())
                put("stderr", stderrBuilder.toString())
                put("timedOut", !finished)
            }.toString()
        } catch (e: Exception) {
            JSONObject().apply {
                put("exitCode", -1)
                put("stdout", "")
                put("stderr", e.message ?: e.javaClass.simpleName)
                put("timedOut", false)
            }.toString()
        }
    }

    companion object {
        private const val MAX_OUTPUT_CHARS = 64 * 1024
    }
}
