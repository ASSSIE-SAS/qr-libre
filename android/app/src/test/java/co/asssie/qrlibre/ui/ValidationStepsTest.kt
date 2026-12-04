package co.asssie.qrlibre.ui

import co.asssie.qrlibre.R
import org.junit.Assert.assertEquals
import org.junit.Test

class ValidationStepsTest {

    @Test
    fun forwardingComesBeforeTheTokenAndNoStepIsDropped() {
        val expectedTitles = listOf(
            R.string.validation_step_email_title,
            R.string.validation_step_forward_title,
            R.string.validation_step_token_title,
        )

        assertEquals(
            "the address must be explained before the token: forwarding never uses the token",
            expectedTitles,
            validationSteps.map { it.title },
        )
    }

    @Test
    fun eachStepKeepsItsOwnBody() {
        val expectedBodies = mapOf(
            R.string.validation_step_email_title to R.string.validation_step_email_body,
            R.string.validation_step_forward_title to R.string.validation_step_forward_body,
            R.string.validation_step_token_title to R.string.validation_step_token_body,
        )

        assertEquals("exactly three steps are rendered", 3, validationSteps.size)
        validationSteps.forEach { step ->
            assertEquals(
                "step ${step.title} must keep its own body",
                expectedBodies.getValue(step.title),
                step.body,
            )
        }
    }

    @Test
    fun theTokenExplanationKeepsTheFourPointsInOrder() {
        assertEquals(
            listOf(
                R.string.validation_token_forward,
                R.string.validation_token_scope,
                R.string.validation_token_server,
                R.string.validation_token_not_proof,
            ),
            validationTokenPoints,
        )
    }
}
