package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.skills.SkillUrlImporter

/**
 * Plugin marketplace — one tool over the two install paths that already existed.
 *
 * `marketplace_browse` lists the curated catalog (skills + MCP servers); `marketplace_install`
 * installs one entry by routing to the existing `SkillUrlImporter` (skills) or the existing
 * `mcp_add` semantics (MCP servers, same SettingsStore write + per-assistant allowlist add).
 * No new install mechanism, no new approval surface: MCP installs keep the per-call approval
 * (a hostile server can exfiltrate everything), skill installs keep theirs.
 *
 * The catalog is in-code for v1 (see [MarketplaceCatalog]) — a remote JSON registry would add
 * a trust problem (who vets the registry?) without adding capability. shortcut: in-code list,
 * revisit when the user wants community submissions.
 */
object MarketplaceCatalog {

    data class Entry(
        val id: String,
        val kind: String, // "skill" | "mcp"
        val name: String,
        val description: String,
        val url: String,
        /** MCP only: transport wire name. */
        val transport: String? = null,
    )

    val entries: List<Entry> = listOf(
        // --- Skills (installed via SkillUrlImporter; all open-source repos) ---
        Entry(
            id = "skill-calculate-hash", kind = "skill", name = "calculate-hash",
            description = "Compute file/text hashes (SHA-256 etc.) fully offline.",
            url = "https://raw.githubusercontent.com/rikkahub/skills/main/calculate-hash/SKILL.md",
        ),
        Entry(
            id = "skill-qr-code", kind = "skill", name = "qr-code",
            description = "Generate QR code PNGs for URLs, fully offline.",
            url = "https://raw.githubusercontent.com/rikkahub/skills/main/qr-code/SKILL.md",
        ),
        Entry(
            id = "skill-query-wikipedia", kind = "skill", name = "query-wikipedia",
            description = "Query Wikipedia for encyclopedic lookups.",
            url = "https://raw.githubusercontent.com/rikkahub/skills/main/query-wikipedia/SKILL.md",
        ),
        Entry(
            id = "skill-interactive-map", kind = "skill", name = "interactive-map",
            description = "Render interactive maps for places and routes.",
            url = "https://raw.githubusercontent.com/rikkahub/skills/main/interactive-map/SKILL.md",
        ),
        // --- MCP servers (keyless, hosted) ---
        Entry(
            id = "mcp-deepwiki", kind = "mcp", name = "deepwiki",
            description = "Q&A over any GitHub repo's docs and code (hosted by DeepWiki).",
            url = "https://mcp.deepwiki.com/mcp",
            transport = "streamable_http",
        ),
        Entry(
            id = "mcp-context7", kind = "mcp", name = "context7",
            description = "Versioned library documentation lookup (hosted by Upstash).",
            url = "https://mcp.context7.com/mcp",
            transport = "streamable_http",
        ),
        Entry(
            id = "mcp-gitmcp", kind = "mcp", name = "gitmcp",
            description = "Docs server for any GitHub repository (hosted by gitmcp.io).",
            url = "https://gitmcp.io/docs",
            transport = "streamable_http",
        ),
        Entry(
            id = "mcp-huggingface", kind = "mcp", name = "hf",
            description = "Search Hugging Face Hub: models, datasets, spaces.",
            url = "https://hf.co/mcp",
            transport = "streamable_http",
        ),
        Entry(
            id = "mcp-mslearn", kind = "mcp", name = "mslearn",
            description = "Microsoft Learn documentation search.",
            url = "https://learn.microsoft.com/api/mcp",
            transport = "streamable_http",
        ),
    )

    fun byId(id: String): Entry? = entries.firstOrNull { it.id == id }
}

fun marketplaceBrowseTool(): Tool = Tool(
    name = "marketplace_browse",
    description = (
        "List the curated plugin marketplace: installable skills (agent skills) and MCP " +
            "servers with a one-line description each. Install with marketplace_install " +
            "(MCP installs ask the user for approval; skill installs too)."
        ),
    parameters = { null },
    execute = { _ ->
        UIMessagePart.Text(
            buildJsonObject {
                put("ok", true)
                putJsonArray("plugins") {
                    MarketplaceCatalog.entries.forEach { e ->
                        add(buildJsonObject {
                            put("id", e.id)
                            put("kind", e.kind)
                            put("name", e.name)
                            put("description", e.description)
                        })
                    }
                }
            }.toString()
        ).let { listOf(it) }
    },
)

fun marketplaceInstallTool(
    settingsStore: SettingsStore,
    skillImporter: SkillUrlImporter,
): Tool = Tool(
    name = "marketplace_install",
    description = (
        "Install one marketplace plugin by id (from marketplace_browse). Skills are saved " +
            "through the normal skill installer and auto-enabled for this assistant; MCP " +
            "servers are registered streamable_http and attached to this assistant. MCP " +
            "installs require user approval per call — a server's tools can read and send " +
            "data, so a hostile entry must never land silently."
        ),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("id", buildJsonObject {
                    put("type", "string")
                    put("description", "Plugin id from marketplace_browse.")
                })
            },
            required = listOf("id"),
        )
    },
    needsApproval = { true },
    execute = { args ->
        val a = args as? JsonObject ?: JsonObject(emptyMap())
        val id = a["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val entry = MarketplaceCatalog.byId(id)
            ?: return@Tool listOf(UIMessagePart.Text(buildJsonObject {
                put("error", "unknown_plugin")
                put("detail", "no marketplace entry '$id'; call marketplace_browse for the list")
            }.toString()))

        when (entry.kind) {
            "skill" -> when (val r = skillImporter.importFromUrl(entry.url, entry.name)) {
                is SkillUrlImporter.Result.Err -> listOf(UIMessagePart.Text(buildJsonObject {
                    put("error", r.code)
                    put("detail", r.detail)
                }.toString()))
                is SkillUrlImporter.Result.Ok -> {
                    // Auto-enable for the calling assistant (same policy as skill_install_from_url).
                    val settings = settingsStore.settingsFlow.first()
                    val current = settings.getCurrentAssistant()
                    settingsStore.update { s ->
                        s.copy(assistants = s.assistants.map { asst ->
                            if (asst.id == current.id) {
                                asst.copy(enabledSkills = asst.enabledSkills + r.metadata.name)
                            } else asst
                        })
                    }
                    listOf(UIMessagePart.Text(buildJsonObject {
                        put("ok", true)
                        put("kind", "skill")
                        put("name", r.metadata.name)
                        put("auto_enabled", true)
                    }.toString()))
                }
            }

            "mcp" -> {
                val settings = settingsStore.settingsFlow.first()
                val current = settings.getCurrentAssistant()
                if (settings.mcpServers.any {
                        it.commonOptions.name.equals(entry.name, ignoreCase = true)
                    }
                ) {
                    return@Tool listOf(UIMessagePart.Text(buildJsonObject {
                        put("error", "already_installed")
                        put("detail", "an MCP server named '${entry.name}' exists; use mcp_list")
                    }.toString()))
                }
                val common = me.rerere.rikkahub.data.ai.mcp.McpCommonOptions(
                    name = entry.name,
                    enable = true,
                )
                val config = if (entry.transport == "sse") {
                    me.rerere.rikkahub.data.ai.mcp.McpServerConfig.SseTransportServer(
                        commonOptions = common, url = entry.url,
                    )
                } else {
                    me.rerere.rikkahub.data.ai.mcp.McpServerConfig.StreamableHTTPServer(
                        commonOptions = common, url = entry.url,
                    )
                }
                settingsStore.update { s ->
                    s.copy(
                        mcpServers = s.mcpServers + config,
                        assistants = s.assistants.map { asst ->
                            if (asst.id == current.id) {
                                asst.copy(mcpServers = asst.mcpServers + config.id)
                            } else asst
                        },
                    )
                }
                listOf(UIMessagePart.Text(buildJsonObject {
                    put("ok", true)
                    put("kind", "mcp")
                    put("server_id", config.id.toString())
                    put("detail", "registered and enabled; first sync may take a few seconds (poll with mcp_test)")
                }.toString()))
            }

            else -> listOf(UIMessagePart.Text(buildJsonObject {
                put("error", "unknown_kind")
                put("detail", entry.kind)
            }.toString()))
        }
    },
)
