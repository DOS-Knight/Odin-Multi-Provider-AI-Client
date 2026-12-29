package com.aura.ai

import com.aura.ai.core.net.Links
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pins branding, attribution and the repository link; also guards the physical message-alignment approach in the source. */
class BrandingTest {
    private fun root(): File = listOf("app/src/main", "src/main").map(::File).first { it.isDirectory }
    private val langs = listOf("values", "values-fa", "values-ru", "values-zh", "values-fr", "values-ar")
    private fun src(rel: String) = File(root(), "java/com/aura/ai/$rel").readText()

    @Test fun repositoryUrlIsExact() = assertEquals("https://github.com/DOS-Knight/Odin-Multi-Provider-AI-Client", Links.REPOSITORY)
    @Test fun aboutOpensTheRepositoryConstantAndShowsNoRawUrl() {
        val about = src("presentation/settings/SettingsScreen.kt")
        assertTrue(about.contains("Links.REPOSITORY"))
        assertTrue("raw URL must not be hard-coded in UI", !about.contains("github.com/DOS-Knight"))
    }
    @Test fun appNameIsOdinInEveryLanguage() = langs.forEach { l ->
        assertTrue(l, File(root(), "res/$l/strings.xml").readText().contains("<string name=\"app_name\">Odin</string>"))
    }
    @Test fun noObsoleteBrandingRemains() = langs.forEach { l ->
        val t = File(root(), "res/$l/strings.xml").readText()
        assertTrue("$l has 2AR", !t.contains("2AR")); assertTrue("$l has AURA", !t.contains("AURA"))
    }
    @Test fun creatorLineIsExact() = assertTrue(File(root(), "res/values/strings.xml").readText().contains(">Created by Amir Ali Rezaei<"))
    @Test fun githubLabelIsLocalizedInEveryLanguage() = langs.forEach { l ->
        assertTrue(l, File(root(), "res/$l/strings.xml").readText().contains("name=\"github_repository\""))
    }
    @Test fun messageRowIsPinnedToPhysicalSides() {
        val chat = src("presentation/chat/ChatScreen.kt")
        val item = chat.substring(chat.indexOf("private fun MessageItem"))
        assertTrue("message layout must be LTR so user=right / assistant=left in every language", item.contains("LocalLayoutDirection provides LayoutDirection.Ltr"))
        assertTrue("content must re-provide the real direction", item.contains("LocalLayoutDirection provides textDirection"))
    }
}
