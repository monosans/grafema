plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.licensee)
}

android {
    namespace = "io.github.monosans.grafema"
    compileSdk {
        val (major, minor) = libs.versions.compile.sdk.get().split(".").map(String::toInt)
        version = release(major) { minorApiLevel = minor }
    }

    defaultConfig {
        applicationId = "io.github.monosans.grafema"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = 18
        versionName = "0.9.2"
    }

    androidResources {
        generateLocaleConfig = true
        localeFilters +=
            listOf(
                "ar", "b+zh+Hans", "b+zh+Hant", "be", "bg", "de", "el", "en",
                "es", "fa", "fr", "hi", "in", "it", "iw", "ja",
                "kk", "ko", "pl", "pt", "ru", "sr", "th", "tr",
                "uk", "vi"
            )
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // Without the key, as in anyone else's build, the release APK stays unsigned.
    val keystore = providers.environmentVariable("KEYSTORE_FILE")
    if (keystore.isPresent) {
        signingConfigs.create("release") {
            storeFile = file(keystore.get())
            storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
            keyAlias = "grafema"
            keyPassword = storePassword
            // Lets the key be replaced later without a reinstall.
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
            }
        }
    }

    flavorDimensions += "store"
    productFlavors {
        create("github") { isDefault = true }
        // Without the permission in the manifest of the other one, which RuStore doesn't accept.
        create("rustore")
    }

    // The settings let the user pick a language the phone doesn't have.
    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Google Play's encrypted dependency list; F-Droid rejects APKs that carry it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        checkAllWarnings = true
        checkDependencies = true
        warningsAsErrors = true
        // Renovate watches versions.
        disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
        // Strong skipping spares a composable that gets the same object, whether it's stable or not.
        disable += listOf("ComposeUnstableCollections", "ComposeUnstableReceiver")
        // A slot is named after what goes there, such as an icon.
        disable += listOf("ComposableLambdaParameterNaming", "ComposableLambdaParameterPosition")
        // Different words can be the same in some languages.
        disable += "DuplicateStrings"
        // R8 takes these accessors out.
        disable += "SyntheticAccessor"
        // The texts use straight quotes and apostrophes.
        disable += "TypographyQuotes"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxParallelForks = 3 }
    }
}

// The same for every flavor.
baselineProfile {
    mergeIntoMain = true
}

androidComponents {
    // The build that the baseline profile is recorded on has to keep the real names, and the plugin
    // that makes it doesn't know this way of turning R8 on.
    finalizeDsl { it.buildTypes.getByName("nonMinifiedRelease").optimization.enable = false }
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
        extraWarnings = true
        progressiveMode = true
    }
}

licensee {
    allow("Apache-2.0")
    // Shizuku names its MIT license by the file in its repository.
    allowUrl("https://github.com/RikkaApps/Shizuku-API/blob/master/LICENSE")
    bundleAndroidAsset = true
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.core.ktx)
    implementation(libs.datastore)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.profileinstaller)
    implementation(libs.shizuku.aidl)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    baselineProfile(project(":baselineprofile"))

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)

    lintChecks(libs.compose.lint)
}
