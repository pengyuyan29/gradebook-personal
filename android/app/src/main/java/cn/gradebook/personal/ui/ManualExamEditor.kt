package cn.gradebook.personal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.data.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private data class SubjectDraftRow(
    val key: String,
    val name: String,
    val fullText: String,
    val scoreText: String,
    val classAvgText: String,
    val classRankText: String,
    val gradeRankText: String,
    val xjyCourseId: String = "",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualExamEditorSheet(
    initialExam: StoredExam?,
    defaultTerm: String,
    onSave: (StoredExam) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val dark = LocalAppearance.current.dark
    val isEdit = initialExam != null
    val today = remember { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }

    var name by remember(initialExam?.id) { mutableStateOf(initialExam?.name.orEmpty()) }
    var date by remember(initialExam?.id) { mutableStateOf(initialExam?.date?.ifBlank { today } ?: today) }
    var term by remember(initialExam?.id) { mutableStateOf(initialExam?.term?.ifBlank { defaultTerm } ?: defaultTerm) }
    var totalClassAvg by remember(initialExam?.id) { mutableStateOf(initialExam?.totalClassAvg?.scoreInputText().orEmpty()) }
    var totalClassRank by remember(initialExam?.id) { mutableStateOf(initialExam?.totalClassRank?.toString().orEmpty()) }
    var totalGradeRank by remember(initialExam?.id) { mutableStateOf(initialExam?.totalGradeRank?.toString().orEmpty()) }
    var showAdvancedRank by remember(initialExam?.id) { mutableStateOf(false) }
    var showCustomSubjectDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val rows = remember(initialExam?.id) {
        mutableStateListOf<SubjectDraftRow>().apply {
            if (initialExam != null && initialExam.subjects.isNotEmpty()) {
                initialExam.subjects.forEach { s ->
                    add(
                        SubjectDraftRow(
                            key = s.key,
                            name = s.name,
                            fullText = s.full.scoreInputText(),
                            scoreText = s.score?.scoreInputText().orEmpty(),
                            classAvgText = s.classAvg?.scoreInputText().orEmpty(),
                            classRankText = s.classRank?.toString().orEmpty(),
                            gradeRankText = s.gradeRank?.toString().orEmpty(),
                            xjyCourseId = s.xjyCourseId,
                        ),
                    )
                }
            } else {
                STANDARD_SUBJECTS.forEach { p ->
                    add(SubjectDraftRow(p.key, p.name, p.defaultFull.scoreInputText(), "", "", "", ""))
                }
            }
        }
    }

    fun togglePreset(preset: SubjectPreset) {
        val idx = rows.indexOfFirst { it.key == preset.key }
        if (idx >= 0) rows.removeAt(idx)
        else rows.add(SubjectDraftRow(preset.key, preset.name, preset.defaultFull.scoreInputText(), "", "", "", ""))
    }

    fun validateAndSave() {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            errorMsg = "请输入考试名称"
            return
        }
        if (rows.isEmpty()) {
            errorMsg = "请至少选择一个科目"
            return
        }
        val parsedSubs = mutableListOf<StoredSubjectScore>()
        for (row in rows) {
            val full = row.fullText.trim().toDoubleOrNull()
            if (full == null || !full.isFinite() || full <= 0.0) {
                errorMsg = "「${row.name}」的满分需为大于 0 的数字"
                return
            }
            val scoreStr = row.scoreText.trim()
            val score = if (scoreStr.isEmpty()) null else scoreStr.toDoubleOrNull()
            if (scoreStr.isNotEmpty() && (score == null || score < 0.0 || score > full)) {
                errorMsg = "「${row.name}」成绩需在 0–${full.scoreInputText()} 之间"
                return
            }
            val avgStr = row.classAvgText.trim()
            val avg = if (avgStr.isEmpty()) null else avgStr.toDoubleOrNull()
            if (avgStr.isNotEmpty() && (avg == null || avg < 0.0 || avg > full)) {
                errorMsg = "「${row.name}」班均需在 0–${full.scoreInputText()} 之间"
                return
            }
            val cr = row.classRankText.trim().toIntOrNull()?.takeIf { it > 0 }
            val gr = row.gradeRankText.trim().toIntOrNull()?.takeIf { it > 0 }
            parsedSubs.add(
                StoredSubjectScore(
                    key = row.key,
                    name = row.name,
                    full = full,
                    score = score,
                    classAvg = avg,
                    classRank = cr,
                    gradeRank = gr,
                    xjyCourseId = row.xjyCourseId,
                ),
            )
        }
        val totalFull = parsedSubs.sumOf { it.full }
        val complete = parsedSubs.all { it.score != null }
        val computedTotal = if (complete) parsedSubs.sumOf { it.score!! } else null
        val tAvg = totalClassAvg.trim().toDoubleOrNull()?.takeIf { it in 0.0..totalFull }
        val tCr = totalClassRank.trim().toIntOrNull()?.takeIf { it > 0 }
        val tGr = totalGradeRank.trim().toIntOrNull()?.takeIf { it > 0 }

        val result = StoredExam(
            id = initialExam?.id ?: 0,
            name = cleanName,
            shortName = if (cleanName.length <= 8) cleanName else cleanName.take(8),
            date = date.trim(),
            term = term.trim(),
            source = initialExam?.source ?: "manual",
            externalId = initialExam?.externalId.orEmpty(),
            manualOverride = initialExam?.isRemoteSynced == true || initialExam?.manualOverride == true,
            subjects = parsedSubs,
            totalScore = computedTotal,
            totalFull = totalFull,
            totalClassAvg = tAvg,
            totalGradeAvg = initialExam?.totalGradeAvg,
            totalClassRank = tCr,
            totalGradeRank = tGr,
            totalJointRank = initialExam?.totalJointRank,
            academicGrade = initialExam?.academicGrade.orEmpty(),
            paperCachedSubjects = initialExam?.paperCachedSubjects.orEmpty(),
        )
        errorMsg = null
        onSave(result)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.statusBarsPadding().displayCutoutPadding().padding(top = 18.dp),
        sheetMaxWidth = 600.dp,
        containerColor = if (dark) Color(0xFF1C1D22) else Color(0xFFF5F5F7),
        shape = DesignShape.Panel,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (isEdit) "编辑考试与成绩" else "新建离线考试", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (initialExam?.isRemoteSynced == true) "修改${initialExam.sourceLabel()}考试后将标记为手动修订，后续同步优先保留你的补录" else "所有数据保存在本机，随时可改可导出",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (onDelete != null) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Rounded.DeleteOutline, "删除考试", tint = CoralRed)
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("考试名称（如：高二上期中考试）") },
                    singleLine = true,
                    shape = DesignShape.Control,
                    colors = glassTextFieldColors(),
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("日期 YYYY-MM-DD") },
                        singleLine = true,
                        shape = DesignShape.Control,
                        colors = glassTextFieldColors(),
                    )
                    OutlinedTextField(
                        value = term,
                        onValueChange = { term = it },
                        modifier = Modifier.weight(1.2f),
                        label = { Text("学期/学年（可选）") },
                        singleLine = true,
                        shape = DesignShape.Control,
                        colors = glassTextFieldColors(),
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("参考科目（点击增删）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { showCustomSubjectDialog = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("自定义科目", fontSize = 12.sp)
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        STANDARD_SUBJECTS.forEach { preset ->
                            val active = rows.any { it.key == preset.key }
                            Box(
                                modifier = Modifier
                                    .clip(DesignShape.Pill)
                                    .background(if (active) NumberAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.8.dp, if (active) NumberAccent.copy(alpha = 0.5f) else Color.Transparent, DesignShape.Pill)
                                    .clickable { togglePreset(preset) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = preset.name,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("各科成绩与参考线", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("单科班均/名次", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Switch(checked = showAdvancedRank, onCheckedChange = { showAdvancedRank = it })
                    }
                }
            }

            itemsIndexed(rows, key = { _, item -> item.key }) { idx, row ->
                PaperCard(contentPadding = PaddingValues(14.dp), verticalGap = 8.dp) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(row.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(56.dp))
                        OutlinedTextField(
                            value = row.scoreText,
                            onValueChange = { rows[idx] = row.copy(scoreText = it); errorMsg = null },
                            modifier = Modifier.weight(1.2f),
                            label = { Text("得分") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        OutlinedTextField(
                            value = row.fullText,
                            onValueChange = { rows[idx] = row.copy(fullText = it); errorMsg = null },
                            modifier = Modifier.weight(0.9f),
                            label = { Text("满分") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        if (rows.size > 1) {
                            IconButton(onClick = { rows.removeAt(idx) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, "移除科目", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (showAdvancedRank) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = row.classAvgText,
                                onValueChange = { rows[idx] = row.copy(classAvgText = it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("班均") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                shape = DesignShape.Control,
                                colors = glassTextFieldColors(),
                            )
                            OutlinedTextField(
                                value = row.classRankText,
                                onValueChange = { rows[idx] = row.copy(classRankText = it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("单科班排") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = DesignShape.Control,
                                colors = glassTextFieldColors(),
                            )
                            OutlinedTextField(
                                value = row.gradeRankText,
                                onValueChange = { rows[idx] = row.copy(gradeRankText = it) },
                                modifier = Modifier.weight(1f),
                                label = { Text("单科年排") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = DesignShape.Control,
                                colors = glassTextFieldColors(),
                            )
                        }
                    }
                }
            }

            item {
                PaperCard(contentPadding = PaddingValues(14.dp), verticalGap = 10.dp) {
                    Text("总分排名与班均（可选补录）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = totalClassAvg,
                            onValueChange = { totalClassAvg = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("总分班均") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        OutlinedTextField(
                            value = totalClassRank,
                            onValueChange = { totalClassRank = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("总分班排") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                        OutlinedTextField(
                            value = totalGradeRank,
                            onValueChange = { totalGradeRank = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("总分年排") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = DesignShape.Control,
                            colors = glassTextFieldColors(),
                        )
                    }
                }
            }

            if (errorMsg != null) {
                item { ErrorCard(errorMsg!!) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassSecondaryButton("取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                    GlassPrimaryButton("保存考试", onClick = ::validateAndSave, modifier = Modifier.weight(1.4f))
                }
            }
        }
    }

    if (showCustomSubjectDialog) {
        var customName by remember { mutableStateOf("") }
        var customFull by remember { mutableStateOf("100") }
        AlertDialog(
            onDismissRequest = { showCustomSubjectDialog = false },
            containerColor = if (dark) Color(0xFF23252B) else Color.White,
            shape = DesignShape.Card,
            title = { Text("添加自定义科目") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("科目名称（如：信息技术）") },
                        singleLine = true,
                        shape = DesignShape.Control,
                        colors = glassTextFieldColors(),
                    )
                    OutlinedTextField(
                        value = customFull,
                        onValueChange = { customFull = it },
                        label = { Text("满分") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = DesignShape.Control,
                        colors = glassTextFieldColors(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val n = customName.trim()
                        val f = customFull.trim().toDoubleOrNull()?.takeIf { it > 0 } ?: 100.0
                        if (n.isNotEmpty()) {
                            val key = resolveSubjectKey(n)
                            if (rows.none { it.key == key }) {
                                rows.add(SubjectDraftRow(key, n, f.scoreInputText(), "", "", "", ""))
                            }
                            showCustomSubjectDialog = false
                        }
                    },
                ) { Text("添加", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomSubjectDialog = false }) { Text("取消") }
            },
        )
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = if (dark) Color(0xFF23252B) else Color.White,
            shape = DesignShape.Card,
            title = { Text("删除这场考试？") },
            text = { Text("将同时删除「${initialExam?.name}」的成绩记录与本地小题缓存，且不可撤销。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("确认删除", color = CoralRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}
