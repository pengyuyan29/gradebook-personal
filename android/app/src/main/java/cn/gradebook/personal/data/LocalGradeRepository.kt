package cn.gradebook.personal.data

import org.json.JSONObject
import java.io.File
import kotlin.math.round

data class MergeSyncResult(
    val snapshot: PersonalStoreSnapshot,
    val addedCount: Int,
    val updatedCount: Int,
    val preservedManualCount: Int,
)

/**
 * 个人单机版全本地数据仓库：
 * - 原子写盘（.tmp -> 替换 + .bak 滚动备份），断电或异常不丢数据；
 * - 考试小题与答题卡详情独立分文件缓存在 papers/ 目录，避免主 JSON 膨胀；
 * - 支持手动新建/编辑/删除、新教育同步合并（尊重 manualOverride）、全量 JSON 导出与恢复。
 */
class LocalGradeRepository(private val rootDir: File) {
    private val mainFile = File(rootDir, "personal_gradebook_v1.json")
    private val backupFile = File(rootDir, "personal_gradebook_v1.json.bak")
    private val papersDir = File(rootDir, "papers")

    @Synchronized
    fun load(): PersonalStoreSnapshot {
        val target = when {
            mainFile.isFile -> mainFile
            backupFile.isFile -> backupFile
            else -> return PersonalStoreSnapshot()
        }
        return runCatching {
            PersonalStoreSnapshot.fromJson(JSONObject(target.readText(Charsets.UTF_8)))
        }.getOrElse {
            if (target == mainFile && backupFile.isFile) {
                runCatching { PersonalStoreSnapshot.fromJson(JSONObject(backupFile.readText(Charsets.UTF_8))) }
                    .getOrDefault(PersonalStoreSnapshot())
            } else {
                PersonalStoreSnapshot()
            }
        }
    }

    @Synchronized
    fun save(snapshot: PersonalStoreSnapshot): PersonalStoreSnapshot {
        rootDir.mkdirs()
        val stamped = snapshot.copy(updatedAtMs = System.currentTimeMillis())
        val payload = stamped.toJson().toString(2)
        val tmp = File(rootDir, "personal_gradebook_v1.json.tmp")
        tmp.writeText(payload, Charsets.UTF_8)
        if (mainFile.isFile) {
            runCatching { mainFile.copyTo(backupFile, overwrite = true) }
        }
        if (!tmp.renameTo(mainFile)) {
            mainFile.writeText(payload, Charsets.UTF_8)
            tmp.delete()
        }
        return stamped
    }

    @Synchronized
    fun updateProfile(profile: PersonalProfile): PersonalStoreSnapshot {
        val current = load()
        return save(current.copy(profile = profile))
    }

    @Synchronized
    fun upsertExam(exam: StoredExam): Pair<PersonalStoreSnapshot, StoredExam> {
        val current = load()
        val nextId = if (exam.id > 0) exam.id else ((current.exams.maxOfOrNull { it.id } ?: 0) + 1)
        val savedExam = exam.copy(id = nextId)
        val existingIdx = current.exams.indexOfFirst { it.id == nextId }
        val nextExams = current.exams.toMutableList()
        if (existingIdx >= 0) nextExams[existingIdx] = savedExam else nextExams.add(savedExam)
        val saved = save(current.copy(exams = nextExams))
        return saved to savedExam
    }

    @Synchronized
    fun deleteExam(examId: Int): PersonalStoreSnapshot {
        val current = load()
        val nextExams = current.exams.filterNot { it.id == examId }
        deletePaperBundlesForExam(examId)
        return save(current.copy(exams = nextExams))
    }

    /**
     * 将任意查分平台（新教育 / 好分数 / 智学网 / 七天网络）同步下来的考试合并到本地库：
     * - 按 (source, externalId) 精确去重，多平台共存互不覆盖；
     * - 若用户曾对某场同步考试手动补录/修改（manualOverride=true），默认保留手动修改的排名与班均；
     * - 自动清理示例数据（demo）并可选择同步更新个人资料。
     */
    @Synchronized
    fun mergePlatformExams(
        synced: List<StoredExam>,
        profileUpdate: PersonalProfile? = null,
        preserveManualOverrides: Boolean = true,
        clearDemoData: Boolean = true,
    ): MergeSyncResult {
        val current = load()
        val baseExams = if (clearDemoData) current.exams.filterNot { it.source == "demo" } else current.exams
        val mutable = baseExams.toMutableList()
        var nextId = (mutable.maxOfOrNull { it.id } ?: 0) + 1
        var added = 0
        var updated = 0
        var preserved = 0

        synced.forEach { incoming ->
            val idx = if (incoming.externalId.isNotBlank()) {
                mutable.indexOfFirst { it.source == incoming.source && it.externalId == incoming.externalId }
            } else -1
            if (idx < 0) {
                mutable.add(incoming.copy(id = nextId++))
                added++
            } else {
                val old = mutable[idx]
                if (preserveManualOverrides && old.manualOverride) {
                    val mergedSubs = incoming.subjects.map { incSub ->
                        val oldSub = old.subjects.find { it.key == incSub.key }
                        if (oldSub == null) incSub else incSub.copy(
                            score = oldSub.score ?: incSub.score,
                            classAvg = incSub.classAvg ?: oldSub.classAvg,
                            gradeAvg = incSub.gradeAvg ?: oldSub.gradeAvg,
                            classRank = incSub.classRank ?: oldSub.classRank,
                            gradeRank = incSub.gradeRank ?: oldSub.gradeRank,
                            jointRank = incSub.jointRank ?: oldSub.jointRank,
                        )
                    }
                    mutable[idx] = incoming.copy(
                        id = old.id,
                        manualOverride = true,
                        subjects = mergedSubs,
                        totalClassAvg = incoming.totalClassAvg ?: old.totalClassAvg,
                        totalGradeAvg = incoming.totalGradeAvg ?: old.totalGradeAvg,
                        totalClassRank = incoming.totalClassRank ?: old.totalClassRank,
                        totalGradeRank = incoming.totalGradeRank ?: old.totalGradeRank,
                        totalJointRank = incoming.totalJointRank ?: old.totalJointRank,
                        paperCachedSubjects = old.paperCachedSubjects + incoming.paperCachedSubjects,
                    )
                    preserved++
                } else {
                    mutable[idx] = incoming.copy(
                        id = old.id,
                        paperCachedSubjects = old.paperCachedSubjects + incoming.paperCachedSubjects,
                    )
                    updated++
                }
            }
        }

        val mergedProfile = if (profileUpdate != null) {
            current.profile.copy(
                name = profileUpdate.name.ifBlank { current.profile.name },
                school = profileUpdate.school.ifBlank { current.profile.school },
                className = profileUpdate.className.ifBlank { current.profile.className },
                grade = profileUpdate.grade.ifBlank { current.profile.grade },
                studentNo = profileUpdate.studentNo.ifBlank { current.profile.studentNo },
                term = profileUpdate.term.ifBlank { current.profile.term },
            )
        } else current.profile

        val saved = save(current.copy(profile = mergedProfile, exams = mutable))
        return MergeSyncResult(saved, added, updated, preserved)
    }

    @Synchronized
    fun mergeXinJiaoYuExams(
        synced: List<StoredExam>,
        profileUpdate: PersonalProfile? = null,
        preserveManualOverrides: Boolean = true,
        clearDemoData: Boolean = true,
    ): MergeSyncResult = mergePlatformExams(synced, profileUpdate, preserveManualOverrides, clearDemoData)

    @Synchronized
    fun savePaperBundle(bundle: PaperAnswerBundle): PersonalStoreSnapshot {
        papersDir.mkdirs()
        val file = paperFile(bundle.examId, bundle.subjectKey)
        file.writeText(bundle.toJson().toString(), Charsets.UTF_8)
        val current = load()
        val nextExams = current.exams.map { exam ->
            if (exam.id == bundle.examId) {
                exam.copy(paperCachedSubjects = exam.paperCachedSubjects + bundle.subjectKey)
            } else exam
        }
        return save(current.copy(exams = nextExams))
    }

    @Synchronized
    fun loadPaperBundle(examId: Int, subjectKey: String): PaperAnswerBundle? {
        val file = paperFile(examId, subjectKey)
        if (!file.isFile) return null
        return runCatching {
            PaperAnswerBundle.fromJson(JSONObject(file.readText(Charsets.UTF_8)))
        }.getOrNull()
    }

    @Synchronized
    fun exportBackupJson(): String {
        val snap = load()
        val root = snap.toJson()
        val papersObj = JSONObject()
        if (papersDir.isDirectory) {
            papersDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { file ->
                runCatching {
                    val bundle = PaperAnswerBundle.fromJson(JSONObject(file.readText(Charsets.UTF_8)))
                    papersObj.put("${bundle.examId}:${bundle.subjectKey}", bundle.toJson())
                }
            }
        }
        root.put("papers", papersObj)
        return root.toString(2)
    }

    @Synchronized
    fun importBackupJson(rawJson: String, replaceAll: Boolean = true): PersonalStoreSnapshot {
        val obj = JSONObject(rawJson)
        require(obj.has("exams")) { "备份文件格式不正确：缺少 exams 字段" }
        val imported = PersonalStoreSnapshot.fromJson(obj)
        val papersObj = obj.optJSONObject("papers")

        val finalSnapshot = if (replaceAll) {
            clearPapersDir()
            if (papersObj != null) {
                papersDir.mkdirs()
                papersObj.keysList().forEach { k ->
                    papersObj.optJSONObject(k)?.let { bObj ->
                        val bundle = PaperAnswerBundle.fromJson(bObj)
                        paperFile(bundle.examId, bundle.subjectKey).writeText(bundle.toJson().toString(), Charsets.UTF_8)
                    }
                }
            }
            save(imported)
        } else {
            val current = load()
            val merged = current.exams.toMutableList()
            var nextId = (merged.maxOfOrNull { it.id } ?: 0) + 1
            val idMap = mutableMapOf<Int, Int>()
            imported.exams.forEach { ex ->
                val dupIdx = if (ex.externalId.isNotBlank()) {
                    merged.indexOfFirst { it.source == ex.source && it.externalId == ex.externalId }
                } else {
                    merged.indexOfFirst { it.name == ex.name && it.date == ex.date }
                }
                if (dupIdx >= 0) {
                    val targetId = merged[dupIdx].id
                    idMap[ex.id] = targetId
                    merged[dupIdx] = ex.copy(id = targetId)
                } else {
                    val newId = nextId++
                    idMap[ex.id] = newId
                    merged.add(ex.copy(id = newId))
                }
            }
            if (papersObj != null) {
                papersDir.mkdirs()
                papersObj.keysList().forEach { k ->
                    papersObj.optJSONObject(k)?.let { bObj ->
                        val bundle = PaperAnswerBundle.fromJson(bObj)
                        val mappedId = idMap[bundle.examId] ?: bundle.examId
                        val remapped = bundle.copy(examId = mappedId)
                        paperFile(mappedId, remapped.subjectKey).writeText(remapped.toJson().toString(), Charsets.UTF_8)
                    }
                }
            }
            save(current.copy(exams = merged))
        }
        return finalSnapshot
    }

    @Synchronized
    fun clearAllData(): PersonalStoreSnapshot {
        clearPapersDir()
        return save(PersonalStoreSnapshot(profile = load().profile))
    }

    /** 写入一组示例数据，方便首次打开零配置体验全部图表、成就、回顾与小题答题卡界面。 */
    @Synchronized
    fun seedDemoData(): PersonalStoreSnapshot {
        val demoExams = listOf(
            demoExam(
                id = 1, name = "高二上第一次月考", shortName = "一月考", date = "2026-09-26", term = "2026-2027学年上学期",
                scores = mapOf("yw" to 114.0, "sx" to 121.0, "yy" to 126.5, "wl" to 78.0, "hx" to 82.0, "sw" to 85.0, "zz" to 76.0, "ls" to 79.0, "dl" to 81.0),
                avgs = mapOf("yw" to 108.5, "sx" to 109.0, "yy" to 116.0, "wl" to 71.5, "hx" to 76.0, "sw" to 79.0, "zz" to 74.0, "ls" to 75.5, "dl" to 77.0),
                subRanks = mapOf("yw" to 8, "sx" to 6, "yy" to 4, "wl" to 7, "hx" to 5, "sw" to 4, "zz" to 11, "ls" to 9, "dl" to 8),
                classRank = 6, gradeRank = 72,
            ),
            demoExam(
                id = 2, name = "高二上期中联考", shortName = "期中", date = "2026-11-08", term = "2026-2027学年上学期",
                scores = mapOf("yw" to 118.0, "sx" to 132.0, "yy" to 131.0, "wl" to 86.0, "hx" to 88.0, "sw" to 90.0, "zz" to 80.0, "ls" to 82.0, "dl" to 84.0),
                avgs = mapOf("yw" to 110.2, "sx" to 112.5, "yy" to 118.4, "wl" to 73.0, "hx" to 77.8, "sw" to 81.2, "zz" to 75.0, "ls" to 76.0, "dl" to 78.5),
                subRanks = mapOf("yw" to 5, "sx" to 2, "yy" to 2, "wl" to 3, "hx" to 3, "sw" to 2, "zz" to 8, "ls" to 7, "dl" to 6),
                classRank = 3, gradeRank = 38,
            ),
            demoExam(
                id = 3, name = "高二上第二次月考", shortName = "二月考", date = "2026-12-12", term = "2026-2027学年上学期",
                scores = mapOf("yw" to 122.0, "sx" to 138.0, "yy" to 135.5, "wl" to 91.0, "hx" to 90.0, "sw" to 92.0, "zz" to 82.0, "ls" to 85.0, "dl" to 86.0),
                avgs = mapOf("yw" to 111.0, "sx" to 115.0, "yy" to 120.2, "wl" to 75.4, "hx" to 79.1, "sw" to 82.5, "zz" to 76.2, "ls" to 77.4, "dl" to 79.0),
                subRanks = mapOf("yw" to 3, "sx" to 1, "yy" to 1, "wl" to 2, "hx" to 2, "sw" to 1, "zz" to 6, "ls" to 5, "dl" to 4),
                classRank = 1, gradeRank = 16,
            ),
        )
        val snap = save(
            PersonalStoreSnapshot(
                profile = PersonalProfile(
                    name = "林同学（示例）",
                    school = "实验中学",
                    className = "高二(3)班",
                    grade = "高二",
                    studentNo = "20250301",
                    term = "2026-2027学年上学期",
                ),
                exams = demoExams,
            ),
        )
        // 为最近一场数学写入一份演示小题数据，便于直观体验小题详情页
        savePaperBundle(
            PaperAnswerBundle(
                examId = 3,
                subjectKey = "sx",
                subjectName = "数学",
                items = listOf(
                    QuestionAnswerItem("1", 5.0, 5.0, "B", 4.6, 92.0, 88.5, false),
                    QuestionAnswerItem("2", 5.0, 5.0, "C", 4.4, 88.0, 85.0, false),
                    QuestionAnswerItem("8", 0.0, 5.0, "A", 2.8, 56.0, 49.2, false),
                    QuestionAnswerItem("11", 4.0, 6.0, "AC", 3.5, 58.3, 52.1, false),
                    QuestionAnswerItem("17", 13.0, 15.0, "", 10.2, 68.0, 63.4, true),
                    QuestionAnswerItem("19", 14.0, 17.0, "", 7.6, 44.7, 39.8, true),
                ),
            ),
        )
        return load()
    }

    private fun demoExam(
        id: Int,
        name: String,
        shortName: String,
        date: String,
        term: String,
        scores: Map<String, Double>,
        avgs: Map<String, Double>,
        subRanks: Map<String, Int>,
        classRank: Int,
        gradeRank: Int,
    ): StoredExam {
        val subs = STANDARD_SUBJECTS.map { preset ->
            StoredSubjectScore(
                key = preset.key,
                name = preset.name,
                full = preset.defaultFull,
                score = scores[preset.key],
                classAvg = avgs[preset.key],
                classRank = subRanks[preset.key],
            )
        }
        val total = round(subs.sumOf { it.score ?: 0.0 } * 100.0) / 100.0
        val totalAvg = round(subs.sumOf { it.classAvg ?: 0.0 } * 100.0) / 100.0
        return StoredExam(
            id = id,
            name = name,
            shortName = shortName,
            date = date,
            term = term,
            source = "demo",
            subjects = subs,
            totalScore = total,
            totalFull = subs.sumOf { it.full },
            totalClassAvg = totalAvg,
            totalClassRank = classRank,
            totalGradeRank = gradeRank,
        )
    }

    private fun paperFile(examId: Int, subjectKey: String): File {
        val safeKey = subjectKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(papersDir, "exam_${examId}_${safeKey}.json")
    }

    private fun deletePaperBundlesForExam(examId: Int) {
        if (!papersDir.isDirectory) return
        papersDir.listFiles()?.filter { it.name.startsWith("exam_${examId}_") }?.forEach { it.delete() }
    }

    private fun clearPapersDir() {
        if (!papersDir.isDirectory) return
        papersDir.listFiles()?.forEach { it.delete() }
    }
}
