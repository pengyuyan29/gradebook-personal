package cn.gradebook.personal.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import kotlin.math.roundToInt

/**
 * 磨砂质感外观设置浮层：
 * 支持明暗模式、玻璃不透明度滑块、模糊柔焦强度滑块（实时作用于全部液态玻璃浮条与下方预览胶囊）以及无障碍开关。
 */
@Composable
fun ThemeSettingsOverlay(model: GradeViewModel, backdrop: Backdrop, onDismiss: () -> Unit) {
    val appearance = LocalAppearance.current
    val dark = appearance.dark
    val reducedMotion = appearance.reduceMotion
    val reducedTrans = appearance.reduceTransparency
    val modes = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色")
    val activeIndex = modes.indexOfFirst { it.first == model.theme }.coerceAtLeast(0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (dark) 0.42f else 0.24f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .testTag("theme-settings")
                .frostedGlass(
                    backdrop = backdrop,
                    shape = DesignShape.Panel,
                    blurRadius = 22.dp,
                    elevation = 20.dp,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("外观与玻璃效果", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("theme-close")
                        .clip(CircleShape)
                        .background(if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f), CircleShape)
                        .border(0.7.dp, if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.72f), CircleShape)
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = "关闭外观设置" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Close, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }

            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("明暗模式")
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DesignShape.Control)
                            .background(if (dark) Color.Black.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.06f), DesignShape.Control)
                            .border(0.7.dp, if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f), DesignShape.Control)
                            .padding(4.dp)
                            .selectableGroup(),
                    ) {
                        val slotW = maxWidth / modes.size
                        val offset by animateDpAsState(
                            targetValue = slotW * activeIndex,
                            animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.82f, stiffness = 460f),
                            label = "明暗滑块",
                        )
                        val thumbFill = when {
                            reducedTrans && dark -> Brush.verticalGradient(listOf(Color(0xFF343438), Color(0xFF2B2B2F)))
                            reducedTrans -> Brush.verticalGradient(listOf(Color.White, Color(0xFFF5F5F7)))
                            dark -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.10f)))
                            else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.94f), Color.White.copy(alpha = 0.78f)))
                        }
                        val thumbRim = if (dark) Color.White.copy(alpha = 0.36f) else Color.White

                        Box(
                            modifier = Modifier
                                .offset(x = offset)
                                .width(slotW)
                                .height(46.dp)
                                .then(
                                    if (!reducedTrans) Modifier.shadow(3.dp, DesignShape.Control) else Modifier
                                )
                                .clip(DesignShape.Control)
                                .background(thumbFill, DesignShape.Control)
                                .border(0.9.dp, thumbRim, DesignShape.Control),
                        )

                        Row(Modifier.fillMaxWidth()) {
                            modes.forEach { (key, label) ->
                                val selected = model.theme == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(DesignShape.Control)
                                        .selectable(selected, role = Role.RadioButton, onClick = { model.updateTheme(key) })
                                        .testTag("mode-$key"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                // 玻璃透明度与模糊度实时调节
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DesignShape.Card)
                        .background(if (dark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.62f), DesignShape.Card)
                        .border(0.75.dp, if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f), DesignShape.Card)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("液态玻璃调节", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("拖动滑块实时调节导航胶囊与顶栏的通透度", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(
                            onClick = model::resetGlassStyle,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("恢复默认", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NumberAccent)
                        }
                    }

                    // 实时预览条（置于彩色网格背景上直观看到透明与模糊变化）
                    val previewBackdrop = rememberBackdrop()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(DesignShape.Control)
                            .background(if (dark) Color(0xFF191B22) else Color(0xFFE7ECF6)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .backdropSource(previewBackdrop)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            listOf("语 126", "数 138", "英 132", "物 91").forEachIndexed { i, t ->
                                Box(
                                    modifier = Modifier
                                        .clip(DesignShape.Pill)
                                        .background(SubjectColors[i % SubjectColors.size].copy(alpha = 0.28f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(t, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(36.dp)
                                .clearLiquidGlass(
                                    backdrop = previewBackdrop,
                                    shape = DesignShape.Pill,
                                    cornerRadius = 18.dp,
                                    blurRadius = 2.2.dp,
                                    rimWidth = 12.dp,
                                    elevation = 6.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (reducedTrans) "实色模式（无透明）" else "实时玻璃预览",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("玻璃不透明度", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "${(model.glassOpacity * 100f).roundToInt()}%",
                                style = TabularStyle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = NumberAccent,
                            )
                        }
                        Slider(
                            value = model.glassOpacity,
                            onValueChange = model::updateGlassOpacity,
                            valueRange = 0.05f..0.90f,
                            enabled = !reducedTrans,
                            colors = SliderDefaults.colors(
                                thumbColor = NumberAccent,
                                activeTrackColor = NumberAccent,
                            ),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("极透水晶", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("浓雾磨砂", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("模糊柔焦强度", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "${(model.glassBlur * 100f).roundToInt()}%",
                                style = TabularStyle,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = NumberAccent,
                            )
                        }
                        Slider(
                            value = model.glassBlur,
                            onValueChange = model::updateGlassBlur,
                            valueRange = 0.2f..2.4f,
                            enabled = !reducedTrans,
                            colors = SliderDefaults.colors(
                                thumbColor = NumberAccent,
                                activeTrackColor = NumberAccent,
                            ),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("清晰锐利", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("柔和磨砂", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DesignShape.Card)
                        .background(if (dark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.62f), DesignShape.Card)
                        .border(0.75.dp, if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f), DesignShape.Card)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PreferenceSwitch(
                        title = "完全关闭透明（实色模式）",
                        description = "所有浮条与导航改用纯实色表面，对比度最高",
                        value = model.reduceTransparency,
                        tag = "reduce-transparency",
                        onChange = model::updateTransparency,
                    )
                    GlassDivider()
                    PreferenceSwitch(
                        title = "减少动态效果",
                        description = "简化页面切换、跑马灯滚动与弹簧回弹动效",
                        value = model.reduceMotion,
                        tag = "reduce-motion",
                        onChange = model::updateMotion,
                    )
                }
            }

            GlassPrimaryButton(
                text = "完成",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PreferenceSwitch(title: String, description: String, value: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    val dark = LocalAppearance.current.dark
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(description, fontSize = 11.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = value,
            onCheckedChange = onChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = if (dark) Color(0xFF6B6E78) else Color(0xFF5A5D66),
                uncheckedThumbColor = if (dark) Color(0xFFB5B7BF) else Color.White,
                uncheckedTrackColor = if (dark) Color(0xFF32343C) else Color(0xFFD6D7DD),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}
