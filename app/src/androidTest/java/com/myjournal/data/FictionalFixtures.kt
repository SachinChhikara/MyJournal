package com.myjournal.data

import java.time.LocalDate

object FictionalFixtures {
    fun entry(id: String = "00000000-0000-0000-0000-000000000001", notebookId: String? = null) =
        EntryEntity(id, LocalDate.parse("2026-01-01").toString(), "Fictional sample", 1L, 1L, notebookId, "JOURNAL")
    fun notebook(id: String = "00000000-0000-0000-0000-000000000002") =
        NotebookEntity(id, "Fictional notebook", null, 0)
}
