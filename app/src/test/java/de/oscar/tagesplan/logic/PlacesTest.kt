package de.oscar.tagesplan.logic

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class PlacesTest {
    // ETH Zentrum und ein Punkt ~1 km östlich.
    private val eth = Fix(47.3763, 8.5480, time = 0L, accuracy = 8f)

    private fun moved(f: Fix, dLatM: Double, dLonM: Double, dtMs: Long) = f.copy(
        lat = f.lat + dLatM / 111_320.0,
        lon = f.lon + dLonM / (111_320.0 * kotlin.math.cos(Math.toRadians(f.lat))),
        time = f.time + dtMs,
    )

    @Test
    fun morton_hinUndZurueck() {
        val r = Random(1)
        repeat(1000) {
            val x = r.nextInt(1 shl CELL_LEVEL)
            val y = r.nextInt(1 shl CELL_LEVEL)
            val k = cellKey(x, y)
            assertEquals(x, cellX(k))
            assertEquals(y, cellY(k))
            // Gröbere Stufe = Bits abschneiden.
            val p = cellParent(k, CELL_LEVEL, 10)
            assertEquals(x shr 8, cellX(p))
            assertEquals(y shr 8, cellY(p))
        }
    }

    @Test
    fun zelle_istInZuerichEtwa100Meter() {
        val k = cellOf(eth.lat, eth.lon)
        val side = kotlin.math.sqrt(cellAreaKm2(k)) * 1000
        assertTrue("$side", side in 95.0..112.0)
    }

    @Test
    fun mercator_umkehrbar() {
        listOf(-80.0, -33.9, 0.0, 47.37, 70.0).forEach { lat -> assertEquals(lat, latOf(mercY(lat)), 1e-9) }
        assertEquals(0.5, mercX(0.0), 0.0)
    }

    @Test
    fun ungenauePosition_zaehltNicht() {
        assertTrue(cellsFor(null, eth.copy(accuracy = 500f)).isEmpty())
        assertEquals(1, cellsFor(null, eth).size)
    }

    @Test
    fun strecke_fuelltZellenDazwischen() {
        // 1 km zu Fuß in 12 Min.: rund 10 Zellen in einer Reihe, keine Lücke.
        val b = moved(eth, 0.0, 1000.0, 9 * 60_000L)
        val cells = cellsFor(eth, b)
        assertTrue("${cells.size}", cells.size in 9..13)
        val xs = cells.map(::cellX).sorted()
        xs.zipWithNext().forEach { (a, c) -> assertTrue(c - a <= 1) }
    }

    @Test
    fun zuLangeHerOderZuSchnell_nurDiePositionSelbst() {
        val late = moved(eth, 0.0, 1000.0, PLACE_JOIN_MAX_GAP_MS + 1)
        assertEquals(1, cellsFor(eth, late).size)
        // 50 km in 5 Min. = 600 km/h: Flug oder Messfehler.
        val jump = moved(eth, 0.0, 50_000.0, 5 * 60_000L)
        assertEquals(1, cellsFor(eth, jump).size)
        // Zug, 120 km/h, 1 Min.: verbunden.
        val train = moved(eth, 0.0, 2000.0, 60_000L)
        assertTrue(cellsFor(eth, train).size > 10)
    }

    @Test
    fun stillstand_erstNachVierMinutenImUmkreis() {
        var anchor: Fix? = null
        var still = false
        for (i in 0..5) {
            val f = moved(eth, (i % 2) * 20.0, 0.0, i * 60_000L)
            still = isStill(anchor, f)
            anchor = nextAnchor(anchor, f)
            if (i < 4) assertFalse("Minute $i", still)
        }
        assertTrue(still)
        // Weggehen setzt den Anker neu.
        val away = moved(eth, 0.0, 300.0, 6 * 60_000L)
        assertFalse(isStill(anchor, away))
        assertEquals(away, nextAnchor(anchor, away))
    }

    @Test
    fun speichern_kompaktUndVerlustfrei() {
        val r = Random(7)
        // Ein Spaziergang: viele Nachbarzellen.
        val base = cellOf(eth.lat, eth.lon)
        val cells = (0 until 5000).map { cellKey(cellX(base) + r.nextInt(200), cellY(base) + r.nextInt(200)) }.distinct().sorted().toLongArray()
        val bytes = encodeCells(cells)
        assertArrayEquals(cells, decodeCells(bytes))
        assertTrue("${bytes.size} Byte für ${cells.size} Zellen", bytes.size < cells.size * 3)
        assertEquals(0, decodeCells(byteArrayOf(1, 2, 3)).size)
        assertEquals(0, decodeCells(encodeCells(LongArray(0))).size)
    }

    @Test
    fun zusammenfuehren_sortiertOhneDoppelte() {
        assertArrayEquals(longArrayOf(1, 2, 3, 5, 8), mergeCells(longArrayOf(1, 3, 5), longArrayOf(2, 3, 8)))
        assertArrayEquals(longArrayOf(4), mergeCells(LongArray(0), longArrayOf(4)))
    }

    @Test
    fun grob_vereintNachbarn() {
        val a = cellKey(1000, 2000)
        val b = cellKey(1001, 2001) // gleiche Zelle eine Stufe gröber
        val c = cellKey(5000, 2000)
        val coarse = coarseCells(longArrayOf(a, b, c).sortedArray(), CELL_LEVEL, CELL_LEVEL - 1)
        assertEquals(2, coarse.size)
        assertTrue(coarse.toList().zipWithNext().all { (x, y) -> x < y })
    }

    @Test
    fun anzeigeStufe_folgtDemZoom() {
        assertEquals(CELL_LEVEL, displayLevel(14.0, 4.0))
        assertEquals(8, displayLevel(2.0, 4.0)) // ganze Welt: Zellen ~150 km, gut sichtbar
        assertEquals(6, displayLevel(2.0, 14.0)) // größere Mindestgröße → gröber
        assertEquals(0, displayLevel(-10.0, 4.0))
    }

    @Test
    fun laeufe_fassenNachbarnEinerZeileZusammen() {
        val cells = longArrayOf(cellKey(3, 1), cellKey(4, 1), cellKey(5, 1), cellKey(7, 1), cellKey(2, 0)).sortedArray()
        val runs = cellRuns(cells)
        assertEquals(3, runs.size)
        assertEquals(listOf(0, 1, 1), runs.ys.toList())
        assertEquals(listOf(2, 3, 7), runs.x0s.toList())
        assertEquals(listOf(2, 5, 7), runs.x1s.toList())
        assertEquals(1, runs.firstRow(1))
        assertEquals(3, runs.firstRow(2))
    }

    @Test
    fun weltkarte_istLesbar() {
        listOf("welt_110m.bin", "welt_50m.bin").forEach { name ->
            val polys = decodeWorld(File("src/main/res/raw/$name").readBytes())
            assertTrue(name, polys.size > 200)
            polys.forEach { p -> assertTrue(p.minX >= 0 && p.maxX <= 1 && p.minY >= 0 && p.maxY <= 1) }
            // Die Schweiz (Zürich) liegt in einer Fläche.
            val x = mercX(eth.lon)
            val y = mercY(eth.lat)
            assertTrue(name, polys.any { it.minX <= x && x <= it.maxX && it.minY <= y && y <= it.maxY })
        }
        assertTrue(decodeWorld(byteArrayOf(1, 2)).isEmpty())
    }
}
