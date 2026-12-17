package com.orderflow.notifications

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.log
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyFactory
import java.security.interfaces.RSAPrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Duration
import java.util.Base64
import java.util.Date
import java.util.UUID
import javax.sql.DataSource

private data class PushTarget(val token: String, val notification: UUID, val binding: String, val type: String)
private enum class SendResult { ACCEPTED, INVALID_TOKEN, RETRY }

// Single dispatcher in the existing backend. No credentials or response bodies are logged.
fun Application.startFcmPushDispatcher(dataSource: DataSource) {
    val file = System.getenv("ORDERFLOW_FIREBASE_CREDENTIALS")?.takeIf { it.isNotBlank() } ?: return
    val sender = try { FcmSender(file) } catch (_: Exception) {
        log.warn("Push disabled: Firebase credentials could not be loaded"); return
    }
    val logger = log
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    monitor.subscribe(ApplicationStopped) { scope.cancel() }
    logger.info("OrderFlow FCM dispatcher enabled")
    scope.launch {
        while (isActive) {
            try {
                val targets = selectTargets(dataSource)
                for (target in targets) {
                    ensureActive()
                    if (!claim(dataSource,target)) continue
                    val result = try { sender.send(target) } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { SendResult.RETRY }
                    when (result) {
                        SendResult.ACCEPTED -> { finish(dataSource,target,false); logger.debug("FCM accepted (event type={})",target.type) }
                        SendResult.INVALID_TOKEN -> { finish(dataSource,target,true); logger.warn("FCM registration expired or invalid; removed") }
                        SendResult.RETRY -> logger.warn("FCM send will retry (event type={})", target.type)
                    }
                }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { logger.warn("Push dispatch failed; pending notifications remain in database") }
            delay(5_000)
        }
    }
}

private fun selectTargets(ds: DataSource): List<PushTarget> = ds.connection.use { c ->
    c.prepareStatement("DELETE FROM push_devices WHERE expires_at<=now()").use { it.executeUpdate() }
    c.prepareStatement("""
        SELECT d.token,n.id,d.binding,CASE WHEN n.type='SYSTEM' AND n.title='Payment issue' THEN 'PAYMENT_ISSUE' WHEN n.type='SYSTEM' AND n.title='Payment issue decision' THEN 'PAYMENT_ISSUE_DECISION' ELSE n.type END FROM push_devices d
        JOIN users u ON u.id=d.user_id AND u.is_active AND NOT u.must_change_password AND u.auth_version=d.auth_version
        JOIN notifications n ON n.user_id=d.user_id AND n.created_at>=d.registered_at AND NOT n.is_read
        LEFT JOIN push_deliveries p ON p.token=d.token AND p.notification_id=n.id AND p.binding=d.binding
        WHERE d.expires_at>now() AND n.created_at>now()-interval '1 hour'
          AND (p.notification_id IS NULL OR (NOT p.accepted AND p.attempts<5 AND p.next_attempt_at<=now()))
        ORDER BY n.created_at,n.id LIMIT 32
    """.trimIndent()).use { s -> s.executeQuery().use { rs -> buildList {
        while(rs.next()) add(PushTarget(rs.getString(1),rs.getObject(2,UUID::class.java),rs.getString(3),rs.getString(4)))
    } } }
}
private fun claim(ds: DataSource,t: PushTarget): Boolean = ds.connection.use { c ->
    c.prepareStatement("""
        INSERT INTO push_deliveries(token,notification_id,binding,attempts,next_attempt_at)
        SELECT d.token,n.id,d.binding,1,now()+interval '60 seconds'
        FROM push_devices d JOIN users u ON u.id=d.user_id AND u.is_active AND NOT u.must_change_password AND u.auth_version=d.auth_version
        JOIN notifications n ON n.user_id=d.user_id AND NOT n.is_read AND n.created_at>=d.registered_at
        WHERE d.token=? AND n.id=? AND d.binding=? AND d.expires_at>now()
        ON CONFLICT(token,notification_id,binding) DO UPDATE SET attempts=push_deliveries.attempts+1,
            next_attempt_at=now()+ interval '60 seconds' * (push_deliveries.attempts+1)
        WHERE NOT push_deliveries.accepted AND push_deliveries.attempts<5 AND push_deliveries.next_attempt_at<=now()
    """.trimIndent()).use { s ->
        s.setString(1,t.token);s.setObject(2,t.notification);s.setString(3,t.binding);s.executeUpdate()==1
    }
}
private fun finish(ds: DataSource,t: PushTarget,invalid: Boolean) {
    ds.connection.use { c ->
        if(invalid) c.prepareStatement("DELETE FROM push_devices WHERE token=? AND binding=?").use { s ->
            s.setString(1,t.token);s.setString(2,t.binding);s.executeUpdate()
        } else c.prepareStatement("UPDATE push_deliveries SET accepted=true WHERE token=? AND notification_id=? AND binding=?").use { s ->
            s.setString(1,t.token);s.setObject(2,t.notification);s.setString(3,t.binding);s.executeUpdate()
        }
    }
}

private class FcmSender(file: String) {
    private val config = Json.parseToJsonElement(Files.readString(Path.of(file))).jsonObject
    private fun field(name: String) = config.getValue(name).jsonPrimitive.content
    private val project = field("project_id").also { require(it.matches(Regex("[a-z][a-z0-9-]{4,62}"))) }
    private val email = field("client_email")
    private val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(
        field("private_key").replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replace(Regex("\\s"), "")
    ))) as RSAPrivateKey
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()
    private var access = ""
    private var expires = 0L
    private fun accessToken(): String {
        val now = System.currentTimeMillis()
        if (access.isNotBlank() && now < expires) return access
        val endpoint = "https://oauth2.googleapis.com/token"
        val assertion = JWT.create().withIssuer(email).withAudience(endpoint)
            .withClaim("scope","https://www.googleapis.com/auth/firebase.messaging")
            .withIssuedAt(Date(now)).withExpiresAt(Date(now+3_600_000)).sign(Algorithm.RSA256(null,key))
        val body = "grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=" + URLEncoder.encode(assertion,Charsets.UTF_8)
        val response = http.send(HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(15))
            .header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString())
        check(response.statusCode()==200)
        val result=Json.parseToJsonElement(response.body()).jsonObject
        access=result.getValue("access_token").jsonPrimitive.content
        expires=now+(result.getValue("expires_in").jsonPrimitive.long.coerceIn(60,3600)-30)*1000
        return access
    }
    fun send(t: PushTarget): SendResult {
        val payload=buildJsonObject { put("message",buildJsonObject {
            put("token",t.token)
            put("data",buildJsonObject { put("binding",t.binding);put("notificationId",t.notification.toString());put("eventType",t.type) })
            put("android",buildJsonObject { put("priority","HIGH");put("ttl","900s") })
        }) }
        val response=http.send(HttpRequest.newBuilder(URI.create("https://fcm.googleapis.com/v1/projects/$project/messages:send"))
            .timeout(Duration.ofSeconds(15)).header("Authorization","Bearer ${accessToken()}")
            .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build(),HttpResponse.BodyHandlers.ofString())
        if(response.statusCode() in 200..299) return SendResult.ACCEPTED
        if(response.statusCode()==401) { access="";expires=0 }
        val unregistered=runCatching {
            Json.parseToJsonElement(response.body()).jsonObject["error"]?.jsonObject?.get("details")?.jsonArray?.any {
                it.jsonObject["errorCode"]?.jsonPrimitive?.content=="UNREGISTERED"
            }==true
        }.getOrDefault(false)
        return if(unregistered) SendResult.INVALID_TOKEN else SendResult.RETRY
    }
}
