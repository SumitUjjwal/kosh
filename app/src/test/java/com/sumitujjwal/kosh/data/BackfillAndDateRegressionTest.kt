package com.sumitujjwal.kosh.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.data.db.RawEventEntity
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.ParseStatus
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.domain.period.Periods
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackfillAndDateRegressionTest {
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
    fun resetAll_emptyBin_thenReIngestSameSms_reimportsCleanly() = runTest {
        val sms1 = Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30), "VM-HDFCBK")
        val sms2 = Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4, 18, 0), "VM-SLICE")
        val sms3 = Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52), "VM-BOBSMS")

        assertTrue(repo.ingest(sms1) is IngestResult.Created)
        assertTrue(repo.ingest(sms2) is IngestResult.Created)
        assertTrue(repo.ingest(sms3) is IngestResult.Created)
        assertEquals(3, repo.allNow().size)

        // Move all to bin: backfill while in bin must NOT resurrect them.
        assertEquals(3, repo.resetAllTransactions())
        assertEquals(0, repo.allNow().size)
        assertEquals(3, repo.deletedNow().size)
        assertEquals(IngestResult.DuplicateEvent, repo.ingest(sms1))
        assertEquals(0, repo.allNow().size)

        // Empty bin: permanent deletion must allow backfill to re-import all 3 SMS cleanly.
        assertEquals(3, repo.emptyBin())
        assertEquals(0, repo.deletedNow().size)
        assertTrue(repo.ingest(sms1) is IngestResult.Created)
        assertTrue(repo.ingest(sms2) is IngestResult.Created)
        assertTrue(repo.ingest(sms3) is IngestResult.Created)
        assertEquals(3, repo.allNow().size)
    }

    @Test
    fun deleteForeverSingle_thenReIngest_reimportsOnlyDeletedOne() = runTest {
        val sms1 = Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30))
        val sms2 = Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52))
        val t1 = (repo.ingest(sms1) as IngestResult.Created).txn
        repo.ingest(sms2)

        repo.moveToBin(t1.id)
        repo.deleteForever(t1.id)
        assertEquals(1, repo.allNow().size)

        assertTrue(repo.ingest(sms1) is IngestResult.Created)
        assertEquals(IngestResult.DuplicateEvent, repo.ingest(sms2))
        assertEquals(2, repo.allNow().size)
    }

    @Test
    fun orphanedRawEventsFromPriorBuild_doNotBlockBackfill() = runTest {
        // Simulates an existing device that emptied the bin on an older build where raw_events was left behind.
        val sms = Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52), "VM-BOBSMS")
        val fp = TransactionRepository.fingerprint(EventSource.SMS, sms.sender, sms.text, sms.receivedAt)
        db.rawEventDao().insert(
            RawEventEntity(
                source = EventSource.SMS.name,
                sender = sms.sender,
                packageName = null,
                rawText = sms.text,
                receivedAt = sms.receivedAt,
                parseStatus = ParseStatus.PARSED.name,
                fingerprint = fp,
            ),
        )
        assertEquals(0, repo.allNow().size)

        val result = repo.ingest(sms)
        assertTrue("Expected Created, got $result", result is IngestResult.Created)
        assertEquals(1, repo.allNow().size)
    }

    @Test
    fun purgeExpired_cleansRawEvents_allowingReimport() = runTest {
        val sms = Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4, 18, 0))
        val created = (repo.ingest(sms) as IngestResult.Created).txn
        val now = Samples.at(2027, 1, 15, 10, 0)
        val day = 24L * 60 * 60 * 1000
        repo.moveToBin(created.id, now - 31 * day)
        assertEquals(1, repo.purgeExpiredDeletedTransactions(now))
        assertTrue(repo.ingest(sms) is IngestResult.Created)
    }

    @Test
    fun decemberSmsTimestamps_stayInDecemberNotNovember() = runTest {
        val decSamples = listOf(
            // Standard Indian dd-MM / dd-MMM-yy / YYYY:MM:DD formats
            Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30)),
            Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4, 18, 0)),
            Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)),
            // Ambiguous numeric MM-DD-YY format ("12-11-26") received on Dec 11, 2026 (must not flip to Nov 12)
            Samples.sms(
                "Rs.350.00 debited from A/c XX4455 on 12-11-26 to SWIGGY. Ref 918273645501.",
                Samples.at(2026, 12, 11, 20, 15),
            ),
            // Generic SMS containing a non-transaction numeric pattern ("24/7" / earlier month "15-11") received on Dec 20
            Samples.sms(
                "INR 500.00 debited from your account XX5566 to ZOMATO. Support 24/7. Cycle 15-11. Ref 918273645502.",
                Samples.at(2026, 12, 20, 19, 45),
            ),
        )
        decSamples.forEach { assertTrue(repo.ingest(it) is IngestResult.Created) }

        val all = repo.allNow()
        val dec = Periods.filter(all, MonthSelection(YearMonth.of(2026, 12))) { it.timestamp }
        val nov = Periods.filter(all, MonthSelection(YearMonth.of(2026, 11))) { it.timestamp }
        assertEquals(decSamples.size, dec.size)
        assertEquals(0, nov.size)

        // Verify exact day & time preserved for HDFC 28-12 (received at 14:30) and BOB 2026:12:26 12:51:59
        val hdfc = all.first { it.referenceId == "672823678723" }
        val hdfcDt = Instant.ofEpochMilli(hdfc.timestamp).atZone(Samples.zone)
        assertEquals(12, hdfcDt.monthValue)
        assertEquals(28, hdfcDt.dayOfMonth)
        assertEquals(14, hdfcDt.hour)
        assertEquals(30, hdfcDt.minute)

        val bob = all.first { it.referenceId == "125158940638" }
        val bobDt = Instant.ofEpochMilli(bob.timestamp).atZone(Samples.zone)
        assertEquals(12, bobDt.monthValue)
        assertEquals(26, bobDt.dayOfMonth)
        assertEquals(12, bobDt.hour)
        assertEquals(51, bobDt.minute)
    }

    @Test
    fun bobCreditDateAndTimeParsedAccurately() = runTest {
        val credit = Samples.sms(Samples.BOB_CREDIT, Samples.at(2026, 8, 5, 14, 57))
        val txn = (repo.ingest(credit) as IngestResult.Created).txn
        val dt = Instant.ofEpochMilli(txn.timestamp).atZone(Samples.zone)
        assertEquals(2026, dt.year)
        assertEquals(8, dt.monthValue)
        assertEquals(5, dt.dayOfMonth)
        assertEquals(14, dt.hour)
        assertEquals(56, dt.minute)
    }
}
