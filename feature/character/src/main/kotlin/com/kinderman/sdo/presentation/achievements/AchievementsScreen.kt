package com.kinderman.sdo.presentation.achievements

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.AchievementCatalog
import com.kinderman.sdo.domain.model.Achievement
import com.kinderman.sdo.domain.model.AchievementIcon
import com.kinderman.sdo.domain.model.AchievementRarity
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.presentation.character.SheetTextField
import com.kinderman.sdo.ui.AchievementEmblemBadge
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoResourceBar
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.sdoClickable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val FILTER_EARNED = "EARNED"

@Composable
internal fun rememberAchievementsUiState(character: Character): AchievementsUiState {
    var search by rememberSaveable(character.id) { mutableStateOf("") }
    var filter by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var creating by rememberSaveable(character.id) { mutableStateOf(false) }
    var name by rememberSaveable(character.id) { mutableStateOf("") }
    var description by rememberSaveable(character.id) { mutableStateOf("") }
    var iconJson by rememberSaveable(character.id) { mutableStateOf("") }
    LaunchedEffect(character.id, character.achievements.custom.size) {
        if (creating && character.achievements.custom.any { it.name == name.trim() && it.description == description.trim() }) {
            creating = false
            name = ""
            description = ""
            iconJson = ""
        }
    }
    return remember(search, filter, creating, name, description, iconJson) {
        AchievementsUiState(
            search = search,
            onSearchChange = { search = it },
            filter = filter,
            onFilterChange = { filter = it },
            creating = creating,
            onCreatingChange = { creating = it },
            name = name,
            onNameChange = { name = it.take(100) },
            description = description,
            onDescriptionChange = { description = it.take(500) },
            iconJson = iconJson,
            onIconSelected = { iconJson = Json.encodeToString(it) },
        )
    }
}

internal data class AchievementsUiState(
    val search: String,
    val onSearchChange: (String) -> Unit,
    val filter: String?,
    val onFilterChange: (String?) -> Unit,
    val creating: Boolean,
    val onCreatingChange: (Boolean) -> Unit,
    val name: String,
    val onNameChange: (String) -> Unit,
    val description: String,
    val onDescriptionChange: (String) -> Unit,
    val iconJson: String,
    val onIconSelected: (AchievementIcon) -> Unit,
) {
    val selectedIcon: AchievementIcon?
        get() = runCatching { Json.decodeFromString<AchievementIcon>(iconJson) }.getOrNull()
}

@Composable
fun AchievementsSheetPanel(
    character: Character,
    editable: Boolean,
    onAward: (String) -> Unit,
    onRemove: (String) -> Unit,
    onFeature: (String?) -> Unit,
    onCreate: (String, String, AchievementIcon) -> Unit,
    onImportIcon: (Uri, (AchievementIcon) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = rememberAchievementsUiState(character)
    val compactCards = LocalSdoPreferences.current.compactCards
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportIcon(uri, ui.onIconSelected)
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding().testTag("achievements_screen"),
        contentPadding = PaddingValues(if (compactCards) 9.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compactCards) 8.dp else 12.dp),
    ) {
        achievementsSheetItems(
            character = character,
            editable = editable,
            ui = ui,
            onAward = onAward,
            onRemove = onRemove,
            onFeature = onFeature,
            onCreate = onCreate,
            onLaunchSvgPicker = { picker.launch(arrayOf("image/svg+xml", "application/octet-stream")) },
        )
    }
}

internal fun LazyListScope.achievementsSheetItems(
    character: Character,
    editable: Boolean,
    ui: AchievementsUiState,
    onAward: (String) -> Unit,
    onRemove: (String) -> Unit,
    onFeature: (String?) -> Unit,
    onCreate: (String, String, AchievementIcon) -> Unit,
    onLaunchSvgPicker: () -> Unit,
) {
    val customIds = character.achievements.custom.mapTo(mutableSetOf()) { it.id }
    val entries = AchievementCatalog.entries + character.achievements.custom
    val awards = character.achievements.awards.mapTo(mutableSetOf()) { it.achievementId }
    val featuredEntry = entries.firstOrNull { it.id == character.achievements.featuredId && it.id in awards }
    val filtered = filterAchievements(entries, awards, ui.filter, ui.search)

    item("achievements_header") {
        AchievementsHeaderPanel(
            earnedCount = awards.size,
            totalCount = entries.size,
            featuredEntry = featuredEntry,
            editable = editable,
            ui = ui,
            onFeature = onFeature,
        )
    }

    if (ui.creating) {
        item("achievements_create_form") {
            AchievementsCreateFormPanel(
                editable = editable,
                ui = ui,
                onCreate = onCreate,
                onLaunchSvgPicker = onLaunchSvgPicker,
            )
        }
    }

    if (filtered.isEmpty()) {
        item("achievements_empty") {
            SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant) {
                Text(
                    stringResource(R.string.achievement_no_results),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    items(filtered, key = { "ach_${it.id}" }) { entry ->
        AchievementEntryCard(
            entry = entry,
            earned = entry.id in awards,
            featured = character.achievements.featuredId == entry.id,
            isCustom = entry.id in customIds,
            editable = editable,
            onAward = { onAward(entry.id) },
            onRemove = { onRemove(entry.id) },
            onFeature = onFeature,
        )
    }
}

private fun filterAchievements(
    entries: List<Achievement>,
    awards: Set<String>,
    filter: String?,
    search: String,
): List<Achievement> = entries.filter { entry ->
    val matchesFilter = when (filter) {
        null -> true
        FILTER_EARNED -> entry.id in awards
        else -> entry.rarity.name == filter
    }
    matchesFilter && (entry.name.contains(search, true) || entry.description.contains(search, true))
}

@Composable
private fun AchievementsHeaderPanel(
    earnedCount: Int,
    totalCount: Int,
    featuredEntry: Achievement?,
    editable: Boolean,
    ui: AchievementsUiState,
    onFeature: (String?) -> Unit,
) {
    TechPanel(modifier = Modifier.fillMaxWidth().testTag("achievements_header")) {
        SectionHeader("18", stringResource(R.string.achievements_title))
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SdoMetadataText(
                text = stringResource(R.string.achievement_progress, earnedCount, totalCount),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
            SdoResourceBar(
                current = earnedCount,
                maximum = totalCount.coerceAtLeast(1),
                accent = MaterialTheme.colorScheme.primary,
                height = 6.dp,
            )
        }
        if (featuredEntry != null) {
            AchievementsFeaturedCard(
                featuredEntry = featuredEntry,
                editable = editable,
                onRemoveFeature = { onFeature(null) },
            )
        }
        if (!editable) {
            SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant) {
                Text(
                    stringResource(R.string.achievement_read_only),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        SheetTextField(
            label = stringResource(R.string.achievement_search),
            value = ui.search,
            placeholder = "Título ou descrição...",
            modifier = Modifier.testTag("achievement_search"),
            onValue = ui.onSearchChange,
        )
        AchievementsFilterRow(selectedFilter = ui.filter, onSelectFilter = ui.onFilterChange)
        SdoOutlinedButton(
            onClick = { ui.onCreatingChange(!ui.creating) },
            enabled = editable,
            modifier = Modifier.fillMaxWidth().testTag("achievement_create"),
        ) {
            AdaptiveSingleLineText(
                text = stringResource(if (ui.creating) R.string.achievement_close_create else R.string.achievement_create),
                style = MaterialTheme.typography.labelLarge,
                minimumSize = 8.sp,
            )
        }
    }
}

@Composable
private fun AchievementsFeaturedCard(
    featuredEntry: Achievement,
    editable: Boolean,
    onRemoveFeature: () -> Unit,
) {
    val featuredAccent = rarityColor(featuredEntry.rarity)
    SdoInsetCard(accent = featuredAccent) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AchievementEmblemBadge(
                icon = featuredEntry.icon,
                label = featuredEntry.name,
                accent = featuredAccent,
                iconSize = 26.dp,
                selected = true,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TelemetryTag(stringResource(R.string.achievement_featured_active), featuredAccent)
                Text(
                    featuredEntry.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        if (editable) {
            SdoOutlinedButton(onClick = onRemoveFeature) {
                Text(stringResource(R.string.achievement_remove_adornment))
            }
        }
    }
}

@Composable
private fun AchievementsFilterRow(
    selectedFilter: String?,
    onSelectFilter: (String?) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item("filter_all") {
            SdoFilterChip(stringResource(R.string.achievement_all), selectedFilter == null, { onSelectFilter(null) })
        }
        item("filter_earned") {
            SdoFilterChip(
                stringResource(R.string.achievement_earned_filter),
                selectedFilter == FILTER_EARNED,
                { onSelectFilter(if (selectedFilter == FILTER_EARNED) null else FILTER_EARNED) },
            )
        }
        items(AchievementRarity.entries, key = { it.name }) { value ->
            SdoFilterChip(
                stringResource(rarityLabel(value)),
                selectedFilter == value.name,
                { onSelectFilter(if (selectedFilter == value.name) null else value.name) },
            )
        }
    }
}

@Composable
private fun AchievementsCreateFormPanel(
    editable: Boolean,
    ui: AchievementsUiState,
    onCreate: (String, String, AchievementIcon) -> Unit,
    onLaunchSvgPicker: () -> Unit,
) {
    val selectedIcon = ui.selectedIcon
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        TelemetryTag("CONQUISTA MANUAL // NOVA", MaterialTheme.colorScheme.secondary)
        SheetTextField(
            label = stringResource(R.string.achievement_name),
            value = ui.name,
            onValue = ui.onNameChange,
        )
        SheetTextField(
            label = stringResource(R.string.achievement_description),
            value = ui.description,
            multiline = true,
            onValue = ui.onDescriptionChange,
        )
        SdoMetadataText(
            text = stringResource(R.string.achievement_choose_icon).uppercase(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AchievementCatalog.entries, key = { it.id }) { entry ->
                val isSelected = selectedIcon == entry.icon
                AchievementEmblemBadge(
                    icon = entry.icon,
                    label = entry.name,
                    accent = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    iconSize = 28.dp,
                    selected = isSelected,
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("achievement_icon_${entry.id}")
                        .sdoClickable { ui.onIconSelected(entry.icon) },
                )
            }
        }
        SdoOutlinedButton(
            onClick = onLaunchSvgPicker,
            modifier = Modifier.testTag("achievement_import_svg"),
        ) {
            Text(stringResource(R.string.achievement_import_svg))
        }
        Text(
            stringResource(R.string.achievement_svg_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        if (selectedIcon != null) {
            AchievementSelectedIconPreview(selectedIcon)
        }
        SdoButton(
            onClick = { onCreate(ui.name, ui.description, requireNotNull(selectedIcon)) },
            enabled = editable && ui.name.isNotBlank() && ui.description.isNotBlank() && selectedIcon != null,
            modifier = Modifier.testTag("achievement_save_custom"),
        ) {
            Text(stringResource(R.string.achievement_save))
        }
    }
}

@Composable
private fun AchievementSelectedIconPreview(selectedIcon: AchievementIcon) {
    SdoInsetCard(accent = MaterialTheme.colorScheme.primary) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AchievementEmblemBadge(
                icon = selectedIcon,
                label = stringResource(R.string.achievement_selected_icon),
                accent = MaterialTheme.colorScheme.primary,
                iconSize = 28.dp,
                selected = true,
            )
            Text(
                stringResource(R.string.achievement_selected_icon),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun AchievementEntryCard(
    entry: Achievement,
    earned: Boolean,
    featured: Boolean,
    isCustom: Boolean,
    editable: Boolean,
    onAward: () -> Unit,
    onRemove: () -> Unit,
    onFeature: (String?) -> Unit,
) {
    val rarityAccent = rarityColor(entry.rarity)
    val cardAccent = if (earned) rarityAccent else MaterialTheme.colorScheme.outlineVariant
    val badgeAccent = if (earned) rarityAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val titleColor = if (earned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth().testTag("achievement_${entry.id}"),
        accent = cardAccent,
        contentPadding = 12.dp,
        verticalSpacing = 8.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            AchievementEmblemBadge(
                icon = entry.icon,
                label = entry.name,
                accent = badgeAccent,
                iconSize = 28.dp,
                selected = featured,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AchievementEntryBadges(entry, earned, isCustom, rarityAccent)
                Text(entry.name, color = titleColor, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        AchievementEntryActionsRow(
            entry = entry,
            earned = earned,
            featured = featured,
            isCustom = isCustom,
            editable = editable,
            onAward = onAward,
            onRemove = onRemove,
            onFeature = onFeature,
        )
    }
}

@Composable
private fun AchievementEntryActionsRow(
    entry: Achievement,
    earned: Boolean,
    featured: Boolean,
    isCustom: Boolean,
    editable: Boolean,
    onAward: () -> Unit,
    onRemove: () -> Unit,
    onFeature: (String?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AchievementEntryAction(
            earned = earned,
            featured = featured,
            editable = editable,
            onAward = onAward,
            onToggleFeature = { onFeature(if (featured) null else entry.id) },
            modifier = Modifier.weight(1f),
        )
        if (editable && (earned || isCustom)) {
            AchievementRemoveButton(
                entry = entry,
                isCustom = isCustom,
                onRemove = onRemove,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AchievementRemoveButton(
    entry: Achievement,
    isCustom: Boolean,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmRemoval by rememberSaveable { mutableStateOf(false) }
    SdoTextButton(
        onClick = { confirmRemoval = true },
        modifier = modifier.testTag("achievement_remove_${entry.id}"),
    ) {
        AdaptiveSingleLineText(
            text = stringResource(R.string.achievement_remove),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelLarge,
            minimumSize = 7.sp,
        )
    }
    if (confirmRemoval) {
        AchievementRemovalDialog(
            entryName = entry.name,
            isCustom = isCustom,
            onDismiss = { confirmRemoval = false },
            onConfirm = {
                confirmRemoval = false
                onRemove()
            },
        )
    }
}

@Composable
private fun AchievementRemovalDialog(
    entryName: String,
    isCustom: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val message = if (isCustom) {
        R.string.achievement_remove_custom_confirm
    } else {
        R.string.achievement_remove_confirm
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.achievement_remove)) },
        text = { Text(stringResource(message, entryName)) },
        dismissButton = {
            SdoTextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
        confirmButton = {
            SdoTextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("achievement_remove_confirm"),
            ) {
                Text(stringResource(R.string.achievement_remove), color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AchievementEntryBadges(
    entry: Achievement,
    earned: Boolean,
    isCustom: Boolean,
    rarityAccent: Color,
) {
    val statusLabel = if (earned) R.string.achievement_earned else R.string.achievement_locked
    val statusColor = if (earned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TelemetryTag(stringResource(rarityLabel(entry.rarity)), rarityAccent)
        TelemetryTag(stringResource(statusLabel), statusColor)
        if (isCustom) {
            TelemetryTag(stringResource(R.string.achievement_custom_tag), MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun AchievementEntryAction(
    earned: Boolean,
    featured: Boolean,
    editable: Boolean,
    onAward: () -> Unit,
    onToggleFeature: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (earned) {
        val label = if (featured) R.string.achievement_remove_adornment else R.string.achievement_adorn
        SdoOutlinedButton(
            onClick = onToggleFeature,
            enabled = editable,
            modifier = modifier,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            AdaptiveSingleLineText(
                text = stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                minimumSize = 7.sp,
            )
        }
    } else {
        SdoButton(onClick = onAward, enabled = editable, modifier = modifier) {
            AdaptiveSingleLineText(
                text = stringResource(R.string.achievement_award),
                color = if (editable) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                minimumSize = 7.sp,
            )
        }
    }
}

@Composable
private fun rarityColor(value: AchievementRarity): Color = when (value) {
    AchievementRarity.COMMON -> MaterialTheme.colorScheme.onSurfaceVariant
    AchievementRarity.UNCOMMON -> MaterialTheme.colorScheme.secondary
    AchievementRarity.RARE -> MaterialTheme.colorScheme.tertiary
    AchievementRarity.EPIC -> MaterialTheme.colorScheme.primary
    AchievementRarity.LEGENDARY -> Signal
}

private fun rarityLabel(value: AchievementRarity): Int = when (value) {
    AchievementRarity.COMMON -> R.string.achievement_common
    AchievementRarity.UNCOMMON -> R.string.achievement_uncommon
    AchievementRarity.RARE -> R.string.achievement_rare
    AchievementRarity.EPIC -> R.string.achievement_epic
    AchievementRarity.LEGENDARY -> R.string.achievement_legendary
}
