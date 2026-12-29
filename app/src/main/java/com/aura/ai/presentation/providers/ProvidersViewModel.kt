package com.aura.ai.presentation.providers

import com.aura.ai.core.net.UrlPolicy
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.ai.core.error.AuraException
import com.aura.ai.data.remote.ChatClient
import com.aura.ai.data.remote.CustomRestConfig
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.domain.model.ProviderType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProvidersViewModel @Inject constructor(private val repo: ProviderRepository) : ViewModel() {
    val providers = repo.providers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun setDefault(id: String) = viewModelScope.launch { repo.setDefault(id) }
    fun setEnabled(id: String, v: Boolean) = viewModelScope.launch { repo.setEnabled(id, v) }
    fun duplicate(id: String) = viewModelScope.launch { repo.duplicate(id) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
}

data class ProviderForm(
    val id: String = "", val name: String = "", val type: ProviderType = ProviderType.OPENAI_COMPATIBLE,
    val baseUrl: String = "", val apiKey: String = "", val model: String = "", val headers: String = "",
    val timeout: String = "60", val temperature: String = "", val maxTokens: String = "", val enabled: Boolean = true,
    val authMode: String = "default", val authHeader: String = "", val custom: CustomRestConfig = CustomRestConfig(),
)

sealed interface TestState {
    data object Idle : TestState
    data object Running : TestState
    data class Ok(val models: Int) : TestState
    data class Fail(val error: AuraException) : TestState
}

@HiltViewModel
class ProviderEditViewModel @Inject constructor(
    handle: SavedStateHandle, private val repo: ProviderRepository, private val client: ChatClient,
) : ViewModel() {
    private val id: String = handle["id"] ?: "new"
    private val _form = MutableStateFlow(ProviderForm())
    val form: StateFlow<ProviderForm> = _form
    private val _test = MutableStateFlow<TestState>(TestState.Idle)
    val test: StateFlow<TestState> = _test
    private val _saved = MutableStateFlow(false)
    val saved: StateFlow<Boolean> = _saved
    private val _insecure = MutableStateFlow(false)
    val insecure: StateFlow<Boolean> = _insecure
    private val _invalid = MutableStateFlow(false)
    val invalid: StateFlow<Boolean> = _invalid
    val isNew = id == "new"

    init {
        if (!isNew) viewModelScope.launch {
            repo.get(id)?.let { p ->
                _form.value = ProviderForm(
                    p.id, p.name, p.type, p.baseUrl, p.apiKey, p.model, repo.rawHeaders(id), p.timeoutSec.toString(),
                    p.temperature?.toString().orEmpty(), p.maxTokens?.toString().orEmpty(), p.enabled,
                    p.authMode, p.authHeader, if (p.type == ProviderType.CUSTOM) CustomRestConfig.fromJson(p.extra) else CustomRestConfig(),
                )
            }
        }
    }

    fun update(f: (ProviderForm) -> ProviderForm) { _form.update(f); _invalid.value = false; _insecure.value = false }
    fun updateCustom(f: (CustomRestConfig) -> CustomRestConfig) = update { it.copy(custom = f(it.custom)) }
    fun applyPreset(p: ProviderPreset) = update { it.copy(name = p.name, type = p.type, baseUrl = p.baseUrl) }

    private fun toConfig(f: ProviderForm) = ProviderConfig(
        id = f.id, name = f.name, type = f.type, baseUrl = f.baseUrl, apiKey = f.apiKey, model = f.model,
        headers = com.aura.ai.data.repo.parseHeaders(f.headers),
        timeoutSec = f.timeout.toIntOrNull()?.coerceIn(5, 600) ?: 60,
        temperature = f.temperature.toDoubleOrNull(), maxTokens = f.maxTokens.toIntOrNull(), enabled = f.enabled,
        authMode = f.authMode, authHeader = f.authHeader.trim(),
        extra = if (f.type == ProviderType.CUSTOM) f.custom.toJson() else "",
    )

    fun testConnection() {
        val f = _form.value
        if (f.baseUrl.isBlank()) { _invalid.value = true; return }
        _test.value = TestState.Running
        viewModelScope.launch {
            _test.value = try {
                TestState.Ok(client.testConnection(toConfig(f)))
            } catch (e: CancellationException) { throw e }
            catch (e: AuraException) { TestState.Fail(e) }
        }
    }

    fun save() {
        val f = _form.value
        if (f.name.isBlank() || f.baseUrl.isBlank() || (f.type == ProviderType.CUSTOM && (f.custom.responsePath.isBlank() || f.custom.bodyTemplate.isBlank()))) { _invalid.value = true; return }
        if (UrlPolicy.blocksCredentials(f.baseUrl, f.apiKey.isNotBlank() || f.headers.isNotBlank())) { _insecure.value = true; return }
        viewModelScope.launch { repo.save(toConfig(f), f.headers); _saved.value = true }
    }
}
