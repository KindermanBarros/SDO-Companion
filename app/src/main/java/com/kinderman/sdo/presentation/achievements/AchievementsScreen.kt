package com.kinderman.sdo.presentation.achievements

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.R
import com.kinderman.sdo.domain.catalog.AchievementCatalog
import com.kinderman.sdo.domain.model.AchievementIcon
import com.kinderman.sdo.domain.model.AchievementRarity
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.presentation.character.SheetTextField
import com.kinderman.sdo.ui.AchievementEmblem
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.TechPanel
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Composable
fun AchievementsScreen(
    characters: List<Character>,
    selectedId: String?,
    canEdit: (Character) -> Boolean,
    onSelect: (String) -> Unit,
    onAward: (Character, String) -> Unit,
    onFeature: (Character, String?) -> Unit,
    onCreate: (Character, String, String, AchievementIcon) -> Unit,
    onImport: (android.net.Uri, (AchievementIcon) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val character = characters.firstOrNull { it.id == selectedId }
    var search by rememberSaveable { mutableStateOf("") }
    var rarity by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable(selectedId) { mutableStateOf(false) }
    var name by rememberSaveable(selectedId) { mutableStateOf("") }
    var description by rememberSaveable(selectedId) { mutableStateOf("") }
    var iconJson by rememberSaveable(selectedId) { mutableStateOf("") }
    LaunchedEffect(character?.id, character?.achievements?.custom?.size) {
        if (creating && character?.achievements?.custom?.any { it.name == name.trim() && it.description == description.trim() } == true) {
            creating = false
            name = ""
            description = ""
            iconJson = ""
        }
    }
    val selectedIcon = remember(iconJson) {
        runCatching { Json.decodeFromString<AchievementIcon>(iconJson) }.getOrNull()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri) { iconJson = Json.encodeToString(it) }
    }
    val entries = remember(character?.achievements) {
        AchievementCatalog.entries + character?.achievements?.custom.orEmpty()
    }
    val awards = character?.achievements?.awards.orEmpty().map { it.achievementId }.toSet()
    LazyColumn(
        Modifier.fillMaxSize().imePadding().testTag("achievements_screen"),
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(stringResource(R.string.achievements_title), style = MaterialTheme.typography.headlineMedium) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(characters, key = Character::id) { sheet ->
                    SdoFilterChip(label = sheet.name, selected = sheet.id == selectedId, onClick = { onSelect(sheet.id) })
                }
            }
        }
        if (character == null) {
            item { Text(stringResource(R.string.achievement_choose_sheet)) }
        } else {
            val editable = canEdit(character)
            item { Text(stringResource(R.string.achievement_progress, awards.size, entries.size)) }
            if (!editable) item { Text(stringResource(R.string.achievement_read_only)) }
            item {
                SheetTextField(stringResource(R.string.achievement_search), search,
                    Modifier.testTag("achievement_search"), onValue = { search = it })
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { SdoFilterChip(stringResource(R.string.achievement_all), rarity == null, { rarity = null }) }
                    items(AchievementRarity.entries, key = { it.name }) { value ->
                        SdoFilterChip(stringResource(rarityLabel(value)), rarity == value.name, { rarity = value.name })
                    }
                }
            }
            item {
                SdoOutlinedButton(onClick = { creating = !creating }, enabled = editable,
                    modifier = Modifier.testTag("achievement_create")) { Text(stringResource(R.string.achievement_create)) }
            }
            if (creating) item {
                TechPanel {
                    SheetTextField(stringResource(R.string.achievement_name), name, onValue = { name = it.take(100) })
                    SheetTextField(stringResource(R.string.achievement_description), description,
                        multiline = true, onValue = { description = it.take(500) })
                    Text(stringResource(R.string.achievement_choose_icon))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AchievementCatalog.entries, key = { it.id }) { entry ->
                            SdoOutlinedButton(onClick = { iconJson = Json.encodeToString(entry.icon) },
                                modifier = Modifier.testTag("achievement_icon_${entry.id}")) {
                                AchievementEmblem(entry.icon, entry.name)
                            }
                        }
                    }
                    SdoOutlinedButton(onClick = { picker.launch(arrayOf("image/svg+xml", "application/octet-stream")) },
                        modifier = Modifier.testTag("achievement_import_svg")) { Text(stringResource(R.string.achievement_import_svg)) }
                    Text(stringResource(R.string.achievement_svg_hint), style = MaterialTheme.typography.bodySmall)
                    if (selectedIcon != null) AchievementEmblem(selectedIcon, stringResource(R.string.achievement_selected_icon))
                    SdoButton(onClick = { onCreate(character, name, description, requireNotNull(selectedIcon)) },
                        enabled = editable && name.isNotBlank() && description.isNotBlank() && selectedIcon != null,
                        modifier = Modifier.testTag("achievement_save_custom")) { Text(stringResource(R.string.achievement_save)) }
                }
            }
            val filtered = entries.filter { entry ->
                (rarity == null || entry.rarity.name == rarity) &&
                    (entry.name.contains(search, true) || entry.description.contains(search, true))
            }
            if (filtered.isEmpty()) item { Text(stringResource(R.string.achievement_no_results)) }
            items(filtered, key = { it.id }) { entry ->
                val earned = entry.id in awards
                val featured = character.achievements.featuredId == entry.id
                TechPanel(modifier = Modifier.fillMaxWidth().testTag("achievement_${entry.id}")) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AchievementEmblem(entry.icon, entry.name)
                        Column(Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(rarityLabel(entry.rarity)), style = MaterialTheme.typography.labelMedium)
                            Text(entry.description)
                            Text(stringResource(if (earned) R.string.achievement_earned else R.string.achievement_locked))
                        }
                    }
                    if (earned) {
                        SdoOutlinedButton(onClick = { onFeature(character, if (featured) null else entry.id) }, enabled = editable) {
                            Text(stringResource(if (featured) R.string.achievement_remove_adornment else R.string.achievement_adorn))
                        }
                    } else {
                        SdoButton(onClick = { onAward(character, entry.id) }, enabled = editable) {
                            Text(stringResource(R.string.achievement_award))
                        }
                    }
                    if (entry.credit.isNotBlank()) Text(entry.credit, style = MaterialTheme.typography.labelSmall)
                }
            }
            item { Text(stringResource(R.string.achievement_credits), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun rarityLabel(value: AchievementRarity): Int = when (value) {
    AchievementRarity.COMMON -> R.string.achievement_common
    AchievementRarity.UNCOMMON -> R.string.achievement_uncommon
    AchievementRarity.RARE -> R.string.achievement_rare
    AchievementRarity.EPIC -> R.string.achievement_epic
    AchievementRarity.LEGENDARY -> R.string.achievement_legendary
}
