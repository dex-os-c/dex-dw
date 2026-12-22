package com.dex.dw.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommandParserTest {
    @Test fun chainsSteps() = assertEquals(
        listOf(Step.Open("YouTube"), Step.Tap("Search")),
        CommandParser.parse("open YouTube then tap Search")
    )

    @Test fun parsesSms() = assertEquals(
        listOf(Step.Sms("9876543210", "on my way")),
        CommandParser.parse("text 98765 43210 saying on my way")
    )

    @Test fun callsByName() =
        assertEquals(listOf(Step.Dial("Deepu")), CommandParser.parse("call Deepu"))

    @Test fun parsesHotspot() = assertEquals(
        listOf(Step.Switch("hotspot", true)),
        CommandParser.parse("turn on the hotspot")
    )

    @Test fun newlineBecomesEnter() = assertEquals(
        listOf(Step.Type("cats"), Step.Global("enter")),
        CommandParser.parse("type cats\\n")
    )

    @Test fun parsesAlarm() = assertEquals(
        listOf(Step.Alarm(19, 30)),
        CommandParser.parse("set alarm for 7:30 pm")
    )

    @Test fun parsesReminder() = assertEquals(
        listOf(Step.Timer(10, "drink water")),
        CommandParser.parse("remind me to drink water in 10 minutes")
    )

    @Test fun leavesChatAlone() = assertNull(CommandParser.parse("how is my day going?"))
}
