import java.security.MessageDigest
import java.util.zip.ZipFile
import java.util.zip.ZipEntry

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Opt-in until signed Android Qwen 2B quality and cancellation pass. No automatic fetch.
val lapkiLlamaSrc = providers.gradleProperty("lapkiLlamaSrc").orNull
val rnntRuntime = file("libs/onnxruntime-android.aar")
check(rnntRuntime.isFile && MessageDigest.getInstance("SHA-256").digest(rnntRuntime.readBytes())
    .joinToString("") { "%02x".format(it.toInt() and 255) } ==
    "01518867f78241138b6aa25925802e843a4fa9085af8d303d49e35bbb52aff4d") {
    "Unexpected ONNX runtime; use pinned 1.28.2 archive"
}
android {
    ndkVersion = "28.2.13676358"
    if (lapkiLlamaSrc != null) {
        val pinned = file(lapkiLlamaSrc)
        val header = pinned.resolve("include/llama.h")
        check(header.isFile) { "Missing reviewed llama.cpp b13032 sources" }
        val hash = MessageDigest.getInstance("SHA-256").digest(header.readBytes())
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        check(hash == "c959c06ffe64453f92101420bcd152dae5874a7751232b84679bb637322580a0") {
            "Unexpected llama.cpp header: use reviewed b13032 / 845648f8a0a74c018feeb2209df046b16cb7522a"
        }
        externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
    }
    namespace = "ru.nanospora.fairykeyboard"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "ru.nanospora.fairykeyboard"
        resValue("string", "fairy_name", "Лапки Евы")
        resValue("string", "embedded_keyboard_label", "Лапки Евы")
        resValue("string", "keyboard_spell_checker_name", "Лапки Евы")
        minSdk = 31
        targetSdk = 35
        if (lapkiLlamaSrc != null) {
            externalNativeBuild { cmake {
                arguments += "-DEVA_LLAMA_SRC="+file(lapkiLlamaSrc).absolutePath.replace('\\','/')
                arguments += "-DANDROID_STL=c++_static"
            } }
            // The product APK is ARM64; allow the existing x86_64 QA AVD only when not ARM-only.
            ndk { abiFilters += if (providers.gradleProperty("lapkiArm64").orNull == "true")
                listOf("arm64-v8a") else listOf("arm64-v8a","x86_64") }
        }
        versionCode = 62
        versionName = "1.1.23"
        if (providers.gradleProperty("lapkiArm64").orNull == "true") { ndk { abiFilters += "arm64-v8a" } }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // TypingCompletionData mmap()s .rup assets through AssetManager.openFd.
    androidResources { noCompress += listOf("onnx", "rup") }
    // The S2 CPU backend loader requires nativeLibraryDir entries, also used by upstream.
    packaging.jniLibs.useLegacyPackaging = true
    packaging.jniLibs.pickFirsts += "lib/x86/libonnxruntime.so"
    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-release.pro")
        }
    }
    buildFeatures { compose = true; resValues = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
val execuTorchArchive: File by rootProject.extra
dependencies {
    // FBJNI class metadata references javax.annotation.Nullable; build-time annotations only.
    compileOnly("com.google.code.findbugs:jsr305:3.0.2")
    implementation(files("libs/sherpa-onnx.aar"))
    implementation(files("libs/onnxruntime-android.aar"))
    implementation("org.apache.commons:commons-compress:1.27.1")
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
