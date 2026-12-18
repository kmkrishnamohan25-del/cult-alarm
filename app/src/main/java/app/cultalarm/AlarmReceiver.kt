package app.cultalarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RING -> {
                val service = Intent(context, AlarmService::class.java)
                    .setAction(AlarmService.ACTION_START)
                    .putExtras(intent)
                ContextCompat.startForegroundService(context, service)
            }
            ACTION_RESCAN -> runInBackground { AlarmScheduler.rescan(context) }
        }
    }

    private fun runInBackground(block: () -> Unit) {
        val pending = goAsync()
        Thread {
            try {
                block()
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_RING = "app.cultalarm.RING"
        const val ACTION_RESCAN = "app.cultalarm.RESCAN"
    }
}

/** Re-checks the calendar after a reboot, an app update, a clock change or a calendar edit. */
class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                AlarmScheduler.rescan(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
