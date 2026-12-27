plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
}

val localAppData = System.getenv("LOCALAPPDATA")
if (!localAppData.isNullOrBlank()) {
    val externalBuildRoot = file("$localAppData/ConcertWhizBuild")
    layout.buildDirectory.set(file("$externalBuildRoot/root"))
    subprojects {
        layout.buildDirectory.set(file("$externalBuildRoot/${project.name}"))
    }
}
