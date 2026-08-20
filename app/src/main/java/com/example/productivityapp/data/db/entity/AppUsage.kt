package com.example.productivityapp.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_usage")
data class AppUsage(
    @PrimaryKey
    val dateAndPackage: String,
    val date: String,
    val packageName: String,
    val appName: String,
    val timeInForegroundMs: Long = 0L
)
