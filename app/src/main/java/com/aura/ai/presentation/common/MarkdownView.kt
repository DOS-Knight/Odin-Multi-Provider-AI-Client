package com.aura.ai.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.aura.ai.R
import com.aura.ai.core.text.BidiText
import com.aura.ai.core.text.Markdown
import com.aura.ai.core.text.MathParser
import com.aura.ai.core.text.SyntaxHighlight
import com.aura.ai.design.*

private fun AnnotatedString.Builder.appendScripted(text: String, rtl: Boolean) {
    val t = if (rtl) BidiText.isolateLtrTokens(text) else text
    BidiText.splitRuns(t).forEach { run ->
        withStyle(SpanStyle(fontFamily = if (run.arabicScript) DanaFamily else LatinFamily)) { append(run.text) }
    }
}

@Composable
private fun rememberRich(src: String, rtl: Boolean, mono: Boolean = false): AnnotatedString {
    val c = Aura
    return remember(src, rtl, c) {
        buildAnnotatedString {
            Markdown.parseInline(src).forEach { sp ->
                val st = SpanStyle(
                    fontWeight = if (sp.bold) FontWeight.Bold else null,
                    fontStyle = if (sp.italic) FontStyle.Italic else null,
                )
                when {
                    sp.math != null -> {
                        val parsed = MathParser.parse(sp.math)
                        // Inline math is typeset as linear Unicode (scripts, fractions as a/b, radicals); unsupported syntax is shown as code.
                        if (parsed.ok) withStyle(SpanStyle(fontFamily = LatinFamily, fontStyle = FontStyle.Italic)) {
                            append("${BidiText.LRI}${MathParser.toLinear(parsed.root)}${BidiText.PDI}")
                        } else withStyle(SpanStyle(fontFamily = CodeFamily, background = c.codeBg, fontSize = 0.92.em)) {
                            append("${BidiText.LRI}${sp.math}${BidiText.PDI}")
                        }
                    }
                    sp.code -> withStyle(SpanStyle(fontFamily = CodeFamily, background = c.codeBg, fontSize = 0.92.em)) {
                        append("${BidiText.LRI}${sp.text}${BidiText.PDI}")
                    }
                    sp.link != null -> withLink(
                        LinkAnnotation.Url(sp.link, TextLinkStyles(SpanStyle(color = c.accent, textDecoration = TextDecoration.Underline)))
                    ) { appendScripted(sp.text, rtl) }
                    else -> withStyle(st) { appendScripted(sp.text, rtl) }
                }
            }
        }
    }
}

/**
 * Short text is parsed synchronously (no flicker). Long text, such as a streaming answer that grows many times a second, is parsed on a
 * background thread; the previous result stays on screen until the new one is ready, and superseded parses are cancelled.
 */
@Composable
private fun rememberBlocks(text: String): List<Markdown.Block> {
    if (text.length <= LONG_TEXT) return remember(text) { Markdown.parseBlocks(text) }
    // Parsed long messages are cached, so scrolling an old message back into view never shows an empty frame.
    val state = produceState(initialValue = parsedCache.get(text) ?: emptyList(), text) {
        parsedCache.get(text)?.let { value = it; return@produceState }
        val parsed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Markdown.parseBlocks(text) }
        parsedCache.put(text, parsed); value = parsed
    }
    return state.value
}

private val parsedCache = android.util.LruCache<String, List<Markdown.Block>>(24)
private const val LONG_TEXT = 3000

@Composable
fun MarkdownView(text: String, modifier: Modifier = Modifier) {
    val blocks = rememberBlocks(text)
    val c = Aura
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { b ->
            when (b) {
                is Markdown.Block.Heading -> {
                    val rtl = BidiText.isRtlParagraph(b.text)
                    val style = when (b.level) { 1 -> MaterialTheme.typography.headlineSmall; 2 -> MaterialTheme.typography.titleMedium; else -> MaterialTheme.typography.labelLarge }
                    Text(rememberRich(b.text, rtl), color = c.text, style = style.copy(textDirection = TextDirection.Content, fontWeight = FontWeight.Bold))
                }
                is Markdown.Block.Paragraph -> {
                    val rtl = BidiText.isRtlParagraph(b.text)
                    Text(rememberRich(b.text, rtl), color = c.text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                }
                is Markdown.Block.Code -> CodeBlock(b.lang, b.code)
                is Markdown.Block.ListBlock -> b.items.forEachIndexed { i, item ->
                    val rtl = BidiText.isRtlParagraph(item)
                    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (b.ordered) (if (rtl) "${i + 1}." else "${i + 1}.") else "•", color = c.accent, style = MaterialTheme.typography.bodyLarge)
                            Text(rememberRich(item, rtl), color = c.text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content), modifier = Modifier.weight(1f))
                        }
                    }
                }
                is Markdown.Block.Quote -> {
                    val rtl = BidiText.isRtlParagraph(b.text)
                    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        Row(Modifier.height(IntrinsicSize.Min)) {
                            Box(Modifier.width(3.dp).fillMaxHeight().background(c.accent, Radius.sm))
                            Spacer(Modifier.width(10.dp))
                            Text(rememberRich(b.text, rtl), color = c.textMuted, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                        }
                    }
                }
                is Markdown.Block.Table -> TableBlock(b)
                is Markdown.Block.Math -> MathBlock(b.tex)
                Markdown.Block.Rule -> Box(Modifier.fillMaxWidth().height(1.dp).background(c.borderLo))
            }
        }
    }
}

@Composable
private fun TableBlock(t: Markdown.Block.Table) {
    val c = Aura
    Column(Modifier.fillMaxWidth().clip(Radius.md).border(1.dp, c.borderLo, Radius.md)) {
        (listOf(t.header) + t.rows).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().background(if (r == 0) c.glassStrong else c.glass)) {
                row.forEach { cell ->
                    val rtl = BidiText.isRtlParagraph(cell)
                    Text(
                        rememberRich(cell, rtl), color = c.text, modifier = Modifier.weight(1f).padding(8.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content, fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal),
                    )
                }
            }
        }
    }
}

/** Code is always LTR regardless of UI language. */
@Composable
fun CodeBlock(lang: String, code: String) {
    val c = Aura
    val clip = LocalClipboardManager.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth().clip(Radius.md).background(c.codeBg).border(1.dp, c.borderLo, Radius.md)) {
            Row(Modifier.fillMaxWidth().background(c.glass).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(lang.ifBlank { "code" }, color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                AuraIconButton(Icons.Default.ContentCopy, stringResource(R.string.code_copy), { clip.setText(AnnotatedString(code)) }, tint = c.textMuted, compact = true)
            }
            val colors = Aura
            val highlighted = remember(lang, code, colors) {
                buildAnnotatedString {
                    append(code)
                    SyntaxHighlight.tokenize(lang, code).forEach { t ->
                        val col = when (t.kind) {
                            SyntaxHighlight.Kind.KEYWORD -> colors.accent
                            SyntaxHighlight.Kind.STRING -> colors.success
                            SyntaxHighlight.Kind.COMMENT -> colors.textMuted
                            SyntaxHighlight.Kind.NUMBER -> colors.accent2
                            SyntaxHighlight.Kind.TYPE -> colors.accent2
                            SyntaxHighlight.Kind.TAG -> colors.accent
                            SyntaxHighlight.Kind.ATTR -> colors.accent2
                            SyntaxHighlight.Kind.PLAIN -> null
                        }
                        if (col != null) addStyle(
                            SpanStyle(color = col, fontStyle = if (t.kind == SyntaxHighlight.Kind.COMMENT) FontStyle.Italic else null),
                            t.start, t.end,
                        )
                    }
                }
            }
            SelectionContainer {
                Text(
                    highlighted, color = c.text, modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                    style = TextStyle(fontFamily = CodeFamily, fontSize = 13.sp, lineHeight = 20.sp, textDirection = TextDirection.Ltr), softWrap = false,
                )
            }
        }
    }
}
