package com.kinderman.sdo.domain.model

import com.kinderman.sdo.domain.catalog.withNormalizedInventory

data class CharacterConflictField(
    val id: String,
    val label: String,
    val localSummary: String,
    val remoteSummary: String,
)

data class CharacterSyncConflict(
    val local: Character,
    val remote: Character,
    val remoteUpdatedAt: Long,
    val fields: List<CharacterConflictField> = characterConflictFields(local, remote),
)

const val MAX_AUTOMATIC_CONFLICT_FIELDS = 5

/** Resolve every conflict field by its own edit time, regardless of account or field count.
 * Legacy documents without field metadata retain their document-time fallback.
 * Exact ties keep the committed remote value so clients converge instead of oscillating.
 */
@Deprecated("Use revision-based Spark conflict detection in SparkSyncModels.")
fun automaticRemoteFieldIds(conflict: CharacterSyncConflict): Set<String> {
    fun editTime(character: Character, fieldId: String, fallback: Long): Long {
        val group = if (fieldId == "inventory" || fieldId == "itemStates") listOf("inventory", "itemStates") else listOf(fieldId)
        return group.maxOf { id ->
            character.fieldUpdatedAt[id] ?: if (character.fieldUpdatedAt.isEmpty()) fallback else 0L
        }
    }
    return conflict.fields.filter { field ->
        editTime(conflict.remote, field.id, conflict.remoteUpdatedAt) >=
            editTime(conflict.local, field.id, conflict.local.updatedAt)
    }.mapTo(mutableSetOf(), CharacterConflictField::id)
}

@Suppress("UNUSED_PARAMETER")
fun automaticRemoteFieldIds(conflict: CharacterSyncConflict, sessionUid: String): Set<String> =
    automaticRemoteFieldIds(conflict)

private const val BASE_REVISION_KEY = "@baseRevision"

/** Stamp only edited conflict groups; preserve timestamps of untouched fields. */
fun Character.withFieldEditTimes(previous: Character?, at: Long = updatedAt): Character {
    val baseline = previous ?: Character(id = id, updatedAt = 0, dirty = false)
    val changed = characterConflictFields(baseline, this)
    // Membership removal has a narrowly-scoped backend contract; retain existing metadata.
    if (previous != null && isMembershipRemovalOnly(changed)) {
        return copy(fieldUpdatedAt = previous.fieldUpdatedAt)
    }
    val previousUpdatedAt = previous?.updatedAt ?: 0L
    check(previousUpdatedAt < Long.MAX_VALUE) { "Sheet timestamp overflow" }
    val editKeys = characterEditKeys(baseline, this)
    val times = baseline.inheritedFieldEditTimes() + fieldUpdatedAt
    val editAt = if (changed.isEmpty()) at else maxOf(at, Math.addExact(previousUpdatedAt, 1L))
    val baseRevision = times[BASE_REVISION_KEY] ?: previous?.serverSyncRevision() ?: 0L
    val updatedTimes = computeUpdatedFieldTimes(times, changed, editKeys, editAt, baseRevision)
    val latestTimestamp = updatedTimes.filterKeys { !it.startsWith("@") }.values.maxOrNull() ?: 0L
    return copy(fieldUpdatedAt = updatedTimes, updatedAt = maxOf(at, latestTimestamp))
        .withPendingEditKeys(editKeys, editAt)
}

private fun Character.inheritedFieldEditTimes(): Map<String, Long> =
    if (fieldUpdatedAt.isNotEmpty()) {
        fieldUpdatedAt
    } else {
        characterConflictFields(Character(id = id, updatedAt = 0, dirty = false), this)
            .associate { it.id to updatedAt }
    }

private fun Character.isMembershipRemovalOnly(changed: List<CharacterConflictField>): Boolean =
    campaignId.isBlank() && changed.map { it.id }.toSet() == setOf("campaignId")

private fun computeUpdatedFieldTimes(
    times: Map<String, Long>,
    changed: List<CharacterConflictField>,
    editKeys: Set<String>,
    editAt: Long,
    baseRevision: Long,
): Map<String, Long> {
    val stamped = changed.associate { field ->
        field.id to maxOf(editAt, Math.addExact(times[field.id] ?: 0L, 1L))
    }
    val baseEntry = if (editKeys.isNotEmpty() && BASE_REVISION_KEY !in times) {
        mapOf(BASE_REVISION_KEY to baseRevision)
    } else {
        emptyMap()
    }
    return times + stamped + baseEntry
}

fun characterConflictFields(local: Character, remote: Character): List<CharacterConflictField> = buildList {
    addIdentityConflictFields(local, remote)
    addProgressionAndResourceConflictFields(local, remote)
    addTraitsAndAbilitiesConflictFields(local, remote)
    addInventoryAndRuntimeConflictFields(local, remote)
}

private fun <T> MutableList<CharacterConflictField>.addIfChanged(
    id: String,
    label: String,
    localValue: T,
    remoteValue: T,
    summary: (T) -> String = { it.toString() },
) {
    if (localValue != remoteValue) {
        add(CharacterConflictField(id, label, summary(localValue), summary(remoteValue)))
    }
}

private fun MutableList<CharacterConflictField>.addIdentityConflictFields(local: Character, remote: Character) {
    addIfChanged("ownerId", "Proprietário", local.ownerId, remote.ownerId, ::textSummary)
    addIfChanged("canonicalSchemaVersion", "Versão do contrato", local.canonicalSchemaVersion, remote.canonicalSchemaVersion)
    addIfChanged("achievements", "Conquistas", local.achievements, remote.achievements) { "${it.awards.size}" }
    addIfChanged("migrationReviews", "Pendências de migração", local.migrationReviews, remote.migrationReviews) { "${it.size} pendência(s)" }
    addIfChanged("unrecognizedFieldsJson", "Campos legados preservados", local.unrecognizedFieldsJson, remote.unrecognizedFieldsJson) {
        if (it.isBlank()) "—" else "${it.length} chars"
    }
    addIfChanged("campaignId", "Campanha", local.campaignId, remote.campaignId, ::textSummary)
    addIfChanged("name", "Nome", local.name, remote.name, ::textSummary)
    addIfChanged("race", "Raça", local.race, remote.race, ::textSummary)
    addIfChanged("subRace", "Sub-raça", local.subRace, remote.subRace, ::textSummary)
    addIfChanged("raceAttribute", "Atributo racial", local.raceAttribute, remote.raceAttribute, ::textSummary)
    addIfChanged("occupation", "Ocupação", local.occupation, remote.occupation, ::textSummary)
    addIfChanged("height", "Altura", local.height, remote.height, ::textSummary)
    addIfChanged("age", "Idade", local.age, remote.age, ::textSummary)
    addIfChanged("sex", "Gênero", local.sex, remote.sex, ::textSummary)
    addIfChanged("identity", "Foto de perfil", local.photoUri, remote.photoUri) { if (it.isBlank()) "—" else "Foto definida" }
    addIfChanged("level", "Nível", local.level, remote.level)
    addIfChanged("size", "size", local.size, remote.size)
}

private fun MutableList<CharacterConflictField>.addProgressionAndResourceConflictFields(
    local: Character,
    remote: Character,
) {
    addIfChanged("creationStatus", "creationStatus", local.creationStatus, remote.creationStatus)
    addIfChanged("creationStep", "creationStep", local.creationStep, remote.creationStep)
    addIfChanged("creationCompletedAt", "creationCompletedAt", local.creationCompletedAt, remote.creationCompletedAt)
    addIfChanged("creationRulesVersion", "creationRulesVersion", local.creationRulesVersion, remote.creationRulesVersion)
    addIfChanged("itemSchemaVersion", "itemSchemaVersion", local.itemSchemaVersion, remote.itemSchemaVersion)
    addIfChanged("progressionLifeBonus", "progressionLifeBonus", local.progressionLifeBonus, remote.progressionLifeBonus)
    addIfChanged("progressionSanityBonus", "progressionSanityBonus", local.progressionSanityBonus, remote.progressionSanityBonus)
    addIfChanged("progressionArcaneBonus", "progressionArcaneBonus", local.progressionArcaneBonus, remote.progressionArcaneBonus)
    addIfChanged("progressionEnergyBonus", "progressionEnergyBonus", local.progressionEnergyBonus, remote.progressionEnergyBonus)
    addIfChanged("progressionHistory", "progressionHistory", local.progressionHistory, remote.progressionHistory)
    addIfChanged("itemCreationDraft", "itemCreationDraft", local.itemCreationDraft, remote.itemCreationDraft)
    addIfChanged("money", "Dinheiro", local.money, remote.money)
    addIfChanged("life", "Vida", local.life, remote.life, ::resourceSummary)
    addIfChanged("sanity", "Sanidade", local.sanity, remote.sanity, ::resourceSummary)
    addIfChanged("arcane", "Arcano", local.arcane, remote.arcane, ::resourceSummary)
    addIfChanged("energy", "Energia", local.energy, remote.energy, ::resourceSummary)
    addIfChanged("destiny", "Destino", local.destiny, remote.destiny, ::resourceSummary)
    addIfChanged("exhaustion", "Exaustão", local.exhaustion, remote.exhaustion, ::resourceSummary)
    addIfChanged("corruption", "Corrupção divina", local.corruption, remote.corruption, ::resourceSummary)
    addIfChanged("attributes", "Atributos e conhecimentos", local.attributes, remote.attributes, ::attributeSummary)
    addIfChanged(
        "protectionAdjustments",
        "Ajustes de proteção",
        local.protectionAdjustments,
        remote.protectionAdjustments,
        ::mapSummary,
    )
}

private fun MutableList<CharacterConflictField>.addTraitsAndAbilitiesConflictFields(
    local: Character,
    remote: Character,
) {
    addIfChanged("positiveTraits", "Traços positivos", local.positiveTraits, remote.positiveTraits, ::stringListSummary)
    addIfChanged("negativeTraits", "Traços negativos", local.negativeTraits, remote.negativeTraits, ::stringListSummary)
    addIfChanged("learnedKnowledges", "Conhecimentos aprendidos", local.learnedKnowledges, remote.learnedKnowledges, ::namedListSummary)
    addIfChanged("arcaneKnowledges", "Conhecimentos arcanos", local.arcaneKnowledges, remote.arcaneKnowledges, ::namedListSummary)
    addIfChanged("battleTechniques", "Técnicas de batalha", local.battleTechniques, remote.battleTechniques, ::namedListSummary)
    addIfChanged("pathName", "Nome do Caminho", local.pathName, remote.pathName, ::textSummary)
    addIfChanged("pathMotto", "Lema do Caminho", local.pathMotto, remote.pathMotto, ::textSummary)
    addIfChanged("pathKeywords", "Palavras-chave do Caminho", local.pathKeywords, remote.pathKeywords, ::stringListSummary)
    addIfChanged("pathPillars", "Pilares do Caminho", local.pathPillars, remote.pathPillars, ::stringListSummary)
    if (local.abilities != remote.abilities || local.powers != remote.powers || local.mysticAbilities != remote.mysticAbilities) {
        add(
            CharacterConflictField(
                id = "abilities",
                label = "Habilidades",
                localSummary = abilityConflictSummary(local),
                remoteSummary = abilityConflictSummary(remote),
            ),
        )
    }
}

private fun abilityConflictSummary(character: Character): String {
    val canonical = character.abilities.ifEmpty { character.allCanonicalAbilitiesSafely() }
    return canonical.takeIf { it.isNotEmpty() }?.let { namedListSummary(it) { ability -> ability.name } }
        ?: "Poderes: ${namedListSummary(character.powers) { it.name }}; místicas: ${namedListSummary(character.mysticAbilities) { it.name }}"
}

private fun MutableList<CharacterConflictField>.addInventoryAndRuntimeConflictFields(
    local: Character,
    remote: Character,
) {
    addIfChanged("inventory", "Inventário", local.inventory, remote.inventory) { values -> namedListSummary(values) { it.name } }
    addIfChanged("itemStates", "Estado canônico do inventário", local.itemStates, remote.itemStates) { "${it.size} item(ns)" }
    addIfChanged("customItemCatalog", "Catálogo personalizado", local.customItemCatalog, remote.customItemCatalog) { "${it.size} entrada(s)" }
    addIfChanged("progression", "Escolhas auditáveis", local.progression, remote.progression) { "${it.choices.size} escolha(s)" }
    addIfChanged(
        "bodyState",
        "Estado corporal",
        Triple(local.bodyState, local.bodyRegions, local.organs),
        Triple(remote.bodyState, remote.bodyRegions, remote.organs),
    ) { value -> "${value.second.size} regions / ${value.third.size} organs" }
    addIfChanged("agilityLimit", "Limitação de Agilidade", local.agilityLimit, remote.agilityLimit, ::textSummary)
    addIfChanged(
        "conditionInstances",
        "Condições",
        local.conditionInstances to local.conditions,
        remote.conditionInstances to remote.conditions,
    ) { values -> "${values.first.size} conditions" }
    addIfChanged("activeModifiers", "Modificadores ativos", local.activeModifiers, remote.activeModifiers) { "${it.size} modificador(es)" }
    addIfChanged("story", "História", local.story, remote.story, ::textSummary)
    addIfChanged("transports", "Transporte", local.transports, remote.transports) { values -> namedListSummary(values) { it.name } }
    addIfChanged("familiars", "Familiares", local.familiars, remote.familiars) { values -> namedListSummary(values) { it.name } }
    addIfChanged(
        "divineAscensionPayload",
        "Ascensão divina",
        local.divineAscension.copy(passiveCapabilities = emptyList()),
        remote.divineAscension.copy(passiveCapabilities = emptyList()),
    ) { it.tier.label }
    addIfChanged(
        DivineSheetPayloads.PASSIVES_FIELD,
        "Passivas divinas",
        local.divineAscension.passiveCapabilities,
        remote.divineAscension.passiveCapabilities,
    ) { passives -> passives.joinToString { it.name } }
    addIfChanged("divineRuntimePayload", "Marcas e estado divino", local.divineRuntime, remote.divineRuntime, ::divineRuntimeSummary)
    addIfChanged("personalNotes", "Anotações", local.personalNotes, remote.personalNotes) { values -> namedListSummary(values) { it.title } }
    addIfChanged("lock", "Bloqueio da ficha", local.lockSnapshot(), remote.lockSnapshot(), ::lockSummary)
}

private fun divineRuntimeSummary(runtime: CharacterDivineRuntime): String =
    "${runtime.marks.size} marca(s)" + if (runtime.tabuViolatedInScene) " • Tabu violado" else ""

fun mergeCharacterConflict(
    local: Character,
    remote: Character,
    remoteFieldIds: Set<String>,
): Character {
    val withIdentity = mergeIdentityAndProgressionConflict(local, remote, remoteFieldIds)
    return mergeCombatAndRuntimeConflict(withIdentity, local, remote, remoteFieldIds)
        .withNormalizedInventory()
        .synchronizeItemPowers()
}

private fun <T> Set<String>.selectConflictField(id: String, localValue: T, remoteValue: T): T =
    if (id in this) remoteValue else localValue

private fun Set<String>.mergeDivineAscension(
    local: CharacterDivineAscension,
    remote: CharacterDivineAscension,
): CharacterDivineAscension = selectConflictField("divineAscensionPayload", local, remote).copy(
    passiveCapabilities = selectConflictField(
        DivineSheetPayloads.PASSIVES_FIELD,
        local.passiveCapabilities,
        remote.passiveCapabilities,
    ),
)

private fun mergeIdentityAndProgressionConflict(
    local: Character,
    remote: Character,
    remoteFieldIds: Set<String>,
): Character = local.copy(
    fieldUpdatedAt = (local.fieldUpdatedAt.keys + remote.fieldUpdatedAt.keys).associateWith { id ->
        maxOf(local.fieldUpdatedAt[id] ?: 0L, remote.fieldUpdatedAt[id] ?: 0L)
    },
    canonicalSchemaVersion = remoteFieldIds.selectConflictField("canonicalSchemaVersion", local.canonicalSchemaVersion, remote.canonicalSchemaVersion),
    achievements = remoteFieldIds.selectConflictField("achievements", local.achievements, remote.achievements),
    migrationReviews = remoteFieldIds.selectConflictField("migrationReviews", local.migrationReviews, remote.migrationReviews),
    unrecognizedFieldsJson = remoteFieldIds.selectConflictField("unrecognizedFieldsJson", local.unrecognizedFieldsJson, remote.unrecognizedFieldsJson),
    ownerId = remoteFieldIds.selectConflictField("ownerId", local.ownerId, remote.ownerId),
    campaignId = remoteFieldIds.selectConflictField("campaignId", local.campaignId, remote.campaignId),
    name = remoteFieldIds.selectConflictField("name", local.name, remote.name),
    race = remoteFieldIds.selectConflictField("race", local.race, remote.race),
    subRace = remoteFieldIds.selectConflictField("subRace", local.subRace, remote.subRace),
    raceAttribute = remoteFieldIds.selectConflictField("raceAttribute", local.raceAttribute, remote.raceAttribute),
    occupation = remoteFieldIds.selectConflictField("occupation", local.occupation, remote.occupation),
    height = remoteFieldIds.selectConflictField("height", local.height, remote.height),
    age = remoteFieldIds.selectConflictField("age", local.age, remote.age),
    sex = remoteFieldIds.selectConflictField("sex", local.sex, remote.sex),
    size = remoteFieldIds.selectConflictField("size", local.size, remote.size),
    photoUri = remoteFieldIds.selectConflictField("identity", local.photoUri, remote.photoUri),
    creationStatus = remoteFieldIds.selectConflictField("creationStatus", local.creationStatus, remote.creationStatus),
    creationStep = remoteFieldIds.selectConflictField("creationStep", local.creationStep, remote.creationStep),
    creationCompletedAt = remoteFieldIds.selectConflictField("creationCompletedAt", local.creationCompletedAt, remote.creationCompletedAt),
    creationRulesVersion = remoteFieldIds.selectConflictField("creationRulesVersion", local.creationRulesVersion, remote.creationRulesVersion),
    itemSchemaVersion = remoteFieldIds.selectConflictField("itemSchemaVersion", local.itemSchemaVersion, remote.itemSchemaVersion),
    progressionLifeBonus = remoteFieldIds.selectConflictField("progressionLifeBonus", local.progressionLifeBonus, remote.progressionLifeBonus),
    progressionSanityBonus = remoteFieldIds.selectConflictField("progressionSanityBonus", local.progressionSanityBonus, remote.progressionSanityBonus),
    progressionArcaneBonus = remoteFieldIds.selectConflictField("progressionArcaneBonus", local.progressionArcaneBonus, remote.progressionArcaneBonus),
    progressionEnergyBonus = remoteFieldIds.selectConflictField("progressionEnergyBonus", local.progressionEnergyBonus, remote.progressionEnergyBonus),
    progressionHistory = remoteFieldIds.selectConflictField("progressionHistory", local.progressionHistory, remote.progressionHistory),
    itemCreationDraft = remoteFieldIds.selectConflictField("itemCreationDraft", local.itemCreationDraft, remote.itemCreationDraft),
)

private fun mergeCombatAndRuntimeConflict(
    base: Character,
    local: Character,
    remote: Character,
    remoteFieldIds: Set<String>,
): Character {
    val lock = remoteFieldIds.selectConflictField("lock", local.lockSnapshot(), remote.lockSnapshot())
    return base.copy(
        level = remoteFieldIds.selectConflictField("level", local.level, remote.level),
        money = remoteFieldIds.selectConflictField("money", local.money, remote.money),
        life = remoteFieldIds.selectConflictField("life", local.life, remote.life),
        sanity = remoteFieldIds.selectConflictField("sanity", local.sanity, remote.sanity),
        arcane = remoteFieldIds.selectConflictField("arcane", local.arcane, remote.arcane),
        energy = remoteFieldIds.selectConflictField("energy", local.energy, remote.energy),
        destiny = remoteFieldIds.selectConflictField("destiny", local.destiny, remote.destiny),
        exhaustion = remoteFieldIds.selectConflictField("exhaustion", local.exhaustion, remote.exhaustion),
        corruption = remoteFieldIds.selectConflictField("corruption", local.corruption, remote.corruption),
        attributes = remoteFieldIds.selectConflictField("attributes", local.attributes, remote.attributes),
        protections = remote.protections,
        protectionAdjustments = remoteFieldIds.selectConflictField("protectionAdjustments", local.protectionAdjustments, remote.protectionAdjustments),
        positiveTraits = remoteFieldIds.selectConflictField("positiveTraits", local.positiveTraits, remote.positiveTraits),
        negativeTraits = remoteFieldIds.selectConflictField("negativeTraits", local.negativeTraits, remote.negativeTraits),
        learnedKnowledges = remoteFieldIds.selectConflictField("learnedKnowledges", local.learnedKnowledges, remote.learnedKnowledges),
        arcaneKnowledges = remoteFieldIds.selectConflictField("arcaneKnowledges", local.arcaneKnowledges, remote.arcaneKnowledges),
        battleTechniques = remoteFieldIds.selectConflictField("battleTechniques", local.battleTechniques, remote.battleTechniques),
        pathName = remoteFieldIds.selectConflictField("pathName", local.pathName, remote.pathName),
        pathMotto = remoteFieldIds.selectConflictField("pathMotto", local.pathMotto, remote.pathMotto),
        pathKeywords = remoteFieldIds.selectConflictField("pathKeywords", local.pathKeywords, remote.pathKeywords),
        pathPillars = remoteFieldIds.selectConflictField("pathPillars", local.pathPillars, remote.pathPillars),
        abilities = remoteFieldIds.selectConflictField("abilities", local.abilities, remote.abilities),
        powers = remoteFieldIds.selectConflictField("abilities", local.powers, remote.powers),
        mysticAbilities = remoteFieldIds.selectConflictField("abilities", local.mysticAbilities, remote.mysticAbilities),
        inventory = remoteFieldIds.selectConflictField("inventory", local.inventory, remote.inventory),
        itemStates = remoteFieldIds.selectConflictField("itemStates", local.itemStates, remote.itemStates),
        customItemCatalog = remoteFieldIds.selectConflictField("customItemCatalog", local.customItemCatalog, remote.customItemCatalog),
        progression = remoteFieldIds.selectConflictField("progression", local.progression, remote.progression),
        bodyState = remoteFieldIds.selectConflictField("bodyState", local.bodyState, remote.bodyState),
        bodyRegions = remoteFieldIds.selectConflictField("bodyState", local.bodyRegions, remote.bodyRegions),
        agilityLimit = remoteFieldIds.selectConflictField("agilityLimit", local.agilityLimit, remote.agilityLimit),
        organs = remoteFieldIds.selectConflictField("bodyState", local.organs, remote.organs),
        conditionInstances = remoteFieldIds.selectConflictField("conditionInstances", local.conditionInstances, remote.conditionInstances),
        conditions = remoteFieldIds.selectConflictField("conditionInstances", local.conditions, remote.conditions),
        activeModifiers = remoteFieldIds.selectConflictField("activeModifiers", local.activeModifiers, remote.activeModifiers),
        story = remoteFieldIds.selectConflictField("story", local.story, remote.story),
        notes = remote.notes,
        transports = remoteFieldIds.selectConflictField("transports", local.transports, remote.transports),
        familiars = remoteFieldIds.selectConflictField("familiars", local.familiars, remote.familiars),
        divineAscension = remoteFieldIds.mergeDivineAscension(local.divineAscension, remote.divineAscension),
        divineRuntime = remoteFieldIds.selectConflictField("divineRuntimePayload", local.divineRuntime, remote.divineRuntime),
        personalNotes = remoteFieldIds.selectConflictField("personalNotes", local.personalNotes, remote.personalNotes),
        lockType = lock.type,
        lockedBy = lock.by,
        lockedAt = lock.at,
        appliedDeliveryIds = (local.appliedDeliveryIds + remote.appliedDeliveryIds).distinct(),
        deleted = false,
    )
}

private data class LockSnapshot(val type: CharacterLock, val by: String, val at: Long?)

private fun Character.lockSnapshot() = LockSnapshot(lockType, lockedBy, lockedAt)

private fun textSummary(value: String) = value.ifBlank { "—" }

private fun resourceSummary(value: ResourceValue): String {
    val adjustment = if (value.adjustment >= 0) "+${value.adjustment}" else value.adjustment.toString()
    return "${value.current}/${value.maximum} • ajuste $adjustment"
}

private fun attributeSummary(values: List<AttributeValue>) = values.joinToString(" • ") { attribute ->
    val skills = attribute.skills.filter { it.value != 0 || it.modifier != 0 }.joinToString { skill ->
        "${skill.name} ${skill.value}${signedModifier(skill.modifier)}"
    }
    "${attribute.acronym} ${attribute.value}${signedModifier(attribute.modifier)}" +
        skills.takeIf(String::isNotBlank)?.let { " [$it]" }.orEmpty()
}

private fun signedModifier(value: Int) = when {
    value > 0 -> "+$value"
    value < 0 -> value.toString()
    else -> ""
}

private fun mapSummary(values: Map<String, Int>) = values.entries.joinToString(" • ") { (name, value) ->
    "$name ${if (value >= 0) "+$value" else value}"
}

private fun stringListSummary(values: List<String>) = values.filter(String::isNotBlank).ifEmpty { listOf("—") }.joinToString(" • ")

private fun namedListSummary(values: List<SpecialKnowledge>) = namedListSummary(values) { it.name }

private fun <T> namedListSummary(values: List<T>, name: (T) -> String): String {
    if (values.isEmpty()) return "Nenhum"
    val names = values.map(name).filter(String::isNotBlank)
    return if (names.isEmpty()) "${values.size} registro(s)" else names.joinToString(" • ")
}

private fun lockSummary(value: LockSnapshot) = when (value.type) {
    CharacterLock.NONE -> "Sem bloqueio"
    CharacterLock.PLAYER -> "Bloqueada pelo jogador"
    CharacterLock.HISTORIAN -> "Bloqueada pelo historiador"
}

fun SheetConflictItem.toCharacterConflictField(): CharacterConflictField = CharacterConflictField(
    id = targetKey,
    label = label,
    localSummary = localSummary,
    remoteSummary = remoteSummary,
)

fun CharacterSyncConflict.toSparkConflictItems(
    accountId: String,
    operationId: String,
    baseRevision: Long,
    remoteRevision: Long,
    createdAt: Long = 0L,
): List<SheetConflictItem> = fields.map { field ->
    val targetKey = if (field.id == "lock" || field.id == "ownerId" || field.id == "campaignId") {
        "sheet:${field.id}"
    } else {
        "field:${field.id}"
    }
    SheetConflictItem(
        id = "$operationId::$targetKey",
        accountId = accountId,
        sheetId = remote.id.ifBlank { local.id },
        operationId = operationId,
        targetKey = targetKey,
        label = field.label,
        baseRevision = baseRevision,
        remoteRevision = remoteRevision,
        baseSummary = "",
        localSummary = field.localSummary,
        remoteSummary = field.remoteSummary,
        basePayloadJson = "",
        localPayloadJson = field.localSummary,
        remotePayloadJson = field.remoteSummary,
        resolutionStatus = ConflictResolutionStatus.OPEN,
        createdAt = createdAt,
    )
}
