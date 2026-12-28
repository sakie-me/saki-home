package app.sakixi

/** Show only the installed apps; the others keep their place in the backing list. */
class VisibleEntries(val backing: MutableList<Entry>, private val isVisible: (Entry) -> Boolean) : AbstractMutableList<Entry>() {
    private fun visibleIndices(): List<Int> = backing.indices.filter { isVisible(backing[it]) }
    override val size get() = backing.count(isVisible)
    override fun get(index: Int): Entry = backing[visibleIndices()[index]]
    override fun set(index: Int, element: Entry): Entry = backing.set(visibleIndices()[index], element)
    override fun removeAt(index: Int): Entry = backing.removeAt(visibleIndices()[index])
    override fun add(index: Int, element: Entry) {
        val v = visibleIndices()
        val i = if (index < v.size) v[index] else if (v.isEmpty()) backing.size else v.last() + 1
        backing.add(i, element)
    }

    /** Replace a folder with its content, hidden apps included. */
    fun unfold(index: Int) {
        val i = visibleIndices()[index]
        backing.addAll(i, backing.removeAt(i).children!!)
    }
}
