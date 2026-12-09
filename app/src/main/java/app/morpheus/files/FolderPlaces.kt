package app.morpheus.files

import android.content.Context
import org.json.JSONArray

/**
 * The folder picker's memory: the most recently used folders (newest first) and the folders
 * the user pinned as favorites. Both survive app restarts.
 */
class FolderPlaces(private val store: Store) {
    /** Where the lists are kept; [SharedPrefsStore] in the app, a map in tests. */
    interface Store {
        fun get(key: String): String?
        fun put(key: String, value: String)
    }

    fun recent(): List<String> = read(KEY_RECENT)

    fun favorites(): List<String> = read(KEY_FAVORITES)

    /** The folder to open the picker in: the last one used, if any. */
    fun lastUsed(): String? = recent().firstOrNull()

    fun isFavorite(path: String): Boolean = normalize(path) in favorites()

    /** Records [path] as just used: it moves to the front, and the list keeps [MAX_RECENT]. */
    fun markUsed(path: String) {
        val p = normalize(path)
        write(KEY_RECENT, (listOf(p) + recent().filter { it != p }).take(MAX_RECENT))
    }

    /** Pins or unpins [path]. Returns true when it is a favorite afterwards. */
    fun toggleFavorite(path: String): Boolean {
        val p = normalize(path)
        val current = favorites()
        return if (p in current) {
            write(KEY_FAVORITES, current.filter { it != p })
            false
        } else {
            write(KEY_FAVORITES, current + p)
            true
        }
    }

    fun forgetRecent(path: String) {
        val p = normalize(path)
        write(KEY_RECENT, recent().filter { it != p })
    }

    private fun read(key: String): List<String> {
        val raw = store.get(key) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { array.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun write(key: String, values: List<String>) {
        store.put(key, JSONArray(values).toString())
    }

    companion object {
        const val MAX_RECENT = 10
        private const val KEY_RECENT = "recent"
        private const val KEY_FAVORITES = "favorites"

        fun normalize(path: String): String {
            val trimmed = path.trim().replace('\\', '/').replace(Regex("/+"), "/")
            return if (trimmed.length > 1) trimmed.trimEnd('/') else trimmed
        }

        fun of(context: Context): FolderPlaces = FolderPlaces(SharedPrefsStore(context))
    }

    private class SharedPrefsStore(context: Context) : Store {
        private val prefs = context.applicationContext.getSharedPreferences("morpheus_folder_places", Context.MODE_PRIVATE)
        override fun get(key: String): String? = prefs.getString(key, null)
        override fun put(key: String, value: String) {
            prefs.edit().putString(key, value).apply()
        }
    }
}
