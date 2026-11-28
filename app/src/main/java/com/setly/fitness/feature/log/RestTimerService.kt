package com.setly.fitness.feature.log

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.setly.fitness.MainActivity
import com.setly.fitness.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class RestTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "Rest timer", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == cancelAction) {
            RestTimerSession.countdown.value = RestCountdown()
            stopSelf()
            return START_NOT_STICKY
        }
        val current = RestTimerSession.countdown.value
        val serviceType = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, notificationId, notification(current.deadline), serviceType)
        watchCountdown()
        return START_NOT_STICKY
    }

    private var watching = false

    private fun watchCountdown() {
        if (watching) return
        watching = true
        scope.launch {
            RestTimerSession.countdown.collectLatest { timer ->
                if (timer.deadline == 0L) {
                    stopSelf()
                    return@collectLatest
                }
                val remaining = (timer.deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
                val lock = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Setly:RestTimer")
                lock.acquire(remaining + 2000)
                try {
                    delay(remaining)
                    if (RestTimerSession.countdown.value == timer) {
                        alert(timer.settings)
                        if (RestTimerSession.countdown.value == timer) {
                            RestTimerSession.countdown.value = RestCountdown(completed = true)
                        }
                    }
                } finally {
                    if (lock.isHeld) lock.release()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun alert(options: RestTimerSettings) {
        if (options.vibrate) {
            val vibrator = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else getSystemService(Vibrator::class.java)
            if (vibrator.hasVibrator()) {
                val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                when {
                    Build.VERSION.SDK_INT >= 33 -> vibrator.vibrate(
                        VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE),
                        VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
                    )
                    Build.VERSION.SDK_INT >= 26 -> vibrator.vibrate(
                        VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE), alarm
                    )
                    else -> vibrator.vibrate(500, alarm)
                }
            }
        }
        if (options.sound && options.volume > 0) {
            val tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, options.volume) }.getOrNull()
            if (tone != null) {
                try {
                    if (tone.startTone(ToneGenerator.TONE_PROP_ACK, 700)) delay(750)
                } finally {
                    tone.release()
                }
            }
        }
    }

    private fun notification(deadline: Long): android.app.Notification {
        val open = PendingIntent.getActivity(this, notificationId,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        val cancel = PendingIntent.getService(this, notificationId,
            Intent(this, RestTimerService::class.java).setAction(cancelAction), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_workout_timer)
            .setContentTitle("Rest timer")
            .setWhen(System.currentTimeMillis() + (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(R.drawable.ic_workout_timer, "Cancel", cancel)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val channel = "rest_timer"
        const val notificationId = 311
        const val cancelAction = "com.setly.fitness.action.CANCEL_REST_TIMER"
    }
}
