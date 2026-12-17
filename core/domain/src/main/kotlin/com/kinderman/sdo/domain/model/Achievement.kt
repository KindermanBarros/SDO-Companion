package com.kinderman.sdo.domain.model

import kotlinx.serialization.Serializable

enum class AchievementRarity { COMMON, UNCOMMON, RARE, EPIC, LEGENDARY }

@Serializable
data class AchievementIcon(
    val paths: List<String>,
    val viewBox: List<Float> = listOf(0f, 0f, 512f, 512f),
) {
    fun isValid(): Boolean = paths.isNotEmpty() && paths.size <= 64 &&
        paths.sumOf { it.length } <= 24_000 && paths.all { it.isNotBlank() } &&
        viewBox.size == 4 && viewBox.all { it.isFinite() } &&
        viewBox[2] > 0 && viewBox[3] > 0
}

@Serializable
data class Achievement(
    val id: String,
    val name: String,
    val description: String,
    val icon: AchievementIcon,
    val rarity: AchievementRarity = AchievementRarity.COMMON,
    val credit: String = "",
) {
    fun isValid(): Boolean = id.isNotBlank() && id.length <= 128 &&
        name.isNotBlank() && name.length <= 100 &&
        description.isNotBlank() && description.length <= 500 && icon.isValid()
}

@Serializable
data class AchievementAward(val achievementId: String, val awardedBy: String, val awardedAt: Long)

@Serializable
data class CharacterAchievements(
    val custom: List<Achievement> = emptyList(),
    val awards: List<AchievementAward> = emptyList(),
    val featuredId: String? = null,
) {
    fun award(id: String, actorId: String, now: Long): CharacterAchievements {
        require(id.isNotBlank() && actorId.isNotBlank())
        if (awards.any { it.achievementId == id }) return this
        require(awards.size < 200)
        return copy(awards = awards + AchievementAward(id, actorId, now))
    }

    fun feature(id: String?): CharacterAchievements {
        require(id == null || awards.any { it.achievementId == id })
        return copy(featuredId = id)
    }

    fun remove(id: String): CharacterAchievements = copy(
        custom = custom.filterNot { it.id == id },
        awards = awards.filterNot { it.achievementId == id },
        featuredId = featuredId?.takeUnless { it == id },
    )

    fun create(achievement: Achievement): CharacterAchievements {
        require(achievement.isValid() && custom.size < 100)
        require(custom.none { it.id == achievement.id })
        return copy(custom = custom + achievement)
    }
}
