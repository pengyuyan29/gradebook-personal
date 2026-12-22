package cn.gradebook.personal.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

internal val publicationThemes = linkedMapOf(
    "rotate" to "按场次轮换",
    "magazine" to "成长杂志",
    "cosmos" to "星空旅程",
    "journal" to "校园手账",
)
private val publicationClock = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
    .withZone(ZoneOffset.ofHours(8))
internal fun publicationTime(ms: Long): String = publicationClock.format(Instant.ofEpochMilli(ms))

data class RecapPage(
    val kind: String,
    val label: String,
    val headline: String,
    val value: String,
    val description: String,
    val rows: List<Pair<String, String>> = emptyList(),
    val achievements: List<AchievementItem> = emptyList(),
)

data class RecapBook(
    val key: String,
    val title: String,
    val subtitle: String,
    val theme: String,
    val examIds: List<Int>,
    val expiresAt: Long?,
    val pages: List<RecapPage>,
)

data class RecapLibrary(
    val exams: List<RecapBook> = emptyList(),
    val years: List<RecapBook> = emptyList(),
    val message: String = "",
)

internal data class RecapPublication(val id: Int, val theme: String, val expiresAt: Long? = null)

private val themes = listOf("magazine", "cosmos", "journal")
private fun themeFor(choice: String, order: Int) =
    choice.takeIf { it in themes } ?: themes[(abs(order.toLong() - 1) % themes.size).toInt()]

private fun String.epochMillis() = runCatching { Instant.parse(this).toEpochMilli() }.getOrNull()

private fun JSONObject.examOrders() = optJSONArray("exams")?.objects().orEmpty().associate {
    val id = it.getInt("id")
    id to (it.optInt("order_index").takeIf { order -> order != 0 } ?: id)
}

/** 学生回顾只接收回顾接口的开放快照，普通成绩接口也有发布记录，不能据此判断开放权限。 */
fun parseRecapData(json: JSONObject): RecapData {
    val root = json.getJSONObject("dataset")
    val access = root.optJSONObject("access")
    require(access != null && access.optBoolean("restricted") && access.optString("scope") == "recap") {
        "回顾开放信息缺失，请刷新后重试"
    }
    val data = parseDataset(root)
    val own = data.students.singleOrNull()
    val studentId = root.getJSONObject("me").optJSONObject("student")?.optInt("id")
    require(data.user.role == "student" && own != null && (studentId == null || own.id == studentId)) {
        "回顾与学生身份不匹配，请重新登录"
    }
    val now = System.currentTimeMillis()
    val limit = root.optString("access_expires_at").epochMillis()
    val orders = root.examOrders()
    val byExam = root.optJSONObject("publication_by_exam")
    val publications = data.exams.mapNotNull { exam ->
        val row = byExam?.optJSONObject(exam.id.toString()) ?: return@mapNotNull null
        val end = row.optString("ends_at").epochMillis() ?: return@mapNotNull null
        val id = row.optInt("id")
        if (id <= 0 || now >= end || (limit != null && now >= limit)) return@mapNotNull null
        exam.id to RecapPublication(id, themeFor(row.optString("theme"), orders.getValue(exam.id)), end)
    }.toMap()
    val scoped = data.copy(
        exams = data.exams.filter { it.id in publications },
        students = listOf(own.copy(records = own.records.filterKeys { it in publications })),
        averages = data.averages.filterKeys { it in publications },
        groupStats = data.groupStats.filterKeys { it in publications },
    )
    val expiresAt = publications.values.mapNotNull { it.expiresAt }.minOrNull()?.let { minOf(it, limit ?: it) }
    val message = if (scoped.exams.isEmpty()) "老师暂未开放考试回顾，你仍可在「我的成绩」查看全部成绩。"
        else access.optString("message").replace('；', '，')
    val archive = if (publications.size == data.exams.size) parseAchievementArchive(json) else null
    return RecapData(scoped, expiresAt, message, publications, listOfNotNull(archive).associateBy { it.studentId })
}

fun teacherRecapData(data: Dataset): RecapData {
    require(data.user.isTeacher) { "教师预览需要教师或管理员账号" }
    return RecapData(data, null, "按当前班级数据预览。", emptyMap(), null)
}

/** 个人单机版离线回顾：无需教师发布窗口，全量本地/同步考试随时可读。 */
fun personalRecapData(data: Dataset, archive: AchievementArchive? = null): RecapData {
    val student = data.students.firstOrNull()
    val archives = if (student != null && archive != null) mapOf(student.id to archive) else emptyMap()
    val message = if (data.exams.isEmpty()) "还没有考试记录，可先同步新教育或手动录入成绩。" else ""
    return RecapData(data, null, message, emptyMap(), archives)
}

/** 教师按发布时的班级快照预览，档案中的成绩、成就和主题始终来自同一版本。 */
fun parsePublishedRecap(json: JSONObject, user: User, classId: Int): RecapData {
    require(user.isTeacher) { "留档预览需要教师或管理员账号" }
    val publication = json.getJSONObject("publication")
    val id = publication.getInt("id")
    require(id > 0 && classId > 0 && publication.optInt("class_id") == classId) { "留档与当前班级不匹配" }
    val snapshot = json.getJSONObject("dataset")
    val root = JSONObject().apply {
        snapshot.keysList().forEach { put(it, snapshot.get(it)) }
        put("me", JSONObject().put("id", user.id).put("role", user.role))
    }
    val dataset = parseDataset(root).copy(user = user)
    require(dataset.classes.singleOrNull()?.id == classId && dataset.students.all { it.classId == classId }) {
        "留档与当前班级不匹配"
    }
    val publications = root.examOrders().mapValues { (_, order) ->
        RecapPublication(id, themeFor(publication.optString("theme"), order))
    }
    val archives = json.optJSONArray("archives")?.objects().orEmpty().mapNotNull(::parseAchievementArchive)
        .associateBy { it.studentId }
    val actor = publication.optString("actor").trim()
    val message = if (actor.isBlank()) "留档版本 #$id" else "留档版本 #$id · $actor"
    return RecapData(dataset, null, message, publications, archives)
}

class RecapData internal constructor(
    val dataset: Dataset,
    val expiresAt: Long?,
    val message: String,
    private val publications: Map<Int, RecapPublication>,
    private val snapshotArchives: Map<Int, AchievementArchive>?,
) {
    fun library(studentId: Int, archive: AchievementArchive? = null): RecapLibrary {
        if (expiresAt != null && System.currentTimeMillis() >= expiresAt) {
            return RecapLibrary(message = "本次回顾已到期，请刷新查看当前开放的考试。")
        }
        val student = dataset.students.find { it.id == studentId } ?: return RecapLibrary(message = "请选择学生")
        val source = if (dataset.user.isTeacher && snapshotArchives == null) archive else snapshotArchives?.get(studentId)
        val awards = source?.takeIf { it.studentId == studentId }?.items.orEmpty().filter { it.unlocked }
        fun book(scope: StudyScope, subtitle: String, pages: List<RecapPage>): RecapBook {
            val ids = scope.exams.map { it.id }
            val last = ids.last()
            val editions = ids.joinToString(",") { "$it-${publications[it]?.id ?: 0}" }
            val key = "${student.classId}:${student.id}:${scope.key}:$editions"
            val theme = publications[last]?.theme ?: themeFor("rotate", last)
            return RecapBook(key, scope.label, subtitle, theme, ids, ids.mapNotNull { publications[it]?.expiresAt }.minOrNull(), pages)
        }
        val exams = dataset.exams.asReversed().map { exam ->
            val scope = StudyScope("exam:${exam.id}", exam.name, listOf(exam))
            val info = listOf(exam.term, exam.date).filter { it.isNotBlank() }.joinToString(" · ")
            book(scope, info.ifBlank { "考试回顾" }, dataset.examPages(student, exam, awards))
        }
        val years = dataset.recapYears().map { scope ->
            val terms = scope.exams.map { it.term.trim() }.filter { it.isNotBlank() }.distinct()
            val subtitle = (listOf("${scope.exams.size} 场考试") + terms).joinToString(" · ")
            book(scope, subtitle, dataset.yearPages(student, scope, awards))
        }
        val missing = exams.size - years.sumOf { it.examIds.size }
        val note = if (missing > 0) "$missing 场考试缺少可识别的学年或日期，仅提供单场回顾。" else ""
        return RecapLibrary(exams, years, note)
    }
}

private val explicitYear = Regex("""(\d{4})\s*(?:[-—–~～至/]\s*(\d{4})\s*(?:学年)?|学年)""")
private val grade = Regex("""(高|初)(?:中)?\s*([一二三123])|(?<!\d)([一二三四五六七八九1-9])\s*年级""")
private const val numerals = "一二三四五六七八九"

private fun Exam.gradeLabel(): String? {
    val (_, stage, level, number) = grade.find(term)?.groupValues ?: return null
    val raw = level.ifEmpty { number }
    val n = raw.toIntOrNull() ?: (numerals.indexOf(raw) + 1)
    return when {
        stage.isNotEmpty() -> "$stage${numerals[n - 1]}"
        n >= 7 -> "初${numerals[n - 7]}"
        else -> "${numerals[n - 1]}年级"
    }
}

private fun Exam.yearStart(): Int? {
    explicitYear.find(term)?.let {
        val start = it.groupValues[1].toInt()
        val end = it.groupValues[2].toIntOrNull()
        if (end == null || end == start + 1) return start
    }
    val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
    return if (day.monthValue >= 9) day.year else day.year - 1
}

/** 优先使用明确学年，按 9 月至次年 8 月补齐日期，未标日期的同年级场次只合入唯一匹配的学年。 */
fun Dataset.recapYears(): List<StudyScope> {
    val starts = exams.associate { it.id to it.yearStart() }
    val labels = exams.associate { it.id to it.gradeLabel() }
    val known = exams.groupBy { labels[it.id] }.mapValues { (_, group) -> group.mapNotNull { starts[it.id] }.distinct() }
    val grades = exams.groupBy { starts[it.id] }.mapValues { (_, group) -> group.mapNotNull { labels[it.id] }.distinct() }
    val groups = exams.asReversed().groupBy { exam ->
        val label = labels[exam.id]
        val start = starts[exam.id] ?: label?.let { known[it]?.singleOrNull() }
        when {
            start != null -> listOfNotNull("$start–${start + 1} 学年", label ?: grades[start]?.singleOrNull()).joinToString(" · ")
            label != null && known[label].isNullOrEmpty() -> "${label}学年"
            else -> null
        }
    }
    return groups.mapNotNull { (year, group) ->
        if (year == null) return@mapNotNull null
        StudyScope("year:$year", year, group.asReversed())
    }
}

private fun percent(rate: Double?) = "${displayNumber(rate)}%"
private fun rank(number: Int) = "第 $number 名"

private fun rateChange(delta: Double): String {
    val change = round(delta * 10) / 10
    return when {
        change > 0 -> "提高 ${displayNumber(change)} 个百分点"
        change < 0 -> "下降 ${displayNumber(-change)} 个百分点"
        else -> "持平"
    }
}

private fun rankChange(delta: Int?) = when {
    delta == null -> ""
    delta > 0 -> " · 前进 $delta 名"
    delta < 0 -> " · 回落 ${-delta} 名"
    else -> " · 持平"
}

private fun StudyPoint.rankRows() = buildList {
    classRank?.let { add("班级名次" to rank(it) + rankChange(classRankChange)) }
    gradeRank?.let { add("年级名次" to rank(it) + rankChange(gradeRankChange)) }
}

private fun MutableList<RecapPage>.addAwards(items: List<AchievementItem>, ids: Set<Int>, annual: Boolean) {
    val earned = items.filter { item ->
        item.starts.any { it in ids } || (!annual && item.ends.any { it in ids })
    }.sortedWith(compareByDescending<AchievementItem> { it.rarityOrder }.thenByDescending { it.points })
    if (earned.isEmpty()) return
    val title = if (annual) "这一学年达成的成就" else "这一场的相关成就"
    val summary = earned.take(3).joinToString("、") { it.name } + if (earned.size > 3) "等" else ""
    add(RecapPage("achievement", "成就收藏", title, "${earned.size} 枚", summary, achievements = earned.take(6)))
}

private fun Dataset.examPages(student: Student, exam: Exam, awards: List<AchievementItem>) = buildList {
    val detail = listOf(exam.term, exam.date).filter { it.isNotBlank() }.joinToString(" · ")
    add(RecapPage("cover", "考试回顾", exam.name, student.name, detail.ifBlank { "博观而约取，厚积而薄发。" }))
    val rows = studyHeatmap(listOf(exam), student.id).filter { it.current.rate != null }
    if (rows.isEmpty()) {
        add(RecapPage("end", "本场记录", "这一页，先留白", "暂无成绩", "本场没有可用的成绩记录，待成绩录入并开放后再来看看。"))
        return@buildList
    }
    val highlights = studyHighlights(exam, student.id)
    val total = highlights.summary
    if (total.rate == null) {
        add(RecapPage("score", "本场表现", "先看看已有的单科成绩", "${rows.size} 科",
            "本场暂无完整总分，暂不统计总分名次及变化。"))
    } else {
        val note = when {
            total.rateChange != null -> "与${total.previousExam?.short}相比，得分率${rateChange(total.rateChange)}。"
            exams.size == 1 -> "当前范围只有这一场，先记下这次得分率。"
            else -> "当前范围没有更早且科目相同的完整总分可供比较。"
        }
        add(RecapPage("score", "本场表现", "这一次的答卷", "${displayNumber(total.score)} 分", note, buildList {
            add("满分" to "${displayNumber(total.full)} 分")
            add("得分率" to percent(total.rate))
            total.classRate?.let { add("班级平均得分率" to percent(it)) }
        }))
        val ranks = total.rankRows()
        if (ranks.isNotEmpty()) {
            val prior = total.previousExam?.takeIf { total.classRankChange != null || total.gradeRankChange != null }
            add(RecapPage("rank", "总分名次", ranks.first().first, rank(total.classRank ?: total.gradeRank!!),
                prior?.let { "名次变化以${it.name}为参照。" } ?: exam.name, ranks))
        }
    }
    val best = highlights.strongest ?: rows.singleOrNull()
    val focus = highlights.focus
    val basis = when {
        best == null -> "按各科的满分折算得分率，找到值得再练习的题目。"
        rows.size == 1 -> "这次记录了${best.subject.name}的成绩。"
        highlights.byClassGap -> "相较班级平均得分率，${best.subject.name}的优势最明显。"
        else -> "${best.subject.name}是本场得分率最高的科目。"
    }
    add(RecapPage("subject", "学科表现", best?.let { "${it.subject.name}的答卷" } ?: "各科得分率",
        best?.let { percent(it.current.rate) } ?: "${rows.size} 科", basis,
        rows.map { it.subject.name to "${displayNumber(it.current.score)} / ${displayNumber(it.current.full)} · ${percent(it.current.rate)}" }))
    val up = highlights.improved?.takeIf { (it.current.rateChange ?: 0.0) >= 2 }
    val down = rows.minByOrNull { it.current.rateChange ?: 0.0 }?.takeIf { (it.current.rateChange ?: 0.0) <= -2 }
    for (row in listOfNotNull(up, down)) {
        val point = row.current
        val change = point.rateChange ?: continue
        val previous = point.previousExam ?: continue
        val label = if (change > 0) "学科进步" else "值得回看"
        add(RecapPage("trend", label, "${row.subject.name}得分率", rateChange(change),
            "与${previous.name}相比，按每场的科目满分折算。", listOf(
                previous.short to percent(point.rate!! - change), exam.short to percent(point.rate),
            )))
    }
    addAwards(awards, setOf(exam.id), annual = false)
    val review = focus ?: down
    val next = review?.let { "从${it.subject.name}开始" } ?: "回看一道题"
    add(RecapPage("end", "下一步", next, student.name, "选一道当时拿不准的题，先独立重做，再对照答案，标出最值得改进的一步。"))
}

private data class SubjectYear(val name: String, val rates: List<Double>) {
    val mean = rates.average()
    val range = rates.max() - rates.min()
}

private fun Dataset.yearPages(student: Student, scope: StudyScope, awards: List<AchievementItem>) = buildList {
    val exams = scope.exams
    val points = studyHeatmap(exams, student.id)
    val seen = points.flatMap { row -> row.points.filter { it.rate != null }.map { it.exam.id } }.toSet()
    add(RecapPage("cover", "学年回顾", scope.label, student.name,
        "这一学年有 ${exams.size} 场考试，其中 ${seen.size} 场有成绩记录。",
        exams.groupBy { it.term.ifBlank { "未标注学期" } }.map { (term, list) -> term to "${list.size} 场" }))
    if (seen.isEmpty()) {
        add(RecapPage("end", "学年记录", "这一学年，等待记录", "暂无成绩", "当前学年没有可用的个人成绩。"))
        return@buildList
    }
    val totals = studySeries(exams, student.id, "total").filter { it.rate != null }
    if (totals.isNotEmpty()) {
        // 以最近一场完整总分的科目为准，避免把选科前后不同科目组成的试卷放在一起比较。
        val last = totals.last().exam
        val keys = last.subjects.map { it.key }.toSet()
        val same = totals.filter { it.exam.subjects.map { subject -> subject.key }.toSet() == keys }
        val best = same.maxBy { it.rate!! }
        val basis = if (same.size == 1) "这是本学年最近一场有完整总分的考试。"
            else "在与${last.short}科目相同的 ${same.size} 场考试中，这一场得分率最高。"
        add(RecapPage("score", "年度代表考试", best.exam.name, percent(best.rate), basis,
            listOf("总分" to "${displayNumber(best.score)} / ${displayNumber(best.full)}") +
                best.copy(classRankChange = null, gradeRankChange = null).rankRows()))
        if (same.size > 1) {
            val first = same.first().exam
            val change = studySeries(listOf(first, last), student.id, "total").last()
            change.rateChange?.let {
                add(RecapPage("trend", "学年变化", "总分得分率", rateChange(it),
                    "从${first.name}到${last.name}，按两次的试卷满分折算。", listOf(
                        first.short to percent(same.first().rate), last.short to percent(change.rate),
                    ) + change.rankRows()))
            }
        }
    } else {
        add(RecapPage("score", "学年记录", "先看单科", "${seen.size} 场", "本学年暂未记录完整总分，以下按各科已有成绩统计。"))
    }
    val subjects = points.mapNotNull { row ->
        val rates = row.points.mapNotNull { it.rate }
        if (rates.isEmpty()) null else SubjectYear(row.subject.name, rates)
    }.sortedByDescending { it.mean }
    val best = subjects.first()
    val focus = subjects.last().takeIf { round(it.mean * 10) < round(best.mean * 10) }
    val summary = if (focus != null) "${best.name}的平均得分率最高。" else "各科按有成绩的场次分别计算平均得分率。"
    add(RecapPage("subject", "学年亮点", "各科平均得分率", "${subjects.size} 科", summary,
        subjects.map { "${it.name} · ${it.rates.size} 场" to percent(it.mean) }))
    subjects.filter { it.rates.size >= 3 }.minByOrNull { it.range }?.let { stable ->
        add(RecapPage("subject", "稳定表现", "${stable.name} · ${stable.rates.size} 场", percent(stable.mean),
            "在有至少 3 场成绩的科目中，${stable.name}的最高与最低得分率相差最小。", listOf(
                "最高得分率" to percent(stable.rates.max()), "最低得分率" to percent(stable.rates.min()),
            )))
    }
    addAwards(awards, seen, annual = true)
    val next = focus?.let { "再练一练${it.name}" } ?: "再看一次自己的答卷"
    add(RecapPage("end", "写给下一学年", next, student.name,
        "挑一道这一年曾经卡住你的题，试着把现在的解法讲给同学听。"))
}
