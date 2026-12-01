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
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

const val DRIVE_BACKUP_WORK = "setly-daily-drive-backup"
const val DRIVE_BACKUP_STATUS = "status"
fun driveBackupPreferences(context: Context) =
    context.getSharedPreferences("setly_drive_backup", Context.MODE_PRIVATE)

private fun recordDriveBackupStatus(context: Context, status: String) {
    driveBackupPreferences(context).edit().putString(DRIVE_BACKUP_STATUS, status).apply()
}

private const val FILE_ID = "drive-file-id"

suspend fun authorizeDriveBackup(context: Context): AuthorizationResult =
    suspendCancellableCoroutine { continuation ->
    val request = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(DRIVE_BACKUP_SCOPE))).build()
    Identity.getAuthorizationClient(context).authorize(request).addOnCompleteListener { task ->
        if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Authorization failed"))
    }
}

suspend fun scheduleDriveBackup(context: Context, fileId: String) {
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        DRIVE_BACKUP_WORK,
        ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
        PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(FILE_ID to fileId))
            .build()
    ).await()
    recordDriveBackupStatus(context, Instant.now().toString())
}

@HiltWorker
class DriveBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val backup: WorkoutBackup
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val fileId = inputData.getString(FILE_ID) ?: return Result.failure()
        try {
            val authorization = authorizeDriveBackup(applicationContext)
            val token = authorization.accessToken
            if (authorization.hasResolution() || token.isNullOrBlank() || DRIVE_BACKUP_SCOPE !in authorization.grantedScopes) {
                recordDriveBackupStatus(applicationContext, "reconnect")
                return Result.failure()
            }
            withContext(Dispatchers.IO) {
                DriveWorkoutBackup(token).rotateDaily(backup, fileId, java.time.LocalDate.now(java.time.ZoneOffset.UTC))
            }
            recordDriveBackupStatus(applicationContext, Instant.now().toString())
            return Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: DriveHttpException) {
            val transient = failure.status == 429 || failure.status >= 500
            recordDriveBackupStatus(applicationContext, if (transient) "retry" else "reconnect")
            return if (transient) Result.retry() else Result.failure()
        } catch (_: IOException) {
            recordDriveBackupStatus(applicationContext, "retry")
            return Result.retry()
        } catch (_: Exception) {
            recordDriveBackupStatus(applicationContext, "reconnect")
            return Result.failure()
        }
    }
}
