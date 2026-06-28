plugins {
    kotlin("multiplatform") version "2.3.10" apply false
    kotlin("jvm") version "2.3.10" apply false
    kotlin("android") version "2.3.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10" apply false
    id("org.jetbrains.compose") version "1.10.3" apply false
    id("com.android.application") version "8.10.1" apply false
    id("com.android.library") version "8.10.1" apply false
}

val reMetaBuildRoot = providers.environmentVariable("REMETA_BUILD_DIR").orNull
    ?.let { file(it) }
    ?: file("${System.getProperty("java.io.tmpdir")}/ReMeta-build")

allprojects {
    // Synced folders can lock Kotlin incremental cache files under the checkout.
    // Keep generated outputs outside the synced source tree.
    layout.buildDirectory.set(reMetaBuildRoot.resolve(project.name))
}

// Compose wires app-image creation to WiX on Windows. Reuse a verified local
// extraction when present, but keep the normal download path for clean builds.
tasks.matching { it.name == "downloadWix" || it.name == "unzipWix" }.configureEach {
    onlyIf { !layout.buildDirectory.dir("wix311").get().asFile.resolve("candle.exe").isFile }
}

tasks.register("packageAllPlatforms") {
    group = "distribution"
    description = "Builds Windows MSI/portable ZIP and signed Android APK/AAB."
    dependsOn(
        ":desktopApp:packageWindowsMsi",
        ":desktopApp:packagePortable",
        ":androidApp:packageAndroidRelease",
    )
}
