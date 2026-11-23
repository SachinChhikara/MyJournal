package com.myjournal.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.OutputStream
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
    val pageTexts: List<String>
)

data class ExportGratitude(val date: String, val text: String)

data class ExportSnapshot(val entries: List<ExportEntry>, val gratitude: List<ExportGratitude>)

class MarkdownExportRepository(private val context: Context, private val db: JournalDatabase) {
    private suspend fun snapshot(): ExportSnapshot = db.withTransaction {
        val notebooks = db.organization().exportNotebooks().associateBy { it.id }
        val entries = db.entries().exportAll().map { entry ->
            ExportEntry(
                entry.id, entry.journalDate, entry.title, entry.body,
                entry.notebookId?.let { notebooks[it]?.name },
                db.organization().tagsForEntry(entry.id).map { it.displayName },
                db.pages().forEntry(entry.id).map { page -> db.ocr().get(page.id)?.text.orEmpty() }
            )
        }
        val gratitude = db.gratitude().exportAll().map { ExportGratitude(it.noteDate, it.text) }
        ExportSnapshot(entries, gratitude)
    }

    suspend fun export(uri: Uri, format: MarkdownExportFormat) = withContext(Dispatchers.IO) {
        val data = snapshot()
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Could not open the selected file")
        stream.use { output -> MarkdownExportWriter.write(data, format, output) }
    }
}

object MarkdownExportWriter {
    fun write(data: ExportSnapshot, format: MarkdownExportFormat, output: OutputStream) {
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

    fun combined(data: ExportSnapshot): String = buildString {
        append("# My Journal\n\n")
        append(entries(data.entries))
        append("\n")
        append(gratitude(data.gratitude))
    }

    fun entries(items: List<ExportEntry>): String = buildString {
        append("# Journal entries\n\n")
        if (items.isEmpty()) append("No journal entries.\n")
        else items.forEach { append(entryMarkdown(it, headingLevel = 2)); append("\n") }
    }

    fun gratitude(items: List<ExportGratitude>): String = buildString {
        append("# Gratitude\n\n")
        if (items.isEmpty()) append("No gratitude notes.\n")
        else items.forEach { note ->
            append("## ").append(note.date).append("\n\n")
            append(note.text.trim()).append("\n\n")
        }
    }

    fun entryMarkdown(entry: ExportEntry, headingLevel: Int = 1): String = buildString {
        append("#".repeat(headingLevel)).append(" ").append(entry.date)
        append(" — ").append(escapeInline(entry.title?.takeIf { it.isNotBlank() } ?: "Untitled"))
        append("\n\n")
        entry.notebook?.let { append("Notebook: ").append(escapeInline(it)).append("\n\n") }
        if (entry.tags.isNotEmpty()) append("Tags: ").append(entry.tags.joinToString(", ") { escapeInline(it) }).append("\n\n")
        if (entry.body.isNotBlank()) append(entry.body.trim()).append("\n\n")
        entry.pageTexts.forEachIndexed { index, text ->
            append("#".repeat(headingLevel + 1)).append(" Page ").append(index + 1).append("\n\n")
            append(if (text.isBlank()) "Photo page; no saved text. Photos are not included in this export." else text.trim())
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
}
