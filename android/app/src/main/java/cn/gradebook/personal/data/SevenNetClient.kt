package cn.gradebook.personal.data

import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.round

data class SevenNetSession(
    val ticket: String = "",
    val username: String = "",
    val studentName: String = "",
) {
    val isLoggedIn: Boolean get() = ticket.isNotBlank()

    fun toJson(): JSONObject = JSONObject()
        .put("ticket", ticket)
        .put("username", username)
        .put("studentName", studentName)

    companion object {
        fun fromJson(obj: JSONObject?): SevenNetSession? {
            if (obj == null) return null
            val t = obj.optString("ticket")
            if (t.isBlank()) return null
            return SevenNetSession(
                ticket = t,
                username = obj.optString("username"),
                studentName = obj.optString("studentName"),
            )
        }
    }
}

/**
 * 七天网络 / 七天学堂（7net.cc）成绩同步客户端：
 * - 支持账号密码登录（_septnet_document + 7netticket Cookie）、官方网页登录或直接粘贴 7netticket；
 * - 拉取已认领考试列表（Exam/claimExamList）、各科明细（scorereport/examInfo）与逐题得分（scorereport/subjectInfo）。
 */
class SevenNetClient(
    private val baseUrl: String = "https://student-m.7net.cc",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build(),
) {
    private val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE

    fun loginByPassword(username: String, password: String): SevenNetSession {
        val acc = username.trim()
        require(acc.isNotEmpty()) { "请输入七天网络账号/手机号" }
        require(password.isNotEmpty()) { "请输入七天网络密码" }
        val doc = JSONObject().put("Code", acc).put("Pass", password).toString()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("_septnet_document", doc)
            .build()
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/login")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Referer", "$baseUrl/")
            .post(body)
            .build()
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty().trim()
            if (!raw.startsWith("+OK")) {
                val msg = if (raw.startsWith("-ERR")) raw.removePrefix("-ERR").trim() else "七天网络登录失败"
                throw PlatformSyncException(SyncPlatform.SEVEN_NET, resp.code, msg.ifBlank { "七天网络登录失败，建议切换「官方网页登录」" })
            }
            val ticket = resp.headers("Set-Cookie")
                .map { it.substringBefore(";").trim() }
                .firstOrNull { it.startsWith("7netticket=") }
                ?.substringAfter("7netticket=")
                .orEmpty()
            if (ticket.isBlank()) {
                throw PlatformSyncException(SyncPlatform.SEVEN_NET, -1, "登录成功但未返回 7netticket 凭证")
            }
            val studentName = runCatching {
                val payload = raw.removePrefix("+OK").trim()
                if (payload.startsWith("{")) JSONObject(payload).optString("name") else ""
            }.getOrDefault("")
            SevenNetSession(ticket = ticket, username = acc, studentName = studentName)
        }
    }

    fun loginByTicket(rawInput: String): SevenNetSession {
        val cleaned = rawInput.trim()
        val ticket = if (cleaned.contains("7netticket=")) {
            cleaned.substringAfter("7netticket=").substringBefore(";").trim()
        } else cleaned
        require(ticket.isNotBlank()) { "请输入有效的 7netticket 凭证" }
        val session = SevenNetSession(ticket = ticket)
        // 验证 ticket 有效
        postSeptnet("/Exam/claimExamList", session, JSONObject().put("viewIndex", 1).put("viewLength", 5).put("score", 1))
        return session
    }

    fun syncAllExams(
        session: SevenNetSession,
        onProgress: (XinJiaoYuSyncProgress) -> Unit = {},
    ): PlatformSyncOutcome<SevenNetSession> {
        onProgress(XinJiaoYuSyncProgress("正在获取七天网络考试列表…"))
        val rawExams = mutableListOf<JSONObject>()
        var page = 1
        while (page <= 10) {
            val payload = postSeptnet(
                "/Exam/claimExamList",
                session,
                JSONObject().put("viewIndex", page).put("viewLength", 20).put("score", 1),
            )
            val list = when {
                payload.startsWith("[") -> JSONArray(payload).objects()
                payload.startsWith("{") -> {
                    val obj = JSONObject(payload)
                    obj.optJSONArray("List")?.objects()
                        ?: obj.optJSONArray("list")?.objects()
                        ?: obj.optJSONArray("records")?.objects()
                        ?: emptyList()
                }
                else -> emptyList()
            }
            if (list.isEmpty()) break
            rawExams.addAll(list)
            if (list.size < 20) break
            page++
        }

        val exams = mutableListOf<StoredExam>()
        val papers = mutableMapOf<String, PaperAnswerBundle>()
        val warnings = mutableListOf<String>()

        rawExams.forEachIndexed { idx, item ->
            val examGuid = listOf("examGuid", "ExamGuid", "guid", "id").firstNotNullOfOrNull {
                item.optString(it).takeIf(String::isNotBlank)
            }.orEmpty()
            if (examGuid.isBlank()) return@forEachIndexed
            val examName = listOf("examName", "ExamName", "name", "title").firstNotNullOfOrNull {
                item.optString(it).takeIf(String::isNotBlank)
            } ?: "未命名考试"
            val examDate = normalizeDate(
                listOf("examTime", "ExamTime", "createTime", "date").firstNotNullOfOrNull {
                    item.optString(it).takeIf(String::isNotBlank)
                }.orEmpty(),
            )
            onProgress(XinJiaoYuSyncProgress("正在同步「$examName」", idx + 1, rawExams.size))

            runCatching {
                val infoRaw = postSeptnet("/scorereport/examInfo", session, JSONObject().put("examGuid", examGuid))
                val infoObj = if (infoRaw.startsWith("{")) JSONObject(infoRaw) else JSONObject()
                val subjectList = infoObj.optJSONArray("List")?.objects().orEmpty()
                val subjects = mutableListOf<StoredSubjectScore>()

                subjectList.forEach { subObj ->
                    val subName = subObj.optString("kmName").ifBlank { subObj.optString("subject") }.trim()
                    if (subName.isBlank()) return@forEach
                    val key = resolveSubjectKey(subName)
                    val bundle = runCatching {
                        fetchSubjectQuestions(session, examGuid, subName, 0, key)
                    }.getOrNull()
                    if (bundle != null && bundle.items.isNotEmpty()) {
                        papers["$examGuid:$key"] = bundle
                    }
                    val sumScore = bundle?.items?.mapNotNull { it.score }?.takeIf { it.isNotEmpty() }?.sum()
                        ?: numOf(subObj, "myScore", "score")
                    val sumFull = bundle?.items?.mapNotNull { it.fullScore }?.takeIf { it.isNotEmpty() }?.sum()
                        ?: posNumOf(subObj, "fullScore", "totalScore")
                        ?: defaultFullForSubject(key)
                    subjects.add(
                        StoredSubjectScore(
                            key = key,
                            name = subName,
                            full = round2(sumFull),
                            score = sumScore?.let(::round2),
                            classAvg = numOf(subObj, "classAvg", "avgScore")?.let(::round2),
                            classRank = posIntOf(subObj, "classRank"),
                            gradeRank = posIntOf(subObj, "gradeRank"),
                            xjyCourseId = subName,
                        ),
                    )
                }

                val totalScore = if (subjects.isNotEmpty() && subjects.all { it.score != null }) {
                    round2(subjects.sumOf { it.score!! })
                } else numOf(infoObj, "myScore", "totalScore")
                val totalFull = subjects.sumOf { it.full }.takeIf { it > 0 }?.let(::round2)

                exams.add(
                    StoredExam(
                        id = 0,
                        name = examName,
                        shortName = if (examName.length <= 8) examName else examName.take(8),
                        date = examDate,
                        term = inferTerm(examDate),
                        source = SyncPlatform.SEVEN_NET.id,
                        externalId = examGuid,
                        subjects = subjects,
                        totalScore = totalScore,
                        totalFull = totalFull,
                        totalClassRank = posIntOf(infoObj, "classRank"),
                        totalGradeRank = posIntOf(infoObj, "gradeRank"),
                    ),
                )
            }.onFailure {
                warnings.add("考试「$examName」同步失败：${it.message}")
            }
        }

        val profile = session.studentName.takeIf(String::isNotBlank)?.let { PersonalProfile(name = it) }
        return PlatformSyncOutcome(session, profile, exams, papers, warnings)
    }

    fun fetchSubjectQuestions(
        session: SevenNetSession,
        examGuid: String,
        subjectName: String,
        localExamId: Int,
        subjectKey: String,
    ): PaperAnswerBundle {
        val raw = postSeptnet(
            "/scorereport/subjectInfo",
            session,
            JSONObject().put("examGuid", examGuid).put("subject", subjectName),
        )
        val arr = if (raw.startsWith("[")) JSONArray(raw) else JSONArray()
        val items = arr.objects().mapIndexed { idx, q ->
            val qNum = listOf("th", "questionNumber", "title", "name").firstNotNullOfOrNull {
                q.optString(it).takeIf(String::isNotBlank)
            } ?: (idx + 1).toString()
            QuestionAnswerItem(
                questionNumber = qNum,
                score = numOf(q, "myScore"),
                fullScore = posNumOf(q, "score", "fullScore"),
                studentAnswer = q.optString("myAnswer"),
                classAvgScore = numOf(q, "classAvg"),
                isSubjective = q.optInt("isSub", 0) == 1 || q.optString("myAnswer").isBlank(),
                gradedScanUrl = q.optString("pic").ifBlank { q.optString("scanUrl") },
            )
        }
        return PaperAnswerBundle(
            examId = localExamId,
            subjectKey = subjectKey,
            subjectName = subjectName,
            courseId = subjectName,
            fetchedAtMs = System.currentTimeMillis(),
            items = items,
        )
    }

    private fun postSeptnet(path: String, session: SevenNetSession, doc: JSONObject): String {
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("_septnet_document", doc.toString())
            .build()
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$path")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Referer", "$baseUrl/")
            .header("Cookie", "7netticket=${session.ticket}")
            .post(body)
            .build()
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty().trim()
            when {
                raw.startsWith("+OK") -> raw.removePrefix("+OK").trim()
                raw.startsWith("-ERR") -> {
                    val msg = raw.removePrefix("-ERR").trim()
                    throw PlatformSyncException(SyncPlatform.SEVEN_NET, resp.code, msg.ifBlank { "七天网络接口返回错误" })
                }
                else -> throw PlatformSyncException(SyncPlatform.SEVEN_NET, 401, "七天网络登录已超时，请重新登录")
            }
        }
    }

    private fun normalizeDate(raw: String): String {
        val m = Regex("(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})").find(raw)
        if (m != null) {
            return "${m.groupValues[1]}-${m.groupValues[2].padStart(2, '0')}-${m.groupValues[3].padStart(2, '0')}"
        }
        val ts = raw.trim().toLongOrNull()
        if (ts != null && ts > 1_000_000_000L) {
            val ms = if (ts < 10_000_000_000L) ts * 1000L else ts
            return Instant.ofEpochMilli(ms).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().format(dateFmt)
        }
        return ""
    }

    private fun inferTerm(date: String): String {
        val m = Regex("(\\d{4})-(\\d{2})-\\d{2}").find(date) ?: return ""
        val y = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        return if (month >= 9) "${y}-${y + 1}学年上学期"
        else if (month == 1) "${y - 1}-${y}学年上学期"
        else "${y - 1}-${y}学年下学期"
    }

    private fun numOf(obj: JSONObject, vararg keys: String): Double? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val v = when (val raw = obj.opt(k)) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull()
                else -> null
            }
            if (v != null && v.isFinite()) return v
        }
        return null
    }

    private fun posNumOf(obj: JSONObject, vararg keys: String): Double? = numOf(obj, *keys)?.takeIf { it > 0 }
    private fun posIntOf(obj: JSONObject, vararg keys: String): Int? = numOf(obj, *keys)?.toInt()?.takeIf { it > 0 }
    private fun round2(v: Double): Double = round(v * 100.0) / 100.0
}
