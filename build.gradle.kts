// The plugins bring older libraries along; these versions replace them.
buildscript {
    dependencies {
        constraints {
            libs.bundles.patched.get().forEach { classpath(it) }
        }
    }
}

// Plugins are declared here once, unapplied, so every module resolves them from the same classloader.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.room) apply false
}
