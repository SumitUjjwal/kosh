package com.sumitujjwal.kosh.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.TxnStatus
import com.sumitujjwal.kosh.export.Exporter
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImportRepositoryTest {
    private lateinit var db: KoshDatabase
    private lateinit var repo: TransactionRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = KoshDatabase.inMemory(ctx)
        repo = TransactionRepository(db, SettingsStore(ctx))
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun koshExportRoundTripImportsThenSkipsDuplicates() = runTest {
        repo.ingest(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        repo.addManual(ManualExpense(12_000, "Cash lunch", Category.FOOD.id, InstrumentType.CASH, Samples.at(2026, 12, 27, 13, 0), "note"))
        val json = Exporter.toJson(repo.allNow())
        repo.resetAllTransactions()
        repo.emptyBin()
        assertTrue(repo.allNow().isEmpty())

        val first = repo.commitImport(json)
        assertEquals(2, first.imported)
        assertEquals(0, first.duplicatesSkipped)
        assertEquals(2, repo.allNow().size)
        assertTrue(repo.allNow().all { it.source == EventSource.IMPORT.name })
        assertTrue(repo.allNow().all { it.reviewNotified })

        val second = repo.commitImport(json)
        assertEquals(0, second.imported)
        assertEquals(2, second.duplicatesSkipped)
        assertEquals(2, repo.allNow().size)
    }

    @Test
    fun importedUnknownCategoryStaysPendingWithoutNotificationsFlagClear() = runTest {
        val json = """[{"amount": 99, "timestamp": ${Samples.at(2026, 12, 20, 10, 0)}, "merchant": "Mystery", "category": "spaceships"}]"""
        val preview = repo.previewImport(json)
        assertEquals(1, preview.newCount)
        val result = repo.commitImport(json)
        assertEquals(1, result.imported)
        val row = repo.allNow().single()
        assertEquals(EventSource.IMPORT.name, row.source)
        assertEquals(TxnStatus.PENDING_REVIEW.name, row.status)
        assertEquals(null, row.categoryId)
        assertTrue(row.reviewNotified)
        assertTrue(!row.reviewDeferred)
    }

    @Test
    fun customCategoryNameIsMatchedOnImport() = runTest {
        val id = repo.addCustomCategory("Pets", 2)!!
        val json = """[{"amountPaise": 5000, "date": "2026-12-21", "merchant": "Pet shop", "category": "pets"}]"""
        assertEquals(1, repo.commitImport(json).imported)
        assertEquals(id, repo.allNow().single().categoryId)
        assertEquals(TxnStatus.CONFIRMED.name, repo.allNow().single().status)
    }

    @Test
    fun smsWithSameUtrMergesIntoImportedRow() = runTest {
        val json = """
            [{"amountPaise": 29500, "timestamp": ${Samples.at(2026, 12, 26, 12, 51)}, "merchant": "Zepto",
              "reference": "125158940638", "direction": "DEBIT", "instrument": "UPI", "category": "groceries"}]
        """.trimIndent()
        assertEquals(1, repo.commitImport(json).imported)
        val ingested = repo.ingest(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        assertTrue(ingested is IngestResult.Merged)
        assertEquals(1, repo.allNow().size)
        assertEquals(EventSource.IMPORT.name, repo.allNow().single().source)
    }

    @Test
    fun invalidRowsAreSkippedAndReported() = runTest {
        val json = """
            [
              {"amount": 10, "timestamp": ${Samples.at(2026, 12, 22)}, "merchant": "Ok"},
              {"merchant": "bad"}
            ]
        """.trimIndent()
        val preview = repo.previewImport(json)
        assertEquals(1, preview.newCount)
        assertEquals(1, preview.invalidCount)
        val result = repo.commitImport(json)
        assertEquals(1, result.imported)
        assertEquals(1, result.invalidSkipped)
        assertEquals(1, repo.allNow().size)
    }
}
