package com.aura.ai

import com.aura.ai.core.i18n.AppLanguages
import com.aura.ai.core.text.SpeechLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLanguagesTest {
    @Test fun sixLanguagesInTheirOwnScript() {
        assertEquals(listOf("fa", "en", "ru", "zh", "fr", "ar"), AppLanguages.all.map { it.code })
        assertEquals(listOf("فارسی", "English", "Русский", "简体中文", "Français", "العربية"), AppLanguages.all.map { it.nativeName })
    }
    @Test fun directionIsRtlOnlyForPersianAndArabic() {
        assertEquals(listOf("fa", "ar"), AppLanguages.all.filter { it.rtl }.map { it.code })
        assertTrue(AppLanguages.isRtl("ar-EG")); assertFalse(AppLanguages.isRtl("zh-CN")); assertFalse(AppLanguages.isRtl("ru"))
        AppLanguages.all.forEach { assertEquals(it.rtl, AppLanguages.isRtl(it.code)) }
    }
    @Test fun findAcceptsRegionalAndScriptTags() {
        assertEquals("zh", AppLanguages.find("zh-Hans-CN")?.code); assertEquals("fr", AppLanguages.find("fr_CA")?.code)
        assertEquals(null, AppLanguages.find("ja"))
    }
    @Test fun resolvePrefersAppLocaleThenDeviceThenEnglish() {
        assertEquals("ru", AppLanguages.resolve("ru", "fa").code)
        assertEquals("fa", AppLanguages.resolve("", "fa").code)
        assertEquals("en", AppLanguages.resolve("", "ja").code)
        assertEquals("ar", AppLanguages.resolve("ar,en", "en").code)
    }
}

class SpeechLangTest {
    @Test fun detectsScripts() {
        assertEquals("zh-CN", SpeechLang.detect("你好，世界"))
        assertEquals("ru-RU", SpeechLang.detect("Привет, как дела?"))
        assertEquals("en-US", SpeechLang.detect("This is the first test and it is fine."))
        assertEquals("fr-FR", SpeechLang.detect("Voici une phrase pour le test, et c’est très bien."))
    }
    @Test fun separatesPersianFromArabic() {
        assertEquals("fa-IR", SpeechLang.detect("سلام، این یک آزمایش است و چطور هستید؟"))
        assertEquals("ar", SpeechLang.detect("مرحبًا، هذا اختبار للقراءة الصوتية"))
    }
    @Test fun emptyOrSymbolOnlyTextFollowsTheInterfaceLanguage() {
        assertEquals("fa-IR", SpeechLang.detect("123 ...", "fa")); assertEquals("en-US", SpeechLang.detect("", "ja"))
    }
    @Test fun mixedParagraphsGetOneSegmentPerLanguage() {
        val s = SpeechLang.segments("Hello, this is the intro and it is short.\n\nسلام، این یک آزمایش است.\n\nAnd this is the end of it.")
        assertEquals(listOf("en-US", "fa-IR", "en-US"), s.map { it.tag })
    }
    @Test fun neighbouringParagraphsOfTheSameLanguageMerge() {
        val s = SpeechLang.segments("The first paragraph is here.\n\nThe second paragraph is here too.")
        assertEquals(1, s.size)
    }
}

class WindowSizeTest {
    @Test fun breakpointsMatchMaterial() {
        assertEquals(com.aura.ai.core.ui.WindowClass.COMPACT, com.aura.ai.core.ui.WindowSize.classFor(360))
        assertEquals(com.aura.ai.core.ui.WindowClass.COMPACT, com.aura.ai.core.ui.WindowSize.classFor(599))
        assertEquals(com.aura.ai.core.ui.WindowClass.MEDIUM, com.aura.ai.core.ui.WindowSize.classFor(600))
        assertEquals(com.aura.ai.core.ui.WindowClass.MEDIUM, com.aura.ai.core.ui.WindowSize.classFor(839))
        assertEquals(com.aura.ai.core.ui.WindowClass.EXPANDED, com.aura.ai.core.ui.WindowSize.classFor(840))
    }
    @Test fun contentWidthGrowsWithWindowButStaysReadable() {
        val w = com.aura.ai.core.ui.WindowClass.values().map { com.aura.ai.core.ui.WindowSize.maxContentDp(it) }
        assertEquals(w.sorted(), w); assertTrue(w.max() <= 800)
    }
}
