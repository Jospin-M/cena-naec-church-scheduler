package org.cenanaec.shared.repository.cache

import android.content.Context
import androidx.room.Room

/**
 * Opens the app's scheduling cache outside Android backup.
 * @param context Application context that owns the private storage directory.
 * @return The Room cache for the application.
 */
fun androidSchedulingCache(context: Context): SchedulingCacheDao = openSchedulingCache(
    Room.databaseBuilder<SchedulingCache>(
        context.applicationContext,
        context.noBackupFilesDir.resolve("scheduling-cache.db").absolutePath,
    ),
).reads()
