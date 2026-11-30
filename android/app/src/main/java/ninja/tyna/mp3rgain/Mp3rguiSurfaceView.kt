package ninja.tyna.mp3rgain

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.view.DragEvent
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * OpenGL ES 3.0 `GLSurfaceView` tailored for Android desktop form factors
 * (Googlebooks): full mouse hover, left/right/middle click with Ctrl/Shift/Alt
 * modifiers, mouse wheel and trackpad scrolling, contextual system cursors,
 * physical keyboard shortcuts and dead keys, touchscreen support, and
 * cross-window file drag-and-drop.
 */
@SuppressLint("ViewConstructor")
class Mp3rguiSurfaceView(
    context: Context,
    private val nativeHandleProvider: () -> Long,
    private val onFilesDropped: (DragEvent) -> Unit,
) : GLSurfaceView(context) {

    private val uiHandler = Handler(Looper.getMainLooper())
    private val clipboard: ClipboardManager? =
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    private val imm: InputMethodManager? =
        context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    private var pressedMouseButtons: Int = 0
    private var syntheticPrimaryDown: Boolean = false
    private var combiningAccent: Int = 0
    private var currentDensity: Float = resources.displayMetrics.density
    private val repaintLock = Any()
    private var nextScheduledRepaintAtMs: Long = Long.MAX_VALUE

    private val delayedRepaintRunnable = Runnable {
        synchronized(repaintLock) {
            nextScheduledRepaintAtMs = Long.MAX_VALUE
        }
        requestRender()
    }

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 0, 0)
        preserveEGLContextOnPause = true

        setRenderer(object : Renderer {
            override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
                val handle = nativeHandleProvider()
                if (handle != 0L) {
                    NativeEngine.nativeOnSurfaceCreated(handle)
                }
            }

            override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
                val handle = nativeHandleProvider()
                if (handle != 0L) {
                    NativeEngine.nativeOnSurfaceChanged(handle, width, height, currentDensity)
                }
            }

            override fun onDrawFrame(gl: GL10?) {
                val handle = nativeHandleProvider()
                if (handle != 0L) {
                    NativeEngine.nativeOnDrawFrame(handle)
                }
            }
        })

        renderMode = RENDERMODE_WHEN_DIRTY

        isFocusable = true
        isFocusableInTouchMode = true
        defaultFocusHighlightEnabled = false

        setOnContextClickListener { true }
        setOnDragListener { _, event -> handleDragEvent(event) }
    }

    fun updateDensity(density: Float) {
        currentDensity = density
        val handle = nativeHandleProvider()
        if (handle != 0L && width > 0 && height > 0) {
            NativeEngine.nativeOnSurfaceChanged(handle, width, height, density)
            requestRender()
        }
    }

    fun scheduleRepaint(delayMs: Long) {
        if (delayMs <= 0L) {
            synchronized(repaintLock) {
                nextScheduledRepaintAtMs = Long.MAX_VALUE
            }
            uiHandler.removeCallbacks(delayedRepaintRunnable)
            requestRender()
        } else {
            val targetAt = android.os.SystemClock.uptimeMillis() + delayMs
            synchronized(repaintLock) {
                if (targetAt < nextScheduledRepaintAtMs) {
                    nextScheduledRepaintAtMs = targetAt
                    uiHandler.removeCallbacks(delayedRepaintRunnable)
                    uiHandler.postDelayed(delayedRepaintRunnable, delayMs)
                }
            }
        }
    }

    fun cancelScheduledRepaints() {
        synchronized(repaintLock) {
            nextScheduledRepaintAtMs = Long.MAX_VALUE
        }
        uiHandler.removeCallbacks(delayedRepaintRunnable)
    }

    fun updateCursorIcon(pointerIconType: Int) {
        uiHandler.post {
            pointerIcon = PointerIcon.getSystemIcon(context, pointerIconType)
        }
    }

    fun updateImeVisibility(visible: Boolean) {
        uiHandler.post {
            val manager = imm ?: return@post
            if (!visible) {
                manager.hideSoftInputFromWindow(windowToken, 0)
                return@post
            }
            // On Googlebooks with an active hardware keyboard, avoid popping up
            // an unwanted virtual keyboard when clicking numeric inputs.
            val hasHardKeyboard =
                resources.configuration.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO
            if (!hasHardKeyboard) {
                requestFocus()
                manager.showSoftInput(this, 0)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        val handle = nativeHandleProvider()
        if (handle != 0L) {
            NativeEngine.nativeOnFocusChanged(handle, gainFocus)
            requestRender()
        }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        val handle = nativeHandleProvider()
        if (handle != 0L) {
            if (!hasWindowFocus && pressedMouseButtons != 0) {
                releaseAllMouseButtons(handle, 0f, 0f, 0)
            }
            NativeEngine.nativeOnFocusChanged(handle, hasWindowFocus)
            requestRender()
        }
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val handle = nativeHandleProvider()
        if (handle == 0L) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE -> {
                NativeEngine.nativeOnPointerMove(handle, event.x, event.y, event.metaState)
                requestRender()
                return true
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                if (pressedMouseButtons == 0) {
                    NativeEngine.nativeOnPointerLeave(handle)
                    requestRender()
                }
                return true
            }
        }
        return super.onHoverEvent(event)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val handle = nativeHandleProvider()
        if (handle == 0L) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_SCROLL -> {
                val config = ViewConfiguration.get(context)
                val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                val hScroll = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
                val deltaY = vScroll * config.scaledVerticalScrollFactor
                // Android AXIS_HSCROLL > 0 scrolls viewport right; egui expects
                // negative delta.x to shift content left (scrolling right).
                val deltaX = -hScroll * config.scaledHorizontalScrollFactor
                if (deltaX != 0f || deltaY != 0f) {
                    NativeEngine.nativeOnScroll(
                        handle,
                        event.x,
                        event.y,
                        deltaX,
                        deltaY,
                        event.metaState,
                    )
                    requestRender()
                }
                return true
            }
            MotionEvent.ACTION_BUTTON_PRESS,
            MotionEvent.ACTION_BUTTON_RELEASE -> {
                if (!hasFocus()) requestFocus()
                syncMouseButtons(handle, event)
                requestRender()
                return true
            }
            MotionEvent.ACTION_HOVER_ENTER,
            MotionEvent.ACTION_HOVER_MOVE,
            MotionEvent.ACTION_HOVER_EXIT -> {
                return onHoverEvent(event)
            }
        }
        return super.onGenericMotionEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handle = nativeHandleProvider()
        if (handle == 0L) return false
        if (!hasFocus()) requestFocus()

        if (isMouseEvent(event)) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN,
                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL,
                MotionEvent.ACTION_BUTTON_PRESS,
                MotionEvent.ACTION_BUTTON_RELEASE -> {
                    syncMouseButtons(handle, event)
                    requestRender()
                    return true
                }
            }
            return true
        }

        // Touchscreen / stylus touch input
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN,
            MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = event.actionIndex
                NativeEngine.nativeOnTouch(
                    handle,
                    event.getPointerId(idx),
                    0,
                    event.getX(idx),
                    event.getY(idx),
                    event.getPressure(idx),
                    event.metaState,
                )
                requestRender()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    NativeEngine.nativeOnTouch(
                        handle,
                        event.getPointerId(i),
                        1,
                        event.getX(i),
                        event.getY(i),
                        event.getPressure(i),
                        event.metaState,
                    )
                }
                requestRender()
                return true
            }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_POINTER_UP -> {
                val idx = event.actionIndex
                NativeEngine.nativeOnTouch(
                    handle,
                    event.getPointerId(idx),
                    2,
                    event.getX(idx),
                    event.getY(idx),
                    event.getPressure(idx),
                    event.metaState,
                )
                requestRender()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                for (i in 0 until event.pointerCount) {
                    NativeEngine.nativeOnTouch(
                        handle,
                        event.getPointerId(i),
                        3,
                        event.getX(i),
                        event.getY(i),
                        event.getPressure(i),
                        event.metaState,
                    )
                }
                requestRender()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun isMouseEvent(event: MotionEvent): Boolean {
        if (pressedMouseButtons != 0) {
            return true
        }
        if (event.pointerCount > 0 && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) {
            return true
        }
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) ||
            event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        ) {
            return true
        }
        return event.buttonState != 0
    }

    private fun syncMouseButtons(handle: Long, event: MotionEvent) {
        val x = event.x
        val y = event.y
        val meta = event.metaState

        var newButtons = when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                syntheticPrimaryDown = false
                0
            }
            else -> event.buttonState
        }

        // Some trackpads deliver tap-to-click / tap-and-drag as ACTION_DOWN +
        // ACTION_MOVE with buttonState == 0 until ACTION_UP.
        if (event.actionMasked == MotionEvent.ACTION_DOWN && newButtons == 0) {
            syntheticPrimaryDown = true
            newButtons = MotionEvent.BUTTON_PRIMARY
        } else if (syntheticPrimaryDown && event.actionMasked == MotionEvent.ACTION_MOVE && newButtons == 0) {
            newButtons = MotionEvent.BUTTON_PRIMARY
        } else if (newButtons != 0) {
            syntheticPrimaryDown = false
        }

        val normalizedNew = normalizeButtonMask(newButtons)
        val changed = pressedMouseButtons xor normalizedNew
        if (changed == 0) {
            NativeEngine.nativeOnPointerMove(handle, x, y, meta)
            return
        }

        for (code in 0..4) {
            val bit = 1 shl code
            if ((changed and bit) != 0) {
                val pressed = (normalizedNew and bit) != 0
                NativeEngine.nativeOnPointerButton(handle, x, y, code, pressed, meta)
            }
        }
        pressedMouseButtons = normalizedNew
    }

    private fun releaseAllMouseButtons(handle: Long, x: Float, y: Float, meta: Int) {
        syntheticPrimaryDown = false
        for (code in 0..4) {
            val bit = 1 shl code
            if ((pressedMouseButtons and bit) != 0) {
                NativeEngine.nativeOnPointerButton(handle, x, y, code, false, meta)
            }
        }
        pressedMouseButtons = 0
    }

    private fun normalizeButtonMask(androidButtons: Int): Int {
        var mask = 0
        if ((androidButtons and MotionEvent.BUTTON_PRIMARY) != 0) mask = mask or (1 shl 0)
        if ((androidButtons and (MotionEvent.BUTTON_SECONDARY or MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
            mask = mask or (1 shl 1)
        }
        if ((androidButtons and MotionEvent.BUTTON_TERTIARY) != 0) mask = mask or (1 shl 2)
        if ((androidButtons and MotionEvent.BUTTON_BACK) != 0) mask = mask or (1 shl 3)
        if ((androidButtons and MotionEvent.BUTTON_FORWARD) != 0) mask = mask or (1 shl 4)
        return mask
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isSystemPassThroughKey(keyCode)) {
            return super.onKeyDown(keyCode, event)
        }
        val handle = nativeHandleProvider()
        if (handle == 0L) return false

        // Handle Ctrl+V / Paste directly on UI thread so ClipboardManager access is safe.
        if ((event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_V) ||
            keyCode == KeyEvent.KEYCODE_PASTE
        ) {
            readClipboardText()?.let { text ->
                NativeEngine.nativeOnPaste(handle, text)
                requestRender()
            }
            return true
        }

        val resolvedChar = resolveUnicodeChar(event)
        NativeEngine.nativeOnKey(
            handle,
            keyCode,
            resolvedChar,
            true,
            event.repeatCount > 0,
            event.metaState,
        )
        requestRender()
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isSystemPassThroughKey(keyCode)) {
            return super.onKeyUp(keyCode, event)
        }
        val handle = nativeHandleProvider()
        if (handle == 0L) return false

        NativeEngine.nativeOnKey(
            handle,
            keyCode,
            0,
            false,
            false,
            event.metaState,
        )
        requestRender()
        return true
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_DONE
        outAttrs.inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val handle = nativeHandleProvider()
                val str = text?.toString()
                if (handle != 0L && !str.isNullOrEmpty()) {
                    NativeEngine.nativeOnCommitText(handle, str)
                    requestRender()
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                val handle = nativeHandleProvider()
                if (handle != 0L && beforeLength > 0) {
                    repeat(beforeLength) {
                        NativeEngine.nativeOnKey(handle, KeyEvent.KEYCODE_DEL, 0, true, false, 0)
                        NativeEngine.nativeOnKey(handle, KeyEvent.KEYCODE_DEL, 0, false, false, 0)
                    }
                    requestRender()
                }
                return true
            }
        }
    }

    private fun resolveUnicodeChar(event: KeyEvent): Int {
        val raw = event.getUnicodeChar(event.metaState)
        if ((raw and KeyCharacterMap.COMBINING_ACCENT) != 0) {
            combiningAccent = raw and KeyCharacterMap.COMBINING_ACCENT_MASK
            return 0
        }
        val accent = combiningAccent
        combiningAccent = 0
        return if (accent != 0 && raw != 0) {
            KeyCharacterMap.getDeadChar(accent, raw)
        } else {
            raw
        }
    }

    private fun isSystemPassThroughKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP,
        KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE,
        KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_HOME,
        KeyEvent.KEYCODE_APP_SWITCH,
        KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_BRIGHTNESS_DOWN,
        KeyEvent.KEYCODE_BRIGHTNESS_UP,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> true
        else -> false
    }

    private fun readClipboardText(): String? {
        val clip = clipboard?.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0)?.coerceToText(context)?.toString()
    }

    private fun handleDragEvent(event: DragEvent): Boolean {
        val handle = nativeHandleProvider()
        if (handle == 0L) return false
        return when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> true
            DragEvent.ACTION_DRAG_ENTERED,
            DragEvent.ACTION_DRAG_LOCATION -> {
                NativeEngine.nativeOnDragHover(handle, true)
                requestRender()
                true
            }
            DragEvent.ACTION_DRAG_EXITED,
            DragEvent.ACTION_DRAG_ENDED -> {
                NativeEngine.nativeOnDragHover(handle, false)
                requestRender()
                true
            }
            DragEvent.ACTION_DROP -> {
                NativeEngine.nativeOnDragHover(handle, false)
                requestRender()
                onFilesDropped(event)
                true
            }
            else -> false
        }
    }
}
