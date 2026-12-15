package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.ProfileApi
import com.example.orderflow.data.remote.dto.ChangePasswordRequestDto
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.OffsetDateTime

class ProfileRepository(private val api: ProfileApi, private val executor: AuthorizedApiExecutor) {
    suspend fun profile(session: AuthSession): ApiResult<AccountProfile> = executor.execute({ api.profile(it) }) { p ->
        require(p.userId == session.userId && p.role == session.role.name)
        AccountProfile(session.userId, session.role, requireNotNull(p.firstName), requireNotNull(p.lastName), requireNotNull(p.phoneNumber), requireNotNull(p.accessCode),
            OffsetDateTime.parse(requireNotNull(p.createdAt)).toInstant().toEpochMilli(), p.lastLoginAt?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() }, requireNotNull(p.hasPhoto))
    }
    suspend fun photo(): ApiResult<ByteArray> = withContext(Dispatchers.IO) {
        executor.execute({ api.photo(it) }) { body -> body.use {
            require(it.contentLength() <= 2_097_152L); val source = it.source(); require(!source.request(2_097_153L)); source.readByteArray()
        } }
    }
    suspend fun upload(bytes: ByteArray): ApiResult<Unit> = executor.execute({ api.upload(it, bytes.toRequestBody("image/jpeg".toMediaType())) }) { require(!it.message.isNullOrBlank()); Unit }
    suspend fun remove(): ApiResult<Unit> = executor.execute({ api.remove(it) }) { require(!it.message.isNullOrBlank()); Unit }
    suspend fun changePassword(current: String, next: String): ApiResult<Unit> = executor.execute({ api.changePassword(it, ChangePasswordRequestDto(current, next)) }) { require(!it.message.isNullOrBlank()); Unit }
}
