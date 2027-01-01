package com.kinderman.sdo.presentation.session

import androidx.activity.compose.BackHandler
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoResourceBar
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.BodyRegionSlot
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.isConceptualDeity
import com.kinderman.sdo.domain.model.isVesselOperational
import com.kinderman.sdo.presentation.character.DivineDomainActsCard
import com.kinderman.sdo.presentation.character.DivineGoldAccent
import com.kinderman.sdo.presentation.character.DivineLinksSection
import com.kinderman.sdo.presentation.character.DivinePinkAccent
import com.kinderman.sdo.presentation.character.DivineSceneConfirmationDialogs
import com.kinderman.sdo.presentation.character.DivineVesselActivationCard
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.SessionResource
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.canonicalConditions
import com.kinderman.sdo.domain.model.localProtectionBreakdown
import com.kinderman.sdo.domain.model.LoadCondition
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.ui.SdoFilterChip
import kotlinx.coroutines.launch
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.LocalSdoWindowClass
import com.kinderman.sdo.ui.SdoTwoPaneLayout
import com.kinderman.sdo.ui.SdoWindowClass
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInfoItem
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.SdoSectionHeaderWithInfo
import com.kinderman.sdo.presentation.character.CharacterActionButton
import com.kinderman.sdo.presentation.character.CharacterActionStyle
import com.kinderman.sdo.presentation.character.ChoiceField

private const val ALL_ABILITIES = "ALL"

private enum class SessionSection(val label: Int) {
    OVERVIEW(R.string.session_overview),
    DIVINE_ACTS_LINKS(R.string.session_divine_acts_links),
    RESOURCES(R.string.session_resources),
    ABILITIES(R.string.session_ability_section),
    PROTECTIONS(R.string.session_protections),
    BODY(R.string.session_body),
    EQUIPMENT(R.string.session_equipment),
    CONDITIONS(R.string.session_conditions),
}

private data class SessionAbilityEntry(val ability: Ability, val description: String, val key: String)
private data class SessionResourceValue(
    val label: String,
    val current: Int,
    val maximum: Int,
    val resource: SessionResource,
    val operationType: SessionOperationType = SessionOperationType.RESOURCE,
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SessionModeScreen(
    characters: List<Character>,
    selectedId: String?,
    compact: Boolean,
    readOnly: Boolean,
    onSelect: (String) -> Unit,
    onOpenSheet: (String) -> Unit,
    onCommand: (Character, SessionCommand) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    canOpenJournal: (Character) -> Boolean = { false },
    onOpenJournal: (Character) -> Unit = {},
    onInventoryStateChange: (Character, String, InventoryState) -> Unit = { _, _, _ -> },
    onToggleAbilityFavorite: (Character, String) -> Unit = { _, _ -> },
    catalog: List<CatalogEntry> = emptyList(),
    onUpdateCharacter: (Character) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    val character = characters.firstOrNull { it.id == selectedId }
    HudBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
        ) { padding ->
            if (character == null) {
                CharacterSelector(
                    characters = characters,
                    onSelect = onSelect,
                    modifier = Modifier.padding(padding),
                )
            } else {
                key(character.id) {
                    SessionContent(
                        character = character,
                        characters = characters,
                        catalog = catalog,
                        compact = compact,
                        readOnly = readOnly,
                        canOpenJournal = canOpenJournal(character),
                        onOpenJournal = { onOpenJournal(character) },
                        onOpenSheet = { onOpenSheet(character.id) },
                        onCommand = onCommand,
                        onUpdateCharacter = onUpdateCharacter,
                        onInventoryStateChange = onInventoryStateChange,
                        modifier = Modifier.padding(padding),
                        onToggleAbilityFavorite = onToggleAbilityFavorite,
                    )
                }
            }
        }
    }
}

@Composable
private fun CharacterSelector(
    characters: List<Character>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SdoScreenMasthead(
                eyebrow = "SESSION // PLAY",
                title = "MODO SESSÃO",
                metadata = "ESCOLHA UMA FICHA PARA A SESSÃO",
            )
        }
        items(characters, key = Character::id) { character ->
            val maximum = character.lifeMaximum.coerceAtLeast(1)
            val lifeFraction = (character.life.current.toFloat() / maximum).coerceIn(0f, 1f)
            val lifeColor = when {
                lifeFraction <= .25f -> MaterialTheme.colorScheme.error
                lifeFraction <= .5f -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.secondary
            }
            TechPanel(
                modifier = Modifier.fillMaxWidth().sdoClickable { onSelect(character.id) },
                accent = lifeColor,
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    com.kinderman.sdo.ui.SdoCharacterAvatar(
                        photoUri = character.photoUri,
                        name = character.name,
                        size = 48.dp,
                        accent = lifeColor,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            character.name.ifBlank { "Personagem sem nome" },
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Box(Modifier.fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.outlineVariant)) {
                            Box(Modifier.fillMaxWidth(lifeFraction).height(5.dp).background(lifeColor))
                        }
                        Text(
                            "Vida ${character.life.current}/$maximum",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    TelemetryTag(if (character.dirty) "PENDENTE" else "SALVO")
                }
            }
        }
        if (characters.isEmpty()) item { Text("Nenhuma ficha disponível.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun SessionContent(
    character: Character,
    characters: List<Character>,
    catalog: List<CatalogEntry>,
    compact: Boolean,
    readOnly: Boolean,
    canOpenJournal: Boolean,
    onOpenJournal: () -> Unit,
    onOpenSheet: () -> Unit,
    onCommand: (Character, SessionCommand) -> Unit,
    onUpdateCharacter: (Character) -> Unit,
    onInventoryStateChange: (Character, String, InventoryState) -> Unit,
    modifier: Modifier = Modifier,
    onToggleAbilityFavorite: (Character, String) -> Unit = { _, _ -> },
) {
    var damageDialog by rememberSaveable(character.id) { mutableStateOf(false) }
    var healingDialog by rememberSaveable(character.id) { mutableStateOf(false) }
    var pendingAbilityId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var abilityFilter by rememberSaveable(character.id) { mutableStateOf(ALL_ABILITIES) }
    var favoritesOnly by rememberSaveable(character.id) { mutableStateOf(false) }
    var availableOnly by rememberSaveable(character.id) { mutableStateOf(false) }
    var allResources by rememberSaveable(character.id) { mutableStateOf(false) }
    val isDeity = character.isConceptualDeity()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val entries = remember(character.abilities, character.powers, character.mysticAbilities) {
        buildSessionAbilityEntries(character)
    }
    val filteredEntries = remember(entries, abilityFilter, favoritesOnly, availableOnly) {
        filterSessionAbilities(entries, abilityFilter, favoritesOnly, availableOnly)
    }
    val sectionIndices = buildSessionSectionIndices(isDeity = isDeity, filteredCount = filteredEntries.size)
    val availableSections = sectionIndices.keys.toList()
    val sectionLabels = availableSections.associateWith { stringResource(it.label) }
    val currentSection = resolveCurrentSessionSection(sectionIndices, listState.firstVisibleItemIndex)
    val spacing = if (compact) 8.dp else 14.dp
    val isExpanded = LocalSdoWindowClass.current == SdoWindowClass.EXPANDED
    val sessionBody = SessionBodyParams(
        character = character,
        characters = characters,
        catalog = catalog,
        entries = entries,
        filteredEntries = filteredEntries,
        isDeity = isDeity,
        compact = compact,
        readOnly = readOnly,
        allResources = allResources,
        abilityFilter = abilityFilter,
        favoritesOnly = favoritesOnly,
        availableOnly = availableOnly,
        spacing = spacing,
        listState = listState,
        onDamage = { damageDialog = true },
        onHeal = { healingDialog = true },
        onJumpToEquipment = { scope.launch { listState.scrollToItem(sectionIndices.getValue(SessionSection.EQUIPMENT)) } },
        onJumpToConditions = { scope.launch { listState.scrollToItem(sectionIndices.getValue(SessionSection.CONDITIONS)) } },
        onToggleAllResources = { allResources = !allResources },
        onAbilityFilterChange = { abilityFilter = it },
        onToggleFavorites = { favoritesOnly = !favoritesOnly },
        onToggleAvailable = { availableOnly = !availableOnly },
        onClearFilters = {
            abilityFilter = ALL_ABILITIES
            favoritesOnly = false
            availableOnly = false
        },
        onToggleAbilityFavorite = { abilityId -> onToggleAbilityFavorite(character, abilityId) },
        onUseAbility = { pendingAbilityId = it },
        onCommand = onCommand,
        onUpdateCharacter = onUpdateCharacter,
        onInventoryStateChange = onInventoryStateChange,
    )
    Column(modifier.fillMaxSize()) {
        SessionJumpBar(
            currentSection = currentSection,
            sections = availableSections,
            sectionLabels = sectionLabels,
            canOpenJournal = canOpenJournal,
            onJump = { section -> scope.launch { listState.scrollToItem(sectionIndices.getValue(section)) } },
            onOpenJournal = onOpenJournal,
            onOpenSheet = onOpenSheet,
        )
        SessionAdaptiveBody(
            isExpanded = isExpanded,
            params = sessionBody,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
    }

    SessionDialogs(
        character = character,
        entries = entries,
        readOnly = readOnly,
        damageDialog = damageDialog,
        healingDialog = healingDialog,
        pendingAbilityId = pendingAbilityId,
        onDismissDamage = { damageDialog = false },
        onDismissHealing = { healingDialog = false },
        onDismissAbility = { pendingAbilityId = null },
        onCommand = onCommand,
    )
}

private data class SessionBodyParams(
    val character: Character,
    val characters: List<Character>,
    val catalog: List<CatalogEntry>,
    val entries: List<SessionAbilityEntry>,
    val filteredEntries: List<SessionAbilityEntry>,
    val isDeity: Boolean,
    val compact: Boolean,
    val readOnly: Boolean,
    val allResources: Boolean,
    val abilityFilter: String,
    val favoritesOnly: Boolean,
    val availableOnly: Boolean,
    val spacing: androidx.compose.ui.unit.Dp,
    val listState: androidx.compose.foundation.lazy.LazyListState,
    val onDamage: () -> Unit,
    val onHeal: () -> Unit,
    val onJumpToEquipment: () -> Unit,
    val onJumpToConditions: () -> Unit,
    val onToggleAllResources: () -> Unit,
    val onAbilityFilterChange: (String) -> Unit,
    val onToggleFavorites: () -> Unit,
    val onToggleAvailable: () -> Unit,
    val onClearFilters: () -> Unit,
    val onToggleAbilityFavorite: (String) -> Unit,
    val onUseAbility: (String) -> Unit,
    val onCommand: (Character, SessionCommand) -> Unit,
    val onUpdateCharacter: (Character) -> Unit,
    val onInventoryStateChange: (Character, String, InventoryState) -> Unit,
)

@Composable
private fun SessionAdaptiveBody(
    isExpanded: Boolean,
    params: SessionBodyParams,
    modifier: Modifier = Modifier,
) {
    val padding = PaddingValues(if (params.compact) 12.dp else 18.dp)
    if (isExpanded) {
        SdoTwoPaneLayout(
            modifier = modifier,
            primaryWeight = 0.42f,
            primaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("session_vitals_pane"),
                    contentPadding = padding,
                    verticalArrangement = Arrangement.spacedBy(params.spacing),
                ) {
                    sessionVitalsAndResourcesItems(params)
                    item(key = "session_conditions") {
                        SessionConditionsPanel(params.character, params.readOnly, params.onCommand)
                    }
                }
            },
            secondaryPane = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("session_list"),
                    state = params.listState,
                    contentPadding = padding,
                    verticalArrangement = Arrangement.spacedBy(params.spacing),
                ) {
                    sessionTacticalDeckItems(params)
                }
            },
        )
        return
    }
    LazyColumn(
        modifier = modifier.testTag("session_list"),
        state = params.listState,
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(params.spacing),
    ) {
        item(key = "session_overview") { SessionOverviewHeader(params.character, params.readOnly) }
        item(key = "session_actions") {
            SessionQuickActionsCard(
                character = params.character,
                readOnly = params.readOnly,
                onDamage = params.onDamage,
                onHeal = params.onHeal,
                onJumpToEquipment = params.onJumpToEquipment,
                onJumpToConditions = params.onJumpToConditions,
            )
        }
        if (params.isDeity) {
            item(key = "session_divine_acts_links") {
                SessionDivineActsLinksPanel(
                    character = params.character,
                    characters = params.characters,
                    catalog = params.catalog,
                    editable = !params.readOnly,
                    onUpdateCharacter = params.onUpdateCharacter,
                )
            }
        }
        item(key = "session_resources") {
            SessionResourcesPanel(
                character = params.character,
                compact = params.compact,
                readOnly = params.readOnly,
                allResources = params.allResources,
                onToggleAllResources = params.onToggleAllResources,
                onCommand = params.onCommand,
            )
        }
        sessionAbilitiesAndGearItems(params)
        item(key = "session_conditions") {
            SessionConditionsPanel(params.character, params.readOnly, params.onCommand)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.sessionVitalsAndResourcesItems(params: SessionBodyParams) {
    item(key = "session_overview") { SessionOverviewHeader(params.character, params.readOnly) }
    item(key = "session_actions") {
        SessionQuickActionsCard(
            character = params.character,
            readOnly = params.readOnly,
            onDamage = params.onDamage,
            onHeal = params.onHeal,
            onJumpToEquipment = params.onJumpToEquipment,
            onJumpToConditions = params.onJumpToConditions,
        )
    }
    item(key = "session_resources") {
        SessionResourcesPanel(
            character = params.character,
            compact = params.compact,
            readOnly = params.readOnly,
            allResources = params.allResources,
            onToggleAllResources = params.onToggleAllResources,
            onCommand = params.onCommand,
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.sessionTacticalDeckItems(params: SessionBodyParams) {
    if (params.isDeity) {
        item(key = "session_divine_acts_links") {
            SessionDivineActsLinksPanel(
                character = params.character,
                characters = params.characters,
                catalog = params.catalog,
                editable = !params.readOnly,
                onUpdateCharacter = params.onUpdateCharacter,
            )
        }
    }
    sessionAbilitiesAndGearItems(params)
}

private fun androidx.compose.foundation.lazy.LazyListScope.sessionAbilitiesAndGearItems(params: SessionBodyParams) {
    item(key = "session_ability_filters") {
        SessionAbilityFiltersPanel(
            abilityFilter = params.abilityFilter,
            favoritesOnly = params.favoritesOnly,
            availableOnly = params.availableOnly,
            filteredCount = params.filteredEntries.size,
            totalCount = params.entries.size,
            onAbilityFilterChange = params.onAbilityFilterChange,
            onToggleFavorites = params.onToggleFavorites,
            onToggleAvailable = params.onToggleAvailable,
            onClearFilters = params.onClearFilters,
        )
    }
    item(key = "session_ability_header") {
        SectionHeader("02", stringResource(R.string.session_ability_section))
        if (params.filteredEntries.isEmpty()) {
            Text(
                text = stringResource(R.string.session_no_abilities),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    items(params.filteredEntries, key = { "${params.character.id}:${it.key}" }) { entry ->
        SessionAbilityCard(
            entry = entry,
            compact = params.compact,
            editable = !params.readOnly,
            onToggleFavorite = { params.onToggleAbilityFavorite(entry.ability.id) },
            onUse = { params.onUseAbility(entry.ability.id) },
        )
    }
    item(key = "session_protections") { SessionProtectionsPanel(params.character) }
    item(key = "session_body") { SessionBodyPanel(params.character, params.compact) }
    item(key = "session_equipment") {
        TechPanel {
            SectionHeader("05", stringResource(R.string.session_equipment))
            SessionInventoryActions(params.character, params.readOnly, params.onCommand, params.onInventoryStateChange)
        }
    }
}

private fun filterSessionAbilities(
    entries: List<SessionAbilityEntry>,
    abilityFilter: String,
    favoritesOnly: Boolean,
    availableOnly: Boolean,
): List<SessionAbilityEntry> = entries.filter {
    (abilityFilter == ALL_ABILITIES || it.ability.kind.name == abilityFilter) &&
        (!favoritesOnly || it.ability.favorite) &&
        (!availableOnly || it.ability.available)
}

private fun buildSessionSectionIndices(isDeity: Boolean, filteredCount: Int): Map<SessionSection, Int> {
    val divineOffset = if (isDeity) 1 else 0
    return buildMap {
        put(SessionSection.OVERVIEW, 0)
        if (isDeity) put(SessionSection.DIVINE_ACTS_LINKS, 2)
        put(SessionSection.RESOURCES, 2 + divineOffset)
        put(SessionSection.ABILITIES, 3 + divineOffset)
        put(SessionSection.PROTECTIONS, 5 + divineOffset + filteredCount)
        put(SessionSection.BODY, 6 + divineOffset + filteredCount)
        put(SessionSection.EQUIPMENT, 7 + divineOffset + filteredCount)
        put(SessionSection.CONDITIONS, 8 + divineOffset + filteredCount)
    }
}

private fun resolveCurrentSessionSection(
    sectionIndices: Map<SessionSection, Int>,
    firstVisibleIndex: Int,
): SessionSection = sectionIndices.entries.lastOrNull { it.value <= firstVisibleIndex }?.key
    ?: SessionSection.OVERVIEW

private fun buildSessionAbilityEntries(character: Character): List<SessionAbilityEntry> {
    val occurrences = mutableMapOf<String, Int>()
    return character.allCanonicalAbilitiesSafely()
        .sortedWith(compareByDescending<Ability> { it.favorite }.thenBy { it.name })
        .map { ability ->
            val occurrence = occurrences.getOrDefault(ability.id, 0)
            occurrences[ability.id] = occurrence + 1
            val description = buildString {
                if (ability.effect.isNotBlank()) append(ability.effect)
                ability.mechanicalEffect?.operations.orEmpty().forEach { operation ->
                    if (isNotEmpty()) append('\n')
                    append("• ")
                    append(operation.sessionLabel())
                }
            }
            SessionAbilityEntry(ability, description, "ability:${ability.id}:$occurrence")
        }
}

@Composable
private fun SessionDivineActsLinksPanel(
    character: Character,
    characters: List<Character>,
    catalog: List<CatalogEntry>,
    editable: Boolean,
    onUpdateCharacter: (Character) -> Unit,
) {
    var error by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmRecover by rememberSaveable(character.id) { mutableStateOf(false) }

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("session_divine_acts_links_panel"),
        accent = DivinePinkAccent,
    ) {
        SdoSectionHeaderWithInfo(
            index = "00",
            title = stringResource(R.string.session_divine_acts_links),
            infoTitle = stringResource(R.string.session_divine_acts_links),
            infoItems = listOf(
                SdoInfoItem("Receptáculo", "Ative o corpo físico (2 Presença) para usar combate tático, cura e dano."),
                SdoInfoItem("Atos de Domínio", "Gaste PD diretamente na cena; CD contra PJs = 15 + Domínio + PD extras."),
                SdoInfoItem("Vínculos", "Adicione companheiros da campanha ou NPCs com Poderes e Magias concedidos."),
            ),
            accent = DivinePinkAccent,
        )
        error?.let {
            SdoInsetCard(accent = MaterialTheme.colorScheme.error) {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        DivineVesselActivationCard(
            character = character,
            editable = editable,
            onSuccess = { next ->
                error = null
                onUpdateCharacter(next)
            },
            onFailure = { error = it },
        )
        DivineDomainActsCard(
            character = character,
            editable = editable,
            onExecuteAct = { next ->
                error = null
                onUpdateCharacter(next)
            },
            onConfirmRecover = { confirmRecover = true },
            onConfirmReset = { confirmReset = true },
        )
        DivineLinksSection(
            character = character,
            characters = characters,
            catalog = catalog,
            editable = editable,
            onChange = onUpdateCharacter,
            onError = { error = it },
        )
    }

    DivineSceneConfirmationDialogs(
        character = character,
        confirmReset = editable && confirmReset,
        confirmRecover = editable && confirmRecover,
        onDismissReset = { confirmReset = false },
        onDismissRecover = { confirmRecover = false },
        onChange = { next ->
            error = null
            onUpdateCharacter(next)
        },
        onError = { error = it },
    )
}

@Composable
private fun SessionJumpBar(
    currentSection: SessionSection,
    sections: List<SessionSection>,
    sectionLabels: Map<SessionSection, String>,
    canOpenJournal: Boolean,
    onJump: (SessionSection) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenSheet: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChoiceField(
            label = stringResource(R.string.session_jump_to),
            value = currentSection,
            options = sections,
            enabled = true,
            modifier = Modifier.weight(1f).testTag("session_section_jump"),
            display = { sectionLabels.getValue(it) },
            onValue = onJump,
        )
        if (canOpenJournal) {
            SdoIconButton(onOpenJournal) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, "Abrir diário da campanha", tint = MaterialTheme.colorScheme.secondary)
            }
        }
        SdoIconButton(onOpenSheet) {
            Icon(Icons.Default.EditNote, "Abrir ficha completa")
        }
    }
}

@Composable
private fun SessionOverviewHeader(character: Character, readOnly: Boolean) {
    SdoScreenMasthead(
        eyebrow = stringResource(R.string.session_eyebrow),
        title = stringResource(R.string.session_title),
        metadata = stringResource(
            when {
                readOnly -> R.string.session_read_only
                character.dirty -> R.string.session_pending_sync
                else -> R.string.session_synced
            },
        ),
    )
}

@Composable
private fun SessionQuickActionsCard(
    character: Character,
    readOnly: Boolean,
    onDamage: () -> Unit,
    onHeal: () -> Unit,
    onJumpToEquipment: () -> Unit,
    onJumpToConditions: () -> Unit,
) {
    val vesselOperational = character.isVesselOperational()
    SdoInsetCard(
        accent = if (character.dirty) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.kinderman.sdo.ui.SdoCharacterAvatar(
                photoUri = character.photoUri,
                name = character.name,
                size = 44.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    character.name.ifBlank { "Personagem sem nome" }.uppercase(),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                SdoMetadataText(
                    text = listOf(character.race, "NV.${character.level}").filter(String::isNotBlank).joinToString(" // "),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        if (character.isConceptualDeity()) {
            SessionDeitySummaryBanner(character = character, vesselOperational = vesselOperational)
        }
        SdoMetadataText(
            text = stringResource(
                R.string.session_resources_summary,
                character.life.current,
                character.lifeMaximum,
                character.energy.current,
                character.energyMaximum,
                character.arcane.current,
                character.arcaneMaximum,
                character.currentLoad,
                character.maximumLoad,
            ),
            style = MaterialTheme.typography.labelSmall,
        )
        SessionLoadConditionBanner(character.loadCondition)
        Text(stringResource(R.string.session_quick_actions), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CharacterActionButton(stringResource(R.string.session_damage), !readOnly && vesselOperational, CharacterActionStyle.PRIMARY, Modifier.weight(1f).testTag("session_damage"), onDamage)
            CharacterActionButton(stringResource(R.string.session_heal), !readOnly && vesselOperational, CharacterActionStyle.SECONDARY, Modifier.weight(1f).testTag("session_heal"), onHeal)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CharacterActionButton(stringResource(R.string.session_quick_items), true, CharacterActionStyle.SECONDARY, Modifier.weight(1f).testTag("session_quick_items"), onJumpToEquipment)
            CharacterActionButton(stringResource(R.string.session_quick_conditions), true, CharacterActionStyle.SECONDARY, Modifier.weight(1f).testTag("session_quick_conditions"), onJumpToConditions)
        }
        if (readOnly) {
            Text(stringResource(R.string.session_controls_locked), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionDeitySummaryBanner(character: Character, vesselOperational: Boolean) {
    val pillars = character.currentDivinePillars()
    val effects = character.derivedDivineEffects()
    SdoInsetCard(accent = DivineGoldAccent, contentPadding = 10.dp, verticalSpacing = 4.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TelemetryTag(
                    "${character.divineAscension.tier.label.uppercase()} · PD ${character.destiny.current}/${character.destinyMaximum}",
                    DivineGoldAccent,
                )
                TelemetryTag("CORRUPÇÃO ${character.corruption.current}%", DivinePinkAccent)
                if (effects.domainActsBlockedByTabu) {
                    TelemetryTag("TABU VIOLADO", MaterialTheme.colorScheme.error)
                }
                if (!vesselOperational) {
                    TelemetryTag("RECEPTÁCULO OFF", MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SdoInfoButton(
                title = "Status Divino na Sessão",
                items = listOf(
                    SdoInfoItem(
                        "Pilares & Presença",
                        "ASP ${pillars.aspecto} · DOM ${pillars.dominio} · SAN ${pillars.santuario} · PRE ${pillars.presenca}. Vínculos: ${character.divineLinkLoad()}/${character.divineLinkCapacity()}.",
                    ),
                    SdoInfoItem(
                        "Receptáculo",
                        if (vesselOperational) {
                            "Corpo físico ativo — dano, cura e combate tático disponíveis."
                        } else {
                            "Corpo físico inativo — ative em Atos e Vínculos logo abaixo para combate tático."
                        },
                    ),
                ),
                accent = DivineGoldAccent,
            )
        }
        SdoMetadataText(
            text = "ASP ${pillars.aspecto} · DOM ${pillars.dominio} · SAN ${pillars.santuario} · PRE ${pillars.presenca} · VÍNCULOS ${character.divineLinkLoad()}/${character.divineLinkCapacity()}",
            color = DivinePinkAccent,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun SessionLoadConditionBanner(loadCondition: LoadCondition) {
    val message = when (loadCondition) {
        LoadCondition.OVERLOADED -> stringResource(R.string.session_overloaded) to stringResource(R.string.session_overload_details)
        LoadCondition.IMMOBILE -> stringResource(R.string.session_immobile) to stringResource(R.string.session_immobile_details)
        else -> null
    } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(message.first, color = MaterialTheme.colorScheme.error)
        if (loadCondition == LoadCondition.OVERLOADED) {
            SdoMetadataText(message.second, style = MaterialTheme.typography.labelSmall)
        } else {
            Text(message.second, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun SessionResourcesPanel(
    character: Character,
    compact: Boolean,
    readOnly: Boolean,
    allResources: Boolean,
    onToggleAllResources: () -> Unit,
    onCommand: (Character, SessionCommand) -> Unit,
) {
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        SectionHeader("01", stringResource(R.string.session_resources))
        val resources = buildSessionResources(character)
        val visibleResources = if (allResources) resources else resources.take(4)
        SessionResourceRows(
            resources = visibleResources,
            compact = compact,
            readOnly = readOnly,
            onChangeResource = { resource, next ->
                onCommand(character, SessionCommand(type = resource.operationType, resource = resource.resource, amount = next - resource.current))
            },
        )
        SdoTextButton(
            onClick = onToggleAllResources,
            modifier = Modifier.fillMaxWidth().testTag("session_toggle_resources"),
        ) { Text(stringResource(if (allResources) R.string.session_fewer_resources else R.string.session_all_resources)) }
        if (allResources) {
            MoneyControl(character.money, !readOnly, compact) { next ->
                onCommand(character, SessionCommand(type = SessionOperationType.MONEY, amount = next - character.money))
            }
        }
    }
}

@Composable
private fun SessionResourceRows(
    resources: List<SessionResourceValue>,
    compact: Boolean,
    readOnly: Boolean,
    onChangeResource: (SessionResourceValue, Int) -> Unit,
) {
    val columns = if (LocalDensity.current.fontScale > 1.2f) 1 else 2
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        resources.chunked(columns).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { resource ->
                    ResourceControl(
                        label = resource.label,
                        current = resource.current,
                        maximum = resource.maximum,
                        accent = sessionResourceAccent(resource.resource, resource.current, resource.maximum),
                        enabled = !readOnly,
                        compact = compact,
                        onChange = { next -> onChangeResource(resource, next) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun buildSessionResources(character: Character): List<SessionResourceValue> {
    val destiny = SessionResourceValue(stringResource(R.string.session_destiny), character.destiny.current, character.destinyMaximum, SessionResource.DESTINY, SessionOperationType.DESTINY)
    val corruption = SessionResourceValue(stringResource(R.string.session_corruption), character.corruption.current, character.corruption.maximum, SessionResource.CORRUPTION)
    val life = SessionResourceValue(stringResource(R.string.session_life), character.life.current, character.lifeMaximum, SessionResource.LIFE)
    val energy = SessionResourceValue(stringResource(R.string.session_energy), character.energy.current, character.energyMaximum, SessionResource.ENERGY)
    val sanity = SessionResourceValue(stringResource(R.string.session_sanity), character.sanity.current, character.sanityMaximum, SessionResource.SANITY)
    val arcane = SessionResourceValue(stringResource(R.string.session_arcane), character.arcane.current, character.arcaneMaximum, SessionResource.ARCANE)
    val exhaustion = SessionResourceValue(stringResource(R.string.session_exhaustion), character.exhaustion.current, character.exhaustion.maximum, SessionResource.EXHAUSTION)
    return if (character.isConceptualDeity()) {
        listOf(destiny, corruption, life, energy, sanity, arcane, exhaustion)
    } else {
        listOf(life, energy, sanity, arcane, destiny, exhaustion, corruption)
    }
}

@Composable
private fun SessionAbilityFiltersPanel(
    abilityFilter: String,
    favoritesOnly: Boolean,
    availableOnly: Boolean,
    filteredCount: Int,
    totalCount: Int,
    onAbilityFilterChange: (String) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleAvailable: () -> Unit,
    onClearFilters: () -> Unit,
) {
    val allAbilitiesLabel = stringResource(R.string.session_all_abilities)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChoiceField(
            label = stringResource(R.string.session_ability_filter),
            value = abilityFilter,
            options = listOf(ALL_ABILITIES) + AbilityKind.entries.map { it.name },
            enabled = true,
            modifier = Modifier.fillMaxWidth().testTag("session_ability_filter"),
            display = { value -> AbilityKind.entries.firstOrNull { it.name == value }?.label ?: allAbilitiesLabel },
            onValue = onAbilityFilterChange,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SdoFilterChip(
                label = stringResource(R.string.session_favorites),
                selected = favoritesOnly,
                onClick = onToggleFavorites,
                modifier = Modifier.weight(1f).testTag("session_favorites"),
            )
            SdoFilterChip(
                label = stringResource(R.string.session_available),
                selected = availableOnly,
                onClick = onToggleAvailable,
                modifier = Modifier.weight(1f).testTag("session_available"),
            )
        }
        if (abilityFilter != ALL_ABILITIES || favoritesOnly || availableOnly) {
            SdoTextButton(
                onClick = onClearFilters,
                modifier = Modifier.testTag("session_clear_filters"),
            ) { Text(stringResource(R.string.session_clear_filters)) }
        }
        SdoMetadataText(
            stringResource(R.string.session_ability_count, filteredCount, totalCount),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun SessionProtectionsPanel(character: Character) {
    TechPanel {
        SectionHeader("03", stringResource(R.string.session_protections))
        com.kinderman.sdo.ui.SdoResponsiveGrid(
            items = character.calculatedProtections().toList(),
            minItemWidth = 112.dp,
            maxColumns = 3,
            horizontalSpacing = 8.dp,
            verticalSpacing = 8.dp,
        ) { (name, value), itemModifier ->
            SdoInsetCard(
                modifier = itemModifier,
                contentPadding = 10.dp,
                verticalSpacing = 4.dp,
            ) {
                Text(name.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Text(value.toString(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun SessionBodyPanel(character: Character, compact: Boolean) {
    TechPanel(accent = MaterialTheme.colorScheme.error) {
        SectionHeader("04", stringResource(R.string.session_body))
        com.kinderman.sdo.ui.SdoResponsiveGrid(character.canonicalBodyState().regions, minItemWidth = 148.dp) { region, itemModifier ->
            SdoInsetCard(
                modifier = itemModifier,
                contentPadding = if (compact) 9.dp else 12.dp,
                verticalSpacing = 6.dp,
            ) {
                SdoCardTitle(region.name.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                SessionBodyStatus(region.state.label.uppercase(), region.failures)
                Text("PL ${character.localProtection(region)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SessionConditionsPanel(
    character: Character,
    readOnly: Boolean,
    onCommand: (Character, SessionCommand) -> Unit,
) {
    val conditions = character.canonicalConditions()
    TechPanel(accent = if (conditions.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) {
        SectionHeader("06", "Condições // ${conditions.size}")
        if (conditions.isEmpty()) Text("Nenhuma condição ativa.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        SessionAddCondition(readOnly) { payload ->
            onCommand(character, SessionCommand(type = SessionOperationType.CONDITION_ADD, condition = payload))
        }
        conditions.forEach { condition ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SdoMetadataText(condition.sessionLabel(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                SdoTextButton(
                    enabled = !readOnly,
                    onClick = {
                        onCommand(
                            character,
                            SessionCommand(
                                type = SessionOperationType.CONDITION_REMOVE,
                                conditionId = condition.instanceId,
                            ),
                        )
                    },
                ) { Text("REMOVER") }
            }
        }
    }
}

@Composable
private fun SessionDialogs(
    character: Character,
    entries: List<SessionAbilityEntry>,
    readOnly: Boolean,
    damageDialog: Boolean,
    healingDialog: Boolean,
    pendingAbilityId: String?,
    onDismissDamage: () -> Unit,
    onDismissHealing: () -> Unit,
    onDismissAbility: () -> Unit,
    onCommand: (Character, SessionCommand) -> Unit,
) {
    if (damageDialog) {
        DamageDialog(character, enabled = !readOnly, onDismiss = onDismissDamage) { amount, region ->
            onDismissDamage()
            if (!readOnly) onCommand(character, SessionCommand(type = SessionOperationType.DAMAGE, amount = amount, bodyRegion = region))
        }
    }
    if (healingDialog) {
        AmountDialog(stringResource(R.string.session_heal), character.life.current, character.lifeMaximum, !readOnly, onDismissHealing) { amount ->
            onDismissHealing()
            if (!readOnly) onCommand(character, SessionCommand(type = SessionOperationType.HEAL, resource = SessionResource.LIFE, amount = amount))
        }
    }
    pendingAbilityId?.let { id ->
        val ability = entries.firstOrNull { it.ability.id == id }?.ability ?: return@let
        AlertDialog(
            onDismissRequest = onDismissAbility,
            title = { Text("CONFIRMAR USO") },
            text = {
                SdoMetadataText(
                    "${ability.name} // ${abilityCostLabel(ability.cost)}. O custo será descontado antes da ação e o recurso nunca ficará negativo.",
                )
            },
            confirmButton = {
                SdoTextButton(
                    onClick = {
                        onDismissAbility()
                        onCommand(character, SessionCommand(type = SessionOperationType.ABILITY_USE, targetId = id))
                    },
                    modifier = Modifier.testTag("session_confirm_ability"),
                    enabled = !readOnly && ability.available,
                ) { Text("USAR") }
            },
            dismissButton = { SdoTextButton(onDismissAbility) { Text("CANCELAR") } },
        )
    }
}

@Composable
private fun SessionAbilityCard(
    entry: SessionAbilityEntry,
    compact: Boolean,
    editable: Boolean,
    onToggleFavorite: () -> Unit,
    onUse: () -> Unit,
) {
    var expanded by rememberSaveable(entry.ability.id) { mutableStateOf(false) }
    val accent = when {
        entry.ability.favorite -> MaterialTheme.colorScheme.tertiary
        entry.ability.available -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth(),
        accent = accent,
        contentPadding = if (compact) 11.dp else 14.dp,
        verticalSpacing = 8.dp,
    ) {
        SessionAbilityHeaderRow(
            entry = entry,
            expanded = expanded,
            editable = editable,
            onToggleFavorite = onToggleFavorite,
            onToggleExpand = { expanded = !expanded },
        )
        SessionAbilityActionRow(
            entry = entry,
            expanded = expanded,
            editable = editable,
            onUse = onUse,
        )
        if (expanded) {
            SessionAbilityExpandedDetails(entry = entry, editable = editable, onUse = onUse)
        }
    }
}

@Composable
private fun SessionAbilityHeaderRow(
    entry: SessionAbilityEntry,
    expanded: Boolean,
    editable: Boolean,
    onToggleFavorite: () -> Unit,
    onToggleExpand: () -> Unit,
) {
    val expandedLabel = stringResource(if (expanded) R.string.session_collapse_ability else R.string.session_expand_ability)
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SessionAbilityFavoriteButton(
            ability = entry.ability,
            editable = editable,
            onToggleFavorite = onToggleFavorite,
        )
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .testTag("session_ability_expand")
                .semantics { stateDescription = expandedLabel }
                .sdoClickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = entry.ability.name,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                expandedLabel,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SessionAbilityActionRow(
    entry: SessionAbilityEntry,
    expanded: Boolean,
    editable: Boolean,
    onUse: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            SessionAbilityMetadata(entry)
        }
        if (!expanded) {
            SessionAbilityQuickUseButton(available = entry.ability.available, editable = editable, onUse = onUse)
        }
    }
}

@Composable
private fun SessionAbilityFavoriteButton(
    ability: Ability,
    editable: Boolean,
    onToggleFavorite: () -> Unit,
) {
    val icon = if (ability.favorite) Icons.Default.Star else Icons.Default.StarBorder
    val description = if (ability.favorite) "Desfavoritar ${ability.name}" else "Favoritar ${ability.name}"
    val tint = if (ability.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
    SdoIconButton(
        onClick = onToggleFavorite,
        enabled = editable,
        modifier = Modifier.testTag("session_ability_favorite"),
    ) {
        Icon(imageVector = icon, contentDescription = description, tint = tint)
    }
}

@Composable
private fun SessionAbilityQuickUseButton(
    available: Boolean,
    editable: Boolean,
    onUse: () -> Unit,
) {
    val unavailableLabel = stringResource(R.string.session_unavailable)
    val semanticsModifier = if (available) Modifier else Modifier.semantics { contentDescription = unavailableLabel }
    CharacterActionButton(
        label = stringResource(if (available) R.string.session_use_short else R.string.session_unavailable_mark),
        enabled = editable && available,
        style = CharacterActionStyle.PRIMARY,
        modifier = Modifier.widthIn(min = 64.dp, max = 96.dp).testTag("session_ability_use").then(semanticsModifier),
        onClick = onUse,
    )
}

@Composable
private fun SessionAbilityExpandedDetails(
    entry: SessionAbilityEntry,
    editable: Boolean,
    onUse: () -> Unit,
) {
    val description = if (entry.description.isBlank()) stringResource(R.string.session_no_ability_details) else entry.description
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        CharacterActionButton(
            label = stringResource(if (entry.ability.available) R.string.session_use_ability else R.string.session_unavailable),
            enabled = editable && entry.ability.available,
            style = CharacterActionStyle.PRIMARY,
            modifier = Modifier.fillMaxWidth(),
            onClick = onUse,
        )
    }
}

@Composable
private fun SessionAbilityMetadata(entry: SessionAbilityEntry) {
    SdoMetadataText(
        "${entry.ability.kind.label.uppercase()} // ${abilityCostLabel(entry.ability.cost)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SessionBodyStatus(label: String, failures: Int) {
    val statusColor = if (failures > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val delimiterColor = MaterialTheme.colorScheme.onSurfaceVariant
    val countColor = MaterialTheme.colorScheme.secondary
    BasicText(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = statusColor)) { append(label) }
            withStyle(SpanStyle(color = delimiterColor)) { append(" // ") }
            withStyle(SpanStyle(color = countColor)) { append("$failures/4") }
        },
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = MaterialTheme.typography.labelSmall.fontSize),
    )
}

@Composable
private fun sessionResourceAccent(resource: SessionResource, current: Int, maximum: Int): Color {
    val criticalLife = resource == SessionResource.LIFE && maximum > 0 && current * 10 <= maximum * 3
    return when {
        criticalLife -> MaterialTheme.colorScheme.error
        resource == SessionResource.LIFE -> MaterialTheme.colorScheme.primary
        resource == SessionResource.ENERGY -> MaterialTheme.colorScheme.secondary
        resource == SessionResource.SANITY -> MaterialTheme.colorScheme.tertiary
        resource == SessionResource.ARCANE -> MaterialTheme.colorScheme.secondary
        resource == SessionResource.DESTINY -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
}

@Composable
private fun ResourceControl(
    label: String,
    current: Int,
    maximum: Int,
    accent: Color,
    enabled: Boolean,
    compact: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = CutCornerShape(topEnd = 10.dp, bottomStart = 6.dp)
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f), shape)
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text("$current/$maximum", color = accent, style = MaterialTheme.typography.titleSmall)
        }
        SdoResourceBar(current = current, maximum = maximum, accent = accent, height = 7.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SdoIconButton({ onChange(current - 1) }, enabled = enabled && current > 0, modifier = Modifier.weight(1f).heightIn(min = 44.dp)) {
                Icon(Icons.Default.Remove, stringResource(R.string.session_decrease_resource, label), tint = accent)
            }
            SdoIconButton({ onChange(current + 1) }, enabled = enabled && current < maximum, modifier = Modifier.weight(1f).heightIn(min = 44.dp)) {
                Icon(Icons.Default.Add, stringResource(R.string.session_increase_resource, label), tint = accent)
            }
        }
    }
}

@Composable
private fun MoneyControl(
    money: Int,
    enabled: Boolean,
    compact: Boolean,
    onChange: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, CutCornerShape(topEnd = 8.dp, bottomStart = 6.dp))
            .padding(if (compact) 5.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("DINHEIRO", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SdoIconButton(
                onClick = { onChange((money - 1).coerceAtLeast(0)) },
                enabled = enabled && money > 0,
                modifier = Modifier.weight(1f),
            ) { Icon(Icons.Default.Remove, "Reduzir dinheiro") }
            Text(money.toString(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            SdoIconButton(
                onClick = { onChange(money + 1) },
                enabled = enabled && money < Int.MAX_VALUE,
                modifier = Modifier.weight(1f),
            ) { Icon(Icons.Default.Add, "Aumentar dinheiro") }
        }
    }
}

@Composable
private fun DamageDialog(character: Character, enabled: Boolean, onDismiss: () -> Unit, onConfirm: (Int, BodyRegionSlot) -> Unit) {
    var amount by rememberSaveable(character.id) { mutableIntStateOf(1) }
    var regionIndex by rememberSaveable(character.id) { mutableIntStateOf(0) }
    val regions = character.canonicalBodyState().regions
    val region = regions.getOrElse(regionIndex) { character.canonicalBodyState().region(BodyRegionSlot.Torso) }
    val protection = character.localProtection(region)
    val applied = (amount - protection).coerceAtLeast(0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PRÉVIA DE DANO") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. Informe o dano")
                Stepper(amount, 0, 999, onChange = { amount = it }, modifier = Modifier.testTag("session_damage_amount"))
                Text("2. Escolha a região")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SdoTextButton({ regionIndex = (regionIndex - 1).floorMod(regions.size) }) { Text("‹") }
                    Text(region.name, modifier = Modifier.weight(1f).align(Alignment.CenterVertically))
                    SdoTextButton({ regionIndex = (regionIndex + 1).floorMod(regions.size) }) { Text("›") }
                }
                Text("3. P.L. local: $protection")
                Text("4. Resultado: $amount − $protection = $applied de Vida", color = if (applied > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Text("Nada é alterado antes da confirmação.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { SdoTextButton({ if (enabled) onConfirm(amount, region.region) }, enabled = enabled) { Text("CONFIRMAR") } },
        dismissButton = { SdoTextButton(onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun AmountDialog(title: String, current: Int, maximum: Int, enabled: Boolean, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var amount by rememberSaveable { mutableIntStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Stepper(amount, 0, 999, onChange = { amount = it })
                Text("Vida: $current → ${(current + amount).coerceAtMost(maximum)} / $maximum")
            }
        },
        confirmButton = { SdoTextButton({ if (enabled) onConfirm(amount) }, enabled = enabled) { Text("CONFIRMAR") } },
        dismissButton = { SdoTextButton(onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun Stepper(
    value: Int,
    minimum: Int,
    maximum: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        SdoIconButton({ onChange((value - 1).coerceAtLeast(minimum)) }) { Icon(Icons.Default.Remove, "Reduzir") }
        Text(value.toString(), modifier = Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
        SdoIconButton({ onChange((value + 1).coerceAtMost(maximum)) }) { Icon(Icons.Default.Add, "Aumentar") }
    }
}

private fun Int.floorMod(divisor: Int): Int = if (divisor <= 0) 0 else Math.floorMod(this, divisor)

@Composable
private fun abilityCostLabel(cost: AbilityCost): String = when (cost) {
    is AbilityCost.PowerCost -> if (cost.amount == 0) "SEM CUSTO" else "${cost.amount} ${cost.resource}"
    is AbilityCost.SpellCost -> "${cost.amount} PM"
    is AbilityCost.RuneCost -> "${cost.amount} PM"
    is AbilityCost.AshCost -> pluralStringResource(R.plurals.session_ash_cost, cost.amount, cost.amount)
}

private fun com.kinderman.sdo.domain.model.EffectOperation.sessionLabel(): String = when (this) {
    is com.kinderman.sdo.domain.model.EffectOperation.Damage -> "Dano ${damageType.label} em ${target.kind}"
    is com.kinderman.sdo.domain.model.EffectOperation.Healing -> "Recupera ${amount} de ${resource}"
    is com.kinderman.sdo.domain.model.EffectOperation.ApplyCondition -> "Aplica ${condition.kind.label}"
    is com.kinderman.sdo.domain.model.EffectOperation.AddModifier -> "Modificador ${modifier.target.kind} ${if (modifier.amount > 0) "+" else ""}${modifier.amount}"
    is com.kinderman.sdo.domain.model.EffectOperation.SpendResource -> "Gasta ${amount} ${resource}"
    is com.kinderman.sdo.domain.model.EffectOperation.ConsumeItemState -> "Consome ${amount} ${state}"
}

private fun ConditionInstance.sessionLabel(): String = buildString {
    append(name)
    intensity?.let { append(" // intensidade $it") }
    duration?.let { append(" // ${it.kind.label}"); it.turns?.let { turns -> append(" ($turns turno(s))") } }
}
