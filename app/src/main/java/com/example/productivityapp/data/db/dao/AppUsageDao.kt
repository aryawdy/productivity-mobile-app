package com.example.productivityapp.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.productivityapp.data.db.entity.AppUsage
import kotlinx.coroutines.flow.Flow

@Dao
interface AppUsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(appUsage: AppUsage)

    @Query("SELECT * FROM app_usage WHERE date = :date ORDER BY timeInForegroundMs DESC")
    suspend fun getByDate(date: String): List<AppUsage>

    @Query("SELECT * FROM app_usage WHERE date = :date ORDER BY timeInForegroundMs DESC")
    fun getByDateFlow(date: String): Flow<List<AppUsage>>

    @Query("SELECT timeInForegroundMs FROM app_usage WHERE dateAndPackage = :dateAndPackage")
    suspend fun getTimeForApp(dateAndPackage: String): Long?

    @Query("SELECT dateAndPackage FROM app_usage WHERE date = :date")
    suspend fun getAllPackageKeysForDate(date: String): List<String>
}
