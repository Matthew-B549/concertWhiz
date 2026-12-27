package com.concertwhiz.app.core.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.concertwhiz.app.MainActivity
import com.concertwhiz.app.R
import com.concertwhiz.app.domain.model.ConcertEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TourNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val CHANNEL_ID = "favorite_artist_tour_alerts"
        private const val CHANNEL_NAME = "Favorite Artist Tour Alerts"
        private const val CHANNEL_DESCRIPTION =
            "Notifies you when a favorited artist has an upcoming tour or show near you."
        private const val GROUP_KEY_TOUR_ALERTS = "com.concertwhiz.app.TOUR_ALERTS"
        private const val SUMMARY_NOTIFICATION_ID = 4100
        private const val TEST_NOTIFICATION_ID = 4199
        private const val MAX_INDIVIDUAL_NOTIFICATIONS = 5
    }

    private val displayDateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = CHANNEL_DESCRIPTION
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostNotifications(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    @SuppressLint("MissingPermission")
    fun showTourAlerts(events: List<ConcertEvent>): Int {
        if (events.isEmpty() || !canPostNotifications()) return 0
        ensureChannel()

        val manager = NotificationManagerCompat.from(context)
        val openAppIntent = createOpenAppPendingIntent()

        if (events.size == 1) {
            val event = events.first()
            val formattedDate = formatDate(event.localDate)
            val title = "${event.artistName} is coming to ${event.city}!"
            val subtitle = "${event.venueName} · $formattedDate"
            val details = buildString {
                append("${event.eventName}\n${event.venueName}, ${event.city}")
                if (event.stateOrCountry.isNotBlank()) append(", ${event.stateOrCountry}")
                append("\nDate: $formattedDate")
                event.priceInfo?.formattedSummary()?.let { append("\n$it") }
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_tour)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setStyle(NotificationCompat.BigTextStyle().bigText(details))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent)
                .build()

            manager.notify(notificationIdFor(event.id), notification)
            return 1
        }

        val displayedEvents = events.take(MAX_INDIVIDUAL_NOTIFICATIONS)
        displayedEvents.forEach { event ->
            val formattedDate = formatDate(event.localDate)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_tour)
                .setContentTitle("${event.artistName} · Upcoming Tour")
                .setContentText("${event.venueName}, ${event.city} on $formattedDate")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setGroup(GROUP_KEY_TOUR_ALERTS)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent)
                .build()

            manager.notify(notificationIdFor(event.id), notification)
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle("${events.size} upcoming favorite artist shows")
        displayedEvents.forEach { event ->
            inboxStyle.addLine("${event.artistName} — ${event.city} (${formatDate(event.localDate)})")
        }
        if (events.size > MAX_INDIVIDUAL_NOTIFICATIONS) {
            inboxStyle.setSummaryText("+${events.size - MAX_INDIVIDUAL_NOTIFICATIONS} more shows")
        }

        val summaryNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_tour)
            .setContentTitle("${events.size} favorite artists have upcoming tours!")
            .setContentText(events.take(3).joinToString(", ") { it.artistName })
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(GROUP_KEY_TOUR_ALERTS)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        manager.notify(SUMMARY_NOTIFICATION_ID, summaryNotification)
        return events.size
    }

    @SuppressLint("MissingPermission")
    fun sendTestNotification(): Boolean {
        if (!canPostNotifications()) return false
        ensureChannel()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_tour)
            .setContentTitle("Tour alerts are ready!")
            .setContentText("You'll be notified here when a favorited artist announces an upcoming tour.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Tour alert notifications are configured. Once a concert API key is added, Concert Whiz will automatically notify you when your favorited artists have upcoming shows near you."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppPendingIntent())
            .build()

        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        return true
    }

    private fun createOpenAppPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notificationIdFor(eventId: String): Int =
        4200 + (eventId.hashCode() and 0x7FFF)

    private fun formatDate(rawDate: String): String {
        val trimmed = rawDate.trim()
        return try {
            LocalDate.parse(trimmed.take(10)).format(displayDateFormatter)
        } catch (_: DateTimeParseException) {
            trimmed.ifBlank { "Upcoming" }
        }
    }
}
