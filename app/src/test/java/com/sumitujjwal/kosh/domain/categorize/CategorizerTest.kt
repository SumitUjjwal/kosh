package com.sumitujjwal.kosh.domain.categorize

import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.Direction
import com.sumitujjwal.kosh.domain.model.InstrumentType
import com.sumitujjwal.kosh.domain.model.ParsedTransaction
import com.sumitujjwal.kosh.domain.model.TxnStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class CategorizerTest {
    private fun p(merchant: String, masked: Boolean = false) = ParsedTransaction(
        10_000, Direction.DEBIT, merchant, merchant.lowercase(), InstrumentType.UPI, "1234", null, null, 0L, true, "t", masked,
    )

    @Test
    fun learnedRuleBeatsDictionary() {
        val c = Categorizer.categorize(p("swiggy@upi"), listOf(MerchantRule("swiggy@upi", Category.GROCERIES.id)))
        assertEquals(Category.GROCERIES.id, c.categoryId)
        assertEquals(1, c.tier)
    }

    @Test
    fun localShopKeywords() {
        assertEquals(Category.GROCERIES.id, Categorizer.categorize(p("Sri Lakshmi Kirana Store"), emptyList()).categoryId)
        assertEquals(Category.HEALTH.id, Categorizer.categorize(p("Apollo Pharmacy"), emptyList()).categoryId)
        assertEquals(Category.FOOD.id, Categorizer.categorize(p("Anand Chai Point"), emptyList()).categoryId)
        assertEquals(Category.TRAVEL.id, Categorizer.categorize(p("rapido@ybl"), emptyList()).categoryId)
    }

    @Test
    fun pspSuffixIsNotMerchant() {
        // @rxairtel is the payment handle suffix, not an Airtel recharge.
        val c = Categorizer.categorize(p("q8372615@rxairtel"), emptyList())
        assertEquals(TxnStatus.PENDING_REVIEW, c.status)
    }

    @Test
    fun personalNameAndMaskedVpaNeedReview() {
        assertEquals(3, Categorizer.categorize(p("ISHARATH BANU"), emptyList()).tier)
        assertEquals(TxnStatus.PENDING_REVIEW, Categorizer.categorize(p("*yt8s@pty", masked = true), emptyList()).status)
    }

    @Test
    fun freeTextLabelsResolve() {
        assertEquals(Category.FOOD, Category.fromLabel("food"))
        assertEquals(Category.GROCERIES, Category.fromLabel("Groceries"))
        assertEquals(Category.TRAVEL, Category.fromLabel("travel"))
    }
}
