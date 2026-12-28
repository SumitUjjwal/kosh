package com.sumitujjwal.kosh.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.sumitujjwal.kosh.Samples
import com.sumitujjwal.kosh.data.db.KoshDatabase
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.EventSource
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.RawMessage
import com.sumitujjwal.kosh.domain.model.TxnStatus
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransactionRepositoryTest {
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
    fun allSixSamplesAreStoredWithExpectedFields() = runTest {
        repo.seedShippedTemplates()
        val msgs = listOf(
            Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30)),
            Samples.email(null, Samples.HDFC_EMAIL, Samples.at(2026, 12, 27, 20, 0)),
            Samples.sms(Samples.SLICE_SMS, Samples.at(2026, 12, 4, 18, 0)),
            Samples.email(Samples.SLICE_EMAIL_TITLE, Samples.SLICE_EMAIL, Samples.at(2026, 12, 28, 1, 54)),
            Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)),
            Samples.sms(Samples.BOB_CREDIT, Samples.at(2026, 8, 5, 14, 57)),
        )
        msgs.forEach { assertTrue(it.text, repo.ingest(it) is IngestResult.Created) }
        val all = repo.allNow().associateBy { it.referenceId }
        assertEquals(6, all.size)
        assertEquals(TxnStatus.PENDING_REVIEW.name, all["672823678723"]!!.status)
        assertEquals("CREDIT_CARD", all["672823678723"]!!.instrumentType)
        assertEquals(TxnStatus.PENDING_REVIEW.name, all["672730592283"]!!.status)
        assertEquals(TxnStatus.PENDING_REVIEW.name, all["670409143102"]!!.status)
        assertEquals(Category.FOOD.id, all["672831670335"]!!.categoryId)
        assertEquals(Category.GROCERIES.id, all["125158940638"]!!.categoryId)
        assertEquals("CREDIT", all["ONLINE/210412930"]!!.direction)
        assertEquals(6, db.rawEventDao().count())
        assertTrue(db.parserTemplateDao().all().count { it.status == "SHIPPED" } >= 12)
    }

    @Test
    fun smsAndEmailForSamePaymentAreMergedKeepingRicherName() = runTest {
        val sms = RawMessage(EventSource.SMS, sender = "SLICE", text = "Rs. 233.15 sent from a/c xx7215 on 28-Dec-26 to q8372615@ybl (UPI Ref: 672831670335). Not you? Call 08048329999 - slice", receivedAt = Samples.at(2026, 12, 28, 1, 54))
        assertTrue(repo.ingest(sms) is IngestResult.Created)
        val merged = repo.ingest(Samples.email(Samples.SLICE_EMAIL_TITLE, Samples.SLICE_EMAIL, Samples.at(2026, 12, 28, 1, 56)))
        assertTrue(merged is IngestResult.Merged)
        val all = repo.allNow()
        assertEquals(1, all.size)
        assertEquals("Dominos Pizza", all[0].merchantDisplay)
        assertEquals(Category.FOOD.id, all[0].categoryId)
    }

    @Test
    fun reprocessingSameMessageIsIdempotent() = runTest {
        val m = Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52))
        repo.ingest(m)
        assertEquals(IngestResult.DuplicateEvent, repo.ingest(m))
        assertEquals(1, repo.allNow().size)
    }

    @Test
    fun manualEntriesAreNeverMerged() = runTest {
        repo.addManual(ManualExpense(29_500, "Zepto", Category.GROCERIES.id, InstrumentType.CASH, Samples.at(2026, 12, 26, 12, 50), null))
        val r = repo.ingest(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        assertTrue(r is IngestResult.Created)
        assertEquals(2, repo.allNow().size)
    }

    @Test
    fun taggingLearnsRuleAndAppliesToFutureSpends() = runTest {
        val first = repo.ingest(Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30))) as IngestResult.Created
        assertTrue(first.needsReview)
        repo.confirmCategory(first.txn.id, Category.FOOD.id, merchantName = "Tea stall", learnRule = true)
        assertEquals(1, db.merchantRuleDao().all().size)
        assertEquals("*yt8s@pty", db.merchantRuleDao().all()[0].pattern)

        val again = Samples.HDFC_SMS.replace("672823678723", "672823699999").replace("Rs.130.00", "Rs.20.00")
        val second = repo.ingest(Samples.sms(again, Samples.at(2026, 12, 29, 9, 0))) as IngestResult.Created
        assertEquals(Category.FOOD.id, second.txn.categoryId)
        assertEquals(TxnStatus.AUTO.name, second.txn.status)
    }

    @Test
    fun refundIsLinkedToOriginalDebit() = runTest {
        repo.ingest(Samples.sms(Samples.BOB_DEBIT, Samples.at(2026, 12, 26, 12, 52)))
        val credit = Samples.BOB_CREDIT.replace("05-08-2026", "27-12-2026")
        repo.ingest(Samples.sms(credit, Samples.at(2026, 12, 27, 14, 57)))
        val debit = repo.allNow().first { it.direction == "DEBIT" }
        assertNotNull(debit.linkedRefundId)
    }

    @Test
    fun unseenFormatCreatesDraftTemplate() = runTest {
        repo.ingest(Samples.sms("INR 640.00 debited from your account XX5566 on 20-12-2026 to UBER INDIA. Ref 998877665544.", Samples.at(2026, 12, 20)))
        val drafts = db.parserTemplateDao().all().filter { it.status == "DRAFT" }
        assertEquals(1, drafts.size)
        assertTrue(drafts[0].skeletonRegex.contains("{AMT}"))
    }
}
