package com.aura.ai

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.ai.data.prefs.AppSettings
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.design.AuraTheme
import com.aura.ai.presentation.nav.AuraNavHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var store: SettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val s by store.settings.collectAsStateWithLifecycle(AppSettings())
            AuraTheme(s.themeMode, s.accent, s.fontScale, s.reduceMotion, s.lineSpacing) { AuraNavHost() }
        }
    }
}
