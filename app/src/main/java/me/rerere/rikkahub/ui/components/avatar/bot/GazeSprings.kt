package me.rerere.rikkahub.ui.components.avatar.bot

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset

object GazeSprings {
    val Saccade = spring<Offset>(dampingRatio = 0.85f, stiffness = 420f)
    val Glance = spring<Offset>(dampingRatio = 0.8f, stiffness = 50f)
    val Home = spring<Offset>(dampingRatio = 0.8f, stiffness = 70f)
    val Bored = spring<Offset>(dampingRatio = 0.9f, stiffness = 28f)
    val Follow = spring<Offset>(dampingRatio = 0.9f, stiffness = 90f)
}
