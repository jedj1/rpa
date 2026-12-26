package me.rerere.rikkahub.service

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.Conversation
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import kotlin.uuid.Uuid

/**
 * Compact floating chat window (TYPE_APPLICATION_OVERLAY) so the user can watch and steer an
 * agent generation while another app is in the foreground. Toggled from the generation
 * notification's "Chat window" action; never auto-shown. Content is compact by design: the
 * last message's text plus a live status line; replies steer the running turn via
 * [ChatService.interjectMessage] (fallback: sendMessage when idle).
 */
object AgentChatOverlayController : KoinComponent {
    private const val TAG = "AgentChatOverlay"

    private var scope: CoroutineScope? = null
    private var windowManager: WindowManager? = null
    private var root: LinearLayout? = null
    private var statusText: TextView? = null
    private var bodyText: TextView? = null
    private var input: EditText? = null

    @Volatile private var conversationId: Uuid? = null
    @Volatile private var lastShownId: Uuid? = null
    @Volatile private var generating = false

    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragOriginX = 0
    private var dragOriginY = 0
    private var resizeStartX = 0f
    private var resizeStartY = 0f
    private var resizeOriginW = 0
    private var resizeOriginH = 0

    fun toggle(context: Context) {
        val app = context.applicationContext
        if (root != null) {
            hide()
            return
        }
        if (!Settings.canDrawOverlays(app)) {
            Toast.makeText(app, app.getString(R.string.overlay_permission_needed), Toast.LENGTH_LONG).show()
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val convId = get<ChatService>().anyGeneratingSession()?.id ?: lastShownId ?: run {
            Toast.makeText(app, app.getString(R.string.overlay_no_active_chat), Toast.LENGTH_SHORT).show()
            return
        }
        show(app, convId)
    }

    private fun show(context: Context, convId: Uuid) {
        lastShownId = convId
        conversationId = convId
        generating = false
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val view = buildView(context)
        val dm = context.resources.displayMetrics
        val params = WindowManager.LayoutParams(
            (dm.widthPixels * 0.78f).toInt().coerceAtLeast(dp(context, 240)),
            dp(context, 230),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(context, 12)
            y = dp(context, 90)
        }
        runCatching { wm.addView(view, params) }
            .onFailure {
                Log.w(TAG, "overlay addView failed", it)
                conversationId = null
                return
            }
        windowManager = wm
        root = view
        observe(convId)
    }

    fun hide() {
        scope?.cancel()
        scope = null
        runCatching { windowManager?.removeView(root) }
        windowManager = null
        root = null
        statusText = null
        bodyText = null
        input = null
        conversationId = null
    }

    private fun observe(convId: Uuid) {
        val session = get<ChatService>().peekSession(convId) ?: return
        val obs = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = obs
        obs.launch {
            session.generationJob.collect { job ->
                generating = job?.isActive == true
                renderStatus(session)
            }
        }
        obs.launch {
            session.state.collect { conv -> render(conv, session) }
        }
    }

    private fun renderStatus(session: ConversationSession) {
        val pendingTool = session.state.value.currentMessages.asReversed().asSequence()
            .flatMap { it.parts.asReversed().asSequence() }
            .filterIsInstance<UIMessagePart.Tool>()
            .firstOrNull { it.isPending }
        statusText?.text = when {
            generating && pendingTool != null -> "▶ ${pendingTool.toolName}"
            generating -> "● generating"
            else -> "idle"
        }
    }

    private fun render(conv: Conversation, session: ConversationSession) {
        val status = statusText ?: return
        val body = bodyText ?: return
        renderStatus(session)
        body.text = conv.currentMessages.lastOrNull()?.parts
            ?.filterIsInstance<UIMessagePart.Text>()
            ?.joinToString("\n") { it.text }
            ?.take(800)
            ?.ifEmpty { null }
            ?: "(no text yet)"
    }

    private fun buildView(context: Context): LinearLayout {
        fun panelBg(alpha: Int, r: Int, g: Int, b: Int): GradientDrawable = GradientDrawable().apply {
            setColor(Color.argb(alpha, r, g, b))
            cornerRadius = dp(context, 10).toFloat()
        }
        val rootLl = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg(242, 16, 16, 20)
            elevation = dp(context, 6).toFloat()
            setPadding(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6))
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "Agent"
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
        })
        val status = TextView(context).apply {
            setTextColor(Color.parseColor("#8AB4F8"))
            textSize = 11f
            setPadding(dp(context, 8), 0, 0, 0)
        }
        statusText = status
        header.addView(status, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(context).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(context, 10), dp(context, 2), dp(context, 2), dp(context, 2))
            setOnClickListener { hide() }
        })
        header.setOnTouchListener { _, event ->
            val params = root?.layoutParams as? WindowManager.LayoutParams ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartX = event.rawX; dragStartY = event.rawY
                    dragOriginX = params.x; dragOriginY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = dragOriginX + (event.rawX - dragStartX).toInt()
                    params.y = dragOriginY + (event.rawY - dragStartY).toInt()
                    windowManager?.updateViewLayout(root, params)
                    true
                }
                else -> false
            }
        }
        val scroll = ScrollView(context).apply {
            addView(TextView(context).apply {
                setTextColor(Color.parseColor("#DDDDDD"))
                textSize = 11f
                setPadding(0, dp(context, 6), 0, dp(context, 6))
                bodyText = this
            })
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val edit = EditText(context).apply {
            hint = "Reply…"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            textSize = 12f
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            background = panelBg(70, 255, 255, 255)
            setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4))
        }
        input = edit
        edit.setOnEditorActionListener { _, _, _ -> sendReply(); true }
        row.addView(edit, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(context).apply {
            text = "Send"
            setTextColor(Color.parseColor("#8AB4F8"))
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(context, 10), 0, 0, 0)
            setOnClickListener { sendReply() }
        })
        rootLl.addView(header)
        rootLl.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        rootLl.addView(row)
        rootLl.addView(TextView(context).apply {
            text = "◢"
            setTextColor(Color.parseColor("#66FFFFFF"))
            textSize = 12f
            gravity = Gravity.END
            setOnTouchListener { _, event ->
                val params = root?.layoutParams as? WindowManager.LayoutParams
                    ?: return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        resizeStartX = event.rawX; resizeStartY = event.rawY
                        resizeOriginW = params.width; resizeOriginH = params.height
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dm = root!!.context.resources.displayMetrics
                        params.width = (resizeOriginW + (event.rawX - resizeStartX).toInt())
                            .coerceIn(dp(root!!.context, 220), (dm.widthPixels * 0.95f).toInt())
                        params.height = (resizeOriginH + (event.rawY - resizeStartY).toInt())
                            .coerceIn(dp(root!!.context, 120), (dm.heightPixels * 0.8f).toInt())
                        windowManager?.updateViewLayout(root, params)
                        true
                    }
                    else -> false
                }
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = Gravity.END }))
        return rootLl
    }

    private fun sendReply() {
        val edit = input ?: return
        val id = conversationId ?: return
        val text = edit.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        val parts = listOf<UIMessagePart>(UIMessagePart.Text(text))
        val chatService = get<ChatService>()
        val ok = runCatching {
            val session = chatService.peekSession(id)
            if (session?.isGenerating == true) chatService.interjectMessage(id, parts)
            else {
                chatService.sendMessage(id, parts)
                true
            }
        }.getOrDefault(false)
        if (ok) {
            edit.setText("")
        } else {
            Toast.makeText(edit.context, edit.context.getString(R.string.overlay_send_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()
}
