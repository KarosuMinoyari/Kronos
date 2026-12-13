package de.oscar.tagesplan.data

import de.oscar.tagesplan.ui.theme.BlockColors
import java.time.LocalTime

/**
 * Standard-Tagesplan, gilt für jeden Wochentag. In der App unter Einstellungen
 * anpassbar; dieser Plan gilt beim ersten Start und nach „Standard wiederherstellen“.
 */
val DefaultPlan: List<PlanBlock> = listOf(
    PlanBlock("Aufstehen und Licht an", LocalTime.of(5, 45), color = BlockColors.Orange, points = 20),
    PlanBlock("Daily Rewards", LocalTime.of(6, 0), hint = "Petit Planet, höchstens 15 Minuten", color = BlockColors.Violet),
    PlanBlock("Lernen", LocalTime.of(6, 15), color = BlockColors.Green, points = 20),
    PlanBlock("Uni", LocalTime.of(9, 0), hint = "bis 13:00", color = BlockColors.Blue),
    PlanBlock("Mensa", LocalTime.of(13, 0), color = BlockColors.Red),
    PlanBlock("Nap", LocalTime.of(13, 30), hint = "20 Minuten, Wecker stellen", color = BlockColors.Magenta),
    PlanBlock("Lernen", LocalTime.of(13, 50), color = BlockColors.Green, points = 20),
    PlanBlock("Discord und frei", LocalTime.of(18, 0), color = BlockColors.Lime),
    PlanBlock("Licht dimmen", LocalTime.of(20, 0), color = BlockColors.Yellow),
    PlanBlock("Handy weg", LocalTime.of(21, 30), color = BlockColors.Cyan),
    PlanBlock("Schlafen", LocalTime.of(22, 0), color = BlockColors.Indigo, points = 30),
)
