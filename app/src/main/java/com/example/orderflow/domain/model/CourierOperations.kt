package com.example.orderflow.domain.model

data class AvailableOrder(val id: String, val orderNumber: String, val totalAmount: Long, val courierReward: Long, val totalQuantity: Long, val createdAt: Long, val scheduledDeliveryAt: Long?)
enum class CourierOrderAction(val path: String, val target: OrderStatus, val label: String) {
    ACCEPT("accept", OrderStatus.ACCEPTED, "Accept order"), RELEASE("release", OrderStatus.AVAILABLE, "Release order"),
    START("start", OrderStatus.ON_THE_WAY, "Start delivery"), COMPLETE("complete", OrderStatus.DELIVERED, "Complete delivery")
}
enum class CourierWithdrawalAction(val path: String, val target: WithdrawalStatus, val label: String) {
    RESCHEDULE("request-reschedule", WithdrawalStatus.RESCHEDULE_REQUESTED, "Request reschedule"),
    CANCEL("cancel", WithdrawalStatus.CANCELLED, "Cancel request"),
    CONFIRM("confirm", WithdrawalStatus.COMPLETED, "Confirm receipt")
}
