package cn.gradebook.personal

import cn.gradebook.personal.data.*
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.util.Base64

class MultiPlatformProtocolTest {

    @Test
    fun haofenshuPasswordRoleFallbackSyncAndQuestionDetailWork() {
        val server = MockWebServer()
        var sessionAttempts = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path == "/v2/users/sessions" -> {
                        sessionAttempts++
                        val body = JSONObject(request.body.readUtf8())
                        val decodedPwd = String(Base64.getDecoder().decode(body.getString("password")), Charsets.UTF_8)
                        assertEquals("hfsPass!99", decodedPwd)
                        if (body.getInt("roleType") == 1) {
                            // 模拟学生角色失败，触发自动回退家长角色 (roleType=2)
                            jsonResp(JSONObject().put("code", 1001).put("msg", "请使用家长端登录"))
                        } else {
                            jsonResp(JSONObject().put("code", 0).put("data", JSONObject().put("token", "HFS_TOK_2")))
                                .addHeader("Set-Cookie", "hfs-session-id=HFS_COOKIE_OK; Path=/; HttpOnly")
                        }
                    }
                    path == "/v2/native/users/me" -> {
                        assertTrue(request.getHeader("Cookie").orEmpty().contains("hfs-session-id=HFS_COOKIE_OK"))
                        jsonResp(
                            JSONObject().put("code", 0).put(
                                "data",
                                JSONObject().put(
                                    "linkedStudent",
                                    JSONObject()
                                        .put("studentName", "王小明")
                                        .put("schoolName", "育才中学")
                                        .put("className", "高二(5)班"),
                                ),
                            ),
                        )
                    }
                    path.startsWith("/v3/exam/list") -> {
                        jsonResp(
                            JSONObject().put("code", 0).put(
                                "data",
                                JSONObject().put(
                                    "list",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("examId", "HFS_EX_1")
                                            .put("name", "高二秋月考")
                                            .put("time", 1791648000000L) // 2026-10-11
                                            .put("score", 248.5)
                                            .put("manfen", 300.0)
                                            .put("className", "高二(5)班"),
                                    ),
                                ),
                            ),
                        )
                    }
                    path == "/v3/exam/HFS_EX_1/same-group-analysis" -> {
                        jsonResp(JSONObject().put("code", 0).put("data", JSONObject().put("classAvg", 215.4).put("gradeAvg", 206.2)))
                    }
                    path == "/v3/exam/HFS_EX_1/rank-info" -> {
                        jsonResp(
                            JSONObject().put("code", 0).put(
                                "data",
                                JSONObject()
                                    .put("avg", JSONObject().put("class", 215.5).put("grade", 206.2))
                                    .put("rank", JSONObject().put("class", 3).put("grade", 28).put("liankao", 95)),
                            ),
                        )
                    }
                    path == "/v3/exam/HFS_EX_1/papers-analysis" -> {
                        jsonResp(
                            JSONObject().put("code", 0).put(
                                "data",
                                JSONObject().put(
                                    "papers",
                                    JSONArray()
                                        .put(JSONObject().put("paperId", "P_YW").put("subject", "语文").put("score", 116.5).put("manfen", 150.0))
                                        .put(JSONObject().put("paperId", "P_SX").put("subject", "数学").put("score", 132.0).put("manfen", 150.0)),
                                ),
                            ),
                        )
                    }
                    path == "/v3/exam/HFS_EX_1/papers/P_SX/rank-info" -> {
                        jsonResp(
                            JSONObject().put("code", 0).put(
                                "data",
                                JSONObject()
                                    .put("avg", JSONObject().put("class", 112.0))
                                    .put("rank", JSONObject().put("class", 1).put("grade", 9)),
                            ),
                        )
                    }
                    path == "/v3/exam/HFS_EX_1/papers/P_SX/question-detail" -> {
                        jsonResp(
                            JSONObject().put("code", 0).put(
                                "data",
                                JSONObject().put(
                                    "questionList",
                                    JSONArray()
                                        .put(
                                            JSONObject()
                                                .put("name", "1")
                                                .put("score", 5)
                                                .put("manfen", 5)
                                                .put("myAnswer", "C")
                                                .put("classAvg", 4.2)
                                                .put("classScoreRate", 84.0)
                                                .put("type", 1),
                                        )
                                        .put(
                                            JSONObject()
                                                .put("name", "20")
                                                .put("score", 10)
                                                .put("manfen", 12)
                                                .put("type", 2)
                                                .put("myAnswerPics", JSONArray().put("https://img.haofenshu.com/q20.png"))
                                                .put("pictures", JSONArray().put("https://img.haofenshu.com/q20_raw.png")),
                                        ),
                                ),
                            ),
                        )
                    }
                    else -> jsonResp(JSONObject().put("code", 0).put("data", JSONObject()))
                }
            }
        }
        server.start()
        try {
            val client = HaofenshuClient(baseUrl = server.url("").toString().trimEnd('/'))
            val session = client.loginByPassword("13800001111", "hfsPass!99")
            assertEquals(2, sessionAttempts)
            assertEquals(2, session.roleType)
            assertEquals("王小明", session.studentName)
            assertEquals("育才中学", session.schoolName)

            val outcome = client.syncAllExams(session, fetchRecentPapers = true)
            assertEquals(1, outcome.exams.size)
            val exam = outcome.exams.single()
            assertEquals(SyncPlatform.HAOFENSHU.id, exam.source)
            assertEquals("HFS_EX_1", exam.externalId)
            assertEquals(248.5, exam.totalScore!!, 1e-6)
            assertEquals(215.5, exam.totalClassAvg!!, 1e-6)
            assertEquals(3, exam.totalClassRank)
            assertEquals(28, exam.totalGradeRank)
            assertEquals(95, exam.totalJointRank)

            val sx = exam.subjects.first { it.key == "sx" }
            assertEquals("P_SX", sx.remotePaperId)
            assertEquals(1, sx.classRank)
            assertEquals(112.0, sx.classAvg!!, 1e-6)

            val paper = outcome.papers["HFS_EX_1:sx"]
            assertNotNull(paper)
            assertEquals(2, paper!!.items.size)
            assertEquals("https://img.haofenshu.com/q20.png", paper.items[1].gradedScanUrl)

            // Cookie login shortcut
            val cookieSession = client.loginByCookie("HFS_COOKIE_OK")
            assertEquals("hfs-session-id=HFS_COOKIE_OK", cookieSession.cookie)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun zhixueCookieUnameSigningSyncAndChecksheetWork() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val cookie = request.getHeader("Cookie").orEmpty()
                val expectedUname = Base64.getEncoder().encodeToString("zxw_stu01".toByteArray(Charsets.UTF_8))
                assertTrue("uname cookie must be injected", cookie.contains("uname=$expectedUname"))

                return when {
                    path == "/container/container/student/account/" -> {
                        jsonResp(
                            JSONObject().put(
                                "student",
                                JSONObject()
                                    .put("name", "陈同学")
                                    .put("code", "2026001")
                                    .put(
                                        "clazz",
                                        JSONObject()
                                            .put("name", "高二(2)班")
                                            .put(
                                                "division",
                                                JSONObject()
                                                    .put("school", JSONObject().put("name", "南开中学"))
                                                    .put("grade", JSONObject().put("name", "高二")),
                                            ),
                                    ),
                            ),
                        )
                    }
                    path == "/container/app/token/getToken" -> {
                        val guid = request.getHeader("authguid")!!
                        val ts = request.getHeader("authtimestamp")!!
                        assertEquals("0001", request.getHeader("authbizcode"))
                        assertEquals(XinJiaoYuCrypto.md5Hex(guid + ts + "iflytek!@#123student"), request.getHeader("authtoken"))
                        jsonResp(JSONObject().put("result", "ZXW_XTOKEN_999"))
                    }
                    path == "/zhixuebao/base/common/academicYear" -> {
                        assertEquals("ZXW_XTOKEN_999", request.getHeader("XToken"))
                        jsonResp(
                            JSONObject().put(
                                "result",
                                JSONArray().put(
                                    JSONObject()
                                        .put("name", "2026-2027学年")
                                        .put("beginTime", "1788220800000")
                                        .put("endTime", "1819756800000"),
                                ),
                            ),
                        )
                    }
                    path.startsWith("/zhixuebao/report/exam/getUserExamList") -> {
                        jsonResp(
                            JSONObject().put(
                                "result",
                                JSONObject()
                                    .put("hasNextPage", false)
                                    .put(
                                        "examList",
                                        JSONArray().put(
                                            JSONObject()
                                                .put("examId", "ZXW_EX_1")
                                                .put("examName", "高二期中统考")
                                                .put("examCreateDateTime", 1794240000000L),
                                        ),
                                    ),
                            ),
                        )
                    }
                    path.startsWith("/zhixuebao/report/exam/getReportMain") -> {
                        jsonResp(
                            JSONObject().put(
                                "result",
                                JSONObject()
                                    .put(
                                        "totalScore",
                                        JSONObject()
                                            .put("userScore", 265.0)
                                            .put("standardScore", 300.0)
                                            .put("classRank", 2)
                                            .put("userLevel", "A+"),
                                    )
                                    .put(
                                        "paperList",
                                        JSONArray()
                                            .put(
                                                JSONObject()
                                                    .put("paperId", "ZXW_P_YW")
                                                    .put("subjectName", "语文")
                                                    .put("userScore", 125.0)
                                                    .put("standardScore", 150.0)
                                                    .put("levelName", "A"),
                                            )
                                            .put(
                                                JSONObject()
                                                    .put("paperId", "ZXW_P_SX")
                                                    .put("subjectName", "数学")
                                                    .put("userScore", 140.0)
                                                    .put("standardScore", 150.0)
                                                    .put("classAvgScore", 118.5),
                                            ),
                                    ),
                            ),
                        )
                    }
                    path.startsWith("/zhixuebao/report/checksheet/") -> {
                        val sheetImages = JSONArray()
                            .put("https://img.zhixue.com/sheet_1.jpg")
                            .put("https://img.zhixue.com/sheet_2.jpg")
                            .toString()
                        val sheetDatas = JSONObject().put(
                            "userAnswerRecordDTO",
                            JSONObject().put(
                                "answerRecordDetails",
                                JSONArray().put(
                                    JSONObject()
                                        .put("dispTitle", "第1题")
                                        .put("score", 5.0)
                                        .put("standardScore", 5.0)
                                        .put("answer", "D"),
                                ),
                            ),
                        ).toString()
                        jsonResp(
                            JSONObject().put(
                                "result",
                                JSONObject()
                                    .put("sheetImages", sheetImages)
                                    .put("sheetDatas", sheetDatas),
                            ),
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val client = ZhixueClient(baseUrl = server.url("").toString().trimEnd('/'))
            val session = client.loginByCookie("tlsysSessionId=ABC; loginUserName=zxw_stu01")
            assertEquals("陈同学", session.studentName)
            assertEquals("南开中学", session.schoolName)
            assertEquals("ZXW_XTOKEN_999", session.cachedXToken)

            val outcome = client.syncAllExams(session, fetchRecentPapers = true)
            assertEquals(1, outcome.exams.size)
            val exam = outcome.exams.single()
            assertEquals(SyncPlatform.ZHIXUE.id, exam.source)
            assertEquals("ZXW_EX_1", exam.externalId)
            assertEquals(265.0, exam.totalScore!!, 1e-6)
            assertEquals("A+", exam.academicGrade)
            assertEquals(2, exam.subjects.size)

            val paper = outcome.papers["ZXW_EX_1:sx"]
            assertNotNull(paper)
            assertEquals(1, paper!!.items.size)
            assertEquals("https://img.zhixue.com/sheet_1.jpg", paper.items[0].gradedScanUrl)
            assertEquals("https://img.zhixue.com/sheet_2.jpg", paper.items[0].rawScanUrl)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun sevenNetLoginSyncAndSubjectSummationWork() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                val body = request.body.readUtf8()
                return when (path) {
                    "/login" -> {
                        assertTrue(body.contains("\"Code\":\"13700137000\""))
                        assertTrue(body.contains("\"Pass\":\"7netPass\""))
                        MockResponse()
                            .setResponseCode(200)
                            .addHeader("Set-Cookie", "7netticket=TICKET_777; Path=/")
                            .setBody("+OK {\"name\":\"赵同学\"}")
                    }
                    "/Exam/claimExamList" -> {
                        assertEquals("7netticket=TICKET_777", request.getHeader("Cookie"))
                        val arr = JSONArray().put(
                            JSONObject()
                                .put("examGuid", "GUID_001")
                                .put("examName", "七天十月联考")
                                .put("examTime", "2026/10/18"),
                        )
                        MockResponse().setResponseCode(200).setBody("+OK $arr")
                    }
                    "/scorereport/examInfo" -> {
                        val obj = JSONObject()
                            .put("classRank", 4)
                            .put(
                                "List",
                                JSONArray()
                                    .put(JSONObject().put("kmName", "数学").put("classAvg", 110.0))
                                    .put(JSONObject().put("kmName", "物理").put("myScore", 88.0).put("fullScore", 100.0)),
                            )
                        MockResponse().setResponseCode(200).setBody("+OK $obj")
                    }
                    "/scorereport/subjectInfo" -> {
                        if (body.contains("数学")) {
                            val qs = JSONArray()
                                .put(JSONObject().put("th", "1").put("myScore", 5).put("score", 5).put("myAnswer", "B"))
                                .put(JSONObject().put("th", "2").put("myScore", 130).put("score", 145).put("isSub", 1))
                            MockResponse().setResponseCode(200).setBody("+OK $qs")
                        } else {
                            MockResponse().setResponseCode(200).setBody("+OK []")
                        }
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val client = SevenNetClient(baseUrl = server.url("").toString().trimEnd('/'))
            val session = client.loginByPassword("13700137000", "7netPass")
            assertEquals("TICKET_777", session.ticket)
            assertEquals("赵同学", session.studentName)

            val outcome = client.syncAllExams(session)
            assertEquals(1, outcome.exams.size)
            val exam = outcome.exams.single()
            assertEquals(SyncPlatform.SEVEN_NET.id, exam.source)
            assertEquals("2026-10-18", exam.date)
            assertEquals(4, exam.totalClassRank)
            val sx = exam.subjects.first { it.key == "sx" }
            assertEquals(135.0, sx.score!!, 1e-6)
            assertEquals(150.0, sx.full, 1e-6)
            val wl = exam.subjects.first { it.key == "wl" }
            assertEquals(88.0, wl.score!!, 1e-6)
            assertEquals(223.0, exam.totalScore!!, 1e-6)
            assertEquals(2, outcome.papers["GUID_001:sx"]?.items?.size)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun repositoryKeepsSameExternalIdIsolatedAcrossDifferentPlatforms() {
        val dir = Files.createTempDirectory("multi-platform-repo-test").toFile()
        try {
            val repo = LocalGradeRepository(dir)
            val hfsExam = StoredExam(
                id = 0, name = "好分数期中", date = "2026-11-05", term = "2026-2027学年上学期",
                source = SyncPlatform.HAOFENSHU.id, externalId = "EX_SHARED_ID",
                subjects = listOf(StoredSubjectScore("sx", "数学", 150.0, 130.0)),
                totalScore = 130.0, totalFull = 150.0,
            )
            val zxwExam = StoredExam(
                id = 0, name = "智学网期中", date = "2026-11-06", term = "2026-2027学年上学期",
                source = SyncPlatform.ZHIXUE.id, externalId = "EX_SHARED_ID",
                subjects = listOf(StoredSubjectScore("sx", "数学", 150.0, 136.0)),
                totalScore = 136.0, totalFull = 150.0,
            )
            val r1 = repo.mergePlatformExams(listOf(hfsExam))
            val r2 = repo.mergePlatformExams(listOf(zxwExam))
            assertEquals(1, r1.addedCount)
            assertEquals(1, r2.addedCount)
            assertEquals(2, r2.snapshot.exams.size)
            assertTrue(r2.snapshot.exams.any { it.source == SyncPlatform.HAOFENSHU.id && it.name == "好分数期中" })
            assertTrue(r2.snapshot.exams.any { it.source == SyncPlatform.ZHIXUE.id && it.name == "智学网期中" })

            // Re-syncing haofenshu updates only haofenshu entry
            val r3 = repo.mergePlatformExams(listOf(hfsExam.copy(totalScore = 132.0)))
            assertEquals(0, r3.addedCount)
            assertEquals(1, r3.updatedCount)
            assertEquals(2, r3.snapshot.exams.size)
            assertEquals(132.0, r3.snapshot.exams.first { it.source == SyncPlatform.HAOFENSHU.id }.totalScore!!, 1e-6)
            assertEquals(136.0, r3.snapshot.exams.first { it.source == SyncPlatform.ZHIXUE.id }.totalScore!!, 1e-6)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun jsonResp(obj: JSONObject): MockResponse =
        MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(obj.toString())
}
