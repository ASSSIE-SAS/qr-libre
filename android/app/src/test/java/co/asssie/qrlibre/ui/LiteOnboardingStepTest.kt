package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiteOnboardingStepTest {

    @Test
    fun theLiteFlowGoesValueThenLinkThenReady() {
        assertEquals(LiteOnboardingStep.LINK, LiteOnboardingStep.VALUE.next())
        assertEquals(LiteOnboardingStep.READY, LiteOnboardingStep.LINK.next())
        assertNull(LiteOnboardingStep.READY.next())
    }
}
