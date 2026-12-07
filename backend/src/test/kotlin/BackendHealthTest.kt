package com.orderflow

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackendHealthTest {

    @Test
    fun testHealthEndpoint() = testApplication {
        environment {
            config = ApplicationConfig("application.conf")
        }

        val response = client.get("/health")

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        assertEquals(
            """{"status":"UP"}""",
            response.bodyAsText()
        )
    }

    @Test
    fun testNotFoundEndpoint() = testApplication {
        environment {
            config = ApplicationConfig("application.conf")
        }

        val response = client.get("/unknown")

        assertEquals(
            HttpStatusCode.NotFound,
            response.status
        )
    }

    @Test
    fun testMetricsEndpoint() = testApplication {
        environment {
            config = ApplicationConfig("application.conf")
        }

        val response = client.get("/metrics")

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        assertTrue(
            response.bodyAsText().contains("# TYPE")
        )
    }
}
