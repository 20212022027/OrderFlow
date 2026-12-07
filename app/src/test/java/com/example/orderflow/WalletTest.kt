
package com.example.orderflow

import com.example.orderflow.domain.model.Wallet
import org.junit.Assert.assertEquals
import org.junit.Test

class WalletTest {

    private val wallet = Wallet(
        id = "1",
        courierId = "courier1",
        totalEarnings = 35000,
        totalWithdrawn = 10000,
        reservedBalance = 5000
    )

    @Test
    fun calculateBalance() {
        assertEquals(25000L, wallet.balance)
    }

    @Test
    fun calculateAvailableBalance() {
        assertEquals(20000L, wallet.availableBalance)
    }

    @Test
    fun calculateEmptyWallet() {
        val emptyWallet = Wallet(
            id = "2",
            courierId = "courier2"
        )

        assertEquals(0L, emptyWallet.balance)
        assertEquals(0L, emptyWallet.availableBalance)
    }

    @Test
    fun calculateBalanceAfterEarning() {
        val updatedWallet = wallet.copy(
            totalEarnings = 36000
        )

        assertEquals(21000L, updatedWallet.availableBalance)
    }

    @Test
    fun calculateBalanceAfterWithdrawal() {
        val updatedWallet = wallet.copy(
            totalWithdrawn = 15000,
            reservedBalance = 0
        )

        assertEquals(20000L, updatedWallet.balance)
        assertEquals(20000L, updatedWallet.availableBalance)
    }

    @Test
    fun calculateBalanceAfterCancellation() {
        val updatedWallet = wallet.copy(
            reservedBalance = 0
        )

        assertEquals(25000L, updatedWallet.availableBalance)
    }
}
