package com.kinderman.sdo.domain.model

import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.Serializable

/** Top-level inventory and filter groupings shared by the character sheet, creation wizard, and catalog pickers. */
@Serializable
enum class InventorySectionGroup(val label: String) {
    WEAPONS("Armas"),
    ARMOR("Armaduras"),
    ITEMS("Itens"),
}

/** Exclusive body-region slot class enforced when wearing equipment on a region. */
enum class ExclusiveRegionSlot {
    NONE,
    ARMOR,
    ACCESSORY,
}

/** Declarative capability descriptor for a canonical item category (OCP). */
data class ItemCategoryCapabilities(
    val canWield: Boolean = false,
    val canWearOnBody: Boolean = false,
    val canWearOnBack: Boolean = false,
    val isContainer: Boolean = false,
    val isStackable: Boolean = false,
    val exclusiveRegionSlot: ExclusiveRegionSlot = ExclusiveRegionSlot.NONE,
    val supportsCombatStats: Boolean = false,
    val supportsProtectionStats: Boolean = false,
    val supportsDurability: Boolean = true,
)

/** Canonical item categories covering weapons, protections, general equipment, legacy, missing, and custom values. */
@Serializable
enum class CanonicalItemCategory(
    val canonicalLabel: String,
    val sectionGroup: InventorySectionGroup,
    val capabilities: ItemCategoryCapabilities = ItemCategoryCapabilities(),
) {
    SHORT_WEAPON("Arma curta", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    MEDIUM_WEAPON("Arma média", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    LARGE_WEAPON("Arma grande", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    POLEARM("Arma de haste", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    BOW_OR_CROSSBOW("Arco ou besta", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    STEAM_WEAPON("Arma de vapor", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    TESLA_WEAPON("Arma de Tesla", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    SPECIAL_WEAPON("Arma especial", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),
    GENERIC_WEAPON("Arma", InventorySectionGroup.WEAPONS, ItemCategoryCapabilities(canWield = true, supportsCombatStats = true)),

    ARMOR(
        "Armadura",
        InventorySectionGroup.ARMOR,
        ItemCategoryCapabilities(
            canWearOnBody = true,
            exclusiveRegionSlot = ExclusiveRegionSlot.ARMOR,
            supportsProtectionStats = true,
        ),
    ),
    SHIELD(
        "Escudo",
        InventorySectionGroup.ARMOR,
        ItemCategoryCapabilities(
            canWield = true,
            canWearOnBody = true,
            canWearOnBack = true,
            supportsProtectionStats = true,
        ),
    ),
    ACCESSORY(
        "Acessório",
        InventorySectionGroup.ARMOR,
        ItemCategoryCapabilities(
            canWearOnBody = true,
            exclusiveRegionSlot = ExclusiveRegionSlot.ACCESSORY,
            supportsProtectionStats = true,
        ),
    ),

    AMMUNITION("Munição", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true, supportsDurability = false)),
    CONSUMABLE("Consumível", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true, supportsDurability = false)),
    ARCANE_CONSUMABLE("Consumível arcano", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true, supportsDurability = false)),
    TOOL("Ferramenta", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(canWield = true)),
    CONTAINER(
        "Recipiente de Carga",
        InventorySectionGroup.ITEMS,
        ItemCategoryCapabilities(canWearOnBody = true, canWearOnBack = true, isContainer = true),
    ),
    ARCANE_COMPONENT("Componente arcano", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true)),
    GEM("Gema", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true)),
    TECHNOLOGY("Tecnologia", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(canWearOnBody = true)),
    RELIC("Relíquia do Antes-Véu", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(canWield = true, canWearOnBody = true)),
    MATERIAL("Material", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true, supportsDurability = false)),
    ENHANCEMENT("Aprimoramento", InventorySectionGroup.ITEMS, ItemCategoryCapabilities()),
    ASH("Cinza", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(isStackable = true, supportsDurability = false)),
    GENERAL_ITEM("Item", InventorySectionGroup.ITEMS, ItemCategoryCapabilities()),
    LEGACY_NARRATIVE("Narrativo (legado)", InventorySectionGroup.ITEMS, ItemCategoryCapabilities(supportsDurability = false)),
    UNCATEGORIZED("Sem categoria", InventorySectionGroup.ITEMS, ItemCategoryCapabilities()),
    UNKNOWN("Outra categoria", InventorySectionGroup.ITEMS, ItemCategoryCapabilities()),
}

data class ResolvedItemCategory(
    val canonical: CanonicalItemCategory,
    val displayLabel: String,
    val filterKey: String,
) {
    val sectionGroup: InventorySectionGroup get() = canonical.sectionGroup
}

object ItemCategoryMapper {
    private val knownWeaponBaseIds = setOf(
        "faca", "adaga", "punhal", "espada_curta", "machadinha", "porrete", "soqueira", "chicote",
        "espada_longa", "sabre", "machado_de_batalha", "maca", "martelo_de_guerra", "florete", "clava",
        "montante", "machado_grande", "malho", "espada_bastarda", "foice_pesada",
        "lanca", "alabarda", "pique", "glaive", "tridente", "bastao",
        "arco_curto", "arco_longo", "arco_composto", "lancadora", "besta_leve", "besta_pesada",
        "pistola_a_vapor", "rifle_a_vapor", "escopeta_a_vapor", "canhao_portatil_a_vapor",
        "pistola_de_tesla", "rifle_de_tesla", "bobina_portatil_de_tesla", "lanca_de_arco_voltaico",
        "rede", "boleadeira", "chakram", "zarabatana", "funda",
    )

    private val knownShieldBaseIds = setOf("escudo_leve", "escudo_pesado", "broquel", "pavise")
    private val knownArmorBaseIds = setOf(
        "gibao", "couro_batido", "cota_de_malha", " couraca", "couraca", "armadura_completa",
        "casaco_reforcado", "placa_peitoral", "grevas", "manoplas", "elmo", "elmo_fechado",
    )

    fun normalizeKey(value: String): String =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")

    private fun extractEffectCategoryHint(effect: String): String =
        effect.lineSequence()
            .map(String::trim)
            .firstOrNull { it.startsWith("Categoria:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            .orEmpty()

    private val exactCategoryByKey: Map<String, CanonicalItemCategory> = listOf(
        categoryAliases(CanonicalItemCategory.LEGACY_NARRATIVE, "legacy_narrative", "legado", "narrativo", "item narrativo", "narrativo (legado)"),
        categoryAliases(CanonicalItemCategory.UNCATEGORIZED, "sem categoria", "indefinido", "indefinida", "none", "null", "unknown"),
        categoryAliases(CanonicalItemCategory.SHORT_WEAPON, "arma curta", "armas curtas"),
        categoryAliases(CanonicalItemCategory.MEDIUM_WEAPON, "arma media", "armas medias"),
        categoryAliases(CanonicalItemCategory.LARGE_WEAPON, "arma grande", "armas grandes"),
        categoryAliases(CanonicalItemCategory.POLEARM, "arma de haste", "armas de haste", "haste"),
        categoryAliases(
            CanonicalItemCategory.BOW_OR_CROSSBOW,
            "arco ou besta", "arcos ou bestas", "arco e besta", "arcos e bestas",
            "arco", "besta", "arma a distancia", "arma de disparo",
        ),
        categoryAliases(CanonicalItemCategory.STEAM_WEAPON, "arma de vapor", "armas de vapor", "vapor"),
        categoryAliases(CanonicalItemCategory.TESLA_WEAPON, "arma de tesla", "armas de tesla", "tesla"),
        categoryAliases(CanonicalItemCategory.SPECIAL_WEAPON, "arma especial", "armas especiais"),
        categoryAliases(CanonicalItemCategory.GENERIC_WEAPON, "arma", "armas", "arma branca", "arma marcial", "arma simples"),
        categoryAliases(
            CanonicalItemCategory.ARMOR,
            "armadura", "armaduras", "armadura leve", "armadura media", "armadura pesada", "protecao", "vestimenta blindada",
        ),
        categoryAliases(CanonicalItemCategory.SHIELD, "escudo", "escudos", "broquel"),
        categoryAliases(
            CanonicalItemCategory.ACCESSORY,
            "acessorio", "acessorios", "acessorio de protecao", "vestuario", "amuleto", "anel", "capa",
        ),
        categoryAliases(CanonicalItemCategory.AMMUNITION, "municao", "municoes", "projeteis", "flechas", "virotes", "cartuchos"),
        categoryAliases(CanonicalItemCategory.CONSUMABLE, "consumivel", "consumiveis", "pocao", "alquimia", "suprimento", "kit medico"),
        categoryAliases(CanonicalItemCategory.ARCANE_CONSUMABLE, "consumivel arcano", "consumiveis arcanos", "pergaminho", "elixir arcano"),
        categoryAliases(CanonicalItemCategory.TOOL, "ferramenta", "ferramentas", "instrumento", "oficio", "kit de ferramenta", "kit de ferramentas"),
        categoryAliases(
            CanonicalItemCategory.CONTAINER,
            "recipiente de carga", "recipientes de carga", "recipiente", "mochila", "bolsa", "alforge", "bau",
        ),
        categoryAliases(CanonicalItemCategory.ARCANE_COMPONENT, "componente arcano", "componentes arcanos", "catalisador", "foco arcano"),
        categoryAliases(CanonicalItemCategory.GEM, "gema", "gemas", "gema arcana"),
        categoryAliases(CanonicalItemCategory.TECHNOLOGY, "tecnologia", "tecnologias", "implante", "protese", "dispositivo"),
        categoryAliases(CanonicalItemCategory.RELIC, "reliquia do antes-veu", "reliquias do antes-veu", "reliquia", "artefato"),
        categoryAliases(CanonicalItemCategory.MATERIAL, "material", "materiais", "materia-prima", "minerio", "liga"),
        categoryAliases(
            CanonicalItemCategory.ENHANCEMENT,
            "aprimoramento", "aprimoramentos", "modificacao", "modificacao de arma", "modificacao de armadura",
        ),
        categoryAliases(CanonicalItemCategory.ASH, "cinza", "cinzas", "cinza bruta", "cinza refinada", "cinza pura"),
        categoryAliases(
            CanonicalItemCategory.GENERAL_ITEM,
            "item", "itens", "item geral", "equipamento", "equipamento geral", "utilitario", "outros",
        ),
    ).flatten().toMap()

    private val prefixCategoryEntries: List<Pair<String, CanonicalItemCategory>> = listOf(
        "armadura" to CanonicalItemCategory.ARMOR,
        "arma" to CanonicalItemCategory.GENERIC_WEAPON,
        "arco " to CanonicalItemCategory.BOW_OR_CROSSBOW,
        "besta " to CanonicalItemCategory.BOW_OR_CROSSBOW,
        "escudo" to CanonicalItemCategory.SHIELD,
        "acessorio" to CanonicalItemCategory.ACCESSORY,
        "munic" to CanonicalItemCategory.AMMUNITION,
    )

    private fun categoryAliases(
        category: CanonicalItemCategory,
        vararg keys: String,
    ): List<Pair<String, CanonicalItemCategory>> = keys.map { it to category }

    fun resolve(
        rawCategory: String,
        effect: String = "",
        baseId: String = "",
        catalogEntryId: String = "",
        linkedAshId: String = "",
        backpackCapacity: Int = 0,
    ): ResolvedItemCategory {
        if (linkedAshId.isNotBlank() || catalogEntryId.startsWith("ash.", ignoreCase = true)) {
            return fromCanonical(CanonicalItemCategory.ASH)
        }

        val candidate = resolveCandidate(rawCategory, effect)
        val fallback = if (isGenericCandidate(candidate)) {
            fallbackCategoryByBase(baseId, backpackCapacity)
        } else {
            null
        }
        return when {
            fallback != null -> fromCanonical(fallback)
            candidate.isEmpty() -> fromCanonical(CanonicalItemCategory.UNCATEGORIZED)
            else -> resolveNonEmptyCandidate(candidate, backpackCapacity)
        }
    }

    private fun isGenericCandidate(value: String): Boolean =
        value.isEmpty() ||
            value.equals("Item", ignoreCase = true) ||
            value.equals("LEGACY_NARRATIVE", ignoreCase = true)

    private fun resolveCandidate(rawCategory: String, effect: String): String {
        val trimmedRaw = rawCategory.trim()
        if (!isGenericCandidate(trimmedRaw)) return trimmedRaw
        val hintFromEffect = extractEffectCategoryHint(effect)
        return hintFromEffect.ifEmpty { trimmedRaw }
    }

    private fun fallbackCategoryByBase(baseId: String, backpackCapacity: Int): CanonicalItemCategory? {
        val cleanBase = baseId.trim().lowercase(Locale.ROOT)
        return when {
            cleanBase in knownWeaponBaseIds -> CanonicalItemCategory.GENERIC_WEAPON
            cleanBase in knownShieldBaseIds -> CanonicalItemCategory.SHIELD
            cleanBase in knownArmorBaseIds -> CanonicalItemCategory.ARMOR
            backpackCapacity > 0 -> CanonicalItemCategory.CONTAINER
            else -> null
        }
    }

    private fun resolveNonEmptyCandidate(candidate: String, backpackCapacity: Int): ResolvedItemCategory {
        val key = normalizeKey(candidate)
        val matched = matchCategoryByKey(key, backpackCapacity)
        return if (matched != null) {
            fromCanonical(matched)
        } else {
            ResolvedItemCategory(
                canonical = CanonicalItemCategory.UNKNOWN,
                displayLabel = candidate,
                filterKey = "UNKNOWN:$key",
            )
        }
    }

    private fun matchCategoryByKey(key: String, backpackCapacity: Int): CanonicalItemCategory? {
        exactCategoryByKey[key]?.let { matched ->
            return if (matched == CanonicalItemCategory.GENERAL_ITEM && backpackCapacity > 0) {
                CanonicalItemCategory.CONTAINER
            } else {
                matched
            }
        }
        prefixCategoryEntries.firstOrNull { (prefix, _) -> key.startsWith(prefix) }?.let { return it.second }
        return when {
            key.contains("consumivel") && key.contains("arcano") -> CanonicalItemCategory.ARCANE_CONSUMABLE
            key.startsWith("consumiv") -> CanonicalItemCategory.CONSUMABLE
            key.startsWith("ferrament") -> CanonicalItemCategory.TOOL
            key.contains("recipiente") || backpackCapacity > 0 -> CanonicalItemCategory.CONTAINER
            else -> null
        }
    }

    private fun fromCanonical(category: CanonicalItemCategory): ResolvedItemCategory =
        ResolvedItemCategory(
            canonical = category,
            displayLabel = category.canonicalLabel,
            filterKey = category.name,
        )
}

fun InventoryItem.resolvedCategory(): ResolvedItemCategory =
    ItemCategoryMapper.resolve(
        rawCategory = category,
        effect = effect,
        baseId = baseId,
        catalogEntryId = catalogEntryId,
        linkedAshId = linkedAshId,
        backpackCapacity = backpackCapacity,
    )

fun CatalogEntry.resolvedItemCategory(): ResolvedItemCategory =
    if (kind == CatalogKind.ASH) {
        ResolvedItemCategory(CanonicalItemCategory.ASH, CanonicalItemCategory.ASH.canonicalLabel, CanonicalItemCategory.ASH.name)
    } else {
        ItemCategoryMapper.resolve(
            rawCategory = group,
            effect = summary,
            catalogEntryId = id,
            backpackCapacity = backpackCapacity,
        )
    }

fun String.resolveItemCategory(): ResolvedItemCategory = ItemCategoryMapper.resolve(rawCategory = this)

fun InventoryItem.categoryCapabilities(): ItemCategoryCapabilities =
    resolvedCategory().canonical.capabilities

fun InventoryItem.exclusiveRegionSlot(): ExclusiveRegionSlot =
    categoryCapabilities().exclusiveRegionSlot

fun InventoryItem.isWeaponItem(): Boolean =
    resolvedCategory().sectionGroup == InventorySectionGroup.WEAPONS

fun InventoryItem.isShieldItem(): Boolean =
    resolvedCategory().canonical == CanonicalItemCategory.SHIELD

fun InventoryItem.isArmorPieceItem(): Boolean =
    resolvedCategory().canonical == CanonicalItemCategory.ARMOR

fun InventoryItem.isAccessoryItem(): Boolean =
    resolvedCategory().canonical == CanonicalItemCategory.ACCESSORY

fun InventoryItem.isWieldableItem(): Boolean =
    categoryCapabilities().canWield

fun InventoryItem.isBodyEquippableItem(): Boolean =
    categoryCapabilities().canWearOnBody || backpackCapacity > 0

fun InventoryItem.isContainerItem(): Boolean =
    categoryCapabilities().isContainer || backpackCapacity > 0

fun InventoryItem.isStackableItem(): Boolean =
    categoryCapabilities().isStackable || quantity > 1
