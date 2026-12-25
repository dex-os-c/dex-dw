package com.dex.dw.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LearnerTest {
    private val saved = mapOf(Learner.learn("play lofi on youtube", listOf("youtube lofi")))

    @Test fun reusesWithNewSearchTerm() =
        assertEquals(listOf("youtube anirudh songs"), Learner.recall(saved, "play anirudh songs on youtube bro")?.second)

    @Test fun ignoresDifferentRequests() = assertNull(Learner.recall(saved, "call amma"))
}
