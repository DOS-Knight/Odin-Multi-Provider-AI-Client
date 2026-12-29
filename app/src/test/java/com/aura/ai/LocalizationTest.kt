package com.aura.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Reads the real string resources (plain JDK XML, no Android) and checks the six languages stay consistent. Runs from the repo root (script) or the module dir (Gradle). */
class LocalizationTest {
    private val langs = listOf("values", "values-fa", "values-ru", "values-zh", "values-fr", "values-ar")
    private fun resDir(): File = listOf("app/src/main/res", "src/main/res").map(::File).first { it.isDirectory }

    private data class S(val value: String, val translatable: Boolean)
    private fun load(dir: String): Map<String, S> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(resDir(), "$dir/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { i ->
            val n = nodes.item(i)
            n.attributes.getNamedItem("name").nodeValue to S(n.textContent, n.attributes.getNamedItem("translatable")?.nodeValue != "false")
        }
    }
    private val all by lazy { langs.associateWith(::load) }
    private fun keys(l: String) = all.getValue(l).filterValues { it.translatable }.keys

    @Test fun everyLanguageHasTheSameKeys() {
        val base = keys("values")
        langs.drop(1).forEach { l -> assertEquals("$l missing: ${(base - keys(l)).take(5)} extra: ${(keys(l) - base).take(5)}", base, keys(l)) }
    }
    @Test fun noBlankTranslations() {
        langs.forEach { l -> assertTrue("$l has blank values: " + all.getValue(l).filter { it.value.translatable && it.value.value.isBlank() }.keys.take(5), all.getValue(l).none { it.value.translatable && it.value.value.isBlank() }) }
    }
    @Test fun formatPlaceholdersMatchEnglish() {
        val re = Regex("%(\\d+\\$)?[sdf]")
        val en = all.getValue("values")
        langs.drop(1).forEach { l ->
            all.getValue(l).forEach { (k, v) ->
                val e = en[k] ?: return@forEach
                assertEquals("$l/$k placeholders", re.findAll(e.value).map { it.value }.sorted().toList(), re.findAll(v.value).map { it.value }.sorted().toList())
            }
        }
    }
    @Test fun creatorAttributionIsExactAndNotTranslated() {
        val en = all.getValue("values")
        val creator = en.filter { !it.value.translatable }
        assertTrue(creator.values.any { it.value == "Created by Amir Ali Rezaei" }); assertTrue(creator.values.any { it.value == "Designed & Developed with passion." })
        langs.drop(1).forEach { l -> assertTrue("$l must not redefine creator strings", all.getValue(l).none { !it.value.translatable }) }
    }
    @Test fun untranslatedEnglishIsRare() {
        // A translation identical to English is allowed (names, "OK"), but a language that is mostly English means a missing translation pass.
        val en = all.getValue("values")
        listOf("values-ru", "values-zh", "values-ar", "values-fa").forEach { l ->
            val same = all.getValue(l).count { (k, v) -> v.translatable && en[k]?.value == v.value && v.value.any { it.isLetter() } }
            assertTrue("$l: $same strings identical to English", same < 40)
        }
    }
}
