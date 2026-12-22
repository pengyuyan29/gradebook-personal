package cn.gradebook.personal

import cn.gradebook.personal.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class UpdateModelsTest {

    @Test
    fun parsesGithubReleaseAndComparesVersionsCorrectly() {
        val fakeRelease = JSONObject()
            .put("tag_name", "v1.2.0")
            .put("published_at", "2026-12-28T10:00:00Z")
            .put("html_url", "https://github.com/pengyuyan29/gradebook-personal/releases/tag/v1.2.0")
            .put(
                "body",
                """
                ## 成绩册 · 个人版 v1.2.0
                ### 更新内容
                - 优化全班成绩单导入体验
                - 新增更多查分平台支持
                ### 安装包校验信息
                - 文件名：`gradebook-personal-1.2.0.apk`（2.10 MB）
                - versionCode: 120
                - SHA-256: AABBCCDD00112233445566778899AABBCCDDEEFF00112233445566778899AABB
                """.trimIndent(),
            )
            .put(
                "assets",
                JSONArray().put(
                    JSONObject()
                        .put("name", "gradebook-personal-1.2.0.apk")
                        .put("size", 2202009L)
                        .put("browser_download_url", "https://github.com/pengyuyan29/gradebook-personal/releases/download/v1.2.0/gradebook-personal-1.2.0.apk"),
                ),
            )

        val info = parseGithubRelease(fakeRelease, "pengyuyan29/gradebook-personal")
        assertNotNull(info)
        assertEquals("1.2.0", info!!.versionName)
        assertEquals(120, info.versionCode)
        assertEquals("2026-12-28", info.releasedAt)
        assertEquals("AABBCCDD00112233445566778899AABBCCDDEEFF00112233445566778899AABB", info.sha256)
        assertEquals(2, info.changelog.size)
        assertTrue(info.isNewerThan(100, "1.0.0"))
        assertFalse(info.isNewerThan(120, "1.2.0"))
        assertFalse(info.isNewerThan(130, "1.3.0"))

        assertEquals(GuideMode.FRESH_INSTALL, determineGuideMode(0, false, 100))
        assertEquals(GuideMode.UPDATED, determineGuideMode(0, true, 100))
        assertEquals(GuideMode.UPDATED, determineGuideMode(100, true, 110))
        assertNull(determineGuideMode(110, true, 110))
    }
}
