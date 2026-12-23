package cn.gradebook.personal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.PeopleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.*
import kotlin.math.abs
import kotlin.math.ceil

private val metrics = linkedMapOf(
    "rate" to "得分率",
    "score" to "分数",
    "classRank" to "班排",
    "gradeRank" to "年排",
)

private fun StudyPoint.valueFor(metric: String) = when (metric) {
    "score" -> score
    "classRank" -> classRank?.toDouble()
    "gradeRank" -> gradeRank?.toDouble()
    else -> rate
}

private fun StudyPoint.benchmarkFor(metric: String) = when (metric) {
    "score" -> classAverage
    "rate" -> classRate
    else -> null
}

private fun metricText(value: Double?, metric: String): String = when {
    value == null -> "—"
    metric == "rate" -> "${displayNumber(value)}%"
    metric == "score" -> displayNumber(value, 2)
    else -> "第 ${value.toInt()} 名"
}

private fun StudyPoint.deltaFor(metric: String) = when (metric) {
    "score" -> scoreChange
    "classRank" -> classRankChange?.toDouble()
    "gradeRank" -> gradeRankChange?.toDouble()
    else -> rateChange
}

private fun changeText(change: Double, metric: String): String {
    val direction = when {
        change > 0 -> "上升"
        change < 0 -> "下降"
        else -> return "持平"
    }
    val unit = when (metric) {
        "rate" -> "个百分点"
        "score" -> "分"
        else -> "名"
    }
    return "$direction ${displayNumber(abs(change), 2).trimDecimal()} $unit"
}

/** 排名越靠前绘制位置越高。每条线单独判断断点，保留本人缺考时可用的班均数据。 */
@Composable
fun StudyTrendChart(
    points: List<StudyPoint>,
    modifier: Modifier = Modifier,
    metric: String = "rate",
    selectedExamId: Int? = null,
    onExamClick: ((Int) -> Unit)? = null,
) {
    val primary = TrendColor
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val ranking = metric == "classRank" || metric == "gradeRank"
    val values = points.map { it.valueFor(metric) }
    val references = points.map { it.benchmarkFor(metric) }
    val showClass = references.any { it != null }
    val peak = (values + references).filterNotNull().maxOrNull()
    val bottom = when {
        ranking -> 1.0 + 2 * ceil(((peak ?: 3.0) - 1.0) / 2).coerceAtLeast(1.0)
        else -> 0.0
    }
    val top = when {
        ranking -> 1.0
        metric == "rate" -> 100.0
        else -> ceil((points.mapNotNull { it.full }.maxOrNull() ?: peak ?: 1.0) / 2).coerceAtLeast(1.0) * 2
    }
    Column(modifier.fillMaxWidth().height(184.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (peak == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("当前范围暂无${metrics[metric]}记录", color = secondary, fontSize = 13.sp)
            }
            return@Column
        }
        if (showClass) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.size(18.dp, 3.dp)) {
                    drawLine(primary, Offset.Zero, Offset(size.width, 0f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
                Text("个人${metrics[metric]}", color = primary, fontSize = 11.sp)
                Spacer(Modifier.width(6.dp))
                Canvas(Modifier.size(18.dp, 3.dp)) {
                    drawLine(secondary, Offset.Zero, Offset(size.width, 0f), strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                }
                Text("同场班均", color = secondary, fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Column(
                Modifier.fillMaxHeight().padding(end = 5.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                listOf(top, (top + bottom) / 2, bottom).forEach {
                    Text(it.toInt().toString() + if (metric == "rate") "%" else "",
                        style = TabularStyle, fontSize = 11.sp, color = secondary)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val width = maxOf(maxWidth, (points.size * 62).dp)
                val scroll = rememberScrollState()
                val selected = points.indexOfFirst { it.exam.id == selectedExamId }
                val density = LocalDensity.current
                val viewportWidth = maxWidth
                LaunchedEffect(selected, width, viewportWidth, points.size) {
                    if (selected >= 0) {
                        val offset = (width * ((selected + 0.5f) / points.size)) - viewportWidth / 2
                        scroll.scrollTo(with(density) { offset.roundToPx() }.coerceAtLeast(0))
                    } else {
                        scroll.scrollTo(scroll.maxValue)
                    }
                }
                Box(Modifier.fillMaxSize().horizontalScroll(scroll)) {
                    Box(Modifier.width(width).fillMaxHeight()) {
                        Canvas(Modifier.fillMaxSize().padding(top = 10.dp, bottom = 42.dp)) {
                            val step = size.width / points.size
                            val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                            for (i in 0..2) {
                                val y = size.height * i / 2f
                                drawLine(grid, Offset(0f, y), Offset(size.width, y), 0.75.dp.toPx())
                            }
                            fun line(series: List<Double?>, color: Color, dashed: Boolean) {
                                var previous: Offset? = null
                                series.forEachIndexed { i, value ->
                                    val dot = value?.let {
                                        val fraction = ((it - bottom) / (top - bottom)).coerceIn(0.0, 1.0)
                                        Offset((i + .5f) * step, size.height * (1f - fraction.toFloat()))
                                    }
                                    val from = previous
                                    val point = points[i]
                                    if (from != null && dot != null && point.comparable &&
                                        (metric != "score" || point.full == points[i - 1].full)) {
                                        if (!dashed) {
                                            val area = Path().apply {
                                                moveTo(from.x, size.height)
                                                lineTo(from.x, from.y)
                                                lineTo(dot.x, dot.y)
                                                lineTo(dot.x, size.height)
                                                close()
                                            }
                                            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = .14f), Color.Transparent)))
                                        }
                                        drawLine(color, from, dot, if (dashed) 1.5.dp.toPx() else 2.4.dp.toPx(),
                                            cap = StrokeCap.Round, pathEffect = if (dashed) dash else null)
                                    }
                                    if (dot != null) {
                                        if (!dashed && i == selected) drawCircle(color.copy(alpha = .18f), 9.dp.toPx(), dot)
                                        drawCircle(surface, 4.dp.toPx(), dot)
                                        drawCircle(color, if (dashed) 2.dp.toPx() else 3.dp.toPx(), dot)
                                    }
                                    previous = dot
                                }
                            }
                            if (showClass) line(references, secondary, true)
                            line(values, primary, false)
                        }
                        Row(Modifier.fillMaxSize()) {
                            points.forEachIndexed { i, p ->
                                val text = p.exam.name + " " + metricText(values[i], metric) +
                                    if (showClass) " 班均 " + metricText(references[i], metric) else ""
                                Box(
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                        .semantics { contentDescription = text }
                                        .then(if (onExamClick == null) Modifier else Modifier.clickable { onExamClick(p.exam.id) }),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Text(p.exam.short, Modifier.padding(horizontal = 3.dp, vertical = 5.dp), fontSize = 11.sp,
                                        color = if (selected == i) primary else secondary,
                                        fontWeight = if (selected == i) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisMenu(
    label: String,
    icon: ImageVector,
    entries: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 46.dp).cleanSurface(shape = DesignShape.Control)
                .clickable { open = true }.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(17.dp), tint = NumberAccent)
            Text(
                label,
                Modifier.weight(1f).marqueeTitle(),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp))
        }
        DropdownMenu(
            expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 360.dp),
            shape = DesignShape.Control, containerColor = MaterialTheme.colorScheme.surface,
        ) {
            entries.forEach { (key, title) ->
                DropdownMenuItem(
                    text = { Text(title, fontWeight = if (key == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; onSelect(key) },
                )
            }
        }
    }
}

@Composable
fun AnalysisScreen(model: GradeViewModel) {
    val state = model.state
    val data = state.data
    val exam = data?.exams?.find { it.id == state.examId }
    val layout = LocalPageLayout.current
    val clearance = if (layout.rail) 60.dp else 56.dp
    val header: @Composable () -> Unit = {
        PageHeader("成绩分析", state.classes.find { it.id == state.classId }?.term)
    }
    if (data == null || exam == null) {
        val empty: @Composable () -> Unit = {
            if (state.error != null) ErrorCard(state.error, model::refresh)
            else EmptyCard(if (state.loading) "正在加载…" else "暂无考试记录")
        }
        BentoAdaptivePage("analysis-screen", clearance, compactHeader = header,
            dualLeft = { empty() }, dualRight = {}, compactContent = { item { empty() } })
        return
    }
    val student = data.students.find { it.id == state.studentId }
    val wholeClass = data.user.isTeacher && student == null
    val scopes = remember(data.exams, data.classes) { data.studyScopes() }
    var scopeKey by rememberSaveable(state.classId) { mutableStateOf("all") }
    val scope = scopes.find { it.key == scopeKey }
        ?: scopes.first { it.key == "all" }
    LaunchedEffect(scope.key) { scopeKey = scope.key }
    val exams = scope.exams
    val displayExam = exams.find { it.id == exam.id } ?: exams.last()
    val group = state.scoreGroup.takeIf(displayExam::hasGroup) ?: "total"
    val matrix = remember(data, exams, student?.id, group) {
        data.studyHeatmap(exams, student?.id, group)
    }
    val subject = matrix.find { it.subject.key == state.analysisSubject }
    val subjectLabel = subject?.subject?.name ?: scoreGroupLabel(group)
    val series = remember(data, exams, student?.id, group, subject) {
        subject?.points ?: data.studySeries(exams, student?.id, group)
    }
    var metricKey by rememberSaveable(state.classId, wholeClass) { mutableStateOf("rate") }
    val metric = if (wholeClass && metricKey !in listOf("rate", "score")) "rate" else metricKey
    val current = series.find { it.exam.id == displayExam.id } ?: series.last()
    val filteredPartialCount = remember(data, scope.key) {
        if (!scope.key.startsWith("exam:") && data.fullExams().isNotEmpty()) data.nonFullExamCount() else 0
    }
    val title = when {
        wholeClass -> "班级均分"
        data.user.isTeacher -> student?.name ?: "个人"
        else -> "个人"
    }
    val filters: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnalysisMenu(
                scope.label, Icons.Rounded.DateRange,
                scopes.map { it.key to it.label }, scope.key,
                onSelect = { key ->
                    val range = scopes.first { it.key == key }
                    scopeKey = key
                    if (range.exams.none { it.id == exam.id }) range.exams.lastOrNull()?.let { model.selectExam(it.id) }
                },
                modifier = Modifier.weight(1f).testTag("analysis-scope"),
            )
            if (data.user.isTeacher) {
                AnalysisMenu(
                    student?.name ?: "全班概览", Icons.Rounded.PeopleOutline,
                    listOf("all" to "全班概览") + data.students.map { it.id.toString() to "${it.name} · ${it.sno}" },
                    student?.id?.toString() ?: "all",
                    onSelect = { model.selectStudent(it.toIntOrNull()) },
                    modifier = Modifier.weight(1f).testTag("analysis-student"),
                )
            }
        }
    }
    val trend: LazyListScope.() -> Unit = {
        if (state.error != null) item { ErrorCard(state.error, model::refresh) }
        item {
            PaperCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("$title · ${subjectLabel}趋势", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Pill("${exams.size} 场")
                }
                val groups = displayExam.availableGroups()
                val filtersState = rememberLazyListState()
                val activeIndex = if (subject == null) groups.indexOf(group) else groups.size + matrix.indexOf(subject)
                LaunchedEffect(activeIndex) {
                    if (filtersState.layoutInfo.visibleItemsInfo.none { it.index == activeIndex }) {
                        filtersState.scrollToItem((activeIndex - 1).coerceAtLeast(0))
                    }
                }
                LazyRow(state = filtersState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(groups) { key ->
                        GlassFilterPill(scoreGroupLabel(key), selected = subject == null && group == key,
                            onClick = { model.selectScoreGroup(key) })
                    }
                    items(matrix) { row ->
                        GlassFilterPill(row.subject.name, selected = subject?.subject?.key == row.subject.key,
                            onClick = { model.selectAnalysisSubject(row.subject.key) })
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clip(DesignShape.Pill).background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(3.dp),
                ) {
                    metrics.keys.take(if (wholeClass) 2 else 4).forEach { key ->
                        val active = metric == key
                        Box(
                            Modifier.weight(1f).heightIn(min = 36.dp).clip(DesignShape.Pill)
                                .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable { metricKey = key }.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(metrics.getValue(key), fontSize = 12.sp,
                                color = if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
                StudyTrendChart(series, metric = metric, selectedExamId = displayExam.id, onExamClick = model::selectExam)
                TrendSummary(series, current, metric)
                if (filteredPartialCount > 0) {
                    Text(
                        text = "横向对比仅纳入 ≥6 科全考（九科 / 文理六科等），已自动过滤 $filteredPartialCount 场小测；可在上方范围菜单单选查看小测。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
    val evidence: LazyListScope.() -> Unit = {
        if (matrix.isNotEmpty()) item {
            Heatmap(matrix, exams, group, wholeClass, model::selectExam)
        }
        if (wholeClass) item { Distribution(data, displayExam, group) }
        item {
            PaperCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExamPicker(
                        exams = exams,
                        exam = displayExam,
                        onSelect = model::selectExam,
                        modifier = Modifier.weight(1f),
                        tag = "analysis-exam",
                        suffix = "${scoreGroupLabel(group)}表现",
                    )
                }
                if (displayExam.groupSubjects(group).size >= 3 && layout.dualPane) {
                    SubjectRadarOverview(data, displayExam, student?.id, group)
                    GlassDivider()
                }
                Text(if (wholeClass) "各科班级平均分 / 满分" else "成绩 / 满分 · 竖线为同场班均",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                displayExam.groupSubjects(group).forEach { SubjectBarItem(data, displayExam, it, student?.id) }
            }
        }
    }
    val history: LazyListScope.() -> Unit = {
        if (series.size > 1) {
            item { SectionTitle("历次${subjectLabel}${metrics[metric]}") }
            items(series.asReversed(), key = { "history-${it.exam.id}" }) { p ->
                InteractiveGlassCard(
                    onClick = { model.selectExam(p.exam.id) },
                    selected = p.exam.id == displayExam.id, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.exam.name, Modifier.marqueeTitle(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        Text(p.exam.date.ifBlank { "日期未设置" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(metricText(p.valueFor(metric), metric), style = TabularStyle, fontSize = 15.sp,
                            fontWeight = FontWeight.Bold, color = NumberAccent)
                        p.deltaFor(metric)?.let {
                            Text(changeText(it, metric), fontSize = 11.sp, color = changeColor(it))
                        }
                    }
                }
            }
        }
    }
    BentoAdaptivePage(
        tag = "analysis-screen", topChromeClearance = clearance, primaryWeight = .50f,
        compactHeader = header, dualTopStrip = filters,
        dualLeft = {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                trend()
                history()
            }
        },
        dualRight = {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp), content = evidence)
        },
        compactContent = {
            item { filters() }
            trend()
            evidence()
            history()
        },
    )
}

@Composable
private fun changeColor(delta: Double): Color = when {
    delta == 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
    delta > 0 -> if (LocalAppearance.current.dark) Green else Color(0xFF187954)
    else -> MaterialTheme.colorScheme.error
}

@Composable
private fun TrendSummary(series: List<StudyPoint>, current: StudyPoint, metric: String) {
    val values = series.mapNotNull { it.valueFor(metric) }
    val ranked = metric == "classRank" || metric == "gradeRank"
    val changes = current.deltaFor(metric)
    val benchmark = current.benchmarkFor(metric)
    val different = metric == "score" && series.mapNotNull { it.full }.distinct().size > 1
    val subText = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(current.exam.name, Modifier.weight(1f).marqueeTitle(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Text(metricText(current.valueFor(metric), metric), style = TabularStyle, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, color = NumberAccent)
        }
        if (benchmark != null) {
            Text("同场班均 ${metricText(benchmark, metric)}", fontSize = 12.sp, color = subText)
        }
        if (changes != null && current.previousExam != null) {
            Text("较${current.previousExam.short}${changeText(changes, metric)}", fontSize = 12.sp,
                color = changeColor(changes))
        }
    }
    if (series.size >= 2 && values.isNotEmpty() && !different) {
        val best = if (ranked) values.minOrNull() else values.maxOrNull()
        val worst = if (ranked) values.maxOrNull() else values.minOrNull()
        StatMiniStrip(listOf(
            "有效场次" to "${values.size}/${series.size}",
            (if (ranked) "最佳" else "最高") to metricText(best, metric),
            "最低" to metricText(worst, metric),
            "均值" to (displayNumber(values.average()) + if (metric == "rate") "%" else ""),
        ))
    }
    if (different || series.zipWithNext().any { (_, p) -> !p.comparable }) {
        Text(if (different) "满分变化的场次已断线，可切换得分率查看。" else "缺少成绩或考试科目不同的场次不连线。",
            color = subText, fontSize = 11.sp)
    }
}

@Composable
private fun Heatmap(
    rows: List<StudyRow>,
    exams: List<Exam>,
    group: String,
    wholeClass: Boolean,
    onSelect: (Int) -> Unit,
) {
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val light = MaterialTheme.colorScheme.surfaceVariant
    val dark = LocalAppearance.current.dark
    var detail by remember(rows) { mutableStateOf<Pair<String, StudyPoint>?>(null) }
    val rowHeight = 44.dp
    PaperCard(Modifier.testTag("study-heatmap")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("学科热力图", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (wholeClass) "班均得分率" else "个人得分率", fontSize = 12.sp, color = textColor)
        }
        Text("点击色块查看单科明细，考试从新到旧排列。", color = textColor, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.width(52.dp)) {
                Spacer(Modifier.height(30.dp))
                rows.forEach { row ->
                    Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) {
                        Text(row.subject.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                val colWidth = if (exams.isEmpty()) 68.dp else maxOf(68.dp, maxWidth / exams.size)
                LazyRow(Modifier.fillMaxWidth()) {
                    items(exams.size, key = { exams[exams.lastIndex - it].id }) { i ->
                        val index = exams.lastIndex - i
                        val exam = exams[index]
                        Column(Modifier.width(colWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.height(30.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                                Text(exam.short, fontSize = 11.sp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            rows.forEach { row ->
                                val point = row.points[index]
                                val rate = point.rate
                                val band = rate?.let(::bandIndex)
                                val cellBg = if (band == null) light else heatmapCellBg(band, dark)
                                val cellFg = if (band == null) textColor else heatmapCellFg(band, dark)
                                val label = when {
                                    point.full == null -> "未考"
                                    rate == null -> "—"
                                    else -> "${displayNumber(rate)}%"
                                }
                                Box(
                                    Modifier.height(rowHeight).fillMaxWidth().padding(2.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cellBg)
                                        .semantics { contentDescription = "${exam.name} ${row.subject.name} $label" }
                                        .clickable { detail = row.subject.name to point },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(label, style = TabularStyle, fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp, color = cellFg)
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            bands.forEachIndexed { idx, band ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(heatmapCellBg(idx, dark), RoundedCornerShape(3.dp)))
                    Text(band.shortLabel, fontSize = 11.sp, color = textColor, maxLines = 1)
                }
            }
        }
        Text("${scoreGroupLabel(group)}学科 · “未考”表示未开考，“—”表示缺少成绩", color = textColor, fontSize = 11.sp)
    }
    detail?.let { (name, point) ->
        AlertDialog(
            onDismissRequest = { detail = null },
            containerColor = MaterialTheme.colorScheme.surface, shape = DesignShape.Card,
            title = { Text("$name · ${point.exam.name}", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (point.full == null) {
                        Text("本场未开考该科目")
                    } else {
                        if (point.score != null) {
                            Text((if (wholeClass) "班均 " else "") +
                                "${displayNumber(point.score, 3)} / ${displayNumber(point.full, 3)} 分",
                                color = NumberAccent, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                            Text("得分率 ${metricText(point.rate, "rate")}")
                        } else Text("本场暂无有效成绩")
                        if (point.classAverage != null) {
                            Text("同场班均 ${displayNumber(point.classAverage, 2)} 分 · ${metricText(point.classRate, "rate")}")
                        }
                        if (!wholeClass && point.score != null) {
                            Text("班排 ${point.classRank ?: "—"} · 年排 ${point.gradeRank ?: "—"}")
                        }
                        if (point.previousExam != null && point.rateChange != null) {
                            GlassDivider()
                            Text("较${point.previousExam.short}得分率${changeText(point.rateChange, "rate")}",
                                color = changeColor(point.rateChange))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detail = null; onSelect(point.exam.id) }) { Text("选为本场") }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("关闭") } },
        )
    }
}

// 五档得分率采用与核心数字一致的单色蓝阶梯（由浅到深直观映射由低到高），兼顾浅/深色模式对比度。
private data class Band(val label: String, val shortLabel: String)
private val bands = listOf(
    Band("<60%", "<60%"),
    Band("60–<70%", "60–70"),
    Band("70–<80%", "70–80"),
    Band("80–<90%", "80–90"),
    Band("≥90%", "≥90%"),
)

private fun heatmapCellBg(index: Int, dark: Boolean): Color = if (dark) {
    when (index) {
        0 -> Color(0xFF232D3B)
        1 -> Color(0xFF29405C)
        2 -> Color(0xFF325884)
        3 -> Color(0xFF4374AC)
        else -> Color(0xFF6FA9E8)
    }
} else {
    when (index) {
        0 -> Color(0xFFEDF2F8)
        1 -> Color(0xFFD0E1F2)
        2 -> Color(0xFF9EC0E5)
        3 -> Color(0xFF4676AE)
        else -> Color(0xFF254D80)
    }
}

private fun heatmapCellFg(index: Int, dark: Boolean): Color = if (dark) {
    if (index >= 4) Color(0xFF111827) else Color(0xFFF3F4F6)
} else {
    if (index >= 3) Color.White else Ink
}

private fun distributionBarColor(index: Int, dark: Boolean): Color = if (dark) {
    when (index) {
        0 -> Color(0xFF3D526B)
        1 -> Color(0xFF4D6F99)
        2 -> Color(0xFF608EC2)
        3 -> Color(0xFF76A9DF)
        else -> Color(0xFF8EC5FC)
    }
} else {
    when (index) {
        0 -> Color(0xFFC2D6EB)
        1 -> Color(0xFF98BCE2)
        2 -> Color(0xFF6A9AD0)
        3 -> Color(0xFF4676AE)
        else -> Color(0xFF254D80)
    }
}

private fun bandIndex(rate: Double) = when {
    rate < 60 -> 0
    rate < 70 -> 1
    rate < 80 -> 2
    rate < 90 -> 3
    else -> 4
}

@Composable
private fun Distribution(data: Dataset, exam: Exam, group: String) {
    val dark = LocalAppearance.current.dark
    val values = remember(data, exam, group) {
        data.completeGroupRecords(exam, group).mapNotNull { it.second.groupRate(exam, group) }
    }
    PaperCard {
        SectionTitle("${exam.short} · ${scoreGroupLabel(group)}得分率分布")
        if (values.isNotEmpty()) {
            val counts = IntArray(bands.size)
            values.forEach { counts[bandIndex(it)]++ }
            val passed = values.size - counts[0]
            val excellent = counts[3] + counts[4]
            StatMiniStrip(listOf(
                "及格率 ≥60%" to metricText(passed * 100.0 / values.size, "rate"),
                "优秀率 ≥80%" to metricText(excellent * 100.0 / values.size, "rate"),
            ))
            for (index in bands.indices.reversed()) {
                val band = bands[index]
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(band.label, Modifier.width(70.dp), fontSize = 12.sp, style = TabularStyle)
                    Box(Modifier.weight(1f)) {
                        ProgressBar(counts[index] * 100.0 / values.size, distributionBarColor(index, dark))
                    }
                    Text("${counts[index]} 人", fontSize = 12.sp, style = TabularStyle)
                }
            }
        }
        Text("统计 ${values.size} 份完整成绩，${data.students.size - values.size} 人成绩未齐",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}
