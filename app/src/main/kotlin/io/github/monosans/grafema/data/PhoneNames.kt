package io.github.monosans.grafema.data

import android.annotation.SuppressLint
import android.app.LocaleManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes

/** The languages of the phone, even if the user chose another one for this app. */
val Context.systemLocales: LocaleList
    get() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getSystemService(LocaleManager::class.java).systemLocales
        } else {
            LocaleList.getDefault()
        }

/** What instructions may point at in the settings of the phone. */
enum class SettingsItem(internal val resource: String, internal val fallback: String) {
    ABOUT_PHONE("about_settings", "About phone"),
    OS_VERSION("device_miui_version", "OS version"),
    DEVELOPER_OPTIONS("development_settings_title", "Developer options"),
    USB_DEBUGGING("enable_adb", "USB debugging"),
    USB_DEBUGGING_SECURITY("usb_adb_input", "USB debugging (Security settings)"),
    WIRELESS_DEBUGGING("enable_adb_wireless", "Wireless debugging"),
    PAIR_WITH_CODE("adb_pair_method_code_title", "Pair device with pairing code"),
    NOTIFICATION_STYLE("notification_style_title", "Notification style"),
    DOWNLOADED_APPS("user_installed_services_category_title", "Downloaded apps"),
    ALLOW_RESTRICTED("app_restricted_settings_lockscreen_title", "Allow restricted settings"),
    GESTURE_NAVIGATION("edge_to_edge_navigation_title", "Gesture navigation")
}

/**
 * Names the way the user sees them outside this app. They come from the settings of this very phone
 * and in its language, since both the wording and the language may differ from those in here.
 */
class PhoneNames(context: Context) {
    private val language = Configuration().apply { setLocales(context.systemLocales) }
    private val own = context.createConfigurationContext(language).resources
    private val settings: Resources? =
        try {
            context
                .createPackageContext(SETTINGS, 0)
                .createConfigurationContext(language)
                .resources
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    /** A text of this app that the system or another app shows in the language of the phone. */
    operator fun get(@StringRes text: Int): String = own.getString(text)

    // Another app's resources can only be found by name.
    @SuppressLint("DiscouragedApi")
    operator fun get(item: SettingsItem): String {
        val id = settings?.getIdentifier(item.resource, "string", SETTINGS) ?: 0
        return settings?.takeIf { id != 0 }?.getString(id)?.ifBlank { null } ?: item.fallback
    }
}

private const val SETTINGS = "com.android.settings"
