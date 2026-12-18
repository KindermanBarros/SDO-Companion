package com.kinderman.sdo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

/**
 * Structured entry shown inside [SdoInfoDialog] so explanatory rules and tips
 * stay 1 tap away without cluttering primary screens.
 */
data class SdoInfoItem(
    val title: String,
    val body: String,
    val badge: String = "",
)

/**
 * Reusable info icon trigger (`(i)`) that opens an [SdoInfoDialog] with structured sections.
 */
@Composable
fun SdoInfoButton(
    title: String,
    items: List<SdoInfoItem>,
    modifier: Modifier = Modifier,
    summary: String = "",
    accent: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String = "Informações sobre $title",
) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    SdoIconButton(
        onClick = { open = true },
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = contentDescription,
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
    }
    if (open) {
        SdoInfoDialog(
            title = title,
            items = items,
            onDismiss = { open = false },
            summary = summary,
            accent = accent,
        )
    }
}

/**
 * Convenience overload for a quick single-message info modal.
 */
@Composable
fun SdoInfoButton(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String = "Informações sobre $title",
) {
    SdoInfoButton(
        title = title,
        items = emptyList(),
        modifier = modifier,
        summary = message,
        accent = accent,
        contentDescription = contentDescription,
    )
}

/**
 * Reusable section header paired with an [SdoInfoButton] to keep explanations out of the main flow.
 */
@Composable
fun SdoSectionHeaderWithInfo(
    index: String,
    title: String,
    infoTitle: String,
    infoItems: List<SdoInfoItem>,
    modifier: Modifier = Modifier,
    infoButtonModifier: Modifier = Modifier,
    infoSummary: String = "",
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    if (LocalCollapsibleSectionTitle.current != null) return
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SectionHeader(index = index, title = title, modifier = Modifier.weight(1f))
        SdoInfoButton(
            title = infoTitle,
            items = infoItems,
            summary = infoSummary,
            accent = accent,
            modifier = infoButtonModifier,
        )
    }
}

/**
 * Reusable modal dialog for rules, legends, and contextual help across both Standard and Cybergrunge modes.
 */
@Composable
fun SdoInfoDialog(
    title: String,
    items: List<SdoInfoItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String = "",
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    val shape = if (cybergrunge) CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp) else SdoShapeTokens.panel

    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TelemetryTag("INFO", accent)
                SdoCardTitle(
                    text = title,
                    color = accent,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                items.forEachIndexed { index, item ->
                    if (index > 0 || summary.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    SdoInfoDialogSection(item = item, accent = accent)
                }
            }
        },
        confirmButton = {
            SdoTextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        },
    )
}

@Composable
private fun SdoInfoDialogSection(item: SdoInfoItem, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (item.badge.isNotBlank()) {
            TelemetryTag(item.badge, accent)
        }
        if (item.title.isNotBlank()) {
            SdoCardTitle(
                text = item.title,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        if (item.body.isNotBlank()) {
            Text(
                text = item.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun SdoInfoButtonPreview() {
    SdoTheme {
        SdoSectionHeaderWithInfo(
            index = "01",
            title = "Essência Divina",
            infoTitle = "Regras Divinas",
            infoSummary = "Resumo rápido das camadas de ação.",
            infoItems = listOf(
                SdoInfoItem("0 PD · À vontade", "Manifestações menores e Passivas Divinas.", badge = "CAMADA 1"),
                SdoInfoItem("PD · Atos de Domínio", "Resistência de PJ = CD 15 + Domínio + PD extras.", badge = "CAMADA 2"),
            ),
        )
    }
}
