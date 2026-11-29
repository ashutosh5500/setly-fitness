package com.setly.fitness.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.setly.fitness.domain.settings.*
import com.setly.fitness.ui.theme.ReferenceAccent
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun WelcomeDialog(saving: Boolean, onComplete: (AppTheme, UnitSystem) -> Unit) {
    var theme by rememberSaveable { mutableStateOf(AppTheme.LIGHT.name) }
    var units by rememberSaveable { mutableStateOf<String?>(null) }
    var invalidAttempts by rememberSaveable { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    val shakeDistance = with(LocalDensity.current) { 8.dp.toPx() }
    LaunchedEffect(invalidAttempts, units) {
        shake.snapTo(0f)
        if (invalidAttempts > 0 && units == null) {
            for (offset in listOf(-1f, 1f, -0.6f, 0.6f, 0f)) {
                shake.animateTo(offset * shakeDistance, tween(55))
            }
        }
    }
    AlertDialog(onDismissRequest = {}, properties = DialogProperties(
        dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Welcome to Setly") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Theme")
                AppTheme.entries.forEach { option ->
                    ChoiceRow(option.name.lowercase().replaceFirstChar { it.uppercase() }, theme == option.name, !saving) { theme = option.name }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Column(Modifier.graphicsLayer { translationX = shake.value }) {
                    Text("Unit System")
                    UnitSystem.entries.forEach { option ->
                        ChoiceRow(if (option == UnitSystem.METRIC) "Metric (kgs)" else "Imperial (lbs)",
                            units == option.name, !saving) { units = option.name }
                    }
                }
                AnimatedVisibility(invalidAttempts > 0 && units == null) {
                    Text("Choose a unit system to continue.", color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                Text("Your selections can be changed from the Settings menu later.", Modifier.padding(top = 16.dp))
            }
        },
        confirmButton = { TextButton(enabled = !saving, onClick = {
            val selectedUnits = units
            if (selectedUnits == null) invalidAttempts++
            else onComplete(AppTheme.valueOf(theme), UnitSystem.valueOf(selectedUnits))
        }) { Text("OK") } })
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    busy: Boolean,
    onChange: (AppSettings) -> Unit,
    onBack: () -> Unit,
    onExport: (() -> Unit)? = null,
    onExportMeasurements: (() -> Unit)? = null,
    exporting: Boolean = false,
    onBackup: (() -> Unit)? = null,
    onRestore: (() -> Unit)? = null,
    onImportFitNotes: (() -> Unit)? = null,
    onDriveBackup: (() -> Unit)? = null,
    onDriveRestore: (() -> Unit)? = null,
    driveDailyEnabled: Boolean = false,
    driveDailyStatus: String = "",
    onToggleDriveDaily: (() -> Unit)? = null,
    onDeleteWorkoutHistory: (() -> Unit)? = null,
    driveSyncEnabled: Boolean = false,
    driveSyncStatus: String = "",
    onDriveSync: (() -> Unit)? = null,
    onDisableDriveSync: (() -> Unit)? = null
) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().height(48.dp).background(Color(0xFF303030)), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onBack, modifier = Modifier.size(48.dp).semantics { contentDescription = "Navigate up" }) {
                    Text("‹", color = Color.White, fontSize = 32.sp)
                }
                Text("Settings", color = Color.White, fontSize = 20.sp)
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text("SETTINGS", color = ReferenceAccent, modifier = Modifier.padding(vertical = 12.dp))
                SettingRow("Theme", if (settings.theme == AppTheme.LIGHT) "Light" else "Dark", !busy) { dialog = "theme" }
                SettingRow("Unit System", if (settings.unitSystem == UnitSystem.METRIC) "Metric" else "Imperial", !busy) { dialog = "units" }
                SettingRow("Calendar Week Start", weekDayLabel(settings.firstDayOfWeek), !busy) { dialog = "weekStart" }
                SettingRow("Default Weight Increment",
                    "${editableNumber(settings.unitSystem.displayWeight(settings.weightIncrementKg))} ${settings.unitSystem.weightUnit}", !busy) { dialog = "increment" }
                ToggleSetting("Track Personal Records", "Highlight new weight and estimated one-rep max records",
                    settings.trackPersonalRecords, !busy) { onChange(settings.copy(trackPersonalRecords = it)) }
                ToggleSetting("Mark Sets Complete", "Display a checkbox next to each set to indicate that it is complete",
                    settings.showCompletedSets, !busy) { onChange(settings.copy(showCompletedSets = it)) }
                ToggleSetting("Auto-Select Next Set", "Open the next pending set after logging a planned or copied set",
                    settings.autoSelectNextSet, !busy) { onChange(settings.copy(autoSelectNextSet = it)) }
                ToggleSetting("Start Workout Timer Automatically", "Start timing when you log the first set of today's workout",
                    settings.workoutTimerAutoStart, !busy) { onChange(settings.copy(workoutTimerAutoStart = it)) }
                ToggleSetting("Stop Workout Timer Automatically", "Stop timing when every set in today's workout is complete",
                    settings.workoutTimerAutoStop, !busy && settings.showCompletedSets) {
                    onChange(settings.copy(workoutTimerAutoStop = it))
                }
                ToggleSetting("Keep Screen On", "Prevent the device from sleeping while the training screen is open",
                    settings.keepScreenOn, !busy) { onChange(settings.copy(keepScreenOn = it)) }
                SettingRow("Workout log display", "Choose which exercise details appear on the home screen", !busy) {
                    dialog = "homeDisplay"
                }
                SettingRow("Workout log navigation", "Set how day navigation and Back work", !busy) {
                    dialog = "homeNavigation"
                }
                SettingRow("Replay guides", "Show first-visit tips again", !busy && settings.dismissedGuides.isNotEmpty()) {
                    dialog = "replayGuides"
                }
                if (onExport != null) {
                    Text("DATA", color = ReferenceAccent, modifier = Modifier.padding(vertical = 12.dp))
                    SettingRow("Export workout CSV", "Save workout history for a spreadsheet",
                        !busy && !exporting, onExport)
                }
                if (onExportMeasurements != null) SettingRow("Export measurement CSV", "Save Body Tracker entries for a spreadsheet",
                    !busy && !exporting, onExportMeasurements)
                if (onBackup != null) SettingRow("Back up Setly", "Save workouts, routines and measurements to a file",
                    !busy && !exporting, onBackup)
                if (onRestore != null) SettingRow("Restore Setly backup", "Replace local data with a Setly backup file",
                    !busy && !exporting, onRestore)
                if (onDriveBackup != null) SettingRow("Back up to Google Drive", "Save a snapshot to your Google account",
                    !busy && !exporting, onDriveBackup)
                if (onToggleDriveDaily != null) SettingRow(
                    if (driveDailyEnabled) "Disable daily Drive backup" else "Enable daily Drive backup",
                    if (driveDailyEnabled) driveDailyStatus
                    else "Save a backup now and keep up to five scheduled versions from this device",
                    !busy && !exporting, onToggleDriveDaily)
                if (onDriveRestore != null) SettingRow("Restore from Google Drive", "Choose a saved snapshot in your Google account",
                    !busy && !exporting, onDriveRestore)
                if (onDriveSync != null) {
                    SettingRow(if (driveSyncEnabled) "Sync with Drive now" else "Enable Drive sync",
                        driveSyncStatus, !busy && !exporting, onDriveSync)
                }
                if (driveSyncEnabled && onDisableDriveSync != null) {
                    SettingRow("Turn off Drive sync", "Stop automatic sync on this device",
                        !busy && !exporting, onDisableDriveSync)
                }
                if (onImportFitNotes != null) SettingRow("Import workout data", "Add data from a FitNotes backup or a Setly or FitNotes CSV",
                    !busy && !exporting, onImportFitNotes)
                if (onDeleteWorkoutHistory != null) {
                    SettingRow("Delete workout history", "Remove all workout sets, comments, groups, and recorded times",
                        !busy && !exporting) { dialog = "deleteWorkoutHistory" }
                }
                if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    when (dialog) {
        "theme" -> SelectionDialog("Theme", listOf("Light", "Dark"), settings.theme.ordinal,
            onDismiss = { dialog = null }, onSelect = { onChange(settings.copy(theme = AppTheme.entries[it])); dialog = null })
        "units" -> SelectionDialog("Unit System", listOf("Metric (kgs)", "Imperial (lbs)"), settings.unitSystem.ordinal,
            onDismiss = { dialog = null }, onSelect = { onChange(settings.copy(unitSystem = UnitSystem.entries[it])); dialog = null })
        "weekStart" -> SelectionDialog("Calendar Week Start", DayOfWeek.entries.map(::weekDayLabel),
            settings.firstDayOfWeek.ordinal, onDismiss = { dialog = null }, onSelect = {
                onChange(settings.copy(firstDayOfWeek = DayOfWeek.entries[it])); dialog = null
            })
        "homeNavigation" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Workout log navigation") },
            text = {
                Column {
                    ToggleSetting("Skip empty days", "Jump to a day with sets or to today", settings.skipEmptyWorkoutDays, !busy) {
                        onChange(settings.copy(skipEmptyWorkoutDays = it))
                    }
                    ToggleSetting("Confirm before exiting", "Ask before closing Setly from the workout log", settings.confirmExit, !busy) {
                        onChange(settings.copy(confirmExit = it))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } }
        )
        "homeDisplay" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Workout log display") },
            text = {
                Column {
                    ToggleSetting("Category names", "Show the category under each exercise", settings.showHomeCategories, !busy) {
                        onChange(settings.copy(showHomeCategories = it))
                    }
                    ToggleSetting("Category colors", "Show a colored marker beside each exercise", settings.showHomeCategoryColors, !busy) {
                        onChange(settings.copy(showHomeCategoryColors = it))
                    }
                    ToggleSetting("Set counts", "Show the number of sets for each exercise", settings.showHomeSetCounts, !busy) {
                        onChange(settings.copy(showHomeSetCounts = it))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Done") } }
        )
        "deleteWorkoutHistory" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Delete all workout history?") },
            text = { Text("This permanently deletes all local workout sets, comments, groups, and recorded times. Your exercise library, routines, goals, and measurements stay available.") },
            confirmButton = {
                TextButton(enabled = !busy && !exporting, onClick = {
                    dialog = null
                    onDeleteWorkoutHistory?.invoke()
                }) { Text("Delete history") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        "replayGuides" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Replay first-visit guides?") },
            text = { Text("The tips will appear again as you open the workout log, exercise list, and calendar.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    onChange(settings.copy(dismissedGuides = emptySet()))
                    dialog = null
                }) { Text("Replay") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        "increment" -> IncrementDialog(settings, onDismiss = { dialog = null }, onSave = {
            onChange(settings.copy(weightIncrementKg = it)); dialog = null
        })
    }
}

private fun weekDayLabel(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.getDefault())

@Composable
private fun ChoiceRow(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun SettingRow(title: String, summary: String, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 12.dp)) {
        Text(title, fontSize = 18.sp)
        Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
    HorizontalDivider()
}

@Composable
private fun ToggleSetting(title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 18.sp)
            Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        }
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
    }
    HorizontalDivider()
}

@Composable
private fun SelectionDialog(title: String, options: List<String>, selected: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column { options.forEachIndexed { index, option -> ChoiceRow(option, selected == index) { onSelect(index) } } }
    }, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}

@Composable
private fun IncrementDialog(settings: AppSettings, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var input by rememberSaveable { mutableStateOf(editableNumber(settings.unitSystem.displayWeight(settings.weightIncrementKg))) }
    val value = input.replace(',', '.').toDoubleOrNull()
    val valid = value != null && value.isFinite() && value > 0 && settings.unitSystem.storedWeight(value).isFinite()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Default Weight Increment") }, text = {
        OutlinedTextField(input, { input = it }, label = { Text(settings.unitSystem.weightUnit) },
            singleLine = true, isError = !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            supportingText = { if (!valid) Text("Enter a number greater than zero") })
    }, confirmButton = { TextButton(enabled = valid, onClick = { value?.let { onSave(settings.unitSystem.storedWeight(it)) } }) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } })
}
