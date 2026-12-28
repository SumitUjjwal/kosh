package com.sumitujjwal.kosh.domain

import com.sumitujjwal.kosh.domain.bin.BackfillDays
import com.sumitujjwal.kosh.domain.bin.RecycleBin
import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.domain.model.CategoryOption
import com.sumitujjwal.kosh.domain.period.MonthSelection
import com.sumitujjwal.kosh.domain.period.Periods
import com.sumitujjwal.kosh.domain.search.SearchableTxn
import com.sumitujjwal.kosh.domain.search.TransactionSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.time.ZonedDateTime

class SearchMonthBinCategoryTest {

    private val pets = CategoryOption("custom_pets_1", "Pets", "🏷️", 0xFF81C784, custom = true)
    private val catalog = CategoryCatalog(listOf(pets))

    private fun txn(
        merchant: String? = "Dominos Pizza",
        key: String? = "dominos pizza",
        category: String? = Category.FOOD.id,
        bank: String? = "slice",
        acct: String? = "7215",
        ref: String? = "672831670335",
        note: String? = null,
        amount: Long = 23_315,
    ) = SearchableTxn(merchant, key, category, bank, acct, ref, note, amount)

    @Test
    fun searchMatchesAcrossFieldsCaseInsensitively() {
        assertTrue(TransactionSearch.matches(txn(), "dominos", catalog))
        assertTrue(TransactionSearch.matches(txn(), "DOMINOS", catalog))
        assertTrue(TransactionSearch.matches(txn(merchant = "*yt8s@pty", key = "*yt8s@pty"), "yt8s@pty", catalog))
        assertTrue(TransactionSearch.matches(txn(), "food", catalog)) // category display name "Food & Dining"
        assertTrue(TransactionSearch.matches(txn(), "dining", catalog))
        assertTrue(TransactionSearch.matches(txn(), "SLICE", catalog))
        assertTrue(TransactionSearch.matches(txn(), "7215", catalog))
        assertTrue(TransactionSearch.matches(txn(), "672831670335", catalog))
        assertTrue(TransactionSearch.matches(txn(note = "Team lunch"), "lunch", catalog))
        assertTrue(TransactionSearch.matches(txn(category = pets.id), "pets", catalog))
        assertFalse(TransactionSearch.matches(txn(), "zepto", catalog))
    }

    @Test
    fun searchMatchesAmounts() {
        assertTrue(TransactionSearch.matches(txn(amount = 29_500), "295", catalog))
        assertTrue(TransactionSearch.matches(txn(amount = 450_000), "4500", catalog))
        assertTrue(TransactionSearch.matches(txn(amount = 450_000), "4,500", catalog))
        assertTrue(TransactionSearch.matches(txn(amount = 23_315), "233.15", catalog))
        assertTrue(TransactionSearch.matches(txn(amount = 23_315), "₹233", catalog))
        assertFalse(TransactionSearch.matches(txn(amount = 29_500), "296", catalog))
    }

    @Test
    fun searchWithMultipleTokensRequiresAll() {
        assertTrue(TransactionSearch.matches(txn(), "dominos slice", catalog))
        assertFalse(TransactionSearch.matches(txn(), "dominos hdfc", catalog))
    }

    @Test
    fun blankSearchReturnsEverything() {
        val list = listOf(txn(), txn(merchant = "Zepto"))
        assertEquals(2, TransactionSearch.filter(list, "  ", catalog) { it }.size)
        assertEquals(1, TransactionSearch.filter(list, "zepto", catalog) { it }.size)
    }

    private fun ms(y: Int, m: Int, d: Int) = ZonedDateTime.of(y, m, d, 12, 0, 0, 0, Periods.zone).toInstant().toEpochMilli()

    @Test
    fun monthFilteringAndNavigation() {
        val dec = MonthSelection(YearMonth.of(2026, 12))
        assertTrue(Periods.inSelection(ms(2026, 12, 1), dec))
        assertTrue(Periods.inSelection(ms(2026, 12, 31), dec))
        assertFalse(Periods.inSelection(ms(2026, 11, 30), dec))
        assertFalse(Periods.inSelection(ms(2027, 1, 1), dec))
        assertTrue(Periods.inSelection(ms(2025, 3, 3), MonthSelection(null)))

        val stamps = listOf(ms(2026, 12, 2), ms(2026, 11, 2), ms(2026, 12, 20))
        assertEquals(2, Periods.filter(stamps, dec) { it }.size)
        assertEquals(3, Periods.filter(stamps, MonthSelection(null)) { it }.size)

        val current = YearMonth.of(2026, 12)
        assertFalse(Periods.canGoNext(current, current))
        assertTrue(Periods.canGoNext(current.minusMonths(1), current))
        assertEquals(current, Periods.next(current, current))
        assertEquals(YearMonth.of(2026, 11), Periods.previous(current))
        assertEquals("Dec 2026", Periods.label(dec))
        assertEquals("All time", Periods.label(MonthSelection(null)))
    }

    @Test
    fun backfillDaysAreClampedTo7Through90() {
        assertEquals(7, BackfillDays.clamp(1))
        assertEquals(7, BackfillDays.clamp(7))
        assertEquals(30, BackfillDays.clamp(30))
        assertEquals(45, BackfillDays.clamp(45))
        assertEquals(90, BackfillDays.clamp(90))
        assertEquals(90, BackfillDays.clamp(365))
        assertEquals(30, BackfillDays.DEFAULT)
    }

    @Test
    fun recycleBinRetentionIsThirtyDays() {
        val day = 24L * 60 * 60 * 1000
        val deletedAt = 1_000_000_000_000L
        assertEquals(30, RecycleBin.daysLeft(deletedAt, deletedAt))
        assertEquals(30, RecycleBin.daysLeft(deletedAt, deletedAt + 1000))
        assertEquals(1, RecycleBin.daysLeft(deletedAt, deletedAt + 29 * day + 1000))
        assertEquals(0, RecycleBin.daysLeft(deletedAt, deletedAt + 30 * day))
        assertFalse(RecycleBin.isExpired(deletedAt, deletedAt + 30 * day))
        assertTrue(RecycleBin.isExpired(deletedAt, deletedAt + 30 * day + 1))
        assertEquals("Expires in 30 days", RecycleBin.expiryLabel(deletedAt, deletedAt))
        assertEquals("Expires in 1 day", RecycleBin.expiryLabel(deletedAt, deletedAt + 29 * day))
    }

    @Test
    fun catalogCombinesBuiltInAndCustomCategories() {
        assertTrue(catalog.spendOptions.any { it.id == pets.id })
        assertEquals("🏷️ Pets", catalog.label(pets.id))
        assertEquals("🍽️ Food & Dining", catalog.label(Category.FOOD.id))
        assertEquals("Uncategorized", catalog.label(null))
        assertEquals(pets.id, catalog.resolveLabel("pets"))
        assertEquals(pets.id, catalog.resolveLabel(" Pets "))
        assertEquals(Category.FOOD.id, catalog.resolveLabel("food"))
        assertNull(catalog.resolveLabel("random shop name"))
        assertNotNull(CategoryCatalog.validateName("Pets", catalog))
        assertNotNull(CategoryCatalog.validateName("groceries", catalog))
        assertNotNull(CategoryCatalog.validateName("  ", catalog))
        assertNull(CategoryCatalog.validateName("Gym", catalog))
    }
}
