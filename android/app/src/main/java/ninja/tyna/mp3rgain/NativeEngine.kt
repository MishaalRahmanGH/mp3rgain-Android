package ninja.tyna.mp3rgain

import androidx.annotation.Keep

/**
 * Callbacks invoked from Rust (`android/rust/src/bridge.rs`) into the Android host.
 *
 * `onEngineDirty` notifies the ViewModel that background workers or metadata probes
 * updated state. `onSyncModifiedFile` runs on Rust background worker threads to
 * write modified staged files back to their original SAF `content://` documents.
 */
@Keep
interface Mp3rguiCallback {
    @Keep
    fun onEngineDirty()

    @Keep
    fun onRevealInFileManager(stagedPath: String): String?

    @Keep
    fun onSyncModifiedFile(stagedPath: String, preserveTimestamp: Boolean): String?

    @Keep
    fun onFilesRemoved(stagedPaths: Array<String>)
}

/**
 * Validated JNI bridge to `libmp3rgui_android.so` (built for arm64-v8a and x86_64
 * with 16 KB ELF page alignment).
 *
 * Raw `external` declarations are `private` so all callers go through bounds-checked
 * Kotlin wrappers.
 */
@Keep
object NativeEngine {
    private const val MAX_BATCH_SIZE = 100_000

    @Volatile
    private var loaded: Boolean = false

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        return try {
            System.loadLibrary("mp3rgui_android")
            loaded = true
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun create(
        callback: Mp3rguiCallback,
        filesDir: String,
        stagedRoot: String,
        localeTag: String,
    ): Long {
        require(filesDir.isNotBlank()) { "filesDir must not be blank" }
        require(stagedRoot.isNotBlank()) { "stagedRoot must not be blank" }
        if (!ensureLoaded()) return 0L
        return nativeCreateInternal(callback, filesDir, stagedRoot, localeTag)
    }

    fun pollStateJson(handle: Long): String? {
        if (handle == 0L || !loaded) return null
        return nativePollStateJsonInternal(handle)
    }

    fun getAlbumGroupsJson(handle: Long): String? {
        if (handle == 0L || !loaded) return null
        return nativeGetAlbumGroupsJsonInternal(handle)
    }

    fun addStagedFiles(
        handle: Long,
        stagedPaths: Array<String>,
        displayPaths: Array<String>,
    ) {
        if (handle == 0L || !loaded || stagedPaths.isEmpty()) return
        require(stagedPaths.size == displayPaths.size) {
            "stagedPaths (${stagedPaths.size}) and displayPaths (${displayPaths.size}) must match"
        }
        require(stagedPaths.size <= MAX_BATCH_SIZE) {
            "Import batch (${stagedPaths.size}) exceeds maximum ($MAX_BATCH_SIZE)"
        }
        nativeAddStagedFilesInternal(handle, stagedPaths, displayPaths)
    }

    fun clickRow(handle: Long, fileIndex: Int, clickModeCode: Int) {
        if (handle == 0L || !loaded || fileIndex < 0) return
        nativeClickRowInternal(handle, fileIndex, clickModeCode)
    }

    fun setSelection(handle: Long, indices: IntArray) {
        if (handle == 0L || !loaded) return
        require(indices.size <= MAX_BATCH_SIZE) {
            "Selection size (${indices.size}) exceeds maximum ($MAX_BATCH_SIZE)"
        }
        nativeSetSelectionInternal(handle, indices)
    }

    fun toggleSort(handle: Long, sortColumnCode: Int) {
        if (handle == 0L || !loaded) return
        nativeToggleSortInternal(handle, sortColumnCode)
    }

    fun runAction(handle: Long, actionCode: Int, param1: Int = 0, param2: Int = 0) {
        if (handle == 0L || !loaded) return
        nativeRunActionInternal(handle, actionCode, param1, param2)
    }

    fun revealFile(handle: Long, fileIndex: Int) {
        if (handle == 0L || !loaded || fileIndex < 0) return
        nativeRevealFileInternal(handle, fileIndex)
    }

    fun updateSettings(handle: Long, settingsJson: String) {
        if (handle == 0L || !loaded || settingsJson.isBlank()) return
        nativeUpdateSettingsInternal(handle, settingsJson)
    }

    fun onLocaleChanged(handle: Long, localeTag: String) {
        if (handle == 0L || !loaded) return
        nativeOnLocaleChangedInternal(handle, localeTag)
    }

    fun setStatusMessage(handle: Long, message: String) {
        if (handle == 0L || !loaded) return
        nativeSetStatusMessageInternal(handle, message)
    }

    fun saveState(handle: Long) {
        if (handle == 0L || !loaded) return
        nativeSaveStateInternal(handle)
    }

    fun destroy(handle: Long) {
        if (handle == 0L || !loaded) return
        nativeDestroyInternal(handle)
    }

    fun setFdMtime(fd: Int, epochMillis: Long): Boolean {
        if (fd < 0 || epochMillis <= 0L || !loaded) return false
        return nativeSetFdMtimeInternal(fd, epochMillis)
    }

    @Keep
    @JvmStatic
    private external fun nativeCreateInternal(
        callback: Mp3rguiCallback,
        filesDir: String,
        stagedRoot: String,
        localeTag: String,
    ): Long

    @Keep
    @JvmStatic
    private external fun nativePollStateJsonInternal(handle: Long): String?

    @Keep
    @JvmStatic
    private external fun nativeGetAlbumGroupsJsonInternal(handle: Long): String?

    @Keep
    @JvmStatic
    private external fun nativeAddStagedFilesInternal(
        handle: Long,
        stagedPaths: Array<String>,
        displayPaths: Array<String>,
    )

    @Keep
    @JvmStatic
    private external fun nativeClickRowInternal(
        handle: Long,
        fileIndex: Int,
        clickModeCode: Int,
    )

    @Keep
    @JvmStatic
    private external fun nativeSetSelectionInternal(
        handle: Long,
        indices: IntArray,
    )

    @Keep
    @JvmStatic
    private external fun nativeToggleSortInternal(
        handle: Long,
        sortColumnCode: Int,
    )

    @Keep
    @JvmStatic
    private external fun nativeRunActionInternal(
        handle: Long,
        actionCode: Int,
        param1: Int,
        param2: Int,
    )

    @Keep
    @JvmStatic
    private external fun nativeRevealFileInternal(
        handle: Long,
        fileIndex: Int,
    )

    @Keep
    @JvmStatic
    private external fun nativeUpdateSettingsInternal(
        handle: Long,
        settingsJson: String,
    )

    @Keep
    @JvmStatic
    private external fun nativeOnLocaleChangedInternal(
        handle: Long,
        localeTag: String,
    )

    @Keep
    @JvmStatic
    private external fun nativeSetStatusMessageInternal(
        handle: Long,
        message: String,
    )

    @Keep
    @JvmStatic
    private external fun nativeSaveStateInternal(handle: Long)

    @Keep
    @JvmStatic
    private external fun nativeDestroyInternal(handle: Long)

    @Keep
    @JvmStatic
    private external fun nativeSetFdMtimeInternal(
        fd: Int,
        epochMillis: Long,
    ): Boolean
}
