package uz.assistent.domain

import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.tools.DocumentRag

class DocumentRagTest {
    @Test
    fun selectsMostRelevantChunksFromLargeDocument() {
        val filler = "Bu umumiy matn bo'lagi bo'lib unda kundalik yangiliklar va tarixiy ma'lumotlar keltirilgan. ".repeat(15)
        val target = "Samarqand viloyatidagi 2026-yil byudjet rejasi bo'yicha soliq imtiyozlari 18 foizga oshirildi va IT-park grantlari ajratildi."
        val bigDoc = buildString {
            appendLine("Kirish qismi: Umumiy yillik hisobot.")
            repeat(6) { appendLine(filler) }
            appendLine(target)
            repeat(6) { appendLine(filler) }
        }
        val selected = DocumentRag.selectRelevantContext(bigDoc, "Samarqand byudjet soliq imtiyozlari qancha?", maxChars = 2200)
        assertTrue(selected.contains("18 foizga oshirildi"))
        assertTrue(selected.contains("bo'lak tanlandi"))
    }
}
