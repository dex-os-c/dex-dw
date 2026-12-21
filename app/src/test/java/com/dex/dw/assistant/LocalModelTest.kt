package com.dex.dw.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class LocalModelTest {
    private val model = LocalModel(File("src/main/assets/intent.bin").inputStream())

    @Test fun understandsLoosePhrasing() {
        assertEquals("call mom", model.command("can you call my mom please"))
        assertEquals("torch on", model.command("switch on flashlight"))
    }

    @Test fun leavesHardThingsToGemini() = assertNull(model.command("write a python code for college"))
}
