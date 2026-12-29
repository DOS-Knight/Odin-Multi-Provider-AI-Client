package com.aura.ai.domain.model

object PromptComposer {
    /** Merges assistant instructions, per-chat instructions and (only if enabled) user memories into one system prompt. */
    fun compose(assistant: String?, conversation: String?, memories: List<String>, memoryEnabled: Boolean): String? {
        val parts = ArrayList<String>()
        assistant?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        conversation?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        val mem = memories.map { it.trim() }.filter { it.isNotEmpty() }
        if (memoryEnabled && mem.isNotEmpty()) parts.add("Facts the user asked you to remember:\n" + mem.joinToString("\n") { "- $it" })
        return parts.joinToString("\n\n").ifEmpty { null }
    }
}

object PromptTemplate {
    private val VAR = Regex("""\{\{\s*([^{}\s][^{}]*?)\s*\}\}""")
    fun variables(text: String): List<String> = VAR.findAll(text).map { it.groupValues[1] }.distinct().toList()
    fun fill(text: String, values: Map<String, String>): String = VAR.replace(text) { values[it.groupValues[1]] ?: it.value }
}

enum class Compat { YES, NO, UNKNOWN }

object ModelCompat {
    /** Only an explicit modality list is evidence; absence of a list is UNKNOWN, never "no". */
    fun images(info: ModelInfo?): Compat = when (info?.acceptsImagesKnown) { true -> Compat.YES; false -> Compat.NO; null -> Compat.UNKNOWN }
}

enum class CostPref { CHEAPEST, BALANCED, BEST_CONTEXT }
data class AutoCandidate(val providerId: String, val providerType: ProviderType, val baseUrl: String, val model: ModelInfo) {
    val key get() = "$providerId|${model.id}"
}
data class AutoNeeds(val images: Boolean, val estimatedTokens: Int)
data class AutoPrefs(val freeOnly: Boolean, val cost: CostPref, val favorites: Set<String> = emptySet(), val latencyMs: Map<String, Long> = emptyMap())
enum class AutoFail { NO_CANDIDATES, NO_FREE_MODEL, NO_VISION_MODEL, CONTEXT_TOO_SMALL }
sealed interface AutoResult {
    data class Chosen(val candidate: AutoCandidate) : AutoResult
    data class None(val reason: AutoFail) : AutoResult
}

/** Picks from models whose capabilities are actually known. Never guesses speed: latency only comes from measured samples. */
object AutoModel {
    fun choose(all: List<AutoCandidate>, needs: AutoNeeds, prefs: AutoPrefs): AutoResult {
        if (all.isEmpty()) return AutoResult.None(AutoFail.NO_CANDIDATES)
        var c = all.filter { it.model.outputModalities.isEmpty() || it.model.outputModalities.any { m -> m.equals("text", true) } }
        if (prefs.freeOnly) {
            c = c.filter { FreePolicy.evaluate(it.providerType, it.baseUrl, it.model.id, it.model) == FreeDecision.Allowed }
            if (c.isEmpty()) return AutoResult.None(AutoFail.NO_FREE_MODEL)
        }
        if (needs.images) {
            c = c.filter { ModelCompat.images(it.model) == Compat.YES }
            if (c.isEmpty()) return AutoResult.None(AutoFail.NO_VISION_MODEL)
        }
        val need = (needs.estimatedTokens * 1.2).toInt()
        c = c.filter { val ctx = it.model.contextLength; if (ctx != null) ctx >= need else need <= 16_000 }
        if (c.isEmpty()) return AutoResult.None(AutoFail.CONTEXT_TOO_SMALL)
        fun price(x: AutoCandidate): Double = when {
            x.model.isFreeConfirmed || FreePolicy.isLocalHost(x.baseUrl) || x.providerType == ProviderType.OLLAMA -> 0.0
            x.model.pricingKnown -> x.model.promptPrice!! + x.model.completionPrice!!
            else -> Double.MAX_VALUE
        }
        val cmp: Comparator<AutoCandidate> = when (prefs.cost) {
            CostPref.CHEAPEST -> compareBy<AutoCandidate> { price(it) }.thenByDescending { it.key in prefs.favorites }
            CostPref.BEST_CONTEXT -> compareByDescending<AutoCandidate> { it.model.contextLength ?: 0 }.thenBy { price(it) }
            CostPref.BALANCED -> compareByDescending<AutoCandidate> { it.key in prefs.favorites }
                .thenBy { prefs.latencyMs[it.key] ?: Long.MAX_VALUE }.thenBy { price(it) }
        }
        return AutoResult.Chosen(c.sortedWith(cmp.thenBy { it.key }).first())
    }
}
