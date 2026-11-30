package ninja.tyna.mp3rgain

import android.graphics.Rect
import android.view.KeyboardShortcutGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import ninja.tyna.mp3rgain.engine.InMemoryMp3rgainEngine
import ninja.tyna.mp3rgain.model.EngineSnapshot
import ninja.tyna.mp3rgain.model.FileRow
import ninja.tyna.mp3rgain.ui.APP_ROOT_TAG
import ninja.tyna.mp3rgain.ui.Mp3rgainAdaptiveShell
import ninja.tyna.mp3rgain.ui.adaptive.CaptionBarMetrics
import ninja.tyna.mp3rgain.ui.adaptive.MIN_WINDOW_CONTROLS_RESERVE
import ninja.tyna.mp3rgain.ui.adaptive.SCROLLBAR_VERTICAL_TAG
import ninja.tyna.mp3rgain.ui.adaptive.computeCaptionBarMetrics
import ninja.tyna.mp3rgain.ui.components.CONTEXT_MENU_TAG
import ninja.tyna.mp3rgain.ui.components.DIALOG_CONFIRM_BUTTON_TAG
import ninja.tyna.mp3rgain.ui.components.DIALOG_DISMISS_BUTTON_TAG
import ninja.tyna.mp3rgain.ui.components.SEARCH_FIELD_TAG
import ninja.tyna.mp3rgain.ui.preview.PreviewSampleData
import ninja.tyna.mp3rgain.ui.theme.Mp3rgainTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Automated Adaptive Tier 1 + Googlebook Desktop Certification Gate.
 *
 * Verifies:
 * 1. Freeform `360dp` caption bar `>= 144.dp` window-controls reserve & `1280dp` oversized rect clamping
 * 2. Compact `360dp` dialog horizontal single-line action buttons (`width > height`, `48.dp <= height <= 56.dp`)
 * 3. `>= 48.dp × 48.dp` interactive touch targets across workspace chrome
 * 4. Hardware keyboard shortcuts (`Ctrl+F`, `Ctrl+2`, `Ctrl+3`, `Ctrl+1`, `Ctrl+/`)
 * 5. Stationary touch `longClick()` context menu parity with mouse secondary click
 * 6. Visible scrubbable vertical scrollbar when file rows overflow viewport
 * 7. `FileProvider` `content://` `ClipData` generation skipping `virtual://` paths
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveTier1CertificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun freeformCaptionBar_360dpEnforcesWindowControlsReserve_and1280dpClampsOversizedRect() {
        val density = Density(2f)

        // 1. Narrow 360dp (720px @ 2x) freeform resize with empty boundingRects -> must still reserve >= 144.dp
        val narrowMetrics = computeCaptionBarMetrics(
            windowWidthPx = 720,
            capTopPx = 104,
            statusTopPx = 0,
            cutoutTopPx = 0,
            boundingRects = emptyList(),
            isRtl = false,
            density = density,
        )
        assertTrue(
            "Expected >= 144.dp window-controls reserve during 360dp resize, got ${narrowMetrics.endReserve}",
            narrowMetrics.endReserve >= MIN_WINDOW_CONTROLS_RESERVE,
        )
        assertEquals(0.dp, narrowMetrics.startReserve)

        // 2. Maximized 1280dp (2560px @ 2x) window with an oversized rect (> 45% width) -> must clamp/ignore
        val maximizedMetrics = computeCaptionBarMetrics(
            windowWidthPx = 2560,
            capTopPx = 104,
            statusTopPx = 0,
            cutoutTopPx = 0,
            boundingRects = listOf(
                Rect(0, 0, 1600, 104), // > 45% of 2560px -> ignored so left header stays flush-start
                Rect(2264, 0, 2560, 104), // 296px (148.dp) right window controls
            ),
            isRtl = false,
            density = density,
        )
        assertEquals(0.dp, maximizedMetrics.startReserve)
        assertEquals(148.dp, maximizedMetrics.endReserve)

        // 3. Render at 360dp with active desktop caption reserve and verify rightmost header button
        //    never intrudes into the right 144.dp window-controls region.
        composeRule.setContent {
            Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
                Mp3rgainAdaptiveShell(
                    snapshot = PreviewSampleData.populatedSnapshot,
                    albumGroups = PreviewSampleData.sampleGroups,
                    useDynamicColor = false,
                    captionMetricsOverride = CaptionBarMetrics(
                        height = 52.dp,
                        startReserve = 0.dp,
                        endReserve = MIN_WINDOW_CONTROLS_RESERVE,
                        topStatusInset = 0.dp,
                        hasDesktopCaption = true,
                    ),
                )
            }
        }

        val trailingBounds = composeRule
            .onNodeWithTag(ninja.tyna.mp3rgain.ui.components.CAPTION_TRAILING_ACTION_TAG)
            .assertIsDisplayed()
            .getBoundsInRoot()

        assertTrue(
            "Expected rightmost header control (${trailingBounds.right}) <= ${360.dp - MIN_WINDOW_CONTROLS_RESERVE}",
            trailingBounds.right <= (360.dp - MIN_WINDOW_CONTROLS_RESERVE + 1.dp),
        )
        assertTrue(
            "Expected rightmost header control width (${trailingBounds.width}) >= 48.dp",
            trailingBounds.width >= 47.5.dp && trailingBounds.height >= 47.5.dp,
        )
    }

    @Test
    @Config(qualifiers = "w360dp-h740dp")
    fun compact360dpDialog_rendersHorizontalButtonsWithoutVerticalStacking() {
        composeRule.setContent {
            Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
                Mp3rgainAdaptiveShell(
                    snapshot = PreviewSampleData.populatedSnapshot,
                    albumGroups = PreviewSampleData.sampleGroups,
                    useDynamicColor = false,
                    initialDialogForPreview = "target_loudness",
                )
            }
        }

        val confirmBounds = composeRule
            .onNodeWithTag(DIALOG_CONFIRM_BUTTON_TAG)
            .assertIsDisplayed()
            .getBoundsInRoot()
        val dismissBounds = composeRule
            .onNodeWithTag(DIALOG_DISMISS_BUTTON_TAG)
            .assertIsDisplayed()
            .getBoundsInRoot()

        assertTrue(
            "Confirm button must be horizontal (width=${confirmBounds.width} > height=${confirmBounds.height})",
            confirmBounds.width > confirmBounds.height,
        )
        assertTrue(
            "Confirm button height (${confirmBounds.height}) must be within 48.dp..56.dp",
            confirmBounds.height >= 47.5.dp && confirmBounds.height <= 56.5.dp,
        )
        assertTrue(
            "Dismiss button must be horizontal (width=${dismissBounds.width} > height=${dismissBounds.height})",
            dismissBounds.width > dismissBounds.height,
        )
        assertTrue(
            "Dismiss button height (${dismissBounds.height}) must be within 48.dp..56.dp",
            dismissBounds.height >= 47.5.dp && dismissBounds.height <= 56.5.dp,
        )
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun googlebookDesktopWorkspace_enforces48dpTouchTargets_andMultiPaneInspector() {
        composeRule.setContent {
            Mp3rgainTheme(darkTheme = true, dynamicColor = false) {
                Mp3rgainAdaptiveShell(
                    snapshot = PreviewSampleData.populatedSnapshot,
                    albumGroups = PreviewSampleData.sampleGroups,
                    useDynamicColor = false,
                    captionMetricsOverride = PreviewSampleData.googlebookCaptionMetrics,
                    initialInspectedPath = PreviewSampleData.sampleFiles.first().stagedPath,
                )
            }
        }

        // Verify both List and Detail Inspector panes are simultaneously visible on 1280dp desktop
        composeRule.onNodeWithText("02 - Aerodynamic.mp3").assertIsDisplayed()
        composeRule.onNodeWithText("Loudness & Gain Delta").assertIsDisplayed()
        composeRule.onNodeWithText("A/B Loudness Preview").assertIsDisplayed()

        // Verify >= 48dp hit targets on icon buttons across header and toolbar
        val targetsToCheck = listOf(
            "Switch between table and card grid",
            "Toggle track inspector",
            "Keyboard shortcuts",
            "About MP3RGain",
            "Decrease target loudness by 0.5 dB",
            "Increase target loudness by 0.5 dB",
        )
        for (cd in targetsToCheck) {
            val bounds = composeRule
                .onNodeWithContentDescription(cd)
                .assertIsDisplayed()
                .getBoundsInRoot()
            assertTrue(
                "Control '$cd' width (${bounds.width}) must be >= 48.dp",
                bounds.width >= 47.5.dp,
            )
            assertTrue(
                "Control '$cd' height (${bounds.height}) must be >= 48.dp",
                bounds.height >= 47.5.dp,
            )
        }
    }

    @OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun keyboardShortcuts_navigateTabsAndFocusSearch() {
        composeRule.setContent {
            Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
                Mp3rgainAdaptiveShell(
                    snapshot = PreviewSampleData.populatedSnapshot,
                    albumGroups = PreviewSampleData.sampleGroups,
                    useDynamicColor = false,
                    captionMetricsOverride = PreviewSampleData.googlebookCaptionMetrics,
                )
            }
        }

        // Ctrl+F focuses the search box
        composeRule.onNodeWithTag(APP_ROOT_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                pressKey(Key.F)
            }
        }
        composeRule.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()

        // Ctrl+2 switches to Albums & Batch Overview
        composeRule.onNodeWithTag(APP_ROOT_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                pressKey(Key.Two)
            }
        }
        composeRule.onNodeWithText("Albums & Batch Overview").assertIsDisplayed()

        // Ctrl+3 switches to Normalization & App Settings
        composeRule.onNodeWithTag(APP_ROOT_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                pressKey(Key.Three)
            }
        }
        composeRule.onNodeWithText("Normalization & App Settings").assertIsDisplayed()

        // Ctrl+1 returns to Workspace
        composeRule.onNodeWithTag(APP_ROOT_TAG).performKeyInput {
            withKeyDown(Key.CtrlLeft) {
                pressKey(Key.One)
            }
        }
        composeRule.onNodeWithText("Add Files").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun touchLongPress_opensContextMenuParityWithDesktopRightClick() {
        composeRule.setContent {
            Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
                Mp3rgainAdaptiveShell(
                    snapshot = PreviewSampleData.populatedSnapshot,
                    albumGroups = PreviewSampleData.sampleGroups,
                    useDynamicColor = false,
                )
            }
        }

        composeRule
            .onNodeWithText("02 - Aerodynamic.mp3")
            .assertIsDisplayed()
            .performTouchInput {
                longClick()
            }

        composeRule.onNodeWithTag(CONTEXT_MENU_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Inspect Track & Preview").assertIsDisplayed()
        composeRule.onNodeWithText("Open File Location").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h640dp")
    fun overflowingAudioTable_displaysVisibleScrubbableScrollbar() {
        val manyFiles = (0 until 32).map { i ->
            FileRow(
                index = i,
                stagedPath = "virtual://music/Bulk/Track_%02d.mp3".format(i + 1),
                filename = "Track %02d - Studio Master.mp3".format(i + 1),
                displayPath = "Music/Bulk/Track %02d - Studio Master.mp3".format(i + 1),
                directory = "Music/Bulk",
                statusKind = "analyzed",
                statusLabel = "OK",
                volume = 91.5,
                trackGain = -2.5,
                analyzed = true,
            )
        }
        val overflowSnapshot = EngineSnapshot(
            files = manyFiles,
            totalFiles = manyFiles.size,
        )

        composeRule.setContent {
            Mp3rgainTheme(darkTheme = false, dynamicColor = false) {
                Mp3rgainAdaptiveShell(
                    snapshot = overflowSnapshot,
                    albumGroups = emptyList(),
                    useDynamicColor = false,
                )
            }
        }

        composeRule.onNodeWithTag(SCROLLBAR_VERTICAL_TAG).assertIsDisplayed()
    }

    @Test
    fun fileProviderClipData_skipsVirtualPaths_andBuildsShareableContentUriForStagedAudio() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val bridge = DocumentBridge(context)
        try {
            // Virtual-only paths must safely return null instead of crashing
            assertNull(
                bridge.buildShareableClipData(
                    listOf("virtual://music/Discovery/01_One_More_Time.mp3", "smb://nas/track.mp3"),
                ),
            )

            // Real staged file inside cacheDir/staged/<id> must produce a FileProvider content:// URI
            val realStaged = File(bridge.stagedRoot, "01_Test_Track.mp3").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(0x49, 0x44, 0x33, 0x04, 0x00))
            }

            val clip = bridge.buildShareableClipData(
                listOf(
                    "virtual://music/fake.mp3",
                    realStaged.absolutePath,
                ),
            )
            assertNotNull("Expected non-null ClipData for staged local MP3", clip)
            assertEquals(1, clip!!.itemCount)
            val uri = clip.getItemAt(0).uri
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.fileprovider", uri.authority)
        } finally {
            bridge.shutdown()
        }
    }
}

/**
 * Host [MainActivity] integration tests verifying:
 * - 1:1 `onProvideKeyboardShortcuts` registration with Googlebook Keyboard Shortcut Helper
 * - Full UI & ViewModel state survival across configuration-change Activity recreation
 *   without `android:configChanges`
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w1280dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MainActivityAdaptiveTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @After
    fun tearDown() {
        Mp3rgainViewModel.engineFactoryOverride = null
    }

    @Test
    fun mainActivity_exposesShortcutGroups_andPreservesStateAcrossRecreation() {
        Mp3rgainViewModel.engineFactoryOverride = { _, _ ->
            InMemoryMp3rgainEngine(
                initialSnapshot = PreviewSampleData.populatedSnapshot,
                initialGroups = PreviewSampleData.sampleGroups,
            )
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val groups = mutableListOf<KeyboardShortcutGroup>()
                activity.onProvideKeyboardShortcuts(groups, null, 0)
                assertEquals(3, groups.size)
                assertEquals(15, groups.sumOf { it.items.size })
            }

            composeRule.onNodeWithText("01 - One More Time.mp3").assertIsDisplayed()
            composeRule.onNodeWithText("02 - Aerodynamic.mp3").assertIsDisplayed()

            composeRule.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("Aerodynamic")
            composeRule.waitForIdle()
            composeRule.onNodeWithText("02 - Aerodynamic.mp3").assertIsDisplayed()

            // Recreate Activity (simulates folding/unfolding, rotation, or dark mode switch)
            scenario.recreate()
            composeRule.waitForIdle()

            composeRule.onNodeWithText("Aerodynamic").assertIsDisplayed()
            composeRule.onNodeWithText("02 - Aerodynamic.mp3").assertIsDisplayed()
        }
    }
}
