package cn.gradebook.personal.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.gradebook.personal.data.SyncPlatform
import cn.gradebook.personal.data.XinJiaoYuClient

/**
 * 可见官方网页登录弹窗：
 * 由学生本人在官方登录页输入账号密码并亲自完成官方验证，登录成功后自动读取系统 CookieManager 凭证返回。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlatformWebLoginDialog(
    platform: SyncPlatform,
    onCookieCaptured: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var currentUrl by remember { mutableStateOf(platform.webLoginUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var captured by remember { mutableStateOf(false) }

    fun collectCookie(url: String?): String {
        val cm = CookieManager.getInstance()
        cm.flush()
        val urlsToCheck = when (platform) {
            SyncPlatform.HAOFENSHU -> listOf("https://hfs-be.yunxiao.com", "https://www.haofenshu.com", "https://hfs.yunxiao.com")
            SyncPlatform.ZHIXUE -> listOf("https://www.zhixue.com", url.orEmpty())
            SyncPlatform.SEVEN_NET -> listOf("https://student-m.7net.cc", "https://www.7net.cc", url.orEmpty())
            SyncPlatform.XINJIAOYU -> listOf("https://www.xinjiaoyu.com", url.orEmpty())
        }.filter(String::isNotBlank)
        val merged = LinkedHashMap<String, String>()
        urlsToCheck.forEach { target ->
            val raw = cm.getCookie(target).orEmpty()
            raw.split(";").forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val k = part.substring(0, idx).trim()
                    val v = part.substring(idx + 1).trim()
                    if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
                }
            }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun isLikelyLoggedIn(url: String, cookie: String): Boolean = when (platform) {
        SyncPlatform.HAOFENSHU -> cookie.contains("hfs-session-id=")
        SyncPlatform.ZHIXUE -> (url.contains("/htm-vessel/") || url.contains("/container/")) &&
            (cookie.contains("tlsysSessionId=") || cookie.contains("loginUserName="))
        SyncPlatform.SEVEN_NET -> cookie.contains("7netticket=")
        SyncPlatform.XINJIAOYU -> false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "关闭登录页")
                }
                Column(Modifier.weight(1f)) {
                    Text("${platform.displayName}官方网页登录", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(currentUrl, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = {
                        val cookie = collectCookie(currentUrl)
                        if (cookie.isNotBlank()) {
                            captured = true
                            onCookieCaptured(cookie)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("已登录，读取", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = NumberAccent,
                )
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.userAgentString = XinJiaoYuClient.CHROME_UA
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                val u = url.orEmpty()
                                currentUrl = u
                                if (!captured) {
                                    val cookie = collectCookie(u)
                                    if (isLikelyLoggedIn(u, cookie)) {
                                        captured = true
                                        onCookieCaptured(cookie)
                                    }
                                }
                            }
                        }
                        loadUrl(platform.webLoginUrl)
                    }
                },
            )
        }
    }
}
