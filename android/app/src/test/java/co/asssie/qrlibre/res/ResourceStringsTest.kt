package co.asssie.qrlibre.res

import co.asssie.qrlibre.TestStrings
import co.asssie.qrlibre.domain.SpeechStrings
import co.asssie.qrlibre.speaker.SpeakerNotificationStrings
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Guards the shipped translations without an Android runtime.
 *
 * The unit tests run on the JVM, so the resource XML is read straight from the
 * module instead of going through `Context.getString`. That keeps the parity
 * rules (every key, every placeholder in the same order) under test, and also
 * proves that the strings the pure functions are tested with are the strings
 * the app really ships.
 */
class ResourceStringsTest {

    private val resDir = findResDir()

    private fun findResDir(): File {
        val relative = listOf("src/main/res", "app/src/main/res", "android/app/src/main/res")
        return generateSequence(File("").absoluteFile) { it.parentFile }
            .flatMap { dir -> relative.asSequence().map { File(dir, it) } }
            .firstOrNull { File(it, "values/strings.xml").isFile }
            ?: error("cannot find res/values/strings.xml from ${File("").absoluteFile}")
    }

    private val spanish = entries("values")
    private val english = entries("values-en")
    private val chinese = entries("values-zh")

    private fun entries(folder: String): Map<String, Entry> {
        val root = parse(File(resDir, "$folder/strings.xml")).documentElement
        val result = mutableMapOf<String, Entry>()
        for (index in 0 until root.childNodes.length) {
            val node = root.childNodes.item(index)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            when (element.tagName) {
                "string" -> result[element.getAttribute("name")] = Entry(
                    plurals = false,
                    values = mapOf("" to element.textContent.trim()),
                )
                "plurals" -> {
                    val values = mutableMapOf<String, String>()
                    for (i in 0 until element.childNodes.length) {
                        val item = element.childNodes.item(i)
                        if (item.nodeType != Node.ELEMENT_NODE) continue
                        val itemElement = item as Element
                        if (itemElement.tagName == "item") {
                            values[itemElement.getAttribute("quantity")] = itemElement.textContent.trim()
                        }
                    }
                    result[element.getAttribute("name")] = Entry(plurals = true, values = values)
                }
            }
        }
        return result
    }

    private fun parse(file: File) =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

    private data class Entry(val plurals: Boolean, val values: Map<String, String>)

    private fun placeholders(text: String): List<String> =
        Regex("""%(\d+)\$[a-zA-Z]""").findAll(text).map { it.value }.toList()

    @Test
    fun everyDefaultResourceHasAnEnglishAndChineseTranslation() {
        assertEquals("English keys differ from the default file", spanish.keys, english.keys)
        assertEquals("Chinese keys differ from the default file", spanish.keys, chinese.keys)
    }

    @Test
    fun everyTranslationIsNotEmpty() {
        listOf("en" to english, "zh" to chinese).forEach { (locale, entries) ->
            entries.forEach { (key, entry) ->
                entry.values.forEach { (quantity, value) ->
                    assertTrue(
                        "$locale/$key${if (quantity.isEmpty()) "" else "#$quantity"} is empty",
                        value.isNotBlank(),
                    )
                }
            }
        }
    }

    @Test
    fun formatPlaceholdersStayTheSameInEveryLanguage() {
        spanish.forEach { (key, source) ->
            listOf("en" to english, "zh" to chinese).forEach { (locale, translation) ->
                val other = translation.getValue(key)
                assertEquals("$key is a plural in one language only", source.plurals, other.plurals)
                val sharedQuantities = source.values.keys.filter { other.values.containsKey(it) }
                sharedQuantities.forEach { quantity ->
                    assertEquals(
                        "$locale/$key changed the placeholders (quantity '$quantity')",
                        placeholders(source.values.getValue(quantity)),
                        placeholders(other.values.getValue(quantity)),
                    )
                }
            }
        }
    }

    @Test
    fun englishPluralsUseOneAndOtherAndChineseUsesOther() {
        val pluralKeys = spanish.filterValues { it.plurals }.keys

        pluralKeys.forEach { key ->
            assertTrue(
                "English '$key' needs every default quantity",
                english.getValue(key).values.keys.containsAll(spanish.getValue(key).values.keys),
            )
            assertTrue(
                "English '$key' needs one and other",
                english.getValue(key).values.keys.containsAll(listOf("one", "other")),
            )
            assertTrue(
                "Chinese '$key' needs other",
                chinese.getValue(key).values.containsKey("other"),
            )
        }
    }

    @Test
    fun theTextsForAPhoneWithoutADisplayNeverNameOne() {
        val keys = listOf(
            "onboarding_pair_title_phones",
            "onboarding_pair_body_phones",
            "privacy_stays_body_phones",
        )
        listOf("pantalla" to spanish, "display" to english, "屏" to chinese)
            .forEach { (word, entries) ->
                keys.forEach { key ->
                    val text = entries.getValue(key).values.getValue("")
                    assertTrue("$key names the display: $text", !text.contains(word, true))
                }
            }
    }

    @Test
    fun theAppNameNeverChanges() {
        listOf("en" to english, "zh" to chinese).forEach { (locale, entries) ->
            assertEquals("QR Libre", entries.getValue("app_name").values.getValue(""))
        }
    }

    @Test
    fun localeConfigListsSpanishEnglishAndChinese() {
        val root = parse(File(resDir, "xml/locales_config.xml")).documentElement
        val locales = root.getElementsByTagName("locale")
        val names = (0 until locales.length)
            .map { (locales.item(it) as Element).getAttribute("android:name") }
            .toSet()

        assertEquals(setOf("es", "en", "zh"), names)
    }

    @Test
    fun thePureFunctionFixturesAreWhatTheAppShips() {
        assertSpeech("values", TestStrings.spanishSpeech)
        assertSpeech("values-en", TestStrings.englishSpeech)
        assertSpeech("values-zh", TestStrings.chineseSpeech)

        assertNotification("values", TestStrings.spanishNotification)
        assertNotification("values-en", TestStrings.englishNotification)
        assertNotification("values-zh", TestStrings.chineseNotification)
    }

    private fun assertSpeech(folder: String, strings: SpeechStrings) {
        val entries = entries(folder)
        assertEquals("$folder speech_notice_from", strings.noticeFrom, entries.value("speech_notice_from"))
        assertEquals("$folder speech_notice", strings.notice, entries.value("speech_notice"))
        assertEquals(
            "$folder speech_payment_received",
            strings.paymentReceived,
            entries.value("speech_payment_received"),
        )
        assertEquals(
            "$folder receipt_validation_speech",
            strings.paymentValidated,
            entries.value("receipt_validation_speech"),
        )
        assertEquals("$folder speech_currency", strings.currency, entries.value("speech_currency"))
    }

    private fun assertNotification(folder: String, strings: SpeakerNotificationStrings) {
        val entries = entries(folder)
        assertEquals("$folder title", strings.title, entries.value("speaker_notification_title"))
        assertEquals(
            "$folder connected",
            strings.connected,
            entries.value("speaker_notification_connected"),
        )
        assertEquals("$folder searching", strings.searching, entries.value("speaker_notification_searching"))
        assertEquals(
            "$folder announcingLocal",
            strings.announcingLocal,
            entries.value("announce_notification_local"),
        )
        assertEquals("$folder forwarding", strings.forwarding, entries.value("announce_notification_forward"))
    }

    private fun Map<String, Entry>.value(key: String): String =
        getValue(key).values.getValue("")
}
