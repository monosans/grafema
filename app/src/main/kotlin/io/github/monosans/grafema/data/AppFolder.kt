package io.github.monosans.grafema.data

import android.os.Process
import android.os.UserHandle
import java.util.UUID
import kotlinx.serialization.Serializable

/**
 * @property key Tells it from the apps and the other folders.
 * @property apps Keys of what is in it. An app can be in several folders.
 * @property isExclusive Whether its apps are off the list as long as the folder is there. The search
 * finds them anyway.
 * @property kept Keys of the apps that are on the home screen next to the folder, because the user has
 * put them there. The others make room for it, but keep their places for when it is gone.
 */
@Serializable
data class Folder(
    val key: String,
    val name: String,
    val apps: Set<String>,
    val isExclusive: Boolean = false,
    val kept: Set<String> = emptySet()
)

fun newFolder(name: String, app: App) =
    Folder(key = "$FOLDER_KEY${UUID.randomUUID()}", name = name, apps = setOf(app.key))

/**
 * A folder among the apps: with letters, a name to search for and a place on the home screen.
 *
 * @property content By name.
 */
class AppFolder(val folder: Folder, val content: List<App>) : Installed {
    override val key get() = folder.key
    override val label get() = folder.name
    override val user: UserHandle get() = Process.myUserHandle()
    override val iconKey = key + content.take(ICONS).joinToString("") { it.installed.iconKey }

    companion object {
        /** How many of its apps the icon shows. */
        const val ICONS = 4
    }
}

/** What the keys of folders begin with, and those of apps never do. */
const val FOLDER_KEY = "folder:"
