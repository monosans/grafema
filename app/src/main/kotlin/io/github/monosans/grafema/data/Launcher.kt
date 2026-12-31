package io.github.monosans.grafema.data

import android.content.Context
import android.net.Uri
import io.github.monosans.grafema.BuildConfig
import io.github.monosans.grafema.gestures.GestureLink
import io.github.monosans.grafema.gestures.areGesturesOn
import io.github.monosans.grafema.gestures.awaitRight
import io.github.monosans.grafema.gestures.awaitRunning
import io.github.monosans.grafema.gestures.canPauseGestures
import io.github.monosans.grafema.gestures.canWriteSettings
import io.github.monosans.grafema.gestures.pauseGestures
import io.github.monosans.grafema.gestures.resumeGestures
import io.github.monosans.grafema.gestures.switchButtons
import io.github.monosans.grafema.gestures.turnOnGestures
import io.github.monosans.grafema.letters.LetterIndex
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The state behind every screen. It lives as long as the process. */
class Launcher(private val context: Context) {
    val widgets by lazy { Widgets(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Building an alphabet is slow, and it stays the same through most changes. */
    private val indexes = ConcurrentHashMap<Locale, LetterIndex>()
    private var lastIcons: Icons? = null

    /** Those last read. Every change is made to the settings as they are [Preferences.following] them. */
    @Volatile
    private var installedApps = emptyList<InstalledApp>()

    /** Asks to read again what only the default home screen gets: the shortcuts, the private space. */
    private val refresh = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val crashes = Crashes(context)

    /** The connection to the gestures of phones that have none of their own for this app. */
    val gestures = GestureLink()

    /** Has one attempt to bring them back wait for the other. */
    private val switching = Mutex()

    private val notifiedApps = MutableStateFlow(emptySet<AppOwner>())

    /** The apps that have notifications, if the user lets the launcher know. */
    val notified: StateFlow<Set<AppOwner>> = notifiedApps

    fun setNotified(apps: Set<AppOwner>) {
        notifiedApps.value = apps
    }

    private val systemColors = MutableStateFlow(SystemColors.of(context))

    private val screen = MutableStateFlow(Screen.of(context))

    /** Null until the apps are read for the first time. */
    val catalog: StateFlow<Catalog?> =
        combine(
            installedApps(context),
            pinnedShortcuts(context, refresh),
            privateSpace(context, refresh),
            context.preferences.data,
            combine(systemColors, screen, ::Pair)
        ) { installed, shortcuts, privateSpace, saved, (colors, screen) ->
            installedApps = installed.apps
            val preferences = saved.following(installed.apps)
            if (preferences != saved) edit { it }
            buildCatalog(
                installed = installed.apps + shortcuts,
                privateSpace = privateSpace,
                preferences = preferences,
                systemLocales = systemLocales(),
                iconPacks = installed.iconPacks,
                icons = iconsOf(preferences, colors, screen),
                indexOf = { indexes.getOrPut(it) { LetterIndex(it) } }
            )
        }.stateIn(scope, SharingStarted.Eagerly, null)

    init {
        scope.launch {
            catalog.filterNotNull().collectLatest { it.icons.loadAll(it.apps) }
        }
        scope.launch {
            val first = catalog.filterNotNull().first()
            if (!first.preferences.isNew) return@launch
            val apps = context.everydayApps(first.apps).map(App::key)
            save { if (it.isNew) it.copy(favorites = apps, furnished = true) else it }
        }
        bringGesturesBack(isHome = false)
    }

    /** Built when the search is first opened. Reading the translated names takes a while. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val searchIndex: StateFlow<SearchIndex?> =
        catalog
            .filterNotNull()
            .map { it.apps }
            .transformLatest { apps ->
                emit(SearchIndex(apps, otherNames))
                val locales = (systemLocales() + Locale.ENGLISH).distinct()
                otherNames = readOtherNames(apps, locales)
                otherLocales = locales
                emit(SearchIndex(apps, otherNames))
            }.stateIn(scope, SharingStarted.Lazily, null)

    /** By [Installed.iconKey], which an update of the app changes. */
    private var otherNames = emptyMap<Any, Set<String>>()
    private var otherLocales = emptyList<Locale>()

    private suspend fun readOtherNames(
        apps: List<App>,
        locales: List<Locale>
    ): Map<Any, Set<String>> = withContext(Dispatchers.IO) {
        val known = if (locales == otherLocales) otherNames else emptyMap()
        apps.map(App::installed).associate {
            ensureActive()
            it.iconKey to (known[it.iconKey] ?: it.namesIn(context, locales))
        }
    }

    /**
     * The system changes the configuration along with the wallpaper colors, the dark theme and the
     * display size, and when a foldable opens.
     */
    fun onConfigurationChanged() {
        systemColors.value = SystemColors.of(context)
        screen.value = Screen.of(context)
    }

    /** Whether this is the default home screen, which decides about [refresh], may have changed. */
    fun onHomeShown() {
        onShortcutsChanged()
        bringGesturesBack(isHome = true)
    }

    /**
     * After the phone has ended the launcher, and on the home screen also after an app that is open
     * without them.
     */
    private fun bringGesturesBack(isHome: Boolean) {
        val isPaused = catalog.value?.preferences?.gesturesPaused ?: true
        if (!isPaused && (gestures.isRunning.value || !context.areGesturesOn)) return
        scope.launch {
            switching.withLock {
                if (areGesturesPaused()) {
                    if (!isHome || !context.resumeGestures()) return@launch
                    save { it.copy(gesturesPaused = false) }
                }
                if (!context.areGesturesOn || gestures.awaitRunning()) return@launch
                // The user may have turned them off in the meantime.
                if (context.awaitRight() && context.areGesturesOn) restartGestures()
            }
        }
    }

    /**
     * Turns the gestures on or gets them to work again, even if the caller is gone by then. Returns
     * whether they are on.
     */
    suspend fun turnOnGestures(): Boolean =
        scope.async { switching.withLock { restartGestures() } }.await()

    private suspend fun restartGestures(): Boolean {
        val wereWanted = context.areGesturesOn || areGesturesPaused()
        // Saved first, in case the phone ends the launcher while they are off.
        if (!save { it.copy(gesturesPaused = true) }) return false
        val areOn = context.turnOnGestures(gestures)
        val arePaused = wereWanted && !context.areGesturesOn
        save { it.copy(gesturesPaused = arePaused) }
        return areOn
    }

    private suspend fun areGesturesPaused() = context.preferences.data.first().gesturesPaused

    /** The system tells of a new shortcut only sometimes. */
    fun onShortcutsChanged() {
        refresh.tryEmit(Unit)
    }

    /** Whether the gestures can go off for an app, which then needs the buttons to be there. */
    val canPauseGestures: Boolean
        get() {
            val preferences = catalog.value?.preferences ?: return false
            val hasButtonsThen = preferences.hidesButtons || !preferences.buttonsHidden
            return hasButtonsThen && context.canPauseGestures
        }

    /** Calls [open], which opens [app], after turning the gestures off if the user wants it so. */
    fun prepareFor(app: App, open: () -> Unit) {
        val isWithout = catalog.value?.preferences?.withoutGestures.orEmpty().contains(app.key)
        if (!isWithout || !canPauseGestures) return open()
        scope.launch(Dispatchers.Main) {
            pause()
            open()
        }
    }

    /** Turns the gestures off until the home screen shows again. */
    fun pauseGestures() {
        scope.launch { pause() }
    }

    private suspend fun pause() = switching.withLock {
        // Saved first, in case the app takes all the memory.
        if (save { it.copy(gesturesPaused = true) }) context.pauseGestures(gestures)
    }

    fun setTheme(theme: Theme) = edit { it.copy(theme = theme) }

    fun setPalette(palette: Palette) = edit { it.copy(palette = palette) }

    fun setHue(hue: Int) = edit { it.copy(hue = hue) }

    fun setIconShape(shape: IconShape) = edit { it.copy(iconShape = shape) }

    fun setIcon(size: Int?) = edit { it.copy(icon = size) }

    fun setBlack(enabled: Boolean) = edit { it.copy(black = enabled) }

    fun setLanguage(language: String?) = edit { it.copy(language = language) }

    fun setEveryWord(enabled: Boolean) = edit { it.copy(everyWord = enabled) }

    fun setIconSource(source: String, isUsed: Boolean) = edit { it.withIconSource(source, isUsed) }

    /** Puts [one] in the place of [other], and [other] in the place of [one]. */
    fun swapIconSources(one: String, other: String) = edit { it.withSwappedIconSources(one, other) }

    fun setSecondLanguage(language: String?) = edit { it.copy(secondLanguage = language) }

    fun setRails(sides: Set<RailSide>) = edit { it.copy(rails = sides) }

    /** For one way of holding the device. */
    fun setFit(isSideways: Boolean, change: Fit.() -> Fit) =
        edit { it.withFit(isSideways, it.fitOn(isSideways).change()) }

    fun setPrivateSpace(enabled: Boolean) = edit { it.copy(privateSpace = enabled) }

    fun setRotate(enabled: Boolean) = edit { it.copy(rotate = enabled) }

    fun setGrid(enabled: Boolean) = edit { it.copy(grid = enabled) }

    fun setPlace(place: Place) = edit { it.copy(place = place) }

    fun setTopPlace(place: Place) = edit { it.copy(topPlace = place) }

    fun setGridNames(shown: Boolean) = edit { it.copy(gridNames = shown) }

    fun setListLayout(layout: ListLayoutChoice) = edit { it.copy(listLayout = layout) }

    fun setListSide(side: RailSide) = edit { it.copy(listSide = side) }

    fun setPreviewSize(size: Int) = edit { it.copy(previewSize = size) }

    fun setClock(change: Clock.() -> Clock) = edit { it.copy(clock = it.clock.change()) }

    fun setFavorite(key: String, favorite: Boolean) = edit { it.withFavorite(key, favorite) }

    /** Takes something that is on the home screen off the list, or puts it back. */
    fun setListed(key: String, listed: Boolean) = edit {
        it.copy(onlyOnHome = if (listed) it.onlyOnHome - key else it.onlyOnHome + key)
    }

    fun setPlacement(key: String, placement: Placement) = edit { it.withPlacement(key, placement) }

    /**
     * Puts the apps with these [keys] in this order.
     *
     * @param added The key of the one that is new to the home screen, if any.
     */
    fun arrangeFavorites(keys: List<String>, added: String? = null) = edit {
        it.withArrangedFavorites(keys, added)
    }

    fun removeShortcut(app: App, shortcut: PinnedShortcut) {
        context.unpin(shortcut)
        edit {
            it.copy(
                favorites = it.favorites - app.key,
                onlyOnHome = it.onlyOnHome - app.key,
                folders = it.folders.map { folder -> folder.copy(apps = folder.apps - app.key) },
                customizations = it.customizations - app.key
            )
        }
        onShortcutsChanged()
    }

    /** Puts the widget with this [id] on the home screen or the page beside it. */
    fun addWidget(id: Int, isAside: Boolean = false) {
        val (columns, rows) = widgets.sizesOf(id) ?: return
        val height = WidgetSizes.heightOf(rows.initial)
        val widget = Widget(id, height, columns.initial, isAside = isAside)
        edit { preferences ->
            preferences.copy(widgets = preferences.widgets.filter { it.id != id } + widget)
        }
    }

    fun removeWidget(widget: Widget) {
        widgets.host.deleteAppWidgetId(widget.id)
        edit { preferences ->
            preferences.copy(widgets = preferences.widgets.filter { it.id != widget.id })
        }
    }

    fun changeWidget(widget: Widget, change: Widget.() -> Widget) = edit { preferences ->
        val changed = preferences.widgets.map { if (it.id == widget.id) it.change() else it }
        preferences.copy(widgets = changed)
    }

    /** Takes [widget] from the home screen to the page beside it or back. It comes last there. */
    fun setAside(widget: Widget, isAside: Boolean) = edit { preferences ->
        val (moved, others) = preferences.widgets.partition { it.id == widget.id }
        preferences.copy(widgets = others + moved.map { it.copy(isAside = isAside) })
    }

    fun arrangeWidgets(widgets: List<Widget>, isLow: Boolean) =
        edit { it.withArrangedWidgets(widgets, isLow) }

    /** Puts [widget] in the place of [other], and [other] in the place of [widget]. */
    fun swapWidgets(widget: Widget, other: Widget) =
        edit { it.withSwappedWidgets(widget.id, other.id) }

    /** Android takes the widgets away along with their apps. */
    fun forgetGoneWidgets() {
        scope.launch {
            val known = widgets.host.appWidgetIds.toSet()
            save { preferences ->
                preferences.copy(widgets = preferences.widgets.filter { it.id in known })
            }
        }
    }

    /** Deletes what is left of the widgets that never made it to the home screen. */
    fun cleanUpWidgets() {
        scope.launch { widgets.deleteAllBut(context.preferences.data.first().widgets) }
    }

    /** Android has given the widgets from the last phone new numbers here: [ids] by the old ones. */
    suspend fun renumberWidgets(ids: Map<Int, Int>) {
        save { it.copy(widgets = it.widgets.renumbered(ids)) }
    }

    /** Takes [app] off every screen but the one with the hidden apps. */
    fun setHidden(app: App, hidden: Boolean) = edit {
        it.copy(hidden = if (hidden) it.hidden + app.key else it.hidden - app.key)
    }

    fun customize(key: String, customization: Customization) = edit {
        // A folder has no other name to go back to.
        val folder = it.folders.find { folder -> folder.key == key }
        val change = if (folder == null) customization else customization.copy(name = null)
        val customizations =
            if (change == Customization()) {
                it.customizations - key
            } else {
                it.customizations + (key to change)
            }
        val name = customization.name ?: folder?.name
        it
            .copy(customizations = customizations)
            .withFolder(key) { copy(name = name ?: this.name) }
    }

    /** The new folder shows only where the user is, on the home screen in the place of [app]. */
    fun createFolder(name: String, app: App, isOnHome: Boolean): Folder {
        val folder = newFolder(name, app)
        edit {
            val created = it.copy(folders = it.folders + folder)
            if (!isOnHome) return@edit created
            val favorites =
                it.favorites.flatMap { key ->
                    if (key == app.key) listOf(folder.key, key) else listOf(key)
                }
            created.copy(favorites = favorites).withPlacement(folder.key, Placement.HOME)
        }
        return folder
    }

    fun setInFolder(folder: Folder, app: App, isIn: Boolean) = edit {
        it.withFolder(folder.key) {
            copy(apps = if (isIn) apps + app.key else apps - app.key, kept = kept - app.key)
        }
    }

    fun setExclusive(folder: Folder, exclusive: Boolean) = edit {
        it.withFolder(folder.key) { copy(isExclusive = exclusive) }
    }

    /** What is in the folder stays on the phone. */
    fun deleteFolder(folder: Folder) = edit {
        it.copy(
            folders = it.folders.filter { other -> other.key != folder.key },
            favorites = it.favorites - folder.key,
            onlyOnHome = it.onlyOnHome - folder.key,
            customizations = it.customizations - folder.key
        )
    }

    private fun Preferences.withFolder(key: String, change: Folder.() -> Folder): Preferences =
        copy(folders = folders.map { if (it.key == key) it.change() else it })

    /** Takes back everything chosen for the app with this [key] alone, even if it's gone. */
    fun resetApp(key: String) = edit {
        it.copy(
            customizations = it.customizations - key,
            withoutGestures = it.withoutGestures - key
        )
    }

    /** Takes back everything chosen for single apps. */
    fun resetApps() = edit {
        it.copy(customizations = emptyMap(), withoutGestures = emptySet())
    }

    fun setButtonsHidden(hidden: Boolean) = edit {
        it.copy(buttonsHidden = hidden, hidesButtons = it.hidesButtons && hidden)
    }

    /**
     * Has the buttons stay hidden or brings them back, even if the caller doesn't wait for it.
     * Returns what the phone has against it, if anything.
     */
    suspend fun setHidesButtons(enabled: Boolean): String? = scope.async {
        // Saved first, as the service goes by it.
        saveHidesButtons(enabled)
        if (!context.canWriteSettings) return@async null
        withContext(Dispatchers.IO) { context.switchButtons(enabled) }
            ?.also { saveHidesButtons(!enabled) }
    }.await()

    private suspend fun saveHidesButtons(enabled: Boolean) = save {
        it.copy(hidesButtons = enabled, buttonsHidden = enabled && it.buttonsHidden)
    }

    fun setEdge(width: Int?) = edit { it.copy(edge = width) }

    fun setGestureLine(shown: Boolean) = edit { it.copy(gestureLine = shown) }

    fun setAsksInFullScreen(asks: Boolean) = edit { it.copy(asksInFullScreen = asks) }

    fun setSwitchesApps(switches: Boolean) = edit { it.copy(switchesApps = switches) }

    fun setWithoutGestures(app: App, without: Boolean) = edit {
        it.copy(
            withoutGestures =
                if (without) it.withoutGestures + app.key else it.withoutGestures - app.key
        )
    }

    /** The letters stay those the user has seen, whether chosen or not. */
    fun setIntroduced(introduced: Boolean) {
        val alphabet = catalog.value?.alphabet?.toLanguageTag()
        edit {
            it.copy(
                introduced = introduced,
                language = it.language ?: alphabet,
                seenVersion = seenBy(it)
            )
        }
    }

    /** The user has seen what is new up to this version. */
    fun setNewsSeen() = edit { it.copy(seenVersion = BuildConfig.VERSION_CODE) }

    suspend fun export(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        context.writeText(uri, backupOf(context.preferences.data.first()))
    }

    /** Takes over the settings from a file. */
    suspend fun import(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val imported = context.read(uri, ::preferencesFrom) ?: return@withContext false
        save {
            imported.withStateOf(it).copy(introduced = true, seenVersion = seenBy(it))
        }
    }

    /** To a new user nothing is news, unlike to one who has been here before there were any. */
    private fun seenBy(user: Preferences): Int = user.seenVersion
        ?: if (user.introduced) LAST_WITHOUT_NEWS else BuildConfig.VERSION_CODE

    private fun edit(change: (Preferences) -> Preferences) {
        // Starts at once, so that changes are saved in the order they are made.
        scope.launch(start = CoroutineStart.UNDISPATCHED) { save(change) }
    }

    /** Whether there was space for the change. Without it the settings stay as they are. */
    private suspend fun save(change: (Preferences) -> Preferences): Boolean = try {
        context.preferences.updateData { change(it.following(installedApps)) }
        true
    } catch (_: IOException) {
        false
    }

    private fun iconsOf(preferences: Preferences, colors: SystemColors, screen: Screen): Icons {
        val sources = preferences.iconSources
        val style =
            IconStyle(
                sources = sources,
                colors = if (THEMED_ICONS in sources) colors.iconColors(preferences) else null,
                shape = preferences.iconShape,
                size = preferences.iconOn(screen.isTablet),
                density = screen.density
            )
        return lastIcons?.takeIf { it.isCurrent(style) }
            ?: Icons(context, style, notified).also { lastIcons = it }
    }

    private fun systemLocales(): List<Locale> {
        val locales = context.systemLocales
        return List(locales.size(), locales::get)
    }
}

/** @property density In dots per inch. */
private data class Screen(val isTablet: Boolean, val density: Int) {
    companion object {
        fun of(context: Context): Screen =
            context.resources.configuration.run { Screen(isTablet, densityDpi) }
    }
}

private val Preferences.isNew: Boolean
    get() = !furnished && !introduced && favorites.isEmpty()
