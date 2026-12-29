import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
    id("io.gitlab.arturbosch.detekt")
    id("org.jlleitschuh.gradle.ktlint")
}

// Release signing is optional so a clean checkout and CI can still build.
// Lookup order: QR_LIBRE_KEYSTORE_PROPERTIES, then ../../keystore.properties
// (the repository root). The properties file holds the passwords and lives
// outside version control; nothing secret is written here.
val keystoreEnvPath = System.getenv("QR_LIBRE_KEYSTORE_PROPERTIES")
val repoKeystoreFile = File(projectDir, "../../keystore.properties").canonicalFile
val keystorePropertiesFile: File? = keystoreEnvPath
    ?.takeIf { it.isNotBlank() }
    ?.let { File(it) }
    ?.takeIf { it.isFile }
    ?: repoKeystoreFile.takeIf { it.isFile }

if (!keystoreEnvPath.isNullOrBlank() && !File(keystoreEnvPath).isFile) {
    logger.warn("QR Libre: QR_LIBRE_KEYSTORE_PROPERTIES points to a missing file: $keystoreEnvPath")
}

val keystoreProperties = Properties().apply {
    keystorePropertiesFile?.inputStream()?.use { load(it) }
}

// Only use the file when it carries all four required keys.
val releaseKeystoreFile: File? = keystorePropertiesFile?.takeIf {
    listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .all { key -> !keystoreProperties.getProperty(key).isNullOrBlank() }
}

if (releaseKeystoreFile == null) {
    logger.lifecycle(
        "QR Libre: no complete keystore.properties found; release builds will fail without a signing config.",
    )
} else {
    logger.lifecycle("QR Libre: release signing uses $releaseKeystoreFile")
}

// Google Play builds (-Pqrlibre.play=true) may not install APKs themselves: the
// updater and its permission are left out and Play delivers every update. The
// property works with both editions and leaves the variant names unchanged.
val playStoreBuild = (project.findProperty("qrlibre.play") as String?)?.toBoolean() == true

android {
    namespace = "co.asssie.qrlibre"
    compileSdk = 36

    defaultConfig {
        applicationId = "co.asssie.qrlibre"
        minSdk = 26
        targetSdk = 36
        versionCode = 30
        versionName = "0.8.20"
        buildConfigField("boolean", "PLAY_STORE", playStoreBuild.toString())
    }

    if (playStoreBuild) {
        // Build-type manifests are merged over main, so this overlay can
        // remove what main declares.
        listOf("debug", "release").forEach { buildType ->
            sourceSets.getByName(buildType).manifest.srcFile("src/play/AndroidManifest.xml")
        }
    }

    signingConfigs {
        val propertiesFile = releaseKeystoreFile
        if (propertiesFile != null) {
            create("release") {
                val storePath = File(keystoreProperties.getProperty("storeFile"))
                storeFile =
                    if (storePath.isAbsolute) {
                        storePath
                    } else {
                        propertiesFile.parentFile.resolve(storePath)
                    }
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                // Ship every scheme the platform understands: v1 for old
                // devices, v2 for Android 7+, v3 for key rotation. A v2-only
                // APK looks older to installers and scanners than it is.
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("full") {
            dimension = "edition"
            buildConfigField("boolean", "LITE", "false")
        }
        create("lite") {
            dimension = "edition"
            applicationIdSuffix = ".lite"
            versionNameSuffix = "-lite"
            buildConfigField("boolean", "LITE", "true")
        }
    }

    buildTypes {
        debug {
            // Staging/test builds may point to another HTTPS API with
            // -Pqrlibre.apiBaseUrl=https://staging.example. Release builds
            // always keep the production host.
            val apiBaseUrl =
                (project.findProperty("qrlibre.apiBaseUrl") as String?)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: "https://api.asssie.co"
            require(apiBaseUrl.startsWith("https://")) {
                "qrlibre.apiBaseUrl must be an https:// URL"
            }
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
            buildConfigField("boolean", "DEV_BUILD", "true")
            buildConfigField("boolean", "EMAIL_ENABLED", "true")
            buildConfigField("boolean", "SPEAKER_ENABLED", "true")
        }
        release {
            buildConfigField("String", "API_BASE_URL", "\"https://api.asssie.co\"")
            // Keep the development banner visible on pilot builds as a warning;
            // stable releases pass -Pqrlibre.stable=true to turn it off without editing code.
            val stable = (project.findProperty("qrlibre.stable") as String?)?.toBoolean() == true
            buildConfigField("boolean", "DEV_BUILD", if (stable) "false" else "true")
            // Features outside the pilot stay off unless the build asks for
            // them, so a forgotten property hides a feature, never ships it.
            val emailEnabled = (project.findProperty("qrlibre.email") as String?)?.toBoolean() == true
            buildConfigField("boolean", "EMAIL_ENABLED", if (emailEnabled) "true" else "false")
            val speakerEnabled = (project.findProperty("qrlibre.speaker") as String?)?.toBoolean() == true
            buildConfigField("boolean", "SPEAKER_ENABLED", if (speakerEnabled) "true" else "false")
            isMinifyEnabled = true
            isShrinkResources = true
            // A release build must be signed. The upload key is read from the
            // properties file; when it is missing, the task graph fails below
            // instead of silently shipping a debug-signed or unsigned APK.
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    jvmToolchain(17)
}

// Fail fast when any final Release packaging or signing task enters the
// execution graph without an upload key, covering `build` and `package*Release`
// without blocking unit tests (`package*ReleaseResources`) or lint.
val releasePackageTaskNames = Regex("^(assemble|bundle|package|sign)\\w*Release(Apk|Bundle)?$")
gradle.taskGraph.whenReady {
    val wantsRelease =
        gradle.taskGraph.allTasks.any { task ->
            task.project == project && releasePackageTaskNames.matches(task.name)
        }
    if (wantsRelease && android.signingConfigs.findByName("release") == null) {
        throw GradleException(
            "Release build requires keystore.properties (set QR_LIBRE_KEYSTORE_PROPERTIES)",
        )
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment:1.7.1")
    implementation(project(":ext"))
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // FCM: the phone needs no extra app and Google wakes QR Libre while it is
    // closed (#65). The BOM pins the messaging version.
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")
    // Already behind messaging; declared to delete the installation on unlink.
    implementation("com.google.firebase:firebase-installations")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

// Calidad de codigo (#290): umbrales con baseline congelado.
detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("config/detekt/detekt.yml"))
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
    android.set(true)
    outputToConsole.set(true)
    baseline.set(file("config/ktlint/baseline.xml"))
    filter {
        exclude("**/generated/**")
    }
}
