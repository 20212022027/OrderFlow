package com.example.orderflow.data.repository
import com.example.orderflow.data.remote.api.*
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor

class BusinessRepository(private val api:BusinessApi,private val executor:AuthorizedApiExecutor) {
    suspend fun customers(q:String,state:String,offset:Int)=executor.execute({api.customers(it,q,state,offset)},{it})
    suspend fun save(id:String?,input:CustomerInput)=executor.execute({if(id==null)api.create(it,input) else api.update(it,id,input)},{it})
    suspend fun status(id:String,active:Boolean)=executor.execute({api.status(it,id,CustomerStatus(active))},{it})
    suspend fun history(id:String,offset:Int)=executor.execute({api.history(it,id,offset)},{it})
    suspend fun audit(from:String,to:String,type:String,courier:String?,offset:Int)=executor.execute({api.audit(it,from,to,type,courier,offset)},{it})
    suspend fun analytics(from:String,to:String)=executor.execute({api.analytics(it,from,to)},{it})
}
