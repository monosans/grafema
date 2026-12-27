package io.github.monosans.grafema.data

import android.content.res.AssetManager
import io.github.monosans.grafema.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The libraries in the APK, from the list the Licensee plugin bundles. */
fun AssetManager.libraries(): List<Library> {
    val json = Json { ignoreUnknownKeys = true }
    val text = open("app/cash/licensee/artifacts.json").bufferedReader().use { it.readText() }
    return json.decodeFromString(text)
}

@Serializable
class Library(
    private val groupId: String,
    private val artifactId: String,
    private val version: String,
    private val spdxLicenses: List<License> = emptyList()
) {
    /** The text of its license. The build lets in no others than these two. */
    val license: Int
        get() = if (spdxLicenses.any { it.identifier == "Apache-2.0" }) {
            R.raw.apache_2_0
        } else {
            R.raw.mit_shizuku
        }

    override fun toString() = "$groupId:$artifactId $version"

    @Serializable
    class License(val identifier: String)
}
