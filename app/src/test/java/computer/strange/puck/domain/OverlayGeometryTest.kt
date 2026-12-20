package computer.strange.puck.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayGeometryTest {

    private val phoneSafe = SafeBounds(left = 0, top = 120, right = 1080, bottom = 2280)
    private val unfoldedSafe = SafeBounds(left = 0, top = 80, right = 2076, bottom = 2072)
    private val constraints = SizeConstraints(minWidth = 360, minHeight = 280)

    @Test
    fun defaultRectFitsInsideSafeBoundsAndRespectsMinimums() {
        val rect = OverlayGeometry.defaultRect(phoneSafe, constraints)

        assertTrue(rect.width >= constraints.minWidth)
        assertTrue(rect.height >= constraints.minHeight)
        assertTrue(rect.x >= phoneSafe.left)
        assertTrue(rect.y >= phoneSafe.top)
        assertTrue(rect.x + rect.width <= phoneSafe.right)
        assertTrue(rect.y + rect.height <= phoneSafe.bottom)
    }

    @Test
    fun moveByClampsWindowInsideSafeInsets() {
        val start = OverlayRect(x = 100, y = 400, width = 500, height = 380)

        val topLeft = OverlayGeometry.moveBy(start, dx = -500, dy = -600, phoneSafe, constraints)
        assertEquals(phoneSafe.left, topLeft.x)
        assertEquals(phoneSafe.top, topLeft.y)

        val bottomRight = OverlayGeometry.moveBy(start, dx = 2000, dy = 3000, phoneSafe, constraints)
        assertEquals(phoneSafe.right - start.width, bottomRight.x)
        assertEquals(phoneSafe.bottom - start.height, bottomRight.y)
    }

    @Test
    fun resizeByEnforcesMinimumMaximumAndRightBottomEdgeBounds() {
        val start = OverlayRect(x = 500, y = 1700, width = 500, height = 400)

        val shrunk = OverlayGeometry.resizeBy(start, dw = -400, dh = -300, phoneSafe, constraints)
        assertEquals(constraints.minWidth, shrunk.width)
        assertEquals(constraints.minHeight, shrunk.height)

        val expanded = OverlayGeometry.resizeBy(start, dw = 1500, dh = 1500, phoneSafe, constraints)
        assertTrue(expanded.width <= (phoneSafe.width * constraints.maxWidthFraction).toInt())
        assertTrue(expanded.height <= (phoneSafe.height * constraints.maxHeightFraction).toInt())
        assertTrue(expanded.x + expanded.width <= phoneSafe.right)
        assertTrue(expanded.y + expanded.height <= phoneSafe.bottom)
    }

    @Test
    fun clampPullsUnfoldedRectBackInsideFoldedCoverDisplay() {
        val unfoldedRect = OverlayRect(x = 1400, y = 1500, width = 620, height = 480)
        val clampedForPhone = OverlayGeometry.clamp(unfoldedRect, phoneSafe, constraints)

        assertTrue(clampedForPhone.x >= phoneSafe.left)
        assertTrue(clampedForPhone.x + clampedForPhone.width <= phoneSafe.right)
        assertTrue(clampedForPhone.y >= phoneSafe.top)
        assertTrue(clampedForPhone.y + clampedForPhone.height <= phoneSafe.bottom)
        assertEquals(620, clampedForPhone.width)
        assertEquals(480, clampedForPhone.height)

        // Ensure unfolded rect stays intact on unfolded display
        val untouched = OverlayGeometry.clamp(unfoldedRect, unfoldedSafe, constraints)
        assertEquals(unfoldedRect, untouched)
    }
}
