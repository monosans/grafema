package io.github.monosans.grafema.ui

import android.app.Activity
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.net.MailTo
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.view.ViewGroup
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.compose.ui.test.waitUntilNodeCount
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.core.view.WindowCompat
import androidx.core.view.descendants
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Customization
import io.github.monosans.grafema.data.ICON_SIZES
import io.github.monosans.grafema.data.IconChoice
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.LAST_WITHOUT_NEWS
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.PREVIEW_SIZES
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Placement
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetView
import io.github.monosans.grafema.data.backupOf
import io.github.monosans.grafema.data.preferences
import io.github.monosans.grafema.gestures.CAN_OWN_SETTINGS
import io.github.monosans.grafema.gestures.GestureService
import io.github.monosans.grafema.gestures.areGesturesOffered
import io.github.monosans.grafema.launcherActivity
import java.time.Duration
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild
import org.robolectric.shadows.ShadowRoleManager
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers

/** Goes through the screens on the oldest and a recent Android. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK, Config.NEWEST_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    /** Robolectric doesn't know by itself where the app under test came from. */
    @Before
    fun setInstallSource() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val context = RuntimeEnvironment.getApplication()
        shadowOf(context.packageManager).setInstallSourceInfo(context.packageName, null, null)
    }

    /** The file with the preferences stays open from one test to the next. */
    @Before
    fun resetPreferences() {
        runBlocking { RuntimeEnvironment.getApplication().preferences.updateData { Preferences() } }
    }

    @Test
    fun `the introduction goes on by itself and shows once`() {
        install("Atlas", "Луковый рыцарь")
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasText("Slide along the letters"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Choose an alphabet"), TIMEOUT)
            compose.onNodeWithText("Atlas").assertIsDisplayed()
            compose.onNodeWithText("Next").performClick()

            compose.waitUntilAtLeastOneExists(hasText("Hold an app"), TIMEOUT)
            launcher.setFavorite(launcher.catalog.value!!.apps.first().key, true)
            compose.waitUntilAtLeastOneExists(hasText("Hold an empty spot"), TIMEOUT)
            // Next to the clock.
            compose.onRoot().performTouchInput { longClick(Offset(width * 0.75f, height * 0.15f)) }
            compose.waitUntilAtLeastOneExists(hasText("Edit this screen"), TIMEOUT)
            compose.onNodeWithText("Edit this screen").performClick()

            compose.waitUntilAtLeastOneExists(hasText("Later"), TIMEOUT)
            compose.onNodeWithText("Later").performClick()
            compose.waitUntilDoesNotExist(hasText("Later"), TIMEOUT)
            // Another language of the phone changes no letters from now on.
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.language == "en" }
        }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.MAIN)).use {
            compose.waitUntilAtLeastOneExists(hasText("App list"), TIMEOUT)
        }
    }

    @Test
    fun `the introduction leaves the list together with the user`() {
        install("Atlas")
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            compose.waitUntilAtLeastOneExists(hasText("Slide along the letters"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Hold an app"), TIMEOUT)
            home.onActivity {
                InstrumentationRegistry
                    .getInstrumentation()
                    .callActivityOnNewIntent(it, Intent(Intent.ACTION_MAIN))
            }
            compose.waitUntilAtLeastOneExists(hasText("Hold an empty spot"), TIMEOUT)
        }
    }

    @Test
    fun `the phone wakes up with the home screen and not with the list`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)
            home.onActivity { it.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF)) }
            compose.waitUntilDoesNotExist(hasText("Atlas"), TIMEOUT)
        }
    }

    @Test
    fun `a finger from the bottom edge opens the list over the home screen alone`() {
        install("Atlas")
        skipIntroduction()
        val gestures = launcher.gestures
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.waitUntil(TIMEOUT) { gestures.bottomPull?.isReady == true }
            home.onActivity {
                assertTrue(gestures.bottomPull!!.follow(100f))
                gestures.bottomPull!!.release(-1000f)
            }
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)
            assertFalse(gestures.bottomPull!!.isReady)
            assertNotNull(gestures.leaveHome)
            // Another app comes to the front.
            home.moveToState(Lifecycle.State.STARTED)
            compose.waitUntil(TIMEOUT) { gestures.bottomPull == null }
            assertNull(gestures.leaveHome)
        }
    }

    @Test
    fun `the letters can be stepped through`() {
        install("Atlas", "Maps")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performSemanticsAction(
                SemanticsActions.SetProgress
            ) { assertTrue(it(1f)) }
            compose.waitUntilAtLeastOneExists(hasStateDescription("M"), TIMEOUT)
        }
    }

    @Test
    fun `settings from a file replace the current ones only once confirmed`() {
        skipIntroduction()
        val file = Uri.parse("content://files/grafema.json")
        shadowOf(RuntimeEnvironment.getApplication().contentResolver).registerInputStreamSupplier(
            file
        ) { backupOf(Preferences(language = "ru")).byteInputStream() }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.BACKUP)).use { settings ->
            compose.waitUntilAtLeastOneExists(hasText("Load settings from a file"), TIMEOUT)
            compose.onNodeWithText("Load settings from a file").performClick()
            settings.onActivity {
                val request = shadowOf(it).nextStartedActivityForResult
                shadowOf(it).receiveResult(
                    request.intent,
                    Activity.RESULT_OK,
                    Intent().setData(file)
                )
            }
            compose.waitUntilAtLeastOneExists(hasText("Load"), TIMEOUT)
            assertNull(launcher.catalog.value?.preferences?.language)
            compose.onNodeWithText("Load").performClick()
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.language == "ru" }
        }
    }

    @Test
    fun `a new home screen starts with the phone and stays empty once cleared`() {
        install("Atlas", "Phone")
        val component = launcherActivity("Phone").componentName
        shadowOf(RuntimeEnvironment.getApplication().packageManager).run {
            addActivityIfNotPresent(component)
            addIntentFilterForActivity(
                component,
                IntentFilter(Intent.ACTION_DIAL).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            )
        }
        compose.waitUntil(TIMEOUT) { favorites() == listOf("Phone") }

        launcher.setFavorite(launcher.catalog.value!!.favorites.single().key, false)
        compose.waitUntil(TIMEOUT) { favorites() == emptyList<String>() }
        val again = Launcher(RuntimeEnvironment.getApplication())
        compose.waitUntil(TIMEOUT) { again.catalog.value != null }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), again.catalog.value?.favorites?.map(App::name))
    }

    @Test
    fun `the introduction can be skipped and gone back through`() {
        install("Atlas")
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            compose.waitUntilAtLeastOneExists(hasText("Slide along the letters"), TIMEOUT)
            compose.onNodeWithText("Next").performClick()
            // One language leaves no alphabet to choose.
            compose.waitUntilAtLeastOneExists(hasText("Hold an app"), TIMEOUT)
            home.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitUntilAtLeastOneExists(hasText("Slide along the letters"), TIMEOUT)
            compose.waitUntilDoesNotExist(hasText("Back"), TIMEOUT)
            compose.onNodeWithText("Next").performClick()
            compose.waitUntilExactlyOneExists(hasText("Back"), TIMEOUT)
            // The second tap finds the card on its way out.
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("Back").performClick()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithText("Back").performClick()
            compose.mainClock.autoAdvance = true
            compose.waitUntilDoesNotExist(hasText("Back"), TIMEOUT)
            compose.onNodeWithText("Slide along the letters").assertIsDisplayed()
            compose.onNodeWithText("Left").performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.sides == listOf(RailSide.START)
            }
            // The letters on the right have left.
            compose.waitUntilExactlyOneExists(hasContentDescription("All apps"), TIMEOUT)
            for (title in listOf("Hold an app", "Hold an empty spot", "That's all")) {
                compose.onNodeWithText("Next").performClick()
                compose.waitUntilAtLeastOneExists(hasText(title, substring = true), TIMEOUT)
                compose.waitUntil(TIMEOUT) {
                    compose.onAllNodesWithText("Next").fetchSemanticsNodes().size < 2
                }
            }
            compose.onNodeWithText("Set as home screen").assertIsDisplayed()
            compose.onNodeWithText("Settings").performScrollTo().performClick()
            assertOpened<SettingsActivity>()
        }
    }

    @Test
    fun `holding the clock opens the menu with the settings`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            // The time and the date, in this order.
            val clock =
                hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
            compose.onAllNodes(clock).onFirst().performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Settings"), TIMEOUT)
            compose.onNodeWithText("Settings").performClick()
            assertOpened<SettingsActivity>()
        }
    }

    @Test
    fun `its own icon is named after the settings`() {
        val context = RuntimeEnvironment.getApplication()
        val own = launcherActivity("Grafema", app = context.packageName)
        shadowOf(context.getSystemService(LauncherApps::class.java))
            .addActivity(Process.myUserHandle(), own)
        install("Atlas")
        compose.waitUntil(TIMEOUT) {
            launcher.catalog.value?.apps?.map(App::name) == listOf("Atlas", "Grafema settings")
        }
    }

    @Test
    fun `the icon opens the home screen to try and the settings of the default one`() {
        skipIntroduction()
        val context = RuntimeEnvironment.getApplication()
        val icon = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        ActivityScenario.launch<SettingsActivity>(icon).use {
            assertEquals(Lifecycle.State.DESTROYED, it.state)
            val next = shadowOf(context).nextStartedActivity
            assertEquals(HomeActivity::class.java.name, next.component?.className)
        }

        ShadowRoleManager.addRoleHolder(
            RoleManager.ROLE_HOME,
            context.packageName,
            Process.myUserHandle()
        )
        ActivityScenario.launch<SettingsActivity>(icon).use {
            assertEquals(Lifecycle.State.RESUMED, it.state)
            compose.waitUntilAtLeastOneExists(hasText("Go back to another home screen"), TIMEOUT)
            compose.onNodeWithText(
                "Go back to another home screen"
            ).performScrollTo().performClick()
            assertEquals(
                Settings.ACTION_HOME_SETTINGS,
                shadowOf(context).nextStartedActivity.action
            )
        }
    }

    @Test
    fun `the settings tell once what is new after an update`() {
        install("Atlas")
        val (latest, previous) = newsSince(seen = 0)
        runBlocking {
            RuntimeEnvironment.getApplication().preferences.updateData {
                it.copy(introduced = true, seenVersion = previous.code)
            }
        }
        val old = hasText("Version ${previous.version}")
        val news = hasText("Version ${latest.version}")
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.MAIN)).use {
            compose.waitUntilAtLeastOneExists(news, TIMEOUT)
            compose.onNode(old).assertDoesNotExist()
            // It is written down, but the news stay in sight.
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.seenVersion == BuildConfig.VERSION_CODE
            }
            compose.onNode(news).assertExists()
            compose.onNodeWithContentDescription("Close").performClick()
            compose.waitUntilDoesNotExist(news, TIMEOUT)
        }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.MAIN)).use {
            compose.waitUntilAtLeastOneExists(hasText("App list"), TIMEOUT)
            compose.onNode(news).assertDoesNotExist()
        }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.NEWS)).use {
            compose.waitUntilAtLeastOneExists(news, TIMEOUT)
            compose.onNode(old).assertExists()
        }
    }

    @Test
    fun `the introduction leaves the news to one who has been here before`() {
        install("Atlas")
        // Windows can't replace the file while it is being read.
        compose.waitUntil(TIMEOUT) { launcher.catalog.value != null }
        launcher.setIntroduced(true)
        compose.waitUntil(TIMEOUT) { stored().seenVersion == BuildConfig.VERSION_CODE }
        runBlocking {
            RuntimeEnvironment.getApplication().preferences.updateData {
                it.copy(introduced = true, seenVersion = null)
            }
        }
        launcher.setIntroduced(false)
        compose.waitUntil(TIMEOUT) { !stored().introduced }
        launcher.setIntroduced(true)
        compose.waitUntil(TIMEOUT) { stored().introduced }
        assertEquals(LAST_WITHOUT_NEWS, stored().seenVersion)
    }

    private fun stored() = runBlocking {
        RuntimeEnvironment.getApplication().preferences.data.first()
    }

    @Test
    fun `the settings lead to the introduction`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.ABOUT)).use {
            compose.waitUntilAtLeastOneExists(hasText("How to use it"), TIMEOUT)
            compose.onNodeWithText("How to use it").performClick()
            val application = shadowOf(RuntimeEnvironment.getApplication())
            compose.waitUntil(TIMEOUT) { application.peekNextStartedActivity() != null }
            val next = application.nextStartedActivity
            assertEquals(HomeActivity::class.java.name, next.component?.className)
        }
    }

    @Test
    fun `the introduction ends once this is the home screen`() {
        install("Atlas")
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            for (title in listOf("Slide along", "Hold an app", "Hold an empty spot")) {
                compose.waitUntilAtLeastOneExists(hasText(title, substring = true), TIMEOUT)
                compose.waitUntilExactlyOneExists(hasText("Next"), TIMEOUT)
                compose.onNodeWithText("Next").performClick()
            }
            compose.waitUntilAtLeastOneExists(hasText("Set as home screen"), TIMEOUT)
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.introduced == true }

            ShadowRoleManager.addRoleHolder(
                RoleManager.ROLE_HOME,
                RuntimeEnvironment.getApplication().packageName,
                Process.myUserHandle()
            )
            home.moveToState(Lifecycle.State.STARTED)
            home.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntilDoesNotExist(hasText("Set as home screen"), TIMEOUT)
        }
    }

    @Test
    fun `an app stays on the home screen when something else opens it`() {
        install("Atlas", "Maps")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 2 }
            val (atlas, maps) = launcher.catalog.value!!.apps.map(App::key)
            launcher.setPlacement(atlas.replace("/Main", "/NewYear"), Placement.BOTH)
            launcher.setPlacement(maps, Placement.BOTH)
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Atlas", "Maps") }
            val context = RuntimeEnvironment.getApplication()
            compose.waitUntil(TIMEOUT) {
                runBlocking { context.preferences.data.first() }.favorites == listOf(atlas, maps)
            }
            // A reset right after the change goes for what has been chosen before it.
            launcher.customize(atlas.replace("/Main", "/NewYear"), Customization(name = "Old"))
            launcher.resetApp(atlas)
            launcher.setFavorite(maps, false)
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Atlas") }
            val saved = runBlocking { context.preferences.data.first() }
            assertEquals(emptyMap<String, Customization>(), saved.customizations)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the letters show their new height before it is chosen`() {
        install("Atlas", "Lucky App")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LETTERS)).use {
            compose.waitUntilAtLeastOneExists(hasText("Letters at the edge"), TIMEOUT)
            val letters = hasContentDescription("All apps")
            compose.onNode(letters).assertDoesNotExist()
            val slider = compose.onAllNodes(isSliderFor("Height")).onFirst().performScrollTo()
            slider.performTouchInput {
                down(center)
                moveBy(Offset(-width / 4f, 0f))
                moveBy(Offset(-width.toFloat(), 0f))
            }
            compose.waitUntilAtLeastOneExists(letters, TIMEOUT)
            assertNull(launcher.catalog.value?.preferences?.railHeight)
            slider.performTouchInput { up() }
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.railHeight == 40 }
            compose.waitUntilDoesNotExist(letters, TIMEOUT)

            compose.onAllNodes(hasContentDescription("Recommended", substring = true))
                .onFirst()
                .performScrollTo()
                .performClick()
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.railHeight == null }

            compose.onNodeWithText("From the bottom of the screen to the top.").assertExists()
            launcher.setFit(isSideways = false) { copy(railHeight = 100) }
            val stuck = "At full height the letters have nowhere to move. Make them shorter first."
            // So it is from the start for a phone held sideways.
            compose.waitUntilNodeCount(hasText(stuck), 2, TIMEOUT)
            compose.onAllNodesWithContentDescription("Position").assertAll(isNotEnabled())
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the settings tell when letters turn into dots`() {
        install(*('A'..'Z').map { "$it" }.toTypedArray())
        skipIntroduction()
        launcher.setFit(isSideways = false) { copy(railHeight = 40) }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LETTERS)).use {
            val dots = hasText("Some letters are only dots now", substring = true)
            compose.waitUntilAtLeastOneExists(dots, TIMEOUT)
            launcher.setFit(isSideways = false) { copy(railHeight = 60) }
            compose.waitUntilDoesNotExist(dots, TIMEOUT)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the choice for a phone held sideways waits until the home screen turns`() {
        install("Atlas")
        skipIntroduction()
        launcher.setGrid(true)
        launcher.setFit(isSideways = false) { copy(columns = 6) }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.HOME)).use {
            compose.waitUntilAtLeastOneExists(hasText("6") and isSelected(), TIMEOUT)
            compose.onNodeWithText("Sideways").assertExists()
            // It has its own number until one is chosen.
            compose.onNode(hasText("5") and isSelected()).assertIsNotEnabled()
            compose.onNodeWithText("Turn on").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(
                hasText("5") and isSelected() and isEnabled(),
                TIMEOUT
            )
            assertEquals(true, launcher.catalog.value?.preferences?.rotate)
            compose.onNode(hasText("6") and isSelected()).assertExists()
            compose.onAllNodesWithText("3").onLast().performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.sideways?.columns == 3
            }
            assertEquals(6, launcher.catalog.value?.preferences?.columns)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the letters of a phone held sideways can be shorter`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LETTERS)).use {
            compose.waitUntilNodeCount(isSliderFor("Height"), 2, TIMEOUT)
            val heights = compose.onAllNodes(isSliderFor("Height"))
            val positions = compose.onAllNodes(isSliderFor("Position"))
            heights.onLast().assertIsNotEnabled()
            compose.onNodeWithText("Turn on").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.rotate == true }
            compose.waitUntil(TIMEOUT) {
                compose
                    .onAllNodes(isSliderFor("Height") and isEnabled())
                    .fetchSemanticsNodes()
                    .size == 2
            }
            positions.onLast().assertIsNotEnabled()
            heights.onLast().performScrollTo().performTouchInput {
                down(center)
                moveBy(Offset(-width / 4f, 0f))
                moveBy(Offset(-width.toFloat(), 0f))
                up()
            }
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.sideways?.railHeight == 70
            }
            positions.onLast().assertIsEnabled()
            assertNull(launcher.catalog.value?.preferences?.railHeight)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp")
    fun `the letters of a tablet are set for both ways without turning it`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LETTERS)).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("Recommended: 50"), TIMEOUT)
            compose.onNodeWithContentDescription("Recommended: 80").assertExists()
            launcher.setFit(isSideways = true) { copy(railHeight = 60) }
            compose.waitUntilAtLeastOneExists(
                hasContentDescription("Height") and hasText("60"),
                TIMEOUT
            )
            compose.onNodeWithContentDescription("Recommended: 80").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.sideways?.railHeight == null
            }
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `a list on a tablet has as many apps in a row as chosen and on that side`() {
        val names = listOf("Acorn", "Amber", "Anchor", "Atlas", "Aurora")
        install(*names.toTypedArray())
        skipIntroduction()
        launcher.setListLayout(ListLayoutChoice.GRID)
        launcher.setFit(isSideways = true) { copy(listGridColumns = 4) }
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)

            fun boundsOf(name: String) = compose.onNodeWithText(name).getUnclippedBoundsInRoot()

            fun middleOf(name: String) = boundsOf(name).run { (left + right) / 2 }

            fun assertFourInARow() {
                val tops = names.map { boundsOf(it).top }
                assertEquals(1, tops.take(4).distinct().size)
                assertTrue(tops.last() > tops.first())
            }
            assertFourInARow()
            // The four stay together instead of spreading over the whole width.
            assertEquals(150f, (middleOf("Amber") - middleOf("Acorn")).value, 1f)
            assertTrue(middleOf("Aurora") < 200.dp)
            launcher.setListSide(RailSide.END)
            // The last one is next to the letters.
            compose.waitUntil(TIMEOUT) { middleOf("Aurora") > 1050.dp }
            assertFourInARow()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `icons on the right side of a list come after the names, next to the letters`() {
        install("Atlas", "Aurora")
        skipIntroduction()
        launcher.setListLayout(ListLayoutChoice.LIST)
        launcher.setListSide(RailSide.END)
        launcher.setFit(isSideways = true) { copy(listColumns = 2) }
        compose.waitUntil(TIMEOUT) {
            launcher.catalog.value?.preferences?.sideways?.listColumns == 2
        }
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Aurora"), TIMEOUT)

            fun nameOf(app: String) =
                compose.onNodeWithText(app, useUnmergedTree = true).getUnclippedBoundsInRoot()
            compose.waitUntil(TIMEOUT) {
                nameOf("Aurora").right - nameOf("Atlas").right > 100.dp &&
                    nameOf("Aurora").right > 1000.dp
            }
            // What is left of the width beside the letters is an icon and the space around it.
            assertEquals(1172f - 24 - 60 - 16, nameOf("Aurora").right.value, 1f)
            assertEquals(420f, (nameOf("Aurora").right - nameOf("Atlas").right).value, 1f)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the app list has its own number of apps in a row for both ways to hold a phone`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LIST)).use {
            compose.waitUntilAtLeastOneExists(hasText("Apps in a row"), TIMEOUT)
            // Upright there is space for a single name beside its icon.
            compose.onNodeWithText("12").assertIsNotEnabled()
            launcher.setRotate(true)
            compose.waitUntilAtLeastOneExists(hasText("12") and isEnabled(), TIMEOUT)
            compose.onNodeWithText("Sideways · List").assertExists()
            compose.onNodeWithText("Upright · List").assertDoesNotExist()
            compose.onNodeWithText("Upright · Grid").assertExists()
            compose.onNodeWithText("12").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.sideways?.listGridColumns == 12
            }
            assertNull(launcher.catalog.value?.preferences?.listGridColumns)
            launcher.setListLayout(ListLayoutChoice.LIST)
            compose.waitUntilAtLeastOneExists(hasText("Sideways"), TIMEOUT)
            compose.onNodeWithText("Upright").assertDoesNotExist()
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the list is in sight in the settings and turns to the way that changes`() {
        install("Atlas")
        skipIntroduction()
        launcher.setRotate(true)
        launcher.setListLayout(ListLayoutChoice.GRID)
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LIST)).use {
            compose.waitUntilAtLeastOneExists(hasText("12"), TIMEOUT)
            val inPreview = hasAnyAncestor(hasTestTag(PREVIEW))
            compose.onNode(hasText("Atlas") and inPreview, useUnmergedTree = true).assertExists()

            fun heights() = compose
                .onAllNodes(
                    hasContentDescription("All apps") and inPreview,
                    useUnmergedTree = true
                ).fetchSemanticsNodes()
                .map { it.boundsInRoot.height }
            val upright = heights().single()
            compose.onNodeWithText("12").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { heights().singleOrNull()?.let { it < upright } ?: false }
            compose.onNodeWithTag(PREVIEW).assertIsDisplayed()
            // It is only there to look at.
            compose.onNodeWithText("Atlas").assertDoesNotExist()
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the preview gets larger until it has no more space`() {
        install("Atlas")
        skipIntroduction()
        launcher.setRotate(true)
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LIST)).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("Preview size"), TIMEOUT)
            val bar = compose.onNodeWithContentDescription("Preview size")

            fun height() = compose.onNodeWithTag(PREVIEW).fetchSemanticsNode().size.height

            fun waitFor(size: Int) = compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.previewSize == size
            }

            fun pull(distance: Float) = bar.performTouchInput {
                down(center)
                repeat(20) { moveBy(Offset(0f, distance / 20)) }
                up()
            }
            val usual = height()
            pull(600f)
            waitFor(PREVIEW_SIZES.last)
            assertTrue(height() > usual * 3 / 2)
            pull(-900f)
            waitFor(PREVIEW_SIZES.first)
            assertTrue(height() < usual)
            // Those who find it hard to pull can tap.
            bar.performClick()
            waitFor(PREVIEW_SIZES.last)
            bar.performClick()
            waitFor(0)
            // The other way of holding the phone is as wide as the page already.
            compose.onNodeWithContentDescription("Turn the preview").performClick()
            compose.waitForIdle()
            bar.performClick()
            waitFor(PREVIEW_SIZES.first)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `icons of a list and of a grid are in line and of one size`() {
        val names = ('a'..'t').map { "Z$it" }
        install("Atlas", *names.toTypedArray())
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Za"), TIMEOUT)

            fun iconOf(app: String) = compose
                .onAllNodes(
                    hasAnySibling(hasText(app)) and !hasText(app),
                    useUnmergedTree = true
                )
                .onFirst()
                .getUnclippedBoundsInRoot()
            for (columns in 3..5) {
                launcher.setFit(isSideways = false) { copy(listGridColumns = columns) }
                compose.waitUntil(TIMEOUT) {
                    launcher.catalog.value?.preferences?.listGridColumns == columns
                }
                compose.waitUntil(TIMEOUT) {
                    // Both are rounded to a pixel, which is a dp here.
                    abs((iconOf("Atlas").left - iconOf("Za").left).value) <= 1f
                }
                assertEquals(iconOf("Za").width.value, iconOf("Atlas").width.value, 0.5f)
            }
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `a long row tells how small it makes the icons`() {
        install("Atlas")
        skipIntroduction()
        launcher.setGrid(true)
        launcher.setIcon(ICON_SIZES.last)
        launcher.setFit(isSideways = false) { copy(columns = 5) }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.HOME)).use {
            val shrinks = hasText("Icons shrink from 84 to 54 dp to fit.", substring = true)
            compose.waitUntilAtLeastOneExists(shrinks, TIMEOUT)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `large icons offer the row that has room for them`() {
        install("Atlas")
        skipIntroduction()
        launcher.setGrid(true)
        launcher.setIcon(ICON_SIZES.last)
        launcher.setFit(isSideways = false) { copy(columns = 5) }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.ICONS)).use {
            val room = hasText("That leaves room for 54 dp at most.", substring = true)
            compose.waitUntilAtLeastOneExists(room, TIMEOUT)
            compose.onNodeWithText("Change to 3 in a row").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("In a row on the home screen: 3"), TIMEOUT)
            compose.onNode(room).assertDoesNotExist()
        }
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun `the digits of the clock go as far as the screen is wide`() {
        install("Atlas")
        skipIntroduction()
        launcher.setClock { copy(digits = 112) }
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.CLOCK)).use {
            compose.waitUntilAtLeastOneExists(
                hasText("Larger digits don't fit on this screen."),
                TIMEOUT
            )
            compose.onNodeWithContentDescription("Recommended: 80").assertExists()
        }
    }

    @Test
    fun `the list is there on the way back and gone after the home button`() {
        install("Atlas", "Lucky App")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use { home ->
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)
            compose.onNodeWithText("Atlas").performClick()

            home.moveToState(Lifecycle.State.CREATED)
            home.moveToState(Lifecycle.State.RESUMED)
            compose.onNodeWithText("Atlas").assertIsDisplayed()

            home.moveToState(Lifecycle.State.CREATED)
            home.onActivity {
                InstrumentationRegistry
                    .getInstrumentation()
                    .callActivityOnNewIntent(it, Intent(Intent.ACTION_MAIN))
            }
            home.moveToState(Lifecycle.State.RESUMED)
            compose.waitUntilDoesNotExist(hasText("Atlas"), TIMEOUT)
        }
    }

    @Test
    fun `settings stay where they were scrolled`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.MAIN)).use {
            compose.waitUntilAtLeastOneExists(hasText("About"), TIMEOUT)
            compose.onNodeWithText("About").performScrollTo().performClick()
            compose.onNodeWithText("App list").assertDoesNotExist()
            compose.onNodeWithText("Privacy policy").assertExists()
            compose.onNodeWithText("Write an email").performScrollTo().performClick()
            val letter = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
            assertEquals(Intent.ACTION_SENDTO, letter.action)
            assertEquals("hsyqixco@protonmail.com", MailTo.parse(letter.dataString).to)
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("About").assertIsDisplayed()
        }
    }

    @Test
    fun `the theme can differ from that of the system`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LOOK)).use { page ->
            compose.waitUntilAtLeastOneExists(hasText("Dark"), TIMEOUT)
            for ((name, isLight) in listOf("Dark" to false, "Light" to true)) {
                compose.onNodeWithText(name).performClick()
                compose.waitUntil(TIMEOUT) {
                    var hasDarkIcons = !isLight
                    page.onActivity {
                        val decor = it.window.decorView
                        hasDarkIcons =
                            WindowCompat
                                .getInsetsController(it.window, decor)
                                .isAppearanceLightStatusBars
                    }
                    hasDarkIcons == isLight
                }
            }
        }
    }

    @Test
    fun `a color can be chosen`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LOOK)).use {
            compose.waitUntilAtLeastOneExists(hasText("Your own color"), TIMEOUT)
            compose.onNodeWithText("Your own color").performScrollTo().performClick()
            val slider = isSliderFor("Your own color")
            compose.waitUntilAtLeastOneExists(slider, TIMEOUT)
            compose.onNode(slider).performSemanticsAction(SemanticsActions.SetProgress) {
                assertTrue(it(200f))
            }
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.preferences?.hue == 200 }
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun `the icons stay in sight while the last choices are made`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.ICONS)).use {
            compose.waitUntilAtLeastOneExists(hasText("iPhone 60"), TIMEOUT)
            compose.onNodeWithText("Icons of the apps").assertIsDisplayed()
            compose.onNodeWithText("iPhone 60").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.icons?.size == 60 }
            compose.onNodeWithText("Icons of the apps").assertIsNotDisplayed()
            compose.onNodeWithTag(PREVIEW).assertIsDisplayed()
        }
    }

    private fun addWidget(id: Int) {
        val application = RuntimeEnvironment.getApplication()
        val info =
            AppWidgetProviderInfo().apply {
                provider = ComponentName(application, "Widget$id")
                initialLayout = android.R.layout.simple_list_item_1
                minWidth = 300
                minHeight = 200
                resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
            }
        val app = ApplicationInfo(application.applicationInfo).apply { nonLocalizedLabel = "Clock" }
        val receiver =
            ActivityInfo().apply {
                nonLocalizedLabel = "Widget $id"
                applicationInfo = app
            }
        shadowOf(application.getSystemService(LauncherApps::class.java))
            .addApplicationInfo(Process.myUserHandle(), app.packageName, app)
        ReflectionHelpers.setField(info, "providerInfo", receiver)
        shadowOf(AppWidgetManager.getInstance(application)).addBoundWidget(id, info)
        launcher.addWidget(id)
    }

    @Test
    fun `widgets without apps scroll one below the other before the list opens`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 1 }
            val board =
                SemanticsMatcher("scrolls down") {
                    it.config
                        .getOrNull(SemanticsProperties.VerticalScrollAxisRange)
                        ?.let { range -> range.maxValue() > 0 } == true
                }
            for (id in 1..3) addWidget(id)
            compose.waitUntilAtLeastOneExists(board, TIMEOUT)
            fun range() = compose
                .onNode(board)
                .fetchSemanticsNode()
                .config[SemanticsProperties.VerticalScrollAxisRange]
            fun left() = range().run { maxValue() - value() }
            // All three are there and need more than the screen.
            compose.waitUntil(TIMEOUT) { range().maxValue() > 220 }
            // A new one comes into sight by itself.
            addWidget(4)
            compose.waitUntil(TIMEOUT) { range().maxValue() > 220 * 2 && left() == 0f }
            val inList = hasText("A") and isHeading()

            compose.onRoot().performTouchInput { swipeDown(centerY, bottom * 0.8f) }
            compose.waitForIdle()
            val left = left()
            assertTrue(left > 0)

            // The way back from the list leads to the same place.
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(inList, TIMEOUT)
            compose.waitForIdle()
            compose.onNode(board).assertDoesNotExist()
            it.onActivity { home -> home.onBackPressedDispatcher.onBackPressed() }
            compose.waitUntilDoesNotExist(inList, TIMEOUT)
            compose.waitForIdle()
            assertEquals(left, left())

            // Only as far as there is something to scroll.
            compose.onRoot().performTouchInput { swipeUp(bottom * 0.8f, top) }
            compose.waitForIdle()
            assertEquals(0f, left())
            compose.onNode(inList).assertDoesNotExist()

            compose.onRoot().performTouchInput { swipeUp(bottom * 0.8f, centerY) }
            compose.waitUntilAtLeastOneExists(inList, TIMEOUT)
        }
    }

    @Test
    fun `a swipe opens the list from a full home screen and closes it again`() {
        val names = (1..30).map { "Zoom $it" }
        install("Atlas", *names.toTypedArray())
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == names.size + 1 }
            for (app in launcher.catalog.value!!.apps) {
                if (app.name in names) launcher.setFavorite(app.key, true)
            }
            compose.waitUntil(TIMEOUT) { favorites()?.size == names.size }
            val inList = hasText("A") and isHeading()

            // Only as far as there is something to scroll.
            compose.onRoot().performTouchInput { swipeDown(centerY, centerY + 200f) }
            compose.onRoot().performTouchInput { swipeUp(bottom * 0.8f, top) }
            compose.waitForIdle()
            compose.onNode(inList).assertDoesNotExist()

            compose.onRoot().performTouchInput { swipeUp(bottom * 0.8f, centerY) }
            compose.waitUntilAtLeastOneExists(inList, TIMEOUT)
            compose.waitForIdle()
            compose.onNodeWithText("Atlas").assertIsDisplayed()

            compose.onRoot().performTouchInput { swipeDown(centerY, bottom * 0.8f) }
            compose.waitUntilDoesNotExist(inList, TIMEOUT)

            // Too short and too slow.
            compose.onRoot().performTouchInput {
                swipeUp(centerY, centerY - viewConfiguration.touchSlop * 2, 2000)
            }
            compose.waitForIdle()
            compose.onNode(inList).assertDoesNotExist()
        }
    }

    @Test
    fun `letters open the list and the search finds an app`() {
        install("Atlas", "Lucky App", "Луковый рыцарь")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onNodeWithContentDescription("All apps").performClick()
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)

            compose.onNodeWithContentDescription("Search").performClick()
            compose.onNodeWithText("Search").performTextInput("lukov")
            compose.waitUntilAtLeastOneExists(hasText("Луковый рыцарь"), TIMEOUT)
            compose.onNodeWithText("Atlas").assertDoesNotExist()
        }
    }

    @Test
    fun `buttons change the home screen`() {
        install("Atlas", "Lucky App")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.HOME)).use {
            compose.waitUntilAtLeastOneExists(hasText("Apps on the home screen"), TIMEOUT)
            compose.onNodeWithText("Apps on the home screen").performScrollTo().performClick()
            compose.onNodeWithText("Add apps").performScrollTo().performClick()
            for (app in listOf("Atlas", "Lucky App")) {
                compose.waitUntilAtLeastOneExists(hasText(app) and isOff(), TIMEOUT)
                compose.onNodeWithText(app).performClick()
                compose.waitUntilAtLeastOneExists(hasText(app) and isOn(), TIMEOUT)
            }
            compose.onNodeWithContentDescription("Back").performClick()

            assertEquals(listOf("Atlas", "Lucky App"), favorites())
            compose.onNodeWithText("Atlas").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Move down").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Lucky App", "Atlas") }
            compose.onNodeWithText("Lucky App").performScrollTo().performClick()
            compose.onNodeWithText("Remove from home screen").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Atlas") }
        }
    }

    @Test
    fun `each side has an alphabet of its own`() {
        install("Atlas", "Погода")
        skipIntroduction()
        launcher.setLanguage("ru")
        launcher.setSecondLanguage("en")
        launcher.setRails(RailSide.entries.toSet())
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.secondSections != null }
            compose.waitUntil(TIMEOUT) {
                compose
                    .onAllNodesWithContentDescription("All apps")
                    .fetchSemanticsNodes()
                    .size == 2
            }
            val rails = compose.onAllNodesWithContentDescription("All apps")
            rails[0].performClick()
            compose.waitUntilAtLeastOneExists(hasText("P") and isHeading(), TIMEOUT)
            rails[1].performClick()
            compose.waitUntilAtLeastOneExists(hasText("П") and isHeading(), TIMEOUT)
            compose.onNode(hasText("P") and isHeading()).assertDoesNotExist()
        }
    }

    @Test
    fun `both sides can share an alphabet no app is named in any more`() {
        install("Atlas")
        skipIntroduction()
        launcher.setLanguage("ru")
        launcher.setSecondLanguage("en")
        launcher.setRails(RailSide.entries.toSet())
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LETTERS)).use {
            val russian = compose.onAllNodesWithText("Russian")
            compose.waitUntil(TIMEOUT) { russian.fetchSemanticsNodes().size == 2 }
            russian[1].performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.run {
                    language == "ru" && secondLanguage == null
                } ?: false
            }
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `the grid shows how many apps are in a row before one chooses`() {
        install("Atlas")
        skipIntroduction()
        launcher.setGrid(true)
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.HOME)).use {
            fun columns() = launcher.catalog.value?.preferences?.columns
            compose.waitUntilAtLeastOneExists(hasText("4") and isSelected(), TIMEOUT)
            // The other row is for a phone held sideways.
            compose.onAllNodesWithText("5").onFirst().performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { columns() == 5 }
            compose.waitUntilAtLeastOneExists(hasText("4"), TIMEOUT)
            compose.onAllNodesWithText("4").onFirst().performClick()
            compose.waitUntil(TIMEOUT) { columns() == null }
            compose
                .onAllNodesWithContentDescription("Recommended: 4")
                .onFirst()
                .assertExists()
            // Upright there is no space for it.
            compose.onNodeWithText("7").assertIsNotEnabled()
        }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `a wide tablet has space for twelve apps in a row`() {
        val names = (1..12).map { "Zoom $it" }
        install(*names.toTypedArray())
        skipIntroduction()
        launcher.setGrid(true)
        launcher.setFit(isSideways = true) { copy(columns = 12) }
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == names.size }
            for (app in launcher.catalog.value!!.apps) launcher.setFavorite(app.key, true)
            compose.waitUntil(TIMEOUT) { favorites()?.size == names.size }
            compose.waitForIdle()
            val tops = names.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
            assertEquals(1, tops.distinct().size)
        }
    }

    @Test
    @Config(qualifiers = "w375dp-h834dp")
    fun `large icons leave three apps side by side under a letter`() {
        val names = listOf("Acorn", "Amber", "Atlas")
        install(*names.toTypedArray())
        skipIntroduction()
        launcher.setRails(RailSide.entries.toSet())
        launcher.setListLayout(ListLayoutChoice.GRID)
        launcher.setIcon(ICON_SIZES.last)
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.run {
                    apps.size == 3 &&
                        icons.size == ICON_SIZES.last &&
                        preferences.sides.size == 2
                } ?: false
            }
            compose.waitUntilAtLeastOneExists(hasContentDescription("All apps"), TIMEOUT)
            compose.onAllNodesWithContentDescription("All apps").onFirst().performClick()
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)
            val tops = names.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top }
            assertEquals(1, tops.distinct().size)
        }
    }

    @Test
    fun `an app on the home screen makes room for its folder`() {
        install("Atlas", "Lucky App", "Maps")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 3 }
            for (app in launcher.catalog.value!!.apps) {
                launcher.setFavorite(app.key, true)
                compose.waitUntilAtLeastOneExists(hasText(app.name), TIMEOUT)
            }
            compose.onNodeWithText("Atlas").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Add to a folder"), TIMEOUT)
            compose.onNodeWithText("Add to a folder").performClick()
            compose.onNodeWithText("New folder").performTextInput("Travel")
            compose.onNodeWithText("Create").performScrollTo().performClick()

            // The new folder opens for more apps.
            compose.waitUntilAtLeastOneExists(hasText("Where to show the folder"), TIMEOUT)
            compose.onNode(hasText("Maps") and isOff()).performClick()
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Travel", "Lucky App") }
            compose.onNodeWithText("Done").performClick()
            compose.onNodeWithText("Maps").assertIsDisplayed()
            compose.onNodeWithText("Atlas").performClick()
            compose.waitUntilDoesNotExist(hasText("Maps"), TIMEOUT)

            // They come back to their places when the folder goes to the list, and leave again.
            val preferences = launcher.catalog.value!!.preferences
            val folder = preferences.folders.single()
            assertEquals(Placement.HOME, preferences.placementOf(folder.key))
            launcher.setPlacement(folder.key, Placement.LIST)
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Atlas", "Lucky App", "Maps") }
            launcher.setPlacement(folder.key, Placement.HOME)
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Lucky App", "Travel") }
            launcher.arrangeFavorites(launcher.catalog.value!!.favorites.map(App::key).reversed())
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Travel", "Lucky App") }
            val maps = launcher.catalog.value!!.apps.single { it.name == "Maps" }
            launcher.setFavorite(maps.key, true)
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Travel", "Lucky App", "Maps") }
            launcher.setFavorite(maps.key, false)
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Travel", "Lucky App") }

            fun width() = compose.onNodeWithText("Travel").fetchSemanticsNode().size.width
            val inList = width()
            launcher.setGrid(true)
            compose.waitUntil(TIMEOUT) { width() < inList / 2 }
            compose.onNodeWithText("Travel").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Move"), TIMEOUT)
            compose.onNodeWithText("Move").performClick()
            compose.waitUntilAtLeastOneExists(hasContentDescription("Move right"), TIMEOUT)
            compose.onNodeWithContentDescription("Move right").performClick()
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Lucky App", "Travel") }
            compose.onNodeWithText("Travel").performTouchInput {
                down(center)
                moveBy(Offset(-width / 2f, 0f))
                moveBy(Offset(-width.toFloat(), 0f))
                up()
            }
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Travel", "Lucky App") }
            compose.onNodeWithContentDescription("Done").performClick()
            compose.waitUntilDoesNotExist(hasContentDescription("Move right"), TIMEOUT)

            compose.onNodeWithText("Travel").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Delete folder"), TIMEOUT)
            compose.onNodeWithText("Delete folder").performScrollTo().performClick()
            compose.onNodeWithText("The apps stay on the phone.").assertIsDisplayed()
            compose.onNodeWithText("Delete folder").performClick()
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Atlas", "Lucky App") }
            assertEquals(3, launcher.catalog.value?.apps?.size)
        }
    }

    @Test
    fun `an app that is held goes along with the finger`() {
        val names = listOf("Atlas", "Lucky App", "Maps")
        install(*names.toTypedArray())
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 3 }
            for (app in launcher.catalog.value!!.apps) launcher.setFavorite(app.key, true)
            compose.waitUntil(TIMEOUT) { favorites() == names }
            compose.waitUntilAtLeastOneExists(hasText("Maps"), TIMEOUT)
            val atlas = compose.onNodeWithText("Atlas")
            atlas.performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                move()
            }
            compose.waitUntilAtLeastOneExists(hasText("Remove from home screen"), TIMEOUT)
            compose.onNodeWithText("Maps").performTouchInput {
                repeat(2) { moveBy(Offset(0f, height.toFloat())) }
            }
            compose.waitUntilDoesNotExist(hasText("Remove from home screen"), TIMEOUT)
            // The letters stay, since there are no arrows to make room for.
            compose.onNodeWithContentDescription("All apps").assertExists()
            compose.onNodeWithContentDescription("Move up").assertDoesNotExist()
            compose.onNodeWithText("Maps").performTouchInput {
                moveBy(Offset(0f, 1f))
                up()
            }
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Lucky App", "Maps", "Atlas") }
            compose.waitUntilDoesNotExist(isSelected(), TIMEOUT)
        }
    }

    /** Without the menu in front of it. */
    private fun screen() = compose.onAllNodes(isRoot()).onFirst()

    @Test
    fun `an app from the list can be dragged to the home screen`() {
        install("Atlas", "Lucky", "Maps")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 3 }
            for (app in launcher.catalog.value!!.apps) {
                if (app.name != "Lucky") launcher.setFavorite(app.key, true)
            }
            compose.waitUntil(TIMEOUT) { favorites() == listOf("Atlas", "Maps") }
            compose.onNodeWithContentDescription("All apps").performClick()
            val inList = hasText("L") and isHeading()
            compose.waitUntilAtLeastOneExists(inList, TIMEOUT)
            compose.waitForIdle()
            val start = compose.onNodeWithText("Lucky").fetchSemanticsNode().boundsInRoot.center
            screen().performTouchInput {
                down(start)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                move()
            }
            compose.waitUntilAtLeastOneExists(hasText("Add to home screen"), TIMEOUT)
            screen().performTouchInput { moveBy(Offset(0f, 200f)) }
            compose.waitUntilDoesNotExist(inList, TIMEOUT)
            compose.waitForIdle()
            val maps = compose.onNodeWithText("Maps").fetchSemanticsNode().boundsInRoot.center
            screen().performTouchInput { moveTo(maps) }
            compose.waitForIdle()
            // Nothing is saved before the finger lets go.
            assertEquals(listOf("Atlas", "Maps"), favorites())
            screen().performTouchInput { up() }
            // Only then does the main thread get to save it.
            compose.waitForIdle()
            compose.waitUntil(TIMEOUT) { favorites()?.contains("Lucky") == true }
            assertEquals(3, favorites()?.size)
            compose.waitUntilDoesNotExist(isSelected(), TIMEOUT)
            compose.onNodeWithText("Lucky").assertIsDisplayed()
        }
    }

    @Test
    fun `a widget that is held goes along with the finger`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 1 }
            for (id in 1..2) addWidget(id)
            fun order() = launcher.catalog.value?.preferences?.widgets?.map(Widget::id)
            compose.waitUntil(TIMEOUT) { order() == listOf(1, 2) }
            compose.waitForIdle()
            val views = mutableMapOf<Int, WidgetView>()

            fun carryTo(target: Int, from: Int) {
                it.onActivity { home ->
                    (home.window.decorView as ViewGroup)
                        .descendants
                        .filterIsInstance<WidgetView>()
                        .associateByTo(views, WidgetView::getAppWidgetId)
                }

                fun placeOf(id: Int): Offset {
                    val view = views.getValue(id)
                    val (x, y) = IntArray(2).also(view::getLocationInWindow)
                    return Offset(x + view.width / 2f, y + view.height / 2f)
                }
                val end = placeOf(target)
                screen().performTouchInput { down(placeOf(from)) }
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
                compose.waitUntilAtLeastOneExists(hasText("Remove from home screen"), TIMEOUT)
                screen().performTouchInput { moveTo(end) }
                compose.waitUntilDoesNotExist(hasText("Remove from home screen"), TIMEOUT)
                compose.waitForIdle()
                assertEquals(listOf(1, 2), order())
            }
            carryTo(2, from = 1)
            // As when the system takes over the finger.
            screen().performTouchInput { cancel() }
            compose.waitForIdle()
            assertEquals(listOf(1, 2), order())

            carryTo(2, from = 1)
            screen().performTouchInput { up() }
            // Only then does the main thread get to save it.
            compose.waitForIdle()
            compose.waitUntil(TIMEOUT) { order() == listOf(2, 1) }
        }
    }

    @Test
    fun `the arrows move a widget in every direction`() {
        install("Atlas")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 1 }
            for (id in 1..2) addWidget(id)
            fun widgets() = launcher.catalog.value?.preferences?.widgets.orEmpty()
            compose.waitUntil(TIMEOUT) { widgets().size == 2 }
            launcher.changeWidget(widgets().first()) { copy(columns = 1) }
            launcher.changeWidget(widgets().last()) { copy(columns = 4) }
            compose.waitUntil(TIMEOUT) { widgets().map(Widget::columns) == listOf(1, 4) }
            compose.waitForIdle()
            it.onActivity { home ->
                (home.window.decorView as ViewGroup)
                    .descendants
                    .filterIsInstance<WidgetView>()
                    .single { view -> view.appWidgetId == 1 }
                    .onHold()
            }
            compose.waitUntilAtLeastOneExists(hasText("Move"), TIMEOUT)
            compose.onNodeWithText("Widget 1").assertTextEquals("Widget 1", "Clock")
            compose.onNodeWithText("Move").performClick()
            compose.waitUntilAtLeastOneExists(hasContentDescription("Move right"), TIMEOUT)
            compose.onNodeWithContentDescription("Search").assertDoesNotExist()

            fun tap(arrow: String) {
                compose.onNodeWithContentDescription(arrow).performClick()
                compose.waitForIdle()
            }
            compose.onNodeWithContentDescription("Move left").assertIsNotEnabled()
            for (place in listOf(Place.CENTER, Place.END)) {
                tap("Move right")
                compose.waitUntil(TIMEOUT) { widgets().first().place == place }
                compose.waitForIdle()
            }
            compose.onNodeWithContentDescription("Move right").assertIsNotEnabled()
            tap("Move down")
            compose.waitUntil(TIMEOUT) { widgets().map(Widget::id) == listOf(2, 1) }
            assertEquals(Place.END, widgets().last().place)
            tap("Done")
            compose.waitUntilAtLeastOneExists(hasContentDescription("Search"), TIMEOUT)
        }
    }

    @Test
    fun `the menu of an app fits the place it is held at`() {
        install("Atlas", "Maps")
        skipIntroduction()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 2 }
            val atlas = launcher.catalog.value!!.apps.single { it.name == "Atlas" }
            launcher.setFavorite(atlas.key, true)
            launcher.setListed(atlas.key, false)
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)

            // Nothing else leads to hiding an app that isn't in the list.
            compose.onNodeWithText("Atlas").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Icon, name and letters"), TIMEOUT)
            compose.onNodeWithText("Hide").assertExists()

            launcher.setListed(atlas.key, true)
            compose.waitUntilDoesNotExist(hasText("Hide"), TIMEOUT)
            compose.onNodeWithText("Icon, name and letters").assertExists()
            compose.onNodeWithText("App info").assertExists()
            compose.onNodeWithText("Remove from home screen").performClick()
            compose.waitUntil(TIMEOUT) { favorites() == emptyList<String>() }

            compose.onNodeWithContentDescription("Search").performClick()
            compose.onNodeWithText("Search").performTextInput("atl")
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)
            compose.onNodeWithText("Atlas").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Add to home screen"), TIMEOUT)
            compose.onNodeWithText("Hide").assertExists()

            launcher.setFavorite(atlas.key, true)
            compose.waitUntilDoesNotExist(hasText("Add to home screen"), TIMEOUT)
            compose.onNodeWithText("Icon, name and letters").assertExists()
            compose.onNodeWithText("Remove from home screen").assertDoesNotExist()
        }
    }

    @Test
    fun `an app is uninstalled from its menu unless it came with the phone`() {
        install("Atlas")
        skipIntroduction()
        val context = RuntimeEnvironment.getApplication()
        ActivityScenario.launch(HomeActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 1 }
            val atlas = launcher.catalog.value!!.apps.single()
            launcher.setFavorite(atlas.key, true)
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)

            compose.onNodeWithText("Atlas").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("Uninstall"), TIMEOUT)
            compose.onNodeWithText("Uninstall").performClick()
            val request = shadowOf(context).nextStartedActivity
            val info = (atlas.installed as InstalledApp).info
            assertEquals(Intent.ACTION_DELETE, request.action)
            assertEquals("package:${info.componentName.packageName}", request.dataString)
            compose.waitUntilDoesNotExist(hasText("Uninstall"), TIMEOUT)

            info.applicationInfo.flags = ApplicationInfo.FLAG_SYSTEM
            compose.onNodeWithText("Atlas").performTouchInput { longClick() }
            compose.waitUntilAtLeastOneExists(hasText("App info"), TIMEOUT)
            compose.onNodeWithText("Uninstall").assertDoesNotExist()
        }
    }

    @Test
    fun `icon packs are put in order with plain buttons`() {
        val context = RuntimeEnvironment.getApplication()
        for (name in listOf("one", "two")) {
            val pack = ComponentName("pack.$name", "Main")
            shadowOf(context.packageManager).run {
                addActivityIfNotPresent(pack)
                addIntentFilterForActivity(
                    pack,
                    IntentFilter("org.adw.launcher.THEMES").apply {
                        addCategory(Intent.CATEGORY_DEFAULT)
                    }
                )
            }
        }
        install("Atlas")
        skipIntroduction()

        fun sources() = launcher.catalog.value?.preferences?.iconSources

        fun button(name: String, pack: String) =
            hasContentDescription(name) and hasAnySibling(hasText(pack))
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.ICONS)).use {
            for (name in listOf("one", "two")) {
                compose.waitUntilAtLeastOneExists(hasText("pack.$name"), TIMEOUT)
                compose.onNodeWithText("pack.$name").performScrollTo().performClick()
                compose.waitUntil(TIMEOUT) { sources()?.lastOrNull() == "pack.$name" }
                compose.waitForIdle()
            }
            assertEquals(listOf("pack.one", "pack.two"), sources())
            compose.onNode(button("Move up", "pack.two")).performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { sources() == listOf("pack.two", "pack.one") }
            compose.waitForIdle()
            compose.onNode(button("Remove", "pack.two")).performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) { sources() == listOf("pack.one") }
            compose.waitForIdle()
            // A single one has nowhere to go.
            compose.onAllNodesWithContentDescription("Move up").assertCountEquals(0)
        }
    }

    @Test
    fun `changed apps get their own names back`() {
        install("Atlas", "Lucky App")
        skipIntroduction()
        launcher.customize("gone/gone#0", Customization(name = "Old friend"))
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LIST)).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 2 }
            val atlas = launcher.catalog.value!!.apps.first { it.name == "Atlas" }
            launcher.customize(atlas.key, Customization(name = "Map"))
            compose.waitUntilAtLeastOneExists(hasText("Apps you changed"), TIMEOUT)
            compose.onNodeWithText("Apps you changed").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("Originally: Atlas"), TIMEOUT)
            compose.onNodeWithText("Old friend").assertExists()

            compose.onNodeWithText("Reset all").performClick()
            compose.onNodeWithText("Reset").performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.customizations?.isEmpty() == true
            }
        }
    }

    @Test
    fun `apps without gestures get them back in the settings`() {
        install("Atlas", "Bank", "Game")
        skipIntroduction()
        fun without() = launcher.catalog.value?.preferences?.withoutGestures
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.LIST)).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 3 }
            val apps = launcher.catalog.value!!.apps.associateBy { it.name }
            launcher.setWithoutGestures(apps.getValue("Bank"), true)
            launcher.setWithoutGestures(apps.getValue("Game"), true)
            launcher.customize(apps.getValue("Game").key, Customization(name = "Fun"))
            compose.waitUntilAtLeastOneExists(hasText("With settings of their own: 2"), TIMEOUT)
            compose.onNodeWithText("Apps you changed").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("Open without gestures"), TIMEOUT)
            compose.onNodeWithText("Originally: Game\nOpen without gestures").assertExists()

            compose.onAllNodesWithContentDescription("Reset")[0].performClick()
            compose.waitUntil(TIMEOUT) { without() == setOf(apps.getValue("Game").key) }
            compose.waitUntil(TIMEOUT) {
                compose.onAllNodesWithText("Bank").fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithContentDescription("Reset").performClick()
            compose.waitUntil(TIMEOUT) { without()?.isEmpty() == true }
            val changed = launcher.catalog.value?.preferences?.changedApps
            assertEquals(emptySet<String>(), changed)
        }
    }

    @Test
    fun `an icon of its own is taken back in the settings`() {
        install("Atlas", "Lucky App")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.ICONS)).use {
            compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.size == 2 }
            compose.onNodeWithText("Apps you changed").assertDoesNotExist()
            val atlas = launcher.catalog.value!!.apps.first { it.name == "Atlas" }
            launcher.customize(atlas.key, Customization(icon = IconChoice("gone", "atlas")))
            compose.waitUntilAtLeastOneExists(hasText("Apps you changed"), TIMEOUT)
            compose.onNodeWithText("Apps you changed").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("Atlas"), TIMEOUT)
            compose.onNodeWithContentDescription("Reset").performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.customizations?.isEmpty() == true
            }
        }
    }

    @Test
    @Config(sdk = [Config.NEWEST_SDK])
    fun `the page about gestures leads through turning them on`() {
        skipIntroduction()
        val context = RuntimeEnvironment.getApplication()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.GESTURES)).use { page ->
            compose.waitUntilAtLeastOneExists(hasText("Turn on the gestures"), TIMEOUT)
            compose.onAllNodesWithContentDescription("Done").assertCountEquals(0)
            compose.onNodeWithText("Android 30").assertDoesNotExist()
            assertFalse(context.areGesturesOffered)

            compose.onNodeWithText("Turn on the gestures").performScrollTo().performClick()
            assertTrue(context.areGesturesOffered)
            assertEquals(
                Settings.ACTION_ACCESSIBILITY_SETTINGS,
                shadowOf(context).nextStartedActivity.action
            )
            assertEquals(
                "Tap \"Downloaded apps\", then \"Grafema gestures\"",
                ShadowToast.getTextOfLatestToast()
            )

            page.moveToState(Lifecycle.State.STARTED)
            Settings.Secure.putString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                "other/.Service:${context.packageName}/${GestureService::class.java.name}"
            )
            page.moveToState(Lifecycle.State.RESUMED)
            // On, but the service doesn't run.
            val stopped =
                hasText("turn them off there and on again", substring = true, ignoreCase = true)
            compose.waitUntilAtLeastOneExists(stopped, TIMEOUT)
            launcher.gestures.isRunning.value = true
            compose.waitUntilDoesNotExist(stopped, TIMEOUT)
            compose.onAllNodesWithContentDescription("Done").onFirst().assertExists()
            // Nothing comes of that choice since Android 17.
            compose.onNodeWithText("Hide the buttons").assertDoesNotExist()
            compose.onNodeWithText("Allow the gestures").assertDoesNotExist()
            compose.onNodeWithText(context.getString(setupTitle)).assertExists()
            compose.onNodeWithText("Turn off the gestures").assertExists()

            compose.onNodeWithText("Android 30").performScrollTo().performClick()
            compose.waitUntil(TIMEOUT) {
                launcher.catalog.value?.preferences?.edge == 30
            }
        }
    }

    @Test
    fun `phones that hold up the home screen should have buttons`() {
        ShadowBuild.setManufacturer("OnePlus")
        ShadowRoleManager.addRoleHolder(
            RoleManager.ROLE_HOME,
            RuntimeEnvironment.getApplication().packageName,
            Process.myUserHandle()
        )
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.MAIN)).use {
            val hint = hasText("Does the home screen appear late?")
            compose.waitUntilAtLeastOneExists(hint, TIMEOUT)
            compose.onNode(hint).performScrollTo().performClick()
            assertEquals(
                "com.android.settings.NAVIGATION_MODE_SETTINGS",
                shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.action
            )
        }
    }

    @Test
    @Config(sdk = [Config.NEWEST_SDK])
    fun `on Xiaomi phones Grafema should start by itself`() {
        ShadowBuild.setManufacturer("Xiaomi")
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.GESTURES)).use {
            val autostart = hasText("Let Grafema start by itself")
            compose.waitUntilAtLeastOneExists(autostart, TIMEOUT)
            // After those to allow and to turn on the gestures.
            compose.onNode(autostart and hasText("3")).performScrollTo().performClick()
            assertEquals(
                "miui.intent.action.OP_AUTO_START",
                shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.action
            )
        }
    }

    @Test
    @Config(sdk = [Config.NEWEST_SDK])
    fun `allowing the gestures is the first step to them`() {
        skipIntroduction()
        val context = RuntimeEnvironment.getApplication()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.GESTURES)).use {
            compose.waitUntilAtLeastOneExists(hasText("Allow the gestures"), TIMEOUT)
            val allow = compose.onNodeWithText("Allow the gestures").performScrollTo()
            val turnOn = compose.onNodeWithText("Turn on the gestures")
            assertTrue(allow.getUnclippedBoundsInRoot().top < turnOn.getUnclippedBoundsInRoot().top)

            allow.performClick()
            assertEquals(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                shadowOf(context).nextStartedActivity.action
            )
        }
    }

    @Test
    @Config(sdk = [Config.NEWEST_SDK])
    fun `a computer can take the place of Shizuku if the right lasts`() {
        skipIntroduction()
        val context = RuntimeEnvironment.getApplication()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.SHIZUKU)).use {
            compose.waitUntilAtLeastOneExists(hasText("Install Shizuku"), TIMEOUT)
            if (!CAN_OWN_SETTINGS) {
                compose.onNodeWithText("adb").assertDoesNotExist()
                return
            }
            compose.onNodeWithText("adb").performClick()
            compose.onNodeWithText("Install Shizuku").assertDoesNotExist()
            compose.onNodeWithText("Download adb to the computer").performScrollTo().performClick()
            assertEquals(
                "https://developer.android.com/tools/releases/platform-tools",
                sharedText()
            )
            compose.onNodeWithText("Run the command").performScrollTo().performClick()
            assertEquals(
                "./adb shell pm grant ${context.packageName} " +
                    "android.permission.WRITE_SECURE_SETTINGS",
                sharedText()
            )
        }
    }

    @Test
    @Config(sdk = [Config.NEWEST_SDK])
    fun `the page about Shizuku begins with installing it`() {
        skipIntroduction()
        val context = RuntimeEnvironment.getApplication()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.GESTURES)).use {
            val title = context.getString(setupTitle)
            compose.waitUntilAtLeastOneExists(hasText(title), TIMEOUT)
            compose.onNodeWithText(title).performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasText("Install Shizuku"), TIMEOUT)
            compose.onNodeWithText("Start Shizuku").assertIsNotEnabled()
            compose.onNodeWithText("Let Grafema use Shizuku").assertIsNotEnabled()
            compose.onNodeWithText("Keep the buttons hidden").assertIsNotEnabled()

            compose.onNodeWithText("Allow debugging").assertIsNotEnabled()

            compose.onNodeWithText("Unlock the developer options").performScrollTo().performClick()
            assertEquals(
                Settings.ACTION_DEVICE_INFO_SETTINGS,
                shadowOf(context).nextStartedActivity.action
            )
            compose
                .onNodeWithText("In \"About phone\", tap \"OS version\" seven times in a row.")
                .assertExists()
        }
    }

    @Test
    @Config(sdk = [35])
    fun `older phones may hide the buttons on their own`() {
        skipIntroduction()
        ActivityScenario.launch<SettingsActivity>(settings(SettingsPage.GESTURES)).use {
            compose.waitUntilAtLeastOneExists(hasText("Hide the buttons"), TIMEOUT)
            compose.onNodeWithText("Hide the buttons").assertIsNotEnabled()
        }
    }

    @Test
    fun `an app without gestures opens even if they can't be paused`() {
        install("Bank")
        compose.waitUntil(TIMEOUT) { launcher.catalog.value?.apps?.isNotEmpty() == true }
        val app = launcher.catalog.value!!.apps.single()
        launcher.setWithoutGestures(app, true)
        fun chosen() = launcher.catalog.value?.preferences?.withoutGestures
        compose.waitUntil(TIMEOUT) { chosen() == setOf(app.key) }
        var isOpen = false
        launcher.prepareFor(app) { isOpen = true }
        assertTrue(isOpen)
        assertEquals(false, launcher.catalog.value?.preferences?.gesturesPaused)
    }

    @Test
    fun `keeping the buttons takes hiding them back`() {
        fun preferences() = launcher.catalog.value?.preferences
        runBlocking { launcher.setHidesButtons(true) }
        launcher.setButtonsHidden(true)
        compose.waitUntil(TIMEOUT) { preferences()?.buttonsHidden == true }
        assertEquals(true, preferences()?.hidesButtons)
        launcher.setButtonsHidden(false)
        compose.waitUntil(TIMEOUT) { preferences()?.buttonsHidden == false }
        assertEquals(false, preferences()?.hidesButtons)
    }

    /** The introduction would cover the screens if it was still on when they open. */
    private fun skipIntroduction() {
        runBlocking {
            RuntimeEnvironment.getApplication().preferences.updateData {
                it.copy(introduced = true)
            }
        }
    }

    /** What was last handed to the system to be sent. */
    private inline fun <reified T : Activity> assertOpened() {
        val next = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(T::class.java.name, next?.component?.className)
    }

    private fun sharedText(): String? {
        val chooser = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        return chooser
            .getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            ?.getStringExtra(Intent.EXTRA_TEXT)
    }

    private fun settings(page: SettingsPage) =
        SettingsActivity.intent(RuntimeEnvironment.getApplication(), page)

    private fun install(vararg labels: String) {
        val context = RuntimeEnvironment.getApplication()
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        for (label in labels) {
            shadowOf(launcherApps).addActivity(Process.myUserHandle(), launcherActivity(label))
        }
        shadowOf(launcherApps).notifyPackageAdded("com.example")
    }

    private val launcher
        get() = (RuntimeEnvironment.getApplication() as GrafemaApplication).launcher

    private fun favorites() = launcher.catalog.value?.favorites?.map(App::name)

    private companion object {
        const val TIMEOUT = 10_000L
    }

    /** The number next to it has the same name. */
    private fun isSliderFor(title: String) = hasContentDescription(title) and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
}
