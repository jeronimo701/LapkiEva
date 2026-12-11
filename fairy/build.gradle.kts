import java.util.zip.ZipFile
import java.util.zip.ZipEntry

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "ru.nanospora.fairykeyboard"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "ru.nanospora.fairykeyboard"
        minSdk = 31
        targetSdk = 35
        versionCode = 16
        versionName = "0.1.0"
        if (providers.gradleProperty("lapkiArm64").orNull == "true") { ndk { abiFilters += "arm64-v8a" } }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // TypingCompletionData mmap()s .rup assets through AssetManager.openFd.
    androidResources { noCompress += listOf("onnx", "rup") }
    buildFeatures { compose = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
val execuTorchArchive: File by rootProject.extra
dependencies {
    implementation(files("libs/sherpa-onnx.aar"))
    implementation(project(":embedded-keyboard"))
    implementation(project(":product-ui"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("com.adamglin:phosphor-icon:1.0.0")
    implementation(files(execuTorchArchive))
    implementation(platform("androidx.compose:compose-bom:${providers.gradleProperty("govorunComposeBom").get()}"))
    implementation("androidx.compose.material3:material3")
}

val keyboardApk = layout.buildDirectory.file("outputs/apk/release/fairy-release-unsigned.apk")
tasks.register("verifyKeyboardRelease") {
    group = "verification"
    description = "Checks the dictionary assets required for offline typing."
    dependsOn("assembleRelease")
    inputs.file(keyboardApk)
    doLast {
        ZipFile(keyboardApk.get().asFile).use { apk ->
            for (name in listOf("russian-suggestions.rup", "english-suggestions.rup")) {
                val entry = apk.getEntry("assets/keyboard/" + name)
                check(entry != null && entry.size > 0 && entry.method == ZipEntry.STORED) {
                    name + " must be present and uncompressed so the keyboard can map it."
                }
            }
        }
    }
}
