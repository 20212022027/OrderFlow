package com.example.orderflow.ui.components
import org.junit.Test
import org.junit.Assert.*
class ReadableIdTest {
    @Test fun recognisesOnlyCanonicalTechnicalUuid(){assertTrue(technicalUuid("00000000-1234-4abc-8abc-1234567890ab"));assertTrue(technicalUuid("ABCDEF01-1234-4ABC-8ABC-1234567890AB"));assertFalse(technicalUuid("1234"));assertFalse(technicalUuid("00000000-1234-4abc-8abc-1234567890az"))}
    @Test fun readableCodesAreNotTechnicalUuids(){listOf("MGR-0001","CUR-0001","ORD-000001","PAY-10000","CUS-0001","FIN-0001").forEach{assertFalse(technicalUuid(it))}}
}
