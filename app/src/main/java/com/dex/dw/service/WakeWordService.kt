package com.dex.dw.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.dex.dw.R
import com.dex.dw.assistant.AssistantEngine
import com.dex.dw.assistant.SpokenText
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

/** Offline "Hey Dex": listens for the wake phrase, then for one command. Audio never leaves the phone. */
class WakeWordService : Service() {

    private val scope = MainScope()
    private val handler = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var speech: SpeechService? = null
    private var recognizer: Recognizer? = null
    private var tts: TextToSpeech? = null
    private var session = 0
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
            StorageService.unpack(this, "model-en-us", "model", { loaded: Model ->
                model = loaded
                listenForWake()
            }, { _ -> stopSelf() })
        }
        return START_NOT_STICKY
    }

    private fun listenForWake() {
        show("Say \"Hey Dex\"")
        listen("""["hey dex", "hey decks", "hey deck", "[unk]"]""", 0) { heard ->
            if (heard.startsWith("hey de")) {
                say("Yes boss")
                after(1200) { listenForCommand() }
                true
            } else false
        }
    }

    private fun listenForCommand() {
        show("Listening for a command")
        listen(null, 8000) { heard ->
            if (heard.isBlank()) return@listen false
            stopListening()
            scope.launch {
                val reply = AssistantEngine(applicationContext).run(SpokenText.normalize(heard))
                say(reply ?: "I can't do that yet")
                after(2500) { listenForWake() }
            }
            true
        }
    }

    /** onHeard returns true once it has taken over, which ends this listening session. */
    private fun listen(grammar: String?, timeoutMs: Int, onHeard: (String) -> Boolean) {
        stopListening()
        val loaded = model ?: return
        val mine = session
        val listener = object : RecognitionListener {
            override fun onPartialResult(hypothesis: String?) = Unit
            override fun onResult(hypothesis: String?) {
                if (mine != session || hypothesis == null) return
                val text = JSONObject(hypothesis).optString("text")
                if (onHeard(text) && mine == session) stopListening()
            }
            override fun onFinalResult(hypothesis: String?) = Unit
            override fun onError(exception: Exception?) {
                if (mine == session) stopSelf()
            }
            override fun onTimeout() {
                if (mine == session) listenForWake()
            }
        }
        runCatching {
            val rec = if (grammar == null) Recognizer(loaded, 16000f) else Recognizer(loaded, 16000f, grammar)
            recognizer = rec
            speech = SpeechService(rec, 16000f).also {
                if (timeoutMs > 0) it.startListening(listener, timeoutMs) else it.startListening(listener)
            }
        }.onFailure { stopSelf() }
    }

    private fun stopListening() {
        session++
        speech?.stop()
        speech?.shutdown()
        speech = null
        recognizer?.close()
        recognizer = null
    }

    private fun after(ms: Long, block: () -> Unit) {
        stopListening()
        handler.postDelayed(block, ms)
    }

    private fun say(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dex")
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
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        stopListening()
        model?.close()
        tts?.shutdown()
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
