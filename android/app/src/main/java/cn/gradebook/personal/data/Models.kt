package cn.gradebook.personal.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import kotlin.math.round

val ARTS_SUBJECT_KEYS = listOf("yw", "sx", "yy", "zz", "ls", "dl")
val SCIENCE_SUBJECT_KEYS = listOf("yw", "sx", "yy", "wl", "hx", "sw")
const val FULL_EXAM_MIN_SUBJECTS = 6

fun scoreGroupLabel(key: String): String = when (key) {
    "arts" -> "文科"
    "science" -> "理科"
    else -> "总成绩"
}

fun scoreGroupFullLabel(key: String): String = when (key) {
    "arts" -> "文科成绩"
    "science" -> "理科成绩"
    else -> "总成绩"
}

private fun round2(v: Double): Double = round(v * 100.0) / 100.0

data class User(val id: Int, val name: String, val username: String, val role: String, val mustChangePassword: Boolean = false) {
    val isTeacher get() = role == "teacher" || role == "admin"
    val roleName get() = when (role) { "admin" -> "管理员"; "teacher" -> "教师"; else -> "学生" }
}

data class SchoolClass(val id: Int, val name: String, val school: String, val grade: String, val term: String)
data class Subject(val key: String, val name: String, val full: Double)

data class Exam(val id: Int, val name: String, val short: String, val date: String, val term: String, val subjects: List<Subject>, val full: Double) {
    /** 至少 6 科视为「全考」（含九科全考、理科六科/不考政史地、文科六科/不考物化生、3+1+2 六科等），用于横向对比。 */
    fun isFullExam(): Boolean = subjects.size >= FULL_EXAM_MIN_SUBJECTS

    fun groupSubjectKeys(groupKey: String): List<String> = when (groupKey) {
        "arts" -> ARTS_SUBJECT_KEYS
        "science" -> SCIENCE_SUBJECT_KEYS
        else -> subjects.map { it.key }
    }

    fun groupSubjects(groupKey: String): List<Subject> {
        if (groupKey == "total") return subjects
        val wanted = groupSubjectKeys(groupKey).toSet()
        val matched = subjects.filter { it.key in wanted }
        return if (matched.size == wanted.size) matched else subjects
    }

    fun groupFull(groupKey: String): Double? {
        if (groupKey == "total") return full.takeIf { it > 0 && subjects.isNotEmpty() }
        val keys = groupSubjectKeys(groupKey)
        val byKey = subjects.associateBy { it.key }
        if (keys.any { k -> byKey[k]?.let { it.full > 0 && it.full.isFinite() } != true }) return null
        return round2(keys.sumOf { byKey[it]!!.full })
    }

    fun hasGroup(groupKey: String): Boolean = groupKey == "total" || groupFull(groupKey) != null

    fun availableGroups(): List<String> = buildList {
        add("total")
        if (hasGroup("arts")) add("arts")
        if (hasGroup("science")) add("science")
    }
}

data class Score(val value: Double?, val classRank: Int?, val gradeRank: Int?)

data class ScoreGroup(
    val key: String,
    val value: Double?,
    val full: Double?,
    val available: Boolean,
    val complete: Boolean,
    val classRank: Int?,
    val gradeRank: Int?,
) {
    fun rate(): Double? = if (complete && value != null && full != null && full > 0) value / full * 100.0 else null
}

data class GroupStats(val count: Int, val average: Double?, val max: Double?, val min: Double?)

data class Record(
    val subs: Map<String, Score>,
    val total: Score,
    val scoreGroups: Map<String, ScoreGroup> = emptyMap(),
) {
    fun completeTotal(exam: Exam): Double? = total.value?.takeIf { total ->
        exam.full > 0 && total >= 0 && total <= exam.full && exam.subjects.isNotEmpty() &&
            exam.subjects.all { subject -> subs[subject.key]?.value?.let { it >= 0 && it <= subject.full && subject.full > 0 } == true }
    }

    fun rate(exam: Exam) = completeTotal(exam)?.div(exam.full)?.times(100)

    /** 优先使用服务端下发的 score_groups（含准确班排/年排），缺失时按与服务端完全一致的口径本地兜底计算。 */
    fun groupScore(exam: Exam, groupKey: String): ScoreGroup {
        val server = scoreGroups[groupKey]
        if (server != null) return server
        if (groupKey == "total") {
            val v = completeTotal(exam)
            return ScoreGroup("total", v, exam.full.takeIf { it > 0 }, exam.subjects.isNotEmpty() && exam.full > 0, v != null, total.classRank, total.gradeRank)
        }
        val groupFull = exam.groupFull(groupKey)
        if (groupFull == null) {
            return ScoreGroup(groupKey, null, null, available = false, complete = false, classRank = null, gradeRank = null)
        }
        val byKey = exam.subjects.associateBy { it.key }
        val keys = exam.groupSubjectKeys(groupKey)
        val valid = keys.all { k ->
            val f = byKey[k]?.full ?: return@all false
            val s = subs[k]?.value ?: return@all false
            s.isFinite() && s >= 0.0 && s <= f
        }
        val sum = if (valid) round2(keys.sumOf { subs[it]!!.value!! }) else null
        return ScoreGroup(groupKey, sum, groupFull, available = true, complete = valid, classRank = null, gradeRank = null)
    }

    fun groupRate(exam: Exam, groupKey: String): Double? = groupScore(exam, groupKey).rate()
}

data class Student(val id: Int, val name: String, val sno: String, val classId: Int, val records: Map<Int, Record>)
data class SubjectAverage(val average: Double?, val count: Int)

data class Dataset(
    val user: User,
    val classes: List<SchoolClass>,
    val exams: List<Exam>,
    val students: List<Student>,
    val averages: Map<Int, Map<String, SubjectAverage>> = emptyMap(),
    val groupStats: Map<Int, Map<String, GroupStats>> = emptyMap(),
) {
    fun records(exam: Exam) = students.mapNotNull { s -> s.records[exam.id]?.let { s to it } }
    fun completeRecords(exam: Exam) = records(exam).filter { it.second.completeTotal(exam) != null }
    fun completeGroupRecords(exam: Exam, groupKey: String) =
        records(exam).filter { it.second.groupScore(exam, groupKey).let { g -> g.complete && g.value != null } }

    fun rate(exam: Exam, studentId: Int? = null): Double? = groupRate(exam, "total", studentId)

    fun groupRate(exam: Exam, groupKey: String, studentId: Int? = null): Double? {
        if (groupKey == "total") {
            val rows = students.filter { studentId == null || it.id == studentId }.mapNotNull { it.records[exam.id]?.rate(exam) }
            return rows.takeIf { it.isNotEmpty() }?.average()
        }
        val rows = students.filter { studentId == null || it.id == studentId }.mapNotNull { it.records[exam.id]?.groupRate(exam, groupKey) }
        return rows.takeIf { it.isNotEmpty() }?.average()
    }

    fun groupClassAverage(exam: Exam, groupKey: String): Double? {
        groupStats[exam.id]?.get(groupKey)?.average?.let { return it }
        val rows = students.mapNotNull { it.records[exam.id]?.groupScore(exam, groupKey)?.takeIf { g -> g.complete }?.value }
        return rows.takeIf { it.isNotEmpty() }?.average()
    }

    fun hasAnyArtsOrScience(): Boolean = exams.any { it.hasGroup("arts") || it.hasGroup("science") }

    /** 仅包含「全考（≥6 科）」的横向对比考试列表；若尚未录入任何全考，则回退全部考试避免页面空白。 */
    fun fullExams(): List<Exam> = exams.filter { it.isFullExam() }

    fun horizontalCompareExams(): List<Exam> = fullExams().ifEmpty { exams }

    fun nonFullExamCount(): Int = exams.count { !it.isFullExam() }

    fun subjectAverage(exam: Exam, subject: Subject, studentId: Int? = null): Double? {
        val rows = students.filter { studentId == null || it.id == studentId }.mapNotNull { it.records[exam.id]?.subs?.get(subject.key)?.value }
            .filter { it in 0.0..subject.full }
        return rows.takeIf { it.isNotEmpty() }?.average()
    }
}

fun JSONObject.numberOrNull(key: String): Double? = if (isNull(key)) null else optDouble(key).takeIf { it.isFinite() }
private fun JSONObject.rank(key: String) = numberOrNull(key)?.toInt()?.takeIf { it > 0 }
fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONObject.keysList(): List<String> = keys().asSequence().toList()
fun parseUser(obj: JSONObject) = User(obj.optInt("id"), obj.optString("name"), obj.optString("username"), obj.optString("role"), obj.optBoolean("must_change_password"))
fun parseClasses(array: JSONArray) = array.objects().map { SchoolClass(it.optInt("id"), it.optString("name"), it.optString("school"), it.optString("grade"), it.optString("term")) }
private fun parseScore(obj: JSONObject?) = Score(obj?.numberOrNull("s"), obj?.rank("cr"), obj?.rank("gr"))

private fun parseScoreGroups(obj: JSONObject?): Map<String, ScoreGroup> {
    if (obj == null) return emptyMap()
    return listOf("total", "arts", "science").mapNotNull { key ->
        val g = obj.optJSONObject(key) ?: return@mapNotNull null
        val v = g.numberOrNull("s")
        val f = g.numberOrNull("full")
        val avail = g.optBoolean("available", f != null && f > 0)
        val comp = g.optBoolean("complete", avail && v != null)
        key to ScoreGroup(key, v, f, avail, comp, g.rank("cr"), g.rank("gr"))
    }.toMap()
}

fun parseDataset(root: JSONObject): Dataset {
    val exams = root.optJSONArray("exams")?.objects().orEmpty().map { obj ->
        val subs = obj.optJSONObject("subjects") ?: JSONObject()
        val subjects = subs.keysList().map { key -> val s = subs.getJSONObject(key); Subject(key, s.optString("name", key), s.optDouble("full", 100.0)) }
        Exam(obj.getInt("id"), obj.optString("name"), obj.optString("short").ifBlank { obj.optString("name") }, obj.optString("date"), obj.optString("term"), subjects, obj.optDouble("total_full", subjects.sumOf { it.full }))
    }
    val students = root.optJSONArray("students")?.objects().orEmpty().map { obj ->
        val records = obj.optJSONObject("exams") ?: JSONObject()
        Student(obj.getInt("id"), obj.optString("name"), obj.optString("sno"), obj.optInt("class_id"), records.keysList().mapNotNull { key ->
            val id = key.toIntOrNull() ?: return@mapNotNull null
            val rec = records.getJSONObject(key)
            val subs = rec.optJSONObject("subs") ?: JSONObject()
            id to Record(
                subs = subs.keysList().associateWith { parseScore(subs.optJSONObject(it)) },
                total = parseScore(rec.optJSONObject("total")),
                scoreGroups = parseScoreGroups(rec.optJSONObject("score_groups")),
            )
        }.toMap())
    }
    val stats = root.optJSONObject("classStats") ?: JSONObject()
    val averages = stats.keysList().mapNotNull { key ->
        val id = key.toIntOrNull() ?: return@mapNotNull null
        val subs = stats.optJSONObject(key)?.optJSONObject("subs") ?: JSONObject()
        id to subs.keysList().associateWith { val sub = subs.getJSONObject(it); SubjectAverage(sub.numberOrNull("avg"), sub.optInt("n")) }
    }.toMap()
    val groupStats = stats.keysList().mapNotNull { key ->
        val id = key.toIntOrNull() ?: return@mapNotNull null
        val gs = stats.optJSONObject(key)?.optJSONObject("score_groups") ?: return@mapNotNull null
        id to listOf("total", "arts", "science").mapNotNull { gk ->
            val g = gs.optJSONObject(gk) ?: return@mapNotNull null
            gk to GroupStats(g.optInt("n"), g.numberOrNull("avg"), g.numberOrNull("max"), g.numberOrNull("min"))
        }.toMap()
    }.toMap()
    return Dataset(parseUser(root.getJSONObject("me")), parseClasses(root.optJSONArray("classes") ?: JSONArray()), exams, students, averages, groupStats)
}

fun displayNumber(value: Double?, decimals: Int = 1): String {
    if (value == null || !value.isFinite()) return "—"
    return if (value == value.toLong().toDouble()) value.toLong().toString() else String.format(Locale.CHINA, "%.${decimals}f", value)
}

/** 服务地址决定会话归属；调试包仅放行模拟器与本机 HTTP。 */
private fun isPrivateOrLocalHost(host: String): Boolean {
    val h = host.lowercase()
    if (h == "localhost" || h.endsWith(".local")) return true
    val parts = h.split('.')
    if (parts.size != 4) return false
    val nums = parts.map { it.toIntOrNull() ?: return false }
    if (nums.any { it !in 0..255 }) return false
    val (a, b) = nums[0] to nums[1]
    return a == 127 || a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
}

fun normalizeServer(input: String, allowLocalHttp: Boolean = true): String {
    val raw = input.trim()
    require(raw.isNotEmpty()) { "请输入您的服务器地址" }
    val uri = try { URI(raw) } catch (_: Exception) { throw IllegalArgumentException("请输入完整的服务地址，例如 https://your-domain.com") }
    require(uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null && (uri.path.isNullOrBlank() || uri.path == "/")) {
        "请输入服务根地址，例如 https://your-domain.com 或 http://192.168.1.10:3000"
    }
    val localHttp = allowLocalHttp && uri.scheme == "http" && isPrivateOrLocalHost(uri.host)
    require(uri.scheme == "https" || localHttp) { "公网服务地址请使用 HTTPS（仅本机与局域网地址允许 HTTP）" }
    return "${uri.scheme}://${uri.rawAuthority}".trimEnd('/')
}
