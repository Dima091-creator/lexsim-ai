buildscript {
    dependencies {
        // AGP 9 подключает Kotlin сам; здесь задаём версию компилятора.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
