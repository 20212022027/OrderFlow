package com.orderflow.orders

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.requireRole
import com.orderflow.notifications.NotificationRepository
import com.orderflow.notifications.NotificationType
import com.orderflow.notifications.OrderNotificationService
import com.orderflow.users.UserRole
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.UUID
import javax.sql.DataSource

@Serializable data class EditOrderItem(val productId:String,val quantity:Int)
@Serializable data class EditOrderRequest(val expectedItems:List<EditOrderItem>,val items:List<EditOrderItem>,val expectedStatus:String,val expectedCourierId:String?=null,val expectedCourierReward:Long?=null,val courierReward:Long?=null)
@Serializable data class OrderEditResponse(val orderId:String,val status:String,val message:String)

internal fun Application.configureOrderEditRoutes(ds:DataSource)=routing {
    authenticate("orderflow-jwt") {
        put("/manager/orders/{id}/items") {
            if(!call.requireRole(UserRole.MANAGER))return@put
            val id=runCatching{UUID.fromString(call.parameters["id"])}.getOrNull()
            val input=try{call.receive<EditOrderRequest>()}catch(e:CancellationException){throw e}catch(_:Exception){call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid items"));return@put}
            val old=parseOrderItems(input.expectedItems);val next=parseOrderItems(input.items)
            val courier=runCatching{input.expectedCourierId?.let(UUID::fromString)}
            if(id==null||old==null||next==null||courier.isFailure||input.expectedStatus !in setOf("AVAILABLE","ACCEPTED") || (input.expectedCourierReward==null)!=(input.courierReward==null) || (input.courierReward?:0L)<0L || (input.expectedCourierReward?:0L)<0L){
                call.respond(HttpStatusCode.BadRequest,ErrorResponse("Invalid edit request"));return@put
            }
            val result=editOrderItems(ds,call.principal<AuthenticatedUser>()!!,id,input.expectedStatus,courier.getOrNull(),old,next,input.expectedCourierReward,input.courierReward)
            if(result)call.respond(OrderEditResponse(id.toString(),"AVAILABLE","Order updated"))
            else call.respond(HttpStatusCode.Conflict,ErrorResponse("Order changed or financial constraints prevent editing (courier reward maximum 20% of order total). Refresh."))
        }
    }
}
private fun parseOrderItems(items:List<EditOrderItem>):Map<UUID,Int>?=runCatching{
    require(items.size in 1..100&&items.all{it.quantity in 1..10000})
    items.associate{UUID.fromString(it.productId) to it.quantity}.also{require(it.size==items.size)}
}.getOrNull()
private suspend fun editOrderItems(ds:DataSource,user:AuthenticatedUser,id:UUID,expectedStatus:String,expectedCourier:UUID?,old:Map<UUID,Int>,next:Map<UUID,Int>,expectedReward:Long?,newReward:Long?):Boolean=withContext(Dispatchers.IO){
    ds.connection.use{c->c.autoCommit=false
        try{
            val valid=c.prepareStatement("SELECT id FROM users WHERE id=? AND auth_version=? AND role='MANAGER' AND is_active AND NOT must_change_password AND coalesce(business_owner_id,id)=? FOR SHARE").use{s->s.setObject(1,user.id);s.setLong(2,user.authVersion);s.setObject(3,user.scopeId);s.executeQuery().use{it.next()}}
            if(!valid){c.rollback();return@withContext false}
            val locked=c.prepareStatement("SELECT status,courier_id,courier_reward,delivery_method,payment_issue_status FROM orders WHERE id=? AND manager_id=? FOR UPDATE").use{s->s.setObject(1,id);s.setObject(2,user.scopeId);s.executeQuery().use{r->if(r.next())listOf(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5))else null}}
            if(locked==null||locked[0]!=expectedStatus||locked[1]!=expectedCourier?.toString()||locked[4]!=null){c.rollback();return@withContext false}
            val existing=c.prepareStatement("SELECT product_id,id,product_name,quantity,unit_price FROM order_items WHERE order_id=?").use{s->s.setObject(1,id);s.executeQuery().use{r->buildMap{while(r.next())put(r.getObject(1,UUID::class.java),OrderItemRecord(r.getObject(2,UUID::class.java),r.getObject(1,UUID::class.java),r.getString(3),r.getInt(4),r.getLong(5)))}}}
            val currentReward=locked[2]!!.toLong()
            val reward=newReward?:currentReward
            if(existing.mapValues{it.value.quantity}!=old || (expectedReward!=null && expectedReward!=currentReward) || (old==next && reward==currentReward) || (locked[3]=="SELF_PICKUP" && reward!=0L)){c.rollback();return@withContext false}
            val items=mutableListOf<OrderItemRecord>()
            for((productId,quantity) in next.entries.sortedBy{it.key}){
                val current=existing[productId]
                // Keep old names/prices for retained items; new or increased quantities require an active product.
                if(current!=null&&quantity<=current.quantity){items.add(current.copy(quantity=quantity));continue}
                val product=c.prepareStatement("SELECT name,price FROM products WHERE id=? AND is_active FOR SHARE").use{s->s.setObject(1,productId);s.executeQuery().use{r->if(r.next())r.getString(1) to r.getLong(2)else null}}
                if(product==null){c.rollback();return@withContext false}
                items.add(current?.copy(quantity=quantity)?:OrderItemRecord(UUID.randomUUID(),productId,product.first,quantity,product.second))
            }
            val total=try{items.fold(0L){sum,item->Math.addExact(sum,item.totalPrice)}}catch(_:ArithmeticException){c.rollback();return@withContext false}
            val paid=c.prepareStatement("SELECT coalesce(sum(amount),0) FROM payments WHERE order_id=?").use{s->s.setObject(1,id);s.executeQuery().use{r->r.next();r.getBigDecimal(1)}}
            if(!CourierRewardPolicy.allows(total,reward)||paid>java.math.BigDecimal.valueOf(total)){c.rollback();return@withContext false}
            for(item in existing.values.filter{it.productId !in next})c.prepareStatement("DELETE FROM order_items WHERE id=?").use{s->s.setObject(1,item.id);s.executeUpdate()}
            for(item in items){
                if(item.productId in existing)c.prepareStatement("UPDATE order_items SET quantity=? WHERE id=?").use{s->s.setInt(1,item.quantity);s.setObject(2,item.id);s.executeUpdate()}
                else c.prepareStatement("INSERT INTO order_items(id,order_id,product_id,product_name,quantity,unit_price) VALUES(?,?,?,?,?,?)").use{s->s.setObject(1,item.id);s.setObject(2,id);s.setObject(3,item.productId);s.setString(4,item.productName);s.setInt(5,item.quantity);s.setLong(6,item.unitPrice);s.executeUpdate()}
            }
            c.prepareStatement("UPDATE orders SET status='AVAILABLE',courier_id=NULL,accepted_at=NULL,courier_reward=?,updated_at=now() WHERE id=?").use{s->s.setLong(1,reward);s.setObject(2,id);check(s.executeUpdate()==1)}
            expectedCourier?.let{NotificationRepository(ds).insertNotification(c,it,NotificationType.ORDER_UPDATED,"Order updated","The manager changed the order items or courier reward. The order was released; review it before accepting again.",id)}
            if(locked[3]=="COURIER_DELIVERY")OrderNotificationService.notifyNewOrder(c,id,expectedCourier)
            c.commit();true
        }catch(e:Exception){c.rollback();throw e}
    }
}
