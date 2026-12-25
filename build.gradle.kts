buildscript {
    dependencies {
        // AGP 9 ma wbudowaną obsługę Kotlina; tu ustalamy jej wersję na zgodną z wtyczką Compose.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
