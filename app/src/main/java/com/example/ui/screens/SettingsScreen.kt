package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.preferences.AppThemeOption
import com.example.domain.model.StudyLanguage
import com.example.ui.theme.CreamActiveCard
import com.example.ui.theme.CreamAmber
import com.example.ui.theme.CreamBackground
import com.example.ui.theme.LatteBase
import com.example.ui.theme.LatteMauve
import com.example.ui.theme.LatteYellow
import com.example.ui.theme.MochaBase
import com.example.ui.theme.MochaMauve
import com.example.ui.theme.MochaYellow
import com.example.ui.viewmodel.SettingsViewModel
import com.google.mlkit.nl.translate.TranslateLanguage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    showBackButton: Boolean = true,
    onNavigateBack: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val mlKitStatus by viewModel.mlKitStatus.collectAsStateWithLifecycle()
    val dictStatus by viewModel.dictionaryStatus.collectAsStateWithLifecycle()
    val voskState by viewModel.voskState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    val totalDictEntries = dictStatus.jaCount + dictStatus.zhCount + dictStatus.frCount
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Offline Readiness",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "$totalDictEntries dictionary entries indexed · ${mlKitStatus.downloadedCodes.size} translation models · ${voskState.installedLanguages.size} Vosk voice packs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    SettingsSectionTitle("Appearance & Theme")
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            AppThemeOption.entries.forEach { option ->
                                ThemeRow(
                                    option = option,
                                    selected = prefs.theme == option,
                                    onSelect = { viewModel.selectTheme(option) }
                                )
                            }
                        }
                    }
                }

                item {
                    SettingsSectionTitle("Playback & Translation")
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ToggleSettingRow(
                                title = "Auto-pause on word tap",
                                subtitle = "Pause playback automatically when opening a definition sheet",
                                checked = prefs.autoPauseOnWordTap,
                                onCheckedChange = viewModel::toggleAutoPauseOnWordTap,
                                tag = "toggle_auto_pause"
                            )
                            ToggleSettingRow(
                                title = "Prefer free online Google Translate",
                                subtitle = "Uses the GTX endpoint before ML Kit offline models (falls back to ML Kit if offline)",
                                checked = prefs.useOnlineTranslate,
                                onCheckedChange = viewModel::toggleOnlineTranslate,
                                tag = "toggle_online_translate"
                            )
                        }
                    }
                }

                item {
                    SettingsSectionTitle("Offline ML Kit Translation Models (~30 MB each)")
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (mlKitStatus.progressMessage.isNotBlank()) {
                                Text(
                                    text = mlKitStatus.progressMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (mlKitStatus.downloadingLanguage != null) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            val mlKitLangs = listOf(
                                StudyLanguage.JAPANESE to TranslateLanguage.JAPANESE,
                                StudyLanguage.CHINESE to TranslateLanguage.CHINESE,
                                StudyLanguage.FRENCH to TranslateLanguage.FRENCH,
                                StudyLanguage.SPANISH to TranslateLanguage.SPANISH,
                                StudyLanguage.GERMAN to TranslateLanguage.GERMAN
                            )
                            mlKitLangs.forEach { (lang, code) ->
                                val installed = code in mlKitStatus.downloadedCodes
                                val isDownloading = mlKitStatus.downloadingLanguage == lang
                                ModelDownloadRow(
                                    title = lang.displayName,
                                    subtitle = if (installed) "Downloaded for offline translation" else "Not downloaded",
                                    isInstalled = installed,
                                    isDownloading = isDownloading,
                                    onDownload = { viewModel.downloadMlKitModel(lang) },
                                    onDelete = { viewModel.deleteMlKitModel(lang) }
                                )
                            }
                        }
                    }
                }

                item {
                    SettingsSectionTitle("Offline Dictionaries (Room FTS4)")
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (dictStatus.statusMessage.isNotBlank()) {
                                Text(
                                    text = dictStatus.statusMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (dictStatus.isDownloading) {
                                LinearProgressIndicator(
                                    progress = { dictStatus.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            DictionaryPackRow(
                                title = "Japanese (JMdict Common)",
                                count = dictStatus.jaCount,
                                isDownloading = dictStatus.isDownloading && dictStatus.activeLanguage == StudyLanguage.JAPANESE,
                                onDownload = { viewModel.downloadDictionaryPack(StudyLanguage.JAPANESE) }
                            )
                            DictionaryPackRow(
                                title = "Chinese (CC-CEDICT)",
                                count = dictStatus.zhCount,
                                isDownloading = dictStatus.isDownloading && dictStatus.activeLanguage == StudyLanguage.CHINESE,
                                onDownload = { viewModel.downloadDictionaryPack(StudyLanguage.CHINESE) }
                            )
                            DictionaryPackRow(
                                title = "French (FreeDict fra-eng)",
                                count = dictStatus.frCount,
                                isDownloading = dictStatus.isDownloading && dictStatus.activeLanguage == StudyLanguage.FRENCH,
                                onDownload = { viewModel.downloadDictionaryPack(StudyLanguage.FRENCH) }
                            )
                        }
                    }
                }

                item {
                    SettingsSectionTitle("Offline Speech-to-Text (Vosk)")
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (voskState.statusMessage.isNotBlank()) {
                                Text(
                                    text = voskState.statusMessage,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (voskState.downloadingLanguage != null) {
                                LinearProgressIndicator(
                                    progress = { voskState.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            val voskLangs = listOf(
                                StudyLanguage.JAPANESE to "~48 MB",
                                StudyLanguage.CHINESE to "~42 MB",
                                StudyLanguage.FRENCH to "~41 MB",
                                StudyLanguage.ENGLISH to "~40 MB"
                            )
                            voskLangs.forEach { (lang, sizeHint) ->
                                val installed = lang in voskState.installedLanguages
                                val isDownloading = voskState.downloadingLanguage == lang
                                ModelDownloadRow(
                                    title = "${lang.displayName} ($sizeHint)",
                                    subtitle = if (installed) "Installed for no-captions transcription" else "On-demand download",
                                    isInstalled = installed,
                                    isDownloading = isDownloading,
                                    onDownload = { viewModel.downloadVoskModel(lang) },
                                    onDelete = { viewModel.deleteVoskModel(lang) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun ThemeRow(
    option: AppThemeOption,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val swatches: List<Color> = when (option) {
        AppThemeOption.CATPPUCCIN_MOCHA -> listOf(MochaBase, MochaMauve, MochaYellow)
        AppThemeOption.CATPPUCCIN_LATTE -> listOf(LatteBase, LatteMauve, LatteYellow)
        AppThemeOption.WARM_CREAM -> listOf(CreamBackground, CreamActiveCard, CreamAmber)
        AppThemeOption.DYNAMIC -> listOf(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag("theme_option_${option.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = option.displayName, style = MaterialTheme.typography.titleSmall)
            Text(
                text = option.subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            swatches.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun ModelDownloadRow(
    title: String,
    subtitle: String,
    isInstalled: Boolean,
    isDownloading: Boolean,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when {
            isDownloading -> {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
            isInstalled -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Installed",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove $title model"
                        )
                    }
                }
            }
            else -> {
                FilledTonalButton(
                    onClick = onDownload,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Get")
                }
            }
        }
    }
}

@Composable
private fun DictionaryPackRow(
    title: String,
    count: Int,
    isDownloading: Boolean,
    onDownload: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = "$count indexed entries",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (isDownloading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
        } else {
            FilledTonalButton(
                onClick = onDownload,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Index Full")
            }
        }
    }
}
