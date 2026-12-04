package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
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
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.MochaBase
import com.example.ui.theme.MochaMauve
import com.example.ui.theme.MochaYellow
import com.example.ui.theme.ShimakuMotion
import com.example.ui.theme.rubberBandOverscroll
import com.example.ui.theme.staggeredRowReveal
import com.example.ui.theme.tactilePressScale
import com.example.ui.viewmodel.SettingsViewModel
import com.google.mlkit.nl.translate.TranslateLanguage
import kotlin.math.roundToInt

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
                    .widthIn(max = 640.dp)
                    .rubberBandOverscroll(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    val totalDictEntries = dictStatus.jaCount + dictStatus.zhCount + dictStatus.frCount
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier.staggeredRowReveal(0)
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
                    Column(modifier = Modifier.staggeredRowReveal(1)) {
                        SettingsSectionTitle("Appearance & Motion")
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
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    ToggleSettingRow(
                                        title = "Reduce motion",
                                        subtitle = "Turns off parallax, staggers, and elastic stretch alongside Android system settings",
                                        checked = prefs.reduceMotion,
                                        onCheckedChange = viewModel::toggleReduceMotion,
                                        tag = "toggle_reduce_motion"
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Column(modifier = Modifier.staggeredRowReveal(2)) {
                        SettingsSectionTitle("Playback & Sync")
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CaptionSyncOffsetRow(
                                    offsetMs = prefs.captionSyncOffsetMs,
                                    onOffsetChange = viewModel::setCaptionSyncOffsetMs
                                )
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
                }

                item {
                    Column(modifier = Modifier.staggeredRowReveal(3)) {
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
                }

                item {
                    Column(modifier = Modifier.staggeredRowReveal(4)) {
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
                }

                item {
                    Column(modifier = Modifier.staggeredRowReveal(5)) {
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
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(interactionSource)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onSelect
            )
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
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            swatches.forEach { swatch ->
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(swatch)
                )
            }
        }
    }
}

@Composable
private fun CaptionSyncOffsetRow(
    offsetMs: Int,
    onOffsetChange: (Int) -> Unit
) {
    val formattedOffset = when {
        offsetMs > 0 -> "+$offsetMs ms"
        offsetMs < 0 -> "$offsetMs ms"
        else -> "0 ms"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Caption sync offset", style = MaterialTheme.typography.titleSmall)
            Text(
                text = "Shift highlights earlier or later for Bluetooth headphones",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val minusInteraction = remember { MutableInteractionSource() }
        FilledTonalIconButton(
            onClick = { onOffsetChange((offsetMs - 25).coerceAtLeast(-300)) },
            enabled = offsetMs > -300,
            interactionSource = minusInteraction,
            modifier = Modifier
                .size(48.dp)
                .tactilePressScale(minusInteraction, enabled = offsetMs > -300)
                .testTag("sync_offset_minus")
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Shift captions earlier by 25 ms")
        }

        Text(
            text = formattedOffset,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .clickable(enabled = offsetMs != 0) { onOffsetChange(0) }
                .padding(horizontal = 4.dp)
                .testTag("sync_offset_value")
        )

        val plusInteraction = remember { MutableInteractionSource() }
        FilledTonalIconButton(
            onClick = { onOffsetChange((offsetMs + 25).coerceAtMost(300)) },
            enabled = offsetMs < 300,
            interactionSource = plusInteraction,
            modifier = Modifier
                .size(48.dp)
                .tactilePressScale(plusInteraction, enabled = offsetMs < 300)
                .testTag("sync_offset_plus")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Shift captions later by 25 ms")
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
        ShimakuStretchSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
fun ShimakuStretchSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val thumbProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(),
        label = "switch_thumb_pos"
    )
    val stretchPulse = remember { Animatable(0f) }
    var lastChecked by remember { mutableStateOf(checked) }

    LaunchedEffect(checked) {
        if (checked != lastChecked) {
            lastChecked = checked
            if (!reduceMotion) {
                stretchPulse.snapTo(1f)
                stretchPulse.animateTo(0f, animationSpec = ShimakuMotion.moveTween())
            }
        }
    }

    val trackColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(200),
        label = "switch_track_color"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (reduceMotion) snap() else ShimakuMotion.moveTween(200),
        label = "switch_thumb_color"
    )

    val density = LocalDensity.current
    val travelPx = with(density) { 20.dp.toPx() }
    val knobScaleX = if (reduceMotion) 1f else 1f + ShimakuMotion.KNOB_STRETCH_FACTOR * stretchPulse.value
    val knobScaleY = if (reduceMotion) 1f else 1f - 0.06f * stretchPulse.value

    Box(
        modifier = modifier
            .size(width = 52.dp, height = 48.dp)
            .semantics {
                stateDescription = if (checked) "On" else "Off"
            }
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .offset { IntOffset((travelPx * thumbProgress).roundToInt(), 0) }
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = knobScaleX
                        scaleY = knobScaleY
                    }
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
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
                val dlInteraction = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = onDownload,
                    interactionSource = dlInteraction,
                    modifier = Modifier
                        .height(48.dp)
                        .tactilePressScale(dlInteraction)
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
            val idxInteraction = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = onDownload,
                interactionSource = idxInteraction,
                modifier = Modifier
                    .height(48.dp)
                    .tactilePressScale(idxInteraction)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Index Full")
            }
        }
    }
}
