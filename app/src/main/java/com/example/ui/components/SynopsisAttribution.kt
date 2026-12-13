package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.synopsis.PortugueseSynopsis

/** Official, unmodified Google attribution artwork required by ML Kit Translation. */
@Composable
fun SynopsisAttribution(synopsis: PortugueseSynopsis) {
    var showTranslationInfo by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(synopsis.origin + if (synopsis.translated) " · Tradução automática" else " · Em português",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (synopsis.translated) Image(painterResource(R.drawable.google_translate_badge),
            contentDescription = "Sobre a tradução automática pelo Google Tradutor",
            modifier = Modifier.clickable { showTranslationInfo = true }.background(Color.White, MaterialTheme.shapes.extraSmall)
                .padding(6.dp).width(122.dp).height(16.dp))
    }
    if (showTranslationInfo) AlertDialog(onDismissRequest = { showTranslationInfo = false },
        title = { Text("Sobre a tradução") },
        text = { Text("Esta sinopse foi traduzida automaticamente pelo Google Tradutor para sua conveniência. " +
            "Embora busquemos uma tradução precisa, traduções automáticas podem conter erros e não substituem tradutores humanos. " +
            "A tradução é fornecida como está, sem garantia de precisão, confiabilidade ou correção. Consulte o original em caso de dúvida.") },
        confirmButton = { TextButton(onClick = { showTranslationInfo = false }) { Text("Entendi") } },
        dismissButton = { TextButton(onClick = { uri.openUri("https://cloud.google.com/translate") }) { Text("Saiba mais") } })
}
