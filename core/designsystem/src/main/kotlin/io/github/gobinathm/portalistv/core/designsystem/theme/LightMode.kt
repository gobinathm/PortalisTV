package io.github.gobinathm.portalistv.core.designsystem.theme

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether the screens draw less: a flat backdrop and no focus animations. On for TVs with
 * [LOW_MEMORY_BYTES] of memory or less, such as a Chromecast with Google TV HD, where the system
 * leaves little room and the GPU little time. Provided by [PortalisTheme].
 */
val LocalLightMode = staticCompositionLocalOf { false }

/** 2 GiB: boxes at or under it are the ones that struggle; the Google TV Streamer has 4. */
const val LOW_MEMORY_BYTES = 2L * 1024 * 1024 * 1024

/** Whether this device has [LOW_MEMORY_BYTES] of memory or less, or Android calls it a low-RAM device. */
fun isLowMemoryDevice(context: Context): Boolean {
    val activityManager = context.getSystemService(ActivityManager::class.java) ?: return false
    val info = ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
    return activityManager.isLowRamDevice || info.totalMem <= LOW_MEMORY_BYTES
}
