package com.kinderman.sdo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Bounds scrollable content to the available window and reflows actions on compact phones. */
@Composable
fun SdoAdaptiveDialog(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    titleTrailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val shape = if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
        CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp)
    } else {
        SdoShapeTokens.panel
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .heightIn(max = maxHeight).testTag("sdo_adaptive_dialog"),
                shape = shape,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AdaptiveSingleLineText(
                            text = title,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        titleTrailing()
                    }
                    Box(Modifier.fillMaxWidth().weight(1f, fill = false)) { content() }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) { actions() }
                }
            }
        }
    }
}
