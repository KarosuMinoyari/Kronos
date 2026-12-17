/*
 * Der eingebaute Standard-Tagesplan.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.ui.theme.BlockColors
import java.time.LocalTime

/**
 * Standard-Tagesplan, gilt für jeden Wochentag. In der App unter Einstellungen
 * anpassbar; dieser Plan gilt beim ersten Start und nach „Standard wiederherstellen“.
 */
val DefaultPlan: List<PlanBlock> = listOf(
    PlanBlock("Aufstehen und Frühstück", LocalTime.of(5, 45), hint = "Licht an", color = BlockColors.Orange, points = 20),
    PlanBlock("Freizeit", LocalTime.of(6, 0), hint = "Frei nutzbar, z. B. Petit Planet, höchstens 15 Minuten", color = BlockColors.Violet),
    PlanBlock("Vorbereitung", LocalTime.of(6, 15), hint = "Kurz aufholen, was heute in den Vorlesungen drankommt", color = BlockColors.Teal),
    PlanBlock("Fertigmachen", LocalTime.of(6, 45), color = BlockColors.Cyan),
    PlanBlock("Weg zur Uni", LocalTime.of(7, 0), hint = "Abgang 07:00, 40 Minuten", color = BlockColors.Yellow),
    PlanBlock("Puffer", LocalTime.of(7, 40), hint = "Falls die Tram ausfällt, zu Fuß zum Bahnhof oder Getränk am Coop", color = BlockColors.Spring),
    PlanBlock("Uni", LocalTime.of(8, 0), hint = "bis 13:00", color = BlockColors.Blue),
    PlanBlock("Mensa", LocalTime.of(13, 0), color = BlockColors.Red),
    PlanBlock("Nap", LocalTime.of(13, 30), hint = "20 Minuten, Wecker stellen", color = BlockColors.Magenta),
    PlanBlock("Lernen", LocalTime.of(13, 50), color = BlockColors.Green, points = 20),
    PlanBlock("Kochen und Abendessen", LocalTime.of(18, 0), hint = "30 Minuten", color = BlockColors.Coral),
    PlanBlock("Discord und frei", LocalTime.of(18, 30), color = BlockColors.Lime),
    PlanBlock("Licht dimmen", LocalTime.of(21, 0), color = BlockColors.Purple),
    PlanBlock("Handy weg", LocalTime.of(21, 30), color = BlockColors.Rose),
    PlanBlock("Schlafen", LocalTime.of(22, 0), color = BlockColors.Indigo, points = 30),
)
