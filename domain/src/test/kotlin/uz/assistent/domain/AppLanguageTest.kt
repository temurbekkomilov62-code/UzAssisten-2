package uz.assistent.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import uz.assistent.domain.model.AppLanguage
import uz.assistent.domain.model.AppSettings

class AppLanguageTest {
    @Test
    fun defaultsAreSystemLanguage() {
        assertEquals(AppLanguage.SYSTEM, AppSettings().language)
        assertEquals("", AppLanguage.SYSTEM.tag)
    }

    @Test
    fun tagsMatchLocales() {
        assertEquals("uz", AppLanguage.UZ.tag)
        assertEquals("ru", AppLanguage.RU.tag)
        assertEquals("en", AppLanguage.EN.tag)
    }
}
