package com.example.productivityapp.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.example.productivityapp.data.db.entity.Habit
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    @Insert
    suspend fun insert(habit: Habit): Long

    @Delete
    suspend fun delete(habit: Habit)

    @Query("SELECT * FROM habit ORDER BY id ASC")
    fun getAllFlow(): Flow<List<Habit>>
}
