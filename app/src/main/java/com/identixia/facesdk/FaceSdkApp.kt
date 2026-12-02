package com.identixia.facesdk

import android.app.Application
import android.util.Log
import com.identixia.facesdk.engine.FaceSdkConfig
import com.identixia.facesdk.engine.IdentixiaFaceSdk
import com.identixia.facesdk.engine.SdkStatus
import com.identixia.facesdk.data.FaceStore
import com.identixia.facesdk.data.AppSettings
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The sample's service locator. A demo with four singletons does not need a DI graph, and a
 * reader looking for "where does the engine get started" should find it in one file.
 */
class FaceSdkApp : Application() {

    val settings: AppSettings by lazy { AppSettings(this) }
    val gallery: FaceStore by lazy { FaceStore.get(this) }

    private val crashHandler = CoroutineExceptionHandler { _, t ->
        Log.e(TAG, "Uncaught coroutine failure", t)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + crashHandler)

    override fun onCreate() {
        super.onCreate()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            Log.e(TAG, "Uncaught exception on ${thread.name}", error)
            previous?.uncaughtException(thread, error)
        }
        scope.launch { startEngine() }
    }

    companion object {
        private const val TAG = "IdentixiaDemo"
    }

    /**
     * Activates and initializes the SDK.
     *
     * The key comes from settings when the user has entered one, and otherwise from
     * [DemoLicense]. Activation is stored on the device by the SDK, so a re-run only needs
     * `init` — but calling `activate` again is cheap and keeps a single code path, which
     * matters more here than saving a few milliseconds at launch.
     */
    suspend fun startEngine(): SdkStatus {
        val saved = settings.flow.first()
        val key = saved.licenseKey.ifBlank { DemoLicense.KEY }
        val status = IdentixiaFaceSdk.initialize(
            this,
            FaceSdkConfig(licenseKey = key, threadCount = saved.threadCount),
        )
        if (status == SdkStatus.READY && saved.licenseKey.isBlank()) {
            settings.setLicense("", activated = true)
        }
        return status
    }
}
