package com.dex.dw.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.provider.AlarmClock
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import com.dex.dw.service.DexMonitorService
import kotlinx.coroutines.delay

class AssistantEngine(private val context: Context) {

    /** Returns what happened, or null if this is not a phone command. */
    suspend fun run(command: String): String? {
        val steps = CommandParser.parse(command) ?: return null
        for ((i, step) in steps.withIndex()) {
            if (i > 0) settle()
            val error = execute(step)
            if (error != null) {
                // An unknown single "open X" may be an in-app request; let the chat handle it.
                return if (steps.size == 1 && step is Step.Open) null else if (steps.size == 1) error else "Stopped at step ${i + 1}: $error"
            }
        }
        return "Done, boss."
    }

    /** Null on success, otherwise the reason. */
    private suspend fun execute(step: Step): String? {
        val service = DexMonitorService.instance
        val needService = "turn on Dex DW App Guard in Accessibility settings first."
        return when (step) {
            is Step.Open -> {
                val intent = findApp(step.app) ?: return "I could not find ${step.app}."
                start(intent)
            }
            is Step.Settings -> start(Intent(settingsAction(step.page)))
            is Step.Dial -> withNumber(step.number) { number ->
                val direct = granted(Manifest.permission.CALL_PHONE)
                val uri = Uri.fromParts("tel", number, null)
                // A direct call needs a yes; without the card, the dialer is the confirmation.
                if (direct && service != null) {
                    if (service.confirm("Call ${step.number}?")) call(uri) else "call cancelled."
                } else start(Intent(Intent.ACTION_DIAL, uri))
            }
            is Step.Sms -> withNumber(step.number) { number ->
                start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).putExtra("sms_body", step.body))
            }
            is Step.Toggle -> if (service == null) needService else toggle(service, step.label, step.on)
            is Step.Switch -> if (service == null) needService else {
                start(Intent(settingsAction(step.page)).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    ?: run {
                        waitFor { service.switchState(if (step.page == "wifi") "wi-fi" else step.page) != null }
                        val label = if (step.page == "wifi") "wi-fi" else step.page
                        toggle(service, label, step.on)
                    }
            }
            is Step.Sim -> {
                prefs().edit().putInt("sim", step.slot).apply()
                null
            }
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
                    .putExtra(AlarmClock.EXTRA_MESSAGE, step.label)
            )
            is Step.Alarm -> start(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, step.hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, step.minute)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            )
            is Step.Tap -> if (service == null) needService
                else if (step.label.startsWith("#")) {
                    if (step.label.drop(1).toIntOrNull()?.let(service::tapAt) == true) null
                    else "item ${step.label} is gone."
                } else if (service.tap(step.label)) null else "nothing called ${step.label} to tap."
            is Step.Type -> if (service == null) needService
                else if (service.type(step.text)) null else "no focused text box."
            is Step.Scroll -> if (service == null) needService
                else if (service.scroll(step.down)) null else "nothing to scroll."
            is Step.Global -> if (step.key == "wait") {
                delay(2000)
                null
            } else if (service == null) needService
                else if (service.global(step.key)) null else "Android refused that action."
        }
    }

    suspend fun settle() {
        DexMonitorService.instance?.settle() ?: delay(800)
    }

    /** Polls every 150 ms for up to 3 seconds. */
    private suspend fun waitFor(ready: () -> Boolean) {
        repeat(20) {
            delay(150)
            if (ready()) return
        }
    }

    private fun prefs() = context.getSharedPreferences("dex_assistant", Context.MODE_PRIVATE)

    /** Flips the switch beside [label], then checks that it really changed. */
    private suspend fun toggle(service: DexMonitorService, label: String, on: Boolean): String? {
        val before = service.switchState(label) ?: return "I found no $label switch on this screen."
        if (before == on) return null
        if (!service.clickSwitch(label)) return "Android would not let me press the $label switch."
        waitFor { service.switchState(label) == on }
        return if (service.switchState(label) == !on) "the $label switch did not change." else null
    }

    /** Names the SIM so dual-SIM phones do not stop at the chooser. */
    private fun call(uri: Uri): String? {
        if (!granted(Manifest.permission.READ_PHONE_STATE)) return start(Intent(Intent.ACTION_CALL, uri))
        return runCatching {
            val telecom = context.getSystemService(TelecomManager::class.java)
            val sims = telecom.callCapablePhoneAccounts
            val sim = sims.getOrNull(prefs().getInt("sim", 0)) ?: sims.firstOrNull()
            val extras = Bundle()
            if (sim != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sim)
            telecom.placeCall(uri, extras)
        }.exceptionOrNull()?.let { "the call could not be placed." }
    }

    private fun granted(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun start(intent: Intent): String? = runCatching {
        val from = DexMonitorService.instance ?: context
        from.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.exceptionOrNull()?.let { "no app could handle that." }

    /** Runs [action] with a phone number, looking the contact up if [who] is a name. */
    private suspend fun withNumber(who: String, action: suspend (String) -> String?): String? {
        if (who.all { it.isDigit() || it in "+ -" }) return action(who)
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return "Allow contacts first: open Mr. Dex and type the command there."
        }
        val found = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            Uri.withAppendedPath(Phone.CONTENT_FILTER_URI, Uri.encode(who)),
            arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER),
            null, null,
            "${Phone.IS_SUPER_PRIMARY} DESC"
        )?.use { while (it.moveToNext()) found += it.getString(0) to it.getString(1) }
        val exact = found.filter { it.first.equals(who, ignoreCase = true) }
        val matches = exact.ifEmpty { found }
        val names = matches.map { it.first }.distinct()
        return when (names.size) {
            0 -> "I found no contact called $who."
            1 -> action(matches.first().second)
            else -> "Which one? ${names.take(4).joinToString()}."
        }
    }

    private fun findApp(name: String): Intent? {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val now = System.currentTimeMillis()
        if (now - appsAt > 60_000) {
            apps = pm.queryIntentActivities(main, 0)
                .map { it.loadLabel(pm).toString().lowercase().replace(" ", "") to it.activityInfo.packageName }
            appsAt = now
        }
        val q = name.lowercase().replace(" ", "")
        val hit = apps.firstOrNull { it.first == q }
            ?: apps.filter { q.length >= 3 && it.first.startsWith(q) }.singleOrNull()
            ?: apps.filter { q.length >= 4 && it.first.contains(q) }.singleOrNull()
            ?: return null
        return pm.getLaunchIntentForPackage(hit.second)
    }

    private fun settingsAction(page: String) = when (page) {
        "hotspot" -> "android.settings.TETHER_SETTINGS"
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

    private companion object {
        var apps = emptyList<Pair<String, String>>()
        var appsAt = 0L
    }
}
