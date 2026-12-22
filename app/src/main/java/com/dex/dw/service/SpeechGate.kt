package com.dex.dw.service

/** Cheap loudness check that decides when the speech model is worth running. */
class SpeechGate(private val hangover: Int = 10) {
    private var floor = 200f
    private var left = 0

    /** [level] is the mean amplitude of one 100 ms frame. */
    fun open(level: Float): Boolean {
        val loud = level > maxOf(floor * 2.5f, 300f)
        // Follow quiet rooms quickly and steady noise (fan, traffic) slowly.
        floor += (level - floor) * if (loud) 0.005f else 0.05f
        if (loud) left = hangover else if (left > 0) left--
        return left > 0
    }
}
