package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {
    @Test
    fun steps_advance_until_the_end() {
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.VALUE.next())
        assertEquals(OnboardingStep.PAIR, OnboardingStep.ACCESS.next())
        assertNull(OnboardingStep.PAIR.next())
    }
}
