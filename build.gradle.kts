plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.licensee) apply false
    `jvm-ecosystem`
}

val ktlint: Configuration by configurations.creating {
    attributes {
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
    }
}

dependencies {
    ktlint(libs.ktlint)
    ktlint(libs.compose.rules)
}

mapOf(
    "ktlintCheck" to emptyList(),
    "ktlintFormat" to listOf("--format")
).forEach { (name, options) ->
    tasks.register<JavaExec>(name) {
        group = "verification"
        description =
            "Runs ktlint on all Kotlin files" + if (options.isEmpty()) "." else " and fixes them."
        classpath = ktlint
        mainClass = "com.pinterest.ktlint.Main"
        args(options + listOf("*/src/**/*.kt", "*/*.kts", "*.kts"))
        jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
    }
}
