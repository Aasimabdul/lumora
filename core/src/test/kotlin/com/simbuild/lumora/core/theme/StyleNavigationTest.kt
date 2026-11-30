package com.simbuild.lumora.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleNavigationTest {
    private val min = StyleSwipe.minDistancePx(widthPx = 1080f, density = 3f) // max(288, 216) = 288

    @Test
    fun `minimum distance is the larger of the dp floor and a fraction of the width`() {
        assertEquals(288f, min, 0f)
        assertEquals(400f, StyleSwipe.minDistancePx(widthPx = 2000f, density = 2f), 0f)
    }

    @Test
    fun `long horizontal swipes change style in the expected direction`() {
        assertEquals(SwipeDirection.NEXT, StyleSwipe.direction(-400f, 20f, min))
        assertEquals(SwipeDirection.PREVIOUS, StyleSwipe.direction(400f, -20f, min))
    }

    @Test
    fun `short, diagonal, vertical or invalid drags never change style`() {
        assertEquals(SwipeDirection.NONE, StyleSwipe.direction(-100f, 0f, min))
        assertEquals(SwipeDirection.NONE, StyleSwipe.direction(-400f, 300f, min))
        assertEquals(SwipeDirection.NONE, StyleSwipe.direction(10f, 600f, min))
        assertEquals(SwipeDirection.NONE, StyleSwipe.direction(Float.NaN, 0f, min))
        assertEquals(SwipeDirection.NONE, StyleSwipe.direction(-400f, 0f, Float.POSITIVE_INFINITY))
    }

    @Test
    fun `a swipe exactly at the threshold counts`() {
        assertEquals(SwipeDirection.NEXT, StyleSwipe.direction(-min, 0f, min))
        assertEquals(SwipeDirection.NONE, StyleSwipe.direction(-min + 1f, 0f, min))
    }

    @Test
    fun `cycle lists built-in styles without the template and then custom themes`() {
        val ids = StyleCycle.ids(listOf("custom:a", "custom:a", "custom:b"))
        assertFalse(ThemeCatalog.TEMPLATE_IDS.any { it in ids })
        assertEquals(ThemeCatalog.all.size - ThemeCatalog.TEMPLATE_IDS.size + 2, ids.size)
        assertEquals(listOf("custom:a", "custom:b"), ids.takeLast(2))
    }

    @Test
    fun `stepping wraps around both ends`() {
        val ids = listOf("a", "b", "c")
        assertEquals("b", StyleCycle.step(ids, "a", 1))
        assertEquals("a", StyleCycle.step(ids, "c", 1))
        assertEquals("c", StyleCycle.step(ids, "a", -1))
        assertEquals("b", StyleCycle.step(ids, "a", 4))
    }

    @Test
    fun `unknown current style starts at the ends and an empty list gives null`() {
        val ids = listOf("a", "b", "c")
        assertEquals("a", StyleCycle.step(ids, "custom:gone", 1))
        assertEquals("c", StyleCycle.step(ids, "custom:gone", -1))
        assertNull(StyleCycle.step(emptyList(), "a", 1))
        assertTrue(StyleCycle.ids(emptyList()).isNotEmpty())
    }
}
