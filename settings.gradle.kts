pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Tesseract4Android is NOT on Maven Central or Google Maven: its official artifacts are built by JitPack
        // (https://github.com/adaptech-cz/Tesseract4Android). exclusiveContent keeps JitPack from serving anything else.
        exclusiveContent {
            forRepository { maven("https://jitpack.io") }
            filter {
                includeGroup("cz.adaptech.tesseract4android")          // documented coordinate (custom group)
                includeGroup("com.github.adaptech-cz.Tesseract4Android") // JitPack's default group, used only if the fallback coordinate is selected
            }
        }
    }
}
rootProject.name = "AuraAI"
include(":app")
