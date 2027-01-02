package com.sumitujjwal.kosh.ui

import com.sumitujjwal.kosh.domain.model.Category
import com.sumitujjwal.kosh.domain.model.CategoryCatalog
import com.sumitujjwal.kosh.ui.theme.DarkPalette
import com.sumitujjwal.kosh.ui.theme.LightPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CategoryToneTest {
    @Test
    fun builtInSpendCategoriesUseDistinctMidToneColors() {
        val colors = Category.spendCategories
            .filter { it != Category.OTHER }
            .map { CategoryCatalog().byId(it.id)!!.color }
        assertEquals(colors.size, colors.toSet().size)
        colors.forEach { color ->
            val rgb = color and 0xFFFFFF
            val r = ((rgb shr 16) and 0xFF)
            val g = ((rgb shr 8) and 0xFF)
            val b = (rgb and 0xFF)
            val max = maxOf(r, g, b)
            val min = minOf(r, g, b)
            assertTrue("color $color is too neon", max - min < 140)
            assertTrue("color $color is too pale", max < 210)
        }
    }

    @Test
    fun badgeForegroundStaysCloseToCategoryColorOnLightPaper() {
        val food = CategoryCatalog().byId(Category.FOOD.id)!!.color
        val tone = categoryTone(food, LightPalette)
        assertEquals(tone.swatch, tone.badgeFg)
        assertEquals(tone.swatch, tone.bar)
        assertNotEquals(tone.badgeBg, LightPalette.paper)
    }

    @Test
    fun darkThemeLiftsCategoryColorForBadgesAndBars() {
        val food = CategoryCatalog().byId(Category.FOOD.id)!!.color
        val light = categoryTone(food, LightPalette)
        val dark = categoryTone(food, DarkPalette)
        assertTrue(luminance(dark.badgeFg) > luminance(light.badgeFg))
        assertTrue(abs(luminance(dark.badgeFg) - luminance(dark.badgeBg)) > 0.08f)
    }

    private fun luminance(color: androidx.compose.ui.graphics.Color): Float {
        fun channel(v: Float): Float = if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) + 0.0722f * channel(color.blue)
    }
}
