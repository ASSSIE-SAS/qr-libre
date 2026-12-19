plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.jvm") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    // FCM: reads android/app/google-services.json at build time (#206).
    id("com.google.gms.google-services") version "4.6.0" apply false
    // Static analysis and ktlint formatting rules (#290).
    id("io.gitlab.arturbosch.detekt") version "1.23.7" apply false
}

// Every module runs the same Detekt configuration. Findings that existed when
// the gate was introduced live in each module's detekt-baseline.xml and do not
// fail the build; new findings do. Run `./gradlew detekt` before a PR.
subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        baseline = file("detekt-baseline.xml")
        parallel = true
    }
    dependencies {
        "detektPlugins"("io.gitlab.arturbosch.detekt:detekt-formatting:1.23.7")
    }
    // Detekt runs on its own Kotlin compiler; keep the project's Kotlin
    // version from being forced onto it.
    configurations.matching { it.name == "detekt" }.all {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jetbrains.kotlin") {
                useVersion(io.gitlab.arturbosch.detekt.getSupportedKotlinVersion())
            }
        }
    }
}
