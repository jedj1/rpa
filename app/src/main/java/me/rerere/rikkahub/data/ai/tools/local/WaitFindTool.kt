package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.ai.tools.ToolInvocationContext

private const val POLL_MS = 250L
private const val WAIT_DEFAULT_MS = 5_000L
private const val WAIT_MAX_MS = 15_000L
private const val SCROLL_DEFAULT_MAX = 10
private const val SCROLL_CAP = 20

/**
 * One search over the active window through the same traversal find_node/read_window_tree use,
 * so returned node_ids are valid for click_node. Returns an "error" envelope when the a11y
 * service is not live, {found:false, reason:"no_active_window"|"wrong_foreground_app"} while
 * the target is still launching, or {found:true, matches:[...]} on a hit.
 */
private suspend fun probeForMatches(by: String, value: String, pkg: String?, scrolls: Int = 0): JsonObject =
    AccessibilityServiceHandle.withService { svc ->
        val root = svc.rootInActiveWindow
        when {
            root == null -> buildJsonObject { put("found", false); put("reason", "no_active_window") }
            pkg != null && root.packageName?.toString() != pkg -> buildJsonObject {
                put("found", false)
                put("reason", "wrong_foreground_app")
                put("current", root.packageName?.toString().orEmpty())
            }
            else -> {
                val (matches, _) = findMatchesUnified(svc, root, by, value)
                buildJsonObject {
                    put("found", matches.isNotEmpty())
                    put("scrolls", scrolls)
                    if (matches.isNotEmpty()) {
                        put("matches", buildJsonArray {
                            matches.take(10).forEach { m ->
                                add(buildJsonObject {
                                    put("node_id", "${root.windowId}:${m.traversalIndex}")
                                    put("by", by)
                                    put("value", value)
                                })
                            }
                        })
                    }
                }
            }
        }
    }

fun waitForNodeTool(
    invocationContext: ToolInvocationContext = ToolInvocationContext.EMPTY,
    streamer: InteractiveToolStreamer = InteractiveToolStreamer.NoOp,
): Tool = Tool(
    name = "wait_for_node",
    description = """
        Poll the active window every 250ms until a node matching the selector exists, or
        timeout_ms (default 5000, max 15000) elapses. Same by/value selector as find_node.
        Returns {found:true, matches:[...], elapsed_ms} on success — matches carry usable
        node_ids for click_node — or {found:false, timeout:true} on expiry. Far cheaper than
        repeated find_node round trips after taps; also survives app-launch transitions.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("by", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray {
                        add("text"); add("content_description"); add("view_id_resource_name")
                    })
                    put("description", "Selector axis")
                })
                put("value", buildJsonObject {
                    put("type", "string")
                    put("description", "Exact value to match")
                })
                put("timeout_ms", buildJsonObject {
                    put("type", "integer")
                    put("description", "Give up after this long (default 5000, max 15000)")
                })
            },
            required = listOf("by", "value"),
        )
    },
    execute = { input ->
        val (by, value, pkg) = parseSelector(input)
        if (by == null || by !in ALLOWED_BY || value == null) {
            return@Tool listOf(
                UIMessagePart.Text(
                    buildJsonObject {
                        put("error", "by must be one of [text, content_description, view_id_resource_name] and value is required")
                    }.toString()
                )
            )
        }
        val timeoutMs = (input.jsonObject["timeout_ms"]?.jsonPrimitive?.longOrNull ?: WAIT_DEFAULT_MS)
            .coerceIn(500L, WAIT_MAX_MS)
        val start = System.currentTimeMillis()
        while (true) {
            val payload = probeForMatches(by, value, pkg)
            when {
                // Hard failure (a11y service not active): no point waiting.
                payload["error"] != null -> return@Tool listOf(UIMessagePart.Text(payload.toString()))
                payload["found"] == JsonPrimitive(true) -> return@Tool listOf(
                    UIMessagePart.Text(
                        buildJsonObject {
                            payload.forEach { (k, v) -> put(k, v) }
                            put("elapsed_ms", System.currentTimeMillis() - start)
                        }.toString()
                    )
                )
                // Transient states (app still launching, wrong foreground) keep polling.
                System.currentTimeMillis() - start >= timeoutMs -> return@Tool listOf(
                    UIMessagePart.Text(
                        buildJsonObject {
                            put("found", false)
                            put("timeout", true)
                            put("elapsed_ms", System.currentTimeMillis() - start)
                        }.toString()
                    )
                )
            }
            delay(POLL_MS)
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable: loop always returns")
    },
)

fun scrollUntilFoundTool(
    invocationContext: ToolInvocationContext = ToolInvocationContext.EMPTY,
    streamer: InteractiveToolStreamer = InteractiveToolStreamer.NoOp,
): Tool = Tool(
    name = "scroll_until_found",
    description = """
        Scroll the active window and search for a node matching the selector after each scroll,
        up to max_scrolls (default 10, cap 20). direction: up | down (default down). Returns
        {found:true, scrolls, matches:[...]} with node_ids usable by click_node, or
        {found:false, scrolls, exhausted:true} when the list ran out. Replaces manual
        scroll + find_node round trips when hunting through a list.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("by", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray { add("text"); add("content_description"); add("view_id_resource_name") })
                    put("description", "Selector axis")
                })
                put("value", buildJsonObject {
                    put("type", "string")
                    put("description", "Exact value to match")
                })
                put("direction", buildJsonObject {
                    put("type", "string")
                    put("enum", buildJsonArray { add("up"); add("down") })
                    put("description", "Scroll direction (default down)")
                })
                put("max_scrolls", buildJsonObject {
                    put("type", "integer")
                    put("description", "Give up after this many scrolls (default 10, max 20)")
                })
            },
            required = listOf("by", "value"),
        )
    },
    execute = { input ->
        val (by, value, pkg) = parseSelector(input)
        if (by == null || by !in ALLOWED_BY || value == null) {
            return@Tool listOf(
                UIMessagePart.Text(
                    buildJsonObject {
                        put("error", "by must be one of [text, content_description, view_id_resource_name] and value is required")
                    }.toString()
                )
            )
        }
        val dir = input.jsonObject["direction"]?.jsonPrimitive?.contentOrNull ?: "down"
        if (dir !in listOf("up", "down")) {
            return@Tool listOf(
                UIMessagePart.Text(
                    buildJsonObject { put("error", "direction must be up or down") }.toString()
                )
            )
        }
        val maxScrolls = (input.jsonObject["max_scrolls"]?.jsonPrimitive?.longOrNull?.toInt() ?: SCROLL_DEFAULT_MAX)
            .coerceIn(1, SCROLL_CAP)
        val scroll = scrollTool(invocationContext, streamer)
        var scrolls = 0
        while (true) {
            val payload = probeForMatches(by, value, pkg, scrolls)
            when {
                payload["error"] != null -> return@Tool listOf(UIMessagePart.Text(payload.toString()))
                payload["found"] == JsonPrimitive(true) -> return@Tool listOf(UIMessagePart.Text(payload.toString()))
                scrolls >= maxScrolls -> return@Tool listOf(
                    UIMessagePart.Text(
                        buildJsonObject {
                            put("found", false)
                            put("scrolls", scrolls)
                            put("exhausted", true)
                        }.toString()
                    )
                )
            }
            scroll.execute(buildJsonObject { put("direction", dir) })
            scrolls++
            delay(150L)
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable: loop always returns")
    },
)
