package ninja.tyna.mp3rgain

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.DragEvent
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale

/**
 * Main desktop window Activity for MP3RGain on Googlebooks and Android desktop
 * form factors.
 *
 * Hosts the unmodified `mp3rgui` egui interface inside an OpenGL ES 3.0
 * [Mp3rguiSurfaceView], handles desktop windowing caption bar insets, Storage
 * Access Framework file/folder picking, cross-window drag-and-drop, audio
 * open/share intents, and Googlebook's Keyboard Shortcuts Helper.
 */
class MainActivity : AppCompatActivity(), Mp3rguiCallback {

    companion object {
        private const val TAG = "mp3rgui.MainActivity"
        private const val LIGHT_PANEL_COLOR = 0xFFF4F5F7.toInt()
        private const val DARK_PANEL_COLOR = 0xFF17191C.toInt()

        private val AUDIO_MIME_TYPES = arrayOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/mp4",
            "audio/x-m4a",
            "audio/m4a",
            "audio/aac",
            "audio/aac-adts",
            "audio/mp4a-latm",
            "video/mp4",
            "audio/*",
        )
    }

    private val uiHandler = Handler(Looper.getMainLooper())
    private lateinit var rootContainer: FrameLayout
    private lateinit var surfaceView: Mp3rguiSurfaceView
    private lateinit var documentBridge: DocumentBridge
    private var clipboard: ClipboardManager? = null

    @Volatile
    private var nativeHandle: Long = 0L

    private var pendingFolderRecursive: Boolean = true

    private val openFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        for (uri in uris) {
            tryTakePersistablePermission(uri, write = true)
        }
        importDocumentUris(uris, recursive = false)
    }

    private val openFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri == null) return@registerForActivityResult
        tryTakePersistablePermission(treeUri, write = true)
        val recursive = pendingFolderRecursive
        documentBridge.importTreeUriAsync(
            treeUri = treeUri,
            recursive = recursive,
            onStatus = { setNativeStatus(it) },
            onImported = { deliverStagedFiles(it) },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Respect system bars and Googlebook's desktop caption bar so the top
        // menu bar (`File | Analysis | Modify Gain | Language | Help`) is never
        // obscured by window chrome.
        WindowCompat.setDecorFitsSystemWindows(window, false)

        clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        documentBridge = DocumentBridge(applicationContext)

        val darkMode = isNightMode(resources.configuration)
        val density = resources.displayMetrics.density
        val localeTag = currentLocaleTag(resources.configuration)

        nativeHandle = NativeEngine.nativeCreate(
            callback = this,
            filesDir = filesDir.absolutePath,
            stagedRoot = documentBridge.stagedRoot.absolutePath,
            localeTag = localeTag,
            darkMode = darkMode,
            density = density,
        )

        rootContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(if (darkMode) DARK_PANEL_COLOR else LIGHT_PANEL_COLOR)
        }

        surfaceView = Mp3rguiSurfaceView(
            context = this,
            nativeHandleProvider = { nativeHandle },
            onFilesDropped = { handleDroppedEvent(it) },
        ).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        rootContainer.addView(surfaceView)
        setContentView(rootContainer)

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.captionBar() or
                    WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            windowInsets
        }
        ViewCompat.requestApplyInsets(rootContainer)
        applyCaptionBarTheme(darkMode)

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        surfaceView.onResume()
        surfaceView.requestFocus()
        surfaceView.requestRender()
    }

    override fun onPause() {
        surfaceView.cancelScheduledRepaints()
        val handle = nativeHandle
        if (handle != 0L) {
            NativeEngine.nativeSaveState(handle)
        }
        surfaceView.onPause()
        super.onPause()
    }

    override fun onStop() {
        val handle = nativeHandle
        if (handle != 0L) {
            NativeEngine.nativeSaveState(handle)
        }
        super.onStop()
    }

    override fun onDestroy() {
        surfaceView.cancelScheduledRepaints()
        val handle = nativeHandle
        nativeHandle = 0L
        surfaceView.onPause()
        if (handle != 0L) {
            NativeEngine.nativeDestroy(handle)
        }
        documentBridge.shutdown()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val darkMode = isNightMode(newConfig)
        rootContainer.setBackgroundColor(if (darkMode) DARK_PANEL_COLOR else LIGHT_PANEL_COLOR)
        applyCaptionBarTheme(darkMode)

        val handle = nativeHandle
        if (handle != 0L) {
            NativeEngine.nativeOnThemeChanged(handle, darkMode)
            NativeEngine.nativeOnLocaleChanged(handle, currentLocaleTag(newConfig))
            surfaceView.updateDensity(resources.displayMetrics.density)
            surfaceView.requestRender()
        }
    }

    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>,
        menu: Menu?,
        deviceId: Int,
    ) {
        val shortcuts = listOf(
            KeyboardShortcutInfo(
                getString(R.string.shortcut_add_files),
                KeyEvent.KEYCODE_O,
                KeyEvent.META_CTRL_ON,
            ),
            KeyboardShortcutInfo(
                getString(R.string.shortcut_select_all),
                KeyEvent.KEYCODE_A,
                KeyEvent.META_CTRL_ON,
            ),
            KeyboardShortcutInfo(
                getString(R.string.shortcut_remove_selected),
                KeyEvent.KEYCODE_FORWARD_DEL,
                0,
            ),
            KeyboardShortcutInfo(
                getString(R.string.shortcut_clear_selection),
                KeyEvent.KEYCODE_ESCAPE,
                0,
            ),
        )
        data.add(KeyboardShortcutGroup(getString(R.string.shortcuts_group_file), shortcuts))
    }

    // --- Mp3rguiCallback (invoked from Rust via JNI) ---

    override fun onRequestRepaint(delayMs: Long) {
        surfaceView.scheduleRepaint(delayMs)
    }

    override fun onSetCursorIcon(pointerIconType: Int) {
        surfaceView.updateCursorIcon(pointerIconType)
    }

    override fun onOpenUrl(url: String) {
        uiHandler.post {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to open URL: $url", e)
            }
        }
    }

    override fun onSetClipboardText(text: String) {
        uiHandler.post {
            try {
                clipboard?.setPrimaryClip(ClipData.newPlainText("mp3rgain", text))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to set clipboard text", e)
            }
        }
    }

    override fun onCloseWindow() {
        uiHandler.post { finish() }
    }

    override fun onSetImeVisible(visible: Boolean) {
        surfaceView.updateImeVisibility(visible)
    }

    override fun onPickFiles() {
        uiHandler.post {
            try {
                openFilesLauncher.launch(AUDIO_MIME_TYPES)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch file picker", e)
                setNativeStatus("Could not open file picker: ${e.message}")
            }
        }
    }

    override fun onPickFolder(recursive: Boolean) {
        uiHandler.post {
            pendingFolderRecursive = recursive
            try {
                openFolderLauncher.launch(null)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch folder picker", e)
                setNativeStatus("Could not open folder picker: ${e.message}")
            }
        }
    }

    override fun onRevealInFileManager(stagedPath: String): String? {
        return documentBridge.revealInFileManager(stagedPath)
    }

    override fun onSyncModifiedFile(stagedPath: String, preserveTimestamp: Boolean): String? {
        return documentBridge.syncBackFile(stagedPath, preserveTimestamp)
    }

    override fun onFilesRemoved(stagedPaths: Array<String>) {
        documentBridge.removeStagedFiles(stagedPaths)
    }

    // --- File ingestion (Drag & Drop, SAF, Open-with intents) ---

    private fun handleDroppedEvent(dragEvent: DragEvent) {
        val permissions = try {
            requestDragAndDropPermissions(dragEvent)
        } catch (e: Exception) {
            Log.w(TAG, "requestDragAndDropPermissions failed", e)
            null
        }
        documentBridge.retainDropPermissions(permissions)

        val clipData = dragEvent.clipData ?: return
        val uris = extractUrisFromClipData(clipData)
        if (uris.isNotEmpty()) {
            importDocumentUris(uris, recursive = true)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let { uris.add(it) }
                intent.clipData?.let { uris.addAll(extractUrisFromClipData(it)) }
            }
            Intent.ACTION_SEND -> {
                val extra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                extra?.let { uris.add(it) }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val extras = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (extras != null) uris.addAll(extras)
            }
        }
        val unique = uris.distinct()
        if (unique.isNotEmpty()) {
            importDocumentUris(unique, recursive = true)
        }
    }

    private fun extractUrisFromClipData(clipData: ClipData): List<Uri> {
        val uris = mutableListOf<Uri>()
        for (i in 0 until clipData.itemCount) {
            val item = clipData.getItemAt(i)
            val uri = item.uri
            if (uri != null) {
                uris.add(uri)
            } else {
                val text = item.text?.toString()
                if (!text.isNullOrBlank()) {
                    for (line in text.lineSequence()) {
                        val trimmed = line.trim()
                        if (trimmed.startsWith("content://") || trimmed.startsWith("file://")) {
                            uris.add(Uri.parse(trimmed))
                        }
                    }
                }
            }
        }
        return uris.distinct()
    }

    private fun importDocumentUris(uris: List<Uri>, recursive: Boolean) {
        documentBridge.importDocumentUrisAsync(
            uris = uris,
            recursive = recursive,
            onStatus = { setNativeStatus(it) },
            onImported = { deliverStagedFiles(it) },
        )
    }

    private fun deliverStagedFiles(files: List<DocumentBridge.StagedFile>) {
        val handle = nativeHandle
        if (handle == 0L || files.isEmpty()) return
        val staged = Array(files.size) { files[it].stagedPath }
        val display = Array(files.size) { files[it].displayPath }
        NativeEngine.nativeAddStagedFiles(handle, staged, display)
        surfaceView.scheduleRepaint(0)
    }

    private fun setNativeStatus(message: String) {
        val handle = nativeHandle
        if (handle == 0L) return
        NativeEngine.nativeSetStatusMessage(handle, message)
        surfaceView.scheduleRepaint(0)
    }

    private fun tryTakePersistablePermission(uri: Uri, write: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0
        try {
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Transient permissions granted by the picker still last for this Activity's lifetime.
        }
    }

    private fun applyCaptionBarTheme(darkMode: Boolean) {
        val controller = window.insetsController ?: return
        val lightBarMask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                WindowInsetsController.APPEARANCE_LIGHT_CAPTION_BARS
            } else {
                0
            }
        val appearance = if (darkMode) 0 else lightBarMask
        controller.setSystemBarsAppearance(appearance, lightBarMask)
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
    }

    private fun isNightMode(config: Configuration): Boolean {
        return (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private fun currentLocaleTag(config: Configuration): String {
        val locales = config.locales
        val primary = if (!locales.isEmpty) locales.get(0) else Locale.getDefault()
        return primary.toLanguageTag()
    }
}
