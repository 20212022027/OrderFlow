package com.example.orderflow.data.remote.api
import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.*
@Keep data class NotificationDto(
    @SerializedName("id") val id: String?, @SerializedName("userId") val userId: String?,
    @SerializedName("type") val type: String?, @SerializedName("title") val title: String?, @SerializedName("message") val message: String?,
    @SerializedName("orderId") val orderId: String?, @SerializedName("isRead") val isRead: Boolean?,
    @SerializedName("createdAt") val createdAt: String?
)
@Keep data class NotificationReadDto(@SerializedName("notificationId") val notificationId: String?, @SerializedName("isRead") val isRead: Boolean?)
@Keep data class NotificationAllDto(@SerializedName("updatedCount") val updatedCount: Int?)
@Keep data class NotificationCountDto(@SerializedName("unreadCount") val unreadCount: Long?)
@Keep data class PushDeviceDto(@SerializedName("token") val token: String)
interface NotificationsApi {
    @PUT("notifications/push-device") suspend fun registerPush(@Header("Authorization") auth: String,@Body body: PushDeviceDto): Response<Unit>
    @POST("notifications/push-device/remove") suspend fun removePush(@Header("Authorization") auth: String,@Body body: PushDeviceDto): Response<Unit>
    @GET("notifications/unread-count") suspend fun count(@Header("Authorization") auth: String): Response<NotificationCountDto>
    @GET("notifications") suspend fun list(@Header("Authorization") auth: String,@Query("unreadOnly") unread: Boolean,@Query("limit") limit: Int,@Query("offset") offset: Int): Response<List<NotificationDto>>
    @PATCH("notifications/{id}/read") suspend fun read(@Header("Authorization") auth: String,@Path("id") id: String): Response<NotificationReadDto>
    @PATCH("notifications/read-all") suspend fun readAll(@Header("Authorization") auth: String): Response<NotificationAllDto>
}
