package com.matchora.app.data

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual suspend fun authenticateInBrowser(url: String): String = withTimeout(5 * 60 * 1000L) {
    val main = Handler(Looper.getMainLooper())
    val activity = AndroidBackendRuntime.currentActivity
    var stopWatching: () -> Unit = {}
    try {
        suspendCancellableCoroutine { continuation ->
            val callback: (String) -> Unit = { result -> if (continuation.isActive) continuation.resume(result) }
            BrowserAuthCallback.handler = callback
            continuation.invokeOnCancellation { if (BrowserAuthCallback.handler === callback) BrowserAuthCallback.handler = null }
            // The browser never reports that the person gave up, so coming back to the app and staying there counts as it.
            val watch = BrowserReturnWatch()
            val giveUp = Runnable {
                if (watch.abandoned(SystemClock.elapsedRealtime()) && continuation.isActive)
                    continuation.resumeWithException(BackendFailure("AUTH_CANCELLED", "Giriş iptal edildi."))
            }
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) { watch.paused(); main.removeCallbacks(giveUp) }
                else if (event == Lifecycle.Event.ON_RESUME) { watch.resumed(SystemClock.elapsedRealtime()); main.postDelayed(giveUp, watch.graceMillis) }
            }
            main.post {
                val lifecycle = activity?.lifecycle
                if (continuation.isActive && lifecycle != null) {
                    lifecycle.addObserver(observer)
                    // Already behind the browser by the time the watch starts: that pause will not be reported again.
                    if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) watch.paused()
                }
            }
            stopWatching = { main.post { main.removeCallbacks(giveUp); activity?.lifecycle?.removeObserver(observer) } }
            try {
                require(Uri.parse(url).scheme == "https")
                AndroidBackendRuntime.context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                if (BrowserAuthCallback.handler === callback) BrowserAuthCallback.handler = null
                continuation.resumeWithException(BackendFailure("BROWSER_UNAVAILABLE", "Giriş penceresi açılamadı. Cihazında bir tarayıcı bulunduğunu kontrol et."))
            }
        }.also { BrowserAuthCallback.handler = null }
    } finally {
        stopWatching()
    }
}
