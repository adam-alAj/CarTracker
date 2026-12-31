package com.cartracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTest {
    private val id = "a0000000-0000-4000-8000-000000000001"
    private val secret = "x".repeat(43)
    private val c = Credentials(id, secret)

    @Test fun parsesSetupCode() {
        assertEquals(c, Credentials.parse("  $id.$secret\n"))
        assertNull(Credentials.parse("$id.short"))
        assertNull(Credentials.parse("not-a-uuid.$secret"))
        assertNull(Credentials.parse("$id.$secret\""))
        assertNull(Credentials.parse(""))
    }

    @Test fun buildsFullReport() {
        val json = Report.json(c, Fix(30.0444, 31.2357, 0L, 12.5f, 6f), 1_000)
        assertEquals(
            "{\"p_device_id\":\"$id\",\"p_secret\":\"$secret\",\"p_gps_ok\":true," +
                "\"p_latitude\":30.0444,\"p_longitude\":31.2357,\"p_recorded_at\":\"1970-01-01T00:00:00Z\"," +
                "\"p_speed\":12.5,\"p_accuracy\":6.0}",
            json,
        )
    }

    @Test fun staleFixIsFlaggedButStillSent() {
        val json = Report.json(c, Fix(1.0, 2.0, 0L, null, null), Report.FRESH_MILLIS + 1)
        assertTrue(json.contains("\"p_gps_ok\":false"))
        assertTrue(json.contains("\"p_latitude\":1.0"))
        assertFalse(json.contains("p_speed"))
    }

    @Test fun noFixSendsHeartbeatOnly() {
        val json = Report.json(c, null, Long.MAX_VALUE)
        assertTrue(json.contains("\"p_gps_ok\":false"))
        assertFalse(json.contains("p_latitude"))
    }

    @Test fun dropsNonFiniteValues() {
        val json = Report.json(c, Fix(Double.NaN, 2.0, 0L, Float.NaN, -1f), 0)
        assertFalse(json.contains("NaN"))
        assertFalse(json.contains("p_latitude"))
    }
}
