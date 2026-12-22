package com.dex.dw.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyTest {
    @Test fun sendNeedsConfirm() {
        assertTrue(Safety.needsConfirm("tap Send"))
        assertFalse(Safety.needsConfirm("tap Search"))
    }

    @Test fun hidesPrivateScreens() {
        assertTrue(Safety.isPrivate("com.android.systemui"))
        assertTrue(Safety.isPrivate("com.google.android.apps.nbu.paisa.user"))
        assertFalse(Safety.isPrivate("com.google.android.youtube"))
    }
}
