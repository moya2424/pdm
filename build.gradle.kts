// Plugin and library versions live in gradle/libs.versions.toml (version catalog).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
}

// Keep build outputs outside the project folder. On a Desktop/Documents folder
// managed by iCloud Drive, the sync daemon creates "file 2.ext" conflict copies
// of generated resources and classes while Gradle is running; AGP then rejects
// those resources or the dexer finds duplicate classes. A local cache folder is
// not synchronised, so builds are reproducible. Override with -Ptraillink.buildDir=...
val buildRoot = providers.gradleProperty("traillink.buildDir").orNull ?: run {
    val home = System.getProperty("user.home")
    val suffix = if (System.getProperty("os.name").startsWith("Mac")) {
        "Library/Caches/TrailLinkBuild"
    } else {
        ".cache/traillink-build"
    }
    java.io.File(home, suffix).absolutePath
}
val projectHash = Integer.toHexString(rootDir.absolutePath.hashCode())

allprojects {
    layout.buildDirectory.set(file("$buildRoot/$projectHash/${project.name}"))
}
