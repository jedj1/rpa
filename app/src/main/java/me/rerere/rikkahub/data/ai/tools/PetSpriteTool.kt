package me.rerere.rikkahub.data.ai.tools

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart

private val HEX_COLOR_RE = Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

/**
 * Pixel desktop pet customization tool — port of Heracles' `create_pet_sprite`
 * (backend/lib/src/agent/tools/pet_tools.dart, GPL-3.0). The tool only validates and
 * returns a structured JSON result; the chat UI listens for `pet_sprite_created` /
 * `pet_sprite_from_image` results, builds the [me.rerere.rikkahub.data.petsprite.PetSprite]
 * (from ASCII art or by pixelizing the user's latest image) and activates it.
 */
fun createPetSpriteTool(): Tool = Tool(
    name = "create_pet_sprite",
    description = """
        Create and immediately apply a custom pixel-art desktop pet (shown walking on top of the
        chat input bar; supports walking, dragging and falling).
        WITH a reference image (strongly preferred): pass `name` and `use_latest_image: true`
        (optionally `grid_size`: 24-40, default 32). The app auto-removes the background,
        strips watermarks and mode-cluster pixelizes the user's latest image into a
        high-fidelity sprite with animation. Never hand-draw ASCII from an image, and never
        set grid_size below 24 (default 32 is sharpest).
        WITHOUT an image (pure text art): hand-write `palette` plus 20x20 or 24x24 `idle` /
        `walk1` / `walk2` / `drag` frames following pixel-art rules:
        1. uniform 1px dark-ink outer outline (e.g. k:#1E293B); no mushy outline-less blobs;
        2. chibi 2-heads-tall proportions (top 55%: big head + hair/ears/hat + symmetric big
           eyes + white highlight dot + blush; bottom 45%: outfit + small hands + tail/prop,
           feet tight against the bottom row);
        3. 8-12 coordinated colors (primary + shadow + highlight + skin + eye + accent),
           face and torso strictly left-right symmetric.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("name", buildJsonObject {
                    put("type", "string")
                    put("description", "Pet name (2-12 chars, e.g. \"Whale Maid\", \"Pixel Penguin\")")
                })
                put("use_latest_image", buildJsonObject {
                    put("type", "boolean")
                    put("description", "When the user sent a reference image, set true: pixelize their latest image (background/watermark removed) instead of hand-drawn ASCII")
                })
                put("grid_size", buildJsonObject {
                    put("type", "integer")
                    put("description", "Image pixelization resolution (24-40, default 32; only used with use_latest_image=true)")
                })
                put("id", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional unique id (alphanumeric/dashes; auto-generated when empty)")
                })
                put("palette", buildJsonObject {
                    put("type", "object")
                    put("description", "Text mode: single char -> #RRGGBB hex color ('.' always means transparent)")
                })
                put("idle", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Text mode: idle frame as 8-24 equal-length pixel-matrix rows")
                })
                put("walk1", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Walk frame 1 (same size as idle, optional)")
                })
                put("walk2", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Walk frame 2 (same size as idle, optional)")
                })
                put("drag", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Frame while dragged mid-air (same size as idle, optional)")
                })
                put("tap", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Reaction frame when tapped (same size as idle, optional)")
                })
                put("fall", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Frame while free-falling (same size as idle, optional)")
                })
                put("celebrate", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put("description", "Celebration frame when a task completes (same size as idle, optional)")
                })
            },
            required = listOf("name"),
        )
    },
    execute = { args ->
        val obj = args as? JsonObject ?: JsonObject(emptyMap())
        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isEmpty()) {
            return@Tool listOf(UIMessagePart.Text(err("name cannot be empty")))
        }

        val rawId = obj["id"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
        val safeId = rawId
            .replace(Regex("[^a-z0-9_-]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
        val id = if (safeId.isNotEmpty()) {
            if (safeId.startsWith("custom-")) safeId else "custom-$safeId"
        } else {
            "custom-${System.currentTimeMillis()}"
        }

        if (obj["use_latest_image"]?.jsonPrimitive?.contentOrNull == "true") {
            val gridSize = (obj["grid_size"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 32).coerceIn(24, 40)
            val payload = buildJsonObject {
                put("ok", true)
                put("action", "pet_sprite_from_image")
                put("id", id)
                put("name", name)
                put("grid_size", gridSize)
                put(
                    "message",
                    "Pixelized the user's image into pet \"$name\" ($gridSize x $gridSize) with background and " +
                        "watermark removal, applied it above the input bar, and rendered a crisp 512x512 preview in the tool card.",
                )
            }
            return@Tool listOf(UIMessagePart.Text(payload.toString()))
        }

        val rawPalette = obj["palette"] as? JsonObject
        if (rawPalette.isNullOrEmpty()) {
            return@Tool listOf(UIMessagePart.Text(err("palette must be a non-empty color map object")))
        }
        val palette = LinkedHashMap<String, String?>()
        palette["."] = null
        for ((k, v) in rawPalette) {
            if (k.length != 1) continue
            if (k == ".") continue
            val value = (v as? JsonPrimitive)?.content?.trim().orEmpty()
            if (value.isEmpty() || value.equals("transparent", ignoreCase = true)) {
                palette[k] = null
                continue
            }
            if (!HEX_COLOR_RE.matches(value)) {
                return@Tool listOf(
                    UIMessagePart.Text(err("palette char \"$k\" color \"$value\" is invalid; use #RRGGBB format")),
                )
            }
            palette[k] = value.uppercase()
        }
        if (palette.values.none { it != null }) {
            return@Tool listOf(UIMessagePart.Text(err("palette needs at least one valid color")))
        }

        fun parseFrame(key: String, rows: Int? = null, cols: Int? = null): List<String>? {
            val raw = obj[key] as? JsonArray ?: return null
            val lines = raw.map { (it as? JsonPrimitive)?.content.orEmpty() }
            if (lines.size < 8 || lines.size > 32) return null
            val maxLen = lines.maxOf { it.length }
            if (maxLen < 8 || maxLen > 32) return null
            val targetCols = cols ?: maxLen
            val normalized = lines.map { line ->
                when {
                    line.length == targetCols -> line
                    line.length > targetCols -> line.take(targetCols)
                    else -> line.padEnd(targetCols, '.')
                }
            }
            val targetRows = rows ?: normalized.size
            return when {
                normalized.size == targetRows -> normalized
                normalized.size > targetRows -> normalized.take(targetRows)
                else -> normalized + List(targetRows - normalized.size) { ".".repeat(targetCols) }
            }
        }

        val idle = parseFrame("idle")
        if (idle == null) {
            return@Tool listOf(
                UIMessagePart.Text(err("idle must be a pixel matrix of 8-24 rows, each 8-24 chars")),
            )
        }
        val rows = idle.size
        val cols = idle.first().length
        val walk1 = parseFrame("walk1", rows, cols) ?: idle
        val walk2 = parseFrame("walk2", rows, cols) ?: idle
        val drag = parseFrame("drag", rows, cols) ?: idle
        val tap = parseFrame("tap", rows, cols) ?: idle
        val fall = parseFrame("fall", rows, cols) ?: drag
        val celebrate = parseFrame("celebrate", rows, cols) ?: tap

        val payload = buildJsonObject {
            put("ok", true)
            put("action", "pet_sprite_created")
            put(
                "message",
                "Created pixel pet \"$name\" ($cols x $rows), applied it above the input bar, and rendered a " +
                    "crisp 512x512 preview in the tool card.",
            )
            put("sprite", buildJsonObject {
                put("id", id)
                put("name", name)
                put("palette", buildJsonObject {
                    for ((k, v) in palette) put(k, v?.let { JsonPrimitive(it) } ?: JsonPrimitive(null as String?))
                })
                for ((key, frame) in listOf(
                    "idle" to idle, "walk1" to walk1, "walk2" to walk2, "drag" to drag,
                    "tap" to tap, "fall" to fall, "celebrate" to celebrate,
                )) {
                    put(key, kotlinx.serialization.json.buildJsonArray {
                        for (row in frame) add(JsonPrimitive(row))
                    })
                }
            })
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private fun err(message: String): String = buildJsonObject {
    put("ok", false)
    put("error", message)
}.toString()
