// Records what the app runs at startup, so that Android compiles it ahead of time.
// To update: ./gradlew :app:generateBaselineProfile with a device on Android 13 or later.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "io.github.monosans.grafema.baselineprofile"
    compileSdk {
        val (major, minor) = libs.versions.compile.sdk.get().split(".").map(String::toInt)
        version = release(major) { minorApiLevel = minor }
    }

    defaultConfig {
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        missingDimensionStrategy("store", "github")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.benchmark.macro)
    implementation(libs.uiautomator)
}
