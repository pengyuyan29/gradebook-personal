package cn.gradebook.personal.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.BuildConfig
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.AppReleaseInfo
import cn.gradebook.personal.data.AppUpdater
import cn.gradebook.personal.data.GuideMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 新版本升级弹窗（对齐原版高透液态玻璃风格）：
 * 展示版本号跃迁、安装包体积、更新日志，支持应用内直下 SHA-256 校验安装或跳转 GitHub Release 下载。
 */
@Composable
fun AppUpdateOverlay(
    release: AppReleaseInfo,
    model: GradeViewModel,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onIgnore: () -> Unit,
) {
    val state = model.state
    val dark = LocalAppearance.current.dark
    val context = LocalContext.current
    val force = release.requiresForceUpdate(BuildConfig.VERSION_CODE)
    val progress = state.downloadProgress
    val downloading = progress != null
    val readyToInstall = !downloading && !state.downloadedApkPath.isNullOrBlank()

    val openBrowser: (String) -> Unit = { url ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (dark) 0.34f else 0.18f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (!force && !downloading) onDismiss() },
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        val surfaceMod = if (backdrop != null) {
            Modifier.clearLiquidGlass(
                backdrop = backdrop,
                shape = DesignShape.Panel,
                cornerRadius = 30.dp,
                blurRadius = 4.0.dp,
                rimWidth = 18.dp,
                tintAlphaLight = 0.30f,
                tintAlphaDark = 0.38f,
                elevation = 22.dp,
            )
        } else {
            Modifier.cleanSurface(shape = DesignShape.Panel)
        }

        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .testTag("app-update-dialog")
                .then(surfaceMod)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .shadow(if (dark) 8.dp else 6.dp, DesignShape.Control)
                        .clip(DesignShape.Control)
                        .background(if (dark) Color(0xFF2E313A) else Color.White, DesignShape.Control)
                        .border(0.85.dp, if (dark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.07f), DesignShape.Control),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SystemUpdate, null, Modifier.size(23.dp), tint = NumberAccent)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (force) "发现重要更新" else "发现新版本", style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("v${BuildConfig.VERSION_NAME}", style = TabularStyle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("v${release.versionName}", style = TabularStyle, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NumberAccent)
                        if (release.sizeBytes > 0L) {
                            Text("· ${AppUpdater.formatBytes(release.sizeBytes)}", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!force && !downloading) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .cleanSurface(shape = CircleShape, recessed = true)
                            .clickable(role = Role.Button, onClick = onDismiss)
                            .semantics { contentDescription = "关闭更新弹窗" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Close, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            val notes = release.changelog.ifEmpty {
                listOf("包含体验优化与稳定性提升，建议升级至最新版本。")
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .clip(DesignShape.Control)
                    .background(if (dark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.03f), DesignShape.Control)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("更新内容", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    if (release.releasedAt.isNotBlank()) {
                        Text(release.releasedAt, style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                notes.forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 6.dp).size(6.dp).clip(CircleShape).background(NumberAccent))
                        Text(line, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    }
                }
            }

            if (progress != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.downloadStatus ?: "正在下载安装包…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(progress * 100f).roundToInt().coerceIn(0, 100)}%", style = TabularStyle, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NumberAccent)
                    }
                    ProgressBar(value = (progress * 100.0).coerceIn(2.0, 100.0), color = NumberAccent)
                }
            }

            if (!state.updateError.isNullOrBlank()) {
                ErrorCard(state.updateError)
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassPrimaryButton(
                    text = when {
                        downloading -> "下载中…"
                        readyToInstall -> "立即安装 v${release.versionName}"
                        else -> "立即下载更新"
                    },
                    onClick = {
                        if (release.available) model.downloadAndInstallUpdate()
                        else openBrowser(release.resolvedPageUrl())
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !downloading,
                    loading = downloading,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val pageUrl = release.resolvedPageUrl()
                    if (pageUrl.isNotBlank()) {
                        GlassSecondaryButton("浏览器下载", onClick = { openBrowser(pageUrl) }, modifier = Modifier.weight(1f))
                    }
                    if (!force && !downloading) {
                        GlassSecondaryButton("暂不更新", onClick = onDismiss, modifier = Modifier.weight(1f))
                    }
                }
                if (!force && !downloading) {
                    TextButton(onClick = onIgnore, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("忽略此版本（后续仍可在「我的 → 检查更新」升级）", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private data class PersonalGuideStep(
    val badge: String,
    val title: String,
    val description: String,
    val tips: List<String>,
    val icon: ImageVector,
)

private fun buildPersonalGuideSteps(mode: GuideMode): List<PersonalGuideStep> = when (mode) {
    GuideMode.FRESH_INSTALL -> listOf(
        PersonalGuideStep(
            badge = "STEP 01 · 纯本地单机隐私优先",
            title = "属于你自己的离线成绩册",
            description = "无需搭建服务器，全部成绩、小题记录与 69 项成长成就 100% 保存在本机，随时可导出 JSON 备份迁移。",
            tips = listOf(
                "可与班级版「成绩册」共存安装，互不干扰",
                "前往「我的 → 外观与玻璃效果」可切换深浅主题与透明度",
            ),
            icon = Icons.Rounded.AutoAwesome,
        ),
        PersonalGuideStep(
            badge = "STEP 02 · 多平台同步 + 全班成绩单导入",
            title = "四种方式把成绩装进口袋",
            description = "直连新教育、好分数、智学网、七天网络拉取历年成绩与答题卡；也可直接导入老师发的 Excel (.xlsx) / CSV 全班成绩单自动算班均与排名。",
            tips = listOf(
                "导入全班成绩单时全离线解析，自动按同分同名次算班排/年排",
                "也支持手动录入或粘贴微信/QQ 群里的成绩表格",
            ),
            icon = Icons.Rounded.CloudSync,
        ),
        PersonalGuideStep(
            badge = "STEP 03 · 趋势分析、回顾书架与成就",
            title = "文理科切换、学期趋势与 69 枚徽章",
            description = "自动绘制个人 vs 班均双线趋势、学科热力图与考试/学年回顾，并按历次表现离线解锁炫彩成就徽章。",
            tips = listOf(
                "点击顶部或首页「回顾」体验三种主题的成长故事书",
                "在「我的 → 检查更新」可随时检查 GitHub 最新正式版",
            ),
            icon = Icons.Rounded.EmojiEvents,
        ),
    )

    GuideMode.UPDATED -> listOf(
        PersonalGuideStep(
            badge = "WHAT'S NEW · v${BuildConfig.VERSION_NAME}",
            title = "成绩册·个人版已更新",
            description = "新增 Excel/CSV 全班成绩单与历次表导入、四大查分平台统一同步中心与 GitHub Release 应用内自动更新。",
            tips = listOf(
                "导入全班成绩单可一键算出各科与总分的班均、年均及名次",
                "随时可在「我的 → 使用指引」重新查看本向导",
            ),
            icon = Icons.Rounded.AutoAwesome,
        ),
    )
}

@Composable
fun AppGuideOverlay(
    mode: GuideMode,
    backdrop: Backdrop?,
    onFinish: () -> Unit,
) {
    val dark = LocalAppearance.current.dark
    val steps = remember(mode) { buildPersonalGuideSteps(mode) }
    val pager = rememberPagerState(pageCount = { steps.size })
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (dark) 0.36f else 0.18f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        val surfaceMod = if (backdrop != null) {
            Modifier.clearLiquidGlass(
                backdrop = backdrop,
                shape = DesignShape.Panel,
                cornerRadius = 30.dp,
                blurRadius = 4.0.dp,
                rimWidth = 18.dp,
                tintAlphaLight = 0.32f,
                tintAlphaDark = 0.40f,
                elevation = 22.dp,
            )
        } else {
            Modifier.cleanSurface(shape = DesignShape.Panel)
        }

        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth()
                .then(surfaceMod)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (mode == GuideMode.FRESH_INSTALL) "欢迎使用 · 成绩册个人版" else "新版本亮点", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NumberAccent)
                TextButton(onClick = onFinish, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("跳过", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
                val step = steps[page]
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(step.icon, NumberAccent, 46)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(step.badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NumberAccent)
                            Text(step.title, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    Text(step.description, fontSize = 13.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DesignShape.Control)
                            .background(if (dark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        step.tips.forEach { tip ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.padding(top = 6.dp).size(5.dp).clip(CircleShape).background(NumberAccent))
                                Text(tip, fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                repeat(steps.size) { i ->
                    val active = pager.currentPage == i
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .height(6.dp)
                            .width(if (active) 20.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)),
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pager.currentPage > 0) {
                    GlassSecondaryButton(
                        text = "上一步",
                        onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        modifier = Modifier.weight(1f),
                    )
                }
                val isLast = pager.currentPage == steps.lastIndex
                GlassPrimaryButton(
                    text = if (isLast) "开始使用" else "下一步",
                    onClick = {
                        if (isLast) onFinish()
                        else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    },
                    modifier = Modifier.weight(1.3f),
                )
            }
        }
    }
}
