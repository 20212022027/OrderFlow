package com.orderflow.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.util.AttributeKey
import java.util.Date
import java.util.UUID

val JwtServiceKey = AttributeKey<JwtService>("JwtService")

class JwtService(secret: ByteArray) {

    private val issuer = "orderflow-backend"
    private val audience = "orderflow-app"

    private val algorithm = Algorithm.HMAC256(secret)

    val expiresInSeconds = 3600L

    val verifier = JWT.require(algorithm)
        .withIssuer(issuer)
        .withAudience(audience)
        .withClaimPresence("exp")
        .withClaimPresence("auth_version")
        .build()

    fun createToken(
        userId: UUID,
        mustChangePassword: Boolean,
        authVersion: Long,
        sessionId: String = UUID.randomUUID().toString()
    ): String {

        require(authVersion >= 0) {
            "Invalid auth version"
        }

        val now = System.currentTimeMillis()

        return JWT.create()
            .withIssuer(issuer)
            .withAudience(audience)
            .withSubject(userId.toString())
            .withClaim("sid", sessionId)
            .withClaim(
                "must_change_password",
                mustChangePassword
            )
            .withClaim(
                "auth_version",
                authVersion
            )
            .withIssuedAt(Date(now))
            .withExpiresAt(
                Date(now + expiresInSeconds * 1000)
            )
            .sign(algorithm)
    }
}