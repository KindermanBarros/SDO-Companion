package com.kinderman.sdo.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark

@Composable
internal fun StandardTextAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) = TextButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)

@Composable
internal fun StandardIconAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) = IconButton(
    onClick = onClick,
    modifier = modifier,
    enabled = enabled,
    colors = IconButtonDefaults.iconButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContentColor = MaterialTheme.colorScheme.outline,
    ),
    content = content,
)

@PreviewLightDark
@Composable
private fun StandardControlsPreview() {
    SdoTheme {
        StandardTextAction(onClick = {}, modifier = Modifier, enabled = true) {
            androidx.compose.material3.Text("AÇÃO PADRÃO")
        }
    }
}
