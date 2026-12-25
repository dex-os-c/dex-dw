package com.dex.dw.service

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import org.vosk.Recognizer
import kotlin.concurrent.thread
import kotlin.math.abs

/** Reads the mic and hands audio to Vosk only while the gate hears something. */
@SuppressLint("MissingPermission")
class WakeMic(
    private val recognizer: Recognizer,
    private val onResult: (String) -> Unit,
    private val onError: () -> Unit,
    private val mediaPlaying: () -> Boolean
) {
    private val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000,
        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 32000
    )
    @Volatile private var running = true
    private val worker: Thread

    init {
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("microphone unavailable")
        }
        // Removes the phone's own speaker sound from the mic, where the hardware can.
        if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(record.audioSessionId)?.enabled = true
        record.startRecording()
        worker = thread { loop() }
    }

    private fun loop() {
        val gate = SpeechGate()
        // The last half second, so the start of "Hey" is not cut off.
        val before = ArrayDeque<ShortArray>()
        var feeding = false
        while (running) {
            val frame = ShortArray(1600)
            val n = record.read(frame, 0, frame.size)
            if (n <= 0) {
                if (running) onError()
                return
            }
            var sum = 0L
            for (i in 0 until n) sum += abs(frame[i].toInt())
            val loud = gate.open(sum.toFloat() / n)
            // Music raises the noise floor above a voice, so listen to everything while it plays.
            if (loud || mediaPlaying()) {
                if (!feeding) before.forEach { feed(it, it.size) }
                before.clear()
                feeding = true
                feed(frame, n)
            } else {
                if (feeding) onResult(recognizer.finalResult)
                feeding = false
                before.addLast(frame.copyOf(n))
                if (before.size > 5) before.removeFirst()
            }
        }
    }

    private fun feed(audio: ShortArray, size: Int) {
        if (recognizer.acceptWaveForm(audio, size)) onResult(recognizer.result)
        else if (mediaPlaying()) {
            // With music there may be no pause, so act on the partial result.
            val heard = recognizer.partialResult
            if ("hey de" in heard || "stop" in heard) {
                onResult(heard.replace("\"partial\"", "\"text\""))
                recognizer.reset()
            }
        }
    }

    fun stop() {
        running = false
        runCatching { record.stop() }
        worker.join()
        record.release()
    }
}
