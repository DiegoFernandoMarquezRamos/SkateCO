package com.ud4.skateco.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.ud4.skateco.data.local.converter.SyncStatusConverter
import com.ud4.skateco.data.local.dao.SpotDao
import com.ud4.skateco.data.local.entity.SpotEntity

@Database(
    entities = [SpotEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(SyncStatusConverter::class)
abstract class SkateCODatabase : RoomDatabase() {
    abstract fun spotDao(): SpotDao
}
