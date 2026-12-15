package de.oscar.tagesplan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.logic.MealRecord
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.weekRecap
import de.oscar.tagesplan.logic.weekStart
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Gesetzt, wenn die Recap-Benachrichtigung angetippt wurde; die Küche öffnet dann das Recap. */
object RecapRequest {
    var pending by mutableStateOf(false)
}

private val DAY = DateTimeFormatter.ofPattern("dd.MM.")

/** Kleines Balken-Symbol oben rechts in der Küchen-Übersicht. */
@Composable
internal fun RecapIcon(onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Wochen-Recap öffnen" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val w = size.width / 5
            listOf(0.45f, 0.75f, 1f).forEachIndexed { i, h ->
                drawRect(Ink.Primary, Offset(i * 2 * w, size.height * (1 - h)), Size(w, size.height * h))
            }
        }
    }
}

/** Eine Woche: Ersparnis groß, Ausgaben, Preisvergleich je Mahlzeit; [radar] zeigt das Netzdiagramm dieser Woche. */
@Composable
internal fun RecapContent(records: List<MealRecord>, today: LocalDate, averageDays: Int, radar: @Composable (LocalDate) -> Unit) {
    val current = weekStart(today)
    val first = records.minOfOrNull { it.day }?.let(::weekStart) ?: current
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    // Ohne Wahl: sonntags die laufende Woche, sonst die letzte fertige.
    val monday = saved?.let(LocalDate::parse) ?: if (today == current.plusDays(6)) current else maxOf(first, current.minusWeeks(1))
    val recap = weekRecap(records, monday, averageDays)

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (monday > first) TextAction("‹ früher", Ink.Secondary) { saved = monday.minusWeeks(1).toString() }
            Spacer(Modifier.weight(1f))
            if (monday < current) TextAction("später ›", Ink.Secondary) { saved = monday.plusWeeks(1).toString() }
        }
        Label("${monday.format(DAY)} bis ${monday.plusDays(6).format(DAY)}" + if (monday == current) " · laufende Woche" else "")
        Spacer(Modifier.height(12.dp))
        val gain = recap.saved
        Text(if (gain != null && gain < 0) "Mehr ausgegeben durch selber kochen" else "Gespart durch selber kochen", style = Type.RowHint, color = Ink.Secondary)
        if (gain == null) Text("Noch nicht berechenbar", style = Type.NextTitle, color = Ink.Tertiary)
        else Text(formatEuro(kotlin.math.abs(gain)), style = Type.Countdown, color = if (gain >= 0) BlockColors.Green else BlockColors.Red)
        if (recap.uncompared > 0) Text("${recap.uncompared} gekochte Mahlzeiten ohne Preis oder Vergleich nicht mitgerechnet", style = Type.RowHint, color = Ink.Tertiary)

        Spacer(Modifier.height(20.dp))
        Text("Essen gesamt ${formatEuro(recap.away + recap.cooked)}", style = Type.RowTitle, color = Ink.Primary)
        Text("selbst gekocht ${formatEuro(recap.cooked)} · auswärts ${formatEuro(recap.away)}", style = Type.RowHint, color = Ink.Secondary)
        if (recap.incomplete > 0) Text("${recap.incomplete} Mahlzeiten: Preis unvollständig", style = Type.RowHint, color = Ink.Tertiary)

        Spacer(Modifier.height(20.dp))
        Label("Ø je Mahlzeit: auswärts gegen zuhause")
        recap.compare.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(c.meal.title, style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text("auswärts ${c.away?.let(::formatEuro) ?: "–"}", style = Type.Clock, color = BlockColors.Orange)
                    Text("zuhause ${c.home?.let(::formatEuro) ?: "–"}", style = Type.Clock, color = BlockColors.Green)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        radar(monday)
    }
}
