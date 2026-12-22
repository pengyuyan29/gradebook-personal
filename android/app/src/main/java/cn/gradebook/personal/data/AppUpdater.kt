package cn.gradebook.personal.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 个人单机版应用内更新：查询 GitHub Releases 最新正式版、下载 APK、SHA-256 完整性校验并唤起系统安装器。
 */
object AppUpdater {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> "${bytes / 1024L} KB"
            else -> "$bytes B"
        }
    }

    fun updatesDir(context: Context): File {
        val base = context.externalCacheDir ?: context.cacheDir
        return File(base, "updates").apply { mkdirs() }
    }

    fun fetchGithubRelease(repo: String): AppReleaseInfo? {
        val cleanRepo = repo.trim()
        if (cleanRepo.isBlank() || !cleanRepo.contains('/')) return null
        val req = Request.Builder()
            .url("https://api.github.com/repos/$cleanRepo/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Gradebook-Personal-Android")
            .build()
        return client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) return null
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) return null
            parseGithubRelease(JSONObject(raw), cleanRepo)
        }
    }

    fun downloadApk(
        context: Context,
        url: String,
        fileName: String,
        expectedSha256: String,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit,
    ): File {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "gradebook-personal-update.apk" }
        val dir = updatesDir(context)
        val target = File(dir, safeName)
        val temp = File(dir, "$safeName.part")
        if (temp.exists()) temp.delete()

        onStatus("正在从 GitHub Release 下载安装包…")
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("安装包下载失败（HTTP ${response.code}）")
            }
            val body = response.body ?: throw IOException("安装包内容为空")
            val total = body.contentLength()
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            body.byteStream().use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (total > 0L) {
                            onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.flush()
                }
            }

            if (downloaded <= 0L) {
                temp.delete()
                throw IOException("下载的安装包为空，请重试")
            }

            val actualSha = digest.digest().joinToString("") { "%02X".format(it) }
            if (expectedSha256.isNotBlank() && !actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                temp.delete()
                throw IOException("安装包 SHA-256 校验失败，请重新下载或前往官网获取")
            }
        }

        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        onProgress(1f)
        return target
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (!apkFile.isFile) throw IOException("安装包已失效，请重新下载")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return false
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }
}
