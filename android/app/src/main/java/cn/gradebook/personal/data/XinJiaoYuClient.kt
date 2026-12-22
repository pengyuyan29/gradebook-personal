package cn.gradebook.personal.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.round

class XinJiaoYuException(val code: Int, message: String) : IOException(message)

data class XinJiaoYuSession(
    val token: String = "",
    val accessToken: String = "",
    val safeCode: String = "",
    val clientSessionId: String = "",
    val tokenExpiresAtMs: Long = 0L,
    val username: String = "",
    val userId: String = "",
    val studentId: String = "",
    val schoolId: String = "",
    val classId: String = "",
    val studentName: String = "",
    val schoolName: String = "",
    val className: String = "",
    val gradeName: String = "",
    val roleTypeId: String = "",
) {
    val isLoggedIn: Boolean get() = token.isNotBlank() && studentId.isNotBlank()

    fun toPersonalProfile(): PersonalProfile = PersonalProfile(
        name = studentName.ifBlank { username.ifBlank { "我的成绩册" } },
        school = schoolName,
        className = className,
        grade = gradeName,
        studentNo = username,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("token", token)
        put("accessToken", accessToken)
        put("safeCode", safeCode)
        put("clientSessionId", clientSessionId)
        put("tokenExpiresAtMs", tokenExpiresAtMs)
        put("username", username)
        put("userId", userId)
        put("studentId", studentId)
        put("schoolId", schoolId)
        put("classId", classId)
        put("studentName", studentName)
        put("schoolName", schoolName)
        put("className", className)
        put("gradeName", gradeName)
        put("roleTypeId", roleTypeId)
    }

    companion object {
        fun fromJson(obj: JSONObject?): XinJiaoYuSession? {
            if (obj == null) return null
            val token = obj.optString("token")
            if (token.isBlank()) return null
            return XinJiaoYuSession(
                token = token,
                accessToken = obj.optString("accessToken"),
                safeCode = obj.optString("safeCode"),
                clientSessionId = obj.optString("clientSessionId"),
                tokenExpiresAtMs = obj.optLong("tokenExpiresAtMs", 0L),
                username = obj.optString("username"),
                userId = obj.optString("userId"),
                studentId = obj.optString("studentId"),
                schoolId = obj.optString("schoolId"),
                classId = obj.optString("classId"),
                studentName = obj.optString("studentName"),
                schoolName = obj.optString("schoolName"),
                className = obj.optString("className"),
                gradeName = obj.optString("gradeName"),
                roleTypeId = obj.optString("roleTypeId"),
            )
        }
    }
}

data class XinJiaoYuQrCode(
    val qrCodeId: String,
    val content: String,
    val session: XinJiaoYuSession,
)

data class XinJiaoYuQrPollResult(
    val state: Int, // 0=待扫码 1=已扫码待确认 2=登录成功 3/4/5=过期或取消
    val session: XinJiaoYuSession? = null,
)

data class XinJiaoYuSchoolYear(
    val schoolYearName: String,
    val gradeId: String,
    val gradeName: String,
    val startTime: String,
    val endTime: String,
    val isHistory: Boolean,
)

data class XinJiaoYuExamSummary(
    val examId: String,
    val examName: String,
    val examDate: String,
    val schoolYearName: String,
    val gradeName: String,
    val hasStudyReport: Boolean,
    val hasTemporary: Boolean,
)

data class XinJiaoYuSyncProgress(
    val stage: String,
    val current: Int = 0,
    val total: Int = 0,
)

data class XinJiaoYuSyncOutcome(
    val session: XinJiaoYuSession,
    val profile: PersonalProfile,
    val exams: List<StoredExam>,
    val papers: Map<String, PaperAnswerBundle>, // key = "$externalExamId:$subjectKey"
    val warnings: List<String>,
)

/**
 * 新教育智能平台（xinjiaoyu.com）原生 HTTP 同步客户端（方案 A）：
 * - 支持账密登录、手机短信验证码登录、扫码登录（含轮询）及 Token 自动续期；
 * - 支持自动识别学生账号与家长账号（自动读取绑定学生信息）；
 * - 拉取历年学年考试列表、各科与总分详情（得分/满分/班均/年均/班排/年排/联考排名/等第）及小题得分与答题卡扫描件。
 */
class XinJiaoYuClient(
    private val baseUrl: String = "https://www.xinjiaoyu.com",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build(),
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE

    fun ensureSafeCode(current: XinJiaoYuSession = XinJiaoYuSession()): XinJiaoYuSession {
        if (current.safeCode.isNotBlank() && current.clientSessionId.isNotBlank()) return current
        val sessionId = current.clientSessionId.ifBlank { XinJiaoYuCrypto.generateClientSessionId() }
        val t = System.currentTimeMillis()
        val sign = XinJiaoYuCrypto.safeCodeSign(sessionId, t)
        val url = (baseUrl.trimEnd('/') + "/api/v3/server_system/system/code").toHttpUrl().newBuilder()
            .addQueryParameter("clientSessionId", sessionId)
            .addQueryParameter("t", t.toString())
            .addQueryParameter("client", XinJiaoYuCrypto.CLIENT_TYPE)
            .addQueryParameter("encrypt", sign)
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("platformType", "1")
            .header("clientSession", sessionId)
            .header("client", XinJiaoYuCrypto.CLIENT_TYPE)
            .header("User-Agent", CHROME_UA)
            .header("Referer", "$baseUrl/")
            .get()
            .build()
        val resp = executeJson(req)
        val encrypted = resp.optString("data")
        if (encrypted.isBlank()) throw XinJiaoYuException(resp.optInt("code", -1), "获取新教育会话安全码失败")
        val plainSafeCode = runCatching { XinJiaoYuCrypto.aesDecrypt(encrypted) }.getOrElse {
            throw XinJiaoYuException(-1, "解析新教育会话安全码失败")
        }
        return current.copy(safeCode = plainSafeCode, clientSessionId = sessionId)
    }

    /** 方式 1：账号 / 手机号 + 密码登录 */
    fun loginByPassword(account: String, password: String, base: XinJiaoYuSession = XinJiaoYuSession()): XinJiaoYuSession {
        val acc = account.trim()
        require(acc.isNotEmpty()) { "请输入新教育账号或手机号" }
        require(password.isNotEmpty()) { "请输入登录密码" }
        val pre = ensureSafeCode(base)
        val t = System.currentTimeMillis()
        val body = JSONObject()
            .put("username", XinJiaoYuCrypto.aesEncrypt(acc))
            .put("password", XinJiaoYuCrypto.aesEncrypt(password))
            .put("t", t)
        val resp = postJson("/api/v3/server_system/auth/login", pre, body, checkSuccess = false)
        return handleLoginResponse(resp, pre, fallbackUsername = acc)
    }

    /** 方式 2A：发送手机短信验证码 */
    fun sendSmsCode(phone: String, base: XinJiaoYuSession = XinJiaoYuSession()): XinJiaoYuSession {
        val cleanPhone = phone.trim()
        require(Regex("^1[3-9]\\d{9}$").matches(cleanPhone)) { "请输入正确的 11 位手机号" }
        val pre = ensureSafeCode(base)
        val t = System.currentTimeMillis()
        val body = JSONObject()
            .put("mobile", XinJiaoYuCrypto.aesEncrypt(cleanPhone))
            .put("t", t)
            .put("encrypt", XinJiaoYuCrypto.smsSendSign(pre.safeCode, cleanPhone, t))
            .put("checkPhoneBeforeLogin", true)
        postJson("/api/v3/server_system/system/sms/verify/code", pre, body)
        return pre
    }

    /** 方式 2B：手机短信验证码登录 */
    fun loginBySms(phone: String, smsCode: String, base: XinJiaoYuSession = XinJiaoYuSession()): XinJiaoYuSession {
        val cleanPhone = phone.trim()
        val code = smsCode.trim()
        require(Regex("^1[3-9]\\d{9}$").matches(cleanPhone)) { "请输入正确的 11 位手机号" }
        require(Regex("^\\d{4,6}$").matches(code)) { "请输入短信验证码" }
        val pre = ensureSafeCode(base)
        val t = System.currentTimeMillis()
        val body = JSONObject()
            .put("mobile", XinJiaoYuCrypto.aesEncrypt(cleanPhone))
            .put("code", code)
            .put("t", t)
            .put("encrypt", XinJiaoYuCrypto.smsLoginSign(pre.safeCode, cleanPhone, code, t))
        val resp = postJson("/api/v3/server_system/auth/login/mobile", pre, body, checkSuccess = false)
        return handleLoginResponse(resp, pre, fallbackUsername = cleanPhone)
    }

    /** 方式 3A：申请扫码登录二维码 */
    fun createLoginQrCode(base: XinJiaoYuSession = XinJiaoYuSession()): XinJiaoYuQrCode {
        val pre = ensureSafeCode(base)
        val resp = getJson("/api/v3/server_system/auth/login/qrcode/content", pre, mapOf("type" to "h5"))
        val data = resp.optJSONObject("data") ?: throw XinJiaoYuException(-1, "未能获取到登录二维码数据")
        val qrId = listOf("qrcode", "qrCode", "code", "id", "key").firstNotNullOfOrNull {
            data.optString(it).takeIf(String::isNotBlank)
        }.orEmpty()
        val content = listOf("content", "url", "qrCodeUrl", "qrcodeUrl", "qrcode", "qrCode").firstNotNullOfOrNull {
            data.optString(it).takeIf(String::isNotBlank)
        } ?: qrId
        if (content.isBlank()) throw XinJiaoYuException(-1, "二维码内容为空，请重试")
        return XinJiaoYuQrCode(qrCodeId = qrId.ifBlank { content }, content = content, session = pre)
    }

    /** 方式 3B：轮询扫码登录状态 */
    fun pollLoginQrCode(qrCodeId: String, pre: XinJiaoYuSession): XinJiaoYuQrPollResult {
        val resp = getJson("/api/v3/server_system/auth/login/qrcode/state", pre, mapOf("qrcode" to qrCodeId))
        val data = resp.optJSONObject("data") ?: return XinJiaoYuQrPollResult(0)
        val state = data.optInt("state", 0)
        if (state == 2) {
            val loginObj = data.optJSONObject("login") ?: data
            val parsed = parseLoginData(loginObj, pre, fallbackUsername = "")
            val resolved = resolveParentStudentIfNeeded(parsed)
            return XinJiaoYuQrPollResult(2, resolved)
        }
        return XinJiaoYuQrPollResult(state)
    }

    /** Token 过期前 10 分钟内自动续期 */
    fun refreshTokenIfNeeded(session: XinJiaoYuSession): XinJiaoYuSession {
        val pre = ensureSafeCode(session)
        if (pre.token.isBlank() || pre.username.isBlank()) return pre
        val now = System.currentTimeMillis()
        if (pre.tokenExpiresAtMs <= 0L || pre.tokenExpiresAtMs - now >= 600_000L) return pre
        val body = JSONObject().put("username", XinJiaoYuCrypto.aesEncrypt(pre.username))
        val resp = runCatching { postJson("/api/v3/server_system/auth/refresh/login", pre, body) }.getOrNull()
            ?: return pre
        val data = resp.optJSONObject("data") ?: return pre
        val nextToken = data.optString("token").ifBlank { pre.token }
        val nextAccess = data.optString("accessToken").ifBlank { pre.accessToken }
        val duration = data.optLong("tokenEffectDuration", 0L)
        return pre.copy(
            token = nextToken,
            accessToken = nextAccess,
            tokenExpiresAtMs = if (duration > 0) now + duration else pre.tokenExpiresAtMs,
        )
    }

    /** 拉取历年学年列表 */
    fun fetchSchoolYears(session: XinJiaoYuSession): List<XinJiaoYuSchoolYear> {
        val body = JSONObject().put("studentId", session.studentId)
        val resp = runCatching {
            postJson("/api/v3/server_school/school/student/grade/schoolYear", session, body)
        }.getOrElse {
            getJson("/api/v3/server_school/school/student/grade/schoolYear", session, mapOf("studentId" to session.studentId))
        }
        val arr = resp.optJSONArray("data") ?: return defaultFallbackSchoolYear()
        val parsed = arr.objects().mapNotNull { obj ->
            val yearName = obj.optString("schoolYearName").trim()
            if (yearName.isBlank()) return@mapNotNull null
            XinJiaoYuSchoolYear(
                schoolYearName = yearName,
                gradeId = obj.optString("gradeId"),
                gradeName = obj.optString("gradeName"),
                startTime = normalizeDateString(obj.optString("startTime")).ifBlank { yearStartFallback(yearName) },
                endTime = normalizeDateString(obj.optString("endTime")).ifBlank { LocalDate.now().plusDays(15).format(dateFmt) },
                isHistory = obj.optBoolean("isHistory", false),
            )
        }
        return parsed.ifEmpty { defaultFallbackSchoolYear() }
    }

    /** 分页拉取某学年全部考试 */
    fun fetchExamsInYear(session: XinJiaoYuSession, year: XinJiaoYuSchoolYear): List<XinJiaoYuExamSummary> {
        val results = mutableListOf<XinJiaoYuExamSummary>()
        var page = 1
        val size = 50
        while (page <= 10) {
            val body = JSONObject()
                .put("keywords", "")
                .put("courseId", "")
                .put("startTime", year.startTime)
                .put("endTime", year.endTime)
                .put("schoolYearName", year.schoolYearName)
                .put("current", page)
                .put("size", size)
            val resp = postJson("/api/v3/server_exam_new/exam/situation/student/page", session, body)
            val data = resp.optJSONObject("data") ?: break
            val records = data.optJSONArray("records")?.objects().orEmpty()
            records.forEach { rec ->
                val examId = rec.optString("examId").ifBlank { rec.optString("id") }
                if (examId.isBlank()) return@forEach
                val examName = rec.optString("examName").ifBlank { rec.optString("name", "未命名考试") }
                val rawDate = listOf("examStartTime", "examTime", "createTime", "startTime").firstNotNullOfOrNull {
                    rec.optString(it).takeIf(String::isNotBlank)
                }.orEmpty()
                results.add(
                    XinJiaoYuExamSummary(
                        examId = examId,
                        examName = examName,
                        examDate = normalizeDateString(rawDate),
                        schoolYearName = year.schoolYearName,
                        gradeName = year.gradeName,
                        hasStudyReport = rec.optBoolean("study", true),
                        hasTemporary = rec.optBoolean("temporary", false),
                    ),
                )
            }
            val total = data.optInt("total", results.size)
            if (records.size < size || results.size >= total) break
            page++
        }
        return results
    }

    /** 拉取单场考试总分与各科成绩详情（含班均/年均/班排/年排） */
    fun fetchExamDetail(
        session: XinJiaoYuSession,
        summary: XinJiaoYuExamSummary,
        preferAssignedScore: Boolean = false,
    ): StoredExam? {
        val perm = runCatching { fetchPermissionFlags(session, summary.examId) }.getOrNull()
        val body = JSONObject()
            .put("isTeacher", false)
            .put("studentId", session.studentId)
            .put("schoolId", session.schoolId)
            .put("examId", summary.examId)
            .put("assigned", if (preferAssignedScore) "1" else "0")
            .put("courseCombination", 0)
        var data = runCatching {
            postJson("/api/v3/server_exam_report/track/student/course/score/summary", session, body).optJSONObject("data")
        }.getOrNull()

        if (data == null || (data.optJSONArray("courseScoreList") == null && data.numberOrNull("score") == null)) {
            val fallbackBody = JSONObject()
                .put("examId", summary.examId)
                .put("studentId", session.studentId)
                .put("schoolId", session.schoolId)
            data = runCatching {
                postJson("/api/v3/server_exam_report/report/student/studentScore", session, fallbackBody).optJSONObject("data")
            }.getOrNull()
        }
        if (data == null) return null

        val rawList = data.optJSONArray("courseScoreList")
            ?: data.optJSONArray("courseList")
            ?: data.optJSONArray("list")
            ?: JSONArray()

        val subjects = rawList.objects().mapNotNull { item ->
            val courseId = item.optString("courseId").ifBlank { item.optString("id") }
            val courseName = item.optString("courseName").ifBlank { item.optString("name") }.trim()
            if (courseName.isBlank() || courseName == "总分" || courseId == "1") return@mapNotNull null
            val key = resolveSubjectKey(courseName, courseId)
            val full = firstPositiveNumber(item, "fullScore", "totalScore", "paperScore", "maxScore")
                ?: defaultFullForSubject(key)
            val status = item.optInt("examStatus", 0)
            val scoreAllowed = perm?.score != false && item.optBoolean("scoreFlag", true)
            val rawScore = if (status == 3) 0.0 else firstNumber(item, "score", "studentScore", "originScore")
            val score = if (scoreAllowed) rawScore?.takeIf { it in 0.0..full } else null
            val classAvg = if (perm?.classAvg != false && item.optBoolean("classAvgScoreFlag", true)) {
                firstNumber(item, "classAvgScore", "classAvg")
            } else null
            val gradeAvg = if (perm?.gradeAvg != false && item.optBoolean("gradeAvgScoreFlag", true)) {
                firstNumber(item, "gradeAvgScore", "gradeAvg")
            } else null
            val classRank = if (perm?.classRank != false && item.optBoolean("classRankFlag", true)) {
                firstPositiveInt(item, "classRank")
            } else null
            val gradeRank = if (perm?.gradeRank != false && item.optBoolean("gradeRankFlag", true)) {
                firstPositiveInt(item, "gradeRank")
            } else null
            val jointRank = if (perm?.jointRank != false && item.optBoolean("jointRankFlag", true)) {
                firstPositiveInt(item, "jointRank")
            } else null
            StoredSubjectScore(
                key = key,
                name = courseName,
                full = round2(full),
                score = score?.let(::round2),
                classAvg = classAvg?.let(::round2),
                gradeAvg = gradeAvg?.let(::round2),
                classRank = classRank,
                gradeRank = gradeRank,
                jointRank = jointRank,
                academicGrade = item.optString("academicGrade"),
                xjyCourseId = courseId,
            )
        }

        val totalScoreRaw = if (perm?.score != false) firstNumber(data, "score", "totalScore", "studentScore") else null
        val totalFullRaw = firstPositiveNumber(data, "fullScore", "paperTotalScore")
            ?: subjects.sumOf { it.full }.takeIf { it > 0 }
        val totalClassAvg = if (perm?.classAvg != false) firstNumber(data, "classAvgScore", "classAvg") else null
        val totalGradeAvg = if (perm?.gradeAvg != false) firstNumber(data, "gradeAvgScore", "gradeAvg") else null
        val totalClassRank = if (perm?.classRank != false) firstPositiveInt(data, "classRank") else null
        val totalGradeRank = if (perm?.gradeRank != false) firstPositiveInt(data, "gradeRank") else null
        val totalJointRank = if (perm?.jointRank != false) firstPositiveInt(data, "jointRank") else null
        val termLabel = buildTermLabel(summary.schoolYearName, summary.gradeName, summary.examDate)
        val examDate = summary.examDate.ifBlank {
            normalizeDateString(data.optString("examStartTime").ifBlank { data.optString("examTime") })
        }

        return StoredExam(
            id = 0,
            name = summary.examName,
            shortName = shortenExamName(summary.examName),
            date = examDate,
            term = termLabel,
            source = "xinjiaoyu",
            externalId = summary.examId,
            subjects = subjects,
            totalScore = totalScoreRaw?.let(::round2),
            totalFull = totalFullRaw?.let(::round2),
            totalClassAvg = totalClassAvg?.let(::round2),
            totalGradeAvg = totalGradeAvg?.let(::round2),
            totalClassRank = totalClassRank,
            totalGradeRank = totalGradeRank,
            totalJointRank = totalJointRank,
            academicGrade = data.optString("academicGrade"),
        )
    }

    /** 拉取单科小题得分明细与答题卡原图 / 批阅图 */
    fun fetchQuestionAnswers(
        session: XinJiaoYuSession,
        externalExamId: String,
        courseId: String,
        localExamId: Int,
        subjectKey: String,
        subjectName: String,
    ): PaperAnswerBundle {
        val body = JSONObject()
            .put("studentId", session.studentId)
            .put("examId", externalExamId)
            .put("courseId", courseId)
        val resp = postJson("/api/v3/server_exam_new/sheet/question/student/course/answer/list", session, body)
        val arr = resp.optJSONArray("data") ?: JSONArray()
        val items = arr.objects().map { q ->
            val topList = mutableListOf<String>()
            q.optJSONArray("topAnswerList")?.let { list ->
                for (i in 0 until list.length()) {
                    list.optString(i).takeIf(String::isNotBlank)?.let(topList::add)
                }
            }
            if (topList.isEmpty()) {
                q.optJSONObject("excellentAnswer")?.optString("rawScan")?.takeIf(String::isNotBlank)?.let(topList::add)
            }
            QuestionAnswerItem(
                questionNumber = q.optString("questionNumber").ifBlank { q.optString("titleNumber", "?") },
                score = firstNumber(q, "score", "studentScore"),
                fullScore = firstPositiveNumber(q, "totalScore", "fullScore"),
                studentAnswer = q.optString("studentAnswer"),
                classAvgScore = firstNumber(q, "classAvgScore"),
                classRatio = firstNumber(q, "classRatio"),
                gradeRatio = firstNumber(q, "gradeRatio"),
                isSubjective = q.optBoolean("isSubjective", false) || q.optInt("isSubjective", 0) == 1,
                gradedScanUrl = normalizeScanUrl(q.optString("gradedScan")),
                rawScanUrl = normalizeScanUrl(q.optString("rawScan")),
                excellentScanUrls = topList.map(::normalizeScanUrl).filter(String::isNotBlank),
            )
        }.sortedWith(compareBy({ parseQuestionOrder(it.questionNumber) }, { it.questionNumber }))

        return PaperAnswerBundle(
            examId = localExamId,
            subjectKey = subjectKey,
            subjectName = subjectName,
            courseId = courseId,
            fetchedAtMs = System.currentTimeMillis(),
            items = items,
        )
    }

    /** 一键同步全部学年考试与成绩（可选同时拉取最近场次小题详情） */
    fun syncAllExams(
        session: XinJiaoYuSession,
        preferAssignedScore: Boolean = false,
        fetchRecentPapers: Boolean = true,
        onProgress: (XinJiaoYuSyncProgress) -> Unit = {},
    ): XinJiaoYuSyncOutcome {
        val activeSession = refreshTokenIfNeeded(session)
        onProgress(XinJiaoYuSyncProgress("正在获取学年列表…"))
        val years = fetchSchoolYears(activeSession)

        val examMap = LinkedHashMap<String, XinJiaoYuExamSummary>()
        val warnings = mutableListOf<String>()
        years.forEachIndexed { idx, year ->
            onProgress(XinJiaoYuSyncProgress("正在读取 ${year.gradeName.ifBlank { year.schoolYearName }} 考试列表…", idx + 1, years.size))
            runCatching { fetchExamsInYear(activeSession, year) }
                .onSuccess { list -> list.forEach { examMap.putIfAbsent(it.examId, it) } }
                .onFailure { warnings.add("学年 ${year.schoolYearName} 列表读取失败：${it.message}") }
        }

        val summaries = examMap.values.toList()
        val syncedExams = mutableListOf<StoredExam>()
        summaries.forEachIndexed { idx, summary ->
            onProgress(XinJiaoYuSyncProgress("正在同步 ${summary.examName}", idx + 1, summaries.size))
            runCatching { fetchExamDetail(activeSession, summary, preferAssignedScore) }
                .onSuccess { exam -> if (exam != null) syncedExams.add(exam) }
                .onFailure { warnings.add("考试「${summary.examName}」详情拉取失败：${it.message}") }
        }

        val papers = mutableMapOf<String, PaperAnswerBundle>()
        if (fetchRecentPapers && syncedExams.isNotEmpty()) {
            val recent = syncedExams.sortedByDescending { it.date }.take(3)
            recent.forEachIndexed { idx, exam ->
                onProgress(XinJiaoYuSyncProgress("正在拉取「${exam.resolvedShortName()}」小题与答题卡…", idx + 1, recent.size))
                exam.subjects.filter { it.xjyCourseId.isNotBlank() }.forEach { sub ->
                    runCatching {
                        fetchQuestionAnswers(activeSession, exam.externalId, sub.xjyCourseId, 0, sub.key, sub.name)
                    }.onSuccess { bundle ->
                        if (bundle.items.isNotEmpty()) {
                            papers["${exam.externalId}:${sub.key}"] = bundle
                        }
                    }
                }
            }
        }

        val latestYear = years.firstOrNull()
        val profile = activeSession.toPersonalProfile().copy(
            grade = activeSession.gradeName.ifBlank { latestYear?.gradeName.orEmpty() },
            term = latestYear?.schoolYearName.orEmpty(),
        )
        return XinJiaoYuSyncOutcome(activeSession, profile, syncedExams, papers, warnings)
    }

    private data class ExamPermFlags(
        val score: Boolean,
        val classAvg: Boolean,
        val gradeAvg: Boolean,
        val classRank: Boolean,
        val gradeRank: Boolean,
        val jointRank: Boolean,
    )

    private fun fetchPermissionFlags(session: XinJiaoYuSession, examId: String): ExamPermFlags? {
        if (session.schoolId.isBlank()) return null
        val body = JSONObject().put("examId", examId).put("schoolId", session.schoolId)
        val resp = postJson("/api/v3/server_exam_new/exam/setting/student/view/object/list", session, body)
        val arr = resp.optJSONArray("data")?.objects() ?: return null
        if (arr.isEmpty()) return null
        fun flag(id: Int): Boolean = arr.find { it.optInt("tableHeaderId") == id }?.optBoolean("chooseFlag", true) ?: true
        return ExamPermFlags(
            score = flag(1),
            classAvg = flag(4),
            gradeAvg = flag(6),
            classRank = flag(10),
            gradeRank = flag(11),
            jointRank = flag(12),
        )
    }

    private fun handleLoginResponse(resp: JSONObject, pre: XinJiaoYuSession, fallbackUsername: String): XinJiaoYuSession {
        val code = resp.optInt("code", -1)
        val msg = resp.optString("msg").ifBlank { resp.optString("message") }
        when (code) {
            200 -> {
                val data = resp.optJSONObject("data") ?: throw XinJiaoYuException(code, "登录响应缺少数据")
                val parsed = parseLoginData(data, pre, fallbackUsername)
                return resolveParentStudentIfNeeded(parsed)
            }
            413 -> throw XinJiaoYuException(413, "当前账号仍使用初始密码，请先在 xinjiaoyu.com 网页端修改密码后再同步")
            401 -> throw XinJiaoYuException(401, "当前账号需要补全基础信息，请先在 xinjiaoyu.com 完成一次初始化登录")
            else -> throw XinJiaoYuException(code, msg.ifBlank { "登录失败（错误码 $code）" })
        }
    }

    private fun parseLoginData(data: JSONObject, pre: XinJiaoYuSession, fallbackUsername: String): XinJiaoYuSession {
        val token = data.optString("token")
        val accessToken = data.optString("accessToken")
        if (token.isBlank()) throw XinJiaoYuException(-1, "登录成功但未返回访问凭证")
        val duration = data.optLong("tokenEffectDuration", 7_200_000L)
        val info = data.optJSONObject("info") ?: JSONObject()
        val school = info.optJSONObject("school") ?: info.optJSONObject("schoolStudent") ?: JSONObject()
        val studentId = listOf(
            school.optString("studentId"),
            info.optString("studentId"),
            info.optString("id"),
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        return pre.copy(
            token = token,
            accessToken = accessToken,
            tokenExpiresAtMs = System.currentTimeMillis() + duration,
            username = info.optString("username").ifBlank { info.optString("mobile").ifBlank { fallbackUsername } },
            userId = info.optString("id"),
            studentId = studentId,
            schoolId = school.optString("schoolId").ifBlank { info.optString("schoolId") },
            classId = school.optString("classId").ifBlank { info.optString("classId") },
            studentName = school.optString("studentName").ifBlank { info.optString("realName").ifBlank { info.optString("name") } },
            schoolName = school.optString("schoolName"),
            className = school.optString("className"),
            gradeName = school.optString("gradeName"),
            roleTypeId = info.optString("roleTypeId"),
        )
    }

    /** 家长账号（roleTypeId=33）自动拉取其绑定的学生信息 */
    private fun resolveParentStudentIfNeeded(session: XinJiaoYuSession): XinJiaoYuSession {
        if (session.roleTypeId != "33") return session
        return runCatching {
            val resp = getJson("/api/v3/server_school/school/parents/parent/get/student/user", session)
            val list = resp.optJSONArray("data")?.objects().orEmpty()
            val first = list.firstOrNull() ?: return@runCatching session
            val stuId = first.optString("studentId").ifBlank { first.optString("id") }
            if (stuId.isBlank()) session else session.copy(
                studentId = stuId,
                schoolId = first.optString("schoolId").ifBlank { session.schoolId },
                classId = first.optString("classId").ifBlank { session.classId },
                studentName = first.optString("studentName").ifBlank { first.optString("realName").ifBlank { session.studentName } },
                schoolName = first.optString("schoolName").ifBlank { session.schoolName },
                className = first.optString("className").ifBlank { session.className },
                gradeName = first.optString("gradeName").ifBlank { session.gradeName },
            )
        }.getOrDefault(session)
    }

    private fun getJson(
        path: String,
        session: XinJiaoYuSession,
        params: Map<String, String> = emptyMap(),
        checkSuccess: Boolean = true,
    ): JSONObject {
        val builder = (baseUrl.trimEnd('/') + path).toHttpUrl().newBuilder()
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val req = signedBuilder(builder.build().toString(), session).get().build()
        return parseBizResponse(executeJson(req), checkSuccess)
    }

    private fun postJson(
        path: String,
        session: XinJiaoYuSession,
        body: JSONObject,
        checkSuccess: Boolean = true,
    ): JSONObject {
        val req = signedBuilder(baseUrl.trimEnd('/') + path, session)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        return parseBizResponse(executeJson(req), checkSuccess)
    }

    private fun signedBuilder(url: String, session: XinJiaoYuSession): Request.Builder {
        val t = System.currentTimeMillis()
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("platformType", "1")
            .header("User-Agent", CHROME_UA)
            .header("Referer", "$baseUrl/")
        if (session.clientSessionId.isNotBlank()) {
            builder.header("clientSession", session.clientSessionId)
            builder.header("client", XinJiaoYuCrypto.CLIENT_TYPE)
            builder.header("t", t.toString())
            if (session.safeCode.isNotBlank()) {
                builder.header("encrypt", XinJiaoYuCrypto.requestHeaderSign(session.safeCode, t, session.clientSessionId))
            }
        }
        if (session.token.isNotBlank()) {
            builder.header("Authorization", "JBY ${session.token}")
        }
        if (session.accessToken.isNotBlank()) {
            builder.header("accessToken", session.accessToken)
        }
        return builder
    }

    private fun executeJson(request: Request): JSONObject {
        return client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = try {
                JSONObject(raw)
            } catch (_: Exception) {
                throw XinJiaoYuException(response.code, "新教育服务返回了无法解析的响应（HTTP ${response.code}）")
            }
            if (!response.isSuccessful && !json.has("code")) {
                throw XinJiaoYuException(response.code, "新教育请求失败（HTTP ${response.code}）")
            }
            json
        }
    }

    private fun parseBizResponse(json: JSONObject, checkSuccess: Boolean): JSONObject {
        if (!checkSuccess) return json
        val code = json.optInt("code", 200)
        if (code != 200) {
            val msg = json.optString("msg").ifBlank { json.optString("message") }
            if (code == 410 || code == 416) {
                throw XinJiaoYuException(code, msg.ifBlank { "新教育登录已失效，请重新登录" })
            }
            throw XinJiaoYuException(code, msg.ifBlank { "新教育接口返回错误（$code）" })
        }
        return json
    }

    private fun defaultFallbackSchoolYear(): List<XinJiaoYuSchoolYear> {
        val now = LocalDate.now()
        val startYear = if (now.monthValue >= 9) now.year else now.year - 1
        return listOf(
            XinJiaoYuSchoolYear(
                schoolYearName = "$startYear-${startYear + 1}",
                gradeId = "",
                gradeName = "",
                startTime = "$startYear-09-01",
                endTime = now.plusDays(15).format(dateFmt),
                isHistory = false,
            ),
        )
    }

    private fun yearStartFallback(yearName: String): String {
        val m = Regex("(\\d{4})").find(yearName)?.groupValues?.get(1)
        return if (m != null) "$m-09-01" else LocalDate.now().minusYears(1).format(dateFmt)
    }

    private fun normalizeDateString(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        val iso = Regex("(\\d{4})[-/](\\d{1,2})[-/](\\d{1,2})").find(s)
        if (iso != null) {
            val y = iso.groupValues[1]
            val m = iso.groupValues[2].padStart(2, '0')
            val d = iso.groupValues[3].padStart(2, '0')
            return "$y-$m-$d"
        }
        val ts = s.toLongOrNull()
        if (ts != null && ts > 1_000_000_000_000L) {
            return java.time.Instant.ofEpochMilli(ts)
                .atZone(java.time.ZoneId.of("Asia/Shanghai"))
                .toLocalDate()
                .format(dateFmt)
        }
        return ""
    }

    private fun buildTermLabel(schoolYearName: String, gradeName: String, examDate: String): String {
        val yearPart = schoolYearName.trim().let {
            if (it.isBlank()) "" else if (it.contains("学年")) it else "${it}学年"
        }
        val month = Regex("\\d{4}-(\\d{2})-\\d{2}").find(examDate)?.groupValues?.get(1)?.toIntOrNull()
        val half = when {
            month == null -> ""
            month >= 9 || month == 1 -> "上学期"
            else -> "下学期"
        }
        return when {
            yearPart.isNotBlank() -> "$yearPart$half"
            gradeName.isNotBlank() -> "$gradeName$half"
            else -> ""
        }
    }

    private fun shortenExamName(name: String): String {
        val clean = name.trim()
        return if (clean.length <= 8) clean else clean.take(8)
    }

    private fun normalizeScanUrl(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        return when {
            s.startsWith("https://") || s.startsWith("http://") -> s
            s.startsWith("//") -> "https:$s"
            s.startsWith("/") -> "https://resource.xinjiaoyu.com$s"
            else -> "https://resource.xinjiaoyu.com/$s"
        }
    }

    private fun parseQuestionOrder(num: String): Int =
        Regex("(\\d+)").find(num)?.groupValues?.get(1)?.toIntOrNull() ?: Int.MAX_VALUE

    private fun firstNumber(obj: JSONObject, vararg keys: String): Double? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val raw = obj.opt(k)
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().toDoubleOrNull()
                else -> null
            }
            if (parsed != null && parsed.isFinite()) return parsed
        }
        return null
    }

    private fun firstPositiveNumber(obj: JSONObject, vararg keys: String): Double? =
        firstNumber(obj, *keys)?.takeIf { it > 0 }

    private fun firstPositiveInt(obj: JSONObject, vararg keys: String): Int? =
        firstNumber(obj, *keys)?.toInt()?.takeIf { it > 0 }

    private fun round2(v: Double): Double = round(v * 100.0) / 100.0

    companion object {
        const val CHROME_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
