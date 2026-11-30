package com.setly.fitness.feature.log

import android.content.ActivityNotFoundException
import android.content.Intent
import com.setly.fitness.data.FitNotesImport
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.setly.fitness.domain.settings.*
import com.setly.fitness.feature.settings.SettingsScreen
import androidx.compose.ui.platform.testTag as androidxTestTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.setly.fitness.domain.*
import com.setly.fitness.ui.theme.ReferenceAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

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
    val observedSets by model.sets.collectAsStateWithLifecycle()
    val observedHistory by model.history.collectAsStateWithLifecycle()
    val dateText by model.date.collectAsStateWithLifecycle()
    val selectedId by model.selectedId.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val date = LocalDate.parse(dateText)
    val commentFlow = remember(model, date) { model.workoutComment(date) }
    val comment by key(date) { commentFlow.collectAsStateWithLifecycle(initialValue = null) }
    var editingComment by rememberSaveable(dateText) { mutableStateOf(false) }
    val timingFlow = remember(model, date) { model.workoutTiming(date) }
    val workoutTiming by key(date) { timingFlow.collectAsStateWithLifecycle(initialValue = null) }
    var timingDialogDay by rememberSaveable { mutableStateOf<String?>(null) }
    val groupsFlow = remember(model, date) { model.workoutGroups(date) }
    val workoutGroups by key(date) { groupsFlow.collectAsStateWithLifecycle(initialValue = emptyList()) }
    var groupEditor by rememberSaveable(dateText) { mutableStateOf<String?>(null) }
    val sets = observedSets.filter { it.date == date }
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
            title = { Text("Exit Setly?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmExit = false
                    onExit?.invoke()
                }) { Text("Exit") }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Cancel") } }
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
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) backupModel?.saveBackup(
            open = { resolver.openOutputStream(uri, "wt") ?: error("File could not be opened") },
            done = { notice = "Setly backup saved." }
        )
    }
    var driveCopyId by rememberSaveable { mutableStateOf<String?>(null) }
    val driveCopyPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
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
                title = { Text("Choose a Drive backup") },
                text = {
                    val format = java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                        .withZone(java.time.ZoneId.systemDefault())
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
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
                                        Text("More")
                                    }
                                    DropdownMenu(expanded = options, onDismissRequest = { options = false }) {
                                        DropdownMenuItem(text = { Text("Download") }, onClick = {
                                            options = false
                                            driveCopyId = version.id
                                            driveCopyPicker.launch("setly-drive-backup-${LocalDate.now()}.json")
                                        })
                                        DropdownMenuItem(text = { Text("Delete snapshot") }, onClick = {
                                            options = false
                                            pendingDeleteId = version.id
                                        })
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = backupModel::cancelDriveBackupSelection, enabled = !busy) { Text("Close") } }
            )
            pendingDeleteId?.let { id ->
                AlertDialog(
                    onDismissRequest = { pendingDeleteId = null },
                    title = { Text("Delete this Drive backup?") },
                    text = {
                        Text("This permanently deletes the selected snapshot from Google Drive. If a device uses this snapshot for daily backups, reconnect daily backup on that device.")
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            pendingDeleteId = null
                            backupModel.deleteDriveBackupVersion(id) { notice = "Drive backup deleted." }
                        }, enabled = !busy) { Text("Delete backup") }
                    },
                    dismissButton = { TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") } }
                )
            }
        }
        if (backupModel != null && fitNotesPreview != null) {
            val preview = fitNotesPreview
            val importedPreferences = (preview as? FitNotesImport.Backup)?.preferences
            var applyPreferences by rememberSaveable { mutableStateOf(false) }
            val summary = remember(preview) {
                val backup = (preview as? FitNotesImport.Backup)?.data
                val sets = (preview as? FitNotesImport.Workouts)?.rows ?: backup?.sets.orEmpty()
                val measurements = (preview as? FitNotesImport.Measurements)?.rows ?: backup?.measurements.orEmpty()
                val comments = backup?.workoutComments.orEmpty()
                val goals = backup?.measurementGoals.orEmpty()
                val counts = buildList {
                    if (sets.isNotEmpty()) add("${sets.size} workout ${if (sets.size == 1) "set" else "sets"}")
                    if (measurements.isNotEmpty()) {
                        add("${measurements.size} measurement ${if (measurements.size == 1) "entry" else "entries"}")
                    }
                    if (comments.isNotEmpty()) {
                        add("${comments.size} workout ${if (comments.size == 1) "comment" else "comments"}")
                    }
                    if (goals.isNotEmpty()) add("${goals.size} measurement ${if (goals.size == 1) "goal" else "goals"}")
                    val exerciseGoalCount = backup?.exerciseGoals.orEmpty().size
                    if (exerciseGoalCount > 0) add("$exerciseGoalCount exercise ${if (exerciseGoalCount == 1) "goal" else "goals"}")
                    val savedFilterCount = backup?.repMaxFavourites.orEmpty().size
                    if (savedFilterCount > 0) add("$savedFilterCount rep-max ${if (savedFilterCount == 1) "favourite" else "favourites"}")
                    val groupCount = backup?.workoutGroups.orEmpty().size
                    if (groupCount > 0) add("$groupCount workout ${if (groupCount == 1) "group" else "groups"}")
                    val timingCount = backup?.workoutTimings.orEmpty().size
                    if (timingCount > 0) add("$timingCount workout ${if (timingCount == 1) "time" else "times"}")
                    val routineCount = backup?.routines.orEmpty().size
                    if (routineCount > 0) add("$routineCount ${if (routineCount == 1) "routine" else "routines"}")
                }.joinToString(", ")
                val dates = sets.asSequence().map { it.set.date } + measurements.asSequence().map { it.date } +
                    comments.keys.asSequence() + backup?.workoutTimings.orEmpty().asSequence().map { it.date } +
                    backup?.workoutGroups.orEmpty().asSequence().map { it.group.date }
                val first = dates.minOrNull()
                val last = dates.maxOrNull()
                when {
                    first == null -> counts
                    first == last -> "$counts on $first"
                    else -> "$counts from $first to $last"
                }
            }
            AlertDialog(
                onDismissRequest = backupModel::cancelFitNotesImport,
                title = { Text("Import workout data?") },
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
                                    Text("Also apply FitNotes preferences")
                                }
                            }
                        }
                        if (importedPreferences != null && (applyPreferences || summary.isEmpty())) {
                            Text("Units, theme, calendar week start, set completion display, and screen timeout preference.")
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
                    TextButton(enabled = !busy, onClick = backupModel::cancelFitNotesImport) { Text("Cancel") }
                }
            )
        }
        if (backupModel != null && preparedBackup != null) {
            val snapshot = preparedBackup
            var applyPreferences by remember(snapshot) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = backupModel::cancelRestore,
                title = { Text("Replace local Setly data?") },
                text = {
                    Column {
                        Text("This backup contains ${snapshot.workouts} sets, ${snapshot.comments} workout comments, " +
                            "${snapshot.timings} workout times, ${snapshot.groups} groups, ${snapshot.routines} routines, " +
                            "${snapshot.measurements} measurement entries, and ${snapshot.goals} goals. " +
                            "Restoring it replaces your current workout, routine, goal, and Body Tracker data.")
                        if (snapshot.appSettings != null) Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(applyPreferences, { applyPreferences = it }, enabled = !busy)
                            Text("Restore app settings")
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = !busy, onClick = {
                        backupModel.restoreBackup(applyPreferences) { preferencesApplied ->
                            model.select("")
                            settingsReturnRoute = "home"
                            notice = if (preferencesApplied) "Setly backup restored."
                                else "Workout data restored. App settings could not be applied."
                        }
                    }) { Text("Replace and restore") }
                },
                dismissButton = {
                    TextButton(enabled = !busy, onClick = backupModel::cancelRestore) { Text("Cancel") }
                }
            )
        }
        (error ?: notice)?.let { message ->
            val close = { model.clearError(); notice = null }
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Setly data") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = close) { Text("OK") } }
            )
        }
        return
    }
    val dismissGuide: (String) -> Unit = { guide ->
        onSettingsChange(settings.copy(dismissedGuides = settings.dismissedGuides + guide))
    }
    val openLibrary = { showArchived = false; category = ""; search = ""; route = "list" }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            WorkoutToolbar(
                title = when (route) { "list" -> if (category.isEmpty()) "All Exercises" else category; "track" -> selected?.name ?: "Exercise"; "routines" -> "Routines"; "body" -> "Body Tracker"; "analysis" -> "Analysis"; "repMax" -> "Rep-max grid"; "goals" -> "Exercise goals"; else -> "Setly" },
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
                onPlates = if (route == "track" && selected?.type?.fields?.contains(LogField.WEIGHT) == true) ({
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
                }) else null
            )
            RestTimerBar(model.restTimer)
            if (route == "home" || route == "list") {
                val heading = if (route == "home") "Your workout log" else "Find an exercise"
                val message = if (route == "home") {
                    "Use the date arrows or swipe to browse workouts. Tap the calendar to jump to a day, or start a workout to log an exercise."
                } else {
                    "Browse by category or search by name. Open the menu beside an exercise to edit or hide it."
                }
                FirstVisitGuide(
                    visible = settings.onboardingComplete && route !in settings.dismissedGuides,
                    heading = heading,
                    message = message,
                    busy = settingsBusy,
                    onDismiss = { dismissGuide(route) }
                )
            }
            when (route) {
                "goals" -> ExerciseGoalsScreen(model, exercises, settings.unitSystem, busy) { day ->
                    model.setDate(day)
                    route = "home"
                }
                "analysis" -> WorkoutAnalysis(model, exercises, settings.unitSystem) { route = "repMax" }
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
                    var drag by remember { mutableFloatStateOf(0f) }
                    Column(Modifier.fillMaxSize().pointerInput(dateText, settings.skipEmptyWorkoutDays) {
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                if (kotlin.math.abs(drag) > 80.dp.toPx()) {
                                    model.moveDate(if (drag < 0) 1 else -1, settings.skipEmptyWorkoutDays)
                                }
                            },
                            onHorizontalDrag = { change, amount -> change.consume(); drag += amount }
                        )
                    }) {
                        DateNavigation(
                            date, { model.moveDate(-1, settings.skipEmptyWorkoutDays) },
                            { model.moveDate(1, settings.skipEmptyWorkoutDays) }, { calendar = true }
                        )
                        workoutTiming?.let { WorkoutElapsed(it) { timingDialogDay = dateText } }
                    comment?.takeIf { it.isNotBlank() }?.let { text ->
                            WorkoutCommentPreview(text, onClick = { editingComment = true })
                        }
                        if (sets.isEmpty()) {
                            Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text("Workout Log Empty", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(
                                    Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(openLibrary, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                        ReferenceActionIcon("+", MaterialTheme.colorScheme.onPrimary)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Start New Workout")
                                    }
                                    OutlinedButton({ transfer = WorkoutTransfer.COPY_TO_CURRENT }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) {
                                        Text("Copy Previous Workout")
                                    }
                                }
                            }
                        } else {
                            val setsByExercise = sets.groupBy { it.exerciseId }
                            val headers = workoutGroups.mapNotNull { group ->
                                group.exerciseIds.firstOrNull { it in setsByExercise }?.let { it to group }
                            }.toMap()
                            val groupedIds = workoutGroups.flatMap { it.exerciseIds }
                            val orderedIds = (groupedIds + setsByExercise.keys).distinct().filter { it in setsByExercise }
                            if (setsByExercise.keys.count { it !in groupedIds } >= 2) {
                                TextButton(onClick = { groupEditor = "" }, enabled = !busy) { Text("Group exercises") }
                            }
                            LazyColumn(Modifier.weight(1f)) {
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
                                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f).clickable {
                                                model.select(id)
                                                returnRoute = "home"
                                                route = "track"
                                            }.padding(vertical = 10.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (settings.showHomeCategoryColors && exercise != null) {
                                                        Box(Modifier.size(8.dp).background(
                                                            workoutCategoryColor(exercise.category), RoundedCornerShape(4.dp)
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
                            }
                            TextButton(onClick = openLibrary, modifier = Modifier.fillMaxWidth()) { Text("+  Add Exercise") }
                            TextButton(onClick = { transfer = WorkoutTransfer.COPY_TO_CURRENT }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Copy Previous Workout") }
                        }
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
                        showPlates = showPlates,
                        onClosePlates = { showPlates = false },
                        showSetCalculator = showSetCalculator,
                        onCloseSetCalculator = { showSetCalculator = false },
                        showRecords = showRecords,
                        onCloseRecords = { showRecords = false },
                        onEstimatedRepLimit = { onSettingsChange(settings.copy(estimatedRepLimit = it)) },
                        onSave = { set, newlyLogged, done ->
                            model.save(
                                selected, set, settings,
                                onNewRecord = if (newlyLogged) { reps ->
                                    android.widget.Toast.makeText(context, "New $reps-rep max!", android.widget.Toast.LENGTH_SHORT).show()
                                } else null
                            ) {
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
                    }) { Text("Remove") }
                },
                dismissButton = { TextButton(enabled = !busy, onClick = { exerciseAction = null }) { Text("Cancel") } }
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
                TextButton(enabled = !busy, onClick = { archiveExerciseId = null }) { Text("Cancel") }
            }
        )
    }
    exercises.find { it.id == editExerciseId }?.let { exercise ->
        ExerciseDialog(
            existing = exercise,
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
    if (create) ExerciseDialog(onDismiss = { create = false }, onSave = {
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
            weekStart = settings.firstDayOfWeek,
            showGuide = settings.onboardingComplete && "calendar" !in settings.dismissedGuides,
            guideBusy = settingsBusy,
            onDismissGuide = { dismissGuide("calendar") },
            onDismiss = { calendar = false }, onSelect = {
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
        AlertDialog(onDismissRequest = { deletingId = null }, title = { Text("Delete Set") },
            text = { Text("Are you sure you want to delete the selected set?") },
            confirmButton = { TextButton(enabled = !busy, onClick = { model.delete(id); deletingId = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deletingId = null }) { Text("Cancel") } })
    }
    (error ?: notice)?.let { message ->
        AlertDialog(onDismissRequest = { model.clearError(); notice = null },
            title = { Text(if (error != null) "Unable to save" else "Workout") }, text = { Text(message) },
            confirmButton = { TextButton(onClick = { model.clearError(); notice = null }) { Text("OK") } })
    }
}

@Composable
private fun WorkoutToolbar(title: String, canGoBack: Boolean, onBack: () -> Unit,
    onCalendar: (() -> Unit)?, onAdd: (() -> Unit)?, onSettings: () -> Unit, onShare: (() -> Unit)?,
    onGoals: (() -> Unit)?, onAnalysis: (() -> Unit)?, onBodyTracker: (() -> Unit)?, onRoutines: (() -> Unit)?, onTimer: (() -> Unit)?, onPlates: (() -> Unit)?, onSetCalculator: (() -> Unit)?, onRecords: (() -> Unit)?,
    onCopyThis: (() -> Unit)?, onMoveThis: (() -> Unit)?, onComment: (() -> Unit)?, onWorkoutTime: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    val foreground = MaterialTheme.colorScheme.onSurface
    Row(Modifier.fillMaxWidth().height(56.dp).background(MaterialTheme.colorScheme.surfaceContainer),
        verticalAlignment = Alignment.CenterVertically) {
        if (canGoBack) ToolbarAction("‹", "Navigate up", onBack)
        else Spacer(Modifier.width(16.dp))
        Text(title, color = foreground, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f))
        onCalendar?.let { action ->
            IconButton(onClick = action, modifier = Modifier.semantics { contentDescription = "Calendar" }) {
                Canvas(Modifier.size(24.dp)) {
                    val stroke = 2.dp.toPx()
                    drawRect(foreground, topLeft = androidx.compose.ui.geometry.Offset(stroke, stroke * 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke * 2, size.height - stroke * 3),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    drawLine(foreground, androidx.compose.ui.geometry.Offset(stroke, size.height * .4f),
                        androidx.compose.ui.geometry.Offset(size.width - stroke, size.height * .4f), stroke)
                }
            }
        }
        if (onAdd != null) ToolbarAction("+", "Add exercise", onAdd)
        Box {
            ToolbarAction("⋮", "Overflow") { menu = true }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                if (onAnalysis != null) DropdownMenuItem(
                    text = { Text("Analysis") }, onClick = { menu = false; onAnalysis() }
                )
                if (onGoals != null) DropdownMenuItem(
                    text = { Text("Exercise goals") }, onClick = { menu = false; onGoals() }
                )
                if (onBodyTracker != null) DropdownMenuItem(
                    text = { Text("Body Tracker") }, onClick = { menu = false; onBodyTracker() }
                )
                if (onRoutines != null) DropdownMenuItem(
                    text = { Text("Routines") }, onClick = { menu = false; onRoutines() }
                )
                if (onRecords != null) DropdownMenuItem(
                    text = { Text("Personal records") }, onClick = { menu = false; onRecords() }
                )
                if (onSetCalculator != null) DropdownMenuItem(
                    text = { Text("Set calculator") }, onClick = { menu = false; onSetCalculator() }
                )
                if (onPlates != null) DropdownMenuItem(
                    text = { Text("Plate calculator") }, onClick = { menu = false; onPlates() }
                )
                if (onWorkoutTime != null) DropdownMenuItem(
                    text = { Text("Time workout") }, onClick = { menu = false; onWorkoutTime() }
                )
                if (onTimer != null) DropdownMenuItem(
                    text = { Text("Rest timer") }, onClick = { menu = false; onTimer() }
                )
                if (onCopyThis != null) {
                    DropdownMenuItem(
                        text = { Text("Copy this workout") },
                        onClick = { menu = false; onCopyThis() }
                    )
                }
                if (onMoveThis != null) {
                    DropdownMenuItem(
                        text = { Text("Move this workout") },
                        onClick = { menu = false; onMoveThis() }
                    )
                }
                if (onComment != null) {
                    DropdownMenuItem(
                        text = { Text("Workout comment") },
                        onClick = { menu = false; onComment() }
                    )
                }
                if (onShare != null) {
                    DropdownMenuItem(
                        text = { Text("Share workout") },
                        onClick = { menu = false; onShare() }
                    )
                }
                DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onSettings() })
            }
        }
    }
}

@Composable
private fun ToolbarAction(symbol: String, description: String, action: () -> Unit) {
    TextButton(onClick = action, modifier = Modifier.size(48.dp).semantics { contentDescription = description },
        contentPadding = PaddingValues(0.dp)) { ReferenceActionIcon(symbol, MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun DateNavigation(date: LocalDate, previous: () -> Unit, next: () -> Unit, choose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(14.dp)),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(previous, modifier = Modifier.width(56.dp).semantics { contentDescription = "Previous Day" }) {
            Text("‹", color = ReferenceAccent, fontSize = 32.sp)
        }
        Text(if (date == LocalDate.now()) "TODAY" else date.toString(), color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).clickable(onClick = choose).padding(12.dp))
        TextButton(next, modifier = Modifier.width(56.dp).semantics { contentDescription = "Next Day" }) {
            Text("›", color = ReferenceAccent, fontSize = 32.sp)
        }
    }
}

@Composable
private fun SetRow(exercise: Exercise?, set: WorkoutSet, busy: Boolean, settings: AppSettings, onComplete: () -> Unit, onSelect: () -> Unit, personalRecord: Boolean = false) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onSelect).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(setDescription(exercise, set, settings.unitSystem), fontSize = 18.sp)
            if (personalRecord) Text("Personal record", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary)
            if (!set.completed) {
                Text(if (set.routinePlanned) "Planned" else "Pending", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (settings.showCompletedSets) Checkbox(checked = set.completed,
            enabled = !busy && exercise != null && validateSet(exercise, set), onCheckedChange = { onComplete() },
            modifier = Modifier.semantics { contentDescription = "Complete set: ${setDescription(exercise, set, settings.unitSystem)}" })
    }
    if (set.note.isNotBlank()) Text(set.note, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp))
    HorizontalDivider()
}

@Composable
private fun ExerciseTracking(exercise: Exercise, date: LocalDate, sets: List<WorkoutSet>, history: List<WorkoutSet>,
    busy: Boolean, settings: AppSettings, showPlates: Boolean, onClosePlates: () -> Unit,
    showSetCalculator: Boolean, onCloseSetCalculator: () -> Unit,
    showRecords: Boolean, onCloseRecords: () -> Unit, onEstimatedRepLimit: (Int?) -> Unit,
    onSave: (WorkoutSet, Boolean, () -> Unit) -> Unit, onComplete: (WorkoutSet) -> Unit,
    onDelete: (WorkoutSet) -> Unit, onOpenHistoryDay: (LocalDate) -> Unit,
    onCopyHistorySet: (WorkoutSet, () -> Unit) -> Unit) {
    val pager = rememberPagerState { 3 }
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
        title = { Text("History set") },
        text = {
            Column {
                Text(setDescription(exercise, historySet, units))
                if (historySet.note.isNotBlank()) Text(historySet.note)
                TextButton(enabled = !busy, onClick = {
                    historyActionId = null
                    onOpenHistoryDay(historySet.date)
                }) { Text("Open workout") }
                TextButton(enabled = !busy, onClick = {
                    onCopyHistorySet(historySet) {
                        historyActionId = null
                        scope.launch { pager.animateScrollToPage(0) }
                    }
                }) { Text("Copy set to this workout") }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { historyActionId = null }) { Text("Close") } }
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
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)
            .height(48.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))) {
            listOf("TRACK", "HISTORY", "GRAPH").forEachIndexed { index, label ->
                val active = pager.currentPage == index
                Column(Modifier.weight(1f).fillMaxHeight().padding(4.dp)
                    .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, RoundedCornerShape(12.dp))
                    .clickable { scope.launch { pager.animateScrollToPage(index) } }) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(label, color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            }
        }
        HorizontalPager(pager, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    item {
                        Column(Modifier.padding(top = 10.dp)) {
                            exercise.type.fields.forEach { field ->
                                val value = when (field) { LogField.WEIGHT -> weight; LogField.REPS -> reps; LogField.DISTANCE -> distance; LogField.TIME -> seconds }
                                TrackingField(field, value, settings) { input ->
                                    allowPrefill = false
                                    when (field) { LogField.WEIGHT -> weight = input; LogField.REPS -> reps = input; LogField.DISTANCE -> distance = input; LogField.TIME -> seconds = input }
                                    validation = false
                                }
                            }
                            if (showNote) OutlinedTextField(note, { note = it }, label = { Text("Set note") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            if (validation) Text("Enter at least one positive value. Other fields can be blank or zero.", color = MaterialTheme.colorScheme.error)
                            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = {
                                    val fields = exercise.type.fields
                                    val inputSource = original ?: prefilledSet
                                    val candidate = WorkoutSet(
                                        id = original?.id ?: java.util.UUID.randomUUID().toString(),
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
                                        onSave(candidate, original?.completed != true) {
                                            val next = if (settings.autoSelectNextSet && original?.completed == false) {
                                                val index = sets.indexOfFirst { it.id == original.id }
                                                sets.drop(index + 1).firstOrNull { !it.completed }
                                            } else null
                                            if (next != null) editSet(next) else editId = null
                                        }
                                    }
                                }, enabled = !busy && (editId == null || original != null), shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)) {
                                    Text(when {
                                        editId == null -> "SAVE"
                                        original?.completed == false -> "LOG SET"
                                        else -> "UPDATE"
                                    })
                                }
                                OutlinedButton(onClick = {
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
                                    modifier = Modifier.weight(1f)) { Text("CLEAR") }
                            }
                        }
                    }
                    item {
                        TextButton(onClick = { showNote = !showNote }) { Text(if (showNote) "Hide set note" else "Set note") }
                    }
                    items(sets, key = { it.id }) { set ->
                        Column(Modifier.background(if (editId == set.id) ReferenceAccent.copy(alpha = .15f) else Color.Transparent)) {
                            SetRow(exercise, set, busy, settings, { onComplete(set) }, { editSet(set) },
                                personalRecord = set.id in highlightedIds)
                            if (editId == set.id) TextButton(onClick = { onDelete(set); editId = null }) { Text("Delete Set") }
                        }
                    }
                }
                1 -> LazyColumn(Modifier.fillMaxSize().androidxTestTag("exercise-history")) {
                    if (history.isEmpty()) item { Text("You have not saved any workouts for this exercise", Modifier.padding(20.dp)) }
                    history.asReversed().groupBy { it.date }.forEach { (day, daySets) ->
                        item(key = "date-$day") { Text(day.toString(), color = ReferenceAccent, modifier = Modifier.padding(12.dp)) }
                        items(daySets, key = { it.id }) { set ->
                            Column(Modifier.fillMaxWidth().clickable(enabled = !busy) { historyActionId = set.id }
                                .heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 8.dp)) {
                                Text(setDescription(exercise, set, units), fontSize = 18.sp)
                                if (set.id in highlightedIds) Text("Personal record",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                2 -> Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) { HistoryChart(exercise, history, settings.unitSystem) }
            }
        }
    }
}

@Composable
private fun TrackingField(field: LogField, value: String, settings: AppSettings, onChange: (String) -> Unit) {
    val integer = field == LogField.REPS || field == LogField.TIME
    val step = when (field) { LogField.WEIGHT -> settings.unitSystem.displayWeight(settings.weightIncrementKg); LogField.DISTANCE -> 0.1; else -> 1.0 }
    Column(Modifier.padding(bottom = 16.dp)) {
        Text(settings.unitSystem.fieldLabel(field).replace("Weight (kg)", "WEIGHT (kgs)").replace("Weight (lbs)", "WEIGHT (lbs)").let { if (field == LogField.WEIGHT) it else it.uppercase() }, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        HorizontalDivider(color = ReferenceAccent, thickness = 2.dp)
        Row(Modifier.fillMaxWidth().height(68.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Button(modifier = Modifier.size(48.dp, 40.dp), contentPadding = PaddingValues(0.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(1.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f), contentColor = MaterialTheme.colorScheme.onSurface),
                onClick = {
                val n = ((value.replace(',', '.').toDoubleOrNull() ?: 0.0) - step).coerceAtLeast(0.0)
                onChange(if (integer) n.toInt().toString() else editableNumber(n))
            }) { Text("−", fontSize = 32.sp) }
            BasicTextField(value, onChange, modifier = Modifier.padding(horizontal = 8.dp).width(104.dp)
                .semantics { contentDescription = settings.unitSystem.fieldLabel(field) },
                textStyle = TextStyle(fontSize = 26.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(ReferenceAccent), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal),
                decorationBox = { inner -> Column { Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) { inner() }; HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .35f)) } })
            Button(modifier = Modifier.size(48.dp, 40.dp), contentPadding = PaddingValues(0.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(1.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f), contentColor = MaterialTheme.colorScheme.onSurface),
                onClick = {
                val n = (value.replace(',', '.').toDoubleOrNull() ?: 0.0) + step
                onChange(if (integer) n.toInt().toString() else editableNumber(n))
            }) { Text("+", fontSize = 32.sp) }
        }
    }
}


private fun storedInput(text: String, original: Double?, display: (Double) -> Double, store: (Double) -> Double): Double? {
    // Preserve the exact base-unit value when an unrelated field is edited.
    if (original != null && text == editableNumber(display(original))) return original
    return text.trim().ifEmpty { "0" }.replace(',', '.').toDoubleOrNull()?.let(store)
}

private enum class WorkoutTransfer { COPY_TO_CURRENT, COPY_FROM_CURRENT, MOVE_FROM_CURRENT }
