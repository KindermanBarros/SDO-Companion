package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivineFate
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.divineLinkOverloadCost
import com.kinderman.sdo.domain.model.isConceptualDeity
import com.kinderman.sdo.domain.model.withPermanentPillar
import com.kinderman.sdo.domain.model.withPillarSuppression
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoResponsiveGrid

@Composable
fun CharacterDivinePowerSection(
    character: Character,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!character.isConceptualDeity()) return
    val canEdit = editable && canChangeAscension
    val runtime = character.divineRuntime
    val current = character.currentDivinePillars()
    val cap = if (character.divineAscension.tier == DivineTier.LESSER_GOD) 4 else 5
    val excess = character.divineLinkOverloadCost()
    var selected by rememberSaveable(character.id) { mutableStateOf(DivinePillarKind.PRESENCA) }
    SdoInsetCard(
        modifier = modifier.fillMaxWidth().testTag("character_divine_power_section"),
        accent = DivineGoldAccent,
        contentPadding = 12.dp,
        verticalSpacing = 10.dp,
    ) {
        SdoMetadataText("PILARES · ATUAL / PERMANENTE", color = DivineGoldAccent)
        SdoResponsiveGrid(DivinePillarKind.entries, minItemWidth = 132.dp, maxColumns = 2) { pillar, tile ->
            SdoFilterChip(
                label = "${pillar.label} ${current.get(pillar)}/${character.divineAscension.pillars.get(pillar)}",
                selected = selected == pillar,
                onClick = { selected = pillar },
                modifier = tile,
            )
        }
        Text("Vínculos: ${character.divineLinkLoad()}/${character.divineLinkCapacity()} de capacidade")
        if (excess > 0) {
            Text("Excesso de $excess. Os vínculos foram mantidos.", color = MaterialTheme.colorScheme.error)
        }
        val permanent = character.divineAscension.pillars.get(selected)
        val persistent = runtime.pillarSuppression.get(selected)
        val temporary = runtime.scenePillarSuppression.get(selected)
        Text("${selected.label} · Permanente (0 a $cap)")
        ResourceCurrentControls(selected.label, permanent, cap, DivineGoldAccent, canEdit) {
            onChange(character.withPermanentPillar(selected, it))
        }
        Text("Supressão persistente")
        ResourceCurrentControls("supressão persistente", persistent, 5, DivinePinkAccent, canEdit) {
            onChange(character.withPillarSuppression(selected, it, sceneOnly = false))
        }
        Text("Supressão da cena")
        ResourceCurrentControls("supressão da cena", temporary, 5, DivinePinkAccent, canEdit) {
            onChange(character.withPillarSuppression(selected, it, sceneOnly = true))
        }
        if (persistent + temporary > 2) {
            Text("A redução calculada considera até 2 pontos.", color = MaterialTheme.colorScheme.error)
        }
        SdoMetadataText("ESTADO DA DEIDADE", color = DivineGoldAccent)
        if (!canEdit) {
            Text(divineFateBadgeLabel(runtime.divineFate))
            return@SdoInsetCard
        }
        SdoResponsiveGrid(DivineFate.entries, minItemWidth = 124.dp, maxColumns = 2) { fate, tile ->
            SdoFilterChip(
                label = divineFateBadgeLabel(fate),
                selected = runtime.divineFate == fate,
                onClick = { onChange(character.copy(divineRuntime = runtime.copy(divineFate = fate))) },
                modifier = tile,
            )
        }
    }
}
