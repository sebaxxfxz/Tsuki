package com.example.tsuki.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun segmentedItemShape(index: Int, count: Int, outerDp: Dp = 24.dp, innerDp: Dp = 6.dp): RoundedCornerShape {
    val top = if (index == 0) outerDp else innerDp
    val bottom = if (index == count - 1) outerDp else innerDp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}
