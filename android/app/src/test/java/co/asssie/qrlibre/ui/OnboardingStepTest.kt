package co.asssie.qrlibre.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {
    @Test
    fun steps_advance_until_the_end() {
        assertEquals(
            listOf(
                OnboardingStep.VALUE,
                OnboardingStep.RADAR,
                OnboardingStep.ACCESS,
                OnboardingStep.PAIR,
            ),
            OnboardingStep.steps(pairingAvailable = true),
        )
        assertEquals(OnboardingStep.RADAR, OnboardingStep.VALUE.next(pairingAvailable = true))
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.RADAR.next(pairingAvailable = true))
        assertEquals(OnboardingStep.PAIR, OnboardingStep.ACCESS.next(pairingAvailable = true))
        assertNull(OnboardingStep.PAIR.next(pairingAvailable = true))
    }

    @Test
    fun without_pairing_the_flow_keeps_radar_and_ends_at_access() {
        assertEquals(
            listOf(OnboardingStep.VALUE, OnboardingStep.RADAR, OnboardingStep.ACCESS),
            OnboardingStep.steps(pairingAvailable = false),
        )
        assertEquals(OnboardingStep.RADAR, OnboardingStep.VALUE.next(pairingAvailable = false))
        assertEquals(OnboardingStep.ACCESS, OnboardingStep.RADAR.next(pairingAvailable = false))
        assertNull(OnboardingStep.ACCESS.next(pairingAvailable = false))
    }
}
