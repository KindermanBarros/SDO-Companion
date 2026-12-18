package com.kinderman.sdo.data.local

import androidx.room.TypeConverter
import com.kinderman.sdo.domain.model.AbilityCostType
import com.kinderman.sdo.domain.model.AbilityDuration
import com.kinderman.sdo.domain.model.AbilityExecution
import com.kinderman.sdo.domain.model.AbilityRange
import com.kinderman.sdo.domain.model.AbilityResistance
import com.kinderman.sdo.domain.model.AbilitySource
import com.kinderman.sdo.domain.model.AbilityTimeUnit
import com.kinderman.sdo.domain.model.ActiveModifier
import com.kinderman.sdo.domain.model.AshPurity
import com.kinderman.sdo.domain.model.AshSource
import com.kinderman.sdo.domain.model.AttributeValue
import com.kinderman.sdo.domain.model.BodyIntegrity
import com.kinderman.sdo.domain.model.BodyState
import com.kinderman.sdo.domain.model.MysticAbility
import com.kinderman.sdo.domain.model.OrganSlot
import com.kinderman.sdo.domain.model.OrganStatus
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.ProgressionRecord
import com.kinderman.sdo.domain.model.ProgressionReward
import com.kinderman.sdo.domain.model.ProgressionRewardType
import com.kinderman.sdo.domain.model.SkillValue
import com.kinderman.sdo.domain.model.defaultAttributes
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val EXT_ROW = "\u001e"
private const val EXT_FIELD = "\u001f"
private const val EXT_BONUS_ROW = "\u001b"
private const val EXT_BONUS_FIELD = "\u001a"

private fun String.extParts() = split(EXT_FIELD)
private fun List<String>.extRow() = joinToString(EXT_FIELD)

class CharacterExtendedConverters {
    private val canonicalJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @TypeConverter fun fieldTimesToString(value: Map<String, Long>): String = Json.encodeToString(value)

    @TypeConverter fun stringToFieldTimes(value: String): Map<String, Long> =
        runCatching { Json.decodeFromString<Map<String, Long>>(value) }.getOrDefault(emptyMap())

    @TypeConverter fun canonicalBodyToString(value: BodyState?): String? =
        value?.let { canonicalJson.encodeToString(BodyState.serializer(), it) }

    @TypeConverter fun stringToCanonicalBody(value: String?): BodyState? = value?.takeIf(String::isNotBlank)
        ?.let { runCatching { canonicalJson.decodeFromString(BodyState.serializer(), it) }.getOrNull() }

    @TypeConverter fun activeModifiersToString(value: List<ActiveModifier>): String =
        canonicalJson.encodeToString(ListSerializer(ActiveModifier.serializer()), value)

    @TypeConverter fun stringToActiveModifiers(value: String): List<ActiveModifier> = value.takeIf(String::isNotBlank)
        ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(ActiveModifier.serializer()), it) }.getOrDefault(emptyList()) }
        .orEmpty()

    @TypeConverter fun progressionToString(value: List<ProgressionRecord>) = value.joinToString(EXT_ROW) { record ->
        listOf(
            record.id,
            record.previousLevel.toString(),
            record.newLevel.toString(),
            record.appliedAt.toString(),
            record.rewards.joinToString(EXT_BONUS_ROW) { reward ->
                listOf(
                    reward.level.toString(),
                    reward.type.name,
                    reward.targetId,
                    reward.catalogEntryId,
                    reward.canonical.toString(),
                ).joinToString(EXT_BONUS_FIELD)
            },
        ).extRow()
    }

    @TypeConverter fun stringToProgression(value: String): List<ProgressionRecord> =
        if (value.isEmpty()) emptyList() else value.split(EXT_ROW).map(::decodeProgressionRow)

    @TypeConverter fun stringsToString(value: List<String>) = value.joinToString(EXT_FIELD)
    @TypeConverter fun stringToStrings(value: String) = if (value.isEmpty()) emptyList() else value.split(EXT_FIELD)

    @TypeConverter fun mapToString(value: Map<String, Int>) =
        value.entries.joinToString(EXT_ROW) { listOf(it.key, it.value.toString()).extRow() }

    @TypeConverter fun stringToMap(value: String) =
        if (value.isEmpty()) emptyMap() else value.split(EXT_ROW).associate { item ->
            item.extParts().let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        }

    @TypeConverter fun attributesToString(value: List<AttributeValue>) = value.joinToString("\u001d") { attribute ->
        listOf(
            attribute.name,
            attribute.acronym,
            attribute.value.toString(),
            attribute.modifier.toString(),
            attribute.skills.joinToString(EXT_ROW) { listOf(it.name, it.value.toString(), it.modifier.toString()).extRow() },
        ).joinToString("\u001c")
    }

    @TypeConverter fun stringToAttributes(value: String) =
        if (value.isEmpty()) defaultAttributes() else value.split("\u001d").map(::decodeAttributeRow)

    @TypeConverter fun organsToString(value: List<OrganStatus>) = value.joinToString(EXT_ROW) {
        listOf(it.id, it.name, it.failures.toString(), it.implant, it.effect, it.slot.name, it.state.name, it.implantInstanceId).extRow()
    }

    @TypeConverter fun stringToOrgans(value: String) =
        if (value.isEmpty()) emptyList() else value.split(EXT_ROW).map(::decodeOrganRow)

    @TypeConverter fun abilitiesToString(value: List<MysticAbility>) = value.joinToString(EXT_ROW) {
        listOf(
            it.id, it.type, it.name, it.cost, it.action, it.range, it.duration, it.effect,
            it.favorite.toString(), it.available.toString(), "catalog-v2", it.category, it.source,
            it.ruleReference, it.catalogEntryId, it.catalogVersion.toString(),
            "canonical-v2", it.canonicalSource.name, it.knowledgeId, it.knowledgeLevel?.toString().orEmpty(),
            it.costType.name, it.costValue.toString(), it.executionType.name, it.rangeType.name,
            it.targetArea, it.durationType.name, it.resistance.name, it.timeValue.toString(), it.timeUnit.name,
            it.ashSource.name, it.ashPurity.name, it.linkedInventoryItemId, it.inscriberId, it.revision.toString(),
            it.inscriberPower.toString(), it.inscriberRunicKnowledge.toString(),
            it.durationValue.toString(), it.durationUnit.name,
        ).extRow()
    }

    @TypeConverter fun stringToAbilities(value: String) =
        if (value.isEmpty()) emptyList() else value.split(EXT_ROW).map { decodeMysticAbilityRow(it.extParts()) }

    @TypeConverter fun personalNotesToString(value: List<PersonalNote>) =
        value.joinToString(EXT_ROW) { listOf(it.id, it.title, it.text).extRow() }

    @TypeConverter fun stringToPersonalNotes(value: String) =
        if (value.isEmpty()) emptyList() else value.split(EXT_ROW).map { row ->
            row.extParts().let { fields ->
                PersonalNote(
                    id = fields.getOrElse(0) { "" },
                    title = fields.getOrElse(1) { "" },
                    text = fields.getOrElse(2) { "" },
                )
            }
        }
}

private fun decodeProgressionRow(encoded: String): ProgressionRecord {
    val fields = encoded.extParts()
    return ProgressionRecord(
        id = fields.getOrElse(0) { "" },
        previousLevel = fields.getOrNull(1)?.toIntOrNull() ?: 1,
        newLevel = fields.getOrNull(2)?.toIntOrNull() ?: 1,
        appliedAt = fields.getOrNull(3)?.toLongOrNull() ?: 0,
        rewards = fields.getOrElse(4) { "" }.split(EXT_BONUS_ROW).filter(String::isNotBlank).map { reward ->
            val parts = reward.split(EXT_BONUS_FIELD)
            ProgressionReward(
                parts.getOrNull(0)?.toIntOrNull() ?: 1,
                runCatching { ProgressionRewardType.valueOf(parts.getOrElse(1) { "" }) }.getOrDefault(ProgressionRewardType.RESOURCE),
                parts.getOrElse(2) { "" },
                parts.getOrElse(3) { "" },
                parts.getOrNull(4)?.toBooleanStrictOrNull() ?: true,
            )
        },
    )
}

private fun decodeAttributeRow(row: String): AttributeValue {
    val fields = row.split("\u001c")
    val skills = fields.getOrNull(4).orEmpty().split(EXT_ROW).filter(String::isNotEmpty).map { skill ->
        skill.extParts().let { SkillValue(it[0], it.getOrNull(1)?.toIntOrNull() ?: 0, it.getOrNull(2)?.toIntOrNull() ?: 0) }
    }
    return AttributeValue(
        fields[0],
        fields.getOrElse(1) { "" },
        fields.getOrNull(2)?.toIntOrNull() ?: 0,
        fields.getOrNull(3)?.toIntOrNull() ?: 0,
        skills,
    )
}

private fun decodeOrganRow(row: String): OrganStatus {
    val p = row.extParts()
    return OrganStatus(
        p[0],
        p.getOrElse(1) { "" },
        p.getOrNull(2)?.toIntOrNull() ?: 0,
        p.getOrElse(3) { "" },
        p.getOrElse(4) { "" },
        runCatching { OrganSlot.valueOf(p.getOrElse(5) { "Other" }) }.getOrDefault(OrganSlot.Other),
        runCatching { BodyIntegrity.valueOf(p.getOrElse(6) { "Intact" }) }.getOrDefault(BodyIntegrity.Intact),
        p.getOrElse(7) { "" },
    )
}

private fun decodeMysticAbilityRow(p: List<String>): MysticAbility {
    val isCatalogV2 = p.getOrNull(10) == "catalog-v2"
    val canonicalTag = p.getOrNull(16).orEmpty()
    val isCanonical = canonicalTag.startsWith("canonical-")
    val isCanonicalV2 = canonicalTag == "canonical-v2"
    return MysticAbility(
        id = p[0],
        type = p.getOrElse(1) { "" },
        name = p.getOrElse(2) { "" },
        cost = p.getOrElse(3) { "" },
        action = p.getOrElse(4) { "" },
        range = p.getOrElse(5) { "" },
        duration = p.getOrElse(6) { "" },
        effect = p.getOrElse(7) { "" },
        favorite = p.extBoolAt(8, false),
        available = p.extBoolAt(9, true),
        category = p.extFlaggedStr(11, isCatalogV2),
        source = p.extFlaggedStr(12, isCatalogV2),
        ruleReference = p.extFlaggedStr(13, isCatalogV2),
        catalogEntryId = p.extFlaggedStr(14, isCatalogV2),
        catalogVersion = p.extFlaggedInt(15, isCatalogV2, 0),
        canonicalSource = p.extEnumAt(17, AbilitySource.NARRATIVE),
        knowledgeId = p.extFlaggedStr(18, isCanonical),
        knowledgeLevel = if (isCanonical) p.getOrNull(19)?.toIntOrNull() else null,
        costType = p.extEnumAt(20, extLegacyCostType(p.getOrElse(3) { "" }, p.getOrElse(1) { "" })),
        costValue = p.extFlaggedIntOrNull(21, isCanonical) ?: extLegacyCostValue(p.getOrElse(3) { "" }),
        executionType = p.extEnumAt(22, extLegacyExecution(p.getOrElse(4) { "" })),
        rangeType = p.extEnumAt(23, extLegacyRange(p.getOrElse(5) { "" })),
        targetArea = p.extFlaggedStr(24, isCanonical),
        durationType = p.extEnumAt(25, extLegacyDuration(p.getOrElse(6) { "" })),
        durationValue = p.extFlaggedInt(36, isCanonicalV2, 0),
        durationUnit = p.extEnumAt(37, AbilityTimeUnit.HOURS),
        resistance = p.extEnumAt(26, AbilityResistance.NONE),
        timeValue = p.extFlaggedInt(27, isCanonical, 0),
        timeUnit = p.extEnumAt(28, AbilityTimeUnit.MINUTES),
        ashSource = p.extEnumAt(29, AshSource.FIRE),
        ashPurity = p.extEnumAt(30, AshPurity.RAW),
        linkedInventoryItemId = p.extFlaggedStr(31, isCanonical),
        inscriberId = p.extFlaggedStr(32, isCanonical),
        revision = p.extFlaggedInt(33, isCanonical, 1),
        inscriberPower = p.extFlaggedInt(34, isCanonical, 0),
        inscriberRunicKnowledge = p.extFlaggedInt(35, isCanonical, 0),
    )
}

private inline fun <reified T : Enum<T>> List<String>.extEnumAt(index: Int, fallback: T): T =
    runCatching { enumValueOf<T>(getOrElse(index) { "" }) }.getOrDefault(fallback)

private fun List<String>.extBoolAt(index: Int, default: Boolean): Boolean =
    getOrNull(index)?.toBooleanStrictOrNull() ?: default

private fun List<String>.extFlaggedStr(index: Int, enabled: Boolean): String =
    if (enabled) getOrElse(index) { "" } else ""

private fun List<String>.extFlaggedInt(index: Int, enabled: Boolean, default: Int): Int =
    if (enabled) getOrNull(index)?.toIntOrNull() ?: default else default

private fun List<String>.extFlaggedIntOrNull(index: Int, enabled: Boolean): Int? =
    if (enabled) getOrNull(index)?.toIntOrNull() else null

private fun extLegacyCostType(cost: String, type: String): AbilityCostType {
    if (type.equals("Cinza", true)) return AbilityCostType.DOSE
    return when {
        cost.contains("arcano", true) || cost.contains("PM", true) -> AbilityCostType.ARCANE
        cost.contains("energia", true) || cost.contains("PE", true) -> AbilityCostType.ENERGY
        cost.contains("destino", true) -> AbilityCostType.DESTINY
        cost.contains("sanidade", true) || cost.contains("PS", true) -> AbilityCostType.SANITY
        cost.contains("vida", true) || cost.contains("PV", true) || cost.contains("HP", true) -> AbilityCostType.LIFE
        else -> AbilityCostType.NONE
    }
}

private fun extLegacyCostValue(cost: String): Int = Regex("\\d+").find(cost)?.value?.toIntOrNull() ?: 0

private fun extLegacyExecution(action: String): AbilityExecution = when {
    action.contains("reação", true) -> AbilityExecution.REACTION
    action.contains("turno", true) -> AbilityExecution.TURN
    action.contains("livre", true) -> AbilityExecution.FREE
    action.contains("passiv", true) -> AbilityExecution.PASSIVE
    action.contains("minuto", true) || action.contains("hora", true) || action.contains("dia", true) -> AbilityExecution.TIME
    else -> AbilityExecution.ACTION
}

private fun extLegacyRange(range: String): AbilityRange = when {
    range.contains("indefin", true) -> AbilityRange.INDEFINITE
    range.contains("pessoal", true) || range.contains("toque", true) -> AbilityRange.PERSONAL
    Regex("(?:9|[1-8])\\s*m", RegexOption.IGNORE_CASE).containsMatchIn(range) -> AbilityRange.SHORT
    Regex("(?:[12]\\d|30)\\s*m", RegexOption.IGNORE_CASE).containsMatchIn(range) -> AbilityRange.MEDIUM
    else -> AbilityRange.LONG
}

private fun extLegacyDuration(duration: String): AbilityDuration = when {
    duration.contains("turno", true) -> AbilityDuration.TURNS
    duration.contains("cena", true) -> AbilityDuration.SCENE
    duration.contains("sessão", true) -> AbilityDuration.SESSION
    duration.contains("instant", true) -> AbilityDuration.INSTANT
    else -> AbilityDuration.TIME
}
