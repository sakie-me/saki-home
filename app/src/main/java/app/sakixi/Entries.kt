package app.sakixi

/** Hold an app, or a folder when `children` is set. */
class Entry(val label: String, val pkg: String, val children: MutableList<Entry>? = null) {
    val isFolder get() = children != null
}

/** Store the list in entrees.txt: "LABEL = package" lines, "NAME >" opens an indented folder, # is ignored. */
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
        list.clear(); list += fresh
        writeFile()
        return true
    }

    /** Index after the last app: folders gathered at the bottom stay there. */
    val endOfApps get() = list.indexOfLast { !it.isFolder } + 1

    fun save() = writeFile()

    private fun writeFile() {
        val f = file
        runCatching { f.parentFile?.mkdirs(); f.writeText(serialize()) }
        prefs.edit().putString("entrees", serialize()).putLong("entrees_date", f.lastModified()).apply()
    }

    private fun serialize() = buildString {
        append("# Saki Home : une entrée par ligne, dans l'ordre.  MOT = nom du paquet Android\n")
        append("# Dossier : une ligne \"NOM >\", puis son contenu en lignes décalées (espaces au début).\n")
        append("# Noms des paquets : voir applis.txt (toutes les applis installées).\n")
        for (e in list) {
            if (e.isFolder) {
                append("${e.label} >\n")
                for (c in e.children!!) append("    ${c.label} = ${c.pkg}\n")
            } else append("${e.label} = ${e.pkg}\n")
        }
    }

    private fun parse(t: String): List<Entry> {
        val res = mutableListOf<Entry>()
        var folder: Entry? = null
        for (l in t.lines()) {
            val x = l.trim()
            if (x.isEmpty() || x.startsWith("#")) continue
            val indented = l.first().isWhitespace()
            if (x.endsWith(">") && !x.contains('=')) {
                val name = x.dropLast(1).trim().uppercase(java.util.Locale.FRENCH)
                if (name.isEmpty()) continue
                folder = Entry(name, "", mutableListOf()); res += folder; continue
            }
            val i = x.lastIndexOf('=')
            if (i <= 0) continue
            val label = x.substring(0, i).trim().uppercase(java.util.Locale.FRENCH)
            val pkg = x.substring(i + 1).trim()
            if (label.isEmpty() || pkg.isEmpty()) continue
            val e = Entry(label, pkg)
            if (indented && folder != null) folder.children!! += e else { folder = null; res += e }
        }
        return res
    }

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
