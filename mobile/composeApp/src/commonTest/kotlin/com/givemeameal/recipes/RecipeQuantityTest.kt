package com.givemeameal.recipes

import kotlin.test.Test
import kotlin.test.assertEquals

class RecipeQuantityTest {
    @Test
    fun showsWholeCountsAndPreservesFractionalCounts() {
        assertEquals("2", recipeQuantity("2.000", "count"))
        assertEquals("0.5", recipeQuantity("0.500", "count"))
    }

    @Test
    fun showsMeasurementsWithAtMostTwoDecimalsAndKeepsTinyShortagesVisible() {
        assertEquals("500 g", recipeQuantity("500.000", "g"))
        assertEquals("1.2 kg", recipeQuantity("1.200", "kg"))
        assertEquals("1.24 L", recipeQuantity("1.235", "L"))
        assertEquals("2 L", recipeQuantity("1.999", "L"))
        assertEquals("<0.01 g", recipeQuantity("0.001", "g"))
    }
}
