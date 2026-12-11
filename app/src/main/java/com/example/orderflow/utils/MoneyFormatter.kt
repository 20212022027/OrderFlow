
package com.example.orderflow.utils

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object MoneyFormatter {

    fun format(amountInCents: Long): String {

        val formatter =
            NumberFormat.getCurrencyInstance(Locale.US)

        formatter.currency =
            Currency.getInstance("USD")

        val amount = BigDecimal.valueOf(
            amountInCents,
            2
        )

        return formatter.format(amount)
    }
}
