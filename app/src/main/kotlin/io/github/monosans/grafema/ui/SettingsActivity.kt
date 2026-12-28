package io.github.monosans.grafema.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.GrafemaApplication

enum class SettingsPage {
    MAIN,
    GESTURES,
    SHIZUKU,
    HOME,
    CLOCK,
    HOME_APPS,
    FAVORITES,
    LIST,
    LETTERS,
    CHANGED_APPS,
    HIDDEN_APPS,
    LOOK,
    ICONS,
    BACKUP,
    ABOUT,
    NEWS,
    LICENSES
}

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && isOpenedToTry()) {
            openHome()
            finish()
            return
        }
        enableEdgeToEdge()
        val launcher = (application as GrafemaApplication).launcher
        val start = SettingsPage.entries.find { it.name == intent.getStringExtra(PAGE) }
        setContent {
            val catalog = launcher.catalog.collectAsStateWithLifecycle().value ?: return@setContent
            var pages by rememberSaveable {
                mutableStateOf(listOf(start ?: SettingsPage.MAIN))
            }
            val open = { page: SettingsPage -> pages = pages + page }
            // Pages below the open one keep how far they are scrolled.
            val states = rememberSaveableStateHolder()
            val back = {
                if (pages.size > 1) {
                    states.removeState(pages.last())
                    pages = pages.dropLast(1)
                } else {
                    finish()
                }
            }
            if (!catalog.preferences.introduced) {
                // The home screen has the introduction.
                LaunchedEffect(Unit) {
                    openHome()
                    finish()
                }
                return@setContent
            }
            // The news stay until the user closes them or leaves the settings.
            var seen by rememberSaveable { mutableStateOf(catalog.preferences.seenVersion) }
            val news = remember(seen) { newsSince(seen) }
            GrafemaTheme(catalog.preferences) {
                BackHandler(pages.size > 1, back)
                states.SaveableStateProvider(pages.last()) {
                    when (pages.last()) {
                        SettingsPage.MAIN -> {
                            LaunchedEffect(Unit) { launcher.setNewsSeen() }
                            SettingsScreen(
                                news = news,
                                onNewsClose = { seen = BuildConfig.VERSION_CODE },
                                onOpen = open,
                                onBack = back
                            )
                        }

                        SettingsPage.GESTURES ->
                            GesturesScreen(
                                preferences = catalog.preferences,
                                launcher = launcher,
                                onOpenShizuku = { open(SettingsPage.SHIZUKU) },
                                onBack = back
                            )

                        SettingsPage.SHIZUKU ->
                            ShizukuScreen(
                                hidesButtons = catalog.preferences.hidesButtons,
                                onHidesButtonsChange = launcher::setHidesButtons,
                                onBack = back
                            )

                        SettingsPage.HOME ->
                            HomeSettings(
                                catalog = catalog,
                                launcher = launcher,
                                onOpenClock = { open(SettingsPage.CLOCK) },
                                onOpenApps = { open(SettingsPage.HOME_APPS) },
                                onBack = back
                            )

                        SettingsPage.HOME_APPS ->
                            HomeAppsSettings(
                                catalog = catalog,
                                launcher = launcher,
                                onAddApps = { open(SettingsPage.FAVORITES) },
                                onBack = back
                            )

                        SettingsPage.CLOCK ->
                            ClockSettings(catalog, launcher, back)

                        SettingsPage.FAVORITES -> FavoritesSettings(catalog, launcher, back)

                        SettingsPage.LIST -> ListSettings(catalog, launcher, open, back)

                        SettingsPage.LETTERS -> LettersSettings(catalog, launcher, back)

                        SettingsPage.CHANGED_APPS ->
                            ChangedAppsScreen(catalog, launcher, back)

                        SettingsPage.HIDDEN_APPS -> HiddenAppsScreen(catalog, launcher, back)

                        SettingsPage.LOOK ->
                            LookSettings(catalog, launcher, back)

                        SettingsPage.ICONS ->
                            IconSettings(
                                catalog = catalog,
                                launcher = launcher,
                                onOpenChanged = { open(SettingsPage.CHANGED_APPS) },
                                onBack = back
                            )

                        SettingsPage.BACKUP -> BackupSettings(launcher, back)

                        SettingsPage.ABOUT ->
                            AboutScreen(
                                onNews = { open(SettingsPage.NEWS) },
                                onIntroduction = { launcher.setIntroduced(false) },
                                onLicenses = { open(SettingsPage.LICENSES) },
                                onBack = back
                            )

                        SettingsPage.NEWS -> NewsScreen(back)

                        SettingsPage.LICENSES -> LicensesScreen(back)
                    }
                }
            }
        }
    }

    /** Whether this is the icon in another launcher, the only way to see this one so far. */
    private fun isOpenedToTry(): Boolean =
        intent.hasCategory(Intent.CATEGORY_LAUNCHER) && !isDefaultHome

    companion object {
        private const val PAGE = "page"

        fun intent(context: Context, page: SettingsPage): Intent =
            Intent(context, SettingsActivity::class.java)
                .putExtra(PAGE, page.name)
                // The settings may already be open on another page.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}
