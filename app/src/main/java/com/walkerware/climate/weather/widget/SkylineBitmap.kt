package com.walkerware.climate.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import androidx.compose.ui.graphics.vector.PathNode
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.features.weather.drawableRes
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.model.WeatherSnapshot
import com.walkerware.climate.weather.scene.LocationScene
import com.walkerware.climate.weather.scene.PlaceScene
import com.walkerware.climate.weather.scene.SceneCatalog
import com.walkerware.climate.weather.scene.SceneRepository
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Resolves the location scene the same way the ambient screensaver does
 *  (setting-gated, simulated-scene aware), or null when disabled/unknown. */
internal suspend fun resolveSkylineScene(context: Context, snapshot: WeatherSnapshot?): LocationScene? {
    val settings = SettingsRepository(context)
    if (!settings.isLocationSceneEnabled()) return null
    settings.getSimulatedScene()?.let { LocationScene.simulated(it, SceneCatalog.load(context))?.let { s -> return s } }
    val location = WeatherRepository.lastKnownLocation(context) ?: return null
    return SceneRepository.sceneFor(context, location.latitude, location.longitude, snapshot?.locationName.orEmpty())
}

/** Rasterizes a location scene to a tinted bitmap [widthPx] wide (aspect
 *  preserved), ready to draw along a widget’s bottom edge. */
internal fun skylineBitmap(context: Context, scene: LocationScene, widthPx: Int, tintArgb: Int): Bitmap? {
    val width = widthPx.coerceAtLeast(1)
    return when (scene) {
        is LocationScene.Generic -> {
            val drawable = ContextCompat.getDrawable(context, scene.type.drawableRes) ?: return null
            val height = (drawable.intrinsicHeight * width.toFloat() / drawable.intrinsicWidth.coerceAtLeast(1))
                .toInt().coerceAtLeast(1)
            val source = drawable.toBitmap(width, height)
            tintBitmap(source, tintArgb)
        }
        is LocationScene.Place -> placeBitmap(scene.place, width, tintArgb)
    }
}

private fun tintBitmap(source: Bitmap, tintArgb: Int): Bitmap {
    val result = createBitmap(source.width, source.height)
    val paint = Paint().apply { colorFilter = PorterDuffColorFilter(tintArgb, PorterDuff.Mode.SRC_IN) }
    Canvas(result).drawBitmap(source, 0f, 0f, paint)
    return result
}

private fun placeBitmap(place: PlaceScene, widthPx: Int, tintArgb: Int): Bitmap {
    val scale = widthPx / PlaceScene.SCENE_WIDTH
    val heightPx = (PlaceScene.SCENE_HEIGHT * scale).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(widthPx, heightPx)
    val canvas = Canvas(bitmap)
    place.scene.forEach { layer ->
        val path = androidPath(layer.nodes, scale)
        path.fillType = if (layer.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        val alpha = ((tintArgb ushr 24) * layer.alpha).toInt().coerceIn(0, 255)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (alpha shl 24) or (tintArgb and 0xFFFFFF)
        }
        canvas.drawPath(path, paint)
    }
    return bitmap
}

private fun androidPath(nodes: List<PathNode>, scale: Float): Path {
    val path = Path()
    var curX = 0f
    var curY = 0f
    var prevCurveX = 0f
    var prevCurveY = 0f
    var prevQuadX = 0f
    var prevQuadY = 0f
    var lastWasCurve = false
    fun move(x: Float, y: Float) { path.moveTo(x * scale, y * scale); curX = x; curY = y; lastWasCurve = false }
    fun line(x: Float, y: Float) { path.lineTo(x * scale, y * scale); curX = x; curY = y; lastWasCurve = false }
    fun cubic(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        path.cubicTo(x1 * scale, y1 * scale, x2 * scale, y2 * scale, x3 * scale, y3 * scale)
        prevCurveX = x2; prevCurveY = y2; curX = x3; curY = y3; lastWasCurve = true
    }
    fun quad(x1: Float, y1: Float, x2: Float, y2: Float) {
        path.quadTo(x1 * scale, y1 * scale, x2 * scale, y2 * scale)
        prevQuadX = x1; prevQuadY = y1; curX = x2; curY = y2; lastWasCurve = false
    }
    for (node in nodes) {
        when (node) {
            is PathNode.MoveTo -> move(node.x, node.y)
            is PathNode.LineTo -> line(node.x, node.y)
            is PathNode.HorizontalTo -> line(node.x, curY)
            is PathNode.VerticalTo -> line(curX, node.y)
            is PathNode.CurveTo -> cubic(node.x1, node.y1, node.x2, node.y2, node.x3, node.y3)
            is PathNode.ReflectiveCurveTo -> {
                val rx = if (lastWasCurve) 2 * curX - prevCurveX else curX
                val ry = if (lastWasCurve) 2 * curY - prevCurveY else curY
                cubic(rx, ry, node.x1, node.y1, node.x2, node.y2)
            }
            is PathNode.QuadTo -> quad(node.x1, node.y1, node.x2, node.y2)
            is PathNode.ReflectiveQuadTo -> {
                val rx = if (lastWasCurve) 2 * curX - prevQuadX else curX
                val ry = if (lastWasCurve) 2 * curY - prevQuadY else curY
                quad(rx, ry, node.x, node.y)
            }
            is PathNode.RelativeMoveTo -> move(curX + node.dx, curY + node.dy)
            is PathNode.RelativeLineTo -> line(curX + node.dx, curY + node.dy)
            is PathNode.RelativeHorizontalTo -> line(curX + node.dx, curY)
            is PathNode.RelativeVerticalTo -> line(curX, curY + node.dy)
            is PathNode.RelativeCurveTo -> cubic(
                curX + node.dx1, curY + node.dy1, curX + node.dx2, curY + node.dy2, curX + node.dx3, curY + node.dy3,
            )
            is PathNode.RelativeReflectiveCurveTo -> {
                val rx = if (lastWasCurve) 2 * curX - prevCurveX else curX
                val ry = if (lastWasCurve) 2 * curY - prevCurveY else curY
                cubic(rx, ry, curX + node.dx1, curY + node.dy1, curX + node.dx2, curY + node.dy2)
            }
            is PathNode.RelativeQuadTo -> quad(curX + node.dx1, curY + node.dy1, curX + node.dx2, curY + node.dy2)
            is PathNode.RelativeReflectiveQuadTo -> {
                val rx = if (lastWasCurve) 2 * curX - prevQuadX else curX
                val ry = if (lastWasCurve) 2 * curY - prevQuadY else curY
                quad(rx, ry, curX + node.dx, curY + node.dy)
            }
            is PathNode.ArcTo -> {
                arcTo(path, curX, curY, node, scale)
                curX = node.arcStartX; curY = node.arcStartY; lastWasCurve = false
            }
            is PathNode.RelativeArcTo -> {
                val abs = PathNode.ArcTo(
                    node.horizontalEllipseRadius, node.verticalEllipseRadius, node.theta,
                    node.isMoreThanHalf, node.isPositiveArc, curX + node.arcStartDx, curY + node.arcStartDy,
                )
                arcTo(path, curX, curY, abs, scale)
                curX = abs.arcStartX; curY = abs.arcStartY; lastWasCurve = false
            }
            is PathNode.Close -> { path.close(); lastWasCurve = false }
        }
    }
    return path
}

/** SVG-style endpoint arc → android arcTo (center parameterization). */
private fun arcTo(path: Path, fromX: Float, fromY: Float, arc: PathNode.ArcTo, scale: Float) {
    var rx = abs(arc.horizontalEllipseRadius)
    var ry = abs(arc.verticalEllipseRadius)
    if (rx == 0f || ry == 0f) {
        path.lineTo(arc.arcStartX * scale, arc.arcStartY * scale)
        return
    }
    val phi = Math.toRadians(arc.theta.toDouble())
    val cosPhi = cos(phi); val sinPhi = sin(phi)
    val dx = (fromX - arc.arcStartX) / 2.0
    val dy = (fromY - arc.arcStartY) / 2.0
    val x1p = cosPhi * dx + sinPhi * dy
    val y1p = -sinPhi * dx + cosPhi * dy
    var lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry)
    if (lambda > 1.0) {
        val s = sqrt(lambda)
        rx *= s.toFloat(); ry *= s.toFloat()
    }
    val sign = if (arc.isMoreThanHalf != arc.isPositiveArc) 1.0 else -1.0
    val num = maxOf(0.0, rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p)
    val den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
    val co = if (den == 0.0) 0.0 else sign * sqrt(num / den)
    val cxp = co * rx * y1p / ry
    val cyp = co * -ry * x1p / rx
    val cx = cosPhi * cxp - sinPhi * cyp + (fromX + arc.arcStartX) / 2.0
    val cy = sinPhi * cxp + cosPhi * cyp + (fromY + arc.arcStartY) / 2.0
    fun angle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
        val dot = (ux * vx + uy * vy) / (sqrt(ux * ux + uy * uy) * sqrt(vx * vx + vy * vy))
        var a = Math.acos(dot.coerceIn(-1.0, 1.0))
        if (ux * vy - uy * vx < 0) a = -a
        return a
    }
    val theta1 = angle(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
    var dTheta = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry) % (2 * PI)
    if (!arc.isPositiveArc && dTheta > 0) dTheta -= 2 * PI
    if (arc.isPositiveArc && dTheta < 0) dTheta += 2 * PI
    val rect = RectF((cx - rx).toFloat() * scale, (cy - ry).toFloat() * scale, (cx + rx).toFloat() * scale, (cy + ry).toFloat() * scale)
    path.arcTo(rect, Math.toDegrees(theta1).toFloat(), Math.toDegrees(dTheta).toFloat(), false)
}
