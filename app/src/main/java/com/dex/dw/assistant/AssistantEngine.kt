package com.dex.dw.assistant

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import com.dex.dw.service.DexMonitorService
import kotlinx.coroutines.delay

class AssistantEngine(private val context: Context) {

    /** Returns what happened, or null if this is not a phone command. */
    suspend fun run(command: String): String? {
        val steps = CommandParser.parse(command) ?: return null
        for ((i, step) in steps.withIndex()) {
            if (i > 0) delay(1500) // let the previous screen load
            val error = execute(step)
            if (error != null) {
                // An unknown single "open X" may be an in-app request; let the chat handle it.
                return if (steps.size == 1 && step is Step.Open) null else "Stopped at step ${i + 1}: $error"
            }
        }
        return "Done, boss."
    }

    /** Null on success, otherwise the reason. */
    private fun execute(step: Step): String? {
        val service = DexMonitorService.instance
        val needService = "turn on Dex DW App Guard in Accessibility settings first."
        return when (step) {
            is Step.Open -> {
                val intent = findApp(step.app) ?: return "I could not find ${step.app}."
                start(intent)
            }
            is Step.Settings -> start(Intent(settingsAction(step.page)))
            is Step.Dial -> start(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", step.number, null)))
            is Step.Sms -> start(
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", step.number, null))
                    .putExtra("sms_body", step.body)
            )
            is Step.Web -> start(Intent(Intent.ACTION_VIEW, Uri.parse(step.url)))
            is Step.Torch -> runCatching {
                val cameras = context.getSystemService(CameraManager::class.java)
                val id = cameras.cameraIdList.first {
                    cameras.getCameraCharacteristics(it)
                        .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                cameras.setTorchMode(id, step.on)
            }.exceptionOrNull()?.let { "the torch is not available." }
            is Step.Volume -> {
                context.getSystemService(AudioManager::class.java).adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (step.up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                null
            }
            is Step.Timer -> start(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, step.minutes * 60)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            )
            is Step.Tap -> if (service == null) needService
                else if (service.tap(step.label)) null else "nothing called ${step.label} to tap."
            is Step.Type -> if (service == null) needService
                else if (service.type(step.text)) null else "no focused text box."
            is Step.Scroll -> if (service == null) needService
                else if (service.scroll(step.down)) null else "nothing to scroll."
            is Step.Global -> if (service == null) needService
                else if (service.global(step.key)) null else "Android refused that action."
        }
    }

    private fun start(intent: Intent): String? = runCatching {
        val from = DexMonitorService.instance ?: context
        from.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.exceptionOrNull()?.let { "no app could handle that." }

    private fun findApp(name: String): Intent? {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
            .map { it.loadLabel(pm).toString().lowercase().replace(" ", "") to it.activityInfo.packageName }
        val q = name.lowercase().replace(" ", "")
        val hit = apps.firstOrNull { it.first == q }
            ?: apps.filter { q.length >= 3 && it.first.startsWith(q) }.singleOrNull()
            ?: return null
        return pm.getLaunchIntentForPackage(hit.second)
    }

    private fun settingsAction(page: String) = when (page) {
        "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
        "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "display" -> Settings.ACTION_DISPLAY_SETTINGS
        "sound" -> Settings.ACTION_SOUND_SETTINGS
        "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
        "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
        "notification" -> Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
        "app" -> Settings.ACTION_APPLICATION_SETTINGS
        else -> Settings.ACTION_SETTINGS
    }
}
