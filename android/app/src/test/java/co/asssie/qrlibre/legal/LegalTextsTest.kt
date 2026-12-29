package co.asssie.qrlibre.legal

import java.io.File
import org.junit.Assert.assertEquals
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

    /** Every company that receives data is named, in both copies of the policy. */
    @Test
    fun thePolicyNamesEveryProcessor() {
        (docs + raw).filter { "politica" in it.name }.forEach { file ->
            val text = file.readText()
            listOf("Cloudflare", "Resend", "Google LLC", "GitHub").forEach { processor ->
                assertTrue("${file.name} does not name $processor", text.contains(processor))
            }
        }
    }

    @Test
    fun theAvisoAndPolicyDiscloseNequiReceiptValidation() {
        val receiptDocs = (docs + raw).filter { file ->
            "aviso" in file.name || "politica" in file.name
        }
        receiptDocs.forEach { file ->
            val text = file.readText()
            assertTrue("${file.name} does not mention Nequi", text.contains("Nequi"))
            assertTrue("${file.name} does not mention the receipt QR", text.contains("QR"))
            assertTrue(
                "${file.name} does not say the raw QR is not stored",
                text.contains("no se guarda", ignoreCase = true) ||
                    text.contains("no se almacena", ignoreCase = true),
            )
            assertTrue(
                "${file.name} does not say the payer name is not stored",
                text.contains("nombre del pagador", ignoreCase = true),
            )
        }
    }

    /**
     * The policy promises that an unlinked phone asks Google for nothing.
     * Firebase registers on first launch by default, so the promise depends on
     * this manifest flag.
     */
    @Test
    fun firebaseDoesNotRegisterOnItsOwn() {
        val manifest = File(root, "android/app/src/main/AndroidManifest.xml").readText()
        val flag = Regex(
            "android:name=\"firebase_messaging_auto_init_enabled\"\\s+android:value=\"(\\w+)\"",
        )

        assertEquals("false", flag.find(manifest)?.groupValues?.get(1))
    }

    /**
     * The app speaks to Colombian merchants with "tú". Voseo forms slipped
     * into several texts; this keeps the Spanish strings and every legal text
     * free of the ones that were there.
     */
    @Test
    fun spanishTextsUseTuNotVoseo() {
        val voseo = Regex(
            "(?<![\\p{L}])(activás|podés|tenés|querés|aceptás|autorizás|elegís|reenviás|" +
                "vinculá|revisá|intentá|esperá|actualizá|escribí|abrí|volvé|activá|reenviá|" +
                "verificá|tocá|pegá|pedí|usá|escribinos|vos)(?![\\p{L}])",
            RegexOption.IGNORE_CASE,
        )
        val strings = File(root, "android/app/src/main/res/values/strings.xml")
        (docs + raw + strings).forEach { file ->
            val found = voseo.findAll(file.readText()).map { it.value }.toList()
            assertTrue("${file.name} still uses voseo: $found", found.isEmpty())
        }
    }

    /**
     * The in-app updater downloads the new APK from the ASSSIE backend. Both
     * copies of the data policy must disclose that download.
     */
    @Test
    fun thePolicyDisclosesTheUpdateDownload() {
        (docs + raw).filter { "politica" in it.name }.forEach { file ->
            assertTrue(
                "${file.name} does not disclose the update download",
                file.readText().contains("descarga de versiones nuevas"),
            )
        }
    }

    /** The backend keeps these two fields of a payment notice for 90 days. */
    @Test
    fun theAvisoAndPolicyDiscloseTheAccountDigitsAndTheRecipient() {
        (docs + raw).filter { "aviso" in it.name || "politica" in it.name }.forEach { file ->
            val text = file.readText()
            listOf("últimos 4 dígitos", "destinatario").forEach { detail ->
                assertTrue("${file.name} does not disclose: $detail", text.contains(detail))
            }
        }
    }
}
