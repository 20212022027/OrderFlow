package com.example.orderflow.data.remote.api

import androidx.annotation.Keep
import retrofit2.Response
import retrofit2.http.*

@Keep data class StaffAccount(val id:String,val displayId:String,val firstName:String,val lastName:String,val phoneNumber:String,val accessCode:String,val status:String,val lastLoginAt:String?,val mustChangePassword:Boolean,val owner:Boolean)
@Keep data class StaffList(val canManage:Boolean,val accounts:List<StaffAccount>)
@Keep data class StaffInput(val firstName:String,val lastName:String,val phoneNumber:String,val accessCode:String?)
@Keep data class StaffAction(val action:String)
@Keep data class StaffResult(val account:StaffAccount,val temporaryPassword:String?)
@Keep data class DisplayIdRequest(val ids:List<String>)
@Keep data class DisplayIdResponse(val labels:Map<String,String>)

interface StaffApi {
    @GET("manager/staff") suspend fun list(@Header("Authorization") auth:String):Response<StaffList>
    @POST("manager/staff") suspend fun create(@Header("Authorization") auth:String,@Body input:StaffInput):Response<StaffResult>
    @PATCH("manager/staff/{id}") suspend fun edit(@Header("Authorization") auth:String,@Path("id") id:String,@Body input:StaffInput):Response<StaffResult>
    @POST("manager/staff/{id}/action") suspend fun action(@Header("Authorization") auth:String,@Path("id") id:String,@Body input:StaffAction):Response<StaffResult>
    @POST("auth/display-ids") suspend fun labels(@Header("Authorization") auth:String,@Body input:DisplayIdRequest):Response<DisplayIdResponse>
}
