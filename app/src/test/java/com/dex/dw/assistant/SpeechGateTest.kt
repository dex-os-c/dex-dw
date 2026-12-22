package com.dex.dw.assistant

import com.dex.dw.service.SpeechGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechGateTest {
    @Test fun opensForSpeechAndClosesInSilence() {
        val gate = SpeechGate(hangover = 3)
        assertFalse(gate.open(100f))
        assertTrue(gate.open(3000f))
        assertTrue(gate.open(100f))
        assertTrue(gate.open(100f))
        assertFalse(gate.open(100f))
    }
}
