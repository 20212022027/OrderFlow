package com.example.orderflow.ui.manager.couriers

import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierAccountStatus

enum class CourierFilter(
    val title: String
) {
    ALL("All"),
    ACTIVE("Active"),
    INACTIVE("Inactive"),
    SUSPENDED("Suspended"),
    ARCHIVED("Archived")
}

enum class CourierCreationResult {
    CREATED,
    UNCONFIRMED
}

data class CourierListUiState(

    val couriers: List<CourierInfo> = emptyList(),

    val isLoading: Boolean = true,

    val hasLoaded: Boolean = false,

    val errorMessage: String? = null,

    val searchQuery: String = "",

    val filter: CourierFilter = CourierFilter.ALL,

    val creationResult: CourierCreationResult? = null

) {

    val canAddCourier: Boolean
        get() = !isLoading &&
            (creationResult != CourierCreationResult.UNCONFIRMED || errorMessage == null)

    val totalCount: Int
        get() = couriers.size

    val activeCount: Int
        get() = couriers.count {
            it.isActive
        }

    val inactiveCount: Int
        get() = couriers.count {
            !it.isActive
        }

    val suspendedCount: Int get() = couriers.count { it.accountStatus == CourierAccountStatus.SUSPENDED }
    val archivedCount: Int get() = couriers.count { it.accountStatus == CourierAccountStatus.ARCHIVED }

    val filteredCouriers: List<CourierInfo>
        get() {

            val query = searchQuery.trim()

            return couriers

                .filter { courier ->

                    when (filter) {

                        CourierFilter.ALL -> true

                        CourierFilter.ACTIVE ->
                            courier.isActive

                        CourierFilter.INACTIVE ->
                            !courier.isActive
                        CourierFilter.SUSPENDED -> courier.accountStatus == CourierAccountStatus.SUSPENDED
                        CourierFilter.ARCHIVED -> courier.accountStatus == CourierAccountStatus.ARCHIVED
                    }
                }

                .filter { courier ->

                    query.isBlank() ||

                            courier.firstName.contains(
                                query,
                                ignoreCase = true
                            ) ||

                            courier.lastName.contains(
                                query,
                                ignoreCase = true
                            ) ||

                            courier.fullName.contains(
                                query,
                                ignoreCase = true
                            ) ||

                            courier.phoneNumber.contains(
                                query,
                                ignoreCase = true
                            )
                }

                .sortedWith(

                    compareBy<CourierInfo> {
                        it.firstName.lowercase()
                    }.thenBy {
                        it.lastName.lowercase()
                    }.thenBy {
                        it.id
                    }
                )
        }
}