package com.setly.fitness

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

internal class PlayUpdatePrompt(
    private val activity: ComponentActivity,
    savedState: Bundle?
) : DefaultLifecycleObserver {
    private val manager = AppUpdateManagerFactory.create(activity)
    private val options = AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()
    private var available by mutableStateOf<AppUpdateInfo?>(null)
    private var ready by mutableStateOf(false)
    private var restarting by mutableStateOf(false)
    private var dismissedVersion = savedState?.getInt("dismissedVersion", -1) ?: -1
    private var postponedRestart = savedState?.getBoolean("postponedRestart") ?: false
    private var generation = 0

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { refresh() }

    private val listener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED) {
            generation++
            available = null
            ready = !postponedRestart
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        manager.registerListener(listener)
    }

    override fun onResume(owner: LifecycleOwner) {
        postponedRestart = false
        refresh()
    }

    override fun onStop(owner: LifecycleOwner) {
        generation++
        manager.unregisterListener(listener)
    }

    fun saveState() = Bundle().apply {
        putInt("dismissedVersion", dismissedVersion)
        putBoolean("postponedRestart", postponedRestart)
    }

    private fun refresh() {
        val request = ++generation
        manager.appUpdateInfo.addOnCompleteListener(activity) { task ->
            if (request != generation) return@addOnCompleteListener
            val info = if (task.isSuccessful) task.result else null
            ready = info?.installStatus() == InstallStatus.DOWNLOADED && !postponedRestart
            available = info?.takeIf {
                it.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                    it.isUpdateTypeAllowed(options) &&
                    it.availableVersionCode() != dismissedVersion
            }
        }
    }

    private fun dismiss(info: AppUpdateInfo) {
        dismissedVersion = info.availableVersionCode()
        available = null
    }

    private fun start(info: AppUpdateInfo) {
        dismiss(info)
        manager.startUpdateFlowForResult(info, launcher, options)
    }

    private fun restart() {
        restarting = true
        manager.completeUpdate().addOnFailureListener(activity) {
            restarting = false
            Toast.makeText(activity, R.string.update_restart_error, Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    fun Dialog() {
        val update = available
        when {
            ready -> {
                val later = { postponedRestart = true; ready = false }
                AlertDialog(
                    onDismissRequest = { if (!restarting) later() },
                    title = { Text(stringResource(R.string.update_ready_title)) },
                    text = { Text(stringResource(R.string.update_ready_message)) },
                    confirmButton = {
                        TextButton(onClick = ::restart, enabled = !restarting) {
                            Text(stringResource(R.string.update_restart))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = later, enabled = !restarting) {
                            Text(stringResource(R.string.update_later))
                        }
                    }
                )
            }
            update != null -> AlertDialog(
                onDismissRequest = { dismiss(update) },
                title = { Text(stringResource(R.string.update_available_title)) },
                text = { Text(stringResource(R.string.update_available_message)) },
                confirmButton = {
                    TextButton(onClick = { start(update) }) { Text(stringResource(R.string.update_start)) }
                },
                dismissButton = {
                    TextButton(onClick = { dismiss(update) }) { Text(stringResource(R.string.update_later)) }
                }
            )
        }
    }
}
