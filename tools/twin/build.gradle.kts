// A tiny second app for the smoke test, built from app-common's sharing package and nothing else of it: the "other app" that has
// the same settings. app-common itself has no test with two apps. Never published.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.github.stephenjoy98.twin"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.stephenjoy98.twin"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1"
    }
    sourceSets { getByName("main") { java.srcDir(rootProject.file("app-common/common/src/main/java/io/github/stephenjoy98/common/sharing")) } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies { implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2") }
