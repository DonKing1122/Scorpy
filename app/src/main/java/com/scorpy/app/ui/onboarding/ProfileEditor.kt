package com.scorpy.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.scorpy.app.R
import com.scorpy.app.domain.model.AvatarPalette
import com.scorpy.app.domain.validation.NicknameError
import com.scorpy.app.domain.validation.NicknameValidator
import com.scorpy.app.ui.components.ScorpyAvatar

@StringRes
fun NicknameError.messageRes(): Int = when (this) {
    NicknameError.EMPTY -> R.string.nickname_error_empty
    NicknameError.TOO_SHORT -> R.string.nickname_error_short
    NicknameError.TOO_LONG -> R.string.nickname_error_long
}

@StringRes
private fun avatarColorNameRes(index: Int): Int = when (index) {
    0 -> R.string.avatar_color_amber
    1 -> R.string.avatar_color_ember
    2 -> R.string.avatar_color_rose
    3 -> R.string.avatar_color_berry
    4 -> R.string.avatar_color_indigo
    5 -> R.string.avatar_color_teal
    6 -> R.string.avatar_color_moss
    else -> R.string.avatar_color_graphite
}

/**
 * Shared profile form used both in onboarding and in the "Edit profile" bottom sheet.
 */
@Composable
fun ProfileEditor(
    nickname: String,
    onNicknameChange: (String) -> Unit,
    avatarColorArgb: Int,
    onAvatarColorSelected: (Int) -> Unit,
    error: NicknameError?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val glowColor by animateColorAsState(
        targetValue = Color(avatarColorArgb),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "profile-avatar-glow",
    )
    val description = stringResource(
        R.string.cd_avatar,
        nickname.ifBlank { stringResource(R.string.nickname_label) },
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(128.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = 0.34f),
                                glowColor.copy(alpha = 0.10f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            ScorpyAvatar(
                nickname = nickname,
                colorArgb = avatarColorArgb,
                modifier = Modifier.size(104.dp),
                fontSize = MaterialTheme.typography.displaySmall.fontSize * 1.25f,
                contentDescription = description,
            )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = nickname,
            onValueChange = onNicknameChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            singleLine = true,
            label = { Text(stringResource(R.string.nickname_label)) },
            placeholder = { Text(stringResource(R.string.nickname_placeholder)) },
            isError = error != null,
            supportingText = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = error?.let { stringResource(it.messageRes()) }
                            ?: stringResource(R.string.nickname_hint),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            R.string.nickname_counter,
                            NicknameValidator.codePointLength(nickname),
                        ),
                    )
                }
            },
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done,
            ),
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = scheme.onSurface,
                unfocusedTextColor = scheme.onSurface,
                disabledTextColor = scheme.onSurfaceVariant,
                focusedContainerColor = scheme.surfaceContainerLowest.copy(alpha = 0.72f),
                unfocusedContainerColor = scheme.surfaceContainerLowest.copy(alpha = 0.72f),
                disabledContainerColor = scheme.surfaceContainerLowest.copy(alpha = 0.4f),
                cursorColor = scheme.primary,
                focusedBorderColor = scheme.primary,
                unfocusedBorderColor = scheme.outlineVariant,
                disabledBorderColor = scheme.outlineVariant.copy(alpha = 0.5f),
                errorBorderColor = scheme.error,
                focusedLabelColor = scheme.primary,
                unfocusedLabelColor = scheme.onSurfaceVariant,
                errorLabelColor = scheme.error,
                focusedSupportingTextColor = scheme.onSurfaceVariant,
                unfocusedSupportingTextColor = scheme.onSurfaceVariant,
                errorSupportingTextColor = scheme.error,
            ),
        )

        Spacer(Modifier.height(18.dp))

        Text(
            text = stringResource(R.string.avatar_color_title),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 3.dp),
        ) {
            itemsIndexed(
                items = AvatarPalette.COLORS,
                key = { _, color -> color },
            ) { index, color ->
                AvatarColorChip(
                    colorArgb = color,
                    selected = color == avatarColorArgb,
                    contentDescription = stringResource(
                        R.string.avatar_color_description,
                        stringResource(avatarColorNameRes(index)),
                    ),
                    enabled = enabled,
                    onClick = { onAvatarColorSelected(color) },
                )
            }
        }
    }
}

@Composable
private fun AvatarColorChip(
    colorArgb: Int,
    selected: Boolean,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val chipSize by animateDpAsState(
        targetValue = if (selected) 54.dp else 46.dp,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "avatar-chip-size",
    )
    val ringColor by animateColorAsState(
        targetValue = if (selected) scheme.onSurface else Color.Transparent,
        label = "avatar-chip-ring",
    )
    val scale by animateFloatAsSelected(selected)
    val color = Color(colorArgb)

    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(CircleShape)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(chipSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .border(2.dp, ringColor, CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            lerp(color, Color.White, 0.14f),
                            color,
                            lerp(color, Color.Black, 0.20f),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun animateFloatAsSelected(selected: Boolean): androidx.compose.runtime.State<Float> =
    androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "avatar-chip-scale",
    )
