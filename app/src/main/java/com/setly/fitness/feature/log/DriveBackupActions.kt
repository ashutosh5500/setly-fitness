package com.setly.fitness.feature.log

import android.app.Activity
import android.content.SharedPreferences
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.setly.fitness.data.DRIVE_BACKUP_WORK
import com.setly.fitness.data.DRIVE_BACKUP_STATUS
import com.setly.fitness.data.driveBackupPreferences
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.setly.fitness.data.authorizeDriveBackup
import com.setly.fitness.data.scheduleDriveBackup
import com.setly.fitness.data.DRIVE_BACKUP_SCOPE
import kotlinx.coroutines.CancellationException

private enum class DriveAction { UPLOAD, RESTORE, ENABLE_DAILY }

internal data class DriveBackupActions(
    val pending: Boolean,
    val upload: () -> Unit,
    val restore: () -> Unit,
    val dailyEnabled: Boolean,
    val dailyStatus: String,
    val toggleDaily: () -> Unit
)

@Composable
internal fun rememberDriveBackupActions(model: WorkoutViewModel, onNotice: (String) -> Unit): DriveBackupActions {
    val context = LocalContext.current
    val notice by rememberUpdatedState(onNotice)
    val manager = remember(context, model.supportsBackup) {
        if (model.supportsBackup) WorkManager.getInstance(context.applicationContext) else null
    }
    val jobs = remember(manager) { manager?.getWorkInfosForUniqueWorkFlow(DRIVE_BACKUP_WORK) }
    val work = jobs?.collectAsStateWithLifecycle(initialValue = emptyList<WorkInfo>())?.value.orEmpty()
    val dailyEnabled = work.any { !it.state.isFinished }
    val preferences = remember(context) { driveBackupPreferences(context.applicationContext) }
    var status by remember(preferences) { mutableStateOf(preferences.getString(DRIVE_BACKUP_STATUS, null)) }
    DisposableEffect(preferences, model.supportsBackup) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == DRIVE_BACKUP_STATUS) status = preferences.getString(DRIVE_BACKUP_STATUS, null)
        }
        if (model.supportsBackup) preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val dailyStatus = when (val value = status) {
        "reconnect" -> "Backup paused. Disable and re-enable to reconnect."
        "retry" -> "Upload failed. Setly will retry when online."
        null -> "Your device will update the snapshot when online."
        else -> runCatching {
            val date = Instant.parse(value).atZone(ZoneId.systemDefault())
            "Last saved ${date.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM))}"
        }.getOrDefault("Your device will update the snapshot when online.")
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
            DriveAction.RESTORE -> model.inspectDriveBackup(token)
            DriveAction.ENABLE_DAILY -> model.saveDriveBackup(token) { fileId ->
                scheduleDriveBackup(context.applicationContext, fileId)
                notice("Initial backup saved. Setly will update it daily when your device is online.")
            }
            null -> Unit
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { response ->
        if (response.resultCode == Activity.RESULT_OK) {
            try {
                authorized(Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(response.data))
            } catch (_: Exception) {
                request = null
                showingConsent = false
                notice("Could not authorize access to Google Drive.")
            }
        } else {
            request = null
            showingConsent = false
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
        } catch (_: Exception) {
            request = null
            showingConsent = false
            notice("Could not authorize access to Google Drive.")
        }
    }
    return DriveBackupActions(
        pending = request != null,
        upload = { request = DriveAction.UPLOAD },
        restore = { request = DriveAction.RESTORE },
        dailyEnabled = dailyEnabled,
        dailyStatus = dailyStatus,
        toggleDaily = {
            if (dailyEnabled) manager?.cancelUniqueWork(DRIVE_BACKUP_WORK)
            else request = DriveAction.ENABLE_DAILY
        }
    )
}
