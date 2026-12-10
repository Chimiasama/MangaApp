package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.download.ChapterZipExporter
import com.example.ui.viewmodel.ExportZipUiState

@Composable
fun ExportZipDialog(
    state: ExportZipUiState,
    customFolderUri: String?,
    customFolderLabel: String,
    onChooseLocationAndSave: (fileName: String) -> Unit,
    onSaveToPublicDownloads: (fileName: String) -> Unit,
    onSaveToCustomFolder: (fileName: String) -> Unit,
    onPickCustomFolder: () -> Unit,
    onDismiss: () -> Unit
) {
    val shouldShow = state.pendingChapters.isNotEmpty() ||
        state.isExporting ||
        state.successMessage != null ||
        state.errorMessage != null
    if (!shouldShow) return

    var fileNameInput by remember(state.suggestedFileName, state.pendingChapters.size) {
        mutableStateOf(state.suggestedFileName.ifBlank { "MangaReader_Capitulos.zip" })
    }

    Dialog(
        onDismissRequest = { if (!state.isExporting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
                .heightIn(max = 620.dp)
                .testTag("export_zip_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (state.successMessage != null) Icons.Default.CheckCircle else Icons.Default.Archive,
                        contentDescription = null,
                        tint = if (state.successMessage != null) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (state.successMessage != null) "ZIP Exportado" else "Exportar capítulos (.zip)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (state.successMessage != null) {
                    Text(
                        text = state.successMessage,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("export_zip_success_message")
                    )
                } else if (state.isExporting) {
                    Text(
                        text = "Compactando ${state.exportedChapters} de ${state.totalChapters} capítulo(s)...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (state.totalChapters > 0) {
                        LinearProgressIndicator(
                            progress = { state.exportedChapters.toFloat() / state.totalChapters.toFloat() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    if (state.pendingChapters.isNotEmpty()) {
                        val mangaNames = state.pendingChapters.map { it.mangaTitle.ifBlank { "Mangá" } }.distinct()
                        val summaryLabel = if (mangaNames.size == 1) {
                            "${mangaNames.first()} • ${state.pendingChapters.size} capítulo(s)"
                        } else {
                            "${state.pendingChapters.size} capítulo(s) de ${mangaNames.size} obras"
                        }
                        Text(
                            text = summaryLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = fileNameInput,
                            onValueChange = { fileNameInput = it },
                            label = { Text("Nome do arquivo .zip", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_zip_filename_input")
                        )

                        if (!customFolderUri.isNullOrBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Pasta de destino salva:",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = customFolderLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = onPickCustomFolder,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("export_zip_pick_folder_button")
                                    ) {
                                        Text("Trocar", fontSize = 12.sp)
                                    }
                                }
                                Button(
                                    onClick = {
                                        onSaveToCustomFolder(ChapterZipExporter.ensureZipExtension(fileNameInput))
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("export_zip_saved_folder_button")
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Salvar na pasta escolhida", fontSize = 13.sp)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                onChooseLocationAndSave(ChapterZipExporter.ensureZipExtension(fileNameInput))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_zip_choose_location_button")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Escolher local de destino (SAF)", fontSize = 13.sp)
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            OutlinedButton(
                                onClick = {
                                    onSaveToPublicDownloads(ChapterZipExporter.ensureZipExtension(fileNameInput))
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_zip_direct_downloads_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Salvar direto em Downloads", fontSize = 13.sp)
                            }
                        }

                        if (customFolderUri.isNullOrBlank()) {
                            TextButton(
                                onClick = onPickCustomFolder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export_zip_pick_folder_button")
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Definir pasta padrão (SAF)", fontSize = 12.sp)
                            }
                        }
                    }

                    if (state.errorMessage != null) {
                        Text(
                            text = state.errorMessage,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("export_zip_error_message")
                        )
                    }
                }

                if (!state.isExporting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("export_zip_close_button")
                        ) {
                            Text(if (state.successMessage != null) "Concluir" else "Cancelar")
                        }
                    }
                }
            }
        }
    }
}
