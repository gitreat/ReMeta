plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("net.java.dev.jna:jna-platform:5.17.0")
    testImplementation(kotlin("test"))
    testImplementation(kotlin("test-junit5"))
}

val reMetaVersion = "1.0.1"

val reMetaDistDirectory = providers.environmentVariable("REMETA_DIST_DIR").orNull
    ?.let { file(it) }
    ?: rootProject.file("dist")

compose.desktop {
    application {
        mainClass = "com.mobimeta.desktop.MainKt"

        nativeDistributions {
            packageName = "ReMeta"
            packageVersion = reMetaVersion
            description = "MOBI, AZW and AZW3 metadata viewer and editor"
            vendor = "ReMeta"

            windows {
                iconFile.set(project.file("packaging/logo.ico"))
                menuGroup = "ReMeta"
                upgradeUuid = "7694a52b-561d-4f57-9750-f818165df034"
                shortcut = true
                perUserInstall = true
                dirChooser = true
            }

            modules("java.desktop", "java.logging", "java.prefs")
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

val addWhisperPrepLauncher = tasks.register<Exec>("addWhisperPrepLauncher") {
    group = "distribution"
    description = "Adds the ReMetaWhisperPrep console launcher to the ReMeta app image."
    dependsOn("createDistributable")

    doFirst {
        val jpackage = javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(21))
        }.get().metadata.installationPath.file("bin/jpackage.exe").asFile
        val appImage = layout.buildDirectory.dir("compose/binaries/main/app/ReMeta").get().asFile
        val launcherDestination = layout.buildDirectory.dir("whisper-launcher").get().asFile
        launcherDestination.mkdirs()
        appImage.resolve("ReMetaWhisperPrep.exe").delete()
        appImage.resolve("app/ReMetaWhisperPrep.cfg").delete()
        val previousLauncher = launcherDestination.resolve("ReMetaWhisperPrep")
        if (previousLauncher.exists() && !previousLauncher.deleteRecursively()) {
            error("Could not remove the previous ReMetaWhisperPrep launcher image.")
        }
        val mainJar = appImage.resolve("app").listFiles()
            ?.firstOrNull { it.name.startsWith("desktopApp-") && it.extension == "jar" }
            ?: error("desktopApp main jar was not found")
        commandLine(
            jpackage.absolutePath,
            "--type", "app-image",
            "--dest", launcherDestination.absolutePath,
            "--name", "ReMetaWhisperPrep",
            "--input", appImage.resolve("app").absolutePath,
            "--main-jar", mainJar.name,
            "--main-class", "com.mobimeta.desktop.WhisperPrepMain",
            "--runtime-image", appImage.resolve("runtime").absolutePath,
            "--icon", file("packaging/logo.ico").absolutePath,
            "--win-console",
        )
    }

    doLast {
        val appImage = layout.buildDirectory.dir("compose/binaries/main/app/ReMeta").get().asFile
        val launcherImage = layout.buildDirectory.dir("whisper-launcher/ReMetaWhisperPrep").get().asFile
        copy {
            from(launcherImage.resolve("ReMetaWhisperPrep.exe"))
            into(appImage)
        }
        copy {
            from(launcherImage.resolve("app/ReMetaWhisperPrep.cfg"))
            into(appImage.resolve("app"))
        }
    }
}

tasks.register<Zip>("packagePortable") {
    group = "distribution"
    description = "Builds a portable Windows ZIP containing the bundled runtime."
    dependsOn(addWhisperPrepLauncher)
    from(layout.buildDirectory.dir("compose/binaries/main/app/ReMeta"))
    from("packaging/register-file-associations.ps1")
    archiveFileName.set("ReMeta-$reMetaVersion-windows-portable.zip")
    destinationDirectory.set(layout.dir(providers.provider { reMetaDistDirectory }))
}

tasks.register<Exec>("packageWindowsMsi") {
    group = "distribution"
    description = "Builds an MSI with MOBI/AZW/AZW3 file associations."
    dependsOn(addWhisperPrepLauncher)

    doFirst {
        val jpackage = javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(21))
        }.get().metadata.installationPath.file("bin/jpackage.exe").asFile
        val appImage = layout.buildDirectory.dir("compose/binaries/main/app/ReMeta").get().asFile
        val destination = reMetaDistDirectory.apply { mkdirs() }
        val configuredWix = providers.environmentVariable("REMETA_WIX_DIR").orNull?.let(::file)
        val cachedWix = rootProject.layout.buildDirectory.dir("wix311").get().asFile
        val pathWix = System.getenv("PATH").orEmpty()
            .split(File.pathSeparator)
            .map(::file)
            .firstOrNull { it.resolve("candle.exe").isFile }
        val wixDirectory = listOfNotNull(configuredWix, cachedWix, pathWix)
            .firstOrNull { it.resolve("candle.exe").isFile }
            ?: error("WiX 3.11 was not found. Set REMETA_WIX_DIR, add WiX 3.11 to PATH, or run a Compose MSI task once to download it.")
        environment("PATH", "${wixDirectory.absolutePath};${System.getenv("PATH")}")
        commandLine(
            jpackage.absolutePath,
            "--type", "msi",
            "--app-image", appImage.absolutePath,
            "--dest", destination.absolutePath,
            "--name", "ReMeta",
            "--app-version", reMetaVersion,
            "--vendor", "ReMeta",
            "--description", "MOBI, AZW and AZW3 metadata viewer and editor",
            "--icon", file("packaging/logo.ico").absolutePath,
            "--win-menu",
            "--win-menu-group", "ReMeta",
            "--win-shortcut",
            "--win-per-user-install",
            "--win-dir-chooser",
            // Must match compose.desktop nativeDistributions.windows.upgradeUuid
            // so future MSI releases upgrade this installation in place.
            "--win-upgrade-uuid", "7694a52b-561d-4f57-9750-f818165df034",
            "--file-associations", file("packaging/mobi.properties").absolutePath,
            "--file-associations", file("packaging/azw.properties").absolutePath,
            "--file-associations", file("packaging/azw3.properties").absolutePath,
        )
    }
}
