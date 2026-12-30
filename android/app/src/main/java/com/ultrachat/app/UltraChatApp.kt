package com.ultrachat.app

import android.app.Application
import android.os.Bundle
import com.ultrachat.app.notify.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class UltraChatApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile var isForeground: Boolean = false
        private set

    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var resumed = 0
            override fun onActivityStarted(activity: android.app.Activity) {
                resumed++
                isForeground = resumed > 0
            }
            override fun onActivityStopped(activity: android.app.Activity) {
                resumed--
                isForeground = resumed > 0
            }
            override fun onActivityCreated(a: android.app.Activity, s: Bundle?) {}
            override fun onActivityResumed(a: android.app.Activity) {}
            override fun onActivityPaused(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, s: Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
    }
}
