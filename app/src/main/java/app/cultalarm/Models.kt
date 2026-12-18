package app.cultalarm

import android.content.Context
import android.content.Intent
import java.util.Date

/** One class found in the calendar, and when its alarm should ring. */
data class ClassAlarm(
    val eventId: Long,
    val title: String,
    val location: String,
    val classStart: Long,
    val alarmAt: Long,
) {
    val info: AlarmInfo get() = AlarmInfo(title, location, classStart)
}

/** What the ringing screen shows. It travels with the alarm intent. */
data class AlarmInfo(val title: String, val location: String, val classStart: Long) {

    fun writeTo(intent: Intent): Intent = intent
        .putExtra(EXTRA_TITLE, title)
        .putExtra(EXTRA_LOCATION, location)
        .putExtra(EXTRA_CLASS_START, classStart)

    companion object {
        private const val EXTRA_TITLE = "app.cultalarm.TITLE"
        private const val EXTRA_LOCATION = "app.cultalarm.LOCATION"
        private const val EXTRA_CLASS_START = "app.cultalarm.CLASS_START"

        fun readFrom(intent: Intent?): AlarmInfo = AlarmInfo(
            title = intent?.getStringExtra(EXTRA_TITLE) ?: "Cult class",
            location = intent?.getStringExtra(EXTRA_LOCATION) ?: "",
            classStart = intent?.getLongExtra(EXTRA_CLASS_START, 0L) ?: 0L,
        )
    }
}

object TimeText {
    fun time(context: Context, millis: Long): String =
        android.text.format.DateFormat.getTimeFormat(context).format(Date(millis))

    fun dayAndTime(context: Context, millis: Long): String =
        android.text.format.DateFormat.format("EEE d MMM", millis).toString() + ", " + time(context, millis)
}
