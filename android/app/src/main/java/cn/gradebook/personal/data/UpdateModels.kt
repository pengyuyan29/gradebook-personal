package cn.gradebook.personal.data

import org.json.JSONArray
import org.json.JSONObject

/** 新安装与版本更新操作指引类型。 */
enum class GuideMode {
    FRESH_INSTALL,
    UPDATED,
}

/** GitHub Release 返回的 Android 最新版本信息。 */
data class AppReleaseInfo(
    val appName: String,
    val versionName: String,
    val versionCode: Int,
    val minSupportedCode: Int,
    val forceUpdate: Boolean,
    val releasedAt: String,
    val fileName: String,
    val downloadUrl: String,
    val githubReleaseUrl: String = "",
    val sha256: String,
    val sizeBytes: Long,
    val minAndroid: String,
    val changelog: List<String>,
    val available: Boolean,
) {
    fun isNewerThan(currentCode: Int, currentName: String): Boolean {
        if (versionCode > currentCode) return true
        if (versionCode < currentCode) return false
        return compareSemver(versionName, currentName) > 0
    }

    fun requiresForceUpdate(currentCode: Int): Boolean =
        forceUpdate || (minSupportedCode > 0 && currentCode < minSupportedCode)

    fun resolvedPageUrl(): String = githubReleaseUrl.ifBlank { downloadUrl }
}

fun compareSemver(a: String, b: String): Int {
    fun parts(v: String): List<Int> = v.trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('-')
        .substringBefore('+')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }

    val pa = parts(a)
    val pb = parts(b)
    val len = maxOf(pa.size, pb.size)
    for (i in 0 until len) {
        val diff = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
        if (diff != 0) return diff
    }
    return 0
}

fun semverToVersionCode(versionName: String): Int {
    val parts = versionName.trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('-')
        .substringBefore('+')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }
    val major = parts.getOrElse(0) { 0 }
    val minor = parts.getOrElse(1) { 0 }
    val patch = parts.getOrElse(2) { 0 }
    return major * 100 + minor * 10 + patch
}

fun determineGuideMode(lastSeenCode: Int, hasLegacyState: Boolean, currentCode: Int): GuideMode? = when {
    lastSeenCode >= currentCode -> null
    lastSeenCode in 1 until currentCode -> GuideMode.UPDATED
    hasLegacyState -> GuideMode.UPDATED
    else -> GuideMode.FRESH_INSTALL
}

/** 解析 GitHub `/repos/<owner>/<repo>/releases/latest` 响应。 */
fun parseGithubRelease(json: JSONObject, repo: String): AppReleaseInfo? {
    val tag = json.optString("tag_name").trim()
    val versionName = tag.removePrefix("v").removePrefix("V").ifBlank { return null }
    val body = json.optString("body")
    val assets = json.optJSONArray("assets") ?: JSONArray()
    var apkName = ""
    var apkUrl = ""
    var apkSize = 0L
    for (i in 0 until assets.length()) {
        val item = assets.optJSONObject(i) ?: continue
        val name = item.optString("name").trim()
        if (name.endsWith(".apk", ignoreCase = true)) {
            apkName = name
            apkUrl = item.optString("browser_download_url").trim()
            apkSize = item.optLong("size", 0L).coerceAtLeast(0L)
            break
        }
    }
    if (apkUrl.isBlank()) return null

    val shaMatch = Regex("sha-?256\\s*[:：]\\s*([0-9a-fA-F]{64})", RegexOption.IGNORE_CASE).find(body)
    val codeMatch = Regex("versionCode\\s*[:：=]\\s*(\\d{1,9})", RegexOption.IGNORE_CASE).find(body)
    val versionCode = codeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: semverToVersionCode(versionName)
    val changelog = body.lineSequence()
        .map { it.trim() }
        .filter { it.startsWith("- ") || it.startsWith("* ") || it.startsWith("• ") }
        .map { it.drop(2).trim() }
        .filter {
            it.isNotEmpty() &&
                !it.startsWith("SHA-256", ignoreCase = true) &&
                !it.startsWith("versionCode", ignoreCase = true) &&
                !it.startsWith("文件名") &&
                !it.startsWith("正式签名")
        }
        .take(10)
        .toList()

    return AppReleaseInfo(
        appName = "成绩册·个人版",
        versionName = versionName,
        versionCode = versionCode,
        minSupportedCode = 1,
        forceUpdate = false,
        releasedAt = json.optString("published_at").take(10),
        fileName = apkName,
        downloadUrl = apkUrl,
        githubReleaseUrl = json.optString("html_url").ifBlank { "https://github.com/$repo/releases/latest" },
        sha256 = shaMatch?.groupValues?.getOrNull(1)?.uppercase().orEmpty(),
        sizeBytes = apkSize,
        minAndroid = "Android 8.0+",
        changelog = changelog,
        available = true,
    )
}
