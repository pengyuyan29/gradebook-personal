package cn.gradebook.personal.ui

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize

/**
 * 纯粹无色 · 光学高透液态玻璃（Clear Crystal Liquid Glass）引擎：
 * - 极轻光学微柔焦（2.2–4dp）+ 极低雾度透光膜，拒绝乳白磨砂糊屏
 * - Android 13+ AGSL 凸面弯月边缘折射（底层文字/卡片滑过边缘时自然弯曲聚光）
 * - 纯白双侧菲涅尔高光（左上迎光锐边 + 右下内部二次反射焦散）+ 极细外轮廓暗边
 * - 完整支持「减少透明效果」无障碍回退
 */
@Stable
class Backdrop internal constructor(val layer: GraphicsLayer) {
    var origin by mutableStateOf(Offset.Unspecified)
}

@Composable
fun rememberBackdrop(): Backdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Backdrop(layer) }
}

/** 录制底层画布（页面内容），悬浮高透玻璃控件置于兄弟浮层中对其进行实时采样折射。 */
fun Modifier.backdropSource(state: Backdrop): Modifier = onGloballyPositioned { state.origin = it.positionInRoot() }
    .drawWithContent {
        val targetSize = size.toIntSize()
        if (targetSize.width > 0 && targetSize.height > 0) {
            state.layer.record(size = targetSize) { this@drawWithContent.drawContent() }
            drawLayer(state.layer)
        } else {
            drawContent()
        }
    }

/**
 * 真正的苹果无色高透液态玻璃修饰符（用于所有悬浮交互控件与浮层面板）：
 * 实时采样底层内容 → 极轻光学柔焦 → 边缘厚玻璃弯月面折射 → 纯白双侧折光亮边 → 柔和悬浮投影。
 */
fun Modifier.clearLiquidGlass(
    backdrop: Backdrop,
    shape: Shape,
    cornerRadius: Dp = 32.dp,
    blurRadius: Dp = 2.2.dp,
    rimWidth: Dp = 16.dp,
    tintAlphaLight: Float = 0.09f,
    tintAlphaDark: Float = 0.14f,
    elevation: Dp = 12.dp,
): Modifier = composed {
    val appearance = LocalAppearance.current
    val dark = appearance.dark
    val reduced = appearance.reduceTransparency

    if (reduced) {
        val solidBg = if (dark) Color(0xFF25262C) else Color(0xFFFFFFFF)
        val solidBorder = if (dark) Color(0xFF3A3C44) else Color(0xFFDCDCE2)
        return@composed this
            .shadow(6.dp, shape, ambientColor = Color.Black.copy(alpha = if (dark) 0.34f else 0.12f), spotColor = Color.Black.copy(alpha = if (dark) 0.42f else 0.16f))
            .clip(shape)
            .background(solidBg, shape)
            .border(0.85.dp, solidBorder, shape)
    }

    val liveGlass = Build.VERSION.SDK_INT >= 31
    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    val density = LocalDensity.current
    val effectiveBlur = (blurRadius.value * appearance.glassBlur).coerceIn(0f, 36f).dp
    val blurPx = with(density) { effectiveBlur.toPx() }
    val rimPx = with(density) { rimWidth.toPx() }
    val cornerPx = with(density) { cornerRadius.toPx() }
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) ClearCrystalLens() else null }
    val api31Blur = remember(blurPx) { if (blurPx > 0.5f) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null }

    // 随用户「玻璃不透明度」设置实时调节透光膜浓度（默认 0.25f 为标准高透，越高越接近磨砂实色）
    val op = appearance.glassOpacity.coerceIn(0.05f, 0.90f)
    val lightTop = (tintAlphaLight * 1.35f + (op - 0.25f) * 1.15f).coerceIn(0.04f, 0.94f)
    val lightBot = (tintAlphaLight * 0.55f + (op - 0.25f) * 1.05f).coerceIn(0.02f, 0.90f)
    val darkTop = (tintAlphaDark * 0.72f + (op - 0.25f) * 0.45f).coerceIn(0.04f, 0.50f)
    val darkBot = (tintAlphaDark * 0.48f + (op - 0.25f) * 1.10f).coerceIn(0.06f, 0.92f)

    val glassFill = if (dark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (liveGlass) darkTop else (0.14f + op * 0.2f).coerceAtMost(0.4f)),
                Color(0xFF1F2025).copy(alpha = if (liveGlass) darkBot else (0.68f + op * 0.3f).coerceAtMost(0.95f)),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (liveGlass) lightTop else (0.72f + op * 0.25f).coerceAtMost(0.96f)),
                Color.White.copy(alpha = if (liveGlass) lightBot else (0.58f + op * 0.35f).coerceAtMost(0.94f)),
            ),
        )
    }

    // 纯白双侧菲涅尔折光描边（左上强迎光 + 中段微暗折射带 + 右下二次反射亮边）
    val outerRim = if (dark) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.52f),
                0.28f to Color.White.copy(alpha = 0.14f),
                0.55f to Color.White.copy(alpha = 0.05f),
                0.82f to Color.White.copy(alpha = 0.16f),
                1.0f to Color.White.copy(alpha = 0.34f),
            ),
        )
    } else {
        Brush.linearGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.98f),
                0.26f to Color.Black.copy(alpha = 0.06f),
                0.54f to Color.Black.copy(alpha = 0.10f),
                0.80f to Color.White.copy(alpha = 0.72f),
                1.0f to Color.White.copy(alpha = 0.94f),
            ),
        )
    }

    val shadowAmbient = Color.Black.copy(alpha = if (dark) 0.55f else 0.10f)
    val shadowSpot = Color.Black.copy(alpha = if (dark) 0.68f else 0.14f)

    this
        .shadow(elevation, shape, ambientColor = shadowAmbient, spotColor = shadowSpot)
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawWithContent {
            if (liveGlass && origin != Offset.Unspecified && backdrop.origin != Offset.Unspecified && size.width > 1f && size.height > 1f) {
                val offset = origin - backdrop.origin
                val pad = (blurPx * 2.5f + rimPx * 0.75f).coerceAtLeast(8f)
                val recW = (size.width + pad * 2).toInt().coerceAtLeast(1)
                val recH = (size.height + pad * 2).toInt().coerceAtLeast(1)
                layer.record(size = IntSize(recW, recH)) {
                    translate(pad - offset.x, pad - offset.y) { drawLayer(backdrop.layer) }
                }
                layer.renderEffect = when {
                    Build.VERSION.SDK_INT >= 33 && lens != null -> lens.effect(
                        width = size.width,
                        height = size.height,
                        padding = pad,
                        corner = cornerPx.coerceAtMost(minOf(size.width, size.height) * 0.5f),
                        rim = rimPx,
                        blur = blurPx,
                        dark = dark,
                    )
                    else -> api31Blur
                }
                translate(-pad, -pad) { drawLayer(layer) }
            }
            // 极薄透光膜与顶部光学高光反射线
            drawRect(brush = glassFill)
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = if (dark) 0.12f else 0.28f),
                    0.22f to Color.White.copy(alpha = if (dark) 0.02f else 0.05f),
                    0.45f to Color.Transparent,
                ),
            )
            drawContent()
        }
        .border(1.1.dp, outerRim, shape)
}

/**
 * 磨砂玻璃（Frosted Matte Glass）修饰符：
 * 用于更新弹窗、使用指引等强阅读弹窗——高模糊 + 高遮罩丝滑磨砂膜，彻底杜绝底层文字透出干扰阅读。
 */
fun Modifier.frostedGlass(
    backdrop: Backdrop?,
    shape: Shape = DesignShape.Panel,
    blurRadius: Dp = 22.dp,
    elevation: Dp = 20.dp,
): Modifier = composed {
    val appearance = LocalAppearance.current
    val dark = appearance.dark
    val reduced = appearance.reduceTransparency
    val liveFrost = !reduced && backdrop != null && Build.VERSION.SDK_INT >= 31

    val frostBg = if (dark) {
        Brush.verticalGradient(
            listOf(
                Color(0xFF282A33).copy(alpha = if (liveFrost) 0.88f else 0.98f),
                Color(0xFF1E2027).copy(alpha = if (liveFrost) 0.92f else 0.99f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0xFFFCFCFE).copy(alpha = if (liveFrost) 0.88f else 0.98f),
                Color(0xFFF3F4F8).copy(alpha = if (liveFrost) 0.92f else 0.99f),
            ),
        )
    }
    val rim = if (dark) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.16f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.07f), Color.White.copy(alpha = 0.85f)))
    }

    if (!liveFrost || backdrop == null) {
        return@composed this
            .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = if (dark) 0.45f else 0.14f), spotColor = Color.Black.copy(alpha = if (dark) 0.56f else 0.18f))
            .clip(shape)
            .background(frostBg, shape)
            .border(0.95.dp, rim, shape)
    }

    val layer = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    val density = LocalDensity.current
    val blurPx = with(density) { (blurRadius.value * appearance.glassBlur.coerceAtLeast(0.75f)).coerceIn(14f, 40f).dp.toPx() }
    val frostBlur = remember(blurPx) { BlurEffect(blurPx, blurPx, TileMode.Clamp) }

    this
        .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = if (dark) 0.48f else 0.12f), spotColor = Color.Black.copy(alpha = if (dark) 0.60f else 0.16f))
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(shape)
        .drawWithContent {
            if (origin != Offset.Unspecified && backdrop.origin != Offset.Unspecified && size.width > 1f && size.height > 1f) {
                val offset = origin - backdrop.origin
                val pad = (blurPx * 1.6f).coerceAtLeast(16f)
                val recW = (size.width + pad * 2).toInt().coerceAtLeast(1)
                val recH = (size.height + pad * 2).toInt().coerceAtLeast(1)
                layer.record(size = IntSize(recW, recH)) {
                    translate(pad - offset.x, pad - offset.y) { drawLayer(backdrop.layer) }
                }
                layer.renderEffect = frostBlur
                translate(-pad, -pad) { drawLayer(layer) }
            }
            drawRect(brush = frostBg)
            drawContent()
        }
        .border(0.95.dp, rim, shape)
}

/**
 * 极简无色内容表面修饰符：保持底层卡片极度干净锐利，让上方的悬浮高透玻璃产生最震撼的折射对比。
 */
fun Modifier.cleanSurface(
    shape: Shape = DesignShape.Card,
    recessed: Boolean = false,
    selected: Boolean = false,
): Modifier = composed {
    val appearance = LocalAppearance.current
    val dark = appearance.dark
    val bg = when {
        recessed -> if (dark) Color(0xFF282A30) else Color(0xFFECECF0)
        dark -> Color(0xFF212227)
        else -> Color(0xFFFFFFFF)
    }
    val borderColor = when {
        selected -> if (dark) Color.White.copy(alpha = 0.44f) else Ink.copy(alpha = 0.32f)
        recessed -> if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
        dark -> Color.White.copy(alpha = 0.08f)
        else -> Color.Black.copy(alpha = 0.045f)
    }
    val elev = when {
        recessed -> 0.dp
        selected -> if (dark) 8.dp else 6.dp
        dark -> 5.dp
        else -> 3.dp
    }
    this
        .then(
            if (elev > 0.dp) Modifier.shadow(
                elevation = elev,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.30f else 0.06f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.38f else 0.08f),
            ) else Modifier
        )
        .clip(shape)
        .background(bg, shape)
        .border(if (selected) 1.dp else 0.65.dp, borderColor, shape)
}

/**
 * 无色极简登录页建筑光影背景：纯黑白灰银柔和几何光环，绝无任何彩色，
 * 让居中悬浮的高透水晶玻璃登录面板实时折射出微妙、高级的光学弯折质感。
 */
@Composable
fun MonochromeStudioBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val appearance = LocalAppearance.current
    val dark = appearance.dark
    val reduced = appearance.reduceTransparency
    val base = if (dark) Color(0xFF16171A) else Color(0xFFF3F3F6)

    Box(modifier.fillMaxSize().background(base)) {
        if (!reduced) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas
                val maxD = maxOf(w, h)
                val ringColor = if (dark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.045f)
                val glowColor = if (dark) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.85f)

                // 纯无色银白柔光
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = Offset(w * 0.22f, h * 0.18f),
                        radius = maxD * 0.48f,
                    ),
                    radius = maxD * 0.48f,
                    center = Offset(w * 0.22f, h * 0.18f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(if (dark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f), Color.Transparent),
                        center = Offset(w * 0.82f, h * 0.78f),
                        radius = maxD * 0.44f,
                    ),
                    radius = maxD * 0.44f,
                    center = Offset(w * 0.82f, h * 0.78f),
                )
                // 极细建筑同心圆环，穿过居中高透玻璃边缘时会呈现出清晰的水晶折射弯曲
                val centers = listOf(
                    Triple(Offset(w * 0.16f, h * 0.26f), maxD * 0.26f, 1.5.dp.toPx()),
                    Triple(Offset(w * 0.16f, h * 0.26f), maxD * 0.36f, 1.dp.toPx()),
                    Triple(Offset(w * 0.86f, h * 0.72f), maxD * 0.28f, 1.5.dp.toPx()),
                    Triple(Offset(w * 0.86f, h * 0.72f), maxD * 0.40f, 1.dp.toPx()),
                )
                centers.forEach { (c, r, sw) ->
                    drawCircle(color = ringColor, radius = r, center = c, style = Stroke(width = sw))
                }
            }
        }
        content()
    }
}

/** 顶部状态栏极轻柔过渡，不遮挡悬浮高透玻璃。 */
@Composable
fun TopScrollEdgeScrim(modifier: Modifier = Modifier) {
    val appearance = LocalAppearance.current
    val base = if (appearance.dark) Color(0xFF16171A) else Color(0xFFF5F5F7)
    Box(
        modifier.drawBehind {
            drawRect(
                Brush.verticalGradient(
                    0.0f to base.copy(alpha = if (appearance.reduceTransparency) 0.96f else 0.72f),
                    0.60f to base.copy(alpha = if (appearance.reduceTransparency) 0.60f else 0.26f),
                    1.0f to Color.Transparent,
                ),
            )
        },
    )
}

/**
 * Android 13+ AGSL 纯无色高透水晶玻璃着色器：
 * 1. 圆角矩形精确 SDF 与曲面法线
 * 2. 中央微凸透镜放大（0.975×）+ 边缘强弯月面折射（内容滑过边缘清晰弯曲变形）
 * 3. 极克制边缘光学色散（仅在最陡弯月边缘提供极细微水晶锐利感，绝不偏蓝偏彩）
 * 4. 纯白双侧菲涅尔镜面高光（左上迎光强亮边 + 右下内部二次反射亮边 + 极细外轮廓压边）
 */
@RequiresApi(33)
private class ClearCrystalLens {
    private val shader = android.graphics.RuntimeShader(
        """
        uniform shader content;
        uniform float2 bounds;
        uniform float padding;
        uniform float corner;
        uniform float rim;
        uniform float isDark;

        half4 main(float2 xy) {
            float2 halfSize = bounds * 0.5;
            float2 centerPt = float2(padding) + halfSize;
            float2 p = xy - centerPt;
            float r = min(corner, min(halfSize.x, halfSize.y));
            float2 q = abs(p) - (halfSize - float2(r));
            float2 outside = max(q, float2(0.0));
            float dist = length(outside) + min(max(q.x, q.y), 0.0) - r;
            float2 grad = normalize(outside + float2(0.001)) * sign(p);

            // 弯月面折射带：边缘曲率陡峭，产生真实厚玻璃折光弯曲感
            float inset = max(-dist, 0.0);
            float t = 1.0 - smoothstep(0.0, rim, inset);
            float rimBend = t * t * rim * 0.74;

            // 中央极轻微凸面透镜放大（仅向中心收 2.5%），像隔着一块高透水晶看底下
            float2 lensZoom = p * 0.025 * (1.0 - t * 0.5);
            float2 samplePt = xy - grad * rimBend - lensZoom;

            half4 c = content.eval(samplePt);
            half3 rgb = c.rgb;

            // 仅在最外圈高曲率边缘做极细微光学棱镜分离，增强透明水晶锐度但不染彩
            if (t > 0.35) {
                float disp = (t - 0.35) * (t - 0.35) * 2.2;
                rgb.r = content.eval(samplePt + grad * disp).r;
                rgb.b = content.eval(samplePt - grad * disp).b;
            }

            // 轻微高透反差提升，保持玻璃晶莹透亮不发灰
            if (isDark > 0.5) {
                rgb = rgb * half(1.06) + half3(0.02);
            } else {
                rgb = mix(rgb, rgb * half(1.02) + half3(0.015), half(0.5));
            }

            // 纯白双侧菲涅尔高光：左上主迎光 + 右下内部二次反射焦散
            float edgeLine = 1.0 - smoothstep(0.0, 2.6, abs(dist));
            float outerHair = 1.0 - smoothstep(0.0, 1.4, abs(dist));
            float topLeft = max(dot(grad, normalize(float2(-0.52, -0.85))), 0.0);
            float botRight = max(dot(grad, normalize(float2(0.52, 0.85))), 0.0);
            float specular = edgeLine * (topLeft * 0.82 + botRight * 0.42) + t * t * (topLeft * 0.30 + botRight * 0.14);

            // 浅色模式下玻璃外缘加极淡折射暗线，在纯白卡片上方仍能清晰看见玻璃厚度
            if (isDark < 0.5) {
                float grazing = outerHair * (1.0 - topLeft * 0.75) * 0.10;
                rgb = mix(rgb, half3(0.0), half(grazing));
            }

            float specGain = isDark > 0.5 ? 0.48 : 0.78;
            rgb = mix(rgb, half3(1.0), half(clamp(specular * specGain, 0.0, 0.86)));

            return half4(clamp(rgb, half3(0.0), half3(1.0)), c.a);
        }
        """.trimIndent(),
    )

    fun effect(
        width: Float,
        height: Float,
        padding: Float,
        corner: Float,
        rim: Float,
        blur: Float,
        dark: Boolean,
    ): RenderEffect {
        shader.setFloatUniform("bounds", width, height)
        shader.setFloatUniform("padding", padding)
        shader.setFloatUniform("corner", corner)
        shader.setFloatUniform("rim", rim)
        shader.setFloatUniform("isDark", if (dark) 1f else 0f)
        val shaderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        return if (blur > 0.5f) {
            android.graphics.RenderEffect.createChainEffect(
                shaderEffect,
                android.graphics.RenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP),
            ).asComposeRenderEffect()
        } else {
            shaderEffect.asComposeRenderEffect()
        }
    }
}
