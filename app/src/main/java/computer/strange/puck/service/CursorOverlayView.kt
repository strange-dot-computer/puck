package computer.strange.puck.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import androidx.core.graphics.PathParser
import computer.strange.puck.domain.CursorStyle
import computer.strange.puck.domain.PointF
import kotlin.math.hypot

/**
 * Lightweight full-display Canvas view rendering either Google's rounded tailless pointer or a
 * translucent circle-touch cursor, plus slingshot power/direction visuals.
 */
class CursorOverlayView(context: Context) : View(context) {

    private var cursor = PointF(0f, 0f)
    private var slingshotVector: PointF? = null
    private var cursorStyle: CursorStyle = CursorStyle.POINTER
    private var isScrolling: Boolean = false
    private var cursorVisible: Boolean = true

    private val density = resources.displayMetrics.density
    private var accentColor: Int = Color.parseColor("#1A73E8")

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val shadowOuterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(30, 0, 0, 0)
    }

    private val shadowInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(44, 0, 0, 0)
    }

    private val circleDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val circleRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
    }

    // Minimal translucent neutral thick stroke matching the circle-touch cursor diameter (23dp)
    private val slingshotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 23f * density
        color = Color.argb(48, 128, 128, 128)
    }

    private val anchorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val haloStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.WHITE
    }

    // 24x24 viewport paths from AOSP modern rounded tailless pointer (hotspot at 4.5, 3.5).
    private val pointerFillPath: Path = PathParser.createPathFromPathData(POINTER_FILL_PATH_DATA)
    private val pointerStrokePath: Path = PathParser.createPathFromPathData(POINTER_STROKE_PATH_DATA)

    init {
        isClickable = false
        isFocusable = false
        applyDynamicColors()
    }

    fun applyDynamicColors() {
        val fillColor = runCatching {
            context.getColor(android.R.color.system_accent1_600)
        }.getOrElse { Color.parseColor("#1A73E8") }
        applyCursorColors(fillColor, Color.WHITE)
    }

    fun applyCursorColors(fillColor: Int, outlineColor: Int) {
        accentColor = fillColor

        val r = Color.red(fillColor)
        val g = Color.green(fillColor)
        val b = Color.blue(fillColor)

        fillPaint.color = fillColor
        outlinePaint.color = outlineColor
        haloStrokePaint.color = outlineColor
        circleDiscPaint.color = Color.argb(92, r, g, b)
        circleRimPaint.color = fillColor
        anchorPaint.color = Color.argb(110, r, g, b)
        invalidate()
    }

    fun updateState(
        cursor: PointF,
        slingshotVector: PointF?,
        cursorStyle: CursorStyle,
        isScrolling: Boolean,
        visible: Boolean,
    ) {
        this.cursor = cursor
        this.slingshotVector = slingshotVector
        this.cursorStyle = cursorStyle
        this.isScrolling = isScrolling
        this.cursorVisible = visible
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!cursorVisible) return

        val slingshot = slingshotVector
        if (slingshot != null) {
            drawSlingshotVisual(canvas, cursor, slingshot)
        } else if (isScrolling) {
            val radius = 15f * density
            canvas.drawCircle(cursor.x, cursor.y, radius, anchorPaint)
            canvas.drawCircle(cursor.x, cursor.y, radius, haloStrokePaint)
        }

        when (cursorStyle) {
            CursorStyle.POINTER -> drawPointer(canvas, cursor.x, cursor.y)
            CursorStyle.CIRCLE_TOUCH -> drawCircleTouch(
                canvas,
                cursor.x,
                cursor.y,
                isActive = isScrolling && slingshot == null,
            )
        }
    }

    private fun drawSlingshotVisual(canvas: Canvas, origin: PointF, vector: PointF) {
        val rawLength = hypot(vector.x, vector.y)
        if (rawLength < 4f) return

        val pad = 14f * density
        val maxX = (width - pad).coerceAtLeast(pad)
        val maxY = (height - pad).coerceAtLeast(pad)
        val endX = (origin.x + vector.x).coerceIn(pad, maxX)
        val endY = (origin.y + vector.y).coerceIn(pad, maxY)
        if (hypot(endX - origin.x, endY - origin.y) < 4f) return

        canvas.drawLine(origin.x, origin.y, endX, endY, slingshotStrokePaint)
    }

    private fun drawCircleTouch(
        canvas: Canvas,
        x: Float,
        y: Float,
        isActive: Boolean,
    ) {
        val radius = (if (isActive) 13.5f else 11.5f) * density
        canvas.drawCircle(x, y + 1.5f * density, radius + 1.5f * density, shadowOuterPaint)
        canvas.drawCircle(x, y, radius, circleDiscPaint)
        canvas.drawCircle(x, y, radius, haloStrokePaint)
        canvas.drawCircle(x, y, radius - 1.5f * density, circleRimPaint)
    }

    private fun drawPointer(
        canvas: Canvas,
        x: Float,
        y: Float,
    ) {
        val scale = (28f * density) / VIEWPORT_SIZE

        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scale, scale)
        canvas.translate(-HOTSPOT_X, -HOTSPOT_Y)

        canvas.save()
        canvas.translate(0.5f, 1.3f)
        canvas.drawPath(pointerStrokePath, shadowOuterPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(0.25f, 0.7f)
        canvas.drawPath(pointerStrokePath, shadowInnerPaint)
        canvas.restore()

        canvas.drawPath(pointerFillPath, fillPaint)
        canvas.drawPath(pointerStrokePath, outlinePaint)

        canvas.restore()
    }

    companion object {
        private const val VIEWPORT_SIZE = 24f
        private const val HOTSPOT_X = 4.5f
        private const val HOTSPOT_Y = 3.5f

        private const val POINTER_FILL_PATH_DATA =
            "M16.34 11.18 6.77 4.02a1.78 1.78 0 0 0-1.88-.17c-.63.31-1 .91-1 1.6l.01 11.96" +
                "c0 .9.6 1.46 1.15 1.67a1.74 1.74 0 0 0 1.98-.45l2.96-3.19" +
                "c.3-.32.7-.52 1.13-.56l4.33-.47a1.8 1.8 0 0 0 .89-3.23z"

        private const val POINTER_STROKE_PATH_DATA =
            "M16.94 10.38 7.37 3.22a2.77 2.77 0 0 0-2.93-.27 2.75 2.75 0 0 0-1.55 2.51l.01 11.95" +
                "a2.78 2.78 0 0 0 2.82 2.8c.77 0 1.5-.32 2.03-.9l2.97-3.19" +
                "a.8.8 0 0 1 .5-.25l4.34-.46a2.76 2.76 0 0 0 2.4-2.05 2.8 2.8 0 0 0-1.02-2.98z" +
                "M17 13.1a1.77 1.77 0 0 1-1.55 1.31l-4.33.47a1.8 1.8 0 0 0-1.13.56l-2.97 3.2" +
                "c-.4.42-.86.57-1.3.57-.24 0-.48-.05-.68-.13a1.77 1.77 0 0 1-1.14-1.67V5.46" +
                "a1.81 1.81 0 0 1 1.8-1.8c.38 0 .75.11 1.07.36l9.57 7.16c.72.54.81 1.35.66 1.92z"
    }
}
