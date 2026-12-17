package com.example.orderflow.push

import java.security.MessageDigest

internal object PushRules {
    fun binding(token: String): String {
        val sid = runCatching {
            val payload = String(java.util.Base64.getUrlDecoder().decode(token.split('.')[1]), Charsets.UTF_8)
            val raw = com.google.gson.JsonParser.parseString(payload).asJsonObject.get("sid").asString
            java.util.UUID.fromString(raw).toString()
        }.getOrNull()
        return MessageDigest.getInstance("SHA-256").digest((sid?.let { "session:$it" } ?: token).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    fun matches(token: String, expiresAt: Long, binding: String?, now: Long): Boolean =
        token.isNotBlank() && expiresAt > now && binding != null && this.binding(token) == binding
}
