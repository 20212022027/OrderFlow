package com.orderflow.users

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.auth.requireRole
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.receive
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.security.SecureRandom
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource

@Serializable data class StaffAccount(val id:String,val displayId:String,val firstName:String,val lastName:String,val phoneNumber:String,val accessCode:String,val status:String,val lastLoginAt:String?,val mustChangePassword:Boolean,val owner:Boolean)
@Serializable data class StaffList(val canManage:Boolean,val accounts:List<StaffAccount>)
@Serializable data class StaffInput(val firstName:String,val lastName:String,val phoneNumber:String,val accessCode:String?=null)
@Serializable data class StaffAction(val action:String)
@Serializable data class StaffResult(val account:StaffAccount,val temporaryPassword:String?=null)
private fun ResultSet.staff() = StaffAccount(getString("id"),getString("display_id"),getString("first_name"),getString("last_name"),getString("phone_number"),getString("access_code"),getString("account_status"),getString("last_login_at"),getBoolean("must_change_password"),getObject("business_owner_id")==null)
private val random = SecureRandom()
private fun randomCredential(bytes:Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))
private fun StaffInput.clean()=copy(firstName=firstName.trim(),lastName=lastName.trim(),phoneNumber=phoneNumber.trim(),accessCode=accessCode?.trim()?.takeIf{it.isNotEmpty()})
private fun StaffInput.valid()=firstName.length in 1..100 && lastName.length in 1..100 && phoneNumber.length in 1..30 && (accessCode==null || CourierCredentialsPolicy.isValidAccessCode(accessCode))
private class StaffDenied:RuntimeException()
private class StaffMissing:RuntimeException()
private class StaffConflict:RuntimeException()
private fun Connection.verifyOwner(actor:AuthenticatedUser) {
    prepareStatement("SELECT 1 FROM users WHERE id=? AND role='MANAGER' AND business_owner_id IS NULL AND is_active AND NOT must_change_password AND auth_version=? FOR UPDATE").use{q->q.setObject(1,actor.id);q.setLong(2,actor.authVersion);q.executeQuery().use{if(!it.next())throw StaffDenied()}}
}
private fun Connection.target(actor:AuthenticatedUser,id:UUID):StaffAccount = prepareStatement("SELECT * FROM users WHERE id=? AND role='MANAGER' AND business_owner_id=? FOR UPDATE").use{q->q.setObject(1,id);q.setObject(2,actor.id);q.executeQuery().use{if(it.next())it.staff() else throw StaffMissing()}}
private suspend fun <T> staffWrite(ds:DataSource,actor:AuthenticatedUser,block:(Connection)->T):T = withContext(Dispatchers.IO) {
    ds.connection.use{c->c.autoCommit=false;try{c.verifyOwner(actor);block(c).also{c.commit()}}catch(e:Exception){c.rollback();throw e}}
}
private suspend fun ApplicationCall.staffActor():AuthenticatedUser? {
    if(!requireRole(UserRole.MANAGER))return null
    val actor=principal<AuthenticatedUser>()!!
    if(actor.businessOwnerId!=null){respond(HttpStatusCode.Forbidden,ErrorResponse("Only the owner can manage managers"));return null}
    return actor
}
private suspend inline fun <reified T:Any> ApplicationCall.staffResponse(status:HttpStatusCode=HttpStatusCode.OK,block:suspend ()->T){
    response.headers.append(HttpHeaders.CacheControl,"no-store")
    try{respond(status,block())}catch(e:CancellationException){throw e}catch(_:StaffDenied){respond(HttpStatusCode.Forbidden,ErrorResponse("Owner authorization required"))}catch(_:StaffMissing){respond(HttpStatusCode.NotFound,ErrorResponse("Staff account not found"))}catch(_:StaffConflict){respond(HttpStatusCode.Conflict,ErrorResponse("Account state conflicts with operation"))}catch(e:SQLException){if(e.sqlState=="23505")respond(HttpStatusCode.Conflict,ErrorResponse("Access code already exists")) else throw e}
}
private suspend inline fun <reified T:Any> ApplicationCall.staffInput():T? = try{receive<T>()}catch(e:CancellationException){throw e}catch(_:Exception){respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid request"));null}
private suspend fun ApplicationCall.staffId():UUID? = runCatching{UUID.fromString(parameters["id"])}.getOrNull() ?: run{respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid account ID"));null}

fun configureStaffRoutes(app:Application,ds:DataSource) = app.routing {
    authenticate("orderflow-jwt") {
        get("/manager/staff") {
            if(!call.requireRole(UserRole.MANAGER))return@get
            val actor=call.principal<AuthenticatedUser>()!!
            if(actor.businessOwnerId!=null){call.respond(StaffList(false,emptyList()));return@get}
            call.staffResponse { withContext(Dispatchers.IO){ds.connection.use{c->c.prepareStatement("SELECT * FROM users WHERE role='MANAGER' AND (id=? OR business_owner_id=?) ORDER BY business_owner_id NULLS FIRST,created_at,id").use{q->q.setObject(1,actor.id);q.setObject(2,actor.id);q.executeQuery().use{r->StaffList(true,buildList{while(r.next())add(r.staff())})}}}} }
        }
        post("/manager/staff") {
            val actor=call.staffActor()?:return@post
            val input=call.staffInput<StaffInput>()?.clean()?:return@post
            if(!input.valid()){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid manager data"));return@post}
            val code=input.accessCode?:randomCredential(12);val password=randomCredential(24)
            val hash=withContext(Dispatchers.Default){PasswordHasher.hash(password)}
            call.staffResponse(HttpStatusCode.Created){staffWrite(ds,actor){c->c.prepareStatement("INSERT INTO users(first_name,last_name,phone_number,access_code,password_hash,role,must_change_password,business_owner_id) VALUES(?,?,?,?,?,'MANAGER',TRUE,?) RETURNING *").use{q->q.setString(1,input.firstName);q.setString(2,input.lastName);q.setString(3,input.phoneNumber);q.setString(4,code);q.setString(5,hash);q.setObject(6,actor.id);q.executeQuery().use{r->check(r.next());StaffResult(r.staff(),password)}}}}
        }
        patch("/manager/staff/{id}") {
            val actor=call.staffActor()?:return@patch;val id=call.staffId()?:return@patch
            val input=call.staffInput<StaffInput>()?.clean()?:return@patch
            if(!input.valid()){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid manager data"));return@patch}
            call.staffResponse{staffWrite(ds,actor){c->val target=c.target(actor,id);if(target.status=="ARCHIVED")throw StaffConflict();val code=input.accessCode?:target.accessCode
                c.prepareStatement("UPDATE users SET first_name=?,last_name=?,phone_number=?,access_code=?,auth_version=auth_version+?,updated_at=NOW() WHERE id=? RETURNING *").use{q->q.setString(1,input.firstName);q.setString(2,input.lastName);q.setString(3,input.phoneNumber);q.setString(4,code);q.setInt(5,if(code==target.accessCode)0 else 1);q.setObject(6,id);q.executeQuery().use{r->check(r.next());StaffResult(r.staff())}}}}
        }
        post("/manager/staff/{id}/action") {
            val actor=call.staffActor()?:return@post;val id=call.staffId()?:return@post
            val action=call.staffInput<StaffAction>()?.action?:return@post
            if(action !in setOf("RESET_PASSWORD","SUSPEND","UNSUSPEND","ARCHIVE","RESTORE")){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid action"));return@post}
            val password=if(action=="RESET_PASSWORD")randomCredential(24) else null
            val hash=password?.let{withContext(Dispatchers.Default){PasswordHasher.hash(it)}}
            call.staffResponse{staffWrite(ds,actor){c->val target=c.target(actor,id)
                val set=when(action){
                    "RESET_PASSWORD"->if(target.status!="ARCHIVED")"password_hash=?,must_change_password=TRUE" else throw StaffConflict()
                    "SUSPEND"->if(target.status=="ACTIVE")"is_active=FALSE" else throw StaffConflict()
                    "UNSUSPEND"->if(target.status=="SUSPENDED")"is_active=TRUE" else throw StaffConflict()
                    "ARCHIVE"->if(target.status!="ARCHIVED")"is_active=FALSE,archived_at=NOW()" else throw StaffConflict()
                    "RESTORE"->if(target.status=="ARCHIVED")"is_active=TRUE,archived_at=NULL" else throw StaffConflict()
                    else->throw StaffConflict()
                }
                c.prepareStatement("UPDATE users SET $set,auth_version=auth_version+1,updated_at=NOW() WHERE id=? RETURNING *").use{q->if(hash!=null){q.setString(1,hash);q.setObject(2,id)}else q.setObject(1,id);q.executeQuery().use{r->check(r.next());StaffResult(r.staff(),password)}}}}
        }
    }
}
