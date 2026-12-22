package cn.gradebook.personal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 零依赖答题卡扫描图异步加载器（内存 LruCache + 本地磁盘缓存 + 自动附带新教育 Referer）。
 */
object RemoteImageLoader {
    private val memCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun load(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (clean.isBlank()) return@withContext null
        memCache.get(clean)?.let { return@withContext it }

        val cacheDir = File(context.cacheDir, "paper_scans").apply { mkdirs() }
        val cacheFile = File(cacheDir, "${XinJiaoYuCrypto.md5Hex(clean)}.img")
        if (cacheFile.isFile && cacheFile.length() > 0) {
            decodeSampled(cacheFile.readBytes())?.let { bmp ->
                memCache.put(clean, bmp)
                return@withContext bmp
            }
        }

        val referer = when {
            clean.contains("haofenshu", ignoreCase = true) || clean.contains("yunxiao", ignoreCase = true) -> "https://www.haofenshu.com/"
            clean.contains("zhixue", ignoreCase = true) -> "https://www.zhixue.com/"
            clean.contains("7net", ignoreCase = true) -> "https://student-m.7net.cc/"
            else -> "https://www.xinjiaoyu.com/"
        }
        val req = Request.Builder()
            .url(clean)
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Referer", referer)
            .get()
            .build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                runCatching { cacheFile.writeBytes(bytes) }
                decodeSampled(bytes)?.also { memCache.put(clean, it) }
            }
        }.getOrNull()
    }

    private fun decodeSampled(bytes: ByteArray, maxDim: Int = 2200): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }
}
