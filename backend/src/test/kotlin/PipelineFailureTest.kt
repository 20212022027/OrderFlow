
package com.orderflow

import kotlin.test.Test
import kotlin.test.assertEquals

class PipelineFailureTest {

    @Test
    fun intentionalFailureTest() {

        // Intentional failure for CI pipeline verification

        assertEquals(
            8,
            5 + 3
        )
    }
}
