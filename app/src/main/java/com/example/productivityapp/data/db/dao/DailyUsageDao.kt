package com.example.productivityapp.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.productivityapp.data.db.entity.DailyUsage
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyUsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(dailyUsage: DailyUsage)

    @Query("SELECT * FROM daily_usage WHERE date = :date")
    suspend fun getByDate(date: String): DailyUsage?

    @Query("SELECT * FROM daily_usage WHERE date = :date")
    fun getByDateFlow(date: String): Flow<DailyUsage?>

    @Query("SELECT * FROM daily_usage ORDER BY date DESC")
    fun getAllFlow(): Flow<List<DailyUsage>>

    @Query("SELECT totalScreenTimeMs FROM daily_usage WHERE date = :date")
    suspend fun getTotalTimeForDate(date: String): Long?
}
