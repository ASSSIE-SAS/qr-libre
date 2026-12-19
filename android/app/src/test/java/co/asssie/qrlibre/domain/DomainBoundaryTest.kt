package co.asssie.qrlibre.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * `domain/` is pure Kotlin: no Android framework, Compose or data-layer imports.
 * Keeps the dependency direction ui -> domain <- data enforceable in JVM tests
 * until the package is extracted into its own Android-free Gradle module (#290).
 */
class DomainBoundaryTest {
    /** Existing cross-layer imports to clean in #290; new files cannot add more. */
    private val knownCoupling = setOf("RadarNotice.kt", "CreditSelection.kt")

    private fun domainAt(
        start: File,
        relative: String,
    ): File? {
        val candidate = File(start, "$relative/co/asssie/qrlibre/domain")
        return candidate.takeIf { it.isDirectory }
    }

    private fun findDomainDir(): File {
        val relativePaths =
            listOf(
                "src/main/java",
                "app/src/main/java",
                "android/app/src/main/java",
            )
        val starts = generateSequence(File("").absoluteFile) { it.parentFile }
        for (start in starts) {
            val found = relativePaths.firstNotNullOfOrNull { relative -> domainAt(start, relative) }
            if (found != null) return found
        }
        error("cannot find domain package from ${File("").absoluteFile}")
    }

    private fun kotlinFiles(dir: File): List<File> {
        val found = mutableListOf<File>()
        dir.walkTopDown().forEach { file ->
            if (file.isFile && file.extension == "kt") found += file
        }
        return found
    }

    @Test
    fun domainFilesDoNotImportAndroidOrDataOrUi() {
        val framework = listOf("import android.", "import androidx.")
        val layers =
            listOf(
                "import co.asssie.qrlibre.ui.",
                "import co.asssie.qrlibre.data.",
                "import co.asssie.qrlibre.speaker.",
            )
        val files = kotlinFiles(findDomainDir())
        assertTrue("domain package is empty", files.isNotEmpty())
        files.forEach { file ->
            val lines = file.readLines().map { it.trim() }
            framework.forEach { prefix ->
                assertTrue(
                    "${file.name} must not contain '$prefix'",
                    lines.none { it.startsWith(prefix) },
                )
            }
            if (file.name !in knownCoupling) {
                layers.forEach { prefix ->
                    assertTrue(
                        "${file.name} must not contain '$prefix' (baseline #290)",
                        lines.none { it.startsWith(prefix) },
                    )
                }
            }
        }
    }
}
