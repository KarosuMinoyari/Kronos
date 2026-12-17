package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.CELL_LEVEL
import de.oscar.tagesplan.logic.Fix
import de.oscar.tagesplan.logic.areaKm2
import de.oscar.tagesplan.logic.cellsFor
import de.oscar.tagesplan.logic.coarseCells
import de.oscar.tagesplan.logic.decodeCells
import de.oscar.tagesplan.logic.encodeCells
import de.oscar.tagesplan.logic.mergeCells
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream

/**
 * Besuchte Zellen der Karte (seit 1.52.0), nur auf dem Handy: `files/orte/zellen.bin` (kompakt, [encodeCells]) und
 * `zellen.neu` (nur neu dazugekommene Zellen, je 8 Byte angehängt; beim nächsten Laden eingearbeitet). Ein Absturz
 * verliert so höchstens die letzte Zelle. Eine Instanz für Dienst und App (gleicher Prozess).
 * Einstellungen und die letzte Position in SharedPreferences „orte“.
 */
class PlaceStore private constructor(context: Context) {
    private val dir = File(context.filesDir, "orte").apply { mkdirs() }
    private val main = File(dir, "zellen.bin")
    private val log = File(dir, "zellen.neu")
    private val prefs = context.getSharedPreferences("orte", Context.MODE_PRIVATE)

    private var cells: LongArray = load()
    private val coarse = HashMap<Int, LongArray>()
    private val _version = MutableStateFlow(0)

    /** Steigt bei jeder neuen Zelle: die Karte zeichnet dann neu. */
    val version: StateFlow<Int> get() = _version

    /** Aufzeichnen (Optionen → Karte); Standard an, wirkt nur mit eingeschalteter Funktion und Erlaubnis. */
    var recording: Boolean
        get() = prefs.getBoolean("recording", true)
        set(v) = prefs.edit().putBoolean("recording", v).apply()

    /** Letzte brauchbare Position (Verbinden der nächsten, Knopf „Ich“). */
    var last: Fix?
        get() {
            if (!prefs.contains("lastLat")) return null
            return Fix(
                Double.fromBits(prefs.getLong("lastLat", 0)),
                Double.fromBits(prefs.getLong("lastLon", 0)),
                prefs.getLong("lastTime", 0),
                prefs.getFloat("lastAcc", 0f),
            )
        }
        private set(f) {
            val e = prefs.edit()
            if (f == null) e.remove("lastLat").remove("lastLon").remove("lastTime").remove("lastAcc")
            else e.putLong("lastLat", f.lat.toRawBits()).putLong("lastLon", f.lon.toRawBits()).putLong("lastTime", f.time).putFloat("lastAcc", f.accuracy)
            e.apply()
        }

    @Synchronized
    fun cells(): LongArray = cells

    /** Zellen auf einer gröberen Stufe (für herausgezoomte Ansicht), zwischengespeichert bis zur nächsten neuen Zelle. */
    @Synchronized
    fun cellsAt(level: Int): LongArray =
        if (level >= CELL_LEVEL) cells else coarse.getOrPut(level) { coarseCells(cells, CELL_LEVEL, level) }

    @Synchronized
    fun count(): Int = cells.size

    fun areaKm2(): Double = areaKm2(cells())

    /** Neue Position: Zellen aufdecken (mit der Strecke seit der letzten), Position merken. Zu ungenau → nichts. */
    @Synchronized
    fun record(fix: Fix) {
        val found = cellsFor(last, fix)
        if (found.isEmpty()) return
        last = fix
        val fresh = found.filter { java.util.Arrays.binarySearch(cells, it) < 0 }.sorted().toLongArray()
        if (fresh.isEmpty()) return
        cells = mergeCells(cells, fresh)
        coarse.clear()
        runCatching {
            DataOutputStream(FileOutputStream(log, true).buffered()).use { out -> fresh.forEach(out::writeLong) }
        }
        _version.value++
    }

    /** Alles löschen (Optionen → Karte, zweimal tippen). */
    @Synchronized
    fun clear() {
        cells = LongArray(0)
        coarse.clear()
        main.delete()
        log.delete()
        last = null
        _version.value++
    }

    private fun load(): LongArray {
        val base = runCatching { if (main.exists()) decodeCells(main.readBytes()) else LongArray(0) }.getOrDefault(LongArray(0))
        if (!log.exists()) return base
        val added = ArrayList<Long>()
        runCatching {
            DataInputStream(log.inputStream().buffered()).use { inp ->
                try {
                    while (true) added += inp.readLong()
                } catch (_: EOFException) {
                    // Ende (auch ein halb geschriebener letzter Eintrag)
                }
            }
        }
        val all = mergeCells(base, added.filter { it >= 0 }.sorted().distinct().toLongArray())
        // Einarbeiten: erst die neue Datei fertig schreiben, dann tauschen, dann das Protokoll löschen.
        runCatching {
            val tmp = File(dir, "zellen.tmp")
            tmp.writeBytes(encodeCells(all))
            if (tmp.renameTo(main) || (main.delete() && tmp.renameTo(main))) log.delete()
        }
        return all
    }

    companion object {
        @Volatile private var instance: PlaceStore? = null

        fun get(context: Context): PlaceStore =
            instance ?: synchronized(this) { instance ?: PlaceStore(context.applicationContext).also { instance = it } }
    }
}
