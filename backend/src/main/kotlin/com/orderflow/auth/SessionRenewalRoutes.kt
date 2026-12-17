package com.orderflow.auth

import com.orderflow.notifications.pushBinding
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneOffset
import java.util.UUID
import javax.sql.DataSource

internal fun Application.configureSessionRenewalRoutes(ds:DataSource,jwtService:JwtService)=routing {
    authenticate("orderflow-jwt") {
        post("/auth/session/renew") {
            val user=call.principal<AuthenticatedUser>()!!
            if(!call.requireRole(user.role))return@post
            val previous=call.request.headers[HttpHeaders.Authorization]?.substringAfter(' ',"").orEmpty()
            val decoded=jwtService.verifier.verify(previous)
            val sid=runCatching{UUID.fromString(decoded.getClaim("sid").asString()).toString()}.getOrNull()?:UUID.randomUUID().toString()
            val next=jwtService.createToken(user.id,false,user.authVersion,sid)
            val expiry=jwtService.verifier.verify(next).expiresAt.toInstant().atOffset(ZoneOffset.UTC)
            val renewed=withContext(Dispatchers.IO){ds.connection.use{c->c.autoCommit=false
                try{
                    val valid=c.prepareStatement("SELECT id FROM users WHERE id=? AND auth_version=? AND is_active AND NOT must_change_password FOR SHARE").use{s->s.setObject(1,user.id);s.setLong(2,user.authVersion);s.executeQuery().use{it.next()}}
                    if(valid){
                        // Only an existing binding of this session is extended. A different login remains isolated.
                        val oldBinding=pushBinding(previous);val nextBinding=pushBinding(next)
                        if(oldBinding==nextBinding)c.prepareStatement("UPDATE push_devices SET expires_at=? WHERE user_id=? AND auth_version=? AND binding=?").use{s->s.setObject(1,expiry);s.setObject(2,user.id);s.setLong(3,user.authVersion);s.setString(4,oldBinding);s.executeUpdate()}
                        c.commit()
                    }else c.rollback()
                    valid
                }catch(e:Exception){c.rollback();throw e}
            }}
            call.response.headers.append(HttpHeaders.CacheControl,"no-store")
            if(!renewed)call.respond(HttpStatusCode.Unauthorized,ErrorResponse("Session invalid"))
            else call.respond(LoginResponse(user.id.toString(),user.role.name,false,next,jwtService.expiresInSeconds))
        }
    }
}
