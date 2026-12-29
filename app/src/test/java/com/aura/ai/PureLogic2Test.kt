package com.aura.ai

import com.aura.ai.core.doc.*
import com.aura.ai.core.img.ImageMath
import com.aura.ai.data.backup.*
import com.aura.ai.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun zip(vararg files: Pair<String, String>): ByteArray {
    val bo = ByteArrayOutputStream()
    ZipOutputStream(bo).use { z -> files.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() } }
    return bo.toByteArray()
}

class DocExtractTest {
    @Test fun utf8TextAndBom() = assertEquals("سلام", DocExtract.extract("a.txt", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "سلام".toByteArray()).text)
    @Test fun invalidUtf8FallsBackWithoutCrash() = assertEquals(3, DocExtract.decodeText(byteArrayOf(0xE9.toByte(), 0xE8.toByte(), 0xFF.toByte())).length)
    @Test fun csvJsonXmlKeptVerbatim() {
        assertEquals("a,b\n1,2", DocExtract.extract("t.csv", "a,b\n1,2".toByteArray()).text)
        assertEquals("{\"k\":1}", DocExtract.extract("t.json", "{\"k\":1}".toByteArray()).text)
        assertEquals("<a>1</a>", DocExtract.extract("t.xml", "<a>1</a>".toByteArray()).text)
    }
    @Test fun htmlStripsScriptsAndDecodes() {
        val t = DocExtract.extract("p.html", "<html><head><title>x</title></head><body><script>evil()</script><h1>Hi &amp; bye</h1><p>سلام&nbsp;دنیا</p></body></html>".toByteArray()).text
        assertEquals("Hi & bye\nسلام دنیا", t)
    }
    @Test fun unsupportedExtensionIsRejected() {
        try { DocExtract.extract("a.exe", byteArrayOf(1)); fail() } catch (e: UnsupportedDocException) { }
    }
    @Test fun docx() {
        val xml = """<w:document><w:body><w:p><w:r><w:t>Hello</w:t></w:r><w:r><w:t xml:space="preserve"> سلام</w:t></w:r></w:p><w:p><w:r><w:t>A &amp; B</w:t></w:r></w:p></w:body></w:document>"""
        assertEquals("Hello سلام\nA & B", DocExtract.extract("d.docx", zip("word/document.xml" to xml)).text)
    }
    @Test fun notAnOfficeFile() {
        try { DocExtract.extract("d.docx", "plain".toByteArray()); fail() } catch (e: UnsupportedDocException) { }
    }
    @Test fun xlsxPlacesCellsByColumn() {
        val wb = """<workbook><sheets><sheet name="Data" sheetId="1"/></sheets></workbook>"""
        val ss = """<sst><si><t>Name</t></si><si><t>نام</t></si></sst>"""
        val sh = """<worksheet><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="s"><v>1</v></c></row><row r="2"><c r="A2"><v>42</v></c><c r="B2" t="inlineStr"><is><t>x</t></is></c></row></sheetData></worksheet>"""
        assertEquals("## Data\nName\t\tنام\n42\tx", DocExtract.extract("s.xlsx", zip("xl/workbook.xml" to wb, "xl/sharedStrings.xml" to ss, "xl/worksheets/sheet1.xml" to sh)).text)
    }
}

class DocPackerTest {
    @Test fun pdfPagesKeepReferences() {
        val r = DocPacker.pack(listOf(ExtractedDoc("a.pdf", "", listOf("one", "two"))), 10_000)
        assertTrue(r.text.contains("[Attached document: a.pdf — 2 pages]")); assertTrue(r.text.contains("[Page 2]\ntwo")); assertTrue(r.truncated.isEmpty())
    }
    @Test fun truncationIsDeclaredNotSilent() {
        val pages = (1..10).map { "p$it " + "x".repeat(100) }
        val r = DocPacker.pack(listOf(ExtractedDoc("big.pdf", "", pages)), 400)
        assertEquals(listOf("big.pdf"), r.truncated); assertTrue(r.text.contains("truncated: pages 1–")); assertTrue(r.text.length <= 700)
    }
    @Test fun plainTextTruncation() {
        val r = DocPacker.pack(listOf(ExtractedDoc("t.txt", "y".repeat(1000))), 300)
        assertTrue(r.text.contains("[… truncated")); assertEquals(listOf("t.txt"), r.truncated)
    }
    @Test fun secondDocDroppedWhenBudgetGone() {
        val r = DocPacker.pack(listOf(ExtractedDoc("a.txt", "y".repeat(200)), ExtractedDoc("b.txt", "z")), 240)
        assertTrue("b.txt" in r.truncated)
    }
}

class ImageMathTest {
    @Test fun fitKeepsAspectAndNeverUpscales() {
        assertEquals(1280 to 960, ImageMath.fit(4000, 3000, 1280)); assertEquals(800 to 600, ImageMath.fit(800, 600, 1280))
    }
    @Test fun sampleSizeKeepsEnoughPixels() { assertEquals(2, ImageMath.sampleSize(4000, 3000, 1280)); assertEquals(1, ImageMath.sampleSize(1000, 1000, 1280)) }
}

class PromptTest {
    @Test fun composeOrderAndMemoryGate() {
        assertEquals("A\n\nB\n\nFacts the user asked you to remember:\n- m1", PromptComposer.compose("A", " B ", listOf("m1", " "), true))
        assertEquals("A", PromptComposer.compose("A", null, listOf("m1"), false))
        assertEquals(null, PromptComposer.compose(null, "", emptyList(), true))
    }
    @Test fun templateVariables() {
        assertEquals(listOf("text", "lang"), PromptTemplate.variables("Translate {{text}} to {{ lang }} then {{text}}"))
        assertEquals("Translate hi to فارسی {{x}}", PromptTemplate.fill("Translate {{text}} to {{lang}} {{x}}", mapOf("text" to "hi", "lang" to "فارسی")))
    }
}

class AutoModelTest {
    private fun c(id: String, p: Double? = null, ctx: Int? = null, img: Boolean? = null, base: String = "https://api.x.com/v1", type: ProviderType = ProviderType.OPENAI_COMPATIBLE) =
        AutoCandidate("p", type, base, ModelInfo(id, id, contextLength = ctx, promptPrice = p, completionPrice = p,
            inputModalities = when (img) { true -> listOf("text", "image"); false -> listOf("text"); null -> emptyList() }))
    private fun pick(cs: List<AutoCandidate>, n: AutoNeeds = AutoNeeds(false, 1000), p: AutoPrefs) = AutoModel.choose(cs, n, p)
    private fun id(r: AutoResult) = (r as AutoResult.Chosen).candidate.model.id

    @Test fun freeOnlyNeverPicksPaidOrUnknown() {
        val r = pick(listOf(c("paid", 0.001), c("unknown"), c("free", 0.0)), p = AutoPrefs(true, CostPref.BEST_CONTEXT))
        assertEquals("free", id(r))
        assertEquals(AutoResult.None(AutoFail.NO_FREE_MODEL), pick(listOf(c("paid", 0.001), c("unknown")), p = AutoPrefs(true, CostPref.CHEAPEST)))
    }
    @Test fun imagesNeedConfirmedVision() {
        assertEquals("v", id(pick(listOf(c("u"), c("t", img = false), c("v", img = true)), AutoNeeds(true, 100), AutoPrefs(false, CostPref.CHEAPEST))))
        assertEquals(AutoResult.None(AutoFail.NO_VISION_MODEL), pick(listOf(c("u")), AutoNeeds(true, 100), AutoPrefs(false, CostPref.CHEAPEST)))
    }
    @Test fun contextRequirementFilters() {
        assertEquals("big", id(pick(listOf(c("small", 0.0, 4000), c("big", 0.0, 128000)), AutoNeeds(false, 50_000), AutoPrefs(false, CostPref.CHEAPEST))))
        assertEquals(AutoResult.None(AutoFail.CONTEXT_TOO_SMALL), pick(listOf(c("small", 0.0, 4000)), AutoNeeds(false, 50_000), AutoPrefs(false, CostPref.CHEAPEST)))
        assertEquals("unk", id(pick(listOf(c("unk", 0.0)), AutoNeeds(false, 1000), AutoPrefs(false, CostPref.CHEAPEST))))
        assertEquals(AutoResult.None(AutoFail.CONTEXT_TOO_SMALL), pick(listOf(c("unk", 0.0)), AutoNeeds(false, 30_000), AutoPrefs(false, CostPref.CHEAPEST)))
    }
    @Test fun costPreferences() {
        val cs = listOf(c("mid", 0.001, 8000), c("cheap", 0.0001, 4000), c("ctx", 0.01, 200000), c("unk", null, 999999))
        assertEquals("cheap", id(pick(cs, p = AutoPrefs(false, CostPref.CHEAPEST))))
        assertEquals("unk", id(pick(cs, p = AutoPrefs(false, CostPref.BEST_CONTEXT))))
    }
    @Test fun balancedUsesOnlyMeasuredLatencyAndFavorites() {
        val cs = listOf(c("a", 0.001, 8000), c("b", 0.001, 8000))
        assertEquals("b", id(pick(cs, p = AutoPrefs(false, CostPref.BALANCED, latencyMs = mapOf("p|a" to 900L, "p|b" to 300L)))))
        assertEquals("a", id(pick(cs, p = AutoPrefs(false, CostPref.BALANCED, favorites = setOf("p|a"), latencyMs = mapOf("p|b" to 1L)))))
        assertEquals("a", id(pick(cs, p = AutoPrefs(false, CostPref.BALANCED)))) // no measurements: deterministic tie-break, no claim of speed
    }
    @Test fun localModelsCountAsFree() = assertEquals("o", id(pick(listOf(c("o", null, null, null, "http://192.168.1.2:11434", ProviderType.OLLAMA)), p = AutoPrefs(true, CostPref.CHEAPEST))))
    @Test fun compatUnknownIsNotNo() { assertEquals(Compat.UNKNOWN, ModelCompat.images(ModelInfo("x", "x"))); assertEquals(Compat.NO, ModelCompat.images(ModelInfo("x", "x", inputModalities = listOf("text")))) }
}

class BackupTest {
    private fun sample() = Backup(
        123, listOf(BConversation("c1", "سلام", 1, 2, "p1", "m", "sys", "a1", true)),
        listOf(BMessage("m1", "c1", "user", "متن \"quoted\"\nline2", 1, null), BMessage("m2", "c1", "assistant", "ok", 2, "mdl")),
        listOf(BProvider("p1", "OR", "openai_compatible", "https://x/v1", "m", "X: y", 60, 0.5, null, true, true, "default", "", "")),
        listOf(BAssistant("a1", "Mine", "d", "prompt", "p1", "m", null, null, "star", false, false), BAssistant("b1", "General", "", "", null, null, null, null, "sparkle", true, true)),
        listOf(BMemory("mem1", "likes tea", true, 5)), listOf(BPrompt("pr1", "T", "", "Hi {{x}}", "Work", true)),
        listOf(BAttachment("at1", "m1", "pdf", "f.pdf", "application/pdf", 10, 3)),
    )
    private val none = ExistingIds(emptySet(), emptySet(), emptySet(), emptySet(), emptySet(), emptySet(), emptySet())

    @Test fun roundTripLossless() { val r = BackupCodec.decode(BackupCodec.encode(sample())); assertEquals(sample(), r.backup); assertEquals(0, r.droppedInvalid) }
    @Test fun noApiKeyFieldExists() = assertFalse(BackupCodec.encode(sample()).contains("apiKey", ignoreCase = true))
    @Test fun rejectsForeignAndFutureFiles() {
        for (bad in listOf("nope", "[]", "{\"format\":\"other\",\"version\":1}", "{\"format\":\"aura-ai-backup\",\"version\":99}", "{\"format\":\"aura-ai-backup\"}")) {
            try { BackupCodec.decode(bad); fail("accepted $bad") } catch (e: BackupException) { }
        }
    }
    @Test fun dropsInvalidRowsAndOrphans() {
        val j = """{"format":"aura-ai-backup","version":1,"conversations":[{"id":"c1","title":"t"},{"title":"noid"}],
            "messages":[{"id":"m1","conversationId":"c1","role":"user","content":"hi"},{"id":"m2","conversationId":"ghost","role":"user","content":"x"},{"id":"m3","conversationId":"c1","role":"system","content":"x"}]}"""
        val r = BackupCodec.decode(j)
        assertEquals(1, r.backup.conversations.size); assertEquals(1, r.backup.messages.size); assertEquals(3, r.droppedInvalid)
    }
    @Test fun skipModeLeavesExistingAndTheirMessages() {
        val ex = none.copy(conversations = setOf("c1"), prompts = setOf("pr1"))
        val p = ImportPlanner.plan(sample(), ex, DuplicateMode.SKIP) { "new" }
        assertTrue(p.backup.conversations.isEmpty()); assertTrue(p.backup.messages.isEmpty()); assertTrue(p.backup.attachments.isEmpty()); assertTrue(p.backup.prompts.isEmpty())
        assertEquals(1, p.backup.providers.size); assertEquals(1, p.backup.memories.size)
        assertEquals(listOf("a1"), p.backup.assistants.map { it.id }) // built-in never imported
    }
    @Test fun copyModeRemapsReferences() {
        var n = 0
        val ex = none.copy(conversations = setOf("c1"), messages = setOf("m1"), providers = setOf("p1"))
        val p = ImportPlanner.plan(sample(), ex, DuplicateMode.COPY) { "n${++n}" }.backup
        val c = p.conversations.single()
        assertTrue(c.id.startsWith("n")); assertTrue(c.providerId!!.startsWith("n")); assertEquals(c.providerId, p.providers.single().id)
        assertTrue(p.messages.all { it.conversationId == c.id }); assertEquals(p.messages.first { it.content.startsWith("متن") }.id, p.attachments.single().messageId)
        assertEquals(p.providers.single().id, p.assistants.single().providerId)
        assertEquals(p.messages.map { it.id }.toSet().size, 2)
    }
    @Test fun cleanImportAddsEverythingExceptBuiltIns() {
        val p = ImportPlanner.plan(sample(), none, DuplicateMode.SKIP) { "x" }
        assertEquals(1 + 2 + 1 + 1 + 1 + 1 + 1, p.added); assertEquals(1, p.skipped)
        assertFalse(p.backup.providers.single().isDefault)
    }
}

class SpeechTextTest {
    @Test fun stripsMarkdownAndCode() {
        val t = com.aura.ai.core.text.SpeechText.clean("# عنوان\nمتن **مهم** با [لینک](https://a.b) و `x`\n```kotlin\nval a = 1\n```\n- یک\n- two")
        assertEquals("عنوان. متن مهم با لینک و x. code omitted. یک. two", t)
    }
    @Test fun chunkingRespectsLimitAndKeepsText() {
        val s = (1..50).joinToString(" ") { "Sentence number $it." }
        val c = com.aura.ai.core.text.SpeechText.chunks(s, 200)
        assertTrue(c.all { it.length <= 200 }); assertEquals(s.replace(" ", ""), c.joinToString("").replace(" ", ""))
    }
}
