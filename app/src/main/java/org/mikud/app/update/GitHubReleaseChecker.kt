package org.mikud.app.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import org.mikud.app.BuildConfig
import org.mikud.app.R
import org.mikud.app.ui.auth.LoginActivity
import org.mikud.app.util.PrefsHelper
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

/**
 * Optional daily check for a new Mikud release on GitHub.
 *
 * When [BuildConfig.MIKUD_UPDATE_REPO] is blank (default standalone build), no network call
 * is ever made. When configured ("owner/repo") and enabled by the administrator, checks
 * `https://api.github.com/repos/<owner/repo>/releases/latest` at most once per 24 hours.
 * Tapping the notification opens Mikud's [LoginActivity] (never a browser, since browsers
 * are always blocked on Mikud devices).
 */
object GitHubReleaseChecker {

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    internal fun configuredRepo(): String? {
        val raw = BuildConfig.MIKUD_UPDATE_REPO.trim()
        return if (REPO_SLUG_REGEX.matches(raw)) raw else null
    }

    fun isRepoConfigured(): Boolean = configuredRepo() != null

    private const val TAG = "GitHubReleaseChecker"
    private const val WORK_NAME = "MikudGitHubReleaseCheck"
    private const val CHANNEL_ID = "mikud_app_updates"
    private const val NOTIFICATION_ID = 7301

    const val KEY_ENABLED = "github_release_check_enabled"
    private const val KEY_LAST_CHECK_AT = "github_release_last_check_at"
    private const val KEY_LAST_NOTIFIED_TAG = "github_release_last_notified_tag"
    private const val KEY_LAST_SEEN_TAG = "github_release_last_seen_tag"

    private const val MIN_INTERVAL_MS = 20L * 60L * 60L * 1000L
    private const val TIMEOUT_MS = 15_000
    private const val MAX_BODY_BYTES = 256 * 1024

    fun isEnabled(context: Context): Boolean =
        isRepoConfigured() && PrefsHelper.getMdmPrefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        PrefsHelper.getMdmPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled && isRepoConfigured()) schedule(context) else cancel(context)
    }

    fun lastSeenTag(context: Context): String? =
        PrefsHelper.getMdmPrefs(context).getString(KEY_LAST_SEEN_TAG, null)

    internal fun recordLastSeenTag(context: Context, tag: String) {
        PrefsHelper.getMdmPrefs(context).edit().putString(KEY_LAST_SEEN_TAG, tag).apply()
    }

    fun schedule(context: Context) {
        try {
            val ctx = context.applicationContext
            if (!isEnabled(ctx)) {
                cancel(ctx)
                return
            }
            val request = PeriodicWorkRequestBuilder<CheckWorker>(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Could not schedule version check: ${t.message}")
        }
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not cancel version check: ${t.message}")
        }
    }

    internal fun checkNow(context: Context) {
        val ctx = context.applicationContext
        val repo = configuredRepo() ?: return
        if (!isEnabled(ctx)) return
        val prefs = PrefsHelper.getMdmPrefs(ctx)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_CHECK_AT, 0L)
        if (last in 1L..now && now - last < MIN_INTERVAL_MS) return
        prefs.edit().putLong(KEY_LAST_CHECK_AT, now).apply()

        val latest = fetchLatest(repo) ?: return
        prefs.edit().putString(KEY_LAST_SEEN_TAG, latest.tag).apply()

        val installed = installedVersionName(ctx)
        if (!ReleaseVersion.isNewer(latest.tag, installed)) return
        if (prefs.getString(KEY_LAST_NOTIFIED_TAG, null) == latest.tag) return
        if (notifyNewVersion(ctx, latest)) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, latest.tag).apply()
        }
    }

    private class Latest(val tag: String)

    private fun fetchLatest(repo: String): Latest? {
        var conn: HttpURLConnection? = null
        return try {
            val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Mikud-Android")
            }
            if (conn !is HttpsURLConnection) return null
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val bytes = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BODY_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty() || ReleaseVersion.parse(tag) == null) return null
            Latest(tag)
        } catch (t: Throwable) {
            Log.i(TAG, "Could not query latest version: ${t.message}")
            null
        } finally {
            try { conn?.disconnect() } catch (_: Throwable) {}
        }
    }

    private fun installedVersionName(context: Context): String? = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (_: Exception) {
        null
    }

    private fun notifyNewVersion(context: Context, latest: Latest): Boolean {
        return try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.release_channel_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val openApp = Intent(context, LoginActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pi = PendingIntent.getActivity(context, NOTIFICATION_ID, openApp, flags)
            val text = context.getString(R.string.release_notif_text, latest.tag)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(context.getString(R.string.release_notif_title, latest.tag))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notification)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Could not show new-version notice: ${t.message}")
            false
        }
    }

    class CheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork(): Result {
            try {
                checkNow(applicationContext)
            } catch (t: Throwable) {
                Log.w(TAG, "Version check failed: ${t.message}")
            }
            return Result.success()
        }
    }
}
