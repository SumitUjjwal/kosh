package com.sumitujjwal.kosh.domain

import com.sumitujjwal.kosh.domain.model.MerchantNames
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MerchantNamesTest {
    @Test
    fun genericPlaceholdersCannotLearnRules() {
        listOf(null, "", "  ", "NA", "na", "N/A", "n/a", "Unknown", "UNKNOWN", "UPI", "upi").forEach { name ->
            assertTrue(name, MerchantNames.isGenericPlaceholder(name))
            assertFalse(name, MerchantNames.canLearnRule(name, name?.trim()?.lowercase()))
        }
    }

    @Test
    fun realMerchantsCanLearnRules() {
        assertFalse(MerchantNames.isGenericPlaceholder("Chai Point"))
        assertTrue(MerchantNames.canLearnRule("Chai Point", "chai point"))
        assertTrue(MerchantNames.canLearnRule("*yt8s@pty", "*yt8s@pty"))
    }
}
