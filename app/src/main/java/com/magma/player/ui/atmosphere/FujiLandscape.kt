package com.magma.player.ui.atmosphere

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import kotlin.math.ceil
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class GroveSeason(val flying: Int) { SPRING(23), SUMMER(9), AUTUMN(20), WINTER(0) }

internal fun groveSeason(epochSeconds: Long, zone: ZoneId, latitude: Double?): GroveSeason {
    val month = Instant.ofEpochSecond(epochSeconds).atZone(zone).monthValue
    val northernMonth = if (latitude != null && latitude < 0) ((month + 5) % 12) + 1 else month
    return when (northernMonth) {
        in 3..5 -> GroveSeason.SPRING
        in 6..8 -> GroveSeason.SUMMER
        in 9..11 -> GroveSeason.AUTUMN
        else -> GroveSeason.WINTER
    }
}

internal const val SUN_Y = .082f

internal class FujiLandscape(
    private val wood: GraphicsLayer, private val leaves: GraphicsLayer, private val moon: GraphicsLayer,
) {
    private val random = Random(7372)
    private data class Bough(val start: Offset, val elbow: Offset, val end: Offset, val radius: Float)
    private data class Foliage(val point: Offset, val radius: Float, val shade: Int)
    private data class Floating(val x: Float, val phase: Float, val size: Float, val pace: Float)
    private val boughs = ArrayList<Bough>()
    private val foliage = ArrayList<Foliage>()
    private val silhouettes = ArrayList<Path>()
    private val crown = List(5) { Path() }
    private val sparseCrown = List(5) { Path() }
    private val glints = Path()
    private val moonCraters = List(46) { FloatArray(4) { random.nextFloat() } }
    private val falling = List(28) { Floating(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat()) }
    private val petal = Path().apply {
        moveTo(-.95f, .05f)
        cubicTo(-.58f, -.47f, .13f, -.88f, .79f, -.52f)
        cubicTo(.72f, -.35f, .76f, -.25f, .95f, -.20f)
        cubicTo(.99f, .32f, .48f, .58f, -.95f, .05f)
        close()
    }
    private val leaf = Path().apply {
        moveTo(-1f, 0f)
        quadraticTo(-.12f, -.86f, 1f, -.16f)
        quadraticTo(.43f, .65f, -1f, 0f)
        close()
    }
    private val palettes = mapOf(
        GroveSeason.SPRING to listOf(Color(0xFFBD587E), Color(0xFFE593B1), Color(0xFFFECADB), Color(0xFFFCE9E8), Color(0xFFD675A0)),
        GroveSeason.SUMMER to listOf(Color(0xFF2C593D), Color(0xFF4F7648), Color(0xFF689B5B), Color(0xFF92AE70), Color(0xFF3B6745)),
        GroveSeason.AUTUMN to listOf(Color(0xFF7F3029), Color(0xFFB05D35), Color(0xFFCF7537), Color(0xFFF7A859), Color(0xFFC94337)),
    )

    private val treeBounds: Rect
    private var treeKey: Any? = null
    private var moonKey: Any? = null

    init {
        wood.compositingStrategy = CompositingStrategy.Offscreen
        leaves.compositingStrategy = CompositingStrategy.Offscreen
        moon.compositingStrategy = CompositingStrategy.Offscreen
        branch(Offset(36f, 365f), 120f, -1.39f, 14f, 5)
        foliage.forEachIndexed { index, bud ->
            val shape = androidx.compose.ui.geometry.Rect(bud.point, bud.radius)
            crown[bud.shade].addOval(shape)
            if (index % 2 == 0) sparseCrown[bud.shade].addOval(shape)
            if (bud.shade == 3) glints.addOval(androidx.compose.ui.geometry.Rect(
                bud.point + Offset(-.42f, -.52f), bud.radius * .43f))
        }
        val points = boughs.flatMap { listOf(it.start, it.elbow, it.end) }
        treeBounds = Rect(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })
            .inflate(28f) // room for leaves and branch thickness
    }

    private fun branch(start: Offset, length: Float, angle: Float, width: Float, depth: Int) {
        val curl = (random.nextFloat() - .5f) * .70f
        val elbow = start + Offset(cos(angle + curl), sin(angle + curl)) * (length * .55f)
        val heading = angle - curl
        val end = elbow + Offset(cos(heading), sin(heading)) * (length * .48f)
        boughs += Bough(start, elbow, end, width)
        val normal = Offset(-sin(angle), cos(angle))
        silhouettes += Path().apply {
            val footA = start + normal * width
            val footB = start - normal * width
            val shoulderA = elbow + normal * width * .73f
            val shoulderB = elbow - normal * width * .56f
            val tipA = end + normal * width * .39f
            val tipB = end - normal * width * .39f
            moveTo(footA.x, footA.y)
            quadraticTo(shoulderA.x, shoulderA.y, tipA.x, tipA.y)
            lineTo(tipB.x, tipB.y)
            quadraticTo(shoulderB.x, shoulderB.y, footB.x, footB.y)
            close()
        }
        if (depth <= 1) {
            repeat(if (depth == 1) 9 else 17) {
                val theta = random.nextFloat() * (2 * PI).toFloat()
                val distance = sqrt(random.nextFloat()) * 20f
                val point = end + Offset(cos(theta) * distance * 1.24f, sin(theta) * distance * .84f)
                foliage += Foliage(point, 1f + random.nextFloat() * 2.8f, random.nextInt(5))
            }
        }
        if (depth == 0) return
        val sides = if (depth > 2) 3 else 2
        repeat(sides) { i ->
            val spread = when (i) {
                0 -> -.46f - random.nextFloat() * .34f
                1 -> .42f + random.nextFloat() * .43f
                else -> .04f + random.nextFloat() * .26f
            }
            val base = if (i == 0 && depth > 2) elbow else end
            branch(base, length * (.57f + random.nextFloat() * .15f), angle + spread, width * .55f, depth - 1)
        }
    }

    fun terrain(scope: DrawScope, art: ImageBitmap, sky: AtmosphereProfile, season: GroveSeason, shift: Offset, time: Double, low: Boolean) =
        with(scope) {
            val w = size.width
            val h = size.height
            val width = maxOf(w * 1.50f, h * 1.08f)
            val mountainHeight = (width * art.height / art.width).coerceIn(h * .61f, h * .72f)
            val values = floatArrayOf(
                .42f + sky.day * .53f, 0f, 0f, 0f, 4f,
                0f, .47f + sky.day * .51f, 0f, 0f, 6f,
                0f, 0f, .65f + sky.day * .27f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f,
            )
            drawImage(art, dstOffset = IntOffset(((w - width) * .50f + w * .15f + shift.x * w * .23f).roundToInt(),
                (h * 1.018f - mountainHeight + shift.y * h * .18f).roundToInt()),
                dstSize = IntSize(width.roundToInt().coerceAtLeast(1), mountainHeight.roundToInt().coerceAtLeast(1)),
                colorFilter = ColorFilter.colorMatrix(ColorMatrix(values)))
            val shadowCenter = Offset(w * .24f, h * .963f)
            val shadow = Brush.radialGradient(listOf(Color.Black, Color.Transparent),
                center = shadowCenter, radius = (w * .47f).coerceAtLeast(1f))
            scale(1f, .22f, shadowCenter) {
                drawCircle(shadow, w * .47f, shadowCenter, alpha = .40f + sky.day * .19f)
            }
            val treeScale = minOf(w / 245f, h * .57f / 365f)
            val base = Offset(-treeScale * 23f + shift.x * w * .65f, h * 1.006f - 365f * treeScale + shift.y * h * .44f)
            val bark = lerp(Color(0xFF17131D), Color(0xFF4B312F), sky.day)
            val edge = lerp(Color(0xFF3D3546), Color(0xFF91664E), sky.day)
            val palette = palettes[season]
            val area = IntSize(ceil(treeBounds.width * treeScale).toInt().coerceAtLeast(1),
                ceil(treeBounds.height * treeScale).toInt().coerceAtLeast(1))
            val inLayer = treeBounds.topLeft * -treeScale
            val key = listOf(area, sky.day, sky.snow, season, low)
            if (key != treeKey) {
                treeKey = key
                wood.record(size = area) { withTransformCompat(inLayer, treeScale) { branches(bark, edge, sky, palette == null, low) } }
                if (palette != null) leaves.record(size = area) {
                    withTransformCompat(inLayer, treeScale) { canopy(palette, sky, low) }
                }
            }
            withTransform({ translate(base.x - inLayer.x, base.y - inLayer.y) }) {
                drawLayer(wood)
                if (palette != null) withTransform({ translate(sin(time * .58).toFloat() * treeScale, 0f) }) { drawLayer(leaves) }
            }
        }

    private fun DrawScope.branches(bark: Color, edge: Color, sky: AtmosphereProfile, bare: Boolean, low: Boolean) {
        silhouettes.forEachIndexed { index, shape ->
            drawPath(shape, bark)
            val bough = boughs[index]
            if (index % (if (low) 3 else 2) == 0 && bough.radius >= .80f) {
                drawLine(edge, bough.elbow, bough.end, strokeWidth = bough.radius * .23f, alpha = .64f)
            }
        }
        if (bare && sky.snow > .07f) {
            for (i in boughs.indices step 4) {
                val bough = boughs[i]
                if (bough.radius > 1f) drawLine(Color(0xFFE1EAF2),
                    bough.elbow - Offset(0f, bough.radius * .37f), bough.end - Offset(0f, bough.radius * .35f),
                    bough.radius * .54f, alpha = sky.snow * .60f)
            }
        }
    }

    private fun DrawScope.canopy(palette: List<Color>, sky: AtmosphereProfile, low: Boolean) {
        val depth = .50f + sky.day * .50f
        (if (low) sparseCrown else crown).forEachIndexed { shade, path ->
            drawPath(path, palette[shade], alpha = depth * .86f)
        }
        if (!low) drawPath(glints, palette[3], alpha = depth * .59f)
    }

    fun moon(scope: DrawScope, sky: AtmosphereProfile, age: Double, shift: Offset) = with(scope) {
        val brightness = sky.stars * (1f - sky.clouds * .81f) * (1f - sky.fog * .83f)
        if (brightness < .015f) return@with
        val p = Offset(size.width * (.91f + shift.x * .27f), size.height * (.103f + shift.y * .20f))
        val radius = size.minDimension * .030f
        if (radius < 1f) return@with
        // Its hundred craters only need painting again when the light or the phase changes.
        val reach = ceil(radius * 4.5f)
        val key = Triple(radius, brightness, age)
        if (key != moonKey) {
            moonKey = key
            moon.record(size = IntSize(reach.toInt() * 2, reach.toInt() * 2)) { moonFace(Offset(reach, reach), radius, brightness, age) }
        }
        translate(p.x - reach, p.y - reach) { drawLayer(moon) }
    }

    private fun DrawScope.moonFace(p: Offset, radius: Float, brightness: Float, age: Double) {
        val illumination = .5f - .5f * cos(age * 2 * PI).toFloat()
        val glow = Brush.radialGradient(listOf(Color(0x8B99BFFF), Color(0x3B688FC6), Color.Transparent),
            center = p, radius = radius * 4.5f)
        drawCircle(glow, radius * 4.5f, p, brightness * (.26f + illumination * .50f))
        val stone = Brush.radialGradient(
            listOf(Color(0xFFF3F5ED), Color(0xFFCAD7EC), Color(0xFF8DA0BC)),
            center = p - Offset(radius * .38f, radius * .44f), radius = radius * 1.65f,
        )
        drawCircle(stone, radius, p, brightness)
        for (sample in moonCraters) {
            val x = (sample[0] - .5f) * 1.72f
            val y = (sample[1] - .5f) * 1.72f
            if (x * x + y * y > .73f) continue
            val center = p + Offset(x, y) * radius
            val crater = radius * (.045f + sample[2] * .18f)
            drawCircle(Color(0xFF8495AC), crater, center, alpha = brightness * (.14f + sample[3] * .37f))
            drawCircle(Color(0xFFDEE5F5), crater * .58f, center + Offset(crater * .20f, crater * .21f),
                alpha = brightness * .28f)
        }
        if (illumination < .985f) {
            val side = if (age < .5) 1f else -1f
            val shade = Path()
            for (i in 0..28) {
                val y = -1f + 2f * i / 28f
                val x = -side * sqrt((1f - y * y).coerceAtLeast(0f))
                if (i == 0) shade.moveTo(p.x + x * radius, p.y + y * radius)
                else shade.lineTo(p.x + x * radius, p.y + y * radius)
            }
            for (i in 28 downTo 0) {
                val y = -1f + 2f * i / 28f
                val x = side * (1f - 2f * illumination) * sqrt((1f - y * y).coerceAtLeast(0f))
                shade.lineTo(p.x + x * radius, p.y + y * radius)
            }
            shade.close()
            drawPath(shade, Color(0xFF142038), alpha = brightness * .78f)
        }
    }

    fun drift(scope: DrawScope, sky: AtmosphereProfile, season: GroveSeason, time: Double, wind: Double, shift: Offset, front: Boolean, low: Boolean) =
        with(scope) {
            val palette = palettes[season] ?: return@with
            if (sky.embers < .005f) return@with
            val count = if (low) season.flying / 2 else season.flying
            for (index in 0 until count) {
                if (front != (index % 4 == 2)) continue
                val flake = falling[index]
                val progress = cycle(flake.phase + time * (.046 + .048 * flake.pace))
                val x = cycle(flake.x + wind * .032 + progress * .24 +
                    sin(time * (.48 + flake.pace * .57) + index) * .052)
                val p = Offset(size.width * (x + shift.x * .49f), size.height * (progress + shift.y * .62f))
                val extent = size.minDimension * (.0037f + flake.size * .0070f) * if (front) 1.52f else 1f
                val spin = sin(time * (.72 + flake.pace) + index).toFloat()
                val life = minOf(progress * 13f, (1f - progress) * 12f, 1f)
                val fade = (if (front) .65f else .82f) * sky.embers.coerceIn(0f, .65f) / .65f *
                    life * (.55f + sky.day * .45f)
                rotate(index * 38f + (cycle(time * (.06 + flake.pace * .09)) * 360f), p) {
                    withTransformCompat(p, extent, .31f + .69f * kotlin.math.abs(spin)) {
                        drawPath(if (season == GroveSeason.SPRING) petal else leaf, palette[index % palette.size], alpha = fade)
                        drawLine(palette[3], Offset(-.74f, .04f), Offset(.43f, -.12f), .08f, alpha = fade * .56f)
                    }
                }
            }
        }
}

private inline fun DrawScope.withTransformCompat(
    offset: Offset,
    extent: Float,
    squash: Float = 1f,
    block: DrawScope.() -> Unit,
) = withTransform({
    translate(offset.x, offset.y)
    scale(extent, extent * squash, Offset.Zero)
}, block)

