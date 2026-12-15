package com.example.orderflow.data.repository
import com.example.orderflow.data.remote.api.NotificationsApi
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import java.time.OffsetDateTime
import java.util.UUID

data class InAppNotification(val id: String,val type: String,val title: String,val message: String,val orderId: String?,val read: Boolean,val createdAt: Long)
class NotificationsRepository(private val api: NotificationsApi,private val executor: AuthorizedApiExecutor) {
    suspend fun count() = executor.execute({ api.count(it) }) { requireNotNull(it.unreadCount).also { n -> require(n >= 0) } }
    suspend fun list(owner: String,unread: Boolean,offset: Int) = executor.execute({ api.list(it,unread,50,offset) }) { rows ->
        rows.map { n ->
            require(n.userId == owner); val id = UUID.fromString(requireNotNull(n.id)).toString()
            InAppNotification(id,requireNotNull(n.type),requireNotNull(n.title),requireNotNull(n.message),n.orderId?.let { UUID.fromString(it).toString() },requireNotNull(n.isRead),OffsetDateTime.parse(requireNotNull(n.createdAt)).toInstant().toEpochMilli())
        }
    }
    suspend fun read(id: String) = executor.execute({ api.read(it,id) }) { require(it.notificationId == id && it.isRead == true); Unit }
    suspend fun readAll() = executor.execute({ api.readAll(it) }) { require(requireNotNull(it.updatedCount)>=0); Unit }
}
