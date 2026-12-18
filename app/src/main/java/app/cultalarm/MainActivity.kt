package app.cultalarm

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.IntentCompat

class MainActivity : Activity() {

    private lateinit var setupStatus: TextView
    private lateinit var btnPermissions: Button
    private lateinit var btnFullScreen: Button
    private lateinit var btnExact: Button
    private lateinit var btnBattery: Button
    private lateinit var editLead: EditText
    private lateinit var editLocation: EditText
    private lateinit var editTitle: EditText
    private lateinit var switchMaxVolume: Switch
    private lateinit var btnSound: Button
    private lateinit var upcoming: TextView
    private lateinit var nextAlarm: TextView
    private lateinit var nextAlarmFor: TextView

    private var pickedSound: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        setupStatus = findViewById(R.id.setupStatus)
        btnPermissions = findViewById(R.id.btnPermissions)
        btnFullScreen = findViewById(R.id.btnFullScreen)
        btnExact = findViewById(R.id.btnExact)
        btnBattery = findViewById(R.id.btnBattery)
        editLead = findViewById(R.id.editLead)
        editLocation = findViewById(R.id.editLocation)
        editTitle = findViewById(R.id.editTitle)
        switchMaxVolume = findViewById(R.id.switchMaxVolume)
        btnSound = findViewById(R.id.btnSound)
        upcoming = findViewById(R.id.upcoming)
        nextAlarm = findViewById(R.id.nextAlarm)
        nextAlarmFor = findViewById(R.id.nextAlarmFor)

        val settings = Prefs.load(this)
        editLead.setText(settings.leadMinutes.toString())
        editLocation.setText(Prefs.locationRaw(this))
        editTitle.setText(Prefs.titleRaw(this))
        switchMaxVolume.isChecked = settings.maxVolume
        pickedSound = settings.soundUri
        updateSoundButton()

        btnPermissions.setOnClickListener { requestRuntimePermissions() }
        btnFullScreen.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 34) {
                open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri()))
            }
        }
        btnExact.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()))
            }
        }
        btnBattery.setOnClickListener {
            @Suppress("BatteryLife")
            val asked = open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()))
            if (!asked) open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        btnSound.setOnClickListener { pickSound() }
        findViewById<Button>(R.id.btnSave).setOnClickListener {
            saveSettings()
            refresh()
        }
        findViewById<Button>(R.id.btnTest).setOnClickListener { testAlarm() }

        if (missingRuntimePermissions().isNotEmpty()) requestRuntimePermissions()
    }

    override fun onResume() {
        super.onResume()
        updateSetupStatus()
        refresh()
    }

    // ---- Permissions and setup ----

    private fun missingRuntimePermissions(): List<String> {
        val wanted = mutableListOf(Manifest.permission.READ_CALENDAR)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) wanted += Manifest.permission.POST_NOTIFICATIONS
        return wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }

    private fun requestRuntimePermissions() {
        val missing = missingRuntimePermissions()
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQ_PERMISSIONS)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updateSetupStatus()
        refresh()
    }

    private fun canFullScreen(): Boolean =
        Build.VERSION.SDK_INT < 34 || getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    private fun ignoresBatteryOptimisation(): Boolean =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private fun updateSetupStatus() {
        val permsOk = missingRuntimePermissions().isEmpty()
        val exactOk = AlarmScheduler.canScheduleExact(this)
        val fullOk = canFullScreen()
        val batteryOk = ignoresBatteryOptimisation()

        fun line(ok: Boolean, text: String) = (if (ok) "✓ " else "✗ ") + text
        setupStatus.text = listOf(
            line(permsOk, "Calendar and notifications"),
            line(exactOk, "Exact alarms"),
            line(fullOk, "Full-screen alarm over the lock screen"),
            line(batteryOk, "Battery optimisation off (recommended)"),
        ).joinToString("\n")

        btnPermissions.visibility = if (permsOk) View.GONE else View.VISIBLE
        btnExact.visibility = if (exactOk) View.GONE else View.VISIBLE
        btnFullScreen.visibility = if (fullOk) View.GONE else View.VISIBLE
        btnBattery.visibility = if (batteryOk) View.GONE else View.VISIBLE
    }

    private fun packageUri(): Uri = Uri.parse("package:$packageName")

    private fun open(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }

    // ---- Settings ----

    private fun saveSettings() {
        val lead = editLead.text.toString().trim().toIntOrNull()?.coerceIn(1, 600) ?: Prefs.DEFAULT_LEAD_MINUTES
        editLead.setText(lead.toString())
        Prefs.save(
            this,
            leadMinutes = lead,
            locationRaw = editLocation.text.toString(),
            titleRaw = editTitle.text.toString(),
            maxVolume = switchMaxVolume.isChecked,
        )
        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
    }

    @Suppress("DEPRECATION")
    private fun pickSound() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, pickedSound)
        try {
            startActivityForResult(intent, REQ_SOUND)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No sound picker on this phone", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_SOUND && resultCode == RESULT_OK && data != null) {
            pickedSound = IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            Prefs.saveSound(this, pickedSound)
            updateSoundButton()
        }
    }

    private fun updateSoundButton() {
        val name = pickedSound?.let { RingtoneManager.getRingtone(this, it)?.getTitle(this) } ?: "phone's default alarm"
        btnSound.text = "Alarm sound: $name"
    }

    // ---- Alarms ----

    private fun testAlarm() {
        saveSettings()
        val now = System.currentTimeMillis()
        val info = AlarmInfo(
            title = "Test alarm",
            location = "This is how your class alarm will sound",
            classStart = now + Prefs.load(this).leadMinutes * 60_000L,
        )
        val ok = AlarmScheduler.scheduleOneOff(this, info, now + 10_000L, "test")
        Toast.makeText(
            this,
            if (ok) "Alarm rings in 10 seconds. You can lock the phone." else "Allow exact alarms first.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun refresh() {
        upcoming.text = "Checking your calendar…"
        Thread {
            val result = AlarmScheduler.rescan(this)
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    upcoming.text = describe(result)
                    showNext(result.scheduled.firstOrNull())
                }
            }
        }.start()
    }

    private fun showNext(c: ClassAlarm?) {
        if (c == null) {
            nextAlarm.text = "None set"
            nextAlarmFor.text = "No matching class in the next ${Prefs.LOOKAHEAD_HOURS} hours"
        } else {
            nextAlarm.text = TimeText.dayAndTime(this, c.alarmAt)
            nextAlarmFor.text = "${c.title} at ${TimeText.time(this, c.classStart)}"
        }
    }

    private fun describe(result: AlarmScheduler.Result): String {
        if (!result.calendarAllowed) return "Calendar access is off, so no classes can be found."
        if (!result.exactAllowed) return "Exact alarms are off, so nothing is scheduled."
        val checked = "Last checked ${TimeText.dayAndTime(this, Prefs.lastCheck(this))}"
        if (result.scheduled.isEmpty()) {
            return "No matching classes in the next ${Prefs.LOOKAHEAD_HOURS} hours.\n\n$checked"
        }
        val lines = result.scheduled.joinToString("\n\n") { c ->
            buildString {
                append("⏰ ${TimeText.dayAndTime(this@MainActivity, c.alarmAt)}\n")
                append("${c.title} at ${TimeText.time(this@MainActivity, c.classStart)}")
                if (c.location.isNotBlank()) append("\n${c.location}")
            }
        }
        return "$lines\n\n$checked"
    }

    companion object {
        private const val REQ_PERMISSIONS = 1
        private const val REQ_SOUND = 2
    }
}
