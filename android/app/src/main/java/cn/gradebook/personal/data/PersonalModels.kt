package cn.gradebook.personal.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.round

enum class SyncPlatform(
    val id: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val hostHint: String,
    val webLoginUrl: String,
) {
    XINJIAOYU(
        id = "xinjiaoyu",
        displayName = "新教育",
        shortName = "新教育",
        subtitle = "xinjiaoyu.com · 账密 / 短信 / 扫码",
        hostHint = "www.xinjiaoyu.com",
        webLoginUrl = "https://www.xinjiaoyu.com/auth/login",
    ),
    HAOFENSHU(
        id = "haofenshu",
        displayName = "好分数",
        shortName = "好分数",
        subtitle = "haofenshu.com · 账密 / 网页 / Cookie",
        hostHint = "hfs-be.yunxiao.com",
        webLoginUrl = "https://www.haofenshu.com/",
    ),
    ZHIXUE(
        id = "zhixue",
        displayName = "智学网",
        shortName = "智学网",
        subtitle = "zhixue.com · 官方网页 / Cookie",
        hostHint = "www.zhixue.com",
        webLoginUrl = "https://www.zhixue.com/wap_login.html",
    ),
    SEVEN_NET(
        id = "7net",
        displayName = "七天网络",
        shortName = "七天网络",
        subtitle = "7net.cc · 账密 / 网页 / Ticket",
        hostHint = "student-m.7net.cc",
        webLoginUrl = "https://student-m.7net.cc/",
    );

    companion object {
        fun fromId(id: String): SyncPlatform? = entries.find { it.id == id }
    }
}

data class SubjectPreset(val key: String, val name: String, val defaultFull: Double)

val STANDARD_SUBJECTS = listOf(
    SubjectPreset("yw", "语文", 150.0),
    SubjectPreset("sx", "数学", 150.0),
    SubjectPreset("yy", "英语", 150.0),
    SubjectPreset("wl", "物理", 100.0),
    SubjectPreset("hx", "化学", 100.0),
    SubjectPreset("sw", "生物", 100.0),
    SubjectPreset("zz", "政治", 100.0),
    SubjectPreset("ls", "历史", 100.0),
    SubjectPreset("dl", "地理", 100.0),
)

/** 将中文科目名标准化为成绩册通用科目键；非九科则生成稳定 slug。 */
fun resolveSubjectKey(name: String, fallbackId: String = ""): String {
    val n = name.trim()
    return when {
        n.contains("语文") -> "yw"
        n.contains("数学") -> "sx"
        n.contains("英语") || n.contains("外语") -> "yy"
        n.contains("物理") -> "wl"
        n.contains("化学") -> "hx"
        n.contains("生物") -> "sw"
        n.contains("政治") || n.contains("道法") || n.contains("道德与法治") || n.contains("思想") -> "zz"
        n.contains("历史") -> "ls"
        n.contains("地理") -> "dl"
        n.contains("日语") -> "ry"
        n.contains("俄语") -> "ey"
        n.contains("信息") -> "xxjs"
        n.contains("通用") -> "tyjs"
        n.contains("体育") -> "ty"
        n.contains("科学") -> "kx"
        fallbackId.isNotBlank() -> "sub_${fallbackId.replace(Regex("[^a-zA-Z0-9_]"), "")}"
        else -> "sub_${(n.hashCode() and 0x7fffffff).toString(36)}"
    }
}

fun defaultFullForSubject(key: String): Double = when (key) {
    "yw", "sx", "yy" -> 150.0
    else -> 100.0
}

private fun round2(v: Double): Double = round(v * 100.0) / 100.0

fun Double.scoreInputText(): String {
    if (!isFinite()) return ""
    return java.math.BigDecimal.valueOf(this).stripTrailingZeros().toPlainString()
}

data class PersonalProfile(
    val name: String = "我的成绩册",
    val school: String = "",
    val className: String = "",
    val grade: String = "",
    val studentNo: String = "",
    val term: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("school", school)
        .put("className", className)
        .put("grade", grade)
        .put("studentNo", studentNo)
        .put("term", term)

    companion object {
        fun fromJson(obj: JSONObject?): PersonalProfile {
            if (obj == null) return PersonalProfile()
            return PersonalProfile(
                name = obj.optString("name").ifBlank { "我的成绩册" },
                school = obj.optString("school"),
                className = obj.optString("className"),
                grade = obj.optString("grade"),
                studentNo = obj.optString("studentNo"),
                term = obj.optString("term"),
            )
        }
    }
}

data class StoredSubjectScore(
    val key: String,
    val name: String,
    val full: Double,
    val score: Double? = null,
    val classAvg: Double? = null,
    val gradeAvg: Double? = null,
    val classRank: Int? = null,
    val gradeRank: Int? = null,
    val jointRank: Int? = null,
    val academicGrade: String = "",
    val xjyCourseId: String = "",
) {
    /** 远端平台的科目/试卷 ID（新教育 courseId / 好分数 paperId / 智学网 paperId / 七天网络科目名）。 */
    val remotePaperId: String get() = xjyCourseId

    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("name", name)
        put("full", full)
        score?.let { put("score", it) }
        classAvg?.let { put("classAvg", it) }
        gradeAvg?.let { put("gradeAvg", it) }
        classRank?.let { put("classRank", it) }
        gradeRank?.let { put("gradeRank", it) }
        jointRank?.let { put("jointRank", it) }
        if (academicGrade.isNotBlank()) put("academicGrade", academicGrade)
        if (xjyCourseId.isNotBlank()) put("xjyCourseId", xjyCourseId)
    }

    companion object {
        fun fromJson(obj: JSONObject): StoredSubjectScore = StoredSubjectScore(
            key = obj.optString("key"),
            name = obj.optString("name"),
            full = obj.optDouble("full", 100.0).takeIf { it.isFinite() && it > 0 } ?: 100.0,
            score = obj.numberOrNull("score"),
            classAvg = obj.numberOrNull("classAvg"),
            gradeAvg = obj.numberOrNull("gradeAvg"),
            classRank = obj.numberOrNull("classRank")?.toInt()?.takeIf { it > 0 },
            gradeRank = obj.numberOrNull("gradeRank")?.toInt()?.takeIf { it > 0 },
            jointRank = obj.numberOrNull("jointRank")?.toInt()?.takeIf { it > 0 },
            academicGrade = obj.optString("academicGrade"),
            xjyCourseId = obj.optString("xjyCourseId"),
        )
    }
}

data class StoredExam(
    val id: Int,
    val name: String,
    val shortName: String = "",
    val date: String = "",
    val term: String = "",
    val source: String = "manual", // manual | xinjiaoyu | demo
    val externalId: String = "",
    val manualOverride: Boolean = false,
    val subjects: List<StoredSubjectScore> = emptyList(),
    val totalScore: Double? = null,
    val totalFull: Double? = null,
    val totalClassAvg: Double? = null,
    val totalGradeAvg: Double? = null,
    val totalClassRank: Int? = null,
    val totalGradeRank: Int? = null,
    val totalJointRank: Int? = null,
    val academicGrade: String = "",
    val paperCachedSubjects: Set<String> = emptySet(),
) {
    val isFromXinJiaoYu: Boolean get() = source == "xinjiaoyu" && externalId.isNotBlank()
    val syncPlatform: SyncPlatform? get() = if (externalId.isNotBlank()) SyncPlatform.fromId(source) else null
    val isRemoteSynced: Boolean get() = syncPlatform != null

    fun sourceLabel(): String = when (source) {
        "xinjiaoyu" -> "新教育同步"
        "haofenshu" -> "好分数同步"
        "zhixue" -> "智学网同步"
        "7net" -> "七天网络同步"
        "import_sheet" -> "成绩单导入"
        "demo" -> "示例数据"
        else -> "手动录入"
    }

    fun resolvedFull(): Double {
        val explicit = totalFull?.takeIf { it.isFinite() && it > 0 }
        val sum = subjects.sumOf { it.full }
        return explicit ?: if (sum > 0) round2(sum) else 0.0
    }

    fun resolvedTotalScore(): Double? {
        if (totalScore != null && totalScore.isFinite() && totalScore >= 0) return round2(totalScore)
        if (subjects.isEmpty()) return null
        if (subjects.any { it.score == null || !it.score.isFinite() || it.score < 0 }) return null
        return round2(subjects.sumOf { it.score!! })
    }

    fun resolvedShortName(): String = shortName.trim().ifBlank {
        if (name.length <= 8) name else name.take(8)
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("shortName", shortName)
        put("date", date)
        put("term", term)
        put("source", source)
        if (externalId.isNotBlank()) put("externalId", externalId)
        if (manualOverride) put("manualOverride", true)
        put("subjects", JSONArray().apply { subjects.forEach { put(it.toJson()) } })
        totalScore?.let { put("totalScore", it) }
        totalFull?.let { put("totalFull", it) }
        totalClassAvg?.let { put("totalClassAvg", it) }
        totalGradeAvg?.let { put("totalGradeAvg", it) }
        totalClassRank?.let { put("totalClassRank", it) }
        totalGradeRank?.let { put("totalGradeRank", it) }
        totalJointRank?.let { put("totalJointRank", it) }
        if (academicGrade.isNotBlank()) put("academicGrade", academicGrade)
        if (paperCachedSubjects.isNotEmpty()) {
            put("paperCachedSubjects", JSONArray().apply { paperCachedSubjects.sorted().forEach { put(it) } })
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): StoredExam {
            val subArr = obj.optJSONArray("subjects")?.objects().orEmpty().map(StoredSubjectScore::fromJson)
            val cached = obj.optJSONArray("paperCachedSubjects")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }.toSet()
            }.orEmpty()
            return StoredExam(
                id = obj.optInt("id"),
                name = obj.optString("name"),
                shortName = obj.optString("shortName"),
                date = obj.optString("date"),
                term = obj.optString("term"),
                source = obj.optString("source", "manual").ifBlank { "manual" },
                externalId = obj.optString("externalId"),
                manualOverride = obj.optBoolean("manualOverride", false),
                subjects = subArr,
                totalScore = obj.numberOrNull("totalScore"),
                totalFull = obj.numberOrNull("totalFull"),
                totalClassAvg = obj.numberOrNull("totalClassAvg"),
                totalGradeAvg = obj.numberOrNull("totalGradeAvg"),
                totalClassRank = obj.numberOrNull("totalClassRank")?.toInt()?.takeIf { it > 0 },
                totalGradeRank = obj.numberOrNull("totalGradeRank")?.toInt()?.takeIf { it > 0 },
                totalJointRank = obj.numberOrNull("totalJointRank")?.toInt()?.takeIf { it > 0 },
                academicGrade = obj.optString("academicGrade"),
                paperCachedSubjects = cached,
            )
        }
    }
}

data class QuestionAnswerItem(
    val questionNumber: String,
    val score: Double?,
    val fullScore: Double?,
    val studentAnswer: String = "",
    val classAvgScore: Double? = null,
    val classRatio: Double? = null,
    val gradeRatio: Double? = null,
    val isSubjective: Boolean = false,
    val gradedScanUrl: String = "",
    val rawScanUrl: String = "",
    val excellentScanUrls: List<String> = emptyList(),
) {
    val isFullMark: Boolean
        get() = score != null && fullScore != null && fullScore > 0 && score >= fullScore - 1e-6

    val isZero: Boolean
        get() = score != null && score <= 1e-6

    fun toJson(): JSONObject = JSONObject().apply {
        put("questionNumber", questionNumber)
        score?.let { put("score", it) }
        fullScore?.let { put("fullScore", it) }
        if (studentAnswer.isNotBlank()) put("studentAnswer", studentAnswer)
        classAvgScore?.let { put("classAvgScore", it) }
        classRatio?.let { put("classRatio", it) }
        gradeRatio?.let { put("gradeRatio", it) }
        put("isSubjective", isSubjective)
        if (gradedScanUrl.isNotBlank()) put("gradedScanUrl", gradedScanUrl)
        if (rawScanUrl.isNotBlank()) put("rawScanUrl", rawScanUrl)
        if (excellentScanUrls.isNotEmpty()) {
            put("excellentScanUrls", JSONArray().apply { excellentScanUrls.forEach { put(it) } })
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): QuestionAnswerItem {
            val topUrls = obj.optJSONArray("excellentScanUrls")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
            }.orEmpty()
            return QuestionAnswerItem(
                questionNumber = obj.optString("questionNumber"),
                score = obj.numberOrNull("score"),
                fullScore = obj.numberOrNull("fullScore"),
                studentAnswer = obj.optString("studentAnswer"),
                classAvgScore = obj.numberOrNull("classAvgScore"),
                classRatio = obj.numberOrNull("classRatio"),
                gradeRatio = obj.numberOrNull("gradeRatio"),
                isSubjective = obj.optBoolean("isSubjective", false),
                gradedScanUrl = obj.optString("gradedScanUrl"),
                rawScanUrl = obj.optString("rawScanUrl"),
                excellentScanUrls = topUrls,
            )
        }
    }
}

data class PaperAnswerBundle(
    val examId: Int,
    val subjectKey: String,
    val subjectName: String,
    val courseId: String = "",
    val fetchedAtMs: Long = System.currentTimeMillis(),
    val items: List<QuestionAnswerItem> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("examId", examId)
        put("subjectKey", subjectKey)
        put("subjectName", subjectName)
        if (courseId.isNotBlank()) put("courseId", courseId)
        put("fetchedAtMs", fetchedAtMs)
        put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): PaperAnswerBundle = PaperAnswerBundle(
            examId = obj.optInt("examId"),
            subjectKey = obj.optString("subjectKey"),
            subjectName = obj.optString("subjectName"),
            courseId = obj.optString("courseId"),
            fetchedAtMs = obj.optLong("fetchedAtMs"),
            items = obj.optJSONArray("items")?.objects().orEmpty().map(QuestionAnswerItem::fromJson),
        )
    }
}

data class PersonalStoreSnapshot(
    val schemaVersion: Int = 1,
    val profile: PersonalProfile = PersonalProfile(),
    val exams: List<StoredExam> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
) {
    fun orderedExams(): List<StoredExam> = exams.sortedWith(
        compareBy<StoredExam> { it.date.ifBlank { "9999-99-99" } }.thenBy { it.id },
    )

    fun hasDemoExams(): Boolean = exams.any { it.source == "demo" }

    fun toDataset(): Dataset {
        val sorted = orderedExams()
        val user = User(
            id = 1,
            name = profile.name.ifBlank { "我的成绩册" },
            username = profile.studentNo.ifBlank { "personal" },
            role = "student",
        )
        val latestTerm = sorted.lastOrNull { it.term.isNotBlank() }?.term
            ?: profile.term.ifBlank { "个人成长档案" }
        val schoolClass = SchoolClass(
            id = 1,
            name = profile.className.ifBlank { "个人档案" },
            school = profile.school.ifBlank { "单机本地" },
            grade = profile.grade,
            term = latestTerm,
        )
        val uiExams = sorted.map { se ->
            val subs = se.subjects.map { Subject(it.key, it.name, it.full) }
            Exam(
                id = se.id,
                name = se.name,
                short = se.resolvedShortName(),
                date = se.date,
                term = se.term,
                subjects = subs,
                full = se.resolvedFull(),
            )
        }
        val records = mutableMapOf<Int, Record>()
        val averages = mutableMapOf<Int, Map<String, SubjectAverage>>()
        val groupStats = mutableMapOf<Int, Map<String, GroupStats>>()

        sorted.zip(uiExams).forEach { (se, exam) ->
            val subsMap = se.subjects.associate { sub ->
                sub.key to Score(sub.score, sub.classRank, sub.gradeRank)
            }
            val totalVal = se.resolvedTotalScore()
            val totalScoreObj = Score(totalVal, se.totalClassRank, se.totalGradeRank)
            val totalGroup = ScoreGroup(
                key = "total",
                value = totalVal,
                full = exam.full.takeIf { it > 0 },
                available = exam.subjects.isNotEmpty() && exam.full > 0,
                complete = totalVal != null && exam.subjects.isNotEmpty() &&
                    exam.subjects.all { s -> subsMap[s.key]?.value?.let { it in 0.0..s.full } == true },
                classRank = se.totalClassRank,
                gradeRank = se.totalGradeRank,
            )
            val groups = mutableMapOf("total" to totalGroup)
            val rawRec = Record(subsMap, totalScoreObj)
            listOf("arts", "science").forEach { gk ->
                if (exam.hasGroup(gk)) {
                    groups[gk] = rawRec.groupScore(exam, gk)
                }
            }
            records[exam.id] = Record(subsMap, totalScoreObj, groups)

            val subAvgs = se.subjects.mapNotNull { sub ->
                sub.classAvg?.takeIf { it.isFinite() && it >= 0 }?.let { avg ->
                    sub.key to SubjectAverage(avg, count = 2)
                }
            }.toMap()
            if (subAvgs.isNotEmpty()) averages[exam.id] = subAvgs

            val gs = mutableMapOf<String, GroupStats>()
            val computedTotalAvg = se.totalClassAvg?.takeIf { it.isFinite() && it >= 0 }
                ?: if (se.subjects.isNotEmpty() && se.subjects.all { it.classAvg != null }) {
                    round2(se.subjects.sumOf { it.classAvg!! })
                } else null
            if (computedTotalAvg != null) {
                gs["total"] = GroupStats(count = 2, average = computedTotalAvg, max = null, min = null)
            }
            listOf("arts" to ARTS_SUBJECT_KEYS, "science" to SCIENCE_SUBJECT_KEYS).forEach { (gk, keys) ->
                if (exam.hasGroup(gk)) {
                    val byKey = se.subjects.associateBy { it.key }
                    if (keys.all { byKey[it]?.classAvg != null }) {
                        gs[gk] = GroupStats(
                            count = 2,
                            average = round2(keys.sumOf { byKey[it]!!.classAvg!! }),
                            max = null,
                            min = null,
                        )
                    }
                }
            }
            if (gs.isNotEmpty()) groupStats[exam.id] = gs
        }

        val student = Student(
            id = 1,
            name = user.name,
            sno = profile.studentNo,
            classId = 1,
            records = records,
        )
        return Dataset(
            user = user,
            classes = listOf(schoolClass),
            exams = uiExams,
            students = listOf(student),
            averages = averages,
            groupStats = groupStats,
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("updatedAtMs", updatedAtMs)
        put("profile", profile.toJson())
        put("exams", JSONArray().apply { exams.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(obj: JSONObject): PersonalStoreSnapshot {
            val exams = obj.optJSONArray("exams")?.objects().orEmpty().map(StoredExam::fromJson)
            return PersonalStoreSnapshot(
                schemaVersion = obj.optInt("schemaVersion", 1),
                profile = PersonalProfile.fromJson(obj.optJSONObject("profile")),
                exams = exams,
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
            )
        }
    }
}
