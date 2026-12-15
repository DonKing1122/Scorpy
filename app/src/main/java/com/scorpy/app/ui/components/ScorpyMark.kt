package com.scorpy.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.scorpy.app.R

/**
 * The Scorpy mark: the neon scorpion icon shown on a rounded tile in every in-app brand spot.
 * The same artwork is used for the launcher icon and the system splash screen.
 */
@Composable
fun ScorpyMark(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Image(
        painter = painterResource(R.drawable.scorpy_mark),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(percent = 28)),
    )
}
