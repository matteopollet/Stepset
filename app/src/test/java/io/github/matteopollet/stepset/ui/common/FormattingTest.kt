package io.github.matteopollet.stepset.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattingTest {

    @Test
    fun `a load reads with either decimal separator`() {
        assertEquals(22.5, parseLoad("22,5")!!, 0.0)
        assertEquals(22.5, parseLoad("22.5")!!, 0.0)
        assertEquals(20.0, parseLoad("20")!!, 0.0)
        assertNull(parseLoad(""))
    }
}
