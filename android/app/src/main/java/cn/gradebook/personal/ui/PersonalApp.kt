package cn.gradebook.personal.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.StoredExam
import cn.gradebook.personal.data.SyncPlatform

data class NavItem(val label: String, val icon: ImageVector)

private val navItems = listOf(
    NavItem("首页", Icons.Rounded.Home),
    NavItem("成绩", Icons.Rounded.Description),
    NavItem("分析", Icons.Rounded.BarChart),
    NavItem("我的", Icons.Rounded.PersonOutline),
)

private val pageTitles = listOf("成绩概览", "成绩", "成绩分析", "我的")

@Composable
fun GradeApp(model: GradeViewModel) {
    val state = model.state
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showThemeSettings by rememberSaveable { mutableStateOf(false) }
    var showAchievementHall by rememberSaveable { mutableStateOf(false) }
    var showXinJiaoYuSync by rememberSaveable { mutableStateOf(false) }
    var showImportSheet by rememberSaveable { mutableStateOf(false) }
    var syncSheetPlatform by rememberSaveable { mutableStateOf(SyncPlatform.XINJIAOYU) }
    fun openSyncSheet(platform: SyncPlatform = state.connectedPlatforms.firstOrNull() ?: SyncPlatform.XINJIAOYU) {
        syncSheetPlatform = platform
        showXinJiaoYuSync = true
    }
    var editingExamId by rememberSaveable { mutableStateOf<Int?>(null) } // null=关闭, -1=新建, >0=编辑已有
    val snackbar = remember { SnackbarHostState() }
    val pages = rememberSaveableStateHolder()
    val appearance = LocalAppearance.current

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            model.dismissNotice()
        }
    }

    val paperOpen = state.paperExamId != null
    BackHandler(enabled = showAchievementHall) { showAchievementHall = false }
    BackHandler(enabled = !showAchievementHall && showThemeSettings) { showThemeSettings = false }
    BackHandler(enabled = !showAchievementHall && !showThemeSettings && paperOpen) { model.closePaperDetail() }
    BackHandler(enabled = !showAchievementHall && !showThemeSettings && !paperOpen && tab != 0) { tab = 0 }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            val rail = maxWidth >= 600.dp
            val layout = PageLayout(rail, maxWidth >= 840.dp && LocalDensity.current.fontScale <= 1.5f)
            val backdrop = rememberBackdrop()
            val liveGlass = !appearance.reduceTransparency && Build.VERSION.SDK_INT >= 31
            val railInset = if (rail) 88.dp else 0.dp
            val maxContentWidth = if (layout.dualPane) 1680.dp else 960.dp

            CompositionLocalProvider(LocalPageLayout provides layout) {
                if (state.recapOpen) {
                    BackHandler { model.closeRecap() }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        pages.SaveableStateProvider("personal-recap") {
                            RecapScreen(model, onClose = model::closeRecap, onManage = {})
                        }
                    }
                    return@CompositionLocalProvider
                }

                if (paperOpen) {
                    PaperAnswerScreen(
                        model = model,
                        onClose = model::closePaperDetail,
                        onOpenSync = { openSyncSheet(state.snapshot.exams.find { it.id == state.paperExamId }?.syncPlatform ?: SyncPlatform.XINJIAOYU) },
                    )
                    if (showXinJiaoYuSync) {
                        XinJiaoYuSyncSheet(
                            model = model,
                            initialPlatform = syncSheetPlatform,
                            onDismiss = {
                                model.cancelXinJiaoYuQrLogin()
                                showXinJiaoYuSync = false
                            },
                        )
                    }
                    return@CompositionLocalProvider
                }

                // 底层纯净画布与滚动页面
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (liveGlass) Modifier.backdropSource(backdrop) else Modifier)
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(start = railInset),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(Modifier.widthIn(max = maxContentWidth).fillMaxSize()) {
                            AnimatedContent(
                                targetState = tab,
                                transitionSpec = {
                                    if (appearance.reduceMotion) {
                                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    } else {
                                        (fadeIn(tween(170)) + scaleIn(initialScale = 0.988f, animationSpec = tween(170)))
                                            .togetherWith(fadeOut(tween(120)))
                                    }
                                },
                                label = "页面切换",
                            ) { current ->
                                pages.SaveableStateProvider("personal-tab-$current") {
                                    when (current) {
                                        0 -> HomeScreen(
                                            model = model,
                                            onScores = { tab = 1 },
                                            onAnalysis = { tab = 2 },
                                            onOpenAchievements = { showAchievementHall = true },
                                            onOpenSync = ::openSyncSheet,
                                            onCreateExam = { editingExamId = -1 },
                                            onImportSheet = { showImportSheet = true },
                                        )
                                        1 -> ScoresScreen(
                                            model = model,
                                            onAnalyze = {
                                                model.selectAnalysisSubject(null)
                                                tab = 2
                                            },
                                            onCreateExam = { editingExamId = -1 },
                                            onImportSheet = { showImportSheet = true },
                                            onEditExam = { examId -> editingExamId = examId },
                                            onOpenSync = ::openSyncSheet,
                                            onOpenPaper = { examId, subjectKey -> model.openPaperDetail(examId, subjectKey) },
                                        )
                                        2 -> AnalysisScreen(model)
                                        else -> ProfileScreen(
                                            model = model,
                                            onOpenAppearance = { showThemeSettings = true },
                                            onOpenAchievements = { showAchievementHall = true },
                                            onOpenSync = ::openSyncSheet,
                                            onCreateExam = { editingExamId = -1 },
                                            onImportSheet = { showImportSheet = true },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 顶部高透玻璃控制栏
                if (rail || tab in 0..2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(start = railInset),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        PersonalTopGlassBar(
                            title = pageTitles.getOrElse(tab) { "" },
                            showDataControls = tab in 0..2,
                            padStyle = rail,
                            model = model,
                            backdrop = backdrop,
                            onCreateExam = { editingExamId = -1 },
                            onImportSheet = { showImportSheet = true },
                            onOpenSync = { openSyncSheet() },
                            modifier = Modifier
                                .widthIn(max = maxContentWidth)
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                // 手机底部悬浮高透液态玻璃胶囊 / 平板左侧悬浮高透玻璃导轨
                FloatingNavigation(
                    selected = tab,
                    onSelect = { tab = it },
                    backdrop = backdrop,
                    vertical = rail,
                    modifier = if (rail) {
                        Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 12.dp)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                    },
                )

                SnackbarHost(
                    hostState = snackbar,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = railInset)
                        .navigationBarsPadding()
                        .padding(bottom = if (rail) 20.dp else 98.dp, start = 20.dp, end = 20.dp),
                )

                if (state.loading || state.xjySyncing) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().statusBarsPadding().align(Alignment.TopCenter),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.Transparent,
                    )
                }

                AnimatedVisibility(
                    visible = showThemeSettings,
                    enter = if (appearance.reduceMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + scaleIn(initialScale = 0.95f, animationSpec = tween(200)),
                    exit = if (appearance.reduceMotion) fadeOut(tween(0)) else fadeOut(tween(140)) + scaleOut(targetScale = 0.96f, animationSpec = tween(140)),
                ) {
                    ThemeSettingsOverlay(
                        model = model,
                        backdrop = backdrop,
                        onDismiss = { showThemeSettings = false },
                    )
                }

                AnimatedVisibility(
                    visible = showAchievementHall,
                    enter = if (appearance.reduceMotion) fadeIn(tween(0)) else fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)),
                    exit = if (appearance.reduceMotion) fadeOut(tween(0)) else fadeOut(tween(150)) + scaleOut(targetScale = 0.95f, animationSpec = tween(150)),
                ) {
                    AchievementHallOverlay(
                        model = model,
                        backdrop = backdrop,
                        initialStudentId = null,
                        onDismiss = { showAchievementHall = false },
                    )
                }

                if (showXinJiaoYuSync) {
                    XinJiaoYuSyncSheet(
                        model = model,
                        initialPlatform = syncSheetPlatform,
                        onDismiss = {
                            model.cancelXinJiaoYuQrLogin()
                            showXinJiaoYuSync = false
                        },
                    )
                }

                if (showImportSheet) {
                    ClassSheetImportSheet(
                        model = model,
                        onDismiss = { showImportSheet = false },
                    )
                }

                val updateRelease = state.availableUpdate
                if (state.updateDialogOpen && updateRelease != null) {
                    AppUpdateOverlay(
                        release = updateRelease,
                        model = model,
                        backdrop = backdrop,
                        onDismiss = model::dismissUpdate,
                        onIgnore = model::ignoreUpdateVersion,
                    )
                }

                val activeGuide = state.guideMode
                if (activeGuide != null && !state.updateDialogOpen) {
                    AppGuideOverlay(
                        mode = activeGuide,
                        backdrop = backdrop,
                        onFinish = model::dismissGuide,
                    )
                }

                val editTargetId = editingExamId
                if (editTargetId != null) {
                    val existing: StoredExam? = if (editTargetId > 0) {
                        state.snapshot.exams.find { it.id == editTargetId }
                    } else null
                    ManualExamEditorSheet(
                        initialExam = existing,
                        defaultTerm = state.snapshot.profile.term,
                        onSave = { savedExam ->
                            model.saveExam(savedExam)
                            editingExamId = null
                        },
                        onDelete = existing?.let { ex ->
                            {
                                model.deleteExam(ex.id)
                                editingExamId = null
                            }
                        },
                        onDismiss = { editingExamId = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonalTopGlassBar(
    title: String,
    showDataControls: Boolean,
    padStyle: Boolean,
    model: GradeViewModel,
    backdrop: Backdrop,
    onCreateExam: () -> Unit,
    onImportSheet: () -> Unit,
    onOpenSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = model.state
    val profile = state.snapshot.profile
    val reducedMotion = LocalAppearance.current.reduceMotion
    val connected = state.connectedPlatforms
    val anyBound = connected.isNotEmpty()
    val boundLabel = when {
        state.xjySyncing -> "${state.syncingPlatform?.shortName ?: ""}同步中…"
        connected.size == 1 -> "已连 ${connected.single().shortName}"
        connected.size > 1 -> "已连 ${connected.size} 平台"
        else -> "连接查分平台"
    }

    val syncInteraction = remember { MutableInteractionSource() }
    val syncPressed by syncInteraction.collectIsPressedAsState()
    val syncScale by animateFloatAsState(
        targetValue = if (syncPressed && !reducedMotion) 0.92f else 1f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = 950f),
        label = "顶部同步按钮缩放",
    )

    Row(
        modifier = modifier.heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (padStyle) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        if (showDataControls) {
            Row(
                modifier = Modifier
                    .height(42.dp)
                    .clearLiquidGlass(
                        backdrop = backdrop,
                        shape = DesignShape.Pill,
                        cornerRadius = 21.dp,
                        blurRadius = 2.0.dp,
                        rimWidth = 12.dp,
                        tintAlphaLight = 0.08f,
                        tintAlphaDark = 0.14f,
                        elevation = 10.dp,
                    )
                    .clickable(onClick = onOpenSync)
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (anyBound) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (anyBound) Green else NumberAccent,
                )
                Text(
                    text = boundLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!padStyle) Spacer(Modifier.weight(1f))

            if (padStyle && profile.className.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clearLiquidGlass(
                            backdrop = backdrop,
                            shape = DesignShape.Pill,
                            cornerRadius = 17.dp,
                            blurRadius = 2.0.dp,
                            rimWidth = 10.dp,
                            tintAlphaLight = 0.07f,
                            tintAlphaDark = 0.12f,
                            elevation = 8.dp,
                        )
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = profile.className,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clearLiquidGlass(
                        backdrop = backdrop,
                        shape = CircleShape,
                        cornerRadius = 21.dp,
                        blurRadius = 2.0.dp,
                        rimWidth = 12.dp,
                        tintAlphaLight = 0.08f,
                        tintAlphaDark = 0.14f,
                        elevation = 10.dp,
                    )
                    .clickable(role = Role.Button, onClick = onImportSheet)
                    .semantics { contentDescription = "导入成绩单" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.TableView, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface)
            }

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clearLiquidGlass(
                        backdrop = backdrop,
                        shape = CircleShape,
                        cornerRadius = 21.dp,
                        blurRadius = 2.0.dp,
                        rimWidth = 12.dp,
                        tintAlphaLight = 0.08f,
                        tintAlphaDark = 0.14f,
                        elevation = 10.dp,
                    )
                    .clickable(role = Role.Button, onClick = onCreateExam)
                    .semantics { contentDescription = "新建考试" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
            }

            if (anyBound) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .graphicsLayer { scaleX = syncScale; scaleY = syncScale }
                        .clearLiquidGlass(
                            backdrop = backdrop,
                            shape = CircleShape,
                            cornerRadius = 21.dp,
                            blurRadius = 2.0.dp,
                            rimWidth = 12.dp,
                            tintAlphaLight = 0.08f,
                            tintAlphaDark = 0.14f,
                            elevation = 10.dp,
                        )
                        .clickable(
                            interactionSource = syncInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = model::syncAllConnectedPlatforms,
                        )
                        .semantics { contentDescription = "同步全部已连接平台" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun FloatingNavigation(
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: Backdrop,
    vertical: Boolean,
    modifier: Modifier,
) {
    val appearance = LocalAppearance.current
    val dark = appearance.dark
    val reducedMotion = appearance.reduceMotion
    val reducedTrans = appearance.reduceTransparency
    val haptic = LocalHapticFeedback.current
    val sizeMod = if (vertical) {
        Modifier.width(64.dp).height(272.dp)
    } else {
        Modifier.widthIn(max = 332.dp).fillMaxWidth().height(64.dp)
    }

    Box(
        modifier
            .then(sizeMod)
            .testTag(if (vertical) "navigation-rail" else "navigation-bar")
            .clearLiquidGlass(
                backdrop = backdrop,
                shape = DesignShape.Pill,
                cornerRadius = 32.dp,
                blurRadius = 2.2.dp,
                rimWidth = 17.dp,
                tintAlphaLight = 0.08f,
                tintAlphaDark = 0.13f,
                elevation = 14.dp,
            )
            .padding(5.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().selectableGroup()) {
            val count = navItems.size
            val slotSize = if (vertical) maxHeight / count else maxWidth / count
            val offset by animateDpAsState(
                targetValue = slotSize * selected,
                animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 420f),
                label = "液态水滴滑动透镜",
            )

            val dropletFill = when {
                reducedTrans && dark -> Brush.verticalGradient(listOf(Color(0xFF323236), Color(0xFF28282C)))
                reducedTrans -> Brush.verticalGradient(listOf(Color(0xFFEAEAEF), Color(0xFFE0E0E6)))
                dark -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)))
                else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.44f), Color.White.copy(alpha = 0.16f)))
            }
            val dropletRim = if (dark) {
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.56f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.26f)))
            } else {
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.98f), Color.Black.copy(alpha = 0.08f), Color.White.copy(alpha = 0.86f)))
            }
            val pillMod = if (vertical) {
                Modifier.offset(y = offset).fillMaxWidth().height(slotSize)
            } else {
                Modifier.offset(x = offset).width(slotSize).fillMaxHeight()
            }
            Box(
                pillMod
                    .padding(1.dp)
                    .then(
                        if (!reducedTrans) Modifier.shadow(
                            elevation = if (dark) 5.dp else 3.dp,
                            shape = DesignShape.Pill,
                            ambientColor = Color.Black.copy(alpha = if (dark) 0.36f else 0.10f),
                            spotColor = Color.Black.copy(alpha = if (dark) 0.44f else 0.12f),
                        ) else Modifier
                    )
                    .clip(DesignShape.Pill)
                    .background(dropletFill, DesignShape.Pill)
                    .border(0.95.dp, dropletRim, DesignShape.Pill),
            )

            if (vertical) {
                Column(Modifier.fillMaxSize()) {
                    navItems.forEachIndexed { index, item ->
                        NavigationIcon(
                            item = item,
                            active = selected == index,
                            onClick = {
                                if (selected != index && !reducedMotion) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            },
                            modifier = Modifier.weight(1f).fillMaxWidth().testTag("nav-$index"),
                        )
                    }
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    navItems.forEachIndexed { index, item ->
                        NavigationIcon(
                            item = item,
                            active = selected == index,
                            onClick = {
                                if (selected != index && !reducedMotion) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(index)
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight().testTag("nav-$index"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationIcon(item: NavItem, active: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalAppearance.current.reduceMotion
    val scale by animateFloatAsState(
        targetValue = when {
            pressed && !reduced -> 0.86f
            active && !reduced -> 1.06f
            else -> 1f
        },
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "导航图标缩放",
    )
    Box(
        modifier
            .clip(DesignShape.Pill)
            .selectable(active, interaction, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = item.label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            modifier = Modifier.size(23.dp).graphicsLayer { scaleX = scale; scaleY = scale },
            tint = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun PageHeader(title: String, trailing: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
        if (!trailing.isNullOrBlank()) {
            Text(trailing, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
