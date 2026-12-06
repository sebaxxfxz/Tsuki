package com.example.tsuki.ui.player

data class SegmentedCornerRadii(
    val topStart: Float,
    val topEnd: Float,
    val bottomEnd: Float,
    val bottomStart: Float
)

fun resolveSegmentedCornerRadii(
    index: Int,
    count: Int,
    outerDp: Float = 22f,
    innerDp: Float = 6f
): SegmentedCornerRadii {
    if (count <= 1) {
        return SegmentedCornerRadii(outerDp, outerDp, outerDp, outerDp)
    }
    if (index <= 0) {
        return SegmentedCornerRadii(outerDp, outerDp, innerDp, innerDp)
    }
    if (index >= count - 1) {
        return SegmentedCornerRadii(innerDp, innerDp, outerDp, outerDp)
    }
    return SegmentedCornerRadii(innerDp, innerDp, innerDp, innerDp)
}

fun resolveHorizontalSegmentRadii(
    index: Int,
    count: Int,
    selected: Boolean,
    outerDp: Float = 20f,
    innerDp: Float = 6f
): SegmentedCornerRadii {
    if (selected || count <= 1) {
        return SegmentedCornerRadii(outerDp, outerDp, outerDp, outerDp)
    }
    if (index <= 0) {
        return SegmentedCornerRadii(outerDp, innerDp, innerDp, outerDp)
    }
    if (index >= count - 1) {
        return SegmentedCornerRadii(innerDp, outerDp, outerDp, innerDp)
    }
    return SegmentedCornerRadii(innerDp, innerDp, innerDp, innerDp)
}
