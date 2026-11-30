package ninja.tyna.mp3rgain

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import ninja.tyna.mp3rgain.ui.Mp3rgainAppRoot

/**
 * Adaptive Material 3 Expressive host Activity for MP3RGain on Googlebooks,
 * tablets, foldables, and phones.
 *
 * Note per `navigation-event` & `adaptive` skills:
 * - Extends [ComponentActivity] directly without overriding `navigationEventDispatcher`
 *   (avoiding shadow-recursion crashes).
 * - Never suppresses configuration changes in `AndroidManifest.xml`; SAF state and
 *   active Rust multi-core workers survive Activity recreation inside [Mp3rgainViewModel].
 */
class MainActivity : ComponentActivity() {

    companion object {
        private const val TAG = "MP3RGain.MainActivity"
        private const val KEY_PENDING_FOLDER_RECURSIVE = "pending_folder_recursive"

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

    private val viewModel: Mp3rgainViewModel by viewModels()
    private var pendingFolderRecursive: Boolean = true

    private val openFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        for (uri in uris) {
            tryTakePersistablePermission(uri)
        }
        viewModel.importDocumentUris(uris, recursive = false)
    }

    private val openFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri == null) return@registerForActivityResult
        tryTakePersistablePermission(treeUri)
        viewModel.importTreeUri(treeUri, recursive = pendingFolderRecursive)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Allow full edge-to-edge rendering into cutout & navigation bar regions
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        window.isNavigationBarContrastEnforced = false

        pendingFolderRecursive =
            savedInstanceState?.getBoolean(KEY_PENDING_FOLDER_RECURSIVE, true) ?: true

        val locale = resources.configuration.locales.let {
            if (!it.isEmpty) it.get(0) else java.util.Locale.getDefault()
        }
        viewModel.onLocaleChanged(locale.toLanguageTag())

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            Mp3rgainAppRoot(
                viewModel = viewModel,
                onAddFiles = {
                    runCatching { openFilesLauncher.launch(AUDIO_MIME_TYPES) }
                        .onFailure { e -> Log.e(TAG, "Failed to launch file picker", e) }
                },
                onAddFolder = { recursive ->
                    pendingFolderRecursive = recursive
                    runCatching { openFolderLauncher.launch(null) }
                        .onFailure { e -> Log.e(TAG, "Failed to launch folder picker", e) }
                },
                onRequestDropPermissions = { dragEvent ->
                    runCatching { requestDragAndDropPermissions(dragEvent) }.getOrNull()
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_PENDING_FOLDER_RECURSIVE, pendingFolderRecursive)
    }

    override fun onStop() {
        viewModel.saveState()
        super.onStop()
    }

    /**
     * Exposes all keyboard shortcuts to the system Keyboard Shortcut Helper (`Search + /`
     * on Googlebooks, `Meta + /` on Android Desktop) with strict 1:1 parity against
     * `Mp3rgainAdaptiveShell`'s `onPreviewKeyEvent` / `onKeyEvent` handlers.
     */
    override fun onProvideKeyboardShortcuts(
        data: MutableList<KeyboardShortcutGroup>,
        menu: Menu?,
        deviceId: Int,
    ) {
        val fileGroup = KeyboardShortcutGroup(
            getString(R.string.shortcuts_group_file),
            listOf(
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_add_files),
                    KeyEvent.KEYCODE_O,
                    KeyEvent.META_CTRL_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_add_folder),
                    KeyEvent.KEYCODE_O,
                    KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_search),
                    KeyEvent.KEYCODE_F,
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
            ),
        )

        val gainGroup = KeyboardShortcutGroup(
            getString(R.string.shortcuts_group_gain),
            listOf(
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_track_analysis),
                    KeyEvent.KEYCODE_R,
                    KeyEvent.META_CTRL_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_album_analysis),
                    KeyEvent.KEYCODE_R,
                    KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_apply_track),
                    KeyEvent.KEYCODE_G,
                    KeyEvent.META_CTRL_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_apply_album),
                    KeyEvent.KEYCODE_G,
                    KeyEvent.META_CTRL_ON or KeyEvent.META_SHIFT_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_undo_gain),
                    KeyEvent.KEYCODE_Z,
                    KeyEvent.META_CTRL_ON,
                ),
            ),
        )

        val navGroup = KeyboardShortcutGroup(
            getString(R.string.shortcuts_group_navigation),
            listOf(
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_nav_workspace),
                    KeyEvent.KEYCODE_1,
                    KeyEvent.META_CTRL_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_nav_albums),
                    KeyEvent.KEYCODE_2,
                    KeyEvent.META_CTRL_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.shortcut_nav_settings),
                    KeyEvent.KEYCODE_3,
                    KeyEvent.META_CTRL_ON,
                ),
                KeyboardShortcutInfo(
                    getString(R.string.cd_keyboard_shortcuts),
                    KeyEvent.KEYCODE_SLASH,
                    KeyEvent.META_CTRL_ON,
                ),
            ),
        )

        data.add(fileGroup)
        data.add(gainGroup)
        data.add(navGroup)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uris = mutableListOf<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data?.let(uris::add)
                intent.clipData?.let { uris.addAll(extractUrisFromClipData(it)) }
            }
            Intent.ACTION_SEND -> {
                val extra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                extra?.let(uris::add)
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
            viewModel.importDocumentUris(unique, recursive = true)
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

    private fun tryTakePersistablePermission(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: SecurityException) {
            // Transient picker URI permission still applies for the session.
        }
    }
}
