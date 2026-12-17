package com.example.orderflow.ui.manager.operations

import com.example.orderflow.domain.model.Product
import org.junit.Assert.*
import org.junit.Test

class RewardLimitTest {
    @Test fun exactLimitAndRounding() {
        assertEquals(2000L, ManagerOperationRules.maxReward(10000L))
        assertEquals(475L, ManagerOperationRules.maxReward(2376L))
        assertEquals(0L, ManagerOperationRules.maxReward(0L))
        assertEquals(1844674407370955161L, ManagerOperationRules.maxReward(Long.MAX_VALUE))
        assertTrue(ManagerOperationRules.validReward(10000L, 2000L))
        assertFalse(ManagerOperationRules.validReward(10000L, 2001L))
        assertFalse(ManagerOperationRules.validReward(10000L, -1L))
    }

    @Test fun createInputRejectsAboveLimit() {
        val product = Product("p", "Test", "A", "Test", price = 10000L)
        fun input(reward: String) = ManagerOperationRules.orderInput("Customer", "000", "Test address", "", reward, "", listOf(product), mapOf("p" to "1"))
        assertNotNull(input("20.00"))
        assertNull(input("20.01"))
        assertNull(input("90.00"))
    }
}
