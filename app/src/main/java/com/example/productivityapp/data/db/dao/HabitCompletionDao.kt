package com.example.productivityapp.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.example.productivityapp.data.db.entity.HabitCompletion
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitCompletionDao {

    @Insert
    suspend fun insert(completion: HabitCompletion)

    @Query("DELETE FROM habit_completion WHERE habitId = :habitId AND date = :date")
    suspend fun delete(habitId: Long, date: String)

    @Query("DELETE FROM habit_completion WHERE habitId = :habitId")
    suspend fun deleteAllForHabit(habitId: Long)

    @Query("SELECT * FROM habit_completion WHERE habitId = :habitId AND date = :date")
    suspend fun get(habitId: Long, date: String): HabitCompletion?

    @Query("SELECT * FROM habit_completion")
    fun getAllFlow(): Flow<List<HabitCompletion>>
}
