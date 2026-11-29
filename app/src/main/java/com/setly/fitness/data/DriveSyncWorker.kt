package com.setly.fitness.data

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import com.setly.fitness.WorkoutStore
import com.setly.fitness.data.settings.DataStoreSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

internal const val DRIVE_SYNC_WORK = "setly-continuous-drive-sync"
internal const val DRIVE_SYNC_STATUS = "sync-status"
private const val ANCHOR = "anchor"
private const val REVISION = "revision"
private const val DIGEST = "digest"
private val syncLock = Mutex()

internal fun driveSyncPreferences(context: Context) =
    context.getSharedPreferences("setly_drive_sync", Context.MODE_PRIVATE)

internal suspend fun runDriveSync(
    context: Context, token: String, backup: WorkoutBackup, choice: DriveSyncChoice,
    conflict: DriveSyncResult.Conflict? = null, background: Boolean = false
): DriveSyncResult = withContext(Dispatchers.IO) {
    syncLock.withLock {
        val prefs = driveSyncPreferences(context)
        val anchor = prefs.getString(ANCHOR, null)
        if (background && anchor == null) return@withLock DriveSyncResult.LocalChanged
        val state = DriveSyncState(anchor, prefs.getString(REVISION, null), prefs.getString(DIGEST, null))
        val result = DriveWorkoutSync(DriveWorkoutBackup(token), backup).sync(state, choice, conflict)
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

internal suspend fun scheduleDriveSync(context: Context) {
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        DRIVE_SYNC_WORK, ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<DriveSyncWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
    ).await()
}

internal suspend fun stopDriveSync(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(DRIVE_SYNC_WORK).await()
    withContext(Dispatchers.IO) {
        syncLock.withLock {
            check(driveSyncPreferences(context).edit().clear().commit()) { "Could not clear Drive sync progress." }
        }
    }
}

class DriveSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = driveSyncPreferences(context)
        try {
            val authorization = authorizeDriveBackup(context)
            val token = authorization.accessToken
            if (authorization.hasResolution() || token.isNullOrBlank() || DRIVE_BACKUP_SCOPE !in authorization.grantedScopes) {
                prefs.edit().putString(DRIVE_SYNC_STATUS, "reconnect").apply()
                return Result.failure()
            }
            val backup = WorkoutBackup(WorkoutStore.database(context as Application), DataStoreSettingsRepository(context))
            return when (runDriveSync(context, token, backup, DriveSyncChoice.Automatic, background = true)) {
                DriveSyncResult.LocalChanged -> Result.retry()
                else -> Result.success()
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
