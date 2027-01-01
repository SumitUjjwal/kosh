package com.sumitujjwal.kosh.export

import com.sumitujjwal.kosh.data.db.TransactionEntity
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.CategoryOption
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.TxnStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonImporterTest {
    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val catalog = CategoryCatalog(
        listOf(CategoryOption("custom_pets_1", "Pets", "🏷️", 0xFFB85A52, custom = true)),
    )

    @Test
    fun parsesKoshExportFormat() {
        val json = Exporter.toJson(
            listOf(
                TransactionEntity(
                    id = 42,
                    amountPaise = 29_500,
                    direction = "DEBIT",
                    merchantDisplay = "Zepto",
                    merchantKey = "zepto",
                    categoryId = Category.GROCERIES.id,
                    instrumentType = InstrumentType.UPI.name,
                    accountLast4 = "1029",
                    bankName = "Bank of Baroda",
                    referenceId = "125158940638",
                    timestamp = 1_798_000_000_000L,
                    source = "SMS",
                    status = TxnStatus.AUTO.name,
                    note = "weekly",
                ),
            ),
        )
        val parsed = JsonImporter.parse(json, zone)
        assertEquals(1, parsed.rows.size)
        assertEquals(0, parsed.invalidCount)
        val row = parsed.rows.single()
        assertEquals(42L, row.exportId)
        assertEquals(29_500L, row.amountPaise)
        assertEquals(1_798_000_000_000L, row.timestamp)
        assertEquals(Direction.DEBIT, row.direction)
        assertEquals("Zepto", row.merchant)
        assertEquals(Category.GROCERIES.id, row.categoryRaw)
        assertEquals("1029", row.accountLast4)
        assertEquals("125158940638", row.referenceId)
        assertEquals(InstrumentType.UPI, row.instrument)
        assertEquals("weekly", row.note)
        assertEquals("Bank of Baroda", row.bank)
    }

    @Test
    fun parsesMinimalHandWrittenArray() {
        val json = """
            [
              {"amount":"42.10","date":"2026-12-28","merchant":"Chai Point","category":"Food & Dining"},
              {"amountPaise":15000,"timestamp":1798000000000,"direction":"CREDIT","merchant":"Refund","utr":"ABC123"}
            ]
        """.trimIndent()
        val parsed = JsonImporter.parse(json, zone)
        assertEquals(2, parsed.rows.size)
        assertEquals(0, parsed.invalidCount)
        assertEquals(4_210L, parsed.rows[0].amountPaise)
        assertEquals(Direction.DEBIT, parsed.rows[0].direction)
        assertEquals(
            LocalDate.of(2026, 12, 28).atStartOfDay(zone).toInstant().toEpochMilli(),
            parsed.rows[0].timestamp,
        )
        assertEquals(15_000L, parsed.rows[1].amountPaise)
        assertEquals(Direction.CREDIT, parsed.rows[1].direction)
        assertEquals("ABC123", parsed.rows[1].referenceId)
    }

    @Test
    fun skipsInvalidRowsWithoutCrashing() {
        val json = """
            { "transactions": [
              {"amount": 10, "timestamp": 1798000000000, "merchant": "Ok"},
              {"merchant": "No amount", "timestamp": 1798000000000},
              {"amount": -5, "timestamp": 1798000000000},
              {"amount": 12, "date": "not-a-date"},
              "not-an-object",
              {"amount": 8, "timestamp": 1798000001000, "direction": "SIDEWAYS"}
            ]}
        """.trimIndent()
        val parsed = JsonImporter.parse(json, zone)
        assertEquals(1, parsed.rows.size)
        assertEquals(5, parsed.invalidCount)
        assertEquals("Ok", parsed.rows.single().merchant)
    }

    @Test
    fun malformedJsonIsReportedAndDoesNotCrash() {
        val parsed = JsonImporter.parse("{nope", zone)
        assertTrue(parsed.rows.isEmpty())
        assertEquals("Could not read JSON", parsed.parseError)
    }

    @Test
    fun categoryMatchingIsCaseInsensitiveForIdsAndNames() {
        assertEquals(Category.FOOD.id, JsonImporter.matchCategory("food", catalog))
        assertEquals(Category.FOOD.id, JsonImporter.matchCategory("Food & Dining", catalog))
        assertEquals(Category.GROCERIES.id, JsonImporter.matchCategory("GROCERIES", catalog))
        assertEquals("custom_pets_1", JsonImporter.matchCategory("pets", catalog))
        assertEquals("custom_pets_1", JsonImporter.matchCategory("custom_pets_1", catalog))
        assertNull(JsonImporter.matchCategory("spaceships", catalog))
    }

    @Test
    fun unknownCategoryBecomesUncategorizedPendingReview() {
        val parsed = JsonImporter.parse(
            """[{"amount": 20, "timestamp": 1798000000000, "merchant": "Cafe", "category": "spaceships"}]""",
            zone,
        )
        val classified = JsonImporter.classify(parsed, emptyList(), catalog)
        assertEquals(1, classified.newCount)
        assertNull(classified.fresh.single().categoryId)
        assertEquals(TxnStatus.PENDING_REVIEW, classified.fresh.single().status)
    }

    @Test
    fun duplicatesMatchExportIdReferenceAndAmountWindow() {
        val existing = listOf(
            txn(id = 7, amount = 10_000, ts = 1_000_000, merchant = "Cafe", ref = "UTR1"),
            txn(id = 8, amount = 20_000, ts = 2_000_000, merchant = "Store", ref = null),
        )
        val byId = JsonImporter.parse("""[{"id":7,"amountPaise":999,"timestamp":9}]""", zone)
        assertEquals(1, JsonImporter.classify(byId, existing, catalog).duplicateCount)

        val byRef = JsonImporter.parse(
            """[{"amount": 1, "timestamp": 9, "referenceId": "utr1"}]""",
            zone,
        )
        assertEquals(1, JsonImporter.classify(byRef, existing, catalog).duplicateCount)

        val byWindow = JsonImporter.parse(
            """[{"amountPaise": 20000, "timestamp": 2030000, "merchant": "store", "direction": "DEBIT"}]""",
            zone,
        )
        assertEquals(1, JsonImporter.classify(byWindow, existing, catalog).duplicateCount)

        val outside = JsonImporter.parse(
            """[{"amountPaise": 20000, "timestamp": 2200000, "merchant": "store"}]""",
            zone,
        )
        assertEquals(1, JsonImporter.classify(outside, existing, catalog).newCount)
    }

    @Test
    fun sameFileDoesNotCreateTwoFreshRows() {
        val json = """
            [
              {"amount": 10, "timestamp": 1798000000000, "merchant": "Cafe"},
              {"amount": 10, "timestamp": 1798000000000, "merchant": "Cafe"}
            ]
        """.trimIndent()
        val classified = JsonImporter.classify(JsonImporter.parse(json, zone), emptyList(), catalog)
        assertEquals(1, classified.newCount)
        assertEquals(1, classified.duplicateCount)
    }

    private fun txn(
        id: Long,
        amount: Long,
        ts: Long,
        merchant: String,
        ref: String?,
    ) = TransactionEntity(
        id = id,
        amountPaise = amount,
        direction = "DEBIT",
        merchantDisplay = merchant,
        merchantKey = merchant.lowercase(),
        categoryId = Category.FOOD.id,
        instrumentType = "CASH",
        accountLast4 = null,
        bankName = null,
        referenceId = ref,
        timestamp = ts,
        source = "MANUAL",
        status = "CONFIRMED",
    )
}
