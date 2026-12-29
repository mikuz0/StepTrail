package com.pandakind.steptrail.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.pandakind.steptrail.data.local.converters.DateConverters
import com.pandakind.steptrail.data.local.entity.TrackPointEntity
import com.pandakind.steptrail.data.local.entity.WalkEntity

/**
 * База данных Room для хранения прогулок и точек трека.
 *
 * Миграция v1→v2: добавлены колонки в track_points для хранения
 * полного набора данных GPS-точки без потерь.
 *
 * ПРИМЕЧАНИЕ: fallbackToDestructiveMigration временно включён,
 * так как Room KSP processor не находит класс Migration.
 * После исправления этой проблемы нужно заменить на addMigrations(MIGRATION_1_2).
 */
@Database(
    entities = [WalkEntity::class, TrackPointEntity::class],
    version = 2,
    exportSchema = false
)
@TypeConverters(DateConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun walkDao(): WalkDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Получает синглтон-экземпляр базы данных.
         */
        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "steptrail_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
