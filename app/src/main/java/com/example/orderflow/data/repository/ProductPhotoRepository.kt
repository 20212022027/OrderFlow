package com.example.orderflow.data.repository
import com.example.orderflow.data.remote.api.ProductApi
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.ApiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

class ProductPhotoRepository(private val api:ProductApi,private val executor:AuthorizedApiExecutor) {
    suspend fun photo(id:String):ApiResult<ByteArray> = withContext(Dispatchers.IO) {
        executor.execute({api.photo(it,id)}){body->body.use{require(it.contentLength()<=2_097_152L);val source=it.source();require(!source.request(2_097_153L));source.readByteArray()}}
    }
    suspend fun upload(id:String,bytes:ByteArray):ApiResult<Unit> = executor.execute({api.uploadPhoto(it,id,bytes.toRequestBody("image/jpeg".toMediaType()))}){Unit}
    suspend fun remove(id:String):ApiResult<Unit> = executor.execute({api.deletePhoto(it,id)}){Unit}
}
