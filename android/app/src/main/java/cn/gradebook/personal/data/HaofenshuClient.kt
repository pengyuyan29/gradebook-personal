package cn.gradebook.personal.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.math.round

class PlatformSyncException(val platform: SyncPlatform, val code: Int, message: String) : IOException(message)

data class PlatformSyncOutcome<S>(
    val session: S,
    val profile: PersonalProfile?,
    val exams: List<StoredExam>,
    val papers: Map<String, PaperAnswerBundle>, // key = "$externalExamId:$subjectKey"
    val warnings: List<String> = emptyList(),
)

data class HaofenshuSession(
    val cookie: String = "",
    val accountName: String = "",
    val studentName: String = "",
    val schoolName: String = "",
    val className: String = "",
    val roleType: Int = 1, // 1=学生 2=家长
) {
    val isLoggedIn: Boolean get() = cookie.isNotBlank()

    fun toJson(): JSONObject = JSONObject()
        .put("cookie", cookie)
        .put("accountName", accountName)
        .put("studentName", studentName)
        .put("schoolName", schoolName)
        .put("className", className)
        .put("roleType", roleType)

    companion object {
        fun fromJson(obj: JSONObject?): HaofenshuSession? {
            if (obj == null) return null
            val c = obj.optString("cookie")
            if (c.isBlank()) return null
            return HaofenshuSession(
                cookie = c,
                accountName = obj.optString("accountName"),
                studentName = obj.optString("studentName"),
                schoolName = obj.optString("schoolName"),
                className = obj.optString("className"),
                roleType = obj.optInt("roleType", 1),
            )
        }
    }
}

/**
 * 好分数（haofenshu.com / hfs-be.yunxiao.com）成绩同步客户端：
 * - 支持账号密码登录（学生/家长自动回退识别，Base64 密码）、内置官方网页登录提取 Cookie 与手动粘贴 hfs-session-id；
 * - 拉取历次考试列表、总分与各科成绩/满分/班均/年均/班排/年排，以及单科小题得分与作答扫描图。
 */
class HaofenshuClient(
    private val baseUrl: String = "https://hfs-be.yunxiao.com",
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .build(),
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val dateFmt = DateTimeFormatter.ISO_LOCAL_DATE

    fun loginByPassword(loginName: String, password: String, roleType: Int = 1): HaofenshuSession {
        val account = loginName.trim()
        require(account.isNotEmpty()) { "请输入好分数账号或手机号" }
        require(password.isNotEmpty()) { "请输入好分数密码" }
        val encodedPwd = Base64.getEncoder().encodeToString(password.toByteArray(Charsets.UTF_8))

        val firstAttempt = trySessionLogin(account, encodedPwd, roleType)
        val result = if (firstAttempt.isSuccess) {
            firstAttempt.getOrThrow()
        } else {
            val altRole = if (roleType == 1) 2 else 1
            val second = trySessionLogin(account, encodedPwd, altRole)
            if (second.isSuccess) second.getOrThrow() else throw firstAttempt.exceptionOrNull()!!
        }
        return enrichUserProfile(result)
    }

    fun loginByCookie(rawCookie: String): HaofenshuSession {
        val normalized = normalizeCookie(rawCookie)
        require(normalized.isNotBlank()) { "请输入有效的 hfs-session-id 或完整 Cookie" }
        val baseSession = HaofenshuSession(cookie = normalized)
        // 验证凭证有效性
        val listResp = getJson("/v3/exam/list?start=-1", baseSession)
        val firstExam = listResp.optJSONObject("data")?.optJSONArray("list")?.objects()?.firstOrNull()
        val withClass = baseSession.copy(className = firstExam?.optString("className").orEmpty())
        return enrichUserProfile(withClass)
    }

    fun syncAllExams(
        session: HaofenshuSession,
        fetchRecentPapers: Boolean = true,
        onProgress: (XinJiaoYuSyncProgress) -> Unit = {},
    ): PlatformSyncOutcome<HaofenshuSession> {
        onProgress(XinJiaoYuSyncProgress("正在获取好分数考试列表…"))
        val listResp = getJson("/v3/exam/list?start=-1", session)
        val rawList = listResp.optJSONObject("data")?.optJSONArray("list")?.objects().orEmpty()
        val exams = mutableListOf<StoredExam>()
        val papers = mutableMapOf<String, PaperAnswerBundle>()
        val warnings = mutableListOf<String>()
        var detectedClassName = session.className

        rawList.forEachIndexed { idx, item ->
            val examId = item.optString("examId").ifBlank { item.optLong("examId", 0L).takeIf { it > 0 }?.toString().orEmpty() }
            if (examId.isBlank()) return@forEachIndexed
            val examName = item.optString("name", "未命名考试").trim()
            if (detectedClassName.isBlank()) detectedClassName = item.optString("className")
            onProgress(XinJiaoYuSyncProgress("正在同步「$examName」", idx + 1, rawList.size))

            val examDate = formatExamTime(item.optLong("time", 0L))
            val listScore = numOf(item, "score")
            val listFull = posNumOf(item, "manfen", "fullScore")
            var totalClassAvg: Double? = null
            var totalGradeAvg: Double? = null
            var totalClassRank = posIntOf(item, "classRank")
            var totalGradeRank = posIntOf(item, "gradeRank")
            var totalJointRank: Int? = null

            // 1. 总分均分与排名
            runCatching { getJson("/v3/exam/$examId/same-group-analysis", session).optJSONObject("data") }.getOrNull()?.let { g ->
                totalClassAvg = numOf(g, "classAvg") ?: totalClassAvg
                totalGradeAvg = numOf(g, "gradeAvg") ?: totalGradeAvg
            }
            runCatching { getJson("/v3/exam/$examId/rank-info", session).optJSONObject("data") }.getOrNull()?.let { rk ->
                rk.optJSONObject("avg")?.let { a ->
                    totalClassAvg = numOf(a, "class") ?: totalClassAvg
                    totalGradeAvg = numOf(a, "grade") ?: totalGradeAvg
                }
                rk.optJSONObject("rank")?.let { r ->
                    totalClassRank = posIntOf(r, "class") ?: totalClassRank
                    totalGradeRank = posIntOf(r, "grade") ?: totalGradeRank
                    totalJointRank = posIntOf(r, "liankao") ?: totalJointRank
                }
            }

            // 2. 各科成绩（优先 papers-analysis，回退 overview）
            val rawPapers = runCatching {
                getJson("/v3/exam/$examId/papers-analysis", session).optJSONObject("data")?.optJSONArray("papers")?.objects()
            }.getOrNull()?.takeIf { it.isNotEmpty() }
                ?: runCatching {
                    getJson("/v3/exam/$examId/overview", session).optJSONObject("data")?.optJSONArray("papers")?.objects()
                }.getOrNull().orEmpty()

            val subjects = rawPapers.mapNotNull { p ->
                val paperId = p.optString("paperId").ifBlank { p.optString("id") }
                val subName = p.optString("subject").ifBlank { p.optString("name") }.trim()
                if (subName.isBlank()) return@mapNotNull null
                val key = resolveSubjectKey(subName, paperId)
                val full = posNumOf(p, "manfen", "fullScore") ?: defaultFullForSubject(key)
                val score = numOf(p, "score")?.takeIf { it in 0.0..full }
                var subClassAvg = numOf(p, "classAvg")
                var subGradeAvg = numOf(p, "gradeAvg")
                var subClassRank = posIntOf(p, "classRank")
                var subGradeRank = posIntOf(p, "gradeRank")
                var subJointRank: Int? = null

                if (paperId.isNotBlank()) {
                    runCatching { getJson("/v3/exam/$examId/papers/$paperId/rank-info", session).optJSONObject("data") }
                        .getOrNull()?.let { srk ->
                            srk.optJSONObject("avg")?.let { a ->
                                subClassAvg = numOf(a, "class") ?: subClassAvg
                                subGradeAvg = numOf(a, "grade") ?: subGradeAvg
                            }
                            srk.optJSONObject("rank")?.let { r ->
                                subClassRank = posIntOf(r, "class") ?: subClassRank
                                subGradeRank = posIntOf(r, "grade") ?: subGradeRank
                                subJointRank = posIntOf(r, "liankao") ?: subJointRank
                            }
                        }
                }
                StoredSubjectScore(
                    key = key,
                    name = subName,
                    full = round2(full),
                    score = score?.let(::round2),
                    classAvg = subClassAvg?.let(::round2),
                    gradeAvg = subGradeAvg?.let(::round2),
                    classRank = subClassRank,
                    gradeRank = subGradeRank,
                    jointRank = subJointRank,
                    xjyCourseId = paperId,
                )
            }

            exams.add(
                StoredExam(
                    id = 0,
                    name = examName,
                    shortName = if (examName.length <= 8) examName else examName.take(8),
                    date = examDate,
                    term = inferTermFromDate(examDate),
                    source = SyncPlatform.HAOFENSHU.id,
                    externalId = examId,
                    subjects = subjects,
                    totalScore = listScore?.let(::round2),
                    totalFull = (listFull ?: subjects.sumOf { it.full }.takeIf { it > 0 })?.let(::round2),
                    totalClassAvg = totalClassAvg?.let(::round2),
                    totalGradeAvg = totalGradeAvg?.let(::round2),
                    totalClassRank = totalClassRank,
                    totalGradeRank = totalGradeRank,
                    totalJointRank = totalJointRank,
                ),
            )
        }

        if (fetchRecentPapers && exams.isNotEmpty()) {
            val recent = exams.sortedByDescending { it.date }.take(3)
            recent.forEachIndexed { idx, ex ->
                onProgress(XinJiaoYuSyncProgress("正在拉取「${ex.resolvedShortName()}」小题与答题卡…", idx + 1, recent.size))
                ex.subjects.filter { it.remotePaperId.isNotBlank() }.forEach { sub ->
                    runCatching {
                        fetchQuestionDetail(session, ex.externalId, sub.remotePaperId, 0, sub.key, sub.name)
                    }.onSuccess { bundle ->
                        if (bundle.items.isNotEmpty()) papers["${ex.externalId}:${sub.key}"] = bundle
                    }
                }
            }
        }

        val updatedSession = session.copy(className = detectedClassName)
        val profile = PersonalProfile(
            name = updatedSession.studentName,
            school = updatedSession.schoolName,
            className = updatedSession.className,
        )
        return PlatformSyncOutcome(updatedSession, profile, exams, papers, warnings)
    }

    fun fetchQuestionDetail(
        session: HaofenshuSession,
        externalExamId: String,
        paperId: String,
        localExamId: Int,
        subjectKey: String,
        subjectName: String,
    ): PaperAnswerBundle {
        val resp = getJson("/v3/exam/$externalExamId/papers/$paperId/question-detail", session)
        val data = resp.optJSONObject("data") ?: JSONObject()
        val arr = data.optJSONArray("questionList") ?: data.optJSONArray("questions") ?: JSONArray()
        val items = arr.objects().mapIndexed { idx, q ->
            val myPics = stringList(q.optJSONArray("myAnswerPics"))
            val probPics = stringList(q.optJSONArray("pictures"))
            val ansPics = stringList(q.optJSONArray("xbAnswerPics"))
            QuestionAnswerItem(
                questionNumber = q.optString("name").ifBlank { (idx + 1).toString() },
                score = numOf(q, "score"),
                fullScore = posNumOf(q, "manfen", "fullScore"),
                studentAnswer = q.optString("myAnswer"),
                classAvgScore = numOf(q, "classAvg"),
                classRatio = numOf(q, "classScoreRate"),
                gradeRatio = numOf(q, "gradeScoreRate"),
                isSubjective = myPics.isNotEmpty() || q.optInt("type", 0) == 2,
                gradedScanUrl = myPics.firstOrNull().orEmpty(),
                rawScanUrl = probPics.firstOrNull().orEmpty(),
                excellentScanUrls = ansPics,
            )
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

    private fun trySessionLogin(account: String, encodedPwd: String, roleType: Int): Result<HaofenshuSession> = runCatching {
        val body = JSONObject()
            .put("loginName", account)
            .put("password", encodedPwd)
            .put("roleType", roleType)
            .put("loginType", 1)
            .put("rememberMe", 2)
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/v2/users/sessions")
            .header("Accept", "application/json")
            .header("Origin", "https://www.haofenshu.com")
            .header("Referer", "https://www.haofenshu.com/")
            .header("deviceType", "3")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse {
                throw PlatformSyncException(SyncPlatform.HAOFENSHU, resp.code, "好分数登录响应异常（HTTP ${resp.code}），建议切换「官方网页登录」")
            }
            val code = json.optInt("code", -1)
            if (code != 0) {
                val msg = json.optString("msg").ifBlank { json.optString("message", "登录失败（错误码 $code）") }
                throw PlatformSyncException(SyncPlatform.HAOFENSHU, code, msg)
            }
            val cookies = resp.headers("Set-Cookie").map { it.substringBefore(";").trim() }.filter(String::isNotBlank)
            val dataToken = json.optJSONObject("data")?.optString("token").orEmpty()
            val cookieStr = when {
                cookies.any { it.startsWith("hfs-session-id=") } -> cookies.joinToString("; ")
                dataToken.isNotBlank() -> "hfs-session-id=$dataToken"
                cookies.isNotEmpty() -> cookies.joinToString("; ")
                else -> throw PlatformSyncException(SyncPlatform.HAOFENSHU, -1, "登录成功但未返回会话 Cookie，请尝试「官方网页登录」")
            }
            HaofenshuSession(cookie = cookieStr, accountName = account, roleType = roleType)
        }
    }

    private fun enrichUserProfile(session: HaofenshuSession): HaofenshuSession {
        val me = runCatching { getJson("/v2/native/users/me", session).optJSONObject("data") }.getOrNull()
            ?: runCatching { getJson("/v2/users/me", session).optJSONObject("data") }.getOrNull()
            ?: return session
        val linked = me.optJSONObject("linkedStudent") ?: me.optJSONObject("student") ?: me
        return session.copy(
            studentName = linked.optString("studentName").ifBlank { linked.optString("name").ifBlank { session.studentName } },
            schoolName = linked.optString("schoolName").ifBlank { session.schoolName },
            className = linked.optString("className").ifBlank { session.className },
        )
    }

    private fun getJson(path: String, session: HaofenshuSession): JSONObject {
        val req = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$path")
            .header("Accept", "application/json")
            .header("Origin", "https://www.haofenshu.com")
            .header("Referer", "https://www.haofenshu.com/")
            .header("User-Agent", XinJiaoYuClient.CHROME_UA)
            .header("Cookie", session.cookie)
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse {
                if (resp.code == 401 || resp.code == 403 || resp.code == 451) {
                    throw PlatformSyncException(SyncPlatform.HAOFENSHU, resp.code, "好分数登录已失效或触发风控（HTTP ${resp.code}），请重新登录")
                }
                throw PlatformSyncException(SyncPlatform.HAOFENSHU, resp.code, "好分数返回了无法解析的数据（HTTP ${resp.code}）")
            }
            val code = json.optInt("code", 0)
            if (code != 0) {
                val msg = json.optString("msg").ifBlank { json.optString("message", "好分数请求失败（$code）") }
                throw PlatformSyncException(SyncPlatform.HAOFENSHU, code, msg)
            }
            json
        }
    }

    private fun normalizeCookie(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        return if (s.contains("=")) s else "hfs-session-id=$s"
    }

    private fun formatExamTime(ts: Long): String {
        if (ts <= 0L) return ""
        val ms = if (ts < 10_000_000_000L) ts * 1000L else ts
        return Instant.ofEpochMilli(ms).atZone(ZoneId.of("Asia/Shanghai")).toLocalDate().format(dateFmt)
    }

    private fun inferTermFromDate(date: String): String {
        val m = Regex("(\\d{4})-(\\d{2})-\\d{2}").find(date) ?: return ""
        val y = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        return if (month >= 9) "${y}-${y + 1}学年上学期"
        else if (month == 1) "${y - 1}-${y}学年上学期"
        else "${y - 1}-${y}学年下学期"
    }

    private fun stringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }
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
