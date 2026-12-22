package cn.gradebook.personal.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * 个人单机版离线成就求值引擎（完整移植自 work/lib/achievement.js 的个人维度口径）：
 * - 涵盖学业里程碑、学科专精、进步成长、稳定专注、挑战突破、坚持积累、特殊趣味共 69 枚成就；
 * - 完全在本地离线实时计算，支持永久成就（permanent）与限时称号（timed，有效期至下一次考试）；
 * - 单科班名次与总分班排/年排直接读取新教育同步或用户手动录入的数据。
 */
object PersonalAchievementEngine {
    private data class RarityMeta(val key: String, val label: String, val points: Int)
    private data class LevelMeta(val key: String, val label: String, val min: Int)
    private data class EvalOutcome(val hits: List<Int> = emptyList(), val done: Boolean = false, val value: Double = 0.0, val goal: Double = 1.0)
    private data class Segment(val from: Int, val to: Int, val count: Int)
    private data class AchDef(
        val id: String,
        val name: String,
        val cat: String,
        val rarity: String,
        val mode: String, // permanent | timed
        val desc: String,
        val goal: Double = 1.0,
        val eval: (EvalCtx) -> EvalOutcome,
    )

    private val rarities = mapOf(
        "common" to RarityMeta("common", "普通", 5),
        "rare" to RarityMeta("rare", "稀有", 15),
        "epic" to RarityMeta("epic", "史诗", 30),
        "legend" to RarityMeta("legend", "传说", 60),
        "mythic" to RarityMeta("mythic", "神话", 100),
    )

    private val levels = listOf(
        LevelMeta("bronze", "青铜", 0),
        LevelMeta("silver", "白银", 100),
        LevelMeta("gold", "黄金", 250),
        LevelMeta("platinum", "铂金", 500),
        LevelMeta("diamond", "钻石", 800),
        LevelMeta("king", "王者", 1200),
    )

    private val subjOrder = listOf(
        "yw" to "语文", "sx" to "数学", "yy" to "英语",
        "wl" to "物理", "hx" to "化学", "sw" to "生物",
        "zz" to "政治", "ls" to "历史", "dl" to "地理",
    )

    private class EvalCtx(val dataset: Dataset, val student: Student) {
        val exs: List<Exam> = dataset.exams
        val examMap: Map<Int, Exam> = exs.associateBy { it.id }
        fun rec(eid: Int): Record? = student.records[eid]
        val participated: List<Exam> = exs.filter { rec(it.id) != null }
        /** 跨场总分/总排名横向成就仅在全考（≥6 科）间计算；若尚无全考则回退全部考试。 */
        val fullParticipated: List<Exam> = participated.filter { it.isFullExam() }.ifEmpty { participated }

        fun total(eid: Int): Double? = rec(eid)?.total?.value?.takeIf { it.isFinite() }
        fun rate(eid: Int): Double? {
            val e = examMap[eid] ?: return null
            val t = total(eid) ?: return null
            return if (e.full > 0) t / e.full * 100.0 else null
        }
        fun cr(eid: Int): Int? = rec(eid)?.total?.classRank?.takeIf { it > 0 }
        fun gr(eid: Int): Int? = rec(eid)?.total?.gradeRank?.takeIf { it > 0 }
        fun subjVal(eid: Int, key: String): Double? = rec(eid)?.subs?.get(key)?.value?.takeIf { it.isFinite() }
        fun subjFull(eid: Int, key: String): Double? = examMap[eid]?.subjects?.find { it.key == key }?.full?.takeIf { it > 0 }
        fun subjRate(eid: Int, key: String): Double? {
            val v = subjVal(eid, key) ?: return null
            val f = subjFull(eid, key) ?: return null
            return v / f * 100.0
        }
        fun subjRank(eid: Int, key: String): Int? = rec(eid)?.subs?.get(key)?.classRank?.takeIf { it > 0 }
        fun ekeys(eid: Int): List<String> = examMap[eid]?.subjects?.map { it.key }.orEmpty()
    }

    private fun segmentsOf(flags: List<Boolean>): List<Segment> {
        val segs = mutableListOf<Segment>()
        var i = 0
        while (i < flags.size) {
            if (!flags[i]) { i++; continue }
            var j = i
            while (j + 1 < flags.size && flags[j + 1]) j++
            segs.add(Segment(i, j, j - i + 1))
            i = j + 1
        }
        return segs
    }

    private fun levelOf(points: Int): AchievementLevel {
        var cur = levels.first()
        for (l in levels) if (points >= l.min) cur = l
        val idx = levels.indexOf(cur)
        val next = levels.getOrNull(idx + 1)
        val pct = if (next != null) min(100, round((points - cur.min).toDouble() / (next.min - cur.min) * 100.0).toInt()) else 100
        return AchievementLevel(cur.key, cur.label, cur.min, next?.label, next?.min, pct)
    }

    private fun rankSteps(ctx: EvalCtx): List<Triple<Exam, Int, Int>> {
        val arr = ctx.fullParticipated.map { it to ctx.cr(it.id) }
        val out = mutableListOf<Triple<Exam, Int, Int>>()
        for (i in 1 until arr.size) {
            val prev = arr[i - 1].second
            val cur = arr[i].second
            if (prev != null && cur != null) out.add(Triple(arr[i].first, prev, cur))
        }
        return out
    }

    private val definitions: List<AchDef> = buildList {
        // ---- A. 学业里程碑 ----
        add(AchDef("first_exam", "首战告捷", "academic", "common", "permanent", "完成第 1 场考试", 1.0) { ctx ->
            EvalOutcome(done = ctx.participated.isNotEmpty(), value = min(ctx.participated.size, 1).toDouble(), goal = 1.0)
        })
        add(AchDef("full_attend", "全员到齐", "academic", "common", "permanent", "某场考试的所考科目全部参加", 1.0) { ctx ->
            val h = ctx.participated.filter { e -> val ks = ctx.ekeys(e.id); ks.isNotEmpty() && ks.all { ctx.subjVal(e.id, it) != null } }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("rank3", "班级第三", "academic", "rare", "timed", "全考总分班级第 3 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.cr(it.id) == 3 }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("rank2", "班级第二", "academic", "epic", "timed", "全考总分班级第 2 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.cr(it.id) == 2 }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("rank1", "班级第一", "academic", "legend", "timed", "全考总分班级第 1 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.cr(it.id) == 1 }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("g300", "年级前三百", "academic", "common", "timed", "全考总分年级前 300 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.gr(it.id)?.let { g -> g <= 300 } == true }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("g100", "年级前百", "academic", "rare", "timed", "全考总分年级前 100 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.gr(it.id)?.let { g -> g <= 100 } == true }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("g50", "年级前五十", "academic", "epic", "timed", "全考总分年级前 50 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.gr(it.id)?.let { g -> g <= 50 } == true }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("g10", "年级前十", "academic", "legend", "timed", "全考总分年级前 10 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.gr(it.id)?.let { g -> g <= 10 } == true }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("g1", "年级第一", "academic", "mythic", "timed", "全考总分年级第 1 名", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.gr(it.id) == 1 }; EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
        })
        add(AchDef("perfect", "满分传奇", "academic", "mythic", "permanent", "任一单科考到该科满分", 1.0) { ctx ->
            val h = ctx.participated.filter { e ->
                ctx.ekeys(e.id).any { k ->
                    val v = ctx.subjVal(e.id, k); val f = ctx.subjFull(e.id, k)
                    v != null && f != null && v >= f - 1e-6
                }
            }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })

        // ---- B. 学科专精（九科 × 班级前三 + 九科达人 + 五科全能） ----
        subjOrder.forEach { (k, nm) ->
            listOf(Triple(1, "epic", "第一"), Triple(2, "rare", "第二"), Triple(3, "common", "第三")).forEach { (r, rar, cn) ->
                add(AchDef("subj_${k}_r$r", "${nm}班级$cn", "subject", rar, "timed", "${nm}单科班级第 $r 名", 1.0) { ctx ->
                    val h = ctx.participated.filter { ctx.subjRank(it.id, k) == r }
                    EvalOutcome(h.map { it.id }, value = h.size.toDouble(), goal = 1.0)
                })
            }
        }
        subjOrder.forEach { (k, nm) ->
            add(AchDef("subj_${k}_star", "${nm}达人", "subject", "rare", "permanent", "${nm}单科得分率 ≥ 90%", 1.0) { ctx ->
                val h = ctx.participated.filter { ctx.subjRate(it.id, k)?.let { r -> r >= 90.0 } == true }
                EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
            })
        }
        add(AchDef("five_strong", "五科全能", "subject", "epic", "permanent", "同一场考试中 ≥5 个科目得分率 ≥ 85%", 1.0) { ctx ->
            val h = ctx.participated.filter { e ->
                ctx.ekeys(e.id).count { k -> ctx.subjRate(e.id, k)?.let { r -> r >= 85.0 } == true } >= 5
            }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })

        // ---- C. 进步成长 ----
        add(AchDef("up10", "进步之星", "growth", "common", "permanent", "单场班名次较上一场前进 ≥10 名", 1.0) { ctx ->
            val h = rankSteps(ctx).filter { it.second - it.third >= 10 }.map { it.first.id }
            EvalOutcome(h, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("up30", "逆袭大师", "growth", "epic", "permanent", "单场班名次较上一场前进 ≥30 名", 1.0) { ctx ->
            val h = rankSteps(ctx).filter { it.second - it.third >= 30 }.map { it.first.id }
            EvalOutcome(h, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("up2", "节节攀升", "growth", "rare", "permanent", "连续 3 场全考班名次逐场上升", 3.0) { ctx ->
            val arr = ctx.fullParticipated.map { ctx.cr(it.id) }
            val hit = mutableListOf<Int>()
            var best = 0
            for (i in 1 until arr.size) {
                val cur = arr[i]; val prev = arr[i - 1]
                if (cur == null || prev == null || cur >= prev) continue
                var chain = 2
                var j = i
                while (j - 1 >= 1) {
                    val a = arr[j - 1]; val b = arr[j - 2]
                    if (a != null && b != null && a < b) { chain++; j-- } else break
                }
                best = max(best, chain)
                if (chain >= 3) hit.add(ctx.fullParticipated[i].id)
            }
            EvalOutcome(hit, done = best >= 3, value = best.toDouble(), goal = 3.0)
        })
        add(AchDef("up3", "步步高升", "growth", "rare", "permanent", "连续 3 场全考总分得分率上升", 3.0) { ctx ->
            val arr = ctx.fullParticipated.map { ctx.rate(it.id) }
            val hit = mutableListOf<Int>()
            var best = 0
            for (i in 1 until arr.size) {
                val cur = arr[i]; val prev = arr[i - 1]
                if (cur == null || prev == null || cur <= prev) continue
                var chain = 2
                var j = i
                while (j - 1 >= 1) {
                    val a = arr[j - 1]; val b = arr[j - 2]
                    if (a != null && b != null && a > b) { chain++; j-- } else break
                }
                best = max(best, chain)
                if (chain >= 3) hit.add(ctx.fullParticipated[i].id)
            }
            EvalOutcome(hit, done = hit.isNotEmpty(), value = min(best, 3).toDouble(), goal = 3.0)
        })

        // ---- D. 稳定专注 ----
        add(AchDef("attend_all", "全勤王", "steady", "common", "permanent", "已记录的全部考试场次均参加", 1.0) { ctx ->
            val done = ctx.exs.isNotEmpty() && ctx.participated.size == ctx.exs.size
            EvalOutcome(done = done, value = ctx.participated.size.toDouble(), goal = max(1, ctx.exs.size).toDouble())
        })
        add(AchDef("iron", "铁人", "steady", "rare", "permanent", "连续 5 场考试全部参加", 5.0) { ctx ->
            val best = segmentsOf(ctx.exs.map { ctx.rec(it.id) != null }).maxOfOrNull { it.count } ?: 0
            EvalOutcome(done = best >= 5, value = best.toDouble(), goal = 5.0)
        })
        add(AchDef("steady3", "稳定输出", "steady", "rare", "permanent", "连续 3 场全考总分得分率波动 ≤ 5%", 3.0) { ctx ->
            val arr = ctx.fullParticipated.map { ctx.rate(it.id) }
            var best = 0
            for (i in 2 until arr.size) {
                val w = listOf(arr[i - 2], arr[i - 1], arr[i])
                if (w.all { it != null }) {
                    val nums = w.filterNotNull()
                    if (nums.max() - nums.min() <= 5.0) best = 3
                }
            }
            EvalOutcome(done = best >= 3, value = best.toDouble(), goal = 3.0)
        })
        add(AchDef("excel3", "优秀常客", "steady", "epic", "permanent", "累计 ≥3 场全考总分得分率 ≥ 80%", 3.0) { ctx ->
            val n = ctx.fullParticipated.count { ctx.rate(it.id)?.let { r -> r >= 80.0 } == true }
            EvalOutcome(done = n >= 3, value = n.toDouble(), goal = 3.0)
        })
        add(AchDef("never_drop", "从不掉队", "steady", "epic", "permanent", "所有参加全考的总分得分率均 ≥ 60%", 2.0) { ctx ->
            val rates = ctx.fullParticipated.mapNotNull { ctx.rate(it.id) }
            val done = rates.size >= 2 && rates.all { it >= 60.0 }
            EvalOutcome(done = done, value = rates.count { it >= 60.0 }.toDouble(), goal = max(2, rates.size).toDouble())
        })

        // ---- E. 挑战突破 ----
        add(AchDef("all80", "单场全优", "challenge", "rare", "permanent", "单场全考所有科目得分率 ≥ 80%", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { e -> val ks = ctx.ekeys(e.id); ks.isNotEmpty() && ks.all { ctx.subjRate(e.id, it)?.let { r -> r >= 80.0 } == true } }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("all70", "稳如磐石", "challenge", "epic", "permanent", "单场全考所有科目得分率 ≥ 70%", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { e -> val ks = ctx.ekeys(e.id); ks.size >= 2 && ks.all { ctx.subjRate(e.id, it)?.let { r -> r >= 70.0 } == true } }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("top3x5", "稳居前列", "challenge", "epic", "permanent", "累计 5 场全考班名次进入前三", 5.0) { ctx ->
            val n = ctx.fullParticipated.count { ctx.cr(it.id)?.let { r -> r <= 3 } == true }
            EvalOutcome(done = n >= 5, value = n.toDouble(), goal = 5.0)
        })
        add(AchDef("double_full", "双科满分", "challenge", "legend", "permanent", "同一场考试 ≥2 个科目考到满分", 1.0) { ctx ->
            val h = ctx.participated.filter { e ->
                ctx.ekeys(e.id).count { k ->
                    val v = ctx.subjVal(e.id, k); val f = ctx.subjFull(e.id, k)
                    v != null && f != null && v >= f - 1e-6
                } >= 2
            }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("rate95", "百尺竿头", "challenge", "legend", "permanent", "单场全考总分得分率 ≥ 95%", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { ctx.rate(it.id)?.let { r -> r >= 95.0 } == true }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
        add(AchDef("perfect_all", "完美主义", "challenge", "mythic", "permanent", "单场全考所有科目得分率 ≥ 90%", 1.0) { ctx ->
            val h = ctx.fullParticipated.filter { e -> val ks = ctx.ekeys(e.id); ks.size >= 2 && ks.all { ctx.subjRate(e.id, it)?.let { r -> r >= 90.0 } == true } }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })

        // ---- F. 坚持积累 ----
        add(AchDef("n5", "参战五场", "persist", "common", "permanent", "累计参加 5 场考试", 5.0) { ctx ->
            EvalOutcome(done = ctx.participated.size >= 5, value = ctx.participated.size.toDouble(), goal = 5.0)
        })
        add(AchDef("n10", "参战十场", "persist", "rare", "permanent", "累计参加 10 场考试", 10.0) { ctx ->
            EvalOutcome(done = ctx.participated.size >= 10, value = ctx.participated.size.toDouble(), goal = 10.0)
        })
        add(AchDef("n20", "沙场老将", "persist", "epic", "permanent", "累计参加 20 场考试", 20.0) { ctx ->
            EvalOutcome(done = ctx.participated.size >= 20, value = ctx.participated.size.toDouble(), goal = 20.0)
        })
        add(AchDef("term_full", "学期全勤", "persist", "rare", "permanent", "某一学期内的全部考试均参加", 1.0) { ctx ->
            val byTerm = ctx.exs.filter { it.term.isNotBlank() }.groupBy { it.term }
            val hit = byTerm.values.any { list -> list.size >= 2 && list.all { ctx.rec(it.id) != null } }
            EvalOutcome(done = hit, value = if (hit) 1.0 else 0.0, goal = 1.0)
        })

        // ---- H. 特殊趣味 ----
        add(AchDef("nine_all", "九科齐发", "special", "rare", "permanent", "单场考试 9 个科目全部有成绩", 1.0) { ctx ->
            val h = ctx.participated.filter { e -> val ks = ctx.ekeys(e.id); ks.size >= 9 && ks.all { ctx.subjVal(e.id, it) != null } }
            EvalOutcome(h.map { it.id }, value = if (h.isNotEmpty()) 1.0 else 0.0, goal = 1.0)
        })
    }

    fun evaluate(dataset: Dataset): AchievementArchive {
        val student = dataset.students.firstOrNull() ?: return AchievementArchive(
            studentId = 1,
            name = dataset.user.name,
            points = 0,
            level = levelOf(0),
            unlocked = 0,
            active = 0,
            total = definitions.size,
            items = emptyList(),
        )
        val ctx = EvalCtx(dataset, student)
        val items = definitions.map { def ->
            val r = runCatching { def.eval(ctx) }.getOrDefault(EvalOutcome(goal = def.goal))
            val hits = r.hits
            val unlocked = hits.isNotEmpty() || r.done
            var status = "locked"
            var hold = 0
            var best = 0
            var firstAt: String? = null
            var expiresAfter: String? = null
            val starts = mutableSetOf<Int>()
            val ends = mutableSetOf<Int>()

            if (unlocked) {
                if (def.mode == "timed") {
                    // 总分限时称号只在全考序列中计算连续保持与过期；单科限时称号在考过该科的场次中计算
                    val timedPool = if (def.cat == "academic") ctx.fullParticipated else ctx.participated
                    val hitSet = hits.toSet()
                    val flags = timedPool.map { it.id in hitSet }
                    val segs = segmentsOf(flags)
                    best = segs.maxOfOrNull { it.count } ?: 0
                    val lastSeg = segs.lastOrNull()
                    val active = lastSeg != null && lastSeg.to == flags.lastIndex
                    hold = if (active) lastSeg!!.count else 0
                    status = if (active) "active" else "expired"
                    segs.forEach { seg ->
                        starts.add(timedPool[seg.from].id)
                        ends.add(timedPool[seg.to].id)
                    }
                    val lastHitId = hits.lastOrNull()
                    val lastHitIdx = timedPool.indexOfFirst { it.id == lastHitId }
                    val after = if (lastHitIdx >= 0) timedPool.getOrNull(lastHitIdx + 1) else null
                    expiresAfter = after?.name ?: "下一次全考"
                    if (active) best = max(best, hold)
                } else {
                    status = "active"
                    best = hits.size
                    if (hits.isNotEmpty()) {
                        starts.add(hits.first())
                        ends.add(hits.last())
                    }
                }
                firstAt = hits.firstOrNull()?.let { ctx.examMap[it]?.date?.takeIf(String::isNotBlank) }
            }
            val rar = rarities.getValue(def.rarity)
            val goal = if (r.goal > 0) r.goal else def.goal
            val rawVal = if (unlocked && def.mode == "timed") best.toDouble() else r.value
            val roundedVal = round(rawVal * 10.0) / 10.0
            val progress = if (goal > 0) min(100, round(r.value / goal * 100.0).toInt()) else if (unlocked) 100 else 0
            AchievementItem(
                id = def.id,
                name = def.name,
                cat = def.cat,
                rarity = def.rarity,
                rarityLabel = rar.label,
                mode = def.mode,
                desc = def.desc,
                points = rar.points,
                unlocked = unlocked,
                status = status,
                hold = hold,
                best = best,
                value = roundedVal,
                goal = goal,
                progress = progress,
                firstAt = firstAt,
                expiresAfter = expiresAfter,
                starts = starts,
                ends = ends,
            )
        }
        val unlockedItems = items.filter { it.unlocked }
        val activeItems = unlockedItems.filter { it.isActive }
        val points = activeItems.sumOf { it.points }
        return AchievementArchive(
            studentId = student.id,
            name = student.name,
            points = points,
            level = levelOf(points),
            unlocked = unlockedItems.size,
            active = activeItems.size,
            total = items.size,
            items = items,
        )
    }
}
