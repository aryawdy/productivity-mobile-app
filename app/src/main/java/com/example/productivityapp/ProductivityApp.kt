package com.example.productivityapp

import android.app.Application
import com.example.productivityapp.data.PreferencesManager
import com.example.productivityapp.data.db.AppDatabase
import com.example.productivityapp.receiver.HabitReminderReceiver

class ProductivityApp : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var preferencesManager: PreferencesManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferencesManager = PreferencesManager(this)
        HabitReminderReceiver.scheduleNext(this)
    }
}
