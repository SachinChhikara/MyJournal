package com.myjournal.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownExportWriterTest {
    private val sample = ExportSnapshot(
        entries = listOf(
            ExportEntry("11111111-1111-1111-1111-111111111111", "2026-11-21", "A good day", "Journal body",
                "Personal", listOf("Home"), listOf("Text from page one", "")),
            ExportEntry("22222222-2222-2222-2222-222222222222", "2026-11-21", "A good day", "Second body",
                null, emptyList(), emptyList())
        ),
        gratitude = listOf(ExportGratitude("2026-11-21", "A kind friend"))
    )

    @Test fun combinedFileContainsAllReadableData() {
        val output = ByteArrayOutputStream()
        MarkdownExportWriter.write(sample, MarkdownExportFormat.COMBINED, output)
        val text = output.toString(Charsets.UTF_8.name())
        listOf("Journal body", "Second body", "Text from page one", "Notebook: Personal",
            "Tags: Home", "A kind friend", "Photos are not included").forEach { assertTrue(text.contains(it)) }
    }

    @Test fun separateFilesContainTheirOwnContent() {
        val files = zipFiles(MarkdownExportFormat.SEPARATE)
        assertEquals(setOf("entries.md", "gratitude.md"), files.keys)
        assertTrue(files.getValue("entries.md").contains("Journal body"))
        assertTrue(files.getValue("gratitude.md").contains("A kind friend"))
    }

    @Test fun perEntryFilesStayDistinctWhenDateAndTitleMatch() {
        val files = zipFiles(MarkdownExportFormat.PER_ENTRY)
        assertEquals(3, files.size)
        assertEquals(2, files.keys.count { it.startsWith("entries/2026-11-21-a-good-day-") })
        assertTrue(files.values.any { it.contains("Journal body") })
        assertTrue(files.values.any { it.contains("Second body") })
        assertTrue(files.getValue("gratitude.md").contains("A kind friend"))
    }

    private fun zipFiles(format: MarkdownExportFormat): Map<String, String> {
        val output = ByteArrayOutputStream()
        MarkdownExportWriter.write(sample, format, output)
        val result = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        return result
    }
}
