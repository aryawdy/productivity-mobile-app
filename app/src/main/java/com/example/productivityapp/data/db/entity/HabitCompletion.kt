package com.example.productivityapp.data.db.entity

import androidx.room.Entity

@Entity(tableName = "habit_completion", primaryKeys = ["habitId", "date"])
data class HabitCompletion(
    val habitId: Long,
    val date: String
)
