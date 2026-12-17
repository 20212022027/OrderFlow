package com.orderflow.business

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.requireRole
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.sql.Connection
import java.sql.ResultSet
import java.sql.SQLException
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

@Serializable data class CustomerInput(val fullName:String,val phone:String,val address:String,val notes:String="") {
    fun normalized() = copy(fullName=fullName.trim(),phone=phone.trim(),address=address.trim(),notes=notes.trim())
    fun valid() = fullName.length in 1..200 && phone.length in 1..30 && address.length in 1..1000 && notes.length <= 5000
}
@Serializable data class CustomerRecord(val id:String,val fullName:String,val phone:String,val address:String,val notes:String,val active:Boolean,val createdAt:String,val updatedAt:String)
@Serializable data class CustomerStatus(val active:Boolean)
@Serializable data class ReportOrder(val id:String,val number:String,val status:String,val total:Long,val paid:Long,val outstanding:Long,val date:String)
@Serializable data class CustomerHistory(val count:Long,val total:Long,val paid:Long,val outstanding:Long,val orders:List<ReportOrder>)
@Serializable data class AuditEvent(val id:String,val type:String,val date:String,val amount:Long?,val actor:String?,val role:String?,val courierId:String?,val reference:String,val detail:String,val actorId:String?=null,val orderId:String?=null,val transactionId:String?=null,val withdrawalId:String?=null,val currency:String="USD",val previousStatus:String?=null,val newStatus:String?=null,val displayId:String="")
@Serializable data class RankedValue(val id:String,val name:String,val count:Long,val value:Long)
@Serializable data class TrendPoint(val day:String,val count:Long,val value:Long)
@Serializable data class CourierTotals(val id:String,val name:String,val completed:Long,val periodEarnings:Long,val totalEarnings:Long,val withdrawn:Long,val available:Long,val reserved:Long)
@Serializable data class Analytics(val statuses:Map<String,Long>,val total:Long,val paid:Long,val outstanding:Long,val cash:Long,val card:Long,val rewards:Long,val earnedRewards:Long,val expectedShare:Long,val overpaid:Long,val shortfall:Long,val products:List<RankedValue>,val couriers:List<CourierTotals>,val trend:List<TrendPoint>)

private fun ResultSet.customer() = CustomerRecord(getString("id"),getString("full_name"),getString("phone"),getString("address"),getString("notes"),getBoolean("is_active"),getString("created_at"),getString("updated_at"))
private fun ResultSet.rowsCustomer():List<CustomerRecord> = buildList { while(next()) add(customer()) }
private fun ApplicationCall.owner() = principal<AuthenticatedUser>()!!.scopeId
private fun ApplicationCall.uuid() = runCatching { UUID.fromString(parameters["id"]) }.getOrNull()
private fun ApplicationCall.offset() = (request.queryParameters["offset"] ?: "0").toIntOrNull()?.takeIf { it in 0..1000000 }
private fun ApplicationCall.range():Pair<OffsetDateTime,OffsetDateTime>? = runCatching {
    val from=OffsetDateTime.parse(request.queryParameters["from"])
    val to=OffsetDateTime.parse(request.queryParameters["to"])
    require(to.isAfter(from) && !to.isAfter(from.plusDays(367)))
    from to to
}.getOrNull()
private suspend fun ApplicationCall.invalid(message:String="Invalid request") = respond(HttpStatusCode.BadRequest,ErrorResponse(message))
private suspend fun ApplicationCall.missing() = respond(HttpStatusCode.NotFound,ErrorResponse("Customer not found"))
private suspend fun <T> readDb(ds:DataSource,block:(Connection)->T):T = withContext(Dispatchers.IO) {
    ds.connection.use { c -> c.isReadOnly=true; c.transactionIsolation=Connection.TRANSACTION_REPEATABLE_READ; c.autoCommit=false; try { block(c).also { c.commit() } } catch(e:Exception){ c.rollback(); throw e } }
}
private suspend fun <T> writeDb(ds:DataSource,block:(Connection)->T):T = withContext(Dispatchers.IO) { ds.connection.use(block) }
private suspend fun ApplicationCall.saveCustomer(ds:DataSource, id:UUID?) {
    val input=try { receive<CustomerInput>().normalized() } catch(e:kotlinx.coroutines.CancellationException){throw e} catch(_:Exception){invalid();return}
    if(!input.valid()){invalid("Invalid customer data");return}
    val manager=owner()
    try {
        val result=writeDb(ds){c ->
            val sql=if(id==null) "INSERT INTO customers(full_name,phone,address,notes,manager_id) VALUES (?,?,?,?,?) RETURNING *" else "UPDATE customers SET full_name=?,phone=?,address=?,notes=?,updated_at=NOW() WHERE manager_id=? AND id=? AND is_active RETURNING *"
            c.prepareStatement(sql).use { q -> q.setString(1,input.fullName);q.setString(2,input.phone);q.setString(3,input.address);q.setString(4,input.notes);q.setObject(5,manager); if(id!=null)q.setObject(6,id);q.executeQuery().use { if(it.next())it.customer() else null } }
        }
        if(result==null)missing() else respond(if(id==null)HttpStatusCode.Created else HttpStatusCode.OK,result)
    } catch(e:SQLException){ if(e.sqlState=="23505")respond(HttpStatusCode.Conflict,ErrorResponse("Customer already exists")) else throw e }
}

fun configureBusinessRoutes(app:Application,ds:DataSource) = app.routing {
    authenticate("orderflow-jwt") {
        route("/manager/customers") {
            get {
                if(!call.requireRole(UserRole.MANAGER))return@get
                val owner=call.owner();val offset=call.offset() ?: run {call.invalid();return@get}
                val search=call.request.queryParameters["q"]?.trim().orEmpty()
                val state=call.request.queryParameters["state"] ?: "ACTIVE"
                if(search.length>200 || state !in setOf("ACTIVE","ARCHIVED","ALL")){call.invalid();return@get}
                call.respond(readDb(ds){c -> c.prepareStatement("SELECT * FROM customers WHERE manager_id=? AND (?='ALL' OR is_active=(?='ACTIVE')) AND (position(lower(?) in lower(full_name || ' ' || display_id))>0 OR position(? in phone)>0 OR ?='') ORDER BY lower(full_name),id LIMIT 50 OFFSET ?").use {q->
                    q.setObject(1,owner);q.setString(2,state);q.setString(3,state);q.setString(4,search);q.setString(5,search);q.setString(6,search);q.setInt(7,offset);q.executeQuery().use {it.rowsCustomer()}
                }})
            }
            post { if(call.requireRole(UserRole.MANAGER))call.saveCustomer(ds,null) }
            patch("/{id}") {
                if(!call.requireRole(UserRole.MANAGER))return@patch
                val id=call.uuid() ?: run {call.invalid();return@patch};call.saveCustomer(ds,id)
            }
            patch("/{id}/status") {
                if(!call.requireRole(UserRole.MANAGER))return@patch
                val id=call.uuid() ?: run {call.invalid();return@patch}
                val input=try{call.receive<CustomerStatus>()}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){call.invalid();return@patch}
                val owner=call.owner()
                val row=writeDb(ds){c->c.prepareStatement("UPDATE customers SET is_active=?,updated_at=NOW() WHERE id=? AND manager_id=? RETURNING *").use{q->q.setBoolean(1,input.active);q.setObject(2,id);q.setObject(3,owner);q.executeQuery().use{if(it.next())it.customer() else null}}}
                if(row==null)call.missing() else call.respond(row)
            }
            get("/{id}/history") {
                if(!call.requireRole(UserRole.MANAGER))return@get
                val id=call.uuid() ?: run {call.invalid();return@get};val owner=call.owner();val offset=call.offset() ?: run {call.invalid();return@get}
                val history=readDb(ds){c->
                    val exists=c.prepareStatement("SELECT 1 FROM customers WHERE id=? AND manager_id=?").use{q->q.setObject(1,id);q.setObject(2,owner);q.executeQuery().use{it.next()}}
                    if(!exists)null else {
                        val sums=c.prepareStatement("SELECT count(*),COALESCE(sum(total_amount) FILTER(WHERE status<>'CANCELLED'),0),COALESCE(sum(paid_amount) FILTER(WHERE status<>'CANCELLED'),0),COALESCE(sum(outstanding) FILTER(WHERE status<>'CANCELLED'),0) FROM manager_order_financials WHERE manager_id=? AND customer_id=?").use{q->q.setObject(1,owner);q.setObject(2,id);q.executeQuery().use{r->check(r.next());(1..4).map{r.getLong(it)}}}
                        val orders=c.prepareStatement("SELECT f.*,o.display_id AS public_number FROM manager_order_financials f JOIN orders o ON o.id=f.id WHERE f.manager_id=? AND f.customer_id=? ORDER BY f.created_at DESC,f.id LIMIT 50 OFFSET ?").use{q->q.setObject(1,owner);q.setObject(2,id);q.setInt(3,offset);q.executeQuery().use{r->buildList{while(r.next())add(ReportOrder(r.getString("id"),r.getString("public_number"),r.getString("status"),r.getLong("total_amount"),r.getLong("paid_amount"),r.getLong("outstanding"),r.getString("created_at")))}}}
                        CustomerHistory(sums[0],sums[1],sums[2],sums[3],orders)
                    }
                }
                if(history==null)call.missing() else call.respond(history)
            }
        }
        get("/manager/financial-history") {
            if(!call.requireRole(UserRole.MANAGER))return@get
            val range=call.range() ?: run{call.invalid("Invalid date range");return@get};val owner=call.owner();val offset=call.offset() ?: run{call.invalid();return@get}
            val type=call.request.queryParameters["type"] ?: "ALL"
            val courier=call.request.queryParameters["courierId"]?.let { raw ->
                runCatching{UUID.fromString(raw)}.getOrNull() ?: readDb(ds){c->c.prepareStatement("SELECT id FROM users WHERE role='COURIER' AND display_id=?").use{q->q.setString(1,raw.uppercase());q.executeQuery().use{r->if(r.next())r.getObject(1,UUID::class.java) else null}}} ?: run {call.invalid("Invalid courier ID");return@get}
            }
            if(type !in setOf("ALL","PAYMENT","EARNING","WITHDRAWAL","PAYMENT_ISSUE")){call.invalid();return@get}
            call.respond(readDb(ds){c->financialHistory(c,owner,range,type,courier,offset)})
        }
        get("/manager/analytics") {
            if(!call.requireRole(UserRole.MANAGER))return@get
            val range=call.range() ?: run{call.invalid("Invalid date range");return@get};val owner=call.owner()
            call.respond(readDb(ds){c->analytics(c,owner,range)})
        }
    }
}

private fun financialHistory(c:Connection,owner:UUID,range:Pair<OffsetDateTime,OffsetDateTime>,type:String,courier:UUID?,offset:Int):List<AuditEvent> {
    // The source ledgers remain authoritative; no duplicated financial writes or inferred historical actor.
    val sql="""WITH events AS (
      SELECT p.id,p.audit_display_id AS display_id,'PAYMENT' AS kind,p.created_at,p.amount,p.received_by_user_id AS actor_id,o.courier_id,o.display_id AS reference,p.method AS detail,o.id AS order_id,NULL::uuid AS transaction_id,NULL::uuid AS withdrawal_id,NULL::text AS old_status,NULL::text AS new_status
      FROM payments p JOIN orders o ON o.id=p.order_id WHERE o.manager_id=?
      UNION ALL SELECT t.id,t.audit_display_id,'EARNING',t.created_at,t.amount,NULL::uuid,t.courier_id,o.display_id,'Confirmed courier reward',o.id,t.id,NULL::uuid,NULL::text,NULL::text
      FROM transactions t JOIN orders o ON o.id=t.order_id WHERE t.type='EARNING' AND o.manager_id=?
      UNION ALL SELECT h.id,h.display_id,'WITHDRAWAL',h.created_at,w.amount,h.changed_by_user_id,w.courier_id,w.display_id,
      COALESCE(h.old_status,'NEW') || ' -> ' || h.new_status || CASE WHEN h.new_scheduled_at IS NOT NULL THEN ' | Scheduled: ' || h.new_scheduled_at::text ELSE '' END,NULL::uuid,NULL::uuid,w.id,h.old_status::text,h.new_status::text
      FROM withdrawal_history h JOIN withdrawal_requests w ON w.id=h.withdrawal_request_id
      UNION ALL SELECT e.id,e.display_id,'PAYMENT_ISSUE',e.created_at,e.paid_amount,e.actor_id,o.courier_id,o.display_id,e.action || ' | outstanding cents: ' || e.outstanding_amount::text,o.id,NULL::uuid,NULL::uuid,NULL::text,e.action::text
      FROM order_payment_issue_events e JOIN orders o ON o.id=e.order_id WHERE o.manager_id=?
    ) SELECT e.*,u.first_name || ' ' || u.last_name AS actor,u.role FROM events e LEFT JOIN users u ON u.id=e.actor_id
    WHERE e.created_at>=? AND e.created_at<? AND (?='ALL' OR kind=?) AND (?::uuid IS NULL OR e.courier_id=?::uuid)
    ORDER BY e.created_at DESC,e.id LIMIT 50 OFFSET ?"""
    return c.prepareStatement(sql).use{q->
        q.setObject(1,owner);q.setObject(2,owner);q.setObject(3,owner);q.setObject(4,range.first);q.setObject(5,range.second);q.setString(6,type);q.setString(7,type);q.setObject(8,courier);q.setObject(9,courier);q.setInt(10,offset)
        q.executeQuery().use{r->buildList{while(r.next())add(AuditEvent(r.getString("id"),r.getString("kind"),r.getString("created_at"),r.getLong("amount"),r.getString("actor"),r.getString("role"),r.getString("courier_id"),r.getString("reference"),r.getString("detail"),r.getString("actor_id"),r.getString("order_id"),r.getString("transaction_id"),r.getString("withdrawal_id"),"USD",r.getString("old_status"),r.getString("new_status"),r.getString("display_id")))}}
    }
}
private fun analytics(c:Connection,owner:UUID,range:Pair<OffsetDateTime,OffsetDateTime>):Analytics {
    val where="manager_id=? AND created_at>=? AND created_at<?"
    fun bind(q:java.sql.PreparedStatement){q.setObject(1,owner);q.setObject(2,range.first);q.setObject(3,range.second)}
    val statuses=c.prepareStatement("SELECT status,count(*) FROM manager_order_financials WHERE $where GROUP BY status").use{q->bind(q);q.executeQuery().use{r->buildMap{while(r.next())put(r.getString(1),r.getLong(2))}}}
    val sums=c.prepareStatement("""SELECT COALESCE(sum(total_amount),0),COALESCE(sum(paid_amount),0),COALESCE(sum(outstanding),0),COALESCE(sum(cash_paid),0),COALESCE(sum(card_paid),0),COALESCE(sum(courier_reward),0),COALESCE(sum(courier_reward) FILTER(WHERE status='DELIVERED'),0),COALESCE(sum(total_amount-approved_shortfall-courier_reward),0),COALESCE(sum(overpaid),0),COALESCE(sum(approved_shortfall),0) FROM manager_order_financials WHERE $where AND status<>'CANCELLED'""").use{q->bind(q);q.executeQuery().use{r->check(r.next());(1..10).map{r.getLong(it)}}}
    val products=c.prepareStatement("""SELECT i.product_id, (array_agg(i.product_name ORDER BY o.created_at DESC,i.id))[1],sum(i.quantity),sum(i.quantity::numeric*i.unit_price) FROM order_items i JOIN orders o ON o.id=i.order_id WHERE o.manager_id=? AND o.created_at>=? AND o.created_at<? AND o.status='DELIVERED' GROUP BY i.product_id ORDER BY sum(i.quantity::numeric*i.unit_price) DESC,i.product_id""").use{q->bind(q);q.executeQuery().use{r->buildList{while(r.next())add(RankedValue(r.getString(1),r.getString(2),r.getLong(3),r.getLong(4)))}}}
    val couriers=c.prepareStatement("""SELECT u.id,u.first_name || ' ' || u.last_name,COALESCE(o.completed,0),COALESCE(o.earned,0),w.total_earnings,w.total_withdrawn,w.total_earnings-w.total_withdrawn-w.reserved_balance,w.reserved_balance FROM wallets w JOIN users u ON u.id=w.courier_id LEFT JOIN (SELECT courier_id,count(*) AS completed,sum(courier_reward) AS earned FROM manager_order_financials WHERE $where AND status='DELIVERED' GROUP BY courier_id)o ON o.courier_id=u.id ORDER BY COALESCE(o.completed,0) DESC,u.id""").use{q->bind(q);q.executeQuery().use{r->buildList{while(r.next())add(CourierTotals(r.getString(1),r.getString(2),r.getLong(3),r.getLong(4),r.getLong(5),r.getLong(6),r.getLong(7),r.getLong(8)))}}}
    val trend=c.prepareStatement("SELECT (created_at AT TIME ZONE 'UTC')::date AS day,count(*),COALESCE(sum(total_amount),0) FROM manager_order_financials WHERE $where AND status<>'CANCELLED' GROUP BY day ORDER BY day").use{q->bind(q);q.executeQuery().use{r->buildList{while(r.next())add(TrendPoint(r.getString(1),r.getLong(2),r.getLong(3)))}}}
    return Analytics(statuses,sums[0],sums[1],sums[2],sums[3],sums[4],sums[5],sums[6],sums[7],sums[8],sums[9],products,couriers,trend)
}
