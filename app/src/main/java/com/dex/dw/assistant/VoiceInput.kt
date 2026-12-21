package com.dex.dw.assistant

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.dex.dw.service.DexMonitorService
import kotlin.math.cos
import kotlin.math.sin

/** Speech to text without Google's dialog, with Dex's own orb drawn over any screen. Main thread only. */
object VoiceInput {
    private var recognizer: SpeechRecognizer? = null
    private var orb: OrbView? = null

    fun listen(context: Context, onResult: (String?) -> Unit) {
        close()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return onResult(null)
        show()
        val speech = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        recognizer = speech
        fun finish(text: String?) {
            if (recognizer !== speech) return
            close()
            onResult(text)
        }
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onRmsChanged(rmsdB: Float) {
                orb?.level = (rmsdB / 10f).coerceIn(0f, 1f)
            }
            override fun onResults(results: Bundle?) =
                finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            override fun onError(error: Int) = finish(null)
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        speech.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
        )
    }

    fun close() {
        recognizer?.destroy()
        recognizer = null
        orb?.let { view -> runCatching { view.context.getSystemService(WindowManager::class.java).removeView(view) } }
        orb = null
    }

    private fun show() {
        val service = DexMonitorService.instance ?: return
        val size = (200 * service.resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL }
        val view = OrbView(service)
        runCatching {
            service.getSystemService(WindowManager::class.java).addView(view, params)
            orb = view
        }
    }

    /** Three glowing blobs that orbit each other and swell with the voice. */
    private class OrbView(context: Context) : View(context) {
        var level = 0f
        private var smooth = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val colors = intArrayOf(0xFF4DF0C0.toInt(), 0xFF5AA8FF.toInt(), 0xFFC86BFF.toInt())

        override fun onDraw(canvas: Canvas) {
            smooth += (level - smooth) * 0.2f
            val t = (System.currentTimeMillis() % 100_000) / 450f
            val base = width * 0.2f
            for ((i, color) in colors.withIndex()) {
                val a = t + i * 2.094f
                val x = width / 2f + cos(a) * base * (0.3f + smooth * 0.5f)
                val y = height / 2f + sin(a * 1.3f) * base * (0.3f + smooth * 0.5f)
                val r = base * (1.1f + smooth * 0.7f + 0.1f * sin(t * 2 + i))
                paint.shader = RadialGradient(x, y, r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, r, paint)
            }
            postInvalidateOnAnimation()
        }
    }
}
