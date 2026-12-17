package com.orderflow.users

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.requireRole
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.receive
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.UUID
import javax.sql.DataSource

@Serializable data class DisplayIdRequest(val ids:List<String>)
@Serializable data class DisplayIdResponse(val labels:Map<String,String>)

// Only return identifiers for records the role can access, never expose a UUID directory.
fun configureDisplayIdRoutes(app:Application,ds:DataSource)=app.routing {
    authenticate("orderflow-jwt") {
        post("/auth/display-ids") {
            val viewer=call.principal<AuthenticatedUser>()!!
            if(!call.requireRole(viewer.role))return@post
            val input=try{call.receive<DisplayIdRequest>()}catch(e:CancellationException){throw e}catch(_:Exception){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid identifiers"));return@post}
            if(input.ids.size !in 1..100){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Provide 1 to 100 IDs"));return@post}
            val ids=try{input.ids.map{UUID.fromString(it)}.distinct()}catch(_:IllegalArgumentException){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid identifier"));return@post}
            val labels=withContext(Dispatchers.IO){ds.connection.use{c->
                val sql="""WITH requested AS (SELECT unnest(?::uuid[]) AS id),
                    v AS (SELECT id,role,coalesce(business_owner_id,id) AS scope FROM users WHERE id=? AND auth_version=? AND is_active AND NOT must_change_password),
                    visible_orders AS (SELECT o.* FROM orders o CROSS JOIN v WHERE (v.role='MANAGER' AND o.manager_id=v.scope) OR (v.role='COURIER' AND (o.courier_id=v.id OR (o.status='AVAILABLE' AND o.courier_id IS NULL AND o.delivery_method='COURIER_DELIVERY')))),
                    own_orders AS (SELECT o.* FROM visible_orders o CROSS JOIN v WHERE v.role='MANAGER' OR o.courier_id=v.id),
                    visible_withdrawals AS (SELECT w.* FROM withdrawal_requests w CROSS JOIN v WHERE v.role='MANAGER' OR w.courier_id=v.id),
                    visible_users AS (SELECT u.* FROM users u CROSS JOIN v WHERE u.id=v.id OR (v.role='MANAGER' AND (u.role='COURIER' OR u.id=v.scope OR u.business_owner_id=v.scope)) OR u.id IN (SELECT received_by_user_id FROM payments WHERE order_id IN (SELECT id FROM own_orders)) OR u.id IN (SELECT changed_by_user_id FROM withdrawal_history WHERE withdrawal_request_id IN(SELECT id FROM visible_withdrawals))),
                    labels AS (
                    SELECT id,display_id FROM visible_users WHERE id IN(SELECT id FROM requested)
                    UNION ALL SELECT p.id,p.display_id FROM products p CROSS JOIN v WHERE p.id IN(SELECT id FROM requested) AND (v.role='MANAGER' OR EXISTS(SELECT 1 FROM order_items i JOIN own_orders o ON o.id=i.order_id WHERE i.product_id=p.id))
                    UNION ALL SELECT c.id,c.display_id FROM customers c CROSS JOIN v WHERE c.id IN(SELECT id FROM requested) AND v.role='MANAGER' AND c.manager_id=v.scope
                    UNION ALL SELECT id,display_id FROM visible_orders WHERE id IN(SELECT id FROM requested)
                    UNION ALL SELECT p.id,p.display_id FROM payments p WHERE p.id IN(SELECT id FROM requested) AND p.order_id IN(SELECT id FROM own_orders)
                    UNION ALL SELECT w.id,w.display_id FROM wallets w CROSS JOIN v WHERE w.id IN(SELECT id FROM requested) AND (v.role='MANAGER' OR w.courier_id=v.id)
                    UNION ALL SELECT id,display_id FROM visible_withdrawals WHERE id IN(SELECT id FROM requested)
                    UNION ALL SELECT t.id,t.display_id FROM transactions t CROSS JOIN v WHERE t.id IN(SELECT id FROM requested) AND (v.role='MANAGER' OR t.courier_id=v.id)
                    UNION ALL SELECT n.id,n.display_id FROM notifications n CROSS JOIN v WHERE n.id IN(SELECT id FROM requested) AND n.user_id=v.id
                    UNION ALL SELECT h.id,h.display_id FROM withdrawal_history h WHERE h.id IN(SELECT id FROM requested) AND h.withdrawal_request_id IN(SELECT id FROM visible_withdrawals)
                    UNION ALL SELECT e.id,e.display_id FROM order_payment_issue_events e CROSS JOIN v WHERE e.id IN(SELECT id FROM requested) AND v.role='MANAGER' AND e.order_id IN(SELECT id FROM own_orders)
                    UNION ALL SELECT a.id,a.display_id FROM courier_account_activity a CROSS JOIN v WHERE a.id IN(SELECT id FROM requested) AND v.role='MANAGER'
                    UNION ALL SELECT i.id,i.display_id FROM order_items i WHERE i.id IN(SELECT id FROM requested) AND i.order_id IN(SELECT id FROM own_orders)
                    ) SELECT id,display_id FROM labels"""
                val array=c.createArrayOf("uuid",ids.toTypedArray());try{c.prepareStatement(sql).use{q->q.setArray(1,array);q.setObject(2,viewer.id);q.setLong(3,viewer.authVersion);q.executeQuery().use{r->buildMap{while(r.next())put(r.getString(1),r.getString(2))}}}}finally{array.free()}
            }}
            call.response.headers.append(HttpHeaders.CacheControl,"no-store")
            call.respond(DisplayIdResponse(labels))
        }
    }
}
