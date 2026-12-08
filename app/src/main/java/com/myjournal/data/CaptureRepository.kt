package com.myjournal.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.StatFs
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

data class StagedPage(val id: String, val original: String, val image: String, val thumbnail: String, val width: Int, val height: Int, val source: String)

class CaptureRepository(private val context: Context, private val entries: EntryRepository) {
    private val root = File(context.filesDir, "journal-images")
    private val staging = File(root, "staging")
    private val durable = File(root, "durable")
    private val camera = File(root, "camera")
    init { staging.mkdirs(); durable.mkdirs() }

    fun cameraUri(): Pair<Uri, File> {
        check(camera.isDirectory || camera.mkdirs()) { "Could not prepare camera storage" }
        val file = File(camera, "camera-${UUID.randomUUID()}.jpg")
        return androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.capture", file) to file
    }

    suspend fun stage(uri: Uri, source: String): StagedPage = withContext(Dispatchers.IO) {
        val raw = File(staging, "raw-${UUID.randomUUID()}")
        try {
            val mime = context.contentResolver.getType(uri)
            require(mime == null || mime.startsWith("image/")) { "Choose an image file" }
            var size = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(raw).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        require(size <= MAX_BYTES) { "Image exceeds 30 MB" }
                        require(StatFs(root.path).availableBytes > size * 3 + 8L * 1024 * 1024) { "Not enough free space" }
                        output.write(buffer, 0, n)
                    }
                }
            } ?: error("Image could not be opened")
            require(size > 0) { "Image is empty" }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(raw.path, bounds)
            validateDimensions(bounds.outWidth, bounds.outHeight)
            require(bounds.outWidth.toLong() * bounds.outHeight * 12 < Runtime.getRuntime().maxMemory() * 3 / 4) { "Image exceeds this device's safe processing limit" }
            val bitmap = try { BitmapFactory.decodeFile(raw.path) } catch (_: OutOfMemoryError) { throw IllegalArgumentException("Image exceeds this device's memory limit") }
                ?: error("Unsupported image")
            val orientation = try { ExifInterface(raw.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
            val normalized = try { orient(bitmap, orientation) } catch (_: OutOfMemoryError) { bitmap.recycle(); throw IllegalArgumentException("Image exceeds this device's memory limit") }
            if (normalized !== bitmap) bitmap.recycle()
            val id = UUID.randomUUID().toString()
            val original = "$id-original.jpg"
            val image = "$id-image.jpg"
            val thumbnail = "$id-thumb.jpg"
            try {
                writeJpeg(normalized, File(staging, original), 95)
                writeJpeg(normalized, File(staging, image), 95)
                writeThumbnail(normalized, File(staging, thumbnail))
                StagedPage(id, original, image, thumbnail, normalized.width, normalized.height, source)
            } catch (error: Throwable) {
                listOf(original, image, thumbnail).forEach { File(staging, it).delete() }
                if (error is OutOfMemoryError) throw IllegalArgumentException("Image exceeds this device's memory limit")
                throw error
            } finally { normalized.recycle() }
        } finally { raw.delete() }
    }

    suspend fun transform(page: StagedPage, crop: Rect, quarterTurns: Int): StagedPage = withContext(Dispatchers.IO) {
        val originalFile = File(staging, page.original)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decodeJournalImage(originalFile, bounds)
        require(bounds.outWidth.toLong() * bounds.outHeight * 16 < Runtime.getRuntime().maxMemory() * 3 / 4) { "Image exceeds this device's safe editing limit" }
        val source = try { decodeJournalImage(originalFile) } catch (_: OutOfMemoryError) { throw IllegalArgumentException("Image exceeds this device's memory limit") }
            ?: error("Staged image missing")
        try {
            require(crop.left >= 0 && crop.top >= 0 && crop.right <= source.width && crop.bottom <= source.height && crop.width() >= 32 && crop.height() >= 32) { "Crop is too small" }
            val clipped = Bitmap.createBitmap(source, crop.left, crop.top, crop.width(), crop.height())
            val matrix = Matrix().apply { postRotate(((quarterTurns % 4 + 4) % 4) * 90f) }
            val result = Bitmap.createBitmap(clipped, 0, 0, clipped.width, clipped.height, matrix, true)
            if (result !== clipped) clipped.recycle()
            try {
                val replacementRef = "${UUID.randomUUID()}-image.jpg"
                val thumbRef = "${UUID.randomUUID()}-thumb.jpg"
                val replacement = File(staging, replacementRef)
                val thumb = File(staging, thumbRef)
                try {
                    writeJpeg(result, replacement, 95)
                    writeThumbnail(result, thumb)
                    page.copy(image = replacementRef, thumbnail = thumbRef, width = result.width, height = result.height)
                } catch (error: Throwable) { replacement.delete(); thumb.delete(); throw error }
            } finally { result.recycle() }
        } catch (_: OutOfMemoryError) { throw IllegalArgumentException("Image exceeds this device's memory limit") }
        finally { source.recycle() }
    }

    suspend fun commit(date: LocalDate, title: String?, pages: List<StagedPage>,
        body: String = "", notebookId: String? = null, entryId: String = UUID.randomUUID().toString(),
        coverArt: String? = null, coverPhoto: StagedPage? = null): EntryEntity = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty() || coverPhoto != null) { "Add a page or cover photo" }
        val moved = mutableListOf<Pair<File, File>>()
        try {
            pages.forEach { page ->
                listOf(page.original, page.image, page.thumbnail).forEach { ref ->
                    val from = File(staging, ref)
                    val to = File(durable, ref)
                    require(from.exists() && from.renameTo(to)) { "Could not finalize image" }
                    moved += to to from
                }
            }
            coverPhoto?.let { photo ->
                val from = File(staging, photo.thumbnail)
                val to = File(durable, photo.thumbnail)
                require(from.exists() && from.renameTo(to)) { "Could not finalize cover photo" }
                moved += to to from
            }
            val entry = if (pages.isEmpty()) entries.create(date, title, notebookId, body, entryId, coverArt, coverPhoto?.thumbnail)
                else entries.createWithPages(date, title, pages.mapIndexed { index, page ->
                PageImageEntity(page.id, entryId, index, page.image, page.original, page.thumbnail, page.width, page.height, page.source)
            }, body, notebookId, coverArt, coverPhoto?.thumbnail)
            coverPhoto?.let { photo -> listOf(photo.original, photo.image).forEach { File(staging, it).delete() } }
            entry
        } catch (error: Exception) {
            moved.forEach { (to, from) -> to.renameTo(from) }
            throw error
        }
    }

    fun discardNow(pages: List<StagedPage>) {
        pages.forEach { page -> listOf(page.original, page.image, page.thumbnail).forEach { File(staging, it).delete() } }
    }
    suspend fun discard(pages: List<StagedPage>) = withContext(Dispatchers.IO) { discardNow(pages) }

    suspend fun saveEntryCover(entry: EntryEntity, art: String?, photo: StagedPage?): Boolean =
        withContext(Dispatchers.IO + NonCancellable) {
            if (photo == null) return@withContext entries.saveCover(entry, art, null)

            val staged = stagedFile(photo.thumbnail)
            val destination = imageFile(photo.thumbnail)
            check(!destination.exists() && staged.renameTo(destination)) { "Could not finalize cover photo" }
            var saved = false
            try {
                saved = entries.saveCover(entry, null, photo.thumbnail)
                saved
            } finally {
                if (saved) discardNow(listOf(photo))
                else check(destination.renameTo(staged)) { "Could not restore the unsaved cover photo" }
            }
        }

    suspend fun recover(draftPages: List<StagedPage> = emptyList(), pendingCameraFile: File? = null): Boolean = withContext(Dispatchers.IO) {
        camera.listFiles()?.filter { it != pendingCameraFile }?.forEach { it.delete() }
        val referenced = entries.referencedImageFiles()
        val preserved = draftPages.flatMap { listOf(it.original, it.image, it.thumbnail) }.toSet()
        preserved.filter { it !in referenced }.forEach { ref ->
            val staged = File(staging, ref)
            val moved = File(durable, ref)
            if (!staged.exists() && moved.exists()) moved.renameTo(staged)
        }
        staging.listFiles()?.filter { it.name !in preserved }?.forEach { it.delete() }
        durable.listFiles()?.filter { it.name !in referenced }?.forEach { it.delete() }
        preserved.map(::stagedFile).filter(File::isFile).forEach(::migrateJournalImage)
        referenced.map(::imageFile).filter(File::isFile).forEach(::migrateJournalImage)
        draftPages.isNotEmpty() && draftPages.all { page ->
            page.original in referenced && page.image in referenced && page.thumbnail in referenced
        }
    }

    fun imageFile(ref: String): File {
        require(Regex("[0-9a-f-]{36}-(image|original|thumb)\\.jpg").matches(ref))
        return File(durable, ref)
    }

    fun stagedFile(ref: String): File {
        require(Regex("[0-9a-f-]{36}-(image|original|thumb)\\.jpg").matches(ref))
        return File(staging, ref)
    }

    companion object {
        const val MAX_BYTES = 30L * 1024 * 1024
        fun validateDimensions(width: Int, height: Int) {
            require(width >= 128 && height >= 128 && width <= 10000 && height <= 10000 && width.toLong() * height <= 16_000_000L) { "Image dimensions must be 128–10,000 pixels and at most 16 MP" }
        }
        private fun writeJpeg(bitmap: Bitmap, file: File, quality: Int) {
            val jpeg = ByteArrayOutputStream()
            require(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, jpeg))
            writeJournalImage(file, jpeg.toByteArray())
        }
        private fun writeThumbnail(bitmap: Bitmap, file: File) {
            val scale = minOf(1f, 1024f / maxOf(bitmap.width, bitmap.height))
            val thumb = Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
            try { writeJpeg(thumb, file, 85) } finally { if (thumb !== bitmap) thumb.recycle() }
        }
        private fun orient(bitmap: Bitmap, orientation: Int): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                2 -> matrix.setScale(-1f, 1f)
                3 -> matrix.setRotate(180f)
                4 -> matrix.setScale(1f, -1f)
                5 -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
                6 -> matrix.setRotate(90f)
                7 -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
                8 -> matrix.setRotate(270f)
                else -> return bitmap
            }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    }
}


internal fun decodeJournalImage(file: File, options: BitmapFactory.Options? = null): Bitmap? {
    val jpeg = readJournalImage(file)
    return try {
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)
    } finally {
        jpeg.fill(0)
    }
}

internal fun readJournalImage(file: File): ByteArray =
    JournalFileCipher.decrypt("photo/${file.name}", file.readBytes())

private fun migrateJournalImage(file: File) {
    if (file.inputStream().use { it.read() } == 1) return
    val plaintext = file.readBytes()
    check(plaintext.size >= 2 && plaintext[0] == 0xff.toByte() && plaintext[1] == 0xd8.toByte()) {
        "Invalid journal photo"
    }
    try {
        writeJournalImage(file, plaintext, verify = true)
    } finally {
        plaintext.fill(0)
    }
}

private fun writeJournalImage(file: File, plaintext: ByteArray, verify: Boolean = false) {
    val label = "photo/${file.name}"
    val encrypted = JournalFileCipher.encrypt(label, plaintext)
    if (verify) {
        val verified = JournalFileCipher.decrypt(label, encrypted)
        try {
            check(verified.contentEquals(plaintext)) { "Could not verify encrypted photo" }
        } finally {
            verified.fill(0)
        }
    }
    val atomic = AtomicFile(file)
    val stream = atomic.startWrite()
    try {
        stream.write(encrypted)
        atomic.finishWrite(stream)
    } catch (error: Exception) {
        atomic.failWrite(stream)
        throw error
    }
    check(file.readBytes().contentEquals(encrypted)) { "Could not save encrypted photo" }
}
