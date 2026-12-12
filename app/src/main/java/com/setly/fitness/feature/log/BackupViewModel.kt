package com.setly.fitness.feature.log

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.setly.fitness.data.DriveBackupVersion
import com.setly.fitness.data.DriveSyncChoice
import com.setly.fitness.data.DriveSyncProgress
import com.setly.fitness.data.DriveSyncResult
import com.setly.fitness.data.DriveSyncStage
import com.setly.fitness.data.DriveWorkoutBackup
import com.setly.fitness.data.FitNotesImport
import com.setly.fitness.data.PreparedWorkoutBackup
import com.setly.fitness.data.WorkoutBackup
import com.setly.fitness.data.readFitNotesFile
import com.setly.fitness.data.runDriveSync
import com.setly.fitness.data.scheduleDriveSync
import com.setly.fitness.domain.FitNotesImportResult
import com.setly.fitness.domain.WorkoutRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

@HiltViewModel
class BackupViewModel @Inject internal constructor(
    private val repository: WorkoutRepository,
    private val backup: WorkoutBackup,
    private val operations: WorkoutOperations
) : ViewModel() {
    internal val busy = operations.busy
    private val _syncProgress = MutableStateFlow<DriveSyncProgress?>(null)
    internal val syncProgress = _syncProgress.asStateFlow()

    private val _preparedBackup = MutableStateFlow<PreparedWorkoutBackup?>(null)
    internal val preparedBackup = _preparedBackup.asStateFlow()

    private val _fitNotesPreview = MutableStateFlow<FitNotesImport?>(null)
    internal val fitNotesPreview = _fitNotesPreview.asStateFlow()

    fun inspectFitNotesFile(cacheDir: File, open: () -> InputStream) = perform(
        failureMessage = "Could not read this FitNotes file."
    ) {
        _fitNotesPreview.value = null
        _fitNotesPreview.value = withContext(Dispatchers.IO) { open().use { readFitNotesFile(it, cacheDir) } }
    }

    fun cancelFitNotesImport() {
        if (!operations.busy.value) _fitNotesPreview.value = null
    }

    fun importFitNotesFile(done: (FitNotesImportResult) -> Unit) {
        val rows = _fitNotesPreview.value ?: return
        perform(failureMessage = "Could not import this FitNotes file. Existing data was kept.") {
            _fitNotesPreview.value = null
            done(when (rows) {
                is FitNotesImport.Workouts -> repository.importFitNotesSets(rows.rows)
                is FitNotesImport.Measurements -> repository.importFitNotesMeasurements(rows.rows)
                is FitNotesImport.Backup -> repository.importFitNotesBackup(rows.data)
            })
        }
    }

    fun saveBackup(open: () -> OutputStream, done: () -> Unit) {
        perform(failureMessage = "Could not save the backup. Choose a writable file and try again.") {
            backup.export(open)
            done()
        }
    }

    fun inspectBackup(open: () -> InputStream) {
        perform(failureMessage = "This file could not be read as a Setly backup.") {
            _preparedBackup.value = null
            _preparedBackup.value = backup.inspect(open)
        }
    }

    internal fun saveDriveBackup(token: String, done: suspend (String) -> Unit) {
        perform(failureMessage = "Could not save to Google Drive. Check your connection and try again.") {
            val fileId = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).upload(backup) }
            done(fileId)
        }
    }

    private val _driveVersions = MutableStateFlow<List<DriveBackupVersion>?>(null)
    internal val driveVersions = _driveVersions.asStateFlow()
    private var driveRestoreToken: String? = null

    internal fun syncWithDrive(
        context: Context, token: String, choice: DriveSyncChoice, conflict: DriveSyncResult.Conflict?,
        done: (DriveSyncResult) -> Unit
    ) {
        perform(failureMessage = "Could not sync with Google Drive. Check your account and connection.") {
            _syncProgress.value = DriveSyncProgress(DriveSyncStage.Checking, 0)
            try {
                val result = runDriveSync(context, token, backup, choice, conflict) {
                    _syncProgress.value = it
                }
                if (result is DriveSyncResult.Synced) {
                    scheduleDriveSync(context)
                    _syncProgress.value = DriveSyncProgress(DriveSyncStage.Complete, 100)
                }
                done(result)
                if (result is DriveSyncResult.Synced) kotlinx.coroutines.delay(650)
            } finally {
                _syncProgress.value = null
            }
        }
    }

    internal fun listDriveBackups(token: String) {
        perform(failureMessage = "Could not list Google Drive backups.") {
            cancelDriveBackupSelection()
            val versions = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).listVersions() }
            require(versions.isNotEmpty()) { "No Setly backup was found in this Google account." }
            driveRestoreToken = token
            _driveVersions.value = versions
        }
    }

    internal fun inspectDriveBackup(file: DriveBackupVersion) {
        val token = driveRestoreToken ?: return
        if (file !in _driveVersions.value.orEmpty()) return
        perform(failureMessage = "Could not read the selected Google Drive backup. Reconnect and try again.") {
            cancelDriveBackupSelection()
            _preparedBackup.value = null
            _preparedBackup.value = withContext(Dispatchers.IO) { DriveWorkoutBackup(token).download(file.id, backup) }
        }
    }

    internal fun saveDriveBackupCopy(fileId: String, open: () -> OutputStream, done: () -> Unit) {
        perform(failureMessage = "Could not download this Google Drive backup.") {
            val token = driveRestoreToken
            require(token != null && _driveVersions.value.orEmpty().any { it.id == fileId }) {
                "Open Google Drive backups again and choose a snapshot."
            }
            withContext(Dispatchers.IO) { DriveWorkoutBackup(token).saveCopy(fileId, open) }
            done()
        }
    }

    internal fun deleteDriveBackupVersion(fileId: String, done: () -> Unit) {
        perform(failureMessage = "Could not delete this Google Drive backup.") {
            val token = driveRestoreToken
            require(token != null && _driveVersions.value.orEmpty().any { it.id == fileId }) {
                "Open Google Drive backups again and choose a snapshot."
            }
            withContext(Dispatchers.IO) { DriveWorkoutBackup(token).deleteVersion(fileId) }
            val remaining = _driveVersions.value.orEmpty().filterNot { it.id == fileId }
            if (remaining.isEmpty()) cancelDriveBackupSelection() else _driveVersions.value = remaining
            done()
        }
    }

    internal fun cancelDriveBackupSelection() {
        driveRestoreToken = null
        _driveVersions.value = null
    }

    fun cancelRestore() {
        if (!operations.busy.value) _preparedBackup.value = null
    }

    fun restoreBackup(applyPreferences: Boolean, done: (Boolean) -> Unit) {
        val snapshot = _preparedBackup.value ?: return
        perform(failureMessage = "Could not restore this backup. Your existing data was kept.") {
            _preparedBackup.value = null
            backup.restore(snapshot)
            val preferencesApplied = if (!applyPreferences) true else try {
                backup.restorePreferences(snapshot)
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            done(preferencesApplied)
        }
    }

    private fun perform(failureMessage: String, action: suspend () -> Unit) {
        operations.run(viewModelScope, failureMessage, action)
    }
}
