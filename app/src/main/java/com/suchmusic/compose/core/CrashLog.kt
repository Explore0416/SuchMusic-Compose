package com.suchmusic.compose.core

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本机崩溃日志：未捕获异常写盘，方便用户在「我的 → 错误日志」里直接看到并反馈。
 *
 * 只记录异常堆栈与时间，不采集任何账号 / 曲库数据；最多保留最近 3 个文件。
 */
object CrashLog {

    private const val DIR = "crash"
    private const val MAX_FILES = 3
    private const val MAX_CHARS = 24_000

    @Volatile
    private var lastCrashFile: File? = null

    /** 在 Application.onCreate 里最先调用：写盘后继续交给系统默认处理器。 */
    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { write(app, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun write(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val stack = buildString {
            append("时间：").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())).append('\n')
            append("线程：").append(thread.name).append('\n')
            append("版本：").append(appVersion(context)).append('\n')
            append("机型：").append(android.os.Build.MANUFACTURER).append(' ')
                .append(android.os.Build.MODEL).append(" / Android ")
                .append(android.os.Build.VERSION.RELEASE).append('\n')
            append('\n')
            append(throwable.stackTraceToString())
        }
        val file = File(dir, "crash-$stamp.txt")
        runCatching { file.writeText(stack) }
        lastCrashFile = file
        // 清理超出数量的旧日志
        runCatching {
            dir.listFiles()?.filter { it.isFile && it.name.startsWith("crash-") }
                ?.sortedByDescending { it.name }
                ?.drop(MAX_FILES)
                ?.forEach { it.delete() }
        }
    }

    private fun appVersion(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "${info.versionName} ($code)"
    }.getOrDefault("unknown")

    /** 最近一次崩溃的完整内容；没有则返回 null。 */
    fun latest(context: Context): String? {
        val dir = File(context.applicationContext.filesDir, DIR)
        val file = dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash-") }
            ?.sortedByDescending { it.name }
            ?.firstOrNull()
            ?: return null
        return runCatching { file.readText().take(MAX_CHARS) }.getOrNull()
    }

    fun latestFile(context: Context): File? {
        val dir = File(context.applicationContext.filesDir, DIR)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash-") }
            ?.sortedByDescending { it.name }
            ?.firstOrNull()
    }

    fun clear(context: Context) {
        val dir = File(context.applicationContext.filesDir, DIR)
        runCatching { dir.listFiles()?.forEach { it.delete() } }
        lastCrashFile = null
    }

    fun format(throwable: Throwable): String {
        val writer = StringWriter()
        throwable.printStackTrace(PrintWriter(writer))
        return writer.toString()
    }
}
