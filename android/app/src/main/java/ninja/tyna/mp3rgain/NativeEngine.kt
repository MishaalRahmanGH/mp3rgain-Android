package ninja.tyna.mp3rgain

/**
 * Callbacks invoked from Rust (`android/rust/src/bridge.rs`) into the Android host.
 *
 * Methods called from the GL thread MUST NOT block waiting on the Android UI thread;
 * UI-bound work is dispatched via `Handler.post`. `onSyncModifiedFile` runs on Rust
 * background worker threads and performs blocking `ContentResolver` write-back.
 */
interface Mp3rguiCallback {
    fun onRequestRepaint(delayMs: Long)
    fun onSetCursorIcon(pointerIconType: Int)
    fun onOpenUrl(url: String)
    fun onSetClipboardText(text: String)
    fun onCloseWindow()
    fun onSetImeVisible(visible: Boolean)
    fun onPickFiles()
    fun onPickFolder(recursive: Boolean)
    fun onRevealInFileManager(stagedPath: String): String?
    fun onSyncModifiedFile(stagedPath: String, preserveTimestamp: Boolean): String?
    fun onFilesRemoved(stagedPaths: Array<String>)
}

/**
 * JNI bridge to `libmp3rgui_android.so` (built for arm64-v8a and x86_64).
 */
object NativeEngine {
    init {
        System.loadLibrary("mp3rgui_android")
    }

    @JvmStatic
    external fun nativeCreate(
        callback: Mp3rguiCallback,
        filesDir: String,
        stagedRoot: String,
        localeTag: String,
        darkMode: Boolean,
        density: Float,
    ): Long

    @JvmStatic
    external fun nativeOnSurfaceCreated(handle: Long)

    @JvmStatic
    external fun nativeOnSurfaceChanged(handle: Long, width: Int, height: Int, density: Float)

    @JvmStatic
    external fun nativeOnDrawFrame(handle: Long)

    @JvmStatic
    external fun nativeOnPointerMove(handle: Long, xPx: Float, yPx: Float, metaState: Int)

    @JvmStatic
    external fun nativeOnPointerLeave(handle: Long)

    @JvmStatic
    external fun nativeOnPointerButton(
        handle: Long,
        xPx: Float,
        yPx: Float,
        buttonCode: Int,
        pressed: Boolean,
        metaState: Int,
    )

    @JvmStatic
    external fun nativeOnScroll(
        handle: Long,
        xPx: Float,
        yPx: Float,
        deltaXPx: Float,
        deltaYPx: Float,
        metaState: Int,
    )

    @JvmStatic
    external fun nativeOnTouch(
        handle: Long,
        pointerId: Int,
        phaseCode: Int,
        xPx: Float,
        yPx: Float,
        pressure: Float,
        metaState: Int,
    )

    @JvmStatic
    external fun nativeOnKey(
        handle: Long,
        keycode: Int,
        unicodeChar: Int,
        pressed: Boolean,
        repeat: Boolean,
        metaState: Int,
    )

    @JvmStatic
    external fun nativeOnPaste(handle: Long, text: String)

    @JvmStatic
    external fun nativeOnCommitText(handle: Long, text: String)

    @JvmStatic
    external fun nativeOnFocusChanged(handle: Long, focused: Boolean)

    @JvmStatic
    external fun nativeOnDragHover(handle: Long, hovering: Boolean)

    @JvmStatic
    external fun nativeOnThemeChanged(handle: Long, darkMode: Boolean)

    @JvmStatic
    external fun nativeOnLocaleChanged(handle: Long, localeTag: String)

    @JvmStatic
    external fun nativeSetStatusMessage(handle: Long, message: String)

    @JvmStatic
    external fun nativeAddStagedFiles(
        handle: Long,
        stagedPaths: Array<String>,
        displayPaths: Array<String>,
    )

    @JvmStatic
    external fun nativeSaveState(handle: Long)

    @JvmStatic
    external fun nativeDestroyGl(handle: Long)

    @JvmStatic
    external fun nativeDestroy(handle: Long)

    @JvmStatic
    external fun nativeSetFdMtime(fd: Int, epochMillis: Long): Boolean
}
