package com.aura.ai.design

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.aura.ai.core.text.BidiText

/**
 * Layered atmosphere: vertical gradient + two soft radial glows. Static by default. With [ambient] the glows drift very slowly
 * (the shared liquid clock is read in the DRAW phase only, so nothing recomposes) and it falls back to static automatically under
 * reduced motion, power-saver or low-RAM, because the clock is null then.
 */
@Composable
fun AuraBackground(modifier: Modifier = Modifier, ambient: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val c = Aura
    val phase = if (ambient) LocalLiquidPhase.current else null
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(c.bgTop, c.bgBottom)))
            .drawBehind {
                val a = (phase?.value ?: 0f) * 2f * Math.PI.toFloat()
                val dx = if (phase != null) kotlin.math.sin(a) * size.width * 0.06f else 0f
                val dy = if (phase != null) kotlin.math.cos(a) * size.height * 0.04f else 0f
                drawRect(Brush.radialGradient(listOf(c.glowA, Color.Transparent), Offset(size.width * 0.15f + dx, size.height * 0.05f + dy), size.width * 0.9f))
                drawRect(Brush.radialGradient(listOf(c.glowB, Color.Transparent), Offset(size.width * 0.95f - dx, size.height * 0.85f - dy), size.width * 0.8f))
            },
        content = content,
    )
}

/**
 * Translucent glass panel. This is layered translucency with a lit top edge — NOT real backdrop blur
 * (Compose has no cheap backdrop blur; faking one would hurt performance and legibility).
 */
fun Modifier.glass(shape: Shape = Radius.lg, strong: Boolean = false): Modifier = composed {
    val c = Aura
    this
        .shadow(if (strong) 10.dp else 6.dp, shape, ambientColor = c.shadow.copy(if (c.dark) 0.55f else 0.16f), spotColor = c.shadow.copy(if (c.dark) 0.55f else 0.22f))
        .clip(shape)
        .background(if (strong) c.glassStrong else c.glass)
        // delicate reflection: a light wash fading out over the top third of the panel (static, no per-frame cost)
        .drawBehind { drawRect(Brush.verticalGradient(listOf(c.sheen, Color.Transparent), 0f, size.height * 0.45f)) }
        .border(1.dp, Brush.verticalGradient(listOf(c.borderHi, c.borderLo)), shape)
}

/**
 * The chat composer surface: one translucent rounded container with a lit top edge and a hairline border that warms to the accent
 * while the field has focus. No elevation shadow and no blur, so it stays cheap and never becomes an opaque panel.
 */
fun Modifier.glassField(shape: Shape, focused: Boolean): Modifier = composed {
    val c = Aura
    val edge = if (focused) Brush.verticalGradient(listOf(c.accent.copy(0.75f), c.accent.copy(0.30f))) else Brush.verticalGradient(listOf(c.borderHi, c.borderLo))
    this
        .clip(shape)
        .background(c.glassStrong)
        .drawBehind { drawRect(Brush.verticalGradient(listOf(c.sheen, Color.Transparent), 0f, size.height * 0.6f)) }
        .border(1.dp, edge, shape)
}

/** Top bar surface shared by every screen: a faint glass wash fading to transparent, plus a hairline under it. */
fun Modifier.glassHeader(): Modifier = composed {
    val c = Aura
    this
        .background(Brush.verticalGradient(listOf(c.glassStrong, c.glass.copy(alpha = 0f))))
        .drawBehind { drawLine(c.borderLo, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}

/**
 * Glass for repeated list items (chat messages): same translucency, lit top edge and hairline border as [glass], but NO elevation
 * shadow, which is the expensive part when dozens of items are on screen.
 */
fun Modifier.glassFlat(shape: Shape = Radius.lg): Modifier = composed {
    val c = Aura
    this
        .clip(shape)
        .background(c.glass)
        .drawBehind { drawRect(Brush.verticalGradient(listOf(c.sheen, Color.Transparent), 0f, size.height * 0.4f)) }
        .border(1.dp, Brush.verticalGradient(listOf(c.borderHi, c.borderLo)), shape)
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, strong: Boolean = false, onClick: (() -> Unit)? = null, liquid: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = Aura
    var m = modifier
    if (onClick != null) {
        val source = remember { MutableInteractionSource() }
        val press = rememberPressState(source)
        m = m.pressScale(press).glass(Radius.lg, strong).pressGlow(press, c.accent, Radius.lg)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
    } else m = m.glass(Radius.lg, strong)
    if (liquid) m = m.liquid(Radius.lg)
    Column(m.padding(Space.lg), content = content)
}

/** Script-aware text: Arabic-script runs use Dana, everything else the Latin family. Never reorders characters. */
@Composable
fun AuraText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = Aura.text, maxLines: Int = Int.MAX_VALUE) {
    val rtl = remember(text) { BidiText.isRtlParagraph(text) }
    val annotated = remember(text, rtl) { scriptStyled(BidiText.run { if (rtl) isolateLtrTokens(text) else text }) }
    Text(annotated, modifier, color = color, style = style.copy(textDirection = TextDirection.Content), maxLines = maxLines)
}

fun scriptStyled(text: String): AnnotatedString = buildAnnotatedString {
    BidiText.splitRuns(text).forEach { run ->
        withStyle(SpanStyle(fontFamily = if (run.arabicScript) DanaFamily else LatinFamily)) { append(run.text) }
    }
}

@Composable
fun AuraButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, loading: Boolean = false) {
    val c = Aura
    val source = remember { MutableInteractionSource() }
    val press = rememberPressState(source)
    Row(
        modifier.alpha(if (enabled) 1f else 0.5f).pressScale(press).clip(Radius.xl)
            .background(Brush.linearGradient(listOf(c.accent, c.accent2)))
            .pressGlow(press, Color.White, Radius.xl)
            .clickable(enabled = enabled && !loading, interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = Dimens.button).padding(horizontal = Space.xl),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = c.onAccent, strokeWidth = 2.dp)
        else icon?.let { Icon(it, null, tint = c.onAccent, modifier = Modifier.size(18.dp)) }
        if (loading || icon != null) Spacer(Modifier.width(Space.sm))
        Text(text, color = c.onAccent, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun AuraGhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val press = rememberPressState(source)
    Box(
        modifier.alpha(if (enabled) 1f else 0.5f).pressScale(press).glass(Radius.xl).pressGlow(press, Aura.accent, Radius.xl)
            .clickable(enabled = enabled, interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = Dimens.touch).padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Aura.text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun AuraIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Aura.text, enabled: Boolean = true, compact: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val press = rememberPressState(source)
    Box(
        modifier.size(if (compact) Dimens.touchCompact else Dimens.touch).pressScale(press, 0.08f).clip(CircleShape).pressGlow(press, Aura.accent, CircleShape)
            .clickable(enabled = enabled, interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = if (enabled) tint else tint.copy(0.4f), modifier = Modifier.size(if (compact) Dimens.iconCompact else Dimens.iconButton)) }
}

@Composable
fun AuraTextField(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    singleLine: Boolean = true, minLines: Int = 1, visual: VisualTransformation = VisualTransformation.None,
    keyboard: KeyboardOptions = KeyboardOptions.Default, placeholder: String? = null,
    error: String? = null, supporting: String? = null, enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null,
) {
    val c = Aura
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val ring = when { error != null -> c.danger; focused -> c.accent; else -> Color.Transparent }
    Column(modifier) {
        Text(label, color = if (error != null) c.danger else c.textMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 6.dp, start = 4.dp))
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = singleLine, minLines = minLines, enabled = enabled, interactionSource = source,
            visualTransformation = visual, keyboardOptions = keyboard,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = if (enabled) c.text else c.disabled, textDirection = TextDirection.Content),
            cursorBrush = SolidColor(c.accent),
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().glass(Radius.md).border(if (ring == Color.Transparent) 0.dp else 1.5.dp, ring, Radius.md).heightIn(min = Dimens.field).padding(horizontal = Space.md, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty() && placeholder != null) Text(placeholder, color = c.textMuted.copy(0.7f), style = MaterialTheme.typography.bodyMedium)
                        inner()
                    }
                    trailing?.invoke()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        val hint = error ?: supporting
        if (hint != null) Text(hint, color = if (error != null) c.danger else c.textMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), modifier.padding(start = 4.dp, top = Space.xl, bottom = Space.sm), color = Aura.accent, style = MaterialTheme.typography.labelSmall)

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(Space.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Box(Modifier.size(84.dp).glass(CircleShape, strong = true), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Aura.accent, modifier = Modifier.size(40.dp))
        }
        Text(title, color = Aura.text, style = MaterialTheme.typography.headlineSmall)
        Text(body, color = Aura.textMuted, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        action?.invoke()
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val c = Aura
    Row(
        modifier.fillMaxWidth().clip(Radius.md).background(c.danger.copy(0.14f)).border(1.dp, c.danger.copy(0.4f), Radius.md).padding(Space.md),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(Icons.Default.ErrorOutline, null, tint = c.danger)
        Text(message, color = c.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) TextButton(onClick = onAction) { Text(actionLabel, color = c.danger) }
    }
}

/** Three pulsing dots; static when "reduce motion" is on. */
@Composable
fun TypingDots(modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "dots")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val a by if (reduce) remember { mutableStateOf(0.7f) } else t.animateFloat(
                0.25f, 1f, infiniteRepeatable(tween(600, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i")
            Box(Modifier.size(7.dp).alpha(a).background(Aura.accent, CircleShape))
        }
    }
}

@Composable
fun AuraSwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Dimens.touch).toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Aura.text, style = MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, color = Aura.textMuted, style = MaterialTheme.typography.bodyMedium) }
        }
        Switch(checked, null, colors = SwitchDefaults.colors(checkedTrackColor = Aura.accent, checkedThumbColor = Aura.onAccent))
    }
}

/** Icon tile used by settings and list rows: a small tinted glass square holding a single glyph. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, tint: Color = Aura.accent) {
    Box(modifier.size(40.dp).clip(Radius.sm).background(tint.copy(0.14f)).border(1.dp, tint.copy(0.22f), Radius.sm), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(Dimens.iconSm + 4.dp))
    }
}

/** A navigable row: icon tile, title, optional subtitle, chevron. The whole row is the (>=48dp) touch target. */
@Composable
fun NavRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            IconTile(icon)
            Column(Modifier.weight(1f)) {
                Text(title, color = Aura.text, style = MaterialTheme.typography.titleMedium)
                subtitle?.let { Text(it, color = Aura.textMuted, style = MaterialTheme.typography.bodySmall) }
            }
            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Aura.textMuted)
        }
    }
}

/** Small status pill (e.g. FREE, Connected, Error). [tone] picks the colour; text is always shown, never colour alone. */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, tone: Color = Aura.accent) {
    Text(
        text, modifier.clip(Radius.pill).background(tone.copy(0.16f)).border(1.dp, tone.copy(0.30f), Radius.pill).padding(horizontal = 10.dp, vertical = 3.dp),
        color = tone, style = MaterialTheme.typography.labelSmall, maxLines = 1,
    )
}

@Composable
fun LoadingState(modifier: Modifier = Modifier, label: String? = null) {
    Column(modifier.fillMaxWidth().padding(Space.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        CircularProgressIndicator(color = Aura.accent, strokeWidth = 3.dp)
        label?.let { Text(it, color = Aura.textMuted, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Dialog with the shared glass look: opaque surface (text stays readable), large radius, accent-coloured confirm. */
@Composable
fun AuraDialog(
    title: String, onDismiss: () -> Unit, confirmText: String, onConfirm: () -> Unit, dismissText: String? = null,
    confirmEnabled: Boolean = true, destructive: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    val c = Aura
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surface, shape = Radius.lg, titleContentColor = c.text, textContentColor = c.textMuted,
        modifier = Modifier.border(1.dp, Brush.verticalGradient(listOf(c.borderHi, c.borderLo)), Radius.lg),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(Space.sm), content = content) },
        confirmButton = { TextButton(onConfirm, enabled = confirmEnabled) { Text(confirmText, color = if (destructive) c.danger else c.accent) } },
        dismissButton = dismissText?.let { d -> { TextButton(onDismiss) { Text(d, color = c.textMuted) } } },
    )
}

/** The app's dropdown menu: same surface, radius and edge as dialogs and cards, so every popup shares the glass language. */
@Composable
fun AuraMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = Aura
    DropdownMenu(expanded, onDismiss, shape = Radius.md, containerColor = c.surface, content = content)
}
