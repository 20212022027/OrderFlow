package com.orderflow.products

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.RoleAccessResponse
import com.orderflow.auth.requireRole
import com.orderflow.users.UserRole
import com.orderflow.users.MAX_COURIER_PHOTO_BYTES
import com.orderflow.users.normalizeCourierPhoto
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

internal fun Application.configureProductPhotoRoutes(ds: DataSource) = routing {
    authenticate("orderflow-jwt") {
        route("/manager/products/{id}/photo") {
            get {
                if (!call.requireRole(UserRole.MANAGER)) return@get
                val id=runCatching { UUID.fromString(call.parameters["id"]) }.getOrNull()
                if(id==null){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid product"));return@get}
                val user=call.principal<AuthenticatedUser>()!!
                val bytes=withContext(Dispatchers.IO){ds.connection.use{c->
                    c.prepareStatement("SELECT p.image_bytes FROM product_photos p JOIN users u ON u.id=? AND u.auth_version=? AND u.is_active AND NOT u.must_change_password AND u.role='MANAGER' WHERE p.product_id=?").use{s->
                        s.setObject(1,user.id);s.setLong(2,user.authVersion);s.setObject(3,id);s.executeQuery().use{r->if(r.next())r.getBytes(1) else null}
                    }
                }}
                call.response.headers.append(HttpHeaders.CacheControl,"no-store")
                if(bytes==null)call.respond(HttpStatusCode.NotFound,ErrorResponse("Photo not found")) else call.respondBytes(bytes,ContentType.Image.PNG)
            }
            put {
                if(!call.requireRole(UserRole.MANAGER))return@put
                val id=runCatching{UUID.fromString(call.parameters["id"])}.getOrNull()
                if(id==null){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid product"));return@put}
                val mime=call.request.contentType().withoutParameters().toString()
                if(mime !in setOf("image/png","image/jpeg")){call.respond(HttpStatusCode.UnsupportedMediaType,ErrorResponse("Use PNG or JPEG"));return@put}
                val raw=call.receiveChannel().readRemaining(MAX_COURIER_PHOTO_BYTES.toLong()+1).readByteArray()
                if(raw.size>MAX_COURIER_PHOTO_BYTES){call.respond(HttpStatusCode.PayloadTooLarge,ErrorResponse("Photo exceeds 2 MB"));return@put}
                val bytes=withContext(Dispatchers.Default){normalizeCourierPhoto(raw,mime)}
                if(bytes==null){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid photo"));return@put}
                if(writeProductPhoto(ds,call.principal<AuthenticatedUser>()!!,id,bytes))call.respond(RoleAccessResponse("Photo saved"))
                else call.respond(HttpStatusCode.Conflict,ErrorResponse("Product or account unavailable"))
            }
            delete {
                if(!call.requireRole(UserRole.MANAGER))return@delete
                val id=runCatching{UUID.fromString(call.parameters["id"])}.getOrNull()
                if(id==null){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid product"));return@delete}
                if(writeProductPhoto(ds,call.principal<AuthenticatedUser>()!!,id,null))call.respond(RoleAccessResponse("Photo removed"))
                else call.respond(HttpStatusCode.Conflict,ErrorResponse("Product or account unavailable"))
            }
        }
    }
}
private suspend fun writeProductPhoto(ds:DataSource,user:AuthenticatedUser,id:UUID,bytes:ByteArray?):Boolean=withContext(Dispatchers.IO){
    ds.connection.use{c->c.autoCommit=false
        try{
            val valid=c.prepareStatement("SELECT id FROM users WHERE id=? AND auth_version=? AND is_active AND NOT must_change_password AND role='MANAGER' FOR SHARE").use{s->s.setObject(1,user.id);s.setLong(2,user.authVersion);s.executeQuery().use{it.next()}}
            val product=valid&&c.prepareStatement("SELECT id FROM products WHERE id=? AND is_active FOR UPDATE").use{s->s.setObject(1,id);s.executeQuery().use{it.next()}}
            if(!product){c.rollback();return@withContext false}
            if(bytes==null)c.prepareStatement("DELETE FROM product_photos WHERE product_id=?").use{s->s.setObject(1,id);s.executeUpdate()}
            else c.prepareStatement("INSERT INTO product_photos(product_id,image_bytes) VALUES(?,?) ON CONFLICT(product_id) DO UPDATE SET image_bytes=excluded.image_bytes,updated_at=now()").use{s->s.setObject(1,id);s.setBytes(2,bytes);s.executeUpdate()}
            c.prepareStatement("UPDATE products SET photo_updated_at=CASE WHEN ? THEN now() ELSE NULL END WHERE id=?").use{s->s.setBoolean(1,bytes!=null);s.setObject(2,id);check(s.executeUpdate()==1)}
            c.commit();true
        }catch(e:Exception){c.rollback();throw e}
    }
}
