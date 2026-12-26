package com.mobimeta.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SingleInstanceCoordinatorTest {
    @Test
    fun openMessageRoundTripsPathAndSafeMode() {
        val plain = SingleInstanceCoordinator.decodeOpenMessage(
            SingleInstanceCoordinator.encodeOpenMessage("C:\\Books\\a book.mobi", safeMode = false),
        )
        val safe = SingleInstanceCoordinator.decodeOpenMessage(
            SingleInstanceCoordinator.encodeOpenMessage("C:\\Books\\a book.mobi", safeMode = true),
        )

        assertEquals("C:\\Books\\a book.mobi", plain.path)
        assertFalse(plain.safeMode)
        assertEquals("C:\\Books\\a book.mobi", safe.path)
        assertTrue(safe.safeMode)
    }
}
