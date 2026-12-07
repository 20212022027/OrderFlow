
package com.orderflow.config

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.application.log
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respondText
import kotlin.coroutines.cancellation.CancellationException

fun Application.configureStatusPages() {
    install(StatusPages) {

        status(HttpStatusCode.NotFound) { call, status ->
            call.application.log.warn("Resource not found")

            call.respondText(
                text = "Resource not found",
                status = status
            )
        }

        exception<Throwable> { call, cause ->
            if (cause is CancellationException) throw cause

            call.application.log.error(
                "Internal server error: ${cause.javaClass.simpleName}"
            )

            call.respondText(
                text = "Internal server error",
                status = HttpStatusCode.InternalServerError
            )
        }
    }
}
