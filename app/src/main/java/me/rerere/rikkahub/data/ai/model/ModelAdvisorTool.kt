package me.rerere.rikkahub.data.ai.model

import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.provider.BuiltInTools
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.ModelType
import me.rerere.rikkahub.data.datastore.SettingsStore
import kotlin.uuid.Uuid

/**
 * `recommend_model` — "know the right model for the task".
 *
 * The assistant already has the roster (`model_list`) and the price table (`usage_get_prices`),
 * but both answer "what exists", not "what fits". This tool scores the user's configured CHAT
 * models against a task description so the model (or the user, reading the tool card) can pick
 * a good default per task: cheap-and-fast for bulk, capable for hard reasoning, multimodal for
 * images, long-context for big inputs.
 *
 * Ranking is a deterministic heuristic over the data the app already has — abilities,
 * input modalities, context length, configured pricing, favorites — NOT a benchmark. It never
 * switches models by itself; it advises. The tool card tells the user which model got
 * recommended and why, and the caller stays free to disagree.
 *
 * Pure JVM logic in [ModelAdvisor] — unit-tested without Android.
 */

/** One candidate row the scorer sees; extracted so tests need no Settings. */
data class ModelAdvisorCandidate(
    val id: Uuid,
    val displayName: String,
    val modelId: String,
    val providerName: String,
    val enabledProvider: Boolean,
    val builtInProvider: Boolean,
    val abilities: List<ModelAbility>,
    val inputModalities: List<Modality>,
    val contextLength: Int?,
    val inputPricePerMillion: Double?,
    val outputPricePerMillion: Double?,
    val hasBuiltInSearch: Boolean,
    val isFavorite: Boolean,
)

/** What the heuristic concluded about one candidate. */
data class ModelAdvisorVerdict(
    val candidate: ModelAdvisorCandidate,
    val score: Double,
    val tags: List<String>,
)

object ModelAdvisor {

    internal fun scoreChatModel(task: String, c: ModelAdvisorCandidate): ModelAdvisorVerdict {
        val t = task.lowercase()
        val tags = mutableListOf<String>()
        var score = 1.0

        val isReasoner = ModelAbility.REASONING in c.abilities
        val hasTools = ModelAbility.TOOL in c.abilities
        val seesImages = Modality.IMAGE in c.inputModalities
        val seesAudio = Modality.AUDIO in c.inputModalities
        val seesVideo = Modality.VIDEO in c.inputModalities

        // Intent signals from the free-text task.
        val hardTask = listOf("reason", "analyz", "analyt", "complex", "difficult", "math",
            "proof", "architecture", "refactor", "debug", "algorithm", "strategy",
            "deep research", "compare options").any { t.contains(it) }
        val quickTask = listOf("quick", "fast", "summar", "short", "simple", "draft", "typo",
            "grammar", "reformat", "casual").any { t.contains(it) }
        val visualTask = listOf("image", "photo", "screenshot", "picture", "diagram",
            "visual", "ocr", "video", "audio", "voice", "listen", "watch").any { t.contains(it) }
        val cheapTask = listOf("cheap", "bulk", "batch", "hundreds", "cost", "budget", "ton of")
            .any { t.contains(it) }
        val longTask = listOf("long document", "whole file", "entire", "big context", "large",
            "book", "transcript", "hundred pages", "codebase", "long pdf").any { t.contains(it) }

        if (hardTask) {
            if (isReasoner) { score += 3.0; tags += "reasoning" } else score -= 2.0
        }
        if (quickTask || cheapTask) {
            // Cheap models win: price dominates when the user configured one.
            val price = c.inputPricePerMillion
            if (price != null) {
                score += if (price <= 0.5) 2.5 else if (price <= 2.0) 1.0 else -1.0
                if (price <= 0.5) tags += "cheap"
            } else {
                score += 0.5
            }
        }
        if (longTask) {
            val ctx = c.contextLength ?: 0
            when {
                ctx >= 200_000 -> { score += 2.5; tags += "long-context" }
                ctx >= 128_000 -> { score += 1.5; tags += "long-context" }
                ctx in 1..32_000 -> score -= 2.0
                else -> {}
            }
        }
        if (visualTask) {
            if (seesImages || seesAudio || seesVideo) { score += 2.5; tags += "multimodal" }
            else score -= 2.0
        }

        // Tool-calling matters for agentic work — most turns in this app are agentic.
        if (hasTools) { score += 1.5; tags += "tool-use" }

        // Favorites get a small nudge only; a favorite must not beat a clearly-better model.
        if (c.isFavorite) score += 0.75

        // Disabled providers are usually stale rosters.
        if (!c.enabledProvider && !c.builtInProvider) { score -= 1.5; tags += "provider-disabled" }

        // Deterministic tie-break: cheaper input price, then larger context.
        val priceTie = (c.inputPricePerMillion ?: 999.0)
        val ctxTie = -(c.contextLength ?: 0).toDouble()
        score += (999.0 - priceTie) / 1000.0 + ctxTie / 10_000_000.0

        return ModelAdvisorVerdict(c, score, tags)
    }

    /** Rank candidates for [task]; best first. */
    fun rank(task: String, candidates: List<ModelAdvisorCandidate>): List<ModelAdvisorVerdict> =
        candidates.map { scoreChatModel(task, it) }.sortedByDescending { it.score }
}

fun recommendModelTool(settingsStore: SettingsStore): Tool = Tool(
    name = "recommend_model",
    description = (
        "Recommend which of the user's configured chat models fits a task. Pass a short task " +
            "description (what the work is: quick summaries, hard reasoning, image/audio input, " +
            "long documents, bulk/cheap batch...). Scores every configured chat model on " +
            "abilities, input modalities, context length, pricing and the user's favorites and " +
            "returns the best matches with the reasons. Advisory only — it never switches the " +
            "current model; switch via the model picker or model_update only after the user " +
            "agrees. Read-only, needs no approval."
        ),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                putJsonObject("task") {
                    put("type", "string")
                    put("description", "Short description of the task the model should be good at.")
                }
                putJsonObject("limit") {
                    put("type", "integer")
                    put("description", "How many candidates to return (default 3, max 8).")
                }
            }
        )
    },
    execute = { arguments ->
        val args = arguments as? JsonObject ?: JsonObject(emptyMap())
        val task = args["task"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (task.isEmpty()) {
            return@Tool errorPart(
                "missing_task",
                "pass a short 'task' description to score models against",
            )
        }
        val limit = (args["limit"]?.jsonPrimitive?.intOrNull ?: 3).coerceIn(1, 8)

        val settings = settingsStore.settingsFlow.first()
        val favorites = settings.favoriteModels.toSet()

        val candidates = buildList {
            settings.providers.forEach { provider ->
                provider.models.filter { it.type == ModelType.CHAT }.forEach { m ->
                    add(ModelAdvisorCandidate(
                        id = m.id,
                        displayName = m.displayName.ifBlank { m.modelId },
                        modelId = m.modelId,
                        providerName = provider.name,
                        enabledProvider = provider.enabled,
                        builtInProvider = provider.builtIn,
                        abilities = m.abilities,
                        inputModalities = m.inputModalities,
                        contextLength = m.contextLength,
                        inputPricePerMillion = m.pricing?.inputPerMillion
                            ?: m.pricePromptPerToken?.takeIf { it > 0 }?.let { it * 1_000_000 },
                        outputPricePerMillion = m.pricing?.outputPerMillion
                            ?: m.priceCompletionPerToken?.takeIf { it > 0 }?.let { it * 1_000_000 },
                        hasBuiltInSearch = BuiltInTools.Search in m.tools,
                        isFavorite = m.id in favorites,
                    ))
                }
            }
        }
        if (candidates.isEmpty()) {
            return@Tool errorPart(
                "no_models",
                "no chat models are configured; add one in Settings → Providers first",
            )
        }

        val ranked = ModelAdvisor.rank(task, candidates).take(limit)
        val best = ranked.first()
        textPart(buildJsonObject {
            put("ok", true)
            put("task", task)
            putJsonArray("ranked") {
                ranked.forEach { v ->
                    add(buildJsonObject {
                        put("model_id", v.candidate.id.toString())
                        put("display_name", v.candidate.displayName)
                        put("api_model_id", v.candidate.modelId)
                        put("provider", v.candidate.providerName)
                        put("score", kotlin.math.round(v.score * 100) / 100.0)
                        putJsonArray("why") { v.tags.forEach { add(it) } }
                        v.candidate.contextLength?.let { put("context_length", it) }
                        v.candidate.inputPricePerMillion?.let {
                            put("input_usd_per_million", kotlin.math.round(it * 1000) / 1000.0)
                        }
                        put("is_favorite", v.candidate.isFavorite)
                    })
                }
            }
            put("recommended", buildJsonObject {
                put("model_id", best.candidate.id.toString())
                put("display_name", best.candidate.displayName)
                put("provider", best.candidate.providerName)
            })
            put(
                "note",
                "Heuristic over configured data (abilities/context/price/favorites), not a " +
                    "benchmark. Use model_list for full details; switch models only when the " +
                    "user agrees.",
            )
        })
    },
)
