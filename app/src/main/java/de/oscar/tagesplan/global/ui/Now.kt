/*
 * Aktuelle Uhrzeit als Compose-Zustand im Minutentakt.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import de.oscar.tagesplan.global.logik.PlanClock.millisToNextMinute
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/**
 * Aktuelle Uhrzeit, neu genau zum Minutenwechsel. Läuft nur, solange [active];
 * beim Wechsel auf true sofort neu (Handler-Pausen im Tiefschlaf nachholen).
 *
 * @param active true, solange der Bildschirm sichtbar ist
 * @return aktuelle Zeit
 */
@Composable
fun rememberNow(active: Boolean): LocalDateTime {
    // Zeitpunkt, der im Minutentakt weiterläuft
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            now = LocalDateTime.now()
            delay(millisToNextMinute(now.toLocalTime()))
        }
    }
    return now
}
