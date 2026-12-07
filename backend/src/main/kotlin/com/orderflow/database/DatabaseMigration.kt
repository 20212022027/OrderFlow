package com.orderflow.database

import org.flywaydb.core.Flyway
import javax.sql.DataSource

fun migrateDatabase(dataSource: DataSource) {
    val flyway = Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db")
        .baselineOnMigrate(
            System.getenv("DB_BASELINE_EXISTING") == "true"
        )
        .baselineVersion("0")
        .cleanDisabled(true)
        .validateOnMigrate(true)
        .load()

    flyway.migrate()
}
