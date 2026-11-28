package com.setly.fitness.feature.log

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.setly.fitness.MainActivity
import com.setly.fitness.R
import com.setly.fitness.domain.WorkoutTiming

internal const val openWorkoutTimerAction = "com.setly.fitness.action.OPEN_WORKOUT_TIMER"

internal class WorkoutTimerNotifications(private val activity: ComponentActivity) {
    private val manager = NotificationManagerCompat.from(activity)

    @SuppressLint("MissingPermission")
    fun update(timing: WorkoutTiming?) {
        if (timing == null || !hasPermission() || !manager.areNotificationsEnabled()) {
            manager.cancel(notificationId)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Workout timer", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            activity,
            notificationId,
            Intent(activity, MainActivity::class.java).setAction(openWorkoutTimerAction)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(activity, channelId)
            .setSmallIcon(R.drawable.ic_workout_timer)
            .setContentTitle("Workout in progress")
            .setContentText("Tap to open the timer")
            .setContentIntent(open)
            .setWhen(timing.start.toEpochMilli())
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            manager.notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission may be revoked between the check and posting.
        }
    }

    fun requestPermission(launcher: ActivityResultLauncher<String>, rest: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || hasPermission()) return
        val title = if (rest) "Rest timer notifications" else "Workout timer notifications"
        val permission = Manifest.permission.POST_NOTIFICATIONS
        val preferences = activity.getPreferences(Context.MODE_PRIVATE)
        val launch = {
            preferences.edit { putBoolean(permission, true) }
            launcher.launch(permission)
        }
        when {
            activity.shouldShowRequestPermissionRationale(permission) -> AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage(if (rest) "Show the countdown and cancel it from the notification shade."
                    else "Show elapsed time and reopen timer controls from the notification shade.")
                .setPositiveButton("Allow") { _, _ -> launch() }
                .setNegativeButton("Not now", null)
                .show()
            preferences.getBoolean(permission, false) -> AlertDialog.Builder(activity)
                .setTitle(title)
                .setMessage("You can turn on notifications for Setly in Android settings.")
                .setPositiveButton("Settings") { _, _ ->
                    activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))
                }
                .setNegativeButton("Not now", null)
                .show()
            else -> launch()
        }
    }

    private fun hasPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private companion object {
        const val channelId = "workout_timer"
        const val notificationId = 310
    }
}
