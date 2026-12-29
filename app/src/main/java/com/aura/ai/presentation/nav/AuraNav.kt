package com.aura.ai.presentation.nav

import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.aura.ai.design.LocalReduceMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aura.ai.presentation.chat.ChatNav
import com.aura.ai.presentation.chat.ChatScreen
import com.aura.ai.presentation.chat.ChatViewModel
import com.aura.ai.presentation.chat.HistoryScreen
import com.aura.ai.presentation.data.DataScreen
import com.aura.ai.presentation.library.*
import com.aura.ai.presentation.models.ModelBrowserScreen
import com.aura.ai.presentation.models.ModelDetailScreen
import com.aura.ai.presentation.providers.ProviderEditScreen
import com.aura.ai.presentation.providers.ProvidersScreen
import com.aura.ai.presentation.settings.*
import com.aura.ai.presentation.start.LanguageSelectScreen
import com.aura.ai.presentation.start.OnboardingScreen
import com.aura.ai.presentation.start.SplashScreen
import com.aura.ai.presentation.start.StartTarget
import com.aura.ai.presentation.voice.RecorderScreen

object Routes {
    const val SPLASH = "splash"; const val LANGUAGE_PICK = "language_pick"; const val ONBOARDING = "onboarding"; const val CHAT = "chat"; const val HISTORY = "history"; const val BOOKMARKS = "bookmarks"
    const val PROVIDERS = "providers"; const val PROVIDER_EDIT = "provider/{id}"
    const val MODELS = "models/{providerId}"; const val MODEL_DETAIL = "model/{providerId}/{modelId}"
    const val SETTINGS = "settings"; const val APPEARANCE = "settings/appearance"; const val TYPO_SETTINGS = "settings/typography"
    const val LANGUAGE = "settings/language"; const val AI = "settings/ai"; const val VOICE = "settings/voice"; const val DATA = "settings/data"; const val ABOUT = "settings/about"
    const val TYPOGRAPHY = "typography"
    const val ASSISTANTS = "assistants"; const val ASSISTANT_EDIT = "assistant/{id}"; const val MEMORY = "memory"; const val PROMPTS = "prompts"; const val RECORDER = "recorder"
    fun providerEdit(id: String) = "provider/$id"
    fun models(providerId: String) = "models/$providerId"
    fun modelDetail(providerId: String, modelId: String) = "model/$providerId/${Uri.encode(modelId)}"
    fun assistantEdit(id: String) = "assistant/$id"
}

@Composable
fun AuraNavHost() {
    val nav = rememberNavController()
    val back: () -> Unit = { nav.popBackStack() }
    val go: (String) -> Unit = { nav.navigate(it) }
    /** Screens that act on the open chat share the chat destination's ViewModel. */
    @Composable fun chatVm(entry: androidx.navigation.NavBackStackEntry): ChatViewModel {
        val parent = remember(entry) { nav.getBackStackEntry(Routes.CHAT) }
        return hiltViewModel<ChatViewModel>(parent)
    }
    val reduce = LocalReduceMotion.current
    // Short fade + slight slide in the reading direction (mirrors automatically in RTL). Reduced motion = instant.
    NavHost(
        nav, startDestination = Routes.SPLASH,
        enterTransition = { if (reduce) EnterTransition.None else fadeIn(tween(220)) + slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(280, easing = FastOutSlowInEasing), initialOffset = { it / 12 }) },
        exitTransition = { if (reduce) ExitTransition.None else fadeOut(tween(160)) },
        popEnterTransition = { if (reduce) EnterTransition.None else fadeIn(tween(220)) },
        popExitTransition = { if (reduce) ExitTransition.None else fadeOut(tween(160)) + slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(240, easing = FastOutSlowInEasing), targetOffset = { it / 12 }) },
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(onDone = { target ->
                val route = when (target) { StartTarget.LANGUAGE -> Routes.LANGUAGE_PICK; StartTarget.ONBOARDING -> Routes.ONBOARDING; StartTarget.CHAT -> Routes.CHAT }
                nav.navigate(route) { popUpTo(Routes.SPLASH) { inclusive = true } }
            })
        }
        composable(Routes.LANGUAGE_PICK) {
            LanguageSelectScreen(onContinue = { nav.navigate(Routes.ONBOARDING) { popUpTo(Routes.LANGUAGE_PICK) { inclusive = true } } })
        }
        composable(Routes.ONBOARDING) {
            OnboardingScreen(onFinish = { hasProvider ->
                nav.navigate(Routes.CHAT) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                if (!hasProvider) nav.navigate(Routes.providerEdit("new"))
            })
        }
        composable(Routes.CHAT) {
            ChatScreen(ChatNav(
                providers = { nav.navigate(Routes.PROVIDERS) }, models = { nav.navigate(Routes.models(it)) }, settings = { nav.navigate(Routes.SETTINGS) },
                typography = { nav.navigate(Routes.TYPOGRAPHY) }, history = { nav.navigate(Routes.HISTORY) }, assistants = { nav.navigate(Routes.ASSISTANTS) },
                prompts = { nav.navigate(Routes.PROMPTS) }, memory = { nav.navigate(Routes.MEMORY) }, recorder = { nav.navigate(Routes.RECORDER) },
                bookmarks = { nav.navigate(Routes.BOOKMARKS) },
            ))
        }
        composable(Routes.HISTORY) { HistoryScreen(onBack = back, vm = chatVm(it)) }
        composable(Routes.BOOKMARKS) { com.aura.ai.presentation.chat.BookmarksScreen(onBack = back, onOpened = { nav.popBackStack(Routes.CHAT, false) }, vm = chatVm(it)) }
        composable(Routes.PROVIDERS) { ProvidersScreen(onBack = back, onEdit = { nav.navigate(Routes.providerEdit(it)) }, onModels = { nav.navigate(Routes.models(it)) }) }
        composable(Routes.PROVIDER_EDIT, listOf(navArgument("id") { type = NavType.StringType })) { ProviderEditScreen(onBack = back, onBrowseModels = { nav.navigate(Routes.models(it)) }) }
        composable(Routes.MODELS, listOf(navArgument("providerId") { type = NavType.StringType })) {
            ModelBrowserScreen(onBack = back, openDetail = { pid, mid -> nav.navigate(Routes.modelDetail(pid, mid)) })
        }
        composable(Routes.MODEL_DETAIL, listOf(navArgument("providerId") { type = NavType.StringType }, navArgument("modelId") { type = NavType.StringType })) {
            ModelDetailScreen(onBack = back, onUsed = { nav.popBackStack(Routes.CHAT, false) })
        }
        composable(Routes.SETTINGS) { SettingsHub(onBack = back, go = go) }
        composable(Routes.APPEARANCE) { AppearanceScreen(onBack = back) }
        composable(Routes.TYPO_SETTINGS) { TypographySettingsScreen(onBack = back, openLab = { nav.navigate(Routes.TYPOGRAPHY) }) }
        composable(Routes.LANGUAGE) { LanguageScreen(onBack = back) }
        composable(Routes.AI) { AiSettingsScreen(onBack = back, go = go) }
        composable(Routes.VOICE) { VoiceSettingsScreen(onBack = back, openRecorder = { nav.navigate(Routes.RECORDER) }) }
        composable(Routes.DATA) { DataScreen(onBack = back) }
        composable(Routes.ABOUT) { AboutScreen(onBack = back) }
        composable(Routes.TYPOGRAPHY) { TypographyLabScreen(onBack = back) }
        composable(Routes.ASSISTANTS) { AssistantsScreen(onBack = back, edit = { id -> nav.navigate(Routes.assistantEdit(id)) }, chat = chatVm(it), onStarted = { nav.popBackStack(Routes.CHAT, false) }) }
        composable(Routes.ASSISTANT_EDIT, listOf(navArgument("id") { type = NavType.StringType })) { AssistantEditScreen(onBack = back) }
        composable(Routes.MEMORY) { MemoryScreen(onBack = back) }
        composable(Routes.PROMPTS) { PromptsScreen(onBack = back, onInserted = { nav.popBackStack(Routes.CHAT, false) }) }
        composable(Routes.RECORDER) { RecorderScreen(onBack = back, onDone = { nav.popBackStack(Routes.CHAT, false) }) }
    }
}
