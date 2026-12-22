package cn.gradebook.personal.data

import org.json.JSONArray
import org.json.JSONObject

data class AchievementLevel(
    val key: String,       // bronze | silver | gold | platinum | diamond | king
    val label: String,     // 青铜 | 白银 | 黄金 | 铂金 | 钻石 | 王者
    val min: Int,
    val nextLabel: String? = null,
    val nextMin: Int? = null,
    val pct: Int = 100,
)

data class AchievementItem(
    val id: String,
    val name: String,
    val cat: String,
    val rarity: String,        // common | rare | epic | legend | mythic
    val rarityLabel: String,
    val mode: String,          // permanent | timed
    val desc: String,
    val points: Int,
    val unlocked: Boolean,
    val status: String,        // active | expired | locked
    val hold: Int = 0,
    val best: Int = 0,
    val value: Double = 0.0,
    val goal: Double = 1.0,
    val progress: Int = 0,
    val firstAt: String? = null,
    val expiresAfter: String? = null,
    val starts: Set<Int> = emptySet(),
    val ends: Set<Int> = emptySet(),
) {
    val isActive: Boolean get() = unlocked && status == "active"
    val rarityOrder: Int get() = rarityOrderOf(rarity)
}

data class AchievementArchive(
    val studentId: Int,
    val name: String,
    val points: Int,
    val level: AchievementLevel,
    val unlocked: Int,
    val active: Int,
    val total: Int,
    val items: List<AchievementItem>,
) {
    /** 默认选中价值最高的已解锁成就：优先当前生效（active），再按分值、稀有度、永久/限时排序。 */
    fun highestValueUnlocked(): AchievementItem? = items
        .filter { it.unlocked }
        .sortedWith(
            compareByDescending<AchievementItem> { it.isActive }
                .thenByDescending { it.points }
                .thenByDescending { it.rarityOrder }
                .thenByDescending { it.hold }
                .thenBy { it.name },
        )
        .firstOrNull()

    /** 根据用户手动佩戴选择解析最终佩戴徽章；未选或已失效锁定则回退至最高价值成就。 */
    fun resolveEquipped(selectedId: String?): AchievementItem? {
        if (!selectedId.isNullOrBlank()) {
            val manual = items.find { it.id == selectedId && it.unlocked }
            if (manual != null) return manual
        }
        return highestValueUnlocked()
    }
}

data class ClassAchievementStudent(
    val studentId: Int,
    val name: String,
    val points: Int,
    val level: AchievementLevel,
    val unlocked: Int,
    val active: Int,
    val total: Int,
)

data class ClassAchievementTally(
    val id: String,
    val name: String,
    val cat: String,
    val rarity: String,
    val mode: String,
    val desc: String,
    val unlocked: Int,
    val active: Int,
    val total: Int,
    val rate: Int,
)

data class ClassAchievementOverview(
    val total: Int,
    val students: List<ClassAchievementStudent>,
    val tally: List<ClassAchievementTally>,
)

val ACHIEVEMENT_CATEGORIES = listOf(
    "all" to "全部",
    "unlocked" to "已解锁",
    "academic" to "学业里程碑",
    "subject" to "学科专精",
    "growth" to "进步成长",
    "steady" to "稳定专注",
    "challenge" to "挑战突破",
    "persist" to "坚持积累",
    "special" to "特殊趣味",
)

fun rarityOrderOf(rarity: String): Int = when (rarity) {
    "mythic" -> 4
    "legend" -> 3
    "epic" -> 2
    "rare" -> 1
    else -> 0
}

fun rarityLabelOf(rarity: String): String = when (rarity) {
    "mythic" -> "神话"
    "legend" -> "传说"
    "epic" -> "史诗"
    "rare" -> "稀有"
    else -> "普通"
}

fun rarityPointsOf(rarity: String): Int = when (rarity) {
    "mythic" -> 100
    "legend" -> 60
    "epic" -> 30
    "rare" -> 15
    else -> 5
}

fun categoryLabelOf(cat: String): String = ACHIEVEMENT_CATEGORIES.find { it.first == cat }?.second ?: cat

private fun parseLevel(obj: JSONObject?): AchievementLevel {
    if (obj == null) return AchievementLevel("bronze", "青铜", 0, "白银", 100, 0)
    val nextObj = obj.optJSONObject("next")
    val nextLabel = nextObj?.optString("label")?.ifBlank { null } ?: obj.optString("nextLabel").ifBlank { null }
    val nextMin = nextObj?.numberOrNull("min")?.toInt() ?: obj.numberOrNull("nextMin")?.toInt()
    val pct = obj.numberOrNull("pct")?.toInt() ?: obj.numberOrNull("progress")?.toInt() ?: 100
    return AchievementLevel(
        key = obj.optString("key", "bronze"),
        label = obj.optString("label", "青铜"),
        min = obj.optInt("min", 0),
        nextLabel = nextLabel,
        nextMin = nextMin,
        pct = pct.coerceIn(0, 100),
    )
}

fun parseAchievementArchive(root: JSONObject): AchievementArchive? {
    val obj = root.optJSONObject("archive") ?: root.takeIf { it.has("items") } ?: return null
    val items = obj.optJSONArray("items")?.objects().orEmpty().map { it ->
        val rarity = it.optString("rarity", "common")
        val unlocked = it.optBoolean("unlocked", false)
        val history = it.optJSONArray("hist")?.objects().orEmpty()
        AchievementItem(
            id = it.optString("id"),
            name = it.optString("name"),
            cat = it.optString("cat", "academic"),
            rarity = rarity,
            rarityLabel = it.optString("rarityLabel").ifBlank { rarityLabelOf(rarity) },
            mode = it.optString("mode", "permanent"),
            desc = it.optString("desc"),
            points = it.optInt("points", rarityPointsOf(rarity)),
            unlocked = unlocked,
            status = it.optString("status", if (unlocked) "active" else "locked"),
            hold = it.optInt("hold", 0),
            best = it.optInt("best", 0),
            value = it.numberOrNull("value") ?: 0.0,
            goal = it.numberOrNull("goal") ?: 1.0,
            progress = it.optInt("progress", if (unlocked) 100 else 0).coerceIn(0, 100),
            firstAt = if (it.isNull("firstAt")) null else it.optString("firstAt").ifBlank { null },
            expiresAfter = if (it.isNull("expiresAfter")) null else it.optString("expiresAfter").ifBlank { null },
            starts = history.mapNotNull { h -> h.optInt("start_exam_id").takeIf { id -> id > 0 } }.toSet(),
            ends = history.mapNotNull { h -> h.optInt("end_exam_id").takeIf { id -> id > 0 } }.toSet(),
        )
    }
    return AchievementArchive(
        studentId = obj.optInt("student_id", 0),
        name = obj.optString("name"),
        points = obj.optInt("points", 0),
        level = parseLevel(obj.optJSONObject("level")),
        unlocked = obj.optInt("unlocked", items.count { it.unlocked }),
        active = obj.optInt("active", items.count { it.isActive }),
        total = obj.optInt("total", items.size),
        items = items,
    )
}

fun parseClassAchievements(root: JSONObject): ClassAchievementOverview {
    val students = root.optJSONArray("students")?.objects().orEmpty().map { s ->
        ClassAchievementStudent(
            studentId = s.optInt("student_id"),
            name = s.optString("name"),
            points = s.optInt("points", 0),
            level = parseLevel(s.optJSONObject("level")),
            unlocked = s.optInt("unlocked", 0),
            active = s.optInt("active", 0),
            total = s.optInt("total", 0),
        )
    }
    val tally = root.optJSONArray("tally")?.objects().orEmpty().map { t ->
        ClassAchievementTally(
            id = t.optString("id"),
            name = t.optString("name"),
            cat = t.optString("cat", "academic"),
            rarity = t.optString("rarity", "common"),
            mode = t.optString("mode", "permanent"),
            desc = t.optString("desc"),
            unlocked = t.optInt("unlocked", 0),
            active = t.optInt("active", 0),
            total = t.optInt("total", 0),
            rate = t.optInt("rate", 0),
        )
    }
    return ClassAchievementOverview(
        total = root.optInt("total", tally.size),
        students = students,
        tally = tally,
    )
}
