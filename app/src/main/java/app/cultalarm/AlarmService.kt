package app.cultalarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/** Plays the alarm sound on the alarm stream, loops it and vibrates until stopped. */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var savedAlarmVolume: Int? = null
    private var focusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var current: AlarmInfo? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopAlarm() }

    private val alarmAudio: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopAlarm()
            ACTION_SNOOZE -> {
                val info = current ?: AlarmInfo.readFrom(intent)
                AlarmScheduler.scheduleOneOff(
                    this, info,
                    System.currentTimeMillis() + Prefs.SNOOZE_MINUTES * 60_000L,
                    "snooze"
                )
                stopAlarm()
            }
            else -> startAlarm(AlarmInfo.readFrom(intent))
        }
        return START_NOT_STICKY
    }

    private fun startAlarm(info: AlarmInfo) {
        current = info
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(info),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        )
        if (player == null) {
            acquireWakeLock()
            playSound()
            vibrate()
        }
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, Prefs.AUTO_STOP_MINUTES * 60_000L)
    }

    private fun playSound() {
        val settings = Prefs.load(this)
        val audio = getSystemService(AudioManager::class.java)

        if (settings.maxVolume) {
            try {
                savedAlarmVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
                audio.setStreamVolume(
                    AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0
                )
            } catch (e: SecurityException) {
                savedAlarmVolume = null
            }
        }

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAudio)
            .build()
        audio.requestAudioFocus(request)
        focusRequest = request

        val candidates = listOfNotNull(
            settings.soundUri,
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in candidates) {
            player = startPlayer(uri)
            if (player != null) break
        }
    }

    private fun startPlayer(uri: Uri): MediaPlayer? {
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(alarmAudio)
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp.start()
            mp
        } catch (e: Exception) {
            mp.release()
            null
        }
    }

    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        if (!v.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 900, 500), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, alarmAudio)
        }
        vibrator = v
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CultAlarm:ringing").apply {
            acquire((Prefs.AUTO_STOP_MINUTES + 1) * 60_000L)
        }
    }

    private fun releaseEverything() {
        handler.removeCallbacks(autoStop)
        player?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        val audio = getSystemService(AudioManager::class.java)
        savedAlarmVolume?.let {
            try {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
            } catch (_: SecurityException) {
            }
        }
        savedAlarmVolume = null
        focusRequest?.let { audio.abandonAudioFocusRequest(it) }
        focusRequest = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun stopAlarm() {
        releaseEverything()
        current = null
        sendBroadcast(Intent(ACTION_ALARM_DONE).setPackage(packageName))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseEverything()
        super.onDestroy()
    }

    private fun buildNotification(info: AlarmInfo): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Class alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Rings before your Cult classes"
                    setSound(null, null) // The service plays the sound itself, on the alarm stream.
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }

        val screen = PendingIntent.getActivity(
            this, 1, AlarmActivity.intent(this, info),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2, Intent(this, AlarmService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val snooze = PendingIntent.getService(
            this, 3, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE),
            PendingIntent.FLAG_IMMUTABLE
        )
        val heading = if (info.classStart > 0) {
            "Class at ${TimeText.time(this, info.classStart)}"
        } else {
            "Class alarm"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(heading)
            .setContentText(listOf(info.title, info.location).filter { it.isNotBlank() }.joinToString(" · "))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(screen, true)
            .setContentIntent(screen)
            .addAction(0, "Snooze ${Prefs.SNOOZE_MINUTES} min", snooze)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        const val ACTION_START = "app.cultalarm.START"
        const val ACTION_STOP = "app.cultalarm.STOP"
        const val ACTION_SNOOZE = "app.cultalarm.SNOOZE"
        const val ACTION_ALARM_DONE = "app.cultalarm.ALARM_DONE"
        private const val CHANNEL_ID = "class_alarms"
        private const val NOTIFICATION_ID = 55
    }
}
