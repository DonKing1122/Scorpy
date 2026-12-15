package com.scorpy.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Friendly empty state for the chats tab: two floating speech bubbles and a scorpion mark. */
@Composable
fun EmptyChatsIllustration(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(236.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            scheme.primaryContainer.copy(alpha = 0.75f),
                            scheme.secondaryContainer.copy(alpha = 0.35f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Surface(
            modifier = Modifier
                .size(width = 186.dp, height = 112.dp)
                .rotate(-5f),
            shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp, bottomEnd = 34.dp, bottomStart = 10.dp),
            color = scheme.primaryContainer,
            border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.16f)),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScorpyMark(
                        modifier = Modifier.size(46.dp),
                        tint = scheme.onPrimaryContainer,
                        accent = scheme.tertiary,
                    )
                    Spacer(Modifier.width(14.dp))
                    TypingDots(
                        dotSize = 8.dp,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .offset(x = (-2).dp, y = 62.dp)
                .size(width = 102.dp, height = 58.dp)
                .rotate(7f),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 24.dp, bottomEnd = 8.dp),
            color = scheme.tertiaryContainer,
            border = BorderStroke(1.dp, scheme.tertiary.copy(alpha = 0.18f)),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TypingDots(
                    dotSize = 7.dp,
                    color = scheme.onTertiaryContainer.copy(alpha = 0.72f),
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = 24.dp, y = (-66).dp)
                .size(46.dp)
                .rotate(-10f),
            shape = CircleShape,
            color = scheme.secondaryContainer,
            border = BorderStroke(1.dp, scheme.secondary.copy(alpha = 0.18f)),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ChatBubble,
                    contentDescription = null,
                    tint = scheme.onSecondaryContainer,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
