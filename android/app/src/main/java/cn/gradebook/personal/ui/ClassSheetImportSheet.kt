package cn.gradebook.personal.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassSheetImportSheet(
    model: GradeViewModel,
    onDismiss: () -> Unit,
) {
    val dark = LocalAppearance.current.dark
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val profile = model.state.snapshot.profile

    var mode by remember { mutableStateOf(SheetImportMode.CLASS_ROSTER) }
    var inputTab by remember { mutableIntStateOf(0) } // 0=文件导入(.xlsx/.csv) 1=粘贴文本
    var pastedText by remember { mutableStateOf("") }
    var sourceLabel by remember { mutableStateOf("") }
    var sheets by remember { mutableStateOf<List<SpreadsheetSheet>>(emptyList()) }
    var selectedSheetIndex by remember { mutableIntStateOf(0) }
    var parseError by remember { mutableStateOf<String?>(null) }

    // 全班成绩单状态
    var classAnalysis by remember { mutableStateOf<ClassSheetAnalysis?>(null) }
    var selectedStudentIndex by remember { mutableIntStateOf(-1) }
    var studentQuery by remember { mutableStateOf("") }
    var examName by remember { mutableStateOf("") }
    var examDate by remember { mutableStateOf("") }
    var examTerm by remember { mutableStateOf(profile.term) }
    var syncProfileChecked by remember {
        mutableStateOf(profile.name.isBlank() || profile.name.contains("示例") || profile.name == "我的成绩册")
    }

    // 个人历次成绩表状态
    var historyAnalysis by remember { mutableStateOf<PersonalHistoryImportAnalysis?>(null) }

    fun analyzeActiveSheet(targetSheets: List<SpreadsheetSheet>, idx: Int, targetMode: SheetImportMode, fileName: String) {
        val active = targetSheets.getOrNull(idx) ?: return
        parseError = null
        if (targetMode == SheetImportMode.CLASS_ROSTER) {
            historyAnalysis = null
            runCatching { GradeSheetImporter.analyzeClassSheet(active, fileName) }
                .onSuccess { res ->
                    classAnalysis = res
                    selectedStudentIndex = res.findBestMatchIndex(profile)
                    examName = res.suggestedExamName
                    examDate = res.suggestedDate
                    if (examTerm.isBlank()) examTerm = profile.term
                    studentQuery = ""
                }
                .onFailure { err ->
                    classAnalysis = null
                    parseError = err.message ?: "成绩单解析失败"
                }
        } else {
            classAnalysis = null
            runCatching { GradeSheetImporter.analyzePersonalHistorySheet(active, profile.term) }
                .onSuccess { res -> historyAnalysis = res }
                .onFailure { err ->
                    historyAnalysis = null
                    parseError = err.message ?: "历次成绩表解析失败"
                }
        }
    }

    fun ingestSheets(loaded: List<SpreadsheetSheet>, label: String) {
        sheets = loaded
        selectedSheetIndex = 0
        sourceLabel = label
        val detected = loaded.firstOrNull()?.let { GradeSheetImporter.detectMode(it.rows) } ?: mode
        mode = detected
        analyzeActiveSheet(loaded, 0, detected, label)
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }.orEmpty()
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("无法读取该文件")
            val parsed = GradeSheetImporter.readFileBytes(bytes, fileName)
            ingestSheets(parsed, fileName.ifBlank { "成绩单文件" })
        }.onFailure { err ->
            sheets = emptyList()
            classAnalysis = null
            historyAnalysis = null
            parseError = err.message ?: "文件读取失败"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.statusBarsPadding().displayCutoutPadding().padding(top = 16.dp),
        sheetMaxWidth = 640.dp,
        containerColor = if (dark) Color(0xFF1C1D22) else Color(0xFFF5F5F7),
        shape = DesignShape.Panel,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("导入成绩单", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "支持 Excel (.xlsx)、CSV / TSV 及直接粘贴群表格，自动计算班均、年均与排名",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 模式切换：全班成绩单 vs 个人历次表
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DesignShape.Pill)
                        .background(if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SheetImportMode.entries.forEach { m ->
                        val active = mode == m
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(DesignShape.Pill)
                                .background(if (active) NumberAccent else Color.Transparent)
                                .clickable {
                                    mode = m
                                    if (sheets.isNotEmpty()) analyzeActiveSheet(sheets, selectedSheetIndex, m, sourceLabel)
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = m.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 导入方式：选择文件 vs 粘贴文本
            item {
                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("选择文件 (.xlsx / .csv)", "粘贴表格文本").forEachIndexed { idx, label ->
                            val active = inputTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(DesignShape.Control)
                                    .background(if (active) NumberAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.8.dp, if (active) NumberAccent.copy(alpha = 0.45f) else Color.Transparent, DesignShape.Control)
                                    .clickable { inputTab = idx }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (inputTab == 0) {
                        GlassPrimaryButton(
                            text = if (sourceLabel.isBlank()) "从手机选择 Excel / CSV 文件" else "已选：$sourceLabel（点此更换）",
                            onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "text/csv",
                                        "text/comma-separated-values",
                                        "text/tab-separated-values",
                                        "text/plain",
                                        "*/*",
                                    ),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "兼容微信/QQ/WPS 导出的 .xlsx、UTF-8 或 GBK 中文 .csv/.tsv；所有解析均在本机离线完成，不会上传任何同学隐私。",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        OutlinedTextField(
                            value = pastedText,
                            onValueChange = { pastedText = it; parseError = null },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 200.dp),
                            label = { Text("粘贴表格内容（第一行为表头，如：姓名 语文 数学 英语…）") },
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassSecondaryButton(
                                text = "粘贴剪贴板",
                                onClick = {
                                    val txt = clipboard.getText()?.text.orEmpty()
                                    if (txt.isNotBlank()) pastedText = txt
                                },
                                modifier = Modifier.weight(1f),
                            )
                            GlassPrimaryButton(
                                text = "解析表格",
                                onClick = {
                                    runCatching {
                                        val sheet = GradeSheetImporter.readPastedText(pastedText)
                                        ingestSheets(listOf(sheet), "粘贴成绩单")
                                    }.onFailure { err ->
                                        parseError = err.message ?: "粘贴文本解析失败"
                                    }
                                },
                                modifier = Modifier.weight(1.2f),
                                enabled = pastedText.isNotBlank(),
                            )
                        }
                    }

                    // 多工作表选择器
                    if (sheets.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("选择工作表（Sheet）", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                sheets.forEachIndexed { idx, s ->
                                    val active = idx == selectedSheetIndex
                                    Box(
                                        modifier = Modifier
                                            .clip(DesignShape.Pill)
                                            .background(if (active) NumberAccent else MaterialTheme.colorScheme.surfaceVariant)
                                            .clickable {
                                                selectedSheetIndex = idx
                                                analyzeActiveSheet(sheets, idx, mode, sourceLabel)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                    ) {
                                        Text(
                                            s.name,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (parseError != null) {
                item { ErrorCard(parseError!!) }
            }

            // 模式 A：全班/年级成绩单预览与认领自己
            val clsRes = classAnalysis
            if (mode == SheetImportMode.CLASS_ROSTER && clsRes != null) {
                item {
                    PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("识别结果", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = buildString {
                                    append("共 ${clsRes.students.size} 人 · ${clsRes.subjectColumns.size} 科")
                                    if (clsRes.isMultiClass) append(" · ${clsRes.classNames.size} 个班")
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NumberAccent,
                            )
                        }
                        if (clsRes.warnings.isNotEmpty()) {
                            clsRes.warnings.forEach { w ->
                                Text("• $w", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        OutlinedTextField(
                            value = examName,
                            onValueChange = { examName = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("考试名称") },
                            singleLine = true,
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = examDate,
                                onValueChange = { examDate = it },
                                modifier = Modifier.weight(1f),
                                label = { Text("日期 YYYY-MM-DD") },
                                singleLine = true,
                                shape = DesignShape.Control,
                                colors = glassTextFieldColors(),
                            )
                            OutlinedTextField(
                                value = examTerm,
                                onValueChange = { examTerm = it },
                                modifier = Modifier.weight(1.2f),
                                label = { Text("学期（可留空自动推算）") },
                                singleLine = true,
                                shape = DesignShape.Control,
                                colors = glassTextFieldColors(),
                            )
                        }
                    }
                }

                // 选择「我」的记录
                item {
                    val filtered = remember(clsRes, studentQuery) {
                        val q = studentQuery.trim()
                        clsRes.students.mapIndexed { idx, s -> idx to s }.filter { (_, s) ->
                            q.isEmpty() || s.name.contains(q, ignoreCase = true) ||
                                s.studentNo.contains(q, ignoreCase = true) ||
                                s.className.contains(q, ignoreCase = true)
                        }
                    }
                    PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                        Text("选择你的姓名（提取个人成绩并自动关联同场班均与排名）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = studentQuery,
                            onValueChange = { studentQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("搜索姓名 / 学号 / 班级") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            filtered.take(12).forEach { (origIdx, stu) ->
                                val picked = origIdx == selectedStudentIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(DesignShape.Control)
                                        .background(
                                            if (picked) NumberAccent.copy(alpha = 0.14f)
                                            else if (dark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f),
                                        )
                                        .border(
                                            width = if (picked) 1.dp else 0.dp,
                                            color = if (picked) NumberAccent.copy(alpha = 0.55f) else Color.Transparent,
                                            shape = DesignShape.Control,
                                        )
                                        .clickable { selectedStudentIndex = origIdx }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(stu.name, fontSize = 14.sp, fontWeight = if (picked) FontWeight.Bold else FontWeight.SemiBold)
                                            if (stu.className.isNotBlank()) {
                                                Text(stu.className, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (stu.studentNo.isNotBlank()) {
                                                Text(stu.studentNo, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        val rankSummary = buildList {
                                            (stu.computedClassRank ?: stu.sheetTotalClassRank)?.let { add("班排第 $it") }
                                            (stu.computedGradeRank ?: stu.sheetTotalGradeRank)?.let { add("年排第 $it") }
                                        }.joinToString(" · ")
                                        if (rankSummary.isNotBlank()) {
                                            Text(rankSummary, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        text = stu.effectiveTotal()?.scoreInputText()?.let { "${it}分" } ?: "--",
                                        style = TabularStyle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (picked) NumberAccent else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            if (filtered.size > 12) {
                                Text(
                                    text = "仅展示前 12 位，共匹配 ${filtered.size} 人，可输入姓名快速定位",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // 个人导入预览卡
                if (selectedStudentIndex in clsRes.students.indices) {
                    item {
                        val previewExam = remember(clsRes, selectedStudentIndex, examName, examDate, examTerm) {
                            clsRes.buildPersonalExam(selectedStudentIndex, examName, examDate, examTerm)
                        }
                        val pickedStudent = clsRes.students[selectedStudentIndex]
                        PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                            Text("导入预览 · ${pickedStudent.name}", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("个人总分", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        previewExam.totalScore?.scoreInputText() ?: "--",
                                        style = TabularStyle,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = NumberAccent,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("同场班均", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        previewExam.totalClassAvg?.scoreInputText() ?: "--",
                                        style = TabularStyle,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(if (clsRes.isMultiClass) "班排 / 年排" else "自动班排", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    val rkText = buildList {
                                        previewExam.totalClassRank?.let { add("#$it") }
                                        previewExam.totalGradeRank?.let { add("年#$it") }
                                    }.joinToString(" / ").ifBlank { "--" }
                                    Text(rkText, style = TabularStyle, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            previewExam.subjects.forEach { sub ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(sub.name, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(56.dp))
                                    Text(
                                        "${sub.score?.scoreInputText() ?: "--"} / ${sub.full.scoreInputText()}",
                                        style = TabularStyle,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "班均 ${sub.classAvg?.scoreInputText() ?: "--"}",
                                        style = TabularStyle,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(72.dp),
                                    )
                                    Text(
                                        sub.classRank?.let { "班#$it" } ?: "",
                                        style = TabularStyle,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = NumberAccent,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { syncProfileChecked = !syncProfileChecked },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("同步我的姓名/班级/学号到个人档案", fontSize = 12.sp)
                                Switch(checked = syncProfileChecked, onCheckedChange = { syncProfileChecked = it })
                            }
                            GlassPrimaryButton(
                                text = "确认导入本场成绩",
                                onClick = {
                                    val profilePatch = if (syncProfileChecked) {
                                        profile.copy(
                                            name = pickedStudent.name.ifBlank { profile.name },
                                            className = pickedStudent.className.ifBlank { profile.className },
                                            studentNo = pickedStudent.studentNo.ifBlank { profile.studentNo },
                                            term = previewExam.term.ifBlank { profile.term },
                                        )
                                    } else null
                                    model.importClassSheetExam(previewExam, profilePatch)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            // 模式 B：个人历次成绩表批量导入
            val histRes = historyAnalysis
            if (mode == SheetImportMode.PERSONAL_HISTORY && histRes != null) {
                item {
                    PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("待导入的历次考试", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("共 ${histRes.exams.size} 场", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NumberAccent)
                        }
                        histRes.exams.forEach { ex ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DesignShape.Control)
                                    .background(if (dark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f))
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(ex.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${ex.date} · ${ex.subjects.size} 科", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(
                                    ex.totalScore?.scoreInputText()?.let { "${it}分" } ?: "--",
                                    style = TabularStyle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NumberAccent,
                                )
                            }
                        }
                        GlassPrimaryButton(
                            text = "批量导入 ${histRes.exams.size} 场考试",
                            onClick = {
                                model.importPersonalHistoryExams(histRes.exams)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}
