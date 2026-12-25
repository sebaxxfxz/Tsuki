package com.example.tsuki.ui.components.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun ActionPreference(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = settingsShapes(),
        colors = settingsColors(),
        enabled = enabled,
        modifier = modifier,
        leadingContent = icon?.let { { PreferenceIcon(icon = it, enabled = enabled) } },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
        },
        supportingContent = subtitle?.let { { Text(it) } }
    ) {
        Text(title)
    }
}
