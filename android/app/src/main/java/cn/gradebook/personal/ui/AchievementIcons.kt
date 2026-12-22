package cn.gradebook.personal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 76 枚成就「星辉纹章」定制矢量图腾体系（与 Web 端 SVG 保持 1:1 统一 24×24 坐标规范）。
 */
fun achievementGlyphKey(achievementId: String): String {
    if (achievementId.startsWith("subj_")) {
        val parts = achievementId.split('_')
        if (parts.size >= 2) return "subj_${parts[1]}"
    }
    return achievementId
}

/** 成就右下角专属阶位/学科/次数微标（短字符，不遮挡主图腾）。 */
fun achievementCornerTag(achievementId: String): String? = when {
    achievementId.startsWith("subj_") && achievementId.endsWith("_r1") -> "1"
    achievementId.startsWith("subj_") && achievementId.endsWith("_r2") -> "2"
    achievementId.startsWith("subj_") && achievementId.endsWith("_r3") -> "3"
    achievementId.startsWith("subj_") && achievementId.endsWith("_star") -> "★"
    achievementId == "rank1" -> "1"
    achievementId == "rank2" -> "2"
    achievementId == "rank3" -> "3"
    achievementId == "g50" -> "50"
    achievementId == "g10" -> "10"
    achievementId == "g1" -> "Ⅰ"
    achievementId == "perfect" -> "100"
    achievementId == "top3x5" -> "×5"
    achievementId == "rate95" -> "95"
    achievementId == "n5" -> "5"
    achievementId == "n10" -> "10"
    achievementId == "n20" -> "20"
    achievementId == "nine_all" -> "9"
    else -> null
}

@Composable
fun AchievementGlyphIcon(
    achievementId: String,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(size)) {
        drawAchievementGlyph(
            glyphKey = achievementGlyphKey(achievementId),
            tint = tint,
            topLeft = Offset.Zero,
            sizePx = minOf(this.size.width, this.size.height),
        )
    }
}

/**
 * 在指定区域绘制 24×24 坐标系的定制矢量图腾。
 */
fun DrawScope.drawAchievementGlyph(
    glyphKey: String,
    tint: Color,
    topLeft: Offset,
    sizePx: Float,
) {
    val s = sizePx / 24f
    fun pt(x: Float, y: Float) = Offset(topLeft.x + x * s, topLeft.y + y * s)
    fun st(w: Float) = Stroke(width = w * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val fillSoft = tint.copy(alpha = tint.alpha * 0.28f)
    val fillMid = tint.copy(alpha = tint.alpha * 0.45f)

    fun poly(vararg coords: Pair<Float, Float>, close: Boolean = true): Path = Path().apply {
        coords.forEachIndexed { idx, (x, y) ->
            val p = pt(x, y)
            if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        if (close) close()
    }

    fun starPath(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int = 5): Path = Path().apply {
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerR else innerR
            val a = -PI / 2.0 + PI * i / points
            val p = pt(cx + (r * cos(a)).toFloat(), cy + (r * sin(a)).toFloat())
            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }

    when (glyphKey) {
        /* ==================== A. 学业里程碑 ==================== */
        "first_exam" -> {
            drawLine(tint, pt(6f, 20f), pt(6f, 4.5f), strokeWidth = 2f * s, cap = StrokeCap.Round)
            val flag = poly(6f to 5.2f, 18.8f to 8.8f, 6f to 13.4f)
            drawPath(flag, fillSoft)
            drawPath(flag, tint, style = st(1.8f))
            drawCircle(tint, 1.4f * s, pt(6f, 4f))
            val ck = poly(11.6f to 8.9f, 12.8f to 10.1f, 14.9f to 7.9f, close = false)
            drawPath(ck, tint, style = st(1.5f))
        }
        "full_attend" -> {
            val boxes = listOf(4f to 4f, 13.5f to 4f, 4f to 13.5f, 13.5f to 13.5f)
            boxes.forEach { (bx, by) ->
                drawRoundRect(fillSoft, pt(bx, by), Size(6.5f * s, 6.5f * s), CornerRadius(1.6f * s))
                drawRoundRect(tint, pt(bx, by), Size(6.5f * s, 6.5f * s), CornerRadius(1.6f * s), style = st(1.65f))
                val ck = poly((bx + 1.8f) to (by + 3.3f), (bx + 3.0f) to (by + 4.5f), (bx + 5.0f) to (by + 2.2f), close = false)
                drawPath(ck, tint, style = st(1.45f))
            }
        }
        "rank3" -> {
            drawLine(tint, pt(4f, 19.5f), pt(20f, 19.5f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawRoundRect(fillSoft, pt(4.5f, 14f), Size(4.5f * s, 5.5f * s), CornerRadius(1f * s))
            drawRoundRect(tint, pt(4.5f, 14f), Size(4.5f * s, 5.5f * s), CornerRadius(1f * s), style = st(1.55f))
            drawRoundRect(fillMid, pt(9.75f, 10.5f), Size(4.5f * s, 9f * s), CornerRadius(1f * s))
            drawRoundRect(tint, pt(9.75f, 10.5f), Size(4.5f * s, 9f * s), CornerRadius(1f * s), style = st(1.55f))
            drawRoundRect(tint.copy(alpha = tint.alpha * 0.72f), pt(15f, 12.5f), Size(4.5f * s, 7f * s), CornerRadius(1f * s))
            drawRoundRect(tint, pt(15f, 12.5f), Size(4.5f * s, 7f * s), CornerRadius(1f * s), style = st(1.55f))
            drawPath(starPath(17.25f, 8.2f, 2.5f, 1.1f), tint)
        }
        "rank2" -> {
            val cup = Path().apply {
                val tl = pt(7.5f, 6f); val tr = pt(16.5f, 6f)
                moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(pt(16.5f, 10.5f).x, pt(16.5f, 10.5f).y)
                cubicTo(pt(16.5f, 13.2f).x, pt(16.5f, 13.2f).y, pt(14.6f, 15f).x, pt(14.6f, 15f).y, pt(12f, 15f).x, pt(12f, 15f).y)
                cubicTo(pt(9.4f, 15f).x, pt(9.4f, 15f).y, pt(7.5f, 13.2f).x, pt(7.5f, 13.2f).y, pt(7.5f, 10.5f).x, pt(7.5f, 10.5f).y)
                close()
            }
            drawPath(cup, fillSoft)
            drawPath(cup, tint, style = st(1.8f))
            val leftEar = Path().apply {
                moveTo(pt(7.5f, 7.5f).x, pt(7.5f, 7.5f).y)
                lineTo(pt(5f, 7.5f).x, pt(5f, 7.5f).y)
                quadraticTo(pt(5f, 11.4f).x, pt(5f, 11.4f).y, pt(7.5f, 11.6f).x, pt(7.5f, 11.6f).y)
            }
            val rightEar = Path().apply {
                moveTo(pt(16.5f, 7.5f).x, pt(16.5f, 7.5f).y)
                lineTo(pt(19f, 7.5f).x, pt(19f, 7.5f).y)
                quadraticTo(pt(19f, 11.4f).x, pt(19f, 11.4f).y, pt(16.5f, 11.6f).x, pt(16.5f, 11.6f).y)
            }
            drawPath(leftEar, tint, style = st(1.65f))
            drawPath(rightEar, tint, style = st(1.65f))
            drawLine(tint, pt(12f, 15f), pt(12f, 18.6f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(8.6f, 18.8f), pt(15.4f, 18.8f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            drawCircle(tint, 1.6f * s, pt(12f, 9.8f))
        }
        "rank1" -> {
            val crown = poly(3.8f to 16.5f, 5.2f to 7.8f, 9.6f to 11.4f, 12f to 5.2f, 14.4f to 11.4f, 18.8f to 7.8f, 20.2f to 16.5f)
            drawPath(crown, fillSoft)
            drawPath(crown, tint, style = st(1.85f))
            drawLine(tint, pt(4.8f, 19.2f), pt(19.2f, 19.2f), strokeWidth = 2.1f * s, cap = StrokeCap.Round)
            drawCircle(tint, 1.35f * s, pt(12f, 4.2f))
            drawCircle(tint, 1.45f * s, pt(12f, 13.5f))
        }
        "g300" -> {
            drawCircle(fillSoft, 7.5f * s, pt(12f, 12f))
            drawCircle(tint, 7.5f * s, pt(12f, 12f), style = st(1.75f))
            drawPath(starPath(12f, 12f, 4.9f, 2.2f), tint)
        }
        "g100" -> {
            drawCircle(fillSoft, 8.1f * s, pt(12f, 12f))
            drawCircle(tint, 8.1f * s, pt(12f, 12f), style = st(1.75f))
            // "100"
            drawLine(tint, pt(7.2f, 9.4f), pt(7.2f, 14.6f), strokeWidth = 1.7f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(5.8f, 10.6f), pt(7.2f, 9.4f), strokeWidth = 1.6f * s, cap = StrokeCap.Round)
            drawRoundRect(tint, pt(9.5f, 9.4f), Size(3.3f * s, 5.2f * s), CornerRadius(1.6f * s), style = st(1.55f))
            drawRoundRect(tint, pt(14.6f, 9.4f), Size(3.3f * s, 5.2f * s), CornerRadius(1.6f * s), style = st(1.55f))
        }
        "g50" -> {
            val outer = poly(12f to 3.4f, 20.2f to 12f, 12f to 20.6f, 3.8f to 12f)
            val inner = poly(12f to 7.2f, 16.5f to 12f, 12f to 16.8f, 7.5f to 12f)
            drawPath(outer, fillSoft)
            drawPath(outer, tint, style = st(1.8f))
            drawPath(inner, tint.copy(alpha = tint.alpha * 0.65f))
            drawCircle(tint, 1.4f * s, pt(12f, 12f))
        }
        "g10" -> {
            val handle = poly(10.2f to 12.2f, 13.8f to 12.2f, 13f to 19.6f, 11f to 19.6f)
            drawPath(handle, fillSoft)
            drawPath(handle, tint, style = st(1.7f))
            drawLine(tint, pt(8.4f, 12f), pt(15.6f, 12f), strokeWidth = 2f * s, cap = StrokeCap.Round)
            val flame = Path().apply {
                moveTo(pt(12f, 3.6f).x, pt(12f, 3.6f).y)
                cubicTo(pt(15.2f, 6.4f).x, pt(15.2f, 6.4f).y, pt(15.8f, 9.2f).x, pt(15.8f, 9.2f).y, pt(14.4f, 10.8f).x, pt(14.4f, 10.8f).y)
                cubicTo(pt(13.4f, 11.9f).x, pt(13.4f, 11.9f).y, pt(10.6f, 11.9f).x, pt(10.6f, 11.9f).y, pt(9.6f, 10.8f).x, pt(9.6f, 10.8f).y)
                cubicTo(pt(8.2f, 9.2f).x, pt(8.2f, 9.2f).y, pt(8.8f, 6.4f).x, pt(8.8f, 6.4f).y, pt(12f, 3.6f).x, pt(12f, 3.6f).y)
                close()
            }
            drawPath(flame, tint)
        }
        "g1" -> {
            // 日冕至尊冠
            val rays = listOf(
                (12f to 2.6f) to (12f to 5.1f),
                (5.2f to 5.2f) to (6.9f to 6.9f),
                (18.8f to 5.2f) to (17.1f to 6.9f),
                (3.0f to 10.8f) to (5.1f to 10.8f),
                (21.0f to 10.8f) to (18.9f to 10.8f),
            )
            rays.forEach { (a, b) -> drawLine(tint, pt(a.first, a.second), pt(b.first, b.second), strokeWidth = 1.6f * s, cap = StrokeCap.Round) }
            val crown = poly(5.5f to 17.5f, 6.8f to 9.6f, 10f to 12.5f, 12f to 7.2f, 14f to 12.5f, 17.2f to 9.6f, 18.5f to 17.5f)
            drawPath(crown, fillMid)
            drawPath(crown, tint, style = st(1.85f))
            drawLine(tint, pt(6.2f, 20f), pt(17.8f, 20f), strokeWidth = 2.1f * s, cap = StrokeCap.Round)
            drawCircle(tint, 1.5f * s, pt(12f, 14.3f))
        }
        "perfect" -> {
            drawCircle(fillSoft, 8.3f * s, pt(12f, 12f))
            drawCircle(tint, 8.3f * s, pt(12f, 12f), style = st(2f))
            drawPath(starPath(12f, 12f, 6.2f, 2.7f), tint)
        }

        /* ==================== B. 九大学科专精 ==================== */
        "subj_yw" -> {
            // 语文：书卷 + 斜倚毛笔
            drawRoundRect(fillSoft, pt(5.2f, 4.5f), Size(11.8f * s, 15f * s), CornerRadius(2f * s))
            drawRoundRect(tint, pt(5.2f, 4.5f), Size(11.8f * s, 15f * s), CornerRadius(2f * s), style = st(1.7f))
            drawLine(tint, pt(8f, 8.4f), pt(13.2f, 8.4f), strokeWidth = 1.55f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(8f, 11.8f), pt(11.8f, 11.8f), strokeWidth = 1.55f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(8f, 15.2f), pt(10.6f, 15.2f), strokeWidth = 1.55f * s, cap = StrokeCap.Round)
            val brush = poly(19.8f to 6.2f, 14.2f to 15.4f, 13.0f to 18.4f, 16.0f to 17.0f, 21.0f to 7.8f)
            drawPath(brush, tint)
        }
        "subj_sx" -> {
            // 数学：经典 π 符号
            val topBar = Path().apply {
                moveTo(pt(5.2f, 7.8f).x, pt(5.2f, 7.8f).y)
                quadraticTo(pt(12f, 6.0f).x, pt(12f, 6.0f).y, pt(19f, 7.4f).x, pt(19f, 7.4f).y)
            }
            drawPath(topBar, tint, style = st(2.2f))
            drawLine(tint, pt(9.4f, 7.4f), pt(8.2f, 17.8f), strokeWidth = 2.2f * s, cap = StrokeCap.Round)
            val rightLeg = Path().apply {
                moveTo(pt(15.2f, 7.4f).x, pt(15.2f, 7.4f).y)
                lineTo(pt(15.2f, 15.4f).x, pt(15.2f, 15.4f).y)
                quadraticTo(pt(15.4f, 18.2f).x, pt(15.4f, 18.2f).y, pt(19.0f, 16.6f).x, pt(19.0f, 16.6f).y)
            }
            drawPath(rightLeg, tint, style = st(2.2f))
            drawCircle(tint.copy(alpha = tint.alpha * 0.6f), 1.25f * s, pt(12.2f, 12.6f))
        }
        "subj_yy" -> {
            // 英语：经纬地球 + 语翼角标
            val c = pt(11.4f, 12f)
            drawCircle(fillSoft, 7.2f * s, c)
            drawCircle(tint, 7.2f * s, c, style = st(1.75f))
            drawOval(tint, pt(8f, 4.8f), Size(6.8f * s, 14.4f * s), style = st(1.45f))
            drawLine(tint, pt(4.5f, 9.8f), pt(18.3f, 9.8f), strokeWidth = 1.4f * s)
            drawLine(tint, pt(4.5f, 14.2f), pt(18.3f, 14.2f), strokeWidth = 1.4f * s)
            drawPath(poly(17.2f to 5.4f, 20.6f to 3.8f, 19.4f to 7.4f), tint)
        }
        "subj_wl" -> {
            // 物理：三轨原子轨道
            val c = pt(12f, 12f)
            listOf(30f, -30f, 90f).forEachIndexed { idx, deg ->
                rotate(deg, pivot = c) {
                    drawOval(
                        color = if (idx == 2) tint.copy(alpha = tint.alpha * 0.72f) else tint,
                        topLeft = pt(3.6f, 8.6f),
                        size = Size(16.8f * s, 6.8f * s),
                        style = st(if (idx == 2) 1.4f else 1.65f),
                    )
                }
            }
            drawCircle(tint, 2.3f * s, c)
        }
        "subj_hx" -> {
            // 化学：锥形烧瓶 + 液面 + 气泡
            drawLine(tint, pt(9.4f, 4.2f), pt(14.6f, 4.2f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            val flask = poly(
                10.4f to 4.2f, 10.4f to 9.2f, 5.5f to 17.6f, 6.4f to 19.2f,
                17.6f to 19.2f, 18.5f to 17.6f, 13.6f to 9.2f, 13.6f to 4.2f,
                close = false,
            )
            drawPath(flask, tint, style = st(1.8f))
            val liquid = poly(7.7f to 14.3f, 16.3f to 14.3f, 18.1f to 17.5f, 17.3f to 18.8f, 6.7f to 18.8f, 5.9f to 17.5f)
            drawPath(liquid, fillMid)
            drawCircle(tint, 1.15f * s, pt(11f, 12.1f))
            drawCircle(tint, 0.95f * s, pt(13.6f, 10.3f))
        }
        "subj_sw" -> {
            // 生物：DNA 双螺旋
            val strand1 = Path().apply {
                moveTo(pt(7.5f, 4.2f).x, pt(7.5f, 4.2f).y)
                cubicTo(pt(7.5f, 8.2f).x, pt(7.5f, 8.2f).y, pt(16.5f, 9.2f).x, pt(16.5f, 9.2f).y, pt(16.5f, 12f).x, pt(16.5f, 12f).y)
                cubicTo(pt(16.5f, 14.8f).x, pt(16.5f, 14.8f).y, pt(7.5f, 15.8f).x, pt(7.5f, 15.8f).y, pt(7.5f, 19.8f).x, pt(7.5f, 19.8f).y)
            }
            val strand2 = Path().apply {
                moveTo(pt(16.5f, 4.2f).x, pt(16.5f, 4.2f).y)
                cubicTo(pt(16.5f, 8.2f).x, pt(16.5f, 8.2f).y, pt(7.5f, 9.2f).x, pt(7.5f, 9.2f).y, pt(7.5f, 12f).x, pt(7.5f, 12f).y)
                cubicTo(pt(7.5f, 14.8f).x, pt(7.5f, 14.8f).y, pt(16.5f, 15.8f).x, pt(16.5f, 15.8f).y, pt(16.5f, 19.8f).x, pt(16.5f, 19.8f).y)
            }
            drawPath(strand1, tint, style = st(1.95f))
            drawPath(strand2, tint, style = st(1.95f))
            listOf(6.4f to (8.8f to 15.2f), 9.2f to (9.8f to 14.2f), 14.8f to (9.8f to 14.2f), 17.6f to (8.8f to 15.2f)).forEach { (y, xs) ->
                drawLine(tint.copy(alpha = tint.alpha * 0.82f), pt(xs.first, y), pt(xs.second, y), strokeWidth = 1.4f * s, cap = StrokeCap.Round)
            }
        }
        "subj_zz" -> {
            // 政治：正义天平
            drawLine(tint, pt(12f, 4.6f), pt(12f, 19.2f), strokeWidth = 1.85f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(7.5f, 19.2f), pt(16.5f, 19.2f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(5.4f, 8f), pt(18.6f, 8f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            val lp = poly(6.8f to 8f, 4.4f to 13.4f, 9.2f to 13.4f)
            val rp = poly(17.2f to 8f, 14.8f to 13.4f, 19.6f to 13.4f)
            drawPath(lp, fillSoft); drawPath(lp, tint, style = st(1.45f))
            drawPath(rp, fillSoft); drawPath(rp, tint, style = st(1.45f))
            drawCircle(tint, 1.45f * s, pt(12f, 4.5f))
        }
        "subj_ls" -> {
            // 历史：古典沙漏
            drawLine(tint, pt(6.5f, 4.5f), pt(17.5f, 4.5f), strokeWidth = 2f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(6.5f, 19.5f), pt(17.5f, 19.5f), strokeWidth = 2f * s, cap = StrokeCap.Round)
            val glass = poly(8f to 4.8f, 16f to 4.8f, 16f to 7.6f, 12.6f to 12f, 16f to 16.4f, 16f to 19.2f, 8f to 19.2f, 8f to 16.4f, 11.4f to 12f, 8f to 7.6f)
            drawPath(glass, fillSoft)
            drawPath(glass, tint, style = st(1.65f))
            drawPath(poly(9.6f to 17.8f, 14.4f to 17.8f, 12f to 15.1f), tint)
        }
        "subj_dl" -> {
            // 地理：航海罗盘
            val c = pt(12f, 12f)
            drawCircle(fillSoft, 8f * s, c)
            drawCircle(tint, 8f * s, c, style = st(1.8f))
            drawLine(tint, pt(12f, 4f), pt(12f, 5.9f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(12f, 18.1f), pt(12f, 20f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(4f, 12f), pt(5.9f, 12f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(18.1f, 12f), pt(20f, 12f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
            val needle = poly(15.8f to 8.2f, 13.3f to 13.3f, 8.2f to 15.8f, 10.7f to 10.7f)
            drawPath(needle, tint)
            drawCircle(Color.Black.copy(alpha = 0.25f), 1.1f * s, c)
        }
        "five_strong" -> {
            val pts = (0 until 5).map { i ->
                val a = -PI / 2.0 + 2.0 * PI * i / 5.0
                (12f + (8.2f * cos(a)).toFloat()) to (12f + (8.2f * sin(a)).toFloat())
            }
            val pent = poly(*pts.toTypedArray())
            drawPath(pent, fillSoft)
            drawPath(pent, tint, style = st(1.6f))
            val star = poly(pts[0], pts[2], pts[4], pts[1], pts[3])
            drawPath(star, tint, style = st(1.35f))
            pts.forEach { (x, y) -> drawCircle(tint, 1.4f * s, pt(x, y)) }
        }

        /* ==================== C. 进步成长 ==================== */
        "up10" -> {
            drawLine(tint, pt(5f, 18.5f), pt(17.5f, 6f), strokeWidth = 2.2f * s, cap = StrokeCap.Round)
            drawPath(poly(11f to 6f, 17.5f to 6f, 17.5f to 12.5f, close = false), tint, style = st(2.2f))
            drawCircle(tint, 1.4f * s, pt(6.6f, 11.2f))
            drawCircle(tint.copy(alpha = tint.alpha * 0.72f), 1.2f * s, pt(15.6f, 16.8f))
        }
        "up30" -> {
            val bolt = poly(13.6f to 3.4f, 5.6f to 13.2f, 11.5f to 13.2f, 10.1f to 20.6f, 18.6f to 10.4f, 12.7f to 10.4f)
            drawPath(bolt, fillMid)
            drawPath(bolt, tint, style = st(1.8f))
        }
        "up2" -> {
            val steps = poly(4.5f to 18.5f, 9.2f to 18.5f, 9.2f to 14f, 14f to 14f, 14f to 9.5f, 19.2f to 9.5f, close = false)
            drawPath(steps, tint, style = st(2f))
            drawLine(tint.copy(alpha = tint.alpha * 0.75f), pt(12.2f, 12.5f), pt(19.2f, 5.8f), strokeWidth = 1.65f * s, cap = StrokeCap.Round)
            drawPath(poly(15.6f to 5.8f, 19.2f to 5.8f, 19.2f to 9.4f, close = false), tint, style = st(1.75f))
        }
        "up3" -> {
            val body = Path().apply {
                moveTo(pt(12f, 3.6f).x, pt(12f, 3.6f).y)
                quadraticTo(pt(16.2f, 7.6f).x, pt(16.2f, 7.6f).y, pt(15.2f, 14.5f).x, pt(15.2f, 14.5f).y)
                lineTo(pt(8.8f, 14.5f).x, pt(8.8f, 14.5f).y)
                quadraticTo(pt(7.8f, 7.6f).x, pt(7.8f, 7.6f).y, pt(12f, 3.6f).x, pt(12f, 3.6f).y)
                close()
            }
            drawPath(body, fillSoft)
            drawPath(body, tint, style = st(1.8f))
            drawPath(poly(8.8f to 12.4f, 5.6f to 15.2f, 8.8f to 15.5f, close = false), tint, style = st(1.6f))
            drawPath(poly(15.2f to 12.4f, 18.4f to 15.2f, 15.2f to 15.5f, close = false), tint, style = st(1.6f))
            drawCircle(tint, 1.65f * s, pt(12f, 9.6f))
            drawPath(poly(10.3f to 17.2f, 12f to 20.4f, 13.7f to 17.2f, close = false), tint, style = st(1.85f))
        }
        "beat_zhongkao" -> {
            val arch = Path().apply {
                moveTo(pt(5.5f, 19f).x, pt(5.5f, 19f).y)
                lineTo(pt(5.5f, 11f).x, pt(5.5f, 11f).y)
                cubicTo(pt(5.5f, 5.2f).x, pt(5.5f, 5.2f).y, pt(18.5f, 5.2f).x, pt(18.5f, 5.2f).y, pt(18.5f, 11f).x, pt(18.5f, 11f).y)
                lineTo(pt(18.5f, 19f).x, pt(18.5f, 19f).y)
            }
            drawPath(arch, tint, style = st(1.75f))
            val leap = Path().apply {
                moveTo(pt(3.8f, 16.4f).x, pt(3.8f, 16.4f).y)
                quadraticTo(pt(10.5f, 10.2f).x, pt(10.5f, 10.2f).y, pt(19.2f, 6.4f).x, pt(19.2f, 6.4f).y)
            }
            drawPath(leap, tint, style = st(2.05f))
            drawPath(poly(15.5f to 5.6f, 19.4f to 6.3f, 17.5f to 9.8f, close = false), tint, style = st(1.8f))
        }
        "half_up" -> {
            drawLine(tint.copy(alpha = tint.alpha * 0.72f), pt(4f, 12f), pt(20f, 12f), strokeWidth = 1.5f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(12f, 18.6f), pt(12f, 5.4f), strokeWidth = 2.1f * s, cap = StrokeCap.Round)
            drawPath(poly(7.5f to 9.8f, 12f to 5.3f, 16.5f to 9.8f, close = false), tint, style = st(2.1f))
            drawPath(poly(8.8f to 15.2f, 12f to 12f, 15.2f to 15.2f, close = false), tint.copy(alpha = tint.alpha * 0.72f), style = st(1.6f))
        }
        "comeback" -> {
            val lw = poly(12f to 16.5f, 9.2f to 11.4f, 3.5f to 9.5f, 6.4f to 14.8f, 9.6f to 16.5f)
            val rw = poly(12f to 16.5f, 14.8f to 11.4f, 20.5f to 9.5f, 17.6f to 14.8f, 14.4f to 16.5f)
            drawPath(lw, fillSoft); drawPath(lw, tint, style = st(1.65f))
            drawPath(rw, fillSoft); drawPath(rw, tint, style = st(1.65f))
            drawLine(tint, pt(12f, 19f), pt(12f, 8.2f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawPath(poly(12f to 4.2f, 13.8f to 6.9f, 12f to 9.4f, 10.2f to 6.9f), tint)
        }

        /* ==================== D. 稳定专注 ==================== */
        "attend_all" -> {
            drawRoundRect(fillSoft, pt(4.5f, 6f), Size(15f * s, 13.5f * s), CornerRadius(2.2f * s))
            drawRoundRect(tint, pt(4.5f, 6f), Size(15f * s, 13.5f * s), CornerRadius(2.2f * s), style = st(1.8f))
            drawLine(tint, pt(8.2f, 4f), pt(8.2f, 7.2f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(15.8f, 4f), pt(15.8f, 7.2f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(4.5f, 10f), pt(19.5f, 10f), strokeWidth = 1.65f * s)
            drawPath(poly(8.6f to 14.6f, 11.1f to 16.9f, 15.6f to 12.3f, close = false), tint, style = st(2.1f))
        }
        "iron" -> {
            val shield = poly(12f to 3.8f, 18.8f to 7.4f, 18.8f to 13.4f, 12f to 20.2f, 5.2f to 13.4f, 5.2f to 7.4f)
            drawPath(shield, fillSoft)
            drawPath(shield, tint, style = st(1.85f))
            drawPath(poly(12f to 8.2f, 15.2f to 11.4f, 12f to 15.4f, 8.8f to 11.4f), tint)
        }
        "steady3" -> {
            drawLine(tint.copy(alpha = tint.alpha * 0.6f), pt(4f, 7.5f), pt(20f, 7.5f), strokeWidth = 1.35f * s, cap = StrokeCap.Round)
            drawLine(tint.copy(alpha = tint.alpha * 0.6f), pt(4f, 16.5f), pt(20f, 16.5f), strokeWidth = 1.35f * s, cap = StrokeCap.Round)
            val pulse = poly(4f to 12f, 7.6f to 12f, 9.4f to 9.1f, 12f to 14.9f, 14.4f to 9.7f, 16.2f to 12f, 20f to 12f, close = false)
            drawPath(pulse, tint, style = st(2.1f))
        }
        "excel3" -> {
            val c = pt(12f, 12f)
            rotate(-18f, pivot = c) {
                drawOval(tint, pt(3.8f, 7.5f), Size(16.4f * s, 9f * s), style = st(1.65f))
            }
            drawCircle(tint, 2.3f * s, c)
            drawCircle(tint, 1.65f * s, pt(6.1f, 14f))
            drawCircle(tint, 1.65f * s, pt(17.9f, 10f))
        }
        "never_drop" -> {
            drawCircle(tint, 2.1f * s, pt(12f, 6.2f), style = st(1.8f))
            drawLine(tint, pt(12f, 8.3f), pt(12f, 19.2f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(8.2f, 11.4f), pt(15.8f, 11.4f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            val arc = Path().apply {
                moveTo(pt(6.2f, 14.2f).x, pt(6.2f, 14.2f).y)
                cubicTo(pt(6.2f, 18.2f).x, pt(6.2f, 18.2f).y, pt(17.8f, 18.2f).x, pt(17.8f, 18.2f).y, pt(17.8f, 14.2f).x, pt(17.8f, 14.2f).y)
            }
            drawPath(arc, tint, style = st(2f))
            drawPath(poly(4.8f to 15.2f, 6.2f to 13.8f, 7.6f to 15.2f, close = false), tint, style = st(1.6f))
            drawPath(poly(16.4f to 15.2f, 17.8f to 13.8f, 19.2f to 15.2f, close = false), tint, style = st(1.6f))
        }

        /* ==================== E. 挑战突破 ==================== */
        "all80" -> {
            val s5 = starPath(12f, 12f, 6.6f, 2.9f)
            drawPath(s5, fillMid)
            drawPath(s5, tint, style = st(1.65f))
            drawCircle(tint, 1.25f * s, pt(5.2f, 5.5f))
            drawCircle(tint, 1.25f * s, pt(19f, 5.5f))
            drawCircle(tint, 1.15f * s, pt(19f, 18.2f))
        }
        "all70" -> {
            val mtn = poly(3.5f to 18.6f, 9.8f to 7.2f, 14f to 13.8f, 16.4f to 10.4f, 20.5f to 18.6f)
            drawPath(mtn, fillSoft)
            drawPath(mtn, tint, style = st(1.85f))
            drawPath(poly(7.8f to 10.8f, 9.8f to 11.9f, 11.6f to 10.2f, close = false), tint, style = st(1.5f))
        }
        "top3x5" -> {
            val base = poly(7.8f to 18.8f, 7.8f to 12.6f, 16.2f to 12.6f, 16.2f to 18.8f)
            drawPath(base, fillSoft)
            drawPath(base, tint, style = st(1.8f))
            drawLine(tint, pt(5.8f, 18.8f), pt(18.2f, 18.8f), strokeWidth = 1.9f * s, cap = StrokeCap.Round)
            drawPath(starPath(12f, 8.2f, 4.2f, 1.9f), tint)
        }
        "double_full" -> {
            drawPath(starPath(8.8f, 10.1f, 4.7f, 1.7f, points = 4), tint)
            drawPath(starPath(15.8f, 13.6f, 4.4f, 1.6f, points = 4), tint.copy(alpha = tint.alpha * 0.82f))
        }
        "rate95" -> {
            val peak = poly(4.2f to 19f, 11.2f to 8.2f, 15.5f to 14.5f, 19.8f to 19f)
            drawPath(peak, fillSoft)
            drawPath(peak, tint, style = st(1.8f))
            drawLine(tint, pt(11.2f, 8.2f), pt(11.2f, 3.8f), strokeWidth = 1.75f * s, cap = StrokeCap.Round)
            drawPath(poly(11.2f to 3.8f, 16.8f to 5.5f, 11.2f to 7.4f), tint)
        }
        "perfect_all" -> {
            val dia = poly(7.5f to 5.2f, 16.5f to 5.2f, 20.2f to 10.2f, 12f to 19.4f, 3.8f to 10.2f)
            drawPath(dia, fillSoft)
            drawPath(dia, tint, style = st(1.8f))
            drawLine(tint, pt(3.8f, 10.2f), pt(20.2f, 10.2f), strokeWidth = 1.4f * s)
            drawPath(poly(7.5f to 5.2f, 9.4f to 10.2f, 12f to 19.4f, 14.6f to 10.2f, 16.5f to 5.2f, close = false), tint, style = st(1.35f))
        }

        /* ==================== F. 坚持积累 ==================== */
        "n5" -> {
            drawPath(poly(5.5f to 8.5f, 12f to 14.5f, 18.5f to 8.5f, close = false), tint, style = st(2.35f))
            drawPath(poly(5.5f to 13.5f, 12f to 19.2f, 18.5f to 13.5f, close = false), tint.copy(alpha = tint.alpha * 0.55f), style = st(1.8f))
            drawCircle(tint, 1.65f * s, pt(12f, 6.2f))
        }
        "n10" -> {
            drawPath(poly(5.5f to 8.2f, 12f to 13.4f, 18.5f to 8.2f, close = false), tint, style = st(2.1f))
            drawPath(poly(5.5f to 13.0f, 12f to 18.2f, 18.5f to 13.0f, close = false), tint, style = st(2.1f))
            drawPath(starPath(12f, 6.2f, 2.7f, 1.2f), tint)
        }
        "n20" -> {
            drawLine(tint, pt(5.5f, 5.5f), pt(17.5f, 17.5f), strokeWidth = 2.1f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(18.5f, 5.5f), pt(6.5f, 17.5f), strokeWidth = 2.1f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(5f, 14.5f), pt(9.5f, 19f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(19f, 14.5f), pt(14.5f, 19f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawCircle(fillMid, 2.6f * s, pt(12f, 11.5f))
            drawCircle(tint, 2.6f * s, pt(12f, 11.5f), style = st(1.6f))
        }
        "term_full" -> {
            drawCircle(fillSoft, 7.8f * s, pt(12f, 12f))
            drawCircle(tint, 7.8f * s, pt(12f, 12f), style = st(1.85f))
            drawPath(poly(12f to 7.5f, 12f to 12f, 15.2f to 14.2f, close = false), tint, style = st(1.95f))
            drawPath(poly(16.4f to 5.4f, 18.4f to 7.4f, 20.8f to 4.4f, close = false), tint, style = st(1.75f))
        }

        /* ==================== G. 班级集体 ==================== */
        "cls_up" -> {
            drawCircle(tint.copy(alpha = tint.alpha * 0.85f), 2.2f * s, pt(8f, 10f))
            drawCircle(tint.copy(alpha = tint.alpha * 0.85f), 2.2f * s, pt(16f, 10f))
            drawCircle(tint, 2.55f * s, pt(12f, 7.2f))
            val team = Path().apply {
                moveTo(pt(4.5f, 18.2f).x, pt(4.5f, 18.2f).y)
                cubicTo(pt(4.5f, 14.6f).x, pt(4.5f, 14.6f).y, pt(19.5f, 14.6f).x, pt(19.5f, 14.6f).y, pt(19.5f, 18.2f).x, pt(19.5f, 18.2f).y)
            }
            drawPath(team, fillSoft)
            drawPath(team, tint, style = st(1.85f))
        }
        "cls_all_pass" -> {
            for (i in 0 until 5) {
                val a = -PI / 2.0 + 2.0 * PI * i / 5.0
                val p = pt(12f + (4.7f * cos(a)).toFloat(), 12f + (4.7f * sin(a)).toFloat())
                drawCircle(fillSoft, 2.75f * s, p)
                drawCircle(tint, 2.75f * s, p, style = st(1.5f))
            }
            drawCircle(tint, 2.4f * s, pt(12f, 12f))
        }
        "cls_top3" -> {
            drawPath(starPath(12f, 8.0f, 3.8f, 1.7f), tint)
            drawPath(starPath(6.4f, 15.0f, 2.9f, 1.3f), tint.copy(alpha = tint.alpha * 0.82f))
            drawPath(starPath(17.6f, 15.0f, 2.9f, 1.3f), tint.copy(alpha = tint.alpha * 0.82f))
        }

        /* ==================== H. 特殊趣味 ==================== */
        "tie_score" -> {
            drawLine(tint, pt(5.5f, 19f), pt(10.5f, 5.5f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(18.5f, 19f), pt(13.5f, 5.5f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            val lf = poly(10.2f to 6.2f, 4.8f to 8.2f, 8.4f to 11.5f)
            val rf = poly(13.8f to 6.2f, 19.2f to 8.2f, 15.6f to 11.5f)
            drawPath(lf, fillMid); drawPath(lf, tint, style = st(1.5f))
            drawPath(rf, fillMid); drawPath(rf, tint, style = st(1.5f))
            drawLine(tint, pt(9.5f, 14.5f), pt(14.5f, 14.5f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
            drawLine(tint, pt(9.5f, 17f), pt(14.5f, 17f), strokeWidth = 1.8f * s, cap = StrokeCap.Round)
        }
        "nine_all" -> {
            val coords = listOf(6.2f, 12f, 17.8f)
            coords.forEach { x ->
                coords.forEach { y ->
                    val r = if (x == 12f && y == 12f) 2.5f else 1.65f
                    drawCircle(tint, r * s, pt(x, y))
                }
            }
        }
        "bottom_up" -> {
            drawPath(poly(4.5f to 9.5f, 9.8f to 17.8f, 18.8f to 6f, close = false), tint, style = st(2.2f))
            drawPath(poly(13.5f to 6f, 18.8f to 6f, 18.8f to 11.3f, close = false), tint, style = st(2.2f))
            drawCircle(tint, 2.1f * s, pt(9.8f, 17.8f))
        }

        else -> {
            val fallback = starPath(12f, 12f, 7.6f, 3.4f)
            drawPath(fallback, fillSoft)
            drawPath(fallback, tint, style = st(1.8f))
        }
    }
}
