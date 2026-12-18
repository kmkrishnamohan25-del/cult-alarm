package app.cultalarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.util.Calendar

object AlarmScheduler {

    data class Result(val scheduled: List<ClassAlarm>, val exactAllowed: Boolean, val calendarAllowed: Boolean)

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /** Reads the calendar and replaces every class alarm. Safe to call as often as you like. */
    @Synchronized
    fun rescan(context: Context): Result {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java)

        // Cancel what was set last time, so moved or deleted classes don't ring.
        val previous = Prefs.loadScheduled(app)
        for (old in previous) {
            PendingIntent.getBroadcast(
                app, 0, classIntent(app, old),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let {
                am.cancel(it)
                it.cancel()
            }
        }

        val exactAllowed = canScheduleExact(app)
        val classes = CalendarScanner.findClasses(app)
        val scheduled = if (exactAllowed) {
            classes.onEach { c ->
                val pi = PendingIntent.getBroadcast(
                    app, 0, classIntent(app, c),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setAlarmClock(app, am, c.alarmAt, pi)
            }
        } else {
            emptyList()
        }

        Prefs.saveScheduled(app, scheduled)
        Prefs.setLastCheck(app, System.currentTimeMillis())
        ScheduleNotifier.update(app, previous, scheduled)
        scheduleNextRescan(app, am)
        return Result(scheduled, exactAllowed, CalendarScanner.hasPermission(app))
    }

    /** A single alarm outside the calendar: used for snooze and for the test button. */
    fun scheduleOneOff(context: Context, info: AlarmInfo, at: Long, tag: String): Boolean {
        val app = context.applicationContext
        if (!canScheduleExact(app)) return false
        val am = app.getSystemService(AlarmManager::class.java)
        val intent = info.writeTo(
            Intent(app, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_RING)
                .setData(Uri.parse("cultalarm://$tag/${info.classStart}"))
        )
        val pi = PendingIntent.getBroadcast(
            app, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarmClock(app, am, at, pi)
        return true
    }

    private fun classIntent(context: Context, c: ClassAlarm): Intent =
        c.info.writeTo(
            Intent(context, AlarmReceiver::class.java)
                .setAction(AlarmReceiver.ACTION_RING)
                // The data URI makes each class's PendingIntent distinct.
                .setData(Uri.parse("cultalarm://class/${c.eventId}/${c.classStart}"))
        )

    @SuppressLint("ScheduleExactAlarm", "MissingPermission")
    private fun setAlarmClock(context: Context, am: AlarmManager, at: Long, operation: PendingIntent) {
        val show = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        // setAlarmClock rings on time even in Doze and shows the alarm icon in the status bar.
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), operation)
    }

    /** Next calendar check: 10 PM daily, and at least every few hours in between. */
    private fun scheduleNextRescan(context: Context, am: AlarmManager) {
        val now = System.currentTimeMillis()
        val daily = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, Prefs.DAILY_CHECK_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        val next = minOf(daily, now + Prefs.RECHECK_EVERY_HOURS * 3_600_000L)
        val pi = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_RESCAN),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
    }
}
