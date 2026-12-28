package app.sakixi

/** Hold an app, or a folder when `children` is set. */
class Entry(val label: String, val pkg: String, val children: MutableList<Entry>? = null) {
    val isFolder get() = children != null
}

/** Convert the list to text and back: "LABEL = package" lines, "NAME >" opens an indented folder, # is ignored. */
object EntryFormat {
    fun write(list: List<Entry>) = buildString {
        append("# Saki Home : une entrée par ligne, dans l'ordre.  MOT = nom du paquet Android\n")
        append("# Dossier : une ligne \"NOM >\", puis son contenu en lignes décalées (espaces au début).\n")
        append("# Noms des paquets : voir applis.txt (toutes les applis installées).\n")
        for (e in list) {
            if (e.isFolder) {
                append("${escape(e.label)} >\n")
                for (c in e.children!!) append("    ${escape(c.label)} = ${c.pkg}\n")
            } else append("${escape(e.label)} = ${e.pkg}\n")
        }
    }

    fun read(t: String): List<Entry> {
        val res = mutableListOf<Entry>()
        var folder: Entry? = null
        for (l in t.lines()) {
            val x = l.trim()
            if (x.isEmpty() || x.startsWith("#")) continue
            val indented = l.first().isWhitespace()
            // A package never ends with ">", so a folder name may contain "=".
            if (x.endsWith(">")) {
                val name = unescape(x.dropLast(1).trim()).uppercase(java.util.Locale.FRENCH)
                if (name.isEmpty()) continue
                folder = Entry(name, "", mutableListOf()); res += folder; continue
            }
            val i = x.lastIndexOf('=')
            if (i <= 0) continue
            val label = unescape(x.substring(0, i).trim()).uppercase(java.util.Locale.FRENCH)
            val pkg = x.substring(i + 1).trim()
            if (label.isEmpty() || pkg.isEmpty()) continue
            val e = Entry(label, pkg)
            if (indented && folder != null) folder.children!! += e else { folder = null; res += e }
        }
        return res
    }

    /** Put a backslash before a leading "#", or the line would be read as a comment. */
    private fun escape(label: String) = if (escaped.containsMatchIn(label)) "\\$label" else label
    private fun unescape(label: String) = if (label.startsWith("\\") && escaped.containsMatchIn(label)) label.drop(1) else label
    private val escaped = Regex("^\\\\*#")
}

/** Replace a file in one go, so that a cut in the middle leaves the old one whole. */
fun replaceFile(file: java.io.File, text: String) {
    val fresh = java.io.File(file.path + ".new")
    java.io.FileOutputStream(fresh).use { it.write(text.toByteArray()); it.fd.sync() }
    if (!fresh.renameTo(file)) throw java.io.IOException("cannot replace ${file.name}")
}

/** Store the list in entrees.txt. */
class EntryStore(private val context: android.content.Context) {
    // Never rename these keys: the saved list would be lost.
    private val prefs = context.getSharedPreferences("sakixi", android.content.Context.MODE_PRIVATE)
    private val file get() = java.io.File(context.getExternalFilesDir(null), "entrees.txt")
    val list: MutableList<Entry> = mutableListOf()

    init {
        val raw = prefs.getString("entrees", null)
        list += if (raw == null) StarterList.build(context) else parse(raw)
        rereadIfChanged()
        if (!file.exists()) writeFile()
    }

    /** Reload the list if the file was replaced from a PC; return true if it changed. */
    fun rereadIfChanged(): Boolean {
        val f = file
        if (!f.exists() || f.lastModified() == prefs.getLong("entrees_date", 0L)) return false
        val fresh = runCatching { parse(f.readText()) }.getOrNull() ?: return false
        if (fresh.isEmpty()) return false
        // Keep the replaced list: the new file may be incomplete.
        if (list.isNotEmpty() && serialize() != EntryFormat.write(fresh))
            runCatching { replaceFile(java.io.File(f.parentFile, "entrees-avant.txt"), serialize()) }
        list.clear(); list += fresh
        writeFile()
        return true
    }

    /** Index after the last app: folders gathered at the bottom stay there. */
    val endOfApps get() = list.indexOfLast { !it.isFolder } + 1

    fun save() = writeFile()

    fun replaceWith(entries: List<Entry>) { list.clear(); list += entries; writeFile() }

    private fun writeFile() {
        val f = file
        runCatching { f.parentFile?.mkdirs(); replaceFile(f, serialize()) }
        prefs.edit().putString("entrees", serialize()).putLong("entrees_date", f.lastModified()).apply()
    }

    fun serialize() = EntryFormat.write(list)

    fun parse(t: String) = EntryFormat.read(t)

    /** Return every package, folders included. */
    fun allPackages(): Set<String> =
        list.flatMap { if (it.isFolder) it.children!!.map { c -> c.pkg } else listOf(it.pkg) }.toSet()

    /** Write the installed apps to applis.txt, to copy from into entrees.txt. */
    fun writeAppList(apps: List<Pair<String, String>>) {
        runCatching {
            java.io.File(context.getExternalFilesDir(null), "applis.txt").writeText(
                "# Toutes les applis installées : NOM = paquet (à recopier dans entrees.txt)\n" +
                apps.joinToString("") { "${it.first.uppercase(java.util.Locale.FRENCH)} = ${it.second}\n" })
        }
    }
}
