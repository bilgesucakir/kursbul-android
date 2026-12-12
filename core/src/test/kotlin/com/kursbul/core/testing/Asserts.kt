package com.kursbul.core.testing

import org.junit.Assert

// Small assertions with the argument order of kotlin.test (not on our approved list; only JUnit 4 is).

fun <T> assertEquals(expected: T, actual: T, message: String? = null) = Assert.assertEquals(message, expected, actual)

fun assertNull(actual: Any?, message: String? = null) = Assert.assertNull(message, actual)

fun assertNotNull(actual: Any?, message: String? = null) = Assert.assertNotNull(message, actual)

fun assertTrue(actual: Boolean, message: String? = null) = Assert.assertTrue(message, actual)

fun assertFalse(actual: Boolean, message: String? = null) = Assert.assertFalse(message, actual)

inline fun <reified T : Throwable> assertFailsWith(block: () -> Any?): T {
    try {
        @Suppress("UNUSED_VARIABLE") val ignored = block()
    } catch (e: Throwable) {
        if (e is T) return e
        throw AssertionError("Expected ${T::class.java.simpleName} but got ${e::class.java.name}", e)
    }
    throw AssertionError("Expected ${T::class.java.simpleName} but nothing was thrown")
}
