// Pure business rules: parsers, credit selection, 4x1000 (GMF), day windows.
// This module deliberately has no Android plugin, so an `import android.*`
// here does not compile. That is the layer boundary, enforced by the build
// (#290). It shares the app's Detekt thresholds and has its own baselines.
plugins {
    id("org.jetbrains.kotlin.jvm")
    id("io.gitlab.arturbosch.detekt")
    id("org.jlleitschuh.gradle.ktlint")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.files("app/config/detekt/detekt.yml"))
    baseline = file("config/detekt/baseline.xml")
    source.setFrom("src/main/java", "src/test/java")
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "17"
}

tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach {
    jvmTarget = "17"
}

ktlint {
    version.set("1.5.0")
    outputToConsole.set(true)
    baseline.set(file("config/ktlint/baseline.xml"))
}
