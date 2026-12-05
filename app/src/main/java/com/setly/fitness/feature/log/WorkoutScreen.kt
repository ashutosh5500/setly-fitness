package com.setly.fitness.feature.log

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.setly.fitness.R
import com.setly.fitness.data.FitNotesImport
import com.setly.fitness.data.writeMeasurementCsv
import com.setly.fitness.data.writeWorkoutCsv
import com.setly.fitness.domain.Exercise
import com.setly.fitness.domain.ExercisePersonalRecord
import com.setly.fitness.domain.ExerciseType
import com.setly.fitness.domain.GraphMetric
import com.setly.fitness.domain.LogField
import com.setly.fitness.domain.WorkoutSet
import com.setly.fitness.domain.exerciseGraph
import com.setly.fitness.domain.exercisePersonalRecords
import com.setly.fitness.domain.settings.AppSettings
import com.setly.fitness.domain.settings.displayDistance
import com.setly.fitness.domain.settings.displayWeight
import com.setly.fitness.domain.settings.editableNumber
import com.setly.fitness.domain.settings.storedDistance
import com.setly.fitness.domain.settings.storedWeight
import com.setly.fitness.domain.validateSet
import com.setly.fitness.feature.settings.SettingsScreen
import com.setly.fitness.ui.theme.ReferenceAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import androidx.compose.ui.platform.testTag as androidxTestTag

private const val BACKUP_MIME_TYPE = "application/json"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(model: WorkoutViewModel, settings: AppSettings = AppSettings(), settingsBusy: Boolean = false,
    onSettingsChange: (AppSettings) -> Unit = {},
    timerOpenRequested: Boolean = false,
    onTimerOpened: () -> Unit = {},
    onTimerNotificationsRequested: () -> Unit = {},
    onRestNotificationsRequested: () -> Unit = {},
    onExit: (() -> Unit)? = null,
    backupModel: BackupViewModel? = null
) {
    val exercises by model.exercises.collectAsStateWithLifecycle()
    val observedHistory by model.history.collectAsStateWithLifecycle()
    val dateText by model.date.collectAsStateWithLifecycle()
    val selectedId by model.selectedId.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val date = LocalDate.parse(dateText)
    val dayFlow = remember(model, date) {
        kotlinx.coroutines.flow.combine(model.setsForDay(date), model.workoutComment(date),
            model.workoutTiming(date), model.workoutGroups(date), ::WorkoutDayContent)
    }
    val dayContent by key(date) { dayFlow.collectAsStateWithLifecycle(initialValue = null) }
    val comment = dayContent?.comment
    val workoutTiming = dayContent?.timing
    val workoutGroups = dayContent?.groups.orEmpty()
    val loadedSets = dayContent?.sets
    val sets = loadedSets.orEmpty()
    var editingComment by rememberSaveable(dateText) { mutableStateOf(false) }
    var timingDialogDay by rememberSaveable { mutableStateOf<String?>(null) }
    var groupEditor by rememberSaveable(dateText) { mutableStateOf<String?>(null) }
    val history = observedHistory.filter { it.exerciseId == selectedId }
    val selected = exercises.find { it.id == selectedId }
    fun onSetLogged(exerciseId: String): String? {
        val group = workoutGroups.firstOrNull { exerciseId in it.exerciseIds }
        val logged = sets.map { it.exerciseId }.toSet()
        val available = exercises.filterNot { it.archived }.map { it.id }.toSet()
        val next = group?.nextExerciseId(exerciseId, logged, available)
        val movesForward = group != null && next != null &&
            (next !in logged || group.exerciseIds.indexOf(next) > group.exerciseIds.indexOf(exerciseId))
        if (!movesForward || group?.startRestTimer == true) model.restTimer.startIfAutomatic(exerciseId)
        return next
    }
    var route by rememberSaveable { mutableStateOf("home") }
    var routineId by rememberSaveable { mutableStateOf<String?>(null) }
    var routineDayId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlates by rememberSaveable { mutableStateOf(false) }
    var showSetCalculator by rememberSaveable { mutableStateOf(false) }
    var loggerSaveAttempt by rememberSaveable { mutableStateOf(false) }
    var showRecords by rememberSaveable { mutableStateOf(false) }
    var timerDialog by rememberSaveable { mutableStateOf(false) }
    var returnRoute by rememberSaveable { mutableStateOf("home") }
    var settingsReturnRoute by rememberSaveable { mutableStateOf("home") }
    LaunchedEffect(timerOpenRequested) {
        if (timerOpenRequested) {
            model.runningWorkoutTiming().first()?.let { timing ->
                model.setDate(timing.date)
                route = "home"
                timingDialogDay = timing.date.toString()
            }
            onTimerOpened()
        }
    }
    var category by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var archiveExerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    var editExerciseId by rememberSaveable { mutableStateOf<String?>(null) }
    var create by rememberSaveable { mutableStateOf(false) }
    var directionalDayChange by remember { mutableStateOf(false) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var transfer by rememberSaveable { mutableStateOf<WorkoutTransfer?>(null) }
    var transferDayText by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var exerciseAction by rememberSaveable(dateText) { mutableStateOf<String?>(null) }
    var actionExerciseId by rememberSaveable(dateText) { mutableStateOf<String?>(null) }
    val back = {
        when {
            route == "settings" -> route = settingsReturnRoute
            route == "track" -> route = returnRoute
            route == "repMax" -> route = "analysis"
            route == "routines" && routineDayId != null -> routineDayId = null
            route == "routines" && routineId != null -> routineId = null
            route == "list" && showArchived -> { showArchived = false; search = "" }
            route == "list" && category.isNotEmpty() -> category = ""
            else -> route = "home"
        }
    }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        isBackEnabled = route != "home" || (settings.confirmExit && settings.onboardingComplete && onExit != null),
        onBackCompleted = {
            if (route == "home") confirmExit = true else back()
        }
    )
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.workout_exit_setly)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    onExit?.invoke()
                }) { Text(stringResource(R.string.workout_exit)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmExit = false
                }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
    val context = LocalContext.current
    val resolver = context.applicationContext.contentResolver
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) model.exportWorkoutHistory(write = { rows ->
            withContext(Dispatchers.IO) {
                val stream = resolver.openOutputStream(uri, "wt") ?: error("File could not be opened")
                stream.bufferedWriter(Charsets.UTF_8).use { writer -> writeWorkoutCsv(writer, rows) }
            }
        }, done = { count -> notice = "Exported $count workout sets." })
    }
    val measurementExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) model.exportMeasurements(write = { rows ->
            withContext(Dispatchers.IO) {
                val stream = resolver.openOutputStream(uri, "wt") ?: error("File could not be opened")
                stream.bufferedWriter(Charsets.UTF_8).use { writer -> writeMeasurementCsv(writer, rows) }
            }
        }, done = { count -> notice = "Exported $count measurement entries." })
    }
    val backupPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) { uri ->
        if (uri != null) backupModel?.saveBackup(
            open = { resolver.openOutputStream(uri, "wt") ?: error("File could not be opened") },
            done = { notice = "Setly backup saved." }
        )
    }
    var driveCopyId by rememberSaveable { mutableStateOf<String?>(null) }
    val driveCopyPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) { uri ->
        val id = driveCopyId
        driveCopyId = null
        if (uri != null && id != null) backupModel?.saveDriveBackupCopy(
            id,
            open = { resolver.openOutputStream(uri, "wt") ?: error("File could not be opened") },
            done = { notice = "Drive backup downloaded." }
        )
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupModel?.inspectBackup {
            resolver.openInputStream(uri) ?: error("File could not be opened")
        }
    }
    val fitNotesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backupModel?.inspectFitNotesFile(context.cacheDir) {
            resolver.openInputStream(uri) ?: error("File could not be opened")
        }
    }
    val fitNotesPreview = backupModel?.fitNotesPreview?.collectAsStateWithLifecycle()?.value
    val preparedBackup = backupModel?.preparedBackup?.collectAsStateWithLifecycle()?.value
    val drive = backupModel?.let { rememberDriveBackupActions(it) { message -> notice = message } }
    val view = LocalView.current
    DisposableEffect(view, settings.keepScreenOn, route) {
        val previous = view.keepScreenOn
        view.keepScreenOn = settings.keepScreenOn && route == "track"
        onDispose { view.keepScreenOn = previous }
    }
    if (route == "settings") {
        SettingsScreen(
            settings, settingsBusy || busy, { updated ->
                onSettingsChange(updated)
                if (!settings.workoutTimerAutoStart && updated.workoutTimerAutoStart) onTimerNotificationsRequested()
            }, back,
            onExport = { exportPicker.launch("setly-workouts-${LocalDate.now()}.csv") },
            onExportMeasurements = { measurementExportPicker.launch("setly-measurements-${LocalDate.now()}.csv") },
            exporting = busy || drive?.pending == true,
            onBackup = if (backupModel != null) ({
                backupPicker.launch("setly-backup-${LocalDate.now()}.json")
            }) else null,
            onRestore = if (backupModel != null) ({ restorePicker.launch(arrayOf("*/*")) }) else null,
            onImportFitNotes = backupModel?.let { { fitNotesPicker.launch(arrayOf("*/*")) } },
            onDriveBackup = drive?.upload,
            onDriveRestore = drive?.restore,
            driveDailyEnabled = drive?.dailyEnabled ?: false,
            driveDailyStatus = drive?.dailyStatus.orEmpty(),
            onToggleDriveDaily = drive?.toggleDaily,
            onDeleteWorkoutHistory = { model.deleteWorkoutHistory { notice = "Workout history deleted." } },
            driveSyncEnabled = drive?.syncEnabled ?: false,
            driveSyncStatus = drive?.syncStatus.orEmpty(),
            onDriveSync = drive?.sync,
            onDisableDriveSync = drive?.disableSync
        )
        val driveVersions = backupModel?.driveVersions?.collectAsStateWithLifecycle()?.value
        if (backupModel != null && driveVersions != null) {
            val versions = driveVersions
            var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
            AlertDialog(
                onDismissRequest = { if (!busy) backupModel.cancelDriveBackupSelection() },
                title = { Text(stringResource(R.string.workout_choose_a_drive_backup)) },
                text = {
                    val format = java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                        .withZone(java.time.ZoneId.systemDefault())
                    LazyColumn(Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)) {
                        items(versions, key = { it.id }) { version ->
                            val label = version.modifiedTime?.let(format::format) ?: "Saved snapshot"
                            var options by remember { mutableStateOf(false) }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { backupModel.inspectDriveBackup(version) }, enabled = !busy,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text(label)
                                        version.bytes?.let {
                                            Text(android.text.format.Formatter.formatFileSize(context, it),
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                Box {
                                    TextButton(onClick = { options = true }, enabled = !busy,
                                        modifier = Modifier.semantics { contentDescription = "Options for $label" }) {
                                        Text(stringResource(R.string.workout_more))
                                    }
                                    DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.workout_download)) },
                                            onClick = {
                                            options = false
                                            driveCopyId = version.id
                                            driveCopyPicker.launch("setly-drive-backup-${LocalDate.now()}.json")
                                        })
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.workout_delete_snapshot)) },
                                            onClick = {
                                            options = false
                                            pendingDeleteId = version.id
                                        })
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = backupModel::cancelDriveBackupSelection,
                        enabled = !busy
                    ) { Text(stringResource(R.string.workout_close)) }
                }
            )
            pendingDeleteId?.let { id ->
                AlertDialog(
                    onDismissRequest = { pendingDeleteId = null },
                    title = { Text(stringResource(R.string.workout_delete_this_drive_backup)) },
                    text = {
                        Text(stringResource(R.string.workout_this_permanently_deletes_the_selected_snapshot_from_google))
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            pendingDeleteId = null
                            backupModel.deleteDriveBackupVersion(id) { notice = "Drive backup deleted." }
                        }, enabled = !busy) { Text(stringResource(R.string.workout_delete_backup)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingDeleteId = null }) {
                            Text(
                                stringResource(R.string.action_cancel)
                            )
                        }
                    }
                )
            }
        }
        if (backupModel != null && fitNotesPreview != null) {
            val preview = fitNotesPreview
            val importedPreferences = (preview as? FitNotesImport.Backup)?.preferences
            var applyPreferences by rememberSaveable { mutableStateOf(false) }
            val summary = remember(preview) { fitNotesImportSummary(preview) }
            AlertDialog(
                onDismissRequest = backupModel::cancelFitNotesImport,
                title = { Text(stringResource(R.string.workout_import_workout_data)) },
                text = {
                    val merge = if (preview is FitNotesImport.Backup) {
                        "Setly will skip matching entries and keep existing workout comments and measurement goals."
                    } else {
                        "Setly will skip matching entries from earlier FitNotes imports."
                    }
                    Column {
                        if (summary.isNotEmpty()) {
                            Text("Found $summary. $merge")
                            if (importedPreferences != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(applyPreferences, { applyPreferences = it }, enabled = !settingsBusy)
                                    Text(stringResource(R.string.workout_also_apply_fitnotes_preferences))
                                }
                            }
                        }
                        if (importedPreferences != null && (applyPreferences || summary.isEmpty())) {
                            Text(stringResource(R.string.workout_units_theme_calendar_week_start_set_completion_display))
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = !busy && !settingsBusy, onClick = {
                        if (summary.isEmpty() && importedPreferences != null) {
                            onSettingsChange(importedPreferences.applyTo(settings))
                            backupModel.cancelFitNotesImport()
                        } else {
                            backupModel.importFitNotesFile { result ->
                                if (applyPreferences && importedPreferences != null) {
                                    onSettingsChange(importedPreferences.applyTo(settings))
                                }
                                notice = "Imported ${result.imported} entries. Skipped ${result.skipped} matching or conflicting entries."
                            }
                        }
                    }) { Text(if (summary.isEmpty()) "Apply preferences" else "Import entries") }
                },
                dismissButton = {
                    TextButton(enabled = !busy, onClick = backupModel::cancelFitNotesImport) {
                        Text(
                            stringResource(R.string.action_cancel)
                        )
                    }
                }
            )
        }
        if (backupModel != null && preparedBackup != null) {
            val snapshot = preparedBackup
            var applyPreferences by remember(snapshot) { mutableStateOf(false) }
            val cancel = backupModel::cancelRestore
            androidx.compose.ui.window.Dialog(onDismissRequest = cancel,
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
                com.setly.fitness.feature.settings.StorageScreen(
                    title = stringResource(R.string.storage_restore_preview),
                    actionLabel = stringResource(R.string.storage_confirm_restore),
                    actionEnabled = !busy,
                    onBack = cancel,
                    onAction = {
                        backupModel.restoreBackup(applyPreferences) { preferencesApplied ->
                            model.select("")
                            settingsReturnRoute = "home"
                            notice = if (preferencesApplied) "Setly backup restored."
                                else "Workout data restored. App settings could not be applied."
                        }
                    }
                ) {
                    com.setly.fitness.feature.settings.StorageSummary(
                        stringResource(R.string.storage_selected_snapshot),
                        androidx.compose.ui.res.pluralStringResource(R.plurals.today_sets, snapshot.workouts, snapshot.workouts),
                        "${snapshot.comments} workout comments · ${snapshot.timings} workout times · " +
                            "${snapshot.groups} groups · ${snapshot.routines} routines · " +
                            "${snapshot.measurements} measurement entries · ${snapshot.goals} goals"
                    )
                    Text(stringResource(R.string.storage_restore_warning), color = MaterialTheme.colorScheme.error)
                    if (snapshot.appSettings != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(applyPreferences, { applyPreferences = it }, enabled = !busy)
                        Text(stringResource(R.string.workout_restore_app_settings))
                    }
                    OutlinedButton(cancel, Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_cancel)) }
                }
            }
        }
        (error ?: notice)?.let { message ->
            val close = { model.clearError(); notice = null }
            AlertDialog(
                onDismissRequest = close,
                title = { Text(stringResource(R.string.workout_setly_data)) },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.action_ok)) } }
            )
        }
        return
    }
    val dismissGuide: (String) -> Unit = { guide ->
        onSettingsChange(settings.copy(dismissedGuides = settings.dismissedGuides + guide))
    }
    val openLibrary = { showArchived = false; category = ""; search = ""; route = "list" }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()) {
            val toolbar: @Composable () -> Unit = { WorkoutToolbar(
                title = when (route) {
                    "list" -> if (showArchived) "Hidden exercises" else "Setly"; "track" -> "Setly"; "routines" -> "Setly"; "body" -> "Setly"; "analysis" -> "Setly"; "repMax" -> "Rep-max grid"; "goals" -> "Setly"; else -> "Setly"
                },
                canGoBack = route != "home", onBack = back,
                onCalendar = if (route == "home" || route == "track") ({ calendar = true }) else null,
                onAdd = when (route) {
                    "routines", "body", "analysis", "goals", "repMax" -> null
                    "list" -> ({ create = true })
                    else -> openLibrary
                },
                onGoals = if (route == "home") ({ route = "goals" }) else null,
                onAnalysis = if (route == "home") ({ route = "analysis" }) else null,
                onBodyTracker = if (route == "home") ({ route = "body" }) else null,
                onRoutines = if (route == "home") ({ route = "routines" }) else null,
                onPlates = if (route == "home" || (route == "track" && selected?.type?.fields?.contains(LogField.WEIGHT) == true)) ({
                    showPlates = true
                }) else null,
                onRecords = if (route == "track" && selected?.type == ExerciseType.WEIGHT_REPS) ({
                    showRecords = true
                }) else null,
                onSetCalculator = if (route == "track" && selected?.type == ExerciseType.WEIGHT_REPS) ({
                    showSetCalculator = true
                }) else null,
                onWorkoutTime = if (route == "home") ({ timingDialogDay = dateText }) else null,
                onTimer = if (route == "home" || route == "track") ({ timerDialog = true }) else null,
                onSettings = { settingsReturnRoute = route; route = "settings" },
                onCopyThis = if (route == "home" && sets.isNotEmpty() && !busy) ({
                    transfer = WorkoutTransfer.COPY_FROM_CURRENT
                }) else null,
                onComment = if (route == "home" && comment != null && !busy) ({
                    editingComment = true
                }) else null,
                onMoveThis = if (route == "home" && sets.isNotEmpty() && !busy) ({
                    transfer = WorkoutTransfer.MOVE_FROM_CURRENT
                }) else null,
                onShare = if (route == "home" && sets.isNotEmpty()) ({
                    val body = workoutShareText(date, sets, exercises, settings.unitSystem)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, body)
                    }
                    try {
                        context.startActivity(Intent.createChooser(intent, "Share workout"))
                    } catch (_: ActivityNotFoundException) {
                        notice = "No app is available to share this workout."
                    }
                }) else null,
                onToday = if (route == "home") ({ directionalDayChange = false; model.setDate(LocalDate.now()) }) else null
            ) }
            if (route != "home") toolbar()
            if (route != "track") RestTimerBar(model.restTimer)
            if (route == "list") {
                val heading = "Find an exercise"
                val message = "Browse by category or search by name. Open the menu beside an exercise to edit or hide it."
                FirstVisitGuide(
                    visible = settings.onboardingComplete && route !in settings.dismissedGuides,
                    heading = heading,
                    message = message,
                    busy = settingsBusy,
                    onDismiss = { dismissGuide(route) }
                )
            }
            Column(Modifier.fillMaxSize().contentEntrance(listOf(route, category, routineId, routineDayId), 180) { old, new ->
                fun depth(path: List<String?>) = when (path.first()) {
                    "track", "repMax" -> 4
                    "list" -> if (path[1].isNullOrEmpty()) 2 else 3
                    "routines" -> 2 + path.drop(2).count { it != null }
                    else -> 1
                }
                depth(new).compareTo(depth(old))
            }) {
            when (route) {
                "goals" -> ExerciseGoalsScreen(model, exercises, settings.unitSystem, busy) { day ->
                    model.setDate(day)
                    route = "home"
                }
                "analysis" -> WorkoutAnalysis(model, exercises, settings.unitSystem,
                    onOpenWorkout = { route = "home" }, onOpenRepMax = { route = "repMax" })
                "repMax" -> RepMaxGridScreen(model, exercises, settings.unitSystem)
                "body" -> BodyTracker(model, date, settings, busy || settingsBusy) {
                    onSettingsChange(settings.copy(hiddenMeasurementIds = it))
                }
                "routines" -> RoutineScreen(
                    model = model,
                    date = date,
                    exercises = exercises,
                    units = settings.unitSystem,
                    busy = busy,
                    weekStart = settings.firstDayOfWeek,
                    routineId = routineId,
                    dayId = routineDayId,
                    onRoutine = { routineId = it; routineDayId = null },
                    onDay = { routineDayId = it },
                    onOpenExercise = { exerciseId ->
                        model.select(exerciseId)
                        returnRoute = "routines"
                        route = "track"
                    }
                )
                "home" -> {
                    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                    var drag by remember { mutableFloatStateOf(0f) }
                    var replayGuide by rememberSaveable { mutableStateOf(false) }
                    val totalsFlow = remember(model, date) { model.trainingTotals(date, date, null, null) }
                    val totals by key(date) { totalsFlow.collectAsStateWithLifecycle(initialValue = emptyList()) }
                    Column(Modifier
                        .fillMaxSize()
                        .pointerInput(dateText, settings.skipEmptyWorkoutDays, rtl) {
                            detectHorizontalDragGestures(
                                onDragStart = { drag = 0f },
                                onDragEnd = {
                                    if (kotlin.math.abs(drag) > 80.dp.toPx()) {
                                        directionalDayChange = true
                                        model.moveDate(
                                            if ((drag < 0) != rtl) 1 else -1,
                                            settings.skipEmptyWorkoutDays
                                        )
                                    }
                                },
                                onHorizontalDrag = { change, amount -> change.consume(); drag += amount }
                            )
                        }) {
                        var lastReadyDate by remember { mutableStateOf(date) }
                        if (loadedSets != null) androidx.compose.runtime.SideEffect { lastReadyDate = date }
                        val visibleDate = if (loadedSets == null) lastReadyDate else date
                        TodayHeader(visibleDate, directionalDayChange, { replayGuide = true },
                            { directionalDayChange = true; model.moveDate(-1, settings.skipEmptyWorkoutDays) },
                            { directionalDayChange = true; model.moveDate(1, settings.skipEmptyWorkoutDays) }, { calendar = true })
                        Column(Modifier.weight(1f).fillMaxWidth().holdDayWhileLoading(loadedSets != null)
                            .contentEntrance(visibleDate, 200) { old, new -> if (directionalDayChange) new.compareTo(old) else 0 }) {
                        if (loadedSets != null) workoutTiming?.let { WorkoutElapsed(it) { timingDialogDay = dateText } }
                        val showGuide = replayGuide || (settings.onboardingComplete && "home" !in settings.dismissedGuides)
                        val setsByExercise = remember(sets) { sets.groupBy { it.exerciseId } }
                        val header: @Composable () -> Unit = {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                TodaySummary(sets.size, setsByExercise.size, totals.firstOrNull(), settings.unitSystem)
                                FirstVisitGuide(
                                    visible = showGuide,
                                    heading = stringResource(R.string.today_first_workout),
                                    message = stringResource(R.string.today_first_workout_help),
                                    busy = settingsBusy,
                                    onDismiss = {
                                        replayGuide = false
                                        if ("home" !in settings.dismissedGuides) dismissGuide("home")
                                    }
                                )
                                comment?.takeIf { it.isNotBlank() }?.let { text ->
                                    WorkoutCommentPreview(text, onClick = { editingComment = true })
                                }
                            }
                        }
                        if (loadedSets == null) {
                            Spacer(Modifier.weight(1f))
                        } else if (sets.isEmpty()) {
                            LazyColumn(Modifier.weight(1f)) {
                                item { header() }
                                item {
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TodayShortcut(R.string.today_exercise_catalogue, R.string.today_browse_catalogue, openLibrary)
                                        TodayShortcut(R.string.workout_routines, R.string.today_use_routine) { route = "routines" }
                                        TodayShortcut(R.string.workout_calendar_description, R.string.today_choose_date) { calendar = true }
                                    }
                                }
                            }
                        } else {
                            val headers = workoutGroups.mapNotNull { group ->
                                group.exerciseIds.firstOrNull { it in setsByExercise }?.let { it to group }
                            }.toMap()
                            val groupedIds = workoutGroups.flatMap { it.exerciseIds }
                            val orderedIds = (groupedIds + setsByExercise.keys).distinct().filter { it in setsByExercise }
                            LazyColumn(Modifier.weight(1f)) {
                                item { header() }
                                if (setsByExercise.keys.count { it !in groupedIds } >= 2) {
                                    item {
                                        TextButton(onClick = { groupEditor = "" }, enabled = !busy) {
                                            Text(stringResource(R.string.workout_group_exercises))
                                        }
                                    }
                                }
                                orderedIds.forEach { id ->
                                    val group = setsByExercise.getValue(id)
                                    headers[id]?.let { heading ->
                                        item(key = "workout-group-${heading.id}") {
                                            TextButton(onClick = { groupEditor = heading.id }, enabled = !busy) {
                                                GroupColourMarker(heading.colourArgb)
                                                Text(heading.name)
                                            }
                                        }
                                    }
                                    val exercise = exercises.find { it.id == id }
                                    item(key = "header-$id") {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier
                                                .weight(1f)
                                                .clickable {
                                                    model.select(id)
                                                    returnRoute = "home"
                                                    route = "track"
                                                }
                                                .padding(vertical = 10.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (settings.showHomeCategoryColors && exercise != null) {
                                                        Box(Modifier
                                                            .size(8.dp)
                                                            .background(
                                                                workoutCategoryColor(exercise.category),
                                                                RoundedCornerShape(4.dp)
                                                            ))
                                                        Spacer(Modifier.width(8.dp))
                                                    }
                                                    Text(exercise?.name ?: "Exercise", fontSize = 18.sp)
                                                }
                                                val details = buildList {
                                                    if (settings.showHomeCategories && exercise != null) add(exercise.category)
                                                    if (settings.showHomeSetCounts) {
                                                        add("${group.size} ${if (group.size == 1) "set" else "sets"}")
                                                    }
                                                }
                                                if (details.isNotEmpty()) {
                                                    Text(details.joinToString(" · "), fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                            if (exercise != null) {
                                                ExerciseActions(
                                                    exercise = exercise,
                                                    enabled = !busy,
                                                    onReplace = { actionExerciseId = id; exerciseAction = "replace" },
                                                    onRemove = { actionExerciseId = id; exerciseAction = "remove" }
                                                )
                                            }
                                        }
                                    }
                                    items(group, key = { it.id }) { set ->
                                        SetRow(exercise, set, busy, settings,
                                            onComplete = {
                                                exercise?.let {
                                                    model.save(it, set.copy(completed = !set.completed), settings) {
                                                        if (!set.completed) onSetLogged(it.id)
                                                    }
                                                }
                                            },
                                            onSelect = { model.select(id); returnRoute = "home"; route = "track" })
                                    }
                                }
                                item(key = "today-shortcuts") {
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TodayShortcut(R.string.workout_analysis, R.string.today_volume_records) { route = "analysis" }
                                        TodayShortcut(R.string.workout_calendar_description, R.string.today_choose_date) { calendar = true }
                                    }
                                }
                            }
                        }
                        if (loadedSets != null) TodayActions(busy, openLibrary) { transfer = WorkoutTransfer.COPY_TO_CURRENT }
                        }
                        toolbar()
                    }
                }
                "list" -> Column(Modifier.fillMaxSize()) {
                    TextButton(onClick = { showArchived = !showArchived; category = ""; search = "" }) {
                        Text(if (showArchived) "Show exercise library" else "Show hidden exercises")
                    }
                    ExerciseLibrary(
                    exercises = exercises.filter { it.archived == showArchived },
                    browseCategories = !showArchived,
                    category = category,
                    search = search,
                    onSearchChange = { search = it },
                    onCategorySelected = { category = it },
                    onEditExercise = { editExerciseId = it.id },
                    onArchiveExercise = { archiveExerciseId = it.id },
                    onExerciseSelected = { exercise ->
                        model.select(exercise.id)
                        returnRoute = "list"
                        route = "track"
                    }
                    )
                }
                "track" -> if (selected != null) {
                    if (returnRoute == "routines") {
                        val routines by model.routines.collectAsStateWithLifecycle()
                        val entries = routines.find { it.id == routineId }?.days?.find { it.id == routineDayId }?.exercises.orEmpty()
                        val index = entries.indexOfFirst { it.exerciseId == selected.id }
                        val next = if (index >= 0) entries.getOrNull(index + 1) else null
                        if (next != null) {
                            val nextExercise = exercises.find { it.id == next.exerciseId && !it.archived }
                            if (nextExercise != null) {
                                TextButton(onClick = { model.select(nextExercise.id) }, enabled = !busy) {
                                    Text("Next exercise: ${nextExercise.name}")
                                }
                            }
                        }
                    }
                    fun advanceAfterSet() {
                        val next = onSetLogged(selected.id)
                        if (next != null && route == "track" && selectedId == selected.id) {
                            showPlates = false
                            model.select(next)
                        }
                    }
                    key(selected.id) {
                    ExerciseTracking(selected, date, sets.filter { it.exerciseId == selected.id }, history, busy, settings,
                        sessionTime = { workoutTiming?.let { WorkoutElapsed(it) { timingDialogDay = dateText } } },
                        restBar = { RestTimerBar(model.restTimer, showReady = true) },
                        onWorkoutLog = { route = "home" },
                        saveError = error.takeIf { loggerSaveAttempt },
                        showPlates = showPlates,
                        onClosePlates = { showPlates = false },
                        showSetCalculator = showSetCalculator,
                        onCloseSetCalculator = { showSetCalculator = false },
                        showRecords = showRecords,
                        onCloseRecords = { showRecords = false },
                        onEstimatedRepLimit = { onSettingsChange(settings.copy(estimatedRepLimit = it)) },
                        onSave = { set, newlyLogged, done ->
                            model.clearError()
                            loggerSaveAttempt = true
                            model.save(
                                selected, set, settings,
                                onNewRecord = if (newlyLogged) { reps ->
                                    android.widget.Toast.makeText(context, "New $reps-rep max!", android.widget.Toast.LENGTH_SHORT).show()
                                } else null
                            ) {
                                loggerSaveAttempt = false
                                done()
                                if (newlyLogged) advanceAfterSet()
                            }
                        },
                        onComplete = { set ->
                            model.save(selected, set.copy(completed = !set.completed), settings) {
                                if (!set.completed) advanceAfterSet()
                            }
                        },
                        onDelete = { deletingId = it.id },
                        onOpenHistoryDay = { day ->
                            model.setDate(day)
                            route = "home"
                        },
                        onCopyHistorySet = { set, done ->
                            model.save(selected, set.copy(id = java.util.UUID.randomUUID().toString(), date = date,
                                completed = false, routinePlanned = false, note = "", createdAt = System.currentTimeMillis()),
                                settings, done = done)
                        })
                    }
                }
            }
        }
    }
    }
    exercises.find { it.id == actionExerciseId }?.let { exercise ->
        when (exerciseAction) {
            "replace" -> ReplaceExerciseDialog(
                exercise = exercise,
                candidates = exercises.filter { !it.archived && it.id != exercise.id && it.type == exercise.type },
                busy = busy,
                onDismiss = { exerciseAction = null },
                onReplace = { replacement ->
                    model.replaceExercise(date, exercise.id, replacement.id) { exerciseAction = null }
                }
            )
            "remove" -> AlertDialog(
                onDismissRequest = { if (!busy) exerciseAction = null },
                title = { Text("Remove ${exercise.name}?") },
                text = { Text("Remove all sets for this exercise from the workout on $date? Other days and the exercise library are unaffected.") },
                confirmButton = {
                    TextButton(enabled = !busy, onClick = {
                        model.removeExercise(date, exercise.id) { exerciseAction = null }
                    }) { Text(stringResource(R.string.workout_remove)) }
                },
                dismissButton = {
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            exerciseAction = null
                        }) { Text(stringResource(R.string.action_cancel)) }
                }
            )
        }
    }
    exercises.find { it.id == archiveExerciseId }?.let { exercise ->
        val action = if (exercise.archived) "Restore" else "Hide"
        AlertDialog(
            onDismissRequest = { if (!busy) archiveExerciseId = null },
            title = { Text("$action ${exercise.name}?") },
            text = {
                Text(if (exercise.archived) "Return this exercise to the library."
                    else "Hide this exercise from the library. Its logged sets and history will remain available.")
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    model.setExerciseArchived(exercise.id, !exercise.archived) { archiveExerciseId = null }
                }) { Text(action) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { archiveExerciseId = null }) {
                    Text(
                        stringResource(R.string.action_cancel)
                    )
                }
            }
        )
    }
    exercises.find { it.id == editExerciseId }?.let { exercise ->
        ExerciseDialog(
            existing = exercise,
            exercises = exercises,
            busy = busy,
            onDismiss = { if (!busy) editExerciseId = null },
            onSave = { updated ->
                model.updateExerciseDetails(updated) {
                    if (category == exercise.category) category = updated.category
                    editExerciseId = null
                }
            }
        )
    }
    if (create) ExerciseDialog(exercises = exercises, initialCategory = category, busy = busy, onDismiss = { create = false }, onSave = {
        model.addExercise(it) { create = false; returnRoute = "list"; route = "track" }
    })
    groupEditor?.let { id ->
        val current = workoutGroups.find { it.id == id }
        val unavailable = workoutGroups.filter { it.id != id }.flatMap { it.exerciseIds }.toSet()
        val logged = sets.map { it.exerciseId }.toSet()
        if (id.isEmpty() || current != null) WorkoutGroupDialog(
            day = date, current = current,
            available = exercises.filter { exercise ->
                (exercise.id in logged || exercise.id in current?.exerciseIds.orEmpty()) && exercise.id !in unavailable
            },
            busy = busy, onDismiss = { groupEditor = null },
            onSave = { model.saveWorkoutGroup(it) { groupEditor = null } },
            onDelete = { model.deleteWorkoutGroup(id) { groupEditor = null } }
        )
    }
    if (timingDialogDay == dateText) WorkoutTimingDialog(
        day = date,
        timing = workoutTiming,
        busy = busy,
        onDismiss = { timingDialogDay = null },
        onStart = {
            model.startWorkoutTimer(date) {
                timingDialogDay = null
                onTimerNotificationsRequested()
            }
        },
        onStop = { model.stopWorkoutTimer(date) },
        onSave = { model.saveWorkoutTiming(it) { timingDialogDay = null } },
        onDelete = { model.deleteWorkoutTiming(date) { timingDialogDay = null } }
    )
    if (showPlates && route == "home") PlateCalculatorDialog(settings.unitSystem, "", "") { showPlates = false }
    if (timerDialog) RestTimerDialog(
        model.restTimer,
        exercise = selected.takeIf { route == "track" },
        onNotificationsRequested = onRestNotificationsRequested,
        onDismiss = { timerDialog = false }
    )
    if (editingComment) {
        comment?.let { current ->
            WorkoutCommentDialog(
                date = date,
                comment = current,
                busy = busy,
                onDismiss = { editingComment = false },
                onSave = { updated ->
                    model.saveWorkoutComment(date, updated) { editingComment = false }
                }
            )
        }
    }
    if (calendar) {
        WorkoutCalendar(date, exercises, model::workoutCategories,
            setsForDay = model::setsForDay, units = settings.unitSystem,
            weekStart = settings.firstDayOfWeek,
            showGuide = settings.onboardingComplete && "calendar" !in settings.dismissedGuides,
            guideBusy = settingsBusy,
            onDismissGuide = { dismissGuide("calendar") },
            onDismiss = { calendar = false }, onSelect = {
            directionalDayChange = false
            model.setDate(it)
            calendar = false
        })
    }
    transfer?.let { operation ->
        val day = transferDayText?.let(LocalDate::parse)
        val copyingToCurrent = operation == WorkoutTransfer.COPY_TO_CURRENT
        val moving = operation == WorkoutTransfer.MOVE_FROM_CURRENT
        if (day == null) {
            WorkoutCalendar(
                date = date,
                exercises = exercises,
                datesFor = model::workoutCategories,
                weekStart = settings.firstDayOfWeek,
                choosingCopySource = copyingToCurrent,
                choosingDestination = !copyingToCurrent,
                onDismiss = { transfer = null },
                onSelect = { transferDayText = it.toString() }
            )
        } else {
            val source = if (copyingToCurrent) day else date
            val destination = if (copyingToCurrent) date else day
            val sourceFlow = remember(source) { model.setsForDay(source) }
            val sourceSets by key(source) { sourceFlow.collectAsStateWithLifecycle(initialValue = null) }
            val sourceTimingFlow = remember(model, source) { model.workoutTiming(source) }
            val sourceTiming by key(source) { sourceTimingFlow.collectAsStateWithLifecycle(initialValue = null) }
            val destinationTimingFlow = remember(model, destination) { model.workoutTiming(destination) }
            val destinationTiming by key(destination) { destinationTimingFlow.collectAsStateWithLifecycle(initialValue = null) }
            val sourceCommentFlow = remember(model, source) { model.workoutComment(source) }
            val sourceComment by key(source) { sourceCommentFlow.collectAsStateWithLifecycle(initialValue = null) }
            val sourceGroupsFlow = remember(model, source) { model.workoutGroups(source) }
            val sourceGroups by key(source) { sourceGroupsFlow.collectAsStateWithLifecycle(initialValue = emptyList()) }
            CopyWorkoutSelection(
                source = source,
                destination = destination,
                sets = sourceSets,
                exercises = exercises,
                units = settings.unitSystem,
                busy = busy || settingsBusy,
                moving = moving,
                onDismiss = { transferDayText = null },
                sourceTiming = sourceTiming,
                destinationTiming = destinationTiming,
                sourceComment = sourceComment,
                groupedExercises = sourceGroups.flatMap { it.exerciseIds }.toSet(),
                settings = settings,
                onCopyPreferencesChanged = onSettingsChange,
                onTransfer = { selectedIds, includeTime, details ->
                    val onTransferred: (Int) -> Unit = { count ->
                        transfer = null
                        transferDayText = null
                        if (count > 0) model.setDate(destination)
                        val verb = if (moving) "moved" else "copied"
                        notice = when (count) {
                            0 -> "No selected sets were available"
                            1 -> "1 set $verb"
                            else -> "$count sets $verb"
                        }
                    }
                    if (moving) model.moveWorkout(source, destination, selectedIds, includeTime, details.workoutComment, onTransferred)
                    else model.copyWorkout(source, destination, selectedIds, settings, includeTime, details, onTransferred)
                }
            )
        }
    }
    deletingId?.let { id ->
        AlertDialog(
            onDismissRequest = { deletingId = null },
            title = { Text(stringResource(R.string.workout_delete_set)) },
            text = { Text(stringResource(R.string.workout_are_you_sure_you_want_to_delete_the)) },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        model.delete(id); deletingId = null
                    }) { Text(stringResource(R.string.workout_delete)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    deletingId = null
                }) { Text(stringResource(R.string.action_cancel)) }
            })
    }
    (error.takeUnless { route == "track" && loggerSaveAttempt } ?: notice)?.let { message ->
        AlertDialog(onDismissRequest = { model.clearError(); notice = null },
            title = { Text(if (error != null) "Unable to save" else "Workout") }, text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { model.clearError(); notice = null }) {
                    Text(
                        stringResource(R.string.action_ok)
                    )
                }
            })
    }
}

@Composable
private fun ExerciseTracking(exercise: Exercise, date: LocalDate, sets: List<WorkoutSet>, history: List<WorkoutSet>,
    busy: Boolean, settings: AppSettings, sessionTime: @Composable () -> Unit, restBar: @Composable () -> Unit, onWorkoutLog: () -> Unit,
    saveError: String?, showPlates: Boolean, onClosePlates: () -> Unit,
    showSetCalculator: Boolean, onCloseSetCalculator: () -> Unit,
    showRecords: Boolean, onCloseRecords: () -> Unit, onEstimatedRepLimit: (Int?) -> Unit,
    onSave: (WorkoutSet, Boolean, () -> Unit) -> Unit, onComplete: (WorkoutSet) -> Unit,
    onDelete: (WorkoutSet) -> Unit, onOpenHistoryDay: (LocalDate) -> Unit,
    onCopyHistorySet: (WorkoutSet, () -> Unit) -> Unit) {
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val pager = rememberPagerState { 4 }
    val scope = rememberCoroutineScope()
    var editId by rememberSaveable(exercise.id, date.toString(), settings.unitSystem.name) { mutableStateOf<String?>(null) }
    var weight by rememberSaveable(exercise.id, date.toString(), settings.unitSystem.name) { mutableStateOf("") }
    var reps by rememberSaveable(exercise.id, date.toString(), settings.unitSystem.name) { mutableStateOf("") }
    var distance by rememberSaveable(exercise.id, date.toString(), settings.unitSystem.name) { mutableStateOf("") }
    var seconds by rememberSaveable(exercise.id, date.toString(), settings.unitSystem.name) { mutableStateOf("") }
    var note by rememberSaveable(exercise.id, date.toString(), settings.unitSystem.name) { mutableStateOf("") }
    var validation by rememberSaveable { mutableStateOf(false) }
    var showNote by rememberSaveable { mutableStateOf(false) }
    var allowPrefill by rememberSaveable(exercise.id, date, settings.unitSystem) { mutableStateOf(true) }
    var prefilledSetId by rememberSaveable(exercise.id, date, settings.unitSystem) { mutableStateOf<String?>(null) }
    var historyActionId by rememberSaveable(exercise.id) { mutableStateOf<String?>(null) }
    var draftId by rememberSaveable(exercise.id, date.toString()) { mutableStateOf(java.util.UUID.randomUUID().toString()) }
    var savedFeedback by remember(exercise.id, date) { mutableStateOf<String?>(null) }
    LaunchedEffect(savedFeedback) {
        if (savedFeedback != null) { kotlinx.coroutines.delay(1400); savedFeedback = null }
    }
    val original = sets.find { it.id == editId }
    if (showPlates) PlateCalculatorDialog(settings.unitSystem, weight, exercise.id, onDismiss = onClosePlates)
    if (showSetCalculator) {
        val maximum = remember(exercise, history, date) {
            exerciseGraph(exercise, history, GraphMetric.ESTIMATED_ONE_REP_MAX, end = date)
                .points.maxOfOrNull { it.value }
        }
        SetCalculator(settings, maximum, onCloseSetCalculator) { calculated ->
            allowPrefill = false
            validation = false
            weight = calculated
            onCloseSetCalculator()
            scope.launch { pager.animateScrollToPage(0) }
        }
    }
    val priorSet = remember(history, exercise, date) {
        history.lastOrNull { it.date <= date && it.completed && validateSet(exercise, it) }
    }
    val lastSession = remember(history, date) {
        val earlier = history.filter { it.completed && it.date < date }
        val lastDate = earlier.maxOfOrNull { it.date }
        earlier.filter { it.date == lastDate }
    }
    fun previousAt(index: Int) = lastSession.getOrNull(index)?.let { setDescription(exercise, it, settings.unitSystem) } ?: "—"
    val prefilledSet = history.find { it.id == prefilledSetId }
    val units = settings.unitSystem
    val records by produceState(emptyList<ExercisePersonalRecord>(), exercise, history, settings.trackPersonalRecords, settings.estimatedRepLimit) {
        value = if (settings.trackPersonalRecords) withContext(Dispatchers.Default) {
            exercisePersonalRecords(exercise, history, settings.estimatedRepLimit)
        } else emptyList()
    }
    val highlightedIds = remember(records, settings.trackPersonalRecords) {
        if (settings.trackPersonalRecords) records.map { it.set.id }.toSet() else emptySet()
    }
    if (showRecords) ExerciseRecordsDialog(
        history, exercise, units, date, settings.firstDayOfWeek,
        settings.estimatedRepLimit, onEstimatedRepLimit, onCloseRecords
    ) { day ->
        onCloseRecords()
        onOpenHistoryDay(day)
    }
    fun editSet(set: WorkoutSet) {
        allowPrefill = false
        editId = set.id
        weight = set.weightKg?.let { editableNumber(units.displayWeight(it)) }.orEmpty()
        reps = set.reps?.toString().orEmpty()
        distance = set.distanceKm?.let { editableNumber(units.displayDistance(it)) }.orEmpty()
        seconds = set.durationSeconds?.toString().orEmpty()
        note = set.note
        showNote = note.isNotBlank()
        validation = false
    }
    val historySet = history.find { it.id == historyActionId }
    if (historySet != null) AlertDialog(
        onDismissRequest = { if (!busy) historyActionId = null },
        title = { Text(stringResource(R.string.workout_history_set)) },
        text = {
            Column {
                Text(setDescription(exercise, historySet, units))
                if (historySet.note.isNotBlank()) Text(historySet.note)
                TextButton(enabled = !busy, onClick = {
                    historyActionId = null
                    onOpenHistoryDay(historySet.date)
                }) { Text(stringResource(R.string.workout_open_workout)) }
                TextButton(enabled = !busy, onClick = {
                    onCopyHistorySet(historySet) {
                        historyActionId = null
                        scope.launch { pager.animateScrollToPage(0) }
                    }
                }) { Text(stringResource(R.string.workout_copy_set_to_this_workout)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = { historyActionId = null }) {
                Text(
                    stringResource(R.string.workout_close)
                )
            }
        }
    )
    LaunchedEffect(priorSet, allowPrefill) {
        if (allowPrefill && priorSet != null) {
            weight = priorSet.weightKg?.takeIf { it > 0 }?.let { editableNumber(units.displayWeight(it)) }.orEmpty()
            reps = priorSet.reps?.takeIf { it > 0 }?.toString().orEmpty()
            distance = priorSet.distanceKm?.takeIf { it > 0 }?.let { editableNumber(units.displayDistance(it)) }.orEmpty()
            seconds = priorSet.durationSeconds?.takeIf { it > 0 }?.toString().orEmpty()
            prefilledSetId = priorSet.id
            allowPrefill = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (pager.currentPage != 0) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(exercise.category, style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                ExerciseDisplayTitle(exercise.name)
                TextButton(onClick = { scope.launch { pager.animateScrollToPage(0) } }) {
                    Text(stringResource(R.string.detail_log))
                }
            }
            ExerciseDetailTabs(pager.currentPage) { page -> scope.launch { pager.animateScrollToPage(page) } }
        }
        HorizontalPager(pager, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> Column(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier
                        .weight(1f)
                        .padding(horizontal = 20.dp)
                    ) {
                    item {
                        Column(Modifier.padding(top = 10.dp)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(stringResource(R.string.logger_active_session), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                                sessionTime()
                            }
                            ExerciseDisplayTitle(exercise.name)
                            ExerciseDetailTabs(0) { page -> scope.launch { pager.animateScrollToPage(page) } }
                            Spacer(Modifier.height(8.dp))
                            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        exercise.type.fields.forEach { field ->
                                            val value = when (field) { LogField.WEIGHT -> weight; LogField.REPS -> reps; LogField.DISTANCE -> distance; LogField.TIME -> seconds }
                                            TrackingField(field, value, settings, Modifier.weight(1f), enabled = !busy) { input ->
                                                allowPrefill = false
                                                when (field) { LogField.WEIGHT -> weight = input; LogField.REPS -> reps = input; LogField.DISTANCE -> distance = input; LogField.TIME -> seconds = input }
                                                validation = false
                                            }
                                        }
                                    }
                                    if (LogField.WEIGHT in exercise.type.fields) {
                                        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            for (delta in listOf(-5.0, -2.5, 2.5, 5.0)) {
                                                val amount = editableNumber(delta)
                                                androidx.compose.material3.FilledTonalButton(
                                                    onClick = {
                                                        allowPrefill = false
                                                        validation = false
                                                        weight = editableNumber(((weight.replace(',', '.').toDoubleOrNull() ?: 0.0) + delta).coerceAtLeast(0.0))
                                                    },
                                                    enabled = !busy,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp),
                                                    shape = MaterialTheme.shapes.medium,
                                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                                                ) { Text("${if (delta > 0) "+$amount" else amount} ${LogField.WEIGHT.columnTitle(units)}") }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            restBar()
                            priorSet?.let { Text(stringResource(R.string.logger_previous, setDescription(exercise, it, units)), style = MaterialTheme.typography.bodyMedium) }
                            if (showNote) OutlinedTextField(
                                note,
                                { note = it },
                                label = { Text(stringResource(R.string.workout_set_note)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            if (validation) Text(
                                stringResource(R.string.workout_enter_at_least_one_positive_value_other_fields),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    item {
                        TextButton(onClick = { showNote = !showNote }) { Text(if (showNote) "Hide set note" else "Set note") }
                    }
                    item {
                        Text(stringResource(R.string.logger_session_sets), style = MaterialTheme.typography.titleMedium)
                        SessionSetLine(
                            "Set",
                            "Previous",
                            exercise.type.fields.map { it.columnTitle(units) },
                            header = true
                        )
                    }
                    itemsIndexed(sets, key = { _, set -> set.id }) { index, set ->
                        Column {
                            LoggedSessionSet(index + 1, previousAt(index), exercise, set, settings, editId == set.id,
                                busy, set.id in highlightedIds, { editSet(set) }, { onComplete(set) })
                            if (editId == set.id) TextButton(onClick = {
                                onDelete(set); editId = null
                            }) { Text(stringResource(R.string.workout_delete_set)) }
                        }
                    }
                    if (editId == null) item {
                        SessionSetLine((sets.size + 1).toString(), previousAt(sets.size), exercise.type.fields.map {
                            when (it) {
                                LogField.WEIGHT -> weight
                                LogField.REPS -> reps
                                LogField.DISTANCE -> distance
                                LogField.TIME -> seconds
                            }.ifBlank { "—" }
                        }, active = true)
                    }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                    ) {
                                androidx.compose.animation.AnimatedVisibility(visible = savedFeedback != null && saveError == null && !busy) {
                                    Text(stringResource(R.string.logger_saved), style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                                saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        Row(Modifier.fillMaxWidth()) {
                            TextButton(
                                enabled = !busy, onClick = {
                                    allowPrefill = false
                                    prefilledSetId = null
                                    editId = null
                                    weight = ""
                                    reps = ""
                                    distance = ""
                                    seconds = ""
                                    note = ""
                                    showNote = false
                                    validation = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.logger_add_set), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            TextButton(
                                onClick = onWorkoutLog,
                                enabled = !busy,
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.logger_workout_log), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                                Button(onClick = {
                                    val fields = exercise.type.fields
                                    val inputSource = original ?: prefilledSet
                                    val candidate = WorkoutSet(
                                        id = original?.id ?: draftId,
                                        exerciseId = exercise.id,
                                        date = date,
                                        weightKg = if (LogField.WEIGHT in fields) {
                                            storedInput(weight, inputSource?.weightKg, units::displayWeight, units::storedWeight)
                                        } else null,
                                        reps = if (LogField.REPS in fields) reps.trim().ifEmpty { "0" }.toIntOrNull() else null,
                                        distanceKm = if (LogField.DISTANCE in fields) {
                                            storedInput(distance, inputSource?.distanceKm, units::displayDistance, units::storedDistance)
                                        } else null,
                                        durationSeconds = if (LogField.TIME in fields) seconds.trim().ifEmpty { "0" }.toIntOrNull() else null,
                                        note = note,
                                        createdAt = original?.createdAt ?: System.currentTimeMillis(),
                                        routinePlanned = original?.routinePlanned ?: false
                                    )
                                    if (!validateSet(exercise, candidate)) validation = true
                                    else {
                                        allowPrefill = false
                                        keyboard?.hide()
                                        onSave(candidate, original?.completed != true) {
                                            savedFeedback = candidate.id
                                            draftId = java.util.UUID.randomUUID().toString()
                                            val next = if (settings.autoSelectNextSet && original?.completed == false) {
                                                val index = sets.indexOfFirst { it.id == original.id }
                                                sets.drop(index + 1).firstOrNull { !it.completed }
                                            } else null
                                            if (next != null) editSet(next) else editId = null
                                        }
                                    }
                                }, enabled = !busy && (editId == null || original != null), shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                ) {
                                    Text(stringResource(when {
                                        busy -> R.string.logger_saving
                                        saveError != null -> R.string.action_retry
                                        original?.completed == true -> R.string.logger_update
                                        else -> R.string.logger_log_set
                                    }))
                                }
                            }
                }
                1 -> LazyColumn(Modifier
                    .fillMaxSize()
                    .androidxTestTag("exercise-history"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Text(stringResource(R.string.detail_training_history), style = MaterialTheme.typography.headlineSmall) }
                    if (history.isEmpty()) item {
                        Text(
                            stringResource(R.string.workout_you_have_not_saved_any_workouts_for_this),
                            Modifier.padding(20.dp)
                        )
                    }
                    history.asReversed().groupBy { it.date }.forEach { (day, daySets) ->
                        item(key = "date-$day") { Text(day.toString(), color = ReferenceAccent, modifier = Modifier.padding(12.dp)) }
                        items(daySets, key = { it.id }) { set ->
                            Column(Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
                                .clickable(enabled = !busy) { historyActionId = set.id }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 20.dp, vertical = 8.dp)) {
                                Text(setDescription(exercise, set, units), fontSize = 18.sp)
                                if (set.id in highlightedIds) Text(
                                    stringResource(R.string.workout_personal_record),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                2 -> Column(Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RecentExerciseProgress(exercise, history, units, records)
                    var showOptions by rememberSaveable(exercise.id) { mutableStateOf(false) }
                    TextButton(onClick = { showOptions = !showOptions }) {
                        Text(stringResource(if (showOptions) R.string.detail_hide_graph_options else R.string.detail_graph_options))
                    }
                    if (showOptions) HistoryChart(exercise, history, units)
                }
                3 -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.workout_personal_records), style = MaterialTheme.typography.headlineSmall)
                    ExerciseRecordsDialog(history, exercise, units, date, settings.firstDayOfWeek,
                        settings.estimatedRepLimit, onEstimatedRepLimit, onDismiss = {}, embedded = true,
                        onOpenDay = onOpenHistoryDay)
                }
            }
        }
    }
}

@Composable
private fun ExerciseDisplayTitle(name: String) {
    Text(
        name,
        style = MaterialTheme.typography.headlineLarge.copy(
            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif
        ),
        fontWeight = FontWeight.Black
    )
}

@Composable
private fun ExerciseDetailTabs(page: Int, onSelect: (Int) -> Unit) {
    val labels = listOf(R.string.detail_history, R.string.detail_progress, R.string.detail_records)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { index, label ->
            val destination = index + 1
            val selected = page == destination
            val colors = MaterialTheme.colorScheme
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                color = if (selected) colors.primary else colors.surfaceContainer,
                contentColor = if (selected) colors.onPrimary else colors.onSurface
            ) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected, role = androidx.compose.ui.semantics.Role.Tab) { onSelect(destination) }
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

private fun storedInput(text: String, original: Double?, display: (Double) -> Double, store: (Double) -> Double): Double? {
    // Preserve the exact base-unit value when an unrelated field is edited.
    if (original != null && text == editableNumber(display(original))) return original
    return text.trim().ifEmpty { "0" }.replace(',', '.').toDoubleOrNull()?.let(store)
}

private data class WorkoutDayContent(
    val sets: List<WorkoutSet>,
    val comment: String,
    val timing: com.setly.fitness.domain.WorkoutTiming?,
    val groups: List<com.setly.fitness.domain.WorkoutGroup>
)

private enum class WorkoutTransfer { COPY_TO_CURRENT, COPY_FROM_CURRENT, MOVE_FROM_CURRENT }
