package com.matchora.app

import androidx.compose.ui.window.ComposeUIViewController

fun MainViewController(): platform.UIKit.UIViewController {
    val defaults = platform.Foundation.NSUserDefaults.standardUserDefaults
    val onSimulator = platform.Foundation.NSProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] != null
    if (onSimulator) com.matchora.app.data.DeviceEventBridge.launchHints = listOf("mxTab", "mxSub", "mxSheet")
        .mapNotNull { key -> defaults.stringForKey(key)?.let { key to it } }.toMap()
    return ComposeUIViewController { App() }
}
