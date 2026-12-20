package com.dex.dw.data

import com.dex.dw.data.local.DexPreferencesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DexPreferencesCodecTest {

    @Test
    fun `encode and decode long map roundtrips cleanly`() {
        val original = mapOf(
            "com.example.a" to 1700000000000L,
            "com.example.b" to 1700000060000L
        )
        val encoded = DexPreferencesRepository.encodeLongMap(original)
        val decoded = DexPreferencesRepository.decodeLongMap(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `decode ignores empty and malformed entries safely`() {
        assertTrue(DexPreferencesRepository.decodeLongMap(null).isEmpty())
        assertTrue(DexPreferencesRepository.decodeLongMap("").isEmpty())
        val parsed = DexPreferencesRepository.decodeLongMap("bad;noeq=abc;=123;com.ok=42")
        assertEquals(mapOf("com.ok" to 42L), parsed)
    }
}
