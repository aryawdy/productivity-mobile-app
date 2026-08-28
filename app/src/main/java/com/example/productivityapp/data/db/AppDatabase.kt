package com.example.productivityapp.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.productivityapp.data.db.dao.AllowedAppDao
import com.example.productivityapp.data.db.dao.AppUsageDao
import com.example.productivityapp.data.db.dao.DailyUsageDao
import com.example.productivityapp.data.db.dao.HabitCompletionDao
import com.example.productivityapp.data.db.dao.HabitDao
import com.example.productivityapp.data.db.entity.AllowedApp
import com.example.productivityapp.data.db.entity.AppUsage
import com.example.productivityapp.data.db.entity.DailyUsage
import com.example.productivityapp.data.db.entity.Habit
import com.example.productivityapp.data.db.entity.HabitCompletion

@Database(
    entities = [DailyUsage::class, AppUsage::class, AllowedApp::class, Habit::class, HabitCompletion::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun dailyUsageDao(): DailyUsageDao
    abstract fun appUsageDao(): AppUsageDao
    abstract fun allowedAppDao(): AllowedAppDao
    abstract fun habitDao(): HabitDao
    abstract fun habitCompletionDao(): HabitCompletionDao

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
                    // TRUNCATE (not the WAL default) keeps the DB file self-contained on disk
                    // with no separate -wal file, so an Auto Backup snapshot is always consistent.
                    .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                    // NOTE: any future version bump needs a real Migration, or this will
                    // silently wipe data restored by Auto Backup (and any in-place upgrade).
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
