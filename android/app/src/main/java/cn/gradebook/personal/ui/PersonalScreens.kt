package cn.gradebook.personal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.BuildConfig
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@Composable
fun HomeScreen(
    model: GradeViewModel,
    onScores: () -> Unit,
    onAnalysis: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenSync: (SyncPlatform) -> Unit,
    onCreateExam: () -> Unit,
    onImportSheet: () -> Unit,
) {
    val state = model.state
    val data = state.data
    val exam = data?.exams?.find { it.id == state.examId } ?: data?.exams?.lastOrNull()
    val storedExam = state.currentStoredExam
    val layout = LocalPageLayout.current
    val statusTag = exam?.term?.takeIf { it.isNotBlank() } ?: state.classes.firstOrNull()?.term
    val activeGroup = if (exam != null && exam.hasGroup(state.scoreGroup)) state.scoreGroup else "total"
    val equipped = state.equippedAchievement
    val insights = remember(data, exam, activeGroup) {
        if (data != null && exam != null) data.studyHighlights(exam, 1, activeGroup) else null
    }
    val trend = remember(data, exam, activeGroup) {
        if (data == null || exam == null) emptyList() else {
            val comparePool = data.horizontalCompareExams()
            val index = comparePool.indexOfFirst { it.id == exam.id }.let { if (it >= 0) it else comparePool.lastIndex }
            val start = (index - 3).coerceIn(0, (comparePool.size - 6).coerceAtLeast(0))
            data.studySeries(comparePool.drop(start).take(6), 1, activeGroup)
        }
    }
    val filteredPartialCount = remember(data) {
        if (data != null && data.fullExams().isNotEmpty()) data.nonFullExamCount() else 0
    }
    fun analyze(subject: String? = null) {
        model.selectAnalysisSubject(subject)
        onAnalysis()
    }

    BentoAdaptivePage(
        tag = "home-screen",
        topChromeClearance = if (layout.rail) 60.dp else 56.dp,
        primaryWeight = 0.42f,
        compactHeader = { PageHeader("成绩概览", statusTag) },
        dualLeft = {
            if (data == null || exam == null || insights == null) {
                PersonalWelcomeCard(
                    onSync = onOpenSync,
                    onImportSheet = onImportSheet,
                    onCreate = onCreateExam,
                    onDemo = model::seedDemoData,
                )
            } else {
                HomeHeroSummary(
                    data = data,
                    exam = exam,
                    activeGroup = activeGroup,
                    equipped = equipped,
                    onSelectGroup = model::selectScoreGroup,
                    onOpenAchievements = onOpenAchievements,
                    summary = insights.summary,
                    onSelectExam = model::selectExam,
                    onRecap = model::openRecap,
                ) { model.selectExam(exam.id); onScores() }

                BentoCard(Modifier.weight(1f)) {
                    SectionTitle("最近考试", "查看全部", onScores)
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val list = data.exams.asReversed()
                        itemsIndexed(list, key = { _, row -> "pad-home-exam-${row.id}" }) { idx, row ->
                            val rowGroup = if (row.hasGroup(activeGroup)) activeGroup else "total"
                            InCardExamRow(row, data.groupRate(row, rowGroup)) { model.selectExam(row.id); onScores() }
                            if (idx < list.lastIndex) GlassDivider()
                        }
                    }
                }
            }
        },
        dualRight = {
            if (data != null && exam != null && insights != null) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PaperCard {
                        SectionTitle("${scoreGroupFullLabel(activeGroup)}趋势", "查看分析", { analyze() })
                        StudyTrendChart(trend, selectedExamId = exam.id, onExamClick = model::selectExam)
                        if (filteredPartialCount > 0) {
                            Text(
                                text = "横比仅纳入 ≥6 科全考，已过滤 $filteredPartialCount 场小测",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    HomeInsights(insights, ::analyze)
                    SubjectCard(
                        data = data,
                        exam = exam,
                        storedExam = storedExam,
                        groupKey = activeGroup,
                        onSubjectClick = null,
                    )
                }
            }
        },
        compactContent = {
            if (data == null || exam == null || insights == null) {
                item {
                    PersonalWelcomeCard(
                        onSync = onOpenSync,
                        onImportSheet = onImportSheet,
                        onCreate = onCreateExam,
                        onDemo = model::seedDemoData,
                    )
                }
            } else {
                item {
                    HomeHeroSummary(
                        data = data,
                        exam = exam,
                        activeGroup = activeGroup,
                        equipped = equipped,
                        onSelectGroup = model::selectScoreGroup,
                        onOpenAchievements = onOpenAchievements,
                        summary = insights.summary,
                        onSelectExam = model::selectExam,
                        onRecap = model::openRecap,
                    ) { model.selectExam(exam.id); onScores() }
                }
                item { HomeInsights(insights, ::analyze) }
                item {
                    PaperCard {
                        SectionTitle("${scoreGroupFullLabel(activeGroup)}趋势", "查看分析", { analyze() })
                        StudyTrendChart(trend, selectedExamId = exam.id, onExamClick = model::selectExam)
                        if (filteredPartialCount > 0) {
                            Text(
                                text = "横比仅纳入 ≥6 科全考，已过滤 $filteredPartialCount 场小测",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item { SectionTitle("最近考试", "查看全部", onScores) }
                items(data.exams.takeLast(3).asReversed(), key = { "home-exam-${it.id}" }) { row ->
                    val rowGroup = if (row.hasGroup(activeGroup)) activeGroup else "total"
                    ExamCard(row, data.groupRate(row, rowGroup)) { model.selectExam(row.id); onScores() }
                }
            }
        },
    )
}

@Composable
private fun PersonalWelcomeCard(
    onSync: (SyncPlatform) -> Unit,
    onImportSheet: () -> Unit,
    onCreate: () -> Unit,
    onDemo: () -> Unit,
) {
    HeroGlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(Icons.Rounded.AutoGraph, NumberAccent, 46)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("欢迎使用成绩册 · 个人版", style = MaterialTheme.typography.titleLarge)
                Text("支持查分平台同步、Excel/CSV 全班成绩单导入与离线手录，数据全部保存在本机", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        GlassDivider()
        Text("选择学校查分平台一键导入", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SyncPlatform.entries.take(2).forEach { p ->
                GlassPrimaryButton(p.displayName, onClick = { onSync(p) }, modifier = Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SyncPlatform.entries.drop(2).forEach { p ->
                GlassSecondaryButton(p.displayName, onClick = { onSync(p) }, modifier = Modifier.weight(1f))
            }
        }
        GlassDivider()
        GlassPrimaryButton("导入全班 / 历次成绩单（Excel · CSV · 粘贴）", onClick = onImportSheet, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassSecondaryButton("手动录入考试", onClick = onCreate, modifier = Modifier.weight(1f))
            GlassSecondaryButton("体验示例数据", onClick = onDemo, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun RecapEntry(onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.testTag("open-recap"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Rounded.AutoStories, null, Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text("回顾", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HomeHeroSummary(
    data: Dataset,
    exam: Exam,
    activeGroup: String,
    equipped: AchievementItem?,
    onSelectGroup: (String) -> Unit,
    onOpenAchievements: () -> Unit,
    summary: StudyPoint,
    onSelectExam: (Int) -> Unit,
    onRecap: () -> Unit,
    onScores: () -> Unit,
) {
    val rate = summary.rate
    val previous = summary.previousExam
    val delta = summary.rateChange
    val groupFull = exam.groupFull(activeGroup) ?: exam.full
    val studentGroup = data.students.firstOrNull()?.records?.get(exam.id)?.groupScore(exam, activeGroup)
    val groups = exam.availableGroups()

    HeroGlassCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(data.user.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                    if (equipped != null) {
                        EquippedAchievementBadge(equipped, compact = true, onClick = onOpenAchievements)
                    }
                }
                HomeExamPicker(data.exams, exam, onSelectExam)
            }
            RecapEntry(onRecap)
        }

        if (groups.size > 1) {
            ScoreGroupSelector(exam, activeGroup, onSelectGroup, fillWidth = true)
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "我的${scoreGroupFullLabel(activeGroup)}得分率",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = displayNumber(rate),
                        style = TabularStyle,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-2.0).sp,
                        color = NumberAccent,
                    )
                    if (rate != null) Text(
                        text = "%",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
                        color = NumberAccent.copy(alpha = 0.72f),
                    )
                }
                if (delta != null && previous != null && delta != 0.0) {
                    val up = delta >= 0
                    val tone = if (up) Green else CoralRed
                    Row(
                        modifier = Modifier
                            .clip(DesignShape.Pill)
                            .background(tone.copy(alpha = if (LocalAppearance.current.dark) 0.16f else 0.09f), DesignShape.Pill)
                            .border(0.7.dp, tone.copy(alpha = 0.22f), DesignShape.Pill)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (up) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = tone,
                        )
                        Text(
                            text = "较上场 ${changeText(delta)} 个百分点",
                            style = TabularStyle,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = tone,
                        )
                    }
                }
            }
            val classRate = summary.classRate
            if (rate != null && classRate != null) {
                val gap = rate - classRate
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ScoreRingGauge(
                        rate = rate,
                        size = 84.dp,
                        benchmark = classRate,
                        centerValue = changeText(gap),
                        centerLabel = "较班均",
                        centerColor = if (gap >= 0) Green else CoralRed,
                        modifier = Modifier.semantics {
                            contentDescription = "我的得分率 ${displayNumber(rate)}%，刻度线为同场班均 ${displayNumber(classRate)}%"
                        },
                    )
                    Text("班均 ${displayNumber(classRate)}%", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                ScoreRingGauge(
                    rate = rate,
                    size = 86.dp,
                    centerValue = displayNumber(studentGroup?.value, 2),
                    centerLabel = scoreGroupLabel(activeGroup),
                )
            }
        }

        GlassDivider()
        ScoreRankSummary(summary)
        GlassDivider()

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                modifier = Modifier.weight(1f),
                text = "满分 ${displayNumber(groupFull)} · ${exam.date.ifBlank { "日期未设置" }}",
                style = TabularStyle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .cleanSurface(shape = DesignShape.Pill, recessed = true)
                    .clickable(onClick = onScores)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("查看成绩", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun ScoreGroupSelector(
    exam: Exam,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    val groups = exam.availableGroups()
    if (groups.size <= 1) return
    Row(
        modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .testTag("score-group-selector")
            .clip(DesignShape.Pill)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        groups.forEach { key ->
            val active = key == selected
            Box(
                Modifier
                    .then(if (fillWidth) Modifier.weight(1f) else Modifier.widthIn(min = 60.dp))
                    .heightIn(min = 34.dp)
                    .clip(DesignShape.Pill)
                    .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(key) })
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = scoreGroupLabel(key),
                    fontSize = 12.sp,
                    maxLines = 1,
                    color = if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun InCardExamRow(exam: Exam, rate: Double?, selected: Boolean = false, onClick: () -> Unit) {
    val dark = LocalAppearance.current.dark
    val bg = if (selected) (if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)) else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DesignShape.Control)
            .background(bg, DesignShape.Control)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(Icons.Rounded.CalendarMonth, MaterialTheme.colorScheme.onSurfaceVariant, 36)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(exam.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${exam.date.ifBlank { "日期未设置" }} · ${exam.subjects.size} 科", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (rate == null) "待完善" else "${displayNumber(rate)}%",
                style = TabularStyle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = if (rate == null) MaterialTheme.colorScheme.onSurfaceVariant else NumberAccent,
            )
            Text("得分率", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExamCard(exam: Exam, rate: Double?, onClick: () -> Unit) {
    InteractiveGlassCard(onClick = onClick, contentPadding = PaddingValues(15.dp)) {
        IconTile(Icons.Rounded.CalendarMonth, MaterialTheme.colorScheme.onSurfaceVariant, 42)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(exam.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${exam.date.ifBlank { "日期未设置" }} · ${exam.subjects.size} 科", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = if (rate == null) "待完善" else "${displayNumber(rate)}%",
                style = TabularStyle,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (rate == null) MaterialTheme.colorScheme.onSurfaceVariant else NumberAccent,
            )
            Text("得分率", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ScoresScreen(
    model: GradeViewModel,
    onAnalyze: () -> Unit,
    onCreateExam: () -> Unit,
    onImportSheet: () -> Unit,
    onEditExam: (Int) -> Unit,
    onOpenSync: (SyncPlatform) -> Unit,
    onOpenPaper: (Int, String) -> Unit,
) {
    val state = model.state
    val data = state.data
    val exam = data?.exams?.find { it.id == state.examId }
    val storedExam = state.currentStoredExam
    val layout = LocalPageLayout.current
    val statusTag = exam?.term?.takeIf { it.isNotBlank() } ?: state.classes.firstOrNull()?.term
    val activeGroup = if (exam != null && exam.hasGroup(state.scoreGroup)) state.scoreGroup else "total"
    val groupFull = exam?.groupFull(activeGroup) ?: exam?.full ?: 0.0

    BentoAdaptivePage(
        tag = "scores-screen",
        topChromeClearance = if (layout.rail) 60.dp else 56.dp,
        primaryWeight = 0.42f,
        compactHeader = { PageHeader("成绩", statusTag) },
        dualTopStrip = if (data != null && exam != null) {
            {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        ExamPicker(exams = data.exams, exam = exam, onSelect = model::selectExam, tag = "scores-exam")
                    }
                    ScoreGroupSelector(exam, activeGroup, model::selectScoreGroup)
                }
            }
        } else null,
        dualLeft = {
            if (data == null || exam == null) {
                PersonalWelcomeCard(onSync = onOpenSync, onImportSheet = onImportSheet, onCreate = onCreateExam, onDemo = model::seedDemoData)
            } else {
                HeroGlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${exam.name} · ${scoreGroupFullLabel(activeGroup)}", style = MaterialTheme.typography.titleMedium)
                            val sourceTag = storedExam?.sourceLabel() ?: "手动录入"
                            Text("${exam.term} · ${exam.date.ifBlank { "日期未设置" }} · $sourceTag", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        ScoreRingGauge(
                            rate = data.groupRate(exam, activeGroup),
                            size = 66.dp,
                            centerValue = data.groupRate(exam, activeGroup)?.let { "${displayNumber(it, 0)}%" } ?: "—",
                        )
                    }
                    GlassDivider()
                    ScoreRankSummary(remember(data, exam, activeGroup) {
                        data.studySeries(listOf(exam), 1, activeGroup).single()
                    })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassSecondaryButton("编辑本场", onClick = { onEditExam(exam.id) }, modifier = Modifier.weight(1f))
                        if (storedExam != null && (storedExam.isRemoteSynced || storedExam.paperCachedSubjects.isNotEmpty())) {
                            val defaultSub = storedExam.paperCachedSubjects.firstOrNull() ?: exam.subjects.firstOrNull()?.key
                            if (defaultSub != null) {
                                GlassPrimaryButton("小题与答题卡", onClick = { onOpenPaper(exam.id, defaultSub) }, modifier = Modifier.weight(1.2f))
                            }
                        } else {
                            GlassPrimaryButton("导入成绩单", onClick = onImportSheet, modifier = Modifier.weight(1.1f))
                        }
                    }
                }
                BentoCard(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("全部考试", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill("${data.exams.size} 场")
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val list = data.exams.asReversed()
                        itemsIndexed(list, key = { _, e -> "pad-scores-exam-${e.id}" }) { idx, e ->
                            val eg = if (e.hasGroup(activeGroup)) activeGroup else "total"
                            InCardExamRow(e, data.groupRate(e, eg), selected = e.id == state.examId) { model.selectExam(e.id) }
                            if (idx < list.lastIndex) GlassDivider()
                        }
                    }
                }
            }
        },
        dualRight = {
            if (data != null && exam != null) {
                ScrollableSubjectCard(
                    data = data,
                    exam = exam,
                    storedExam = storedExam,
                    groupKey = activeGroup,
                    title = if (activeGroup == "total") "学科表现（点科目查看小题）" else "${scoreGroupLabel(activeGroup)}学科表现",
                    showRadar = true,
                    onSubjectClick = { sub -> onOpenPaper(exam.id, sub.key) },
                    modifier = Modifier.weight(1f),
                )
                GlassSecondaryButton(
                    text = "查看完整分析",
                    onClick = onAnalyze,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                )
            }
        },
        compactContent = {
            if (data == null || exam == null) {
                item {
                    PersonalWelcomeCard(onSync = onOpenSync, onImportSheet = onImportSheet, onCreate = onCreateExam, onDemo = model::seedDemoData)
                }
            } else {
                item {
                    HeroGlassCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExamPicker(
                                exams = data.exams,
                                exam = exam,
                                onSelect = model::selectExam,
                                modifier = Modifier.weight(1f),
                                tag = "scores-exam",
                                suffix = scoreGroupFullLabel(activeGroup),
                            )
                            Pill("${exam.groupSubjects(activeGroup).size} 科")
                        }
                        val sourceTag = storedExam?.sourceLabel() ?: "手动录入"
                        Text("${exam.term} · ${exam.date.ifBlank { "日期未设置" }} · $sourceTag", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        if (exam.availableGroups().size > 1) {
                            ScoreGroupSelector(exam, activeGroup, model::selectScoreGroup, fillWidth = true)
                        }
                        val point = remember(data, exam, activeGroup) {
                            data.studySeries(listOf(exam), 1, activeGroup).single()
                        }
                        ScoreRankSummary(point)
                        Text(
                            text = "满分 ${displayNumber(groupFull)}  ·  " + (point.rate?.let { "得分率 ${displayNumber(it)}%" } ?: "成绩未齐"),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassSecondaryButton("编辑本场", onClick = { onEditExam(exam.id) }, modifier = Modifier.weight(1f))
                            if (storedExam != null && (storedExam.isRemoteSynced || storedExam.paperCachedSubjects.isNotEmpty())) {
                                val defaultSub = storedExam.paperCachedSubjects.firstOrNull() ?: exam.subjects.firstOrNull()?.key
                                if (defaultSub != null) {
                                    GlassPrimaryButton("小题与答题卡", onClick = { onOpenPaper(exam.id, defaultSub) }, modifier = Modifier.weight(1.2f))
                                }
                            } else {
                                GlassPrimaryButton("导入成绩单", onClick = onImportSheet, modifier = Modifier.weight(1.1f))
                            }
                        }
                    }
                }
                item {
                    SubjectCard(
                        data = data,
                        exam = exam,
                        storedExam = storedExam,
                        groupKey = activeGroup,
                        onSubjectClick = { sub -> onOpenPaper(exam.id, sub.key) },
                    )
                }
                item {
                    GlassSecondaryButton(
                        text = "查看完整分析",
                        onClick = onAnalyze,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                    )
                }
            }
        },
    )
}

@Composable
internal fun SubjectBarItem(data: Dataset, exam: Exam, subject: Subject, studentId: Int?) {
    SubjectBarItem(data = data, exam = exam, storedExam = null, subject = subject, onClick = null)
}

@Composable
internal fun SubjectBarItem(
    data: Dataset,
    exam: Exam,
    storedExam: StoredExam?,
    subject: Subject,
    onClick: (() -> Unit)? = null,
) {
    val index = exam.subjects.indexOf(subject).coerceAtLeast(0)
    val value = data.subjectAverage(exam, subject, 1)
    val color = SubjectColors[index % SubjectColors.size]
    val pct = value?.let { if (subject.full > 0) it / subject.full * 100.0 else null }
    val avg = data.averages[exam.id]?.get(subject.key)?.takeIf { it.count >= 2 }?.average
    val benchmarkPct = if (avg != null && subject.full > 0) avg / subject.full * 100.0 else null
    val diff = if (value != null && avg != null) value - avg else null
    val subStored = storedExam?.subjects?.find { it.key == subject.key }
    val canOpenPaper = onClick != null && storedExam != null && (
        subject.key in storedExam.paperCachedSubjects ||
            (storedExam.isRemoteSynced && subStored?.remotePaperId?.isNotBlank() == true)
        )

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(DesignShape.Control)
            .then(if (canOpenPaper) Modifier.clickable(onClick = onClick!!) else Modifier)
            .padding(vertical = 4.dp, horizontal = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Text(subject.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 9.dp))
            if (canOpenPaper) {
                Text(
                    text = if (subject.key in storedExam!!.paperCachedSubjects) "小题已存" else "查小题",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = NumberAccent,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Text(value?.scoreInputText() ?: "—", style = TabularStyle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = NumberAccent)
            Text(" / ${displayNumber(subject.full)}", style = TabularStyle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (pct != null) {
                Text("  ${displayNumber(pct, 0)}%", style = TabularStyle, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ProgressBar(value = pct, color = color, benchmark = benchmarkPct)
        val rankNote = listOfNotNull(
            subStored?.classRank?.let { "班排 $it" },
            subStored?.gradeRank?.let { "年排 $it" },
            subStored?.academicGrade?.takeIf(String::isNotBlank)?.let { "等级 $it" },
        ).joinToString(" · ")
        if (avg != null || rankNote.isNotBlank()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = listOfNotNull(
                        avg?.let { "同场班均 ${displayNumber(it)}" },
                        rankNote.takeIf(String::isNotBlank),
                    ).joinToString(" · "),
                    style = TabularStyle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (diff != null) {
                    val up = diff >= 0
                    Text(
                        text = "较班均 ${if (up) "+" else "−"}${displayNumber(abs(diff))}",
                        style = TabularStyle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (up) Green else CoralRed,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SubjectRadarOverview(data: Dataset, exam: Exam, studentId: Int?, groupKey: String = "total") {
    SubjectRadarOverview(data = data, exam = exam, groupKey = groupKey)
}

@Composable
internal fun SubjectRadarOverview(data: Dataset, exam: Exam, groupKey: String = "total") {
    val scopedSubjects = exam.groupSubjects(groupKey)
    val entries = scopedSubjects.map { subject ->
        val score = data.subjectAverage(exam, subject, 1)
        val pct = score?.let { if (subject.full > 0) it / subject.full * 100.0 else null }
        val avg = data.averages[exam.id]?.get(subject.key)?.takeIf { it.count >= 2 }?.average
        val benchPct = if (avg != null && subject.full > 0) avg / subject.full * 100.0 else null
        Triple(subject.name, pct, benchPct)
    }
    val valid = entries.mapNotNull { (n, p, _) -> p?.let { n to it } }
    val best = valid.maxByOrNull { it.second }
    val weakest = valid.minByOrNull { it.second }
    val avgPct = valid.takeIf { it.isNotEmpty() }?.map { it.second }?.average()

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        SubjectRadarChart(
            labels = entries.map { it.first },
            values = entries.map { it.second },
            benchmarks = entries.map { it.third },
            modifier = Modifier.size(146.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RadarInsightRow("优势学科", best?.first ?: "—", best?.let { "${displayNumber(it.second)}%" } ?: "—", Green)
            RadarInsightRow("待提升", weakest?.first ?: "—", weakest?.let { "${displayNumber(it.second)}%" } ?: "—", CoralRed)
            RadarInsightRow("学科均率", if (entries.any { it.third != null }) "虚线为班均" else "${scopedSubjects.size} 科均值", avgPct?.let { "${displayNumber(it)}%" } ?: "—", MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun RadarInsightRow(title: String, name: String, value: String, tone: Color) {
    val dark = LocalAppearance.current.dark
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DesignShape.Control)
            .background(if (dark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.03f), DesignShape.Control)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(value, style = TabularStyle, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = tone)
    }
}

@Composable
fun ScrollableSubjectCard(
    data: Dataset,
    exam: Exam,
    storedExam: StoredExam?,
    groupKey: String = "total",
    title: String = "学科表现",
    showRadar: Boolean = false,
    onSubjectClick: ((Subject) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val scopedSubjects = exam.groupSubjects(groupKey)
    BentoCard(modifier) {
        SectionTitle(title)
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showRadar && scopedSubjects.size >= 3) {
                item(key = "radar-${exam.id}-$groupKey") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SubjectRadarOverview(data, exam, groupKey)
                        GlassDivider()
                    }
                }
            }
            items(scopedSubjects, key = { "sub-scroll-${exam.id}-$groupKey-${it.key}" }) { subject ->
                SubjectBarItem(
                    data = data,
                    exam = exam,
                    storedExam = storedExam,
                    subject = subject,
                    onClick = onSubjectClick?.let { fn -> { fn(subject) } },
                )
            }
        }
    }
}

@Composable
fun SubjectCard(
    data: Dataset,
    exam: Exam,
    storedExam: StoredExam?,
    groupKey: String = "total",
    onSubjectClick: ((Subject) -> Unit)? = null,
) {
    val scopedSubjects = exam.groupSubjects(groupKey)
    val hasPaperCapable = storedExam != null && (storedExam.isRemoteSynced || storedExam.paperCachedSubjects.isNotEmpty())
    PaperCard {
        SectionTitle(if (groupKey == "total") "学科表现" else "${scoreGroupLabel(groupKey)}学科表现")
        Text(
            text = if (hasPaperCapable && onSubjectClick != null) "成绩 / 满分 · 竖线为同场班均 · 点击科目查看小题与答题卡" else "成绩 / 满分 · 竖线为同场班均",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        scopedSubjects.forEach { subject ->
            SubjectBarItem(
                data = data,
                exam = exam,
                storedExam = storedExam,
                subject = subject,
                onClick = onSubjectClick?.let { fn -> { fn(subject) } },
            )
        }
    }
}

@Composable
fun ProfileScreen(
    model: GradeViewModel,
    onOpenAppearance: () -> Unit,
    onOpenAchievements: () -> Unit,
    onOpenSync: (SyncPlatform) -> Unit,
    onCreateExam: () -> Unit,
    onImportSheet: () -> Unit,
) {
    val state = model.state
    val profile = state.snapshot.profile
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layout = LocalPageLayout.current
    val dark = LocalAppearance.current.dark
    val equipped = state.equippedAchievement

    var showProfileEditor by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = model.buildExportBackupJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                    }
                }.onSuccess {
                    model.refresh()
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (!raw.isNullOrBlank()) {
                    pendingImportJson = raw
                }
            }
        }
    }

    val latestRank = remember(state.data) {
        val student = state.data?.students?.firstOrNull()
        state.data?.exams?.asReversed()?.firstNotNullOfOrNull { e -> student?.records?.get(e.id)?.total?.classRank }
    }
    val connectedPlatforms = state.connectedPlatforms
    val syncSubtitle = remember(connectedPlatforms) {
        if (connectedPlatforms.isEmpty()) "支持新教育 / 好分数 / 智学网 / 七天网络"
        else "已连接：${connectedPlatforms.joinToString("、") { it.displayName }}"
    }

    val profileHeader: @Composable () -> Unit = {
        HeroGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { showProfileEditor = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MonochromeAvatar(profile.name.take(1).ifBlank { "我" }, size = 56, prominent = true)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(profile.name, style = MaterialTheme.typography.titleLarge)
                        if (equipped != null) {
                            EquippedAchievementBadge(equipped, compact = false, onClick = onOpenAchievements)
                        }
                    }
                    val orgText = listOf(profile.school, profile.className).filter(String::isNotBlank).joinToString(" · ")
                    Text(orgText.ifBlank { "点击编辑个人档案" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Rounded.Edit, "编辑个人资料", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            GlassDivider()
            Row {
                Metric(state.data?.exams?.size?.toString() ?: "0", "考试记录", Modifier.weight(1f), "场")
                Metric("${state.myAchievements?.unlocked ?: 0}", "已获成就", Modifier.weight(1f), "枚")
                Metric(latestRank?.toString() ?: "—", "最近班排", Modifier.weight(1f), if (latestRank != null) "名" else "")
            }
        }
    }

    val xjyCard: @Composable () -> Unit = {
        PaperCard {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onOpenSync(connectedPlatforms.firstOrNull() ?: SyncPlatform.XINJIAOYU) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTile(
                    if (connectedPlatforms.isNotEmpty()) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                    if (connectedPlatforms.isNotEmpty()) Green else NumberAccent,
                    42,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("多平台查分同步", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(syncSubtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SyncPlatform.entries.forEach { p ->
                    val linked = state.isPlatformConnected(p)
                    Row(
                        modifier = Modifier
                            .clip(DesignShape.Pill)
                            .background(if (linked) Green.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant)
                            .border(0.75.dp, if (linked) Green.copy(alpha = 0.4f) else Color.Transparent, DesignShape.Pill)
                            .clickable { onOpenSync(p) }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (linked) Green else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)))
                        Text(p.displayName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (linked) Green else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    val settingsCard: @Composable () -> Unit = {
        val updateBadge = when {
            state.checkingUpdate -> "检查中…"
            state.availableUpdate != null -> "发现 v${state.availableUpdate.versionName}"
            else -> "v${BuildConfig.VERSION_NAME}"
        }
        PaperCard {
            SectionTitle("功能与数据管理")
            SettingRow(
                icon = Icons.Rounded.TableView,
                label = "导入全班 / 历次成绩单",
                value = ".xlsx / .csv / 粘贴",
                onClick = onImportSheet,
            )
            GlassDivider()
            SettingRow(
                icon = Icons.Rounded.AddCircleOutline,
                label = "手动录入新考试",
                onClick = onCreateExam,
            )
            GlassDivider()
            SettingRow(
                icon = Icons.Rounded.AutoStories,
                label = "考试回顾与学年回顾",
                onClick = model::openRecap,
            )
            GlassDivider()
            SettingRow(
                icon = Icons.Rounded.UploadFile,
                label = "导出本地 JSON 备份",
                onClick = {
                    val fileName = "gradebook-personal-${LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)}.json"
                    exportLauncher.launch(fileName)
                },
            )
            GlassDivider()
            SettingRow(
                icon = Icons.Rounded.Download,
                label = "从 JSON 备份恢复 / 合并",
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            )
            GlassDivider()
            SettingRow(
                icon = Icons.Rounded.Contrast,
                label = "外观与玻璃效果",
                value = when (model.theme) { "dark" -> "深色"; "light" -> "浅色"; else -> "跟随系统" },
                onClick = onOpenAppearance,
            )
            GlassDivider()
            SettingRow(
                icon = Icons.Rounded.SystemUpdate,
                label = "检查更新",
                value = updateBadge,
                onClick = model::openUpdateDialog,
            )
            GlassDivider()
            SettingRow(
                icon = Icons.AutoMirrored.Rounded.HelpOutline,
                label = "使用指引",
                onClick = { model.openGuide(GuideMode.FRESH_INSTALL) },
            )
            if (state.snapshot.exams.isEmpty()) {
                GlassDivider()
                SettingRow(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "导入 3 场示例考试体验",
                    onClick = model::seedDemoData,
                )
            }
        }
    }

    BentoAdaptivePage(
        tag = "profile-screen",
        topChromeClearance = if (layout.rail) 60.dp else 10.dp,
        primaryWeight = 0.46f,
        compactHeader = { PageHeader("我的") },
        dualLeft = {
            profileHeader()
            AchievementEntryCard(
                archive = state.myAchievements,
                classOverview = null,
                equipped = equipped,
                onClick = onOpenAchievements,
            )
            val data = state.data
            val comparePool = data?.horizontalCompareExams().orEmpty()
            val recent = comparePool.takeLast(6)
            val recentRates = recent.map { data?.rate(it) }
            val allRates = comparePool.mapNotNull { data?.rate(it) }
            val subjectCount = comparePool.flatMap { it.subjects }.distinctBy { it.key }.size
            BentoCard(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("个人学业快照", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Pill(if (allRates.isNotEmpty()) "均率 ${displayNumber(allRates.average())}%" else "暂无数据")
                }
                StatMiniStrip(
                    listOf(
                        "最近" to (allRates.lastOrNull()?.let { "${displayNumber(it)}%" } ?: "—"),
                        "最高" to (allRates.maxOrNull()?.let { "${displayNumber(it)}%" } ?: "—"),
                        "学科" to "$subjectCount 科",
                        "场次" to "${data?.exams?.size ?: 0} 场",
                    ),
                )
                if (recent.isNotEmpty()) {
                    MiniExamBarChart(
                        labels = recent.map { it.short },
                        values = recentRates,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                } else {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("暂无考试趋势数据", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                GlassDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("成绩册·个人版 v${BuildConfig.VERSION_NAME}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("纯本地单机存储", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        dualRight = {
            xjyCard()
            settingsCard()
            if (state.snapshot.exams.isNotEmpty()) {
                GlassSecondaryButton(
                    text = "清空本地考试记录",
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    tint = CoralRed,
                )
            }
        },
        compactContent = {
            item { profileHeader() }
            item { xjyCard() }
            item {
                AchievementEntryCard(
                    archive = state.myAchievements,
                    classOverview = null,
                    equipped = equipped,
                    onClick = onOpenAchievements,
                )
            }
            item { settingsCard() }
            item {
                PaperCard {
                    SectionTitle("关于成绩册·个人版")
                    Text("版本 ${BuildConfig.VERSION_NAME} · 离线单机架构，数据 100% 保存在本机。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (state.snapshot.exams.isNotEmpty()) {
                item {
                    GlassSecondaryButton(
                        text = "清空本地考试记录",
                        onClick = { confirmClear = true },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        tint = CoralRed,
                    )
                }
            }
        },
    )

    if (showProfileEditor) {
        ProfileEditDialog(
            initial = profile,
            onSave = { updated -> showProfileEditor = false; model.updateProfile(updated) },
            onDismiss = { showProfileEditor = false },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = if (dark) Color(0xFF23252B) else Color.White,
            shape = DesignShape.Card,
            title = { Text("清空全部本地考试记录？") },
            text = { Text("建议先导出 JSON 备份再清空。此操作不会影响新教育平台上的原始数据。") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; model.clearAllData() }) {
                    Text("确认清空", color = CoralRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }

    pendingImportJson?.let { raw ->
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            containerColor = if (dark) Color(0xFF23252B) else Color.White,
            shape = DesignShape.Card,
            title = { Text("如何导入备份文件？") },
            text = { Text("选择「合并导入」会在现有考试基础上追加去重；选择「完全替换」会覆盖当前本机全部成绩。") },
            confirmButton = {
                TextButton(onClick = { pendingImportJson = null; model.importBackupJson(raw, replaceAll = false) }) {
                    Text("合并导入", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingImportJson = null; model.importBackupJson(raw, replaceAll = true) }) {
                        Text("完全替换", color = CoralRed)
                    }
                    TextButton(onClick = { pendingImportJson = null }) { Text("取消") }
                }
            },
        )
    }
}

@Composable
private fun ProfileEditDialog(
    initial: PersonalProfile,
    onSave: (PersonalProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    val dark = LocalAppearance.current.dark
    var name by remember { mutableStateOf(initial.name) }
    var school by remember { mutableStateOf(initial.school) }
    var className by remember { mutableStateOf(initial.className) }
    var grade by remember { mutableStateOf(initial.grade) }
    var sno by remember { mutableStateOf(initial.studentNo) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (dark) Color(0xFF23252B) else Color.White,
        shape = DesignShape.Card,
        title = { Text("编辑个人档案") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("姓名 / 昵称") }, singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors())
                OutlinedTextField(value = school, onValueChange = { school = it }, label = { Text("学校（可选）") }, singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors())
                OutlinedTextField(value = className, onValueChange = { className = it }, label = { Text("班级（可选）") }, singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = grade, onValueChange = { grade = it }, modifier = Modifier.weight(1f), label = { Text("年级") }, singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors())
                    OutlinedTextField(value = sno, onValueChange = { sno = it }, modifier = Modifier.weight(1f), label = { Text("学号") }, singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors())
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim().ifBlank { "我的成绩册" },
                            school = school.trim(),
                            className = className.trim(),
                            grade = grade.trim(),
                            studentNo = sno.trim(),
                        ),
                    )
                },
            ) { Text("保存", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun MonochromeAvatar(initial: String, size: Int = 44, prominent: Boolean = false) {
    val dark = LocalAppearance.current.dark
    val bg = when {
        prominent && dark -> Color(0xFF32343C)
        prominent -> Color(0xFFFFFFFF)
        dark -> Color(0xFF2B2D34)
        else -> Color(0xFFF2F2F6)
    }
    val fg = MaterialTheme.colorScheme.onSurface
    val rim = if (dark) Color.White.copy(alpha = if (prominent) 0.24f else 0.12f) else Color.Black.copy(alpha = if (prominent) 0.07f else 0.05f)
    Box(
        modifier = Modifier
            .size(size.dp)
            .then(
                if (prominent) Modifier.shadow(
                    elevation = if (dark) 8.dp else 6.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (dark) 0.38f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (dark) 0.46f else 0.15f),
                ) else Modifier
            )
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(0.85.dp, rim, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = initial, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}

@Composable
private fun SettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DesignShape.Control)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon, MaterialTheme.colorScheme.onSurfaceVariant, 36)
        Text(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        if (value != null) Text(value, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
