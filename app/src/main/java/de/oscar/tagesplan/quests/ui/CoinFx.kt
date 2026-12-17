/*
 * Münzflug und Guthaben-Anzeige.
 */
package de.oscar.tagesplan.quests.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.logik.QuestFx.FX_ARRIVE_MS
import de.oscar.tagesplan.global.logik.QuestFx.FX_COUNT_MS
import de.oscar.tagesplan.global.logik.QuestFx.FX_FLIGHT_MS
import de.oscar.tagesplan.global.logik.QuestFx.coinArc
import de.oscar.tagesplan.global.logik.QuestFx.countValue
import de.oscar.tagesplan.global.logik.QuestFx.shownBalance
import de.oscar.tagesplan.global.ui.Coin
import de.oscar.tagesplan.global.ui.CoinColor
import de.oscar.tagesplan.global.ui.drawCoin
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.global.ui.ticker
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Münzflug der App; null in Vorschauen */
internal val LocalCoinFx = staticCompositionLocalOf<CoinFx?> { null }

/**
 * Münzen auf dem Weg zum Guthaben oben rechts. Gutgeschrieben ist sofort; das Guthaben zeigt fliegende Punkte erst bei
 * der Ankunft (Aufleuchten, Wackeln, Hochzählen). Bewegung und Bildrate kommen aus den Optionen.
 *
 * @property scope Coroutine-Bereich für die Animationen
 */
internal class CoinFx(private val scope: CoroutineScope) {
    /** Schalter „Bewegung“ */
    var motion by mutableStateOf(true)
    var fps by mutableIntStateOf(30)
    private var actualValue by mutableIntStateOf(0)
    private var known = false
    private var countJob: Job? = null

    /** Echtes Guthaben. Sinkt es (Abwählen, Kauf) und Bewegung ist an, zählt die Anzeige zurück statt zu springen. */
    var actual: Int
        get() = actualValue
        set(v) {
            if (v == actualValue && known) return
            val before = display
            val falling = known && v < actualValue
            actualValue = v
            known = true
            if (falling && motion) countDown(before, shownBalance(v, inFlight))
        }

    /**
     * Lässt das Guthaben auf den neuen Wert zählen.
     *
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     */
    private fun countDown(from: Int, to: Int) {
        countJob?.cancel()
        val target = Triple(from, to, 0f)
        counting = target
        countJob = scope.launch {
            try {
                val t0 = SystemClock.uptimeMillis()
                ticker(fps) { now ->
                    val f = ((now - t0) / FX_COUNT_MS.toFloat()).coerceAtMost(1f)
                    counting = Triple(from, to, f)
                    f < 1f
                }
            } finally {
                if (counting?.let { it.first == from && it.second == to } == true) counting = null
            }
        }
    }
    var root: LayoutCoordinates? = null
    var target: LayoutCoordinates? = null

    private var inFlight by mutableIntStateOf(0)
    /** Laufendes Hochzählen (von, bis, Anteil); null = keines */
    private var counting by mutableStateOf<Triple<Int, Int, Float>?>(null)
    var glow by mutableFloatStateOf(0f); private set
    var wobble by mutableFloatStateOf(0f); private set
    val flights = mutableStateListOf<Flight>()

    /**
     * Eine fliegende Münze.
     *
     * @property start Beginn
     */
    class Flight(start: Offset) { var pos by mutableStateOf(start) }

    /** Wert im Kopf: während des Zählens der Zwischenstand, sonst Guthaben ohne fliegende Münzen. */
    val display: Int get() = counting?.let { (a, b, f) -> countValue(a, b, f) } ?: shownBalance(actual, inFlight)

    /**
     * Punkte zurückhalten, bis ihre Münze ankommt.
     *
     * @param points Punkte
     */
    fun reserve(points: Int) { inFlight += points }

    /**
     * Münze kommt nicht (Zeile verschwunden): Punkte sofort zeigen.
     *
     * @param points Punkte
     */
    fun release(points: Int) { inFlight = (inFlight - points).coerceAtLeast(0) }

    /**
     * Münze startet an [local] in [from] und fliegt zum Guthaben.
     *
     * @param points Punkte
     * @param from Anfang bzw. Ausgangswert
     * @param local Punkt im lokalen Koordinatensystem
     */
    fun fly(points: Int, from: LayoutCoordinates?, local: Offset) {
        val r = root
        val t = target
        if (r == null || t == null || from == null || !from.isAttached || !t.isAttached) return release(points)
        val start = r.localPositionOf(from, local)
        val end = r.localPositionOf(t, Offset(t.size.width / 2f, t.size.height / 2f))
        val lift = 80f * (r.size.height / 800f).coerceIn(0.5f, 2f)
        val flight = Flight(start)
        flights += flight
        scope.launch {
            try {
                val t0 = SystemClock.uptimeMillis()
                ticker(fps) { now ->
                    val p = (now - t0) / FX_FLIGHT_MS.toFloat()
                    val (x, y) = coinArc(start.x, start.y, end.x, end.y, p.coerceAtMost(1f), lift)
                    flight.pos = Offset(x, y)
                    p < 1f
                }
            } finally {
                flights -= flight
            }
            arrive(points)
        }
    }

    /**
     * Zählt das Guthaben hoch, wenn die Münze ankommt.
     *
     * @param points Punkte
     */
    private suspend fun arrive(points: Int) {
        val from = display
        inFlight = (inFlight - points).coerceAtLeast(0)
        val to = shownBalance(actual, inFlight)
        val t0 = SystemClock.uptimeMillis()
        val countStart = FX_ARRIVE_MS / 2
        try {
            ticker(fps) { now ->
                val e = now - t0
                val a = (e / FX_ARRIVE_MS.toFloat()).coerceIn(0f, 1f)
                glow = 1f - a
                wobble = (sin(a * 4 * PI) * 16 * (1 - a)).toFloat()
                counting = Triple(from, to, ((e - countStart) / FX_COUNT_MS.toFloat()).coerceIn(0f, 1f))
                e < countStart + FX_COUNT_MS
            }
        } finally {
            glow = 0f
            wobble = 0f
            counting = null
        }
    }
}

/**
 * Guthaben oben rechts: Zahl in Mono, kleine türkise Münze (Ziel der Flüge).
 *
 * @param fx Zustand der Münz-Animation
 */
@Composable
internal fun BalanceBadge(fx: CoinFx) {
    Row(
        Modifier
            .semantics { contentDescription = "Guthaben ${fx.actual} Punkte" }
            .background(CoinColor.copy(alpha = 0.28f * fx.glow), RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${fx.display}", style = Type.Clock.copy(fontSize = 16.sp), color = if (fx.glow > 0f) CoinColor else Ink.Primary)
        Spacer(Modifier.width(8.dp))
        Coin(14.dp, Modifier.onGloballyPositioned { fx.target = it }, rotation = fx.wobble)
    }
}

/**
 * Ebene über allem: fliegende Münzen. Fängt keine Berührungen ab.
 *
 * @param fx Zustand der Münz-Animation
 */
@Composable
internal fun CoinLayer(fx: CoinFx) {
    if (fx.flights.isEmpty()) return
    Canvas(Modifier.fillMaxSize()) {
        val r = 7.dp.toPx()
        fx.flights.forEach { drawCoin(it.pos, r) }
    }
}
