package com.kinderman.sdo.domain.model

import java.text.Normalizer
import java.util.Locale

/** Quick multi-region presets shared by item creation and body equipment pickers. */
enum class EquipmentRegionPreset(
    val label: String,
    val slots: List<BodyRegionSlot>,
) {
    BOTH_ARMS("Ambos os braços", listOf(BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight)),
    BOTH_HANDS("Ambas as mãos", listOf(BodyRegionSlot.HandLeft, BodyRegionSlot.HandRight)),
    BOTH_LEGS("Ambas as pernas", listOf(BodyRegionSlot.LegLeft, BodyRegionSlot.LegRight)),
    BOTH_FEET("Ambos os pés", listOf(BodyRegionSlot.FootLeft, BodyRegionSlot.FootRight)),
    FULL_BODY("Corpo inteiro", BodyRegionSlot.entries.toList()),
}

object EquipmentRegions {
    val HAND_SLOTS: List<BodyRegionSlot> = listOf(BodyRegionSlot.HandLeft, BodyRegionSlot.HandRight)
    val BACK_SLOT: BodyRegionSlot = BodyRegionSlot.Torso

    private val exactSlotMap: Map<String, BodyRegionSlot> = BodyRegionSlot.entries.associateBy { normalizeToken(it.label) }

    private val pluralTokenSlots: Map<String, List<BodyRegionSlot>> = mapOf(
        "cabeca" to listOf(BodyRegionSlot.Head),
        "torso" to listOf(BodyRegionSlot.Torso),
        "peito" to listOf(BodyRegionSlot.Torso),
        "peitoral" to listOf(BodyRegionSlot.Torso),
        "costas" to listOf(BodyRegionSlot.Torso),
        "ombro" to listOf(BodyRegionSlot.Torso, BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight),
        "ombros" to listOf(BodyRegionSlot.Torso, BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight),
        "braco" to listOf(BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight),
        "bracos" to listOf(BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight),
        "mao" to listOf(BodyRegionSlot.HandLeft, BodyRegionSlot.HandRight),
        "maos" to listOf(BodyRegionSlot.HandLeft, BodyRegionSlot.HandRight),
        "perna" to listOf(BodyRegionSlot.LegLeft, BodyRegionSlot.LegRight),
        "pernas" to listOf(BodyRegionSlot.LegLeft, BodyRegionSlot.LegRight),
        "pe" to listOf(BodyRegionSlot.FootLeft, BodyRegionSlot.FootRight),
        "pes" to listOf(BodyRegionSlot.FootLeft, BodyRegionSlot.FootRight),
    )

    private val wordRegex = Regex("\\b[a-z]+\\b")

    private val fullBodyKeywords = setOf("corpo", "todos", "todas")

    /** Parses a free-text legacy region label into canonical [BodyRegionSlot] entries without substring false positives. */
    fun parseLegacyRegionText(raw: String): List<BodyRegionSlot> {
        val normalized = normalizeToken(raw)
        if (normalized.isEmpty()) return emptyList()
        if (normalized in fullBodyKeywords || normalized.contains("corpo inteiro")) {
            return BodyRegionSlot.entries.toList()
        }
        val matched = linkedSetOf<BodyRegionSlot>()
        exactSlotMap.forEach { (label, slot) ->
            if (containsPhrase(normalized, label)) matched += slot
        }
        val remaining = exactSlotMap.keys.fold(normalized) { acc, label ->
            if (containsPhrase(acc, label)) acc.replace(Regex("\\b${Regex.escape(label)}\\b"), " ") else acc
        }
        wordRegex.findAll(remaining).forEach { match ->
            pluralTokenSlots[match.value]?.let(matched::addAll)
        }
        return BodyRegionSlot.entries.filter(matched::contains)
    }

    /** Formats a set of [BodyRegionSlot] values into a compact, readable Portuguese label. */
    fun formatSlots(slots: Collection<BodyRegionSlot>): String {
        val ordered = BodyRegionSlot.entries.filter(slots::contains)
        if (ordered.isEmpty()) return ""
        if (ordered.size == BodyRegionSlot.entries.size) return "Corpo inteiro"
        val remaining = ordered.toMutableSet()
        val parts = mutableListOf<String>()
        listOf(
            EquipmentRegionPreset.BOTH_ARMS to "Braços",
            EquipmentRegionPreset.BOTH_HANDS to "Mãos",
            EquipmentRegionPreset.BOTH_LEGS to "Pernas",
            EquipmentRegionPreset.BOTH_FEET to "Pés",
        ).forEach { (preset, compactLabel) ->
            if (remaining.containsAll(preset.slots)) {
                parts += compactLabel
                remaining.removeAll(preset.slots.toSet())
            }
        }
        BodyRegionSlot.entries.filter(remaining::contains).forEach { parts += it.label }
        return parts.joinToString(", ")
    }

    private fun containsPhrase(text: String, phrase: String): Boolean =
        Regex("\\b${Regex.escape(phrase)}\\b").containsMatchIn(text)

    private fun normalizeToken(value: String): String =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
}

/** Resolves the canonical body regions an item can be worn on, preferring typed [InventoryItem.targetRegions]. */
fun InventoryItem.resolvedTargetRegions(): List<BodyRegionSlot> {
    if (targetRegions.isNotEmpty()) return BodyRegionSlot.entries.filter(targetRegions::contains)
    val parsed = EquipmentRegions.parseLegacyRegionText(region)
    if (parsed.isNotEmpty()) return parsed
    val caps = resolvedCategory().canonical.capabilities
    return when {
        caps.isContainer || backpackCapacity > 0 -> listOf(EquipmentRegions.BACK_SLOT)
        caps.canWearOnBack -> listOf(EquipmentRegions.BACK_SLOT)
        else -> emptyList()
    }
}

/** Checks whether this item can be worn on [slot]. Shields can always be slung on the back (Torso) even if region text mentions hand/arm. */
fun InventoryItem.matchesRegionSlot(slot: BodyRegionSlot): Boolean {
    val caps = resolvedCategory().canonical.capabilities
    if (caps.canWearOnBack && slot == EquipmentRegions.BACK_SLOT) return true
    val targets = resolvedTargetRegions()
    return slot in targets
}

fun InventoryItem.matchesRegion(bodyRegionName: String): Boolean {
    val slot = BodyRegionSlot.fromName(bodyRegionName) ?: return false
    return matchesRegionSlot(slot)
}
