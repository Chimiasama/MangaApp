package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.synopsis.TranslationModelStatus
import com.example.data.synopsis.TranslationModelUiState

@Composable
fun TranslationModelControls(state: TranslationModelUiState, onDownload: () -> Unit) {
    val busy = state.status in setOf(TranslationModelStatus.CHECKING, TranslationModelStatus.WAITING, TranslationModelStatus.DOWNLOADING)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("translation_model_controls")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(when (state.status) {
                TranslationModelStatus.CHECKING -> "Verificando tradutor…"
                TranslationModelStatus.MISSING -> "Tradutor de inglês para português não baixado."
                TranslationModelStatus.WAITING -> "Download agendado. Aguardando conexão ou início do download."
                TranslationModelStatus.DOWNLOADING -> "Baixando tradutor de inglês para português…"
                TranslationModelStatus.READY -> "Tradutor pronto para usar sem internet."
                TranslationModelStatus.FAILED -> state.error ?: "Não foi possível baixar o tradutor. Tente novamente."
            }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("translation_model_status"))
        }
        when (state.status) {
            TranslationModelStatus.MISSING, TranslationModelStatus.FAILED -> {
                Text("Baixe uma vez (cerca de 30 MB). Depois, a tradução funciona no aparelho.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onDownload, modifier = Modifier.testTag("download_translation_model")) {
                    Text(if (state.status == TranslationModelStatus.FAILED) "Tentar baixar novamente" else "Baixar tradutor")
                }
            }
            TranslationModelStatus.WAITING, TranslationModelStatus.DOWNLOADING -> Text(
                "Você pode sair desta tela. O download continua em segundo plano.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> Unit
        }
    }
}
