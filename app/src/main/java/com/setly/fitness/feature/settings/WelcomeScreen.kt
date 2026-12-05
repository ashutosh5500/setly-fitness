package com.setly.fitness.feature.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.setly.fitness.R
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.ui.theme.SetlyTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WelcomeScreen(saving: Boolean, onComplete: (AppTheme, UnitSystem) -> Unit) {
    var theme by rememberSaveable { mutableStateOf(AppTheme.LIGHT) }
    var units by rememberSaveable { mutableStateOf<UnitSystem?>(null) }
    var showGuide by rememberSaveable { mutableStateOf(true) }
    var showValidation by rememberSaveable { mutableStateOf(false) }
    val preview = units ?: UnitSystem.METRIC
    BackHandler(enabled = !showGuide && !showValidation) {}

    SetlyTheme(darkTheme = true) {
        val colors = MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.app_name), Modifier.weight(1f),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold, color = colors.primary)
                        TextButton(onClick = { showGuide = true }, enabled = !saving) {
                            Text(stringResource(R.string.welcome_guide))
                        }
                    }
                    HorizontalDivider()
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(stringResource(R.string.welcome_training_log),
                            style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall,
                            fontFamily = FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)),
                            fontWeight = FontWeight.Bold)
                        UnitPreview(preview)
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            UnitSystem.entries.forEach { option ->
                                UnitChoice(option, units == option, !saving) { units = option }
                            }
                        }
                        Text(stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.labelLarge)
                        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppTheme.entries.forEach { option ->
                                FilterChip(
                                    selected = theme == option, enabled = !saving,
                                    onClick = { theme = option },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    label = { Text(stringResource(if (option == AppTheme.LIGHT) R.string.welcome_light else R.string.welcome_dark)) }
                                )
                            }
                        }
                    }
                    WelcomeAction(when (units) {
                        null -> R.string.welcome_continue
                        UnitSystem.METRIC -> R.string.welcome_continue_metric
                        UnitSystem.IMPERIAL -> R.string.welcome_continue_imperial
                    }, enabled = !saving) {
                        val selected = units
                        if (selected == null) showValidation = true else onComplete(theme, selected)
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        if (showGuide || showValidation) {
            val dismiss = { showGuide = false; showValidation = false }
            Dialog(onDismissRequest = dismiss) {
                val view = LocalView.current
                SideEffect {
                    (view.parent as? DialogWindowProvider)?.window?.setGravity(android.view.Gravity.BOTTOM)
                }
                Surface(
                    modifier = Modifier.padding(bottom = 20.dp),
                    color = colors.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(if (showValidation) R.string.welcome_action_required else R.string.welcome_quick_guide),
                            color = if (showValidation) colors.error else colors.primary,
                            style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(if (showValidation) R.string.settings_choose_a_unit_system_to_continue else R.string.welcome_choose_units),
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(if (showValidation) R.string.welcome_validation_body else R.string.welcome_guide_body),
                            style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = dismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = MaterialTheme.shapes.medium) {
                            Text(stringResource(if (showValidation) R.string.welcome_choose_units else R.string.welcome_got_it), Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitPreview(units: UnitSystem) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.large) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.welcome_training_units), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(units.title), style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold, color = colors.primary)
                Text(stringResource(units.description), style = MaterialTheme.typography.bodyMedium)
            }
            val ink = colors.primary
            Canvas(Modifier.padding(start = 8.dp).size(60.dp)) {
                val x = size.width
                val center = size.height / 2
                val stroke = 3.dp.toPx()
                drawLine(ink, Offset(0f, center), Offset(x, center), stroke, StrokeCap.Round)
                for (fraction in listOf(.16f, .28f, .72f, .84f)) {
                    val halfHeight = if (fraction == .28f || fraction == .72f) center * .64f else center * .4f
                    drawLine(ink, Offset(x * fraction, center - halfHeight),
                        Offset(x * fraction, center + halfHeight), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun UnitChoice(units: UnitSystem, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, colors.primary) else null
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected, enabled, Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled,
        shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        Text("→")
    }
}

private val UnitSystem.title: Int
    get() = if (this == UnitSystem.METRIC) R.string.welcome_metric else R.string.welcome_imperial

private val UnitSystem.description: Int
    get() = if (this == UnitSystem.METRIC) R.string.welcome_metric_description else R.string.welcome_imperial_description
