package com.vknxworks.jellyctrl

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vknxworks.jellyctrl.ui.lock.AppLock
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory

class JellyCtrlApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    /** "Forgot PIN?" is finished here, before Android starts anything else of the app. */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        com.vknxworks.jellyctrl.data.lock.LockReset.finish(this)
    }

    override fun onCreate() {
        super.onCreate()
        AppStrings.context = this
        container = AppContainer(this)
        com.vknxworks.jellyctrl.data.lock.LockReset.tellIfFailed(this)
        // The app lock: lock when the app leaves the screen, or after the chosen time away.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                container.foreground.value = true
                AppLock.onForeground(container.lockEnabled, container.settings.settings.value.lockTimeout.millis)
            }

            override fun onStop(owner: LifecycleOwner) {
                container.foreground.value = false
                AppLock.onBackground(container.lockEnabled, container.settings.settings.value.lockTimeout.millis)
            }
        })
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DOWNLOADS, getString(R.string.channel_downloads), NotificationManager.IMPORTANCE_LOW)
        )
    }

    /** Coil shares the app's OkHttp client, so artwork and trickplay requests are authenticated by header. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
            .build()

    companion object {
        const val CHANNEL_DOWNLOADS = "downloads"
    }
}
