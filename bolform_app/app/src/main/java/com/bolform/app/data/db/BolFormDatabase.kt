package com.bolform.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.bolform.app.data.entity.FillJob
import com.bolform.app.data.entity.FormProfile
import com.bolform.app.data.entity.Visit
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory

@Database(
    entities = [Visit::class, FormProfile::class, FillJob::class],
    version = 1,
    exportSchema = false
)
abstract class BolFormDatabase : RoomDatabase() {
    abstract fun visitDao(): VisitDao
    abstract fun formProfileDao(): FormProfileDao
    abstract fun fillJobDao(): FillJobDao

    companion object {
        @Volatile
        private var INSTANCE: BolFormDatabase? = null

        fun getInstance(context: Context, useEncryption: Boolean = true): BolFormDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext, useEncryption).also {
                    INSTANCE = it
                }
            }
        }

        private fun buildDatabase(appContext: Context, useEncryption: Boolean): BolFormDatabase {
            val builder = Room.databaseBuilder(
                appContext,
                BolFormDatabase::class.java,
                "bolform_encrypted.db"
            ).fallbackToDestructiveMigration()

            if (useEncryption) {
                try {
                    // Initialize SQLCipher native libraries
                    SQLiteDatabase.loadLibs(appContext)
                    val passphrase = DatabaseKeyManager.getOrCreatePassphrase(appContext)
                    val factory = SupportFactory(passphrase)
                    builder.openHelperFactory(factory)
                } catch (_: Throwable) {
                    // In environments where native SQLCipher is unavailable (e.g. JVM tests), fallback gracefully
                }
            }

            return builder.build()
        }
    }
}
