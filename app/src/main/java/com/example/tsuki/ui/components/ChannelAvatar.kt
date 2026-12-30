package com.example.tsuki.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.tsuki.network.ImageUrlPolicy

@Composable
fun ChannelAvatar(
    avatarUrl: String?,
    channelName: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    excludeArtworkUrl: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    fontSize: TextUnit = (size.value * 0.42f).coerceIn(11f, 28f).sp,
    shape: Shape = CircleShape
) {
    val normalizedUrl = remember(avatarUrl, excludeArtworkUrl) {
        val norm = ImageUrlPolicy.normalizeImageUrl(avatarUrl)
        if (ImageUrlPolicy.isValidChannelAvatarUrl(norm, excludeArtworkUrl)) norm else null
    }
    var loadFailed by remember(normalizedUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        if (normalizedUrl != null && !loadFailed) {
            AsyncImage(
                model = rememberAvatarImageModel(normalizedUrl),
                contentDescription = channelName,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = channelName?.trim()?.firstOrNull()?.uppercase() ?: "C",
                color = contentColor,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize
            )
        }
    }
}
