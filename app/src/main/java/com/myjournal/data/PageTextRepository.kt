package com.myjournal.data

class PageTextRepository(private val db: JournalDatabase) {
    suspend fun load(pageId: String): String = db.ocr().get(pageId)?.text.orEmpty()

    suspend fun save(page: PageImageEntity, text: String) {
        db.ocr().save(OcrPageEntity(page.id, text, "reviewed-manual", page.imageRevision, System.currentTimeMillis()))
    }
}
