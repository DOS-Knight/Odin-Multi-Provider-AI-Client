package com.aura.ai.presentation.start

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.aura.ai.R
import com.aura.ai.core.i18n.AppLanguage
import com.aura.ai.core.i18n.AppLanguages
import com.aura.ai.design.*
import java.util.Locale

/**
 * First screen of a fresh install. Language names and greetings are written in each language's own script, so the
 * choice is possible without reading English. Tapping a language applies it at once (the screen recreates in it).
 */
@Composable
fun LanguageSelectScreen(onContinue: () -> Unit, vm: StartViewModel = hiltViewModel()) {
    val current = AppLanguages.resolve(AppCompatDelegate.getApplicationLocales().toLanguageTags(), Locale.getDefault().language)
    AuraBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(Space.xl)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AuraLogo(size = Dimens.logoMid)
                Spacer(Modifier.height(Space.md))
                Text(stringResource(R.string.app_name), color = Aura.text, style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(R.string.lang_pick_sub), color = Aura.textMuted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(Space.lg))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(AppLanguages.all, key = { it.tag }) { lang ->
                    LanguageCard(lang, selected = lang.code == current.code) {
                        if (lang.code != current.code) AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang.tag))
                    }
                }
            }
            Spacer(Modifier.height(Space.md))
            AuraButton(stringResource(R.string.lang_continue), { vm.confirmLanguage(onContinue) }, Modifier.fillMaxWidth())
        }
    }
}

/** One language row, laid out in that language's own direction so RTL/LTR can be judged before choosing. */
@Composable
fun LanguageCard(lang: AppLanguage, selected: Boolean, onClick: () -> Unit) {
    val c = Aura
    val reduce = LocalReduceMotion.current
    val border by animateColorAsState(if (selected) c.accent else Color.Transparent, tween(if (reduce) 0 else 220), label = "langBorder")
    val family = if (lang.code == "fa" || lang.code == "ar") DanaFamily else LatinFamily
    CompositionLocalProvider(LocalLayoutDirection provides if (lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Row(
            Modifier.fillMaxWidth().glass(Radius.lg, strong = selected).let { if (selected) it.liquid(Radius.lg, 0.8f) else it }.border(1.5.dp, border, Radius.lg)
                .selectable(selected = selected, onClick = onClick, role = Role.RadioButton).padding(Space.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(lang.nativeName, color = c.text, fontFamily = family, style = MaterialTheme.typography.titleLarge)
                Text(lang.sample, color = c.textMuted, fontFamily = family, style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(if (lang.rtl) R.string.lang_dir_rtl else R.string.lang_dir_ltr),
                    color = c.accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.xs),
                )
            }
            if (selected) Icon(Icons.Default.CheckCircle, null, tint = c.accent)
        }
    }
}
