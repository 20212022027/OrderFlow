package com.example.orderflow.ui.manager.couriers

import com.example.orderflow.domain.model.CourierActivity
import com.example.orderflow.domain.model.CreatedCourier

internal data class CourierAccountUiState(
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val credentials: CreatedCourier? = null,
    val activity: List<CourierActivity> = emptyList(),
    val activityLoaded: Boolean = false,
    val hasMore: Boolean = false,
    val nextOffset: Int = 0,
    val revision: Int = 0
)
