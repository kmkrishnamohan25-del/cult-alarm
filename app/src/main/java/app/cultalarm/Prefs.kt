package app.cultalarm

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** User settings. Change the defaults here, or in the app's settings screen. */
data class AlarmSettings(
    val leadMinutes: Int,
    val locationKeywords: List<String>,
    val titleKeywords: List<String>,
    val soundUri: Uri?,
    val maxVolume: Boolean,
) {
    /** A class matches if its location contains a location keyword, or its title contains a title keyword. */
    fun matches(title: String, location: String): Boolean {
        val t = title.lowercase()
        val l = location.lowercase()
        return locationKeywords.any { l.contains(it) } || titleKeywords.any { t.contains(it) }
    }
}

object Prefs {
    const val DEFAULT_LEAD_MINUTES = 55
    const val DEFAULT_LOCATION_KEYWORDS = "cult"
    const val DEFAULT_TITLE_KEYWORDS = "cult, HRX, adidas strength, Dance Fitness"

    /** Hour of the daily calendar check (22 = 10 PM). */
    const val DAILY_CHECK_HOUR = 22
    /** The calendar is also re-checked at least this often. */
    const val RECHECK_EVERY_HOURS = 3
    /** How far ahead (after the lead time) classes are scheduled. */
    const val LOOKAHEAD_HOURS = 36
    const val SNOOZE_MINUTES = 5
    /** A ringing alarm stops by itself after this long. */
    const val AUTO_STOP_MINUTES = 10

    private const val NAME = "cult_alarm"
    private const val KEY_LEAD = "lead_minutes"
    private const val KEY_LOCATION = "location_keywords"
    private const val KEY_TITLE = "title_keywords"
    private const val KEY_SOUND = "sound_uri"
    private const val KEY_MAX_VOLUME = "max_volume"
    private const val KEY_SCHEDULED = "scheduled"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_LAST_NIGHTLY = "last_nightly_summary"

    private fun sp(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    private fun parseKeywords(raw: String): List<String> =
        raw.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    fun locationRaw(c: Context): String = sp(c).getString(KEY_LOCATION, DEFAULT_LOCATION_KEYWORDS)!!
    fun titleRaw(c: Context): String = sp(c).getString(KEY_TITLE, DEFAULT_TITLE_KEYWORDS)!!

    fun load(c: Context): AlarmSettings {
        val p = sp(c)
        return AlarmSettings(
            leadMinutes = p.getInt(KEY_LEAD, DEFAULT_LEAD_MINUTES),
            locationKeywords = parseKeywords(locationRaw(c)),
            titleKeywords = parseKeywords(titleRaw(c)),
            soundUri = p.getString(KEY_SOUND, null)?.let(Uri::parse),
            maxVolume = p.getBoolean(KEY_MAX_VOLUME, true),
        )
    }

    fun save(c: Context, leadMinutes: Int, locationRaw: String, titleRaw: String, maxVolume: Boolean) {
        sp(c).edit()
            .putInt(KEY_LEAD, leadMinutes)
            .putString(KEY_LOCATION, locationRaw)
            .putString(KEY_TITLE, titleRaw)
            .putBoolean(KEY_MAX_VOLUME, maxVolume)
            .apply()
    }

    fun saveSound(c: Context, uri: Uri?) {
        sp(c).edit().putString(KEY_SOUND, uri?.toString()).apply()
    }

    fun lastCheck(c: Context): Long = sp(c).getLong(KEY_LAST_CHECK, 0L)
    fun setLastCheck(c: Context, at: Long) {
        sp(c).edit().putLong(KEY_LAST_CHECK, at).apply()
    }

    fun lastNightlySummary(c: Context): Int = sp(c).getInt(KEY_LAST_NIGHTLY, 0)
    fun setLastNightlySummary(c: Context, day: Int) {
        sp(c).edit().putInt(KEY_LAST_NIGHTLY, day).apply()
    }

    fun saveScheduled(c: Context, list: List<ClassAlarm>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.eventId)
                    .put("title", it.title)
                    .put("loc", it.location)
                    .put("start", it.classStart)
                    .put("at", it.alarmAt)
            )
        }
        sp(c).edit().putString(KEY_SCHEDULED, arr.toString()).commit()
    }

    fun loadScheduled(c: Context): List<ClassAlarm> {
        val raw = sp(c).getString(KEY_SCHEDULED, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ClassAlarm(
                    eventId = o.getLong("id"),
                    title = o.optString("title"),
                    location = o.optString("loc"),
                    classStart = o.getLong("start"),
                    alarmAt = o.getLong("at"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
