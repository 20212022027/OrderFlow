
package com.orderflow

import kotlin.test.Test
import kotlin.test.assertEquals

class PipelineFailureTest {

    @Test
    fun intentionalFailureTest() {

        // Intentional failure for CI pipeline verification

        assertEquals(
            10,
            5 + 3,
            "Intentional CI failure test"
        )
    }
}
