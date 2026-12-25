package com.matchora.app

import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    // Applied to the whole context, so sheets and dialogs (their own windows) use the same scale.
    override fun attachBaseContext(newBase: Context) {
        val system = newBase.resources.configuration
        val scale = com.matchora.app.state.phoneUiScale(system.smallestScreenWidthDp, system.densityDpi, system.fontScale)
        val override = Configuration().apply { densityDpi = scale.densityDpi; fontScale = scale.fontScale }
        super.attachBaseContext(newBase.createConfigurationContext(override))
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.matchora.app.data.AndroidBackendRuntime.context = applicationContext
        com.matchora.app.data.AndroidBackendRuntime.currentActivity = this
        com.matchora.app.data.initializePush()
        if (savedInstanceState == null) {
            handleNotification(intent)
            intent?.dataString?.let(com.matchora.app.data.DeviceEventBridge::openUrl)
        }
        setContent { App() }
    }
    override fun onDestroy() {
        if (com.matchora.app.data.AndroidBackendRuntime.currentActivity === this) {
            com.matchora.app.data.AndroidBackendRuntime.currentActivity = null
        }
        super.onDestroy()
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotification(intent)
        intent.dataString?.let(com.matchora.app.data.DeviceEventBridge::openUrl)
    }
    private fun handleNotification(intent: Intent?) {
        intent?.getStringExtra("destination")?.let { destination ->
            com.matchora.app.data.DeviceEventBridge.openPushNotification(
                destination,
                intent.getStringExtra("targetId").orEmpty(),
                intent.getStringExtra("notificationId").orEmpty()
            )
        }
    }
}
