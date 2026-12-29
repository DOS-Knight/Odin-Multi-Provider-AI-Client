package com.aura.ai

import com.aura.ai.core.ocr.OcrPlan
import com.aura.ai.core.ocr.OcrScript
import com.aura.ai.core.ocr.OcrEngineKind
import com.aura.ai.core.ocr.OcrReadiness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPlanTest {
    @Test fun latinAndChineseAreSupported() {
        assertEquals(OcrScript.LATIN, OcrPlan.scriptFor("en")); assertEquals(OcrScript.LATIN, OcrPlan.scriptFor("fr-CA"))
        assertEquals(OcrScript.CHINESE, OcrPlan.scriptFor("zh-Hans")); assertEquals(OcrScript.CHINESE, OcrPlan.scriptFor("ZH_CN"))
    }
    @Test fun persianArabicRussianRouteToTesseract() {
        assertEquals(OcrScript.PERSIAN, OcrPlan.scriptFor("fa-IR")); assertEquals(OcrScript.ARABIC, OcrPlan.scriptFor("ar-EG")); assertEquals(OcrScript.RUSSIAN, OcrPlan.scriptFor("ru"))
        listOf(OcrScript.PERSIAN, OcrScript.ARABIC, OcrScript.RUSSIAN).forEach { assertEquals(OcrEngineKind.TESSERACT, it.engine) }
        listOf(OcrScript.LATIN, OcrScript.CHINESE).forEach { assertEquals(OcrEngineKind.MLKIT, it.engine) }
    }
    @Test fun unknownLanguagesAreNotClaimed() {
        listOf("ja", "ko", "hi", "he", "th").forEach { assertEquals(null, OcrPlan.scriptFor(it)) }
    }
    @Test fun tesseractScriptsNeedLanguageDataButMlKitDoesNot() {
        assertEquals(OcrReadiness.Ready, OcrPlan.readiness(OcrScript.LATIN, emptyList()))
        assertEquals(OcrReadiness.NeedsLanguageData("fas.traineddata"), OcrPlan.readiness(OcrScript.PERSIAN, listOf("ara.traineddata")))
        assertEquals(OcrReadiness.Ready, OcrPlan.readiness(OcrScript.ARABIC, listOf("ara.traineddata")))
        assertEquals(OcrReadiness.NeedsLanguageData("rus.traineddata"), OcrPlan.readiness(OcrScript.RUSSIAN, emptyList()))
    }
    @Test fun traineddataNamesMapToScripts() {
        assertEquals(OcrScript.PERSIAN, OcrPlan.scriptForTraineddata("fas.traineddata")); assertEquals(OcrScript.RUSSIAN, OcrPlan.scriptForTraineddata("/x/y/rus.traineddata"))
        assertEquals(null, OcrPlan.scriptForTraineddata("eng.traineddata")); assertEquals(null, OcrPlan.scriptForTraineddata("fas.txt"))
        assertEquals(null, OcrPlan.scriptForTraineddata("../fas.traineddata.exe")); assertEquals(null, OcrPlan.scriptForTraineddata("fas_extra.traineddata"))
    }
    @Test fun traineddataValidation() {
        assertEquals(null, OcrPlan.validateTraineddata("ara.traineddata", 1_400_000))
        assertEquals("name", OcrPlan.validateTraineddata("evil.traineddata", 10)); assertEquals("empty", OcrPlan.validateTraineddata("ara.traineddata", 0))
        assertEquals("size", OcrPlan.validateTraineddata("ara.traineddata", OcrPlan.MAX_TRAINEDDATA_BYTES + 1))
    }
    @Test fun pickerOffersEveryScriptOnce() {
        assertEquals(5, OcrPlan.offered.size); assertEquals(OcrPlan.offered.toSet().size, OcrPlan.offered.size)
    }
    @Test fun cleanNormalisesWhitespace() {
        assertEquals("a\n\nb", OcrPlan.clean("a  \r\n\r\n\r\n\r\nb \n"))
        assertEquals("x", OcrPlan.clean("  \n x \n"))
    }
    @Test fun cleanCapsLength() {
        assertEquals(OcrPlan.MAX_TEXT_CHARS, OcrPlan.clean("a".repeat(OcrPlan.MAX_TEXT_CHARS + 50)).length)
    }
    @Test fun assembleMarksPagesAndSkipsBlank() {
        assertEquals("only", OcrPlan.assemble(listOf("only")))
        assertEquals("[Page 1]\none\n\n[Page 3]\nthree", OcrPlan.assemble(listOf("one", "  ", "three")))
    }
    @Test fun pageLimits() {
        assertEquals(20, OcrPlan.pagesToProcess(500)); assertEquals(3, OcrPlan.pagesToProcess(3)); assertEquals(0, OcrPlan.pagesToProcess(-1))
        assertTrue(OcrPlan.truncated(21)); assertTrue(!OcrPlan.truncated(20))
    }
    @Test fun renderSizeCapsAndKeepsAspect() {
        assertEquals(1413 to 2000, OcrPlan.renderSize(595, 842))
        assertEquals(300 to 300, OcrPlan.renderSize(100, 100))
        assertEquals(0 to 0, OcrPlan.renderSize(0, 5))
    }
    @Test fun emptyResultDetection() {
        assertTrue(OcrPlan.isEmptyResult("  \n -- . ")); assertTrue(!OcrPlan.isEmptyResult("a1"))
    }
}
