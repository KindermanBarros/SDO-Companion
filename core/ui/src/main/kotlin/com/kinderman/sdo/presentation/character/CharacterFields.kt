package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import com.kinderman.sdo.ui.SdoButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoMetadataText
import androidx.compose.foundation.layout.BoxWithConstraints
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.Void

@Composable
fun IntegerField(
    label: String,
    value: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    fieldKey: String = "int:$label",
    onValue: (Int) -> Unit,
) {
    val collaboration = LocalSheetFieldCollaboration.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val currentOnFocus by androidx.compose.runtime.rememberUpdatedState(collaboration.onFocus)
    val currentOnValue by androidx.compose.runtime.rememberUpdatedState(onValue)
    val deferCommit = collaboration.isSheetContext && collaboration.commitOnBlur
    val state = rememberIntegerFieldState(fieldKey, value, deferCommit) { currentOnValue(it) }

    SheetFieldRegistrationEffect(
        fieldKey = fieldKey,
        collaboration = collaboration,
        deferCommit = deferCommit,
        isFocused = { state.focused },
        commitIfDirty = state::commitIfDirty,
        onFocusChange = { currentOnFocus(fieldKey, it) },
    )

    HudTextField(
        label = label,
        value = state.input,
        modifier = modifier.onFocusChanged { focusState ->
            if (state.onFocusChanged(focusState.isFocused)) {
                currentOnFocus(fieldKey, state.focused)
            }
        },
        placeholder = "0",
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
            onDone = {
                state.onDone()
                focusManager.clearFocus()
            },
        ),
        enabled = enabled,
        onValue = state::onInputChanged,
    )
}

private class DeferredIntegerFieldState(
    initialValue: Int,
    private val deferCommit: Boolean,
    private val emitValue: (Int) -> Unit,
) {
    var focused by mutableStateOf(false)
    var input by mutableStateOf(formatIntegerInput(initialValue))
    private var committedValue by mutableIntStateOf(initialValue)

    fun syncExternal(value: Int) {
        if (!focused) {
            input = formatIntegerInput(value)
            committedValue = value
        }
    }

    fun commitIfDirty() {
        val parsed = parseIntegerInput(input)
        if (parsed != null && parsed != committedValue) {
            committedValue = parsed
            emitValue(parsed)
        }
    }

    fun onFocusChanged(isFocused: Boolean): Boolean {
        if (focused == isFocused) return false
        focused = isFocused
        if (!focused && deferCommit) commitIfDirty()
        return true
    }

    fun onDone() {
        if (deferCommit) commitIfDirty()
    }

    fun onInputChanged(raw: String) {
        val normalized = normalizeIntegerInput(raw)
        input = normalized
        val immediate = if (deferCommit) null else resolveImmediateIntegerEmit(normalized)
        if (immediate != null) {
            committedValue = immediate
            emitValue(immediate)
        }
    }
}

@Composable
private fun rememberIntegerFieldState(
    fieldKey: String,
    value: Int,
    deferCommit: Boolean,
    emitValue: (Int) -> Unit,
): DeferredIntegerFieldState {
    val state = remember(fieldKey, deferCommit) {
        DeferredIntegerFieldState(value, deferCommit, emitValue)
    }
    androidx.compose.runtime.LaunchedEffect(value, state.focused) {
        state.syncExternal(value)
    }
    return state
}

private fun formatIntegerInput(value: Int): String = value.takeUnless { it == 0 }?.toString().orEmpty()

private fun parseIntegerInput(normalized: String): Int? =
    if (normalized.isEmpty() || normalized == "-") 0 else normalized.toIntOrNull()

private fun normalizeIntegerInput(raw: String): String =
    raw.filterIndexed { index, character -> character.isDigit() || (index == 0 && character == '-') }

private fun resolveImmediateIntegerEmit(normalized: String): Int? = when {
    normalized.isEmpty() -> 0
    normalized == "-" -> null
    else -> normalized.toIntOrNull()
}

@Composable
fun AddButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SdoActionButton(label, onClick, modifier.fillMaxWidth(), enabled, SdoActionStyle.PRIMARY)
}

enum class CharacterActionStyle { PRIMARY, SECONDARY, DESTRUCTIVE }

@Composable
fun CharacterActionButton(
    label: String,
    enabled: Boolean,
    style: CharacterActionStyle,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val resolved = when (style) {
        CharacterActionStyle.PRIMARY -> SdoActionStyle.PRIMARY
        CharacterActionStyle.SECONDARY -> SdoActionStyle.SECONDARY
        CharacterActionStyle.DESTRUCTIVE -> SdoActionStyle.DESTRUCTIVE
    }
    SdoActionButton(label, onClick, modifier, enabled, resolved)
}

@Composable
fun RemoveButton(
    enabled: Boolean,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    SdoIconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(Icons.Default.Close, description, tint = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun CompactEditToggleButton(
    editing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled) return
    SdoIconButton(
        onClick = onClick,
        modifier = modifier,
    ) {
        Icon(
            imageVector = if (editing) Icons.Default.Visibility else Icons.Default.Edit,
            contentDescription = if (editing) "Visualizar" else "Editar",
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
fun SectionShowcaseHeader(
    index: String,
    title: String,
    subtitle: String,
    editing: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    trailingActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val collapsedTitle = com.kinderman.sdo.ui.LocalCollapsibleSectionTitle.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (collapsedTitle == null) {
            com.kinderman.sdo.ui.SectionHeader(index, title, Modifier.weight(1f))
        } else {
            SdoMetadataText(
                text = subtitle,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        CompactEditToggleButton(editing = enabled && editing, enabled = enabled, onClick = onToggle)
        trailingActions()
    }
}

@Composable
fun TwoFields(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val movableFirst = remember(first) { movableContentOf(first) }
    val movableSecond = remember(second) { movableContentOf(second) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale * LocalSdoPreferences.current.fontScale.multiplier
        val cybergrunge = LocalSdoPreferences.current.visualMode == com.kinderman.sdo.ui.SdoVisualMode.CYBERGRUNGE
        if (maxWidth < (if (cybergrunge) 460.dp else 360.dp) * fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                movableFirst(Modifier.fillMaxWidth())
                movableSecond(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                movableFirst(Modifier.weight(1f))
                movableSecond(Modifier.weight(1f))
            }
        }
    }
}

fun <T> List<T>.replace(index: Int, value: T): List<T> = toMutableList().also { it[index] = value }

@Composable
fun <T> ChoiceField(
    label: String,
    value: T,
    options: List<T>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    display: (T) -> String = { it.toString() },
    searchable: Boolean = options.size > 8,
    onValue: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var anchorWidth by remember { mutableIntStateOf(0) }
    val cybergrunge = LocalSdoPreferences.current.visualMode == com.kinderman.sdo.ui.SdoVisualMode.CYBERGRUNGE
    val controlShape = if (cybergrunge) CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp) else com.kinderman.sdo.ui.SdoShapeTokens.control
    val labelStyle = MaterialTheme.typography.labelLarge
    val minimumLabelSize = (10 * LocalSdoPreferences.current.fontScale.multiplier).sp
    val minFontSize = if (minimumLabelSize.value <= labelStyle.fontSize.value) minimumLabelSize else labelStyle.fontSize
    Box(modifier) {
        SdoOutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).onSizeChanged { anchorWidth = it.width },
            shape = controlShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SdoMetadataText(
                    text = "$label // ${display(value)}",
                    color = LocalContentColor.current,
                    style = labelStyle,
                    modifier = Modifier.weight(1f),
                    autoSize = TextAutoSize.StepBased(minFontSize = minFontSize, maxFontSize = labelStyle.fontSize),
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (searchable && expanded) {
            SearchableChoiceDialog(
                label = label,
                value = value,
                options = options,
                query = query,
                display = display,
                onQueryChange = { query = it },
                onSelect = { option ->
                    onValue(option)
                    expanded = false
                    query = ""
                },
                onDismiss = {
                    expanded = false
                    query = ""
                },
            )
        } else if (!searchable) {
            ChoiceDropdownMenu(
                expanded = expanded,
                anchorWidth = anchorWidth,
                options = options,
                display = display,
                onSelect = { option ->
                    onValue(option)
                    expanded = false
                },
                onDismiss = { expanded = false },
            )
        }
    }
}

@Composable
private fun <T> SearchableChoiceDialog(
    label: String,
    value: T,
    options: List<T>,
    query: String,
    display: (T) -> String,
    onQueryChange: (String) -> Unit,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val visibleOptions = if (query.isBlank()) options else options.filter { display(it).contains(query, ignoreCase = true) }
    val cybergrunge = LocalSdoPreferences.current.visualMode == com.kinderman.sdo.ui.SdoVisualMode.CYBERGRUNGE
    val dialogShape = if (cybergrunge) CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp) else com.kinderman.sdo.ui.SdoShapeTokens.panel
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = dialogShape,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(label.uppercase(), color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HudTextField("Buscar em $label", query, Modifier.fillMaxWidth(), onValue = onQueryChange)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    if (visibleOptions.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                "Nenhuma opção encontrada",
                                modifier = Modifier.padding(12.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        itemsIndexed(visibleOptions, key = { index, option -> "${display(option)}:$index" }) { _, option ->
                            SearchableChoiceOptionRow(
                                text = display(option),
                                selected = option == value,
                                onClick = { onSelect(option) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("FECHAR") } },
    )
}

@Composable
private fun SearchableChoiceOptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .sdoClickable(onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = text,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun <T> ChoiceDropdownMenu(
    expanded: Boolean,
    anchorWidth: Int,
    options: List<T>,
    display: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val cybergrunge = LocalSdoPreferences.current.visualMode == com.kinderman.sdo.ui.SdoVisualMode.CYBERGRUNGE
    val menuShape = if (cybergrunge) CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp) else com.kinderman.sdo.ui.SdoShapeTokens.panel
    val widthModifier = if (anchorWidth > 0) Modifier.requiredWidth(with(density) { anchorWidth.toDp() }) else Modifier
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = DpOffset(0.dp, 4.dp),
        shape = menuShape,
        containerColor = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = widthModifier.heightIn(max = 360.dp),
    ) {
        options.forEach { option ->
            DropdownMenuItem(
                text = { Text(display(option), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) },
                onClick = { onSelect(option) },
            )
        }
    }
}
