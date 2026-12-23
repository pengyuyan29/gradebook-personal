package cn.gradebook.personal

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.gradebook.personal.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class AppState(
    val user: User? = null,
    val data: Dataset? = null,
    val classes: List<SchoolClass> = emptyList(),
    val classId: Int? = 1,
    val examId: Int? = null,
    val studentId: Int? = 1,
    val scoreGroup: String = "total",
    val analysisSubject: String? = null,
    val myAchievements: AchievementArchive? = null,
    val classAchievements: ClassAchievementOverview? = null,
    val studentArchives: Map<Int, AchievementArchive> = emptyMap(),
    val recapOpen: Boolean = false,
    val recapData: RecapData? = null,
    val recapLoading: Boolean = false,
    val recapError: String? = null,
    val equippedAchievementId: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
    // 个人单机版数据与多平台同步状态
    val snapshot: PersonalStoreSnapshot = PersonalStoreSnapshot(),
    val xjySession: XinJiaoYuSession? = null,
    val hfsSession: HaofenshuSession? = null,
    val zxwSession: ZhixueSession? = null,
    val sevenNetSession: SevenNetSession? = null,
    val platformLastSyncAt: Map<SyncPlatform, Long> = emptyMap(),
    val xjySyncing: Boolean = false,
    val syncingPlatform: SyncPlatform? = null,
    val xjySyncProgress: XinJiaoYuSyncProgress? = null,
    val xjySyncError: String? = null,
    val xjyQrCode: XinJiaoYuQrCode? = null,
    val xjyQrState: Int = 0,
    val xjyQrLoading: Boolean = false,
    val xjySmsSending: Boolean = false,
    val lastSyncAtMs: Long = 0L,
    val preferAssignedScore: Boolean = false,
    val autoFetchPapers: Boolean = true,
    val preserveManualOverrides: Boolean = true,
    // 小题与答题卡详情页状态
    val paperExamId: Int? = null,
    val paperSubjectKey: String? = null,
    val paperBundle: PaperAnswerBundle? = null,
    val paperLoading: Boolean = false,
    val paperError: String? = null,
    // 应用内更新与操作指引状态
    val availableUpdate: AppReleaseInfo? = null,
    val updateDialogOpen: Boolean = false,
    val checkingUpdate: Boolean = false,
    val downloadProgress: Float? = null,
    val downloadStatus: String? = null,
    val downloadedApkPath: String? = null,
    val updateError: String? = null,
    val guideMode: GuideMode? = null,
) {
    val equippedAchievement: AchievementItem?
        get() = myAchievements?.resolveEquipped(equippedAchievementId)

    val currentStoredExam: StoredExam?
        get() = snapshot.orderedExams().find { it.id == examId } ?: snapshot.orderedExams().lastOrNull()

    fun isPlatformConnected(platform: SyncPlatform): Boolean = when (platform) {
        SyncPlatform.XINJIAOYU -> xjySession?.isLoggedIn == true
        SyncPlatform.HAOFENSHU -> hfsSession?.isLoggedIn == true
        SyncPlatform.ZHIXUE -> zxwSession?.isLoggedIn == true
        SyncPlatform.SEVEN_NET -> sevenNetSession?.isLoggedIn == true
    }

    val connectedPlatforms: List<SyncPlatform>
        get() = SyncPlatform.entries.filter(::isPlatformConnected)
}

class GradeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LocalGradeRepository(application.filesDir)
    private val prefs = PersonalPrefsStore(application)
    private val xjyClient = XinJiaoYuClient()
    private val hfsClient = HaofenshuClient()
    private val zxwClient = ZhixueClient()
    private val sevenNetClient = SevenNetClient()

    private var syncJob: Job? = null
    private var qrPollJob: Job? = null
    private var paperJob: Job? = null
    private var updateJob: Job? = null
    private var smsPreSession: XinJiaoYuSession = XinJiaoYuSession()

    var state by mutableStateOf(AppState()); private set
    val server: String = "local"
    var theme by mutableStateOf(prefs.theme); private set
    var reduceTransparency by mutableStateOf(prefs.reduceTransparency); private set
    var reduceMotion by mutableStateOf(prefs.reduceMotion); private set
    var glassOpacity by mutableStateOf(prefs.glassOpacity); private set
    var glassBlur by mutableStateOf(prefs.glassBlur); private set

    init {
        val snap = repository.load()
        val xjy = prefs.loadXinJiaoYuSession()
        val hfs = HaofenshuSession.fromJson(prefs.loadEncryptedJson("hfs_session"))
        val zxw = ZhixueSession.fromJson(prefs.loadEncryptedJson("zxw_session"))
        val s7 = SevenNetSession.fromJson(prefs.loadEncryptedJson("7net_session"))
        val syncTimes = SyncPlatform.entries.associateWith { prefs.platformLastSyncAt(it) }
        applySnapshot(
            snap = snap,
            xjySession = xjy,
            hfsSession = hfs,
            zxwSession = zxw,
            sevenNetSession = s7,
            platformSyncTimes = syncTimes,
            preferAssigned = prefs.preferAssignedScore,
            autoFetchPapers = prefs.autoFetchPapers,
            preserveManual = prefs.preserveManualOverrides,
        )
        val initialGuide = determineGuideMode(
            lastSeenCode = prefs.lastSeenGuideCode,
            hasLegacyState = snap.exams.isNotEmpty() || xjy != null || hfs != null || zxw != null || s7 != null,
            currentCode = BuildConfig.VERSION_CODE,
        )
        if (initialGuide != null) {
            state = state.copy(guideMode = initialGuide)
        }
        checkForAppUpdate(silent = true)
    }

    private fun applySnapshot(
        snap: PersonalStoreSnapshot,
        preferredExamId: Int? = state.examId,
        notice: String? = state.notice,
        xjySession: XinJiaoYuSession? = state.xjySession,
        hfsSession: HaofenshuSession? = state.hfsSession,
        zxwSession: ZhixueSession? = state.zxwSession,
        sevenNetSession: SevenNetSession? = state.sevenNetSession,
        platformSyncTimes: Map<SyncPlatform, Long> = state.platformLastSyncAt,
        preferAssigned: Boolean = state.preferAssignedScore,
        autoFetchPapers: Boolean = state.autoFetchPapers,
        preserveManual: Boolean = state.preserveManualOverrides,
    ) {
        val dataset = snap.toDataset()
        val archive = PersonalAchievementEngine.evaluate(dataset)
        val exams = dataset.exams
        val resolvedExamId = exams.find { it.id == preferredExamId }?.id
            ?: exams.lastOrNull { it.isFullExam() }?.id
            ?: exams.lastOrNull()?.id
        val currentExam = exams.find { it.id == resolvedExamId }
        val resolvedGroup = if (currentExam != null && currentExam.hasGroup(state.scoreGroup)) state.scoreGroup else "total"
        val resolvedRecap = if (state.recapOpen) personalRecapData(dataset, archive) else state.recapData

        state = state.copy(
            user = dataset.user,
            data = dataset,
            classes = dataset.classes,
            classId = 1,
            examId = resolvedExamId,
            studentId = 1,
            scoreGroup = resolvedGroup,
            myAchievements = archive,
            equippedAchievementId = prefs.equippedAchievementId,
            recapData = resolvedRecap,
            snapshot = snap,
            xjySession = xjySession,
            hfsSession = hfsSession,
            zxwSession = zxwSession,
            sevenNetSession = sevenNetSession,
            platformLastSyncAt = platformSyncTimes,
            lastSyncAtMs = platformSyncTimes[SyncPlatform.XINJIAOYU] ?: 0L,
            preferAssignedScore = preferAssigned,
            autoFetchPapers = autoFetchPapers,
            preserveManualOverrides = preserveManual,
            loading = false,
            error = null,
            notice = notice,
        )
    }

    fun updateTheme(value: String) { theme = value; prefs.theme = value }
    fun updateTransparency(value: Boolean) { reduceTransparency = value; prefs.reduceTransparency = value }
    fun updateMotion(value: Boolean) { reduceMotion = value; prefs.reduceMotion = value }
    fun updateGlassOpacity(value: Float) {
        val v = value.coerceIn(0.05f, 0.90f)
        glassOpacity = v
        prefs.glassOpacity = v
    }
    fun updateGlassBlur(value: Float) {
        val v = value.coerceIn(0.2f, 2.4f)
        glassBlur = v
        prefs.glassBlur = v
    }
    fun resetGlassStyle() {
        updateTransparency(false)
        updateGlassOpacity(0.25f)
        updateGlassBlur(1.0f)
    }
    fun dismissNotice() { state = state.copy(notice = null) }
    fun clearSyncError() { state = state.copy(xjySyncError = null) }
    fun refresh() = applySnapshot(repository.load())

    fun selectExam(id: Int) {
        val exam = state.data?.exams?.find { it.id == id }
        val nextGroup = if (exam != null && exam.hasGroup(state.scoreGroup)) state.scoreGroup else "total"
        state = state.copy(examId = id, scoreGroup = nextGroup)
    }

    fun selectScoreGroup(groupKey: String) {
        val exam = state.data?.exams?.find { it.id == state.examId }
        val next = if (exam == null || exam.hasGroup(groupKey)) groupKey else "total"
        state = state.copy(scoreGroup = next)
    }

    fun selectStudent(id: Int?) { state = state.copy(studentId = id ?: 1) }
    fun selectAnalysisSubject(key: String?) { state = state.copy(analysisSubject = key) }
    fun loadStudentAchievements(studentId: Int) = Unit

    fun equipAchievement(achievementId: String?) {
        val resolved = if (achievementId.isNullOrBlank()) null else achievementId
        prefs.equippedAchievementId = resolved
        val label = if (resolved == null) "已恢复默认佩戴最高价值徽章"
        else state.myAchievements?.items?.find { it.id == resolved }?.let { "已佩戴「${it.name}」" } ?: "已更新佩戴徽章"
        state = state.copy(equippedAchievementId = resolved, notice = label)
    }

    fun openRecap() {
        val data = state.data ?: return
        state = state.copy(
            recapOpen = true,
            recapLoading = false,
            recapError = null,
            recapData = personalRecapData(data, state.myAchievements),
        )
    }

    fun refreshRecap() = openRecap()
    fun closeRecap() { state = state.copy(recapOpen = false, recapError = null) }

    // ==================== 本地个人档案与成绩 CRUD ====================

    fun updateProfile(profile: PersonalProfile) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repository.updateProfile(profile) }
            applySnapshot(saved, notice = "已更新个人档案")
        }
    }

    fun saveExam(exam: StoredExam) {
        viewModelScope.launch {
            val (saved, savedExam) = withContext(Dispatchers.IO) { repository.upsertExam(exam) }
            applySnapshot(saved, preferredExamId = savedExam.id, notice = "已保存「${savedExam.name}」")
        }
    }

    fun deleteExam(examId: Int) {
        val targetName = state.snapshot.exams.find { it.id == examId }?.name.orEmpty()
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repository.deleteExam(examId) }
            applySnapshot(saved, preferredExamId = null, notice = if (targetName.isNotBlank()) "已删除「$targetName」" else "已删除考试")
        }
    }

    fun seedDemoData() {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repository.seedDemoData() }
            applySnapshot(saved, preferredExamId = null, notice = "已导入 3 场示例考试，体验后可随时同步平台或清空")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repository.clearAllData() }
            applySnapshot(saved, preferredExamId = null, notice = "已清空本地考试记录")
        }
    }

    suspend fun buildExportBackupJson(): String = withContext(Dispatchers.IO) {
        repository.exportBackupJson()
    }

    fun importBackupJson(rawJson: String, replaceAll: Boolean) {
        viewModelScope.launch {
            try {
                val saved = withContext(Dispatchers.IO) { repository.importBackupJson(rawJson, replaceAll) }
                applySnapshot(
                    saved,
                    preferredExamId = null,
                    notice = if (replaceAll) "已从备份恢复 ${saved.exams.size} 场考试" else "已合并导入，当前共 ${saved.exams.size} 场考试",
                )
            } catch (e: Exception) {
                state = state.copy(notice = "导入失败：${e.message ?: "文件格式不正确"}")
            }
        }
    }

    fun updateSyncPreferences(
        preferAssignedScore: Boolean = state.preferAssignedScore,
        autoFetchPapers: Boolean = state.autoFetchPapers,
        preserveManualOverrides: Boolean = state.preserveManualOverrides,
    ) {
        prefs.preferAssignedScore = preferAssignedScore
        prefs.autoFetchPapers = autoFetchPapers
        prefs.preserveManualOverrides = preserveManualOverrides
        state = state.copy(
            preferAssignedScore = preferAssignedScore,
            autoFetchPapers = autoFetchPapers,
            preserveManualOverrides = preserveManualOverrides,
        )
    }

    // ==================== 一键同步所有已连接平台 ====================

    fun syncAllConnectedPlatforms() {
        val platforms = state.connectedPlatforms
        if (platforms.isEmpty() || state.xjySyncing) return
        if (platforms.size == 1) {
            syncPlatform(platforms.single())
            return
        }
        syncJob = viewModelScope.launch {
            var totalAdded = 0
            var totalUpdated = 0
            val errors = mutableListOf<String>()
            for (p in platforms) {
                val res = runCatching { syncSinglePlatformSuspended(p) }
                res.onSuccess {
                    totalAdded += it.addedCount
                    totalUpdated += it.updatedCount
                }.onFailure {
                    if (it is CancellationException) throw it
                    errors.add("${p.displayName}：${friendlySyncError(it as? Exception ?: Exception(it.message))}")
                }
            }
            val msg = buildString {
                append("多平台同步完成：新增 $totalAdded 场")
                if (totalUpdated > 0) append("，更新 $totalUpdated 场")
                if (errors.isNotEmpty()) append("（${errors.size} 个平台异常）")
            }
            state = state.copy(
                xjySyncing = false,
                syncingPlatform = null,
                xjySyncProgress = null,
                xjySyncError = errors.firstOrNull(),
                notice = msg,
            )
        }
    }

    fun syncPlatform(platform: SyncPlatform) {
        when (platform) {
            SyncPlatform.XINJIAOYU -> syncFromXinJiaoYu()
            SyncPlatform.HAOFENSHU -> syncFromHaofenshu()
            SyncPlatform.ZHIXUE -> syncFromZhixue()
            SyncPlatform.SEVEN_NET -> syncFromSevenNet()
        }
    }

    private suspend fun syncSinglePlatformSuspended(platform: SyncPlatform): MergeSyncResult = when (platform) {
        SyncPlatform.XINJIAOYU -> runXinJiaoYuSyncSuspended(state.xjySession ?: throw IllegalStateException("未登录新教育"))
        SyncPlatform.HAOFENSHU -> runHaofenshuSyncSuspended(state.hfsSession ?: throw IllegalStateException("未登录好分数"))
        SyncPlatform.ZHIXUE -> runZhixueSyncSuspended(state.zxwSession ?: throw IllegalStateException("未登录智学网"))
        SyncPlatform.SEVEN_NET -> runSevenNetSyncSuspended(state.sevenNetSession ?: throw IllegalStateException("未登录七天网络"))
    }

    private suspend fun persistMergedPlatformOutcome(
        platform: SyncPlatform,
        exams: List<StoredExam>,
        profile: PersonalProfile?,
        papers: Map<String, PaperAnswerBundle>,
        xjySession: XinJiaoYuSession? = state.xjySession,
        hfsSession: HaofenshuSession? = state.hfsSession,
        zxwSession: ZhixueSession? = state.zxwSession,
        sevenNetSession: SevenNetSession? = state.sevenNetSession,
    ): MergeSyncResult {
        val now = System.currentTimeMillis()
        prefs.setPlatformLastSyncAt(platform, now)
        val merge = withContext(Dispatchers.IO) {
            val res = repository.mergePlatformExams(
                synced = exams,
                profileUpdate = profile,
                preserveManualOverrides = state.preserveManualOverrides,
                clearDemoData = true,
            )
            var latestSnap = res.snapshot
            papers.forEach { (key, bundle) ->
                val extExamId = key.substringBefore(":")
                val localExam = latestSnap.exams.find { it.source == platform.id && it.externalId == extExamId }
                if (localExam != null) {
                    latestSnap = repository.savePaperBundle(bundle.copy(examId = localExam.id))
                }
            }
            res.copy(snapshot = latestSnap)
        }
        val nextTimes = state.platformLastSyncAt + (platform to now)
        val summaryMsg = buildString {
            append("${platform.displayName}同步完成：新增 ${merge.addedCount} 场")
            if (merge.updatedCount > 0) append("，更新 ${merge.updatedCount} 场")
            if (merge.preservedManualCount > 0) append("，保留手动修订 ${merge.preservedManualCount} 场")
            if (exams.isEmpty()) append("（暂未查到已发布考试）")
        }
        applySnapshot(
            snap = merge.snapshot,
            preferredExamId = null,
            notice = summaryMsg,
            xjySession = xjySession,
            hfsSession = hfsSession,
            zxwSession = zxwSession,
            sevenNetSession = sevenNetSession,
            platformSyncTimes = nextTimes,
        )
        return merge
    }

    // ==================== 1. 新教育（xinjiaoyu.com） ====================

    fun loginXinJiaoYuByPassword(account: String, password: String, autoSync: Boolean = true) {
        if (state.xjySyncing) return
        cancelXinJiaoYuQrLogin()
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.XINJIAOYU, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在登录新教育…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { xjyClient.loginByPassword(account, password) }
                prefs.saveXinJiaoYuSession(session)
                state = state.copy(xjySession = session, xjySyncError = null)
                if (autoSync) runXinJiaoYuSyncSuspended(session)
                else state = state.copy(notice = "已登录新教育（${session.studentName.ifBlank { session.username }}）")
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun sendXinJiaoYuSms(phone: String, onSent: () -> Unit) {
        if (state.xjySmsSending) return
        state = state.copy(xjySmsSending = true, xjySyncError = null)
        viewModelScope.launch {
            try {
                val pre = withContext(Dispatchers.IO) { xjyClient.sendSmsCode(phone, smsPreSession) }
                smsPreSession = pre
                state = state.copy(xjySmsSending = false, notice = "短信验证码已发送")
                onSent()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySmsSending = false, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun loginXinJiaoYuBySms(phone: String, smsCode: String, autoSync: Boolean = true) {
        if (state.xjySyncing) return
        cancelXinJiaoYuQrLogin()
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.XINJIAOYU, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在验证新教育短信登录…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { xjyClient.loginBySms(phone, smsCode, smsPreSession) }
                prefs.saveXinJiaoYuSession(session)
                state = state.copy(xjySession = session, xjySyncError = null)
                if (autoSync) runXinJiaoYuSyncSuspended(session)
                else state = state.copy(notice = "已登录新教育")
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun startXinJiaoYuQrLogin(autoSync: Boolean = true) {
        cancelXinJiaoYuQrLogin()
        state = state.copy(xjyQrLoading = true, xjyQrCode = null, xjyQrState = 0, xjySyncError = null)
        qrPollJob = viewModelScope.launch {
            try {
                val qr = withContext(Dispatchers.IO) { xjyClient.createLoginQrCode() }
                state = state.copy(xjyQrLoading = false, xjyQrCode = qr, xjyQrState = 0)
                while (isActive) {
                    delay(2_000L)
                    val poll = withContext(Dispatchers.IO) { xjyClient.pollLoginQrCode(qr.qrCodeId, qr.session) }
                    state = state.copy(xjyQrState = poll.state)
                    if (poll.state == 2 && poll.session != null) {
                        prefs.saveXinJiaoYuSession(poll.session)
                        state = state.copy(xjySession = poll.session, xjyQrCode = null, xjySyncing = autoSync, syncingPlatform = if (autoSync) SyncPlatform.XINJIAOYU else null)
                        if (autoSync) {
                            runXinJiaoYuSyncSuspended(poll.session)
                            state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
                        } else {
                            state = state.copy(notice = "扫码登录成功")
                        }
                        break
                    }
                    if (poll.state in 3..5) break
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjyQrLoading = false, xjySyncing = false, syncingPlatform = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun cancelXinJiaoYuQrLogin() {
        qrPollJob?.cancel()
        qrPollJob = null
        state = state.copy(xjyQrLoading = false)
    }

    fun syncFromXinJiaoYu() {
        val session = state.xjySession ?: run { state = state.copy(xjySyncError = "请先登录新教育账号"); return }
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.XINJIAOYU, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("准备同步新教育…"))
        syncJob = viewModelScope.launch {
            try {
                runXinJiaoYuSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is XinJiaoYuException && (e.code == 410 || e.code == 416)) {
                    prefs.clearXinJiaoYuSession()
                    state = state.copy(xjySession = null)
                }
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    private suspend fun runXinJiaoYuSyncSuspended(session: XinJiaoYuSession): MergeSyncResult {
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.XINJIAOYU, xjySyncError = null)
        val outcome = withContext(Dispatchers.IO) {
            xjyClient.syncAllExams(
                session = session,
                preferAssignedScore = state.preferAssignedScore,
                fetchRecentPapers = state.autoFetchPapers,
            ) { progress ->
                viewModelScope.launch(Dispatchers.Main.immediate) { state = state.copy(xjySyncProgress = progress) }
            }
        }
        prefs.saveXinJiaoYuSession(outcome.session)
        return persistMergedPlatformOutcome(
            platform = SyncPlatform.XINJIAOYU,
            exams = outcome.exams,
            profile = outcome.profile,
            papers = outcome.papers,
            xjySession = outcome.session,
        )
    }

    fun logoutXinJiaoYu() {
        syncJob?.cancel()
        cancelXinJiaoYuQrLogin()
        prefs.clearXinJiaoYuSession()
        state = state.copy(xjySession = null, xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = null, xjyQrCode = null, notice = "已解绑新教育账号（本地成绩已保留）")
    }

    // ==================== 2. 好分数（haofenshu.com） ====================

    fun loginHaofenshuByPassword(account: String, password: String, roleType: Int = 1) {
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.HAOFENSHU, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在登录好分数…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { hfsClient.loginByPassword(account, password, roleType) }
                prefs.saveEncryptedJson("hfs_session", session.toJson().toString())
                state = state.copy(hfsSession = session)
                runHaofenshuSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun loginHaofenshuByCookie(rawCookie: String) {
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.HAOFENSHU, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在验证好分数会话…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { hfsClient.loginByCookie(rawCookie) }
                prefs.saveEncryptedJson("hfs_session", session.toJson().toString())
                state = state.copy(hfsSession = session)
                runHaofenshuSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun syncFromHaofenshu() {
        val session = state.hfsSession ?: run { state = state.copy(xjySyncError = "请先登录好分数账号"); return }
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.HAOFENSHU, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("准备同步好分数…"))
        syncJob = viewModelScope.launch {
            try {
                runHaofenshuSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is PlatformSyncException && e.code == 401) {
                    prefs.clearEncryptedJson("hfs_session")
                    state = state.copy(hfsSession = null)
                }
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    private suspend fun runHaofenshuSyncSuspended(session: HaofenshuSession): MergeSyncResult {
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.HAOFENSHU, xjySyncError = null)
        val outcome = withContext(Dispatchers.IO) {
            hfsClient.syncAllExams(session, fetchRecentPapers = state.autoFetchPapers) { p ->
                viewModelScope.launch(Dispatchers.Main.immediate) { state = state.copy(xjySyncProgress = p) }
            }
        }
        prefs.saveEncryptedJson("hfs_session", outcome.session.toJson().toString())
        return persistMergedPlatformOutcome(
            platform = SyncPlatform.HAOFENSHU,
            exams = outcome.exams,
            profile = outcome.profile,
            papers = outcome.papers,
            hfsSession = outcome.session,
        )
    }

    fun logoutHaofenshu() {
        syncJob?.cancel()
        prefs.clearEncryptedJson("hfs_session")
        state = state.copy(hfsSession = null, xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = null, notice = "已解绑好分数账号（本地成绩已保留）")
    }

    // ==================== 3. 智学网（zhixue.com） ====================

    fun loginZhixueByCookie(rawCookie: String) {
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.ZHIXUE, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在验证智学网登录会话…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { zxwClient.loginByCookie(rawCookie) }
                prefs.saveEncryptedJson("zxw_session", session.toJson().toString())
                state = state.copy(zxwSession = session)
                runZhixueSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun syncFromZhixue() {
        val session = state.zxwSession ?: run { state = state.copy(xjySyncError = "请先登录智学网账号"); return }
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.ZHIXUE, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("准备同步智学网…"))
        syncJob = viewModelScope.launch {
            try {
                runZhixueSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is PlatformSyncException && e.code == 401) {
                    prefs.clearEncryptedJson("zxw_session")
                    state = state.copy(zxwSession = null)
                }
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    private suspend fun runZhixueSyncSuspended(session: ZhixueSession): MergeSyncResult {
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.ZHIXUE, xjySyncError = null)
        val outcome = withContext(Dispatchers.IO) {
            zxwClient.syncAllExams(session, fetchRecentPapers = state.autoFetchPapers) { p ->
                viewModelScope.launch(Dispatchers.Main.immediate) { state = state.copy(xjySyncProgress = p) }
            }
        }
        prefs.saveEncryptedJson("zxw_session", outcome.session.toJson().toString())
        return persistMergedPlatformOutcome(
            platform = SyncPlatform.ZHIXUE,
            exams = outcome.exams,
            profile = outcome.profile,
            papers = outcome.papers,
            zxwSession = outcome.session,
        )
    }

    fun logoutZhixue() {
        syncJob?.cancel()
        prefs.clearEncryptedJson("zxw_session")
        state = state.copy(zxwSession = null, xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = null, notice = "已解绑智学网账号（本地成绩已保留）")
    }

    // ==================== 4. 七天网络（7net.cc） ====================

    fun loginSevenNetByPassword(username: String, password: String) {
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.SEVEN_NET, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在登录七天网络…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { sevenNetClient.loginByPassword(username, password) }
                prefs.saveEncryptedJson("7net_session", session.toJson().toString())
                state = state.copy(sevenNetSession = session)
                runSevenNetSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun loginSevenNetByTicket(rawTicketOrCookie: String) {
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.SEVEN_NET, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("正在验证七天网络凭证…"))
        syncJob = viewModelScope.launch {
            try {
                val session = withContext(Dispatchers.IO) { sevenNetClient.loginByTicket(rawTicketOrCookie) }
                prefs.saveEncryptedJson("7net_session", session.toJson().toString())
                state = state.copy(sevenNetSession = session)
                runSevenNetSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    fun syncFromSevenNet() {
        val session = state.sevenNetSession ?: run { state = state.copy(xjySyncError = "请先登录七天网络账号"); return }
        if (state.xjySyncing) return
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.SEVEN_NET, xjySyncError = null, xjySyncProgress = XinJiaoYuSyncProgress("准备同步七天网络…"))
        syncJob = viewModelScope.launch {
            try {
                runSevenNetSyncSuspended(session)
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is PlatformSyncException && e.code == 401) {
                    prefs.clearEncryptedJson("7net_session")
                    state = state.copy(sevenNetSession = null)
                }
                state = state.copy(xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = friendlySyncError(e))
            }
        }
    }

    private suspend fun runSevenNetSyncSuspended(session: SevenNetSession): MergeSyncResult {
        state = state.copy(xjySyncing = true, syncingPlatform = SyncPlatform.SEVEN_NET, xjySyncError = null)
        val outcome = withContext(Dispatchers.IO) {
            sevenNetClient.syncAllExams(session) { p ->
                viewModelScope.launch(Dispatchers.Main.immediate) { state = state.copy(xjySyncProgress = p) }
            }
        }
        prefs.saveEncryptedJson("7net_session", outcome.session.toJson().toString())
        return persistMergedPlatformOutcome(
            platform = SyncPlatform.SEVEN_NET,
            exams = outcome.exams,
            profile = outcome.profile,
            papers = outcome.papers,
            sevenNetSession = outcome.session,
        )
    }

    fun logoutSevenNet() {
        syncJob?.cancel()
        prefs.clearEncryptedJson("7net_session")
        state = state.copy(sevenNetSession = null, xjySyncing = false, syncingPlatform = null, xjySyncProgress = null, xjySyncError = null, notice = "已解绑七天网络账号（本地成绩已保留）")
    }

    // ==================== 多平台小题得分与答题卡查看 ====================

    fun openPaperDetail(examId: Int, subjectKey: String) {
        val exam = state.snapshot.exams.find { it.id == examId } ?: return
        val sub = exam.subjects.find { it.key == subjectKey } ?: exam.subjects.firstOrNull() ?: return
        paperJob?.cancel()
        state = state.copy(
            paperExamId = exam.id,
            paperSubjectKey = sub.key,
            paperBundle = null,
            paperLoading = true,
            paperError = null,
        )
        paperJob = viewModelScope.launch {
            val cached = withContext(Dispatchers.IO) { repository.loadPaperBundle(exam.id, sub.key) }
            if (cached != null) {
                state = state.copy(paperBundle = cached, paperLoading = false, paperError = null)
                return@launch
            }
            val platform = exam.syncPlatform
            if (platform != null && sub.remotePaperId.isNotBlank() && state.isPlatformConnected(platform)) {
                fetchPaperForPlatform(platform, exam, sub)
            } else {
                val hint = when {
                    platform == null -> "该场考试为本地手动录入，暂无小题明细与答题卡"
                    !state.isPlatformConnected(platform) -> "请先登录「${platform.displayName}」账号以拉取「${sub.name}」的小题与答题卡"
                    else -> "暂无「${sub.name}」的小题数据"
                }
                state = state.copy(paperLoading = false, paperError = hint)
            }
        }
    }

    fun refreshPaperDetail() {
        val examId = state.paperExamId ?: return
        val subjectKey = state.paperSubjectKey ?: return
        val exam = state.snapshot.exams.find { it.id == examId } ?: return
        val sub = exam.subjects.find { it.key == subjectKey } ?: return
        val platform = exam.syncPlatform
        if (platform == null || sub.remotePaperId.isBlank() || !state.isPlatformConnected(platform)) {
            state = state.copy(paperError = "需要已登录对应查分平台账号才可刷新小题")
            return
        }
        paperJob?.cancel()
        state = state.copy(paperLoading = true, paperError = null)
        paperJob = viewModelScope.launch { fetchPaperForPlatform(platform, exam, sub) }
    }

    private suspend fun fetchPaperForPlatform(platform: SyncPlatform, exam: StoredExam, sub: StoredSubjectScore) {
        try {
            val bundle = withContext(Dispatchers.IO) {
                when (platform) {
                    SyncPlatform.XINJIAOYU -> {
                        val active = xjyClient.refreshTokenIfNeeded(state.xjySession!!)
                        xjyClient.fetchQuestionAnswers(active, exam.externalId, sub.remotePaperId, exam.id, sub.key, sub.name)
                    }
                    SyncPlatform.HAOFENSHU -> {
                        hfsClient.fetchQuestionDetail(state.hfsSession!!, exam.externalId, sub.remotePaperId, exam.id, sub.key, sub.name)
                    }
                    SyncPlatform.ZHIXUE -> {
                        zxwClient.fetchChecksheet(state.zxwSession!!, exam.externalId, sub.remotePaperId, exam.id, sub.key, sub.name)
                    }
                    SyncPlatform.SEVEN_NET -> {
                        sevenNetClient.fetchSubjectQuestions(state.sevenNetSession!!, exam.externalId, sub.remotePaperId, exam.id, sub.key)
                    }
                }
            }
            val savedSnap = withContext(Dispatchers.IO) { repository.savePaperBundle(bundle) }
            applySnapshot(savedSnap, preferredExamId = state.examId)
            state = state.copy(
                paperBundle = bundle,
                paperLoading = false,
                paperError = if (bundle.items.isEmpty()) "${platform.displayName}暂未开放「${sub.name}」的小题与答题卡" else null,
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            state = state.copy(paperLoading = false, paperError = friendlySyncError(e))
        }
    }

    fun closePaperDetail() {
        paperJob?.cancel()
        state = state.copy(paperExamId = null, paperSubjectKey = null, paperBundle = null, paperLoading = false, paperError = null)
    }

    // region 全班成绩单 / 历次成绩表导入

    fun importClassSheetExam(exam: StoredExam, profilePatch: PersonalProfile?) {
        viewModelScope.launch {
            val (snap, savedExam) = withContext(Dispatchers.IO) {
                val current = repository.load()
                val cleanedExams = current.exams.filterNot { it.source == "demo" }
                val nextId = (cleanedExams.maxOfOrNull { it.id } ?: 0) + 1
                val saved = exam.copy(id = nextId)
                val nextProfile = profilePatch ?: current.profile
                val savedSnap = repository.save(current.copy(profile = nextProfile, exams = cleanedExams + saved))
                savedSnap to saved
            }
            val rankText = savedExam.totalClassRank?.let { " · 班排第 $it" }.orEmpty()
            applySnapshot(snap, preferredExamId = savedExam.id, notice = "已导入「${savedExam.name}」$rankText")
        }
    }

    fun importPersonalHistoryExams(exams: List<StoredExam>) {
        if (exams.isEmpty()) return
        viewModelScope.launch {
            val (snap, lastId, added) = withContext(Dispatchers.IO) {
                val current = repository.load()
                val base = current.exams.filterNot { it.source == "demo" }.toMutableList()
                var nextId = (base.maxOfOrNull { it.id } ?: 0) + 1
                var count = 0
                var lastSavedId: Int? = null
                exams.forEach { incoming ->
                    val dupIdx = base.indexOfFirst { it.name == incoming.name && it.date == incoming.date }
                    if (dupIdx >= 0) {
                        val keepId = base[dupIdx].id
                        base[dupIdx] = incoming.copy(id = keepId)
                        lastSavedId = keepId
                    } else {
                        val assigned = nextId++
                        base.add(incoming.copy(id = assigned))
                        lastSavedId = assigned
                        count++
                    }
                }
                Triple(repository.save(current.copy(exams = base)), lastSavedId, count)
            }
            applySnapshot(snap, preferredExamId = lastId, notice = "已批量导入 ${exams.size} 场考试（新增 $added 场）")
        }
    }

    // endregion

    // region 应用内更新与操作指引

    fun checkForAppUpdate(silent: Boolean = false) {
        if (state.checkingUpdate) return
        val repo = BuildConfig.GITHUB_REPO.trim()
        if (repo.isBlank()) {
            if (!silent) state = state.copy(notice = "未配置更新仓库地址")
            return
        }
        state = state.copy(checkingUpdate = true, updateError = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { AppUpdater.fetchGithubRelease(repo) }
            }
            result.onSuccess { rel ->
                if (rel != null && rel.isNewerThan(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)) {
                    val ignored = silent && prefs.ignoredUpdateCode >= rel.versionCode && !rel.requiresForceUpdate(BuildConfig.VERSION_CODE)
                    state = state.copy(
                        checkingUpdate = false,
                        availableUpdate = rel,
                        updateDialogOpen = !ignored,
                        updateError = null,
                    )
                } else {
                    state = state.copy(
                        checkingUpdate = false,
                        availableUpdate = null,
                        updateDialogOpen = false,
                        notice = if (silent) state.notice else "当前已是最新版本 v${BuildConfig.VERSION_NAME}",
                    )
                }
            }.onFailure {
                state = state.copy(
                    checkingUpdate = false,
                    notice = if (silent) state.notice else "检查更新失败，请稍后重试",
                )
            }
        }
    }

    fun openUpdateDialog() {
        if (state.availableUpdate != null) {
            state = state.copy(updateDialogOpen = true, updateError = null)
        } else {
            checkForAppUpdate(silent = false)
        }
    }

    fun dismissUpdate() {
        val rel = state.availableUpdate
        if (rel != null && rel.requiresForceUpdate(BuildConfig.VERSION_CODE)) return
        state = state.copy(updateDialogOpen = false, updateError = null)
    }

    fun ignoreUpdateVersion() {
        val rel = state.availableUpdate ?: return
        prefs.ignoredUpdateCode = rel.versionCode
        state = state.copy(updateDialogOpen = false, updateError = null)
    }

    fun downloadAndInstallUpdate() {
        val rel = state.availableUpdate ?: return
        val app = getApplication<Application>()
        val existingPath = state.downloadedApkPath
        if (!existingPath.isNullOrBlank()) {
            val file = java.io.File(existingPath)
            if (file.isFile) {
                runCatching {
                    val started = AppUpdater.launchInstaller(app, file)
                    if (!started) state = state.copy(notice = "请先在系统设置中允许安装未知应用，返回后再次点击安装")
                }.onFailure { e ->
                    state = state.copy(updateError = e.message ?: "唤起安装器失败")
                }
                return
            }
        }
        updateJob?.cancel()
        state = state.copy(downloadProgress = 0.02f, downloadStatus = "正在准备下载…", updateError = null)
        updateJob = viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    AppUpdater.downloadApk(
                        context = app,
                        url = rel.downloadUrl,
                        fileName = rel.fileName,
                        expectedSha256 = rel.sha256,
                        onStatus = { msg -> viewModelScope.launch { state = state.copy(downloadStatus = msg) } },
                        onProgress = { p -> viewModelScope.launch { state = state.copy(downloadProgress = p) } },
                    )
                }
            }
            res.onSuccess { file ->
                state = state.copy(downloadProgress = null, downloadStatus = null, downloadedApkPath = file.absolutePath, updateError = null)
                runCatching {
                    val started = AppUpdater.launchInstaller(app, file)
                    if (!started) state = state.copy(notice = "请先授予「安装未知应用」权限，返回后点「立即安装」")
                }.onFailure { e ->
                    state = state.copy(updateError = e.message ?: "无法打开系统安装器")
                }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                state = state.copy(downloadProgress = null, downloadStatus = null, updateError = e.message ?: "下载失败")
            }
        }
    }

    fun openGuide(mode: GuideMode = GuideMode.FRESH_INSTALL) {
        state = state.copy(guideMode = mode)
    }

    fun dismissGuide() {
        prefs.lastSeenGuideCode = BuildConfig.VERSION_CODE
        state = state.copy(guideMode = null)
    }

    // endregion

    private fun friendlySyncError(error: Exception): String = when (error) {
        is XinJiaoYuException -> error.message ?: "新教育服务返回异常（${error.code}）"
        is PlatformSyncException -> error.message ?: "${error.platform.displayName}返回异常（${error.code}）"
        is IllegalArgumentException -> error.message ?: "输入有误"
        is IOException -> "网络连接失败，请检查网络后重试"
        else -> error.message ?: "同步失败，请稍后重试"
    }
}
