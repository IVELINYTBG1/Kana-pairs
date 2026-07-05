import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.2.10"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
    id("org.jetbrains.compose") version "1.9.0"
}

kotlin {
    jvmToolchain(17)

    sourceSets {
        main {
            kotlin.srcDirs(
                "src/main/kotlin",
                // Shared pure-Kotlin brain: scheduler, dates, romaji, seed data, sync engine.
                "../app/src/main/java/com/example/kana_pairs/domain",
            )
        }
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.json:json:20240303")
    implementation("org.xerial:sqlite-jdbc:3.45.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.1")
}

compose.desktop {
    application {
        mainClass = "MainKt"
        jvmArgs += listOf("--enable-native-access=ALL-UNNAMED")
        // Package with a full JDK (jlink/jpackage/AWT); the Gradle-provisioned
        // toolchain JDK has everything, unlike headless system JDKs.
        javaHome = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(17) }
            .get().metadata.installationPath.asFile.absolutePath
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "kana-pairs"
            packageVersion = "1.0.0"
            description = "Learn hiragana and katakana - syncs with your phone over Wi-Fi"
            modules("java.sql") // sqlite-jdbc needs it; not in Compose's default jlink set
        }
    }
}
