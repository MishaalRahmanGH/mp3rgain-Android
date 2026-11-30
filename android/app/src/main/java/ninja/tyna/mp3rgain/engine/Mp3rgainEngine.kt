package ninja.tyna.mp3rgain.engine

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import ninja.tyna.mp3rgain.DocumentBridge
import ninja.tyna.mp3rgain.Mp3rguiCallback
import ninja.tyna.mp3rgain.NativeEngine
import ninja.tyna.mp3rgain.model.AlbumGroupSummary
import ninja.tyna.mp3rgain.model.AudioMetadata
import ninja.tyna.mp3rgain.model.ClickModeUi
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.FileRow
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.model.SortColumnUi
import ninja.tyna.mp3rgain.model.StoredTagPair
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Abstraction over the lossless `mp3rgain` Rust engine (`libmp3rgui_android.so`)
 * with an in-memory fallback implementation for Compose Previews and JVM
 * Robolectric UI tests.
 */
interface Mp3rgainEngine : AutoCloseable {
    val state: StateFlow<EngineSnapshot>
    val albumGroups: StateFlow<List<AlbumGroupSummary>>

    fun addStagedFiles(files: List<DocumentBridge.StagedFile>)
    fun clickRow(fileIndex: Int, mode: ClickModeUi)
    fun setSelection(indices: IntArray)
    fun toggleSort(column: SortColumnUi)
    fun runAction(action: EngineAction, param1: Int = 0, param2: Int = 0)
    fun revealFile(fileIndex: Int)
    fun updateSettings(settings: NormalizationSettings)
    fun onLocaleChanged(localeTag: String)
    fun setStatusMessage(message: String)
    fun refreshAlbumGroups()
    fun saveState()
}

private val EngineJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Production JNI-backed engine driving `libmp3rgui_android.so`.
 */
class NativeMp3rgainEngine private constructor(
    private val handle: Long,
    @Suppress("unused") private val callbackRef: Mp3rguiCallback,
    dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
) : Mp3rgainEngine {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _state = MutableStateFlow(EngineSnapshot())
    override val state: StateFlow<EngineSnapshot> = _state.asStateFlow()

    private val _albumGroups = MutableStateFlow<List<AlbumGroupSummary>>(emptyList())
    override val albumGroups: StateFlow<List<AlbumGroupSummary>> = _albumGroups.asStateFlow()

    private val dirtySignals = MutableSharedFlow<Unit>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @Volatile
    private var closed = false

    init {
        scope.launch {
            pollNow()
            dirtySignals.collect {
                pollNow()
                // Throttle burst updates during fast multi-core scans to ~60 Hz.
                if (_state.value.isProcessing) {
                    delay(16L)
                }
            }
        }
    }

    internal fun signalDirty() {
        if (!closed) {
            dirtySignals.tryEmit(Unit)
        }
    }

    private fun pollNow() {
        if (closed || handle == 0L) return
        val raw = NativeEngine.pollStateJson(handle) ?: return
        val parsed = runCatching {
            EngineJson.decodeFromString(EngineSnapshot.serializer(), raw)
        }.getOrNull() ?: return
        val previous = _state.value
        _state.value = parsed
        if (
            previous.totalFiles != parsed.totalFiles ||
            previous.isProcessing != parsed.isProcessing ||
            previous.settings.albumGrouping != parsed.settings.albumGrouping ||
            previous.settings.targetVolume != parsed.settings.targetVolume
        ) {
            refreshAlbumGroupsInternal()
        }
    }

    private fun refreshAlbumGroupsInternal() {
        if (closed || handle == 0L) return
        val raw = NativeEngine.getAlbumGroupsJson(handle) ?: return
        val groups = runCatching {
            EngineJson.decodeFromString<List<AlbumGroupSummary>>(raw)
        }.getOrNull() ?: return
        _albumGroups.value = groups
    }

    override fun addStagedFiles(files: List<DocumentBridge.StagedFile>) {
        if (closed || files.isEmpty()) return
        scope.launch {
            val staged = Array(files.size) { files[it].stagedPath }
            val display = Array(files.size) { files[it].displayPath }
            NativeEngine.addStagedFiles(handle, staged, display)
            pollNow()
        }
    }

    override fun clickRow(fileIndex: Int, mode: ClickModeUi) {
        if (closed) return
        scope.launch {
            NativeEngine.clickRow(handle, fileIndex, mode.code)
            pollNow()
        }
    }

    override fun setSelection(indices: IntArray) {
        if (closed) return
        scope.launch {
            NativeEngine.setSelection(handle, indices)
            pollNow()
        }
    }

    override fun toggleSort(column: SortColumnUi) {
        if (closed) return
        scope.launch {
            NativeEngine.toggleSort(handle, column.code)
            pollNow()
        }
    }

    override fun runAction(action: EngineAction, param1: Int, param2: Int) {
        if (closed) return
        scope.launch {
            NativeEngine.runAction(handle, action.code, param1, param2)
            pollNow()
        }
    }

    override fun revealFile(fileIndex: Int) {
        if (closed) return
        scope.launch {
            NativeEngine.revealFile(handle, fileIndex)
            pollNow()
        }
    }

    override fun updateSettings(settings: NormalizationSettings) {
        if (closed) return
        scope.launch {
            val encoded = EngineJson.encodeToString(NormalizationSettings.serializer(), settings)
            NativeEngine.updateSettings(handle, encoded)
            pollNow()
            refreshAlbumGroupsInternal()
        }
    }

    override fun onLocaleChanged(localeTag: String) {
        if (closed) return
        scope.launch {
            NativeEngine.onLocaleChanged(handle, localeTag)
            pollNow()
        }
    }

    override fun setStatusMessage(message: String) {
        if (closed) return
        scope.launch {
            NativeEngine.setStatusMessage(handle, message)
            pollNow()
        }
    }

    override fun refreshAlbumGroups() {
        if (closed) return
        scope.launch {
            refreshAlbumGroupsInternal()
        }
    }

    override fun saveState() {
        if (closed || handle == 0L) return
        NativeEngine.saveState(handle)
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        NativeEngine.destroy(handle)
    }

    companion object {
        fun tryCreate(
            context: Context,
            documentBridge: DocumentBridge,
            localeTag: String,
        ): NativeMp3rgainEngine? {
            if (!NativeEngine.ensureLoaded()) return null
            var engineRef: NativeMp3rgainEngine? = null
            val callback = object : Mp3rguiCallback {
                override fun onEngineDirty() {
                    engineRef?.signalDirty()
                }

                override fun onRevealInFileManager(stagedPath: String): String? {
                    return documentBridge.revealInFileManager(stagedPath)
                }

                override fun onSyncModifiedFile(
                    stagedPath: String,
                    preserveTimestamp: Boolean,
                ): String? {
                    return documentBridge.syncBackFile(stagedPath, preserveTimestamp)
                }

                override fun onFilesRemoved(stagedPaths: Array<String>) {
                    documentBridge.removeStagedFiles(stagedPaths)
                }
            }
            val handle = NativeEngine.create(
                callback = callback,
                filesDir = context.filesDir.absolutePath,
                stagedRoot = documentBridge.stagedRoot.absolutePath,
                localeTag = localeTag,
            )
            if (handle == 0L) return null
            val created = NativeMp3rgainEngine(handle, callback)
            engineRef = created
            return created
        }
    }
}

/**
 * Pure-Kotlin deterministic engine used in Compose `@Preview`s and headless
 * Robolectric JVM UI tests when native JNI `.so` libraries are not loaded.
 */
class InMemoryMp3rgainEngine(
    initialSnapshot: EngineSnapshot = EngineSnapshot(),
    initialGroups: List<AlbumGroupSummary> = emptyList(),
) : Mp3rgainEngine {

    private data class RawEntry(
        val stagedPath: String,
        val displayPath: String,
        val filename: String,
        val directory: String,
        val measuredTrackGainAt89: Double? = null,
        val measuredAlbumGainAt89: Double? = null,
        val peak: Double = 0.68,
        val appliedDb: Double = 0.0,
        val statusKind: String = "pending",
        val statusLabel: String = "",
        val statusDetail: String? = null,
        val bitrateKbps: Double? = 320.0,
        val bitrateMode: String = "CBR",
        val storedTagFormat: String? = null,
        val storedTags: List<StoredTagPair> = emptyList(),
        val meta: AudioMetadata = AudioMetadata(),
    )

    private val entries = mutableListOf<RawEntry>()
    private val selectedSet = linkedSetOf<Int>()
    private var selectionAnchor: Int? = null
    private var sortCol: SortColumnUi? = initialSnapshot.activeSortColumn
    private var sortDesc: Boolean = initialSnapshot.sortDescending
    private var settings: NormalizationSettings = initialSnapshot.settings
    private var statusMessage: String = initialSnapshot.statusMessage
    private var isProcessing: Boolean = initialSnapshot.isProcessing
    private var activeWorker: String? = initialSnapshot.activeWorker
    private var progress: Float = initialSnapshot.progress

    private val _state = MutableStateFlow(initialSnapshot)
    override val state: StateFlow<EngineSnapshot> = _state.asStateFlow()

    private val _albumGroups = MutableStateFlow(initialGroups)
    override val albumGroups: StateFlow<List<AlbumGroupSummary>> = _albumGroups.asStateFlow()

    var lastRevealedPath: String? = null
        private set

    init {
        if (initialSnapshot.files.isNotEmpty()) {
            val offset = initialSnapshot.settings.targetVolume - 89.0
            initialSnapshot.files.forEachIndexed { i, row ->
                entries += RawEntry(
                    stagedPath = row.stagedPath,
                    displayPath = row.displayPath,
                    filename = row.filename,
                    directory = row.directory,
                    measuredTrackGainAt89 = row.trackGain?.let { it - offset + row.appliedDb },
                    measuredAlbumGainAt89 = row.albumGain?.let { it - offset + row.appliedDb },
                    peak = if (row.clipping) 1.05 else if (row.trackClip) 0.88 else 0.62,
                    appliedDb = row.appliedDb,
                    statusKind = row.statusKind,
                    statusLabel = row.statusLabel,
                    statusDetail = row.statusDetail,
                    bitrateKbps = row.bitrateKbps,
                    bitrateMode = row.bitrateMode,
                    storedTagFormat = row.storedTagFormat,
                    storedTags = row.storedTags,
                    meta = row.meta ?: AudioMetadata(),
                )
                if (row.selected) {
                    selectedSet += i
                    if (selectionAnchor == null) selectionAnchor = i
                }
            }
            rebuildSnapshot()
        }
    }

    override fun addStagedFiles(files: List<DocumentBridge.StagedFile>) {
        val existing = entries.map { it.stagedPath }.toHashSet()
        var added = 0
        for (f in files) {
            if (!existing.add(f.stagedPath)) continue
            val name = f.displayPath.substringAfterLast('/')
            val dir = f.displayPath.substringBeforeLast('/', missingDelimiterValue = "")
            val ext = name.substringAfterLast('.', "mp3").lowercase()
            entries += RawEntry(
                stagedPath = f.stagedPath,
                displayPath = f.displayPath,
                filename = name,
                directory = dir,
                bitrateKbps = if (ext == "m4a" || ext == "aac") 256.0 else 320.0,
                bitrateMode = if (ext == "mp3") "VBR" else "",
                meta = AudioMetadata(
                    album = dir.substringAfterLast('/').ifEmpty { "Singles" },
                    artist = "Studio Artist",
                    container = if (ext == "mp3") "MP3" else "MP4/AAC",
                    sizeBytes = 7_450_000L,
                ),
            )
            added++
        }
        if (added > 0) {
            statusMessage = "Added $added file(s)"
            rebuildSnapshot()
        }
    }

    override fun clickRow(fileIndex: Int, mode: ClickModeUi) {
        if (fileIndex !in entries.indices) return
        val order = currentDisplayOrder()
        when (mode) {
            ClickModeUi.REPLACE -> {
                selectedSet.clear()
                selectedSet.add(fileIndex)
                selectionAnchor = fileIndex
            }
            ClickModeUi.TOGGLE -> {
                if (!selectedSet.remove(fileIndex)) {
                    selectedSet.add(fileIndex)
                }
                selectionAnchor = fileIndex
            }
            ClickModeUi.RANGE -> {
                val anchor = selectionAnchor ?: fileIndex
                val aPos = order.indexOf(anchor).takeIf { it >= 0 } ?: 0
                val bPos = order.indexOf(fileIndex).takeIf { it >= 0 } ?: 0
                val range = if (aPos <= bPos) aPos..bPos else bPos..aPos
                selectedSet.clear()
                for (pos in range) selectedSet.add(order[pos])
            }
            ClickModeUi.RANGE_ADD -> {
                val anchor = selectionAnchor ?: fileIndex
                val aPos = order.indexOf(anchor).takeIf { it >= 0 } ?: 0
                val bPos = order.indexOf(fileIndex).takeIf { it >= 0 } ?: 0
                val range = if (aPos <= bPos) aPos..bPos else bPos..aPos
                for (pos in range) selectedSet.add(order[pos])
            }
        }
        rebuildSnapshot()
    }

    override fun setSelection(indices: IntArray) {
        selectedSet.clear()
        for (idx in indices) {
            if (idx in entries.indices) selectedSet.add(idx)
        }
        selectionAnchor = selectedSet.firstOrNull()
        rebuildSnapshot()
    }

    override fun toggleSort(column: SortColumnUi) {
        if (sortCol == column) {
            if (!sortDesc) {
                sortDesc = true
            } else {
                sortCol = null
                sortDesc = false
            }
        } else {
            sortCol = column
            sortDesc = false
        }
        rebuildSnapshot()
    }

    override fun runAction(action: EngineAction, param1: Int, param2: Int) {
        val targets = if (selectedSet.isEmpty()) entries.indices.toList() else selectedSet.sorted()
        when (action) {
            EngineAction.TRACK_ANALYSIS -> {
                targets.forEachIndexed { pos, idx ->
                    val cur = entries[idx]
                    val syntheticGain = -4.5 + (pos % 5) * 1.4
                    entries[idx] = cur.copy(
                        measuredTrackGainAt89 = syntheticGain,
                        appliedDb = 0.0,
                        statusKind = "analyzed",
                        statusLabel = "OK",
                        statusDetail = null,
                    )
                }
                statusMessage = "Analyzed ${targets.size} file(s)"
            }
            EngineAction.ALBUM_ANALYSIS -> {
                targets.forEachIndexed { pos, idx ->
                    val cur = entries[idx]
                    val syntheticGain = -4.2 + (pos % 4) * 1.1
                    entries[idx] = cur.copy(
                        measuredTrackGainAt89 = syntheticGain,
                        measuredAlbumGainAt89 = -3.4,
                        appliedDb = 0.0,
                        statusKind = "analyzed",
                        statusLabel = "OK",
                        statusDetail = null,
                    )
                }
                statusMessage = "Analyzed album across ${targets.size} file(s)"
            }
            EngineAction.APPLY_TRACK_GAIN -> {
                val offset = settings.targetVolume - 89.0
                var count = 0
                for (idx in targets) {
                    val cur = entries[idx]
                    val base = cur.measuredTrackGainAt89 ?: continue
                    val desiredDb = offset + base - cur.appliedDb
                    val steps = (desiredDb / 1.505149978319906).roundToInt()
                    entries[idx] = if (settings.dryRun) {
                        cur.copy(
                            statusKind = "dry_run",
                            statusLabel = "Dry run: ${"%+d".format(steps)} steps",
                        )
                    } else {
                        cur.copy(
                            appliedDb = cur.appliedDb + steps * 1.505149978319906,
                            statusKind = "done",
                            statusLabel = "Done",
                        )
                    }
                    count++
                }
                statusMessage = if (count > 0) "Applied track gain to $count file(s)" else "Run Track Analysis first"
            }
            EngineAction.APPLY_ALBUM_GAIN -> {
                val offset = settings.targetVolume - 89.0
                var count = 0
                for (idx in targets) {
                    val cur = entries[idx]
                    val base = cur.measuredAlbumGainAt89 ?: continue
                    val desiredDb = offset + base - cur.appliedDb
                    val steps = (desiredDb / 1.505149978319906).roundToInt()
                    entries[idx] = if (settings.dryRun) {
                        cur.copy(
                            statusKind = "dry_run",
                            statusLabel = "Dry run: ${"%+d".format(steps)} steps",
                        )
                    } else {
                        cur.copy(
                            appliedDb = cur.appliedDb + steps * 1.505149978319906,
                            statusKind = "done",
                            statusLabel = "Done",
                        )
                    }
                    count++
                }
                statusMessage = if (count > 0) "Applied album gain to $count file(s)" else "Run Album Analysis first"
            }
            EngineAction.APPLY_MANUAL_GAIN -> {
                val steps = param1.coerceIn(-64, 64)
                if (steps != 0) {
                    for (idx in targets) {
                        val cur = entries[idx]
                        entries[idx] = cur.copy(
                            appliedDb = cur.appliedDb + steps * 1.505149978319906,
                            statusKind = "done",
                            statusLabel = "Done",
                        )
                    }
                    statusMessage = "Applied manual gain (${"%+d".format(steps)} steps) to ${targets.size} file(s)"
                }
            }
            EngineAction.APPLY_CHANNEL_GAIN -> {
                val steps = param2.coerceIn(-64, 64)
                if (steps != 0) {
                    val chLabel = if (param1 == 1) "Right" else "Left"
                    for (idx in targets) {
                        val cur = entries[idx]
                        entries[idx] = cur.copy(
                            measuredTrackGainAt89 = null,
                            measuredAlbumGainAt89 = null,
                            appliedDb = 0.0,
                            statusKind = "done",
                            statusLabel = "Done",
                        )
                    }
                    statusMessage = "Applied $chLabel channel gain (${"%+d".format(steps)} steps)"
                }
            }
            EngineAction.UNDO -> {
                for (idx in targets) {
                    val cur = entries[idx]
                    entries[idx] = if (abs(cur.appliedDb) > 0.001) {
                        cur.copy(appliedDb = 0.0, statusKind = "done", statusLabel = "Done")
                    } else {
                        cur.copy(statusKind = "no_changes", statusLabel = "Nothing to undo")
                    }
                }
                statusMessage = "Undone ${targets.size} file(s)"
            }
            EngineAction.DELETE_TAGS -> {
                for (idx in targets) {
                    entries[idx] = entries[idx].copy(
                        storedTagFormat = null,
                        storedTags = emptyList(),
                        statusKind = "done",
                        statusLabel = "Done",
                    )
                }
                statusMessage = "Deleted stored tags from ${targets.size} file(s)"
            }
            EngineAction.FIND_MAX_AMPLITUDE -> {
                for (idx in targets) {
                    entries[idx] = entries[idx].copy(
                        measuredTrackGainAt89 = -2.1,
                        statusKind = "analyzed",
                        statusLabel = "OK",
                    )
                }
                statusMessage = "Scanned max amplitude on ${targets.size} file(s)"
            }
            EngineAction.CHECK_STORED_TAGS -> {
                for (idx in targets) {
                    val cur = entries[idx]
                    entries[idx] = cur.copy(
                        storedTagFormat = if (cur.filename.endsWith(".m4a")) "MP4" else "ID3v2+APE",
                        storedTags = cur.storedTags.ifEmpty {
                            listOf(
                                StoredTagPair("REPLAYGAIN_TRACK_GAIN", "-4.20 dB"),
                                StoredTagPair("REPLAYGAIN_TRACK_PEAK", "0.912041"),
                            )
                        },
                    )
                }
                statusMessage = "Checked stored tags on ${targets.size} file(s)"
            }
            EngineAction.CANCEL_WORK -> {
                isProcessing = false
                activeWorker = null
                progress = 0f
                statusMessage = "Cancelled"
            }
            EngineAction.REMOVE_SELECTED -> {
                val toRemove = selectedSet.sortedDescending()
                for (idx in toRemove) {
                    if (idx in entries.indices) entries.removeAt(idx)
                }
                selectedSet.clear()
                selectionAnchor = null
                statusMessage = "Removed ${toRemove.size} file(s)"
            }
            EngineAction.CLEAR_FILES -> {
                entries.clear()
                selectedSet.clear()
                selectionAnchor = null
                statusMessage = "Cleared file list"
            }
            EngineAction.SELECT_ALL -> {
                selectedSet.clear()
                selectedSet.addAll(entries.indices)
                selectionAnchor = entries.indices.firstOrNull()
            }
            EngineAction.CLEAR_SELECTION -> {
                selectedSet.clear()
                selectionAnchor = null
            }
        }
        rebuildSnapshot()
    }

    override fun revealFile(fileIndex: Int) {
        lastRevealedPath = entries.getOrNull(fileIndex)?.stagedPath
    }

    override fun updateSettings(settings: NormalizationSettings) {
        val modeChanged = this.settings.analysisMode != settings.analysisMode
        this.settings = settings
        if (modeChanged) {
            for (i in entries.indices) {
                entries[i] = entries[i].copy(
                    measuredTrackGainAt89 = null,
                    measuredAlbumGainAt89 = null,
                    appliedDb = 0.0,
                    statusKind = "pending",
                    statusLabel = "",
                )
            }
        }
        rebuildSnapshot()
    }

    override fun onLocaleChanged(localeTag: String) = Unit

    override fun setStatusMessage(message: String) {
        statusMessage = message
        rebuildSnapshot()
    }

    override fun refreshAlbumGroups() {
        rebuildSnapshot()
    }

    override fun saveState() = Unit

    override fun close() = Unit

    private fun buildFileRow(idx: Int, raw: RawEntry): FileRow {
        val mode = settings.modeEnum
        val ref = mode.referenceLevel
        val targetOffset = settings.targetVolume - 89.0
        val vol = raw.measuredTrackGainAt89?.let { ref - it + raw.appliedDb }
        val tGain = raw.measuredTrackGainAt89?.let { targetOffset + it - raw.appliedDb }
        val aVol = raw.measuredAlbumGainAt89?.let { ref - it + raw.appliedDb }
        val aGain = raw.measuredAlbumGainAt89?.let { targetOffset + it - raw.appliedDb }
        val currentPeak = raw.peak * Math.pow(10.0, raw.appliedDb / 20.0)
        val clipping = currentPeak >= 1.0
        val tClip = tGain != null && currentPeak * Math.pow(10.0, tGain / 20.0) >= 1.0
        val aClip = aGain != null && currentPeak * Math.pow(10.0, aGain / 20.0) >= 1.0
        return FileRow(
            index = idx,
            stagedPath = raw.stagedPath,
            filename = raw.filename,
            displayPath = raw.displayPath,
            directory = raw.directory,
            selected = idx in selectedSet,
            statusKind = raw.statusKind,
            statusLabel = raw.statusLabel,
            statusDetail = raw.statusDetail,
            volume = vol,
            clipping = clipping,
            trackGain = tGain,
            trackClip = tClip,
            albumVolume = aVol,
            albumGain = aGain,
            albumClip = aClip,
            albumLabel = raw.meta.album,
            bitrateKbps = raw.bitrateKbps,
            bitrateMode = raw.bitrateMode,
            storedTagFormat = raw.storedTagFormat,
            storedTrackGain = raw.storedTags.firstOrNull { it.key == "REPLAYGAIN_TRACK_GAIN" }?.value,
            storedTags = raw.storedTags,
            appliedDb = raw.appliedDb,
            analyzed = raw.measuredTrackGainAt89 != null,
            meta = raw.meta,
        )
    }

    private fun currentDisplayOrder(): List<Int> {
        val base = entries.indices.toList()
        val col = sortCol ?: return base
        val rows = base.map { buildFileRow(it, entries[it]) }
        val comparator = Comparator<FileRow> { a, b ->
            val cmp = when (col) {
                SortColumnUi.FILENAME -> a.filename.lowercase().compareTo(b.filename.lowercase())
                SortColumnUi.VOLUME -> compareNullable(a.volume, b.volume, sortDesc)
                SortColumnUi.TRACK_GAIN -> compareNullable(a.trackGain, b.trackGain, sortDesc)
                SortColumnUi.ALBUM_VOLUME -> compareNullable(a.albumVolume, b.albumVolume, sortDesc)
                SortColumnUi.ALBUM_GAIN -> compareNullable(a.albumGain, b.albumGain, sortDesc)
                SortColumnUi.BITRATE -> compareNullable(a.bitrateKbps, b.bitrateKbps, sortDesc)
                SortColumnUi.BITRATE_MODE -> a.bitrateMode.compareTo(b.bitrateMode)
                SortColumnUi.STATUS -> a.statusLabel.lowercase().compareTo(b.statusLabel.lowercase())
            }
            if (col in setOf(SortColumnUi.VOLUME, SortColumnUi.TRACK_GAIN, SortColumnUi.ALBUM_VOLUME, SortColumnUi.ALBUM_GAIN, SortColumnUi.BITRATE)) {
                cmp
            } else if (sortDesc) {
                -cmp
            } else {
                cmp
            }
        }
        return rows.sortedWith(comparator).map { it.index }
    }

    private fun compareNullable(a: Double?, b: Double?, desc: Boolean): Int = when {
        a != null && b != null -> if (desc) b.compareTo(a) else a.compareTo(b)
        a != null -> -1
        b != null -> 1
        else -> 0
    }

    private fun rebuildSnapshot() {
        val mode = settings.modeEnum
        val lufs = mode != ninja.tyna.mp3rgain.model.AnalysisModeUi.RG1
        val order = currentDisplayOrder()
        val builtRows = order.map { idx -> buildFileRow(idx, entries[idx]) }

        _state.value = EngineSnapshot(
            version = "3.17.2",
            files = builtRows,
            totalFiles = entries.size,
            selectedCount = selectedSet.size,
            isProcessing = isProcessing,
            activeWorker = activeWorker,
            progress = progress,
            statusMessage = statusMessage,
            sortColumn = sortCol?.id,
            sortDescending = sortDesc,
            volumeHeader = if (lufs) "Volume (LUFS)" else "Volume (dB)",
            albumVolumeHeader = if (lufs) "Album (LUFS)" else "Album Vol",
            unitLabel = mode.unit,
            referenceDb = mode.referenceLevel,
            settings = settings,
        )

        val grouped = when (settings.groupingEnum) {
            ninja.tyna.mp3rgain.model.AlbumGroupingUi.SINGLE -> {
                if (builtRows.isEmpty()) emptyList()
                else listOf("Single Album (All Loaded Files)" to builtRows)
            }
            ninja.tyna.mp3rgain.model.AlbumGroupingUi.TAG -> {
                builtRows.groupBy { row ->
                    val artist = row.meta?.albumArtist ?: row.meta?.artist
                    val album = row.meta?.album ?: row.directory.ifEmpty { "Unknown Album" }
                    if (!artist.isNullOrBlank()) "$artist / $album" else album
                }.toList()
            }
            ninja.tyna.mp3rgain.model.AlbumGroupingUi.FOLDER -> {
                builtRows.groupBy { it.directory.ifEmpty { "Music" } }.toList()
            }
        }

        _albumGroups.value = grouped.map { (label, tracks) ->
            AlbumGroupSummary(
                label = label,
                mergedReleases = false,
                trackCount = tracks.size,
                analyzedCount = tracks.count { it.analyzed || it.volume != null },
                clippingCount = tracks.count { it.hasAnyClippingRisk },
                albumGainDb = tracks.firstNotNullOfOrNull { it.albumGain },
                albumVolume = tracks.firstNotNullOfOrNull { it.albumVolume },
                fileIndices = tracks.map { it.index },
                sampleTracks = tracks.take(4).map { it.filename },
            )
        }
    }
}
