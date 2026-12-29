package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.home.PanelRepository

private const val PANEL_MAX_CHARS = 512 * 1024

/**
 * `generate_panel` — builds a Hark-style Panel: a small interactive HTML app shown on the
 * user's Home screen. The HTML is written to the app's private files dir and opened in a
 * sandboxed WebView (external navigation is pushed to the real browser; nothing remote loads
 * inside the app). Panels are immutable per row: to change a panel, generate a NEW one.
 */
fun generatePanelTool(repository: PanelRepository): Tool = Tool(
    name = "generate_panel",
    description = """
        Build a small interactive web app (a panel) and pin it to the user's Home screen.
        Panels are self-contained single-file HTML with inline CSS/JS (localStorage works).
        Use for trackers, dashboards, timers, converters, small visual tools the user asked
        for. Keep it compact: single file, no external network resources, no remote scripts
        (they will not load). Maximum 512KB of HTML. To update a panel, generate a new one
        and tell the user to delete the old one.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("title", buildJsonObject {
                    put("type", "string")
                    put("description", "Panel name shown on Home, <=80 chars")
                })
                put("html", buildJsonObject {
                    put("type", "string")
                    put("description", "Complete self-contained HTML document (<!DOCTYPE html> ... </html>)")
                })
            },
            required = listOf("title", "html")
        )
    },
    execute = { args ->
        val obj = args.jsonObject
        val title = (obj["title"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val html = (obj["html"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (title.isEmpty()) {
            return@Tool listOf(UIMessagePart.Text(errPanel("empty_title", "title is required")))
        }
        if (html.length > PANEL_MAX_CHARS) {
            return@Tool listOf(
                UIMessagePart.Text(errPanel("html_too_large", "html capped at 512KB (got ${html.length} chars) - trim the panel down"))
            )
        }
        if (!html.contains("</html>", ignoreCase = true)) {
            return@Tool listOf(UIMessagePart.Text(errPanel("bad_html", "html must be a complete document ending with </html>")))
        }
        val panel = repository.create(title, html)
        if (panel == null) {
            return@Tool listOf(UIMessagePart.Text(errPanel("write_failed", "could not save the panel file - try again")))
        }
        listOf(
            UIMessagePart.Text(
                buildJsonObject {
                    put("ok", true)
                    put("panel_id", panel.id)
                    put("shown_on_home", true)
                }.toString()
            )
        )
    },
)

private fun errPanel(code: String, detail: String): String = buildJsonObject {
    put("error", code)
    put("detail", detail)
}.toString()
