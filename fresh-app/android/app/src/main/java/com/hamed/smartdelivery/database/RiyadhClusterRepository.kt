package com.hamed.smartdelivery.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.hamed.smartdelivery.domain.ClusterCandidate

/**
 * Read-only adapter over the original Riyadh density-cluster tables.
 * It exposes geographic clusters, not live order demand.
 */
class RiyadhClusterRepository(context: Context) {
    private val database: SQLiteDatabase

    init {
        val verification = RiyadhDatabase.verifyAndOpen(context)
        val file = java.io.File(context.noBackupFilesDir, RiyadhDatabase.DATABASE_NAME)
        check(verification.sha256 == RiyadhDatabase.EXPECTED_SHA256)
        database = SQLiteDatabase.openDatabase(
            file.absolutePath, null, SQLiteDatabase.OPEN_READONLY
        )
    }

    fun nearest(latitude: Double, longitude: Double, limit: Int = 12): List<ClusterCandidate> {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
        require(limit in 1..100)
        val result = mutableListOf<ClusterCandidate>()
        val sql = """
            SELECT cluster_id, name, center_latitude, center_longitude, radius_m, member_count
            FROM food_density_clusters_v3
            WHERE center_latitude BETWEEN ? AND ?
              AND center_longitude BETWEEN ? AND ?
            ORDER BY
              ((center_latitude - ?) * (center_latitude - ?) +
               (center_longitude - ?) * (center_longitude - ?))
            LIMIT ?
        """.trimIndent()
        // A broad geographic pre-filter keeps the query bounded; final ordering uses
        // the domain Haversine ranking to account for latitude-dependent longitude scale.
        val latDelta = 0.35
        val lonDelta = 0.45
        database.rawQuery(
            sql,
            arrayOf(
                (latitude - latDelta).toString(), (latitude + latDelta).toString(),
                (longitude - lonDelta).toString(), (longitude + lonDelta).toString(),
                latitude.toString(), latitude.toString(),
                longitude.toString(), longitude.toString(), (limit * 4).toString()
            )
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ClusterCandidate(
                    id = cursor.getString(0),
                    name = cursor.getString(1),
                    latitude = cursor.getDouble(2),
                    longitude = cursor.getDouble(3),
                    radiusMeters = cursor.getDouble(4),
                    placeCount = cursor.getInt(5)
                )
            }
        }
        return result.sortedBy {
            com.hamed.smartdelivery.domain.ClusterSelection.distanceMeters(
                latitude, longitude, it.latitude, it.longitude
            )
        }.take(limit)
    }

    fun close() = database.close()
}
