package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoField
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInfoItem
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.sdoClickable

internal val divinePassiveKeywordInfoItems: List<SdoInfoItem> = listOf(
    SdoInfoItem(
        title = "Aspecto · Domínio · Santuário · Presença",
        body = "Os quatro Pilares Divinos: Aspecto rege corpo/mente mítica; Domínio rege o conceito governado; Santuário rege território consagrado; Presença rege vínculos, Arautos e densidade espiritual.",
        badge = "PILARES",
    ),
    SdoInfoItem(
        title = "Imunidade Conceitual",
        body = "Proteção inata contra efeitos mundanos ou ligados ao conceito (sem gastar PD). Poderes de outra Deidade ainda podem contestar em Choque Divino.",
        badge = "CATEGORIA",
    ),
    SdoInfoItem(
        title = "Sentido Divino",
        body = "Percepção sobrenatural contínua através do Domínio, Santuário, Âncoras ou natureza espiritual de criaturas e relíquias.",
        badge = "CATEGORIA",
    ),
    SdoInfoItem(
        title = "Autoridade de Domínio & Lei do Santuário",
        body = "Autoridade de Domínio molda naturalmente o conceito ao redor da deidade; Lei do Santuário dita regras absolutas dentro do território consagrado.",
        badge = "CATEGORIA",
    ),
    SdoInfoItem(
        title = "Soberania de Presença & Marca / Eco",
        body = "Soberania de Presença reforça espírito, sonhos e laços com Arautos; Marca / Eco define efeitos duradouros ligados ao Nome, juramentos ou relíquias.",
        badge = "CATEGORIA",
    ),
    SdoInfoItem(
        title = "Escopo (Onde / Quando vale)",
        body = "Sempre Ativa (constante), Com Receptáculo Ativo (enquanto o corpo físico estiver ativo), No Santuário, Perto de Âncora ou Por Gatilho.",
        badge = "ESCOPO",
    ),
    SdoInfoItem(
        title = "Gatilho & Limite",
        body = "Gatilho indica a situação em que a passiva entra em cena. Limite define o contrajogo (armas místicas, Choque Divino ou restrição de Deus Maior).",
        badge = "REGRAS",
    ),
)

internal val divineDomainActKeywordInfoItems: List<SdoInfoItem> = listOf(
    SdoInfoItem(
        title = "Custo em PD (0 a 7 PD)",
        body = "0 PD: Milagre Fantasma (sinais e floreios livres). 1–2 PD: Ato Menor local. 3–4 PD: Ato Maior regional. 5 PD: Ato Mítico / Intervenção Direta. 7 PD: Apagamento (exclusivo de Deus Maior).",
        badge = "ESCALA",
    ),
    SdoInfoItem(
        title = "Execução (Livre · Ação · Reação · Turno)",
        body = "Define o tempo em cena para canalizar o ato: Livre (instantâneo sem consumir ação), Ação (no turno), Reação (resposta imediata a um gatilho) ou Turno completo.",
        badge = "EXECUÇÃO",
    ),
    SdoInfoItem(
        title = "Alcance & Duração",
        body = "Alcance indica onde o milagre atua (Pessoal, Curto, Médio, Longo ou Indefinido/Regional). Duração indica quanto tempo o efeito persiste (Instantâneo, Cena ou Sessão).",
        badge = "ESCOPO",
    ),
    SdoInfoItem(
        title = "Resistência & Choque Divino",
        body = "Contra ambiente e mortais comuns, o ato ocorre sem rolagem. PJs relutantes resistem com CD = 15 + Pilar + PD extras. Deidade vs. Deidade compara Pilar + PD (desempate: Santuário, depois categoria).",
        badge = "DISPUTA",
    ),
    SdoInfoItem(
        title = "Condições de Uso",
        body = "Exige saldo de PD suficiente, estado não Selado/Apagado e Tabu intacto na cena (violar o Tabu custa −2 PD e bloqueia Atos até o fim da cena).",
        badge = "CONDIÇÕES",
    ),
)

@Composable
internal fun DivineCatalogPickerDialog(
    title: String,
    accent: Color,
    searchLabel: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedPillar: String?,
    onSelectPillar: (String?) -> Unit,
    resultSummary: String,
    infoTitle: String,
    infoSummary: String,
    infoItems: List<SdoInfoItem>,
    onDismiss: () -> Unit,
    searchTestTag: String? = null,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            shape = divineDialogShape(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxSize()) {
                DivineCatalogPickerHeader(
                    title = title,
                    accent = accent,
                    infoTitle = infoTitle,
                    infoSummary = infoSummary,
                    infoItems = infoItems,
                    onDismiss = onDismiss,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SdoField(
                        label = searchLabel,
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { mod -> if (searchTestTag != null) mod.testTag(searchTestTag) else mod },
                    )
                    DivinePillarFilterRow(
                        selectedPillar = selectedPillar,
                        spacing = 6.dp,
                        onSelectPillar = onSelectPillar,
                    )
                    SdoMetadataText(
                        text = resultSummary,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun DivineCatalogPickerHeader(
    title: String,
    accent: Color,
    infoTitle: String,
    infoSummary: String,
    infoItems: List<SdoInfoItem>,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = accent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        SdoInfoButton(
            title = infoTitle,
            summary = infoSummary,
            items = infoItems,
            accent = accent,
        )
        SdoTextButton(onClick = onDismiss) { Text("Fechar") }
    }
}

@Composable
internal fun ExpandableDivinePickerCard(
    title: String,
    accent: Color,
    expanded: Boolean,
    alreadyAdded: Boolean,
    actionTestTag: String,
    addLabel: String,
    addedLabel: String,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
    badges: @Composable () -> Unit,
    expandedContent: @Composable () -> Unit,
) {
    SdoInsetCard(
        accent = if (alreadyAdded) MaterialTheme.colorScheme.outlineVariant else accent,
        contentPadding = 10.dp,
        verticalSpacing = 6.dp,
    ) {
        ExpandableDivinePickerHeader(
            title = title,
            expanded = expanded,
            alreadyAdded = alreadyAdded,
            actionTestTag = actionTestTag,
            onToggleExpand = onToggleExpand,
            onSelect = onSelect,
            badges = badges,
        )
        if (expanded) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            expandedContent()
            SdoButton(
                onClick = onSelect,
                enabled = !alreadyAdded,
                modifier = Modifier.fillMaxWidth().testTag(actionTestTag),
            ) {
                Text(if (alreadyAdded) addedLabel else addLabel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandableDivinePickerHeader(
    title: String,
    expanded: Boolean,
    alreadyAdded: Boolean,
    actionTestTag: String,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
    badges: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sdoClickable(onClick = onToggleExpand),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) 3 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                badges()
            }
        }
        if (!expanded) {
            CompactPickerSelectButton(
                alreadyAdded = alreadyAdded,
                testTag = actionTestTag,
                onSelect = onSelect,
            )
        }
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = if (expanded) "Recolher" else "Expandir",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CompactPickerSelectButton(
    alreadyAdded: Boolean,
    testTag: String,
    onSelect: () -> Unit,
) {
    SdoOutlinedButton(
        onClick = onSelect,
        enabled = !alreadyAdded,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier.testTag(testTag),
    ) {
        Text(
            text = if (alreadyAdded) "Adicionado" else "+ Usar",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}
