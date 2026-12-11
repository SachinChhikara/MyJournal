package com.myjournal.data

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CaptureRepositoryTest {
    @Test fun savedEntryCoverCanBeReplacedAndRemoved() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        val root = File(context.cacheDir, "edit-cover-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = root }
        val entries = EntryRepository(db)
        val capture = CaptureRepository(isolated, entries)
        val source = File(root, "fictional-cover.jpg")
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        try {
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            val uri = Uri.fromFile(source)
            val page = capture.stage(uri, "TEST")
            val original = capture.stage(uri, "COVER_PICKER")
            val entry = capture.commit(LocalDate.parse("2026-11-04"), "Fictional entry", listOf(page), "Words",
                coverPhoto = original)
            val replacement = capture.stage(uri, "COVER_PICKER")
            assertTrue(entries.saveContent(entry.id, entry.title, "Updated words", entry.revision))
            assertFalse(capture.saveEntryCover(entry, null, replacement))
            assertEquals(original.thumbnail, entries.load(entry.id)?.coverImageRef)
            assertTrue(capture.stagedFile(replacement.thumbnail).isFile)

            val current = checkNotNull(entries.load(entry.id))
            assertTrue(capture.saveEntryCover(current, null, replacement))
            val updated = checkNotNull(entries.load(entry.id))
            assertEquals(replacement.thumbnail, updated.coverImageRef)
            assertTrue(capture.imageFile(replacement.thumbnail).isFile)
            assertTrue(capture.saveEntryCover(updated, null, null))
            capture.recover()
            assertNull(entries.load(entry.id)?.coverImageRef)
            assertEquals("Updated words", entries.load(entry.id)?.body)
            assertEquals(page.id, entries.pages(entry.id).single().id)
            assertFalse(capture.imageFile(replacement.thumbnail).exists())
        } finally {
            bitmap.recycle()
            db.close()
            root.deleteRecursively()
        }
    }

    @Test fun selectedCoverPhotoSurvivesRestartWithoutBecomingPage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "cover-${UUID.randomUUID()}.db"
        val db = Room.databaseBuilder(context, JournalDatabase::class.java, dbName).build()
        val entries = EntryRepository(db)
        val testRoot = File(context.cacheDir, "cover-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, entries)
        val source = File(context.cacheDir, "cover-source-${UUID.randomUUID()}.jpg")
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(209, 185, 159))
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bitmap.recycle()
        try {
            val photo = capture.stage(Uri.fromFile(source), "COVER_PICKER")
            val entry = capture.commit(LocalDate.parse("2026-11-04"), "My cover", emptyList(), "Words", entryId = UUID.randomUUID().toString(), coverPhoto = photo)
            assertTrue(entries.pages(entry.id).isEmpty())
            assertEquals(photo.thumbnail, entries.load(entry.id)?.coverImageRef)
            val savedPhoto = capture.imageFile(photo.thumbnail)
            val jpeg = readJournalImage(savedPhoto)
            assertFalse(savedPhoto.readBytes().contentEquals(jpeg))

            // Simulate a cover saved by the previous version of the app.
            savedPhoto.writeBytes(jpeg)
            capture.recover()
            assertFalse(savedPhoto.readBytes().contentEquals(jpeg))
            assertArrayEquals(jpeg, readJournalImage(savedPhoto))
            db.close()
            val reopened = Room.databaseBuilder(context, JournalDatabase::class.java, dbName).build()
            try { assertEquals(photo.thumbnail, EntryRepository(reopened).load(entry.id)?.coverImageRef) }
            finally { reopened.close() }
        } finally {
            source.delete()
            db.close()
            context.deleteDatabase(dbName)
            testRoot.deleteRecursively()
        }
    }
    @Test fun threePagesKeepChosenDateAndOrder() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "capture-${UUID.randomUUID()}.db"
        val db = Room.databaseBuilder(context, JournalDatabase::class.java, dbName).build()
        val entries = EntryRepository(db)
        val testRoot = File(context.cacheDir, "capture-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, entries)
        capture.recover()
        val source = File(context.cacheDir, "fictional-page.jpg")
        val bitmap = Bitmap.createBitmap(256, 320, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        try {
            val first = capture.stage(Uri.fromFile(source), "TEST")
            val second = capture.stage(Uri.fromFile(source), "TEST")
            val third = capture.stage(Uri.fromFile(source), "TEST")
            val edited = capture.transform(second, Rect(16, 20, 240, 300), 1)
            assertTrue(capture.stagedFile(second.image).exists())
            val ordered = listOf(third, edited, first)
            val entry = capture.commit(LocalDate.parse("2024-04-07"), "Fictional pages", ordered)
            assertEquals("2024-04-07", entries.load(entry.id)?.journalDate)
            val stored = entries.pages(entry.id)
            assertTrue(capture.recover(ordered))
            assertEquals(ordered.map { it.id }, stored.map { it.id })
            assertEquals(listOf(0, 1, 2), stored.map { it.position })
            assertEquals(280, stored[1].width)
            assertTrue(capture.imageFile(stored[1].imageRef).exists())
            assertTrue(capture.imageFile(stored[1].originalRef).exists())
            db.close()
            val reopened = Room.databaseBuilder(context, JournalDatabase::class.java, dbName).build()
            try {
                assertEquals("2024-04-07", EntryRepository(reopened).load(entry.id)?.journalDate)
                assertEquals(ordered.map { it.id }, EntryRepository(reopened).pages(entry.id).map { it.id })
            } finally { reopened.close() }
        } finally {
            source.delete()
            db.close()
            context.deleteDatabase(dbName)
            testRoot.deleteRecursively()
        }
    }

    @Test fun rejectsInvalidDimensions() {
        listOf(0 to 300, 200 to 0, 100 to 300, 10000 to 10000).forEach { (w, h) ->
            try { CaptureRepository.validateDimensions(w, h); fail("Accepted $w x $h") }
            catch (_: IllegalArgumentException) { }
        }
        CaptureRepository.validateDimensions(256, 320)
    }

    @Test fun restartDiscardsUncommittedStaging() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        val testRoot = File(context.cacheDir, "capture-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, EntryRepository(db))
        val source = File(context.cacheDir, "fictional-recovery.jpg")
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        try {
            val staged = capture.stage(Uri.fromFile(source), "TEST")
            assertTrue(capture.stagedFile(staged.image).exists())
            capture.recover(listOf(staged))
            assertTrue(capture.stagedFile(staged.image).exists())
            capture.recover()
            assertFalse(capture.stagedFile(staged.image).exists())
        } finally { source.delete(); db.close(); testRoot.deleteRecursively() }
    }

    @Test fun interruptedCommitRestoresDraftPhotoFromDurableArea() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        val testRoot = File(context.cacheDir, "capture-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, EntryRepository(db))
        val source = File(context.cacheDir, "fictional-interrupted.jpg")
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        try {
            val page = capture.stage(Uri.fromFile(source), "TEST")
            val moved = File(testRoot, "journal-images/durable/${page.image}")
            assertTrue(capture.stagedFile(page.image).renameTo(moved))
            assertFalse(capture.recover(listOf(page)))
            assertTrue(capture.stagedFile(page.image).exists())
            assertFalse(moved.exists())
        } finally { source.delete(); db.close(); testRoot.deleteRecursively() }
    }

    @Test fun failedCommitKeepsDraftAndCreatesNoEntry() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        val testRoot = File(context.cacheDir, "capture-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, EntryRepository(db))
        val source = File(context.cacheDir, "fictional-failed-commit.jpg")
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        try {
            val page = capture.stage(Uri.fromFile(source), "TEST")
            try { capture.commit(LocalDate.parse("2026-01-01"), null, listOf(page, page)); fail("Expected duplicate file failure") }
            catch (_: IllegalArgumentException) { }
            assertTrue(capture.stagedFile(page.image).exists())
            assertTrue(EntryRepository(db).range(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-01")).isEmpty())
        } finally { source.delete(); db.close(); testRoot.deleteRecursively() }
    }

    @Test fun invalidImageLeavesNoStagedCopy() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        val testRoot = File(context.cacheDir, "capture-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, EntryRepository(db))
        val bad = File(context.cacheDir, "fictional-invalid.jpg").apply { writeText("not an image") }
        try {
            try { capture.stage(Uri.fromFile(bad), "TEST"); fail("Expected invalid image") }
            catch (_: IllegalArgumentException) { }
            assertTrue(File(testRoot, "journal-images/staging").listFiles().isNullOrEmpty())
        } finally { bad.delete(); db.close(); testRoot.deleteRecursively() }
    }

    @Test fun orientationIsNormalizedAndLocationExifRemoved() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JournalDatabase::class.java).build()
        val testRoot = File(context.cacheDir, "capture-test-${UUID.randomUUID()}").also { it.mkdirs() }
        val isolated = object : ContextWrapper(context) { override fun getFilesDir(): File = testRoot }
        val capture = CaptureRepository(isolated, EntryRepository(db))
        val source = File(context.cacheDir, "fictional-exif.jpg")
        val bitmap = Bitmap.createBitmap(256, 320, Bitmap.Config.ARGB_8888)
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        ExifInterface(source.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "0/1,0/1,0/1")
            saveAttributes()
        }
        try {
            val page = capture.stage(Uri.fromFile(source), "TEST")
            assertEquals(320, page.width)
            assertEquals(256, page.height)
            val storedExif = ExifInterface(capture.stagedFile(page.original).path)
            assertNull(storedExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        } finally { source.delete(); db.close(); testRoot.deleteRecursively() }
    }
}
