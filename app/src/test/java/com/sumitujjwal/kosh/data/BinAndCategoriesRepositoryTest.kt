package com.sumitujjwal.kosh.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.domain.bin.RecycleBin
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.InstrumentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BinAndCategoriesRepositoryTest {
    private lateinit var db: KoshDatabase
    private lateinit var repo: TransactionRepository
    private lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = KoshDatabase.inMemory(ctx)
        settings = SettingsStore(ctx)
        repo = TransactionRepository(db, settings)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun seedSix() {
        listOf(
            Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30)),
            Samples.email(null, Samples.HDFC_EMAIL, Samples.at(2026, 12, 27, 20, 0)),
            Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4, 18, 0)),
            Samples.email(Samples.SLICE_EMAIL_TITLE, Samples.SLICE_EMAIL, Samples.at(2026, 12, 28, 1, 54)),
            Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)),
            Samples.sms(Samples.BOB_CREDIT, Samples.at(2026, 8, 5, 14, 57)),
        ).forEach { repo.ingest(it) }
    }

    @Test
    fun singleDeleteMovesToBinAndRestoreBringsItBack() = runTest {
        seedSix()
        val target = repo.allNow().first { it.referenceId == "125158940638" }
        repo.moveToBin(target.id)
        assertEquals(5, repo.allNow().size)
        assertEquals(5, repo.transactions.first().size)
        assertEquals(1, repo.deletedTransactions.first().size)
        assertNotNull(repo.byId(target.id)!!.deletedAt)
        repo.restoreFromBin(target.id)
        assertEquals(6, repo.allNow().size)
        assertTrue(repo.deletedNow().isEmpty())
    }

    @Test
    fun deletedTransactionIsHiddenFromPendingReview() = runTest {
        seedSix()
        val pendingBefore = repo.pendingNow().size
        assertTrue(pendingBefore > 0)
        repo.moveToBin(repo.pendingNow().first().id)
        assertEquals(pendingBefore - 1, repo.pendingNow().size)
        assertEquals(pendingBefore - 1, repo.pendingReview.first().size)
    }

    @Test
    fun backfillDoesNotResurrectDeletedTransactions() = runTest {
        seedSix()
        val target = repo.allNow().first { it.referenceId == "125158940638" }
        repo.moveToBin(target.id)
        // Same SMS seen again later (e.g. notification re-post) and a re-run of the identical backfill.
        val again = repo.ingest(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        assertEquals(IngestResult.DuplicateEvent, again)
        // Same payment arriving through the other channel with the same UTR.
        repo.ingest(
            com.sumitujjwal.kosh.domain.model.RawMessage(
                com.sumitujjwal.kosh.domain.model.EventSource.NOTIFICATION,
                packageName = "com.google.android.gm",
                text = "Rs.295.00 Dr. from A/C XXXXXX1029 and Cr. to zeptomarketplac846299.rzp@rxairtel. Ref:125158940638.",
                receivedAt = Samples.at(2026, 12, 26, 12, 53),
            ),
        )
        assertEquals(5, repo.allNow().size)
        assertEquals(1, repo.deletedNow().size)
    }

    @Test
    fun resetAllMovesEverythingToBinAndRestoreAllWorks() = runTest {
        seedSix()
        assertEquals(6, repo.resetAllTransactions())
        assertTrue(repo.allNow().isEmpty())
        assertEquals(6, repo.deletedNow().size)
        repo.restoreAllFromBin()
        assertEquals(6, repo.allNow().size)
    }

    @Test
    fun deleteForeverAndEmptyBin() = runTest {
        seedSix()
        repo.resetAllTransactions()
        val first = repo.deletedNow().first()
        repo.deleteForever(first.id)
        assertEquals(5, repo.deletedNow().size)
        assertEquals(5, repo.emptyBin())
        assertTrue(repo.deletedNow().isEmpty())
    }

    @Test
    fun purgeRemovesOnlyItemsOlderThanThirtyDays() = runTest {
        seedSix()
        val all = repo.allNow()
        val now = System.currentTimeMillis()
        val day = 24L * 60 * 60 * 1000
        repo.moveToBin(all[0].id, now - 31 * day)
        repo.moveToBin(all[1].id, now - 29 * day)
        assertEquals(1, repo.purgeExpiredDeletedTransactions(now))
        val remaining = repo.deletedNow()
        assertEquals(1, remaining.size)
        assertEquals(all[1].id, remaining[0].id)
        assertEquals(4, repo.allNow().size)
        assertEquals(30, RecycleBin.RETENTION_DAYS)
    }

    @Test
    fun customCategoriesCanBeCreatedUsedAndDeletedSafely() = runTest {
        val id = repo.addCustomCategory("Pets", 3)
        assertNotNull(id)
        assertNull(repo.addCustomCategory("pets", 1)) // duplicate name
        assertNull(repo.addCustomCategory("Groceries", 1)) // clashes with built-in
        val catalog = repo.categoryCatalog.first()
        assertEquals("Pets", catalog.plainLabel(id))
        assertEquals(id, repo.resolveCategoryLabel("pets"))

        val manual = repo.addManual(ManualExpense(50_000, "Pet shop", id, InstrumentType.CASH, System.currentTimeMillis(), null))
        repo.confirmCategory(manual, id!!, learnRule = true)
        repo.moveToBin(manual)
        repo.deleteCustomCategory(id)
        assertNull(repo.catalogNow().byId(id))
        assertEquals(Category.OTHER.id, repo.byId(manual)!!.categoryId)
        assertTrue(db.merchantRuleDao().all().none { it.categoryId == id })
    }

    @Test
    fun backfillDaysSettingIsPersistedAndClamped() {
        assertEquals(30, settings.backfillDays.value)
        settings.setBackfillDays(60)
        assertEquals(60, settings.backfillDays.value)
        settings.setBackfillDays(3)
        assertEquals(7, settings.backfillDays.value)
        settings.setBackfillDays(120)
        assertEquals(90, settings.backfillDays.value)
    }
}
