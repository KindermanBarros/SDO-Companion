package com.kinderman.sdo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

@Composable
internal fun CyberGrungePanel(
    accent: Color,
    compact: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = CutCornerShape(topEnd = CyberGrungeTokens.cut, bottomStart = CyberGrungeTokens.cut),
    border: BorderStroke? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface.copy(alpha = .94f),
    content: @Composable ColumnScope.() -> Unit,
) {
    val possessionSeed = remember { System.identityHashCode(Any()) }
    val motion = rememberCyberGrungePanelMotion(possessionSeed)
    Box(
        modifier
            .fillMaxWidth()
            .background(containerColor, shape)
            .border(border ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape),
    ) {
        Box(Modifier.matchParentSize().clip(shape)) {
            CyberGrungeInterference(motion = motion, seed = possessionSeed, modifier = Modifier.matchParentSize())
            Box(Modifier.fillMaxWidth().height(3.dp).background(accent).align(Alignment.TopStart))
            Canvas(Modifier.matchParentSize()) {
                drawRect(accent.copy(alpha = .78f), size = Size(CyberGrungeTokens.railWidth.toPx(), size.height))
            }
        }
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier.padding(start = if (compact) 12.dp else 15.dp, top = 10.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
            ) {
                if (!compact) CyberGrungePanelChrome()
                content()
            }
        }
    }
}

@Composable
internal fun CyberGrungeInsetPanel(
    accent: Color,
    contentPadding: androidx.compose.ui.unit.Dp,
    verticalSpacing: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val possessionSeed = remember { System.identityHashCode(Any()) }
    val motion = rememberCyberGrungePanelMotion(possessionSeed)
    val shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = .86f), shape)
            .border(1.dp, accent.copy(alpha = .75f), shape),
    ) {
        CyberGrungeInterference(motion = motion, seed = possessionSeed, modifier = Modifier.matchParentSize().clip(shape))
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                modifier = Modifier.padding(
                    start = contentPadding + 4.dp,
                    top = contentPadding,
                    end = contentPadding,
                    bottom = contentPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                content = content,
            )
        }
    }
}

@Composable
internal fun CyberGrungeAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    style: SdoActionStyle,
    modifier: Modifier = Modifier,
) {
    val signal = when (style) {
        SdoActionStyle.PRIMARY -> MaterialTheme.colorScheme.primary
        SdoActionStyle.SECONDARY -> MaterialTheme.colorScheme.secondary
        SdoActionStyle.DESTRUCTIVE -> MaterialTheme.colorScheme.error
    }
    val disabledTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    val activeLabelColor = if (style == SdoActionStyle.PRIMARY) MaterialTheme.colorScheme.onPrimary else signal
    val labelColor = if (enabled) activeLabelColor else disabledTint
    val dotColor = if (enabled) signal else disabledTint
    val shape = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp)
    val interaction = remember { MutableInteractionSource() }
    val content: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(4.dp).background(dotColor))
            AdaptiveActionLabel(label.uppercase(), color = labelColor)
        }
    }
    if (style == SdoActionStyle.PRIMARY) {
        Button(
            onClick = onClick, enabled = enabled,
            modifier = modifier.heightIn(min = SdoSpacingTokens.minimumTouchTarget).cyberGrungePress(interaction),
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = signal,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                disabledContentColor = disabledTint,
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            interactionSource = interaction,
            content = { content() },
        )
    } else {
        OutlinedButton(
            onClick = onClick, enabled = enabled,
            modifier = modifier.heightIn(min = SdoSpacingTokens.minimumTouchTarget).cyberGrungePress(interaction),
            shape = shape,
            border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) signal else MaterialTheme.colorScheme.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = signal,
                disabledContentColor = disabledTint,
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            interactionSource = interaction,
            content = { content() },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CyberGrungeField(
    label: String,
    value: String,
    multiline: Boolean,
    placeholder: String?,
    enabled: Boolean,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions,
    modifier: Modifier = Modifier,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default,
    onValue: (String) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val fieldShape = CutCornerShape(topEnd = 16.dp, bottomStart = 10.dp)
    val filled = value.isNotEmpty()
    val hasPlaceholder = placeholder != null
    val colors = rememberCyberGrungeFieldColors(filled = filled, hasPlaceholder = hasPlaceholder)
    val fieldModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = if (multiline) 84.dp else 46.dp)
        .semantics { contentDescription = label }
        .then(if (!filled) Modifier.testTag("cybergrunge-empty-signal") else Modifier)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValue,
            enabled = enabled,
            singleLine = !multiline,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            interactionSource = interaction,
            minLines = if (multiline) 3 else 1,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
            modifier = fieldModifier,
            decorationBox = { inner ->
                OutlinedTextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = inner,
                    enabled = enabled,
                    singleLine = !multiline,
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                    interactionSource = interaction,
                    label = null,
                    placeholder = placeholder?.let { hint ->
                        {
                            Text(
                                text = hint,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = if (multiline) 3 else 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    colors = colors,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    container = {
                        CyberGrungeFieldContainer(
                            filled = filled,
                            hasPlaceholder = placeholder != null,
                            enabled = enabled,
                            interaction = interaction,
                            colors = colors,
                            shape = fieldShape,
                        )
                    },
                )
            },
        )
    }
}

@Composable
private fun rememberCyberGrungeFieldColors(filled: Boolean, hasPlaceholder: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = when {
        filled -> MaterialTheme.colorScheme.secondary.copy(alpha = .72f)
        hasPlaceholder -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = .85f)
        else -> Color.Transparent
    },
    focusedContainerColor = if (filled) Color.Black.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.45f),
    unfocusedContainerColor = when {
        filled -> Color.Black.copy(alpha = 0.82f)
        hasPlaceholder -> Color.Black.copy(alpha = 0.36f)
        else -> Color.Transparent
    },
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .72f),
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CyberGrungeFieldContainer(
    filled: Boolean,
    hasPlaceholder: Boolean,
    enabled: Boolean,
    interaction: MutableInteractionSource,
    colors: androidx.compose.material3.TextFieldColors,
    shape: Shape,
) {
    Box(Modifier.fillMaxSize()) {
        if (filled) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(top = 2.dp, start = 2.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), shape),
            )
        }
        OutlinedTextFieldDefaults.Container(
            enabled = enabled,
            isError = false,
            interactionSource = interaction,
            colors = colors,
            shape = shape,
        )
        if (!filled && !hasPlaceholder) {
            CyberGrungeEmptySignal(Modifier.align(Alignment.Center).padding(horizontal = 14.dp))
        }
    }
}

@Composable
internal fun CyberGrungeChoiceRow(
    label: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    badge: @Composable () -> Unit,
) {
    val accent = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(
        Modifier.fillMaxWidth()
            .border(1.dp, accent, CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp))
            .clip(CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp))
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(18.dp).height(18.dp).border(2.dp, accent).padding(3.dp)) {
            if (selected) Box(Modifier.fillMaxSize().background(accent))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            badge()
            Text(
                text = label.uppercase(),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Text(if (selected) "LOCK" else "OPEN", color = accent, style = MaterialTheme.typography.labelSmall)
    }
}

@PreviewLightDark
@Composable
private fun CybergrungeComponentsPreview() {
    SdoTheme(SdoPreferences(visualMode = SdoVisualMode.CYBERGRUNGE, theme = SdoThemeVariant.CYBERGRUNGE_SIGNAL)) {
        CyberGrungePanel(
            accent = MaterialTheme.colorScheme.primary,
            compact = false,
            modifier = Modifier,
        ) {
            Text("CYBERGRUNGE PANEL", color = MaterialTheme.colorScheme.onSurface)
            CyberGrungeAction("EXECUTAR", onClick = {}, enabled = true, style = SdoActionStyle.PRIMARY)
        }
    }
}
