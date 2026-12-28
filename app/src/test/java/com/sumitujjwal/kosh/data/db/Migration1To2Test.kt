package com.sumitujjwal.kosh.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Builds a v1 database from the exported v1 schema, then opens it with Room so Migration(1, 2) runs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Migration1To2Test {

    private fun schemaV1(): Pair<List<String>, String> {
        val candidates = listOf(
            File("schemas/com.sumitujjwal.kosh.data.db.KoshDatabase/1.json"),
            File("app/schemas/com.sumitujjwal.kosh.data.db.KoshDatabase/1.json"),
        )
        val file = candidates.first { it.exists() }
        val json = org.json.JSONObject(file.readText()).getJSONObject("database")
        val statements = mutableListOf<String>()
        val entities = json.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            val table = e.getString("tableName")
            statements += e.getString("createSql").replace("\${TABLE_NAME}", table)
            val idx = e.optJSONArray("indices") ?: continue
            for (j in 0 until idx.length()) {
                statements += idx.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table)
            }
        }
        val setup = json.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) statements += setup.getString(i)
        return statements to json.getString("identityHash")
    }

    @Test
    fun migratesV1ToV2PreservingTransactions() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val (statements, hash) = schemaV1()

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        statements.forEach { db.execSQL(it) }
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        helper.writableDatabase.use { db ->
            db.execSQL(
                "INSERT INTO transactions (amountPaise, direction, merchantDisplay, merchantKey, categoryId, instrumentType, " +
                    "accountLast4, bankName, referenceId, timestamp, source, status, linkedRefundId, note, viaUpi, rawEventId, reviewNotified, reviewDeferred) " +
                    "VALUES (29500, 'DEBIT', 'Zepto', 'zepto@x', 'groceries', 'UPI', '1029', 'Bank of Baroda', '125158940638', 1000, 'SMS', 'AUTO', NULL, NULL, 1, NULL, 0, 0)",
            )
            db.version = 1
        }
        helper.close()
        assertTrue(hash.isNotEmpty())

        val room = Room.databaseBuilder(context, KoshDatabase::class.java, name)
            .addMigrations(*Migrations.ALL)
            .allowMainThreadQueries()
            .build()
        val all = room.transactionDao().all()
        assertEquals(1, all.size)
        assertEquals(29_500L, all[0].amountPaise)
        assertNull(all[0].deletedAt)

        room.customCategoryDao().insert(CustomCategoryEntity("custom_pets_1", "Pets", 2, 1L))
        assertEquals(1, room.customCategoryDao().all().size)
        room.transactionDao().softDelete(all[0].id, 5L)
        assertTrue(room.transactionDao().all().isEmpty())
        assertEquals(1, room.transactionDao().deleted().size)
        room.close()
    }
}
