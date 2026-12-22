package cn.gradebook.personal.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.round

data class ZhixueSession(
    val cookieHeader: String = "",
    val studentName: String = "",
    val schoolName: String = "",
    val className: String = "",
    val gradeName: String = "",
    val studentNo: String = "",
    val cachedXToken: String = "",
    val xTokenFetchedAtMs: Long = 0L,
) {
    val isLoggedIn: Boolean get() = cookieHeader.isNotBlank()

    fun toJson(): JSONObject = JSONObject()
        .put("cookieHeader", cookieHeader)
        .put("studentName", studentName)
        .put("schoolName", schoolName)
        .put("className", className)
        .put("gradeName", gradeName)
        .put("studentNo", studentNo)
        .put("cachedXToken", cachedXToken)
        .put("xTokenFetchedAtMs", xTokenFetchedAtMs)

    companion object {
        fun fromJson(obj: JSONObject?): ZhixueSession? {
            if (obj == null) return null
            val c = obj.optString("cookieHeader")
            if (c.isBlank()) return null
            return ZhixueSession(
                cookieHeader = c,
                studentName = obj.optString("studentName"),
                schoolName = obj.optString("schoolName"),
                className = obj.optString("className"),
                gradeName = obj.optString("gradeName"),
                studentNo = obj.optString("studentNo"),
                cachedXToken = obj.optString("cachedXToken"),
                xTokenFetchedAtMs = obj.optLong("xTokenFetchedAtMs", 0L),
            )
        }
    }
}

/**
 * 智学网（zhixue.com · 科大讯飞）成绩同步客户端：
 * - 通过内置官方网页（wap_login.html）由用户本人完成登录与验证，或直接粘贴浏览器 Cookie；
 * - 严格按智学网 XToken 签名协议（authbizcode=0001 + MD5(authguid + ts + salt)）拉取历年考试、
 *   各科与总分成绩（getReportMain）、小题得分与答题卡原卷扫描图（checksheet）。
 */
class ZhixueClient(
    private val baseUrl: String = "https://www.zhixue.com",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build(),
) {
    private val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE

    fun loginByCookie(rawCookie: String): ZhixueSession {
        val prepared = prepareCookieHeader(rawCookie)
        require(prepared.isNotBlank()) { "请提供有效的智学网 Cookie" }
        val base = ZhixueSession(cookieHeader = prepared)
        val infoObj = getSimpleJson("/container/container/student/account/", base)
        val stu = infoObj.optJSONObject("student")
            ?: throw PlatformSyncException(SyncPlatform.ZHIXUE, 401, "未能读取学生账户信息，请确认已用学生账号登录智学网")
        val clazz = stu.optJSONObject("clazz")
        val division = clazz?.optJSONObject("division")
        val school = division?.optJSONObject("school")
        val grade = division?.optJSONObject("grade")
        val withProfile = base.copy(
            studentName = stu.optString("name"),
            schoolName = school?.optString("name").orEmpty(),
            className = clazz?.optString("name").orEmpty(),
            gradeName = grade?.optString("name").orEmpty(),
            studentNo = stu.optString("code").ifBlank { stu.optString("loginName") },
        )
        // 预先换取一次 XToken 校验接口可用性
        return ensureXToken(withProfile)
    }

    fun syncAllExams(
        session: ZhixueSession,
        fetchRecentPapers: Boolean = true,
        onProgress: (XinJiaoYuSyncProgress) -> Unit = {},
    ): PlatformSyncOutcome<ZhixueSession> {
        var active = ensureXToken(session)
        onProgress(XinJiaoYuSyncProgress("正在获取智学网学年列表…"))
        val yearsJson = getAuthJson("/zhixuebao/base/common/academicYear", active)
        val years = yearsJson.optJSONArray("result")?.objects().orEmpty()

        data class ZxwExamMeta(val examId: String, val examName: String, val createTimeMs: Long, val yearName: String)
        val metaMap = LinkedHashMap<String, ZxwExamMeta>()

        years.forEachIndexed { yIdx, yr ->
            val yName = yr.optString("name")
            val begin = yr.optString("beginTime")
            val end = yr.optString("endTime")
            onProgress(XinJiaoYuSyncProgress("正在读取 $yName 考试列表…", yIdx + 1, years.size))
            var page = 1
            while (page <= 15) {
                val res = getAuthJson(
                    "/zhixuebao/report/exam/getUserExamList",
                    active,
                    mapOf(
                        "pageIndex" to page.toString(),
                        "pageSize" to "20",
                        "startSchoolYear" to begin,
                        "endSchoolYear" to end,
                    ),
                )
                val result = res.optJSONObject("result") ?: break
                val list = result.optJSONArray("examList")?.objects().orEmpty()
                list.forEach { ex ->
                    val eid = ex.optString("examId")
                    if (eid.isNotBlank()) {
                        metaMap.putIfAbsent(
                            eid,
                            ZxwExamMeta(
                                examId = eid,
                                examName = ex.optString("examName", "未命名考试"),
                                createTimeMs = ex.optLong("examCreateDateTime", 0L),
                                yearName = yName,
                            ),
                        )
                    }
                }
                if (!result.optBoolean("hasNextPage", false) || list.isEmpty()) break
                page++
            }
        }

        val metas = metaMap.values.toList()
        val exams = mutableListOf<StoredExam>()
        val papers = mutableMapOf<String, PaperAnswerBundle>()
        val warnings = mutableListOf<String>()

        metas.forEachIndexed { idx, meta ->
            active = ensureXToken(active)
            onProgress(XinJiaoYuSyncProgress("正在同步「${meta.examName}」", idx + 1, metas.size))
            runCatching {
                val report = getAuthJson("/zhixuebao/report/exam/getReportMain", active, mapOf("examId" to meta.examId))
                    .optJSONObject("result") ?: return@runCatching
                val paperList = report.optJSONArray("paperList")?.objects().orEmpty()
                val subjects = paperList.mapNotNull { p ->
                    val paperId = p.optString("paperId")
                    val subName = p.optString("subjectName").trim()
                    if (subName.isBlank()) return@mapNotNull null
                    val key = resolveSubjectKey(subName, paperId)
                    val full = posNumOf(p, "standardScore") ?: defaultFullForSubject(key)
                    val score = numOf(p, "userScore")?.takeIf { it in 0.0..full }
                    StoredSubjectScore(
                        key = key,
                        name = subName,
                        full = round2(full),
                        score = score?.let(::round2),
                        classAvg = numOf(p, "classAvgScore", "avgScore")?.let(::round2),
                        classRank = posIntOf(p, "classRank"),
                        gradeRank = posIntOf(p, "gradeRank"),
                        academicGrade = p.optString("levelName").ifBlank { p.optString("userLevel") },
                        xjyCourseId = paperId,
                    )
                }
                val totalObj = report.optJSONObject("totalScore")
                val totalScore = totalObj?.let { numOf(it, "userScore") }
                val totalFull = totalObj?.let { posNumOf(it, "standardScore") }
                    ?: subjects.sumOf { it.full }.takeIf { it > 0 }
                val examDate = formatTime(meta.createTimeMs)
                exams.add(
                    StoredExam(
                        id = 0,
                        name = meta.examName,
                        shortName = if (meta.examName.length <= 8) meta.examName else meta.examName.take(8),
                        date = examDate,
                        term = meta.yearName.ifBlank { inferTerm(examDate) },
                        source = SyncPlatform.ZHIXUE.id,
                        externalId = meta.examId,
                        subjects = subjects,
                        totalScore = totalScore?.let(::round2),
                        totalFull = totalFull?.let(::round2),
                        totalClassRank = totalObj?.let { posIntOf(it, "classRank") },
                        totalGradeRank = totalObj?.let { posIntOf(it, "gradeRank") },
                        academicGrade = totalObj?.optString("userLevel").orEmpty(),
                    ),
                )
            }.onFailure {
                warnings.add("考试「${meta.examName}」同步失败：${it.message}")
            }
        }

        if (fetchRecentPapers && exams.isNotEmpty()) {
            val recent = exams.sortedByDescending { it.date }.take(3)
            recent.forEachIndexed { idx, ex ->
                onProgress(XinJiaoYuSyncProgress("正在拉取「${ex.resolvedShortName()}」小题与原卷…", idx + 1, recent.size))
                ex.subjects.filter { it.remotePaperId.isNotBlank() }.forEach { sub ->
                    runCatching {
                        fetchChecksheet(active, ex.externalId, sub.remotePaperId, 0, sub.key, sub.name)
                    }.onSuccess { bundle ->
                        if (bundle.items.isNotEmpty()) papers["${ex.externalId}:${sub.key}"] = bundle
                    }
                }
            }
        }

        val profile = PersonalProfile(
            name = active.studentName,
            school = active.schoolName,
            className = active.className,
            grade = active.gradeName,
            studentNo = active.studentNo,
        )
        return PlatformSyncOutcome(active, profile, exams, papers, warnings)
    }

    /** 拉取单科小题得分明细与原卷扫描图 */
    fun fetchChecksheet(
        session: ZhixueSession,
        externalExamId: String,
        paperId: String,
        localExamId: Int,
        subjectKey: String,
        subjectName: String,
    ): PaperAnswerBundle {
        val active = ensureXToken(session)
        val res = getAuthJson(
            "/zhixuebao/report/checksheet/",
            active,
            mapOf("examId" to externalExamId, "paperId" to paperId),
        )
        val result = res.optJSONObject("result") ?: JSONObject()
        val sheetImages = runCatching {
            val arr = JSONArray(result.optString("sheetImages", "[]"))
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }
        }.getOrDefault(emptyList())

        val details = runCatching {
            val dataObj = JSONObject(result.optString("sheetDatas", "{}"))
            dataObj.optJSONObject("userAnswerRecordDTO")
                ?.optJSONArray("answerRecordDetails")
                ?.objects()
                .orEmpty()
        }.getOrDefault(emptyList())

        val items = mutableListOf<QuestionAnswerItem>()
        details.forEachIndexed { idx, topic ->
            val title = topic.optString("dispTitle").ifBlank { (idx + 1).toString() }
            val isSubj = topic.has("subTopics") && (topic.optJSONArray("subTopics")?.length() ?: 0) > 0
            items.add(
                QuestionAnswerItem(
                    questionNumber = title,
                    score = numOf(topic, "score"),
                    fullScore = posNumOf(topic, "standardScore"),
                    studentAnswer = topic.optString("answer"),
                    isSubjective = isSubj,
                    gradedScanUrl = if (idx == 0) sheetImages.firstOrNull().orEmpty() else "",
                    rawScanUrl = if (idx == 0 && sheetImages.size > 1) sheetImages[1] else "",
                    excellentScanUrls = if (idx == 0 && sheetImages.size > 2) sheetImages.drop(2) else emptyList(),
                ),
            )
        }
        if (items.isEmpty() && sheetImages.isNotEmpty()) {
            sheetImages.forEachIndexed { idx, img ->
                items.add(
                    QuestionAnswerItem(
                        questionNumber = "答题卡第 ${idx + 1} 页",
                        score = null,
                        fullScore = null,
                        isSubjective = true,
                        gradedScanUrl = img,
                    ),
                )
            }
        }
        return PaperAnswerBundle(
            examId = localExamId,
            subjectKey = subjectKey,
            subjectName = subjectName,
            courseId = paperId,
            fetchedAtMs = System.currentTimeMillis(),
            items = items,
        )
    }

    private fun ensureXToken(session: ZhixueSession): ZhixueSession {
        val now = System.currentTimeMillis()
        if (session.cachedXToken.isNotBlank() && now - session.xTokenFetchedAtMs < 540_000L) {
            return session
        }
        val guid = UUID.randomUUID().toString()
        val ts = now.toString()
        val authToken = XinJiaoYuCrypto.md5Hex(guid + ts + AUTH_SALT)
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/container/app/token/getToken")
            .header("Accept", "application/json")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Cookie", session.cookieHeader)
            .header("authbizcode", "0001")
            .header("authguid", guid)
            .header("authtimestamp", ts)
            .header("authtoken", authToken)
            .get()
            .build()
        val json = executeJson(req)
        val token = json.optString("result")
        if (token.isBlank()) {
            throw PlatformSyncException(SyncPlatform.ZHIXUE, 401, "智学网登录会话已失效，请重新登录")
        }
        return session.copy(cachedXToken = token, xTokenFetchedAtMs = now)
    }

    private fun getSimpleJson(path: String, session: ZhixueSession): JSONObject {
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$path")
            .header("Accept", "application/json")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Cookie", session.cookieHeader)
            .get()
            .build()
        return executeJson(req)
    }

    private fun getAuthJson(path: String, session: ZhixueSession, params: Map<String, String> = emptyMap()): JSONObject {
        val guid = UUID.randomUUID().toString()
        val ts = System.currentTimeMillis().toString()
        val authToken = XinJiaoYuCrypto.md5Hex(guid + ts + AUTH_SALT)
        val urlBuilder = "${baseUrl.trimEnd('/')}$path".toHttpUrl().newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("Accept", "application/json")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Referer", "$baseUrl/")
            .header("Cookie", session.cookieHeader)
            .header("authbizcode", "0001")
            .header("authguid", guid)
            .header("authtimestamp", ts)
            .header("authtoken", authToken)
            .header("XToken", session.cachedXToken)
            .get()
            .build()
        return executeJson(req)
    }

    private fun executeJson(req: Request): JSONObject {
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw PlatformSyncException(SyncPlatform.ZHIXUE, resp.code, "智学网请求失败（HTTP ${resp.code}）")
            }
            runCatching { JSONObject(raw) }.getOrElse {
                throw PlatformSyncException(SyncPlatform.ZHIXUE, 401, "智学网会话可能已过期，请重新登录")
            }
        }
    }

    private fun prepareCookieHeader(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[\r\n]"), "")
        if (cleaned.isBlank()) return ""
        val pairs = cleaned.split(";").map { it.trim() }.filter { it.contains("=") }.toMutableList()
        val map = pairs.associate { it.substringBefore("=").trim() to it.substringAfter("=").trim() }
        val loginUser = map["loginUserName"]
        if (!loginUser.isNullOrBlank() && !map.containsKey("uname")) {
            val uname = Base64.getEncoder().encodeToString(loginUser.toByteArray(Charsets.UTF_8))
            pairs.add("uname=$uname")
        }
        return pairs.joinToString("; ")
    }

    private fun formatTime(ts: Long): String {
        if (ts <= 0L) return ""
        val ms = if (ts < 10_000_000_000L) ts * 1000L else ts
        return Instant.ofEpochMilli(ms).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().format(dateFmt)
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

    companion object {
        private const val AUTH_SALT = "iflytek!@#123student"
    }
}
