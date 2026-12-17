/*
 * Wochen-Rückblick.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealRecord
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekRecap
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekStart
import de.oscar.tagesplan.kueche.logik.Snack
import de.oscar.tagesplan.kueche.logik.SnackBudget.budgetStatus
import de.oscar.tagesplan.kueche.logik.SnackBudget.monthSpend
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Datum ohne Jahr */
private val DAY = DateTimeFormatter.ofPattern("dd.MM.")

/** Gesetzt, wenn die Recap-Benachrichtigung angetippt wurde; die Küche öffnet dann das Recap. */
object RecapRequest {
    /** true = Benachrichtigung angetippt, die Küche soll das Recap öffnen */
    var pending by mutableStateOf(false)
}

/**
 * Kleines Balken-Symbol oben rechts in der Küchen-Übersicht.
 *
 * @param onClick wird beim Antippen aufgerufen
 */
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

/**
 * Eine Woche: Ersparnis groß, Ausgaben, Preisvergleich je Mahlzeit; [radar] zeigt das Netzdiagramm dieser Woche.
 *
 * @param records eingetragene Mahlzeiten
 * @param snacks eingetragene Snacks
 * @param budgetCents Monatsbudget in Cent
 * @param today heutiges Datum
 * @param averageDays Zeitraum der Durchschnitte in Tagen
 * @param radar Netzdiagramm als Inhalt
 */
@Composable
internal fun RecapContent(records: List<MealRecord>, snacks: List<Snack>, budgetCents: Int, today: LocalDate, averageDays: Int, radar: @Composable (LocalDate) -> Unit) {
    val current = weekStart(today)
    val first = records.minOfOrNull { it.day }?.let(::weekStart) ?: current
    // Gewählte Woche; null = Vorauswahl
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    // Ohne Wahl: sonntags die laufende Woche, sonst die letzte fertige.
    val monday = saved?.let(LocalDate::parse) ?: if (today == current.plusDays(6)) current else maxOf(first, current.minusWeeks(1))
    val recap = weekRecap(records, monday, averageDays, snacks)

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
        Text("Essen gesamt ${formatEuro(recap.away + recap.cooked + recap.snacks)}", style = Type.RowTitle, color = Ink.Primary)
        Text("selbst gekocht ${formatEuro(recap.cooked)} · auswärts ${formatEuro(recap.away)}", style = Type.RowHint, color = Ink.Secondary)
        Text("Snacks ${formatEuro(recap.snacks)}", style = Type.RowHint, color = Ink.Secondary)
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
        BudgetPanel(records, snacks, budgetCents, minOf(monday.plusDays(6), today))
        Spacer(Modifier.height(20.dp))
        radar(monday)
    }
}

/**
 * Monatsbudget: wie viel ist bis [day] ausgegeben (gekocht, auswärts, Snacks), wie viel bleibt, Hochrechnung bis Monatsende.
 *
 * @param records eingetragene Mahlzeiten
 * @param snacks eingetragene Snacks
 * @param budget Monatsbudget in Cent
 * @param day betroffener Tag
 */
@Composable
private fun BudgetPanel(records: List<MealRecord>, snacks: List<Snack>, budget: Int, day: LocalDate) {
    if (budget <= 0) return
    val status = budgetStatus(monthSpend(records, snacks, day), budget, day)
    val spend = status.spend
    Label("Monatsbudget ${day.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMAN)}")
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().height(10.dp).background(Ink.Track)) {
        // Anteile am Budget; über 100 % wird der Balken auf die Gesamtausgaben gestreckt, damit er nie überläuft.
        val scale = maxOf(budget, spend.total).toFloat()
        listOf(spend.cooked to BlockColors.Green, spend.away to BlockColors.Orange, spend.snacks to BlockColors.Yellow, (budget - spend.total).coerceAtLeast(0) to Ink.Track).forEach { (v, c) ->
            if (v > 0) Box(Modifier.weight(v / scale).height(10.dp).background(c))
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("ausgegeben ${formatEuro(spend.total)} von ${formatEuro(budget)}", style = Type.RowTitle, color = Ink.Primary)
    Text(
        if (status.left >= 0) "übrig ${formatEuro(status.left)}" else "überschritten um ${formatEuro(-status.left)}",
        style = Type.RowHint, color = if (status.left >= 0) BlockColors.Green else BlockColors.Red,
    )
    Text("gekocht ${formatEuro(spend.cooked)} · auswärts ${formatEuro(spend.away)} · Snacks ${formatEuro(spend.snacks)}", style = Type.RowHint, color = Ink.Secondary)
    status.forecast?.let {
        Text("Hochrechnung bis Monatsende ${formatEuro(it)}", style = Type.RowHint, color = if (it > budget) BlockColors.Red else Ink.Secondary)
    }
}
