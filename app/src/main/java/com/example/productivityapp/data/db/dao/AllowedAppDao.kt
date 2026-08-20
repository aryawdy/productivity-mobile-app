package com.example.productivityapp.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.productivityapp.data.db.entity.AllowedApp
import kotlinx.coroutines.flow.Flow

@Dao
interface AllowedAppDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(allowedApp: AllowedApp)

    @Delete
    suspend fun delete(allowedApp: AllowedApp)

    @Query("SELECT * FROM allowed_apps ORDER BY appName ASC")
    fun getAllFlow(): Flow<List<AllowedApp>>

    @Query("SELECT * FROM allowed_apps ORDER BY appName ASC")
    suspend fun getAll(): List<AllowedApp>

    @Query("SELECT * FROM allowed_apps WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): AllowedApp?
}
