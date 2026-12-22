package cn.gradebook.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.data.*
import kotlin.math.abs

@Composable
internal fun ExamPicker(
    exams: List<Exam>,
    exam: Exam,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    suffix: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    val title = if (suffix.isNullOrBlank()) exam.name else "${exam.name} · $suffix"
    Box(modifier) {
        Row(
            Modifier
                .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .clickable(onClickLabel = "切换考试") { open = true }
                .heightIn(min = 42.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 360.dp),
            shape = DesignShape.Control,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            exams.asReversed().forEach { item ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(item.name, fontWeight = if (exam.id == item.id) FontWeight.Bold else FontWeight.Normal)
                            val kindTag = if (item.isFullExam()) "全考·${item.subjects.size}科" else "小测·${item.subjects.size}科"
                            val subtitle = listOf(kindTag, item.term, item.date).filter(String::isNotBlank).joinToString(" · ")
                            if (subtitle.isNotEmpty()) Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { open = false; onSelect(item.id) },
                )
            }
        }
    }
}

@Composable
internal fun HomeExamPicker(exams: List<Exam>, exam: Exam, onSelect: (Int) -> Unit) {
    ExamPicker(exams = exams, exam = exam, onSelect = onSelect, tag = "home-exam")
}

internal fun changeText(delta: Double): String = when {
    delta == 0.0 -> "0"
    else -> (if (delta > 0) "+" else "−") + if (abs(delta) < 0.01) "<0.01" else displayNumber(abs(delta), 2).trimDecimal()
}

internal fun String.trimDecimal() = if (contains('.')) trimEnd('0').trimEnd('.') else this

@Composable
internal fun ScoreRankSummary(point: StudyPoint) {
    val score = point.score?.scoreInputText() ?: "—"
    val showChanges = point.scoreChange != null || point.classRankChange != null || point.gradeRankChange != null
    Row(Modifier.fillMaxWidth().testTag("score-summary"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SummaryColumn("得分", score, point.scoreChange, false, showChanges, Modifier.weight(1.15f))
        SummaryColumn("班级排名", point.classRank?.toString() ?: "—", point.classRankChange?.toDouble(), true, showChanges, Modifier.weight(1f))
        SummaryColumn("年级排名", point.gradeRank?.toString() ?: "—", point.gradeRankChange?.toDouble(), true, showChanges, Modifier.weight(1f))
    }
    if (showChanges && point.previousExam != null) {
        Text("对比 ${point.previousExam.name}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SummaryColumn(label: String, value: String, change: Double?, rank: Boolean, showChanges: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = TabularStyle, fontSize = if (value.length > 6) 18.sp else 22.sp,
            fontWeight = FontWeight.Bold, color = NumberAccent)
        if (showChanges) {
            val caption = when {
                change == null -> "—"
                change == 0.0 -> "持平"
                !rank -> "${changeText(change)} 分"
                change > 0 -> "↑ ${change.toInt()} 名"
                else -> "↓ ${abs(change.toInt())} 名"
            }
            val tone = when {
                change == null || change == 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
                change > 0 -> Green
                else -> CoralRed
            }
            Text(caption, color = tone, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
internal fun HomeInsights(highlights: StudyHighlights, onSubject: (String) -> Unit) {
    val gap = highlights.byClassGap
    val improved = highlights.improved
    val best = highlights.strongest
    val focus = highlights.focus
    if (improved == null && best == null && focus == null) return
    PaperCard(Modifier.testTag("home-insights")) {
        Text("本场学科表现", style = MaterialTheme.typography.titleMedium)
        if (improved != null) {
            InsightLine("进步最大", improved, "${changeText(improved.current.rateChange!!)} 个百分点", Green, onSubject)
        }
        if (best != null) {
            InsightLine(if (gap) "优势学科" else "得分率最高", best, best.reference(gap), NumberAccent, onSubject)
        }
        if (focus != null) {
            InsightLine(if (gap) "优先提升" else "得分率最低", focus, focus.reference(gap), CoralRed, onSubject)
        }
        if (improved != null) {
            Text("进步按得分率与${improved.current.previousExam?.name ?: "上场考试"}对比",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun StudyRow.reference(gap: Boolean): String =
    if (gap) "较班均 ${changeText(current.rate!! - current.classRate!!)} 个百分点"
    else "${displayNumber(current.rate)}%"

@Composable
private fun InsightLine(label: String, row: StudyRow, detail: String, tone: Color, onSubject: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClickLabel = "查看${row.subject.name}分析") {
            onSubject(row.subject.key)
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(7.dp).background(tone, CircleShape))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(row.subject.name, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(detail, Modifier.widthIn(max = 144.dp), fontSize = 12.sp, color = tone, fontWeight = FontWeight.Medium)
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
