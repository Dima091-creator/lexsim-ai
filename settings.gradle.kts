pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // sherpa-onnx для Android не публикуется в Maven Central, поэтому лежит в проекте.
        exclusiveContent {
            forRepository { maven(rootDir.resolve("voicecore/maven")) }
            filter { includeGroup("com.k2fsa") }
        }
    }
}

rootProject.name = "LexSim"
include(":app", ":voicecore")
