package com.example.orderflow.ui.manager.business

import com.example.orderflow.di.AppContainer
import com.example.orderflow.domain.model.*
import com.example.orderflow.data.remote.api.CustomerInput
import com.example.orderflow.ui.manager.products.ProductFormData
import java.time.Instant

internal enum class CsvKind(val title: String) {
    PRODUCTS("Products"), CUSTOMERS("Customers"), ORDERS("Orders"), PAYMENTS("Payment history"), AUDIT("Financial history"), EARNINGS("Courier earnings"), WITHDRAWALS("Withdrawals")
}
internal data class ImportRow(val number: Int, val label: String, val product: ProductInput? = null, val customer: CustomerInput? = null, val error: String? = null)
internal fun importHeader(kind: CsvKind) = when(kind) {
    CsvKind.PRODUCTS -> listOf("name","article","category","price_usd","description","image_url")
    CsvKind.CUSTOMERS -> listOf("full_name","phone","address","notes")
    else -> error("Unsupported import")
}
internal class CsvTransfer(private val app: AppContainer) {
    private fun <T> data(result: ApiResult<T>): T = when(result) {
        is ApiResult.Success -> result.data
        is ApiResult.Failure -> error(result.message)
    }
    private suspend fun <T> pages(load: suspend (Int)->ApiResult<List<T>>): List<T> {
        val all = mutableListOf<T>()
        for (offset in 0 until 10000 step 50) {
            val page = data(load(offset)); all.addAll(page)
            if (page.size < 50) return all
        }
        error("Report exceeds 10,000 rows. Use a narrower period where available.")
    }
    suspend fun preview(kind: CsvKind, text: String): List<ImportRow> {
        val rows = CsvCodec.decode(text)
        require(rows.first().map { it.trim().lowercase() } == importHeader(kind)) { "Header must match the template" }
        val keys = if (kind == CsvKind.PRODUCTS) data(app.productRepository.getProducts(true)).map { it.article.trim().lowercase() }.toMutableSet()
            else pages { app.businessRepository.customers("", "ALL", it) }.map { it.fullName.trim().lowercase()+"|"+it.phone.trim() }.toMutableSet()
        return rows.drop(1).mapIndexed { index, cells ->
            val n = index + 2; val label = cells.firstOrNull().orEmpty().take(100)
            if (cells.size != importHeader(kind).size) ImportRow(n,label,error="Wrong column count")
            else if (kind == CsvKind.PRODUCTS) {
                val form = ProductFormData(cells[0],cells[1],cells[2],cells[3],cells[4],cells[5])
                val invalid = form.validationError()
                when { invalid != null -> ImportRow(n,label,error=invalid)
                    !keys.add(cells[1].trim().lowercase()) -> ImportRow(n,label,error="Duplicate article")
                    else -> ImportRow(n,label,product=form.toProductInput()) }
            } else {
                val input = customerInput(cells[0],cells[1],cells[2],cells[3])
                when { input == null -> ImportRow(n,label,error="Invalid customer fields")
                    !keys.add(input.fullName.lowercase()+"|"+input.phone) -> ImportRow(n,label,error="Duplicate customer name and phone")
                    else -> ImportRow(n,label,customer=input) }
            }
        }
    }
    suspend fun save(row: ImportRow): ApiResult<*> = when {
        row.product != null -> app.productRepository.createProduct(row.product)
        row.customer != null -> app.businessRepository.save(null,row.customer)
        else -> ApiResult.Failure("Invalid row")
    }
    suspend fun export(kind: CsvKind, from: String, to: String): String {
        val money = CsvCodec::money
        val range = reportRange(from,to,java.time.ZoneOffset.UTC) ?: error("Invalid date range (maximum one year)")
        val start = java.time.OffsetDateTime.parse(range.first).toInstant()
        val end = java.time.OffsetDateTime.parse(range.second).toInstant()
        fun date(ms:Long) = Instant.ofEpochMilli(ms).toString()
        fun within(ms:Long) = !Instant.ofEpochMilli(ms).isBefore(start) && Instant.ofEpochMilli(ms).isBefore(end)
        val rows: List<List<String>> = when(kind) {
            CsvKind.PRODUCTS -> listOf(listOf("id")+importHeader(kind)+"active") + data(app.productRepository.getProducts(true)).map { listOf(it.id,it.name,it.article,it.category,money(it.price),it.description,it.imageUrl.orEmpty(),it.isActive.toString()) }
            CsvKind.CUSTOMERS -> listOf(listOf("id")+importHeader(kind)+"active") + pages { app.businessRepository.customers("","ALL",it) }.map { listOf(it.id,it.fullName,it.phone,it.address,it.notes,it.active.toString()) }
            CsvKind.ORDERS -> listOf(listOf("order_number","customer","status","delivery_method","total_usd","reward_usd","created_at_utc")) + pages { app.managerOrderRepository.getOrders(offset=it) }.filter { within(it.createdAt) }.map { listOf(it.orderNumber,it.customerName,it.status.name,it.deliveryMethod,money(it.totalAmount),money(it.courierReward),date(it.createdAt)) }
            CsvKind.PAYMENTS, CsvKind.AUDIT -> listOf(listOf("id","type","date","amount_usd","actor","role","courier_id","reference","detail")) + pages { app.businessRepository.audit(range.first,range.second,if(kind==CsvKind.PAYMENTS)"PAYMENT" else "ALL",null,it) }.map { listOf(if(kind==CsvKind.AUDIT)it.displayId else it.id,it.type,it.date,it.amount?.let(money).orEmpty(),it.actor.orEmpty(),it.role.orEmpty(),it.courierId.orEmpty(),it.reference,it.detail) }
            CsvKind.EARNINGS -> listOf(listOf("wallet_id","courier_id","courier","total_earnings_usd","withdrawn_usd","available_usd","reserved_usd")) + pages { app.managerFinanceRepository.getWallets(offset=it) }.map { listOf(it.wallet.id,it.wallet.courierId,it.courierName,money(it.wallet.totalEarnings),money(it.wallet.totalWithdrawn),money(it.wallet.availableBalance),money(it.wallet.reservedBalance)) }
            CsvKind.WITHDRAWALS -> listOf(listOf("id","courier_id","courier","method","status","amount_usd","created_at_utc")) + pages { app.managerFinanceRepository.getWithdrawals(offset=it) }.filter { within(it.withdrawal.createdAt) }.map { listOf(it.withdrawal.id,it.withdrawal.courierId,it.courierName,it.withdrawal.method.name,it.withdrawal.status.name,money(it.withdrawal.amount),date(it.withdrawal.createdAt)) }
        }
        // Resolve only identifier columns. Free-form names, notes and addresses stay untouched.
        val idColumns=rows.first().mapIndexedNotNull{index,name->index.takeIf{name in setOf("id","courier_id","wallet_id","reference","order_number")}}
        val ids=rows.drop(1).flatMap{row->idColumns.map{row[it]}}.filter{com.example.orderflow.ui.components.technicalUuid(it)}.distinct()
        val labels=mutableMapOf<String,String>()
        ids.chunked(100).forEach{chunk->labels.putAll(data(app.staffRepository.labels(chunk)))}
        require(ids.all{labels.containsKey(it)}){"Some identifiers could not be resolved; refresh and retry export"}
        return CsvCodec.encode(listOf(rows.first())+rows.drop(1).map{row->row.mapIndexed{index,cell->if(index in idColumns)labels[cell]?:cell else cell}})
    }
}
