package com.abscomputer.uronto

import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Auto-update check from GitHub Releases (same pattern as the Afsa apps):
 * the app asks GitHub for the latest release of its own repository and, if
 * the tag is newer than the installed version, offers the APK download.
 *
 * IMPORTANT: [AppConfig.GITHUB_REPO] must point at the real repository
 * before release; until the repo exists the check simply finds nothing.
 */
object UpdateChecker {

    data class UpdateInfo(
        val versionName: String,   // e.g. "0.2.0"
        val downloadUrl: String,   // .apk asset URL (or release page)
        val releaseNotes: String
    )

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /**
     * @param currentVersion installed versionName, e.g. BuildConfig.VERSION_NAME
     * @param onResult called on the main thread with the update, or null when
     *                 up to date / check failed (failure is silent by design;
     *                 the manual "check" button reports separately).
     */
    fun check(
        currentVersion: String,
        onResult: (UpdateInfo?) -> Unit,
        onError: ((String) -> Unit)? = null
    ) {
        io.execute {
            try {
                val info = fetchLatest()
                val newer = info != null &&
                    compareVersions(info.versionName, currentVersion) > 0
                main.post { onResult(if (newer) info else null) }
            } catch (e: Exception) {
                main.post {
                    if (onError != null) {
                        onError("আপডেট চেক করা যায়নি। ইন্টারনেট দেখে আবার চেষ্টা করুন।")
                    } else {
                        onResult(null)
                    }
                }
            }
        }
    }

    private fun fetchLatest(): UpdateInfo? {
        val url = URL(
            "https://api.github.com/repos/${AppConfig.GITHUB_REPO}/releases/latest"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "UrontoVPN-Android")
        }
        try {
            if (conn.responseCode != 200) return null
            val text = BufferedReader(
                InputStreamReader(conn.inputStream, Charsets.UTF_8)
            ).use { it.readText() }
            val json = JSONObject(text)
            val tag = json.optString("tag_name").trim().removePrefix("v")
            if (tag.isBlank()) return null

            var apkUrl = ""
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = a.optString("browser_download_url")
                        // Prefer the release APK over debug when both exist.
                        if (name.contains("release", ignoreCase = true)) break
                    }
                }
            }
            if (apkUrl.isBlank()) apkUrl = json.optString("html_url")
            if (apkUrl.isBlank()) return null

            return UpdateInfo(
                versionName = tag,
                downloadUrl = apkUrl,
                releaseNotes = json.optString("body").take(500)
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Compare dotted numeric versions: returns >0 when [a] is newer. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(v: String): List<Int> =
            v.trim().removePrefix("v").split(".", "-", "_")
                .map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
}
