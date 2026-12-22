package cn.gradebook.personal

import cn.gradebook.personal.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GradeSheetImporterTest {

    @Test
    fun parsesMultiClassXlsxWithTitleRowSummaryRowAndTieRanks() {
        val xlsxBytes = buildMinimalXlsx(
            sheetName = "高二期中",
            rows = listOf(
                listOf("高二年级 2026-11-10 期中联考成绩汇总表"),
                listOf("班级", "学号", "姓名", "语文(150)", "数学(150)", "物理(100)", "总分", "联考排名"),
                listOf("高二(1)班", "101", "张三", "120", "140", "90", "350", "15"),
                listOf("高二(1)班", "102", "李四", "120", "130", "100", "350", "15"),
                listOf("高二(1)班", "103", "王五", "110", "缺考", "80", "190", "180"),
                listOf("高二(2)班", "201", "赵六", "130", "145", "95", "370", "3"),
                listOf("平均分", "", "", "120", "138.3", "91.25", "315", ""),
            ),
        )

        val sheets = GradeSheetImporter.readFileBytes(xlsxBytes, "期中成绩单.xlsx")
        assertEquals(1, sheets.size)
        assertEquals("高二期中", sheets[0].name)

        val analysis = GradeSheetImporter.analyzeClassSheet(sheets[0], "期中成绩单.xlsx")
        assertTrue(analysis.isMultiClass)
        assertEquals(4, analysis.students.size) // 平均分汇总行被自动跳过
        assertEquals("2026-11-10", analysis.suggestedDate)
        assertEquals(3, analysis.subjectColumns.size)

        val zsIdx = analysis.students.indexOfFirst { it.name == "张三" }
        val lsIdx = analysis.students.indexOfFirst { it.name == "李四" }
        val wwIdx = analysis.students.indexOfFirst { it.name == "王五" }
        assertTrue(zsIdx >= 0 && lsIdx >= 0 && wwIdx >= 0)

        // 同分同名次 (1, 1, 3) & 年排赵六第1，张三/李四并列第2，王五第4
        assertEquals(1, analysis.students[zsIdx].computedClassRank)
        assertEquals(1, analysis.students[lsIdx].computedClassRank)
        assertEquals(3, analysis.students[wwIdx].computedClassRank)
        assertEquals(2, analysis.students[zsIdx].computedGradeRank)
        assertEquals(2, analysis.students[lsIdx].computedGradeRank)
        assertEquals(4, analysis.students[wwIdx].computedGradeRank)

        // 构建张三的个人考试记录：高二(1)班数学实考 2 人（王五缺考不计入均分）=> 班均 135.0，年均 (140+130+145)/3 = 138.33
        val exam = analysis.buildPersonalExam(zsIdx, analysis.suggestedExamName, analysis.suggestedDate, "")
        assertEquals("import_sheet", exam.source)
        assertEquals(350.0, exam.totalScore!!, 1e-6)
        assertEquals(1, exam.totalClassRank)
        assertEquals(2, exam.totalGradeRank)
        assertEquals(15, exam.totalJointRank)
        val sx = exam.subjects.first { it.key == "sx" }
        assertEquals(140.0, sx.score!!, 1e-6)
        assertEquals(135.0, sx.classAvg!!, 1e-6)
        assertEquals(138.33, sx.gradeAvg!!, 1e-2)
        assertEquals(1, sx.classRank)
        assertEquals(2, sx.gradeRank)
    }

    @Test
    fun parsesGbkCsvAndPreservesSheetGradeRankInSingleClassMode() {
        val csv = """
            姓名,语文,数学,英语,年级排名
            林同学,118,136,132,24
            陈同学,122,128,130,31
            周同学,115,120,125,52
        """.trimIndent()
        val gbkBytes = csv.toByteArray(Charset.forName("GB18030"))
        val sheets = GradeSheetImporter.readFileBytes(gbkBytes, "高二月考.csv")
        val analysis = GradeSheetImporter.analyzeClassSheet(sheets.single(), "高二月考.csv")
        assertFalse(analysis.isMultiClass)
        assertEquals(3, analysis.students.size)

        val linIdx = analysis.findBestMatchIndex(PersonalProfile(name = "林同学（示例）"))
        assertEquals(0, linIdx)
        val exam = analysis.buildPersonalExam(linIdx, "高二月考", "2026-10-20", "")
        assertEquals(1, exam.totalClassRank) // 386 班排第1
        assertEquals(24, exam.totalGradeRank) // 保留单班表格里自带的年级排名
        assertEquals(128.0, exam.subjects.first { it.key == "sx" }.classAvg!!, 1e-6)
    }

    @Test
    fun parsesPersonalHistoryPastedTsvIntoMultipleExams() {
        val tsv = """
            考试名称	日期	语文	数学	英语	班排	年排
            高二一月考	2026-09-25	114	125	128	5	58
            高二期中	2026-11-09	121	138	134	2	19
        """.trimIndent()
        val sheet = GradeSheetImporter.readPastedText(tsv)
        assertEquals(SheetImportMode.PERSONAL_HISTORY, GradeSheetImporter.detectMode(sheet.rows))
        val res = GradeSheetImporter.analyzePersonalHistorySheet(sheet)
        assertEquals(2, res.exams.size)
        assertEquals("高二一月考", res.exams[0].name)
        assertEquals(367.0, res.exams[0].totalScore!!, 1e-6)
        assertEquals(5, res.exams[0].totalClassRank)
        assertEquals("高二期中", res.exams[1].name)
        assertEquals(393.0, res.exams[1].totalScore!!, 1e-6)
        assertEquals(19, res.exams[1].totalGradeRank)
    }

    private fun buildMinimalXlsx(sheetName: String, rows: List<List<String>>): ByteArray {
        val shared = mutableListOf<String>()
        val sharedIdx = mutableMapOf<String, Int>()
        fun intern(s: String): Int = sharedIdx.getOrPut(s) {
            shared.add(s)
            shared.lastIndex
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rIdx, row ->
                append("""<row r="${rIdx + 1}">""")
                row.forEachIndexed { cIdx, cell ->
                    if (cell.isEmpty()) return@forEachIndexed
                    val colLetter = ('A' + cIdx).toString()
                    val ref = "$colLetter${rIdx + 1}"
                    val num = cell.toDoubleOrNull()
                    if (num != null && !cell.startsWith("0") && cell.length < 10) {
                        append("""<c r="$ref"><v>$cell</v></c>""")
                    } else {
                        val si = intern(cell)
                        append("""<c r="$ref" t="s"><v>$si</v></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val sharedXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${shared.size}" uniqueCount="${shared.size}">""")
            shared.forEach { s ->
                val esc = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                append("<si><t>$esc</t></si>")
            }
            append("</sst>")
        }

        val workbookXml = """<?xml version="1.0" encoding="UTF-8"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets><sheet name="$sheetName" sheetId="1" r:id="rId1"/></sheets>
            </workbook>""".trimIndent()

        val relsXml = """<?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
            </Relationships>""".trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put("xl/workbook.xml", workbookXml)
            put("xl/_rels/workbook.xml.rels", relsXml)
            put("xl/sharedStrings.xml", sharedXml)
            put("xl/worksheets/sheet1.xml", sheetXml)
        }
        return baos.toByteArray()
    }
}
