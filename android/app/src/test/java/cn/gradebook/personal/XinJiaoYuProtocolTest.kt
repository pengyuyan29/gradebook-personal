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

class XinJiaoYuProtocolTest {

    @Test
    fun aesEcbAndMd5SignaturesMatchProtocol() {
        val plain = "test-safecode-123"
        val cipher = XinJiaoYuCrypto.aesEncrypt(plain)
        assertNotEquals(plain, cipher)
        assertEquals(plain, XinJiaoYuCrypto.aesDecrypt(cipher))

        val sessionId = XinJiaoYuCrypto.generateClientSessionId(1700000000000L)
        assertTrue(sessionId.startsWith("1700000000000"))
        assertEquals(23, sessionId.length)

        val md5 = XinJiaoYuCrypto.md5Hex("hello")
        assertEquals("5d41402abc4b2a76b9719d911017c592", md5)
        assertEquals(
            XinJiaoYuCrypto.md5Hex("front" + sessionId + 1700000000000L),
            XinJiaoYuCrypto.safeCodeSign(sessionId, 1700000000000L),
        )
        assertEquals(
            XinJiaoYuCrypto.md5Hex(plain + 1700000000000L + sessionId + "front"),
            XinJiaoYuCrypto.requestHeaderSign(plain, 1700000000000L, sessionId),
        )
    }

    @Test
    fun qrCodeMatrixGeneratesValidFinderPatternsForUrls() {
        val url = "https://www.xinjiaoyu.com/auth/qr?token=abcdef0123456789"
        val matrix = QrCodeGenerator.encodeMatrix(url)
        assertTrue(matrix.size >= 21)
        assertEquals(matrix.size, matrix[0].size)
        // Top-left 7x7 finder outer border must be dark
        for (i in 0 until 7) {
            assertTrue(matrix[0][i])
            assertTrue(matrix[6][i])
            assertTrue(matrix[i][0])
            assertTrue(matrix[i][6])
        }
        // Center 3x3 of top-left finder must be dark
        assertTrue(matrix[3][3])
    }

    @Test
    fun endToEndPasswordLoginSyncAndPaperDetailsWork() {
        val safeCodePlain = "SAFE_CODE_XYZ"
        val safeCodeEncrypted = XinJiaoYuCrypto.aesEncrypt(safeCodePlain)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/v3/server_system/system/code") -> {
                        jsonResp(JSONObject().put("code", 200).put("data", safeCodeEncrypted))
                    }
                    path.startsWith("/api/v3/server_system/auth/login") && !path.contains("qrcode") && !path.contains("mobile") -> {
                        val body = JSONObject(request.body.readUtf8())
                        assertEquals("13800138000", XinJiaoYuCrypto.aesDecrypt(body.getString("username")))
                        assertEquals("secret123", XinJiaoYuCrypto.aesDecrypt(body.getString("password")))
                        // Verify request header signing
                        val cs = request.getHeader("clientSession")!!
                        val t = request.getHeader("t")!!.toLong()
                        assertEquals(XinJiaoYuCrypto.requestHeaderSign(safeCodePlain, t, cs), request.getHeader("encrypt"))
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONObject()
                                    .put("token", "TOK_123")
                                    .put("accessToken", "ACC_456")
                                    .put("tokenEffectDuration", 7200000L)
                                    .put(
                                        "info",
                                        JSONObject()
                                            .put("id", "U1")
                                            .put("username", "13800138000")
                                            .put("realName", "张同学")
                                            .put("roleTypeId", "10")
                                            .put(
                                                "school",
                                                JSONObject()
                                                    .put("studentId", "STU_99")
                                                    .put("schoolId", "SCH_7")
                                                    .put("classId", "CLS_3")
                                                    .put("studentName", "张同学")
                                                    .put("schoolName", "第一中学")
                                                    .put("className", "高二(1)班")
                                                    .put("gradeName", "高二"),
                                            ),
                                    ),
                            ),
                        )
                    }
                    path.startsWith("/api/v3/server_school/school/student/grade/schoolYear") -> {
                        assertEquals("JBY TOK_123", request.getHeader("Authorization"))
                        assertEquals("ACC_456", request.getHeader("accessToken"))
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONArray().put(
                                    JSONObject()
                                        .put("schoolYearName", "2026-2027")
                                        .put("gradeId", "G2")
                                        .put("gradeName", "高二")
                                        .put("startTime", "2026-09-01")
                                        .put("endTime", "2027-07-15")
                                        .put("isHistory", false),
                                ),
                            ),
                        )
                    }
                    path.startsWith("/api/v3/server_exam_new/exam/situation/student/page") -> {
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONObject()
                                    .put("current", 1)
                                    .put("size", 50)
                                    .put("total", 1)
                                    .put(
                                        "records",
                                        JSONArray().put(
                                            JSONObject()
                                                .put("examId", "EX_2026_MID")
                                                .put("examName", "高二上期中联考")
                                                .put("examStartTime", "2026-11-12 08:00:00")
                                                .put("study", true),
                                        ),
                                    ),
                            ),
                        )
                    }
                    path.startsWith("/api/v3/server_exam_new/exam/setting/student/view/object/list") -> {
                        // Simulate school allowing score, classAvg, classRank, but hiding gradeRank
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONArray()
                                    .put(JSONObject().put("tableHeaderId", 1).put("chooseFlag", true))
                                    .put(JSONObject().put("tableHeaderId", 4).put("chooseFlag", true))
                                    .put(JSONObject().put("tableHeaderId", 10).put("chooseFlag", true))
                                    .put(JSONObject().put("tableHeaderId", 11).put("chooseFlag", false)),
                            ),
                        )
                    }
                    path.startsWith("/api/v3/server_exam_report/track/student/course/score/summary") -> {
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONObject()
                                    .put("score", 258.5)
                                    .put("fullScore", 300.0)
                                    .put("classAvgScore", 224.0)
                                    .put("classRank", 2)
                                    .put("gradeRank", 15) // hidden by permission flag above
                                    .put(
                                        "courseScoreList",
                                        JSONArray()
                                            .put(
                                                JSONObject()
                                                    .put("courseId", "C_YW")
                                                    .put("courseName", "语文")
                                                    .put("score", 121.5)
                                                    .put("fullScore", 150.0)
                                                    .put("classAvgScore", 109.0)
                                                    .put("classRank", 3)
                                                    .put("gradeRank", 20),
                                            )
                                            .put(
                                                JSONObject()
                                                    .put("courseId", "C_SX")
                                                    .put("courseName", "数学")
                                                    .put("score", 137.0)
                                                    .put("fullScore", 150.0)
                                                    .put("classAvgScore", 115.0)
                                                    .put("classRank", 1)
                                                    .put("gradeRank", 8),
                                            ),
                                    ),
                            ),
                        )
                    }
                    path.startsWith("/api/v3/server_exam_new/sheet/question/student/course/answer/list") -> {
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONArray()
                                    .put(
                                        JSONObject()
                                            .put("questionNumber", "1")
                                            .put("score", "5")
                                            .put("totalScore", "5")
                                            .put("studentAnswer", "B")
                                            .put("classAvgScore", "4.3")
                                            .put("classRatio", 86)
                                            .put("gradeRatio", 82)
                                            .put("isSubjective", false),
                                    )
                                    .put(
                                        JSONObject()
                                            .put("questionNumber", "18")
                                            .put("score", "11")
                                            .put("totalScore", "15")
                                            .put("classAvgScore", "8.4")
                                            .put("classRatio", 56)
                                            .put("gradeRatio", 51)
                                            .put("isSubjective", true)
                                            .put("gradedScan", "https://resource.xinjiaoyu.com/scan/18_graded.png")
                                            .put("rawScan", "https://resource.xinjiaoyu.com/scan/18_raw.png"),
                                    ),
                            ),
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val client = XinJiaoYuClient(baseUrl = server.url("").toString().trimEnd('/'))
            val session = client.loginByPassword("13800138000", "secret123")
            assertTrue(session.isLoggedIn)
            assertEquals("STU_99", session.studentId)
            assertEquals("第一中学", session.schoolName)

            val outcome = client.syncAllExams(session, preferAssignedScore = false, fetchRecentPapers = true)
            assertEquals(1, outcome.exams.size)
            val exam = outcome.exams.single()
            assertEquals("EX_2026_MID", exam.externalId)
            assertEquals("2026-11-12", exam.date)
            assertEquals("2026-2027学年上学期", exam.term)
            assertEquals(258.5, exam.totalScore!!, 1e-6)
            assertEquals(2, exam.totalClassRank)
            assertNull(exam.totalGradeRank) // respected school permission flag!
            assertEquals(2, exam.subjects.size)
            assertEquals("sx", exam.subjects[1].key)
            assertEquals(1, exam.subjects[1].classRank)

            val paper = outcome.papers["EX_2026_MID:sx"]
            assertNotNull(paper)
            assertEquals(2, paper!!.items.size)
            assertEquals("https://resource.xinjiaoyu.com/scan/18_graded.png", paper.items[1].gradedScanUrl)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun smsAndQrLoginFlowsWork() {
        val safeCodePlain = "SAFE_QR_777"
        val server = MockWebServer()
        var pollCount = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/api/v3/server_system/system/code") ->
                        jsonResp(JSONObject().put("code", 200).put("data", XinJiaoYuCrypto.aesEncrypt(safeCodePlain)))
                    path.startsWith("/api/v3/server_system/system/sms/verify/code") ->
                        jsonResp(JSONObject().put("code", 200).put("msg", "ok"))
                    path.startsWith("/api/v3/server_system/auth/login/mobile") ->
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONObject().put("token", "SMS_TOK").put("accessToken", "SMS_ACC")
                                    .put("info", JSONObject().put("id", "U2").put("username", "13900139000").put("school", JSONObject().put("studentId", "STU_2"))),
                            ),
                        )
                    path.startsWith("/api/v3/server_system/auth/login/qrcode/content") ->
                        jsonResp(
                            JSONObject().put("code", 200).put(
                                "data",
                                JSONObject().put("qrcode", "QR_ID_99").put("content", "https://m.xinjiaoyu.com/qr/QR_ID_99"),
                            ),
                        )
                    path.startsWith("/api/v3/server_system/auth/login/qrcode/state") -> {
                        pollCount++
                        if (pollCount == 1) {
                            jsonResp(JSONObject().put("code", 200).put("data", JSONObject().put("state", 1)))
                        } else {
                            jsonResp(
                                JSONObject().put("code", 200).put(
                                    "data",
                                    JSONObject().put("state", 2).put(
                                        "login",
                                        JSONObject().put("token", "QR_TOK").put("accessToken", "QR_ACC")
                                            .put("info", JSONObject().put("id", "U3").put("school", JSONObject().put("studentId", "STU_3").put("studentName", "李同学"))),
                                    ),
                                ),
                            )
                        }
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val client = XinJiaoYuClient(baseUrl = server.url("").toString().trimEnd('/'))
            val pre = client.sendSmsCode("13900139000")
            val smsSession = client.loginBySms("13900139000", "123456", pre)
            assertEquals("SMS_TOK", smsSession.token)
            assertEquals("STU_2", smsSession.studentId)

            val qr = client.createLoginQrCode()
            assertEquals("QR_ID_99", qr.qrCodeId)
            val p1 = client.pollLoginQrCode(qr.qrCodeId, qr.session)
            assertEquals(1, p1.state)
            val p2 = client.pollLoginQrCode(qr.qrCodeId, qr.session)
            assertEquals(2, p2.state)
            assertEquals("李同学", p2.session?.studentName)
        } finally {
            server.shutdown()
        }
    }

    private fun jsonResp(obj: JSONObject): MockResponse =
        MockResponse().setResponseCode(200).addHeader("Content-Type", "application/json").setBody(obj.toString())
}
