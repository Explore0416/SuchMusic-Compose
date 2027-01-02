package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun song(id: String, name: String = "歌$id") = Song(
    id = id,
    name = name,
    artist = "歌手$id",
    album = "专辑$id",
    coverUrl = "https://img.test/$id.jpg",
    durationMs = 200_000L + id.length,
    fee = 8,
)

class LibraryStoreTest {

    @Test
    fun `toggleLike adds to front and removes on second call`() {
        val store = LibraryStore(MemoryKeyValueStore())
        assertFalse(store.isLiked("ne:1"))
        assertTrue(store.toggleLike(song("1")))
        assertTrue(store.isLiked("ne:1"))
        assertTrue(store.toggleLike(song("2")))
        assertEquals(listOf("ne:2", "ne:1"), store.snapshot.liked.map { it.key })

        assertFalse(store.toggleLike(song("2")))
        assertFalse(store.isLiked("ne:2"))
        assertEquals(listOf("ne:1"), store.snapshot.liked.map { it.key })
    }

    @Test
    fun `addRecent dedupes to front and caps at 100`() {
        val store = LibraryStore(MemoryKeyValueStore())
        store.addRecent(song("1"))
        store.addRecent(song("2"))
        store.addRecent(song("1"))
        assertEquals(listOf("ne:1", "ne:2"), store.snapshot.recent.map { it.key })

        for (i in 1..120) store.addRecent(song("x$i"))
        assertEquals(100, store.snapshot.recent.size)
        assertEquals("ne:x120", store.snapshot.recent.first().key)
        assertNotNull(store.snapshot.recent.lastOrNull())
    }

    @Test
    fun `search history dedupes caps and clears`() {
        val store = LibraryStore(MemoryKeyValueStore())
        store.addSearchHistory(" 晴天 ")
        store.addSearchHistory("夜曲")
        store.addSearchHistory("晴天")
        store.addSearchHistory("   ")
        assertEquals(listOf("晴天", "夜曲"), store.snapshot.searchHistory)

        for (i in 1..20) store.addSearchHistory("k$i")
        assertEquals(12, store.snapshot.searchHistory.size)
        assertEquals("k20", store.snapshot.searchHistory.first())

        store.removeSearchHistory("k20")
        assertFalse(store.snapshot.searchHistory.contains("k20"))
        store.clearSearchHistory()
        assertTrue(store.snapshot.searchHistory.isEmpty())
    }

    @Test
    fun `playlist crud and duplicate protection`() {
        val store = LibraryStore(MemoryKeyValueStore())
        val id = store.createPlaylist("  晚间循环  ")
        assertEquals("晚间循环", store.snapshot.playlists.single().name)

        val second = store.createPlaylist("   ")
        assertEquals("新建歌单", store.snapshot.playlists.last().name)

        assertTrue(store.addToPlaylist(id, song("1")))
        assertFalse(store.addToPlaylist(id, song("1")))
        assertTrue(store.addToPlaylist(id, song("2")))
        assertEquals(listOf("ne:1", "ne:2"), store.snapshot.playlists.first().songs.map { it.key })

        store.removeFromPlaylist(id, "ne:1")
        assertEquals(listOf("ne:2"), store.snapshot.playlists.first().songs.map { it.key })

        store.renamePlaylist(id, " 通勤 ")
        assertEquals("通勤", store.snapshot.playlists.first().name)
        store.renamePlaylist(id, "   ")
        assertEquals("通勤", store.snapshot.playlists.first().name)

        // 不存在的歌单：添加返回 false 且不崩溃
        assertFalse(store.addToPlaylist("missing", song("3")))

        store.deletePlaylist(second)
        assertEquals(1, store.snapshot.playlists.size)
    }

    @Test
    fun `saved queue round trips and can be cleared`() {
        val store = LibraryStore(MemoryKeyValueStore())
        store.saveQueue(listOf(song("1"), song("2")), 1, 42_000L, PlayMode.RepeatOne)
        val saved = store.snapshot.savedQueue
        assertNotNull(saved)
        assertEquals(1, saved!!.index)
        assertEquals(42_000L, saved.positionMs)
        assertEquals(PlayMode.RepeatOne, saved.mode)
        assertEquals(listOf("ne:1", "ne:2"), saved.songs.map { it.key })

        // 空队列 = 清除保存的播放现场
        store.saveQueue(emptyList(), 0, 0L, PlayMode.RepeatOne)
        assertNull(store.snapshot.savedQueue)
    }

    @Test
    fun `state persists across store instances`() {
        val kv = MemoryKeyValueStore()
        val first = LibraryStore(kv)
        val id = first.createPlaylist("我的收藏")
        first.toggleLike(song("9"))
        first.addRecent(song("9"))
        first.addSearchHistory("晴天")
        first.saveQueue(listOf(song("9")), 0, 1_000L, PlayMode.Shuffle)

        val second = LibraryStore(kv)
        val snapshot = second.snapshot
        assertEquals(listOf("ne:9"), snapshot.liked.map { it.key })
        assertEquals(listOf("ne:9"), snapshot.recent.map { it.key })
        assertEquals(listOf("晴天"), snapshot.searchHistory)
        assertEquals("我的收藏", snapshot.playlists.single().name)
        assertEquals(id, snapshot.playlists.single().id)
        assertEquals(PlayMode.Shuffle, snapshot.savedQueue?.mode)
        assertEquals(1_000L, snapshot.savedQueue?.positionMs)
    }

    @Test
    fun `local songs keep source and local uri through persistence`() {
        val kv = MemoryKeyValueStore()
        val local = Song(
            id = "88",
            name = "本地曲",
            artist = "本机",
            album = "本地专辑",
            coverUrl = "content://media/external/audio/albumart/7",
            durationMs = 123_000L,
            source = Source.Local,
            localUri = "content://media/external/audio/media/88",
        )
        LibraryStore(kv).toggleLike(local)
        val restored = LibraryStore(kv).snapshot.liked.single()
        assertEquals(Source.Local, restored.source)
        assertEquals(local.localUri, restored.localUri)
        assertEquals(local.coverUrl, restored.coverUrl)
        assertEquals("local:content://media/external/audio/media/88", restored.key)
        assertEquals("content://media/external/audio/media/88", restored.playTarget)
    }

    @Test
    fun `corrupt json degrades to empty snapshot`() {
        val decoded = LibraryCodec.decode("{not json")
        assertTrue(decoded.liked.isEmpty())
        assertTrue(decoded.recent.isEmpty())
        assertTrue(decoded.playlists.isEmpty())
        assertNull(decoded.savedQueue)
    }

    @Test
    fun `codec clamps invalid queue index and tolerates bad mode`() {
        val json = """
            {"queue":{"songs":[{"id":"1","name":"a","artist":"b"}],"index":99,"positionMs":-5,"mode":"Bogus"}}
        """.trimIndent()
        val snapshot = LibraryCodec.decode(json)
        val queue = snapshot.savedQueue
        assertNotNull(queue)
        assertEquals(0, queue!!.index)
        assertEquals(0L, queue.positionMs)
        assertEquals(PlayMode.RepeatAll, queue.mode)
    }

    @Test
    fun `queue persists in its own key and loads legacy embedded queue cleanly`() {
        val kv = MemoryKeyValueStore()
        val store = LibraryStore(kv)
        store.toggleLike(song("1"))
        val libraryBefore = kv.getString("library.v1")
        assertNotNull(libraryBefore)

        // Updating playback queue writes to queue.v1 without rewriting library.v1
        store.saveQueue(listOf(song("1"), song("2")), 1, 15_000L, PlayMode.Shuffle)
        assertEquals(libraryBefore, kv.getString("library.v1"))
        assertNotNull(kv.getString("queue.v1"))

        val reloaded = LibraryStore(kv)
        assertEquals(1, reloaded.snapshot.savedQueue?.index)
        assertEquals(15_000L, reloaded.snapshot.savedQueue?.positionMs)
        assertEquals(PlayMode.Shuffle, reloaded.snapshot.savedQueue?.mode)

        // Legacy upgrade: only library.v1 has embedded queue, no queue.v1 key
        val legacyKv = MemoryKeyValueStore()
        legacyKv.putString(
            "library.v1",
            """{"liked":[],"recent":[],"playlists":[],"searchHistory":[],"queue":{"songs":[{"id":"7","name":"老歌","artist":"老歌手"}],"index":0,"positionMs":9000,"mode":"RepeatOne"}}""",
        )
        val migrated = LibraryStore(legacyKv)
        assertEquals("ne:7", migrated.snapshot.savedQueue?.songs?.single()?.key)
        assertEquals(9_000L, migrated.snapshot.savedQueue?.positionMs)
        assertEquals(PlayMode.RepeatOne, migrated.snapshot.savedQueue?.mode)
    }
}
