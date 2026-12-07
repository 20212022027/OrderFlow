package com.orderflow.config

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.request.httpMethod
import org.slf4j.event.Level

fun Application.configureLogging() {
    install(CallLogging) {
        level = Level.INFO

        format { call ->
            val method = call.request.httpMethod.value
            val status = call.response.status()?.value

            "HTTP $method | Status: $status"
        }
    }
}
