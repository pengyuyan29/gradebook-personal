package cn.gradebook.personal

import cn.gradebook.personal.data.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class PersonalRepositoryAndAchievementTest {

    @Test
    fun repositoryCrudBackupAndManualOverrideMergeWork() {
        val dir = Files.createTempDirectory("personal-gradebook-test").toFile()
        try {
            val repo = LocalGradeRepository(dir)
            assertTrue(repo.load().exams.isEmpty())

            // Seed demo data & verify Dataset + Recap + Achievements
            val seeded = repo.seedDemoData()
            assertEquals(3, seeded.exams.size)
            assertTrue(seeded.hasDemoExams())
            val ds = seeded.toDataset()
            assertEquals(3, ds.exams.size)
            assertTrue(ds.hasAnyArtsOrScience())
            assertNotNull(ds.averages[3]?.get("sx")?.average)

            // Verify cached demo paper bundle
            val demoPaper = repo.loadPaperBundle(3, "sx")
            assertNotNull(demoPaper)
            assertEquals(6, demoPaper!!.items.size)

            // Verify offline achievements evaluate cleanly
            val archive = PersonalAchievementEngine.evaluate(ds)
            assertTrue(archive.total >= 65)
            assertTrue(archive.unlocked > 5)
            val rank1 = archive.items.find { it.id == "rank1" }
            assertNotNull(rank1)
            assertTrue(rank1!!.unlocked)
            assertTrue(rank1.isActive)
            assertEquals(1, rank1.hold)
            val sxFirst = archive.items.find { it.id == "subj_sx_r1" }
            assertNotNull(sxFirst)
            assertTrue(sxFirst!!.unlocked)
            assertTrue(sxFirst.isActive)
            val nineAll = archive.items.find { it.id == "nine_all" }
            assertTrue(nineAll!!.unlocked)

            // Verify offline personal recap generates exam & year books
            val recap = personalRecapData(ds, archive)
            val lib = recap.library(1, archive)
            assertEquals(3, lib.exams.size)
            assertEquals(1, lib.years.size)

            // Merge XinJiaoYu exam clears demo data
            val xjyExam = StoredExam(
                id = 0,
                name = "2026秋期中",
                date = "2026-11-10",
                term = "2026-2027学年上学期",
                source = "xinjiaoyu",
                externalId = "EXT_1001",
                subjects = listOf(
                    StoredSubjectScore("yw", "语文", 150.0, 120.0, classAvg = 110.0, xjyCourseId = "c_yw"),
                    StoredSubjectScore("sx", "数学", 150.0, 140.0, classAvg = 115.0, xjyCourseId = "c_sx"),
                ),
                totalScore = 260.0,
                totalFull = 300.0,
                totalClassAvg = 225.0,
            )
            val merged1 = repo.mergeXinJiaoYuExams(listOf(xjyExam), clearDemoData = true)
            assertEquals(1, merged1.addedCount)
            assertEquals(1, merged1.snapshot.exams.size)
            val savedId = merged1.snapshot.exams.single().id

            // User manually supplements classRank on synced exam
            val edited = merged1.snapshot.exams.single().copy(
                manualOverride = true,
                totalClassRank = 2,
                totalGradeRank = 18,
            )
            repo.upsertExam(edited)

            // Re-sync from XinJiaoYu where rank is null (hidden by school): manual rank must be preserved
            val merged2 = repo.mergeXinJiaoYuExams(
                listOf(xjyExam.copy(totalClassRank = null, totalGradeRank = null)),
                preserveManualOverrides = true,
            )
            assertEquals(1, merged2.preservedManualCount)
            val after = merged2.snapshot.exams.single()
            assertEquals(savedId, after.id)
            assertEquals(2, after.totalClassRank)
            assertEquals(18, after.totalGradeRank)

            // Export and import into fresh directory
            repo.savePaperBundle(
                PaperAnswerBundle(
                    examId = savedId,
                    subjectKey = "sx",
                    subjectName = "数学",
                    items = listOf(QuestionAnswerItem("1", 5.0, 5.0, "A", 4.5, 90.0, 88.0, false)),
                ),
            )
            val backupJson = repo.exportBackupJson()
            val dir2 = Files.createTempDirectory("personal-gradebook-restore").toFile()
            try {
                val repo2 = LocalGradeRepository(dir2)
                val restored = repo2.importBackupJson(backupJson, replaceAll = true)
                assertEquals(1, restored.exams.size)
                assertEquals("2026秋期中", restored.exams.single().name)
                val restoredPaper = repo2.loadPaperBundle(savedId, "sx")
                assertNotNull(restoredPaper)
                assertEquals(1, restoredPaper!!.items.size)
            } finally {
                dir2.deleteRecursively()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun timedAchievementExpiresOnNextExamWhenNotMaintained() {
        val snap = PersonalStoreSnapshot(
            exams = listOf(
                StoredExam(
                    id = 1, name = "一月考", date = "2026-09-20", term = "2026-2027学年上学期",
                    subjects = listOf(StoredSubjectScore("sx", "数学", 150.0, 150.0, classRank = 1)),
                    totalScore = 150.0, totalFull = 150.0, totalClassRank = 1,
                ),
                StoredExam(
                    id = 2, name = "二月考", date = "2026-10-20", term = "2026-2027学年上学期",
                    subjects = listOf(StoredSubjectScore("sx", "数学", 150.0, 130.0, classRank = 4)),
                    totalScore = 130.0, totalFull = 150.0, totalClassRank = 4,
                ),
            ),
        )
        val archive = PersonalAchievementEngine.evaluate(snap.toDataset())
        val rank1 = archive.items.first { it.id == "rank1" }
        assertTrue(rank1.unlocked)
        assertEquals("expired", rank1.status)
        assertEquals(0, rank1.hold)
        assertEquals(1, rank1.best)
        assertEquals("二月考", rank1.expiresAfter)

        val perfect = archive.items.first { it.id == "perfect" }
        assertTrue(perfect.unlocked)
        assertEquals("active", perfect.status) // permanent never expires
    }
}
