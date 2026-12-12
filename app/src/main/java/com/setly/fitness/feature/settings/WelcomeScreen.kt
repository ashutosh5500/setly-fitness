package com.setly.fitness.feature.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.ui.theme.SetlyTheme

/**
 * First screen a new user sees. One job: choose units (required) and a theme, then start.
 * The screen explains itself: no guide, no modals; a missing unit shows an inline message.
 */
@Composable
internal fun WelcomeScreen(saving: Boolean, onComplete: (AppTheme, UnitSystem) -> Unit) {
    var theme by rememberSaveable { mutableStateOf(AppTheme.LIGHT) }
    var units by rememberSaveable { mutableStateOf<UnitSystem?>(null) }
    var showValidation by rememberSaveable { mutableStateOf(false) }
    BackHandler {}

    SetlyTheme(darkTheme = true) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 32.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Bold, color = colors.primary)
                            Text(stringResource(R.string.welcome_tagline), style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurfaceVariant)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.welcome_choose_units),
                                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                UnitSystem.entries.forEach { option ->
                                    UnitChoice(option, units == option, !saving) {
                                        units = option
                                        showValidation = false
                                    }
                                }
                            }
                            if (showValidation) {
                                Text(stringResource(R.string.settings_choose_a_unit_system_to_continue),
                                    style = MaterialTheme.typography.bodyLarge, color = colors.error)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.settings_theme),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppTheme.entries.forEach { option ->
                                    FilterChip(
                                        selected = theme == option, enabled = !saving,
                                        onClick = { theme = option },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        leadingIcon = if (theme == option) {
                                            { Icon(Icons.Filled.Check, contentDescription = null) }
                                        } else null,
                                        label = {
                                            Text(stringResource(
                                                if (option == AppTheme.LIGHT) R.string.welcome_light else R.string.welcome_dark))
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Text(stringResource(R.string.welcome_change_selections_later),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp))
                    WelcomeAction(when (units) {
                        null -> R.string.welcome_continue
                        UnitSystem.METRIC -> R.string.welcome_continue_metric
                        UnitSystem.IMPERIAL -> R.string.welcome_continue_imperial
                    }, enabled = !saving) {
                        val selected = units
                        if (selected == null) showValidation = true else onComplete(theme, selected)
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** A large, thumb-friendly choice. The unit itself (kg / lb) is the hero text. */
@Composable
private fun UnitChoice(units: UnitSystem, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .selectable(selected, enabled, Role.RadioButton, onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(units.symbol), Modifier.width(64.dp),
                style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                color = if (selected) colors.primary else colors.onSurface)
            Column(Modifier.weight(1f)) {
                Text(stringResource(units.title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(units.description), style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
            }
            RadioButton(selected, onClick = null, enabled = enabled)
        }
    }
}

@Composable
private fun WelcomeAction(@StringRes label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick,
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
    }
}

private val UnitSystem.symbol: Int
    get() = if (this == UnitSystem.METRIC) R.string.welcome_metric_symbol else R.string.welcome_imperial_symbol

private val UnitSystem.title: Int
    get() = if (this == UnitSystem.METRIC) R.string.welcome_metric else R.string.welcome_imperial

private val UnitSystem.description: Int
    get() = if (this == UnitSystem.METRIC) R.string.welcome_metric_description else R.string.welcome_imperial_description
