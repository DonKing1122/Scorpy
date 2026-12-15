package com.scorpy.app.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.scorpy.app.R
import com.scorpy.app.ui.components.EmptyChatsIllustration
import com.scorpy.app.ui.components.ScorpyBackground

/**
 * Stage 1 placeholder. Stage 3 replaces this screen with the Room-backed chat list.
 */
@Composable
fun ChatsPlaceholderScreen() {
    ScorpyBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.tab_chats),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(14.dp))
            StagePill()
            Spacer(Modifier.height(6.dp))
            EmptyChatsIllustration(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(268.dp),
            )
            Spacer(Modifier.height(6.dp))
            PlaceholderHeadline(text = stringResource(R.string.chats_placeholder_headline))
            Spacer(Modifier.height(8.dp))
            PlaceholderBody(text = stringResource(R.string.chats_placeholder_body))
            Spacer(Modifier.height(22.dp))
            PlaceholderChips(
                chips = listOf(
                    stringResource(R.string.chats_chip_local),
                    stringResource(R.string.chats_chip_reconnect),
                    stringResource(R.string.chats_chip_voice),
                ),
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}
