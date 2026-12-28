package com.sumitujjwal.kosh.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MerchantGlyphTest {
    @Test
    fun stripsLeadingPunctuationFromUpiHandles() {
        assertEquals('Y', MerchantGlyph.letter("*yt8s@pty"))
        assertEquals('Z', MerchantGlyph.letter("zeptomarketplac846299.rzp@rxairtel"))
        assertEquals('D', MerchantGlyph.letter("Dominos Pizza"))
        assertEquals('I', MerchantGlyph.letter("ISHARATH BANU"))
    }

    @Test
    fun maskedOrDigitOnlyNamesHaveNoLetter() {
        assertNull(MerchantGlyph.letter("*******************6533@fbpe"))
        assertNull(MerchantGlyph.letter("***"))
        assertNull(MerchantGlyph.letter("   "))
        assertNull(MerchantGlyph.letter(null))
        assertNull(MerchantGlyph.letter("6533@fbpe"))
    }
}
