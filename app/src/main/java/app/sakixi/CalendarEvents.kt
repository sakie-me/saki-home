package app.sakixi

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar

data class CalendarEvent(val id: Long, val title: String, val start: Long, val end: Long, val allDay: Boolean) {
    /** Return "14:00", "TOMORROW 09:00", "UNTIL 15:00" or "TODAY". */
    fun whenLabel(ctx: Context, now: Long = System.currentTimeMillis()): String {
        val hhmm = { t: Long -> Calendar.getInstance().apply { timeInMillis = t }.let { "%02d:%02d".format(it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE)) } }
        val day = { t: Long -> Calendar.getInstance().apply { timeInMillis = t }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) } }
        val tomorrow = day(now + 86_400_000L)
        if (allDay) return if (start <= todayInUtc(now)) ctx.getString(R.string.ag_aujourdhui) else ctx.getString(R.string.ag_demain)
        return when {
            start <= now -> ctx.getString(R.string.ag_jusqua, hhmm(end))
            day(start) == tomorrow -> ctx.getString(R.string.ag_demain_a, hhmm(start))
            else -> hhmm(start)
        }
    }

    fun isOver(now: Long) = end <= if (allDay) todayInUtc(now) else now

    /** Tell whether the event starts soon enough to be shown. */
    fun isSoon(now: Long) = start < if (allDay) todayInUtc(now) + 2 * 86_400_000L else now + 86_400_000L

    // All-day events are stored at UTC midnight, whatever the time zone.
    private fun todayInUtc(now: Long) =
        Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() * 86_400_000L
}

object CalendarReader {
    /** Return the next timed event within 24 h, else the all-day one of today or tomorrow; skip declined ones. */
    fun read(ctx: Context): CalendarEvent? = runCatching {
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - 86_400_000L); ContentUris.appendId(it, now + 2 * 86_400_000L)
        }.build()
        val cols = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.VISIBLE,
        )
        var timed: CalendarEvent? = null
        var allDay: CalendarEvent? = null
        ctx.contentResolver.query(uri, cols, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(6) == 0) continue
                if (c.getInt(5) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                val e = CalendarEvent(c.getLong(0), c.getString(1)?.trim().orEmpty().ifEmpty { ctx.getString(R.string.ag_sans_titre) },
                    c.getLong(2), c.getLong(3), c.getInt(4) == 1)
                if (e.isOver(now) || !e.isSoon(now)) continue
                if (e.allDay) { if (allDay == null) allDay = e }
                else if (timed == null) timed = e
            }
        }
        timed ?: allDay
    }.getOrNull()
}
