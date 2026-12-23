package io.github.enerccio.nomd.app.ui

import io.github.enerccio.nomd.protocol.Portion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorsTest {
    @Test
    fun aEuropeanLabelKeepsItsCarbohydratesWhenTheFiberIsTyped() {
        var values = Label.typed(emptyMap(), "carbs", 40.0, true)
        values = Label.typed(values, "fiber", 6.0, true)
        assertEquals(46.0, values.getValue("carbs"), 1e-9)
        assertEquals(40.0, Label.shown(values, "carbs", true)!!, 1e-9)
        values = Label.typed(values, "fiber", null, true)
        assertEquals(40.0, values.getValue("carbs"), 1e-9)
        assertNull(Label.typed(values, "carbs", null, true)["carbs"])
    }

    @Test
    fun anAmericanLabelHoldsTheTotal() {
        var values = Label.typed(mapOf("carbs" to 40.0), "fiber", 6.0, false)
        assertEquals(40.0, values.getValue("carbs"), 1e-9)
        values = Label.typed(values, "carbs", 50.0, false)
        assertEquals(50.0, Label.shown(values, "carbs", false)!!, 1e-9)
    }

    @Test
    fun emptyPortionsAreLeftOut() {
        val portions = listOf(Portion(key = "a", name = "1 slice", grams = 30.0), Portion(key = "b", name = " "))
        assertEquals(listOf("a"), portions.filled.map { it.key })
        assertEquals("a", portions.filled.defaultKey("a"))
        assertEquals("@grams", portions.filled.defaultKey("@grams"))
        assertEquals("", portions.filled.defaultKey("b"))
        assertEquals("", portions.filled.defaultKey(null))
    }

    @Test
    fun theFoodTakesInWhatTheOilLost() {
        assertEquals(0.0, FryingEdit(true, before = 500.0).uptake, 0.0)
        assertEquals(65.0, FryingEdit(true, before = 500.0, after = 440.0, crumbs = 10.0, loss = 5.0).uptake, 1e-9)
        assertEquals(0.0, FryingEdit(true, before = 500.0, after = 510.0).uptake, 0.0)
    }

    @Test
    fun periods() {
        assertEquals("2026-07-13" to "2026-07-19", periodOf("week", "2026-07-15"))
        assertEquals("2026-07-13" to "2026-07-19", periodOf("week", "2026-07-19"))
        assertEquals("2026-02-01" to "2026-02-28", periodOf("month", "2026-02-10"))
    }

    @Test
    fun axisStepsAreRound() {
        assertEquals(listOf(0.0, 500.0, 1000.0, 1500.0, 2000.0, 2500.0), ticks(0.0, 2100.0))
        assertEquals(listOf(80.0, 80.5, 81.0, 81.5, 82.0), ticks(80.2, 81.9))
        assertEquals(true, ticks(5.0, 5.0).size >= 2)
    }

    @Test
    fun rangesOfBloodwork() {
        assertEquals("137–145", labRange(137.0, 145.0))
        assertEquals("< 5", labRange(null, 5.0))
        assertNull(labRange(null, null))
        assertEquals("negative", labValue(null, "negative", "mmol/L"))
    }
}
