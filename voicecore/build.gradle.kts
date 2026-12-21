plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "uz.lexsim.voicecore"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = 30
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // В лёгкой сборке моделей распознавания в APK нет: их место занимает сервер.
    if (!providers.gradleProperty("offlineSpeech").get().toBoolean()) {
        sourceSets["main"].assets.setSrcDirs(emptyList<String>())
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "2g" }
        }
    }
}

dependencies {
    debugImplementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    implementation(libs.sherpa.onnx)
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation(libs.jna) { artifact { type = "aar" } }

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
