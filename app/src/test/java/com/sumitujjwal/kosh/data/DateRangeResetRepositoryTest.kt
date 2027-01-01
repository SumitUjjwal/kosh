package com.sumitujjwal.kosh.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.period.DayBounds
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DateRangeResetRepositoryTest {
    private lateinit var db: KoshDatabase
    private lateinit var repo: TransactionRepository
    private val zone: ZoneId = ZoneId.systemDefault()

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = KoshDatabase.inMemory(ctx)
        repo = TransactionRepository(db, SettingsStore(ctx))
    }

    @After
    fun tearDown() = db.close()

    private fun day(date: LocalDate) = DayBounds.startOfDay(date, zone) + 12 * 60 * 60 * 1000L

    @Test
    fun onlyRowsInsideInclusiveRangeMoveToBin() = runTest {
        val d25 = LocalDate.of(2026, 12, 25)
        val d26 = LocalDate.of(2026, 12, 26)
        val d27 = LocalDate.of(2026, 12, 27)
        val d28 = LocalDate.of(2026, 12, 28)

        repo.addManual(ManualExpense(10_000, "Before", Category.FOOD.id, InstrumentType.CASH, DayBounds.endOfDay(d25, zone), null))
        repo.addManual(ManualExpense(20_000, "Start", Category.FOOD.id, InstrumentType.CASH, DayBounds.startOfDay(d26, zone), null))
        repo.ingest(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        repo.addManual(ManualExpense(30_000, "End", Category.GROCERIES.id, InstrumentType.CASH, DayBounds.endOfDay(d27, zone), null))
        repo.addManual(ManualExpense(40_000, "After", Category.FOOD.id, InstrumentType.CASH, DayBounds.startOfDay(d28, zone), null))

        val from = DayBounds.startOfDay(d26, zone)
        val to = DayBounds.endOfDay(d27, zone)
        assertEquals(3, repo.activeInRange(from, to).size)
        assertEquals(3, repo.resetTransactionsInRange(from, to))

        val active = repo.allNow()
        assertEquals(2, active.size)
        assertTrue(active.any { it.merchantDisplay == "Before" })
        assertTrue(active.any { it.merchantDisplay == "After" })
        assertEquals(3, repo.deletedNow().size)
        assertTrue(repo.deletedNow().any { it.merchantDisplay == "Start" })
        assertTrue(repo.deletedNow().any { it.merchantDisplay == "End" })
        assertTrue(repo.deletedNow().any { it.referenceId == "125158940638" })
    }

    @Test
    fun restoreBringsRangeResetRowsBack() = runTest {
        val day = LocalDate.of(2026, 12, 26)
        val id = repo.addManual(ManualExpense(15_000, "Cafe", Category.FOOD.id, InstrumentType.CASH, day(day), null))
        repo.addManual(ManualExpense(16_000, "Keep", Category.FOOD.id, InstrumentType.CASH, day(day.plusDays(3)), null))
        val from = DayBounds.startOfDay(day, zone)
        val to = DayBounds.endOfDay(day, zone)
        assertEquals(1, repo.resetTransactionsInRange(from, to))
        assertEquals(1, repo.allNow().size)
        repo.restoreFromBin(id)
        assertEquals(2, repo.allNow().size)
        assertTrue(repo.deletedNow().isEmpty())
    }

    @Test
    fun backfillDoesNotResurrectRangeResetTransactions() = runTest {
        val sms = Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52))
        val created = repo.ingest(sms) as IngestResult.Created
        val date = DayBounds.localDateFromPickerUtc(
            created.txn.timestamp.let {
                // Use the stored local day so the range covers the SMS regardless of device zone.
                java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
                    .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            },
        )
        val from = DayBounds.startOfDay(date, zone)
        val to = DayBounds.endOfDay(date, zone)
        assertEquals(1, repo.resetTransactionsInRange(from, to))
        assertEquals(IngestResult.DuplicateEvent, repo.ingest(sms))
        repo.ingest(
            com.sumitujjwal.kosh.domain.model.RawMessage(
                com.sumitujjwal.kosh.domain.model.EventSource.NOTIFICATION,
                packageName = "com.google.android.gm",
                text = "Rs.295.00 Dr. from A/C XXXXXX1029 and Cr. to zeptomarketplac846299.rzp@rxairtel. Ref:125158940638.",
                receivedAt = Samples.at(2026, 12, 26, 12, 53),
            ),
        )
        assertEquals(0, repo.allNow().size)
        assertEquals(1, repo.deletedNow().size)
        assertNotNull(repo.byId(created.txn.id)!!.deletedAt)
    }

    @Test
    fun invertedRangeMovesNothing() = runTest {
        repo.addManual(ManualExpense(10_000, "Cafe", Category.FOOD.id, InstrumentType.CASH, day(LocalDate.of(2026, 12, 26)), null))
        val later = DayBounds.startOfDay(LocalDate.of(2026, 12, 28), zone)
        val earlier = DayBounds.endOfDay(LocalDate.of(2026, 12, 26), zone)
        assertEquals(0, repo.resetTransactionsInRange(later, earlier))
        assertEquals(1, repo.allNow().size)
    }
}
