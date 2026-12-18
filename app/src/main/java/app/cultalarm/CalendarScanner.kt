package app.cultalarm

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract

/** Reads upcoming events from every calendar synced to the phone and picks out Cult classes. */
object CalendarScanner {

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun findClasses(context: Context, now: Long = System.currentTimeMillis()): List<ClassAlarm> {
        if (!hasPermission(context)) return emptyList()
        val settings = Prefs.load(context)
        val leadMs = settings.leadMinutes * 60_000L
        val end = now + leadMs + Prefs.LOOKAHEAD_HOURS * 3_600_000L

        // Instances expands repeating events into their individual occurrences.
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now)
            ContentUris.appendId(it, end)
        }.build()

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.STATUS,
        )

        val found = mutableListOf<ClassAlarm>()
        context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")
            ?.use { c ->
                while (c.moveToNext()) {
                    val eventId = c.getLong(0)
                    val start = c.getLong(1)
                    val title = c.getString(2) ?: ""
                    val location = c.getString(3) ?: ""
                    val allDay = c.getInt(4) == 1
                    val selfStatus = if (c.isNull(5)) -1 else c.getInt(5)
                    val status = if (c.isNull(6)) -1 else c.getInt(6)

                    if (allDay) continue
                    if (selfStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                    if (status == CalendarContract.Events.STATUS_CANCELED) continue
                    if (!settings.matches(title, location)) continue

                    val alarmAt = start - leadMs
                    if (alarmAt <= now) continue
                    found += ClassAlarm(eventId, title, location, start, alarmAt)
                }
            }
        // The same class can appear in two calendars (for example an invite copy). Ring once.
        return found.distinctBy { "${it.classStart}|${it.title.trim().lowercase()}" }
    }
}
