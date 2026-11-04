package com.myjournal.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalDatabaseTest {
    private lateinit var db: JournalDatabase
    @Before fun setup() { db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), JournalDatabase::class.java).build() }
    @After fun close() = db.close()
    @Test fun gratitudeNotesCanBeBackdatedEditedAndDeletedWithoutChangingEntries() = runBlocking {
        val journal = EntryRepository(db)
        val entry = journal.create(LocalDate.parse("2026-11-04"), "Fictional journal")
        val gratitude = GratitudeRepository(db) { 100L }
        gratitude.create(LocalDate.parse("2026-11-04"), "  A warm cup of tea  ")
        gratitude.create(LocalDate.parse("2026-11-02"), "A quiet walk")
        val notes = gratitude.observe().first()
        assertEquals(listOf("2026-11-04", "2026-11-02"), notes.map { it.noteDate })
        assertEquals("A warm cup of tea", notes.first().text)
        assertTrue(gratitude.update(notes.first().id, LocalDate.parse("2026-11-01"), "Fresh note"))
        assertEquals("Fresh note", gratitude.observe().first().last().text)
        assertTrue(gratitude.delete(notes.first().id))
        assertEquals(1, gratitude.observe().first().size)
        assertEquals(entry, journal.load(entry.id))
    }
    @Test fun dateRangeOrderedAndPersistentRepositoryRead() = runBlocking {
        val repo = EntryRepository(db) { 100L }
        val early = repo.create(LocalDate.parse("2026-01-01"), "Fictional A")
        val late = repo.create(LocalDate.parse("2026-01-03"), "Fictional B")
        assertEquals(listOf(late.id, early.id), repo.range(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-03")).map { it.id })
        assertEquals(early, repo.load(early.id))
    }
    @Test fun chosenIllustrationIsStoredWithEntry() = runBlocking {
        val entries = EntryRepository(db)
        val entry = entries.create(LocalDate.parse("2026-11-04"), "Wildflowers", body = "A quiet day", coverArt = "flowers")
        assertEquals("flowers", entries.load(entry.id)?.coverArt)
        assertNull(entries.load(entry.id)?.coverImageRef)
    }
    @Test fun foreignKeysAndTagNotebookAssociations() = runBlocking {
        val org = OrganizationRepository(db)
        val notebook = FictionalFixtures.notebook()
        db.organization().insertNotebook(notebook)
        val tag = org.addTag("Fictional")
        val entry = EntryRepository(db).create(LocalDate.parse("2026-02-01"), FictionalFixtures.entry().title, notebook.id)
        org.tagEntry(entry.id, tag.id)
        assertEquals(entry.id, org.entriesInNotebook(notebook.id).single().id)
        assertEquals(tag.id, db.entries().withTags(entry.id)!!.tags.single().id)
        assertEquals(entry.id, org.entriesWithTag(tag.id).single().id)
        try { org.tagEntry("missing", tag.id); fail("Foreign key not enforced") } catch (_: android.database.sqlite.SQLiteConstraintException) { }
    }
    @Test fun notebookAssignmentAndRemovalPreserveEntry() = runBlocking {
        val entries = EntryRepository(db) { 200L }
        val org = OrganizationRepository(db)
        val notebook = org.addNotebook("  Fictional notes  ")
        val entry = entries.create(LocalDate.parse("2026-03-04"), "Sample")
        assertEquals("Fictional notes", notebook.name)
        assertTrue(entries.setNotebook(entry.id, notebook.id))
        assertEquals(entry.id, org.entriesInNotebook(notebook.id).single().id)
        assertTrue(entries.setNotebook(entry.id, null))
        assertTrue(org.entriesInNotebook(notebook.id).isEmpty())
        assertNotNull(entries.load(entry.id))
    }
    @Test fun searchFindsWritingAndExcludesDeletedEntries() = runBlocking {
        val entries = EntryRepository(db)
        val found = entries.create(LocalDate.parse("2026-11-04"), "Quiet morning")
        val other = entries.create(LocalDate.parse("2026-11-03"), "Another day")
        assertTrue(entries.saveBody(found.id, "Fictional cup of tea", found.revision))
        assertEquals(listOf(found.id), entries.search("cup of tea").first().map { it.id })
        assertEquals(listOf(found.id), entries.search("QUIET").first().map { it.id })
        val page = PageImageEntity(UUID.randomUUID().toString(), other.id, 0, "image", "original", "thumb", 300, 400, "TEST")
        db.pages().insert(page)
        PageTextRepository(db).save(page, "Pressed flowers in a fictional journal")
        assertEquals(listOf(other.id), entries.search("pressed flowers").first().map { it.id })
        entries.delete(found.id)
        assertTrue(entries.search("quiet").first().isEmpty())
        assertEquals(listOf(other.id), entries.search("another").first().map { it.id })
    }
}
