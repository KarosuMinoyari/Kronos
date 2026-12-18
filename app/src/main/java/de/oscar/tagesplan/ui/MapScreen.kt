package de.oscar.tagesplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.R
import de.oscar.tagesplan.data.PlaceStore
import de.oscar.tagesplan.logic.CellRuns
import de.oscar.tagesplan.logic.PLACE_MIN_CELL_DP
import de.oscar.tagesplan.logic.WORLD_DETAIL_ZOOM
import de.oscar.tagesplan.logic.WorldPolygon
import de.oscar.tagesplan.logic.cellRuns
import de.oscar.tagesplan.logic.decodeWorld
import de.oscar.tagesplan.logic.displayLevel
import de.oscar.tagesplan.logic.mercX
import de.oscar.tagesplan.logic.mercY
import de.oscar.tagesplan.places.MapUnderlay
import de.oscar.tagesplan.places.OnlineTiles
import de.oscar.tagesplan.places.TileSource
import de.oscar.tagesplan.places.tileKey
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import de.oscar.tagesplan.places.PlaceTracker
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// Grau = noch nicht da gewesen, Farbe = besucht.
private val SeaGrey = Color(0xFF0C0E12)
private val LandGrey = Color(0xFF1A1D23)
private val BorderGrey = Color(0xFF2B3039)
private val SeaSeen = Color(0xFF0E3D57)
private val LandSeen = Color(0xFF127265)
private val BorderSeen = BlockColors.Teal
private val Marker = BlockColors.Cyan

private const val MAX_ZOOM = 19.0
private const val ME_ZOOM = 16.0
private const val START_ZOOM = 15.5

/** Weltkarte einmal je Prozess laden (grob und fein). */
private object World {
    var coarse: List<WorldPolygon>? = null
    var fine: List<WorldPolygon>? = null
}

/** Eine Kachel (oder ein Ausschnitt einer gröberen, solange die feine lädt) an ihrem Platz. */
private class TileDraw(val image: ImageBitmap, val src: IntOffset, val srcSize: IntSize, val dst: IntOffset, val dstSize: IntSize)

/** Grau und abgedunkelt: Kartenbild, wo man noch nicht war. */
private val GreyTiles = ColorFilter.colorMatrix(
    ColorMatrix(
        FloatArray(20).also { m ->
            val k = 0.22f
            for (row in 0..2) {
                m[row * 5] = 0.2126f * k
                m[row * 5 + 1] = 0.7152f * k
                m[row * 5 + 2] = 0.0722f * k
            }
            m[18] = 1f // Alpha bleibt
        },
    ),
)

/** Rechtecke der besuchten Zellen je Stufe, gültig für eine Version des Speichers. */
private class RunCache {
    var version = -1
    val runs = HashMap<Int, CellRuns>()
}

/**
 * Karte (seit 1.52.0): eingebaute Weltkarte (Länder) oder darunter ein eigenes Kartenbild, alles grau; wo man war, in
 * Farbe. Ziehen verschiebt, zwei Finger zoomen, doppelt tippen zoomt hinein. Herausgezoomt werden die Zellen gröber,
 * damit auch einzelne Besuche sichtbar bleiben.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
internal fun MapScreen(active: Boolean, onSettings: () -> Unit) {
    val context = LocalContext.current
    val store = remember { PlaceStore.get(context) }
    val version by store.version.collectAsState()
    val underlay = remember { MapUnderlay.get(context) }
    val scope = rememberCoroutineScope()

    var world by remember { mutableStateOf(World.coarse to World.fine) }
    LaunchedEffect(Unit) {
        if (World.fine == null) {
            withContext(Dispatchers.IO) {
                World.coarse = decodeWorld(context.resources.openRawResource(R.raw.welt_110m).use { it.readBytes() })
                World.fine = decodeWorld(context.resources.openRawResource(R.raw.welt_50m).use { it.readBytes() })
            }
            world = World.coarse to World.fine
        }
    }

    val start = remember { store.last }
    var cx by rememberSaveable { mutableDoubleStateOf(start?.let { mercX(it.lon) } ?: 0.53) }
    var cy by rememberSaveable { mutableDoubleStateOf(start?.let { mercY(it.lat) } ?: 0.36) }
    var zoom by rememberSaveable { mutableDoubleStateOf(if (start != null) START_ZOOM else 2.0) }
    var minZoom by remember { mutableDoubleStateOf(0.0) }

    val runCache = remember { RunCache() }
    val landPath = remember { Path() }
    val cellPath = remember { Path() }
    var tilesLoaded by remember { mutableIntStateOf(0) }
    val pending = remember { HashSet<Long>() }
    // Höchstens 4 Kacheln gleichzeitig laden (Online-Karte: nicht unnötig viele Anfragen).
    val tileDispatcher = remember { Dispatchers.IO.limitedParallelism(4) }
    // Online-Karte (Schalter) vor der Kartendatei; beides neu gelesen beim Zurückkommen aus den Optionen.
    val source: TileSource? = remember(active) {
        if (OnlineTiles.isOn(context)) OnlineTiles.also { it.init(context) } else underlay.takeIf { it.name != null }
    }
    val last = remember(version) { store.last }

    // Zustand der Aufzeichnung, neu geprüft beim Zurückkommen (z. B. aus den Systemeinstellungen).
    val status = remember(active) {
        when {
            !store.recording -> "Aufzeichnung aus"
            !PlaceTracker.hasFineLocation(context) -> "Standort-Erlaubnis fehlt"
            !PlaceTracker.hasBackground(context) -> "Nur mit „Immer erlauben“ im Hintergrund"
            else -> null
        }
    }

    fun clampView(w: Float, h: Float) {
        minZoom = max(0.0, ln(min(w, h) / 256.0) / ln(2.0))
        zoom = zoom.coerceIn(minZoom, MAX_ZOOM)
        cx = cx.coerceIn(0.0, 1.0)
        cy = cy.coerceIn(0.0, 1.0)
    }

    fun zoomAround(focus: Offset, w: Float, h: Float, newZoom: Double, pan: Offset = Offset.Zero) {
        val before = 256.0 * 2.0.pow(zoom)
        val mx = cx + (focus.x - w / 2) / before
        val my = cy + (focus.y - h / 2) / before
        zoom = newZoom.coerceIn(minZoom, MAX_ZOOM)
        val after = 256.0 * 2.0.pow(zoom)
        cx = mx - (focus.x - w / 2) / after - pan.x / after
        cy = my - (focus.y - h / 2) / after - pan.y / after
        clampView(w, h)
    }

    Box(Modifier.fillMaxSize().background(SeaGrey)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { clampView(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoomChange, _ ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        zoomAround(centroid, w, h, zoom + ln(zoomChange.toDouble()) / ln(2.0), pan)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { p -> zoomAround(p, size.width.toFloat(), size.height.toFloat(), zoom + 1) })
                },
        ) {
            val scale = 256.0 * 2.0.pow(zoom)
            val left = cx - size.width / 2 / scale
            val top = cy - size.height / 2 / scale
            val right = cx + size.width / 2 / scale
            val bottom = cy + size.height / 2 / scale
            fun sx(mx: Double) = ((mx - left) * scale).toFloat()
            fun sy(my: Double) = ((my - top) * scale).toFloat()

            clipRect {
                // Welt außerhalb von 0–1 (ganz herausgezoomt): bleibt Hintergrund.
                drawRect(SeaGrey)

                // Kartenbild (optional): Kacheln der passenden Stufe, fehlende im Hintergrund nachladen;
                // solange eine fehlt, springt der passende Ausschnitt einer gröberen aus dem Speicher ein.
                val tiles = ArrayList<TileDraw>()
                if (source != null) {
                    tilesLoaded // gelesen: neue Kachel → neu zeichnen
                    val shift = source.zoomShift(density)
                    val tz = (zoom - shift).roundToInt().coerceIn(source.minZoom, source.maxZoom)
                    val n = 1 shl tz
                    val tilePx = scale / n
                    val x0 = floor(left * n).toInt().coerceIn(0, n - 1)
                    val x1 = floor(right * n).toInt().coerceIn(0, n - 1)
                    val y0 = floor(top * n).toInt().coerceIn(0, n - 1)
                    val y1 = floor(bottom * n).toInt().coerceIn(0, n - 1)
                    if ((x1 - x0 + 1) * (y1 - y0 + 1) <= 256) for (ty in y0..y1) for (tx in x0..x1) {
                        val ox = sx(tx.toDouble() / n)
                        val oy = sy(ty.toDouble() / n)
                        val dst = IntOffset(floor(ox).toInt(), floor(oy).toInt())
                        val dstSize = IntSize(ceil(ox + tilePx).toInt() - dst.x, ceil(oy + tilePx).toInt() - dst.y)
                        val image = source.cached(tz, tx, ty)
                        if (image != null) {
                            tiles += TileDraw(image, IntOffset.Zero, IntSize(image.width, image.height), dst, dstSize)
                            continue
                        }
                        val key = tileKey(tz, tx, ty)
                        if (!source.isMissing(tz, tx, ty) && pending.add(key)) scope.launch {
                            withContext(tileDispatcher) { source.load(tz, tx, ty) }
                            pending.remove(key)
                            tilesLoaded++
                        }
                        for (up in 1..4) {
                            val pz = tz - up
                            if (pz < source.minZoom) break
                            val parent = source.cached(pz, tx shr up, ty shr up) ?: continue
                            val sub = parent.width shr up
                            if (sub == 0) break
                            val sxo = (tx - ((tx shr up) shl up)) * sub
                            val syo = (ty - ((ty shr up) shl up)) * sub
                            tiles += TileDraw(parent, IntOffset(sxo, syo), IntSize(sub, sub), dst, dstSize)
                            break
                        }
                    }
                }

                // Länder: grob für die ganze Welt, fein ab Ländergröße. Nur Sichtbares, Punkte unter 1 px zusammengefasst.
                val polys = (if (zoom < WORLD_DETAIL_ZOOM) world.first else world.second ?: world.first).orEmpty()
                buildLand(landPath, polys, left, top, right, bottom, scale)

                // Besuchte Zellen als Rechtecke: so fein wie möglich, jede Zelle aber mindestens 5 dp.
                val level = displayLevel(zoom, PLACE_MIN_CELL_DP * density)
                if (runCache.version != version) {
                    runCache.runs.clear()
                    runCache.version = version
                }
                val runs = runCache.runs.getOrPut(level) { cellRuns(store.cellsAt(level)) }
                val any = buildCells(cellPath, runs, level, left, top, right, bottom, scale)

                // Mit Kartenbild keine eingebaute Weltkarte darüber (ihre Küsten liegen bei Straßen-Zoom daneben).
                tiles.forEach { drawTile(it, GreyTiles) }
                if (tiles.isEmpty()) drawLand(landPath, LandGrey, BorderGrey)

                if (any) clipPath(cellPath) {
                    drawRect(SeaSeen)
                    tiles.forEach { drawTile(it, null) }
                    if (tiles.isEmpty()) drawLand(landPath, LandSeen, BorderSeen)
                    // Leichter Schimmer: Besuchtes hebt sich auch über Meer oder einem hellen Kartenbild ab.
                    drawRect(BorderSeen.copy(alpha = if (tiles.isEmpty()) 0.16f else 0.08f))
                }

                // Letzte Position: eckige Marke.
                last?.let { f ->
                    val p = Offset(sx(mercX(f.lon)), sy(mercY(f.lat)))
                    val r = 5.dp.toPx()
                    drawRect(Color.Black.copy(alpha = 0.5f), Offset(p.x - r - 2, p.y - r - 2), Size(2 * r + 4, 2 * r + 4))
                    drawRect(Marker, Offset(p.x - r, p.y - r), Size(2 * r, 2 * r))
                }
            }
        }

        // Oben links: wie viel schon erkundet ist, darunter ein Hinweis, falls nicht aufgezeichnet wird.
        Column(Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 14.dp, end = 20.dp)) {
            val count = remember(version) { store.count() }
            val area = remember(version) { store.areaKm2() }
            Label("Erkundet", color = Ink.Secondary)
            Spacer(Modifier.height(2.dp))
            Text(
                "${String.format(Locale.GERMAN, "%,d", count)} Orte · ${String.format(Locale.GERMAN, "%.1f", area)} km²",
                style = Type.Clock.copy(fontSize = 15.sp),
                color = Ink.Primary,
            )
            status?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    "$it  ›",
                    style = Type.RowHint,
                    color = BlockColors.Orange,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onSettings),
                )
            }
        }

        // Unten rechts: zur letzten Position.
        if (last != null) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .size(48.dp)
                    .background(Ink.Surface)
                    .border(1.dp, Ink.Hairline)
                    .clickable(role = Role.Button) {
                        cx = mercX(last.lon)
                        cy = mercY(last.lat)
                        zoom = max(zoom, ME_ZOOM)
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(LineIcon.Locate, Ink.Primary) }
        }

        source?.credit?.takeIf { it.isNotEmpty() }?.let {
            Text(
                it,
                style = Type.RowHint.copy(fontSize = 11.sp),
                color = Ink.Secondary,
                maxLines = 1,
                // Quellenangabe gut lesbar (OSM verlangt sie sichtbar auf der Karte).
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = 8.dp, end = 80.dp)
                    .background(Ink.Background.copy(alpha = 0.75f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun DrawScope.drawTile(t: TileDraw, filter: ColorFilter?) =
    drawImage(t.image, srcOffset = t.src, srcSize = t.srcSize, dstOffset = t.dst, dstSize = t.dstSize, colorFilter = filter)

private fun DrawScope.drawLand(path: Path, fill: Color, border: Color) {
    drawPath(path, fill)
    drawPath(path, border, style = Stroke(width = 1.dp.toPx()))
}

private fun buildLand(path: Path, polys: List<WorldPolygon>, left: Double, top: Double, right: Double, bottom: Double, scale: Double) {
    path.reset()
    path.fillType = PathFillType.NonZero // alle Konturen gleich herum, Enklaven liegen obenauf
    val minStep = 1.0 / scale // 1 px in Weltkoordinaten
    for (p in polys) {
        if (p.maxX < left || p.minX > right || p.maxY < top || p.minY > bottom) continue
        // Fläche kleiner als ein Pixel: weglassen.
        if (p.maxX - p.minX < minStep && p.maxY - p.minY < minStep) continue
        for (ring in p.rings) {
            var lx = ring[0]
            var ly = ring[1]
            path.moveTo(((lx - left) * scale).toFloat(), ((ly - top) * scale).toFloat())
            var i = 2
            while (i < ring.size) {
                val x = ring[i]
                val y = ring[i + 1]
                i += 2
                if (kotlin.math.abs(x - lx) < minStep && kotlin.math.abs(y - ly) < minStep) continue
                path.lineTo(((x - left) * scale).toFloat(), ((y - top) * scale).toFloat())
                lx = x
                ly = y
            }
            path.close()
        }
    }
}

/** Sichtbare Zellen der Stufe [level] als Rechtecke; false = keine im Bild. */
private fun buildCells(path: Path, runs: CellRuns, level: Int, left: Double, top: Double, right: Double, bottom: Double, scale: Double): Boolean {
    path.reset()
    if (runs.size == 0) return false
    val n = (1 shl level).toDouble()
    val cellPx = scale / n
    val y0 = floor(top * n).toInt()
    val y1 = floor(bottom * n).toInt()
    val x0 = floor(left * n).toInt()
    val x1 = floor(right * n).toInt()
    var any = false
    var i = runs.firstRow(y0)
    while (i < runs.size && runs.ys[i] <= y1) {
        if (runs.x1s[i] >= x0 && runs.x0s[i] <= x1) {
            val a = max(runs.x0s[i], x0 - 1)
            val b = min(runs.x1s[i], x1 + 1)
            val l = ((a / n - left) * scale).toFloat()
            val t = ((runs.ys[i] / n - top) * scale).toFloat()
            path.addRect(Rect(l, t, l + ((b - a + 1) * cellPx).toFloat(), t + cellPx.toFloat()))
            any = true
        }
        i++
    }
    return any
}
