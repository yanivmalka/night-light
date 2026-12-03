package com.yanivmalka.nightlight

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub Releases for a newer build and installs it.
 * Uses the /releases/latest redirect (no API rate limit), which points at tag build-N.
 */
object Updater {
    private const val REPO = "yanivmalka/night-light"

    /** Returns the newest published build number, or null on failure. Call off the main thread. */
    fun latestBuild(): Int? {
        val c = URL("https://github.com/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        return try {
            val loc = c.getHeaderField("Location") ?: return null
            Regex("build-(\\d+)").find(loc)?.groupValues?.get(1)?.toIntOrNull()
        } finally {
            c.disconnect()
        }
    }

    /** Downloads the APK of build [n] into the cache. Call off the main thread. */
    fun download(context: Context, n: Int): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { if (it.name != "NightLight-$n.apk") it.delete() }
        val out = File(dir, "NightLight-$n.apk")
        if (out.exists() && out.length() > 100_000) return out
        val tmp = File(dir, "download.tmp")
        val c = URL("https://github.com/$REPO/releases/download/build-$n/NightLight-$n.apk")
            .openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        try {
            if (c.responseCode !in 200..299) throw IllegalStateException("HTTP ${c.responseCode}")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        } finally {
            c.disconnect()
        }
        if (!tmp.renameTo(out)) throw IllegalStateException("rename failed")
        return out
    }

    /**
     * Opens the system installer. If the app is not yet allowed to install updates,
     * opens that setting instead and returns false (the user taps "update" again after allowing).
     */
    fun install(context: Context, file: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}
