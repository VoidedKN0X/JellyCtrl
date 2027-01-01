package com.vknxworks.jellyctrl.data.api

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerVersionTest {
    @Test fun theSubRatingCameWith10Point11() {
        for (v in listOf("10.11.0", "10.11", "10.11.0-rc1", "10.12.3", "11.0.0", "12.0", "12")) assertEquals(v, true, isAtLeast(v, 10, 11))
        for (v in listOf("10.9", "10.9.11", "10.10.7", "9.12", "10", "", "unknown", null)) assertEquals(v, false, isAtLeast(v, 10, 11))
    }
}
