// Pure business rules: parsers, credit selection, 4x1000 (GMF), day windows.
// This module deliberately has no Android plugin, so an `import android.*`
// here does not compile. That is the layer boundary, enforced by the build.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
