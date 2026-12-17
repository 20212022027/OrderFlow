package com.example.orderflow.ui.components

import androidx.compose.runtime.*
import com.example.orderflow.data.repository.StaffRepository
import com.example.orderflow.domain.model.ApiResult

internal val LocalIdResolver=compositionLocalOf<IdResolver?>{null}
internal class IdResolver(private val repository:StaffRepository){
    val labels=mutableStateMapOf<String,String>()
    private val mutex=kotlinx.coroutines.sync.Mutex()
    private val pending=linkedSetOf<String>()
    suspend fun load(id:String){
        if(labels.containsKey(id))return
        pending.add(id)
        kotlinx.coroutines.delay(35)
        mutex.lock()
        try {
            while(pending.isNotEmpty()){
                val ids=pending.take(100)
                pending.removeAll(ids.toSet())
                when(val r=repository.labels(ids)){
                    is ApiResult.Success -> ids.forEach{labels[it]=r.data[it]?:"Not available"}
                    is ApiResult.Failure -> Unit
                }
            }
        } finally { mutex.unlock() }
    }
}
internal fun technicalUuid(value:String):Boolean = value.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))
@Composable internal fun readableId(id:String?):String {
    if(id.isNullOrBlank())return "—"
    if(!technicalUuid(id))return id
    val resolver=LocalIdResolver.current
    var loading by remember(resolver,id){mutableStateOf(true)}
    LaunchedEffect(resolver,id){try{resolver?.load(id)}finally{loading=false}}
    return resolver?.labels?.get(id)?:if(loading)"…" else "Not available"
}
