package cn.gradebook.personal.data

import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.round

data class StudyScope(val key: String, val label: String, val exams: List<Exam>)

data class StudyPoint(
    val exam: Exam,
    val score: Double?,
    val full: Double?,
    val classAverage: Double? = null,
    val classRank: Int? = null,
    val gradeRank: Int? = null,
    val previousExam: Exam? = null,
    val comparable: Boolean = false,
    val rateChange: Double? = null,
    val scoreChange: Double? = null,
    val classRankChange: Int? = null,
    val gradeRankChange: Int? = null,
) {
    val rate = if (score != null && full != null) score / full * 100 else null
    val classRate = if (classAverage != null && full != null) classAverage / full * 100 else null
}

data class StudyRow(val subject: Subject, val points: List<StudyPoint>) {
    val current get() = points.last()
}

data class StudyHighlights(
    val summary: StudyPoint,
    val improved: StudyRow?,
    val strongest: StudyRow?,
    val focus: StudyRow?,
    val byClassGap: Boolean,
)

private val gradePattern = Regex("""(?:高\s*([一二三123])|([一二三123])\s*年级)""")
private val yearPattern = Regex("""\d{4}(?:\s*[-—至]\s*\d{4})?\s*学年""")

private fun studyYear(term: String): String? {
    yearPattern.find(term)?.let { return it.value.replace(" ", "") }
    val grade = gradePattern.find(term)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: return null
    val label = grade.toIntOrNull()?.let { "一二三"[it - 1] } ?: grade
    return "高${label}学年"
}

/**
 * 范围沿用考试时间顺序：
 * - 横向对比范围（全部全考 / 本学期 / 本学年 / 历史学期 / 历史学年）仅纳入至少 6 科的「全考」
 *   （覆盖九科全考、纯理科六科、纯文科六科、3+1+2 六科等），过滤零散周测/单科小测；
 * - 若当前库中尚无 ≥6 科考试，则平滑回退全部考试；
 * - 单场下拉仍保留全部考试，方便查看单场小测明细。
 */
fun Dataset.studyScopes(): List<StudyScope> {
    if (exams.isEmpty()) return emptyList()
    val fullList = fullExams()
    val comparePool = fullList.ifEmpty { exams }
    val hasFilteredPartial = fullList.isNotEmpty() && fullList.size < exams.size
    val latest = comparePool.last()
    val term = latest.term.trim().ifEmpty { classes.singleOrNull()?.term?.trim().orEmpty() }
    val year = studyYear(term)
    val terms = comparePool.groupBy { it.term.trim() }
    val years = comparePool.groupBy { studyYear(it.term) }
    return buildList {
        add(StudyScope("all", if (hasFilteredPartial) "全部全考（≥6科）" else "全部考试", comparePool))
        if (term.isNotEmpty()) terms[term]?.let { add(StudyScope("curterm", "本学期 · $term", it)) }
        if (year != null) years[year]?.let { add(StudyScope("curyear", "本学年 · $year", it)) }
        for ((name, list) in terms) {
            if (name != term) add(StudyScope("term:$name", name.ifEmpty { "未标注学期" }, list))
        }
        for ((name, list) in years) {
            if (name != null && name != year) add(StudyScope("year:$name", name, list))
        }
        for (exam in exams.asReversed()) add(StudyScope("exam:${exam.id}", exam.name, listOf(exam)))
    }
}

private fun Exam.examDate(): LocalDate? = if (date.isBlank()) null else try {
    LocalDate.parse(date)
} catch (_: DateTimeParseException) {
    null
}

private fun Double?.validMark(full: Double): Double? = this?.takeIf { it in 0.0..full }

private fun Record.mark(exam: Exam, key: String, group: Boolean, full: Double): Score? {
    if (!group) return subs[key]?.takeIf { it.value.validMark(full) != null }
    val result = groupScore(exam, key)
    if (!result.available || !result.complete || result.value.validMark(full) == null) return null
    return Score(result.value, result.classRank, result.gradeRank)
}

private fun difference(after: Double?, before: Double?): Double? =
    if (after != null && before != null) round((after - before) * 1e8) / 1e8 else null

private fun rankGain(after: Int?, before: Int?): Int? = if (after != null && before != null) before - after else null

private fun StudyPoint.compareWith(previous: StudyPoint?, key: String): StudyPoint {
    if (previous == null || full == null || previous.full == null || previous.exam.id == exam.id) return this
    if (key == "total") {
        val bothFull = exam.isFullExam() && previous.exam.isFullExam()
        val sameSubjects = exam.subjects.map { it.key }.toSet() == previous.exam.subjects.map { it.key }.toSet()
        // 全考之间（如九科全考与文/理六科全考）允许按得分率与名次横向对比；不足 6 科的小测仅在科目完全一致且无全考混入时对比
        if (!bothFull && !(sameSubjects && !exam.isFullExam() && !previous.exam.isFullExam())) return this
    }
    val date = exam.examDate()
    if (date != null && previous.exam.examDate()?.isBefore(date) != true) return this
    return copy(
        previousExam = previous.exam,
        comparable = true,
        rateChange = difference(rate, previous.rate),
        scoreChange = if (previous.full == full) difference(score, previous.score) else null,
        classRankChange = rankGain(classRank, previous.classRank),
        gradeRankChange = rankGain(gradeRank, previous.gradeRank),
    )
}

private class StudySource(val data: Dataset, studentId: Int?) {
    private val wholeClass = data.user.isTeacher && studentId == null
    private val student = if (studentId == null) data.students.singleOrNull() else data.students.find { it.id == studentId }

    /** 单场对照排除同日和未来考试；全考只对照更早的全考（≥6 科），不拿单科/三科小测作基准。 */
    fun baseline(exam: Exam): Exam? {
        val pool = if (exam.isFullExam()) data.fullExams() else data.exams
        val date = exam.examDate()
        val earlier = if (date != null) {
            pool.filter { it.id != exam.id && it.examDate()?.isBefore(date) == true }.sortedByDescending { it.date }
        } else {
            val idx = pool.indexOfFirst { it.id == exam.id }
            pool.take(idx.coerceAtLeast(0)).asReversed()
        }
        val keys = exam.subjects.filter { wholeClass || student?.records?.get(exam.id)?.subs?.get(it.key)?.value.validMark(it.full) != null }
            .map { it.key }.toSet()
        return earlier.firstOrNull { prior ->
            prior.subjects.any { it.key in keys && (wholeClass || student?.records?.get(prior.id)?.subs?.get(it.key)?.value.validMark(it.full) != null) }
        }
    }

    private fun point(exam: Exam, key: String): StudyPoint {
        val group = key == "total" || key == "arts" || key == "science"
        val maximum = if (group) exam.groupFull(key) else exam.subjects.find { it.key == key }?.full
        val full = maximum?.takeIf { it.isFinite() && it > 0 } ?: return StudyPoint(exam, null, null)
        val minSample = if (wholeClass) 1 else 2
        val stats = if (group) data.groupStats[exam.id]?.get(key)?.let { SubjectAverage(it.average, it.count) }
            else data.averages[exam.id]?.get(key)
        // 学生数据集只有本人成绩，班均只能从有足够样本的匿名汇总读取。
        val average = when {
            stats != null -> stats.takeIf { it.count >= minSample }?.average.validMark(full)
            data.user.isTeacher -> data.students.mapNotNull { it.records[exam.id]?.mark(exam, key, group, full)?.value }
                .takeIf { it.size >= minSample }?.average()
            else -> null
        }
        if (wholeClass) return StudyPoint(exam, average, full)
        val mark = student?.records?.get(exam.id)?.mark(exam, key, group, full)
        return StudyPoint(exam, mark?.value, full, average, mark?.classRank, mark?.gradeRank)
    }

    fun series(exams: List<Exam>, key: String, baseline: Exam?): List<StudyPoint> {
        var previous = baseline?.let { point(it, key) }
        return exams.map { exam ->
            val current = point(exam, key)
            current.compareWith(previous, key).also { previous = current }
        }
    }

    fun heatmap(exams: List<Exam>, group: String, baseline: Exam?): List<StudyRow> {
        val subjects = exams.flatMap { it.subjects }.associateBy { it.key }.values
        val allowed = when (group) {
            "arts" -> ARTS_SUBJECT_KEYS
            "science" -> SCIENCE_SUBJECT_KEYS
            else -> null
        }
        return subjects.filter { allowed == null || it.key in allowed }
            .map { StudyRow(it, series(exams, it.key, baseline)) }
    }
}

/** 多场走势只比较范围内相邻考试，保留未开考和缺分位置。 */
fun Dataset.studySeries(exams: List<Exam>, studentId: Int?, key: String): List<StudyPoint> {
    val source = StudySource(this, studentId)
    return source.series(exams, key, exams.singleOrNull()?.let(source::baseline))
}

fun Dataset.studyHeatmap(exams: List<Exam>, studentId: Int?, group: String = "total"): List<StudyRow> {
    val source = StudySource(this, studentId)
    return source.heatmap(exams, group, exams.singleOrNull()?.let(source::baseline))
}

fun Dataset.studyHighlights(exam: Exam, studentId: Int?, group: String = "total"): StudyHighlights {
    val source = StudySource(this, studentId)
    val previous = source.baseline(exam)
    val summary = source.series(listOf(exam), group, previous).single()
    val rows = source.heatmap(listOf(exam), group, previous).filter { it.current.rate != null }
    val byClassGap = rows.isNotEmpty() && rows.all { it.current.classRate != null }
    fun metric(row: StudyRow): Double {
        val reference = if (byClassGap) row.current.classRate!! else 0.0
        return round((row.current.rate!! - reference) * 10) / 10
    }
    val best = rows.maxByOrNull(::metric)
    val low = rows.minByOrNull(::metric)
    val distinct = best != null && low != null && metric(best) != metric(low)
    val improved = rows.filter { (it.current.rateChange ?: 0.0) > 0.0 }.maxByOrNull { it.current.rateChange!! }
    return StudyHighlights(
        summary, improved,
        best?.takeIf { distinct && (!byClassGap || metric(it) > 0) },
        low?.takeIf { distinct && (!byClassGap || metric(it) < 0) },
        byClassGap,
    )
}
