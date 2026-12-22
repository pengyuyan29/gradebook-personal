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

/**
 * 同根悬浮无色高透液态玻璃外观面板：
 * 直接置于 backdropSource 之上，打开时可实时透出并折射底层「我的」页面内容。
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
            .background(Color.Black.copy(alpha = if (dark) 0.26f else 0.14f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .testTag("theme-settings")
                .clearLiquidGlass(
                    backdrop = backdrop,
                    shape = DesignShape.Panel,
                    cornerRadius = 30.dp,
                    blurRadius = 4.0.dp,
                    rimWidth = 18.dp,
                    tintAlphaLight = 0.28f,
                    tintAlphaDark = 0.36f,
                    elevation = 20.dp,
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("外观", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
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
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("明暗模式")
                    // 纯无色苹果分段玻璃滑动选择器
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
                            label = "明暗无色滑块",
                        )
                        val thumbFill = when {
                            reducedTrans && dark -> Brush.verticalGradient(listOf(Color(0xFF343438), Color(0xFF2B2B2F)))
                            reducedTrans -> Brush.verticalGradient(listOf(Color.White, Color(0xFFF5F5F7)))
                            dark -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.10f)))
                            else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.72f)))
                        }
                        val thumbRim = if (dark) Color.White.copy(alpha = 0.38f) else Color.White

                        Box(
                            modifier = Modifier
                                .offset(x = offset)
                                .width(slotW)
                                .height(48.dp)
                                .then(
                                    if (!reducedTrans) Modifier.shadow(
                                        elevation = 3.dp,
                                        shape = DesignShape.Control,
                                        ambientColor = Color.Black.copy(alpha = 0.12f),
                                        spotColor = Color.Black.copy(alpha = 0.14f),
                                    ) else Modifier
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
                                        .height(48.dp)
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

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DesignShape.Card)
                        .background(if (dark) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.52f), DesignShape.Card)
                        .border(0.75.dp, if (dark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.78f), DesignShape.Card)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PreferenceSwitch(
                        title = "减少透明效果",
                        description = "使用实色表面与导航，增强内容对比",
                        value = model.reduceTransparency,
                        tag = "reduce-transparency",
                        onChange = model::updateTransparency,
                    )
                    GlassDivider()
                    PreferenceSwitch(
                        title = "减少动态效果",
                        description = "简化页面切换与弹簧回弹动效",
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
