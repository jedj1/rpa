package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.Serializable

/** Character the assistant avatar is drawn as. Drawn procedurally, no assets. */
enum class AvatarCharacter { ORB, DOT, BLOB, BIT, SPROUT, MOON, CLOUD, CAT }

/** Body material. Applies to the sphere family (ORB, DOT); other characters keep their palette. */
enum class AvatarLook { PEARL, OBSIDIAN, GALAXY }

enum class AvatarEyeStyle { ROUNDED, ROUND, SQUARE }

enum class AvatarSizeQualifier { SMALL, MEDIUM, LARGE }

enum class AvatarExpression { NEUTRAL, THINKING, HAPPY, LOVE, ALERT, SLEEPY }

/**
 * Assistant avatar configuration, shared by the voice overlay and any future surfaces.
 * Persisted inside [DisplaySetting].
 */
@Serializable
data class AgentAvatarSettings(
    val character: AvatarCharacter = AvatarCharacter.ORB,
    val look: AvatarLook = AvatarLook.PEARL,
    val eyes: AvatarEyeStyle = AvatarEyeStyle.ROUNDED,
    val eyeSize: AvatarSizeQualifier = AvatarSizeQualifier.MEDIUM,
    val size: AvatarSizeQualifier = AvatarSizeQualifier.MEDIUM,
    /** Glow halo ARGB; null keeps the voice-phase tinted default. */
    val glowArgb: Long? = null,
)

/**
 * Keyword → expression for the avatar while the assistant speaks. Deliberately tiny and
 * English-only; the avatar expression is decoration, not semantics — first match wins.
 */
fun detectAvatarExpression(text: String): AvatarExpression? {
    if (text.isBlank()) return null
    val t = text.lowercase()
    return when {
        listOf("love", "heart", "miss you", "adorable", "cute", "❤", "😍").any { t.contains(it) } ->
            AvatarExpression.LOVE
        listOf("warning", "careful", "urgent", "danger", "error", "immediately", "asap").any { t.contains(it) } ->
            AvatarExpression.ALERT
        listOf("haha", "lol", "great", "awesome", "nice", "congrat", "yay", "🎉", "😄").any { t.contains(it) } ->
            AvatarExpression.HAPPY
        listOf("maybe", "perhaps", "consider", "possibly", "let me think", "hmm").any { t.contains(it) } ->
            AvatarExpression.THINKING
        listOf("good night", "sleep", "tired", "bedtime", "rest").any { t.contains(it) } ->
            AvatarExpression.SLEEPY
        else -> null
    }
}
