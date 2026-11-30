package ninja.tyna.mp3rgain.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fitInside
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.WindowInsetsRulers
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import ninja.tyna.mp3rgain.model.AnalysisModeUi
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.ui.adaptive.DesktopIconButton
import ninja.tyna.mp3rgain.ui.adaptive.ScrubbableScrollStateScrollbar
import ninja.tyna.mp3rgain.ui.theme.TabularNumericStyle
import kotlin.math.roundToInt

const val DIALOG_CARD_TAG = "mp3rgain_dialog_card"
const val DIALOG_CONFIRM_BUTTON_TAG = "mp3rgain_dialog_confirm"
const val DIALOG_DISMISS_BUTTON_TAG = "mp3rgain_dialog_dismiss"

private const val MP3_GAIN_STEP_DB = 1.505149978319906

/**
 * Shared responsive Material 3 Expressive modal frame:
 * - Uses `usePlatformDefaultWidth = false` + `widthIn(max = 540.dp)` so dialogs
 *   never squash horizontally on `360dp` compact phones or stretch awkwardly on
 *   ultrawide desktop monitors.
 * - Uses `Modifier.fitInside(WindowInsetsRulers.Ime.current)` so soft keyboards
 *   never obscure `OutlinedTextField` inputs.
 * - Uses `NavigationBackHandler` for Predictive Back dismissal (relying on
 *   `ComponentDialog`'s automatic `NavigationEventDispatcherOwner`).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpressiveModalFrame(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val navState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
        NavigationBackHandler(
            state = navState,
            onBackCompleted = onDismiss,
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .fitInside(WindowInsetsRulers.Ime.current)
                .padding(horizontal = 16.dp, vertical = 20.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 540.dp)
                    .fillMaxWidth()
                    .testTag(DIALOG_CARD_TAG),
            ) {
                val scrollState = rememberScrollState()
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(24.dp),
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Scrollable Body
                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(end = 6.dp),
                            content = content,
                        )
                        ScrubbableScrollStateScrollbar(
                            scrollState = scrollState,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }

                    // Action Row (FlowRow guarantees horizontal single-line labels with
                    // width > height and 48dp <= height <= 56dp even on 360dp compact phones)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        actions()
                    }
                }
            }
        }
    }
}

@Composable
fun ManualGainDialog(
    targetFileCount: Int,
    onDismiss: () -> Unit,
    onConfirmSteps: (Int) -> Unit,
) {
    var steps by rememberSaveable { mutableIntStateOf(0) }
    var textInput by rememberSaveable { mutableStateOf("0") }

    fun updateSteps(next: Int) {
        val clamped = next.coerceIn(-64, 64)
        steps = clamped
        textInput = clamped.toString()
    }

    val deltaDb = steps * MP3_GAIN_STEP_DB

    ExpressiveModalFrame(
        icon = Icons.Outlined.Tune,
        title = "Apply Manual Gain Steps",
        subtitle = "Adjusts global_gain in exact 1.505 dB steps across $targetFileCount targeted file(s).",
        onDismiss = onDismiss,
        actions = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_DISMISS_BUTTON_TAG),
            ) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { onConfirmSteps(steps) },
                enabled = steps != 0,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(if (steps != 0) PointerIcon.Hand else PointerIcon.Default)
                    .testTag(DIALOG_CONFIRM_BUTTON_TAG),
            ) {
                Text("Apply Steps", maxLines = 1, softWrap = false)
            }
        },
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                DesktopIconButton(
                    tooltip = "Decrease by 1 step (-1.51 dB)",
                    onClick = { updateSteps(steps - 1) },
                    enabled = steps > -64,
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Decrease step")
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "%+d steps".format(steps),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "%+.2f dB".format(deltaDb),
                        style = TabularNumericStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                DesktopIconButton(
                    tooltip = "Increase by 1 step (+1.51 dB)",
                    onClick = { updateSteps(steps + 1) },
                    enabled = steps < 64,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Increase step")
                }
            }
        }

        Slider(
            value = steps.coerceIn(-24, 24).toFloat(),
            onValueChange = { updateSteps(it.roundToInt()) },
            valueRange = -24f..24f,
            steps = 47,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = textInput,
            onValueChange = { raw ->
                textInput = raw
                raw.trim().toIntOrNull()?.let { parsed ->
                    steps = parsed.coerceIn(-64, 64)
                }
            },
            label = { Text("Exact step count (-64 to +64)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun ChannelGainDialog(
    targetFileCount: Int,
    onDismiss: () -> Unit,
    onConfirmChannelSteps: (channel: Int, steps: Int) -> Unit,
) {
    var channel by rememberSaveable { mutableIntStateOf(0) }
    var steps by rememberSaveable { mutableIntStateOf(0) }

    val deltaDb = steps * MP3_GAIN_STEP_DB

    ExpressiveModalFrame(
        icon = Icons.Outlined.Equalizer,
        title = "Independent MP3 Channel Gain",
        subtitle = "Balances Left or Right stereo channel global_gain on $targetFileCount MP3 file(s) (-l).",
        onDismiss = onDismiss,
        actions = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_DISMISS_BUTTON_TAG),
            ) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { onConfirmChannelSteps(channel, steps) },
                enabled = steps != 0,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(if (steps != 0) PointerIcon.Hand else PointerIcon.Default)
                    .testTag(DIALOG_CONFIRM_BUTTON_TAG),
            ) {
                Text("Apply Channel Gain", maxLines = 1, softWrap = false)
            }
        },
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf(0 to "Left Channel (0)", 1 to "Right Channel (1)").forEachIndexed { idx, (ch, label) ->
                SegmentedButton(
                    selected = channel == ch,
                    onClick = { channel = ch },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(PointerIcon.Hand),
                ) {
                    Text(label, maxLines = 1, softWrap = false)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                DesktopIconButton(
                    tooltip = "Decrease channel step",
                    onClick = { steps = (steps - 1).coerceIn(-64, 64) },
                    enabled = steps > -64,
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "Decrease channel step")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "%+d steps (%+.2f dB)".format(steps, deltaDb),
                        style = TabularNumericStyle.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Text(
                        text = if (channel == 0) "Left stereo granules only" else "Right stereo granules only",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DesktopIconButton(
                    tooltip = "Increase channel step",
                    onClick = { steps = (steps + 1).coerceIn(-64, 64) },
                    enabled = steps < 64,
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Increase channel step")
                }
            }
        }

        Slider(
            value = steps.coerceIn(-16, 16).toFloat(),
            onValueChange = { steps = it.roundToInt() },
            valueRange = -16f..16f,
            steps = 31,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TargetLoudnessDialog(
    settings: NormalizationSettings,
    unitLabel: String,
    onDismiss: () -> Unit,
    onSaveTargetVolume: (Double) -> Unit,
) {
    val mode = settings.modeEnum
    val scaleOffset = mode.referenceLevel - 89.0
    val minDisplayed = 75.0 + scaleOffset
    val maxDisplayed = 100.0 + scaleOffset

    var inputText by rememberSaveable(settings.targetVolume, settings.analysisMode) {
        mutableStateOf("%.1f".format(settings.displayedTarget))
    }

    val parsedDisplayed = inputText.trim().replace(',', '.').toDoubleOrNull()
    val validRg1Target = parsedDisplayed?.let { (it - scaleOffset).coerceIn(75.0, 100.0) }

    val presets = when (mode) {
        AnalysisModeUi.RG1 -> listOf(86.0, 89.0, 92.0, 95.0)
        AnalysisModeUi.RG2 -> listOf(-21.0, -18.0, -16.0, -14.0)
        AnalysisModeUi.R128 -> listOf(-24.0, -23.0, -18.0, -16.0)
    }

    ExpressiveModalFrame(
        icon = Icons.Outlined.Tune,
        title = "Target Loudness (${mode.shortLabel})",
        subtitle = "Enter a target between %.1f %s and %.1f %s.".format(
            minDisplayed,
            unitLabel,
            maxDisplayed,
            unitLabel,
        ),
        onDismiss = onDismiss,
        actions = {
            OutlinedButton(
                onClick = { inputText = "%.1f".format(mode.referenceLevel) },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Text("Reset Default", maxLines = 1, softWrap = false)
            }
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_DISMISS_BUTTON_TAG),
            ) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
            Button(
                onClick = { validRg1Target?.let(onSaveTargetVolume) },
                enabled = validRg1Target != null,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(if (validRg1Target != null) PointerIcon.Hand else PointerIcon.Default)
                    .testTag(DIALOG_CONFIRM_BUTTON_TAG),
            ) {
                Text("Save Target", maxLines = 1, softWrap = false)
            }
        },
    ) {
        OutlinedTextField(
            value = inputText,
            onValueChange = { inputText = it },
            label = { Text("Target level ($unitLabel)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { preset ->
                val label = "%.1f %s".format(preset, unitLabel)
                FilterChip(
                    selected = parsedDisplayed != null && kotlin.math.abs(parsedDisplayed - preset) < 0.05,
                    onClick = { inputText = "%.1f".format(preset) },
                    label = { Text(label, maxLines = 1, softWrap = false) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .pointerHoverIcon(PointerIcon.Hand),
                )
            }
        }
    }
}

@Composable
fun DeleteTagsConfirmDialog(
    targetFileCount: Int,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    ExpressiveModalFrame(
        icon = Icons.Outlined.DeleteOutline,
        title = "Delete Stored ReplayGain Tags?",
        subtitle = "Affects $targetFileCount audio file(s).",
        onDismiss = onDismiss,
        actions = {
            TextButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_DISMISS_BUTTON_TAG),
            ) {
                Text("Cancel", maxLines = 1, softWrap = false)
            }
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_CONFIRM_BUTTON_TAG),
            ) {
                Text("Delete Tags", maxLines = 1, softWrap = false)
            }
        },
    ) {
        Text(
            text = "This removes stored REPLAYGAIN_* and MP3GAIN_UNDO metadata tags from the targeted files. Audio frames stay untouched, but future one-click undo history for prior gain changes will no longer be available.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun KeyboardShortcutsDialog(onDismiss: () -> Unit) {
    val shortcutGroups = listOf(
        "File & Selection" to listOf(
            "Ctrl + O" to "Add audio files",
            "Ctrl + Shift + O" to "Add folder (with subfolders)",
            "Ctrl + F" to "Focus search filter",
            "Ctrl + A" to "Select all tracks",
            "Delete / Backspace" to "Remove selected tracks from list",
            "Esc" to "Close dialog or clear selection",
        ),
        "Loudness Analysis & Gain" to listOf(
            "Ctrl + R" to "Run Track Analysis",
            "Ctrl + Shift + R" to "Run Album Analysis",
            "Ctrl + G" to "Apply Track Gain",
            "Ctrl + Shift + G" to "Apply Album Gain",
            "Ctrl + Z" to "Undo applied gain",
        ),
        "Navigation & Desktop" to listOf(
            "Ctrl + 1 / 2 / 3" to "Switch to Workspace / Albums / Settings",
            "Ctrl + /" to "Open Keyboard Shortcuts reference",
            "Shift + F10 / Menu" to "Open context menu on focused track",
            "Enter / Space" to "Inspect focused track",
        ),
    )

    ExpressiveModalFrame(
        icon = Icons.Outlined.Keyboard,
        title = "Keyboard Shortcuts",
        subtitle = "Also available anytime in the system Keyboard Shortcut Helper (Search + / on Googlebooks).",
        onDismiss = onDismiss,
        actions = {
            Button(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_CONFIRM_BUTTON_TAG),
            ) {
                Text("Done", maxLines = 1, softWrap = false)
            }
        },
    ) {
        shortcutGroups.forEachIndexed { groupIdx, (groupTitle, items) ->
            if (groupIdx > 0) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            }
            Text(
                text = groupTitle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            items.forEach { (chord, actionLabel) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = chord,
                            style = TabularNumericStyle.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutMp3rgainDialog(
    version: String,
    onDismiss: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    ExpressiveModalFrame(
        icon = Icons.Outlined.Info,
        title = "About MP3RGain",
        subtitle = "Engine v$version • Material 3 Expressive Edition",
        onDismiss = onDismiss,
        actions = {
            OutlinedButton(
                onClick = {
                    runCatching { uriHandler.openUri("https://github.com/MishaalRahmanGH/mp3rgain-Android") }
                },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand),
            ) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("GitHub Repo", maxLines = 1, softWrap = false)
            }
            Button(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp, max = 56.dp)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .testTag(DIALOG_CONFIRM_BUTTON_TAG),
            ) {
                Text("Close", maxLines = 1, softWrap = false)
            }
        },
    ) {
        Text(
            text = "MP3RGain is a modern, memory-safe Rust replacement for classic mp3gain and aacgain, paired with an adaptive Material 3 Expressive interface crafted for Googlebooks, tablets, foldables, and Android phones.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = "• Losslessly adjusts MP3 and AAC/M4A global_gain frame fields in 1.5 dB steps with zero re-encoding.\n• Supports ReplayGain 1.0 (89 dB), ReplayGain 2.0 (-18 LUFS), and EBU R128 (-23 LUFS).\n• Writes reversible ID3v2 / APEv2 / MP4 freeform tags for instant one-click undo.\n• Licensed under the MIT License.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
