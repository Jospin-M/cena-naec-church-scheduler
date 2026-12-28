package org.cenanaec.shared.repository.cache

import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Upsert
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

/** A successful scheduling read, partitioned by validated account, API and team. */
@Entity(tableName = "scheduling_reads", primaryKeys = ["origin", "accountId", "teamId", "route"])
data class CachedSchedulingRead(
    val origin: String,
    val accountId: String,
    val teamId: String,
    val route: String,
    val payload: String,
    val fetchedAtMillis: Long,
)

/** Room access to complete scheduling responses, including successful empty lists. */
@Dao
interface SchedulingCacheDao {
    /**
     * Looks up a previously confirmed response in the active scope.
     * @param origin API origin.
     * @param accountId Authenticated application account ID.
     * @param teamId Authorized team ID.
     * @param route Encoded scheduling route key.
     * @return The cached response, or null on a miss.
     */
    @Query("SELECT * FROM scheduling_reads WHERE origin = :origin AND accountId = :accountId AND teamId = :teamId AND route = :route")
    suspend fun read(origin: String, accountId: String, teamId: String, route: String): CachedSchedulingRead?

    /** Atomically replaces one complete route snapshot. */
    @Upsert
    suspend fun save(read: CachedSchedulingRead)

    /** Removes a missing or newly hidden resource from the active team cache. */
    @Query("DELETE FROM scheduling_reads WHERE origin = :origin AND accountId = :accountId AND teamId = :teamId AND route = :route")
    suspend fun remove(origin: String, accountId: String, teamId: String, route: String)

    /** Clears all the account's snapshots for this API after sign-out or loss of access. */
    @Query("DELETE FROM scheduling_reads WHERE origin = :origin AND accountId = :accountId")
    suspend fun clearAccount(origin: String, accountId: String)

    /** Removes expired rows across teams and accounts so the database stays bounded by retention. */
    @Query("DELETE FROM scheduling_reads WHERE fetchedAtMillis < :cutoff")
    suspend fun removeExpired(cutoff: Long)
}

/** Device-local copy of server-confirmed scheduling reads. */
@Database(entities = [CachedSchedulingRead::class], version = 1)
@ConstructedBy(SchedulingCacheConstructor::class)
abstract class SchedulingCache : RoomDatabase() {
    /** @return The generated synchronization DAO. */
    abstract fun reads(): SchedulingCacheDao
}

/** Room generates the constructor in each compilation target. */
@Suppress("KotlinNoActualForExpect")
expect object SchedulingCacheConstructor : RoomDatabaseConstructor<SchedulingCache> {
    /** @return A platform-generated database instance. */
    override fun initialize(): SchedulingCache
}

/**
 * Uses the same SQLite behavior on Android, Apple and JVM tests.
 * @param builder Platform builder with a device-local database path.
 * @return The configured cache. Room opens it lazily on the first operation.
 */
fun openSchedulingCache(builder: RoomDatabase.Builder<SchedulingCache>): SchedulingCache =
    builder.setDriver(BundledSQLiteDriver()).build()
