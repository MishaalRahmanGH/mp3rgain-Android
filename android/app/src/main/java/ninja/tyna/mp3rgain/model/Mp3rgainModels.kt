package ninja.tyna.mp3rgain.model

import kotlinx.serialization.Serializable

@Serializable
data class StoredTagPair(
    val key: String,
    val value: String,
)

@Serializable
data class AudioMetadata(
    val album: String? = null,
    val albumArtist: String? = null,
    val artist: String? = null,
    val musicbrainzAlbumId: String? = null,
    val disc: Long? = null,
    val track: Long? = null,
    val sizeBytes: Long = 0L,
    val container: String = "MP3",
)

@Serializable
data class FileRow(
    val index: Int,
    val stagedPath: String,
    val filename: String,
    val displayPath: String,
    val directory: String = "",
    val selected: Boolean = false,
    val statusKind: String = "pending",
    val statusLabel: String = "",
    val statusDetail: String? = null,
    val volume: Double? = null,
    val clipping: Boolean = false,
    val trackGain: Double? = null,
    val trackClip: Boolean = false,
    val albumVolume: Double? = null,
    val albumGain: Double? = null,
    val albumClip: Boolean = false,
    val albumLabel: String? = null,
    val bitrateKbps: Double? = null,
    val bitrateMode: String = "",
    val storedTagFormat: String? = null,
    val storedTrackGain: String? = null,
    val storedTags: List<StoredTagPair> = emptyList(),
    val appliedDb: Double = 0.0,
    val analyzed: Boolean = false,
    val meta: AudioMetadata? = null,
) {
    val hasAnyClippingRisk: Boolean
        get() = clipping || trackClip || albumClip

    val isModified: Boolean
        get() = kotlin.math.abs(appliedDb) > 0.001 || statusKind == "done" || statusKind == "done_from_tags"

    val isError: Boolean
        get() = statusKind == "error"
}

@Serializable
data class NormalizationSettings(
    val targetVolume: Double = 89.0,
    val analysisMode: String = "rg1",
    val albumGrouping: String = "folder",
    val preventClipping: Boolean = true,
    val preserveTimestamp: Boolean = true,
    val wrap: Boolean = false,
    val dryRun: Boolean = false,
    val useStoredTags: Boolean = false,
    val tagLayout: String = "split",
    val showFilenameOnly: Boolean = false,
    val uiLanguage: String? = null,
) {
    val modeEnum: AnalysisModeUi
        get() = AnalysisModeUi.fromId(analysisMode)

    val groupingEnum: AlbumGroupingUi
        get() = AlbumGroupingUi.fromId(albumGrouping)

    val tagLayoutEnum: TagLayoutUi
        get() = TagLayoutUi.fromId(tagLayout)

    /** Target value displayed on the active mode's scale (e.g. 89.0 dB in RG1, -18.0 LUFS in RG2). */
    val displayedTarget: Double
        get() = targetVolume + (modeEnum.referenceLevel - 89.0)
}

@Serializable
data class LanguageOption(
    val code: String,
    val nativeName: String,
)

@Serializable
data class EngineSnapshot(
    val version: String = "3.17.2",
    val files: List<FileRow> = emptyList(),
    val totalFiles: Int = 0,
    val selectedCount: Int = 0,
    val isProcessing: Boolean = false,
    val activeWorker: String? = null,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val sortColumn: String? = null,
    val sortDescending: Boolean = false,
    val volumeHeader: String = "Volume (dB)",
    val albumVolumeHeader: String = "Album Vol",
    val unitLabel: String = "dB",
    val referenceDb: Double = 89.0,
    val settings: NormalizationSettings = NormalizationSettings(),
    val languages: List<LanguageOption> = defaultLanguages(),
) {
    val activeSortColumn: SortColumnUi?
        get() = sortColumn?.let(SortColumnUi::fromId)

    val targetActionCount: Int
        get() = if (selectedCount > 0) selectedCount else totalFiles

    companion object {
        fun defaultLanguages(): List<LanguageOption> = listOf(
            LanguageOption("en", "English"),
            LanguageOption("de", "Deutsch"),
            LanguageOption("id", "Bahasa Indonesia"),
            LanguageOption("it", "Italiano"),
            LanguageOption("ja", "日本語"),
            LanguageOption("pt_BR", "Português (Brasil)"),
            LanguageOption("tr", "Türkçe"),
        )
    }
}

@Serializable
data class AlbumGroupSummary(
    val label: String,
    val mergedReleases: Boolean = false,
    val trackCount: Int = 0,
    val analyzedCount: Int = 0,
    val clippingCount: Int = 0,
    val albumGainDb: Double? = null,
    val albumVolume: Double? = null,
    val fileIndices: List<Int> = emptyList(),
    val sampleTracks: List<String> = emptyList(),
)

enum class AnalysisModeUi(
    val id: String,
    val shortLabel: String,
    val fullLabel: String,
    val description: String,
    val referenceLevel: Double,
    val unit: String,
) {
    RG1(
        id = "rg1",
        shortLabel = "RG 1.0",
        fullLabel = "ReplayGain 1.0 (89 dB)",
        description = "Classic mp3gain-compatible loudness scale at an 89 dB reference.",
        referenceLevel = 89.0,
        unit = "dB",
    ),
    RG2(
        id = "rg2",
        shortLabel = "RG 2.0",
        fullLabel = "ReplayGain 2.0 (-18 LUFS)",
        description = "ITU-R BS.1770 integrated loudness normalized to -18 LUFS.",
        referenceLevel = -18.0,
        unit = "LUFS",
    ),
    R128(
        id = "r128",
        shortLabel = "EBU R128",
        fullLabel = "EBU R128 (-23 LUFS)",
        description = "Broadcast ITU-R BS.1770 loudness target at -23 LUFS.",
        referenceLevel = -23.0,
        unit = "LUFS",
    );

    companion object {
        fun fromId(id: String): AnalysisModeUi = entries.firstOrNull { it.id == id } ?: RG1
    }
}

enum class AlbumGroupingUi(
    val id: String,
    val shortLabel: String,
    val description: String,
) {
    FOLDER(
        id = "folder",
        shortLabel = "Per folder",
        description = "Each parent folder is treated as a separate album (--album-by=dir).",
    ),
    TAG(
        id = "tag",
        shortLabel = "By tags",
        description = "Groups tracks by MusicBrainz Release ID or ALBUMARTIST / ALBUM (--album-by=tag).",
    ),
    SINGLE(
        id = "single",
        shortLabel = "Single album",
        description = "Treats all targeted tracks as one unified album (-a).",
    );

    companion object {
        fun fromId(id: String): AlbumGroupingUi = entries.firstOrNull { it.id == id } ?: FOLDER
    }
}

enum class TagLayoutUi(
    val id: String,
    val label: String,
    val description: String,
) {
    SPLIT(
        id = "split",
        label = "ReplayGain in ID3v2 + Undo in APEv2",
        description = "Recommended default: modern players read ID3v2 TXXX while mp3gain reads APEv2 undo.",
    ),
    APE(
        id = "ape",
        label = "All tags in APEv2",
        description = "Legacy byte-for-byte mp3gain layout (-s a).",
    ),
    ID3V2(
        id = "id3v2",
        label = "All tags in ID3v2",
        description = "Stores both ReplayGain and undo tags in ID3v2 TXXX frames (-s i).",
    );

    companion object {
        fun fromId(id: String): TagLayoutUi = entries.firstOrNull { it.id == id } ?: SPLIT
    }
}

enum class SortColumnUi(val code: Int, val id: String) {
    FILENAME(0, "filename"),
    VOLUME(1, "volume"),
    TRACK_GAIN(2, "track_gain"),
    ALBUM_VOLUME(3, "album_volume"),
    ALBUM_GAIN(4, "album_gain"),
    BITRATE(5, "bitrate"),
    BITRATE_MODE(6, "bitrate_mode"),
    STATUS(7, "status");

    companion object {
        fun fromId(id: String): SortColumnUi? = entries.firstOrNull { it.id == id }
    }
}

enum class ClickModeUi(val code: Int) {
    REPLACE(0),
    TOGGLE(1),
    RANGE(2),
    RANGE_ADD(3),
}

enum class EngineAction(val code: Int) {
    TRACK_ANALYSIS(1),
    ALBUM_ANALYSIS(2),
    APPLY_TRACK_GAIN(3),
    APPLY_ALBUM_GAIN(4),
    APPLY_MANUAL_GAIN(5),
    APPLY_CHANNEL_GAIN(6),
    UNDO(7),
    DELETE_TAGS(8),
    FIND_MAX_AMPLITUDE(9),
    CHECK_STORED_TAGS(10),
    CANCEL_WORK(11),
    REMOVE_SELECTED(12),
    CLEAR_FILES(13),
    SELECT_ALL(14),
    CLEAR_SELECTION(15),
}

@Serializable
enum class QuickFilter(val label: String) {
    ALL("All"),
    ANALYZED("Analyzed"),
    CLIPPING("Clipping risk"),
    MODIFIED("Modified"),
    ERRORS("Errors");

    fun matches(row: FileRow): Boolean = when (this) {
        ALL -> true
        ANALYZED -> row.analyzed || row.volume != null || row.trackGain != null
        CLIPPING -> row.hasAnyClippingRisk
        MODIFIED -> row.isModified
        ERRORS -> row.isError
    }
}

@Serializable
enum class WorkspaceViewMode {
    TABLE,
    CARDS,
}

@Serializable
enum class ThemePreference(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark"),
}
