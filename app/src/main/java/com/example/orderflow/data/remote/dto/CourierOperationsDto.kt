package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.example.orderflow.domain.model.*
import java.time.OffsetDateTime

@Keep
class AvailableOrderDto(val id: String?, val orderNumber: String?, val totalAmount: Long?, val courierReward: Long?, val totalQuantity: Long?, val createdAt: String?, val scheduledDeliveryAt: String?, val status: String?)
@Keep
class CourierWalletDto(val id: String?, val courierId: String?, val totalEarnings: Long?, val totalWithdrawn: Long?, val reservedBalance: Long?, val balance: Long?, val availableBalance: Long?, val currency: String?)
@Keep
class CourierTransactionDto(val id: String?, val walletId: String?, val courierId: String?, val type: String?, val amount: Long?, val orderId: String?, val orderNumber: String?, val withdrawalRequestId: String?, val description: String?, val currency: String?, val createdAt: String?)
@Keep
class CourierWithdrawalInputDto(val amount: Long, val method: String, val transferDetails: String?)
@Keep
class CourierWithdrawalCreatedDto(val withdrawal: WithdrawalDetailsDto?, val availableBalance: Long?, val reservedBalance: Long?)
private fun String.epoch() = OffsetDateTime.parse(this).toInstant().toEpochMilli()
fun AvailableOrderDto.toDomain(): AvailableOrder {
    val total = requireNotNull(totalAmount); val reward = requireNotNull(courierReward); val quantity = requireNotNull(totalQuantity)
    require(status == "AVAILABLE" && total >= 0 && reward in 0..total && quantity > 0)
    return AvailableOrder(requireNotNull(id), requireNotNull(orderNumber), total, reward, quantity, requireNotNull(createdAt).epoch(), scheduledDeliveryAt?.epoch())
}
fun CourierWalletDto.toDomain(): Wallet {
    val e = requireNotNull(totalEarnings); val w = requireNotNull(totalWithdrawn); val r = requireNotNull(reservedBalance)
    require(currency == "USD" && e >= 0 && w in 0..e && r in 0..(e-w))
    return Wallet(requireNotNull(id), requireNotNull(courierId), e, w, r).also {
        require(it.balance == balance && it.availableBalance == availableBalance)
    }
}
fun CourierTransactionDto.toDomain(): Transaction {
    val value = requireNotNull(amount); require(currency == "USD" && value >= 0)
    return Transaction(requireNotNull(id), requireNotNull(walletId), requireNotNull(courierId), TransactionType.valueOf(requireNotNull(type)), value, orderId, withdrawalRequestId, description.orEmpty(), requireNotNull(createdAt).epoch())
}
