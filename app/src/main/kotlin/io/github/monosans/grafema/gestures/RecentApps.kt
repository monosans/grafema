package io.github.monosans.grafema.gestures

/**
 * The apps that have been in front, to switch between them. As in Android, the order stays as it is
 * while the user goes from one app to the next, until [now], in milliseconds, is [SETTLED] later.
 */
class RecentApps(private val now: () -> Long) {
    /** Packages, the latest first. */
    private val apps = mutableListOf<String>()

    /** Which of them is in front, or [HOME]. */
    private var place = HOME
    private var switchedAt = -SETTLED

    fun onHome() {
        settle()
        place = HOME
    }

    fun onFront(app: String) {
        // The one the user has just switched to.
        if (isSwitching && app == apps.getOrNull(place)) return
        settle()
        apps.remove(app)
        apps.add(0, app)
        if (apps.size > MOST) apps.removeAt(MOST)
        place = 0
    }

    /** The app that was in front before the current one, or if [back], the one after it. */
    fun switch(back: Boolean): String? {
        if (!isSwitching) settle()
        val next = place + if (back) -1 else 1
        val app = apps.getOrNull(next) ?: return null
        place = next
        switchedAt = now()
        return app
    }

    fun forget(app: String) {
        val index = apps.indexOf(app)
        if (index < 0) return
        apps.removeAt(index)
        if (index <= place) place--
    }

    fun clear() {
        apps.clear()
        place = HOME
    }

    private val isSwitching get() = now() - switchedAt < SETTLED

    private fun settle() {
        if (place <= 0) return
        apps.add(0, apps.removeAt(place))
        place = 0
    }

    companion object {
        const val SETTLED = 5000L
        private const val HOME = -1
        private const val MOST = 20
    }
}
