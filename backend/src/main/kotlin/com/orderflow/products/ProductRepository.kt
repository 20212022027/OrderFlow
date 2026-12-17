package com.orderflow.products

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.ResultSet
import java.util.UUID
import javax.sql.DataSource

data class ProductRecord(
    val id: UUID,
    val name: String,
    val article: String,
    val category: String,
    val description: String,
    val price: Long,
    val imageUrl: String?,
    val isActive: Boolean,
    val photoUpdatedAt: String? = null
)

class ProductRepository(
    private val dataSource: DataSource
) {

    suspend fun createProduct(
        name: String,
        article: String,
        category: String,
        description: String,
        price: Long,
        imageUrl: String?
    ): ProductRecord? = withContext(Dispatchers.IO) {

        val sql = """
            INSERT INTO products (
                name,
                article,
                category,
                description,
                price,
                image_url
            )
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (article) DO NOTHING
            RETURNING *
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setString(1, name)
                statement.setString(2, article)
                statement.setString(3, category)
                statement.setString(4, description)
                statement.setLong(5, price)
                statement.setString(6, imageUrl)

                statement.executeQuery().use { result ->
                    if (result.next()) {
                        mapProduct(result)
                    } else {
                        null
                    }
                }
            }
        }
    }

    suspend fun findAll(
        includeArchived: Boolean = false
    ): List<ProductRecord> = withContext(Dispatchers.IO) {

        val sql = """
            SELECT *
            FROM products
            WHERE (? = TRUE OR is_active = TRUE)
            ORDER BY name ASC, id ASC
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setBoolean(1, includeArchived)

                statement.executeQuery().use { result ->

                    val products = mutableListOf<ProductRecord>()

                    while (result.next()) {
                        products.add(mapProduct(result))
                    }

                    products
                }
            }
        }
    }

    suspend fun findById(
        id: UUID
    ): ProductRecord? = withContext(Dispatchers.IO) {

        val sql = """
            SELECT *
            FROM products
            WHERE id = ?
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setObject(1, id)

                statement.executeQuery().use { result ->
                    if (result.next()) {
                        mapProduct(result)
                    } else {
                        null
                    }
                }
            }
        }
    }

    suspend fun updateProduct(
        id: UUID,
        name: String,
        article: String,
        category: String,
        description: String,
        price: Long,
        imageUrl: String?
    ): ProductRecord? = withContext(Dispatchers.IO) {

        val sql = """
            UPDATE products
            SET name = ?,
                article = ?,
                category = ?,
                description = ?,
                price = ?,
                image_url = ?,
                updated_at = NOW()
            WHERE id = ?
            RETURNING *
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setString(1, name)
                statement.setString(2, article)
                statement.setString(3, category)
                statement.setString(4, description)
                statement.setLong(5, price)
                statement.setString(6, imageUrl)
                statement.setObject(7, id)

                statement.executeQuery().use { result ->
                    if (result.next()) {
                        mapProduct(result)
                    } else {
                        null
                    }
                }
            }
        }
    }

    suspend fun setProductActive(
        id: UUID,
        isActive: Boolean
    ): ProductRecord? = withContext(Dispatchers.IO) {

        val sql = """
            UPDATE products
            SET is_active = ?,
                updated_at = NOW()
            WHERE id = ?
            RETURNING *
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setBoolean(1, isActive)
                statement.setObject(2, id)

                statement.executeQuery().use { result ->
                    if (result.next()) {
                        mapProduct(result)
                    } else {
                        null
                    }
                }
            }
        }
    }

    private fun mapProduct(
        result: ResultSet
    ): ProductRecord {

        return ProductRecord(
            id = result.getObject("id", UUID::class.java),
            name = result.getString("name"),
            article = result.getString("article"),
            category = result.getString("category"),
            description = result.getString("description"),
            price = result.getLong("price"),
            imageUrl = result.getString("image_url"),
            isActive = result.getBoolean("is_active"),
            photoUpdatedAt = result.getObject("photo_updated_at", java.time.OffsetDateTime::class.java)?.toString()
        )
    }
}
