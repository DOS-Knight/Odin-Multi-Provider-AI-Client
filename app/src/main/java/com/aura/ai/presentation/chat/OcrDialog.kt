@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.aura.ai.presentation.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.aura.ai.R
import com.aura.ai.core.ocr.OcrEngineKind
import com.aura.ai.core.ocr.OcrPlan
import com.aura.ai.core.ocr.OcrScript
import com.aura.ai.design.*

@Composable
private fun scriptLabel(s: OcrScript): String = stringResource(when (s) {
    OcrScript.LATIN -> R.string.ocr_script_latin; OcrScript.CHINESE -> R.string.ocr_script_chinese
    OcrScript.PERSIAN -> R.string.ocr_script_persian; OcrScript.ARABIC -> R.string.ocr_script_arabic; OcrScript.RUSSIAN -> R.string.ocr_script_russian
})

/** OCR review: choose the language, import language data if Tesseract needs it, wait for recognition, edit the text, add it to the message. */
@Composable
fun OcrDialog(
    state: OcrState, installed: Set<String>, onScript: (OcrScript) -> Unit, onText: (String) -> Unit,
    onImportData: () -> Unit, onRemoveData: (OcrScript) -> Unit, onConfirm: () -> Unit, onCancel: () -> Unit,
) {
    val c = Aura
    AuraDialog(
        title = stringResource(R.string.ocr_title), onDismiss = onCancel, dismissText = stringResource(R.string.cancel),
        confirmText = stringResource(R.string.ocr_use), onConfirm = onConfirm, confirmEnabled = !state.busy && !state.text.isNullOrBlank(),
    ) {
        Column(Modifier.widthIn(max = Dimens.dialogMaxWidth).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Text(stringResource(R.string.ocr_hint), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.ocr_script_label), color = c.text, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                OcrPlan.offered.forEach { sc ->
                    val ready = OcrPlan.traineddataName(sc)?.let { it in installed } ?: true
                    FilterChip(
                        state.script == sc, { onScript(sc) }, { Text(scriptLabel(sc), maxLines = 1) }, enabled = !state.busy,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        leadingIcon = { Icon(if (ready) Icons.Default.Check else Icons.Default.Download, null, Modifier.size(16.dp)) },
                    )
                }
            }
            Text(stringResource(R.string.ocr_legend), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            val tess = state.script.engine == OcrEngineKind.TESSERACT
            if (state.needsData != null) {
                Text(stringResource(R.string.ocr_needs_data, state.needsData), color = c.warning, style = MaterialTheme.typography.bodySmall)
                AuraButton(stringResource(R.string.ocr_import_data), onImportData, Modifier.fillMaxWidth())
            } else if (tess) {
                Text(stringResource(R.string.ocr_quality_note), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
            }
            if (state.busy) {
                Text(stringResource(R.string.ocr_running), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator({ state.progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = c.accent)
            } else if (state.needsData == null) {
                if (state.noText) ErrorBanner(stringResource(R.string.ocr_no_text))
                if (state.pages > state.processed) Text(stringResource(R.string.ocr_truncated, state.processed, state.pages), color = c.warning, style = MaterialTheme.typography.bodySmall)
                if (!state.noText) AuraTextField(state.text.orEmpty(), onText, stringResource(R.string.ocr_review), singleLine = false, minLines = 5)
            }
            if (tess && OcrPlan.traineddataName(state.script) in installed) {
                AuraGhostButton(stringResource(R.string.ocr_remove_data), { onRemoveData(state.script) }, enabled = !state.busy)
            }
        }
    }
}
