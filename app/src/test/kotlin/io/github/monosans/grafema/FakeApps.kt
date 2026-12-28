package io.github.monosans.grafema

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Parcel
import android.os.Process
import android.os.UserHandle
import androidx.core.graphics.drawable.toDrawable
import io.github.monosans.grafema.data.InstalledApp
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

fun fakeApp(label: String): InstalledApp {
    val info = launcherActivity(label)
    return InstalledApp(info.componentName.flattenToShortString(), label, info, isOnly = true)
}

fun launcherActivity(
    label: String,
    user: UserHandle = Process.myUserHandle(),
    app: String = "com.example.app${label.hashCode().toUInt()}"
): LauncherActivityInfo {
    val context: Context = RuntimeEnvironment.getApplication()
    val component = ComponentName(app, "Main")
    val activity =
        ActivityInfo().apply {
            name = component.className
            packageName = component.packageName
            nonLocalizedLabel = label
            applicationInfo =
                ApplicationInfo().apply {
                    packageName = component.packageName
                    sourceDir = "/data/app/${component.packageName}"
                }
        }
    return construct(
        LauncherActivityInfo::class.java,
        listOf(context, activity, user)
    ) as LauncherActivityInfo
}

/**
 * Only the system makes these objects, and what it makes them from differs between versions: here
 * each parameter gets one of the [parts], a zero or, for the classes in between, a new object.
 */
private fun construct(type: Class<*>, parts: List<Any>): Any {
    val constructor =
        type.declaredConstructors
            .filter { it.parameterTypes.none { parameter -> parameter == Parcel::class.java } }
            .maxBy { it.parameterCount }
    val arguments =
        constructor.parameterTypes.map { parameter ->
            when (parameter) {
                Boolean::class.java -> false
                Float::class.java -> 0f
                Int::class.java -> 0
                Long::class.java -> 0L
                else -> parts.find(parameter::isInstance) ?: construct(parameter, parts)
            }
        }
    constructor.isAccessible = true
    return constructor.newInstance(*arguments.toTypedArray())
}

/**
 * Gives every app a plain icon. Icons load in the background and may still do so when the next test
 * takes away the resources a real one is read from.
 */
@Implements(LauncherActivityInfo::class)
class ShadowLauncherActivityInfo {
    @Implementation
    fun getIcon(density: Int): Drawable = Color.GRAY.toDrawable()
}
