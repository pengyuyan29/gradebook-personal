package cn.gradebook.personal.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.data.displayNumber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** 长标题单行横向跑马灯滚动（遵守「减少动态效果」无障碍设置）。 */
fun Modifier.marqueeTitle(): Modifier = composed {
    if (LocalAppearance.current.reduceMotion) this
    else this.basicMarquee(
        iterations = Int.MAX_VALUE,
        initialDelayMillis = 1200,
        velocity = 34.dp,
    )
}

/** 极简纯净卡片：无多余色彩，保持锐利清晰以衬托上方悬浮高透液态玻璃的折射效果。 */
@Composable
fun PaperCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    verticalGap: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cleanSurface(shape = DesignShape.Card)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(verticalGap),
        content = content,
    )
}

/** 撑满剩余高度的 Bento 卡片容器：头部固定，内部长列表在卡片内独立滚动，消除大屏空白。 */
@Composable
fun BentoCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cleanSurface(shape = DesignShape.Card)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** 首页聚焦主卡：纯无色极简大卡片，微妙顶光与更深沉的留白层次。 */
@Composable
fun HeroGlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalAppearance.current.dark
    val rim = if (dark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f)))
    } else {
        Brush.verticalGradient(listOf(Color.White, Color.Black.copy(alpha = 0.06f)))
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cleanSurface(shape = DesignShape.Card)
            .border(0.85.dp, rim, DesignShape.Card)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** 可点击极简卡片，带苹果式即时按下弹簧回弹。 */
@Composable
fun InteractiveGlassCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalAppearance.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.982f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 950f),
        label = "卡片按下缩放",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .cleanSurface(shape = DesignShape.Card, selected = selected)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        content = content,
    )
}

/** 极细中性分割线。 */
@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    val dark = LocalAppearance.current.dark
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.65.dp,
        color = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f),
    )
}

/** 柔影浮起主操作按钮：告别沉重纯黑实心块，改用亮白/柔灰浮起表面 + 立体阴影 + 清晰顶光边。 */
@Composable
fun GlassPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val dark = LocalAppearance.current.dark
    val reduced = LocalAppearance.current.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced) 0.972f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 950f),
        label = "主按钮缩放",
    )
    val shape = DesignShape.Control
    val bgBrush = when {
        enabled && dark -> Brush.verticalGradient(listOf(Color(0xFF34363E), Color(0xFF282A30)))
        enabled -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF3F4F7)))
        dark -> Brush.verticalGradient(listOf(Color(0xFF25262B), Color(0xFF222328)))
        else -> Brush.verticalGradient(listOf(Color(0xFFE9EAEE), Color(0xFFE4E5E9)))
    }
    val fgColor = when {
        enabled && dark -> Color(0xFFF5F5F7)
        enabled -> Ink
        dark -> Color(0xFF7B7D85)
        else -> Color(0xFF9A9CA3)
    }
    val borderBrush = if (dark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (enabled) 0.28f else 0.08f), Color.White.copy(alpha = 0.06f)))
    } else {
        Brush.verticalGradient(listOf(Color.White, Color.Black.copy(alpha = if (enabled) 0.09f else 0.04f)))
    }
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (enabled) Modifier.shadow(
                    elevation = if (pressed) 3.dp else if (dark) 10.dp else 8.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.42f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.52f else 0.16f),
                ) else Modifier
            )
            .clip(shape)
            .background(bgBrush, shape)
            .border(0.95.dp, borderBrush, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    if (!reduced) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = fgColor,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = fgColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** 次级中性按钮（浅灰/深灰精细质感）。 */
@Composable
fun GlassSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val reduced = LocalAppearance.current.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduced) 0.975f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 950f),
        label = "次按钮缩放",
    )
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else 0.55f }
            .cleanSurface(shape = DesignShape.Control)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text, color = tint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (trailingIcon != null) Icon(trailingIcon, null, Modifier.size(16.dp), tint = tint)
        }
    }
}

/** 柔影胶囊筛选标签（选中态浮起纯白/柔灰表面 + 柔和投影，告别沉重纯黑胶囊）。 */
@Composable
fun GlassFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAppearance.current.dark
    val reduced = LocalAppearance.current.reduceMotion
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.95f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 1000f),
        label = "标签缩放",
    )
    val bg = when {
        selected && dark -> Color(0xFF32343C)
        selected -> Color(0xFFFFFFFF)
        dark -> Color(0xFF1E2025)
        else -> Color(0xFFECECF0)
    }
    val fg = when {
        selected -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        selected && dark -> Color.White.copy(alpha = 0.22f)
        selected -> Color.Black.copy(alpha = 0.08f)
        dark -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.04f)
    }
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (selected) Modifier.shadow(
                    elevation = if (dark) 6.dp else 5.dp,
                    shape = DesignShape.Pill,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.36f else 0.10f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.44f else 0.14f),
                ) else Modifier
            )
            .clip(DesignShape.Pill)
            .background(bg, DesignShape.Pill)
            .border(if (selected) 0.85.dp else 0.6.dp, borderColor, DesignShape.Pill)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 15.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(action, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun IconTile(icon: ImageVector, color: Color = MaterialTheme.colorScheme.onSurface, size: Int = 42) {
    val dark = LocalAppearance.current.dark
    val bg = if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f)
    val rim = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f)
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(DesignShape.Control)
            .background(bg, DesignShape.Control)
            .border(0.65.dp, rim, DesignShape.Control),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size((size * 0.50).dp), tint = color)
    }
}

/** 纯展示的元信息文字（场次、科目数、学期等）：不加底色与描边，避免被误认为可点击的按钮。 */
@Composable
fun Pill(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text = text,
        color = color,
        style = TabularStyle,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

@Composable
fun Metric(value: String, label: String, modifier: Modifier = Modifier, suffix: String = "") {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = TabularStyle,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                color = NumberAccent,
            )
            if (suffix.isNotEmpty()) {
                Text(
                    text = suffix,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 3.dp, bottom = 3.dp),
                )
            }
        }
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}

@Composable
fun ErrorCard(message: String, onRetry: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DesignShape.Control)
            .background(MaterialTheme.colorScheme.errorContainer, DesignShape.Control)
            .border(0.8.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.24f), DesignShape.Control)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(19.dp))
        Text(
            text = message,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontSize = 12.sp,
        )
        if (onRetry != null) TextButton(onClick = onRetry) { Text("重试", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun EmptyCard(title: String, description: String? = null) {
    PaperCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            IconTile(Icons.Rounded.AutoStories, MaterialTheme.colorScheme.onSurfaceVariant, 52)
            Text(title, fontWeight = FontWeight.SemiBold)
            if (description != null) Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

/** 极简进度条，可选绘制同场班均刻度线（benchmark: 0–100）。 */
@Composable
fun ProgressBar(
    value: Double?,
    color: Color,
    modifier: Modifier = Modifier,
    benchmark: Double? = null,
) {
    val dark = LocalAppearance.current.dark
    val progress by animateFloatAsState(
        targetValue = ((value ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = if (LocalAppearance.current.reduceMotion) snap() else spring(dampingRatio = 0.92f, stiffness = 360f),
        label = "成绩进度",
    )
    val trackColor = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
    val markerColor = if (dark) Color.White.copy(alpha = 0.72f) else Ink.copy(alpha = 0.45f)

    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = trackColor, cornerRadius = r)
        val fillW = (size.width * progress).coerceAtLeast(if (progress > 0f) size.height else 0f)
        if (fillW > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(color.copy(alpha = 0.72f), color)),
                size = size.copy(width = fillW),
                cornerRadius = r,
            )
        }
        if (benchmark != null && benchmark in 0.0..100.0) {
            val bx = (size.width * (benchmark / 100.0).toFloat()).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
            drawLine(
                color = markerColor,
                start = Offset(bx, 0f),
                end = Offset(bx, size.height),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/** 统一 0–100% 轴极简平滑趋势图（支持固定高度或随 Bento 卡片自动铺满高度）。 */
@Composable
fun TrendChart(
    labels: List<String>,
    values: List<Double?>,
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
) {
    val color = TrendColor
    val dark = LocalAppearance.current.dark
    val grid = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    var selected by remember(labels, values) { mutableIntStateOf(values.indexOfLast { it != null }.coerceAtLeast(0)) }
    val description = labels.mapIndexed { i, label -> "$label ${displayNumber(values.getOrNull(i))}%" }.joinToString("，")

    Column(modifier.semantics { contentDescription = "得分率趋势，$description" }) {
        if (values.any { it != null }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = labels.getOrNull(selected).orEmpty(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Pill("${displayNumber(values.getOrNull(selected))}%", MaterialTheme.colorScheme.onSurface)
            }
        }
        val chartRowModifier = if (fillHeight) {
            Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).padding(top = 10.dp)
        } else {
            Modifier.fillMaxWidth().height(150.dp).padding(top = 10.dp)
        }
        Row(chartRowModifier) {
            Column(Modifier.width(30.dp).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                listOf("100", "50", "0").forEach {
                    Text(it, style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Canvas(Modifier.fillMaxSize().padding(vertical = 8.dp, horizontal = 8.dp)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 6f), 0f)
                for (i in 0..2) {
                    val y = size.height * i / 2f
                    drawLine(
                        color = grid,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = if (i == 2) null else dash,
                    )
                }
                val step = if (values.size > 1) size.width / (values.size - 1) else 0f
                val points = values.mapIndexed { i, v ->
                    v?.let {
                        val x = if (values.size == 1) size.width / 2f else step * i
                        val y = size.height * (1f - (it / 100.0).toFloat().coerceIn(0f, 1f))
                        Offset(x, y)
                    }
                }

                val segments = mutableListOf<List<Offset>>()
                var current = mutableListOf<Offset>()
                points.forEach { pt ->
                    if (pt == null) {
                        if (current.isNotEmpty()) {
                            segments += current
                            current = mutableListOf()
                        }
                    } else {
                        current += pt
                    }
                }
                if (current.isNotEmpty()) segments += current

                segments.forEach { seg ->
                    if (seg.size >= 2) {
                        val line = buildSmoothPath(seg)
                        val fill = Path().apply {
                            addPath(line)
                            lineTo(seg.last().x, size.height)
                            lineTo(seg.first().x, size.height)
                            close()
                        }
                        drawPath(
                            path = fill,
                            brush = Brush.verticalGradient(
                                0.0f to color.copy(alpha = if (dark) 0.14f else 0.10f),
                                0.78f to color.copy(alpha = 0.02f),
                                1.0f to Color.Transparent,
                            ),
                        )
                        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                    }
                }

                points.getOrNull(selected)?.let { sp ->
                    drawLine(
                        color = color.copy(alpha = 0.22f),
                        start = Offset(sp.x, sp.y),
                        end = Offset(sp.x, size.height),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash,
                    )
                }

                points.forEachIndexed { i, p ->
                    if (p != null) {
                        if (i == selected) {
                            drawCircle(color.copy(alpha = 0.14f), 10.dp.toPx(), p)
                            drawCircle(if (dark) Color(0xFF212227) else Color.White, 5.dp.toPx(), p)
                            drawCircle(color, 3.3.dp.toPx(), p)
                        } else {
                            drawCircle(if (dark) Color(0xFF212227) else Color.White, 3.6.dp.toPx(), p)
                            drawCircle(color, 2.2.dp.toPx(), p)
                        }
                    }
                }
            }
        }
        if (labels.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                labels.forEachIndexed { i, name ->
                    val isSel = selected == i
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(DesignShape.Control)
                            .clickable { selected = i },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .then(
                                    if (isSel) Modifier.background(
                                        if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f),
                                        DesignShape.Pill,
                                    ) else Modifier
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = name.take(5),
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildSmoothPath(points: List<Offset>): Path {
    val path = Path()
    path.moveTo(points.first().x, points.first().y)
    for (i in 0 until points.lastIndex) {
        val p0 = points[i]
        val p1 = points[i + 1]
        val midX = (p0.x + p1.x) * 0.5f
        path.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
    }
    return path
}

/** 极简环形得分率仪表环：支持可选刻度线（benchmark: 0–100）标出同场班均位置。 */
@Composable
fun ScoreRingGauge(
    rate: Double?,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    benchmark: Double? = null,
    centerValue: String = "",
    centerLabel: String = "",
    centerColor: Color = NumberAccent,
) {
    val dark = LocalAppearance.current.dark
    val reduced = LocalAppearance.current.reduceMotion
    val progress by animateFloatAsState(
        targetValue = ((rate ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.88f, stiffness = 320f),
        label = "得分率环",
    )
    val track = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
    val strokeColor = NumberAccent
    val surfaceColor = MaterialTheme.colorScheme.surface
    val markerColor = if (dark) Color.White.copy(alpha = 0.88f) else Ink.copy(alpha = 0.72f)

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val strokeW = 7.dp.toPx()
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
            if (progress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(listOf(strokeColor.copy(alpha = 0.72f), strokeColor, strokeColor.copy(alpha = 0.85f))),
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round),
                )
            }
            if (benchmark != null && benchmark in 0.0..100.0) {
                val angle = -PI / 2.0 + 2.0 * PI * (benchmark / 100.0)
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val radius = minOf(cx, cy)
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val inner = radius - strokeW / 2f - 2.dp.toPx()
                val outer = radius + strokeW / 2f + 2.dp.toPx()
                val p1 = Offset(cx + inner * cosA, cy + inner * sinA)
                val p2 = Offset(cx + outer * cosA, cy + outer * sinA)
                drawLine(
                    color = surfaceColor,
                    start = p1,
                    end = p2,
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = markerColor,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (centerValue.isNotEmpty()) {
                Text(
                    text = centerValue,
                    style = TabularStyle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = centerColor,
                )
            }
            if (centerLabel.isNotEmpty()) {
                Text(
                    text = centerLabel,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 紧凑 4 格统计摘要条（如最新 / 最高 / 最低 / 均值），提升趋势卡片信息密度。 */
@Composable
fun StatMiniStrip(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val dark = LocalAppearance.current.dark
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(DesignShape.Control)
            .background(if (dark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f), DesignShape.Control)
            .border(0.6.dp, if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.045f), DesignShape.Control)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        items.forEach { (label, value) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(value, style = TabularStyle, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = NumberAccent, maxLines = 1)
                Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** 分段比例堆叠条：紧凑呈现班级分数段分布比例与人数。 */
@Composable
fun StackedDistributionBar(
    buckets: List<Triple<String, Int, Color>>,
    modifier: Modifier = Modifier,
) {
    val total = buckets.sumOf { it.second }.coerceAtLeast(1)
    val dark = LocalAppearance.current.dark
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(DesignShape.Pill)
                .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            buckets.forEach { (_, count, color) ->
                if (count > 0) {
                    Box(
                        Modifier
                            .weight(count.toFloat() / total.toFloat())
                            .fillMaxHeight()
                            .clip(DesignShape.Pill)
                            .background(color),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            buckets.forEach { (label, count, color) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(color))
                    Text("$label $count", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * 学科均衡度雷达图（支持 3–8 科）：
 * - 叠加当前得分率多边形与同场班均虚线多边形，直观呈现强弱学科结构。
 */
@Composable
fun SubjectRadarChart(
    labels: List<String>,
    values: List<Double?>,
    benchmarks: List<Double?> = emptyList(),
    modifier: Modifier = Modifier,
) {
    if (labels.size < 3) return
    val dark = LocalAppearance.current.dark
    val gridColor = if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.09f)
    val mainStroke = NumberAccent
    val mainFill = NumberAccent.copy(alpha = if (dark) 0.22f else 0.14f)
    val benchColor = if (dark) Color.White.copy(alpha = 0.42f) else Color.Black.copy(alpha = 0.34f)
    val count = labels.size

    BoxWithConstraints(modifier.aspectRatio(1f, matchHeightConstraintsFirst = true)) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val radius = minOf(wPx, hPx) * 0.33f
        val cx = wPx / 2f
        val cy = hPx / 2f

        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val r = minOf(size.width, size.height) * 0.33f

            fun vertex(i: Int, fraction: Float): Offset {
                val angle = -PI / 2.0 + 2.0 * PI * i / count
                return Offset(
                    x = center.x + (r * fraction * cos(angle)).toFloat(),
                    y = center.y + (r * fraction * sin(angle)).toFloat(),
                )
            }

            // 三层同心多边形网格与放射轴线
            listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                val ring = Path().apply {
                    for (i in 0 until count) {
                        val pt = vertex(i, frac)
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                    close()
                }
                drawPath(ring, gridColor, style = Stroke(0.85.dp.toPx()))
            }
            for (i in 0 until count) {
                drawLine(gridColor, center, vertex(i, 1f), strokeWidth = 0.8.dp.toPx())
            }

            // 同场班均虚线多边形
            if (benchmarks.size == count && benchmarks.any { it != null }) {
                val benchPath = Path().apply {
                    for (i in 0 until count) {
                        val frac = ((benchmarks[i] ?: 0.0) / 100.0).toFloat().coerceIn(0.05f, 1f)
                        val pt = vertex(i, frac)
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                    close()
                }
                drawPath(
                    benchPath,
                    benchColor,
                    style = Stroke(1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))),
                )
            }

            // 主得分率多边形
            if (values.any { it != null }) {
                val dataPath = Path().apply {
                    for (i in 0 until count) {
                        val frac = ((values.getOrNull(i) ?: 0.0) / 100.0).toFloat().coerceIn(0.05f, 1f)
                        val pt = vertex(i, frac)
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                    close()
                }
                drawPath(dataPath, mainFill)
                drawPath(dataPath, mainStroke, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                for (i in 0 until count) {
                    val v = values.getOrNull(i) ?: continue
                    val pt = vertex(i, (v / 100.0).toFloat().coerceIn(0.05f, 1f))
                    drawCircle(if (dark) Color(0xFF212227) else Color.White, 3.8.dp.toPx(), pt)
                    drawCircle(mainStroke, 2.3.dp.toPx(), pt)
                }
            }
        }

        // 外圈学科名称标签（使用系统字体渲染保证清晰锐利）
        val labelRadius = radius + with(density) { 18.dp.toPx() }
        labels.forEachIndexed { i, name ->
            val angle = -PI / 2.0 + 2.0 * PI * i / count
            val lx = cx + (labelRadius * cos(angle)).toFloat()
            val ly = cy + (labelRadius * sin(angle)).toFloat()
            Text(
                text = name.take(3),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .offset { IntOffset((lx - with(density) { 16.dp.toPx() }).roundToInt(), (ly - with(density) { 8.dp.toPx() }).roundToInt()) }
                    .width(32.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** 迷你历次考试柱状图：用于个人页学业数据快照，直观呈现历次得分率走势。 */
@Composable
fun MiniExamBarChart(
    labels: List<String>,
    values: List<Double?>,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    val dark = LocalAppearance.current.dark
    val activeBar = NumberAccent
    val normalBar = NumberAccent.copy(alpha = if (dark) 0.36f else 0.28f)
    val trackBar = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.045f)

    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val lastNonNull = values.indexOfLast { it != null }
        labels.forEachIndexed { idx, label ->
            val v = values.getOrNull(idx)
            val pct = ((v ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
            val isLatest = idx == lastNonNull
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = if (v != null) "${displayNumber(v, 0)}%" else "—",
                    style = TabularStyle,
                    fontSize = 11.sp,
                    fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Normal,
                    color = if (isLatest) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(min = 12.dp, max = 26.dp)
                        .fillMaxWidth(0.55f)
                        .clip(DesignShape.Pill)
                        .background(trackBar),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    if (pct > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(pct.coerceAtLeast(0.08f))
                                .clip(DesignShape.Pill)
                                .background(if (isLatest) activeBar else normalBar),
                        )
                    }
                }
                Text(
                    text = label.take(4),
                    fontSize = 11.sp,
                    color = if (isLatest) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 纯中性极简输入框样式。 */
@Composable
fun glassTextFieldColors(): TextFieldColors {
    val dark = LocalAppearance.current.dark
    val container = if (dark) Color(0xFF26272D) else Color(0xFFF0F0F4)
    val focusedContainer = if (dark) Color(0xFF2C2E35) else Color(0xFFFFFFFF)
    val unfocusedBorder = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.09f)
    val focusedBorder = if (dark) Color.White.copy(alpha = 0.55f) else Ink.copy(alpha = 0.55f)
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = focusedContainer,
        unfocusedContainerColor = container,
        disabledContainerColor = container.copy(alpha = 0.5f),
        focusedBorderColor = focusedBorder,
        unfocusedBorderColor = unfocusedBorder,
        focusedLabelColor = MaterialTheme.colorScheme.onSurface,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        cursorColor = MaterialTheme.colorScheme.onSurface,
    )
}
