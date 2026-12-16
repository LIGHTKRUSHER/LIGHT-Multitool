package com.example.data.privileged

import android.content.Context
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

class CommandUserService : ICommandUserService.Stub {

    constructor() : super()

    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    override fun executeCommand(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(12, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "ERR_TIMEOUT: Command exceeded 12s"
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val exitCode = process.exitValue()
            if (exitCode == 0) {
                if (output.isEmpty()) "OK" else output
            } else {
                "ERR_EXIT($exitCode): $output"
            }
        } catch (e: Exception) {
            "ERR_EXCEPTION: ${e.localizedMessage ?: "Unknown"}"
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
