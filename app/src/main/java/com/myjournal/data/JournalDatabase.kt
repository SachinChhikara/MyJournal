package com.myjournal.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

// Legacy notebook rows resolve notebook assignments in drafts written before version 6.
@Entity(tableName = "notebooks")
data class NotebookEntity(@PrimaryKey val id: String, val name: String, val color: Int?, val sortOrder: Int)

@Entity(tableName = "entries", foreignKeys = [ForeignKey(entity = NotebookEntity::class, parentColumns = ["id"], childColumns = ["notebookId"], onDelete = ForeignKey.SET_NULL)], indices = [Index("journalDate"), Index("notebookId"), Index("updatedAt")])
data class EntryEntity(@PrimaryKey val id: String, val journalDate: String, val title: String?, val createdAt: Long, val updatedAt: Long, val notebookId: String?, val kind: String, val deletedAt: Long? = null, val revision: Long = 0, val body: String = "", val coverArt: String? = null, val coverImageRef: String? = null)

@Entity(tableName = "page_images", foreignKeys = [ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE)], indices = [Index("entryId"), Index(value = ["entryId", "position"], unique = true)])
data class PageImageEntity(@PrimaryKey val id: String, val entryId: String, val position: Int, val imageRef: String, val originalRef: String, val thumbnailRef: String, val width: Int, val height: Int, val source: String, val imageRevision: Long = 0)

@Entity(tableName = "tags", indices = [Index(value = ["nameNormalized"], unique = true)])
data class TagEntity(
    @PrimaryKey val id: String,
    val nameNormalized: String,
    val displayName: String,
    val colour: String? = null,
    val description: String? = null,
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false
)

@Entity(tableName = "entry_tags", primaryKeys = ["entryId", "tagId"], foreignKeys = [ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE)], indices = [Index("tagId")])
data class EntryTagEntity(val entryId: String, val tagId: String)

@Entity(tableName = "ocr_pages", foreignKeys = [ForeignKey(entity = PageImageEntity::class, parentColumns = ["id"], childColumns = ["pageId"], onDelete = ForeignKey.CASCADE)], indices = [Index("updatedAt")])
data class OcrPageEntity(@PrimaryKey val pageId: String, val text: String, val modelVersion: String, val sourceRevision: Long, val updatedAt: Long)

@Dao
interface OcrDao {
    @Query("SELECT * FROM ocr_pages WHERE pageId = :pageId") suspend fun get(pageId: String): OcrPageEntity?
    @Upsert suspend fun save(page: OcrPageEntity)
}

@Entity(tableName = "reflections", foreignKeys = [ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["sourceEntryId"], onDelete = ForeignKey.SET_NULL)], indices = [Index("sourceEntryId"), Index("revealAt"), Index("weekStartDate")])
data class ReflectionEntity(@PrimaryKey val id: String, val type: String, val sourceEntryId: String?, val bodyRef: String?, val revealAt: Long?, val weekStartDate: String?, val createdAt: Long)

@Entity(tableName = "attachments", foreignKeys = [ForeignKey(entity = EntryEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE)], indices = [Index("entryId")])
data class AttachmentEntity(@PrimaryKey val id: String, val entryId: String, val mimeType: String, val encryptedRef: String, val size: Long)

@Entity(tableName = "gratitude_notes", indices = [Index("noteDate")])
data class GratitudeNoteEntity(@PrimaryKey val id: String, val noteDate: String, val text: String, val createdAt: Long, val updatedAt: Long)

@Dao
interface GratitudeDao {
    @Query("SELECT * FROM gratitude_notes ORDER BY noteDate DESC, createdAt DESC") fun observeAll(): Flow<List<GratitudeNoteEntity>>
    @Insert suspend fun insert(note: GratitudeNoteEntity)
    @Query("UPDATE gratitude_notes SET noteDate = :date, text = :text, updatedAt = :updatedAt WHERE id = :id") suspend fun update(id: String, date: String, text: String, updatedAt: Long): Int
    @Query("DELETE FROM gratitude_notes WHERE id = :id") suspend fun delete(id: String): Int
    @Query("SELECT * FROM gratitude_notes ORDER BY noteDate, createdAt, id") suspend fun exportAll(): List<GratitudeNoteEntity>
}

data class TagEntryCount(@Embedded val tag: TagEntity, val entryCount: Int)

data class EntryWithTags(@Embedded val entry: EntryEntity, @Relation(parentColumn = "id", entityColumn = "id", associateBy = Junction(EntryTagEntity::class, parentColumn = "entryId", entityColumn = "tagId")) val tags: List<TagEntity>)

@Dao
interface EntryDao {
    @Insert suspend fun insert(entry: EntryEntity)
    @Update suspend fun update(entry: EntryEntity)
    @Query("SELECT * FROM entries WHERE id = :id") suspend fun get(id: String): EntryEntity?
    @Query("SELECT * FROM entries WHERE deletedAt IS NULL ORDER BY journalDate, createdAt, id") suspend fun exportAll(): List<EntryEntity>
    @Query("SELECT * FROM entries WHERE deletedAt IS NULL ORDER BY journalDate DESC, createdAt DESC") fun observeAll(): Flow<List<EntryEntity>>
    @Query("SELECT * FROM entries WHERE deletedAt IS NULL AND (instr(lower(coalesce(title, '')), lower(:query)) > 0 OR instr(lower(body), lower(:query)) > 0 OR EXISTS (SELECT 1 FROM page_images p JOIN ocr_pages o ON o.pageId = p.id WHERE p.entryId = entries.id AND instr(lower(o.text), lower(:query)) > 0)) ORDER BY journalDate DESC, createdAt DESC")
    fun search(query: String): Flow<List<EntryEntity>>
    @Query("SELECT * FROM entries WHERE deletedAt IS NULL AND journalDate BETWEEN :start AND :end ORDER BY journalDate DESC, createdAt DESC") suspend fun inDateRange(start: String, end: String): List<EntryEntity>
    @Query("UPDATE entries SET deletedAt = :at, updatedAt = :at, revision = revision + 1 WHERE id = :id AND deletedAt IS NULL") suspend fun softDelete(id: String, at: Long): Int
    @Query("UPDATE entries SET deletedAt = NULL, updatedAt = :at, revision = revision + 1 WHERE id = :id AND deletedAt IS NOT NULL") suspend fun restore(id: String, at: Long): Int
    @Query("UPDATE entries SET title = :title, updatedAt = :at, revision = revision + 1 WHERE id = :id AND revision = :expected AND deletedAt IS NULL") suspend fun updateTitle(id: String, title: String?, at: Long, expected: Long): Int
    @Query("UPDATE entries SET body = :body, updatedAt = :at, revision = revision + 1 WHERE id = :id AND revision = :expected AND deletedAt IS NULL") suspend fun updateBody(id: String, body: String, at: Long, expected: Long): Int
    @Query("UPDATE entries SET title = :title, body = :body, updatedAt = :at, revision = revision + 1 WHERE id = :id AND revision = :expected AND deletedAt IS NULL") suspend fun updateContent(id: String, title: String?, body: String, at: Long, expected: Long): Int
    @Query("UPDATE entries SET coverArt = :art, coverImageRef = :photo, updatedAt = :at, revision = revision + 1 WHERE id = :id AND revision = :expected AND deletedAt IS NULL")
    suspend fun updateCover(id: String, art: String?, photo: String?, at: Long, expected: Long): Int
    @Transaction @Query("SELECT * FROM entries WHERE id = :id") suspend fun withTags(id: String): EntryWithTags?
}

@Dao
interface PageDao {
    @Insert suspend fun insert(page: PageImageEntity)
    @Query("SELECT * FROM page_images WHERE entryId = :entryId ORDER BY position") suspend fun forEntry(entryId: String): List<PageImageEntity>
    @Query("SELECT imageRef FROM page_images UNION SELECT originalRef FROM page_images UNION SELECT thumbnailRef FROM page_images UNION SELECT coverImageRef FROM entries WHERE coverImageRef IS NOT NULL") suspend fun allRefs(): List<String>
}

@Dao
interface OrganizationDao {
    @Insert suspend fun insertNotebook(notebook: NotebookEntity)
    @Insert suspend fun insertTag(tag: TagEntity)
    @Update suspend fun updateTag(tag: TagEntity)
    @Query("SELECT * FROM tags WHERE id = :id") suspend fun tagById(id: String): TagEntity?
    @Query("SELECT * FROM notebooks") suspend fun legacyNotebooks(): List<NotebookEntity>
    @Query("UPDATE notebooks SET name = :name WHERE id IN (:ids)")
    suspend fun updateLegacyNotebookNames(ids: List<String>, name: String)
    @Query("DELETE FROM tags WHERE id = :id") suspend fun deleteTag(id: String)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun associate(link: EntryTagEntity)
    @Query("DELETE FROM entry_tags WHERE entryId = :entryId AND tagId = :tagId")
    suspend fun dissociate(entryId: String, tagId: String)
    @Query("SELECT name FROM notebooks WHERE id = :id") suspend fun legacyNotebookName(id: String): String?
    @Query("SELECT * FROM tags WHERE nameNormalized = :name") suspend fun tagByName(name: String): TagEntity?
    @Query("SELECT t.* FROM tags t JOIN entry_tags et ON et.tagId = t.id WHERE et.entryId = :entryId ORDER BY t.displayName")
    suspend fun tagsForEntry(entryId: String): List<TagEntity>
    @Query("SELECT * FROM tags ORDER BY nameNormalized") fun tags(): Flow<List<TagEntity>>
    @Query("SELECT t.* FROM tags t JOIN entry_tags et ON et.tagId = t.id WHERE et.entryId = :entryId ORDER BY t.nameNormalized")
    fun observeEntryTags(entryId: String): Flow<List<TagEntity>>
    @Query("""
        SELECT t.*, COUNT(e.id) AS entryCount FROM tags t
        LEFT JOIN entry_tags et ON et.tagId = t.id
        LEFT JOIN entries e ON e.id = et.entryId AND e.deletedAt IS NULL
        GROUP BY t.id ORDER BY t.nameNormalized
    """)
    fun tagEntryCounts(): Flow<List<TagEntryCount>>
    @Query("SELECT e.* FROM entries e JOIN entry_tags et ON e.id = et.entryId WHERE et.tagId = :id AND e.deletedAt IS NULL ORDER BY e.journalDate DESC, e.createdAt DESC")
    fun observeTagEntries(id: String): Flow<List<EntryEntity>>
}

@Dao
interface ReflectionDao {
    @Insert suspend fun insert(reflection: ReflectionEntity)
    @Query("SELECT * FROM reflections WHERE revealAt <= :now ORDER BY revealAt") suspend fun due(now: Long): List<ReflectionEntity>
    @Query("SELECT * FROM reflections WHERE weekStartDate = :date ORDER BY createdAt") suspend fun forWeek(date: String): List<ReflectionEntity>
}

@Database(entities = [EntryEntity::class, PageImageEntity::class, NotebookEntity::class, TagEntity::class, EntryTagEntity::class, OcrPageEntity::class, ReflectionEntity::class, AttachmentEntity::class, GratitudeNoteEntity::class], version = 7, exportSchema = true)
abstract class JournalDatabase : RoomDatabase() {
    abstract fun entries(): EntryDao
    abstract fun pages(): PageDao
    abstract fun ocr(): OcrDao
    abstract fun organization(): OrganizationDao
    abstract fun reflections(): ReflectionDao
    abstract fun gratitude(): GratitudeDao
}
