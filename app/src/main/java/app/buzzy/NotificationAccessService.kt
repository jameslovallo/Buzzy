package app.buzzy

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotificationAccessService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var preferences: BuzzyPreferences
    private val lastPostedTime = LinkedHashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        preferences = BuzzyPreferences(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (sbn.packageName == packageName ||
            notification.flags and Notification.FLAG_ONGOING_EVENT != 0 ||
            notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
            !isNewPost(sbn)
        ) {
            return
        }

        val extras = notification.extras ?: return
        val sender = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(notification)
            ?.messages
            ?.asReversed()
            ?.firstNotNullOfOrNull { message ->
                message.person?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val appLabel = applicationLabel(sbn.packageName)
        serviceScope.launch {
            preferences.recordNotification(sbn.packageName, appLabel, sender)
            val pattern = preferences.snapshot.first().resolvePattern(sbn.packageName, sender)
            if (pattern != PatternId.OFF) PatternPlayer.play(pattern)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(android.content.ComponentName(this, NotificationAccessService::class.java))
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isNewPost(sbn: StatusBarNotification): Boolean = synchronized(lastPostedTime) {
        val previous = lastPostedTime.put(sbn.key, sbn.postTime)
        while (lastPostedTime.size > 128) {
            lastPostedTime.remove(lastPostedTime.keys.first())
        }
        previous != sbn.postTime
    }

    private fun applicationLabel(sourcePackage: String): String = runCatching {
        val appInfo = packageManager.getApplicationInfo(sourcePackage, 0)
        packageManager.getApplicationLabel(appInfo).toString()
    }.getOrElse {
        sourcePackage.substringAfterLast('.')
    }
}