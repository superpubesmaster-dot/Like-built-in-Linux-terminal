package com.example.terminal

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.io.File

/**
 * Generates an authentic ANSI-colored neofetch/sysinfo report from live Android/Linux system stats.
 */
object SysInfoGenerator {
    fun buildReport(
        context: Context,
        user: String,
        host: String,
        paletteName: String,
        shellPath: String,
    ): String {
        val osRelease = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val model = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        val kernel = readKernelVersion()
        val uptime = formatUptime(SystemClock.elapsedRealtime())
        val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: System.getProperty("os.arch") ?: "unknown"
        val cores = Runtime.getRuntime().availableProcessors()
        val memory = readMemoryInfo(context)
        val storage = readStorageInfo()

        val logo = listOf(
            "\u001b[1;32m      .--.      \u001b[0m",
            "\u001b[1;32m     |o_o |     \u001b[0m",
            "\u001b[1;32m     |:_/ |     \u001b[0m",
            "\u001b[1;32m    //   \\ \\    \u001b[0m",
            "\u001b[1;32m   (|     | )   \u001b[0m",
            "\u001b[1;32m  /'\\_   _/`\\   \u001b[0m",
            "\u001b[1;32m  \\___)=(___/   \u001b[0m",
            "                ",
            "                ",
            "                ",
        )

        val info = listOf(
            "\u001b[1;32m$user\u001b[0m@\u001b[1;32m$host\u001b[0m",
            "\u001b[90m" + "─".repeat((user.length + host.length + 1).coerceAtLeast(16)) + "\u001b[0m",
            "\u001b[1;34mOS:\u001b[0m $osRelease",
            "\u001b[1;34mHost:\u001b[0m $model",
            "\u001b[1;34mKernel:\u001b[0m $kernel",
            "\u001b[1;34mUptime:\u001b[0m $uptime",
            "\u001b[1;34mShell:\u001b[0m $shellPath",
            "\u001b[1;34mTerminal:\u001b[0m TermShell ($paletteName)",
            "\u001b[1;34mCPU:\u001b[0m $arch ($cores cores)",
            "\u001b[1;34mMemory:\u001b[0m $memory",
            "\u001b[1;34mDisk:\u001b[0m $storage",
        )

        val sb = StringBuilder()
        sb.appendLine()
        val rows = maxOf(logo.size, info.size)
        for (i in 0 until rows) {
            val l = logo.getOrElse(i) { "                " }
            val r = info.getOrElse(i) { "" }
            sb.appendLine("$l  $r")
        }
        // Standard 16-color ANSI palette swatch strip
        sb.append("                  ")
        for (c in 40..47) sb.append("\u001b[${c}m   ")
        sb.append("\u001b[0m\n")
        sb.append("                  ")
        for (c in 100..107) sb.append("\u001b[${c}m   ")
        sb.append("\u001b[0m\n")
        return sb.toString()
    }

    private fun readKernelVersion(): String {
        return try {
            val raw = File("/proc/version").readText().trim()
            val parts = raw.split(" ")
            if (parts.size >= 3) parts[2] else raw.take(36)
        } catch (_: Throwable) {
            System.getProperty("os.version") ?: "Linux"
        }
    }

    private fun readMemoryInfo(context: Context): String {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val totalMb = mi.totalMem / (1024 * 1024)
            val usedMb = (mi.totalMem - mi.availMem) / (1024 * 1024)
            "${usedMb}MiB / ${totalMb}MiB"
        } catch (_: Throwable) {
            "unavailable"
        }
    }

    private fun readStorageInfo(): String {
        return try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            val availGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            val usedGb = totalGb - availGb
            String.format("%.1fG / %.1fG", usedGb, totalGb)
        } catch (_: Throwable) {
            "unavailable"
        }
    }

    private fun formatUptime(ms: Long): String {
        val totalSeconds = ms / 1000L
        val days = totalSeconds / 86400L
        val hours = (totalSeconds % 86400L) / 3600L
        val mins = (totalSeconds % 3600L) / 60L
        return buildString {
            if (days > 0) append("${days}d ")
            if (hours > 0 || days > 0) append("${hours}h ")
            append("${mins}m")
        }
    }
}
