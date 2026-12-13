package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.Product
import com.example.orderflow.domain.model.ProductInput
import com.example.orderflow.domain.repository.ProductRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

internal class FakeProductRepository : ProductRepository {

    val listCalls = mutableListOf<Boolean>()
    val detailsCalls = mutableListOf<String>()
    val createCalls = mutableListOf<ProductInput>()
    val updateCalls = mutableListOf<Pair<String, ProductInput>>()
    val archiveCalls = mutableListOf<String>()
    val restoreCalls = mutableListOf<String>()

    var onGetProducts:
            suspend (Boolean) -> ApiResult<List<Product>> = {
        error("Unexpected getProducts call")
    }

    var onGetProduct:
            suspend (String) -> ApiResult<Product> = {
        error("Unexpected getProduct call")
    }

    var onCreateProduct:
            suspend (ProductInput) -> ApiResult<Product> = {
        error("Unexpected createProduct call")
    }

    var onUpdateProduct:
            suspend (String, ProductInput) -> ApiResult<Product> = { _, _ ->
        error("Unexpected updateProduct call")
    }

    var onArchiveProduct:
            suspend (String) -> ApiResult<Product> = {
        error("Unexpected archiveProduct call")
    }

    var onRestoreProduct:
            suspend (String) -> ApiResult<Product> = {
        error("Unexpected restoreProduct call")
    }

    override suspend fun getProducts(
        includeArchived: Boolean
    ): ApiResult<List<Product>> {

        listCalls.add(includeArchived)
        return onGetProducts(includeArchived)
    }

    override suspend fun getProduct(
        productId: String
    ): ApiResult<Product> {

        detailsCalls.add(productId)
        return onGetProduct(productId)
    }

    override suspend fun createProduct(
        input: ProductInput
    ): ApiResult<Product> {

        createCalls.add(input)
        return onCreateProduct(input)
    }

    override suspend fun updateProduct(
        productId: String,
        input: ProductInput
    ): ApiResult<Product> {

        updateCalls.add(productId to input)
        return onUpdateProduct(productId, input)
    }

    override suspend fun archiveProduct(
        productId: String
    ): ApiResult<Product> {

        archiveCalls.add(productId)
        return onArchiveProduct(productId)
    }

    override suspend fun restoreProduct(
        productId: String
    ): ApiResult<Product> {

        restoreCalls.add(productId)
        return onRestoreProduct(productId)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
abstract class ProductViewModelTestBase {

    internal val repository = FakeProductRepository()

    protected val product = Product(
        id = "product-1",
        name = "Dishwashing Gel",
        article = "TEST-001",
        category = "Household",
        description = "Test product",
        price = 1550L,
        isActive = true
    )

    protected val validForm = ProductFormData(
        name = "Dishwashing Gel",
        article = "TEST-001",
        category = "Household",
        description = "Test product",
        price = "15.50"
    )

    @Before
    fun setUpDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDownDispatcher() {
        Dispatchers.resetMain()
    }
}