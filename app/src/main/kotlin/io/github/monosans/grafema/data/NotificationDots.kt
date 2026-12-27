package io.github.monosans.grafema.data

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import io.github.monosans.grafema.GrafemaApplication

/** An app of one profile. */
data class AppOwner(val packageName: String, val user: UserHandle)

/**
 * Tells the launcher which apps have notifications. It looks at who sent them, never at what they
 * say, and keeps nothing.
 */
class NotificationDots : NotificationListenerService() {
    private val owners = mutableMapOf<String, AppOwner>()

    override fun onListenerConnected() {
        owners.clear()
        activeNotifications?.forEach(::add)
        publish(currentRanking)
    }

    override fun onNotificationPosted(notification: StatusBarNotification, ranking: RankingMap) {
        add(notification)
        publish(ranking)
    }

    override fun onNotificationRemoved(notification: StatusBarNotification, ranking: RankingMap) {
        owners -= notification.key
        publish(ranking)
    }

    override fun onNotificationRankingUpdate(ranking: RankingMap) = publish(ranking)

    override fun onListenerDisconnected() {
        owners.clear()
        publish(null)
    }

    private fun add(notification: StatusBarNotification) {
        val isSummary = notification.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        if (notification.isOngoing || isSummary) {
            owners -= notification.key
        } else {
            owners[notification.key] = AppOwner(notification.packageName, notification.user)
        }
    }

    /** Leaves out the apps whose dots are turned off in the system. */
    private fun publish(rankings: RankingMap?) {
        val ranking = Ranking()
        val notified =
            owners
                .filterKeys { rankings?.getRanking(it, ranking) == true && ranking.canShowBadge() }
                .values
                .toSet()
        (application as GrafemaApplication).launcher.setNotified(notified)
    }

    companion object {
        fun component(context: Context) = ComponentName(context, NotificationDots::class.java)

        /** The user gives the access in the system settings. */
        fun isAllowed(context: Context): Boolean = context
            .getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(component(context))
    }
}
