package co.asssie.qrlibre.legal

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the long-form legal documents in `docs/legal` and the texts shipped in
 * `res/raw` on the same contact details. The in-app text was corrected last;
 * the markdown copies must not drift back to the old phone number or name an
 * individual as the data controller.
 */
class LegalTextsTest {

    private val root: File = findRepoRoot()
    private val docs = listOf(
        "aviso-de-privacidad.md",
        "politica-de-tratamiento.md",
        "terminos-y-condiciones.md",
    ).map { File(root, "docs/legal/$it") }
    private val raw = listOf(
        "legal_aviso.txt",
        "legal_politica.txt",
        "legal_terminos.txt",
    ).map { File(root, "android/app/src/main/res/raw/$it") }

    private fun findRepoRoot(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { dir ->
                File(dir, "docs/legal").isDirectory &&
                    File(dir, "android/app/src/main/res/raw").isDirectory
            }
            ?: error("cannot find the repository root from ${File("").absoluteFile}")

    @Test
    fun theOldContactPhoneIsGone() {
        val old = "318 693 3354"

        (docs + raw).forEach { file ->
            assertFalse("${file.name} still shows the old phone", file.readText().contains(old))
        }
    }

    @Test
    fun everyLegalTextUsesTheCorrectedContactPhone() {
        val phone = "300 520 4177"

        (docs + raw).forEach { file ->
            assertTrue("${file.name} is missing the corrected phone", file.readText().contains(phone))
        }
    }

    @Test
    fun noLegalTextNamesAnIndividualAsTheController() {
        (docs + raw).forEach { file ->
            assertFalse("${file.name} still names an individual", file.readText().contains("Erik Rojas"))
        }
    }
}
