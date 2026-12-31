package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.DynamicRulesDialog
import com.example.ui.theme.AccentGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.PrimaryPurple
import com.example.ui.viewmodel.SettingsUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.EnergySavingsLeaf
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Edit
import com.example.BuildConfig
import androidx.compose.ui.draw.clip
import coil.compose.AsyncImage

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    backupState: com.example.ui.viewmodel.BackupUiState = com.example.ui.viewmodel.BackupUiState(),
    onSaveBackup: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onRestoreBackup: () -> Unit = {},
    onCancelBackupRestore: () -> Unit = {},
    onSaveRulesJson: (String) -> Unit,
    translationModelState: com.example.data.synopsis.TranslationModelUiState = com.example.data.synopsis.TranslationModelUiState(),
    onDownloadTranslationModel: () -> Unit = {},
    onFavoriteUpdateIntervalChanged: (Int) -> Unit = {},
    onThemeModeSelected: (String) -> Unit = {},
    onReaderModeSelected: (String) -> Unit = {},
    onReaderOrientationSelected: (String) -> Unit = {},
    onDefaultFullscreenToggled: (Boolean) -> Unit = {},
    onReaderBackgroundColorSelected: (String) -> Unit = {},
    onReaderInvertColorsToggled: (Boolean) -> Unit = {},
    onPagePreloadToggled: (Boolean) -> Unit = {},
    onClearCacheClicked: () -> Unit = {},
    onRefreshCacheSize: () -> Unit = {},
    onClearOldDownloadsAndCacheClicked: () -> Unit = {},
    onClearAllDownloadsClicked: () -> Unit = {},
    onAutoCleanCacheToggled: (Boolean) -> Unit = {},
    onKeepFavoritesDownloadsToggled: (Boolean) -> Unit = {},
    onBatterySaverToggled: (Boolean) -> Unit = {},
    onBatterySaverDimPercentChanged: (Int) -> Unit = {},
    onConnectionDiagnosticsToggled: (Boolean) -> Unit = {},
    homeSources: List<com.example.source.MangaSource> = emptyList(),
    onHomeSectionsChanged: (List<com.example.home.HomeSection>) -> Unit = {},
    onNsfwToggled: (Boolean) -> Unit = {},
    onChooseExportFolder: () -> Unit = {},
    onClearExportFolder: () -> Unit = {},
    onAppIconModeSelected: (String) -> Unit = {},
    onEnabledLanguagesChanged: (Set<String>) -> Unit = {}
) {
    val context = LocalContext.current
    var showRulesModal by remember { mutableStateOf(false) }
    var previewGreeting by remember { mutableStateOf<com.example.data.icons.SpecialDayGreeting?>(null) }
    var showSecretIcons by remember { mutableStateOf(false) }
    var systemTapCount by remember { mutableIntStateOf(0) }
    var lastSystemTapMs by remember { mutableLongStateOf(0L) }

    previewGreeting?.let { greeting ->
        com.example.ui.components.SpecialDayGreetingDialog(
            greeting = greeting,
            onDismiss = { previewGreeting = null }
        )
    }

    LaunchedEffect(Unit) {
        onRefreshCacheSize()
    }

    backupState.preview?.let { summary ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onCancelBackupRestore,
            title = { Text("Restaurar backup?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Arquivo de " + java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.forLanguageTag("pt-BR")).format(java.util.Date(summary.createdAt)))
                Text("${summary.favorites} favorito(s) · ${summary.markedRead} já lido(s) · ${summary.notInterested} sem interesse · ${summary.history} obra(s) no histórico · ${summary.readChapters} capítulo(s) lido(s) · ${summary.bookmarks} marcador(es)")
                Text("Os dados serão combinados com os atuais. O progresso mais recente será mantido. As configurações incluídas no arquivo serão aplicadas.")
            } },
            confirmButton = { androidx.compose.material3.TextButton(onClick = onRestoreBackup, modifier = Modifier.testTag("confirm_restore_backup")) { Text("Restaurar") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = onCancelBackupRestore) { Text("Cancelar") } })
    }
    if (backupState.busy) androidx.compose.material3.AlertDialog(
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(when (backupState.operation) { "save" -> "Salvando backup…"; "read" -> "Lendo backup…"; else -> "Restaurando dados…" }) },
        text = { CircularProgressIndicator() }, confirmButton = {})

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("settings_screen")
    ) {
        Text(
            text = "Ajustes",
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(16.dp))

        com.example.ui.components.DisclosureSection("Backup e restauração", "Salve seus dados para outra instalação") {
            Text("Salva favoritos, já lidos, sem interesse, histórico, última página, posição de leitura, capítulos lidos, marcadores, buscas e configurações em um arquivo JSON. Guarde o arquivo fora da pasta do aplicativo antes de desinstalar.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
            Text("Os arquivos dos capítulos baixados ficam na exportação ZIP da Biblioteca.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSaveBackup, enabled = !backupState.busy, modifier = Modifier.weight(1f).testTag("save_user_backup")) { Text("Salvar backup") }
                OutlinedButton(onClick = onOpenBackup, enabled = !backupState.busy, modifier = Modifier.weight(1f).testTag("open_user_backup")) { Text("Restaurar backup") }
            }
            backupState.message?.let { Text(it, color = if (backupState.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp).testTag("backup_message")) }
        }
        com.example.ui.components.DisclosureSection("Tela inicial", "Organize suas seções") {
            com.example.ui.components.HomeSectionsEditor(state.homeSections, homeSources, onHomeSectionsChanged)
            Spacer(Modifier.height(16.dp))

        }
        com.example.ui.components.DisclosureSection("Aparência", "Tema do aplicativo") {
            // Section: Theme & Appearance Preferences (Persisted via DataStore)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("theme_preferences_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tema e aparência",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = if (state.connectionDiagnosticsEnabled) "Preferência salva via Jetpack Preferences DataStore." else "Escolha o tema do aplicativo.",
                                fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val themeOptions = listOf(
                            "DARK" to "Escuro",
                            "LIGHT" to "Claro",
                            "SYSTEM" to "Sistema"
                        )

                        themeOptions.forEach { (mode, label) ->
                            val isSelected = state.themeMode == mode
                            val onThemeClick = {
                                if (state.themeMode != mode) {
                                    onThemeModeSelected(mode)
                                }
                                if (mode == "SYSTEM") {
                                    val nowMs = SystemClock.elapsedRealtime()
                                    val nextCount = if (nowMs - lastSystemTapMs <= 1200L) systemTapCount + 1 else 1
                                    lastSystemTapMs = nowMs
                                    if (nextCount >= 5) {
                                        systemTapCount = 0
                                        if (!showSecretIcons) {
                                            showSecretIcons = true
                                            Toast.makeText(context, "Ícones especiais desbloqueados!", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        systemTapCount = nextCount
                                    }
                                } else {
                                    systemTapCount = 0
                                }
                            }
                            if (isSelected) {
                                Button(
                                    onClick = onThemeClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_option_$mode")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onThemeClick,
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_option_$mode")
                                ) {
                                    Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showSecretIcons,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    com.example.ui.components.AppIconSelectorCard(
                        selectedMode = state.appIconMode,
                        onModeSelected = onAppIconModeSelected,
                        onPreviewGreeting = { option ->
                            previewGreeting = com.example.data.icons.AppIconOption.greetingFor(option)
                        },
                        onHide = { showSecretIcons = false }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

        }
        com.example.ui.components.DisclosureSection("Idiomas", "Idiomas e fontes das pesquisas") {
            SettingsLanguagesCard(
                enabledLanguages = state.enabledLanguages,
                onEnabledLanguagesChanged = onEnabledLanguagesChanged
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        com.example.ui.components.DisclosureSection("Leitura", "Modo e controles do leitor") {
            // Section: Reader Mode Preferences (Persisted via DataStore)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader_preferences_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo de Leitura Padrão",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = if (state.connectionDiagnosticsEnabled) "Estilo salvo no DataStore." else "Escolha como navegar pelas páginas.",
                                fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isWebtoon = state.readerMode == "WEBTOON"
                        if (isWebtoon) {
                            Button(
                                onClick = { onReaderModeSelected("WEBTOON") },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_mode_webtoon")
                            ) {
                                Text("Webtoon (Rolagem)", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onReaderModeSelected("WEBTOON") },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_mode_webtoon")
                            ) {
                                Text("Webtoon (Rolagem)", fontSize = 12.sp)
                            }
                        }

                        val isPaged = state.readerMode == "PAGED"
                        if (isPaged) {
                            Button(
                                onClick = { onReaderModeSelected("PAGED") },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_mode_paged")
                            ) {
                                Text("Página por Página", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onReaderModeSelected("PAGED") },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("reader_mode_paged")
                            ) {
                                Text("Página por Página", fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.ScreenRotation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bloqueio de Orientação da Tela no Leitor",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Escolha a orientação da tela.",
                                fontSize = 11.sp,
                                maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val orientationOptions = listOf(
                            "SENSOR" to "Livre",
                            "PORTRAIT" to "Retrato",
                            "LANDSCAPE" to "Paisagem"
                        )

                        orientationOptions.forEach { (orientationKey, label) ->
                            val isSelected = state.readerOrientation == orientationKey
                            if (isSelected) {
                                Button(
                                    onClick = { onReaderOrientationSelected(orientationKey) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reader_orientation_$orientationKey")
                                ) {
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onReaderOrientationSelected(orientationKey) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("reader_orientation_$orientationKey")
                                ) {
                                    Text(label, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo Tela Cheia Imersivo no Leitor",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Oculta as barras do sistema ao ler.",
                                fontSize = 11.sp,
                                maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = state.defaultFullscreenReader,
                            onCheckedChange = { onDefaultFullscreenToggled(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("default_fullscreen_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Seletor de Cor de Fundo do Leitor
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cor de Fundo da Leitura",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Adapte a leitura para o seu conforto visual.",
                                fontSize = 11.sp,
                                maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val bgColors = listOf(
                            "OLED" to "OLED",
                            "DARK" to "Cinza",
                            "SEPIA" to "Sépia",
                            "LIGHT" to "Claro"
                        )
                        bgColors.forEach { (key, label) ->
                            val isSelected = state.readerBackgroundColor == key
                            if (isSelected) {
                                Button(
                                    onClick = { onReaderBackgroundColorSelected(key) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).testTag("reader_bg_$key")
                                ) {
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onReaderBackgroundColorSelected(key) },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).testTag("reader_bg_$key")
                                ) {
                                    Text(label, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Inversão Noturna de Cores
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.InvertColors,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo Noturno Invertido",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Inverte as cores das páginas.",
                                fontSize = 11.sp,
                                maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = state.readerInvertColors,
                            onCheckedChange = { onReaderInvertColorsToggled(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("reader_invert_colors_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Pré-carregamento Inteligente (Pre-fetching)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pré-carregamento de páginas",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Prepara as próximas páginas para a leitura.",
                                fontSize = 11.sp,
                                maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = state.pagePreloadEnabled,
                            onCheckedChange = { onPagePreloadToggled(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.testTag("page_preload_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

        }
        com.example.ui.components.DisclosureSection("Atualizações dos favoritos", "Avisos de novos capítulos") {
            Text("Verifica os capítulos no idioma selecionado, com internet e bateria suficiente. Não mantém um serviço ativo. O Android pode adiar a consulta.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
            listOf(0 to "Desativado", 6 to "A cada 6 horas", 12 to "A cada 12 horas", 24 to "Uma vez por dia").forEach { (hours, label) ->
                androidx.compose.material3.TextButton(onClick = { onFavoriteUpdateIntervalChanged(hours) }, modifier = Modifier.fillMaxWidth()) {
                    Text((if (state.favoriteUpdateIntervalHours == hours) "✓ " else "") + label)
                }
            }
            Text("Ao abrir o app, também verifica se passou pelo menos 1 hora. A primeira consulta registra os capítulos existentes; os avisos começam nas próximas atualizações. Sem permissão de notificação, os avisos ficam em Biblioteca → Favoritos.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp))
        }
        com.example.ui.components.DisclosureSection("Bateria", "Economia durante a leitura") {
            SettingsBatteryCard(
                state = state,
                onBatterySaverToggled = onBatterySaverToggled,
                onBatterySaverDimPercentChanged = onBatterySaverDimPercentChanged
            )
        }
        com.example.ui.components.DisclosureSection("Armazenamento", "Downloads e cache de imagens") {
            SettingsStorageCard(
                context = context,
                state = state,
                onAutoCleanCacheToggled = onAutoCleanCacheToggled,
                onKeepFavoritesDownloadsToggled = onKeepFavoritesDownloadsToggled,
                onClearCacheClicked = onClearCacheClicked,
                onClearOldDownloadsAndCacheClicked = onClearOldDownloadsAndCacheClicked,
                onChooseExportFolder = onChooseExportFolder,
                onClearExportFolder = onClearExportFolder
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(modifier = Modifier.height(16.dp))

        com.example.ui.components.DisclosureSection("Tradução", "Inglês para português, no aparelho") {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(16.dp)) {
                    com.example.ui.components.TranslationModelControls(translationModelState, onDownloadTranslationModel)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        com.example.ui.components.DisclosureSection("Diagnóstico", "Testes de conexão e detalhes técnicos") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Modo de diagnóstico de conexão (debug)", fontWeight = FontWeight.Bold)
                        Text("Erros completos e testes de conexão.",
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Switch(checked = state.connectionDiagnosticsEnabled,
                        onCheckedChange = onConnectionDiagnosticsToggled,
                        modifier = Modifier.testTag("connection_diagnostics_switch"))
                }
            }
            Spacer(Modifier.height(16.dp))

            if (state.connectionDiagnosticsEnabled) {
            // Section 2: Dynamic JSON Scraper Rules Engine
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Arquitetura Modular & Scraping",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Atualize os seletores HTML de raspagem via JSON dinâmico sem precisar atualizar o APK na Play Store.",
                        fontSize = 13.sp,
                        maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = { showRulesModal = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_rules_button")
                    ) {
                        Text("Gerenciar Regras de Scraping (JSON)")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Section 3: Room Database Persistence Status
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Persistência Local (Room Database)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Seus favoritos e histórico de leitura são mantidos de forma resiliente em tabelas SQLite gerenciadas via Room.",
                        fontSize = 13.sp,
                        maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            }
        }
        // App Version and Build Info Footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Manga Reader v${com.example.BuildConfig.VERSION_NAME}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Versão ${com.example.BuildConfig.VERSION_NAME} (Build ${com.example.BuildConfig.VERSION_CODE})",
                fontSize = 11.sp,
                maxLines = if (state.connectionDiagnosticsEnabled) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }

    // Modal Dynamic Rules JSON Editor
    if (showRulesModal) {
        DynamicRulesDialog(
            currentJson = state.customRulesJson,
            onSaveRules = { newJson ->
                onSaveRulesJson(newJson)
                showRulesModal = false
            },
            onDismiss = { showRulesModal = false }
        )
    }
}
