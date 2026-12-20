package co.asssie.qrlibre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The in-app updater needs `REQUEST_INSTALL_PACKAGES` to hand a verified APK to
 * PackageInstaller. The manifest, the audited release permission list and the
 * README table must name it together so the release audit and the published
 * documentation cannot drift.
 */
class PermissionDocumentationTest {
    private val root: File = findRepoRoot()
    private val permission = "android.permission.REQUEST_INSTALL_PACKAGES"

    private fun findRepoRoot(): File =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { dir ->
                File(dir, "docs/legal").isDirectory &&
                    File(dir, "android/app/src/main/res/raw").isDirectory
            }
            ?: error("cannot find the repository root from ${File("").absoluteFile}")

    @Test
    fun manifestDeclaresRequestInstallPackages() {
        val raw = File(root, "android/app/src/main/AndroidManifest.xml").readText()
        val manifest = raw.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        val declaration =
            Regex(
                "<uses-permission[^>]*android:name=\"${Regex.escape(permission)}\"",
                RegexOption.DOT_MATCHES_ALL,
            )
        assertTrue(
            "AndroidManifest.xml does not declare $permission",
            declaration.containsMatchIn(manifest),
        )
    }

    @Test
    fun releasePermissionListIncludesRequestInstallPackages() {
        assertTrue(
            ".github/release-permissions.txt does not list $permission",
            permission in releasePermissions(),
        )
    }

    @Test
    fun readmePermissionTableDocumentsRequestInstallPackages() {
        val readme = File(root, "README.md").readText()
        assertTrue(
            "README.md does not document REQUEST_INSTALL_PACKAGES",
            readme.contains("`REQUEST_INSTALL_PACKAGES`"),
        )
    }

    @Test
    fun releasePermissionListStaysSorted() {
        val listed = releasePermissions()
        assertEquals("release-permissions.txt must stay in alphabetical order", listed.sorted(), listed)
    }

    private fun releasePermissions(): List<String> =
        File(root, ".github/release-permissions.txt")
            .readLines()
            .map(String::trim)
            .filter(String::isNotEmpty)
}
