
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(ktorLibs.plugins.ktor)
    alias(libs.plugins.kotlin.serialization)
}

group = "com.orderflow"
version = "1.0.0-SNAPSHOT"

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

kotlin {
    jvmToolchain(21)
}
dependencies {
    implementation(ktorLibs.serialization.kotlinx.json)
    implementation(ktorLibs.server.auth)
    implementation(ktorLibs.server.auth.jwt)
    implementation(ktorLibs.server.callLogging)
    implementation(ktorLibs.server.contentNegotiation)
    implementation(ktorLibs.server.core)
    implementation(ktorLibs.server.metrics.micrometer)
    implementation(ktorLibs.server.netty)
    implementation(ktorLibs.server.statusPages)
    implementation(libs.logback.classic)
    implementation(libs.micrometer.registryPrometheus)

    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:6.3.3")

    implementation("org.flywaydb:flyway-core:12.11.0")
    implementation("org.flywaydb:flyway-database-postgresql:12.11.0")


    testImplementation(kotlin("test"))
    testImplementation(ktorLibs.server.testHost)
}





tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {

    if (System.getenv("RUN_AUTH_INTEGRATION_TESTS") != "true") {
        exclude("**/AuthIntegrationTest.class")
    }

    if (System.getenv("RUN_PRODUCT_INTEGRATION_TESTS") != "true") {
        exclude("**/ProductIntegrationTest.class")
    }

    if (System.getenv("RUN_ORDER_INTEGRATION_TESTS") != "true") {
        exclude("**/OrderIntegrationTest.class")
    }

    if (System.getenv("RUN_PAYMENT_INTEGRATION_TESTS") != "true") {
        exclude("**/PaymentIntegrationTest.class")
    }

    if (System.getenv("RUN_WALLET_INTEGRATION_TESTS") != "true") {
        exclude("**/WalletIntegrationTest.class")
    }

    if (System.getenv("RUN_NOTIFICATION_INTEGRATION_TESTS") != "true") {
        exclude("**/NotificationIntegrationTest.class")
    }

    if (System.getenv("RUN_COURIER_ORDER_INTEGRATION_TESTS") != "true") {
        exclude("**/CourierOrderIntegrationTest.class")
    }

    if (System.getenv("RUN_COURIER_MANAGEMENT_INTEGRATION_TESTS") != "true") {
        exclude("**/CourierManagementIntegrationTest.class")
    }
}

