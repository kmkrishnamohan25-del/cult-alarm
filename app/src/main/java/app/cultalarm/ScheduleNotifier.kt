package app.cultalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.util.Calendar

/**
 * Tells you, with a quiet notification, what time your next class alarms will ring.
 * It posts when the list of alarms changes, and once each night at the 10 PM check.
 */
object ScheduleNotifier {

    private const val CHANNEL_ID = "alarm_schedule"
    private const val NOTIFICATION_ID = 56

    fun update(context: Context, previous: List<ClassAlarm>, scheduled: List<ClassAlarm>) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (scheduled.isEmpty()) {
            nm.cancel(NOTIFICATION_ID)
            return
        }
        val changed = previous.map(::key).toSet() != scheduled.map(::key).toSet()
        val nightly = isNightlyCheckDue(context)
        if (!changed && !nightly) return
        if (nightly) Prefs.setLastNightlySummary(context, today())
        if (!nm.areNotificationsEnabled()) return
        nm.notify(NOTIFICATION_ID, build(context, nm, scheduled))
    }

    /** One line per alarm, for the app's home screen too. */
    fun line(context: Context, c: ClassAlarm): String =
        "${TimeText.dayAndTime(context, c.alarmAt)}: ${c.title} at ${TimeText.time(context, c.classStart)}"

    private fun key(c: ClassAlarm) = "${c.eventId}|${c.classStart}|${c.alarmAt}"

    private fun today(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    private fun isNightlyCheckDue(context: Context): Boolean =
        Calendar.getInstance().get(Calendar.HOUR_OF_DAY) >= Prefs.DAILY_CHECK_HOUR &&
            Prefs.lastNightlySummary(context) != today()

    private fun build(context: Context, nm: NotificationManager, scheduled: List<ClassAlarm>): Notification {
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Alarm times", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows when your next class alarms will ring"
                }
            )
        }
        val next = scheduled.first()
        val open = PendingIntent.getActivity(
            context, 10, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("Alarm set for ${TimeText.time(context, next.alarmAt)}")
            .setContentText("${next.title} at ${TimeText.time(context, next.classStart)}")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
        if (scheduled.size > 1) {
            val style = NotificationCompat.InboxStyle()
                .setSummaryText("${scheduled.size} alarms set")
            scheduled.forEach { style.addLine(line(context, it)) }
            builder.setStyle(style)
        }
        return builder.build()
    }
}
