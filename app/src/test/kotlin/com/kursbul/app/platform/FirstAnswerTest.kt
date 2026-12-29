package com.kursbul.app.platform

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The phone's location sources are asked together (owner 2026-12-29: the first one alone gave nothing on a real phone). */
@OptIn(ExperimentalCoroutinesApi::class)
class FirstAnswerTest {
    @Test
    fun aSourceThatNeverAnswersDoesNotHoldUpTheOthers() = runTest {
        val got = firstAnswer(listOf<suspend () -> String?>({ awaitCancellation() }, { delay(300); "network" }), 20_000)
        assertEquals("network", got)
        assertEquals(300, currentTime)
    }

    @Test
    fun anEmptyAnswerIsNotTheEnd() = runTest {
        assertEquals("gps", firstAnswer(listOf<suspend () -> String?>({ null }, { delay(2_000); "gps" }), 20_000))
    }

    @Test
    fun allEmptyEndsAtOnce() = runTest {
        assertNull(firstAnswer(listOf<suspend () -> String?>({ null }, { delay(100); null }), 20_000))
        assertEquals(100, currentTime)
        assertNull(firstAnswer(emptyList<suspend () -> String?>(), 20_000))
    }

    @Test
    fun nothingInTimeIsNull() = runTest {
        assertNull(firstAnswer(listOf<suspend () -> String?>({ awaitCancellation() }), 4_000))
        assertEquals(4_000, currentTime)
    }
}
