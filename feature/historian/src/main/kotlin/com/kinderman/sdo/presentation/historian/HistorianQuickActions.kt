package com.kinderman.sdo.presentation.historian

import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.kinderman.sdo.ui.SdoTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.BodyRegionSlot
import com.kinderman.sdo.domain.model.CampaignAlertSettings
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.ConditionKind
import com.kinderman.sdo.domain.model.ConditionPayload
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.DurationTimeUnit
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.SessionResource
import com.kinderman.sdo.domain.model.TimedDuration
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.canonicalConditions
import com.kinderman.sdo.presentation.character.ChoiceField
import com.kinderman.sdo.presentation.character.IntegerField
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoResponsiveGrid

internal enum class QuickActionKind(val label: String) {
    DAMAGE("DANO"),
    HEAL("CURA"),
    RESOURCE("RECURSO"),
    CONDITION_ADD("+CONDIÇÃO"),
    CONDITION_REMOVE("-CONDIÇÃO"),
    REGION("FALHA"),
    MONEY("DINHEIRO"),
    DESTINY("DESTINO"),
    USAGE_RESET("REINICIAR USOS"),
    NOTE("ANOTAÇÃO"),
}

internal enum class OperationFilter(val label: String) {
    ALL("TODOS"),
    WITH_ALERTS("COM ALERTA"),
    CRITICAL("CRÍTICOS"),
    CONDITIONS("CONDIÇÕES"),
}

internal data class OperationalTelemetry(
    val alerts: List<String>,
    val isCritical: Boolean,
    val conditionCount: Int,
    val failureCount: Int,
)

internal fun evaluateOperationalTelemetry(
    character: Character,
    settings: CampaignAlertSettings,
): OperationalTelemetry {
    val typedConditions = character.canonicalConditions()
    val body = runCatching { character.canonicalBodyState() }.getOrNull()
    val failedRegions = body?.regions.orEmpty().count { it.failures > 0 }
    val failedOrgans = body?.organs.orEmpty().count { it.failures > 0 }
    val lifeCritical = isBelowThreshold(character.life.current, character.lifeMaximum, settings.lifeThresholdPercent)
    val sanityCritical = isBelowThreshold(character.sanity.current, character.sanityMaximum, settings.sanityThresholdPercent)
    val exhaustionCritical = isAtOrAboveThreshold(
        character.exhaustion.current,
        character.exhaustion.maximum,
        settings.exhaustionThresholdPercent,
    )
    val alerts = buildOperationalAlerts(
        character = character,
        settings = settings,
        lifeCritical = lifeCritical,
        sanityCritical = sanityCritical,
        exhaustionCritical = exhaustionCritical,
        conditionCount = typedConditions.size,
        hasBodyFailures = failedRegions + failedOrgans > 0,
    )
    return OperationalTelemetry(
        alerts = alerts,
        isCritical = lifeCritical || sanityCritical || exhaustionCritical,
        conditionCount = typedConditions.size,
        failureCount = failedRegions + failedOrgans,
    )
}

private fun isBelowThreshold(current: Int, maximum: Int, percent: Int): Boolean =
    maximum > 0 && current * 100 <= maximum * percent

private fun isAtOrAboveThreshold(current: Int, maximum: Int, percent: Int): Boolean =
    maximum > 0 && current * 100 >= maximum * percent

private fun buildOperationalAlerts(
    character: Character,
    settings: CampaignAlertSettings,
    lifeCritical: Boolean,
    sanityCritical: Boolean,
    exhaustionCritical: Boolean,
    conditionCount: Int,
    hasBodyFailures: Boolean,
): List<String> = listOfNotNull(
    "VIDA CRÍTICA".takeIf { lifeCritical },
    "SANIDADE CRÍTICA".takeIf { sanityCritical },
    "EXAUSTÃO ALTA".takeIf { exhaustionCritical },
    "$conditionCount CONDIÇÃO(ÕES)".takeIf { settings.alertConditions && conditionCount > 0 },
    "FALHA CORPORAL".takeIf { settings.alertBodyFailures && hasBodyFailures },
    "SYNC ANTIGO".takeIf { isStaleSync(character, settings) },
    "ALTERAÇÃO LOCAL".takeIf { character.dirty },
)

private fun isStaleSync(character: Character, settings: CampaignAlertSettings): Boolean {
    if (character.lastSyncedAt <= 0L) return false
    val staleMs = settings.staleAfterHours * 3_600_000L
    return System.currentTimeMillis() - character.lastSyncedAt > staleMs
}

internal fun SessionResource.displayLabel(): String = when (this) {
    SessionResource.LIFE -> "Vida"
    SessionResource.SANITY -> "Sanidade"
    SessionResource.ENERGY -> "Energia"
    SessionResource.ARCANE -> "Arcano"
    SessionResource.DESTINY -> "Destino"
    SessionResource.EXHAUSTION -> "Exaustão"
    SessionResource.CORRUPTION -> "Corrupção"
}

internal fun ConditionInstance.summaryLabel(): String = buildString {
    append(name.uppercase())
    intensity?.let { append(" $it") }
    duration?.let { dur ->
        append(" • ")
        append(
            when (dur.kind) {
                DurationKind.Turns -> "${dur.turns ?: 1} turno(s)"
                DurationKind.Timed -> "${dur.timed?.amount ?: 1}h"
                else -> dur.kind.label
            },
        )
    }
}

@Composable
internal fun QuickActionsDialog(
    character: Character,
    campaignCharacters: List<Character>,
    onDismiss: () -> Unit,
    onApply: (List<Pair<Character, SessionCommand>>) -> Unit,
    initialAction: QuickActionKind? = null,
    writable: Boolean = true,
) {
    var selected by rememberSaveable(character.id, initialAction) { mutableStateOf(initialAction) }
    var amount by rememberSaveable(character.id) { mutableIntStateOf(1) }
    var negativeDelta by rememberSaveable(character.id) { mutableStateOf(false) }
    var label by rememberSaveable(character.id) { mutableStateOf("") }
    var selectedCondition by remember { mutableStateOf(ConditionKind.Abalado) }
    var durationKind by remember { mutableStateOf(DurationKind.Scene) }
    var durationAmount by rememberSaveable(character.id) { mutableIntStateOf(1) }
    var conditionIntensity by rememberSaveable(character.id) { mutableIntStateOf(0) }
    var resource by remember { mutableStateOf(SessionResource.ENERGY) }
    var regionIndex by rememberSaveable(character.id) { mutableIntStateOf(0) }
    var selectedTargetIds by remember(character.id) { mutableStateOf(setOf(character.id)) }

    val targets = remember(campaignCharacters, selectedTargetIds, character) {
        campaignCharacters.filter { it.id in selectedTargetIds }.ifEmpty { listOf(character) }
    }
    val regions = character.canonicalBodyState().regions
    val region = regions.getOrNull(regionIndex)
    val signedAmount = if (negativeDelta) -amount else amount

    val removableConditions = remember(targets) {
        targets.flatMap { it.canonicalConditions() }.distinctBy { it.name.lowercase() }
    }
    var conditionToRemoveName by remember(removableConditions) {
        mutableStateOf(removableConditions.firstOrNull()?.name.orEmpty())
    }
    val canBuildCommand = canBuildQuickAction(selected, conditionToRemoveName, targets)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.imePadding(),
        title = {
            Text(
                if (targets.size > 1) "AÇÃO RÁPIDA // ${targets.size} FICHAS"
                else "AÇÃO RÁPIDA // ${character.name.uppercase()}",
            )
        },
        text = {
            QuickActionsDialogBody(
                character = character,
                campaignCharacters = campaignCharacters,
                targets = targets,
                selectedTargetIds = selectedTargetIds,
                selected = selected,
                writable = writable,
                amount = amount,
                negativeDelta = negativeDelta,
                label = label,
                resource = resource,
                regionName = region?.name,
                hasRegions = regions.isNotEmpty(),
                selectedCondition = selectedCondition,
                durationKind = durationKind,
                durationAmount = durationAmount,
                conditionIntensity = conditionIntensity,
                removableConditions = removableConditions,
                conditionToRemoveName = conditionToRemoveName,
                onSelectAction = { selected = it },
                onUpdateTargets = { selectedTargetIds = it },
                onAmountChange = { amount = it },
                onNegativeDeltaChange = { negativeDelta = it },
                onLabelChange = { label = it },
                onResourceChange = { resource = it },
                onNextRegion = { if (regions.isNotEmpty()) regionIndex = (regionIndex + 1) % regions.size },
                onConditionChange = { selectedCondition = it },
                onDurationKindChange = { durationKind = it },
                onDurationAmountChange = { durationAmount = it },
                onConditionIntensityChange = { conditionIntensity = it },
                onConditionToRemoveChange = { conditionToRemoveName = it },
            )
        },
        confirmButton = {
            SdoActionButton(
                label = "APLICAR",
                onClick = {
                    val kind = selected ?: return@SdoActionButton
                    val request = QuickActionRequest(
                        kind = kind,
                        amount = amount,
                        signedAmount = signedAmount,
                        resource = resource,
                        region = region?.region,
                        selectedCondition = selectedCondition,
                        conditionIntensity = conditionIntensity,
                        durationKind = durationKind,
                        durationAmount = durationAmount,
                        conditionToRemoveName = conditionToRemoveName,
                        reason = label,
                    )
                    val commands = buildQuickActionCommands(request, targets)
                    if (commands.isNotEmpty()) onApply(commands)
                },
                enabled = writable && canBuildCommand,
                style = SdoActionStyle.PRIMARY,
            )
        },
        dismissButton = { SdoActionButton("CANCELAR", onDismiss) },
    )
}

@Composable
private fun QuickActionsDialogBody(
    character: Character,
    campaignCharacters: List<Character>,
    targets: List<Character>,
    selectedTargetIds: Set<String>,
    selected: QuickActionKind?,
    writable: Boolean,
    amount: Int,
    negativeDelta: Boolean,
    label: String,
    resource: SessionResource,
    regionName: String?,
    hasRegions: Boolean,
    selectedCondition: ConditionKind,
    durationKind: DurationKind,
    durationAmount: Int,
    conditionIntensity: Int,
    removableConditions: List<ConditionInstance>,
    conditionToRemoveName: String,
    onSelectAction: (QuickActionKind) -> Unit,
    onUpdateTargets: (Set<String>) -> Unit,
    onAmountChange: (Int) -> Unit,
    onNegativeDeltaChange: (Boolean) -> Unit,
    onLabelChange: (String) -> Unit,
    onResourceChange: (SessionResource) -> Unit,
    onNextRegion: () -> Unit,
    onConditionChange: (ConditionKind) -> Unit,
    onDurationKindChange: (DurationKind) -> Unit,
    onDurationAmountChange: (Int) -> Unit,
    onConditionIntensityChange: (Int) -> Unit,
    onConditionToRemoveChange: (String) -> Unit,
) {
    val summaryText = selected?.let { kind ->
        val targetLabel = if (targets.size > 1) "${targets.size} personagens" else character.name
        "${kind.label} // $targetLabel"
    } ?: "Selecione uma ação acima."
    Column(
        Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("1. ESCOLHA A AÇÃO", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            QuickActionKind.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { action ->
                        SdoFilterChip(
                            label = action.label,
                            selected = selected == action,
                            onClick = { onSelectAction(action) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (campaignCharacters.size > 1) {
            QuickActionTargetSelector(
                character = character,
                campaignCharacters = campaignCharacters,
                selectedTargetIds = selectedTargetIds,
                selectedCount = targets.size,
                onUpdateTargets = onUpdateTargets,
            )
        }
        Text("2. DEFINA OS DADOS", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        QuickActionDataInputs(
            selected = selected,
            writable = writable,
            amount = amount,
            negativeDelta = negativeDelta,
            resource = resource,
            regionName = regionName,
            hasRegions = hasRegions,
            selectedCondition = selectedCondition,
            durationKind = durationKind,
            durationAmount = durationAmount,
            conditionIntensity = conditionIntensity,
            removableConditions = removableConditions,
            conditionToRemoveName = conditionToRemoveName,
            onAmountChange = onAmountChange,
            onNegativeDeltaChange = onNegativeDeltaChange,
            onResourceChange = onResourceChange,
            onNextRegion = onNextRegion,
            onConditionChange = onConditionChange,
            onDurationKindChange = onDurationKindChange,
            onDurationAmountChange = onDurationAmountChange,
            onConditionIntensityChange = onConditionIntensityChange,
            onConditionToRemoveChange = onConditionToRemoveChange,
        )
        HudTextField("Motivo / anotação", label, enabled = writable, onValue = onLabelChange)
        Text("3. CONFIRME", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Text(text = summaryText, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun canBuildQuickAction(
    selected: QuickActionKind?,
    conditionToRemoveName: String,
    targets: List<Character>,
): Boolean = when (selected) {
    null -> false
    QuickActionKind.CONDITION_REMOVE -> conditionToRemoveName.isNotBlank() &&
        targets.any { target ->
            target.canonicalConditions().any { it.name.equals(conditionToRemoveName, ignoreCase = true) }
        }
    else -> true
}

@Composable
private fun QuickActionTargetSelector(
    character: Character,
    campaignCharacters: List<Character>,
    selectedTargetIds: Set<String>,
    selectedCount: Int,
    onUpdateTargets: (Set<String>) -> Unit,
) {
    Text("ALVOS ($selectedCount/${campaignCharacters.size})", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
    SdoResponsiveGrid(listOf("CURRENT", "ALL"), minItemWidth = 120.dp) { mode, modifier ->
        when (mode) {
            "CURRENT" -> SdoActionButton("SOMENTE ATUAL", { onUpdateTargets(setOf(character.id)) }, modifier)
            else -> SdoActionButton(
                "TODOS (${campaignCharacters.size})",
                { onUpdateTargets(campaignCharacters.mapTo(linkedSetOf(), Character::id)) },
                modifier,
            )
        }
    }
    SdoResponsiveGrid(campaignCharacters, minItemWidth = 120.dp) { member, modifier ->
        val isSelected = member.id in selectedTargetIds
        SdoFilterChip(
            label = member.name.ifBlank { "Sem nome" },
            selected = isSelected,
            onClick = {
                val next = if (isSelected && selectedTargetIds.size > 1) selectedTargetIds - member.id else selectedTargetIds + member.id
                onUpdateTargets(next)
            },
            modifier = modifier,
        )
    }
}

private val amountActionKinds = setOf(
    QuickActionKind.DAMAGE,
    QuickActionKind.HEAL,
    QuickActionKind.RESOURCE,
    QuickActionKind.REGION,
    QuickActionKind.MONEY,
    QuickActionKind.DESTINY,
)

private val signedActionKinds = setOf(
    QuickActionKind.RESOURCE,
    QuickActionKind.MONEY,
    QuickActionKind.DESTINY,
)

@Composable
private fun QuickActionDataInputs(
    selected: QuickActionKind?,
    writable: Boolean,
    amount: Int,
    negativeDelta: Boolean,
    resource: SessionResource,
    regionName: String?,
    hasRegions: Boolean,
    selectedCondition: ConditionKind,
    durationKind: DurationKind,
    durationAmount: Int,
    conditionIntensity: Int,
    removableConditions: List<ConditionInstance>,
    conditionToRemoveName: String,
    onAmountChange: (Int) -> Unit,
    onNegativeDeltaChange: (Boolean) -> Unit,
    onResourceChange: (SessionResource) -> Unit,
    onNextRegion: () -> Unit,
    onConditionChange: (ConditionKind) -> Unit,
    onDurationKindChange: (DurationKind) -> Unit,
    onDurationAmountChange: (Int) -> Unit,
    onConditionIntensityChange: (Int) -> Unit,
    onConditionToRemoveChange: (String) -> Unit,
) {
    if (selected in amountActionKinds) {
        QuickActionAmountCard(
            amount = amount,
            supportsSign = selected in signedActionKinds,
            negativeDelta = negativeDelta,
            onAmountChange = onAmountChange,
            onNegativeDeltaChange = onNegativeDeltaChange,
        )
    }
    if (selected == QuickActionKind.RESOURCE) {
        ChoiceField("Recurso", resource, SessionResource.entries, writable, display = { it.displayLabel() }, onValue = onResourceChange)
    }
    if (selected == QuickActionKind.DAMAGE || selected == QuickActionKind.REGION) {
        SdoActionButton(
            label = "REGIÃO // ${regionName?.uppercase() ?: "NENHUMA"}",
            onClick = onNextRegion,
            modifier = Modifier.fillMaxWidth(),
            enabled = hasRegions,
        )
    }
    if (selected == QuickActionKind.CONDITION_ADD) {
        QuickActionConditionAddFields(
            writable = writable,
            selectedCondition = selectedCondition,
            durationKind = durationKind,
            durationAmount = durationAmount,
            conditionIntensity = conditionIntensity,
            onConditionChange = onConditionChange,
            onDurationKindChange = onDurationKindChange,
            onDurationAmountChange = onDurationAmountChange,
            onConditionIntensityChange = onConditionIntensityChange,
        )
    }
    if (selected == QuickActionKind.CONDITION_REMOVE) {
        QuickActionConditionRemovePicker(
            removableConditions = removableConditions,
            selectedName = conditionToRemoveName,
            onSelect = onConditionToRemoveChange,
        )
    }
}

@Composable
private fun QuickActionAmountCard(
    amount: Int,
    supportsSign: Boolean,
    negativeDelta: Boolean,
    onAmountChange: (Int) -> Unit,
    onNegativeDeltaChange: (Boolean) -> Unit,
) {
    SdoInsetCard(verticalSpacing = 8.dp) {
        val displayValue = when {
            supportsSign && negativeDelta -> "-$amount"
            supportsSign -> "+$amount"
            else -> "$amount"
        }
        SdoCardTitle("VALOR // $displayValue", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        if (supportsSign) {
            SdoResponsiveGrid(listOf("ADD", "SUB"), minItemWidth = 126.dp) { sign, modifier ->
                when (sign) {
                    "ADD" -> SdoFilterChip("RESTAURAR (+)", !negativeDelta, { onNegativeDeltaChange(false) }, modifier)
                    else -> SdoFilterChip("GASTAR / REDUZIR (−)", negativeDelta, { onNegativeDeltaChange(true) }, modifier)
                }
            }
        }
        SdoResponsiveGrid(listOf("DECREASE", "INCREASE"), minItemWidth = 126.dp) { action, modifier ->
            when (action) {
                "DECREASE" -> SdoActionButton("DIMINUIR", { onAmountChange((amount - 1).coerceAtLeast(1)) }, modifier)
                else -> SdoActionButton("AUMENTAR", { onAmountChange(amount + 1) }, modifier)
            }
        }
    }
}

@Composable
private fun QuickActionConditionAddFields(
    writable: Boolean,
    selectedCondition: ConditionKind,
    durationKind: DurationKind,
    durationAmount: Int,
    conditionIntensity: Int,
    onConditionChange: (ConditionKind) -> Unit,
    onDurationKindChange: (DurationKind) -> Unit,
    onDurationAmountChange: (Int) -> Unit,
    onConditionIntensityChange: (Int) -> Unit,
) {
    ChoiceField("Condição", selectedCondition, ConditionKind.entries, writable, display = { it.label }, onValue = onConditionChange)
    ChoiceField("Duração", durationKind, DurationKind.entries, writable, display = { it.label }, onValue = onDurationKindChange)
    IntegerField("Intensidade (0 = padrão)", conditionIntensity, writable) { onConditionIntensityChange(it.coerceAtLeast(0)) }
    if (durationKind == DurationKind.Turns || durationKind == DurationKind.Timed) {
        IntegerField(
            label = if (durationKind == DurationKind.Turns) "Quantidade de turnos" else "Horas",
            value = durationAmount,
            enabled = writable,
        ) { onDurationAmountChange(it.coerceAtLeast(1)) }
    }
}

@Composable
private fun QuickActionConditionRemovePicker(
    removableConditions: List<ConditionInstance>,
    selectedName: String,
    onSelect: (String) -> Unit,
) {
    if (removableConditions.isEmpty()) {
        SdoMetadataText("Nenhuma condição ativa nos alvos selecionados.")
    } else {
        SdoResponsiveGrid(removableConditions, minItemWidth = 132.dp) { cond, modifier ->
            SdoFilterChip(
                label = cond.name.uppercase(),
                selected = cond.name.equals(selectedName, ignoreCase = true),
                onClick = { onSelect(cond.name) },
                modifier = modifier,
            )
        }
    }
}

private data class QuickActionRequest(
    val kind: QuickActionKind,
    val amount: Int,
    val signedAmount: Int,
    val resource: SessionResource,
    val region: BodyRegionSlot?,
    val selectedCondition: ConditionKind,
    val conditionIntensity: Int,
    val durationKind: DurationKind,
    val durationAmount: Int,
    val conditionToRemoveName: String,
    val reason: String,
)

private fun buildQuickActionCommands(
    request: QuickActionRequest,
    targets: List<Character>,
): List<Pair<Character, SessionCommand>> = targets.mapNotNull { target ->
    buildSingleQuickActionCommand(request, target)?.let { target to it }
}

private fun buildSingleQuickActionCommand(
    request: QuickActionRequest,
    target: Character,
): SessionCommand? = when (request.kind) {
    QuickActionKind.DAMAGE -> SessionCommand(type = SessionOperationType.DAMAGE, amount = request.amount, bodyRegion = request.region, reason = request.reason)
    QuickActionKind.HEAL -> SessionCommand(type = SessionOperationType.HEAL, amount = request.amount, resource = SessionResource.LIFE, reason = request.reason)
    QuickActionKind.RESOURCE -> SessionCommand(type = SessionOperationType.RESOURCE, amount = request.signedAmount, resource = request.resource, reason = request.reason)
    QuickActionKind.CONDITION_ADD -> buildAddConditionCommand(request)
    QuickActionKind.CONDITION_REMOVE -> buildRemoveConditionCommand(request, target)
    QuickActionKind.REGION -> SessionCommand(type = SessionOperationType.REGION_FAILURE, amount = request.amount, bodyRegion = request.region, reason = request.reason)
    QuickActionKind.MONEY -> SessionCommand(type = SessionOperationType.MONEY, amount = request.signedAmount, reason = request.reason)
    QuickActionKind.DESTINY -> SessionCommand(type = SessionOperationType.DESTINY, amount = request.signedAmount, resource = SessionResource.DESTINY, reason = request.reason)
    QuickActionKind.USAGE_RESET -> SessionCommand(type = SessionOperationType.USAGE_RESET, detail = request.reason.ifBlank { "Reinício de cena/descanso" }, reason = request.reason)
    QuickActionKind.NOTE -> SessionCommand(type = SessionOperationType.NOTE, label = request.reason.ifBlank { "Anotação do Historiador" }, detail = "Registro operacional", reason = request.reason)
}

private fun buildAddConditionCommand(request: QuickActionRequest): SessionCommand {
    val duration = when (request.durationKind) {
        DurationKind.Turns -> Duration(request.durationKind, turns = request.durationAmount)
        DurationKind.Timed -> Duration(request.durationKind, timed = TimedDuration(request.durationAmount, DurationTimeUnit.Hours))
        else -> Duration(request.durationKind)
    }
    return SessionCommand(
        type = SessionOperationType.CONDITION_ADD,
        condition = ConditionPayload(
            kind = request.selectedCondition,
            intensity = request.conditionIntensity.takeIf { it > 0 },
            duration = duration,
        ),
        reason = request.reason,
    )
}

private fun buildRemoveConditionCommand(
    request: QuickActionRequest,
    target: Character,
): SessionCommand? {
    val match = target.canonicalConditions().firstOrNull {
        it.name.equals(request.conditionToRemoveName, ignoreCase = true)
    } ?: return null
    return SessionCommand(
        type = SessionOperationType.CONDITION_REMOVE,
        conditionId = match.instanceId,
        targetId = match.instanceId.value,
        reason = request.reason.ifBlank { "Removida pelo Historiador" },
    )
}

@PreviewLightDark
@Composable
private fun QuickActionsDialogPreview() {
    SdoTheme {
        QuickActionsDialog(
            character = Character(id = "char-1", name = "Kaelen Vance"),
            campaignCharacters = emptyList(),
            onDismiss = {},
            onApply = {},
        )
    }
}
