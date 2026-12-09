
package com.example.orderflow

import android.app.Application
import com.example.orderflow.di.AppContainer

class OrderFlowApplication : Application() {

    val container: AppContainer by lazy {

        AppContainer(this)
    }
}
