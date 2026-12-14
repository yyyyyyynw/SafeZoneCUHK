package com.example.safezonecuhk

import com.example.safezonecuhk.model.EventTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class EventTypesTest {

    @Test
    fun `normalize accepts canonical values`() {
        assertEquals(EventTypes.DANGER, EventTypes.normalize("Danger"))
        assertEquals(EventTypes.MAINTENANCE, EventTypes.normalize("Maintenance"))
        assertEquals(EventTypes.INFO, EventTypes.normalize("Info"))
        assertEquals(EventTypes.OTHER, EventTypes.normalize("Other"))
    }

    @Test
    fun `normalize is case insensitive and trims`() {
        assertEquals(EventTypes.DANGER, EventTypes.normalize("  danger "))
        assertEquals(EventTypes.MAINTENANCE, EventTypes.normalize("MAINTENANCE"))
    }

    @Test
    fun `normalize falls back to Other for unknown values`() {
        assertEquals(EventTypes.OTHER, EventTypes.normalize("Earthquake"))
        assertEquals(EventTypes.OTHER, EventTypes.normalize(""))
        assertEquals(EventTypes.OTHER, EventTypes.normalize(null))
    }
}
