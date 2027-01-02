package me.rerere.rikkahub.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import me.rerere.rikkahub.data.datastore.AgentAvatarSettings
import me.rerere.rikkahub.data.datastore.PhoneUseSettings
import me.rerere.rikkahub.ui.components.cursor.CursorAcknowledgements
import me.rerere.rikkahub.ui.components.cursor.CursorLayer
import me.rerere.rikkahub.ui.theme.RikkahubTheme

/**
 * Lightweight top-of-screen pill that shows while a generation turn is active so the
 * user always knows when the agent is driving the UI. Uses TYPE_APPLICATION_OVERLAY
 * with FLAG_NOT_TOUCHABLE so it never blocks user gestures. No-ops silently if
 * SYSTEM_ALERT_WINDOW has not been granted — overlay is purely informational.
 *
 * When the phone-use cursor is enabled ([PhoneUseSettings.overlay]) the same overlay
 * window also hosts the agent's cursor: a full-screen Compose layer that draws the
 * cursor glyph, the agent badge and the caption from [AgentCursorSession]. Both windows
 * are removed together on hide.
 */
object AgentOverlay {
    private const val TAG = "AgentOverlay"

    @Volatile private var view: TextView? = null
    @Volatile private var cursorHost: CursorHost? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun show(context: Context, text: String = "The agent is working") {
        val app = context.applicationContext
        if (!canShow(app)) {
            Log.d(TAG, "show: SYSTEM_ALERT_WINDOW not granted, no-op")
            return
        }
        mainHandler.post { showInternal(app, text) }
    }

    /**
     * Show the working pill plus the phone-use cursor layer when enabled.
     * Call with the settings active for this turn.
     */
    fun show(context: Context, text: String = "The agent is working", phoneUse: PhoneUseSettings, avatar: AgentAvatarSettings) {
        val app = context.applicationContext
        if (!canShow(app)) {
            Log.d(TAG, "show: SYSTEM_ALERT_WINDOW not granted, no-op")
            return
        }
        mainHandler.post {
            showInternal(app, text)
            if (phoneUse.overlay) showCursorInternal(app, phoneUse, avatar) else hideCursorInternal(app)
        }
    }

    fun hide(context: Context) {
        val app = context.applicationContext
        mainHandler.post {
            hideInternal(app)
            hideCursorInternal(app)
        }
    }

    @SuppressLint("RtlHardcoded")
    private fun showInternal(app: Context, text: String) {
        val existing = view
        if (existing != null) {
            existing.text = text
            return
        }
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val tv = TextView(app).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            val pad = (12 * app.resources.displayMetrics.density).toInt()
            val padV = (6 * app.resources.displayMetrics.density).toInt()
            setPadding(pad, padV, pad, padV)
            background = GradientDrawable().apply {
                cornerRadius = 100f
                setColor(0xCC202020.toInt())
            }
        }
        val type = overlayType()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Far enough below the status bar / camera punch-hole that the pill never
            // overlaps the system clock or notch on edge-to-edge devices.
            y = (64 * app.resources.displayMetrics.density).toInt()
        }
        try {
            wm.addView(tv, params)
            view = tv
        } catch (t: Throwable) {
            Log.w(TAG, "addView failed", t)
        }
    }

    private fun hideInternal(app: Context) {
        val v = view ?: return
        view = null
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        try {
            wm.removeViewImmediate(v)
        } catch (t: Throwable) {
            Log.w(TAG, "removeView failed", t)
        }
    }

    @SuppressLint("RtlHardcoded")
    private fun showCursorInternal(app: Context, phoneUse: PhoneUseSettings, avatar: AgentAvatarSettings) {
        val existing = cursorHost
        if (existing != null) {
            existing.view.setContent { CursorOverlayContent(phoneUse, avatar) }
            return
        }
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val dm = app.resources.displayMetrics
        val host = CursorHost(app, phoneUse, avatar)
        val params = WindowManager.LayoutParams(
            dm.widthPixels,
            dm.heightPixels,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        try {
            wm.addView(host.view, params)
            host.resume()
            cursorHost = host
        } catch (t: Throwable) {
            Log.w(TAG, "cursor addView failed", t)
        }
    }

    private fun hideCursorInternal(app: Context) {
        val host = cursorHost ?: return
        cursorHost = null
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        try {
            wm.removeViewImmediate(host.view)
        } catch (t: Throwable) {
            Log.w(TAG, "cursor removeView failed", t)
        }
        host.destroy()
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    /**
     * Owns the lifecycle/view-model-store/saved-state of the cursor ComposeView. A
     * ComposeView attached directly to a WindowManager overlay has no hosting Activity,
     * so without an explicit owner Compose's setContent throws
     * "ViewTreeLifecycleOwner not found" on attach. Mirrors MD3-Agent's OverlayWindow.Host.
     */
    private class CursorHost(
        context: Context,
        phoneUse: PhoneUseSettings,
        avatar: AgentAvatarSettings,
    ) : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore = ViewModelStore()
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@CursorHost)
            setViewTreeViewModelStoreOwner(this@CursorHost)
            setViewTreeSavedStateRegistryOwner(this@CursorHost)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { CursorOverlayContent(phoneUse, avatar) }
        }

        init {
            savedState.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        }

        fun resume() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun destroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            viewModelStore.clear()
        }
    }
}

@Composable
private fun CursorOverlayContent(phoneUse: PhoneUseSettings, avatar: AgentAvatarSettings) {
    RikkahubTheme {
        // Plain collectAsState: this ComposeView is attached via WindowManager with no
        // ViewTreeLifecycleOwner, so collectAsStateWithLifecycle would fail at runtime.
        val cursor by AgentCursorSession.cursor.collectAsState()
        CursorLayer(
            cursor = cursor,
            settings = phoneUse,
            avatar = avatar,
            acknowledgements = CursorAcknowledgements(onArrived = {}, onPressSettled = {}),
            modifier = Modifier,
        )
    }
}
