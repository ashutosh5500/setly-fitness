package com.setly.fitness.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.setly.fitness.R
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.AppTheme
import com.setly.fitness.domain.settings.UnitSystem
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.storedWeight
import com.setly.fitness.domain.settings.weightUnit
import com.setly.fitness.feature.log.contentEntrance
import com.setly.fitness.ui.theme.ReferenceAccent
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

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
    driveSyncProgress: com.setly.fitness.data.DriveSyncProgress? = null,
    onDriveSync: (() -> Unit)? = null,
    onDisableDriveSync: (() -> Unit)? = null
) {
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val privacyUrl = stringResource(R.string.settings_privacy_policy_url)
    var backupsOpen by rememberSaveable { mutableStateOf(false) }
    val sectionMotion = Modifier.contentEntrance(backupsOpen, 180) { _, opening -> if (opening) 1 else -1 }
    if (backupsOpen) {
        val backToSettings = { backupsOpen = false }
        BackHandler(onBack = backToSettings)
        StorageScreen(
            title = stringResource(R.string.storage_backups),
            contentModifier = sectionMotion,
            actionLabel = stringResource(R.string.storage_back_settings),
            onAction = backToSettings, onBack = backToSettings
        ) {
            StorageSummary(stringResource(R.string.storage_local_snapshot),
                stringResource(R.string.storage_workout_data), stringResource(R.string.storage_snapshot_detail))
            if (onBackup != null) SettingRow(
                stringResource(R.string.settings_back_up_setly),
                stringResource(R.string.settings_back_up_setly_summary),
                !busy && !exporting, onBackup)
            if (onRestore != null) SettingRow(
                stringResource(R.string.settings_restore_setly_backup),
                stringResource(R.string.settings_restore_setly_backup_summary),
                !busy && !exporting, onRestore)
            if (onDriveBackup != null) SettingRow(
                stringResource(R.string.settings_back_up_to_google_drive),
                stringResource(R.string.settings_back_up_to_google_drive_summary),
                !busy && !exporting, onDriveBackup)
            if (onDriveRestore != null) SettingRow(
                stringResource(R.string.settings_restore_from_google_drive),
                stringResource(R.string.settings_restore_from_google_drive_summary),
                !busy && !exporting, onDriveRestore)
            if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()) {
            Row(Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(MaterialTheme.colorScheme.surface), verticalAlignment = Alignment.CenterVertically) {
                val navigateUpLabel = stringResource(R.string.navigate_up)
                TextButton(
                    onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = navigateUpLabel }) {
                    Text("‹", color = MaterialTheme.colorScheme.onSurface, fontSize = 32.sp)
                }
                Text(stringResource(R.string.app_name), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Column(sectionMotion
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.settings_title), Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                SettingRow(stringResource(R.string.settings_privacy_policy), privacyUrl, true) {
                    try {
                        uriHandler.openUri(privacyUrl)
                    } catch (_: IllegalArgumentException) {
                        android.widget.Toast.makeText(context, R.string.settings_privacy_policy_open_error,
                            android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                StorageSummary(stringResource(R.string.storage_heading), stringResource(R.string.storage_on_device),
                    stringResource(R.string.storage_offline))
                if (onBackup != null || onRestore != null || onDriveBackup != null || onDriveRestore != null) {
                    SettingRow(stringResource(R.string.storage_backup_restore),
                        stringResource(R.string.storage_snapshot_detail), !busy && !exporting) { backupsOpen = true }
                }
                SettingRow(
                    stringResource(R.string.settings_theme),
                    if (settings.theme == AppTheme.LIGHT) stringResource(R.string.settings_light) else stringResource(
                        R.string.settings_dark
                    ),
                    !busy
                ) { dialog = "theme" }
                SettingRow(
                    stringResource(R.string.settings_unit_system),
                    if (settings.unitSystem == UnitSystem.METRIC) stringResource(R.string.settings_metric) else stringResource(
                        R.string.settings_imperial
                    ),
                    !busy
                ) { dialog = "units" }
                SettingRow(
                    stringResource(R.string.settings_calendar_week_start),
                    weekDayLabel(settings.firstDayOfWeek),
                    !busy
                ) { dialog = "weekStart" }
                SettingRow(
                    stringResource(R.string.settings_default_weight_increment),
                    "${editableNumber(settings.unitSystem.displayWeight(settings.weightIncrementKg))} ${settings.unitSystem.weightUnit}", !busy) { dialog = "increment" }
                ToggleSetting(
                    stringResource(R.string.settings_track_personal_records),
                    stringResource(R.string.settings_track_personal_records_summary),
                    settings.trackPersonalRecords, !busy) { onChange(settings.copy(trackPersonalRecords = it)) }
                ToggleSetting(
                    stringResource(R.string.settings_mark_sets_complete),
                    stringResource(R.string.settings_mark_sets_complete_summary),
                    settings.showCompletedSets, !busy) { onChange(settings.copy(showCompletedSets = it)) }
                ToggleSetting(
                    stringResource(R.string.settings_auto_select_next_set),
                    stringResource(R.string.settings_auto_select_next_set_summary),
                    settings.autoSelectNextSet, !busy) { onChange(settings.copy(autoSelectNextSet = it)) }
                ToggleSetting(
                    stringResource(R.string.settings_start_workout_timer_automatically),
                    stringResource(R.string.settings_start_workout_timer_automatically_summary),
                    settings.workoutTimerAutoStart, !busy) { onChange(settings.copy(workoutTimerAutoStart = it)) }
                ToggleSetting(
                    stringResource(R.string.settings_stop_workout_timer_automatically),
                    stringResource(R.string.settings_stop_workout_timer_automatically_summary),
                    settings.workoutTimerAutoStop, !busy && settings.showCompletedSets) {
                    onChange(settings.copy(workoutTimerAutoStop = it))
                }
                ToggleSetting(
                    stringResource(R.string.settings_keep_screen_on),
                    stringResource(R.string.settings_keep_screen_on_summary),
                    settings.keepScreenOn, !busy) { onChange(settings.copy(keepScreenOn = it)) }
                SettingRow(
                    stringResource(R.string.settings_workout_log_display),
                    stringResource(R.string.settings_workout_log_display_summary),
                    !busy
                ) {
                    dialog = "homeDisplay"
                }
                SettingRow(
                    stringResource(R.string.settings_workout_log_navigation),
                    stringResource(R.string.settings_workout_log_navigation_summary),
                    !busy
                ) {
                    dialog = "homeNavigation"
                }
                SettingRow(
                    stringResource(R.string.settings_replay_guides),
                    stringResource(R.string.settings_replay_guides_summary),
                    !busy && settings.dismissedGuides.isNotEmpty()
                ) {
                    dialog = "replayGuides"
                }
                if (onExport != null) {
                    Text(
                        stringResource(R.string.settings_data_heading),
                        color = ReferenceAccent,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    SettingRow(
                        stringResource(R.string.settings_export_workout_csv),
                        stringResource(R.string.settings_export_workout_csv_summary),
                        !busy && !exporting, onExport)
                }
                if (onExportMeasurements != null) SettingRow(
                    stringResource(R.string.settings_export_measurement_csv),
                    stringResource(R.string.settings_export_measurement_csv_summary),
                    !busy && !exporting, onExportMeasurements)
                if (onToggleDriveDaily != null) SettingRow(
                    if (driveDailyEnabled) stringResource(R.string.settings_disable_daily_drive_backup) else stringResource(
                        R.string.settings_enable_daily_drive_backup
                    ),
                    if (driveDailyEnabled) driveDailyStatus
                    else stringResource(R.string.settings_save_a_backup_now_and_keep_up_to),
                    !busy && !exporting, onToggleDriveDaily)
                if (onDriveSync != null) {
                    SettingRow(
                        if (driveSyncEnabled) stringResource(R.string.settings_sync_with_drive_now) else stringResource(
                            R.string.settings_enable_drive_sync
                        ),
                        driveSyncStatus, !busy && !exporting, onDriveSync)
                }
                driveSyncProgress?.let { sync ->
                    val percent = sync.percent.coerceIn(0, 100)
                    val status = stringResource(
                        when (sync.stage) {
                            com.setly.fitness.data.DriveSyncStage.Checking -> R.string.drive_sync_checking
                            com.setly.fitness.data.DriveSyncStage.Preparing -> R.string.drive_sync_preparing
                            com.setly.fitness.data.DriveSyncStage.Uploading -> R.string.drive_sync_uploading
                            com.setly.fitness.data.DriveSyncStage.Downloading -> R.string.drive_sync_downloading
                            com.setly.fitness.data.DriveSyncStage.Applying -> R.string.drive_sync_applying
                            com.setly.fitness.data.DriveSyncStage.Finishing -> R.string.drive_sync_finishing
                            com.setly.fitness.data.DriveSyncStage.Complete -> R.string.drive_sync_complete
                        }
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.drive_sync_progress, status, percent))
                        LinearProgressIndicator(
                            progress = { percent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        )
                    }
                }
                if (driveSyncEnabled && onDisableDriveSync != null) {
                    SettingRow(
                        stringResource(R.string.settings_turn_off_drive_sync),
                        stringResource(R.string.settings_turn_off_drive_sync_summary),
                        !busy && !exporting, onDisableDriveSync)
                }
                if (onImportFitNotes != null) SettingRow(
                    stringResource(R.string.settings_import_workout_data),
                    stringResource(R.string.settings_import_workout_data_summary),
                    !busy && !exporting, onImportFitNotes)
                if (onDeleteWorkoutHistory != null) {
                    SettingRow(
                        stringResource(R.string.settings_delete_workout_history),
                        stringResource(R.string.settings_delete_workout_history_summary),
                        !busy && !exporting) { dialog = "deleteWorkoutHistory" }
                }
                if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    when (dialog) {
        "theme" -> SelectionDialog(
            stringResource(R.string.settings_theme),
            listOf(stringResource(R.string.settings_light), stringResource(R.string.settings_dark)),
            settings.theme.ordinal,
            onDismiss = { dialog = null }, onSelect = { onChange(settings.copy(theme = AppTheme.entries[it])); dialog = null })

        "units" -> SelectionDialog(
            stringResource(R.string.settings_unit_system),
            listOf(
                stringResource(R.string.settings_metric_kgs),
                stringResource(R.string.settings_imperial_lbs)
            ),
            settings.unitSystem.ordinal,
            onDismiss = { dialog = null }, onSelect = { onChange(settings.copy(unitSystem = UnitSystem.entries[it])); dialog = null })

        "weekStart" -> SelectionDialog(
            stringResource(R.string.settings_calendar_week_start),
            DayOfWeek.entries.map(::weekDayLabel),
            settings.firstDayOfWeek.ordinal, onDismiss = { dialog = null }, onSelect = {
                onChange(settings.copy(firstDayOfWeek = DayOfWeek.entries[it])); dialog = null
            })
        "homeNavigation" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_workout_log_navigation)) },
            text = {
                Column {
                    ToggleSetting(
                        stringResource(R.string.settings_skip_empty_days),
                        stringResource(R.string.settings_skip_empty_days_summary),
                        settings.skipEmptyWorkoutDays,
                        !busy
                    ) {
                        onChange(settings.copy(skipEmptyWorkoutDays = it))
                    }
                    ToggleSetting(
                        stringResource(R.string.settings_confirm_before_exiting),
                        stringResource(R.string.settings_confirm_before_exiting_summary),
                        settings.confirmExit,
                        !busy
                    ) {
                        onChange(settings.copy(confirmExit = it))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                }) { Text(stringResource(R.string.action_done)) }
            }
        )
        "homeDisplay" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_workout_log_display)) },
            text = {
                Column {
                    ToggleSetting(
                        stringResource(R.string.settings_category_names),
                        stringResource(R.string.settings_category_names_summary),
                        settings.showHomeCategories,
                        !busy
                    ) {
                        onChange(settings.copy(showHomeCategories = it))
                    }
                    ToggleSetting(
                        stringResource(R.string.settings_category_colors),
                        stringResource(R.string.settings_category_colors_summary),
                        settings.showHomeCategoryColors,
                        !busy
                    ) {
                        onChange(settings.copy(showHomeCategoryColors = it))
                    }
                    ToggleSetting(
                        stringResource(R.string.settings_set_counts),
                        stringResource(R.string.settings_set_counts_summary),
                        settings.showHomeSetCounts,
                        !busy
                    ) {
                        onChange(settings.copy(showHomeSetCounts = it))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                }) { Text(stringResource(R.string.action_done)) }
            }
        )
        "deleteWorkoutHistory" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_delete_all_workout_history)) },
            text = { Text(stringResource(R.string.settings_this_permanently_deletes_all_local_workout_sets_comments)) },
            confirmButton = {
                TextButton(enabled = !busy && !exporting, onClick = {
                    dialog = null
                    onDeleteWorkoutHistory?.invoke()
                }) { Text(stringResource(R.string.settings_delete_history)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    dialog = null
                }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
        "replayGuides" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_replay_first_visit_guides)) },
            text = { Text(stringResource(R.string.settings_the_tips_will_appear_again_as_you_open)) },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    onChange(settings.copy(dismissedGuides = emptySet()))
                    dialog = null
                }) { Text(stringResource(R.string.settings_replay)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    dialog = null
                }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
        "increment" -> IncrementDialog(settings, onDismiss = { dialog = null }, onSave = {
            onChange(settings.copy(weightIncrementKg = it)); dialog = null
        })
    }
}

private fun weekDayLabel(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.getDefault())

@Composable
private fun ChoiceRow(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier
        .fillMaxWidth()
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun SettingRow(title: String, summary: String, enabled: Boolean, onClick: () -> Unit) {
    Column(Modifier
        .fillMaxWidth()
        .clickable(enabled = enabled, onClick = onClick)
        .padding(vertical = 12.dp)) {
        Text(title, fontSize = 18.sp)
        Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
    }
    HorizontalDivider()
}

@Composable
private fun ToggleSetting(title: String, summary: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier
        .fillMaxWidth()
        .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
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
    },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}

@Composable
private fun IncrementDialog(settings: AppSettings, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var input by rememberSaveable { mutableStateOf(editableNumber(settings.unitSystem.displayWeight(settings.weightIncrementKg))) }
    val value = input.replace(',', '.').toDoubleOrNull()
    val valid = value != null && value.isFinite() && value > 0 && settings.unitSystem.storedWeight(value).isFinite()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_default_weight_increment)) },
        text = {
        OutlinedTextField(input, { input = it }, label = { Text(settings.unitSystem.weightUnit) },
            singleLine = true, isError = !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            supportingText = { if (!valid) Text(stringResource(R.string.settings_enter_a_number_greater_than_zero)) })
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { value?.let { onSave(settings.unitSystem.storedWeight(it)) } }) {
                Text(
                    stringResource(R.string.action_ok)
                )
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } })
}
