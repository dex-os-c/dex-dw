package com.dex.dw.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTextTest {
    @Test fun joinsDigits() =
        assertEquals("text 987 saying one minute", SpokenText.normalize("text nine eight seven saying one minute"))

    @Test fun leavesOtherCommands() =
        assertEquals("tap one two three", SpokenText.normalize("tap one two three"))
}
