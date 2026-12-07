
package com.orderflow.database

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.log
import io.ktor.util.AttributeKey

val DatabaseKey = AttributeKey<HikariDataSource>("Database")

fun Application.configureDatabase() {

    if (System.getenv("DB_ENABLED") != "true") {
        log.info("Database connection is disabled")
        return
    }

    val config = HikariConfig().apply {
        jdbcUrl = System.getenv("DB_URL")
            ?: "jdbc:postgresql://localhost:5432/orderflow"

        username = System.getenv("DB_USER")
            ?: "orderflow_user"

        password = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is not configured")

        driverClassName = "org.postgresql.Driver"

        maximumPoolSize = 5
        minimumIdle = 1
        connectionTimeout = 10000
        poolName = "OrderFlowPool"
    }

    val dataSource = HikariDataSource(config)


    try {
        dataSource.connection.use { connection ->
            check(connection.isValid(5)) {
                "Database connection failed"
            }
        }

        migrateDatabase(dataSource)
        if (ManagerBootstrap.createIfNeeded(dataSource)) {
            log.info("Initial manager account created successfully")
        }

    } catch (e: Exception) {
        dataSource.close()
        throw e
    }


    attributes.put(DatabaseKey, dataSource)

    monitor.subscribe(ApplicationStopped) {
        dataSource.close()
    }

    log.info("PostgreSQL connection successful")
}
