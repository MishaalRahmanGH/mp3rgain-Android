package ninja.tyna.mp3rgain.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.LocalUiMediaScope
import androidx.compose.ui.UiMediaScope
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ninja.tyna.mp3rgain.model.AlbumGroupSummary
import ninja.tyna.mp3rgain.model.AudioMetadata
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.FileRow
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.model.StoredTagPair
import ninja.tyna.mp3rgain.ui.Mp3rgainAdaptiveShell
import ninja.tyna.mp3rgain.ui.adaptive.CaptionBarMetrics
import ninja.tyna.mp3rgain.ui.navigation.TopLevelDestination
import ninja.tyna.mp3rgain.ui.theme.Mp3rgainTheme

@Preview(name = "1. Phone (360dp)", device = Devices.PHONE, showBackground = true)
@Preview(name = "2. Foldable (Unfolded)", device = Devices.FOLDABLE, showBackground = true)
@Preview(name = "3. Tablet", device = Devices.TABLET, showBackground = true)
@Preview(name = "4. Googlebook Desktop", device = Devices.DESKTOP, showBackground = true)
annotation class FormFactorPreviews

internal object PreviewSampleData {

    val sampleFiles: List<FileRow> = listOf(
        FileRow(
            index = 0,
            stagedPath = "virtual://music/Discovery/01_One_More_Time.mp3",
            filename = "01 - One More Time.mp3",
            displayPath = "Music/Daft Punk - Discovery/01 - One More Time.mp3",
            directory = "Music/Daft Punk - Discovery",
            selected = true,
            statusKind = "analyzed",
            statusLabel = "OK",
            volume = 95.4,
            clipping = true,
            trackGain = -6.40,
            trackClip = false,
            albumVolume = 94.8,
            albumGain = -5.80,
            albumClip = false,
            albumLabel = "Daft Punk / Discovery",
            bitrateKbps = 320.0,
            bitrateMode = "CBR",
            storedTagFormat = "ID3v2+APE",
            storedTrackGain = "-6.40 dB",
            storedTags = listOf(
                StoredTagPair("REPLAYGAIN_TRACK_GAIN", "-6.40 dB"),
                StoredTagPair("REPLAYGAIN_TRACK_PEAK", "1.042118"),
                StoredTagPair("REPLAYGAIN_ALBUM_GAIN", "-5.80 dB"),
                StoredTagPair("MP3GAIN_UNDO", "+004,+004,N"),
            ),
            analyzed = true,
            meta = AudioMetadata(
                album = "Discovery",
                albumArtist = "Daft Punk",
                artist = "Daft Punk",
                disc = 1L,
                track = 1L,
                sizeBytes = 12_840_192L,
                container = "MP3",
            ),
        ),
        FileRow(
            index = 1,
            stagedPath = "virtual://music/Discovery/02_Aerodynamic.mp3",
            filename = "02 - Aerodynamic.mp3",
            displayPath = "Music/Daft Punk - Discovery/02 - Aerodynamic.mp3",
            directory = "Music/Daft Punk - Discovery",
            selected = false,
            statusKind = "done",
            statusLabel = "Done",
            volume = 89.2,
            clipping = false,
            trackGain = -0.20,
            trackClip = false,
            albumVolume = 89.0,
            albumGain = 0.0,
            albumClip = false,
            albumLabel = "Daft Punk / Discovery",
            bitrateKbps = 278.0,
            bitrateMode = "VBR",
            storedTagFormat = "ID3v2+APE",
            storedTrackGain = "-0.20 dB",
            appliedDb = -4.515,
            analyzed = true,
            meta = AudioMetadata(
                album = "Discovery",
                albumArtist = "Daft Punk",
                artist = "Daft Punk",
                disc = 1L,
                track = 2L,
                sizeBytes = 8_912_384L,
                container = "MP3",
            ),
        ),
        FileRow(
            index = 2,
            stagedPath = "virtual://music/Discovery/03_Digital_Love.m4a",
            filename = "03 - Digital Love.m4a",
            displayPath = "Music/Daft Punk - Discovery/03 - Digital Love.m4a",
            directory = "Music/Daft Punk - Discovery",
            selected = false,
            statusKind = "analyzed",
            statusLabel = "OK",
            volume = 93.1,
            clipping = false,
            trackGain = -4.10,
            trackClip = false,
            albumVolume = 94.8,
            albumGain = -5.80,
            albumClip = false,
            albumLabel = "Daft Punk / Discovery",
            bitrateKbps = 256.0,
            bitrateMode = "AAC",
            storedTagFormat = "MP4",
            storedTrackGain = "-4.10 dB",
            analyzed = true,
            meta = AudioMetadata(
                album = "Discovery",
                albumArtist = "Daft Punk",
                artist = "Daft Punk",
                disc = 1L,
                track = 3L,
                sizeBytes = 9_642_000L,
                container = "MP4/AAC",
            ),
        ),
        FileRow(
            index = 3,
            stagedPath = "virtual://music/Midnight_City/01_Midnight_City.mp3",
            filename = "01 - Midnight City.mp3",
            displayPath = "Music/M83 - Hurry Up, We're Dreaming/01 - Midnight City.mp3",
            directory = "Music/M83 - Hurry Up, We're Dreaming",
            selected = false,
            statusKind = "analyzed",
            statusLabel = "OK",
            volume = 96.8,
            clipping = true,
            trackGain = -7.80,
            trackClip = true,
            albumVolume = 96.2,
            albumGain = -7.20,
            albumClip = false,
            albumLabel = "M83 / Hurry Up, We're Dreaming",
            bitrateKbps = 320.0,
            bitrateMode = "CBR",
            analyzed = true,
            meta = AudioMetadata(
                album = "Hurry Up, We're Dreaming",
                albumArtist = "M83",
                artist = "M83",
                disc = 1L,
                track = 1L,
                sizeBytes = 10_211_400L,
                container = "MP3",
            ),
        ),
    )

    val sampleGroups: List<AlbumGroupSummary> = listOf(
        AlbumGroupSummary(
            label = "Daft Punk / Discovery",
            mergedReleases = false,
            trackCount = 3,
            analyzedCount = 3,
            clippingCount = 1,
            albumGainDb = -5.80,
            albumVolume = 94.8,
            fileIndices = listOf(0, 1, 2),
            sampleTracks = listOf("01 - One More Time.mp3", "02 - Aerodynamic.mp3", "03 - Digital Love.m4a"),
        ),
        AlbumGroupSummary(
            label = "M83 / Hurry Up, We're Dreaming",
            mergedReleases = false,
            trackCount = 1,
            analyzedCount = 1,
            clippingCount = 1,
            albumGainDb = -7.20,
            albumVolume = 96.2,
            fileIndices = listOf(3),
            sampleTracks = listOf("01 - Midnight City.mp3"),
        ),
    )

    val populatedSnapshot = EngineSnapshot(
        version = "3.17.2",
        files = sampleFiles,
        totalFiles = sampleFiles.size,
        selectedCount = 1,
        isProcessing = false,
        statusMessage = "Analyzed 4 tracks across 2 albums • Ready to normalize",
        settings = NormalizationSettings(
            targetVolume = 89.0,
            analysisMode = "rg1",
            albumGrouping = "tag",
            preventClipping = true,
        ),
    )

    val googlebookCaptionMetrics = CaptionBarMetrics(
        height = 54.dp,
        startReserve = 0.dp,
        endReserve = 148.dp,
        topStatusInset = 0.dp,
        hasDesktopCaption = true,
    )
}

@FormFactorPreviews
@Composable
fun Mp3rgainWorkspaceAdaptivePreviews() {
    Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
        Mp3rgainAdaptiveShell(
            snapshot = PreviewSampleData.populatedSnapshot,
            albumGroups = PreviewSampleData.sampleGroups,
            useDynamicColor = false,
        )
    }
}

@Preview(
    name = "Googlebook Desktop Light (Multi-Pane Inspector)",
    widthDp = 1280,
    heightDp = 800,
    showBackground = true,
)
@Composable
fun Mp3rgainGooglebookLightInspectorPreview() {
    Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
        Mp3rgainAdaptiveShell(
            snapshot = PreviewSampleData.populatedSnapshot,
            albumGroups = PreviewSampleData.sampleGroups,
            useDynamicColor = false,
            captionMetricsOverride = PreviewSampleData.googlebookCaptionMetrics,
            initialInspectedPath = PreviewSampleData.sampleFiles.first().stagedPath,
        )
    }
}

@Preview(
    name = "Googlebook Desktop Dark (Multi-Pane + Caption Reserve)",
    widthDp = 1280,
    heightDp = 800,
    showBackground = true,
)
@Composable
fun Mp3rgainGooglebookDarkPreview() {
    Mp3rgainTheme(darkTheme = true, dynamicColor = false) {
        Mp3rgainAdaptiveShell(
            snapshot = PreviewSampleData.populatedSnapshot.copy(
                isProcessing = true,
                progress = 0.64f,
                statusMessage = "Applying lossless ReplayGain frames (3 / 4)…",
            ),
            albumGroups = PreviewSampleData.sampleGroups,
            useDynamicColor = false,
            captionMetricsOverride = PreviewSampleData.googlebookCaptionMetrics,
            initialInspectedPath = PreviewSampleData.sampleFiles.first().stagedPath,
        )
    }
}

@OptIn(
    ExperimentalComposeUiApi::class,
    androidx.compose.ui.ExperimentalMediaQueryApi::class,
)
@Preview(
    name = "Foldable Tabletop Posture (Inspector Hinge Split)",
    widthDp = 840,
    heightDp = 760,
    showBackground = true,
)
@Composable
fun Mp3rgainFoldableTabletopPreview() {
    @Suppress("OPT_IN_USAGE")
    ComposeUiFlags.isMediaQueryIntegrationEnabled = true

    val baseScope = LocalUiMediaScope.current
    val tabletopScope = remember(baseScope) {
        object : UiMediaScope by baseScope {
            override val windowPosture: UiMediaScope.WindowPosture = UiMediaScope.WindowPosture(
                listOf(
                    UiMediaScope.WindowFold(
                        state = UiMediaScope.FoldState.HalfOpened,
                        orientation = UiMediaScope.FoldOrientation.Horizontal,
                    ),
                ),
            )
        }
    }

    CompositionLocalProvider(LocalUiMediaScope provides tabletopScope) {
        Mp3rgainTheme(darkTheme = true, dynamicColor = false) {
            Mp3rgainAdaptiveShell(
                snapshot = PreviewSampleData.populatedSnapshot,
                albumGroups = PreviewSampleData.sampleGroups,
                useDynamicColor = false,
                initialInspectedPath = PreviewSampleData.sampleFiles.first().stagedPath,
            )
        }
    }
}

@Preview(
    name = "Googlebook Empty Drop-Zone",
    widthDp = 1120,
    heightDp = 720,
    showBackground = true,
)
@Composable
fun Mp3rgainEmptyDropZonePreview() {
    Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
        Mp3rgainAdaptiveShell(
            snapshot = EngineSnapshot(),
            albumGroups = emptyList(),
            useDynamicColor = false,
            captionMetricsOverride = PreviewSampleData.googlebookCaptionMetrics,
        )
    }
}

@Preview(
    name = "Albums Batch Overview (Desktop)",
    widthDp = 1180,
    heightDp = 760,
    showBackground = true,
)
@Composable
fun Mp3rgainAlbumsOverviewPreview() {
    Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
        Mp3rgainAdaptiveShell(
            snapshot = PreviewSampleData.populatedSnapshot,
            albumGroups = PreviewSampleData.sampleGroups,
            useDynamicColor = false,
            captionMetricsOverride = PreviewSampleData.googlebookCaptionMetrics,
            initialDestination = TopLevelDestination.ALBUMS,
        )
    }
}
