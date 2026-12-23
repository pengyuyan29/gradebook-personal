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
 * 佩戴在名字后方的精致「闪光小徽章」（纯图标纹章，不显示汉字）：
 * - 按稀有度雕刻微型几何纹章（神话十芒星 / 传说八芒星 / 史诗紫晶盾 / 稀有冰晶六角 / 普通钛银章）
 * - 实时斜向全息扫光 + 外环柔和呼吸光晕 + 边角微星芒闪烁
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
    val badgeSize = if (compact) 25.dp else 30.dp
    val glyphSize = if (compact) 11.5.dp else 13.5.dp

    val infinite = rememberInfiniteTransition(label = "闪光小徽章")
    val shimmer by infinite.animateFloat(
        initialValue = -0.9f,
        targetValue = 1.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (item.rarityOrder >= 3) 2000 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "微徽章全息扫光",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "微徽章星芒呼吸",
    )
    val phase = if (reducedMotion) 0.35f else shimmer
    val glowAlpha = if (reducedMotion) 0.85f else pulse
    val glyphTint = if (item.rarity == "legend") Color(0xFFFFFBEB) else fx.textOnBadge

    Box(
        modifier = modifier
            .size(badgeSize)
            .semantics { contentDescription = "佩戴徽章：${item.name}" }
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ) else Modifier
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = minOf(size.width, size.height) * 0.48f

            // 1. 呼吸微光晕
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        fx.glow.copy(alpha = (if (item.rarityOrder >= 3) 0.52f else 0.34f) * glowAlpha),
                        Color.Transparent,
                    ),
                    center = c,
                    radius = r * 1.18f,
                ),
                radius = r * 1.18f,
                center = c,
            )

            // 2. 微型稀有度几何纹章 + 斜向全息扫光
            val fillBrush = Brush.linearGradient(
                colors = if (dark) fx.surfaceDark else fx.surfaceLight,
                start = Offset(c.x - r, c.y - r),
                end = Offset(c.x + r, c.y + r),
            )
            drawCrestShape(
                rarity = item.rarity,
                center = c,
                radius = r * 0.84f,
                fill = fillBrush,
                stroke = fx.highlight.copy(alpha = 0.94f),
                strokeWidth = 1.15.dp.toPx(),
                sheenPhase = phase,
                sheenColor = fx.highlight.copy(alpha = if (item.rarityOrder >= 3) 0.72f else 0.48f),
            )

            // 3. 顶部镜面高光点
            drawCircle(
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent)),
                radius = r * 0.44f,
                center = Offset(c.x, c.y - r * 0.20f),
            )

            // 4. 边角闪光微星芒（高稀有度双星芒交替闪烁，普通/稀有单星芒轻闪）
            val starA = (0.35f + 0.65f * glowAlpha).coerceIn(0f, 1f)
            drawSparkleStar(
                center = Offset(size.width * 0.84f, size.height * 0.18f),
                radius = (if (compact) 3.1f else 3.7f).dp.toPx(),
                color = fx.highlight.copy(alpha = starA),
            )
            if (item.rarityOrder >= 2) {
                val starB = (1.15f - 0.65f * glowAlpha).coerceIn(0.2f, 1f)
                drawSparkleStar(
                    center = Offset(size.width * 0.15f, size.height * 0.82f),
                    radius = (if (compact) 2.2f else 2.7f).dp.toPx(),
                    color = fx.highlight.copy(alpha = starB),
                )
            }
        }
        AchievementGlyphIcon(
            achievementId = item.id,
            tint = glyphTint,
            size = glyphSize,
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
            val r = minOf(this.size.width, this.size.height) * 0.49f

            if (!unlocked) {
                val lockedBg = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
                val lockedStroke = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.13f)
                drawCrestDecorations(rarity, c, r, lockedStroke, lockedStroke, 1f, unlocked = false)
                drawCrestShape(rarity, c, r * 0.84f, Brush.verticalGradient(listOf(lockedBg, lockedBg)), lockedStroke, 1.2.dp.toPx(), sheenPhase = -99f, sheenColor = Color.Transparent)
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
                radius = r * 0.84f,
                fill = fillBrush,
                stroke = fx.highlight.copy(alpha = 0.90f),
                strokeWidth = 1.75.dp.toPx(),
                sheenPhase = if (activeFx) sheenPhase else -99f,
                sheenColor = fx.highlight.copy(alpha = if (rarity == "mythic" || rarity == "legend") 0.56f else 0.36f),
            )

            // 6. 徽章顶部柔和镜面弧光
            drawCircle(
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)),
                radius = r * 0.50f,
                center = Offset(c.x, c.y - r * 0.16f),
            )
        }

        // 中央定制矢量图腾（随纹章放大，饱满精致）
        val glyphSize = size * 0.41f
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("当前佩戴", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EquippedAchievementBadge(equipped, compact = true)
                Text(
                    text = equipped.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                        text = if (canEquip) "点击任意正方形勋章查看详情并佩戴，名字旁展示闪光微徽章" else "本地离线成就档案",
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
    var inspectingItem by remember { mutableStateOf<AchievementItem?>(null) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 紧凑炫彩佩戴主舞台（预览「名字 + 闪光小徽章」与段位进度）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, DesignShape.Card, ambientColor = fx.glow.copy(alpha = 0.30f), spotColor = fx.glow.copy(alpha = 0.38f))
                .clip(DesignShape.Card)
                .background(
                    Brush.linearGradient(
                        if (dark) listOf(Color(0xFF1D1E26), fx.primary.copy(alpha = 0.24f), Color(0xFF1A1B22))
                        else listOf(Color.White, fx.secondary.copy(alpha = 0.14f), Color(0xFFFDFDFF)),
                    ),
                    DesignShape.Card,
                )
                .border(1.1.dp, Brush.linearGradient(fx.borderSweep), DesignShape.Card)
                .padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AchievementShowcaseCrest(
                rarity = equipped?.rarity ?: "common",
                unlocked = equipped != null,
                size = 64.dp,
                achievementId = equipped?.id.orEmpty(),
                expired = equipped?.status == "expired",
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = archive.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (equipped != null) {
                        EquippedAchievementBadge(equipped, compact = false)
                    }
                    Spacer(Modifier.weight(1f))
                    if (canEquip && hasManualChoice) {
                        Text(
                            text = "默认最高",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = fx.primary,
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .background(fx.primary.copy(alpha = 0.12f), DesignShape.Pill)
                                .clickable { onEquip(null) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (equipped != null) {
                    Text(
                        text = "${equipped.name} · ${equipped.rarityLabel} +${equipped.points} 分",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = archive.level.label,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(DesignShape.Pill)
                            .background(Brush.horizontalGradient(listOf(lvStart, lvEnd)), DesignShape.Pill)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                    Text(
                        text = "${archive.points} 分 · ${archive.unlocked}/${archive.total}",
                        style = TabularStyle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NumberAccent,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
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

        // 精致正方形多列勋章方阵（手机端 3 列，平板 5~6 列）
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
            columns = GridCells.Adaptive(minSize = 96.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            items(filtered, key = { it.id }) { item ->
                AchievementWallCard(
                    item = item,
                    isEquipped = equipped?.id == item.id,
                    onInspectClick = {
                        if (!reducedMotion) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        inspectingItem = item
                    },
                )
            }
        }
    }

    inspectingItem?.let { target ->
        AchievementDetailDialog(
            item = target,
            isEquipped = equipped?.id == target.id,
            canEquip = canEquip && target.unlocked,
            onEquip = {
                if (!reducedMotion) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onEquip(target.id)
                inspectingItem = null
            },
            onDismiss = { inspectingItem = null },
        )
    }
}

/** 精致正方形勋章方格：高密度展示纹章本体与核心状态，点击弹出大勋章详情卡。 */
@Composable
private fun AchievementWallCard(
    item: AchievementItem,
    isEquipped: Boolean,
    onInspectClick: () -> Unit,
) {
    val fx = remember(item.rarity) { rarityFxOf(item.rarity) }
    val dark = LocalAppearance.current.dark
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalAppearance.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.94f else 1f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.78f, stiffness = 750f),
        label = "正方形勋章缩放",
    )

    val tileShape = RoundedCornerShape(18.dp)
    val cardBg = when {
        !item.unlocked && dark -> Brush.verticalGradient(listOf(Color(0xFF1F2026), Color(0xFF191A20)))
        !item.unlocked -> Brush.verticalGradient(listOf(Color(0xFFF7F7FA), Color(0xFFEEEEF3)))
        dark -> Brush.radialGradient(
            colors = listOf(
                fx.primary.copy(alpha = if (isEquipped) 0.34f else 0.18f),
                Color(0xFF22232C),
            ),
        )
        else -> Brush.radialGradient(
            colors = listOf(
                fx.secondary.copy(alpha = if (isEquipped) 0.24f else 0.12f),
                Color.White,
            ),
        )
    }
    val borderBrush = when {
        isEquipped -> Brush.linearGradient(fx.borderSweep)
        item.unlocked -> Brush.linearGradient(listOf(fx.highlight.copy(alpha = 0.78f), fx.primary.copy(alpha = 0.36f)))
        else -> Brush.linearGradient(listOf(Color.Gray.copy(alpha = if (dark) 0.20f else 0.14f), Color.Gray.copy(alpha = 0.06f)))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (item.unlocked) Modifier.shadow(
                    elevation = if (isEquipped) 9.dp else 3.dp,
                    shape = tileShape,
                    ambientColor = fx.glow.copy(alpha = if (isEquipped) 0.48f else 0.18f),
                    spotColor = fx.glow.copy(alpha = if (isEquipped) 0.56f else 0.22f),
                ) else Modifier
            )
            .clip(tileShape)
            .background(cardBg, tileShape)
            .border(if (isEquipped) 1.5.dp else 0.85.dp, borderBrush, tileShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onInspectClick)
            .semantics { contentDescription = "${item.name}，${item.rarityLabel}，${if (item.unlocked) "已解锁" else "未解锁"}" }
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        // 左上角：稀有度微晶点 / 未解锁小锁
        if (item.unlocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(fx.primary),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                modifier = Modifier.align(Alignment.TopStart).padding(1.dp).size(11.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            )
        }

        // 右上角：佩戴中勾标 / 限时连持倍数 / 进度百分比
        when {
            isEquipped -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(if (dark) fx.surfaceDark else fx.surfaceLight), CircleShape)
                        .border(0.8.dp, fx.highlight.copy(alpha = 0.9f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(10.dp), tint = fx.textOnBadge)
                }
            }
            item.unlocked && item.hold >= 2 -> {
                Text(
                    text = "×${item.hold}",
                    style = TabularStyle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = fx.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(DesignShape.Pill)
                        .background(fx.primary.copy(alpha = 0.14f), DesignShape.Pill)
                        .padding(horizontal = 4.dp, vertical = 0.5.dp),
                )
            }
            !item.unlocked && item.progress > 0 -> {
                Text(
                    text = "${item.progress}%",
                    style = TabularStyle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }

        // 中央大尺寸勋章本体（自适应撑满正方形方格 ~76%）+ 底部紧贴单行标题
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val crestSize = (maxWidth * 0.76f).coerceIn(66.dp, 94.dp)
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AchievementShowcaseCrest(
                    rarity = item.rarity,
                    unlocked = item.unlocked,
                    size = crestSize,
                    achievementId = item.id,
                    expired = item.status == "expired",
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.name,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = if (item.unlocked) FontWeight.Bold else FontWeight.Medium,
                    color = if (item.unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // 底部未解锁微进度条（仅 2dp 细线，保持正方形干净精致）
        if (!item.unlocked && item.progress > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.76f)
                    .height(2.dp)
                    .clip(DesignShape.Pill)
                    .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((item.progress / 100f).coerceIn(0.06f, 1f))
                        .fillMaxHeight()
                        .clip(DesignShape.Pill)
                        .background(fx.primary.copy(alpha = 0.65f)),
                )
            }
        }
    }
}

@Composable
private fun AchievementDetailDialog(
    item: AchievementItem,
    isEquipped: Boolean,
    canEquip: Boolean,
    onEquip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val fx = remember(item.rarity) { rarityFxOf(item.rarity) }
    val dark = LocalAppearance.current.dark
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (dark) Color(0xFF20222A) else Color.White,
        shape = RoundedCornerShape(26.dp),
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AchievementShowcaseCrest(
                    rarity = item.rarity,
                    unlocked = item.unlocked,
                    size = 96.dp,
                    achievementId = item.id,
                    expired = item.status == "expired",
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (item.unlocked) EquippedAchievementBadge(item, compact = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${item.rarityLabel} · +${item.points} 分",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = fx.primary,
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .background(fx.primary.copy(alpha = 0.13f), DesignShape.Pill)
                                .padding(horizontal = 9.dp, vertical = 2.dp),
                        )
                        val modeLabel = when {
                            !item.unlocked -> "未解锁"
                            isEquipped -> "佩戴中"
                            item.status == "expired" -> "曾达成"
                            item.hold > 0 -> "连持 ${item.hold} 场"
                            item.mode == "timed" -> "限时生效"
                            else -> "永久成就"
                        }
                        Text(
                            text = modeLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .background(if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f), DesignShape.Pill)
                                .padding(horizontal = 9.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = item.desc,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (!item.unlocked) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        ProgressBar(item.progress.toDouble(), fx.primary.copy(alpha = 0.78f))
                        Text(
                            text = "当前进度 ${item.progress}%",
                            style = TabularStyle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                } else {
                    val meta = buildList {
                        item.firstAt?.takeIf(String::isNotBlank)?.let { add("首次达成：$it") }
                        if (item.mode == "timed" && item.best > 0) add("最高连持 ${item.best} 场")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(meta, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            if (canEquip && !isEquipped) {
                TextButton(onClick = onEquip) {
                    Text("佩戴闪光徽章", fontWeight = FontWeight.Bold, color = fx.primary)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(if (isEquipped) "当前已佩戴" else "知道了", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = if (canEquip && !isEquipped) {
            { TextButton(onClick = onDismiss) { Text("关闭") } }
        } else null,
    )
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
