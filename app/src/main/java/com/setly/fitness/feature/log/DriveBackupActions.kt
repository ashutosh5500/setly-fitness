package com.setly.fitness.feature.log

import android.app.Activity
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.setly.fitness.data.DRIVE_BACKUP_SCOPE
import com.setly.fitness.data.DRIVE_BACKUP_STATUS
import com.setly.fitness.data.DRIVE_BACKUP_WORK
import com.setly.fitness.data.DRIVE_SYNC_PROGRESS_PERCENT
import com.setly.fitness.data.DRIVE_SYNC_PROGRESS_STAGE
import com.setly.fitness.data.DRIVE_SYNC_STATUS
import com.setly.fitness.data.DRIVE_SYNC_WORK
import com.setly.fitness.data.DriveSyncChoice
import com.setly.fitness.data.DriveSyncProgress
import com.setly.fitness.data.DriveSyncResult
import com.setly.fitness.data.DriveSyncStage
import com.setly.fitness.data.authorizeDriveBackup
import com.setly.fitness.data.driveBackupPreferences
import com.setly.fitness.data.driveSyncPreferences
import com.setly.fitness.data.scheduleDriveBackup
import com.setly.fitness.data.stopDriveSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private enum class DriveAction { UPLOAD, RESTORE, ENABLE_DAILY, SYNC, SYNC_KEEP, SYNC_REMOTE }

internal data class DriveBackupActions(
    val pending: Boolean,
    val upload: () -> Unit,
    val restore: () -> Unit,
    val dailyEnabled: Boolean,
    val dailyStatus: String,
    val toggleDaily: () -> Unit,
    val syncEnabled: Boolean,
    val syncStatus: String,
    val syncProgress: DriveSyncProgress?,
    val sync: () -> Unit,
    val disableSync: () -> Unit
)

@Composable
internal fun rememberDriveBackupActions(model: BackupViewModel, onNotice: (String) -> Unit): DriveBackupActions {
    val context = LocalContext.current
    val notice by rememberUpdatedState(onNotice)
    val manager = remember(context) { WorkManager.getInstance(context.applicationContext) }
    val jobs = remember(manager) { manager.getWorkInfosForUniqueWorkFlow(DRIVE_BACKUP_WORK) }
    val work = jobs.collectAsStateWithLifecycle(initialValue = emptyList<WorkInfo>()).value
    val dailyEnabled = work.any { !it.state.isFinished }
    val scope = rememberCoroutineScope()
    val syncJobs = remember(manager) { manager.getWorkInfosForUniqueWorkFlow(DRIVE_SYNC_WORK) }
    val syncWork by syncJobs.collectAsStateWithLifecycle(initialValue = emptyList<WorkInfo>())
    val syncEnabled = syncWork.any { !it.state.isFinished }
    val manualProgress by model.syncProgress.collectAsStateWithLifecycle()
    val scheduledProgress =
        syncWork.firstOrNull { it.state == WorkInfo.State.RUNNING }?.progress?.let { data ->
            val stage = DriveSyncStage.entries.firstOrNull {
                it.name == data.getString(DRIVE_SYNC_PROGRESS_STAGE)
            }
                ?: DriveSyncStage.Checking
            DriveSyncProgress(stage, data.getInt(DRIVE_SYNC_PROGRESS_PERCENT, 0))
        }
    val syncPreferences = remember(context) { driveSyncPreferences(context.applicationContext) }
    var currentSyncStatus by remember(syncPreferences) { mutableStateOf(syncPreferences.getString(DRIVE_SYNC_STATUS, null)) }
    DisposableEffect(syncPreferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            currentSyncStatus = syncPreferences.getString(DRIVE_SYNC_STATUS, null)
        }
        syncPreferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { syncPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val syncStatus = when (currentSyncStatus) {
        "conflict" -> "Both copies need review. Sync now to choose a copy."
        "retry" -> "Waiting to retry."
        "reconnect" -> "Sync paused. Sync now to reconnect."
        "synced" -> "Workout history synced."
        else -> "Sync workouts and routines with your other devices."
    }
    var conflict by remember { mutableStateOf<DriveSyncResult.Conflict?>(null) }
    val preferences = remember(context) { driveBackupPreferences(context.applicationContext) }
    var status by remember(preferences) { mutableStateOf(preferences.getString(DRIVE_BACKUP_STATUS, null)) }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == DRIVE_BACKUP_STATUS) status = preferences.getString(DRIVE_BACKUP_STATUS, null)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dailyStatus = when (val value = status) {
        "reconnect" -> "Backup paused. Disable and re-enable to reconnect."
        "retry" -> "Upload failed. Setly will retry when online."
        null -> "Setly will save a daily version when this device is online."
        else -> runCatching {
            val date = Instant.parse(value).atZone(ZoneId.systemDefault())
            "Last saved ${date.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM))}"
        }.getOrDefault("Setly will save a daily version when this device is online.")
    }
    var request by rememberSaveable { mutableStateOf<DriveAction?>(null) }
    var showingConsent by rememberSaveable { mutableStateOf(false) }

    fun authorized(result: AuthorizationResult) {
        val action = request
        request = null
        showingConsent = false
        val token = result.accessToken
        if (token.isNullOrBlank() || DRIVE_BACKUP_SCOPE !in result.grantedScopes) {
            notice("Google Drive backup permission was not granted.")
            return
        }
        when (action) {
            DriveAction.UPLOAD -> model.saveDriveBackup(token) { notice("Setly backup saved to Google Drive.") }
            DriveAction.RESTORE -> model.listDriveBackups(token)
            DriveAction.ENABLE_DAILY -> model.saveDriveBackup(token) { fileId ->
                scheduleDriveBackup(context.applicationContext, fileId)
                notice("Initial backup saved. Setly will keep up to five scheduled versions for this device.")
            }
            DriveAction.SYNC, DriveAction.SYNC_KEEP, DriveAction.SYNC_REMOTE -> {
                val choice = when (action) {
                    DriveAction.SYNC_KEEP -> DriveSyncChoice.KeepDevice
                    DriveAction.SYNC_REMOTE -> DriveSyncChoice.UseNewestDrive
                    else -> DriveSyncChoice.Automatic
                }
                model.syncWithDrive(context.applicationContext, token, choice, conflict) { result ->
                    when (result) {
                        is DriveSyncResult.Synced -> {
                            conflict = null
                            notice("Workout history synced with Google Drive.")
                        }
                        is DriveSyncResult.Conflict -> conflict = result
                        DriveSyncResult.LocalChanged -> {
                            conflict = null
                            notice("Workout history changed during sync. Try again.")
                        }
                    }
                }
            }
            null -> Unit
        }
    }

    fun authorizationFailed(message: String, failure: Exception? = null) {
        request = null
        showingConsent = false
        val code = (failure as? ApiException)?.statusCode
        notice(if (code == null) message else "$message Google Play services code: $code.")
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { response ->
        val client = Identity.getAuthorizationClient(context)
        if (response.resultCode == Activity.RESULT_OK) {
            try {
                authorized(client.getAuthorizationResultFromIntent(response.data))
            } catch (failure: Exception) {
                authorizationFailed("Could not authorize access to Google Drive.", failure)
            }
        } else {
            // Google can return an error with a canceled result after account selection.
            val failure = response.data?.let { data ->
                runCatching { client.getAuthorizationResultFromIntent(data) }.exceptionOrNull() as? ApiException
            }
            authorizationFailed("Google Drive connection did not complete. Try again from Settings.", failure)
        }
    }

    LaunchedEffect(request, showingConsent) {
        if (request == null || showingConsent) return@LaunchedEffect
        try {
            val result = authorizeDriveBackup(context)
            val pendingIntent = result.pendingIntent
            if (pendingIntent == null) authorized(result)
            else {
                showingConsent = true
                consent.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            authorizationFailed("Could not authorize access to Google Drive.", failure)
        }
    }
    if (conflict != null && request == null && !showingConsent) {
        val syncing by model.busy.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { if (!syncing) conflict = null },
            title = { Text("Choose which workout history to sync") },
            text = { Text("This device and Google Drive have different histories. Choose which copy to use across devices. Setly keeps the earlier Drive versions and backs up this device before replacing it.") },
            confirmButton = {
                Column {
                    TextButton(enabled = !syncing, onClick = { request = DriveAction.SYNC_KEEP }) { Text("Keep this device") }
                    TextButton(enabled = !syncing, onClick = { request = DriveAction.SYNC_REMOTE }) { Text("Use newest Drive copy") }
                }
            },
            dismissButton = {
                TextButton(enabled = !syncing, onClick = { conflict = null }) { Text("Cancel") }
            }
        )
    }
    return DriveBackupActions(
        pending = request != null,
        upload = { request = DriveAction.UPLOAD },
        restore = { request = DriveAction.RESTORE },
        dailyEnabled = dailyEnabled,
        dailyStatus = dailyStatus,
        toggleDaily = {
            if (dailyEnabled) manager.cancelUniqueWork(DRIVE_BACKUP_WORK)
            else request = DriveAction.ENABLE_DAILY
        },
        syncEnabled = syncEnabled,
        syncStatus = syncStatus,
        syncProgress = manualProgress ?: scheduledProgress,
        sync = { request = DriveAction.SYNC },
        disableSync = {
            scope.launch {
                try {
                    stopDriveSync(context.applicationContext)
                    conflict = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    notice("Could not turn off Drive sync.")
                }
            }
        }
    )
}
