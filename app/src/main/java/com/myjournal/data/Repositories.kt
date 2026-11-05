package com.myjournal.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class EntryRepository(private val db: JournalDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    fun observe(): Flow<List<EntryEntity>> = db.entries().observeAll()
    fun search(query: String): Flow<List<EntryEntity>> = db.entries().search(query.trim())
    suspend fun create(date: LocalDate, title: String?, notebookId: String? = null, body: String = "",
        id: String = UUID.randomUUID().toString(), coverArt: String? = null, coverImageRef: String? = null): EntryEntity {
        val now = clock()
        val entry = EntryEntity(id, date.toString(), title?.trim()?.takeIf { it.isNotEmpty() },
            now, now, notebookId, "JOURNAL", body = body, coverArt = coverArt, coverImageRef = coverImageRef)
        db.entries().insert(entry)
        return entry
    }
    suspend fun load(id: String) = db.entries().get(id)
    suspend fun range(start: LocalDate, end: LocalDate) = db.entries().inDateRange(start.toString(), end.toString())
    suspend fun saveTitle(id: String, title: String?, expectedRevision: Long): Boolean = db.entries().updateTitle(id, title, clock(), expectedRevision) == 1
    suspend fun saveBody(id: String, body: String, expectedRevision: Long): Boolean = db.entries().updateBody(id, body, clock(), expectedRevision) == 1
    suspend fun saveContent(id: String, title: String?, body: String, expectedRevision: Long): Boolean =
        db.entries().updateContent(id, title?.trim()?.takeIf { it.isNotEmpty() }, body, clock(), expectedRevision) == 1
    suspend fun setNotebook(id: String, notebookId: String?): Boolean = db.entries().setNotebook(id, notebookId, clock()) == 1
    suspend fun delete(id: String): Boolean = db.entries().softDelete(id, clock()) == 1
    suspend fun restore(id: String): Boolean = db.entries().restore(id, clock()) == 1
    suspend fun pages(entryId: String) = db.pages().forEntry(entryId)
    suspend fun referencedImageFiles(): Set<String> = db.pages().allRefs().toSet()
    suspend fun createWithPages(date: LocalDate, title: String?, pages: List<PageImageEntity>,
        body: String = "", notebookId: String? = null, coverArt: String? = null, coverImageRef: String? = null): EntryEntity = db.withTransaction {
        require(pages.isNotEmpty())
        val now = clock()
        val entry = EntryEntity(pages.first().entryId, date.toString(), title?.trim()?.takeIf { it.isNotEmpty() },
            now, now, notebookId, "JOURNAL", body = body, coverArt = coverArt, coverImageRef = coverImageRef)
        db.entries().insert(entry)
        pages.forEachIndexed { index, page -> db.pages().insert(page.copy(position = index)) }
        entry
    }
}

class OrganizationRepository(private val db: JournalDatabase) {
    fun notebooks() = db.organization().notebooks()
    fun tags() = db.organization().tags()
    suspend fun addNotebook(name: String, color: Int? = null, order: Int = 0): NotebookEntity {
        val clean = name.trim()
        require(clean.isNotEmpty())
        return NotebookEntity(UUID.randomUUID().toString(), clean, color, order).also { db.organization().insertNotebook(it) }
    }
    suspend fun addTag(name: String) = TagEntity(UUID.randomUUID().toString(), name.trim().lowercase(), name.trim()).also { db.organization().insertTag(it) }
    suspend fun tagEntry(entryId: String, tagId: String) = db.organization().associate(EntryTagEntity(entryId, tagId))
    fun observeNotebookEntries(id: String) = db.organization().observeNotebookEntries(id)
    suspend fun entriesInNotebook(id: String) = db.organization().notebookEntries(id)
    suspend fun entriesWithTag(id: String) = db.organization().tagEntries(id)
}

class ReflectionRepository(private val db: JournalDatabase) {
    suspend fun create(type: String, sourceEntryId: String?, revealAt: Long?, weekStartDate: LocalDate?, now: Long): ReflectionEntity =
        ReflectionEntity(UUID.randomUUID().toString(), type, sourceEntryId, null, revealAt, weekStartDate?.toString(), now).also { db.reflections().insert(it) }
    suspend fun due(now: Long) = db.reflections().due(now)
    suspend fun forWeek(date: LocalDate) = db.reflections().forWeek(date.toString())
}

class GratitudeRepository(private val db: JournalDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    fun observe(): Flow<List<GratitudeNoteEntity>> = db.gratitude().observeAll()
    suspend fun create(date: LocalDate, text: String) {
        val clean = text.trim()
        require(clean.isNotEmpty())
        val now = clock()
        db.gratitude().insert(GratitudeNoteEntity(UUID.randomUUID().toString(), date.toString(), clean, now, now))
    }
    suspend fun update(id: String, date: LocalDate, text: String): Boolean {
        val clean = text.trim()
        require(clean.isNotEmpty())
        return db.gratitude().update(id, date.toString(), clean, clock()) == 1
    }
    suspend fun delete(id: String): Boolean = db.gratitude().delete(id) == 1
}
