package com.aura.ai.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.ai.core.text.MathParser
import com.aura.ai.core.text.MathParser.Node
import com.aura.ai.design.*

/**
 * Display math. Layout is done with real Compose composables (stacked fractions, radicals with a vinculum, stacked
 * scripts, aligned matrix columns), always left-to-right regardless of the UI language. If the source uses syntax the
 * parser does not support, the raw LaTeX is shown in a code block instead of pretending it was typeset.
 */
@Composable
fun MathBlock(tex: String, modifier: Modifier = Modifier) {
    val parsed = remember(tex) { MathParser.parse(tex) }
    if (!parsed.ok) { CodeBlock("latex", tex); return }
    val c = Aura
    val description = remember(parsed) { MathParser.toLinear(parsed.root) }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier.fillMaxWidth().clip(Radius.md).background(c.glass)
                .semantics { contentDescription = description }
                .horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 14.dp),
        ) { MathNode(parsed.root, 20.sp, c.text) }
    }
}

@Composable
private fun MathNode(n: Node, size: TextUnit, color: Color) {
    val density = LocalDensity.current
    when (n) {
        is Node.Sym -> if (n.text.isNotEmpty()) Text(
            n.text, color = color, fontSize = size, softWrap = false, fontFamily = LatinFamily,
            fontStyle = if (!n.upright && n.text.length == 1 && n.text[0].isLetter()) FontStyle.Italic else FontStyle.Normal,
            fontWeight = if (n.bold) FontWeight.Bold else FontWeight.Normal,
        )
        is Node.Row -> Row(verticalAlignment = Alignment.CenterVertically) { n.items.forEach { MathNode(it, size, color) } }
        is Node.Frac -> Column(Modifier.width(IntrinsicSize.Max).padding(horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MathNode(n.num, size * 0.88f, color)
            if (n.bar) Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(1.dp).background(color)) else Spacer(Modifier.height(4.dp))
            MathNode(n.den, size * 0.88f, color)
        }
        is Node.Sup -> Row(verticalAlignment = Alignment.CenterVertically) {
            MathNode(n.base, size, color)
            Box(Modifier.offset(y = with(density) { -(size.toDp() * 0.45f) })) { MathNode(n.exp, size * 0.7f, color) }
        }
        is Node.Sub -> Row(verticalAlignment = Alignment.CenterVertically) {
            MathNode(n.base, size, color)
            Box(Modifier.offset(y = with(density) { size.toDp() * 0.3f })) { MathNode(n.sub, size * 0.7f, color) }
        }
        is Node.SubSup -> Row(verticalAlignment = Alignment.CenterVertically) {
            MathNode(n.base, size, color)
            Column(horizontalAlignment = Alignment.Start) {
                MathNode(n.exp, size * 0.7f, color)
                MathNode(n.sub, size * 0.7f, color)
            }
        }
        is Node.Sqrt -> Row(verticalAlignment = Alignment.CenterVertically) {
            n.index?.let { Box(Modifier.offset(y = with(density) { -(size.toDp() * 0.3f) })) { MathNode(it, size * 0.6f, color) } }
            Text("√", color = color, fontSize = size * 1.25f, fontFamily = LatinFamily)
            Box(
                Modifier.drawBehind { drawLine(color, Offset(0f, 1f), Offset(this.size.width, 1f), strokeWidth = 1.5.dp.toPx()) }
                    .padding(start = 2.dp, end = 2.dp, top = 3.dp),
            ) { MathNode(n.body, size, color) }
        }
        is Node.Matrix -> Row(Modifier.height(IntrinsicSize.Min).padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Bracket(n.open, color, left = true)
            val cols = n.rows.maxOfOrNull { it.size } ?: 0
            Row(Modifier.padding(horizontal = 4.dp)) {
                for (col in 0 until cols) {
                    val align = when (n.aligns.getOrNull(col)) { 'l' -> Alignment.Start; 'r' -> Alignment.End; else -> Alignment.CenterHorizontally }
                    // align/aligned: columns come in right|left pairs, tight inside a pair and spaced between pairs; matrices use a uniform gap
                    val gapBefore = when { col == 0 -> 0.dp; n.pairs -> if (col % 2 == 0) 28.dp else 2.dp; else -> 14.dp }
                    Column(Modifier.padding(start = gapBefore), horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(if (n.pairs) 8.dp else 4.dp)) {
                        n.rows.forEach { r -> r.getOrNull(col)?.let { MathNode(it, size, color) } ?: Spacer(Modifier.height(with(density) { size.toDp() })) }
                    }
                }
            }
            Bracket(n.close, color, left = false)
        }
        is Node.Delim -> Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Bracket(n.open, color, left = true)
            Box(Modifier.padding(horizontal = 2.dp)) { MathNode(n.body, size, color) }
            Bracket(n.close, color, left = false)
        }
        is Node.Line -> Box(
            Modifier.drawBehind {
                val y = if (n.over) 1f else this.size.height - 1f
                drawLine(color, Offset(0f, y), Offset(this.size.width, y), strokeWidth = 1.3.dp.toPx())
            }.padding(top = if (n.over) 3.dp else 0.dp, bottom = if (n.over) 0.dp else 3.dp),
        ) { MathNode(n.body, size, color) }
    }
}

@Composable
private fun Bracket(ch: String, color: Color, left: Boolean) {
    if (ch.isEmpty()) return
    Box(Modifier.fillMaxHeight().width(9.dp).drawBehind { drawBracket(ch, color, left) })
}

private fun DrawScope.drawBracket(ch: String, color: Color, left: Boolean) {
    val w = size.width; val h = size.height
    val st = Stroke(width = 1.5.dp.toPx())
    val edge = if (left) w - 1f else 1f          // the side facing the content
    val far = if (left) 1f else w - 1f           // the outer side
    when (ch) {
        "(", ")" -> drawPath(Path().apply { moveTo(edge, 0f); quadraticTo(far - (if (left) 2f else -2f), h / 2f, edge, h) }, color, style = st)
        "|", "∣" -> drawLine(color, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = st.width)
        "‖" -> { drawLine(color, Offset(w * 0.3f, 0f), Offset(w * 0.3f, h), strokeWidth = st.width); drawLine(color, Offset(w * 0.7f, 0f), Offset(w * 0.7f, h), strokeWidth = st.width) }
        "{", "}" -> { // curly brace: two shoulders and a point towards the outside
            val mid = h / 2f; val r = minOf(w * 0.6f, 6.dp.toPx())
            val p = Path().apply {
                moveTo(edge, 0f); quadraticTo(w / 2f, 0f, w / 2f, r)
                lineTo(w / 2f, mid - r); quadraticTo(w / 2f, mid, far, mid)
                quadraticTo(w / 2f, mid, w / 2f, mid + r)
                lineTo(w / 2f, h - r); quadraticTo(w / 2f, h, edge, h)
            }
            drawPath(p, color, style = st)
        }
        "⟨", "⟩" -> { // angle brackets: a chevron pointing outwards
            val p = Path().apply { moveTo(edge, 0f); lineTo(far, h / 2f); lineTo(edge, h) }
            drawPath(p, color, style = st)
        }
        "⌊", "⌋", "⌈", "⌉" -> {
            val top = ch == "⌈" || ch == "⌉"
            val x = edge
            drawLine(color, Offset(x, 0f), Offset(x, h), strokeWidth = st.width)
            val y = if (top) 0f else h
            drawLine(color, Offset(x, y), Offset(far, y), strokeWidth = st.width)
        }
        else -> { // [ ]
            drawLine(color, Offset(edge, 0f), Offset(edge, h), strokeWidth = st.width)
            drawLine(color, Offset(edge, 0f), Offset(far, 0f), strokeWidth = st.width)
            drawLine(color, Offset(edge, h), Offset(far, h), strokeWidth = st.width)
        }
    }
}
