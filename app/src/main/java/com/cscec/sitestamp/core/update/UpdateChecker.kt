package com.cscec.sitestamp.core.update

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val sizeBytes: Long
)

/** 自建更新：读取 GitHub 仓库最新 Release，按 tag 版本号判断是否有更新。 */
object UpdateChecker {
    private const val TAG = "SiteStamp"
    private const val RELEASES_URL = "https://api.github.com/repos/mufeng-git/sitestamp-v2/releases/latest"

    /** 返回 null 表示已是最新或检查失败（网络异常静默处理）。 */
    fun checkForUpdate(currentVersion: String): UpdateInfo? {
        return try {
            val conn = (URL(RELEASES_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SiteStamp")
            }
            try {
                if (conn.responseCode != 200) return null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseRelease(body, currentVersion)
            } finally {
                conn.disconnect()
            }
        } catch (t: Throwable) {
            Log.d(TAG, "checkForUpdate failed: ${t.message}")
            null
        }
    }

    /** 解析 GitHub release JSON：tag 版本号大于当前版本才返回更新信息。 */
    fun parseRelease(json: String, currentVersion: String): UpdateInfo? {
        val o = JSONObject(json)
        val tag = o.optString("tag_name", "").trim().removePrefix("v").removePrefix("V")
        if (tag.isEmpty() || compareVersions(tag, currentVersion) <= 0) return null
        val assets = o.optJSONArray("assets") ?: return null
        var apkUrl = ""
        var size = 0L
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            if (a.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                apkUrl = a.optString("browser_download_url", "")
                size = a.optLong("size", 0L)
                break
            }
        }
        if (apkUrl.isEmpty()) return null
        return UpdateInfo(
            versionName = tag,
            apkUrl = apkUrl,
            notes = o.optString("body", "").trim(),
            sizeBytes = size
        )
    }

    /** 数字段比较：2.0.0 vs 2.0.1；非数字段按 0 处理。 */
    fun compareVersions(a: String, b: String): Int {
        fun parts(s: String): List<Int> = s.trim().removePrefix("v").removePrefix("V")
            .split(Regex("[^0-9]+"))
            .filter { it.isNotEmpty() }
            .map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        val n = maxOf(pa.size, pb.size)
        for (i in 0 until n) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }
}
