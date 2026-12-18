package app.cultalarm

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.core.content.ContextCompat

/** Full-screen ringing screen, shown over the lock screen. */
class AlarmActivity : Activity() {

    private val doneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_alarm)

        findViewById<Button>(R.id.btnStop).setOnClickListener { send(AlarmService.ACTION_STOP) }
        findViewById<Button>(R.id.btnSnooze).apply {
            text = "Snooze ${Prefs.SNOOZE_MINUTES} min"
            setOnClickListener { send(AlarmService.ACTION_SNOOZE) }
        }
        ContextCompat.registerReceiver(
            this, doneReceiver, IntentFilter(AlarmService.ACTION_ALARM_DONE), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        show(AlarmInfo.readFrom(intent))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show(AlarmInfo.readFrom(intent))
    }

    private fun show(info: AlarmInfo) {
        findViewById<TextView>(R.id.txtTime).text =
            if (info.classStart > 0) TimeText.time(this, info.classStart) else ""
        findViewById<TextView>(R.id.txtTitle).text = info.title
        findViewById<TextView>(R.id.txtLocation).text = info.location
    }

    private fun send(action: String) {
        startService(Intent(this, AlarmService::class.java).setAction(action))
        finish()
    }

    override fun onDestroy() {
        unregisterReceiver(doneReceiver)
        super.onDestroy()
    }

    companion object {
        fun intent(context: Context, info: AlarmInfo): Intent =
            info.writeTo(
                Intent(context, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            )
    }
}
