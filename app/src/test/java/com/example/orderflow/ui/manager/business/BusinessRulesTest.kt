package com.example.orderflow.ui.manager.business
import org.junit.Test
import org.junit.Assert.*
import java.time.ZoneOffset
class BusinessRulesTest {
    @Test fun trimsCustomer(){val c=customerInput("  Test Name "," +1 "," Address "," note ")!!;assertEquals("Test Name",c.fullName);assertEquals("+1",c.phone);assertEquals("Address",c.address);assertEquals("note",c.notes)}
    @Test fun rejectsBlankAndOversized(){assertNull(customerInput(" ","123","A",""));assertNull(customerInput("Name","1".repeat(31),"A",""));assertNull(customerInput("Name","1","",""))}
    @Test fun includesEntireLastDay(){val r=reportRange("2026-12-15","2026-12-15",ZoneOffset.UTC)!!;assertEquals("2026-12-15T00:00Z",r.first);assertEquals("2026-12-16T00:00Z",r.second)}
    @Test fun rejectsInvalidRanges(){assertNull(reportRange("2026-12-16","2026-12-15"));assertNull(reportRange("2026-02-30","2026-03-01"));assertNull(reportRange("2024-01-01","2026-01-01"))}
}
