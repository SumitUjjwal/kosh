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
import org.junit.Assert.assertNull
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

    @Test
    fun renamingMerchantPersistsDisplayAndKeyWithoutChangingDedupeFields() = runTest {
        val message = Samples.sms(Samples.HDFC_SMS, Samples.at(2026, 12, 28, 14, 30))
        val created = repo.ingest(message) as IngestResult.Created
        val before = created.txn
        val rawBefore = db.rawEventDao().all().single()

        repo.updateMerchant(before.id, "  Chai Point  ")

        val after = repo.byId(before.id)!!
        assertEquals("Chai Point", after.merchantDisplay)
        assertEquals("chai point", after.merchantKey)
        assertEquals(before.amountPaise, after.amountPaise)
        assertEquals(before.timestamp, after.timestamp)
        assertEquals(before.referenceId, after.referenceId)
        assertEquals(before.source, after.source)
        assertEquals(before.rawEventId, after.rawEventId)
        assertEquals(before.accountLast4, after.accountLast4)
        assertEquals(before.direction, after.direction)
        val rawAfter = db.rawEventDao().all().single()
        assertEquals(rawBefore.fingerprint, rawAfter.fingerprint)
        assertEquals(rawBefore.id, rawAfter.id)
        assertEquals(IngestResult.DuplicateEvent, repo.ingest(message))
        assertEquals(1, repo.allNow().size)
    }

    @Test
    fun placeholderMerchantsCannotCreateAutoTagRules() = runTest {
        val placeholders = listOf("NA", "N/A", "Unknown", "UPI", "  ")
        placeholders.forEachIndexed { index, name ->
            val id = repo.addManual(
                ManualExpense(17_000, name.ifBlank { "NA" }, Category.FOOD.id, InstrumentType.UPI, Samples.at(2026, 12, 20, 10, index), null),
            )
            if (name.isBlank()) repo.updateMerchant(id, "NA")
            repo.confirmCategory(id, Category.FOOD.id, merchantName = name.ifBlank { "NA" }, learnRule = true)
            repo.updateMerchant(id, name.ifBlank { "NA" }.trim().ifBlank { "NA" })
            repo.confirmCategory(id, Category.FOOD.id, merchantName = name.trim().ifBlank { null }, learnRule = true)
        }
        assertTrue(db.merchantRuleDao().all().isEmpty())

        val blankId = repo.addManual(
            ManualExpense(18_000, "Cash expense", null, InstrumentType.CASH, Samples.at(2026, 12, 21), null),
        )
        repo.confirmCategory(blankId, Category.FOOD.id, merchantName = "Unknown", learnRule = true)
        assertTrue(db.merchantRuleDao().all().none { it.pattern in setOf("na", "n/a", "unknown", "upi", "") })
    }

    @Test
    fun renamedRealMerchantCanCreateAutoTagRule() = runTest {
        val id = repo.addManual(
            ManualExpense(17_000, "NA", Category.FOOD.id, InstrumentType.UPI, Samples.at(2026, 12, 22, 9, 15), null),
        )
        repo.confirmCategory(id, Category.FOOD.id, merchantName = "NA", learnRule = true)
        assertTrue(db.merchantRuleDao().all().isEmpty())

        repo.updateMerchant(id, "Chai Point")
        val renamed = repo.byId(id)!!
        assertEquals("Chai Point", renamed.merchantDisplay)
        assertEquals("chai point", renamed.merchantKey)

        repo.confirmCategory(id, Category.FOOD.id, learnRule = true)
        val rules = db.merchantRuleDao().all()
        assertEquals(1, rules.size)
        assertEquals("chai point", rules[0].pattern)
        assertEquals(Category.FOOD.id, rules[0].categoryId)
        assertEquals("Chai Point", rules[0].displayName)
        assertNull(repo.byId(id)!!.deletedAt)
    }
}
