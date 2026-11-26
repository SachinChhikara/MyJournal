package com.myjournal.data

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.security.GeneralSecurityException
import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DraftRepositoryTest {
    @Test fun legacyDraftMigratesAndModifiedCiphertextFailsAuthentication() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.cacheDir, "draft-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = root }
        try {
            val repository = DraftRepository(isolated)
            val directory = File(root, "writing-drafts")
            val legacy = File(directory, "new.json")
            val body = "A fictional legacy draft."
            legacy.writeText("""{"date":"2026-11-04","body":"$body"}""")

            repository.migratePlaintext()
            assertFalse(legacy.exists())
            val encrypted = File(directory, "new.enc")
            val bytes = encrypted.readBytes()
            assertFalse(bytes.toString(Charsets.UTF_8).contains(body))
            assertEquals(body, DraftRepository(isolated).loadNew()?.body)

            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
            encrypted.writeBytes(bytes)
            assertThrows(GeneralSecurityException::class.java) { repository.loadNew() }
        } finally { root.deleteRecursively() }
    }

    @Test fun writingAndPhotoDraftSurviveRepositoryRestartAndClear() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = File(context.cacheDir, "draft-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = root }
        try {
            val page = StagedPage(UUID.randomUUID().toString(), "original.jpg", "image.jpg", "thumb.jpg", 300, 400, "TEST")
            val first = DraftRepository(isolated)
            val draft = WritingDraft(LocalDate.parse("2026-11-04"), "Fictional morning", "A little light.", null, listOf(page), "flowers", page)
            first.saveNew(draft)
            val reopened = DraftRepository(isolated)
            val restored = reopened.loadNew()!!
            assertEquals("Fictional morning", restored.title)
            assertEquals(draft.id, restored.id)
            assertEquals("A little light.", restored.body)
            assertEquals(LocalDate.parse("2026-11-04"), restored.date)
            assertEquals(listOf(page), restored.pages)
            assertEquals("flowers", restored.coverArt)
            assertEquals(page, restored.coverPhoto)
            val id = UUID.randomUUID().toString()
            first.saveEdit(id, "Revised", "A revised fictional note.")
            assertEquals("Revised" to "A revised fictional note.", reopened.loadEdit(id))
            reopened.clearNew(); reopened.clearEdit(id)
            assertNull(DraftRepository(isolated).loadNew())
            assertNull(DraftRepository(isolated).loadEdit(id))
        } finally { root.deleteRecursively() }
    }
}
