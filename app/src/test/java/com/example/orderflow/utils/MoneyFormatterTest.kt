
package com.example.orderflow.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun formatsZeroAmount() {

        assertEquals(
            "\$0.00",
            MoneyFormatter.format(0L)
        )
    }

    @Test
    fun formatsOneCent() {

        assertEquals(
            "\$0.01",
            MoneyFormatter.format(1L)
        )
    }

    @Test
    fun formatsWholeAmount() {

        assertEquals(
            "\$150.00",
            MoneyFormatter.format(15000L)
        )
    }

    @Test
    fun formatsFractionalAmount() {

        assertEquals(
            "\$124.50",
            MoneyFormatter.format(12450L)
        )
    }

    @Test
    fun formatsThousands() {

        assertEquals(
            "\$2,450.00",
            MoneyFormatter.format(245000L)
        )
    }

    @Test
    fun formatsNegativeAmount() {

        assertEquals(
            "-\$17.00",
            MoneyFormatter.format(-1700L)
        )
    }
}
