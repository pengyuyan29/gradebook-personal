package cn.gradebook.personal.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.*
import kotlinx.coroutines.launch

private val readingThemes = mapOf("follow" to "跟随场次") + publicationThemes.filterKeys { it != "rotate" }

@Composable
fun RecapScreen(model: GradeViewModel, onClose: () -> Unit, onManage: () -> Unit, archived: RecapData? = null) {
    val state = model.state
    val user = state.user ?: return
    val account = "${model.server}/${user.id}/${state.classId}/${if (archived == null) "live" else "archive"}"
    val recap = archived ?: state.recapData
    val loading = archived == null && state.recapLoading
    val error = state.recapError.takeIf { archived == null }
    val students = recap?.dataset?.students.orEmpty()
    var previewId by rememberSaveable(account) { mutableStateOf(state.studentId) }
    val student = if (user.isTeacher) students.find { it.id == previewId } ?: students.firstOrNull()
        else students.singleOrNull()
    val livePreview = user.isTeacher && archived == null
    val archive = if (livePreview) student?.id?.let { state.studentArchives[it] } else null
    LaunchedEffect(account, student?.id, recap) {
        if (livePreview && student != null) model.loadStudentAchievements(student.id)
    }

    val library = remember(recap, student?.id, archive) {
        if (recap != null && student != null) recap.library(student.id, archive) else null
    }
    var annual by rememberSaveable(account) { mutableStateOf(false) }
    var choice by rememberSaveable(account) { mutableStateOf("follow") }
    var openedKey by rememberSaveable(account) { mutableStateOf<String?>(null) }
    val books = (if (annual) library?.years else library?.exams).orEmpty()
    // 只留书目标识。每次刷新都从当前授权范围重新取书，撤回后直接退回书架。
    val opened = books.firstOrNull { it.key == openedKey && it.pages.isNotEmpty() }
    LaunchedEffect(opened, recap, error) {
        if (opened == null && (recap != null || error != null)) openedKey = null
    }

    val context = LocalContext.current
    val progress = remember(context) { context.getSharedPreferences("recap_progress", Context.MODE_PRIVATE) }
    fun RecapBook.readerTheme() = if (choice == "follow") theme else choice
    fun RecapBook.progressKey() = "$account/$key/${readerTheme()}"
    fun RecapBook.lastRead() = progress.getInt(progressKey(), -1).takeIf { it in pages.indices }

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding().testTag("recap-screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (opened != null && error == null) {
            val back = { openedKey = null }
            BackHandler(onBack = back)
            key(opened.progressKey()) {
                RecapReader(
                    opened, opened.readerTheme(), student?.name.orEmpty(), opened.lastRead() ?: 0,
                    archived = archived != null,
                    onPage = { progress.edit().putInt(opened.progressKey(), it).apply() },
                    onBack = back, onClose = { openedKey = null; onClose() },
                )
            }
        } else {
            Column(Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClose, Modifier.testTag("recap-close")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (archived == null) "关闭回顾" else "返回发布记录")
                    }
                    Text(if (archived == null) "回顾书架" else "发布留档", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (livePreview) {
                        TextButton(onManage, Modifier.testTag("recap-manage")) { Text("发布管理") }
                    }
                    if (archived == null) {
                        IconButton({ model.refreshRecap() }, Modifier.testTag("recap-refresh"), enabled = !loading) {
                            Icon(Icons.Rounded.Refresh, "刷新回顾")
                        }
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(300.dp), state = gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        RecapTabs(annual) {
                            annual = it
                            scope.launch { gridState.scrollToItem(0) }
                        }
                    }
                    if (archived != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                Modifier.fillMaxWidth().background(NumberAccent.copy(alpha = 0.09f), DesignShape.Control)
                                    .padding(horizontal = 14.dp, vertical = 12.dp).testTag("recap-archive-note"),
                            ) {
                                Text(archived.message, color = NumberAccent, fontWeight = FontWeight.Bold)
                                Text("这里展示发布时保存的成绩与成就。", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (student != null && error == null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (user.isTeacher) {
                                    RecapMenu(
                                        options = remember(students) {
                                            students.associate { it.id to (it.name + if (it.sno.isBlank()) "" else " · ${it.sno}") }
                                        },
                                        selected = student.id, icon = Icons.Rounded.Person, label = "预览学生",
                                        modifier = Modifier.weight(1f).testTag("recap-student"),
                                    ) { previewId = it }
                                } else {
                                    Text(
                                        student.name, Modifier.weight(1f).align(Alignment.CenterVertically),
                                        style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                RecapMenu(
                                    readingThemes, choice, Icons.Rounded.Palette, "阅读主题",
                                    Modifier.weight(1f).testTag("recap-theme"),
                                ) { choice = it }
                            }
                        }
                    }
                    val yearNote = library?.message?.takeIf { annual && it.isNotBlank() }
                    if (books.isNotEmpty() && yearNote != null && error == null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(yearNote, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    when {
                        error != null -> item(span = { GridItemSpan(maxLineSpan) }) {
                            ErrorCard(error) { model.refreshRecap() }
                        }
                        loading && books.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("正在加载回顾…", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        books.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                            val message = yearNote ?: recap?.message?.takeIf { !user.isTeacher && it.isNotBlank() }
                                ?: when {
                                    archived != null -> "留档中没有可供回顾的记录。"
                                    user.isTeacher && student == null -> "当前班级还没有学生。"
                                    user.isTeacher -> "请先在班级中添加考试和成绩。"
                                    else -> "老师开放回顾后，就可以在这里阅读。"
                                }
                            EmptyCard(if (annual) "暂无学年回顾" else "暂无考试回顾", message)
                        }
                        else -> itemsIndexed(books, key = { _, book -> book.key }) { index, book ->
                            RecapCard(
                                book, book.readerTheme(), book.lastRead(), Modifier.testTag("recap-book-$index"),
                            ) {
                                if (book.lastRead() == book.pages.lastIndex) progress.edit().remove(book.progressKey()).apply()
                                openedKey = book.key
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapTabs(annual: Boolean, onSelect: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectableGroup()
            .background(MaterialTheme.colorScheme.surfaceVariant, DesignShape.Control).padding(4.dp)
    ) {
        listOf("考试回顾", "学年回顾").forEachIndexed { index, title ->
            val isYear = index == 1
            val selected = annual == isYear
            val fill = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
            Box(
                Modifier.weight(1f).clip(DesignShape.Control).background(fill)
                    .selectable(selected, role = Role.Tab) { onSelect(isYear) }
                    .heightIn(min = 46.dp).testTag(if (isYear) "recap-years" else "recap-exams"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title, color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun <T> RecapMenu(
    options: Map<T, String>, selected: T, icon: ImageVector, label: String,
    modifier: Modifier, onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.clip(DesignShape.Control).clickable(role = Role.Button) { expanded = true }) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(DesignShape.Control)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, Modifier.size(18.dp), tint = NumberAccent)
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(options[selected].orEmpty(), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(16.dp))
        }
        DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 360.dp)) {
            options.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name, fontWeight = if (id == selected) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { expanded = false; onSelect(id) },
                )
            }
        }
    }
}

@Composable
private fun RecapCard(book: RecapBook, theme: String, last: Int?, modifier: Modifier, onOpen: () -> Unit) {
    val colors = recapColors(theme)
    Row(
        modifier.fillMaxWidth().clip(DesignShape.Card).background(MaterialTheme.colorScheme.surface)
            .clickable(enabled = book.pages.isNotEmpty(), role = Role.Button, onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RecapArt(theme, Modifier.size(84.dp, 116.dp).clip(RoundedCornerShape(4.dp, 12.dp, 12.dp, 4.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "${readingThemes[theme]}  ·  ${book.pages.size} 页", color = colors.accent,
                fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelSmall,
            )
            Text(book.title, style = MaterialTheme.typography.titleMedium)
            if (book.subtitle.isNotBlank()) {
                Text(book.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            book.expiresAt?.let {
                Text("开放至 ${publicationTime(it)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Row(
                Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val label = when (last) {
                    null -> "开始阅读"
                    book.pages.lastIndex -> "已读完 · 再读一次"
                    else -> "继续阅读  ${last + 1} / ${book.pages.size}"
                }
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun RecapReader(
    book: RecapBook, theme: String, name: String, initial: Int, archived: Boolean,
    onPage: (Int) -> Unit, onBack: () -> Unit, onClose: () -> Unit,
) {
    val colors = recapColors(theme)
    val pager = rememberPagerState(initialPage = initial) { book.pages.size }
    val index = pager.currentPage.coerceIn(book.pages.indices)
    val reduceMotion = LocalAppearance.current.reduceMotion
    val scope = rememberCoroutineScope()
    fun turn(page: Int) {
        scope.launch {
            if (reduceMotion) pager.scrollToPage(page) else pager.animateScrollToPage(page)
        }
    }
    val save by rememberUpdatedState(onPage)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { save(it) } }

    Column(Modifier.widthIn(max = 760.dp).fillMaxSize().testTag("recap-reader")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.testTag("recap-back")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "回到书架")
            }
            Column(Modifier.weight(1f)) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = if (archived) "发布留档"
                    else book.expiresAt?.let { "开放至 ${publicationTime(it)}" } ?: "教师预览"
                Text(
                    "$name  ·  $subtitle", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClose, Modifier.testTag("recap-close")) {
                Icon(Icons.Rounded.Close, if (archived) "返回发布记录" else "关闭回顾")
            }
        }
        HorizontalPager(
            state = pager, modifier = Modifier.weight(1f).fillMaxWidth().testTag("recap-pages"),
        ) { page ->
            RecapSheet(book.pages[page], theme, colors)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            book.pages.indices.forEach {
                val tint = if (it <= index) colors.accent else colors.accent.copy(alpha = 0.16f)
                Spacer(Modifier.weight(1f).height(4.dp).background(tint, DesignShape.Pill))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = { turn(index - 1) }, enabled = index > 0, modifier = Modifier.testTag("recap-previous")) {
                Text("上一页")
            }
            Box {
                var expanded by remember { mutableStateOf(false) }
                TextButton(onClick = { expanded = true }, modifier = Modifier.testTag("recap-chapters")) {
                    Text(
                        "${index + 1} / ${book.pages.size}", Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = TabularStyle, fontSize = 14.sp,
                    )
                    Icon(Icons.Rounded.ExpandMore, "选择章节", Modifier.size(18.dp))
                }
                DropdownMenu(expanded, { expanded = false }, Modifier.heightIn(max = 360.dp)) {
                    book.pages.forEachIndexed { i, page ->
                        DropdownMenuItem(
                            text = { Text("${i + 1}    ${page.label}", fontWeight = if (i == index) FontWeight.Bold else FontWeight.Normal) },
                            onClick = { expanded = false; turn(i) },
                        )
                    }
                }
            }
            val ended = index == book.pages.lastIndex
            Button(
                onClick = { if (ended) onBack() else turn(index + 1) },
                modifier = Modifier.testTag("recap-next"),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = MaterialTheme.colorScheme.onPrimary),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            ) { Text(if (ended) "回到书架" else "下一页") }
        }
    }
}

@Composable
private fun RecapSheet(page: RecapPage, theme: String, colors: RecapColors) {
    val illustrated = page.kind == "cover" || page.kind == "end"
    Column(
        Modifier.fillMaxSize().padding(horizontal = 12.dp).clip(DesignShape.Card).background(colors.paper)
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(Modifier.size(22.dp, 3.dp).background(colors.accent))
            Text(
                "${readingThemes[theme]}  /  ${page.label}", color = colors.accent,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
            )
        }
        if (illustrated) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                RecapArt(theme, Modifier.fillMaxWidth().height(minOf(maxWidth / 1.85f, 218.dp)).clip(DesignShape.Control))
            }
        }
        Text(
            page.headline, color = MaterialTheme.colorScheme.onSurface,
            style = if (illustrated) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
        )
        if (page.value.isNotBlank()) {
            val large = !illustrated && page.value.length <= 9 && page.value.any { it.isDigit() }
            Text(
                page.value, color = colors.accent, fontWeight = FontWeight.Bold, style = TabularStyle,
                fontSize = if (large) 38.sp else 20.sp, lineHeight = if (large) 46.sp else 28.sp,
            )
        }
        if (page.description.isNotBlank()) {
            Text(page.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        if (page.rows.isNotEmpty() || page.achievements.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, DesignShape.Control)
                    .padding(horizontal = 15.dp, vertical = 6.dp),
            ) {
                page.rows.forEachIndexed { i, (title, value) ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            value, Modifier.weight(1.55f), style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End,
                        )
                    }
                    if (value.endsWith('%')) {
                        value.substringAfterLast('·').dropLast(1).trim().toDoubleOrNull()?.let { rate ->
                            ProgressBar(rate, colors.accent, Modifier.padding(bottom = 10.dp))
                        }
                    }
                }
                page.achievements.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AchievementGlyphIcon(item.id, colors.accent, 24.dp)
                        Text(item.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text(item.rarityLabel, color = colors.accent, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

private data class RecapColors(val paper: Color, val accent: Color)

@Composable
private fun recapColors(theme: String): RecapColors {
    val dark = LocalAppearance.current.dark
    return when (theme) {
        "cosmos" -> if (dark) RecapColors(Color(0xFF202039), Color(0xFFBBB7FF))
            else RecapColors(Color(0xFFF0EFFF), Color(0xFF5246A0))
        "journal" -> if (dark) RecapColors(Color(0xFF1C302B), Color(0xFF87D8BC))
            else RecapColors(Color(0xFFE9F5EB), Color(0xFF21604C))
        else -> if (dark) RecapColors(Color(0xFF352823), Color(0xFFFFAE88))
            else RecapColors(Color(0xFFFFF3E3), Color(0xFF9A4125))
    }
}

/** 同一幅插图用于书脊旁的小封面和阅读器的横幅，按短边绘制主体。 */
@Composable
private fun RecapArt(theme: String, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val unit = size.minDimension
        if (unit <= 0f) return@Canvas
        val c = Offset(w * 0.53f, h * 0.48f)
        when (theme) {
            "cosmos" -> {
                drawRect(Brush.linearGradient(listOf(Color(0xFF191B48), Color(0xFF595392))))
                repeat(26) { i ->
                    val at = Offset(((i * 53 + 7) % 101) * w / 101, ((i * 31 + 8) % 95) * h / 95)
                    drawCircle(Color(0xAAFFFFFF), unit * (if (i % 5 == 0) 0.01f else 0.004f), at)
                }
                val radius = unit * 0.245f
                drawCircle(
                    Brush.radialGradient(listOf(Color(0xFFFFDDBD), Color(0xFFEC95A5), Color(0xFF9962A9)),
                        c - Offset(radius * 0.55f, radius * 0.62f), radius * 1.6f),
                    radius, c,
                )
                rotate(-24f, c) {
                    val start = c - Offset(unit * 0.45f, unit * 0.095f)
                    val bounds = Size(unit * 0.9f, unit * 0.19f)
                    drawArc(Color(0xFFFFE2AC), -58f, 296f, false, start, bounds, style = Stroke(unit * 0.018f))
                }
                drawCircle(Color(0xFFFFDA88), unit * 0.035f, c + Offset(unit * 0.25f, unit * 0.27f))
            }
            "journal" -> {
                drawRect(Color(0xFFD0E7D4))
                val step = unit / 9f
                repeat((size.maxDimension / step).toInt() + 1) { i ->
                    val p = i * step
                    drawLine(Color(0x90FFFFFF), Offset(p, 0f), Offset(p, h), unit * 0.006f)
                    drawLine(Color(0x90FFFFFF), Offset(0f, p), Offset(w, p), unit * 0.006f)
                }
                rotate(-8f, c) {
                    drawRect(Color(0xFFFFF8E4), c - Offset(unit * 0.31f, unit * 0.35f), Size(unit * 0.62f, unit * 0.76f))
                    drawRect(Color(0xDEFFCB77), c - Offset(unit * 0.135f, unit * 0.39f), Size(unit * 0.27f, unit * 0.09f))
                }
                rotate(30f, c) {
                    drawLine(Color(0xFF206052), c + Offset(0f, unit * 0.31f), c - Offset(0f, unit * 0.2f), unit * 0.014f)
                    repeat(5) { i ->
                        val stem = c + Offset(0f, (0.23f - i * 0.086f) * unit)
                        val side = if (i % 2 == 0) 1f else -1f
                        rotate(48f * side, stem) {
                            drawOval(
                                if (side < 0) Color(0xFF25705A) else Color(0xFF64A478),
                                stem - Offset(unit * 0.051f, unit * 0.207f), Size(unit * 0.102f, unit * 0.218f),
                            )
                        }
                    }
                    drawCircle(Color(0xFFE48153), unit * 0.074f, c - Offset(0f, unit * 0.205f))
                }
            }
            else -> {
                drawRect(Brush.verticalGradient(listOf(Color(0xFFFFEAC8), Color(0xFFFFB675))))
                drawCircle(Color(0xFFDD6437), unit * 0.18f, Offset(w * 0.63f, h * 0.36f))
                fun ridge(color: Color, top: Float, peak: Float, end: Float) {
                    drawPath(Path().apply {
                        moveTo(0f, h * top)
                        cubicTo(w * 0.30f, h * peak, w * 0.72f, h * end, w, h * end)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }, color)
                }
                ridge(Color(0xFFCA7851), 0.52f, 0.29f, 0.8f)
                ridge(Color(0xFF92412C), 0.7f, 0.85f, 0.46f)
                ridge(Color(0xFF43333A), 0.72f, 0.59f, 0.94f)
            }
        }
        if (h > w) {
            drawRect(Color.Black.copy(alpha = 0.14f), size = Size(5.dp.toPx(), h))
            drawLine(Color.White.copy(alpha = 0.42f), Offset(6.dp.toPx(), 0f), Offset(6.dp.toPx(), h), 0.8.dp.toPx())
        }
    }
}
