package com.myjournal.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.OutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class MarkdownExportFormat(val label: String, val fileName: String) {
    COMBINED("One Markdown file", "my-journal.md"),
    SEPARATE("Separate Markdown files", "my-journal.zip"),
    PER_ENTRY("One file per entry", "my-journal.zip")
}

data class ExportEntry(
    val id: String,
    val date: String,
    val title: String?,
    val body: String,
    val notebook: String?,
    val tags: List<String>,
    val coverPhotoRef: String?,
    val pages: List<ExportPage>
)

data class ExportPage(val text: String, val photoRef: String)

data class ExportGratitude(val date: String, val text: String)

data class ExportSnapshot(val entries: List<ExportEntry>, val gratitude: List<ExportGratitude>)

class MarkdownExportRepository(private val context: Context, private val db: JournalDatabase,
    private val capture: CaptureRepository) {
    private suspend fun snapshot(): ExportSnapshot = db.withTransaction {
        val notebooks = db.organization().exportNotebooks().associateBy { it.id }
        val entries = db.entries().exportAll().map { entry ->
            ExportEntry(
                entry.id, entry.journalDate, entry.title, entry.body,
                entry.notebookId?.let { notebooks[it]?.name },
                db.organization().tagsForEntry(entry.id).map { it.displayName },
                entry.coverImageRef,
                db.pages().forEntry(entry.id).map { page ->
                    ExportPage(db.ocr().get(page.id)?.text.orEmpty(), page.imageRef)
                }
            )
        }
        val gratitude = db.gratitude().exportAll().map { ExportGratitude(it.noteDate, it.text) }
        ExportSnapshot(entries, gratitude)
    }

    suspend fun export(uri: Uri, format: MarkdownExportFormat, includePhotos: Boolean) = withContext(Dispatchers.IO) {
        val data = snapshot()
        if (includePhotos) data.entries.forEach { entry ->
            (listOfNotNull(entry.coverPhotoRef) + entry.pages.map { it.photoRef }).forEach { ref ->
                require(capture.imageFile(ref).isFile) { "A saved photo is missing" }
            }
        }
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Could not open the selected file")
        stream.use { output ->
            MarkdownExportWriter.write(data, format, output, includePhotos) { ref -> readJournalImage(capture.imageFile(ref)).inputStream() }
        }
    }
}

object MarkdownExportWriter {
    fun write(data: ExportSnapshot, format: MarkdownExportFormat, output: OutputStream,
        includePhotos: Boolean = false, photoSource: (String) -> InputStream = { error("Photo source missing") }) {
        if (includePhotos) {
            ZipOutputStream(output).use { zip ->
                when (format) {
                    MarkdownExportFormat.COMBINED -> zip.writeMarkdown("my-journal.md", combined(data, includePhotos = true))
                    MarkdownExportFormat.SEPARATE -> {
                        zip.writeMarkdown("entries.md", entries(data.entries, includePhotos = true))
                        zip.writeMarkdown("gratitude.md", gratitude(data.gratitude))
                    }
                    MarkdownExportFormat.PER_ENTRY -> {
                        data.entries.forEach { entry ->
                            zip.writeMarkdown("entries/${entryFileName(entry)}", entryMarkdown(entry, includePhotos = true, photoPrefix = "../photos/"))
                        }
                        zip.writeMarkdown("gratitude.md", gratitude(data.gratitude))
                    }
                }
                val added = mutableSetOf<String>()
                data.entries.forEach { entry ->
                    (listOfNotNull(entry.coverPhotoRef) + entry.pages.map { it.photoRef }).forEach { ref ->
                        if (added.add(ref)) zip.writePhoto(ref, photoSource)
                    }
                }
            }
            return
        }
        when (format) {
            MarkdownExportFormat.COMBINED -> output.write(combined(data).toByteArray(Charsets.UTF_8))
            MarkdownExportFormat.SEPARATE -> ZipOutputStream(output).use { zip ->
                zip.writeMarkdown("entries.md", entries(data.entries))
                zip.writeMarkdown("gratitude.md", gratitude(data.gratitude))
            }
            MarkdownExportFormat.PER_ENTRY -> ZipOutputStream(output).use { zip ->
                data.entries.forEach { entry ->
                    zip.writeMarkdown("entries/${entryFileName(entry)}", entryMarkdown(entry))
                }
                zip.writeMarkdown("gratitude.md", gratitude(data.gratitude))
            }
        }
    }

    fun combined(data: ExportSnapshot, includePhotos: Boolean = false): String = buildString {
        append("# My Journal\n\n")
        append(entries(data.entries, includePhotos))
        append("\n")
        append(gratitude(data.gratitude))
    }

    fun entries(items: List<ExportEntry>, includePhotos: Boolean = false): String = buildString {
        append("# Journal entries\n\n")
        if (items.isEmpty()) append("No journal entries.\n")
        else items.forEach { append(entryMarkdown(it, headingLevel = 2, includePhotos = includePhotos)); append("\n") }
    }

    fun gratitude(items: List<ExportGratitude>): String = buildString {
        append("# Gratitude\n\n")
        if (items.isEmpty()) append("No gratitude notes.\n")
        else items.forEach { note ->
            append("## ").append(note.date).append("\n\n")
            append(note.text.trim()).append("\n\n")
        }
    }

    fun entryMarkdown(entry: ExportEntry, headingLevel: Int = 1,
        includePhotos: Boolean = false, photoPrefix: String = "photos/"): String = buildString {
        append("#".repeat(headingLevel)).append(" ").append(entry.date)
        append(" — ").append(escapeInline(entry.title?.takeIf { it.isNotBlank() } ?: "Untitled"))
        append("\n\n")
        entry.notebook?.let { append("Notebook: ").append(escapeInline(it)).append("\n\n") }
        if (entry.tags.isNotEmpty()) append("Tags: ").append(entry.tags.joinToString(", ") { escapeInline(it) }).append("\n\n")
        if (includePhotos && entry.coverPhotoRef != null)
            append("![Cover photo](").append(photoPrefix).append(entry.coverPhotoRef).append(")\n\n")
        if (entry.body.isNotBlank()) append(entry.body.trim()).append("\n\n")
        entry.pages.forEachIndexed { index, page ->
            append("#".repeat(headingLevel + 1)).append(" Page ").append(index + 1).append("\n\n")
            if (includePhotos) append("![Journal page ").append(index + 1).append("](")
                .append(photoPrefix).append(page.photoRef).append(")\n\n")
            append(if (page.text.isBlank()) {
                if (includePhotos) "No saved page text." else "Photo page; no saved text. Photos are not included in this export."
            } else page.text.trim())
            append("\n\n")
        }
    }

    fun entryFileName(entry: ExportEntry): String {
        val slug = (entry.title ?: "untitled").lowercase()
            .replace(Regex("[^a-z0-9]+"), "-").trim('-').take(48).ifBlank { "untitled" }
        val date = runCatching { LocalDate.parse(entry.date).toString() }.getOrDefault("undated")
        return "$date-$slug-${entry.id}.md"
    }

    private fun escapeInline(value: String): String = value.replace(Regex("[\\r\\n]+"), " ")
        .replace(Regex("[\\\\`*_{}\\[\\]<>#!|]")) { "\\" + it.value }

    private fun ZipOutputStream.writeMarkdown(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun ZipOutputStream.writePhoto(ref: String, source: (String) -> InputStream) {
        require(Regex("[0-9a-f-]{36}-(image|thumb)\\.jpg").matches(ref))
        putNextEntry(ZipEntry("photos/$ref"))
        source(ref).use { it.copyTo(this) }
        closeEntry()
    }
}
