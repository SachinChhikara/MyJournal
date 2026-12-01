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
    @Test fun tagsAreReusableAndCountsFollowSavedEntries() = runBlocking {
        val entries = EntryRepository(db)
        val org = OrganizationRepository(db)
        val first = entries.create(LocalDate.parse("2026-03-04"), "Sample")
        val second = entries.create(LocalDate.parse("2026-03-05"), "Another sample")
        org.addTagToEntry(first.id, "  Fictional notes  ")
        org.addTagToEntry(first.id, "Travel")
        org.addTagToEntry(second.id, "FICTIONAL NOTES")
        val tags = org.observeEntryTags(first.id).first()
        assertEquals(listOf("Fictional notes", "Travel"), tags.map { it.displayName })
        val shared = tags.first()
        assertEquals(listOf(second.id, first.id), org.observeTagEntries(shared.id).first().map { it.id })
        assertEquals(listOf(2, 1), org.tagEntryCounts().first().map { it.entryCount })
        assertTrue(entries.delete(second.id))
        assertEquals(listOf(1, 1), org.tagEntryCounts().first().map { it.entryCount })
        assertTrue(entries.restore(second.id))
        org.setEntryTag(first.id, shared.id, selected = false)
        assertEquals(listOf(second.id), org.observeTagEntries(shared.id).first().map { it.id })
        assertEquals(first, entries.load(first.id))
    }

    @Test fun deletingTagRemovesAssignmentsAndKeepsEntries() = runBlocking {
        val entries = EntryRepository(db)
        val org = OrganizationRepository(db)
        val tag = org.addTag("  Travel  ")
        assertEquals(tag, org.addTag("TRAVEL"))
        assertEquals(0, org.tagEntryCounts().first().single().entryCount)
        val entry = entries.create(LocalDate.parse("2026-03-04"), "Sample")
        org.setEntryTag(entry.id, tag.id, selected = true)
        org.addTagToEntry(entry.id, "Family")
        org.deleteTag(tag.id)
        assertEquals(listOf("Family"), org.tags().first().map { it.displayName })
        assertEquals(listOf("Family"), org.observeEntryTags(entry.id).first().map { it.displayName })
        assertEquals(entry, entries.load(entry.id))
    }

    @Test fun tagDetailsAreVisibleThroughExistingAssignments() = runBlocking {
        val org = OrganizationRepository(db)
        val entry = EntryRepository(db).create(LocalDate.parse("2026-03-04"), "Sample")
        org.addTagToEntry(entry.id, "Travel", colour = "terracotta")
        val tag = org.observeEntryTags(entry.id).first().single()
        assertEquals("terracotta", tag.colour)
        org.updateTag(tag.id, "  Road Trips  ", "blue", "  Trips to remember  ", pinned = true)
        val updated = tag.copy(
            displayName = "Road Trips", nameNormalized = "road trips",
            colour = "blue", description = "Trips to remember", pinned = true
        )
        assertEquals(updated, org.observeEntryTags(entry.id).first().single())
        assertEquals(updated, org.tagEntryCounts().first().single().tag)
        org.addTag("Family")
        assertTrue(runCatching { org.updateTag(tag.id, " FAMILY ", null, null, pinned = false) }.isFailure)
        assertEquals(updated, org.observeEntryTags(entry.id).first().single())
        org.updateTag(tag.id, "Travel", null, " ", pinned = false)
        assertEquals(tag.copy(colour = null), org.observeEntryTags(entry.id).first().single())
    }

    @Test fun oldDraftNotebookBecomesTagWhenSaved() = runBlocking {
        val notebook = FictionalFixtures.notebook()
        db.organization().insertNotebook(notebook)
        val org = OrganizationRepository(db)
        val tag = org.addTag(notebook.name)
        org.updateTag(tag.id, "Renamed tag", null, null, pinned = false)
        val entries = EntryRepository(db)
        val entry = entries.create(LocalDate.parse("2026-03-04"), "Sample", notebook.id)
        assertNull(entry.notebookId)
        assertEquals("Renamed tag", db.organization().tagsForEntry(entry.id).single().displayName)
        org.deleteTag(tag.id)
        val second = entries.create(LocalDate.parse("2026-03-05"), "Another sample", notebook.id)
        assertTrue(db.organization().tagsForEntry(second.id).isEmpty())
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
