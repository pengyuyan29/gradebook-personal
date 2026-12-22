package cn.gradebook.personal.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.round

enum class SheetImportMode(val title: String, val subtitle: String) {
    CLASS_ROSTER("全班/年级成绩单", "导入整班或年级表格，自动算班均、年均与排名并提取你的成绩"),
    PERSONAL_HISTORY("个人历次成绩表", "每行为一场考试，一次批量导入多场历史成绩"),
}

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<String>>,
)

data class ImportedSubjectColumn(
    val key: String,
    val name: String,
    val columnIndex: Int,
    val fullScore: Double,
    val classRankCol: Int? = null,
    val gradeRankCol: Int? = null,
)

data class ClassStudentRow(
    val rowIndex: Int,
    val name: String,
    val studentNo: String,
    val className: String,
    val subjectScores: Map<String, Double>,
    val explicitTotal: Double?,
    val computedTotal: Double?,
    val sheetTotalClassRank: Int?,
    val sheetTotalGradeRank: Int?,
    val sheetTotalJointRank: Int?,
    val sheetSubClassRanks: Map<String, Int>,
    val sheetSubGradeRanks: Map<String, Int>,
    val academicGrade: String,
    val computedClassRank: Int? = null,
    val computedGradeRank: Int? = null,
    val computedSubClassRanks: Map<String, Int> = emptyMap(),
    val computedSubGradeRanks: Map<String, Int> = emptyMap(),
) {
    fun effectiveTotal(): Double? = computedTotal ?: explicitTotal
}

data class ClassGroupStats(
    val studentCount: Int,
    val totalAvg: Double?,
    val subjectAvgs: Map<String, Double>,
)

data class ClassSheetAnalysis(
    val suggestedExamName: String,
    val suggestedDate: String,
    val headerRowIndex: Int,
    val subjectColumns: List<ImportedSubjectColumn>,
    val students: List<ClassStudentRow>,
    val classNames: List<String>,
    val isMultiClass: Boolean,
    val classStats: Map<String, ClassGroupStats>,
    val gradeStats: ClassGroupStats,
    val warnings: List<String> = emptyList(),
) {
    fun findBestMatchIndex(profile: PersonalProfile): Int {
        if (students.isEmpty()) return -1
        val targetNo = profile.studentNo.trim()
        if (targetNo.isNotBlank()) {
            val byNo = students.indexOfFirst { it.studentNo.equals(targetNo, ignoreCase = true) }
            if (byNo >= 0) return byNo
        }
        val cleanName = profile.name
            .replace("（示例）", "")
            .replace("(示例)", "")
            .trim()
        if (cleanName.isNotBlank() && cleanName != "我的成绩册") {
            val exact = students.indexOfFirst { it.name == cleanName }
            if (exact >= 0) return exact
            val partial = students.indexOfFirst { it.name.contains(cleanName) || cleanName.contains(it.name) }
            if (partial >= 0) return partial
        }
        return 0
    }

    fun buildPersonalExam(
        studentIndex: Int,
        examName: String,
        date: String,
        term: String,
        customFullScores: Map<String, Double> = emptyMap(),
    ): StoredExam {
        require(studentIndex in students.indices) { "请选择要导入的学生" }
        val stu = students[studentIndex]
        val cleanName = examName.trim().ifBlank { suggestedExamName.ifBlank { "导入成绩单" } }
        val cleanDate = date.trim().ifBlank { suggestedDate.ifBlank { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) } }
        val cleanTerm = term.trim().ifBlank { GradeSheetImporter.inferTermFromDate(cleanDate) }
        val cStats = classStats[stu.className] ?: gradeStats

        val subjects = subjectColumns.map { col ->
            val full = (customFullScores[col.key] ?: col.fullScore).takeIf { it > 0 } ?: col.fullScore
            val score = stu.subjectScores[col.key]?.let(GradeSheetImporter::round2)
            val classAvg = cStats.subjectAvgs[col.key]?.let(GradeSheetImporter::round2)
            val gradeAvg = if (isMultiClass) gradeStats.subjectAvgs[col.key]?.let(GradeSheetImporter::round2) else null
            val classRank = stu.computedSubClassRanks[col.key] ?: stu.sheetSubClassRanks[col.key]
            val gradeRank = if (isMultiClass) {
                stu.computedSubGradeRanks[col.key] ?: stu.sheetSubGradeRanks[col.key]
            } else {
                stu.sheetSubGradeRanks[col.key]
            }
            StoredSubjectScore(
                key = col.key,
                name = col.name,
                full = GradeSheetImporter.round2(full),
                score = score,
                classAvg = classAvg,
                gradeAvg = gradeAvg,
                classRank = classRank,
                gradeRank = gradeRank,
            )
        }

        val totalFull = GradeSheetImporter.round2(subjects.sumOf { it.full })
        val totalScore = stu.effectiveTotal()?.let(GradeSheetImporter::round2)
        val totalClassAvg = cStats.totalAvg?.let(GradeSheetImporter::round2)
        val totalGradeAvg = if (isMultiClass) gradeStats.totalAvg?.let(GradeSheetImporter::round2) else null
        val totalClassRank = stu.computedClassRank ?: stu.sheetTotalClassRank
        val totalGradeRank = if (isMultiClass) {
            stu.computedGradeRank ?: stu.sheetTotalGradeRank
        } else {
            stu.sheetTotalGradeRank
        }

        return StoredExam(
            id = 0,
            name = cleanName,
            shortName = if (cleanName.length <= 8) cleanName else cleanName.take(8),
            date = cleanDate,
            term = cleanTerm,
            source = "import_sheet",
            subjects = subjects,
            totalScore = totalScore,
            totalFull = if (totalFull > 0) totalFull else null,
            totalClassAvg = totalClassAvg,
            totalGradeAvg = totalGradeAvg,
            totalClassRank = totalClassRank,
            totalGradeRank = totalGradeRank,
            totalJointRank = stu.sheetTotalJointRank,
            academicGrade = stu.academicGrade,
        )
    }
}

data class PersonalHistoryImportAnalysis(
    val headerRowIndex: Int,
    val subjectColumns: List<ImportedSubjectColumn>,
    val exams: List<StoredExam>,
    val warnings: List<String> = emptyList(),
)

/**
 * 零外部依赖多格式成绩单导入引擎：
 * - 支持 Excel `.xlsx`（纯 JDK Zip + XML 解析，支持多工作表、sharedStrings、inlineStr、稀疏单元格坐标）、
 *   CSV / TSV（自动兼容 UTF-8 / UTF-8 BOM / GB18030 中文编码）与剪贴板/微信群表格纯文本粘贴；
 * - 支持「全班/年级成绩单」模式（自动跳过标题与汇总行，按同分同名次 1,2,2,4 精准计算单科与总分班均/年均/班排/年排）
 *   以及「个人历次成绩表」模式（一键批量导入多场考试）。
 */
object GradeSheetImporter {

    private val SUMMARY_ROW_MARKERS = listOf(
        "平均分", "均分", "班均", "年均", "年级平均", "班级平均",
        "最高分", "最低分", "及格率", "优秀率", "良好率", "低分率",
        "实考人数", "参考人数", "应考人数", "合计", "总计", "汇总", "标准差",
    )

    private val NON_SUBJECT_HEADERS = listOf(
        "序号", "编号", "排名", "名次", "班排", "年排", "级排", "校排", "联排", "联考",
        "姓名", "名字", "学生", "学号", "考号", "准考证", "座位号", "班级", "班别", "年级", "学校",
        "性别", "选科", "组合", "科类", "文理", "备注", "说明", "评语", "日期", "时间", "学期", "学年",
        "考试", "场次", "总分", "合计", "均分", "平均", "进步", "退步", "变化", "升降", "进退",
        "等级", "赋分等级", "层次", "折算", "原始总分", "赋分总分", "折合", "百分位", "超越率",
    )

    private data class SubjectMatch(val key: String, val name: String, val defaultFull: Double)

    fun readFileBytes(bytes: ByteArray, fileName: String = ""): List<SpreadsheetSheet> {
        require(bytes.isNotEmpty()) { "文件内容为空" }
        // Excel .xlsx (ZIP PK\x03\x04)
        if (bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()
        ) {
            return parseXlsx(bytes)
        }
        // Legacy binary .xls (OLE2 D0 CF 11 E0)
        if (bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() &&
            bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() &&
            bytes[3] == 0xE0.toByte()
        ) {
            throw IllegalArgumentException("暂不支持旧版二进制 .xls 格式，请用 Excel / WPS 另存为 .xlsx 或 .csv，或直接复制表格内容粘贴导入")
        }
        val text = decodeTextBytes(bytes)
        val sheetName = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').ifBlank { "成绩单" }
        return listOf(SpreadsheetSheet(sheetName, parseDelimitedText(text)))
    }

    fun readPastedText(rawText: String, title: String = "粘贴成绩单"): SpreadsheetSheet {
        val rows = parseDelimitedText(rawText)
        require(rows.isNotEmpty()) { "未识别到有效表格内容，请确认粘贴了包含表头与成绩的文本" }
        return SpreadsheetSheet(title, rows)
    }

    fun detectMode(rows: List<List<String>>): SheetImportMode {
        val headerIdx = detectHeaderRowIndex(rows)
        val header = rows.getOrNull(headerIdx).orEmpty().map { cleanHeader(it) }
        val hasName = header.any { isStudentNameHeader(it) }
        val hasExam = header.any { isExamNameHeader(it) }
        return if (hasExam && !hasName) SheetImportMode.PERSONAL_HISTORY else SheetImportMode.CLASS_ROSTER
    }

    fun analyzeClassSheet(
        sheet: SpreadsheetSheet,
        fileNameHint: String = "",
    ): ClassSheetAnalysis {
        val rows = sheet.rows
        require(rows.size >= 2) { "表格有效行数不足（至少需要 1 行表头 + 1 行成绩数据）" }

        val headerIdx = detectHeaderRowIndex(rows)
        val rawHeader = rows[headerIdx]
        val headers = rawHeader.map { cleanHeader(it) }

        val nameCol = headers.indexOfFirst { isStudentNameHeader(it) }
        val studentNoCol = headers.indexOfFirst { isStudentNoHeader(it) }
        val classCol = headers.indexOfFirst { isClassHeader(it) }
        val totalCol = headers.indexOfFirst { isTotalScoreHeader(it) }
        val totalClassRankCol = headers.indexOfFirst { isTotalClassRankHeader(it) }
        val totalGradeRankCol = headers.indexOfFirst { isTotalGradeRankHeader(it) }
        val totalJointRankCol = headers.indexOfFirst { isTotalJointRankHeader(it) }
        val gradeLevelCol = headers.indexOfFirst { it == "等级" || it == "总分等级" || it == "综合等级" }

        // 先识别主科目列
        val subjectColMap = LinkedHashMap<String, ImportedSubjectColumn>()
        headers.forEachIndexed { idx, h ->
            if (idx == nameCol || idx == studentNoCol || idx == classCol || idx == totalCol ||
                idx == totalClassRankCol || idx == totalGradeRankCol || idx == totalJointRankCol || idx == gradeLevelCol
            ) return@forEachIndexed
            if (h.isBlank()) return@forEachIndexed
            if (isSubRankHeader(h) != null) return@forEachIndexed
            val matched = matchSubjectHeader(h)
            if (matched != null && !subjectColMap.containsKey(matched.key)) {
                val explicitFull = extractFullScoreFromHeader(rawHeader.getOrElse(idx) { h })
                subjectColMap[matched.key] = ImportedSubjectColumn(
                    key = matched.key,
                    name = matched.name,
                    columnIndex = idx,
                    fullScore = explicitFull ?: matched.defaultFull,
                )
            }
        }

        // 若没有匹配到已知科目名，尝试把纯数字列作为自定义科目（避开非科目列）
        if (subjectColMap.isEmpty()) {
            val sampleRows = rows.drop(headerIdx + 1).take(12)
            headers.forEachIndexed { idx, h ->
                if (idx == nameCol || idx == studentNoCol || idx == classCol || idx == totalCol || h.isBlank()) return@forEachIndexed
                if (NON_SUBJECT_HEADERS.any { h.contains(it) }) return@forEachIndexed
                val numericCount = sampleRows.count { parseScoreCell(it.getOrElse(idx) { "" }) != null }
                if (numericCount >= maxOf(1, sampleRows.size / 2)) {
                    val cleanName = stripFullScoreSuffix(h).ifBlank { h }
                    val key = resolveSubjectKey(cleanName, "c$idx")
                    if (!subjectColMap.containsKey(key)) {
                        val full = extractFullScoreFromHeader(rawHeader.getOrElse(idx) { h }) ?: defaultFullForSubject(key)
                        subjectColMap[key] = ImportedSubjectColumn(key, cleanName, idx, full)
                    }
                }
            }
        }

        // 绑定单科排名列（如「语文班排」「数学年排」）
        headers.forEachIndexed { idx, h ->
            val subRank = isSubRankHeader(h) ?: return@forEachIndexed
            val (subKey, isGrade) = subRank
            val existing = subjectColMap[subKey] ?: return@forEachIndexed
            subjectColMap[subKey] = if (isGrade) existing.copy(gradeRankCol = idx) else existing.copy(classRankCol = idx)
        }

        val subjectCols = subjectColMap.values.toList()
        require(subjectCols.isNotEmpty() || totalCol >= 0) {
            "未识别到科目或总分列，请确认表头包含科目名称（如语文、数学、英语等）"
        }

        val warnings = mutableListOf<String>()
        val rawStudents = mutableListOf<ClassStudentRow>()
        val observedMax = mutableMapOf<String, Double>()

        for (rIdx in (headerIdx + 1) until rows.size) {
            val row = rows[rIdx]
            if (row.all { it.isBlank() }) continue
            val firstText = row.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            val stuName = if (nameCol >= 0) row.getOrElse(nameCol) { "" }.trim() else ""
            val stuNo = if (studentNoCol >= 0) row.getOrElse(studentNoCol) { "" }.trim() else ""
            if (isSummaryRow(stuName, firstText, row)) continue

            val scores = LinkedHashMap<String, Double>()
            subjectCols.forEach { col ->
                val v = parseScoreCell(row.getOrElse(col.columnIndex) { "" })
                if (v != null && v >= 0.0) {
                    scores[col.key] = round2(v)
                    observedMax[col.key] = maxOf(observedMax[col.key] ?: 0.0, v)
                }
            }
            val explicitTotal = if (totalCol >= 0) parseScoreCell(row.getOrElse(totalCol) { "" })?.takeIf { it >= 0 } else null
            if (scores.isEmpty() && explicitTotal == null) continue

            val displayName = stuName.ifBlank { stuNo.ifBlank { "第${rawStudents.size + 1}行" } }
            val clsName = if (classCol >= 0) row.getOrElse(classCol) { "" }.trim() else ""
            val computedTotal = if (scores.isNotEmpty() && scores.size == subjectCols.size) {
                round2(scores.values.sum())
            } else {
                explicitTotal?.let(::round2) ?: if (scores.isNotEmpty()) round2(scores.values.sum()) else null
            }

            val sheetSubCr = mutableMapOf<String, Int>()
            val sheetSubGr = mutableMapOf<String, Int>()
            subjectCols.forEach { col ->
                col.classRankCol?.let { ci -> parseRankCell(row.getOrElse(ci) { "" })?.let { sheetSubCr[col.key] = it } }
                col.gradeRankCol?.let { gi -> parseRankCell(row.getOrElse(gi) { "" })?.let { sheetSubGr[col.key] = it } }
            }

            rawStudents.add(
                ClassStudentRow(
                    rowIndex = rIdx,
                    name = displayName,
                    studentNo = stuNo,
                    className = clsName,
                    subjectScores = scores,
                    explicitTotal = explicitTotal?.let(::round2),
                    computedTotal = computedTotal,
                    sheetTotalClassRank = totalClassRankCol.takeIf { it >= 0 }?.let { parseRankCell(row.getOrElse(it) { "" }) },
                    sheetTotalGradeRank = totalGradeRankCol.takeIf { it >= 0 }?.let { parseRankCell(row.getOrElse(it) { "" }) },
                    sheetTotalJointRank = totalJointRankCol.takeIf { it >= 0 }?.let { parseRankCell(row.getOrElse(it) { "" }) },
                    sheetSubClassRanks = sheetSubCr,
                    sheetSubGradeRanks = sheetSubGr,
                    academicGrade = if (gradeLevelCol >= 0) row.getOrElse(gradeLevelCol) { "" }.trim() else "",
                ),
            )
        }

        require(rawStudents.isNotEmpty()) { "未解析到有效的学生成绩行，请检查表格格式" }

        // 自动修正满分：若某科实际最高分高于默认满分（如满分 120 却默认 100），向上推断常见满分
        val adjustedSubjectCols = subjectCols.map { col ->
            val maxSeen = observedMax[col.key] ?: 0.0
            if (maxSeen > col.fullScore) {
                val inferred = inferFullFromObservedMax(maxSeen)
                warnings.add("「${col.name}」检测到最高分 ${maxSeen.scoreInputText()}，已自动将满分调整为 ${inferred.scoreInputText()}")
                col.copy(fullScore = inferred)
            } else col
        }

        val distinctClasses = rawStudents.map { it.className }.filter { it.isNotBlank() }.distinct()
        val isMultiClass = distinctClasses.size > 1

        // 计算全年级（全表）统计与排名（同分同名次 1,2,2,4）
        val gradeStats = computeGroupStats(rawStudents, adjustedSubjectCols)
        val totalGradeRanks = assignTieRanks(rawStudents.indices.map { i -> i to rawStudents[i].effectiveTotal() })
        val subGradeRanks = adjustedSubjectCols.associate { col ->
            col.key to assignTieRanks(rawStudents.indices.map { i -> i to rawStudents[i].subjectScores[col.key] })
        }

        // 按班级分组计算班均与班排
        val groupedIndices = rawStudents.indices.groupBy { rawStudents[it].className }
        val classStatsMap = mutableMapOf<String, ClassGroupStats>()
        val totalClassRanks = mutableMapOf<Int, Int>()
        val subClassRanks = adjustedSubjectCols.associate { it.key to mutableMapOf<Int, Int>() }

        groupedIndices.forEach { (cls, idxs) ->
            val subset = idxs.map { rawStudents[it] }
            classStatsMap[cls] = computeGroupStats(subset, adjustedSubjectCols)
            assignTieRanks(idxs.map { i -> i to rawStudents[i].effectiveTotal() }).forEach { (i, r) ->
                totalClassRanks[i] = r
            }
            adjustedSubjectCols.forEach { col ->
                assignTieRanks(idxs.map { i -> i to rawStudents[i].subjectScores[col.key] }).forEach { (i, r) ->
                    subClassRanks[col.key]!![i] = r
                }
            }
        }

        val enrichedStudents = rawStudents.mapIndexed { idx, stu ->
            val subCrMap = mutableMapOf<String, Int>()
            val subGrMap = mutableMapOf<String, Int>()
            adjustedSubjectCols.forEach { col ->
                subClassRanks[col.key]?.get(idx)?.let { subCrMap[col.key] = it }
                if (isMultiClass) {
                    subGradeRanks[col.key]?.get(idx)?.let { subGrMap[col.key] = it }
                }
            }
            stu.copy(
                computedClassRank = totalClassRanks[idx],
                computedGradeRank = if (isMultiClass) totalGradeRanks[idx] else null,
                computedSubClassRanks = subCrMap,
                computedSubGradeRanks = subGrMap,
            )
        }

        val titleCandidate = rows.take(headerIdx)
            .flatten()
            .map { it.trim() }
            .firstOrNull { it.length >= 3 }
            .orEmpty()
        val suggestedName = buildSuggestedExamName(titleCandidate, sheet.name, fileNameHint)
        val suggestedDate = extractDateFromText("$titleCandidate $fileNameHint ${sheet.name}")
            .ifBlank { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }

        return ClassSheetAnalysis(
            suggestedExamName = suggestedName,
            suggestedDate = suggestedDate,
            headerRowIndex = headerIdx,
            subjectColumns = adjustedSubjectCols,
            students = enrichedStudents,
            classNames = distinctClasses,
            isMultiClass = isMultiClass,
            classStats = classStatsMap,
            gradeStats = gradeStats,
            warnings = warnings,
        )
    }

    fun analyzePersonalHistorySheet(
        sheet: SpreadsheetSheet,
        defaultTerm: String = "",
    ): PersonalHistoryImportAnalysis {
        val rows = sheet.rows
        require(rows.size >= 2) { "表格有效行数不足（至少需要 1 行表头 + 1 行考试数据）" }
        val headerIdx = detectHeaderRowIndex(rows)
        val rawHeader = rows[headerIdx]
        val headers = rawHeader.map { cleanHeader(it) }

        val examCol = headers.indexOfFirst { isExamNameHeader(it) }.let { if (it >= 0) it else 0 }
        val dateCol = headers.indexOfFirst { it.contains("日期") || it.contains("时间") }
        val termCol = headers.indexOfFirst { it.contains("学期") || it.contains("学年") }
        val totalCol = headers.indexOfFirst { isTotalScoreHeader(it) }
        val totalAvgCol = headers.indexOfFirst { it.contains("班均") || it.contains("总分均分") || it == "平均分" }
        val classRankCol = headers.indexOfFirst { isTotalClassRankHeader(it) }
        val gradeRankCol = headers.indexOfFirst { isTotalGradeRankHeader(it) }

        val subjectCols = mutableListOf<ImportedSubjectColumn>()
        val seenKeys = mutableSetOf<String>()
        headers.forEachIndexed { idx, h ->
            if (idx == examCol || idx == dateCol || idx == termCol || idx == totalCol ||
                idx == totalAvgCol || idx == classRankCol || idx == gradeRankCol
            ) return@forEachIndexed
            val matched = matchSubjectHeader(h) ?: return@forEachIndexed
            if (seenKeys.add(matched.key)) {
                val full = extractFullScoreFromHeader(rawHeader.getOrElse(idx) { h }) ?: matched.defaultFull
                subjectCols.add(ImportedSubjectColumn(matched.key, matched.name, idx, full))
            }
        }
        require(subjectCols.isNotEmpty() || totalCol >= 0) { "未识别到科目或总分列" }

        val exams = mutableListOf<StoredExam>()
        val warnings = mutableListOf<String>()
        for (rIdx in (headerIdx + 1) until rows.size) {
            val row = rows[rIdx]
            if (row.all { it.isBlank() }) continue
            val examName = row.getOrElse(examCol) { "" }.trim()
            if (examName.isBlank() || isSummaryRow(examName, examName, row)) continue
            val subs = subjectCols.map { col ->
                val v = parseScoreCell(row.getOrElse(col.columnIndex) { "" })?.takeIf { it >= 0 }
                val full = if (v != null && v > col.fullScore) inferFullFromObservedMax(v) else col.fullScore
                StoredSubjectScore(col.key, col.name, round2(full), v?.let(::round2))
            }.filter { it.score != null }
            val explicitTotal = if (totalCol >= 0) parseScoreCell(row.getOrElse(totalCol) { "" })?.takeIf { it >= 0 } else null
            if (subs.isEmpty() && explicitTotal == null) continue

            val rawDate = if (dateCol >= 0) row.getOrElse(dateCol) { "" }.trim() else ""
            val cleanDate = normalizeDateCell(rawDate).ifBlank { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }
            val term = (if (termCol >= 0) row.getOrElse(termCol) { "" }.trim() else "")
                .ifBlank { inferTermFromDate(cleanDate).ifBlank { defaultTerm } }
            val computedTotal = explicitTotal?.let(::round2) ?: if (subs.isNotEmpty()) round2(subs.sumOf { it.score!! }) else null
            val totalFull = if (subs.isNotEmpty()) round2(subs.sumOf { it.full }) else null

            exams.add(
                StoredExam(
                    id = 0,
                    name = examName,
                    shortName = if (examName.length <= 8) examName else examName.take(8),
                    date = cleanDate,
                    term = term,
                    source = "import_sheet",
                    subjects = subs,
                    totalScore = computedTotal,
                    totalFull = totalFull,
                    totalClassAvg = totalAvgCol.takeIf { it >= 0 }?.let { parseScoreCell(row.getOrElse(it) { "" })?.let(::round2) },
                    totalClassRank = classRankCol.takeIf { it >= 0 }?.let { parseRankCell(row.getOrElse(it) { "" }) },
                    totalGradeRank = gradeRankCol.takeIf { it >= 0 }?.let { parseRankCell(row.getOrElse(it) { "" }) },
                ),
            )
        }
        require(exams.isNotEmpty()) { "未解析到有效的考试记录" }
        return PersonalHistoryImportAnalysis(headerIdx, subjectCols, exams, warnings)
    }

    /** 同分同名次（1, 2, 2, 4），与原服务端 rank.js 权威口径一致。 */
    internal fun assignTieRanks(entries: List<Pair<Int, Double?>>): Map<Int, Int> {
        val valid = entries.mapNotNull { (k, v) ->
            if (v != null && v.isFinite()) k to v else null
        }.sortedByDescending { it.second }
        val out = LinkedHashMap<Int, Int>()
        var prev: Double? = null
        var rank = 0
        valid.forEachIndexed { i, (k, v) ->
            if (prev == null || abs(v - prev!!) > 1e-6) {
                rank = i + 1
                prev = v
            }
            out[k] = rank
        }
        return out
    }

    private fun computeGroupStats(students: List<ClassStudentRow>, cols: List<ImportedSubjectColumn>): ClassGroupStats {
        val totals = students.mapNotNull { it.effectiveTotal() }
        val totalAvg = totals.takeIf { it.isNotEmpty() }?.let { round2(it.average()) }
        val subAvgs = LinkedHashMap<String, Double>()
        cols.forEach { col ->
            val vals = students.mapNotNull { it.subjectScores[col.key] }
            if (vals.isNotEmpty()) subAvgs[col.key] = round2(vals.average())
        }
        return ClassGroupStats(students.size, totalAvg, subAvgs)
    }

    // region XLSX OOXML Parser (Zero Dependency)

    private fun parseXlsx(bytes: ByteArray): List<SpreadsheetSheet> {
        val entries = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val norm = entry.name.replace('\\', '/').trimStart('/')
                    entries[norm] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()

        // 解析工作表名称与路径映射
        val relTargets = entries["xl/_rels/workbook.xml.rels"]?.let(::parseWorkbookRels).orEmpty()
        val sheetSpecs = entries["xl/workbook.xml"]?.let { parseWorkbookSheets(it, relTargets) }.orEmpty()

        val result = mutableListOf<SpreadsheetSheet>()
        if (sheetSpecs.isNotEmpty()) {
            sheetSpecs.forEach { (name, path) ->
                val xml = entries[path] ?: entries["xl/${path.trimStart('/')}"] ?: return@forEach
                val rows = parseWorksheetXml(xml, sharedStrings)
                if (rows.isNotEmpty()) result.add(SpreadsheetSheet(name, rows))
            }
        } else {
            entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }.sorted().forEachIndexed { idx, path ->
                val rows = parseWorksheetXml(entries[path]!!, sharedStrings)
                if (rows.isNotEmpty()) result.add(SpreadsheetSheet("工作表${idx + 1}", rows))
            }
        }
        require(result.isNotEmpty()) { "Excel 文件中未读取到任何工作表数据" }
        return result
    }

    private fun newXmlDoc(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = newXmlDoc(bytes)
        val siNodes = doc.getElementsByTagName("si")
        val out = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val el = siNodes.item(i) as? Element ?: continue
            val tNodes = el.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            out.add(sb.toString())
        }
        return out
    }

    private fun parseWorkbookRels(bytes: ByteArray): Map<String, String> {
        val doc = newXmlDoc(bytes)
        val rels = doc.getElementsByTagName("Relationship")
        val map = LinkedHashMap<String, String>()
        for (i in 0 until rels.length) {
            val el = rels.item(i) as? Element ?: continue
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target").replace('\\', '/').trimStart('/')
            if (id.isNotBlank() && target.isNotBlank()) {
                map[id] = if (target.startsWith("xl/")) target else "xl/$target"
            }
        }
        return map
    }

    private fun parseWorkbookSheets(bytes: ByteArray, rels: Map<String, String>): List<Pair<String, String>> {
        val doc = newXmlDoc(bytes)
        val sheets = doc.getElementsByTagName("sheet")
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until sheets.length) {
            val el = sheets.item(i) as? Element ?: continue
            val name = el.getAttribute("name").ifBlank { "工作表${i + 1}" }
            val rId = el.getAttribute("r:id").ifBlank { el.getAttribute("id") }
            val target = rels[rId] ?: "xl/worksheets/sheet${i + 1}.xml"
            out.add(name to target)
        }
        return out
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = newXmlDoc(bytes)
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()
        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cells = mutableMapOf<Int, String>()
            var maxCol = -1
            var fallbackCol = 0
            val children = rowEl.childNodes
            for (j in 0 until children.length) {
                val node = children.item(j)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val cEl = node as Element
                if (cEl.tagName != "c" && !cEl.tagName.endsWith(":c")) continue
                val ref = cEl.getAttribute("r")
                val colIdx = if (ref.isNotBlank()) columnLettersToIndex(ref) else fallbackCol
                fallbackCol = colIdx + 1
                val type = cEl.getAttribute("t")
                val value = extractCellText(cEl, type, sharedStrings).trim()
                if (value.isNotEmpty()) {
                    cells[colIdx] = value
                    if (colIdx > maxCol) maxCol = colIdx
                }
            }
            if (maxCol >= 0) {
                rows.add(List(maxCol + 1) { col -> cells[col].orEmpty() })
            }
        }
        return rows
    }

    private fun extractCellText(cEl: Element, type: String, sharedStrings: List<String>): String {
        return when (type) {
            "s" -> {
                val idx = firstChildText(cEl, "v").trim().toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
            }
            "inlineStr" -> {
                val tNodes = cEl.getElementsByTagName("t")
                val sb = StringBuilder()
                for (i in 0 until tNodes.length) sb.append(tNodes.item(i).textContent.orEmpty())
                sb.toString()
            }
            "b" -> if (firstChildText(cEl, "v").trim() == "1") "TRUE" else "FALSE"
            else -> firstChildText(cEl, "v")
        }
    }

    private fun firstChildText(el: Element, tag: String): String {
        val list = el.getElementsByTagName(tag)
        return if (list.length > 0) list.item(0).textContent.orEmpty() else ""
    }

    private fun columnLettersToIndex(cellRef: String): Int {
        var idx = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                idx = idx * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                idx = idx * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (idx - 1).coerceAtLeast(0)
    }

    // endregion

    // region CSV / TSV / Text Decoding

    private fun decodeTextBytes(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        // 严格尝试 UTF-8，若含非法字节则回退 GB18030 / GBK（中文 Excel 默认导出编码）
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            val cs = runCatching { Charset.forName("GB18030") }.getOrElse {
                runCatching { Charset.forName("GBK") }.getOrDefault(Charsets.UTF_8)
            }
            String(bytes, cs)
        }
    }

    fun parseDelimitedText(raw: String): List<List<String>> {
        val text = raw.removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return emptyList()
        val sampleLines = text.lineSequence().filter { it.isNotBlank() }.take(8).toList()
        val tabHits = sampleLines.sumOf { line -> line.count { it == '\t' } }
        val commaHits = sampleLines.sumOf { line -> line.count { it == ',' || it == '，' } }
        val semiHits = sampleLines.sumOf { line -> line.count { it == ';' } }

        return when {
            tabHits >= sampleLines.size -> parseDelim(text, '\t')
            commaHits >= sampleLines.size -> parseDelim(text.replace('，', ','), ',')
            semiHits >= sampleLines.size -> parseDelim(text, ';')
            else -> {
                // 微信/QQ 空格分隔纯文本表格回退
                sampleLines.let {
                    text.lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { it.split(Regex("\\s+")) }
                        .filter { it.any(String::isNotBlank) }
                        .toList()
                }
            }
        }
    }

    private fun parseDelim(text: String, delim: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(c)
                }
            } else when (c) {
                '"' -> inQuotes = true
                delim -> {
                    currentRow.add(cell.toString().trim())
                    cell.setLength(0)
                }
                '\n' -> {
                    currentRow.add(cell.toString().trim())
                    cell.setLength(0)
                    if (currentRow.any(String::isNotBlank)) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any(String::isNotBlank)) rows.add(currentRow.toList())
        }
        return rows
    }

    // endregion

    // region Header & Cell Heuristics

    private fun detectHeaderRowIndex(rows: List<List<String>>): Int {
        var bestIdx = 0
        var bestScore = -1
        val limit = minOf(rows.size, 10)
        for (i in 0 until limit) {
            val row = rows[i]
            val nonBlank = row.count { it.isNotBlank() }
            if (nonBlank < 2) continue
            var score = 0
            row.forEach { rawCell ->
                val h = cleanHeader(rawCell)
                if (h.isBlank()) return@forEach
                when {
                    isStudentNameHeader(h) -> score += 6
                    isExamNameHeader(h) -> score += 5
                    isStudentNoHeader(h) || isClassHeader(h) -> score += 3
                    isTotalScoreHeader(h) -> score += 4
                    matchSubjectHeader(h) != null -> score += 4
                    isTotalClassRankHeader(h) || isTotalGradeRankHeader(h) -> score += 2
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        return bestIdx
    }

    private fun cleanHeader(raw: String): String =
        raw.trim().replace(Regex("\\s+"), "").replace('（', '(').replace('）', ')')

    private fun isStudentNameHeader(h: String): Boolean =
        h == "姓名" || h == "学生姓名" || h == "名字" || h == "学生" || h.equals("name", ignoreCase = true)

    private fun isStudentNoHeader(h: String): Boolean =
        h == "学号" || h == "考号" || h == "准考证号" || h == "考试号" || h == "学籍号" || h.equals("id", ignoreCase = true)

    private fun isClassHeader(h: String): Boolean =
        h == "班级" || h == "班别" || h == "行政班" || h == "教学班" || h == "班" || h.equals("class", ignoreCase = true)

    private fun isExamNameHeader(h: String): Boolean =
        h == "考试" || h == "考试名称" || h == "场次" || h == "考试名" || h == "测验"

    private fun isTotalScoreHeader(h: String): Boolean {
        val base = stripFullScoreSuffix(h)
        return base == "总分" || base == "总成绩" || base == "赋分总分" || base == "原始总分" || base == "合计" || base == "语数英总分" || base == "九科总分"
    }

    private fun isTotalClassRankHeader(h: String): Boolean =
        h == "班排" || h == "班级排名" || h == "班名次" || h == "班次" || h == "总分班排" || h == "班内排名" || h == "名次" || h == "排名"

    private fun isTotalGradeRankHeader(h: String): Boolean =
        h == "年排" || h == "年级排名" || h == "级排" || h == "级名次" || h == "校排" || h == "校名次" || h == "总分年排" || h == "年级名次"

    private fun isTotalJointRankHeader(h: String): Boolean =
        h == "联排" || h == "联考排名" || h == "联考名次" || h == "市排" || h == "区排"

    private fun isSubRankHeader(h: String): Pair<String, Boolean>? {
        val rankSuffix = listOf("班排", "班级排名", "班名次", "年排", "年级排名", "级名次", "校排", "名次", "排名")
        val matchedSuffix = rankSuffix.firstOrNull { h.endsWith(it) && h.length > it.length } ?: return null
        val prefix = h.removeSuffix(matchedSuffix)
        val sub = matchSubjectHeader(prefix) ?: return null
        val isGrade = matchedSuffix.contains("年") || matchedSuffix.contains("级") || matchedSuffix.contains("校")
        return sub.key to isGrade
    }

    private fun matchSubjectHeader(h: String): SubjectMatch? {
        val base = stripFullScoreSuffix(h)
            .removeSuffix("成绩")
            .removeSuffix("得分")
            .removeSuffix("分数")
            .removeSuffix("赋分")
            .removeSuffix("原始分")
            .removeSuffix("原始")
            .trim()
        if (base.isBlank()) return null
        if (base.contains("排名") || base.contains("名次") || base.contains("班排") || base.contains("年排") ||
            base.contains("均分") || base.contains("平均") || base.contains("等级") || base.contains("总分") ||
            base.contains("进步") || base.contains("变化")
        ) return null
        return when {
            base == "语文" || base == "语" -> SubjectMatch("yw", "语文", 150.0)
            base == "数学" || base == "数" || base == "理数" || base == "文数" || base == "理科数学" || base == "文科数学" -> SubjectMatch("sx", "数学", 150.0)
            base == "英语" || base == "英" || base == "外语" -> SubjectMatch("yy", "英语", 150.0)
            base == "物理" || base == "物" -> SubjectMatch("wl", "物理", 100.0)
            base == "化学" || base == "化" -> SubjectMatch("hx", "化学", 100.0)
            base == "生物" || base == "生物学" || base == "生" -> SubjectMatch("sw", "生物", 100.0)
            base == "政治" || base == "思想政治" || base == "道法" || base == "道德与法治" || base == "政" -> SubjectMatch("zz", "政治", 100.0)
            base == "历史" || base == "历" || base == "史" -> SubjectMatch("ls", "历史", 100.0)
            base == "地理" || base == "地" -> SubjectMatch("dl", "地理", 100.0)
            base == "日语" -> SubjectMatch("ry", "日语", 150.0)
            base == "俄语" -> SubjectMatch("ey", "俄语", 150.0)
            base == "技术" -> SubjectMatch("js", "技术", 100.0)
            base == "信息技术" || base == "信息" -> SubjectMatch("xxjs", "信息技术", 100.0)
            base == "通用技术" || base == "通用" -> SubjectMatch("tyjs", "通用技术", 100.0)
            base == "科学" -> SubjectMatch("kx", "科学", 160.0)
            base == "体育" -> SubjectMatch("ty", "体育", 50.0)
            else -> null
        }
    }

    private fun stripFullScoreSuffix(h: String): String =
        h.replace(Regex("\\([^)]*\\)"), "")
            .replace(Regex("/\\d+(\\.\\d+)?分?$"), "")
            .trim()

    private fun extractFullScoreFromHeader(raw: String): Double? {
        val m = Regex("[（(/]\\s*(?:满分)?\\s*(\\d+(?:\\.\\d+)?)\\s*分?\\s*[）)]?").find(raw)
        val v = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        return v?.takeIf { it in 10.0..1500.0 }
    }

    private fun inferFullFromObservedMax(maxSeen: Double): Double = when {
        maxSeen <= 50.0 -> 50.0
        maxSeen <= 60.0 -> 60.0
        maxSeen <= 70.0 -> 70.0
        maxSeen <= 80.0 -> 80.0
        maxSeen <= 100.0 -> 100.0
        maxSeen <= 110.0 -> 110.0
        maxSeen <= 120.0 -> 120.0
        maxSeen <= 150.0 -> 150.0
        maxSeen <= 200.0 -> 200.0
        maxSeen <= 300.0 -> 300.0
        else -> round2(kotlin.math.ceil(maxSeen / 10.0) * 10.0)
    }

    private fun isSummaryRow(stuName: String, firstText: String, row: List<String>): Boolean {
        val check = listOf(stuName, firstText) + row.take(3)
        return check.any { cell ->
            val s = cell.trim()
            s.isNotEmpty() && SUMMARY_ROW_MARKERS.any { m -> s == m || s.startsWith(m) }
        }
    }

    private fun parseScoreCell(raw: String): Double? {
        val s = raw.trim()
            .removeSuffix("分")
            .trim()
        if (s.isEmpty() || s == "-" || s == "--" || s == "/" || s == "缺考" || s == "缓考" || s == "作弊" || s == "未考") {
            return null
        }
        return s.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    }

    private fun parseRankCell(raw: String): Int? {
        val s = raw.trim()
            .removePrefix("第")
            .removeSuffix("名")
            .trim()
        return s.toDoubleOrNull()?.toInt()?.takeIf { it > 0 }
    }

    private fun normalizeDateCell(raw: String): String {
        val direct = extractDateFromText(raw)
        if (direct.isNotBlank()) return direct
        // Excel serial date (days since 1899-12-30)
        val serial = raw.trim().toDoubleOrNull()?.toLong()
        if (serial != null && serial in 36526L..60000L) {
            return LocalDate.of(1899, 12, 30).plusDays(serial).format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
        return ""
    }

    private fun extractDateFromText(raw: String): String {
        val m = Regex("(20\\d{2})[-/.年](\\d{1,2})[-/.月](\\d{1,2})").find(raw) ?: return ""
        return "${m.groupValues[1]}-${m.groupValues[2].padStart(2, '0')}-${m.groupValues[3].padStart(2, '0')}"
    }

    private fun buildSuggestedExamName(titleRow: String, sheetName: String, fileName: String): String {
        val cleanFile = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
        val candidate = when {
            titleRow.length in 3..30 -> titleRow
            cleanFile.isNotBlank() && !cleanFile.matches(Regex("^[0-9a-fA-F-]+$")) -> cleanFile
            sheetName.isNotBlank() && !sheetName.startsWith("Sheet", ignoreCase = true) && !sheetName.startsWith("工作表") -> sheetName
            else -> "导入考试成绩单"
        }
        return candidate
            .replace(Regex("成绩汇总表$|成绩总表$|成绩单$|成绩表$"), "")
            .trim()
            .ifBlank { candidate }
    }

    internal fun inferTermFromDate(date: String): String {
        val m = Regex("(\\d{4})-(\\d{2})-\\d{2}").find(date) ?: return ""
        val y = m.groupValues[1].toInt()
        val month = m.groupValues[2].toInt()
        return if (month >= 9) "${y}-${y + 1}学年上学期"
        else if (month == 1) "${y - 1}-${y}学年上学期"
        else "${y - 1}-${y}学年下学期"
    }

    internal fun round2(v: Double): Double = round(v * 100.0) / 100.0

    // endregion
}
