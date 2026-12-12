package com.setly.fitness.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

const val DRIVE_SYNC_WORK = "setly-continuous-drive-sync"
const val DRIVE_SYNC_PROGRESS_STAGE = "sync-stage"
const val DRIVE_SYNC_PROGRESS_PERCENT = "sync-percent"
const val DRIVE_SYNC_STATUS = "sync-status"
private const val ANCHOR = "anchor"
private const val REVISION = "revision"
private const val DIGEST = "digest"
private val syncLock = Mutex()

fun driveSyncPreferences(context: Context) =
    context.getSharedPreferences("setly_drive_sync", Context.MODE_PRIVATE)

suspend fun runDriveSync(
    context: Context, token: String, backup: WorkoutBackup, choice: DriveSyncChoice,
    conflict: DriveSyncResult.Conflict? = null, background: Boolean = false,
    onProgress: (DriveSyncProgress) -> Unit = {}
): DriveSyncResult = withContext(Dispatchers.IO) {
    syncLock.withLock {
        val prefs = driveSyncPreferences(context)
        val anchor = prefs.getString(ANCHOR, null)
        if (background && anchor == null) return@withLock DriveSyncResult.LocalChanged
        val state = DriveSyncState(anchor, prefs.getString(REVISION, null), prefs.getString(DIGEST, null))
        val result = DriveWorkoutSync(DriveWorkoutBackup(token), backup).sync(
            state,
            choice,
            conflict,
            onProgress
        )
        val update = prefs.edit()
        when (result) {
            is DriveSyncResult.Synced -> update.putString(ANCHOR, result.state.anchorId)
                .putString(REVISION, result.state.revision).putString(DIGEST, result.state.digest)
                .putString(DRIVE_SYNC_STATUS, "synced")
            is DriveSyncResult.Conflict -> update.putString(DRIVE_SYNC_STATUS, "conflict")
            DriveSyncResult.LocalChanged -> update.putString(DRIVE_SYNC_STATUS, "retry")
        }
        check(update.commit()) { "Could not save Drive sync progress." }
        result
    }
}

suspend fun scheduleDriveSync(context: Context) {
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        DRIVE_SYNC_WORK, ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<DriveSyncWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
    ).await()
}

suspend fun stopDriveSync(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(DRIVE_SYNC_WORK).await()
    withContext(Dispatchers.IO) {
        syncLock.withLock {
            check(driveSyncPreferences(context).edit().clear().commit()) { "Could not clear Drive sync progress." }
        }
    }
}

@HiltWorker
class DriveSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val backup: WorkoutBackup
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = driveSyncPreferences(context)
        try {
            setProgress(
                workDataOf(
                    DRIVE_SYNC_PROGRESS_STAGE to DriveSyncStage.Checking.name,
                    DRIVE_SYNC_PROGRESS_PERCENT to 0
                )
            )
            val authorization = authorizeDriveBackup(context)
            val token = authorization.accessToken
            if (authorization.hasResolution() || token.isNullOrBlank() || DRIVE_BACKUP_SCOPE !in authorization.grantedScopes) {
                prefs.edit().putString(DRIVE_SYNC_STATUS, "reconnect").apply()
                return Result.failure()
            }
            return when (runDriveSync(
                context, token, backup, DriveSyncChoice.Automatic, background = true,
                onProgress = { progress ->
                    setProgressAsync(
                        workDataOf(
                            DRIVE_SYNC_PROGRESS_STAGE to progress.stage.name,
                            DRIVE_SYNC_PROGRESS_PERCENT to progress.percent
                        )
                    )
                })) {
                DriveSyncResult.LocalChanged -> Result.retry()
                is DriveSyncResult.Conflict -> Result.success()
                is DriveSyncResult.Synced -> {
                    setProgress(
                        workDataOf(
                            DRIVE_SYNC_PROGRESS_STAGE to DriveSyncStage.Complete.name,
                            DRIVE_SYNC_PROGRESS_PERCENT to 100
                        )
                    )
                    kotlinx.coroutines.delay(650)
                    Result.success()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: DriveHttpException) {
            val retry = failure.status == 429 || failure.status >= 500
            prefs.edit().putString(DRIVE_SYNC_STATUS, if (retry) "retry" else "reconnect").apply()
            return if (retry) Result.retry() else Result.failure()
        } catch (_: IOException) {
            prefs.edit().putString(DRIVE_SYNC_STATUS, "retry").apply()
            return Result.retry()
        } catch (_: Exception) {
            prefs.edit().putString(DRIVE_SYNC_STATUS, "reconnect").apply()
            return Result.failure()
        }
    }
}
