package com.myjournal.data

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedJournalTest {
    @Test fun migratesPlaintextAndRestoresBackupWithIndependentDatabaseKey() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sandbox = File(context.cacheDir, "encrypted-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val original = IsolatedJournalContext(context, File(sandbox, "original"))
        val replacement = IsolatedJournalContext(context, File(sandbox, "replacement"))
        val backup = File(sandbox, "journal.mjbackup")
        val phrase = "fictional lavender anemone 2026"
        val privateText = "Fictional private entry"
        val privateDraft = "Fictional unsaved draft"
        val sourcePhoto = File(sandbox, "source.jpg")
        val bitmap = android.graphics.Bitmap.createBitmap(160, 160, android.graphics.Bitmap.Config.ARGB_8888)
        sourcePhoto.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }
        bitmap.recycle()
        try {
            val legacy = Room.databaseBuilder(original, JournalDatabase::class.java, "journal.db").build()
            val entry = try {
                EntryRepository(legacy).create(LocalDate.parse("2026-11-26"), "Fictional", body = privateText)
            } finally {
                legacy.close()
            }
            lateinit var photoRef: String
            lateinit var photoBytes: ByteArray
            EncryptedJournalDatabase.open(original).useJournal { db ->
                assertEquals(privateText, EntryRepository(db).load(entry.id)?.body)
                assertFalse(original.getDatabasePath("journal.db").exists())
                assertFalse(original.getDatabasePath(EncryptedJournalDatabase.ENCRYPTED).readBytes()
                    .take(16).toByteArray().toString(Charsets.UTF_8).startsWith("SQLite format"))
                val capture = CaptureRepository(original, EntryRepository(db))
                val page = capture.stage(Uri.fromFile(sourcePhoto), "TEST")
                capture.commit(LocalDate.parse("2026-11-26"), "Fictional photo", listOf(page))
                photoRef = page.image
                photoBytes = readJournalImage(capture.imageFile(photoRef))
                DraftRepository(original).saveNew(WritingDraft(body = privateDraft))
                OrganizationRepository(db).addTagToEntry(entry.id, "Fictional tag")
                JournalBackup.save(original, Uri.fromFile(backup), phrase)
            }
            val oldPassword = EncryptedJournalDatabase.password(original)
            assertTrue(File(sandbox, "original").deleteRecursively())
            EncryptedJournalDatabase.open(replacement).useJournal { db ->
                assertNotEquals(oldPassword, EncryptedJournalDatabase.password(replacement))
                val sqlite = db.openHelper.writableDatabase
                val failure = runCatching {
                    JournalBackup.prepareRestore(replacement, Uri.fromFile(backup), "wrong fictional phrase", sqlite)
                }
                assertTrue(failure.isFailure)
                assertTrue(JournalBackup.isEmpty(replacement, sqlite))
                val damaged = File(sandbox, "damaged.mjbackup")
                damaged.writeBytes(backup.readBytes().copyOf(128))
                assertTrue(runCatching {
                    JournalBackup.prepareRestore(replacement, Uri.fromFile(damaged), phrase, sqlite)
                }.isFailure)
                assertTrue(JournalBackup.isEmpty(replacement, sqlite))
                JournalBackup.prepareRestore(replacement, Uri.fromFile(backup), phrase, sqlite)
            }
            EncryptedJournalDatabase.open(replacement).useJournal { db ->
                assertEquals(privateText, EntryRepository(db).load(entry.id)?.body)
                assertEquals(privateDraft, DraftRepository(replacement).loadNew()?.body)
                assertEquals("Fictional tag", db.organization().tagsForEntry(entry.id).single().displayName)
                val capture = CaptureRepository(replacement, EntryRepository(db))
                assertArrayEquals(photoBytes, readJournalImage(capture.imageFile(photoRef)))
                assertTrue(runCatching {
                    JournalBackup.prepareRestore(replacement, Uri.fromFile(backup), phrase, db.openHelper.writableDatabase)
                }.isFailure)
                assertEquals(privateText, EntryRepository(db).load(entry.id)?.body)
            }
        } finally {
            sandbox.deleteRecursively()
        }
        Unit
    }

    @Test fun corruptedDatabaseIsKeptForRecovery() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sandbox = File(context.cacheDir, "corruption-test-${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val isolated = IsolatedJournalContext(context, sandbox)
        try {
            EncryptedJournalDatabase.open(isolated).close()
            val file = isolated.getDatabasePath(EncryptedJournalDatabase.ENCRYPTED)
            val damaged = file.readBytes().apply { this[0] = (this[0].toInt() xor 1).toByte() }
            file.writeBytes(damaged)
            assertTrue(runCatching { EncryptedJournalDatabase.open(isolated).close() }.isFailure)
            assertArrayEquals(damaged, file.readBytes())
        } finally {
            sandbox.deleteRecursively()
        }
    }

    private class IsolatedJournalContext(context: Context, root: File) : ContextWrapper(context) {
        private val databases = File(root, "databases").apply { mkdirs() }
        private val files = File(root, "files").apply { mkdirs() }
        private val noBackup = File(root, "no_backup").apply { mkdirs() }

        override fun getDatabasePath(name: String): File = File(databases, name)
        override fun deleteDatabase(name: String): Boolean =
            android.database.sqlite.SQLiteDatabase.deleteDatabase(getDatabasePath(name))
        override fun getFilesDir(): File = files
        override fun getNoBackupFilesDir(): File = noBackup
    }
}
