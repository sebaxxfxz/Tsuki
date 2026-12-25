package com.example.tsuki.ui.player

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

enum class PlayerStageTransitionKind {
    OPEN_QUEUE,
    CLOSE_QUEUE,
    OPEN_LYRICS,
    CLOSE_LYRICS,
    LYRICS_TO_QUEUE,
    QUEUE_TO_LYRICS,
    NONE
}

fun resolvePlayerStageTransitionKind(initialTab: Int, targetTab: Int): PlayerStageTransitionKind =
    when (initialTab to targetTab) {
        0 to 2 -> PlayerStageTransitionKind.OPEN_QUEUE
        2 to 0 -> PlayerStageTransitionKind.CLOSE_QUEUE
        0 to 1 -> PlayerStageTransitionKind.OPEN_LYRICS
        1 to 0 -> PlayerStageTransitionKind.CLOSE_LYRICS
        1 to 2 -> PlayerStageTransitionKind.LYRICS_TO_QUEUE
        2 to 1 -> PlayerStageTransitionKind.QUEUE_TO_LYRICS
        else -> PlayerStageTransitionKind.NONE
    }

private fun slideSpring(dampingRatio: Float, stiffness: Float): SpringSpec<IntOffset> =
    spring(dampingRatio, stiffness, IntOffset.VisibilityThreshold)

fun playerStageContentTransform(
    initialTab: Int,
    targetTab: Int,
    reducedMotion: Boolean
): ContentTransform {
    val fadeOnly = fadeIn(tween(140)) togetherWith fadeOut(tween(110))
    if (reducedMotion) return fadeOnly
    return when (resolvePlayerStageTransitionKind(initialTab, targetTab)) {
        PlayerStageTransitionKind.OPEN_QUEUE ->
            (slideInVertically(slideSpring(0.86f, 460f)) { it / 7 } +
                scaleIn(spring(0.88f, 460f), 0.96f) +
                fadeIn(tween(200, delayMillis = 25))) togetherWith
                (scaleOut(spring(1f, 500f), 0.94f) + fadeOut(tween(130)))
        PlayerStageTransitionKind.CLOSE_QUEUE ->
            (scaleIn(spring(0.88f, 460f), 0.95f) + fadeIn(tween(180))) togetherWith
                (slideOutVertically(slideSpring(1f, 520f)) { it / 6 } +
                    scaleOut(spring(1f, 520f), 0.97f) +
                    fadeOut(tween(140)))
        PlayerStageTransitionKind.OPEN_LYRICS ->
            (slideInVertically(slideSpring(0.88f, 420f)) { it / 12 } +
                scaleIn(spring(0.88f, 420f), 0.95f) +
                fadeIn(tween(220, delayMillis = 30))) togetherWith
                (scaleOut(spring(1f, 480f), 0.95f) + fadeOut(tween(130)))
        PlayerStageTransitionKind.CLOSE_LYRICS ->
            (scaleIn(spring(0.88f, 460f), 0.95f) + fadeIn(tween(180))) togetherWith
                (slideOutVertically(slideSpring(1f, 500f)) { it / 12 } +
                    scaleOut(spring(1f, 500f), 0.96f) +
                    fadeOut(tween(130)))
        PlayerStageTransitionKind.LYRICS_TO_QUEUE -> lateralStageTransform(direction = 1)
        PlayerStageTransitionKind.QUEUE_TO_LYRICS -> lateralStageTransform(direction = -1)
        PlayerStageTransitionKind.NONE -> fadeOnly
    }
}

private fun lateralStageTransform(direction: Int): ContentTransform =
    (slideInHorizontally(slideSpring(0.88f, 500f)) { direction * it / 10 } + fadeIn(tween(180))) togetherWith
        (slideOutHorizontally(slideSpring(0.88f, 500f)) { -direction * it / 10 } + fadeOut(tween(120)))
