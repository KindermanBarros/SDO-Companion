package com.kinderman.sdo.presentation.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.ui.CyberPanel
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.SdoChoicePanel
import com.kinderman.sdo.ui.SdoContentDensity
import com.kinderman.sdo.ui.SdoFontScale
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoThemeVariant
import com.kinderman.sdo.ui.SdoToggleOption
import com.kinderman.sdo.ui.SdoTogglePanel
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.previewColors

private const val SETTINGS_PANEL_CONTENT_TYPE = "settings-panel"

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: SdoPreferences,
    onPreferencesChange: (SdoPreferences) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val textScale = (LocalDensity.current.fontScale * preferences.fontScale.multiplier).coerceAtLeast(1f)
    val gridState = rememberLazyGridState()
    HudBackground(modifier = modifier) {
        Scaffold(
            containerColor = Color.Transparent,
        ) { padding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive((360 * textScale).dp),
                state = gridState,
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "masthead", contentType = "masthead", span = { GridItemSpan(maxLineSpan) }) {
                    SdoScreenMasthead("CFG//LOCAL", "CONFIGURAÇÕES", "PREFERÊNCIAS DO DISPOSITIVO")
                }
                settingsChoiceItems(preferences, onPreferencesChange)
                settingsToggleItems(preferences, onPreferencesChange)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.settingsToggleItems(
    preferences: SdoPreferences,
    onPreferencesChange: (SdoPreferences) -> Unit,
) {
    item(key = "interface", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        SdoTogglePanel("INTERFACE", listOf(
            SdoToggleOption("Resumir cartões", preferences.compactCards) { onPreferencesChange(preferences.copy(compactCards = it)) },
            SdoToggleOption("Recolher seções extensas", preferences.collapseLongSections) { onPreferencesChange(preferences.copy(collapseLongSections = it)) },
        ))
    }
    item(key = "sync", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        SdoTogglePanel("SINCRONIZAÇÃO E NOTIFICAÇÕES", listOf(
            SdoToggleOption("Sincronização automática", preferences.autoSync) { onPreferencesChange(preferences.copy(autoSync = it)) },
            SdoToggleOption("Alertas e entregas", preferences.notifications) { onPreferencesChange(preferences.copy(notifications = it)) },
        ))
    }
    item(key = "campaigns", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        SdoTogglePanel("CAMPANHAS", listOf(
            SdoToggleOption("Mostrar campanhas arquivadas", preferences.showArchivedCampaigns) { onPreferencesChange(preferences.copy(showArchivedCampaigns = it)) },
        ))
    }
    item(key = "local-preferences", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        CyberPanel(
            title = "Preferências locais",
            code = "LOCAL_PREFERENCES",
            summary = "A troca é imediata neste aparelho e não altera fichas, campanhas ou o Firebase.",
            accent = MaterialTheme.colorScheme.secondary,
        )
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.settingsChoiceItems(
    preferences: SdoPreferences,
    onPreferencesChange: (SdoPreferences) -> Unit,
) {
    item(key = "visual-mode", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        SdoChoicePanel(
            title = "MODO VISUAL",
            options = SdoVisualMode.entries,
            selected = preferences.visualMode,
            label = SdoVisualMode::label,
            description = SdoVisualMode::description,
            onSelect = { onPreferencesChange(preferences.copy(visualMode = it)) },
            optionBadge = { mode ->
                if (mode == SdoVisualMode.CYBERGRUNGE) {
                    TelemetryTag("ESTÁVEL · V2", MaterialTheme.colorScheme.tertiary)
                }
            },
        )
    }
    if (preferences.visualMode.allowsThemeSelection) item(key = "theme", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        ThemeSwatchGridPanel(
            selected = preferences.theme,
            onSelect = { onPreferencesChange(preferences.copy(theme = it)) },
        )
    }
    item(key = "density", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        SdoChoicePanel(
            title = "DENSIDADE",
            options = SdoContentDensity.entries,
            selected = preferences.density,
            label = SdoContentDensity::label,
            description = SdoContentDensity::description,
            onSelect = { onPreferencesChange(preferences.copy(density = it)) },
        )
    }
    item(key = "reading", contentType = SETTINGS_PANEL_CONTENT_TYPE) {
        SdoChoicePanel(
            title = "LEITURA",
            options = SdoFontScale.entries,
            selected = preferences.fontScale,
            label = SdoFontScale::label,
            description = { if (it == SdoFontScale.LARGE) "Amplia todos os textos da interface." else "Escala original da interface." },
            onSelect = { onPreferencesChange(preferences.copy(fontScale = it)) },
        )
    }
}

@Composable
private fun ThemeSwatchGridPanel(
    selected: SdoThemeVariant,
    onSelect: (SdoThemeVariant) -> Unit,
) {
    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        TelemetryTag("PALETA DE CORES")
        SdoResponsiveGrid(
            items = SdoThemeVariant.entries,
            minItemWidth = 136.dp,
            maxColumns = 2,
            horizontalSpacing = 8.dp,
            verticalSpacing = 8.dp,
        ) { variant, itemModifier ->
            ThemeSwatchCard(
                variant = variant,
                selected = variant == selected,
                onClick = { onSelect(variant) },
                modifier = itemModifier,
            )
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    variant: SdoThemeVariant,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (swatchAccent, swatchCanvas) = variant.previewColors()
    val shape = CutCornerShape(topEnd = 10.dp, bottomStart = 8.dp)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f)
    }
    Column(
        modifier = modifier
            .heightIn(min = 76.dp)
            .background(containerColor, shape)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, shape)
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(Modifier.weight(0.68f).fillMaxSize().background(swatchCanvas))
            Box(Modifier.weight(0.32f).fillMaxSize().background(swatchAccent))
        }
        Text(
            text = variant.label,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
        )
    }
}

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() {
    SdoTheme(preferences = SdoPreferences(theme = SdoThemeVariant.SYSTEM)) {
        SettingsScreen(
            preferences = SdoPreferences(theme = SdoThemeVariant.SYSTEM),
            onPreferencesChange = {},
            onBack = {},
        )
    }
}
