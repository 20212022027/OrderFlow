package com.example.orderflow.ui.manager.business
import org.junit.Assert.*
import org.junit.Test
class CsvCodecTest {
    @Test fun roundTripQuotedFields() { val rows=listOf(listOf("name","notes"),listOf("A, B","one \"two\"\nthree")); assertEquals(rows,CsvCodec.decode(CsvCodec.encode(rows))) }
    @Test fun formulaProtection() { assertEquals(listOf("'=1+1","' +cmd","'@x","'-1"),CsvCodec.decode(CsvCodec.encode(listOf(listOf("=1+1"," +cmd","@x","-1")))).single()) }
    @Test fun utf8BomAndCrlf() { assertEquals(listOf(listOf("name","phone"),listOf("Саид","001")),CsvCodec.decode("\uFEFFname,phone\r\nСаид,001\r\n")) }
    @Test fun malformedQuoteRejected() { assertTrue(runCatching{CsvCodec.decode("a,\"b")}.isFailure) }
    @Test fun rowLimit() { assertTrue(runCatching{CsvCodec.decode("a\n".repeat(502))}.isFailure) }
    @Test fun centsExact() { assertEquals("12.05",CsvCodec.money(1205));assertEquals("0.01",CsvCodec.money(1)) }
}
