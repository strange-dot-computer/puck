package computer.strange.puck.domain

data class OverlayRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

data class SafeBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
}

data class SizeConstraints(
    val minWidth: Int,
    val minHeight: Int,
    val maxWidthFraction: Float = 0.92f,
    val maxHeightFraction: Float = 0.65f,
)

object OverlayGeometry {

    fun defaultRect(
        safeBounds: SafeBounds,
        constraints: SizeConstraints,
    ): OverlayRect {
        val (minW, maxW) = widthRange(safeBounds, constraints)
        val (minH, maxH) = heightRange(safeBounds, constraints)

        val width = (safeBounds.width * 0.58f).toInt().coerceIn(minW, maxW)
        val height = (width * 0.72f).toInt().coerceIn(minH, maxH)
        val margin = (safeBounds.width * 0.03f).toInt()

        val x = safeBounds.right - width - margin
        val y = safeBounds.bottom - height - margin
        return clamp(OverlayRect(x, y, width, height), safeBounds, constraints)
    }

    fun clamp(
        rect: OverlayRect,
        safeBounds: SafeBounds,
        constraints: SizeConstraints,
    ): OverlayRect {
        val (minW, maxW) = widthRange(safeBounds, constraints)
        val (minH, maxH) = heightRange(safeBounds, constraints)

        val width = rect.width.coerceIn(minW, maxW)
        val height = rect.height.coerceIn(minH, maxH)
        val maxX = (safeBounds.right - width).coerceAtLeast(safeBounds.left)
        val maxY = (safeBounds.bottom - height).coerceAtLeast(safeBounds.top)

        return OverlayRect(
            x = rect.x.coerceIn(safeBounds.left, maxX),
            y = rect.y.coerceIn(safeBounds.top, maxY),
            width = width,
            height = height,
        )
    }

    fun moveBy(
        rect: OverlayRect,
        dx: Int,
        dy: Int,
        safeBounds: SafeBounds,
        constraints: SizeConstraints,
    ): OverlayRect = clamp(
        rect = rect.copy(x = rect.x + dx, y = rect.y + dy),
        safeBounds = safeBounds,
        constraints = constraints,
    )

    fun resizeBy(
        rect: OverlayRect,
        dw: Int,
        dh: Int,
        safeBounds: SafeBounds,
        constraints: SizeConstraints,
    ): OverlayRect {
        val (minW, maxW) = widthRange(safeBounds, constraints)
        val (minH, maxH) = heightRange(safeBounds, constraints)

        val maxWFromAnchor = minOf(maxW, (safeBounds.right - rect.x).coerceAtLeast(minW))
        val maxHFromAnchor = minOf(maxH, (safeBounds.bottom - rect.y).coerceAtLeast(minH))

        val nextWidth = (rect.width + dw).coerceIn(minW, maxWFromAnchor)
        val nextHeight = (rect.height + dh).coerceIn(minH, maxHFromAnchor)

        return clamp(
            rect = rect.copy(width = nextWidth, height = nextHeight),
            safeBounds = safeBounds,
            constraints = constraints,
        )
    }

    private fun widthRange(safeBounds: SafeBounds, constraints: SizeConstraints): Pair<Int, Int> {
        val maxW = (safeBounds.width * constraints.maxWidthFraction)
            .toInt()
            .coerceAtMost(safeBounds.width)
            .coerceAtLeast(1)
        val minW = constraints.minWidth.coerceAtMost(maxW).coerceAtLeast(1)
        return minW to maxW
    }

    private fun heightRange(safeBounds: SafeBounds, constraints: SizeConstraints): Pair<Int, Int> {
        val maxH = (safeBounds.height * constraints.maxHeightFraction)
            .toInt()
            .coerceAtMost(safeBounds.height)
            .coerceAtLeast(1)
        val minH = constraints.minHeight.coerceAtMost(maxH).coerceAtLeast(1)
        return minH to maxH
    }
}
