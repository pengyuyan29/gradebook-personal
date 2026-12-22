package cn.gradebook.personal.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 五大稀有度专属炫彩光效配置：神话流焰虹金 / 传说璀璨流金 / 史诗幻彩紫晶 / 稀有星海冰蓝 / 普通钛银光泽。 */
data class RarityFx(
    val primary: Color,
    val secondary: Color,
    val highlight: Color,
    val glow: Color,
    val textOnBadge: Color,
    val surfaceLight: List<Color>,
    val surfaceDark: List<Color>,
    val borderSweep: List<Color>,
    val sparkleCount: Int,
    val hasRays: Boolean,
)

fun rarityFxOf(rarity: String): RarityFx = when (rarity) {
    "mythic" -> RarityFx(
        primary = Color(0xFFFF2E5B),
        secondary = Color(0xFFFFA600),
        highlight = Color(0xFFFFF0A8),
        glow = Color(0xFFFF3D6E),
        textOnBadge = Color.White,
        surfaceLight = listOf(Color(0xFFFF3366), Color(0xFFFF6B2B), Color(0xFFFFB700)),
        surfaceDark = listOf(Color(0xFFFF2858), Color(0xFFFF5E24), Color(0xFFE69D00)),
        borderSweep = listOf(Color(0xFFFFF5B8), Color(0xFFFF2E63), Color(0xFFFFB700), Color(0xFFFF47C2), Color(0xFFFFF5B8)),
        sparkleCount = 12,
        hasRays = true,
    )
    "legend" -> RarityFx(
        primary = Color(0xFFF59E0B),
        secondary = Color(0xFFFFD84D),
        highlight = Color(0xFFFFFBE0),
        glow = Color(0xFFFFB300),
        textOnBadge = Color(0xFF3E2200),
        surfaceLight = listOf(Color(0xFFFFCF33), Color(0xFFFF9F1A), Color(0xFFE67700)),
        surfaceDark = listOf(Color(0xFFFFCA28), Color(0xFFF59200), Color(0xFFC96400)),
        borderSweep = listOf(Color(0xFFFFF9D2), Color(0xFFFFA000), Color(0xFFFFE57F), Color(0xFFFF7A00), Color(0xFFFFF9D2)),
        sparkleCount = 9,
        hasRays = true,
    )
    "epic" -> RarityFx(
        primary = Color(0xFF8B5CF6),
        secondary = Color(0xFFC084FC),
        highlight = Color(0xFFF3E8FF),
        glow = Color(0xFF9333EA),
        textOnBadge = Color.White,
        surfaceLight = listOf(Color(0xFF7C3AED), Color(0xFFA855F7), Color(0xFF6366F1)),
        surfaceDark = listOf(Color(0xFF6D28D9), Color(0xFF9333EA), Color(0xFF4F46E5)),
        borderSweep = listOf(Color(0xFFF3E8FF), Color(0xFFA855F7), Color(0xFF38BDF8), Color(0xFF8B5CF6), Color(0xFFF3E8FF)),
        sparkleCount = 6,
        hasRays = false,
    )
    "rare" -> RarityFx(
        primary = Color(0xFF0EA5E9),
        secondary = Color(0xFF38BDF8),
        highlight = Color(0xFFE0F7FF),
        glow = Color(0xFF0284C7),
        textOnBadge = Color.White,
        surfaceLight = listOf(Color(0xFF0EA5E9), Color(0xFF38BDF8), Color(0xFF2563EB)),
        surfaceDark = listOf(Color(0xFF0284C7), Color(0xFF0EA5E9), Color(0xFF1D4ED8)),
        borderSweep = listOf(Color(0xFFE0F7FF), Color(0xFF38BDF8), Color(0xFF60A5FA), Color(0xFFE0F7FF)),
        sparkleCount = 4,
        hasRays = false,
    )
    else -> RarityFx(
        primary = Color(0xFF64748B),
        secondary = Color(0xFF94A3B8),
        highlight = Color(0xFFF1F5F9),
        glow = Color(0xFF64748B),
        textOnBadge = Color.White,
        surfaceLight = listOf(Color(0xFF7C8B9E), Color(0xFF94A3B8), Color(0xFF64748B)),
        surfaceDark = listOf(Color(0xFF525E70), Color(0xFF718096), Color(0xFF475569)),
        borderSweep = listOf(Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFFE2E8F0), Color(0xFFF8FAFC)),
        sparkleCount = 0,
        hasRays = false,
    )
}

fun levelColorsOf(key: String): Pair<Color, Color> = when (key) {
    "king" -> Color(0xFFFF2E5B) to Color(0xFFFFB700)
    "diamond" -> Color(0xFF38BDF8) to Color(0xFF8B5CF6)
    "platinum" -> Color(0xFF2DD4BF) to Color(0xFF38BDF8)
    "gold" -> Color(0xFFFFB300) to Color(0xFFFFE066)
    "silver" -> Color(0xFF94A3B8) to Color(0xFFE2E8F0)
    else -> Color(0xFFB4784B) to Color(0xFFE2AE7E)
}

/**
 * 佩戴在名字后边的炫光动态成就徽章：
 * - 实时流光扫光 + 炫彩旋转流光边框 + 呼吸光晕 + 稀有度微星芒粒子
 */
@Composable
fun EquippedAchievementBadge(
    item: AchievementItem,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val fx = remember(item.rarity) { rarityFxOf(item.rarity) }
    val dark = LocalAppearance.current.dark
    val reducedMotion = LocalAppearance.current.reduceMotion

    val infinite = rememberInfiniteTransition(label = "佩戴徽章流光")
    val shimmer by infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (item.rarityOrder >= 3) 2100 else 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "斜向扫光",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "星芒呼吸",
    )
    val phase = if (reducedMotion) 0.4f else shimmer
    val glowAlpha = if (reducedMotion) 0.85f else pulse

    val bgBrush = Brush.linearGradient(if (dark) fx.surfaceDark else fx.surfaceLight)
    val borderBrush = Brush.linearGradient(
        colors = fx.borderSweep,
        start = Offset(phase * 180f, 0f),
        end = Offset(phase * 180f + 160f, 80f),
    )

    Row(
        modifier = modifier
            .shadow(
                elevation = if (item.rarityOrder >= 3) 10.dp else 6.dp,
                shape = DesignShape.Pill,
                ambientColor = fx.glow.copy(alpha = 0.62f * glowAlpha),
                spotColor = fx.glow.copy(alpha = 0.75f * glowAlpha),
            )
            .clip(DesignShape.Pill)
            .background(bgBrush, DesignShape.Pill)
            .drawWithContent {
                drawContent()
                // 高速斜向全息扫光带
                val w = size.width
                val h = size.height
                val bandX = phase * w
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, fx.highlight.copy(alpha = if (item.rarityOrder >= 3) 0.62f else 0.38f), Color.Transparent),
                        start = Offset(bandX - h * 0.9f, 0f),
                        end = Offset(bandX + h * 0.9f, h),
                    ),
                )
                // 神话 / 传说微星芒闪烁点
                if (item.rarityOrder >= 3) {
                    val starAlpha = (0.45f + 0.55f * glowAlpha).coerceIn(0f, 1f)
                    drawSparkleStar(Offset(w * 0.14f, h * 0.24f), 3.2.dp.toPx(), fx.highlight.copy(alpha = starAlpha))
                    drawSparkleStar(Offset(w * 0.90f, h * 0.74f), 2.8.dp.toPx(), fx.highlight.copy(alpha = 1.2f - starAlpha * 0.6f))
                }
            }
            .border(if (item.rarityOrder >= 3) 1.35.dp else 1.dp, borderBrush, DesignShape.Pill)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AchievementGlyphIcon(item.id, fx.textOnBadge, if (compact) 13.dp else 15.dp)
        Text(
            text = item.name,
            color = fx.textOnBadge,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 炫彩大型成就徽章图腾（「星辉纹章」双端统一矢量体系 + 分级全息流光特效）：
 * - 神话：双侧金色月桂枝与星珠 + 顶冠星芒 + 十芒内星轮 + 12道旋转光芒 + 12颗轨道星屑 + 实时全息扫光
 * - 传说：底部燕尾荣誉飘带 + 八芒星耀勋章 + 8道旋转光芒 + 9颗闪烁星芒 + 璀璨斜向扫光
 * - 史诗：双层紫晶骑士盾 + 6颗紫晶星屑 + 幻彩斜向全息扫光
 * - 稀有：双层切面星海六角晶钻 + 4颗微星芒 + 冰晶折射扫光
 * - 普通：双环拉丝钛银圆章 + 柔和金属斜向反光
 */
@Composable
fun AchievementShowcaseCrest(
    rarity: String,
    unlocked: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    achievementId: String = "",
    expired: Boolean = false,
) {
    val fx = remember(rarity) { rarityFxOf(rarity) }
    val dark = LocalAppearance.current.dark
    val reducedMotion = LocalAppearance.current.reduceMotion
    val activeFx = unlocked && !expired
    val cornerTag = remember(achievementId) { if (achievementId.isNotBlank()) achievementCornerTag(achievementId) else null }

    val infinite = rememberInfiniteTransition(label = "徽章大舞台动效")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "光芒旋转",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "光晕呼吸",
    )
    val shimmer by infinite.animateFloat(
        initialValue = -1.2f,
        targetValue = 2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (rarity == "mythic" || rarity == "legend") 2400 else 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "纹章全息扫光",
    )
    val rot = if (reducedMotion || !activeFx) 0f else angle
    val breath = if (reducedMotion || !activeFx) 1f else pulse
    val sheenPhase = if (reducedMotion || !activeFx) 0.35f else shimmer

    val crestAlpha = if (expired && unlocked) 0.62f else 1f
    val glyphTint = when {
        !unlocked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
        rarity == "legend" -> Color(0xFFFFFBEB)
        else -> fx.textOnBadge
    }

    Box(
        modifier
            .size(size)
            .graphicsLayer { alpha = crestAlpha },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = minOf(this.size.width, this.size.height) * 0.45f

            if (!unlocked) {
                val lockedBg = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
                val lockedStroke = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.13f)
                drawCrestDecorations(rarity, c, r, lockedStroke, lockedStroke, 1f, unlocked = false)
                drawCrestShape(rarity, c, r * 0.78f, Brush.verticalGradient(listOf(lockedBg, lockedBg)), lockedStroke, 1.2.dp.toPx(), sheenPhase = -99f, sheenColor = Color.Transparent)
                return@Canvas
            }

            // 1. 外圈呼吸能量光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(fx.glow.copy(alpha = if (activeFx) 0.50f else 0.20f), fx.primary.copy(alpha = if (activeFx) 0.20f else 0.06f), Color.Transparent),
                    center = c,
                    radius = r * 1.18f * breath,
                ),
                radius = r * 1.18f * breath,
                center = c,
            )

            // 2. 神话 / 传说 旋转光芒射线
            if (fx.hasRays && activeFx) {
                rotate(rot, pivot = c) {
                    val rayCount = if (rarity == "mythic") 12 else 8
                    for (i in 0 until rayCount) {
                        val a = (2.0 * PI * i / rayCount)
                        val start = Offset(c.x + (r * 0.46f * cos(a)).toFloat(), c.y + (r * 0.46f * sin(a)).toFloat())
                        val end = Offset(c.x + (r * 1.08f * cos(a)).toFloat(), c.y + (r * 1.08f * sin(a)).toFloat())
                        drawLine(
                            brush = Brush.linearGradient(listOf(fx.highlight.copy(alpha = 0.78f), Color.Transparent), start, end),
                            start = start,
                            end = end,
                            strokeWidth = if (i % 2 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            // 3. 环绕闪烁粒子星屑
            if (fx.sparkleCount > 0 && activeFx) {
                val radPhase = (rot * PI / 180.0)
                for (i in 0 until fx.sparkleCount) {
                    val orbitA = radPhase * (if (i % 2 == 0) 1.0 else -0.65) + 2.0 * PI * i / fx.sparkleCount
                    val orbitR = r * (0.88f + 0.14f * sin(radPhase * 2.0 + i).toFloat())
                    val pt = Offset(c.x + (orbitR * cos(orbitA)).toFloat(), c.y + (orbitR * sin(orbitA)).toFloat())
                    val twinkle = (0.42f + 0.58f * ((sin(radPhase * 3.0 + i * 1.7) + 1.0) * 0.5).toFloat())
                    drawSparkleStar(pt, (if (i % 3 == 0) 3.4f else 2.1f).dp.toPx(), fx.highlight.copy(alpha = twinkle))
                }
            }

            // 4. 稀有度专属外饰（神话月桂枝 + 传说底部飘带）
            drawCrestDecorations(rarity, c, r, fx.highlight, fx.secondary, breath, unlocked = true)

            // 5. 稀有度专属双层几何徽章本体 + 动态全息斜向扫光
            val fillBrush = Brush.linearGradient(
                colors = if (dark) fx.surfaceDark else fx.surfaceLight,
                start = Offset(c.x - r, c.y - r),
                end = Offset(c.x + r, c.y + r),
            )
            drawCrestShape(
                rarity = rarity,
                center = c,
                radius = r * 0.76f,
                fill = fillBrush,
                stroke = fx.highlight.copy(alpha = 0.90f),
                strokeWidth = 1.75.dp.toPx(),
                sheenPhase = if (activeFx) sheenPhase else -99f,
                sheenColor = fx.highlight.copy(alpha = if (rarity == "mythic" || rarity == "legend") 0.56f else 0.36f),
            )

            // 6. 徽章顶部柔和镜面弧光
            drawCircle(
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)),
                radius = r * 0.46f,
                center = Offset(c.x, c.y - r * 0.16f),
            )
        }

        // 中央定制矢量图腾（微偏移匹配传说/史诗视觉重心）
        val glyphSize = size * 0.36f
        val yOffset = if (rarity == "legend") (-size * 0.02f) else 0.dp
        if (achievementId.isNotBlank()) {
            AchievementGlyphIcon(
                achievementId = achievementId,
                tint = glyphTint,
                size = glyphSize,
                modifier = Modifier.offset(y = yOffset),
            )
        } else {
            AchievementGlyphIcon(
                achievementId = when (rarity) {
                    "mythic" -> "g1"
                    "legend" -> "rank1"
                    "epic" -> "iron"
                    "rare" -> "all80"
                    else -> "first_exam"
                },
                tint = glyphTint,
                size = glyphSize,
                modifier = Modifier.offset(y = yOffset),
            )
        }

        // 右下角阶位/学科/次数微标（仅大中型徽章展示，保证小尺寸不拥挤）
        if (cornerTag != null && size >= 50.dp) {
            val tagBg = when {
                !unlocked -> if (dark) Color(0xFF2D313B) else Color(0xFFE2E8F0)
                rarity == "mythic" -> Color(0xFF881337)
                rarity == "legend" -> Color(0xFF78350F)
                rarity == "epic" -> Color(0xFF3B0764)
                rarity == "rare" -> Color(0xFF0C4A6E)
                else -> Color(0xFF334155)
            }
            val tagFg = if (unlocked) fx.highlight else MaterialTheme.colorScheme.onSurfaceVariant
            val tagFontSize = when {
                cornerTag.length >= 3 -> 7.sp
                size < 62.dp -> 8.sp
                else -> 9.sp
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 3.dp, bottom = 3.dp)
                    .clip(DesignShape.Pill)
                    .background(tagBg, DesignShape.Pill)
                    .border(1.dp, if (unlocked) fx.highlight.copy(alpha = 0.85f) else Color.Gray.copy(alpha = 0.3f), DesignShape.Pill)
                    .padding(horizontal = if (cornerTag.length >= 2) 4.5.dp else 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = cornerTag,
                    color = tagFg,
                    fontSize = tagFontSize,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = (tagFontSize.value + 1f).sp,
                )
            }
        }
    }
}

private fun DrawScope.drawCrestDecorations(
    rarity: String,
    center: Offset,
    radius: Float,
    highlight: Color,
    secondary: Color,
    breath: Float,
    unlocked: Boolean,
) {
    when (rarity) {
        "mythic" -> {
            // 双侧月桂枝弧线 + 星珠 + 顶部四芒星冠
            val laurelColor = if (unlocked) Color(0xFFFDE047).copy(alpha = 0.86f) else highlight
            val leftArc = Path().apply {
                moveTo(center.x - radius * 0.72f, center.y + radius * 0.42f)
                cubicTo(
                    center.x - radius * 1.02f, center.y + radius * 0.10f,
                    center.x - radius * 0.98f, center.y - radius * 0.36f,
                    center.x - radius * 0.64f, center.y - radius * 0.68f,
                )
            }
            val rightArc = Path().apply {
                moveTo(center.x + radius * 0.72f, center.y + radius * 0.42f)
                cubicTo(
                    center.x + radius * 1.02f, center.y + radius * 0.10f,
                    center.x + radius * 0.98f, center.y - radius * 0.36f,
                    center.x + radius * 0.64f, center.y - radius * 0.68f,
                )
            }
            drawPath(leftArc, laurelColor, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            drawPath(rightArc, laurelColor, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
            // 月桂星珠
            val pearlR = (if (unlocked) 2.2f * breath else 1.8f).dp.toPx()
            drawCircle(highlight, pearlR, Offset(center.x - radius * 0.89f, center.y - radius * 0.08f))
            drawCircle(highlight, pearlR, Offset(center.x + radius * 0.89f, center.y - radius * 0.08f))
            drawCircle(laurelColor, pearlR * 0.85f, Offset(center.x - radius * 0.80f, center.y - radius * 0.42f))
            drawCircle(laurelColor, pearlR * 0.85f, Offset(center.x + radius * 0.80f, center.y - radius * 0.42f))
            // 顶部皇冠四芒星
            drawSparkleStar(Offset(center.x, center.y - radius * 0.92f), (if (unlocked) 5.2f * breath else 4.2f).dp.toPx(), highlight)
        }
        "legend" -> {
            // 底部对称燕尾飘带
            val ribbonColor = if (unlocked) secondary.copy(alpha = 0.88f) else highlight
            val leftRibbon = Path().apply {
                moveTo(center.x - radius * 0.36f, center.y + radius * 0.56f)
                lineTo(center.x - radius * 0.48f, center.y + radius * 0.96f)
                lineTo(center.x - radius * 0.24f, center.y + radius * 0.84f)
                lineTo(center.x - radius * 0.10f, center.y + radius * 0.96f)
                lineTo(center.x - radius * 0.06f, center.y + radius * 0.62f)
                close()
            }
            val rightRibbon = Path().apply {
                moveTo(center.x + radius * 0.36f, center.y + radius * 0.56f)
                lineTo(center.x + radius * 0.48f, center.y + radius * 0.96f)
                lineTo(center.x + radius * 0.24f, center.y + radius * 0.84f)
                lineTo(center.x + radius * 0.10f, center.y + radius * 0.96f)
                lineTo(center.x + radius * 0.06f, center.y + radius * 0.62f)
                close()
            }
            drawPath(leftRibbon, ribbonColor)
            drawPath(rightRibbon, ribbonColor)
        }
    }
}

private fun DrawScope.drawCrestShape(
    rarity: String,
    center: Offset,
    radius: Float,
    fill: Brush,
    stroke: Color,
    strokeWidth: Float,
    sheenPhase: Float,
    sheenColor: Color,
) {
    val path = Path()
    val innerPath = Path()
    when (rarity) {
        "mythic" -> {
            // 10 芒桂冠神徽 + 内晶环
            val pts = 20
            for (i in 0 until pts) {
                val r = if (i % 2 == 0) radius * 1.06f else radius * 0.84f
                val a = -PI / 2.0 + 2.0 * PI * i / pts
                val x = center.x + (r * cos(a)).toFloat()
                val y = center.y + (r * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        "legend" -> {
            // 8 芒星耀勋章
            val pts = 16
            for (i in 0 until pts) {
                val r = if (i % 2 == 0) radius * 1.05f else radius * 0.78f
                val a = -PI / 2.0 + 2.0 * PI * i / pts
                val x = center.x + (r * cos(a)).toFloat()
                val y = center.y + (r * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        "epic" -> {
            // 骑士盾形 + 内折射盾框
            path.apply {
                moveTo(center.x, center.y - radius)
                lineTo(center.x + radius * 0.86f, center.y - radius * 0.56f)
                lineTo(center.x + radius * 0.76f, center.y + radius * 0.34f)
                lineTo(center.x, center.y + radius)
                lineTo(center.x - radius * 0.76f, center.y + radius * 0.34f)
                lineTo(center.x - radius * 0.86f, center.y - radius * 0.56f)
                close()
            }
            val ir = radius * 0.82f
            innerPath.apply {
                moveTo(center.x, center.y - ir)
                lineTo(center.x + ir * 0.86f, center.y - ir * 0.56f)
                lineTo(center.x + ir * 0.76f, center.y + ir * 0.34f)
                lineTo(center.x, center.y + ir)
                lineTo(center.x - ir * 0.76f, center.y + ir * 0.34f)
                lineTo(center.x - ir * 0.86f, center.y - ir * 0.56f)
                close()
            }
        }
        "rare" -> {
            // 星海六角晶钻 + 内切棱框
            for (i in 0 until 6) {
                val a = -PI / 2.0 + 2.0 * PI * i / 6
                val x = center.x + (radius * cos(a)).toFloat()
                val y = center.y + (radius * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                val ix = center.x + (radius * 0.82f * cos(a)).toFloat()
                val iy = center.y + (radius * 0.82f * sin(a)).toFloat()
                if (i == 0) innerPath.moveTo(ix, iy) else innerPath.lineTo(ix, iy)
            }
            path.close()
            innerPath.close()
        }
        else -> {
            path.addOval(androidx.compose.ui.geometry.Rect(center.x - radius * 0.92f, center.y - radius * 0.92f, center.x + radius * 0.92f, center.y + radius * 0.92f))
        }
    }

    drawPath(path, fill)

    // 斜向全息流光扫过（裁切在纹章轮廓内）
    if (sheenPhase > -10f && sheenColor.alpha > 0f) {
        clipPath(path) {
            val sweepX = center.x + (sheenPhase - 0.5f) * radius * 2.4f
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, sheenColor, Color.Transparent),
                    start = Offset(sweepX - radius * 0.55f, center.y - radius),
                    end = Offset(sweepX + radius * 0.55f, center.y + radius),
                ),
                topLeft = Offset(center.x - radius * 1.2f, center.y - radius * 1.2f),
                size = Size(radius * 2.4f, radius * 2.4f),
            )
        }
    }

    // 精致内圈/内盾折射细线
    when (rarity) {
        "mythic", "legend" -> drawCircle(Color.White.copy(alpha = 0.42f), radius * 0.70f, center, style = Stroke(1.1.dp.toPx()))
        "epic", "rare" -> drawPath(innerPath, Color.White.copy(alpha = 0.36f), style = Stroke(1.1.dp.toPx()))
        else -> drawCircle(Color.White.copy(alpha = 0.32f), radius * 0.76f, center, style = Stroke(1.0.dp.toPx()))
    }

    drawPath(path, stroke, style = Stroke(strokeWidth, join = StrokeJoin.Round))
}

private fun DrawScope.drawSparkleStar(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.28f, center.y - radius * 0.28f)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + radius * 0.28f, center.y + radius * 0.28f)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.28f, center.y + radius * 0.28f)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - radius * 0.28f, center.y - radius * 0.28f)
        close()
    }
    drawPath(path, color)
}

/** 入口展示卡（用于「我的」页）：展示段位、成就积分、当前佩戴徽章与一键进入成就殿堂。 */
@Composable
fun AchievementEntryCard(
    archive: AchievementArchive?,
    classOverview: ClassAchievementOverview?,
    equipped: AchievementItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fx = remember(equipped?.rarity) { rarityFxOf(equipped?.rarity ?: "legend") }
    val dark = LocalAppearance.current.dark
    val (lvStart, lvEnd) = levelColorsOf(archive?.level?.key ?: "gold")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (dark) 10.dp else 7.dp,
                shape = DesignShape.Card,
                ambientColor = fx.glow.copy(alpha = if (dark) 0.34f else 0.18f),
                spotColor = fx.glow.copy(alpha = if (dark) 0.42f else 0.22f),
            )
            .clip(DesignShape.Card)
            .background(
                Brush.linearGradient(
                    if (dark) listOf(Color(0xFF23242C), fx.primary.copy(alpha = 0.20f))
                    else listOf(Color.White, fx.secondary.copy(alpha = 0.14f)),
                ),
                DesignShape.Card,
            )
            .border(1.dp, Brush.linearGradient(listOf(fx.highlight.copy(alpha = 0.72f), fx.primary.copy(alpha = 0.32f))), DesignShape.Card)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (equipped != null) {
                AchievementShowcaseCrest(equipped.rarity, unlocked = true, size = 56.dp, achievementId = equipped.id, expired = equipped.status == "expired")
            } else {
                AchievementShowcaseCrest("legend", unlocked = true, size = 56.dp, achievementId = "rank1")
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("成就殿堂", style = MaterialTheme.typography.titleMedium)
                    if (archive != null) {
                        Text(
                            text = archive.level.label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .background(Brush.horizontalGradient(listOf(lvStart, lvEnd)), DesignShape.Pill)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = when {
                        archive != null -> "已解锁 ${archive.unlocked}/${archive.total} 枚 · ${archive.points} 成就分 · 点击切换佩戴"
                        classOverview != null -> "全班共 ${classOverview.total} 枚勋章 · 点击查看班级成就榜"
                        else -> "查看全部成就勋章与佩戴特效"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = fx.primary)
        }
        if (equipped != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("当前佩戴", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EquippedAchievementBadge(equipped, compact = true)
                Spacer(Modifier.weight(1f))
                Text("+${equipped.points} 分", style = TabularStyle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fx.primary)
            }
        }
    }
}

/**
 * 全屏炫彩「成就殿堂」浮层：
 * - 学生模式：顶部大舞台佩戴预览 + 段位进度条 + 8 维度筛选 + 多列动态流光勋章墙（点击任意已解锁勋章即刻佩戴）
 * - 教师模式：班级成就榜（点击学生展开该生完整勋章墙）+ 全班勋章解锁率图鉴
 */
@Composable
fun AchievementHallOverlay(
    model: GradeViewModel,
    backdrop: Backdrop,
    initialStudentId: Int? = null,
    onDismiss: () -> Unit,
) {
    val state = model.state
    val dark = LocalAppearance.current.dark
    val teacher = state.user?.isTeacher == true
    var inspectingStudentId by remember(initialStudentId) { mutableStateOf(initialStudentId) }
    var teacherTab by remember { mutableIntStateOf(0) } // 0=班级成就榜 1=全班勋章图鉴
    var selectedCategory by remember { mutableStateOf("all") }

    LaunchedEffect(inspectingStudentId) {
        inspectingStudentId?.let { model.loadStudentAchievements(it) }
    }

    val activeArchive = if (inspectingStudentId != null) {
        state.studentArchives[inspectingStudentId]
    } else if (!teacher) {
        state.myAchievements
    } else null

    val canEquip = !teacher && inspectingStudentId == null
    val equipped = if (canEquip) state.equippedAchievement else activeArchive?.highestValueUnlocked()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (dark) 0.56f else 0.30f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 980.dp)
                .fillMaxSize()
                .clearLiquidGlass(
                    backdrop = backdrop,
                    shape = DesignShape.Panel,
                    cornerRadius = 28.dp,
                    blurRadius = 4.5.dp,
                    rimWidth = 18.dp,
                    tintAlphaLight = 0.72f,
                    tintAlphaDark = 0.74f,
                    elevation = 22.dp,
                )
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 顶部标题栏
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (teacher && inspectingStudentId != null) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f))
                            .clickable { inspectingStudentId = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回班级榜", Modifier.size(18.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = when {
                            inspectingStudentId != null -> "${activeArchive?.name ?: "学生"}的成就殿堂"
                            teacher -> "班级成就殿堂"
                            else -> "我的成就殿堂"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (canEquip) "点击任意已解锁勋章即可佩戴在名字后方，默认佩戴价值最高勋章" else "同步服务端实时成就档案",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f))
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = "关闭成就殿堂" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, null, Modifier.size(18.dp))
                }
            }

            if (activeArchive != null) {
                StudentAchievementHallBody(
                    archive = activeArchive,
                    equipped = equipped,
                    canEquip = canEquip,
                    hasManualChoice = state.equippedAchievementId != null,
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    onEquip = model::equipAchievement,
                    modifier = Modifier.weight(1f),
                )
            } else if (teacher && inspectingStudentId != null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, color = NumberAccent)
                }
            } else if (teacher && state.classAchievements != null) {
                TeacherAchievementHallBody(
                    overview = state.classAchievements,
                    tab = teacherTab,
                    onTabChange = { teacherTab = it },
                    onInspectStudent = { inspectingStudentId = it },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("暂无成就数据，请刷新或登录后查看", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StudentAchievementHallBody(
    archive: AchievementArchive,
    equipped: AchievementItem?,
    canEquip: Boolean,
    hasManualChoice: Boolean,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    onEquip: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAppearance.current.dark
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalAppearance.current.reduceMotion
    val fx = remember(equipped?.rarity) { rarityFxOf(equipped?.rarity ?: "legend") }
    val (lvStart, lvEnd) = levelColorsOf(archive.level.key)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 炫彩佩戴主舞台
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, DesignShape.Card, ambientColor = fx.glow.copy(alpha = 0.36f), spotColor = fx.glow.copy(alpha = 0.44f))
                .clip(DesignShape.Card)
                .background(
                    Brush.linearGradient(
                        if (dark) listOf(Color(0xFF1D1E26), fx.primary.copy(alpha = 0.26f), Color(0xFF1A1B22))
                        else listOf(Color.White, fx.secondary.copy(alpha = 0.16f), Color(0xFFFDFDFF)),
                    ),
                    DesignShape.Card,
                )
                .border(1.2.dp, Brush.linearGradient(fx.borderSweep), DesignShape.Card)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AchievementShowcaseCrest(
                rarity = equipped?.rarity ?: "common",
                unlocked = equipped != null,
                size = 86.dp,
                achievementId = equipped?.id.orEmpty(),
                expired = equipped?.status == "expired",
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = archive.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (equipped != null) {
                        EquippedAchievementBadge(equipped, compact = false)
                    }
                }
                if (equipped != null) {
                    Text(
                        text = "${equipped.rarityLabel} · +${equipped.points} 分 · ${equipped.desc}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                // 段位与积分进度条
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = archive.level.label,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(DesignShape.Pill)
                            .background(Brush.horizontalGradient(listOf(lvStart, lvEnd)), DesignShape.Pill)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Text(
                        text = "${archive.points} 分 · 已解锁 ${archive.unlocked}/${archive.total}",
                        style = TabularStyle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NumberAccent,
                    )
                    Spacer(Modifier.weight(1f))
                    if (canEquip && hasManualChoice) {
                        Text(
                            text = "恢复默认最高",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fx.primary,
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .background(fx.primary.copy(alpha = 0.12f), DesignShape.Pill)
                                .clickable { onEquip(null) }
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(DesignShape.Pill)
                        .background(if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((archive.level.pct / 100f).coerceIn(0.05f, 1f))
                            .fillMaxHeight()
                            .clip(DesignShape.Pill)
                            .background(Brush.horizontalGradient(listOf(lvStart, lvEnd))),
                    )
                }
            }
        }

        // 分类筛选横条
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ACHIEVEMENT_CATEGORIES.forEach { (key, label) ->
                GlassFilterPill(label, selected = selectedCategory == key, onClick = { onSelectCategory(key) })
            }
        }

        // 勋章多列网格
        val filtered = remember(archive.items, selectedCategory) {
            archive.items.filter { item ->
                when (selectedCategory) {
                    "all" -> true
                    "unlocked" -> item.unlocked
                    else -> item.cat == selectedCategory
                }
            }.sortedWith(
                compareByDescending<AchievementItem> { it.unlocked }
                    .thenByDescending { it.isActive }
                    .thenByDescending { it.points }
                    .thenByDescending { it.progress },
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 158.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(filtered, key = { it.id }) { item ->
                AchievementWallCard(
                    item = item,
                    isEquipped = equipped?.id == item.id,
                    canEquip = canEquip && item.unlocked,
                    onEquipClick = {
                        if (!reducedMotion) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onEquip(item.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun AchievementWallCard(
    item: AchievementItem,
    isEquipped: Boolean,
    canEquip: Boolean,
    onEquipClick: () -> Unit,
) {
    val fx = remember(item.rarity) { rarityFxOf(item.rarity) }
    val dark = LocalAppearance.current.dark
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalAppearance.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && canEquip && !reduced) 0.96f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = 700f),
        label = "勋章卡点击缩放",
    )

    val cardBg = when {
        !item.unlocked && dark -> Brush.verticalGradient(listOf(Color(0xFF1F2026), Color(0xFF1B1C21)))
        !item.unlocked -> Brush.verticalGradient(listOf(Color(0xFFF6F6F9), Color(0xFFF0F1F5)))
        dark -> Brush.linearGradient(listOf(Color(0xFF252630), fx.primary.copy(alpha = if (isEquipped) 0.30f else 0.16f)))
        else -> Brush.linearGradient(listOf(Color.White, fx.secondary.copy(alpha = if (isEquipped) 0.20f else 0.10f)))
    }
    val borderBrush = when {
        isEquipped -> Brush.linearGradient(fx.borderSweep)
        item.unlocked -> Brush.linearGradient(listOf(fx.highlight.copy(alpha = 0.72f), fx.primary.copy(alpha = 0.34f)))
        else -> Brush.linearGradient(listOf(Color.Gray.copy(alpha = 0.16f), Color.Gray.copy(alpha = 0.08f)))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (item.unlocked) Modifier.shadow(
                    elevation = if (isEquipped) 10.dp else 4.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = fx.glow.copy(alpha = if (isEquipped) 0.45f else 0.18f),
                    spotColor = fx.glow.copy(alpha = if (isEquipped) 0.55f else 0.24f),
                ) else Modifier
            )
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg, RoundedCornerShape(20.dp))
            .border(if (isEquipped) 1.6.dp else 0.9.dp, borderBrush, RoundedCornerShape(20.dp))
            .then(if (canEquip) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onEquipClick) else Modifier)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.rarityLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (item.unlocked) fx.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "+${item.points}",
                style = TabularStyle,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (item.unlocked) fx.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AchievementShowcaseCrest(
            rarity = item.rarity,
            unlocked = item.unlocked,
            size = 70.dp,
            achievementId = item.id,
            expired = item.status == "expired",
        )

        Text(
            text = item.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (item.unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.desc,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (item.unlocked) {
            val tagText = when {
                isEquipped -> "佩戴中"
                canEquip -> "点击佩戴"
                item.status == "expired" -> "曾达成"
                item.hold > 0 -> "连持 ${item.hold} 场"
                else -> "已解锁"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DesignShape.Pill)
                    .background(
                        if (isEquipped) Brush.horizontalGradient(if (dark) fx.surfaceDark else fx.surfaceLight)
                        else Brush.horizontalGradient(listOf(fx.primary.copy(alpha = 0.14f), fx.secondary.copy(alpha = 0.14f))),
                        DesignShape.Pill,
                    )
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tagText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isEquipped) fx.textOnBadge else fx.primary,
                )
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ProgressBar(item.progress.toDouble(), fx.primary.copy(alpha = 0.65f))
                Text(
                    text = "进度 ${item.progress}%",
                    style = TabularStyle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun TeacherAchievementHallBody(
    overview: ClassAchievementOverview,
    tab: Int,
    onTabChange: (Int) -> Unit,
    onInspectStudent: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassFilterPill("班级成就榜 (${overview.students.size})", selected = tab == 0, onClick = { onTabChange(0) })
            GlassFilterPill("全班勋章图鉴 (${overview.tally.size})", selected = tab == 1, onClick = { onTabChange(1) })
        }

        if (tab == 0) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(overview.students, key = { _, s -> s.studentId }) { idx, s ->
                    val (lvStart, lvEnd) = levelColorsOf(s.level.key)
                    InteractiveGlassCard(onClick = { onInspectStudent(s.studentId) }, contentPadding = PaddingValues(14.dp)) {
                        Text(
                            text = "#${idx + 1}",
                            style = TabularStyle,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx < 3) lvStart else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(30.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(s.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = s.level.label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(DesignShape.Pill)
                                        .background(Brush.horizontalGradient(listOf(lvStart, lvEnd)), DesignShape.Pill)
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            Text("已解锁 ${s.unlocked}/${s.total} 枚 · 生效 ${s.active} 枚", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${s.points}", style = TabularStyle, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = NumberAccent)
                            Text("成就分", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 180.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(overview.tally.sortedByDescending { rarityOrderOf(it.rarity) * 1000 + it.rate }, key = { it.id }) { t ->
                    val fx = rarityFxOf(t.rarity)
                    PaperCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AchievementShowcaseCrest(t.rarity, unlocked = t.unlocked > 0, size = 48.dp, achievementId = t.id)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(t.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${rarityLabelOf(t.rarity)} · ${t.unlocked}/${t.total} 人", fontSize = 11.sp, color = fx.primary)
                            }
                        }
                        Text(t.desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        ProgressBar(t.rate.toDouble(), fx.primary)
                    }
                }
            }
        }
    }
}
