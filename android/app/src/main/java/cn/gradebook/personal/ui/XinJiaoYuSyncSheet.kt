package cn.gradebook.personal.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.gradebook.personal.GradeViewModel
import cn.gradebook.personal.data.QrCodeGenerator
import cn.gradebook.personal.data.SyncPlatform
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class XinJiaoYuLoginTab(val label: String) {
    PASSWORD("账号密码"),
    SMS("短信验证码"),
    QR("扫码登录"),
}

private enum class GenericLoginTab(val label: String) {
    PASSWORD("账号密码"),
    WEB("官方网页登录"),
    COOKIE("粘贴凭证"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XinJiaoYuSyncSheet(
    model: GradeViewModel,
    initialPlatform: SyncPlatform = SyncPlatform.XINJIAOYU,
    onDismiss: () -> Unit,
) {
    val state = model.state
    val dark = LocalAppearance.current.dark
    var selectedPlatform by rememberSaveable(initialPlatform) { mutableStateOf(initialPlatform) }

    // 新教育表单状态
    var xjyTab by rememberSaveable { mutableStateOf(XinJiaoYuLoginTab.PASSWORD) }
    var xjyAccount by rememberSaveable { mutableStateOf("") }
    var xjyPassword by rememberSaveable { mutableStateOf("") }
    var showXjyPwd by rememberSaveable { mutableStateOf(false) }
    var xjyPhone by rememberSaveable { mutableStateOf("") }
    var xjySmsCode by rememberSaveable { mutableStateOf("") }
    var smsCountdown by rememberSaveable { mutableIntStateOf(0) }

    // 好分数表单状态
    var hfsTab by rememberSaveable { mutableStateOf(GenericLoginTab.PASSWORD) }
    var hfsAccount by rememberSaveable { mutableStateOf("") }
    var hfsPassword by rememberSaveable { mutableStateOf("") }
    var showHfsPwd by rememberSaveable { mutableStateOf(false) }
    var hfsRoleType by rememberSaveable { mutableIntStateOf(1) } // 1=学生 2=家长
    var hfsCookie by rememberSaveable { mutableStateOf("") }

    // 智学网表单状态
    var zxwCookie by rememberSaveable { mutableStateOf("") }

    // 七天网络表单状态
    var s7Tab by rememberSaveable { mutableStateOf(GenericLoginTab.PASSWORD) }
    var s7Account by rememberSaveable { mutableStateOf("") }
    var s7Password by rememberSaveable { mutableStateOf("") }
    var showS7Pwd by rememberSaveable { mutableStateOf(false) }
    var s7Ticket by rememberSaveable { mutableStateOf("") }

    var webLoginPlatform by remember { mutableStateOf<SyncPlatform?>(null) }
    var confirmUnbindPlatform by remember { mutableStateOf<SyncPlatform?>(null) }

    LaunchedEffect(smsCountdown) {
        if (smsCountdown > 0) {
            delay(1000L)
            smsCountdown -= 1
        }
    }

    LaunchedEffect(selectedPlatform, xjyTab, state.xjySession?.isLoggedIn) {
        if (selectedPlatform == SyncPlatform.XINJIAOYU && state.xjySession?.isLoggedIn != true && xjyTab == XinJiaoYuLoginTab.QR) {
            if (state.xjyQrCode == null && !state.xjyQrLoading) {
                model.startXinJiaoYuQrLogin(autoSync = true)
            }
        } else {
            model.cancelXinJiaoYuQrLogin()
        }
    }

    val isCurrentConnected = state.isPlatformConnected(selectedPlatform)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.statusBarsPadding().displayCutoutPadding().padding(top = 18.dp),
        sheetMaxWidth = 580.dp,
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(
                        if (isCurrentConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudSync,
                        if (isCurrentConnected) Green else NumberAccent,
                        44,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("多平台成绩同步中心", style = MaterialTheme.typography.titleLarge)
                        Text("支持新教育、好分数、智学网、七天网络，凭证加密保存在本机", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 顶部四平台切换胶囊条
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SyncPlatform.entries.forEach { platform ->
                        val active = platform == selectedPlatform
                        val connected = state.isPlatformConnected(platform)
                        Row(
                            modifier = Modifier
                                .clip(DesignShape.Pill)
                                .background(if (active) NumberAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
                                .border(0.9.dp, if (active) NumberAccent.copy(alpha = 0.55f) else Color.Transparent, DesignShape.Pill)
                                .clickable {
                                    selectedPlatform = platform
                                    model.clearSyncError()
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (connected) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Green))
                            }
                            Text(
                                text = platform.displayName,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 实时同步进度条
            if (state.xjySyncing && state.xjySyncProgress != null) {
                item {
                    val prog = state.xjySyncProgress
                    PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(prog.stage, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            if (prog.total > 0) {
                                Text("${prog.current}/${prog.total}", style = TabularStyle, fontSize = 12.sp, color = NumberAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (prog.total > 0) {
                            LinearProgressIndicator(
                                progress = { (prog.current.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(DesignShape.Pill),
                                color = NumberAccent,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(DesignShape.Pill),
                                color = NumberAccent,
                            )
                        }
                    }
                }
            }

            if (state.xjySyncError != null) {
                item { ErrorCard(state.xjySyncError) }
            }

            if (isCurrentConnected) {
                // ===== 已绑定状态卡片 =====
                item {
                    val boundTitle: String
                    val boundSub: String
                    val roleBadge: String
                    when (selectedPlatform) {
                        SyncPlatform.XINJIAOYU -> {
                            val s = state.xjySession!!
                            boundTitle = s.studentName.ifBlank { s.username }
                            boundSub = listOf(s.schoolName, s.className).filter(String::isNotBlank).joinToString(" · ").ifBlank { s.username }
                            roleBadge = if (s.roleTypeId == "33") "家长绑定" else "新教育学生"
                        }
                        SyncPlatform.HAOFENSHU -> {
                            val s = state.hfsSession!!
                            boundTitle = s.studentName.ifBlank { s.accountName.ifBlank { "好分数账号" } }
                            boundSub = listOf(s.schoolName, s.className).filter(String::isNotBlank).joinToString(" · ").ifBlank { "hfs-be.yunxiao.com" }
                            roleBadge = if (s.roleType == 2) "好分数家长" else "好分数学生"
                        }
                        SyncPlatform.ZHIXUE -> {
                            val s = state.zxwSession!!
                            boundTitle = s.studentName.ifBlank { "智学网账号" }
                            boundSub = listOf(s.schoolName, s.className).filter(String::isNotBlank).joinToString(" · ").ifBlank { "www.zhixue.com" }
                            roleBadge = "智学网学生"
                        }
                        SyncPlatform.SEVEN_NET -> {
                            val s = state.sevenNetSession!!
                            boundTitle = s.studentName.ifBlank { s.username.ifBlank { "七天网络账号" } }
                            boundSub = "student-m.7net.cc"
                            roleBadge = "七天网络"
                        }
                    }
                    val lastMs = state.platformLastSyncAt[selectedPlatform] ?: 0L
                    val syncTimeText = remember(lastMs) {
                        if (lastMs <= 0L) "尚未同步"
                        else Instant.ofEpochMilli(lastMs)
                            .atZone(ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                    }
                    HeroGlassCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            IconTile(Icons.Rounded.Person, NumberAccent, 40)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(boundTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(boundSub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Pill(roleBadge)
                        }
                        GlassDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("上次同步", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(syncTimeText, style = TabularStyle, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                item {
                    PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 8.dp) {
                        Text("同步偏好", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (selectedPlatform == SyncPlatform.XINJIAOYU) {
                            SyncToggleRow(
                                title = "优先拉取赋分成绩",
                                subtitle = "新高考联考支持赋分时按赋分口径拉取，否则使用原始分",
                                checked = state.preferAssignedScore,
                                onChange = { model.updateSyncPreferences(preferAssignedScore = it) },
                            )
                            GlassDivider()
                        }
                        SyncToggleRow(
                            title = "同步最近 3 场小题与答题卡",
                            subtitle = "其余历史场次在点击科目时按需拉取并本地缓存",
                            checked = state.autoFetchPapers,
                            onChange = { model.updateSyncPreferences(autoFetchPapers = it) },
                        )
                        GlassDivider()
                        SyncToggleRow(
                            title = "保留手动补录的排名与班均",
                            subtitle = "若学校或非会员隐藏排名且你已手动补录，重新同步时不会覆盖",
                            checked = state.preserveManualOverrides,
                            onChange = { model.updateSyncPreferences(preserveManualOverrides = it) },
                        )
                    }
                }

                item {
                    GlassPrimaryButton(
                        text = if (state.xjySyncing) "正在同步…" else "立即同步${selectedPlatform.displayName}全部考试",
                        onClick = { model.syncPlatform(selectedPlatform) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.xjySyncing,
                        loading = state.xjySyncing,
                    )
                }

                item {
                    GlassSecondaryButton(
                        text = "解绑${selectedPlatform.displayName}账号（保留本地数据）",
                        onClick = { confirmUnbindPlatform = selectedPlatform },
                        modifier = Modifier.fillMaxWidth(),
                        tint = CoralRed,
                    )
                }
            } else {
                // ===== 未登录：按平台展示定制登录方式 =====
                when (selectedPlatform) {
                    SyncPlatform.XINJIAOYU -> {
                        item {
                            SegmentedPillBar(
                                options = XinJiaoYuLoginTab.entries.map { it.label },
                                selectedIndex = XinJiaoYuLoginTab.entries.indexOf(xjyTab),
                                onSelect = { xjyTab = XinJiaoYuLoginTab.entries[it]; model.clearSyncError() },
                            )
                        }
                        when (xjyTab) {
                            XinJiaoYuLoginTab.PASSWORD -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                    OutlinedTextField(
                                        value = xjyAccount, onValueChange = { xjyAccount = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("新教育账号 / 手机号") },
                                        singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    OutlinedTextField(
                                        value = xjyPassword, onValueChange = { xjyPassword = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("登录密码") }, singleLine = true,
                                        visualTransformation = if (showXjyPwd) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showXjyPwd = !showXjyPwd }) {
                                                Icon(if (showXjyPwd) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "切换密码可见性")
                                            }
                                        },
                                        shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    GlassPrimaryButton(
                                        text = if (state.xjySyncing) "正在登录并同步…" else "登录新教育并同步",
                                        onClick = { model.loginXinJiaoYuByPassword(xjyAccount, xjyPassword, autoSync = true) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = xjyAccount.isNotBlank() && xjyPassword.isNotBlank() && !state.xjySyncing,
                                        loading = state.xjySyncing,
                                    )
                                }
                            }
                            XinJiaoYuLoginTab.SMS -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                    OutlinedTextField(
                                        value = xjyPhone, onValueChange = { xjyPhone = it.filter(Char::isDigit).take(11); model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("绑定手机号") }, singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = xjySmsCode, onValueChange = { xjySmsCode = it.filter(Char::isDigit).take(6); model.clearSyncError() },
                                            modifier = Modifier.weight(1f), label = { Text("6 位短信验证码") }, singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                        )
                                        FilledTonalButton(
                                            onClick = { model.sendXinJiaoYuSms(xjyPhone) { smsCountdown = 60 } },
                                            enabled = xjyPhone.length == 11 && smsCountdown == 0 && !state.xjySmsSending && !state.xjySyncing,
                                            modifier = Modifier.height(54.dp), shape = DesignShape.Control,
                                        ) {
                                            Text(
                                                text = when {
                                                    state.xjySmsSending -> "发送中…"
                                                    smsCountdown > 0 -> "${smsCountdown}s"
                                                    else -> "获取验证码"
                                                },
                                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                    GlassPrimaryButton(
                                        text = if (state.xjySyncing) "正在验证并同步…" else "验证码登录并同步",
                                        onClick = { model.loginXinJiaoYuBySms(xjyPhone, xjySmsCode, autoSync = true) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = xjyPhone.length == 11 && xjySmsCode.length >= 4 && !state.xjySyncing,
                                        loading = state.xjySyncing,
                                    )
                                }
                            }
                            XinJiaoYuLoginTab.QR -> item {
                                PaperCard(contentPadding = PaddingValues(20.dp), verticalGap = 12.dp) {
                                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        val qr = state.xjyQrCode
                                        val qrBitmap = remember(qr?.content) {
                                            qr?.content?.let { runCatching { QrCodeGenerator.toBitmap(it, 520) }.getOrNull() }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(210.dp)
                                                .clip(DesignShape.Control)
                                                .background(Color.White)
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, DesignShape.Control)
                                                .clickable { model.startXinJiaoYuQrLogin(autoSync = true) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            when {
                                                state.xjyQrLoading -> CircularProgressIndicator(Modifier.size(32.dp), color = NumberAccent)
                                                qrBitmap != null -> Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = "新教育扫码登录二维码", modifier = Modifier.fillMaxSize().padding(10.dp))
                                                else -> Text("点击重新获取二维码", fontSize = 12.sp, color = Color.DarkGray)
                                            }
                                        }
                                        val statusText = when (state.xjyQrState) {
                                            1 -> "已扫码，请在手机端点击确认登录…"
                                            2 -> "扫码确认成功，正在同步成绩…"
                                            3, 4, 5 -> "二维码已失效，点击上方图片刷新"
                                            else -> "请使用新教育学生端 App 或微信扫描二维码"
                                        }
                                        Text(statusText, fontSize = 12.sp, color = if (state.xjyQrState == 1) Green else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                        TextButton(onClick = { model.startXinJiaoYuQrLogin(autoSync = true) }) {
                                            Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("刷新二维码", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SyncPlatform.HAOFENSHU -> {
                        item {
                            SegmentedPillBar(
                                options = GenericLoginTab.entries.map { it.label },
                                selectedIndex = GenericLoginTab.entries.indexOf(hfsTab),
                                onSelect = { hfsTab = GenericLoginTab.entries[it]; model.clearSyncError() },
                            )
                        }
                        when (hfsTab) {
                            GenericLoginTab.PASSWORD -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(1 to "学生账号", 2 to "家长账号").forEach { (role, label) ->
                                            val sel = hfsRoleType == role
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(DesignShape.Pill)
                                                    .background(if (sel) NumberAccent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant)
                                                    .clickable { hfsRoleType = role }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = hfsAccount, onValueChange = { hfsAccount = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("好分数账号 / 手机号") },
                                        singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    OutlinedTextField(
                                        value = hfsPassword, onValueChange = { hfsPassword = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("登录密码") }, singleLine = true,
                                        visualTransformation = if (showHfsPwd) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showHfsPwd = !showHfsPwd }) {
                                                Icon(if (showHfsPwd) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "切换密码可见性")
                                            }
                                        },
                                        shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    GlassPrimaryButton(
                                        text = if (state.xjySyncing) "正在登录好分数…" else "登录好分数并同步",
                                        onClick = { model.loginHaofenshuByPassword(hfsAccount, hfsPassword, hfsRoleType) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = hfsAccount.isNotBlank() && hfsPassword.isNotBlank() && !state.xjySyncing,
                                        loading = state.xjySyncing,
                                    )
                                }
                            }
                            GenericLoginTab.WEB -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                                    Text("在好分数官方登录页完成登录（支持短信或安全验证），系统自动读取 hfs-session-id 会话并同步。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                                    GlassPrimaryButton(
                                        text = "打开好分数官方登录页",
                                        onClick = { webLoginPlatform = SyncPlatform.HAOFENSHU },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !state.xjySyncing,
                                    )
                                }
                            }
                            GenericLoginTab.COOKIE -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                    OutlinedTextField(
                                        value = hfsCookie, onValueChange = { hfsCookie = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("hfs-session-id 或完整 Cookie") },
                                        minLines = 2, maxLines = 4, shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    GlassPrimaryButton(
                                        text = if (state.xjySyncing) "正在验证并同步…" else "使用凭证同步好分数",
                                        onClick = { model.loginHaofenshuByCookie(hfsCookie) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = hfsCookie.isNotBlank() && !state.xjySyncing,
                                        loading = state.xjySyncing,
                                    )
                                }
                            }
                        }
                    }

                    SyncPlatform.ZHIXUE -> {
                        item {
                            PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                Text("推荐方式：在智学网官方登录页完成登录", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("智学网登录时常需要官方滑块/图形验证，请在打开的官方页面中亲自完成登录，跳转后会自动读取会话并同步历年考试与原卷答题卡。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                                GlassPrimaryButton(
                                    text = "打开智学网官方登录页",
                                    onClick = { webLoginPlatform = SyncPlatform.ZHIXUE },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !state.xjySyncing,
                                )
                            }
                        }
                        item {
                            PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                                Text("或粘贴浏览器 Cookie 登录", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                OutlinedTextField(
                                    value = zxwCookie, onValueChange = { zxwCookie = it; model.clearSyncError() },
                                    modifier = Modifier.fillMaxWidth(), label = { Text("智学网 Cookie（含 tlsysSessionId / loginUserName）") },
                                    minLines = 2, maxLines = 4, shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                )
                                GlassSecondaryButton(
                                    text = if (state.xjySyncing) "正在验证并同步…" else "使用 Cookie 同步智学网",
                                    onClick = { model.loginZhixueByCookie(zxwCookie) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    SyncPlatform.SEVEN_NET -> {
                        item {
                            SegmentedPillBar(
                                options = GenericLoginTab.entries.map { it.label },
                                selectedIndex = GenericLoginTab.entries.indexOf(s7Tab),
                                onSelect = { s7Tab = GenericLoginTab.entries[it]; model.clearSyncError() },
                            )
                        }
                        when (s7Tab) {
                            GenericLoginTab.PASSWORD -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                    OutlinedTextField(
                                        value = s7Account, onValueChange = { s7Account = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("七天网络账号 / 手机号") },
                                        singleLine = true, shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    OutlinedTextField(
                                        value = s7Password, onValueChange = { s7Password = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("登录密码") }, singleLine = true,
                                        visualTransformation = if (showS7Pwd) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showS7Pwd = !showS7Pwd }) {
                                                Icon(if (showS7Pwd) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "切换密码可见性")
                                            }
                                        },
                                        shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    GlassPrimaryButton(
                                        text = if (state.xjySyncing) "正在登录七天网络…" else "登录七天网络并同步",
                                        onClick = { model.loginSevenNetByPassword(s7Account, s7Password) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = s7Account.isNotBlank() && s7Password.isNotBlank() && !state.xjySyncing,
                                        loading = state.xjySyncing,
                                    )
                                }
                            }
                            GenericLoginTab.WEB -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 10.dp) {
                                    Text("在七天网络官方登录页完成登录，自动读取 7netticket 凭证并同步已认领考试与小题成绩。", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
                                    GlassPrimaryButton(
                                        text = "打开七天网络官方登录页",
                                        onClick = { webLoginPlatform = SyncPlatform.SEVEN_NET },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !state.xjySyncing,
                                    )
                                }
                            }
                            GenericLoginTab.COOKIE -> item {
                                PaperCard(contentPadding = PaddingValues(16.dp), verticalGap = 12.dp) {
                                    OutlinedTextField(
                                        value = s7Ticket, onValueChange = { s7Ticket = it; model.clearSyncError() },
                                        modifier = Modifier.fillMaxWidth(), label = { Text("7netticket 值或 Cookie") },
                                        minLines = 2, maxLines = 3, shape = DesignShape.Control, colors = glassTextFieldColors(), enabled = !state.xjySyncing,
                                    )
                                    GlassPrimaryButton(
                                        text = if (state.xjySyncing) "正在验证并同步…" else "使用凭证同步七天网络",
                                        onClick = { model.loginSevenNetByTicket(s7Ticket) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = s7Ticket.isNotBlank() && !state.xjySyncing,
                                        loading = state.xjySyncing,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "隐私承诺：账号凭证仅直连对应查分平台官方域名（${selectedPlatform.hostHint}），通过系统 AndroidKeyStore AES-GCM 加密保存在本机，绝不经过任何第三方服务器。",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    webLoginPlatform?.let { platform ->
        PlatformWebLoginDialog(
            platform = platform,
            onCookieCaptured = { cookie ->
                webLoginPlatform = null
                when (platform) {
                    SyncPlatform.HAOFENSHU -> model.loginHaofenshuByCookie(cookie)
                    SyncPlatform.ZHIXUE -> model.loginZhixueByCookie(cookie)
                    SyncPlatform.SEVEN_NET -> model.loginSevenNetByTicket(cookie)
                    SyncPlatform.XINJIAOYU -> Unit
                }
            },
            onDismiss = { webLoginPlatform = null },
        )
    }

    confirmUnbindPlatform?.let { platform ->
        AlertDialog(
            onDismissRequest = { confirmUnbindPlatform = null },
            containerColor = if (dark) Color(0xFF23252B) else Color.White,
            shape = DesignShape.Card,
            title = { Text("解绑${platform.displayName}账号？") },
            text = { Text("仅清除本机保存的${platform.displayName}登录凭证，已经同步到本地的考试成绩、成就和小题缓存都会完整保留。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmUnbindPlatform = null
                        when (platform) {
                            SyncPlatform.XINJIAOYU -> model.logoutXinJiaoYu()
                            SyncPlatform.HAOFENSHU -> model.logoutHaofenshu()
                            SyncPlatform.ZHIXUE -> model.logoutZhixue()
                            SyncPlatform.SEVEN_NET -> model.logoutSevenNet()
                        }
                    },
                ) {
                    Text("确认解绑", color = CoralRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmUnbindPlatform = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun SegmentedPillBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DesignShape.Pill)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        options.forEachIndexed { idx, label ->
            val active = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 36.dp)
                    .clip(DesignShape.Pill)
                    .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(idx) })
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) NumberAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
