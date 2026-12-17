package com.example.orderflow.data.remote.api

import androidx.annotation.Keep
import retrofit2.Response
import retrofit2.http.*

@Keep data class CustomerInput(val fullName:String,val phone:String,val address:String,val notes:String="")
@Keep data class CustomerRecord(val id:String,val fullName:String,val phone:String,val address:String,val notes:String,val active:Boolean,val createdAt:String,val updatedAt:String)
@Keep data class CustomerStatus(val active:Boolean)
@Keep data class ReportOrder(val id:String,val number:String,val status:String,val total:Long,val paid:Long,val outstanding:Long,val date:String)
@Keep data class CustomerHistory(val count:Long,val total:Long,val paid:Long,val outstanding:Long,val orders:List<ReportOrder>)
@Keep data class AuditEvent(val id:String,val type:String,val date:String,val amount:Long?,val actor:String?,val role:String?,val courierId:String?,val reference:String,val detail:String,val actorId:String?=null,val orderId:String?=null,val transactionId:String?=null,val withdrawalId:String?=null,val currency:String="USD",val previousStatus:String?=null,val newStatus:String?=null,val displayId:String="")
@Keep data class RankedValue(val id:String,val name:String,val count:Long,val value:Long)
@Keep data class TrendPoint(val day:String,val count:Long,val value:Long)
@Keep data class CourierTotals(val id:String,val name:String,val completed:Long,val periodEarnings:Long,val totalEarnings:Long,val withdrawn:Long,val available:Long,val reserved:Long)
@Keep data class Analytics(val statuses:Map<String,Long>,val total:Long,val paid:Long,val outstanding:Long,val cash:Long,val card:Long,val rewards:Long,val earnedRewards:Long,val expectedShare:Long,val overpaid:Long,val shortfall:Long,val products:List<RankedValue>,val couriers:List<CourierTotals>,val trend:List<TrendPoint>)

interface BusinessApi {
    @GET("manager/customers") suspend fun customers(@Header("Authorization") auth:String,@Query("q") search:String,@Query("state") state:String,@Query("offset") offset:Int):Response<List<CustomerRecord>>
    @POST("manager/customers") suspend fun create(@Header("Authorization") auth:String,@Body input:CustomerInput):Response<CustomerRecord>
    @PATCH("manager/customers/{id}") suspend fun update(@Header("Authorization") auth:String,@Path("id") id:String,@Body input:CustomerInput):Response<CustomerRecord>
    @PATCH("manager/customers/{id}/status") suspend fun status(@Header("Authorization") auth:String,@Path("id") id:String,@Body input:CustomerStatus):Response<CustomerRecord>
    @GET("manager/customers/{id}/history") suspend fun history(@Header("Authorization") auth:String,@Path("id") id:String,@Query("offset") offset:Int):Response<CustomerHistory>
    @GET("manager/financial-history") suspend fun audit(@Header("Authorization") auth:String,@Query("from") from:String,@Query("to") to:String,@Query("type") type:String,@Query("courierId") courier:String?,@Query("offset") offset:Int):Response<List<AuditEvent>>
    @GET("manager/analytics") suspend fun analytics(@Header("Authorization") auth:String,@Query("from") from:String,@Query("to") to:String):Response<Analytics>
}
