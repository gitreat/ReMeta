import java.io.File
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signingDirectory = providers.environmentVariable("REMETA_SIGNING_DIR").orNull
    ?.let { file(it) }
    ?: rootProject.file(".local-signing")
val signingPropertiesFile = signingDirectory.resolve("keystore.properties")
val signingProperties = Properties().apply {
    if (signingPropertiesFile.isFile) signingPropertiesFile.inputStream().use(::load)
}
val reMetaDistDirectory = providers.environmentVariable("REMETA_DIST_DIR").orNull
    ?.let { file(it) }
    ?: rootProject.file("dist")

android {
    namespace = "com.mobimeta.remeta"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mobimeta.remeta"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signingPropertiesFile.isFile) {
            create("release") {
                val configuredStoreFile = File(signingProperties.getProperty("storeFile"))
                storeFile = if (configuredStoreFile.isAbsolute) {
                    configuredStoreFile
                } else {
                    signingDirectory.resolve(configuredStoreFile.path)
                }
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }

    lint {
        // AGP 8.10 embeds a Kotlin 2.1 analyzer that cannot inspect Kotlin 2.3
        // metadata. Keep release packaging deterministic until AGP catches up.
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.7.8")
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.7.8")
}

tasks.register<Copy>("packageAndroidRelease") {
    group = "distribution"
    description = "Builds and copies the signed Android APK and AAB to dist."
    dependsOn("assembleRelease", "bundleRelease")
    from(layout.buildDirectory.file("outputs/apk/release/androidApp-release.apk")) {
        rename { "ReMeta-1.0.1-android.apk" }
    }
    from(layout.buildDirectory.file("outputs/bundle/release/androidApp-release.aab")) {
        rename { "ReMeta-1.0.1-android.aab" }
    }
    into(reMetaDistDirectory)
}
