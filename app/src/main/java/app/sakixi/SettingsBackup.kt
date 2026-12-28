package app.sakixi

import android.app.LocaleManager
import android.content.Context
import android.net.Uri
import android.os.LocaleList
import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.json.JSONArray
import org.json.JSONObject

/** Hold checked settings; a null field leaves the current one unchanged. */
class SavedSettings(
    val entries: List<Entry>,
    val tiles: List<PanelTile>?,
    val options: Map<String, Boolean>,
    val theme: String?,
    val language: String?,
)

/** Report a file made by a later version of the app. */
class NewerBackupException : Exception()

/** Save the settings to a JSON file and restore them. */
object SettingsBackup {
    private const val APP = "Saki Home"
    private const val FORMAT = 1
    private const val MAX_BYTES = 1_000_000

    fun write(ctx: Context, uri: Uri, store: EntryStore) {
        val bytes = toJson(ctx, store).toByteArray()
        // "t" empties the file first: a shorter backup would keep the end of the old one.
        ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
    }

    /** Read and check a whole file; throw if anything is wrong. */
    fun read(ctx: Context, uri: Uri, store: EntryStore): SavedSettings {
        val text = ctx.contentResolver.openInputStream(uri)!!.use { readLimited(it) }
        return fromJson(text, store)
    }

    fun restore(ctx: Context, saved: SavedSettings, store: EntryStore) {
        store.replaceWith(saved.entries)
        saved.tiles?.let { PanelTiles.save(ctx, it) }
        saved.options.forEach { (key, on) -> UserPrefs.set(ctx, key, on) }
        saved.theme?.let { ThemeOptions.select(ctx, it) }
        saved.language?.let { localeManager(ctx).applicationLocales = LocaleList.forLanguageTags(it) }
    }

    private fun toJson(ctx: Context, store: EntryStore): String {
        val options = JSONObject()
        UserPrefs.all(ctx).forEach { (key, on) -> options.put(key, on) }
        val json = JSONObject()
            .put("app", APP)
            .put("format", FORMAT)
            .put("entries", JSONArray(store.serialize().lines().filter { it.isNotBlank() && !it.startsWith("#") }))
            .put("tiles", JSONArray(PanelTiles.read(ctx).map { it.key }))
            .put("options", options)
            .put("theme", Palette.savedId(ctx))
        val locales = localeManager(ctx).applicationLocales
        if (!locales.isEmpty) json.put("language", locales[0].language)
        return json.toString(2)
    }

    private fun fromJson(text: String, store: EntryStore): SavedSettings {
        val json = JSONObject(text)
        require(json.getString("app") == APP)
        val format = json.getInt("format")
        if (format > FORMAT) throw NewerBackupException()
        require(format >= 1)
        val entries = store.parse(json.getJSONArray("entries").strings().joinToString("\n"))
        require(entries.isNotEmpty())
        val tiles = if (json.has("tiles")) json.getJSONArray("tiles").strings() else null
        val options = if (json.has("options")) json.getJSONObject("options") else JSONObject()
        return SavedSettings(
            entries,
            tiles?.mapNotNull { key -> PanelTile.entries.firstOrNull { it.key == key } }?.distinct()?.take(PanelTiles.MAX),
            UserPrefs.DEFAULTS.keys.filter { options.has(it) }.associateWith { options.getBoolean(it) },
            json.optString("theme").takeIf { id -> Palette.THEMES.any { it.id == id } },
            json.optString("language").takeIf { it in REVIEWED_LANGUAGES || it in MACHINE_LANGUAGES },
        )
    }

    private fun JSONArray.strings() = List(length()) { getString(it) }

    private fun localeManager(ctx: Context) = ctx.getSystemService(LocaleManager::class.java)

    /** Read the text; refuse a file too big to be a backup. */
    private fun readLimited(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toString("UTF-8")
            out.write(buffer, 0, n)
            require(out.size() <= MAX_BYTES)
        }
    }
}
