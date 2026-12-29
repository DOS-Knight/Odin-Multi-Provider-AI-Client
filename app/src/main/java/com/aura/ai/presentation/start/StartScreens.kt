package com.aura.ai.presentation.start

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.data.repo.Seeder
import com.aura.ai.design.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StartTarget { LANGUAGE, ONBOARDING, CHAT }

@HiltViewModel
class StartViewModel @Inject constructor(
    private val seeder: Seeder, private val settings: SettingsStore, private val providers: ProviderRepository,
) : ViewModel() {
    /** Decides the first screen. Nothing is seeded before the language is chosen, so built-in assistants and prompts use it. */
    suspend fun boot(): StartTarget {
        val s = settings.settings.first()
        if (!s.languageChosen) return StartTarget.LANGUAGE
        seeder.seedIfNeeded()
        return if (s.onboardingDone) StartTarget.CHAT else StartTarget.ONBOARDING
    }
    fun confirmLanguage(then: () -> Unit) = viewModelScope.launch {
        settings.setLanguageChosen(); seeder.seedIfNeeded(); then()
    }
    fun finishOnboarding(then: (hasProvider: Boolean) -> Unit) = viewModelScope.launch {
        settings.setOnboardingDone(); then(providers.enabled().isNotEmpty())
    }
}

@Composable
fun SplashScreen(onDone: (StartTarget) -> Unit, vm: StartViewModel = hiltViewModel()) {
    val reduce = LocalReduceMotion.current
    LaunchedEffect(Unit) { val target = vm.boot(); delay(if (reduce) 200 else 700); onDone(target) }
    AuraBackground {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            AuraLogo(size = Dimens.logoHero)
            Spacer(Modifier.height(Space.xl))
            Text(stringResource(R.string.app_name), color = Aura.text, style = MaterialTheme.typography.displayMedium)
            Text(stringResource(R.string.tagline), color = Aura.textMuted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private data class Page(val icon: ImageVector, val title: Int, val body: Int, val tip: Int, val tipIcon: ImageVector)

/** Five short pages: provider, chat and files, voice, assistants and prompts, privacy. Nothing here connects to anything. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(onFinish: (hasProvider: Boolean) -> Unit, vm: StartViewModel = hiltViewModel()) {
    val pages = listOf(
        Page(Icons.Default.Hub, R.string.ob_p1_t, R.string.ob_p1_b, R.string.ob_p1_tip, Icons.Default.Savings),
        Page(Icons.Default.ChatBubbleOutline, R.string.ob_p2_t, R.string.ob_p2_b, R.string.ob_p2_tip, Icons.Default.AttachFile),
        Page(Icons.Default.Mic, R.string.ob_p3_t, R.string.ob_p3_b, R.string.ob_p3_tip, Icons.Default.RecordVoiceOver),
        Page(Icons.Default.AutoAwesome, R.string.ob_p4_t, R.string.ob_p4_b, R.string.ob_p4_tip, Icons.Default.LibraryBooks),
        Page(Icons.Default.Lock, R.string.ob_p5_t, R.string.ob_p5_b, R.string.ob_p5_tip, Icons.Default.Storage),
    )
    val state = rememberPagerState { pages.size }
    val page = state.currentPage
    val scope = rememberCoroutineScope()
    val c = Aura
    AuraBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = Space.xl, vertical = Space.lg)) {
            Row(Modifier.fillMaxWidth().heightIn(min = Dimens.touch), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ob_step, page + 1, pages.size), color = c.textMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                if (page < pages.lastIndex) AuraGhostButton(stringResource(R.string.skip), { vm.finishOnboarding(onFinish) })
            }
            HorizontalPager(state, Modifier.weight(1f)) { i ->
                val p = pages[i]
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.sm),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Illustration(p.icon)
                    Spacer(Modifier.height(Space.xl))
                    Text(stringResource(p.title), color = c.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Space.md))
                    Text(stringResource(p.body), color = c.textMuted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(Space.lg))
                    Row(
                        Modifier.fillMaxWidth().glass(Radius.lg).padding(Space.md),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Icon(p.tipIcon, null, tint = c.accent)
                        Text(stringResource(p.tip), color = c.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = Space.md), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { i ->
                    val w by animateDpAsState(if (i == page) 22.dp else 8.dp, label = "dot")
                    Box(Modifier.padding(4.dp).size(w, 8.dp).background(if (i == page) c.accent else c.glassStrong, CircleShape))
                }
            }
            val last = page == pages.lastIndex
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
                if (page > 0) AuraGhostButton(stringResource(R.string.back), { scope.launch { state.animateScrollToPage(page - 1) } })
                AuraButton(stringResource(if (last) R.string.get_started else R.string.next), {
                    if (last) vm.finishOnboarding(onFinish) else scope.launch { state.animateScrollToPage(page + 1) }
                }, Modifier.weight(1f))
            }
        }
    }
}

/** Soft concentric rings around a glass disc. The rings breathe slowly unless "remove animations" is on. */
@Composable
private fun Illustration(icon: ImageVector) {
    val c = Aura
    val reduce = LocalReduceMotion.current
    val pulse = if (reduce) 1f else {
        val t = rememberInfiniteTransition(label = "ring")
        t.animateFloat(0.92f, 1.04f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ring").value
    }
    Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(180.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.border(1.dp, c.accent.copy(0.12f), CircleShape))
        Box(Modifier.size(146.dp).graphicsLayer { scaleX = 2f - pulse; scaleY = 2f - pulse }.border(1.dp, c.accent.copy(0.2f), CircleShape))
        Box(Modifier.size(112.dp).glass(CircleShape, strong = true), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = c.accent, modifier = Modifier.size(50.dp))
        }
    }
}
