import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Временный ключ для показа. Файл local.properties не попадает в git; после сдачи ключ уедет на сервер.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

// Модели распознавания весят около 250 МБ. Полная сборка: -PofflineSpeech=true.
val offlineSpeech = providers.gradleProperty("offlineSpeech").get().toBoolean()

android {
    namespace = "uz.lexsim.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "uz.lexsim.app"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        val groqKey = localProperties.getProperty("GROQ_API_KEY").orEmpty().trim()
        val backupKey = localProperties.getProperty("GROQ_CHAT_BACKUP_KEY").orEmpty().trim()
        val demoKey = localProperties.getProperty("GROQ_DEMO_CHAT_KEY").orEmpty().trim()
        buildConfigField("String", "GROQ_DEMO_CHAT_KEY", "\"$demoKey\"")
        buildConfigField("String", "GROQ_CHAT_BACKUP_KEY", "\"$backupKey\"")
        val speechKey = localProperties.getProperty("GROQ_SPEECH_API_KEY").orEmpty().trim().ifBlank { groqKey }
        buildConfigField("String", "GROQ_SPEECH_API_KEY", "\"$speechKey\"")
        buildConfigField("String", "GROQ_API_KEY", "\"$groqKey\"")
        buildConfigField("boolean", "OFFLINE_SPEECH", "$offlineSpeech")
        ndk {
            // Остальные наборы команд нужны только эмуляторам и удвоили бы размер APK.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    androidResources {
        noCompress += "onnx"
        localeFilters += listOf("ru", "uz")
    }

    packaging {
        jniLibs.excludes += "**/x86/libonnxruntime.so" // Only ARM ABIs are shipped.
        if (!offlineSpeech) {
            jniLibs.excludes += listOf("sherpa", "vosk", "jnidispatch").map { "**/lib$it*.so" }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    bundle {
        language {
            // Язык меняется внутри приложения, поэтому на телефоне нужны оба сразу.
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.systemProperty("eval", project.hasProperty("eval").toString())
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

dependencies {
    implementation(project(":voicecore"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.core.ktx)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
