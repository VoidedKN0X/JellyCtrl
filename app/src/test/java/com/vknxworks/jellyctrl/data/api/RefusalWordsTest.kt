package com.vknxworks.jellyctrl.data.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefusalWordsTest {
    @Test fun plainWordsStay() = assertEquals("Error processing request.", refusalWords("Error processing request.\n"))

    @Test fun codeIsNotShown() {
        for (t in listOf("", " ", "{}", "[]", "{broken", "<html><body>502 Bad Gateway</body></html>", """{"status":500}""")) assertNull(t, refusalWords(t))
    }

    @Test fun theReasonInsideIsShown() {
        assertEquals("The value 'x' is not valid.", refusalWords("""{"title":"One or more validation errors occurred.","status":400,"errors":{"a":["The value 'x' is not valid."]}}"""))
        assertEquals("Bad Request", refusalWords("""{"title":"Bad Request","status":400,"errors":{}}"""))
    }
}
