package com.scorpy.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.scorpy.app.domain.validation.NicknameValidator

/**
 * Round initial avatar. The color change is animated with a soft spring, which makes
 * palette selection in onboarding and settings feel responsive.
 */
@Composable
fun ScorpyAvatar(
    nickname: String,
    colorArgb: Int,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    contentDescription: String? = null,
) {
    val targetColor = Color(colorArgb)
    val color by animateColorAsState(
        targetValue = targetColor,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "avatar-color",
    )
    val letter = remember(nickname) { NicknameValidator.firstLetter(nickname) }
    val descriptionModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    val gradient = remember(color) {
        Brush.linearGradient(
            listOf(
                lerp(color, Color.White, 0.14f),
                color,
                lerp(color, Color.Black, 0.20f),
            ),
        )
    }

    Box(
        modifier = modifier
            .then(descriptionModifier)
            .clip(CircleShape)
            .background(gradient),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = letter,
            color = Color.White,
            fontSize = fontSize,
            lineHeight = fontSize * 1.12f,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = fontSize,
                lineHeight = fontSize * 1.12f,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
