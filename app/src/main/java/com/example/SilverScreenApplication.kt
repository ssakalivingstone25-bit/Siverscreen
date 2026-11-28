package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.notifications.SilverScreenNotifications

class SilverScreenApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        installCrashGuardLogger()
        runCatching {
            SilverScreenNotifications.ensureChannels(this)
        }.onFailure { err ->
            Log.w(TAG, "Unable to initialize notification channels", err)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .allowHardware(true)
            .allowRgb565(true)
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
    }

    private fun installCrashGuardLogger() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(TAG, "Uncaught exception on thread ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val TAG = "SilverScreenApp"
    }
}
