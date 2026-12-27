package me.rerere.rikkahub.data.datastore

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentAvatarSettingsTest {

    @Test
    fun `detects love from affectionate words`() {
        assertEquals(AvatarExpression.LOVE, detectAvatarExpression("I love that!"))
        assertEquals(AvatarExpression.LOVE, detectAvatarExpression("You have such a cute heart"))
    }

    @Test
    fun `detects alert happy thinking sleepy`() {
        assertEquals(AvatarExpression.ALERT, detectAvatarExpression("Warning: battery low"))
        assertEquals(AvatarExpression.HAPPY, detectAvatarExpression("Haha that is awesome"))
        assertEquals(AvatarExpression.THINKING, detectAvatarExpression("Maybe we should consider it"))
        assertEquals(AvatarExpression.SLEEPY, detectAvatarExpression("Good night, talk tomorrow"))
    }

    @Test
    fun `blank and neutral text give no expression`() {
        assertNull(detectAvatarExpression(""))
        assertNull(detectAvatarExpression("The meeting is at 3pm"))
    }

    @Test
    fun `first matching category wins`() {
        // Both love and happy keywords present: love is checked first.
        assertEquals(AvatarExpression.LOVE, detectAvatarExpression("So cute, haha, great"))
    }

    @Test
    fun `settings round-trip through json`() {
        val s = AgentAvatarSettings(
            character = AvatarCharacter.CAT,
            look = AvatarLook.GALAXY,
            eyes = AvatarEyeStyle.SQUARE,
            eyeSize = AvatarSizeQualifier.LARGE,
            size = AvatarSizeQualifier.SMALL,
            glowArgb = 0xFF4C8DF6,
        )
        val back = Json.decodeFromString(AgentAvatarSettings.serializer(), Json.encodeToString(AgentAvatarSettings.serializer(), s))
        assertEquals(s, back)
        assertTrue(s.glowArgb!! > 0)
    }
}
