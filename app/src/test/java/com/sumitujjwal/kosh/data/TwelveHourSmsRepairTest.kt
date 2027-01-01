package com.sumitujjwal.kosh.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.data.db.RawEventEntity
import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.ParseStatus
import com.sumitujjwal.kosh.domain.model.TxnStatus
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
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TwelveHourSmsRepairTest {
    private lateinit var db: KoshDatabase
    private lateinit var settings: SettingsStore
    private lateinit var repo: TransactionRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("kosh_settings", Context.MODE_PRIVATE).edit().clear().commit()
        db = KoshDatabase.inMemory(ctx)
        settings = SettingsStore(ctx)
        repo = TransactionRepository(db, settings)
    }

    @After
    fun tearDown() = db.close()

    private fun atSec(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Long =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(Samples.zone).toInstant().toEpochMilli()

    @Test
    fun repairsSmsStoredTwelveHoursOff_andLeavesManualAlone() = runTest {
        val received = atSec(2027, 1, 1, 20, 32)
        val wrong = atSec(2027, 1, 1, 8, 32, 25)
        val rawId = db.rawEventDao().insert(
            RawEventEntity(
                source = EventSource.SMS.name,
                sender = "VM-BOBSMS",
                packageName = null,
                rawText = "Rs.160.00 Dr. from A/C XXXXXX1029 and Cr. to q197631997@ybl. Ref:736721467374. AvlBal:Rs33.42(2027:01:01 08:32:25).",
                receivedAt = received,
                parseStatus = ParseStatus.PARSED.name,
                fingerprint = "bob-evening-wrong",
            ),
        )
        val smsId = db.transactionDao().insert(
            TransactionEntity(
                amountPaise = 16_000,
                direction = Direction.DEBIT.name,
                merchantDisplay = "q197631997@ybl",
                merchantKey = "q197631997@ybl",
                categoryId = null,
                instrumentType = InstrumentType.UPI.name,
                accountLast4 = "1029",
                bankName = "Bank of Baroda",
                referenceId = "736721467374",
                timestamp = wrong,
                source = EventSource.SMS.name,
                status = TxnStatus.PENDING_REVIEW.name,
                rawEventId = rawId,
                viaUpi = true,
            ),
        )
        val cashId = repo.addManual(
            ManualExpense(
                amountPaise = 16_000,
                merchant = "Cash chai",
                categoryId = null,
                instrumentType = InstrumentType.CASH,
                timestamp = wrong,
                note = null,
            ),
        )
        val morningReceived = atSec(2027, 1, 1, 8, 33)
        val morningRaw = db.rawEventDao().insert(
            RawEventEntity(
                source = EventSource.SMS.name,
                sender = "VM-BOBSMS",
                packageName = null,
                rawText = "morning bob",
                receivedAt = morningReceived,
                parseStatus = ParseStatus.PARSED.name,
                fingerprint = "bob-morning-ok",
            ),
        )
        val morningId = db.transactionDao().insert(
            TransactionEntity(
                amountPaise = 16_000,
                direction = Direction.DEBIT.name,
                merchantDisplay = "q197631997@ybl",
                merchantKey = "q197631997@ybl",
                categoryId = null,
                instrumentType = InstrumentType.UPI.name,
                accountLast4 = "1029",
                bankName = "Bank of Baroda",
                referenceId = "736721467375",
                timestamp = wrong,
                source = EventSource.SMS.name,
                status = TxnStatus.CONFIRMED.name,
                rawEventId = morningRaw,
                viaUpi = true,
            ),
        )

        assertEquals(1, repo.repairTwelveHourSmsTimes())
        assertTrue(settings.twelveHourSmsTimeRepairDone)

        val repaired = Instant.ofEpochMilli(repo.byId(smsId)!!.timestamp).atZone(Samples.zone)
        assertEquals(20, repaired.hour)
        assertEquals(32, repaired.minute)
        assertEquals(25, repaired.second)

        assertEquals(wrong, repo.byId(cashId)!!.timestamp)
        assertEquals(wrong, repo.byId(morningId)!!.timestamp)

        // One-time: a later wrong row is left alone once the flag is set.
        val laterRaw = db.rawEventDao().insert(
            RawEventEntity(
                source = EventSource.SMS.name,
                sender = "VM-BOBSMS",
                packageName = null,
                rawText = "later",
                receivedAt = received,
                parseStatus = ParseStatus.PARSED.name,
                fingerprint = "bob-later",
            ),
        )
        val laterId = db.transactionDao().insert(
            TransactionEntity(
                amountPaise = 100,
                direction = Direction.DEBIT.name,
                merchantDisplay = "x",
                merchantKey = "x",
                categoryId = null,
                instrumentType = InstrumentType.UPI.name,
                accountLast4 = "1029",
                bankName = "Bank of Baroda",
                referenceId = "1",
                timestamp = wrong,
                source = EventSource.SMS.name,
                status = TxnStatus.CONFIRMED.name,
                rawEventId = laterRaw,
            ),
        )
        assertEquals(0, repo.repairTwelveHourSmsTimes())
        assertEquals(wrong, repo.byId(laterId)!!.timestamp)
    }
}
