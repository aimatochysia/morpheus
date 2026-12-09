package app.morpheus.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class) // org.json is an Android class
class FolderPlacesTest {
    private class MapStore : FolderPlaces.Store {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }

    @Test
    fun lastUsedIsTheNewestAndRecentHasNoDuplicates() {
        val places = FolderPlaces(MapStore())
        assertNull(places.lastUsed())
        places.markUsed("/storage/emulated/0/Games")
        places.markUsed("/storage/emulated/0/Download/")
        places.markUsed("/storage/emulated/0/Games")
        assertEquals("/storage/emulated/0/Games", places.lastUsed())
        assertEquals(listOf("/storage/emulated/0/Games", "/storage/emulated/0/Download"), places.recent())
    }

    @Test
    fun recentKeepsTenFolders() {
        val places = FolderPlaces(MapStore())
        repeat(15) { places.markUsed("/f$it") }
        assertEquals(FolderPlaces.MAX_RECENT, places.recent().size)
        assertEquals("/f14", places.recent().first())
    }

    @Test
    fun favoritesToggleAndSurviveANewInstance() {
        val store = MapStore()
        val places = FolderPlaces(store)
        assertTrue(places.toggleFavorite("/storage/emulated/0/Morpheus"))
        assertTrue(FolderPlaces(store).isFavorite("/storage/emulated/0/Morpheus/"))
        assertFalse(places.toggleFavorite("/storage/emulated/0/Morpheus"))
        assertEquals(emptyList<String>(), FolderPlaces(store).favorites())
    }

    @Test
    fun normalizeHandlesWindowsSlashesAndRoot() {
        assertEquals("/a/b", FolderPlaces.normalize("\\a\\\\b\\"))
        assertEquals("/", FolderPlaces.normalize("/"))
    }
}
