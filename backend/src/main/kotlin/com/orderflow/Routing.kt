package com.orderflow

import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import com.orderflow.database.DatabaseKey
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.SQLException

fun Application.configureRouting() {
    routing {
        get("/") {
            call.respondText("Hello, World!")
        }
        get("/json/kotlinx-serialization") {
            call.respond(mapOf("hello" to "world"))
        }

        get("/health") {
            call.respondText(
                """{"status":"UP"}""",
                ContentType.Application.Json
            )
        }

        get("/ready") {

            val dataSource =
                call.application.attributes.getOrNull(DatabaseKey)

            val databaseReady = withContext(Dispatchers.IO) {

                try {

                    dataSource?.connection?.use { connection ->

                        connection.isValid(2)

                    } ?: false

                } catch (exception: SQLException) {

                    false
                }
            }

            if (databaseReady) {

                call.respond(
                    HttpStatusCode.OK,
                    mapOf(
                        "status" to "UP",
                        "database" to "UP"
                    )
                )

            } else {

                call.respond(
                    HttpStatusCode.ServiceUnavailable,
                    mapOf(
                        "status" to "DOWN",
                        "database" to "DOWN"
                    )
                )
            }
        }


    }
}