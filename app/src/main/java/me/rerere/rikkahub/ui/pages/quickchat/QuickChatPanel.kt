package me.rerere.rikkahub.ui.pages.quickchat

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiBrain01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.ArrowUp01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.LookTop
import me.rerere.hugeicons.stroke.Mic01
import me.rerere.hugeicons.stroke.Voice
import me.rerere.hugeicons.stroke.PlusSign
import me.rerere.hugeicons.stroke.Stop
import me.rerere.hugeicons.stroke.VolumeHigh
import me.rerere.hugeicons.stroke.Wrench01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.RouteActivity
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.datastore.getSelectedASRProvider
import me.rerere.rikkahub.service.ChatService
import me.rerere.rikkahub.ui.components.message.MessagePartBlock
import me.rerere.rikkahub.ui.components.message.ThinkingStep
import me.rerere.rikkahub.ui.components.message.groupMessageParts
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.ui.AssistantAvatar
import me.rerere.rikkahub.ui.hooks.readStringPreference
import me.rerere.rikkahub.ui.hooks.rememberCustomAsrState
import me.rerere.rikkahub.ui.hooks.rememberCustomTtsState
import org.koin.compose.koinInject

// Look & feel token accessor (same pattern as MaterialTheme.extendColors in Theme.kt).
private val uiStyle: me.rerere.rikkahub.ui.theme.UiStyle
    @androidx.compose.runtime.Composable get() = me.rerere.rikkahub.ui.theme.LocalUiStyle.current


private const val LAST_CONVERSATION_KEY = "lastConversationId"

/** Full panel height, as a fraction of the available screen height. */
private const val PANEL_HEIGHT_FRACTION = 0.72f

/**
 * The panel sits in the lower part of the screen; PANEL_HEIGHT_FRACTION of the available height,
 * never pinned above this fraction from the bottom edge.
 */
private const val PANEL_MIN_HEIGHT_FRACTION = 0.82f

/** How long the panel takes to rise from the bottom edge / fold back down. */
private const val PANEL_OPEN_MS = 260
private const val PANEL_CLOSE_MS = 200

/**
 * The panel scales up from this factor (towards 1) as it appears, with its transform origin pinned
 * to the bottom-centre, so it reads as rising from the bottom edge. Closing plays it backwards.
 */
private const val PANEL_SCALE_FROM = 0.86f

/** Corner radius of the panel itself — soft enough to read as a floating pane, not a card. */
private val CAPSULE_PANEL_SHAPE = RoundedCornerShape(22.dp)

// Panel tint/alpha per theme and the round button chrome live in QuickChatPanelStyle.kt.

/**
 * Reuse the conversation the user was last in; fall back to a fresh one on first use. The main
 * chat page writes `lastConversationId` (ChatVM) so this stays in sync with normal use.
 */
@OptIn(ExperimentalUuidApi::class)
private fun initialConversationId(context: Context): Uuid {
    val saved = context.readStringPreference(LAST_CONVERSATION_KEY)
    return saved?.let { runCatching { Uuid.parse(it) }.getOrNull() } ?: Uuid.random()
}

/**
 * The panel itself: latest messages of the active conversation, a quick-action for screen
 * automation, and a text/voice composer.
 *
 * Sending posts straight through [ChatService.sendMessage] — the same path as the in-app chat,
 * so approvals, cost guards and token accounting apply unchanged. The screen-action button sends
 * and dismisses the panel (fold-back first, then finish) so the agent can see and drive the app
 * underneath; a plain send keeps the panel open so the reply streams in view.
 *
 * The panel sits in the lower part of the screen, Gemini-style, so the app the user was in stays
 * visible above it. It rises from the bottom edge — scaling up from there — and folds back down on
 * every dismiss: tap outside, close button, back, opening the full chat, the screen-action
 * shortcut. The fold plays first; only then is [onClose] called to finish.
 */
@OptIn(ExperimentalUuidApi::class)
@Composable
fun QuickChatPanel(
    blurredBackdrop: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 0 = folded away at the bottom edge, 1 = fully risen. The panel grows out of the bottom of
    // the screen on the way in and folds back down before the activity finishes.
    val unfold = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        unfold.animateTo(1f, tween(PANEL_OPEN_MS, easing = FastOutSlowInEasing))
    }

    /** Plays the fold-back, then finishes. Every dismiss path goes through here exactly once. */
    fun requestClose(after: () -> Unit = {}) {
        if (closing) return
        closing = true
        scope.launch {
            unfold.animateTo(0f, tween(PANEL_CLOSE_MS, easing = FastOutLinearInEasing))
            // Hand over only once we have folded away, so the switch is not stealing the show.
            after()
            onClose()
        }
    }
    BackHandler { requestClose() }

    val chatService = koinInject<ChatService>()
    val settingsStore = koinInject<SettingsStore>()

    var conversationId by remember { mutableStateOf(initialConversationId(context)) }
    val conversation by chatService
        .getConversationFlow(conversationId)
        .collectAsStateWithLifecycle()
    val processingStatus by chatService
        .getProcessingStatusFlow(conversationId)
        .collectAsStateWithLifecycle()
    val isGenerating = processingStatus != null

    LaunchedEffect(conversationId) {
        chatService.initializeConversation(conversationId)
    }

    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()
    val hasAsrProvider = settings.getSelectedASRProvider() != null

    var input by remember { mutableStateOf("") }
    val asrState = rememberCustomAsrState()
    val asr by asrState.state.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            asrState.start { input = it }
        } else {
            Toast.makeText(context, R.string.quick_chat_mic_permission, Toast.LENGTH_SHORT).show()
        }
    }

    fun startVoice() {
        if (!hasAsrProvider) {
            Toast.makeText(context, R.string.quick_chat_no_asr, Toast.LENGTH_SHORT).show()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            asrState.start { input = it }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val screenPrompt = stringResource(R.string.quick_chat_look_screen_prompt)
    val fallbackTitle = stringResource(R.string.quick_chat_title)

    fun submit(text: String, closeAfterSend: Boolean) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        asrState.stop()
        chatService.sendMessage(conversationId, listOf(UIMessagePart.Text(trimmed)))
        input = ""
        if (closeAfterSend) requestClose()
    }

    // --- messages + speech ------------------------------------------------------------------
    val messages = conversation.currentMessages.filter {
        it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT
    }
    val listState = rememberLazyListState()
    LaunchedEffect(conversationId, messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }
    // A streaming reply grows in place without the message count changing, so follow it too —
    // instantly, so the view does not drift behind the text as it arrives.
    val streamTail = messages.lastOrNull()?.parts?.lastOrNull()?.hashCode() ?: 0
    LaunchedEffect(streamTail) {
        if (isGenerating && messages.isNotEmpty()) {
            runCatching { listState.scrollToItem(messages.lastIndex) }
        }
    }

    // Read the latest assistant reply aloud through the app's configured TTS provider.
    val tts = rememberCustomTtsState()
    val ttsSpeaking by tts.isSpeaking.collectAsStateWithLifecycle()
    val ttsAvailable by tts.isAvailable.collectAsStateWithLifecycle()
    val latestAssistantText = messages.lastOrNull { it.role == MessageRole.ASSISTANT }
        ?.toText()?.trim().orEmpty()
    fun toggleReadAloud() {
        // isSpeaking read straight off the StateFlow so a click always sees the live value.
        if (tts.isSpeaking.value) {
            tts.stop()
            return
        }
        if (!ttsAvailable) {
            Toast.makeText(context, R.string.quick_chat_no_tts, Toast.LENGTH_SHORT).show()
            return
        }
        if (latestAssistantText.isBlank()) {
            Toast.makeText(context, R.string.quick_chat_nothing_to_read, Toast.LENGTH_SHORT).show()
            return
        }
        tts.speak(latestAssistantText)
    }

    // --- controls ---------------------------------------------------------------------------
    // Modern capsule chrome: slimmer header, send-inside input, soft assistant bubbles.
    val controlSize = 36.dp
    val panelStyle = rememberQuickChatPanelStyle(blurredBackdrop, capsule = true)
    val panelShape = CAPSULE_PANEL_SHAPE
    val controlIcon = 18.dp
    val newButton: @Composable () -> Unit = {
        PanelRoundButton(
            style = panelStyle,
            onClick = {
                asrState.stop()
                input = ""
                conversationId = Uuid.random()
            },
            modifier = Modifier.size(controlSize),
        ) {
            Icon(
                imageVector = HugeIcons.PlusSign,
                contentDescription = stringResource(R.string.quick_chat_new),
                modifier = Modifier.size(controlIcon),
            )
        }
    }
    val openFullButton: @Composable () -> Unit = {
        PanelRoundButton(
            style = panelStyle,
            onClick = {
                val intent = Intent(context, RouteActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra("conversationId", conversationId.toString())
                }
                // Fold away first: switching to the main task would otherwise cover the panel and
                // the fold would never be seen.
                requestClose { context.startActivity(intent) }
            },
            modifier = Modifier.size(controlSize),
        ) {
            Icon(
                imageVector = HugeIcons.ArrowRight01,
                contentDescription = stringResource(R.string.quick_chat_open_full),
                modifier = Modifier.size(controlIcon),
            )
        }
    }
    val closeButton: @Composable () -> Unit = {
        PanelRoundButton(
            onClick = { requestClose() },
            style = panelStyle,
            modifier = Modifier.size(controlSize),
        ) {
            Icon(
                imageVector = HugeIcons.Cancel01,
                contentDescription = stringResource(R.string.quick_chat_close),
                modifier = Modifier.size(controlIcon),
            )
        }
    }
    // Full voice conversation (the Gemini-style mode), not dictation: closes the panel and
    // re-enters the app straight into the voice session, same hand-off the assistant uses.
    val voiceModeIntent = Intent(context, RouteActivity::class.java).apply {
        putExtra(RouteActivity.EXTRA_START_VOICE_MODE, true)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        val density = LocalDensity.current
        val panelHeight = maxHeight * PANEL_HEIGHT_FRACTION
        val panelTop = maxHeight - panelHeight

        // Reserve the status-bar height only when the panel's own top edge actually reaches up
        // under it; blindly applying the inset otherwise left a dead band across the top.
        val statusBarHeight = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
        val topInset = (statusBarHeight - panelTop).coerceAtLeast(0.dp)

        // The panel rises from the bottom edge, so it unfolds around the bottom-centre.
        val unfoldOrigin = TransformOrigin(0.5f, 1f)

        // Cap a bubble at a fraction of the panel instead of always filling 92% of it: a one-word
        // reply should read as a small pill, not a stretched block with empty space either side.
        val bubbleMaxWidth = (maxWidth - 32.dp) * 0.9f

        // Tap anywhere off the panel to dismiss it; the app behind shows through the gap.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { requestClose() }
        )

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(0, with(density) { panelTop.roundToPx() }) }
                .fillMaxWidth()
                .height(panelHeight)
                // Lift the panel off the app behind it. A soft shadow does that on its own, so the
                // surface itself can stay translucent and let the (blurred) backdrop through.
                .shadow(
                    elevation = 20.dp,
                    shape = panelShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.22f),
                    spotColor = Color.Black.copy(alpha = 0.28f),
                )
                // Rise from the bottom edge: scale up from there while fading in.
                // Closing runs the same thing backwards (unfold animates back to 0).
                .graphicsLayer {
                    val scale = PANEL_SCALE_FROM + (1f - PANEL_SCALE_FROM) * unfold.value
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = unfoldOrigin
                    alpha = unfold.value
                }
                // Swallow taps on the panel's own surface (padding, empty history) so they do
                // not fall through to the dismiss layer behind it.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = panelShape,
            // Translucent on purpose: QuickChatActivity's window requests a background blur, so
            // what shows through here is a softened copy of the app underneath — the panel reads
            // as a pane of frosted glass hovering over it instead of an opaque slab of colour.
            color = panelStyle.panel,
            border = BorderStroke(width = 1.dp, color = panelStyle.hairline),
            tonalElevation = 0.dp,
        ) {
            val assistant = settings.getAssistantById(conversation.assistantId)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 14.dp, end = 14.dp, top = topInset + 10.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // ---- Header ----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (assistant != null) {
                        AssistantAvatar(
                            assistant = assistant,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    // Single-line identity: the panel header only needs who you are talking to.
                    Text(
                        text = assistant?.name?.ifBlank { null } ?: fallbackTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    newButton()
                    openFullButton()
                    closeButton()
                }

                // ---- Messages ----
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (messages.isEmpty()) {
                        item {
                            CapsuleEmptyState(
                                onTakeover = { submit(screenPrompt, closeAfterSend = true) },
                                style = panelStyle,
                            )
                        }
                    }
                    items(messages, key = { it.id.toString() }) { message ->
                        MessageBlock(message, bubbleMaxWidth, modern = true)
                    }
                }

                if (asr.isRecording) {
                    StatusRow(text = stringResource(R.string.quick_chat_listening))
                } else if (isGenerating) {
                    StatusRow(text = processingStatus.orEmpty())
                }

                // ---- Composer ----
                // Input owns the row; the trailing slot is voice mode when the input is empty
                // (same swap as the in-app composer) and send/stop once there is text. Mic sits
                // on the leading edge for voice notes. TTS + screen takeover sit as quiet text
                // chips underneath so the thumb row is not a pile of four equal circles.
                CapsuleInputRow(
                    value = input,
                    onValueChange = { input = it },
                    onSend = { submit(input, false) },
                    onStop = { scope.launch { chatService.stopGeneration(conversationId) } },
                    onVoice = { if (asr.isRecording) asrState.stop() else startVoice() },
                    onVoiceMode = { requestClose { context.startActivity(voiceModeIntent) } },
                    isRecording = asr.isRecording,
                    isGenerating = isGenerating,
                    canSend = input.isNotBlank(),
                    hint = stringResource(R.string.quick_chat_input_hint),
                    style = panelStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
                CapsuleActionChips(
                    onReadAloud = { toggleReadAloud() },
                    onTakeover = { submit(screenPrompt, closeAfterSend = true) },
                    ttsSpeaking = ttsSpeaking,
                    readEnabled = ttsSpeaking || latestAssistantText.isNotBlank(),
                    style = panelStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StatusRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * One message, rendered the way the in-app chat renders it: the parts are split into ordered
 * blocks (see [groupMessageParts]), so each model call's text becomes its own segment instead of
 * one merged wall of text, and thinking/tool runs collapse into a single quiet chip.
 *
 * Assistant prose goes through [MarkdownBlock] at a larger size than the surrounding chrome —
 * headings, lists, code and tables survive the trip into the panel, and a long answer is legible
 * without opening the full app. User text stays a plain bubble: nobody writes Markdown to
 * themselves in a one-line pop-up.
 */
@Composable
private fun MessageBlock(message: UIMessage, bubbleMaxWidth: Dp, modern: Boolean = false) {
    val isUser = message.role == MessageRole.USER
    val foldProcessNarration = LocalSettings.current.displaySetting.foldProcessNarration
    // Key on the parts list itself: a key of `size + last-part hash` misses in-place edits to any
    // part that is not the tail (see ChatMessage), which renders a stale snapshot that only
    // catches up when the tail happens to change.
    val blocks = remember(message.parts, foldProcessNarration) {
        message.parts.groupMessageParts(foldProcessNarration = foldProcessNarration)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (modern) 8.dp else 6.dp),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        blocks.forEach { block ->
            when (block) {
                is MessagePartBlock.ThinkingBlock -> ThinkingChip(block.steps)

                is MessagePartBlock.ContentBlock -> when (val part = block.part) {
                    is UIMessagePart.Text -> {
                        val text = part.text.trim()
                        if (text.isNotEmpty()) {
                            if (isUser) {
                                UserBubble(text, bubbleMaxWidth, modern = modern)
                            } else {
                                AssistantText(text, modern = modern, maxWidth = bubbleMaxWidth)
                            }
                        }
                    }

                    else -> SegmentChip(stringResource(R.string.quick_chat_segment_attachment))
                }
            }
        }
    }
}

/**
 * Assistant prose. Classic chrome lays Markdown straight on the glass; capsule chrome wraps it in
 * a soft bubble so replies match the user side and do not dissolve into the frosted panel.
 */
@Composable
private fun AssistantText(text: String, modern: Boolean = false, maxWidth: Dp = Dp.Unspecified) {
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = if (modern) 14.5.sp else 15.sp,
        lineHeight = if (modern) 21.sp else 22.sp,
    )
    if (!modern) {
        MarkdownBlock(
            content = text,
            modifier = Modifier.fillMaxWidth(),
            style = bodyStyle,
        )
        return
    }
    Surface(
        modifier = if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier,
        shape = RoundedCornerShape(
            topStart = uiStyle.corner(6),
            topEnd = uiStyle.corner(18),
            bottomStart = uiStyle.corner(18),
            bottomEnd = uiStyle.corner(18),
        ),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
    ) {
        MarkdownBlock(
            content = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            style = bodyStyle,
        )
    }
}

@Composable
private fun UserBubble(text: String, maxWidth: Dp, modern: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        // Wrap the content rather than always filling the row: a short message stays a small pill
        // and only a genuinely long one grows to the cap.
        modifier = Modifier.widthIn(max = maxWidth),
        shape = if (modern) {
            RoundedCornerShape(
                topStart = uiStyle.corner(18),
                topEnd = uiStyle.corner(6),
                bottomStart = uiStyle.corner(18),
                bottomEnd = uiStyle.corner(18),
            )
        } else {
            RoundedCornerShape(18.dp)
        },
        color = if (modern) scheme.primary else scheme.primaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = if (modern) 14.5.sp else 15.sp,
                lineHeight = if (modern) 20.sp else 21.sp,
            ),
            color = if (modern) scheme.onPrimary else scheme.onPrimaryContainer,
            modifier = Modifier.padding(
                horizontal = if (modern) 12.dp else 14.dp,
                vertical = if (modern) 8.dp else 9.dp,
            ),
        )
    }
}

/**
 * A quiet, non-bubble line standing in for a thinking/tool run — tap to look inside. The old chip
 * was a dead end: it said "Tools (3)" and there was no way to see which three, or what the model
 * was thinking, without leaving for the full chat page.
 */
@Composable
private fun ThinkingChip(steps: List<ThinkingStep>) {
    var expanded by remember { mutableStateOf(false) }
    val tools = steps.mapNotNull {
        when (it) {
            is ThinkingStep.ToolStep -> it.tool.toolName
            is ThinkingStep.ServerToolStep -> it.tool.toolName
            is ThinkingStep.ReasoningStep -> null
            is ThinkingStep.NarrationStep -> null
        }
    }
    val reasonings = steps.filterIsInstance<ThinkingStep.ReasoningStep>()
        .map { it.reasoning.reasoning.trim() }
        .filter { it.isNotEmpty() }
    val narrations = steps.filterIsInstance<ThinkingStep.NarrationStep>()
        .map { it.text.text.trim() }
        .filter { it.isNotEmpty() }
    val hasTools = tools.isNotEmpty()
    val label = when {
        hasTools -> stringResource(R.string.quick_chat_segment_tools, tools.size)
        reasonings.isNotEmpty() -> stringResource(R.string.quick_chat_segment_thinking)
        narrations.isNotEmpty() -> stringResource(R.string.quick_chat_segment_thinking)
        else -> return
    }
    val detail = buildString {
        reasonings.forEach { append(it).append("\n\n") }
        narrations.forEach { append(it).append("\n\n") }
        tools.forEach { append("\u2022 ").append(it).append('\n') }
    }.trim()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (hasTools) HugeIcons.Wrench01 else HugeIcons.AiBrain01,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp),
                )
                Icon(
                    imageVector = if (expanded) HugeIcons.ArrowUp01 else HugeIcons.ArrowDown01,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(13.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded && detail.isNotEmpty()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 14,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** A quiet, non-bubble line standing in for a non-text attachment. */
@Composable
private fun SegmentChip(label: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

// ---- Capsule chrome --------------------------------------------------------------------------

/** Empty history for the capsule panel: short copy + one takeover chip as the obvious first action. */
@Composable
private fun CapsuleEmptyState(
    onTakeover: () -> Unit,
    style: QuickChatPanelStyle,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.quick_chat_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = style.button,
            border = BorderStroke(1.dp, style.hairline),
            modifier = Modifier.clickable(onClick = onTakeover),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = HugeIcons.LookTop,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.quick_chat_look_screen),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * Capsule composer: one raised field with mic on the leading edge and the trailing slot swapping
 * like the in-app composer — voice mode while the input is empty, send/stop once there is text.
 *
 * `[mic][ input ][voice-mode | send/stop]`
 */
@Composable
private fun CapsuleInputRow(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onVoice: () -> Unit,
    onVoiceMode: () -> Unit,
    isRecording: Boolean,
    isGenerating: Boolean,
    canSend: Boolean,
    hint: String,
    style: QuickChatPanelStyle,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        color = style.input,
        border = BorderStroke(1.dp, style.hairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            val mic: @Composable () -> Unit = {
                PanelRoundButton(
                    onClick = onVoice,
                    style = style,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (isRecording) HugeIcons.Stop else HugeIcons.Mic01,
                        contentDescription = stringResource(R.string.quick_chat_voice),
                        modifier = Modifier.size(18.dp),
                        tint = if (isRecording) scheme.error else LocalContentColor.current,
                    )
                }
            }
            val action: @Composable () -> Unit = {
                when {
                    isGenerating -> PanelRoundButton(
                        onClick = onStop,
                        style = style,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Stop,
                            contentDescription = stringResource(R.string.quick_chat_stop),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    // Empty input: the grayed-out send button is dead weight, so this slot shows
                    // the full voice-conversation button instead — exactly what the in-app
                    // composer does. Typing swaps it for the send arrow.
                    value.isEmpty() -> PanelRoundButton(
                        onClick = onVoiceMode,
                        style = style,
                        accent = true,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Voice,
                            contentDescription = stringResource(R.string.quick_chat_voice_mode),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    else -> PanelRoundButton(
                        onClick = onSend,
                        style = style,
                        enabled = canSend,
                        accent = true,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.ArrowUp01,
                            contentDescription = stringResource(R.string.quick_chat_send),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            mic()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                )
            }
            action()
        }
    }
}

/** Quiet text chips under the capsule input: read-aloud and agent takeover. */
@Composable
private fun CapsuleActionChips(
    onReadAloud: () -> Unit,
    onTakeover: () -> Unit,
    ttsSpeaking: Boolean,
    readEnabled: Boolean,
    style: QuickChatPanelStyle,
    modifier: Modifier = Modifier,
) {
    val readLabel = stringResource(
        if (ttsSpeaking) R.string.quick_chat_tts_stop else R.string.quick_chat_tts_read,
    )
    val takeoverLabel = stringResource(R.string.quick_chat_look_screen)
    val readIcon = if (ttsSpeaking) HugeIcons.Stop else HugeIcons.VolumeHigh
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapsuleTextChip(
            label = takeoverLabel,
            icon = HugeIcons.LookTop,
            enabled = true,
            onClick = onTakeover,
            style = style,
            accent = true,
        )
        Spacer(Modifier.width(8.dp))
        CapsuleTextChip(
            label = readLabel,
            icon = readIcon,
            enabled = readEnabled,
            onClick = onReadAloud,
            style = style,
        )
    }
}

@Composable
private fun CapsuleTextChip(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    style: QuickChatPanelStyle,
    accent: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val content = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        accent -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = style.button,
        border = BorderStroke(1.dp, style.hairline),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = content,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = content,
                maxLines = 1,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}
