package com.jonnyzzz.mcpSteroid.agentlaunch

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.appendText
import kotlin.io.path.readText
import kotlin.io.path.writeText

class ProbeLogTest {
    @Test
    fun `generated writers isolate concurrent launches by tag`(@TempDir root: Path) {
        val plugin = ClaudeAgentLaunchTest().writeProbePlugin(root)
        val writers = mapOf(
            "bin/probe.cmd" to "%TAG%",
            "bin/probe" to "\$1",
            "bin/devrig-style-hook" to "hook-devrig-pattern",
            "hooks/hooks.json" to "hook-shell-default",
        )
        for ((file, tag) in writers) {
            val content = plugin.resolve(file).readText()
            assertTrue("portable-probe-$tag.log" in content) { "$file must log per tag" }
        }
    }

    @Test
    fun `waits through a quiet gap and retains late negative controls`(@TempDir home: Path) {
        val mcp = home.resolve("portable-probe-mcp-fullpath.log")
        mcp.writeText("LAUNCHED tag=mcp-fullpath via=cmd\r\n")
        home.resolve("portable-probe.log").writeText("stale\n")
        var polls = 0
        val lines = awaitProbeLog(home, setOf("mcp-fullpath", "hook-exec-cmdc")) {
            when (++polls) {
                6 -> home.resolve("portable-probe-hook-exec-cmdc.log")
                    .writeText("LAUNCHED tag=hook-exec-cmdc via=cmd\r\n")
                8 -> home.resolve("portable-probe-hook-exec-cmd.log")
                    .writeText("LAUNCHED tag=hook-exec-cmd via=cmd\r\n")
                10 -> mcp.appendText("LAUNCHED tag=mcp-fullpath via=sh\n")
                else -> Unit
            }
        }
        assertEquals(
            listOf(
                "LAUNCHED tag=hook-exec-cmd via=cmd",
                "LAUNCHED tag=hook-exec-cmdc via=cmd",
                "LAUNCHED tag=mcp-fullpath via=cmd",
                "LAUNCHED tag=mcp-fullpath via=sh",
            ),
            lines,
        )
    }

    @Test
    fun `missing tag returns actual evidence after bounded polling`(@TempDir home: Path) {
        val line = "LAUNCHED tag=hook-exec-cmdc via=cmd"
        home.resolve("portable-probe-hook-exec-cmdc.log").writeText("$line\n")
        var polls = 0
        val lines = awaitProbeLog(home, setOf("hook-exec-cmd")) {
            check(++polls <= 50)
        }
        assertEquals(50, polls)
        assertEquals(listOf(line), lines)
    }
}
