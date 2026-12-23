package cn.gradebook.personal.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.*

/**
 * 小题得分明细与答题卡扫描件查看页（支持离线缓存 + 按需从新教育拉取 + 全屏双指缩放看图）。
 */
@Composable
fun PaperAnswerScreen(
    model: GradeViewModel,
    onClose: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val state = model.state
    val exam = state.snapshot.exams.find { it.id == state.paperExamId }
    val activeKey = state.paperSubjectKey
    val bundle = state.paperBundle
    var onlyLostMarks by remember(state.paperExamId, activeKey) { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<Pair<String, String>?>(null) } // title to url

    val items = bundle?.items.orEmpty()
    val filtered = remember(items, onlyLostMarks) {
        if (onlyLostMarks) items.filterNot { it.isFullMark } else items
    }
    val totalGot = remember(items) { items.mapNotNull { it.score }.sum() }
    val totalFull = remember(items) { items.mapNotNull { it.fullScore }.sum() }
    val lostCount = remember(items) { items.count { !it.isFullMark } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回成绩")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = exam?.name ?: "小题与答题卡",
                    modifier = Modifier.marqueeTitle(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "小题得分明细与答题卡原图",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (exam?.isRemoteSynced == true) {
                IconButton(onClick = model::refreshPaperDetail, enabled = !state.paperLoading) {
                    Icon(Icons.Rounded.Refresh, "刷新小题")
                }
            }
        }

        // 科目胶囊切换条
        if (exam != null && exam.subjects.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                exam.subjects.forEach { sub ->
                    val selected = sub.key == activeKey
                    val cached = sub.key in exam.paperCachedSubjects
                    Row(
                        modifier = Modifier
                            .clip(DesignShape.Pill)
                            .background(if (selected) NumberAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
                            .border(0.8.dp, if (selected) NumberAccent.copy(alpha = 0.55f) else Color.Transparent, DesignShape.Pill)
                            .clickable { model.openPaperDetail(exam.id, sub.key) }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = sub.name,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (cached) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(Green))
                        }
                    }
                }
            }
        }

        if (state.paperLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = NumberAccent)
                    Text("正在拉取小题与答题卡…", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (state.paperError != null && items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                val targetPlatform = exam?.syncPlatform
                PaperCard {
                    Text(state.paperError, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    if (targetPlatform != null && !state.isPlatformConnected(targetPlatform)) {
                        GlassPrimaryButton("登录${targetPlatform.displayName}账号", onClick = onOpenSync, modifier = Modifier.fillMaxWidth())
                    } else if (exam?.isRemoteSynced == true) {
                        GlassSecondaryButton("重新尝试拉取", onClick = model::refreshPaperDetail, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    HeroGlassCard {
                        Row(Modifier.fillMaxWidth()) {
                            Metric(displayNumber(totalGot, 1), "小题合计", Modifier.weight(1f), "分")
                            Metric(if (totalFull > 0) "${displayNumber(totalGot / totalFull * 100.0, 1)}%" else "—", "本卷得分率", Modifier.weight(1f))
                            Metric(lostCount.toString(), "失分题数", Modifier.weight(1f), "道")
                        }
                        GlassDivider()
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("共 ${items.size} 道小题 · 绿色满分 / 红色失分", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("只看失分", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Switch(checked = onlyLostMarks, onCheckedChange = { onlyLostMarks = it })
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item { EmptyCard("没有失分题目", "本卷所有小题均已拿满分数！") }
                }

                items(filtered, key = { "${it.questionNumber}-${it.hashCode()}" }) { q ->
                    QuestionAnswerCard(
                        item = q,
                        onPreviewScan = { label, url -> previewImage = label to url },
                    )
                }
            }
        }
    }

    previewImage?.let { (title, url) ->
        ScanZoomLightbox(
            title = title,
            url = url,
            onDismiss = { previewImage = null },
        )
    }
}

@Composable
private fun QuestionAnswerCard(
    item: QuestionAnswerItem,
    onPreviewScan: (String, String) -> Unit,
) {
    val tone = when {
        item.isFullMark -> Green
        item.isZero -> CoralRed
        else -> Color(0xFFD9822B)
    }
    val pct = if (item.score != null && item.fullScore != null && item.fullScore > 0) {
        item.score / item.fullScore * 100.0
    } else null

    PaperCard(contentPadding = PaddingValues(15.dp), verticalGap = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .clip(DesignShape.Control)
                    .background(tone.copy(alpha = 0.14f))
                    .border(0.8.dp, tone.copy(alpha = 0.35f), DesignShape.Control)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text("第 ${item.questionNumber} 题", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tone)
            }
            if (item.isSubjective) Pill("主观题") else Pill("客观题")
            Spacer(Modifier.weight(1f))
            Text(
                text = "${item.score?.scoreInputText() ?: "—"} / ${item.fullScore?.scoreInputText() ?: "—"}",
                style = TabularStyle,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = tone,
            )
        }

        if (pct != null) {
            ProgressBar(value = pct, color = tone, benchmark = item.classRatio)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item.studentAnswer.isNotBlank()) {
                Text("我的作答：${item.studentAnswer}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            if (item.classAvgScore != null) {
                Text("班均 ${displayNumber(item.classAvgScore, 2)}", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.classRatio != null) {
                Text("班率 ${displayNumber(item.classRatio, 0)}%", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.gradeRatio != null) {
                Text("年率 ${displayNumber(item.gradeRatio, 0)}%", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val scanEntries = buildList {
            if (item.gradedScanUrl.isNotBlank()) add("批阅图" to item.gradedScanUrl)
            if (item.rawScanUrl.isNotBlank() && item.rawScanUrl != item.gradedScanUrl) add("原卷图" to item.rawScanUrl)
            item.excellentScanUrls.forEachIndexed { idx, u -> add("优秀答卷${if (idx > 0) idx + 1 else ""}" to u) }
        }
        if (scanEntries.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                scanEntries.forEach { (label, url) ->
                    ScanThumbnailChip(
                        label = label,
                        url = url,
                        onClick = { onPreviewScan("第 ${item.questionNumber} 题 · $label", url) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanThumbnailChip(
    label: String,
    url: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }

    LaunchedEffect(url) {
        loading = true
        bitmap = RemoteImageLoader.load(context, url)
        loading = false
    }

    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(DesignShape.Control)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, DesignShape.Control)
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(DesignShape.Control)
                .background(Color.Black.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                bitmap != null -> Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                loading -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = NumberAccent)
                else -> Icon(Icons.Rounded.BrokenImage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Rounded.ZoomIn, null, Modifier.size(13.dp), tint = NumberAccent)
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ScanZoomLightbox(
    title: String,
    url: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(url) {
        loading = true
        bitmap = RemoteImageLoader.load(context, url)
        loading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            when {
                loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                bitmap != null -> {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                    scale = nextScale
                                    offset = if (nextScale > 1f) offset + pan else Offset.Zero
                                }
                            }
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.1f) {
                                            scale = 1f; offset = Offset.Zero
                                        } else {
                                            scale = 2.5f
                                        }
                                    },
                                )
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
                else -> Text("答题卡图片加载失败", color = Color.White, modifier = Modifier.align(Alignment.Center))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "关闭预览", tint = Color.White)
                }
            }
            Text(
                text = "双指缩放 · 双击还原",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
            )
        }
    }
}
