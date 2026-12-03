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

    /** Short status line shown in the menu, so we can see what the updater is doing. */
    fun log(context: Context, msg: String) {
        val t = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
        context.getSharedPreferences("nightlight", Context.MODE_PRIVATE).edit()
            .putString("updLog", "$t $msg").apply()
    }

    /** Why the last check failed (shown in the menu). */
    var lastError = ""

    /** Returns the newest published build number, or null on failure. Call off the main thread. */
    fun latestBuild(): Int? {
        lastError = ""
        val c = try {
            URL("https://github.com/$REPO/releases/latest").openConnection() as HttpURLConnection
        } catch (e: Exception) {
            lastError = "אין רשת"
            return null
        }
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        return try {
            val code = c.responseCode
            val loc = c.getHeaderField("Location")
            if (loc == null) {
                lastError = if (code == 404) "המאגר ב-GitHub פרטי — הטלפון לא רואה את הגרסאות" else "GitHub ענה $code"
                return null
            }
            Regex("build-(\\d+)").find(loc)?.groupValues?.get(1)?.toIntOrNull()
        } catch (e: java.io.IOException) {
            lastError = "אין רשת"
            null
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

/**
 * Installs an update through PackageInstaller. On Android 12+ once this app has installed
 * itself one time, later updates install silently in the background (no question asked).
 * Otherwise Android shows its own confirmation.
 */
object SilentInstaller {
    fun install(context: android.content.Context, file: java.io.File): Boolean {
        context.getSharedPreferences("nightlight", android.content.Context.MODE_PRIVATE).edit()
            .putString("updFile", file.absolutePath).apply()
        return try {
            val pi = context.packageManager.packageInstaller
            val params = android.content.pm.PackageInstaller.SessionParams(
                android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL
            )
            params.setAppPackageName(context.packageName)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = pi.createSession(params)
            pi.openSession(id).use { session ->
                session.openWrite("update.apk", 0, file.length()).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (android.os.Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0)
                val pending = android.app.PendingIntent.getBroadcast(
                    context, id, Intent(context, InstallResultReceiver::class.java), flags
                )
                session.commit(pending.intentSender)
            }
            Updater.log(context, "מתקין עדכון…")
            true
        } catch (e: Exception) {
            Updater.log(context, "התקנה שקטה נכשלה (${e.javaClass.simpleName}) — פותח מתקין רגיל")
            // fall back to the regular installer screen
            try {
                Updater.install(context, file)
            } catch (_: Exception) {
            }
            false
        }
    }
}

/** Receives the install result; if Android needs a confirmation, shows it. */
class InstallResultReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: Intent) {
        val status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999)
        val msg = intent.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
        when (status) {
            android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                Updater.log(context, "ממתין לאישור התקנה")
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(confirm)
                } catch (e: Exception) {
                    Updater.log(context, "אנדרואיד חסם את מסך האישור — פותח מתקין רגיל")
                    fallback(context)
                }
            }
            android.content.pm.PackageInstaller.STATUS_SUCCESS -> Updater.log(context, "עודכן בהצלחה")
            else -> {
                Updater.log(context, "התקנה נכשלה ($status) $msg".take(120))
                fallback(context)
            }
        }
    }

    private fun fallback(context: android.content.Context) {
        val path = context.getSharedPreferences("nightlight", android.content.Context.MODE_PRIVATE)
            .getString("updFile", null) ?: return
        val f = java.io.File(path)
        if (f.exists()) try {
            Updater.install(context, f)
        } catch (_: Exception) {
        }
    }
}

/** After the app updated itself, try to open it again right away. */
class UpdatedReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: android.content.Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        try {
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}
