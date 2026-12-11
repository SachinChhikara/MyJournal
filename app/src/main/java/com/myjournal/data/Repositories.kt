package com.myjournal.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class EntryRepository(private val db: JournalDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private suspend fun applyLegacyDraftTag(entryId: String, notebookId: String?) {
        val organization = db.organization()
        val name = notebookId?.let { organization.legacyNotebookName(it) } ?: return
        // Migration created the tag. Saving an old draft should never recreate a deleted tag.
        val tag = organization.tagByName(name.trim().lowercase()) ?: return
        organization.associate(EntryTagEntity(entryId, tag.id))
    }

    fun observe(): Flow<List<EntryEntity>> = db.entries().observeAll()
    fun search(query: String): Flow<List<EntryEntity>> = db.entries().search(query.trim())
    suspend fun create(date: LocalDate, title: String?, notebookId: String? = null, body: String = "",
        id: String = UUID.randomUUID().toString(), coverArt: String? = null, coverImageRef: String? = null): EntryEntity = db.withTransaction {
        val now = clock()
        val entry = EntryEntity(id, date.toString(), title?.trim()?.takeIf { it.isNotEmpty() },
            now, now, null, "JOURNAL", body = body, coverArt = coverArt, coverImageRef = coverImageRef)
        db.entries().insert(entry)
        applyLegacyDraftTag(entry.id, notebookId)
        entry
    }
    suspend fun load(id: String) = db.entries().get(id)
    suspend fun range(start: LocalDate, end: LocalDate) = db.entries().inDateRange(start.toString(), end.toString())
    suspend fun saveTitle(id: String, title: String?, expectedRevision: Long): Boolean = db.entries().updateTitle(id, title, clock(), expectedRevision) == 1
    suspend fun saveBody(id: String, body: String, expectedRevision: Long): Boolean = db.entries().updateBody(id, body, clock(), expectedRevision) == 1
    suspend fun saveContent(id: String, title: String?, body: String, expectedRevision: Long): Boolean =
        db.entries().updateContent(id, title?.trim()?.takeIf { it.isNotEmpty() }, body, clock(), expectedRevision) == 1
    internal suspend fun saveCover(entry: EntryEntity, art: String?, photo: String?): Boolean =
        db.entries().updateCover(entry.id, art, photo, clock(), entry.revision) == 1
    suspend fun delete(id: String): Boolean = db.entries().softDelete(id, clock()) == 1
    suspend fun restore(id: String): Boolean = db.entries().restore(id, clock()) == 1
    suspend fun pages(entryId: String) = db.pages().forEntry(entryId)
    suspend fun referencedImageFiles(): Set<String> = db.pages().allRefs().toSet()
    suspend fun createWithPages(date: LocalDate, title: String?, pages: List<PageImageEntity>,
        body: String = "", notebookId: String? = null, coverArt: String? = null, coverImageRef: String? = null): EntryEntity = db.withTransaction {
        require(pages.isNotEmpty())
        val now = clock()
        val entry = EntryEntity(pages.first().entryId, date.toString(), title?.trim()?.takeIf { it.isNotEmpty() },
            now, now, null, "JOURNAL", body = body, coverArt = coverArt, coverImageRef = coverImageRef)
        db.entries().insert(entry)
        applyLegacyDraftTag(entry.id, notebookId)
        pages.forEachIndexed { index, page -> db.pages().insert(page.copy(position = index)) }
        entry
    }
}

class OrganizationRepository(private val db: JournalDatabase) {
    private val organization = db.organization()

    fun tags() = organization.tags()
    fun observeEntryTags(entryId: String) = organization.observeEntryTags(entryId)
    fun tagEntryCounts() = organization.tagEntryCounts()
    fun observeTagEntries(id: String) = organization.observeTagEntries(id)

    suspend fun addTag(name: String, colour: String? = null, description: String? = null, pinned: Boolean = false): TagEntity =
        db.withTransaction { findOrCreateTag(name, colour, description, pinned) }

    suspend fun updateTag(id: String, name: String, colour: String?, description: String?, pinned: Boolean) =
        db.withTransaction {
            val tag = checkNotNull(organization.tagById(id)) { "Tag is unavailable" }
            val clean = name.trim()
            require(clean.isNotEmpty())
            val normalized = clean.lowercase()
            organization.updateTag(tag.copy(
                displayName = clean, nameNormalized = normalized, colour = colour,
                description = description?.trim()?.takeIf { it.isNotEmpty() }, pinned = pinned
            ))
            if (normalized != tag.nameNormalized) {
                // Older drafts resolve notebook names to tags when they are saved.
                val notebookIds = organization.legacyNotebooks()
                    .filter { it.name.trim().lowercase() == tag.nameNormalized }
                    .map { it.id }
                if (notebookIds.isNotEmpty()) organization.updateLegacyNotebookNames(notebookIds, clean)
            }
        }

    suspend fun deleteTag(id: String) = organization.deleteTag(id)

    suspend fun addTagToEntry(entryId: String, name: String, colour: String? = null) = db.withTransaction {
        checkActiveEntry(entryId)
        organization.associate(EntryTagEntity(entryId, findOrCreateTag(name, colour).id))
    }

    suspend fun setEntryTag(entryId: String, tagId: String, selected: Boolean) = db.withTransaction {
        checkActiveEntry(entryId)
        if (selected) organization.associate(EntryTagEntity(entryId, tagId))
        else organization.dissociate(entryId, tagId)
    }

    private suspend fun checkActiveEntry(entryId: String) {
        val entry = db.entries().get(entryId)
        check(entry != null && entry.deletedAt == null) { "Entry is unavailable" }
    }

    private suspend fun findOrCreateTag(
        name: String,
        colour: String?,
        description: String? = null,
        pinned: Boolean = false
    ): TagEntity {
        val clean = name.trim()
        require(clean.isNotEmpty())
        val normalized = clean.lowercase()
        return organization.tagByName(normalized)
            ?: TagEntity(
                UUID.randomUUID().toString(), normalized, clean, colour,
                description?.trim()?.takeIf { it.isNotEmpty() }, pinned
            ).also { organization.insertTag(it) }
    }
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
