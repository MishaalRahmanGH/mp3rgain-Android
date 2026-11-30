package ninja.tyna.mp3rgain

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.net.Uri
import android.view.DragAndDropPermissions
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ninja.tyna.mp3rgain.engine.InMemoryMp3rgainEngine
import ninja.tyna.mp3rgain.engine.Mp3rgainEngine
import ninja.tyna.mp3rgain.engine.NativeMp3rgainEngine
import ninja.tyna.mp3rgain.model.AlbumGroupSummary
import ninja.tyna.mp3rgain.model.ClickModeUi
import ninja.tyna.mp3rgain.model.EngineAction
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.NormalizationSettings
import ninja.tyna.mp3rgain.model.SortColumnUi
import ninja.tyna.mp3rgain.model.ThemePreference
import java.util.Locale

/**
 * Activity-scoped ViewModel retaining the [DocumentBridge] SAF session and
 * [Mp3rgainEngine] worker state across configuration changes (orientation,
 * foldable posture transitions, light/dark switches, and freeform Googlebook
 * window resizing).
 */
class Mp3rgainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val PREFS_NAME = "mp3rgain_ui_prefs"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"

        /** Optional factory override for Robolectric JVM UI tests. */
        var engineFactoryOverride: ((Application, DocumentBridge) -> Mp3rgainEngine)? = null
    }

    val documentBridge: DocumentBridge = DocumentBridge(application.applicationContext)

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themePreference = MutableStateFlow(
        runCatching {
            ThemePreference.valueOf(prefs.getString(KEY_THEME, ThemePreference.SYSTEM.name)!!)
        }.getOrDefault(ThemePreference.SYSTEM)
    )
    val themePreference: StateFlow<ThemePreference> = _themePreference.asStateFlow()

    private val _useDynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC_COLOR, true))
    val useDynamicColor: StateFlow<Boolean> = _useDynamicColor.asStateFlow()

    val engine: Mp3rgainEngine = engineFactoryOverride?.invoke(application, documentBridge)
        ?: NativeMp3rgainEngine.tryCreate(
            context = application.applicationContext,
            documentBridge = documentBridge,
            localeTag = currentLocaleTag(application),
        )
        ?: InMemoryMp3rgainEngine()

    val state: StateFlow<EngineSnapshot> = engine.state
    val albumGroups: StateFlow<List<AlbumGroupSummary>> = engine.albumGroups

    fun setThemePreference(pref: ThemePreference) {
        _themePreference.value = pref
        prefs.edit().putString(KEY_THEME, pref.name).apply()
    }

    fun setUseDynamicColor(enabled: Boolean) {
        _useDynamicColor.value = enabled
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun importDocumentUris(uris: List<Uri>, recursive: Boolean) {
        documentBridge.importDocumentUrisAsync(
            uris = uris,
            recursive = recursive,
            onStatus = { engine.setStatusMessage(it) },
            onImported = { engine.addStagedFiles(it) },
        )
    }

    fun importTreeUri(treeUri: Uri, recursive: Boolean) {
        documentBridge.importTreeUriAsync(
            treeUri = treeUri,
            recursive = recursive,
            onStatus = { engine.setStatusMessage(it) },
            onImported = { engine.addStagedFiles(it) },
        )
    }

    fun retainDropPermissions(permissions: DragAndDropPermissions?) {
        documentBridge.retainDropPermissions(permissions)
    }

    fun buildDragClipData(paths: List<String>): ClipData? {
        return documentBridge.buildShareableClipData(paths)
    }

    fun clickRow(fileIndex: Int, mode: ClickModeUi) = engine.clickRow(fileIndex, mode)
    fun setSelection(indices: IntArray) = engine.setSelection(indices)
    fun toggleSort(column: SortColumnUi) = engine.toggleSort(column)
    fun runAction(action: EngineAction, param1: Int = 0, param2: Int = 0) =
        engine.runAction(action, param1, param2)
    fun revealFile(fileIndex: Int) = engine.revealFile(fileIndex)
    fun updateSettings(settings: NormalizationSettings) = engine.updateSettings(settings)
    fun refreshAlbumGroups() = engine.refreshAlbumGroups()
    fun saveState() = engine.saveState()

    fun onLocaleChanged(localeTag: String) {
        engine.onLocaleChanged(localeTag)
    }

    override fun onCleared() {
        engine.close()
        documentBridge.shutdown()
        super.onCleared()
    }

    private fun currentLocaleTag(app: Application): String {
        val locales = app.resources.configuration.locales
        val primary = if (!locales.isEmpty) locales.get(0) else Locale.getDefault()
        return primary.toLanguageTag()
    }
}
