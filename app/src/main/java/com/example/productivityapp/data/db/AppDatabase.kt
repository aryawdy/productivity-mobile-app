package com.example.productivityapp.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.productivityapp.data.db.dao.AllowedAppDao
import com.example.productivityapp.data.db.dao.AppUsageDao
import com.example.productivityapp.data.db.dao.DailyUsageDao
import com.example.productivityapp.data.db.entity.AllowedApp
import com.example.productivityapp.data.db.entity.AppUsage
import com.example.productivityapp.data.db.entity.DailyUsage

@Database(
    entities = [DailyUsage::class, AppUsage::class, AllowedApp::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun appUsageDao(): AppUsageDao
    abstract fun allowedAppDao(): AllowedAppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "productivity_app.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
