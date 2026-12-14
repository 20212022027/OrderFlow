package com.example.orderflow.ui.manager.couriers

import com.example.orderflow.domain.model.CourierInfo

data class CourierDetailsUiState(

    val requestedId: String? = null,

    val courier: CourierInfo? = null,

    val isLoading: Boolean = true,

    val errorMessage: String? = null,

    val isNotFound: Boolean = false
)