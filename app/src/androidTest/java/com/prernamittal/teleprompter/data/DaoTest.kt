package com.prernamittal.teleprompter.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DaoTest {
    private lateinit var database: AppDatabase
    private lateinit var scripts: ScriptDao
    private lateinit var recordings: RecordingDao

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .build()
        scripts = database.scriptDao()
        recordings = database.recordingDao()
    }

    @After
    fun close() = database.close()

    private fun script(title: String, at: Long) =
        ScriptEntity(title = title, text = "Text of $title", createdAt = at, updatedAt = at)

    private fun recording(scriptId: Long?, at: Long) = RecordingEntity(
        scriptId = scriptId, fileUri = "file:///videos/$at.mp4", durationMs = 12_000, width = 1080, height = 1920,
        createdAt = at
    )

    @Test
    fun insertedScriptCanBeReadBack() = runBlocking {
        val id = scripts.insert(script("Intro", 100))
        val stored = scripts.get(id)
        assertNotNull(stored)
        assertEquals("Intro", stored!!.title)
        assertEquals("Text of Intro", stored.text)
        assertEquals(100L, stored.createdAt)
        assertEquals(1, scripts.count())
    }

    @Test
    fun scriptsAreListedNewestEditFirst() = runBlocking {
        val first = scripts.insert(script("First", 100))
        scripts.insert(script("Second", 200))
        assertEquals(listOf("Second", "First"), scripts.observeAll().first().map { it.title })
        scripts.updateContent(first, "First", "Changed", 300)
        assertEquals(listOf("First", "Second"), scripts.observeAll().first().map { it.title })
    }

    @Test
    fun updateContentChangesTextAndEditTimeOnly() = runBlocking {
        val id = scripts.insert(script("Intro", 100))
        assertEquals(1, scripts.updateContent(id, "Intro 2", "New text", 500))
        val stored = scripts.get(id)!!
        assertEquals("Intro 2", stored.title)
        assertEquals("New text", stored.text)
        assertEquals(100L, stored.createdAt)
        assertEquals(500L, stored.updatedAt)
    }

    @Test
    fun renameKeepsTheText() = runBlocking {
        val id = scripts.insert(script("Intro", 100))
        assertEquals(1, scripts.rename(id, "Outro", 400))
        val stored = scripts.get(id)!!
        assertEquals("Outro", stored.title)
        assertEquals("Text of Intro", stored.text)
        assertEquals(400L, stored.updatedAt)
    }

    @Test
    fun changingAMissingScriptChangesNothing() = runBlocking {
        assertEquals(0, scripts.updateContent(99, "x", "y", 1))
        assertEquals(0, scripts.rename(99, "x", 1))
        assertEquals(0, scripts.delete(99))
        assertNull(scripts.get(99))
    }

    @Test
    fun deletedScriptIsGone() = runBlocking {
        val id = scripts.insert(script("Intro", 100))
        assertEquals(1, scripts.delete(id))
        assertNull(scripts.get(id))
        assertEquals(0, scripts.count())
    }

    @Test
    fun aLongScriptIsStoredWhole() = runBlocking {
        val text = (1..12_000).joinToString(" ") { "word$it" }
        val id = scripts.insert(ScriptEntity(title = "Long", text = text, createdAt = 1, updatedAt = 1))
        assertEquals(text, scripts.get(id)!!.text)
    }

    @Test
    fun recordingCanBeReadBack() = runBlocking {
        val scriptId = scripts.insert(script("Intro", 100))
        val id = recordings.insert(recording(scriptId, 200))
        val stored = recordings.get(id)!!
        assertEquals(scriptId, stored.scriptId)
        assertEquals("file:///videos/200.mp4", stored.fileUri)
        assertEquals(12_000L, stored.durationMs)
        assertEquals(1080, stored.width)
        assertEquals(1920, stored.height)
    }

    @Test
    fun recordingsAreListedNewestFirst() = runBlocking {
        recordings.insert(recording(null, 100))
        recordings.insert(recording(null, 300))
        recordings.insert(recording(null, 200))
        assertEquals(listOf(300L, 200L, 100L), recordings.observeAll().first().map { it.createdAt })
    }

    @Test
    fun recordingWithoutAScriptIsAllowed() = runBlocking {
        val id = recordings.insert(recording(null, 100))
        assertNull(recordings.get(id)!!.scriptId)
    }

    @Test
    fun deletingAScriptKeepsItsRecordings() = runBlocking {
        val scriptId = scripts.insert(script("Intro", 100))
        val id = recordings.insert(recording(scriptId, 200))
        scripts.delete(scriptId)
        val stored = recordings.get(id)
        assertNotNull(stored)
        assertNull(stored!!.scriptId)
    }

    @Test
    fun savingToTheGalleryChangesTheAddress() = runBlocking {
        val id = recordings.insert(recording(null, 100))
        assertEquals(1, recordings.updateFileUri(id, "content://media/external/video/media/42"))
        assertEquals("content://media/external/video/media/42", recordings.get(id)!!.fileUri)
    }

    @Test
    fun deletedRecordingIsGone() = runBlocking {
        val id = recordings.insert(recording(null, 100))
        assertEquals(1, recordings.delete(id))
        assertNull(recordings.get(id))
        assertEquals(0, recordings.observeAll().first().size)
    }
}
