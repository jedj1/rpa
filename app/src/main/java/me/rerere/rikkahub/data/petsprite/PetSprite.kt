package me.rerere.rikkahub.data.petsprite

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A pixel-art desktop pet: a char->ARGB color palette plus ASCII pixel-matrix
 * animation frames (idle / walk1 / walk2 / drag / tap / fall / celebrate).
 * Ported 1:1 from the Heracles app's pet_sprite.dart (GPL-3.0).
 */
@Serializable
data class PetSprite(
    val id: String,
    val name: String,
    /** 1-char key -> ARGB color; null (or '.') = transparent. */
    val palette: Map<String, Long?> = emptyMap(),
    val idle: List<String>,
    val walk1: List<String> = emptyList(),
    val walk2: List<String> = emptyList(),
    val drag: List<String> = emptyList(),
    val tap: List<String> = emptyList(),
    val fall: List<String> = emptyList(),
    val celebrate: List<String> = emptyList(),
    val isCustom: Boolean = false,
) {
    /** Frame by action name, falling back to idle (or a near action) when missing. */
    fun frameOf(frameName: String): List<String> = when (frameName) {
        "walk1" -> walk1.ifEmpty { idle }
        "walk2" -> walk2.ifEmpty { idle }
        "drag" -> drag.ifEmpty { idle }
        "tap" -> tap.ifEmpty { idle }
        "fall" -> fall.ifEmpty { drag.ifEmpty { idle } }
        "celebrate" -> celebrate.ifEmpty { tap.ifEmpty { idle } }
        else -> idle
    }

    /** The widest row of [grid] — the sprite's column count. */
    fun colsOf(grid: List<String>): Int = grid.maxOfOrNull { it.length } ?: 0

    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /**
         * Parse a `create_pet_sprite` tool result into a custom pet, or null.
         *
         * The tool returns palette colors as hex strings ("#RRGGBB"), but the model stores
         * them as ARGB Longs — normalise before decoding, or every parse fails on a type
         * mismatch and the sprite is silently dropped.
         */
        fun tryParseFromToolResult(raw: String?): PetSprite? = runCatching {
            val obj = json.parseToJsonElement(raw ?: return null).jsonObject
            if (obj["ok"]?.jsonPrimitive?.contentOrNull != "true") return null
            if (obj["action"]?.jsonPrimitive?.contentOrNull != "pet_sprite_created") return null
            val sprite = obj["sprite"]?.jsonObject ?: return null
            json.decodeFromJsonElement(serializer(), JsonObject(normalizeSpriteJson(sprite))).copy(isCustom = true)
        }.getOrNull()

        /**
         * Palette-hex -> ARGB Long normalisation for an incoming sprite JSON object.
         *
         * A "#RRGGBB"/"#AARRGGBB" string becomes its ARGB Long; a transparent entry (null, ".",
         * empty) becomes null; an already-numeric palette entry is left untouched. Anything else
         * is passed through so a malformed entry drops one color instead of the whole sprite.
         */
        private fun normalizeSpriteJson(sprite: JsonObject): Map<String, JsonElement> {
            val palette = sprite["palette"] as? JsonObject ?: return sprite
            val normalized = buildJsonObject {
                for ((k, v) in palette) {
                    val raw = (v as? JsonPrimitive)?.contentOrNull
                    val long = if (raw == null) null else parseHexColor(raw)
                    put(k, if (long != null) JsonPrimitive(long) else v)
                }
            }
            return sprite + ("palette" to normalized)
        }

        /** "#RRGGBB" or "#AARRGGBB" -> ARGB Long; anything else (or clear) -> null. */
        private fun parseHexColor(value: String): Long? {
            val hex = value.trim().removePrefix("#")
            if (hex.length != 6 && hex.length != 8) return null
            val rgb = hex.toLongOrNull(16) ?: return null
            return if (hex.length == 6) 0xFF000000L or rgb else rgb
        }
    }
}

/** The 4 built-in Heracles pets (verbatim ASCII art + palettes). */
val kBuiltinPetSprites: List<PetSprite> = listOf(
    PetSprite(
        id = "heracles",
        name = "Hercules",
        palette = mapOf("k" to 0xFF111827L, "m" to 0xFF92400EL, "g" to 0xFFD97706L, "y" to 0xFFFBBF24L, "s" to 0xFFF59E6CL, "d" to 0xFFC2714FL, "b" to 0xFF3F2316L, "c" to 0xFF78350FL, "l" to 0xFFA16207L, "w" to 0xFFF9FAFBL, "p" to 0xFF374151L),
    idle =       listOf(
          ".....kk..kk....kk...",
          "....kggkkggk..kcck..",
          "...kggmggmggkkclck..",
          "..kggmggggmggkclck..",
          "..kmmgssssgmmkcck...",
          "..kmgbskksbgmkcck...",
          "..kmgssssssgmkck....",
          "..kmmgbbbbgmmkck....",
          ".kkmmksssskmmkck....",
          "kggkssdsdssdskck....",
          "kgkksddddddsskyk....",
          "kpkksdssssdssksk....",
          ".kkkyyyyyyyyykkk....",
          "..kkwwwwwwwwwwk.....",
          "..kpwwkwwwwkwwk.....",
          "...ksskk..kkssk.....",
          "...kssk....kssk.....",
          "...kyyk....kyyk.....",
          "..kgggk....kgggk....",
          "..kkkkk....kkkkk...."
      ),
    walk1 =       listOf(
          ".....kk..kk.....kk..",
          "....kggkkggk...kcck.",
          "...kggmggmggk.kclck.",
          "..kggmggggmggkkclck.",
          "..kmmgssssgmmkkcck..",
          "..kmgbskksbgmkcck...",
          "..kmgssssssgmkck....",
          "..kmmgbbbbgmmkck....",
          ".kkmmksssskmmkck....",
          "kggkssdsdssdskck....",
          "kgkksddddddsskyk....",
          "kpkksdssssdssksk....",
          ".kkkyyyyyyyyykkk....",
          "..kkwwwwwwwwwwk.....",
          ".kppwwkwwwwkwwk.....",
          "..ksskk....kkssk....",
          "..kssk......kssk....",
          "..kyyk......kyyk....",
          ".kgggk......kgggk...",
          ".kkkkk......kkkkk..."
      ),
    walk2 =       listOf(
          ".....kk..kk....kk...",
          "....kggkkggk..kcck..",
          "...kggmggmggkkclck..",
          "..kggmggggmggkclck..",
          "..kmmgssssgmmkcck...",
          "..kmgbskksbgmkcck...",
          "..kmgssssssgmkck....",
          "..kmmgbbbbgmmkck....",
          "..kmmksssskmmkck....",
          ".kggkssdsdssdskk....",
          ".kgkksddddddssyk....",
          "..kkksdssssdsssk....",
          "..kkyyyyyyyyykkk....",
          "...kwwwwwwwwwwk.....",
          "...kwwkwwwwkwwk.....",
          "....ksskkkkssk......",
          "....kssk..kssk......",
          "....kyyk..kyyk......",
          "...kgggk..kgggk.....",
          "...kkkkk..kkkkk....."
      ),
    drag =       listOf(
          ".....kk..kk......kk.",
          "....kggkkggk....kcck",
          "...kggmggmggk..kclck",
          "..kggmggggmggkkclck.",
          "..kmmgssssgmmkkcck..",
          "..kmgbskksbgmkcck...",
          "..kmgssssssgmkck....",
          "..kmmgbbbbgmmkck....",
          "kk.mmksssskmmkyk....",
          "ksgkssdsdssdsksk....",
          "kykksddddddsskkk....",
          ".kkksdssssdssk......",
          "..kkyyyyyyyyyk......",
          "..kkwwwwwwwwwwk.....",
          "...kwwkwwwwkwwk.....",
          "...kssk....kssk.....",
          "..kssk......kssk....",
          "..kyyk......kyyk....",
          "..kggk......kggk....",
          "...................."
      ),
    tap =       listOf(
          ".....kk..kk....kk...",
          "....kggkkggk..kcck..",
          "...kggmggmggkkclck..",
          "..kggmggggmggkclck..",
          "..kmmgssssgmmkcck...",
          "..kmgbskksbgmkcck...",
          "..kmgsswwssgmkck....",
          "..kmmgbbbbgmmkck....",
          "kk.mmksssskmmkck....",
          "ksgkssdsdssdskck....",
          "kykksddddddsskyk....",
          ".kkksdssssdssksk....",
          "..kkyyyyyyyyykkk....",
          "..kkwwwwwwwwwwk.....",
          "..kpwwkwwwwkwwk.....",
          "...ksskk..kkssk.....",
          "...kssk....kssk.....",
          "...kyyk....kyyk.....",
          "..kgggk....kgggk....",
          "..kkkkk....kkkkk...."
      ),
    fall =       listOf(
          ".....kk..kk....kk...",
          "....kggkkggk..kcck..",
          "...kggmggmggkkclck..",
          "..kggmggggmggkclck..",
          "..kmmgssssgmmkcck...",
          ".kkmgbskksbgmkcck...",
          "kskmgssssssgmkck....",
          "kykmmgbbbbgmmkck....",
          ".kkmmksssskmmkyk....",
          "..kkssdsdssdsksk....",
          "...ksddddddsskkk....",
          "...ksdssssdssk......",
          "...kyyyyyyyyyk......",
          "..kkwwwwwwwwwwk.....",
          "..kwwkwwwwkwwk......",
          "..kssk....kssk......",
          ".kssk......kssk.....",
          ".kyyk......kyyk.....",
          ".kggk......kggk.....",
          "...................."
      ),
    celebrate =       listOf(
          "..............kk....",
          ".....kk..kk..kcck...",
          "....kggkkggkkclck...",
          "...kggmggmggkclck...",
          "..kggmggggmggkcck...",
          "..kmmgssssgmmkck....",
          "kkkmgbskksbgmkck....",
          "ksgmgsswwssgmkyk....",
          "kykmmgbbbbgmmksk....",
          ".kkmmksssskmmkkk....",
          "..kkssdsdssdsk......",
          "...ksddddddssk......",
          "...ksdssssdssk......",
          "...kyyyyyyyyyk......",
          "...kwwwwwwwwwwk.....",
          "...kwwkwwwwkwwk.....",
          "...kssk....kssk.....",
          "...kyyk....kyyk.....",
          "..kgggk....kgggk....",
          "...................."
      ),
        isCustom = false,
    ),
    PetSprite(
        id = "lion",
        name = "Nemean Lion",
        palette = mapOf("k" to 0xFF18181BL, "m" to 0xFF3F3F46L, "g" to 0xFFD97706L, "y" to 0xFFFBBF24L, "w" to 0xFFFEF3C7L, "e" to 0xFF111827L),
    idle =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "..kggmwwwwmggk..",
          "...kkggggggkk...",
          "...kyywwwwyyk.k.",
          "...kyywwwwyyk.gk",
          "...kyyyyyyyyk.k.",
          "....kkkkkkkkkk..",
          "....yy....yy....",
          "....ww....ww....",
          "................"
      ),
    walk1 =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "..kggmwwwwmggk..",
          "...kkggggggkk.k.",
          "...kyywwwwyyk.gk",
          "...kyywwwwyykk..",
          "...kyyyyyyyyk...",
          "....kkkkkkkk....",
          "...yy......yy...",
          "...ww......ww...",
          "................"
      ),
    walk2 =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "..kggmwwwwmggk..",
          "...kkggggggkk...",
          "...kyywwwwyyk.k.",
          "...kyywwwwyykk..",
          "...kyyyyyyyyk...",
          "....kkkkkkkk....",
          ".....yy..yy.....",
          ".....ww..ww.....",
          "................"
      ),
    drag =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "..kggmwwwwmggk..",
          "...kkggggggkk...",
          "..y.kywwwwyk.y..",
          "....kywwwwyk....",
          "....kyyyyyyk....",
          "....yy....yy....",
          "....yy....yy....",
          "....ww....ww....",
          "................"
      ),
    tap =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "..kggmwwwwmggk..",
          ".y.kkggggggkk.y.",
          "y..kyywwwwyyk..y",
          "...kyywwwwyyk...",
          "...kyyyyyyyyk...",
          "....kkkkkkkk....",
          "....yy....yy....",
          "....ww....ww....",
          "................"
      ),
    fall =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "..kggmwwwwmggk..",
          "y..kkggggggkk..y",
          ".y.kyywwwwyyk.y.",
          "...kyywwwwyyk...",
          "...kyyyyyyyyk...",
          "...yy......yy...",
          "..ww........ww..",
          "................",
          "................"
      ),
    celebrate =       listOf(
          "....kk....kk....",
          "..kkggkkkkggkk..",
          ".kggmmmmmmmmggk.",
          ".kgmmyyyyyymmgk.",
          ".kmmyeyyyyeymmk.",
          ".kmmyyywwyyymmk.",
          ".kgmmywkkwymmgk.",
          "y.kggmwwwwmggk.y",
          "y..kkggggggkk..y",
          "...kyywwwwyyk...",
          "...kyywwwwyyk...",
          "...kyyyyyyyyk...",
          "....kkkkkkkk....",
          "...yy......yy...",
          "...ww......ww...",
          "................"
      ),
        isCustom = false,
    ),
    PetSprite(
        id = "ink_cat",
        name = "Ink Cat",
        palette = mapOf("k" to 0xFF111827L, "d" to 0xFF374151L, "w" to 0xFFF9FAFBL, "g" to 0xFF22C55EL),
    idle =       listOf(
          "................",
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkdkkkkkkdkk..",
          "..kkgwkkkkwgkk..",
          "..kkwwkkkkwwkk..",
          "...kkwwwwwwkk...",
          "....kkwwwwkk....",
          "...kkwwwwwwkk..k",
          "...kkwwwwwwkk.kk",
          "...kkkkkkkkkk.k.",
          "....kkkkkkkkkk..",
          "....kk....kk....",
          "....ww....ww...."
      ),
    walk1 =       listOf(
          "................",
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkdkkkkkkdkk..",
          "..kkgwkkkkwgkk..",
          "..kkwwkkkkwwkk..",
          "...kkwwwwwwkk...",
          "....kkwwwwkk..k.",
          "...kkwwwwwwkk.kk",
          "...kkwwwwwwkkk..",
          "...kkkkkkkkkk...",
          "....kkkkkkkk....",
          "...kk......kk...",
          "...ww......ww..."
      ),
    walk2 =       listOf(
          "................",
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkdkkkkkkdkk..",
          "..kkgwkkkkwgkk..",
          "..kkwwkkkkwwkk..",
          "...kkwwwwwwkk...",
          "....kkwwwwkk....",
          "...kkwwwwwwkk.k.",
          "...kkwwwwwwkkk..",
          "...kkkkkkkkkk...",
          "....kkkkkkkk....",
          ".....kk..kk.....",
          ".....ww..ww....."
      ),
    drag =       listOf(
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkwwkkkkwwkk..",
          "..kgwkwwwwkwgk..",
          "..kkwwkkkkwwkk..",
          "...kkwwwwwwkk...",
          "....kkwwwwkk....",
          "...kkwwwwwwkk...",
          "..k.kwwwwwwk.k..",
          "....kkkkkkkk....",
          "....kk....kk....",
          "....kk....kk....",
          "....ww....ww....",
          "................"
      ),
    tap =       listOf(
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkdkkkkkkdkk..",
          "..kkgwkkkkwgkk..",
          "..kkwwkkkkwwkk..",
          "...kkwwwwwwkk...",
          ".k..kkwwwwkk..k.",
          "..k.kwwwwwwk.k..",
          "...kkwwwwwwkk...",
          "...kkkkkkkkkk...",
          "....kkkkkkkk....",
          "....kk....kk....",
          "....ww....ww....",
          "................"
      ),
    fall =       listOf(
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkwwkkkkwwkk..",
          "..kgwkwwwwkwgk..",
          "..kkwwkkkkwwkk..",
          ".k.kkwwwwwwkk.k.",
          "k...kkwwwwkk...k",
          "...kkwwwwwwkk...",
          "...kkkkkkkkkk...",
          "...kk......kk...",
          "..ww........ww..",
          "................",
          "................",
          "................"
      ),
    celebrate =       listOf(
          "...kk......kk...",
          "..kwk......kwk..",
          "..kwwkkkkkkwwk..",
          "..kkkkkkkkkkkk..",
          "..kkdkkkkkkdkk..",
          "..kkgwkkkkwgkk..",
          "k.kkwwkkkkwwkk.k",
          "k..kkwwwwwwkk..k",
          ".k..kkwwwwkk..k.",
          "...kkwwwwwwkk...",
          "...kkkkkkkkkk...",
          "....kkkkkkkk....",
          "...kk......kk...",
          "...ww......ww...",
          "................",
          "................"
      ),
        isCustom = false,
    ),
    PetSprite(
        id = "h_bot",
        name = "H-Bot",
        palette = mapOf("k" to 0xFF111827L, "w" to 0xFFF9FAFBL, "s" to 0xFFD1D5DBL, "d" to 0xFF4B5563L, "g" to 0xFF22C55EL),
    idle =       listOf(
          ".......gg.......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddggdwk..",
          "..kwddddddddwk..",
          "..kssssssssssk..",
          "...kkkkkkkkkk...",
          "..kwwkwwwwkwwk..",
          "..kwwkkkkkkwwk..",
          "..kwwkwwwwkwwk..",
          "...kssssssssk...",
          "....kkkkkkkk....",
          "....kk....kk....",
          "...kkk....kkk..."
      ),
    walk1 =       listOf(
          ".......gg.......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddggdwk..",
          "..kwddddddddwk..",
          "..kssssssssssk..",
          "...kkkkkkkkkk...",
          "..kwwkwwwwkwwk..",
          "..kwwkkkkkkwwk..",
          "..kwwkwwwwkwwk..",
          "...kssssssssk...",
          "....kkkkkkkk....",
          "...kk......kk...",
          "..kkk......kkk.."
      ),
    walk2 =       listOf(
          ".......gg.......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddggdwk..",
          "..kwddddddddwk..",
          "..kssssssssssk..",
          "...kkkkkkkkkk...",
          "..kwwkwwwwkwwk..",
          "..kwwkkkkkkwwk..",
          "..kwwkwwwwkwwk..",
          "...kssssssssk...",
          "....kkkkkkkk....",
          ".....kk..kk.....",
          "....kkk..kkk...."
      ),
    drag =       listOf(
          ".......gg.......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddggdwk..",
          "..kwddddddddwk..",
          "..kssssssssssk..",
          ".k.kkkkkkkkkk.k.",
          "...kwkwwwwkwk...",
          "...kwkkkkkkwk...",
          "...kwkwwwwkwk...",
          "....kkkkkkkk....",
          "....kk....kk....",
          "...kkk....kkk...",
          "................"
      ),
    tap =       listOf(
          "......gggg......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddgddwk..",
          "..kwddddddddwk..",
          "..kssssssssssk..",
          "...kkkkkkkkkk...",
          ".k.kwkwwwwkwk.k.",
          "...kwkkkkkkwk...",
          "...kwkwwwwkwk...",
          "...kssssssssk...",
          "....kkkkkkkk....",
          "....kk....kk....",
          "...kkk....kkk..."
      ),
    fall =       listOf(
          ".......gg.......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddggdwk..",
          "..kwddddddddwk..",
          "k.kssssssssssk.k",
          "k..kkkkkkkkkk..k",
          "...kwkwwwwkwk...",
          "...kwkkkkkkwk...",
          "...kwkwwwwkwk...",
          "....kkkkkkkk....",
          "...kk......kk...",
          "..kkk......kkk..",
          "................"
      ),
    celebrate =       listOf(
          "......gggg......",
          ".......kk.......",
          "...kkkkkkkkkk...",
          "..kwwwwwwwwwwk..",
          "..kwddddddddwk..",
          "..kwdggddggdwk..",
          "k.kwddddddddwk.k",
          "k.kssssssssssk.k",
          ".k.kkkkkkkkkk.k.",
          "...kwkwwwwkwk...",
          "...kwkkkkkkwk...",
          "...kwkwwwwkwk...",
          "....kkkkkkkk....",
          "...kk......kk...",
          "..kkk......kkk..",
          "................"
      ),
        isCustom = false,
    ),
)

/** Pet chosen in Sprite settings; first builtin when the id is unknown. */
fun List<PetSprite>.activeOrDefault(styleId: String): PetSprite =
    firstOrNull { it.id == styleId } ?: kBuiltinPetSprites.first()
