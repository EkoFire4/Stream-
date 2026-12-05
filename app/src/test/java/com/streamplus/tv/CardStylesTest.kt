package com.streamplus.tv

import com.streamplus.tv.data.CardStyles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardStylesTest {
    @Test
    fun sizesChangeTheDimensions() {
        assertEquals(110, CardStyles.spec("compact", "rounded", true).widthDp)
        assertEquals(140, CardStyles.spec("standard", "rounded", true).widthDp)
        assertEquals(180, CardStyles.spec("large", "rounded", true).widthDp)
        val wide = CardStyles.spec("landscape", "rounded", true)
        assertTrue(wide.landscape && wide.widthDp > wide.heightDp)
    }

    @Test
    fun shapesChangeTheCorners() {
        assertEquals(0, CardStyles.spec("standard", "sharp", true).cornerDp)
        assertEquals(12, CardStyles.spec("standard", "rounded", true).cornerDp)
        assertEquals(70, CardStyles.spec("standard", "pill", true).cornerDp)
        assertEquals(67, CardStyles.spec("landscape", "pill", true).cornerDp)
    }

    @Test
    fun titlesCanBeHidden() {
        assertFalse(CardStyles.spec("standard", "rounded", false).showTitle)
    }

    @Test
    fun unknownValuesFallBackToStandard() {
        val spec = CardStyles.spec("???", "???", true)
        assertEquals(140, spec.widthDp)
        assertEquals(12, spec.cornerDp)
        assertEquals("Standard", CardStyles.sizeLabel("???"))
        assertEquals("Rounded", CardStyles.shapeLabel("???"))
    }
}
