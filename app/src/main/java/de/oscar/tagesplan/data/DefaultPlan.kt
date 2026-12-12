package de.oscar.tagesplan.data

import java.time.LocalTime

/** Standard-Tagesplan, gilt für jeden Wochentag. */
val DefaultPlan: List<PlanBlock> = listOf(
    PlanBlock("Aufstehen und Licht an", LocalTime.of(5, 0)),
    PlanBlock("Daily Rewards", LocalTime.of(6, 0), hint = "Petit Planet, höchstens 15 Minuten"),
    PlanBlock("Lernen", LocalTime.of(6, 15)),
    PlanBlock("Uni", LocalTime.of(9, 0), hint = "bis 13:00"),
    PlanBlock("Mensa", LocalTime.of(13, 0)),
    PlanBlock("Nap", LocalTime.of(13, 30), hint = "20 Minuten"),
    PlanBlock("Lernen", LocalTime.of(13, 50)),
    PlanBlock("Discord und frei", LocalTime.of(18, 0)),
    PlanBlock("Licht dimmen", LocalTime.of(20, 0)),
    PlanBlock("Handy weg", LocalTime.of(21, 30)),
    PlanBlock("Schlafen", LocalTime.of(22, 0)),
)
