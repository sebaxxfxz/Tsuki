package com.example.tsuki.recognition

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import com.example.tsuki.MainActivity
import com.example.tsuki.R
import com.example.tsuki.data.local.RecognitionEntry
import com.example.tsuki.data.local.RecognitionHistoryManager
import com.example.tsuki.shazam.MusicRecognizer
import com.example.tsuki.shazam.RecognitionOutcome
import com.example.tsuki.ui.theme.TSukiTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private enum class DialogRecognitionPhase {
    PERMISSION_NEEDED,
    LISTENING,
    PROCESSING,
    MATCH,
    NO_MATCH,
    ERROR
}

class TsukiRecognitionDialogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val appearancePrefs = remember { com.example.tsuki.data.local.AppearancePreferences(this@TsukiRecognitionDialogActivity) }
            val darkModeSetting by appearancePrefs.darkMode.collectAsStateWithLifecycle(
                initialValue = com.example.tsuki.data.local.DarkModeSetting.SYSTEM
            )
            val pureBlack by appearancePrefs.pureBlack.collectAsStateWithLifecycle(initialValue = false)
            val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val darkTheme = when (darkModeSetting) {
                com.example.tsuki.data.local.DarkModeSetting.LIGHT -> false
                com.example.tsuki.data.local.DarkModeSetting.DARK -> true
                else -> isSystemDark
            }
            TSukiTheme(darkTheme = darkTheme, pureBlack = pureBlack) {
                RecognitionDialogContent(onDismiss = { finish() })
            }
        }
    }

    override fun onDestroy() {
        RecognitionTileState.reset()
        super.onDestroy()
    }
}

@Composable
private fun RecognitionDialogContent(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val historyManager = remember { com.example.tsuki.di.koinGet<RecognitionHistoryManager>() }

    var phase by remember { mutableStateOf(DialogRecognitionPhase.LISTENING) }
    var matchOutcome by remember { mutableStateOf<RecognitionOutcome?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val currentLevelFlow = remember { MutableStateFlow(0f) }
    val currentLevel by currentLevelFlow.collectAsStateWithLifecycle()
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun startListening() {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            phase = DialogRecognitionPhase.PERMISSION_NEEDED
            return
        }

        activeJob?.cancel()
        phase = DialogRecognitionPhase.LISTENING
        matchOutcome = null
        errorMessage = null
        currentLevelFlow.value = 0f
        RecognitionTileState.update(RecognitionTileStatus.Listening)

        activeJob = scope.launch {
            val result = MusicRecognizer.recognizeFromMic(
                maxDurationMs = 8000L,
                attempts = 2,
                onProgress = { p ->
                    if (p >= 95) {
                        scope.launch {
                            if (phase == DialogRecognitionPhase.LISTENING) {
                                phase = DialogRecognitionPhase.PROCESSING
                                RecognitionTileState.update(RecognitionTileStatus.Processing)
                            }
                        }
                    }
                },
                onLevel = { lvl -> currentLevelFlow.value = lvl }
            )

            result.fold(
                onSuccess = { outcome ->
                    if (outcome.isMatch) {
                        matchOutcome = outcome
                        phase = DialogRecognitionPhase.MATCH
                        val title = outcome.title.orEmpty()
                        val artist = outcome.artist.orEmpty()

                        RecognitionTileState.update(RecognitionTileStatus.Success(title, artist))

                        scope.launch(Dispatchers.IO) {
                            historyManager.add(
                                RecognitionEntry(
                                    title = title,
                                    artist = artist,
                                    album = outcome.album,
                                    coverUrl = outcome.coverArtUrl,
                                    shazamUrl = outcome.shazamUrl
                                )
                            )
                        }

                        RecognitionNotificationHelper.notifyMatch(
                            context = context,
                            title = title,
                            artist = artist
                        )
                    } else {
                        phase = DialogRecognitionPhase.NO_MATCH
                        RecognitionTileState.update(RecognitionTileStatus.Failed(null))
                    }
                },
                onFailure = { err ->
                    if (err !is CancellationException) {
                        errorMessage = err.localizedMessage
                        phase = DialogRecognitionPhase.ERROR
                        RecognitionTileState.update(RecognitionTileStatus.Failed(err.message))
                    }
                }
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startListening()
        } else {
            phase = DialogRecognitionPhase.PERMISSION_NEEDED
        }
    }

    LaunchedEffect(Unit) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasMic) {
            startListening()
        } else {
            phase = DialogRecognitionPhase.PERMISSION_NEEDED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(R.string.shortcut_recognize_long),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                AnimatedContent(
                    targetState = phase,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(200)) },
                    label = "DialogPhaseAnimation"
                ) { targetPhase ->
                    when (targetPhase) {
                        DialogRecognitionPhase.PERMISSION_NEEDED -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = stringResource(R.string.rec_mic_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.rec_title))
                                }
                            }
                        }

                        DialogRecognitionPhase.LISTENING -> {
                            val infiniteTransition = rememberInfiniteTransition(label = "Pulse")
                            val pulseScale by infiniteTransition.animateFloat(
                                initialValue = 1f,
                                targetValue = 1.25f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(800),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "PulseScale"
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(96.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Mic,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = stringResource(R.string.rec_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                LinearProgressIndicator(
                                    progress = { currentLevel.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )

                                TextButton(onClick = onDismiss) {
                                    Text(stringResource(R.string.common_close))
                                }
                            }
                        }

                        DialogRecognitionPhase.PROCESSING -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(48.dp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.rec_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        DialogRecognitionPhase.MATCH -> {
                            val match = matchOutcome
                            if (match != null) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (!match.coverArtUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = com.example.tsuki.ui.components.rememberListImageModel(match.coverArtUrl),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(120.dp)
                                                .clip(RoundedCornerShape(16.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Surface(
                                            modifier = Modifier
                                                .size(120.dp)
                                                .clip(RoundedCornerShape(16.dp)),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = match.title.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    Text(
                                        text = match.artist.orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onDismiss,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(stringResource(R.string.common_close))
                                        }

                                        FilledTonalButton(
                                            onClick = {
                                                val intent = Intent(context, MainActivity::class.java).apply {
                                                    action = Intent.ACTION_VIEW
                                                    putExtra("destination", "MUSIC")
                                                    putExtra("query", "${match.title} ${match.artist}")
                                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                }
                                                context.startActivity(intent)
                                                onDismiss()
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(stringResource(R.string.common_play))
                                        }
                                    }
                                }
                            }
                        }

                        DialogRecognitionPhase.NO_MATCH, DialogRecognitionPhase.ERROR -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = errorMessage ?: stringResource(R.string.rec_title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.common_close))
                                    }
                                    Button(
                                        onClick = { startListening() },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(stringResource(R.string.common_retry))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
