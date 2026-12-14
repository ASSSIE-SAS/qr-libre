package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {
    @Test
    fun steps_advance_until_the_end() {
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.VALUE.next(pairingAvailable = true))
        assertEquals(OnboardingStep.PAIR, OnboardingStep.ACCESS.next(pairingAvailable = true))
        assertNull(OnboardingStep.PAIR.next(pairingAvailable = true))
    }

    @Test
    fun without_pairing_the_access_step_is_the_last_one() {
        assertEquals(
            listOf(OnboardingStep.VALUE, OnboardingStep.ACCESS),
            OnboardingStep.steps(pairingAvailable = false),
        )
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.VALUE.next(pairingAvailable = false))
        assertNull(OnboardingStep.ACCESS.next(pairingAvailable = false))
    }
}
