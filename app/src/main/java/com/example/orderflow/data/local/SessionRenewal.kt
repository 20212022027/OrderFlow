package com.example.orderflow.data.local

import android.os.SystemClock
import com.example.orderflow.data.remote.api.AuthApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull

/** Explicit user activity only. Polling, FCM and other background traffic never renew a session. */
class SessionRenewal(private val storage:SecureTokenStorage,private val api:AuthApi) {
    private val mutex=Mutex()
    private var lastAttempt:Long=Long.MIN_VALUE
    private var lastBinding:String?=null
    suspend fun activity(force:Boolean=false) {
        if(!mutex.tryLock())return
        try{
            val session=storage.getSession()?:return
            val binding=com.example.orderflow.push.PushRules.binding(session.accessToken)
            val now=SystemClock.elapsedRealtime()
            if(!force&&binding==lastBinding&&lastAttempt!=Long.MIN_VALUE&&now-lastAttempt<60_000)return
            lastAttempt=now;lastBinding=binding
            val sentAt=System.currentTimeMillis()
            val response=withTimeoutOrNull(8_000){api.renew("Bearer ${session.accessToken}")}?:return
            if(response.code()==401){response.errorBody()?.close();storage.clearSessionIfCurrent(session);return}
            if(!response.isSuccessful){response.errorBody()?.close();return}
            val body=response.body()?:return
            val token=body.accessToken?:return
            val expires=body.expiresIn?:return
            if(expires!=3600L||token.isBlank())return
            val renewed=StoredSession(token,sentAt+expires*1000L)
            if(storage.renewIfCurrent(session,renewed))lastBinding=com.example.orderflow.push.PushRules.binding(token)
        }catch(e:CancellationException){throw e}catch(_:Exception){/* original JWT remains valid until its expiry */}finally{mutex.unlock()}
    }
    suspend fun checkExpiry(){storage.getSession()}
}
