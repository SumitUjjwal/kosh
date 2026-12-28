package com.sumitujjwal.kosh.data.db

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.sumitujjwal.kosh.data.crypto.DatabaseKeyManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        RawEventEntity::class,
        TransactionEntity::class,
        MerchantRuleEntity::class,
        ParserTemplateEntity::class,
        CustomCategoryEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class KoshDatabase : RoomDatabase() {
    abstract fun rawEventDao(): RawEventDao
    abstract fun transactionDao(): TransactionDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun parserTemplateDao(): ParserTemplateDao
    abstract fun customCategoryDao(): CustomCategoryDao

    companion object {
        const val DB_NAME = "kosh.db"

        @Volatile
        private var instance: KoshDatabase? = null

        /** True when the database was opened with SQLCipher encryption. */
        @Volatile
        var encrypted: Boolean = false
            private set

        fun get(context: Context): KoshDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): KoshDatabase {
            val builder = Room.databaseBuilder(context, KoshDatabase::class.java, DB_NAME)
            try {
                System.loadLibrary("sqlcipher")
                val passphrase = DatabaseKeyManager.getOrCreatePassphrase(context)
                builder.openHelperFactory(SupportOpenHelperFactory(passphrase))
                encrypted = true
            } catch (t: Throwable) {
                // Native SQLCipher is unavailable (e.g. JVM unit tests) — fall back to plain SQLite.
                Log.w("Kosh", "SQLCipher unavailable, using unencrypted fallback", t)
                encrypted = false
            }
            return builder.addMigrations(*Migrations.ALL).build()
        }

        /** In-memory database for tests. */
        fun inMemory(context: Context): KoshDatabase =
            Room.inMemoryDatabaseBuilder(context, KoshDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
