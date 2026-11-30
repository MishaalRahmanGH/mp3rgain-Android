package ninja.tyna.mp3rgain.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

/**
 * Top-level navigation destinations displayed in `NavigationSuiteScaffold`
 * (NavigationRail on Googlebooks/tablets/foldables, NavigationBar on phones).
 */
@Serializable
enum class TopLevelDestination {
    WORKSPACE,
    ALBUMS,
    SETTINGS,
}

/**
 * Type-safe Navigation 3 keys for the Workspace multi-pane `ListDetailSceneStrategy`.
 */
@Serializable
sealed interface WorkspaceNavKey : NavKey

@Serializable
data object FileListPaneKey : WorkspaceNavKey

@Serializable
data class TrackInspectorPaneKey(val stagedPath: String) : WorkspaceNavKey

@Composable
fun rememberWorkspaceBackStack(
    vararg initialKeys: WorkspaceNavKey = arrayOf(FileListPaneKey),
): NavBackStack<WorkspaceNavKey> {
    return rememberSerializable(serializer = serializer()) {
        NavBackStack(*initialKeys)
    }
}
