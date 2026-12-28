package org.cenanaec.shared.repository.cache

import androidx.room.Room
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

/**
 * Opens the disposable app-local cache in the iOS caches directory.
 * @return The Room cache for this app controller.
 */
@OptIn(ExperimentalForeignApi::class)
fun iosSchedulingCache(): SchedulingCacheDao {
    val directory = requireNotNull(NSFileManager.defaultManager.URLForDirectory(
        NSCachesDirectory, NSUserDomainMask, null, true, null,
    )?.path)
    return openSchedulingCache(Room.databaseBuilder<SchedulingCache>("$directory/scheduling-cache.db")).reads()
}
