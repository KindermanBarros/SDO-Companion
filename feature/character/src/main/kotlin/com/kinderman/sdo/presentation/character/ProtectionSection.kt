package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.ui.SdoIconButton
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.sdoClickable

@Composable
internal fun ProtectionSection(character: Character, enabled: Boolean, onChange: (Character) -> Unit) {
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        SectionHeader("06", "Proteções")
        when (character.loadCondition) {
            com.kinderman.sdo.domain.model.LoadCondition.OVERLOADED -> AdaptiveSingleLineText("SOBRECARREGADO // −2 aplicado à Esquiva", color = MaterialTheme.colorScheme.error)
            com.kinderman.sdo.domain.model.LoadCondition.IMMOBILE -> AdaptiveSingleLineText("IMÓVEL // não pode usar Esquiva", color = MaterialTheme.colorScheme.error)
            else -> Unit
        }
        val formulas = linkedMapOf(
            "Geral" to "10 + PG DOS EQUIPAMENTOS",
            "Esquiva" to "PG + AGI + REFLEXOS",
            "Postura" to "10 + CAR + LÁBIA",
            "Mental" to "10 + INT + SANIDADE",
            "Arcana" to "10 + POD + ARCANO",
        )
        formulas.forEach { (name, formula) ->
            ProtectionEditor(
                name = name,
                formula = formula,
                base = character.protectionBase(name),
                adjustment = character.protectionAdjustments[name] ?: 0,
                total = character.protectionTotal(name),
                enabled = enabled,
            ) { updatedAdjustment ->
                onChange(
                    character.copy(
                        protectionAdjustments = character.protectionAdjustments + (name to updatedAdjustment),
                    ),
                )
            }
        }
    }
}

@Composable
private fun ProtectionEditor(
    name: String,
    formula: String,
    base: Int,
    adjustment: Int,
    total: Int,
    enabled: Boolean,
    onAdjustment: (Int) -> Unit,
) {
    var expanded by rememberSaveable(name) { mutableStateOf(false) }
    SdoInsetCard(accent = MaterialTheme.colorScheme.secondary) {
        Row(Modifier.fillMaxWidth().sdoClickable { expanded = !expanded }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                AdaptiveSingleLineText(name.uppercase(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                AdaptiveSingleLineText("TOTAL $total", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleLarge)
            }
            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (expanded) "Recolher $name" else "Expandir $name", tint = MaterialTheme.colorScheme.secondary)
        }
        if (expanded) {
            AdaptiveSingleLineText("CÁLCULO // $formula = $base", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SdoIconButton(
                    enabled = enabled && adjustment > -base,
                    onClick = { onAdjustment(adjustment - 1) },
                ) {
                    Icon(Icons.Default.Remove, "Diminuir ajuste de $name", tint = MaterialTheme.colorScheme.secondary)
                }
                AdaptiveSingleLineText("AJUSTE ${adjustment.signed()}", color = MaterialTheme.colorScheme.secondary)
                SdoIconButton(
                    enabled = enabled,
                    onClick = { onAdjustment(adjustment + 1) },
                ) {
                    Icon(Icons.Default.Add, "Aumentar ajuste de $name", tint = MaterialTheme.colorScheme.secondary)
                }
            }
            val adjustmentLabel = adjustment.signed()
            AdaptiveSingleLineText(
                "BASE $base // AJUSTE $adjustmentLabel // TOTAL $total",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
