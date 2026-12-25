package com.example.tsuki.ui.player.lyrics

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.tsuki.R
import com.example.tsuki.ui.theme.PlayerColorManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricShareCardSheet(
    lines: List<String>,
    title: String,
    artist: String,
    artworkUrl: String?,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cardColorArgb by remember { mutableStateOf(accentColor.toArgb()) }
    var style by remember { mutableStateOf(LyricCardStyle.ALBUM_COLOR) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var isSharing by remember { mutableStateOf(false) }

    LaunchedEffect(style, lines) {
        if (!artworkUrl.isNullOrBlank()) {
            cardColorArgb = PlayerColorManager.getOrExtract(
                context = context,
                artworkUrl = artworkUrl,
                defaultDominant = accentColor,
                defaultAccent = accentColor,
                publish = false
            ).dominant.toArgb()
        }
        preview = LyricCardBitmapRenderer.renderBitmap(context, lines, title, artist, artworkUrl, cardColorArgb, style)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(360.dp), contentAlignment = Alignment.Center) {
                val bitmap = preview
                if (bitmap == null) {
                    LoadingIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    Image(
                        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
                        contentDescription = lines.joinToString("\n"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.clip(MaterialTheme.shapes.large)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier.fillMaxWidth().selectableGroup()
            ) {
                LyricCardStyle.entries.forEachIndexed { index, option ->
                    ToggleButton(
                        checked = option == style,
                        onCheckedChange = { style = option },
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            LyricCardStyle.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton }
                    ) {
                        Text(
                            text = stringResource(
                                when (option) {
                                    LyricCardStyle.ALBUM_COLOR -> R.string.lyrics_card_style_album
                                    LyricCardStyle.OLED_DARK -> R.string.lyrics_card_style_oled
                                    LyricCardStyle.LIGHT_M3 -> R.string.lyrics_card_style_light
                                }
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
            Button(
                onClick = {
                    isSharing = true
                    scope.launch {
                        try {
                            val file = LyricCardBitmapRenderer.renderToPngFile(
                                context, lines, title, artist, artworkUrl, cardColorArgb, style
                            )
                            shareLyricCard(context, file)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("LyricShareCard", "share failed", e)
                            Toast.makeText(context, R.string.lyrics_card_error, Toast.LENGTH_SHORT).show()
                        } finally {
                            isSharing = false
                        }
                    }
                },
                enabled = !isSharing && preview != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.player_share_image))
            }
        }
    }
}

private fun shareLyricCard(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, context.getString(R.string.player_share_chooser)))
}
