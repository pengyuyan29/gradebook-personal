package cn.gradebook.personal.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class PageLayout(val rail: Boolean = false, val dualPane: Boolean = false)

val LocalPageLayout = staticCompositionLocalOf { PageLayout() }

/**
 * 统一自适应页面容器：
 * - 平板双栏（>= 840dp）：支持可选顶部统一筛选横条（dualTopStrip），保证左右两栏卡片顶部严格齐平，
 *   且左右两栏均 100% 占满剩余可视高度与宽度，长列表在各自卡片内部滚动。
 * - 手机 / 竖屏平板（< 840dp）：紧凑流畅的单栏滚动布局，内容可穿过上下高透液态玻璃产生实时折射。
 */
@Composable
fun BentoAdaptivePage(
    tag: String,
    topChromeClearance: Dp = 0.dp,
    primaryWeight: Float = 0.45f,
    dualTopStrip: (@Composable () -> Unit)? = null,
    dualLeft: @Composable ColumnScope.() -> Unit,
    dualRight: @Composable ColumnScope.() -> Unit,
    compactHeader: @Composable () -> Unit = {},
    compactContent: LazyListScope.() -> Unit,
) {
    val layout = LocalPageLayout.current
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        if (layout.dualPane) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(tag)
                    .padding(
                        start = 14.dp,
                        end = 16.dp,
                        top = statusTop + topChromeClearance,
                        bottom = navBottom + 14.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (dualTopStrip != null) {
                    Box(Modifier.fillMaxWidth()) { dualTopStrip() }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("dual-pane"),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(primaryWeight).fillMaxHeight().testTag("primary-pane"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        content = dualLeft,
                    )
                    Column(
                        modifier = Modifier.weight(1f - primaryWeight).fillMaxHeight().testTag("secondary-pane"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        content = dualRight,
                    )
                }
            }
        } else {
            val horizontalPad = 16.dp
            val bottomPad = if (layout.rail) navBottom + 20.dp else navBottom + 100.dp
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag(tag),
                state = listState,
                contentPadding = PaddingValues(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = statusTop + topChromeClearance,
                    bottom = bottomPad,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!layout.rail) {
                    item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { compactHeader() } }
                }
                compactContent()
            }
        }

        TopScrollEdgeScrim(
            modifier = Modifier
                .fillMaxWidth()
                .height(statusTop + if (layout.rail) 58.dp else 14.dp)
                .align(Alignment.TopCenter),
        )
    }
}
