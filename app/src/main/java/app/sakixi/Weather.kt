package app.sakixi

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/** Temperatures in °C. */
data class Weather(val code: String, val temperature: Double, val feelsLike: Double?, val isDay: Boolean)

/** Read Breezy's undocumented provider (seen on 6.2.2): literal selection, gzipped JSON column. */
object WeatherReader {
    private val URI = Uri.parse("content://org.breezyweather.provider.weather/weather?temperatureUnit=c")

    fun read(ctx: Context): Weather? = runCatching {
        ctx.contentResolver.query(URI, null, "id = CURRENT_POSITION", null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            val i = c.getColumnIndex("weather")
            if (i < 0 || c.isNull(i)) return null
            val json = java.util.zip.GZIPInputStream(c.getBlob(i).inputStream()).readBytes().toString(Charsets.UTF_8)
            val current = JSONObject(json).getJSONObject("current")
            val t = current.getJSONObject("temperature")
            fun value(name: String) = t.optJSONObject(name)?.optDouble("value")?.takeIf { !it.isNaN() }
            Weather(
                code = current.optString("weatherCode", ""),
                temperature = value("temperature") ?: return null,
                feelsLike = value("sourceFeelsLike") ?: value("computedApparent"),
                isDay = isDaytime(JSONObject(json)),
            )
        }
    }.getOrNull()

    /** Tell day from night with Breezy's sunrise and sunset, else 7:00 to 18:00. */
    private fun isDaytime(j: JSONObject): Boolean {
        val now = System.currentTimeMillis()
        val sun = j.optJSONArray("daily")?.optJSONObject(0)?.optJSONObject("sun")
        val rise = sun?.optLong("riseDate", 0L) ?: 0L
        val set = sun?.optLong("setDate", 0L) ?: 0L
        if (rise > 0 && set > rise) return now in rise until set
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return h in 7..17
    }
}
