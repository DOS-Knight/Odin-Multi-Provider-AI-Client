package com.aura.ai.design

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SweepGradientShader
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/*
 * "Liquid glass" in Odin is an optimised APPROXIMATION, not true backdrop blur or refraction:
 * layered translucency + slow drifting light pools + a moving specular sheen + a travelling edge highlight.
 * One shared clock drives every surface and is only read in the DRAW phase, so animating costs no recomposition.
 * Without a clock (reduced motion, system animations off, power saver, low-RAM device) the same surface is drawn
 * as a static, lit glass panel.
 */

/** Slow 0..1 clock shared by all liquid surfaces; null = effects are static. */
val LocalLiquidPhase = staticCompositionLocalOf<State<Float>?> { null }

@Composable
fun rememberLowPower(): Boolean {
    val ctx = LocalContext.current
    val pm = remember(ctx) { ctx.getSystemService(Context.POWER_SERVICE) as PowerManager }
    val lowRam = remember(ctx) { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }
    var low by remember { mutableStateOf(pm.isPowerSaveMode || lowRam) }
    DisposableEffect(ctx) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { low = pm.isPowerSaveMode || lowRam }
        }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    return low
}

/**
 * True while Android's "remove animations" / animator duration scale is 0. Observed live, so toggling the system
 * setting while the app is open takes effect immediately instead of only at the next launch.
 */
@Composable
fun rememberSystemAnimationsOff(): Boolean {
    val ctx = LocalContext.current
    fun read() = runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    var off by remember(ctx) { mutableStateOf(read()) }
    DisposableEffect(ctx) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { off = read() }
        }
        ctx.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        off = read() // a change between first composition and registration
        onDispose { ctx.contentResolver.unregisterContentObserver(observer) }
    }
    return off
}

@Composable
fun rememberLiquidPhase(enabled: Boolean): State<Float>? {
    if (!enabled) return null
    val transition = rememberInfiniteTransition(label = "liquid")
    return transition.animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "liquidPhase")
}

/** Sweep gradient whose bright "comet" rotates around the surface; the rotation is a shader matrix, not a new gradient. */
private class SweepSheen(val center: Offset, val degrees: Float, val colors: List<Color>, val stops: List<Float>) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val shader = SweepGradientShader(center, colors, stops)
        shader.setLocalMatrix(android.graphics.Matrix().apply { setRotate(degrees, center.x, center.y) })
        return shader
    }
}

/**
 * Light moving under a glass surface. Apply AFTER [glass] and only to hero surfaces (logo, selected items, About,
 * special panels): [intensity] 1 is the reference strength.
 */
fun Modifier.liquid(shape: Shape = Radius.lg, intensity: Float = 1f): Modifier = composed {
    val c = Aura
    val phase = LocalLiquidPhase.current
    drawBehind {
        val p = phase?.value ?: 0.18f
        val w = size.width; val h = size.height; val m = max(w, h)
        val a = 2f * PI.toFloat() * p
        // Two slow, out-of-phase light pools: colour flowing beneath the surface.
        drawRect(Brush.radialGradient(
            listOf(c.accent.copy(alpha = 0.20f * intensity), Color.Transparent),
            Offset(w * (0.5f + 0.38f * sin(a)), h * (0.35f + 0.25f * cos(a))), m * 0.75f,
        ))
        drawRect(Brush.radialGradient(
            listOf(c.accent2.copy(alpha = 0.16f * intensity), Color.Transparent),
            Offset(w * (0.5f + 0.38f * cos(a + 1.7f)), h * (0.7f + 0.2f * sin(a + 0.9f))), m * 0.65f,
        ))
        // Soft specular sheen drifting diagonally (twice per cycle; off-screen at the wrap point).
        val x0 = w * (-0.6f + 2.2f * ((p * 2f) % 1f))
        drawRect(Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = (if (c.dark) 0.07f else 0.32f) * intensity), Color.Transparent),
            Offset(x0, 0f), Offset(x0 + w * 0.55f, h * 0.55f),
        ))
        // Highlight travelling along the edge.
        val center = Offset(w / 2f, h / 2f)
        drawOutline(
            shape.createOutline(size, layoutDirection, this),
            SweepSheen(center, p * 360f, listOf(Color.Transparent, Color.White.copy(alpha = 0.55f * intensity), Color.Transparent, Color.Transparent), listOf(0f, 0.10f, 0.22f, 1f)),
            style = Stroke(1.2.dp.toPx()),
        )
    }
}

// ── Touch feedback ─────────────────────────────────────────────────────
@Stable
class PressState {
    var pos by mutableStateOf(Offset.Zero)
    var focused by mutableStateOf(false)
    val amount = Animatable(0f)
}

@Composable
fun rememberPressState(source: InteractionSource): PressState {
    val state = remember(source) { PressState() }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(source, reduce) {
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> { state.pos = i.pressPosition; state.amount.animateTo(1f, tween(if (reduce) 0 else 120)) }
                is PressInteraction.Release, is PressInteraction.Cancel -> state.amount.animateTo(0f, tween(if (reduce) 0 else 380))
                else -> Unit
            }
        }
    }
    // Keyboard / switch-access focus is shown as a ring (the default indication is off on these custom controls).
    LaunchedEffect(source) {
        source.interactions.collect { i ->
            when (i) {
                is FocusInteraction.Focus -> state.focused = true
                is FocusInteraction.Unfocus -> state.focused = false
                else -> Unit
            }
        }
    }
    return state
}

/** Gentle press-in. Place BEFORE background/glass so the whole control scales together. */
fun Modifier.pressScale(state: PressState, strength: Float = 0.025f): Modifier = graphicsLayer {
    val s = 1f - strength * state.amount.value
    scaleX = s; scaleY = s
}

/** Light that blooms from the touch point. Place AFTER the clipped background so it stays inside the shape. */
fun Modifier.pressGlow(state: PressState, color: Color, shape: Shape = RectangleShape): Modifier = drawBehind {
    val a = state.amount.value
    if (a > 0.01f) {
        val r = size.maxDimension * 0.7f
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.32f * a), Color.Transparent), state.pos, r), r, state.pos)
    }
    if (state.focused) drawOutline(shape.createOutline(size, layoutDirection, this), color, style = Stroke(2.dp.toPx()))
}

// ── Logo ───────────────────────────────────────────────────────────────
/**
 * The Odin mark: the spear Gungnir piercing an open ring (the "O"), with a small ice-blue eye where they cross.
 * Same geometry as the launcher icon (res/drawable/ic_launcher_foreground.xml); artwork occupies units 22..86.
 */
private const val RING_PATH = "M62.99,31.75 A24,24 0 1,1 45.01,31.75"
private const val HEAD_PATH = "M54,22 C57,28 60,33 60,37 L54,45 L48,37 C48,33 51,28 54,22 Z"
private const val GUARD_PATH = "M54,43 L43,39 L47,47 L54,47 Z M54,43 L65,39 L61,47 L54,47 Z"
private const val SHAFT_PATH = "M53,45 L55,45 L55,80 L54,86 L53,80 Z"
private const val EYE_PATH = "M54,50 L58,54 L54,58 L50,54 Z"

private val Silver = Color(0xFFF4F7FB)
private val Steel = Color(0xFF8E9BB0)
private val IceBlue = Color(0xFF8FE0FF)
private val ElectricBlue = Color(0xFF3D7BFF)

@Composable
fun AuraLogo(modifier: Modifier = Modifier, size: Dp = Dimens.logoMid) {
    val ring = remember { PathParser().parsePathString(RING_PATH).toPath() }
    val head = remember { PathParser().parsePathString(HEAD_PATH).toPath() }
    val guard = remember { PathParser().parsePathString(GUARD_PATH).toPath() }
    val shaft = remember { PathParser().parsePathString(SHAFT_PATH).toPath() }
    val eye = remember { PathParser().parsePathString(EYE_PATH).toPath() }
    Box(modifier.size(size).glass(CircleShape, strong = true).liquid(CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            // Frame the artwork (units 22..86) to the disc with a little breathing room.
            val s = this.size.width / 72f
            withTransform({ scale(s, s, Offset.Zero); translate(-18f, -18f) }) {
                drawPath(ring, Brush.linearGradient(listOf(Silver, Steel), Offset(30f, 30f), Offset(78f, 78f)), style = Stroke(3.4f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                drawPath(head, Brush.linearGradient(listOf(Color.White, Color(0xFFA9B4C6)), Offset(48f, 22f), Offset(60f, 45f)))
                drawPath(guard, Brush.linearGradient(listOf(Color(0xFFE6ECF4), Steel), Offset(43f, 39f), Offset(65f, 47f)))
                drawPath(shaft, Brush.linearGradient(listOf(Color(0xFFDDE3EC), Color(0xFF7F8CA1)), Offset(54f, 45f), Offset(54f, 86f)))
                drawPath(eye, Brush.linearGradient(listOf(IceBlue, ElectricBlue), Offset(50f, 50f), Offset(58f, 58f)))
            }
        }
    }
}
