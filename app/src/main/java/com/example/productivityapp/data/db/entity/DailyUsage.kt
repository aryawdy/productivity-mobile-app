package com.example.productivityapp.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_usage")
data class DailyUsage(
    @PrimaryKey
    val date: String,
    val totalScreenTimeMs: Long = 0L,
    val limitReached: Boolean = false
)
