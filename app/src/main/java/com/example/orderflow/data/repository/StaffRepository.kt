package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.*
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor

class StaffRepository(private val api:StaffApi,private val executor:AuthorizedApiExecutor) {
    suspend fun list()=executor.execute({api.list(it)},{it})
    suspend fun save(id:String?,input:StaffInput)=executor.execute({if(id==null)api.create(it,input) else api.edit(it,id,input)},{it})
    suspend fun action(id:String,action:String)=executor.execute({api.action(it,id,StaffAction(action))},{it})
    suspend fun labels(ids:List<String>)=executor.execute({api.labels(it,DisplayIdRequest(ids))},{it.labels})
}
