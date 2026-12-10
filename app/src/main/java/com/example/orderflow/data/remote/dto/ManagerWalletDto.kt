
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.ManagerWallet
import com.example.orderflow.domain.model.Wallet

@Keep
data class ManagerWalletDto(

    @SerializedName("walletId")
    val walletId: String?,

    @SerializedName("courierId")
    val courierId: String?,

    @SerializedName("courierName")
    val courierName: String?,

    @SerializedName("totalEarnings")
    val totalEarnings: Long?,

    @SerializedName("totalWithdrawn")
    val totalWithdrawn: Long?,

    @SerializedName("reservedBalance")
    val reservedBalance: Long?,

    @SerializedName("balance")
    val balance: Long?,

    @SerializedName("availableBalance")
    val availableBalance: Long?,

    @SerializedName("currency")
    val currency: String?
)

fun ManagerWalletDto.toDomain(): ManagerWallet {

    val earnings = requireNotNull(totalEarnings)
    val withdrawn = requireNotNull(totalWithdrawn)
    val reserved = requireNotNull(reservedBalance)

    require(earnings >= 0)
    require(withdrawn in 0..earnings)
    require(reserved in 0..(earnings - withdrawn))
    require(currency == "USD")

    val wallet = Wallet(
        id = requireNotNull(walletId),
        courierId = requireNotNull(courierId),
        totalEarnings = earnings,
        totalWithdrawn = withdrawn,
        reservedBalance = reserved
    )

    require(
        wallet.balance == requireNotNull(balance)
    )

    require(
        wallet.availableBalance ==
                requireNotNull(availableBalance)
    )

    return ManagerWallet(
        wallet = wallet,
        courierName = requireNotNull(courierName),
        currency = requireNotNull(currency)
    )
}
