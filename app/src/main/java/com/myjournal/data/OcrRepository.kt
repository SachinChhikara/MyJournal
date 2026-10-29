package com.myjournal.data

import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class OcrRepository(private val db: JournalDatabase, private val capture: CaptureRepository) {
    suspend fun load(pageId: String): OcrPageEntity? = db.ocr().get(pageId)

    suspend fun recognize(page: PageImageEntity): OcrPageEntity {
        val file = capture.imageFile(page.imageRef)
        val bitmap = withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Page image unavailable" }
            val sample = generateSequence(1) { it * 2 }.first { maxOf(bounds.outWidth, bounds.outHeight) / it <= 3000 }
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: error("Page image unavailable")
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val text = try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).await().text
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
        val result = OcrPageEntity(page.id, text, "mlkit-text-v2-draft", page.imageRevision, System.currentTimeMillis())
        db.ocr().save(result)
        return result
    }

    suspend fun saveReviewed(page: PageImageEntity, text: String): OcrPageEntity {
        val result = OcrPageEntity(page.id, text, "reviewed", page.imageRevision, System.currentTimeMillis())
        db.ocr().save(result)
        return result
    }
}
