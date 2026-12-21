package com.dex.dw.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineGuardTest {
    @Test fun rejectsGuess() = assertFalse(OfflineGuard.allows(Step.Torch(true), "set model"))

    @Test fun acceptsBackedCommand() =
        assertTrue(OfflineGuard.allows(Step.Torch(true), "it is too dark in here"))
}
