package com.kinderman.sdo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.core.designsystem.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SdoCompactFilterBar(
    activeFilters: List<String>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val toggleLabel = stringResource(if (expanded) R.string.compact_filters_hide else R.string.compact_filters_show)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoOutlinedButton(
                onClick = { expanded = !expanded },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .semantics { role = Role.Button },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            ) {
                AdaptiveSingleLineText(
                    text = if (activeFilters.isEmpty()) toggleLabel else "$toggleLabel (${activeFilters.size})",
                    style = MaterialTheme.typography.labelLarge,
                    minimumSize = 8.sp,
                )
            }
            if (activeFilters.isNotEmpty()) {
                SdoTextButton(
                    onClick = onClear,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) {
                    AdaptiveSingleLineText(
                        text = stringResource(R.string.compact_filters_clear),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        minimumSize = 8.sp,
                    )
                }
            }
        }
        if (activeFilters.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                activeFilters.forEach { filter ->
                    TelemetryTag(filter, MaterialTheme.colorScheme.secondary)
                }
            }
        }
        if (expanded) content()
    }
}
