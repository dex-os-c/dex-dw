package com.dex.dw.assistant

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntentModelTest {
    private val model = IntentModel(File("src/main/assets/intent.bin").inputStream())

    @Test fun understandsLooseWording() =
        assertEquals("open youtube", model.command("can you open youtube for me"))

    @Test fun leavesNegationsToGemini() = assertNull(model.command("don't call mom"))
}
