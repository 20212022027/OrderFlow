package com.example.orderflow.push

import org.junit.Assert.*
import org.junit.Test

class PushRulesTest {
    @Test fun stableBinding() { assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",PushRules.binding("abc")) }
    @Test fun currentSessionAccepted() { assertTrue(PushRules.matches("session",100,PushRules.binding("session"),99)) }
    @Test fun otherAccountRejected() { assertFalse(PushRules.matches("new",100,PushRules.binding("old"),99)) }
    @Test fun expiredOrMissingRejected() { assertFalse(PushRules.matches("session",100,PushRules.binding("session"),100));assertFalse(PushRules.matches("session",100,null,99)) }
}
