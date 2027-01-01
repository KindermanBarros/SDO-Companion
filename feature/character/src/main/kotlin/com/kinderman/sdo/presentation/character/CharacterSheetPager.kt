package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.LocalSdoWindowClass
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.SdoWindowClass
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.showsVesselTabs
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.abilityDuplicates
import com.kinderman.sdo.domain.model.resolveAbilityDuplicate
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.TechCutDark
import com.kinderman.sdo.ui.Void
import kotlinx.coroutines.launch

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.kinderman.sdo.domain.model.AchievementCodec
import com.kinderman.sdo.domain.catalog.AchievementCatalog
import com.kinderman.sdo.domain.model.Achievement
import com.kinderman.sdo.domain.model.AchievementIcon
import com.kinderman.sdo.presentation.achievements.achievementsSheetItems
import com.kinderman.sdo.presentation.achievements.rememberAchievementsUiState
import java.util.UUID

private enum class SheetPageGroup(val label: String) {
    DIVINE("DIVINO"),
    CORE("NÚCLEO"),
    WORLD("MUNDO"),
    CHRONICLE("CRÔNICA"),
}

internal enum class SheetPage(
    val code: String,
    val label: String,
    val isVesselTab: Boolean = false,
) {
    DIVINE_ESSENCE("01", "ESSÊNCIA DIVINA"),
    DIVINE_ACTS_LINKS("02", "ATOS E VÍNCULOS"),
    DIVINE_PASSIVES("03", "PASSIVAS DIVINAS"),
    PROFILE("01—03", "PERFIL", isVesselTab = true),
    APTITUDES("04—06", "APTIDÕES", isVesselTab = true),
    PATH("07", "CAMINHO", isVesselTab = true),
    POWERS("08", "PODERES", isVesselTab = true),
    MYSTIC("09", "MÍSTICO", isVesselTab = true),
    INVENTORY("10", "INVENTÁRIO", isVesselTab = true),
    BODY("11—12", "CORPO", isVesselTab = true),
    RECORD("13", "ESTADO", isVesselTab = true),
    TRANSPORT("14", "TRANSPORTE", isVesselTab = true),
    FAMILIARS("15", "FAMILIARES", isVesselTab = true),
    NOTES("16", "ANOTAÇÕES"),
    HISTORY("17", "HISTÓRIA"),
    ACHIEVEMENTS("18", "CONQUISTAS"),
}

private fun SheetPage.pageGroup(): SheetPageGroup = when (this) {
    SheetPage.DIVINE_ESSENCE,
    SheetPage.DIVINE_ACTS_LINKS,
    SheetPage.DIVINE_PASSIVES,
    -> SheetPageGroup.DIVINE
    SheetPage.PROFILE,
    SheetPage.APTITUDES,
    SheetPage.PATH,
    SheetPage.POWERS,
    SheetPage.MYSTIC,
    -> SheetPageGroup.CORE
    SheetPage.INVENTORY,
    SheetPage.BODY,
    SheetPage.RECORD,
    SheetPage.TRANSPORT,
    SheetPage.FAMILIARS,
    -> SheetPageGroup.WORLD
    SheetPage.NOTES,
    SheetPage.HISTORY,
    SheetPage.ACHIEVEMENTS,
    -> SheetPageGroup.CHRONICLE
}

@Composable
fun CharacterSheetPager(
    character: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    editable: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
    onOpenPhotoPicker: () -> Unit = {},
    onImportAchievementIcon: (Uri, (AchievementIcon) -> Unit) -> Unit = { _, _ -> },
    saveError: String? = null,
    canChangeAscension: Boolean = false,
    patronPresenca: Int? = null,
    characters: List<Character> = emptyList(),
) {
    val conceptual = character.derivedDivineEffects().usesConceptualPillars
    val showVesselTabs = character.showsVesselTabs()
    key(character.id, conceptual, showVesselTabs) {
        CharacterSheetPages(
            character = character,
            session = session,
            catalog = catalog,
            characters = characters,
            editable = editable,
            onChange = onChange,
            onOpenPhotoPicker = onOpenPhotoPicker,
            onImportAchievementIcon = onImportAchievementIcon,
            saveError = saveError,
            canChangeAscension = canChangeAscension,
            conceptual = conceptual,
            showVesselTabs = showVesselTabs,
            patronPresenca = patronPresenca,
            modifier = modifier,
        )
    }
}

@Composable
private fun CharacterSheetPages(
    character: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    onChange: (Character) -> Unit,
    onOpenPhotoPicker: () -> Unit,
    onImportAchievementIcon: (Uri, (AchievementIcon) -> Unit) -> Unit,
    saveError: String?,
    canChangeAscension: Boolean,
    conceptual: Boolean,
    showVesselTabs: Boolean,
    patronPresenca: Int?,
    modifier: Modifier = Modifier,
) {
    val pages = if (conceptual) {
        buildList {
            add(SheetPage.DIVINE_ESSENCE)
            add(SheetPage.DIVINE_ACTS_LINKS)
            add(SheetPage.DIVINE_PASSIVES)
            if (showVesselTabs) {
                addAll(SheetPage.entries.filter { it.isVesselTab })
            }
            add(SheetPage.NOTES)
            add(SheetPage.HISTORY)
            add(SheetPage.ACHIEVEMENTS)
        }
    } else {
        SheetPage.entries.filterNot {
            it == SheetPage.DIVINE_ESSENCE || it == SheetPage.DIVINE_ACTS_LINKS || it == SheetPage.DIVINE_PASSIVES
        }
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val pageScrollStates = pages.map { rememberLazyListState() }
    val scope = rememberCoroutineScope()
    var pageMenu by remember { mutableStateOf(false) }
    val isExpanded = LocalSdoWindowClass.current == SdoWindowClass.EXPANDED
    val navigateToPage: (Int) -> Unit = { index -> scope.launch { pagerState.animateScrollToPage(index) } }

    Row(modifier.fillMaxSize()) {
        if (isExpanded) {
            SheetSectionIndexRail(
                pages = pages,
                currentPage = pagerState.currentPage,
                conceptual = conceptual,
                onNavigate = navigateToPage,
            )
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            SheetPageNavigator(
                pages = pages,
                currentPage = pagerState.currentPage,
                menuExpanded = pageMenu,
                onMenuExpandedChange = { pageMenu = it },
                onNavigate = navigateToPage,
                conceptual = conceptual,
                showGroupJumpStrip = !isExpanded,
            )
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                key = { pages[it].name },
                beyondViewportPageCount = 0,
            ) { pageIndex ->
                SheetPageContent(
                    page = pages[pageIndex],
                    character = character,
                    session = session,
                    catalog = catalog,
                    characters = characters,
                    editable = editable,
                    onChange = onChange,
                    onOpenPhotoPicker = onOpenPhotoPicker,
                    onImportAchievementIcon = onImportAchievementIcon,
                    scrollState = pageScrollStates[pageIndex],
                    saveError = saveError,
                    canChangeAscension = canChangeAscension,
                    patronPresenca = patronPresenca,
                )
            }
        }
    }
    character.abilityDuplicates().firstOrNull()?.let { duplicate ->
        var keepId by remember(duplicate.key) { mutableStateOf(duplicate.entries.first().first) }
        AlertDialog(
            onDismissRequest = {},
            title = { Text("DUPLICATA // ${duplicate.type.uppercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Escolha qual registro manter. Cada duplicata precisa ser resolvida separadamente.")
                    duplicate.entries.forEachIndexed { index, (id, name) ->
                        SdoTextButton(onClick = { keepId = id }) {
                            Text("${if (keepId == id) "[ MANTER ]" else "MANTER"} ${index + 1}. $name")
                        }
                    }
                    Text("Ao confirmar, os outros registros e estoques vinculados serão apagados definitivamente. Essa exclusão não pode ser desfeita.", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                SdoTextButton(onClick = { onChange(character.resolveAbilityDuplicate(duplicate, keepId)) }) { Text("CONFIRMAR EXCLUSÃO") }
            },
            dismissButton = {},
        )
    }
}

private fun sheetPageSectionSubtitle(
    page: SheetPage,
    currentPage: Int,
    pageCount: Int,
    conceptual: Boolean,
): String = if (conceptual && page.isVesselTab) {
    "RECEPTÁCULO · SEÇÃO ${currentPage + 1}/$pageCount"
} else {
    "SEÇÃO ${currentPage + 1} DE $pageCount"
}

private fun sheetJumpGroupLabel(group: SheetPageGroup, conceptual: Boolean): String = when {
    conceptual && (group == SheetPageGroup.CORE || group == SheetPageGroup.WORLD) -> "RECEPTÁCULO"
    else -> group.label
}

private data class SheetGroupJumpTarget(
    val label: String,
    val firstIndex: Int,
    val active: Boolean,
)

private fun buildSheetGroupJumpTargets(
    pages: List<SheetPage>,
    currentPage: Int,
    conceptual: Boolean,
): List<SheetGroupJumpTarget> {
    val activeLabel = sheetJumpGroupLabel(pages[currentPage].pageGroup(), conceptual)
    val seen = linkedMapOf<String, Int>()
    pages.forEachIndexed { index, page ->
        val label = sheetJumpGroupLabel(page.pageGroup(), conceptual)
        if (label !in seen) seen[label] = index
    }
    return seen.entries.map { (label, firstIndex) ->
        SheetGroupJumpTarget(label = label, firstIndex = firstIndex, active = label == activeLabel)
    }
}

@Composable
private fun SheetSectionIndexRail(
    pages: List<SheetPage>,
    currentPage: Int,
    conceptual: Boolean,
    onNavigate: (Int) -> Unit,
) {
    val grouped = remember(pages, conceptual) {
        pages.withIndex().groupBy { sheetJumpGroupLabel(it.value.pageGroup(), conceptual) }
    }
    Column(
        modifier = Modifier
            .width(224.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("sheet_section_rail"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        grouped.forEach { (groupLabel, entries) ->
            val groupColor = if (conceptual && groupLabel != "CRÔNICA") DivineGoldAccent else MaterialTheme.colorScheme.primary
            Text(
                text = groupLabel,
                color = groupColor,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp),
            )
            entries.forEach { (index, option) ->
                SheetSectionIndexRailItem(
                    option = option,
                    selected = index == currentPage,
                    conceptual = conceptual,
                    onClick = { onNavigate(index) },
                )
            }
        }
    }
}

@Composable
private fun SheetSectionIndexRailItem(
    option: SheetPage,
    selected: Boolean,
    conceptual: Boolean,
    onClick: () -> Unit,
) {
    val accent = if (conceptual && !option.isVesselTab) DivineGoldAccent else MaterialTheme.colorScheme.primary
    val borderColor = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
    val containerColor = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
    val codeColor = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
    val labelColor = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val shape = CutCornerShape(topEnd = 10.dp, bottomStart = 8.dp)
    Surface(
        modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, shape).sdoClickable(onClick = onClick),
        color = containerColor,
        shape = shape,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = option.code, color = codeColor, style = MaterialTheme.typography.labelSmall)
            AdaptiveSingleLineText(
                text = option.label,
                color = labelColor,
                style = MaterialTheme.typography.labelLarge,
                minimumSize = 8.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SheetPageNavigator(
    pages: List<SheetPage>,
    currentPage: Int,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onNavigate: (Int) -> Unit,
    conceptual: Boolean = false,
    showGroupJumpStrip: Boolean = true,
) {
    val page = pages[currentPage]
    val isVessel = conceptual && page.isVesselTab
    val sectionSubtitle = sheetPageSectionSubtitle(page, currentPage, pages.size, conceptual)
    val navAccent = if (conceptual && !page.isVesselTab) DivineGoldAccent else MaterialTheme.colorScheme.primary
    val subtitleColor = if (isVessel) DivineGoldAccent else MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth()) {
        if (showGroupJumpStrip) {
            SheetGroupJumpStrip(
                pages = pages,
                currentPage = currentPage,
                conceptual = conceptual,
                onNavigate = onNavigate,
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .border(
                    width = 1.dp,
                    color = navAccent.copy(alpha = .72f),
                    shape = CutCornerShape(topEnd = 16.dp, bottomStart = 12.dp),
                ),
            color = MaterialTheme.colorScheme.surface,
            shape = CutCornerShape(topEnd = 16.dp, bottomStart = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SdoIconButton(
                    onClick = { onNavigate(currentPage - 1) },
                    enabled = currentPage > 0,
                    modifier = Modifier.testTag("sheet_page_prev"),
                ) {
                    Icon(Icons.Default.ChevronLeft, "Página anterior")
                }
                Box(
                    Modifier
                        .weight(1f)
                        .sdoClickable { onMenuExpandedChange(true) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    SheetPageNavigatorLabel(
                        page = page,
                        sectionSubtitle = sectionSubtitle,
                        subtitleColor = subtitleColor,
                        navAccent = navAccent,
                    )
                    SheetPageNavigatorDropdown(
                        pages = pages,
                        currentPage = currentPage,
                        conceptual = conceptual,
                        navAccent = navAccent,
                        expanded = menuExpanded,
                        onDismiss = { onMenuExpandedChange(false) },
                        onNavigate = onNavigate,
                    )
                }
                SdoIconButton(
                    onClick = { onNavigate(currentPage + 1) },
                    enabled = currentPage < pages.lastIndex,
                    modifier = Modifier.testTag("sheet_page_next"),
                ) {
                    Icon(Icons.Default.ChevronRight, "Próxima página")
                }
            }
        }
    }
}

@Composable
private fun SheetGroupJumpStrip(
    pages: List<SheetPage>,
    currentPage: Int,
    conceptual: Boolean,
    onNavigate: (Int) -> Unit,
) {
    val groupTargets = remember(pages, currentPage, conceptual) {
        buildSheetGroupJumpTargets(pages, currentPage, conceptual)
    }
    if (groupTargets.size <= 1) return
    val isCybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp)
            .testTag("sheet_group_jump_strip"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        groupTargets.forEach { target ->
            SheetGroupJumpTab(
                target = target,
                isCybergrunge = isCybergrunge,
                onClick = { onNavigate(target.firstIndex) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SheetGroupJumpTab(
    target: SheetGroupJumpTarget,
    isCybergrunge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = CutCornerShape(topEnd = 10.dp, bottomStart = 8.dp)
    val containerColor = when {
        target.active && isCybergrunge -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        target.active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderColor = if (target.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val textColor = when {
        target.active && isCybergrunge -> MaterialTheme.colorScheme.primary
        target.active -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(containerColor, shape)
            .border(if (target.active) 1.5.dp else 1.dp, borderColor, shape)
            .sdoClickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        AdaptiveSingleLineText(
            text = target.label,
            color = textColor,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            minimumSize = 6.sp,
        )
    }
}

@Composable
private fun SheetPageNavigatorLabel(
    page: SheetPage,
    sectionSubtitle: String,
    subtitleColor: androidx.compose.ui.graphics.Color,
    navAccent: androidx.compose.ui.graphics.Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CutCornerShape(topEnd = 8.dp, bottomStart = 8.dp),
        ) {
            AdaptiveSingleLineText(
                text = page.code,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                minimumSize = 8.sp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AdaptiveSingleLineText(
                text = page.label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                minimumSize = 10.sp,
            )
            AdaptiveSingleLineText(
                text = sectionSubtitle,
                color = subtitleColor,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                minimumSize = 6.sp,
            )
        }
        Icon(Icons.Default.ExpandMore, "Escolher seção", tint = navAccent)
    }
}

@Composable
private fun SheetPageNavigatorDropdown(
    pages: List<SheetPage>,
    currentPage: Int,
    conceptual: Boolean,
    navAccent: androidx.compose.ui.graphics.Color,
    expanded: Boolean,
    onDismiss: () -> Unit,
    onNavigate: (Int) -> Unit,
) {
    val grouped = remember(pages, conceptual) {
        pages.withIndex().groupBy { sheetJumpGroupLabel(it.value.pageGroup(), conceptual) }
    }
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        grouped.entries.forEachIndexed { groupIdx, (groupLabel, entries) ->
            if (groupIdx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            }
            val headerColor = if (conceptual && groupLabel == "DIVINO") DivineGoldAccent else MaterialTheme.colorScheme.primary
            Text(
                text = "// $groupLabel",
                color = headerColor,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            entries.forEach { (index, option) ->
                SheetPageDropdownItem(
                    option = option,
                    isSelected = index == currentPage,
                    navAccent = navAccent,
                    onClick = {
                        onDismiss()
                        onNavigate(index)
                    },
                )
            }
        }
    }
}

@Composable
private fun SheetPageDropdownItem(
    option: SheetPage,
    isSelected: Boolean,
    navAccent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val rowBg = if (isSelected) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) else androidx.compose.ui.graphics.Color.Transparent
    val itemColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    androidx.compose.material3.DropdownMenuItem(
        modifier = Modifier.background(rowBg),
        leadingIcon = {
            Text(
                option.code,
                color = if (isSelected) MaterialTheme.colorScheme.primary else navAccent,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        text = {
            Text(
                text = option.label,
                color = itemColor,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = onClick,
    )
}

@Composable
private fun SheetPageContent(
    page: SheetPage,
    character: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    onChange: (Character) -> Unit,
    onOpenPhotoPicker: () -> Unit,
    onImportAchievementIcon: (Uri, (AchievementIcon) -> Unit) -> Unit,
    scrollState: LazyListState,
    saveError: String?,
    canChangeAscension: Boolean,
    patronPresenca: Int?,
) {
    val compactCards = com.kinderman.sdo.ui.LocalSdoPreferences.current.compactCards
    val achievementsUi = rememberAchievementsUiState(character)
    val achievementSvgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportAchievementIcon(uri, achievementsUi.onIconSelected)
    }
    val launchSvgPicker: () -> Unit = {
        achievementSvgPicker.launch(arrayOf("image/svg+xml", "application/octet-stream"))
    }
    var newNoteId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    val newNoteIndex = character.personalNotes.indexOfFirst { it.id == newNoteId }
    LaunchedEffect(page, newNoteId) {
        if (page == SheetPage.NOTES && newNoteIndex >= 0) {
            scrollState.scrollToItem(newNoteIndex + 1)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("sheet_page_${page.name}"),
        state = scrollState,
        contentPadding = PaddingValues(if (compactCards) 9.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compactCards) 8.dp else 13.dp),
    ) {
        if (page == SheetPage.NOTES) {
            personalNoteItems(character, editable, newNoteId, { newNoteId = it }, onChange)
            return@LazyColumn
        }
        when (page.pageGroup()) {
            SheetPageGroup.DIVINE -> divinePageItems(
                page = page,
                character = character,
                catalog = catalog,
                characters = characters,
                editable = editable,
                canChangeAscension = canChangeAscension,
                onChange = onChange,
            )
            SheetPageGroup.CORE -> corePageItems(
                page = page,
                character = character,
                session = session,
                catalog = catalog,
                characters = characters,
                editable = editable,
                saveError = saveError,
                canChangeAscension = canChangeAscension,
                patronPresenca = patronPresenca,
                onOpenPhotoPicker = onOpenPhotoPicker,
                onChange = onChange,
            )
            SheetPageGroup.WORLD -> worldPageItems(
                page = page,
                character = character,
                catalog = catalog,
                characters = characters,
                editable = editable,
                onChange = onChange,
            )
            SheetPageGroup.CHRONICLE -> chroniclePageItems(
                page = page,
                character = character,
                session = session,
                editable = editable,
                achievementsUi = achievementsUi,
                onLaunchSvgPicker = launchSvgPicker,
                onChange = onChange,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.divinePageItems(
    page: SheetPage,
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
) {
    when (page) {
        SheetPage.DIVINE_ESSENCE -> item("divine_essence") {
            CharacterDivineEssenceTab(
                character = character,
                catalog = catalog,
                characters = characters,
                editable = editable,
                canChangeAscension = canChangeAscension,
                onChange = onChange,
            )
        }
        SheetPage.DIVINE_ACTS_LINKS -> item("divine_acts_links") {
            CharacterDivineActsLinksTab(
                character = character,
                catalog = catalog,
                characters = characters,
                editable = editable,
                canChangeAscension = canChangeAscension,
                onChange = onChange,
            )
        }
        SheetPage.DIVINE_PASSIVES -> item("divine_passives") {
            CharacterDivinePassivesSection(
                character = character,
                editable = editable,
                onChange = onChange,
            )
        }
        else -> Unit
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.corePageItems(
    page: SheetPage,
    character: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    saveError: String?,
    canChangeAscension: Boolean,
    patronPresenca: Int?,
    onOpenPhotoPicker: () -> Unit,
    onChange: (Character) -> Unit,
) {
    when (page) {
        SheetPage.PROFILE -> profilePageItems(
            character = character,
            session = session,
            catalog = catalog,
            characters = characters,
            editable = editable,
            saveError = saveError,
            canChangeAscension = canChangeAscension,
            patronPresenca = patronPresenca,
            onOpenPhotoPicker = onOpenPhotoPicker,
            onChange = onChange,
        )
        SheetPage.APTITUDES -> {
            item("attributes") { com.kinderman.sdo.ui.CollapsibleSection("Atributos e conhecimentos", index = "04") { AttributeSection(character, editable, onChange) } }
            item("knowledge") { com.kinderman.sdo.ui.CollapsibleSection("Conhecimentos especiais", index = "05") { SpecialKnowledgeSection(character, catalog, editable, onChange) } }
            item("protection") { com.kinderman.sdo.ui.CollapsibleSection("Proteções", index = "06") { ProtectionSection(character, editable, onChange) } }
        }
        SheetPage.PATH -> item("path") {
            com.kinderman.sdo.ui.CollapsibleSection("Caminho", index = "07") { PhaseOnePathSection(character, catalog.filter { it.kind == CatalogKind.PATH }, editable, onChange) }
        }
        SheetPage.POWERS -> item("powers") {
            com.kinderman.sdo.ui.CollapsibleSection("Poderes", index = "08") {
                AbilitySection(character, catalog.filter { it.kind == CatalogKind.POWER }, setOf(AbilityKind.POWER), editable, onChange)
            }
        }
        SheetPage.MYSTIC -> item("mystic") {
            com.kinderman.sdo.ui.CollapsibleSection("Magias // Runas // Cinzas", index = "09") {
                AbilitySection(
                    character,
                    catalog.filter { it.kind == CatalogKind.MAGIC || it.kind == CatalogKind.ASH || it.kind == CatalogKind.RUNE },
                    setOf(AbilityKind.SPELL, AbilityKind.RUNE, AbilityKind.ASH),
                    editable,
                    onChange,
                )
            }
        }
        else -> Unit
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.profilePageItems(
    character: Character,
    session: UserSession,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    saveError: String?,
    canChangeAscension: Boolean,
    patronPresenca: Int?,
    onOpenPhotoPicker: () -> Unit,
    onChange: (Character) -> Unit,
) {
    item("hero") { SheetHero(character, session, saveError, editable = editable, onOpenPhotoPicker = onOpenPhotoPicker) }
    item("identity") { com.kinderman.sdo.ui.CollapsibleSection("Identidade", index = "01") { IdentitySection(character, catalog, editable, onOpenPhotoPicker = onOpenPhotoPicker, onChange = onChange) } }
    item("resources") { com.kinderman.sdo.ui.CollapsibleSection("Recursos", index = "02") { ResourceSection(character, editable, onChange) } }
    item("traits") { com.kinderman.sdo.ui.CollapsibleSection("Traços", index = "03") { TraitSection(character, editable, onChange) } }
    val hasDivineProfile = character.divineAscension.tier != DivineTier.MORTAL || canChangeAscension
    if (hasDivineProfile && !character.derivedDivineEffects().usesConceptualPillars) {
        item("divine_profile") {
            CharacterDivineSection(
                character = character,
                catalog = catalog,
                editable = editable,
                canChangeAscension = canChangeAscension,
                onChange = onChange,
                patronPresenca = patronPresenca,
                characters = characters,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.worldPageItems(
    page: SheetPage,
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    onChange: (Character) -> Unit,
) {
    when (page) {
        SheetPage.INVENTORY -> item("inventory") {
            com.kinderman.sdo.ui.CollapsibleSection(
                title = "Inventário",
                index = "10",
                headerTrailing = {
                    com.kinderman.sdo.ui.SdoInfoButton(
                        title = EquipmentInfoGuide.INVENTORY_INFO_TITLE,
                        summary = EquipmentInfoGuide.INVENTORY_INFO_SUMMARY,
                        items = EquipmentInfoGuide.inventoryItems,
                    )
                },
            ) {
                PhaseOneInventoryWithBonusSection(character, catalog.filter { it.kind == CatalogKind.ITEM || it.kind == CatalogKind.ASH }, editable, onChange)
            }
        }
        SheetPage.BODY -> {
            item("body") { BodySection(character, editable, onChange) }
            item("organs") { com.kinderman.sdo.ui.CollapsibleSection("Órgãos", index = "12") { OrganSection(character, editable, onChange) } }
        }
        SheetPage.RECORD -> {
            item("conditions") { com.kinderman.sdo.ui.CollapsibleSection("Condições", index = "13") { ConditionSection(character, editable, onChange) } }
            item("divine_marks") {
                com.kinderman.sdo.ui.CollapsibleSection("Marcas divinas", index = "13B") {
                    CharacterDivineMarksConditionPanel(
                        character = character,
                        catalog = catalog,
                        characters = characters,
                        enabled = editable,
                        onChange = onChange,
                    )
                }
            }
        }
        SheetPage.TRANSPORT -> item("transport") {
            com.kinderman.sdo.ui.CollapsibleSection("Transporte", index = "14") { CharacterTransportSection(character, editable, onChange) }
        }
        SheetPage.FAMILIARS -> item("familiars") {
            com.kinderman.sdo.ui.CollapsibleSection("Familiares", index = "15") { CharacterFamiliarSection(character, editable, onChange) }
        }
        else -> Unit
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.chroniclePageItems(
    page: SheetPage,
    character: Character,
    session: UserSession,
    editable: Boolean,
    achievementsUi: com.kinderman.sdo.presentation.achievements.AchievementsUiState,
    onLaunchSvgPicker: () -> Unit,
    onChange: (Character) -> Unit,
) {
    when (page) {
        SheetPage.HISTORY -> item("narrative") {
            com.kinderman.sdo.ui.CollapsibleSection("História", index = "17") { NarrativeSection(character, editable, onChange) }
        }
        SheetPage.ACHIEVEMENTS -> achievementsSheetItems(
            character = character,
            editable = editable,
            ui = achievementsUi,
            onAward = { id -> awardCharacterAchievement(character, session, editable, id, onChange) },
            onRemove = { id ->
                if (editable) onChange(character.copy(achievements = character.achievements.remove(id)))
            },
            onFeature = { id -> featureCharacterAchievement(character, editable, id, onChange) },
            onCreate = { name, description, icon -> createCustomAchievement(character, editable, name, description, icon, onChange) },
            onLaunchSvgPicker = onLaunchSvgPicker,
        )
        else -> Unit
    }
}

private fun awardCharacterAchievement(
    character: Character,
    session: UserSession,
    editable: Boolean,
    id: String,
    onChange: (Character) -> Unit,
) {
    val valid = editable && (AchievementCatalog.find(id) != null || character.achievements.custom.any { it.id == id })
    if (!valid) return
    runCatching {
        val next = character.achievements.award(id, session.uid, System.currentTimeMillis())
        AchievementCodec.encode(next)
        next
    }.onSuccess { onChange(character.copy(achievements = it)) }
}

private fun featureCharacterAchievement(
    character: Character,
    editable: Boolean,
    id: String?,
    onChange: (Character) -> Unit,
) {
    if (!editable) return
    runCatching {
        val next = character.achievements.feature(id)
        AchievementCodec.encode(next)
        next
    }.onSuccess { onChange(character.copy(achievements = it)) }
}

private fun createCustomAchievement(
    character: Character,
    editable: Boolean,
    name: String,
    description: String,
    icon: AchievementIcon,
    onChange: (Character) -> Unit,
) {
    if (!editable) return
    runCatching {
        val credit = AchievementCatalog.entries.firstOrNull { it.icon == icon }?.credit.orEmpty()
        val next = character.achievements.create(
            Achievement(
                id = "custom-${UUID.randomUUID()}",
                name = name.trim(),
                description = description.trim(),
                icon = icon,
                credit = credit,
            ),
        )
        AchievementCodec.encode(next)
        next
    }.onSuccess { onChange(character.copy(achievements = it)) }
}
