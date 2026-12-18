package uz.assistent.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uz.assistent.domain.model.InstalledPhoneApp
import uz.assistent.domain.model.PhoneAppActionKind
import uz.assistent.domain.model.PhoneAppActionPayload
import uz.assistent.domain.model.PhoneAppCatalog
import uz.assistent.domain.model.PhoneAppCategory

class PhoneAppTest {

    @Test
    fun catalogClassifiesPopularAppsAndFallback() {
        val (tgCat, tgActions) = PhoneAppCatalog.classify("org.telegram.messenger", "Telegram")
        assertEquals(PhoneAppCategory.MESSAGING, tgCat)
        assertTrue(PhoneAppActionKind.MESSAGE in tgActions)

        val (mapsCat, mapsActions) = PhoneAppCatalog.classify("com.google.android.apps.maps", "Maps")
        assertEquals(PhoneAppCategory.MAPS_TRAVEL, mapsCat)
        assertTrue(PhoneAppActionKind.NAVIGATE in mapsActions)

        val (ytCat, ytActions) = PhoneAppCatalog.classify("com.google.android.youtube", "YouTube")
        assertEquals(PhoneAppCategory.MEDIA, ytCat)
        assertTrue(PhoneAppActionKind.SEARCH in ytActions)

        val (otherCat, otherActions) = PhoneAppCatalog.classify("com.example.custom", "Custom")
        assertEquals(PhoneAppCategory.OTHER, otherCat)
        assertEquals(listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.SHARE), otherActions)
    }

    @Test
    fun connectedAppsWinTieBreakersAndAliasesMatch() {
        val defaultMaps = InstalledPhoneApp(
            packageName = "com.google.android.apps.maps",
            label = "Maps",
            category = PhoneAppCategory.MAPS_TRAVEL,
            supportedActions = listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.NAVIGATE),
            isConnected = false,
        )
        val connectedYandex = InstalledPhoneApp(
            packageName = "ru.yandex.yandexmaps",
            label = "Yandex Maps",
            category = PhoneAppCategory.MAPS_TRAVEL,
            supportedActions = listOf(PhoneAppActionKind.OPEN, PhoneAppActionKind.NAVIGATE),
            isConnected = true,
        )
        val scoreDefault = PhoneAppCatalog.matchScore(defaultMaps, "xarita")
        val scoreConnected = PhoneAppCatalog.matchScore(connectedYandex, "xarita")
        assertTrue(scoreDefault > 0)
        assertTrue(scoreConnected > scoreDefault)
    }

    @Test
    fun payloadRoundTripAndActionWireAliasesWork() {
        assertEquals(PhoneAppActionKind.MESSAGE, PhoneAppActionKind.fromWire("xabar"))
        assertEquals(PhoneAppActionKind.NAVIGATE, PhoneAppActionKind.fromWire("route"))
        assertEquals(PhoneAppActionKind.CALENDAR, PhoneAppActionKind.fromWire("meeting"))

        val payload = PhoneAppActionPayload(
            packageName = "org.telegram.messenger",
            appLabel = "Telegram",
            action = PhoneAppActionKind.MESSAGE.wireName,
            target = "@demo_user",
            text = "Salom",
        )
        val encoded = Json.encodeToString(PhoneAppActionPayload.serializer(), payload)
        val decoded = Json.decodeFromString(PhoneAppActionPayload.serializer(), encoded)
        assertEquals(payload, decoded)
    }
}
