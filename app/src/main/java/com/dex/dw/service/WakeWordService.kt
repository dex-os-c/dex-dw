package com.dex.dw.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.BatteryManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dex.dw.R
import com.dex.dw.assistant.Assistant
import com.dex.dw.assistant.VoiceInput
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.StorageService

/** Offline "Hey Dex": listens for the wake phrase, then for one command. The wake phrase is matched offline; the command uses Android speech recognition. */
class WakeWordService : Service() {

    private val scope = MainScope()
    private val handler = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var speech: WakeMic? = null
    private var lowBattery = false
    private var waiting = false

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val percent = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, scale) * 100 / scale
            val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            // Resume a little higher than the pause point so it does not flicker.
            val low = !charging && percent < if (lowBattery) 22 else 20
            if (low == lowBattery) return
            lowBattery = low
            if (waiting) listenForWake()
        }
    }
    private var recognizer: Recognizer? = null
    private var tts: TextToSpeech? = null
    private var session = 0
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).build()
    }
    private val beep by lazy { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }
    private var loading = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification("Say \"Hey Dex\""),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        }.isSuccess
        if (!ok) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (model == null && !loading) {
            loading = true
            tts = TextToSpeech(this) {}
            ContextCompat.registerReceiver(
                this, battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            StorageService.unpack(this, "model-en-us", "model", { loaded: Model ->
                model = loaded
                listenForWake()
            }, { _ -> stopSelf() })
        }
        return START_NOT_STICKY
    }

    private fun listenForWake() {
        waiting = true
        audio.abandonAudioFocusRequest(focus)
        if (lowBattery) {
            stopListening()
            show("Paused: battery below 20%")
            return
        }
        show("Say \"Hey Dex\"")
        listen("""["hey dex", "hey decks", "hey deck", "dex stop", "decks stop", "deck stop", "[unk]"]""") { heard ->
            if (heard.endsWith("stop")) {
                Assistant.stop()
                tts?.stop()
                false
            } else if ("hey de" in heard) {
                audio.requestAudioFocus(focus) // pauses the video or song while you speak
                stopListening()
                // A short beep is much quicker than speaking before listening.
                beep.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
                handler.postDelayed({ listenForCommand() }, 180)
                true
            } else false
        }
    }

    private fun listenForCommand() {
        waiting = false
        stopListening()
        show("Listening for a command")
        VoiceInput.listen(this) { heard ->
            if (heard == null) {
                listenForWake()
            } else scope.launch {
                listenForStop()
                val reply = Assistant(applicationContext).handle(heard)
                stopListening()
                say(reply ?: "Set a Gemini key for that") {
                    // Keep the conversation open when Dex asked something.
                    if (reply?.trimEnd()?.endsWith("?") == true) listenForCommand() else listenForWake()
                }
            }
        }
    }

    /** Keeps the microphone open for "Dex stop" while a task runs. */
    private fun listenForStop() {
        show("Working. Say \"Dex stop\"")
        listen("""["dex stop", "decks stop", "deck stop", "[unk]"]""") { heard ->
            if (heard.endsWith("stop")) Assistant.stop()
            false
        }
    }

    /** onHeard returns true once it has taken over, which ends this listening session. */
    private fun listen(grammar: String, onHeard: (String) -> Boolean) {
        stopListening()
        val loaded = model ?: return
        val mine = session
        runCatching {
            val rec = Recognizer(loaded, 16000f, grammar)
            recognizer = rec
            speech = WakeMic(rec, { hypothesis ->
                handler.post {
                    if (mine != session) return@post
                    val text = JSONObject(hypothesis).optString("text")
                    if (onHeard(text) && mine == session) stopListening()
                }
            }, { handler.post { if (mine == session) stopSelf() } }, { audio.isMusicActive })
        }.onFailure { stopSelf() }
    }

    private fun stopListening() {
        session++
        speech?.stop()
        speech = null
        recognizer?.close()
        recognizer = null
    }

    private fun after(ms: Long, block: () -> Unit) {
        stopListening()
        handler.postDelayed(block, ms)
    }

    /** The microphone opens again only after Dex has finished speaking, so it cannot hear itself. */
    private fun say(text: String, then: () -> Unit) {
        var finished = false
        fun finish() {
            if (finished) return
            finished = true
            then()
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { handler.postDelayed(::finish, 300) }
            @Deprecated("Required by the platform class")
            override fun onError(utteranceId: String?) { handler.post(::finish) }
        })
        if (tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dex") != TextToSpeech.SUCCESS) finish()
        // Safety net for speech engines that never report back.
        else handler.postDelayed(::finish, 3000L + text.length * 100L)
    }

    private fun notification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, DexNotificationChannels.WAKE)
            .setSmallIcon(R.drawable.ic_notification_dex)
            .setContentTitle("Mr. Dex")
            .setContentText(text)
            .setOngoing(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun show(text: String) {
        getSystemService(android.app.NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(text))
    }

    override fun onDestroy() {
        if (loading) unregisterReceiver(battery)
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        VoiceInput.close()
        stopListening()
        model?.close()
        audio.abandonAudioFocusRequest(focus)
        tts?.shutdown()
        beep.release()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.dex.dw.STOP_WAKE"
        private const val NOTIFICATION_ID = 4201

        /** Must be called while the app is on screen (Android 14+ microphone rule). */
        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
