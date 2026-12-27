// Installs a set of made-up apps, so that screenshots and measurements show no real ones.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.monosans.grafema.demo"
    compileSdk {
        val (major, minor) = libs.versions.compile.sdk.get().split(".").map(String::toInt)
        version = release(major) { minorApiLevel = minor }
    }

    defaultConfig {
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = 1
        versionName = "1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.core.ktx)
}
